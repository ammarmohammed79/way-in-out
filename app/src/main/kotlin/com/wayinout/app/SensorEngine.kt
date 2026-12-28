package com.wayinout.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import java.util.ArrayDeque
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

class SensorEngine(private val ctx: Context) : SensorEventListener {

    interface Listener {
        fun onStepDetected(delta: Int)
        fun onHeadingChanged(degrees: Int)
        fun onFloorShiftDetected(deltaFloors: Int)
        fun onSensorSourceChanged(source: String)
    }

    private val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val stepDetector = sm?.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
    private val stepCounter = sm?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
    private val gravitySensor = sm?.getDefaultSensor(Sensor.TYPE_GRAVITY)
    private val linearAccel = sm?.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
    private val accelerometer = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val rotationVector = sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val magnetometer = sm?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
    private val pressureSensor = sm?.getDefaultSensor(Sensor.TYPE_PRESSURE)

    var listener: Listener? = null
    var activeStepSource: String = "none"
        private set
    var sensitivity: String = "normal"

    private var pedRequested = false
    private var compassRequested = false
    private var baroRequested = false
    private var registered = false

    // Gravity-projected vertical IMU + HW reconciliation
    private val gravVec = floatArrayOf(0f, 0f, 9.81f)
    private var gravInit = false
    private var useDedicatedGravity = false
    private var imuActive = false
    private var hwActive = false
    private var lastStepCounterVal = -1f
    private var smoothVert = 0f
    private var peakVal = 0f
    private var peakMs = 0L
    private var trackingPeak = false
    private var lastAnyStepMs = 0L
    private val recentImuSteps = ArrayDeque<Long>()
    private val recentHwSteps = ArrayDeque<Long>()

    // Compass
    private val rotMatrix = FloatArray(9)
    private val orientationVals = FloatArray(3)
    private val lastAccel = FloatArray(3)
    private val lastMag = FloatArray(3)
    private var hasAccel = false
    private var hasMag = false
    private var smoothHeading = -1f
    private var lastHeadingPushMs = 0L

    // Barometer
    private var refPressure = -1f
    private var smoothPressure = -1f
    private var lastFloorEventMs = 0L

    fun hasHwStepSensor(): Boolean = stepDetector != null || stepCounter != null

    fun hasActivityPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return true
        return ctx.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
    }

    fun configure(ped: Boolean, compass: Boolean, baro: Boolean, forceRefresh: Boolean = false) {
        val changed = forceRefresh ||
            !registered ||
            pedRequested != ped ||
            compassRequested != compass ||
            baroRequested != baro ||
            (ped && activeStepSource == "none")
        pedRequested = ped
        compassRequested = compass
        baroRequested = baro
        if (changed) refresh()
    }

    fun stopAll() {
        sm?.unregisterListener(this)
        registered = false
        imuActive = false
        hwActive = false
        activeStepSource = "none"
    }

    private fun resetStepFilter() {
        gravInit = false
        smoothVert = 0f
        peakVal = 0f
        peakMs = 0L
        trackingPeak = false
        lastStepCounterVal = -1f
        recentImuSteps.clear()
        recentHwSteps.clear()
    }

    fun refresh() {
        val manager = sm ?: return
        manager.unregisterListener(this)
        registered = true
        activeStepSource = "none"
        imuActive = false
        hwActive = false
        useDedicatedGravity = false
        var accelReg = false

        if (pedRequested) {
            resetStepFilter()
            if (gravitySensor != null && linearAccel != null) {
                val gOk = manager.registerListener(this, gravitySensor, SensorManager.SENSOR_DELAY_GAME, 0)
                val lOk = manager.registerListener(this, linearAccel, SensorManager.SENSOR_DELAY_GAME, 0)
                if (gOk && lOk) {
                    useDedicatedGravity = true
                    imuActive = true
                }
            }
            if (!imuActive && accelerometer != null) {
                if (manager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_GAME, 0)) {
                    accelReg = true
                    imuActive = true
                }
            }
            if (hasActivityPermission()) {
                if (stepDetector != null) {
                    hwActive = manager.registerListener(this, stepDetector, SensorManager.SENSOR_DELAY_FASTEST, 0)
                } else if (stepCounter != null) {
                    hwActive = manager.registerListener(this, stepCounter, SensorManager.SENSOR_DELAY_FASTEST, 0)
                }
            }
            activeStepSource = when {
                hwActive && imuActive -> "hybrid"
                hwActive -> "hw_step"
                useDedicatedGravity -> "vertical_imu"
                imuActive -> "accel"
                else -> "none"
            }
        }

        if (compassRequested) {
            if (rotationVector != null) {
                manager.registerListener(this, rotationVector, SensorManager.SENSOR_DELAY_UI)
            } else {
                if (accelerometer != null && !accelReg) {
                    manager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_UI)
                }
                if (magnetometer != null) {
                    manager.registerListener(this, magnetometer, SensorManager.SENSOR_DELAY_UI)
                }
            }
        }

        if (baroRequested && pressureSensor != null) {
            refPressure = -1f
            smoothPressure = -1f
            manager.registerListener(this, pressureSensor, SensorManager.SENSOR_DELAY_NORMAL)
        }

        listener?.onSensorSourceChanged(activeStepSource)
    }

    private fun prune(q: ArrayDeque<Long>, now: Long, maxAgeMs: Long) {
        while (true) {
            val first = q.peekFirst() ?: break
            if ((now - first) > maxAgeMs) q.removeFirst() else break
        }
    }

    private fun onImuStepCandidate(now: Long) {
        prune(recentHwSteps, now, 1000L)
        if (recentHwSteps.isNotEmpty()) {
            recentHwSteps.removeFirst()
            return
        }
        lastAnyStepMs = now
        prune(recentImuSteps, now, 4500L)
        recentImuSteps.addLast(now)
        listener?.onStepDetected(1)
    }

    private fun onHwStepEvents(count: Int, now: Long) {
        if (count <= 0) return
        prune(recentImuSteps, now, 4500L)
        var toEmit = 0
        repeat(count) {
            if (recentImuSteps.isNotEmpty()) recentImuSteps.removeFirst() else toEmit++
        }
        if (toEmit > 0) {
            lastAnyStepMs = now
            prune(recentHwSteps, now, 1000L)
            repeat(toEmit) { recentHwSteps.addLast(now) }
            listener?.onStepDetected(toEmit)
        }
    }

    private fun processVerticalAccel(rawVert: Float, now: Long) {
        smoothVert = 0.62f * smoothVert + 0.38f * rawVert
        val peakMin: Float
        val valleyMax: Float
        val minSwing: Float
        when (sensitivity) {
            "high" -> { peakMin = 0.40f; valleyMax = -0.22f; minSwing = 0.75f }
            "low" -> { peakMin = 0.90f; valleyMax = -0.48f; minSwing = 1.55f }
            else -> { peakMin = 0.56f; valleyMax = -0.30f; minSwing = 1.02f }
        }
        if (!trackingPeak) {
            if (smoothVert >= peakMin) {
                trackingPeak = true
                peakVal = smoothVert
                peakMs = now
            }
        } else {
            if (smoothVert > peakVal) {
                peakVal = smoothVert
                peakMs = now
            } else if (now - peakMs > 780L) {
                trackingPeak = false
            } else if (smoothVert <= valleyMax) {
                val dt = now - peakMs
                val swing = peakVal - smoothVert
                trackingPeak = false
                if (dt >= 70L && swing >= minSwing && (now - lastAnyStepMs >= 260L)) {
                    onImuStepCandidate(now)
                }
            }
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        val now = System.currentTimeMillis()
        when (event.sensor.type) {
            Sensor.TYPE_STEP_DETECTOR -> {
                if (pedRequested && hwActive) onHwStepEvents(1, now)
            }
            Sensor.TYPE_STEP_COUNTER -> {
                if (pedRequested && hwActive) {
                    val v = event.values[0]
                    if (lastStepCounterVal < 0f) {
                        lastStepCounterVal = v
                    } else {
                        val delta = (v - lastStepCounterVal).roundToInt()
                        lastStepCounterVal = v
                        if (delta in 1..20) onHwStepEvents(delta, now)
                    }
                }
            }
            Sensor.TYPE_GRAVITY -> {
                if (pedRequested && useDedicatedGravity) {
                    gravVec[0] = event.values[0]
                    gravVec[1] = event.values[1]
                    gravVec[2] = event.values[2]
                    gravInit = true
                }
            }
            Sensor.TYPE_LINEAR_ACCELERATION -> {
                if (pedRequested && imuActive && useDedicatedGravity && gravInit) {
                    val gn = sqrt(gravVec[0] * gravVec[0] + gravVec[1] * gravVec[1] + gravVec[2] * gravVec[2])
                    if (gn > 1f) {
                        val vert = (event.values[0] * gravVec[0] + event.values[1] * gravVec[1] + event.values[2] * gravVec[2]) / gn
                        processVerticalAccel(vert, now)
                    }
                }
            }
            Sensor.TYPE_ACCELEROMETER -> {
                if (compassRequested && rotationVector == null) {
                    System.arraycopy(event.values, 0, lastAccel, 0, 3)
                    hasAccel = true
                    computeFallbackCompass(now)
                }
                if (pedRequested && imuActive && !useDedicatedGravity) {
                    val ax = event.values[0]
                    val ay = event.values[1]
                    val az = event.values[2]
                    if (!gravInit) {
                        gravVec[0] = ax; gravVec[1] = ay; gravVec[2] = az
                        gravInit = true
                        return
                    }
                    gravVec[0] = 0.92f * gravVec[0] + 0.08f * ax
                    gravVec[1] = 0.92f * gravVec[1] + 0.08f * ay
                    gravVec[2] = 0.92f * gravVec[2] + 0.08f * az
                    val lx = ax - gravVec[0]
                    val ly = ay - gravVec[1]
                    val lz = az - gravVec[2]
                    val gn = sqrt(gravVec[0] * gravVec[0] + gravVec[1] * gravVec[1] + gravVec[2] * gravVec[2])
                    if (gn > 1f) {
                        val vert = (lx * gravVec[0] + ly * gravVec[1] + lz * gravVec[2]) / gn
                        processVerticalAccel(vert, now)
                    }
                }
            }
            Sensor.TYPE_ROTATION_VECTOR -> {
                if (compassRequested) {
                    SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                    SensorManager.getOrientation(rotMatrix, orientationVals)
                    var deg = Math.toDegrees(orientationVals[0].toDouble()).toFloat()
                    if (deg < 0f) deg += 360f
                    emitCompass(deg, now)
                }
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                if (compassRequested && rotationVector == null) {
                    System.arraycopy(event.values, 0, lastMag, 0, 3)
                    hasMag = true
                    computeFallbackCompass(now)
                }
            }
            Sensor.TYPE_PRESSURE -> {
                if (baroRequested) {
                    val p = event.values[0]
                    if (p <= 0f) return
                    if (smoothPressure < 0f) {
                        smoothPressure = p
                        refPressure = p
                        return
                    }
                    smoothPressure = 0.85f * smoothPressure + 0.15f * p
                    val altDiff = SensorManager.getAltitude(SensorManager.PRESSURE_STANDARD_ATMOSPHERE, smoothPressure) -
                        SensorManager.getAltitude(SensorManager.PRESSURE_STANDARD_ATMOSPHERE, refPressure)
                    if (abs(altDiff) >= 2.9f && (now - lastFloorEventMs > 5000L)) {
                        val deltaFloors = if (altDiff > 0f) 1 else -1
                        refPressure = smoothPressure
                        lastFloorEventMs = now
                        listener?.onFloorShiftDetected(deltaFloors)
                    }
                }
            }
        }
    }

    private fun computeFallbackCompass(now: Long) {
        if (!hasAccel || !hasMag) return
        if (SensorManager.getRotationMatrix(rotMatrix, null, lastAccel, lastMag)) {
            SensorManager.getOrientation(rotMatrix, orientationVals)
            var deg = Math.toDegrees(orientationVals[0].toDouble()).toFloat()
            if (deg < 0f) deg += 360f
            emitCompass(deg, now)
        }
    }

    private fun emitCompass(deg: Float, now: Long) {
        smoothHeading = if (smoothHeading < 0f) {
            deg
        } else {
            val diff = ((deg - smoothHeading + 540f) % 360f) - 180f
            (smoothHeading + 0.28f * diff + 360f) % 360f
        }
        if (now - lastHeadingPushMs >= 180L) {
            lastHeadingPushMs = now
            listener?.onHeadingChanged(smoothHeading.roundToInt() % 360)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
