package com.wayinout.app

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.TotalCaptureResult
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.view.Surface
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Instant zero-preview Camera2 still capture.
 * Warms up AE/AF for a few frames (~250ms) off-screen, snaps a crisp JPEG, saves it natively,
 * and returns immediately without launching an external camera app or confirmation preview.
 */
class InstantCamera(private val activity: Activity, private val media: MediaHelper) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val busy = AtomicBoolean(false)

    @SuppressLint("MissingPermission")
    fun captureNow(
        onSuccess: (String) -> Unit,
        onFallback: () -> Unit
    ) {
        if (!busy.compareAndSet(false, true)) return

        val camMgr = activity.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
        if (camMgr == null) {
            busy.set(false)
            onFallback()
            return
        }

        val bgThread = HandlerThread("WayInOutInstantCam").apply { start() }
        val bgHandler = Handler(bgThread.looper)

        var camDevice: CameraDevice? = null
        var captureSession: CameraCaptureSession? = null
        var imageReader: ImageReader? = null
        var dummyTexture: SurfaceTexture? = null
        var dummySurface: Surface? = null
        val finished = AtomicBoolean(false)

        fun cleanup() {
            try { captureSession?.close() } catch (_: Exception) {}
            try { camDevice?.close() } catch (_: Exception) {}
            try { imageReader?.close() } catch (_: Exception) {}
            try { dummySurface?.release() } catch (_: Exception) {}
            try { dummyTexture?.release() } catch (_: Exception) {}
            try { bgThread.quitSafely() } catch (_: Exception) {}
            busy.set(false)
        }

        fun failOut() {
            if (!finished.compareAndSet(false, true)) return
            cleanup()
            mainHandler.post { onFallback() }
        }

        fun succeedOut(savedPath: String) {
            if (!finished.compareAndSet(false, true)) return
            cleanup()
            mainHandler.post { onSuccess(savedPath) }
        }

        // Safety timeout so camera never hangs on quirky OEM HALs
        mainHandler.postDelayed({
            if (!finished.get()) failOut()
        }, 4500L)

        bgHandler.post {
            try {
                val camId = chooseRearCamera(camMgr)
                if (camId == null) {
                    failOut()
                    return@post
                }
                val chars = camMgr.getCameraCharacteristics(camId)
                val sensorOrient = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
                val facing = chars.get(CameraCharacteristics.LENS_FACING) ?: CameraCharacteristics.LENS_FACING_BACK
                val jpegOrientation = computeJpegOrientation(sensorOrient, facing)

                val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                val jpegSizes = map?.getOutputSizes(ImageFormat.JPEG)
                val targetSize = jpegSizes
                    ?.filter { it.width in 640..1600 && it.height in 480..1200 }
                    ?.minByOrNull { kotlin.math.abs(it.width - 1280) + kotlin.math.abs(it.height - 960) }
                    ?: jpegSizes?.minByOrNull { kotlin.math.abs(it.width - 1280) }
                    ?: android.util.Size(1280, 960)

                imageReader = ImageReader.newInstance(targetSize.width, targetSize.height, ImageFormat.JPEG, 2)
                imageReader?.setOnImageAvailableListener({ reader ->
                    try {
                        val img = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
                        val buf = img.planes[0].buffer
                        val bytes = ByteArray(buf.remaining())
                        buf.get(bytes)
                        img.close()
                        val saved = media.storeJpegBytes(bytes)
                        if (saved != null) succeedOut(saved) else failOut()
                    } catch (_: Exception) {
                        failOut()
                    }
                }, bgHandler)

                dummyTexture = SurfaceTexture(0).apply { setDefaultBufferSize(320, 240) }
                dummySurface = Surface(dummyTexture)
                val jpegSurface = imageReader!!.surface

                camMgr.openCamera(camId, object : CameraDevice.StateCallback() {
                    override fun onOpened(camera: CameraDevice) {
                        camDevice = camera
                        try {
                            @Suppress("DEPRECATION")
                            camera.createCaptureSession(
                                listOf(dummySurface!!, jpegSurface),
                                object : CameraCaptureSession.StateCallback() {
                                    override fun onConfigured(session: CameraCaptureSession) {
                                        if (finished.get()) {
                                            cleanup()
                                            return
                                        }
                                        captureSession = session
                                        try {
                                            val previewReq = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                                                addTarget(dummySurface!!)
                                                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                                                set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                                                set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_AUTO)
                                            }.build()

                                            var warmupFrames = 0
                                            val snapped = AtomicBoolean(false)
                                            session.setRepeatingRequest(
                                                previewReq,
                                                object : CameraCaptureSession.CaptureCallback() {
                                                    override fun onCaptureCompleted(
                                                        s: CameraCaptureSession,
                                                        r: CaptureRequest,
                                                        res: TotalCaptureResult
                                                    ) {
                                                        warmupFrames++
                                                        // Wait 5 preview frames (~180-250ms) for clean AE/AWB exposure
                                                        if (warmupFrames >= 5 && snapped.compareAndSet(false, true)) {
                                                            try {
                                                                s.stopRepeating()
                                                                val still = camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                                                                    addTarget(jpegSurface)
                                                                    set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                                                                    set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                                                                    set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_AUTO)
                                                                    set(CaptureRequest.JPEG_ORIENTATION, jpegOrientation)
                                                                    set(CaptureRequest.JPEG_QUALITY, 84.toByte())
                                                                }.build()
                                                                s.capture(still, null, bgHandler)
                                                            } catch (_: Exception) {
                                                                failOut()
                                                            }
                                                        }
                                                    }
                                                },
                                                bgHandler
                                            )
                                        } catch (_: Exception) {
                                            failOut()
                                        }
                                    }

                                    override fun onConfigureFailed(session: CameraCaptureSession) {
                                        failOut()
                                    }
                                },
                                bgHandler
                            )
                        } catch (_: Exception) {
                            failOut()
                        }
                    }

                    override fun onDisconnected(camera: CameraDevice) {
                        failOut()
                    }

                    override fun onError(camera: CameraDevice, error: Int) {
                        failOut()
                    }
                }, bgHandler)
            } catch (_: Exception) {
                failOut()
            }
        }
    }

    private fun chooseRearCamera(camMgr: CameraManager): String? {
        val ids = camMgr.cameraIdList
        for (id in ids) {
            val c = camMgr.getCameraCharacteristics(id)
            if (c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK) {
                return id
            }
        }
        return ids.firstOrNull()
    }

    private fun computeJpegOrientation(sensorOrientation: Int, facing: Int): Int {
        @Suppress("DEPRECATION")
        val rot = activity.windowManager?.defaultDisplay?.rotation ?: Surface.ROTATION_0
        val deviceDeg = when (rot) {
            Surface.ROTATION_90 -> 90
            Surface.ROTATION_180 -> 180
            Surface.ROTATION_270 -> 270
            else -> 0
        }
        return if (facing == CameraCharacteristics.LENS_FACING_FRONT) {
            (sensorOrientation + deviceDeg) % 360
        } else {
            (sensorOrientation - deviceDeg + 360) % 360
        }
    }
}
