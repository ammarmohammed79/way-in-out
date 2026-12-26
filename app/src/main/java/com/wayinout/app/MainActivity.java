package com.wayinout.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Matrix;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.media.ExifInterface;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.MediaStore;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.util.Base64;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Locale;

public class MainActivity extends Activity implements SensorEventListener {

    private static final int FILE_CHOOSER_REQUEST_CODE = 1001;
    private static final int CAMERA_CAPTURE_REQUEST_CODE = 1002;
    private static final int SPEECH_REQUEST_CODE = 1003;
    private static final int BACKUP_SAVE_REQUEST_CODE = 1004;
    private static final int PERM_ACTIVITY_REQ = 2001;
    private static final int PERM_AUDIO_REQ = 2002;
    private static final int PERM_NOTIF_REQ = 2003;

    private static final String CAPTURE_FILENAME = "wayinout_snap.jpg";
    private static final String VOICE_FILENAME = "wayinout_voice.m4a";
    private static final String NOTIF_CHANNEL_ID = "wayinout_nav";
    private static final int NOTIF_ID = 4041;

    private FrameLayout rootLayout;
    private WebView webView;
    private ValueCallback<Uri[]> filePathCallback;
    private TextToSpeech textToSpeech;
    private boolean ttsReady = false;
    private String currentLang = "en";

    private String pendingCameraSlot = "step";
    private String pendingBackupJson = null;
    private boolean pendingStartVoiceAfterPerm = false;
    private boolean askedActivityPerm = false;
    private String pendingNotifTitle = null;
    private String pendingNotifBody = null;

    // MediaRecorder for offline Voice Notes
    private MediaRecorder mediaRecorder;
    private boolean isRecordingAudio = false;

    // Multi-Sensor Fusion (Hybrid Steps + Compass + Barometer)
    private SensorManager sensorManager;
    private Sensor stepDetectorSensor;
    private Sensor stepCounterSensor;
    private Sensor gravitySensor;
    private Sensor linearAccelSensor;
    private Sensor accelerometerSensor;
    private Sensor rotationVectorSensor;
    private Sensor magnetometerSensor;
    private Sensor pressureSensor;

    private boolean pedometerRequested = false;
    private boolean compassRequested = false;
    private boolean barometerRequested = false;
    private String activeStepSource = "none";
    private String stepSensitivity = "normal"; // "high" | "normal" | "low"

    // Gravity-Projected Vertical IMU Step Filter + Hardware Step Reconciliation
    private final float[] gravVec = new float[]{0f, 0f, 9.81f};
    private boolean gravInit = false;
    private boolean useDedicatedGravity = false;
    private boolean imuPedometerActive = false;
    private boolean hwPedometerActive = false;
    private float lastStepCounterVal = -1f;
    private float smoothVert = 0f;
    private float peakVal = 0f;
    private long peakMs = 0L;
    private boolean trackingPeak = false;
    private long lastAnyStepMs = 0L;
    private final ArrayDeque<Long> recentImuSteps = new ArrayDeque<>();
    private final ArrayDeque<Long> recentHwSteps = new ArrayDeque<>();

    // Compass smoothing
    private final float[] rotMatrix = new float[9];
    private final float[] orientationVals = new float[3];
    private final float[] lastAccel = new float[3];
    private final float[] lastMag = new float[3];
    private boolean hasAccel = false;
    private boolean hasMag = false;
    private float smoothHeading = -1f;
    private long lastHeadingPushMs = 0L;

    // Barometer floor detection (~2.9m per building floor)
    private float refPressureHpa = -1f;
    private float smoothPressureHpa = -1f;
    private long lastFloorEventMs = 0L;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        rootLayout = new FrameLayout(this);
        boolean dark = isNightMode();
        rootLayout.setBackgroundColor(dark ? Color.parseColor("#121110") : Color.parseColor("#FBF8F6"));

        webView = new WebView(this);
        webView.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        webView.setBackgroundColor(dark ? Color.parseColor("#121110") : Color.parseColor("#FBF8F6"));

        rootLayout.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                    v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                } else {
                    v.setPadding(
                            insets.getSystemWindowInsetLeft(),
                            insets.getSystemWindowInsetTop(),
                            insets.getSystemWindowInsetRight(),
                            insets.getSystemWindowInsetBottom()
                    );
                }
                return insets;
            }
        });

        rootLayout.addView(webView);
        setContentView(rootLayout);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setAllowFileAccessFromFileURLs(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setSupportZoom(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);

        webView.setWebViewClient(new WebViewClient());
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(
                    WebView view,
                    ValueCallback<Uri[]> callback,
                    FileChooserParams fileChooserParams
            ) {
                if (filePathCallback != null) {
                    filePathCallback.onReceiveValue(null);
                }
                filePathCallback = callback;

                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                String[] acceptTypes = fileChooserParams != null ? fileChooserParams.getAcceptTypes() : null;
                boolean wantsJson = false;
                if (acceptTypes != null) {
                    for (String a : acceptTypes) {
                        if (a != null && a.toLowerCase(Locale.US).contains("json")) {
                            wantsJson = true;
                            break;
                        }
                    }
                }
                if (!wantsJson && acceptTypes != null && acceptTypes.length > 0 && acceptTypes[0] != null && !acceptTypes[0].isEmpty()) {
                    intent.setType(acceptTypes[0]);
                } else {
                    intent.setType("*/*");
                }
                try {
                    startActivityForResult(Intent.createChooser(intent, "Select file"), FILE_CHOOSER_REQUEST_CODE);
                } catch (Exception e) {
                    filePathCallback = null;
                    return false;
                }
                return true;
            }
        });

        textToSpeech = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
            @Override
            public void onInit(int status) {
                if (status == TextToSpeech.SUCCESS) {
                    applyTtsLocale(currentLang);
                }
            }
        });

        sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (sensorManager != null) {
            stepDetectorSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR);
            stepCounterSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
            gravitySensor = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY);
            linearAccelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION);
            accelerometerSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            rotationVectorSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
            magnetometerSensor = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
            pressureSensor = sensorManager.getDefaultSensor(Sensor.TYPE_PRESSURE);
        }

        createNotificationChannel();
        webView.addJavascriptInterface(new AndroidBridge(), "AndroidBridge");
        webView.loadUrl("file:///android_asset/www/index.html");
    }

    private void applyTtsLocale(String lang) {
        currentLang = "ar".equals(lang) ? "ar" : "en";
        if (textToSpeech == null) return;
        Locale loc = "ar".equals(currentLang) ? new Locale("ar") : Locale.US;
        int res = textToSpeech.setLanguage(loc);
        ttsReady = (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED);
        if (!ttsReady && "ar".equals(currentLang)) {
            res = textToSpeech.setLanguage(new Locale("ar", "SA"));
            ttsReady = (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED);
        }
    }

    private boolean isNightMode() {
        int uiMode = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return uiMode == Configuration.UI_MODE_NIGHT_YES;
    }

    // ==========================================================
    // SENSORS REGISTRATION & HYBRID STEP FUSION
    // ==========================================================
    private boolean hasActivityPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return true;
        return checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED;
    }

    private void resetStepFilterState() {
        gravInit = false;
        smoothVert = 0f;
        peakVal = 0f;
        peakMs = 0L;
        trackingPeak = false;
        lastStepCounterVal = -1f;
        recentImuSteps.clear();
        recentHwSteps.clear();
    }

    private void refreshSensors() {
        if (sensorManager == null) return;
        sensorManager.unregisterListener(this);
        activeStepSource = "none";
        imuPedometerActive = false;
        hwPedometerActive = false;
        useDedicatedGravity = false;
        boolean accelRegistered = false;

        if (pedometerRequested) {
            resetStepFilterState();

            // 1. Always arm Gravity-Projected Vertical IMU for instant step #1 response
            if (gravitySensor != null && linearAccelSensor != null) {
                boolean gOk = sensorManager.registerListener(this, gravitySensor, SensorManager.SENSOR_DELAY_GAME, 0);
                boolean lOk = sensorManager.registerListener(this, linearAccelSensor, SensorManager.SENSOR_DELAY_GAME, 0);
                if (gOk && lOk) {
                    useDedicatedGravity = true;
                    imuPedometerActive = true;
                }
            }
            if (!imuPedometerActive && accelerometerSensor != null) {
                if (sensorManager.registerListener(this, accelerometerSensor, SensorManager.SENSOR_DELAY_GAME, 0)) {
                    accelRegistered = true;
                    imuPedometerActive = true;
                }
            }

            // 2. Also fuse Hardware Step Detector (or Step Counter) with zero batch latency when permitted
            if (hasActivityPermission()) {
                if (stepDetectorSensor != null) {
                    hwPedometerActive = sensorManager.registerListener(this, stepDetectorSensor, SensorManager.SENSOR_DELAY_FASTEST, 0);
                } else if (stepCounterSensor != null) {
                    hwPedometerActive = sensorManager.registerListener(this, stepCounterSensor, SensorManager.SENSOR_DELAY_FASTEST, 0);
                }
            }

            if (hwPedometerActive && imuPedometerActive) {
                activeStepSource = "hybrid";
            } else if (hwPedometerActive) {
                activeStepSource = "hw_step";
            } else if (useDedicatedGravity) {
                activeStepSource = "vertical_imu";
            } else if (imuPedometerActive) {
                activeStepSource = "accel";
            }
        }

        if (compassRequested) {
            if (rotationVectorSensor != null) {
                sensorManager.registerListener(this, rotationVectorSensor, SensorManager.SENSOR_DELAY_UI);
            } else {
                if (accelerometerSensor != null && !accelRegistered) {
                    sensorManager.registerListener(this, accelerometerSensor, SensorManager.SENSOR_DELAY_UI);
                }
                if (magnetometerSensor != null) {
                    sensorManager.registerListener(this, magnetometerSensor, SensorManager.SENSOR_DELAY_UI);
                }
            }
        }

        if (barometerRequested && pressureSensor != null) {
            refPressureHpa = -1f;
            smoothPressureHpa = -1f;
            sensorManager.registerListener(this, pressureSensor, SensorManager.SENSOR_DELAY_NORMAL);
        }

        pushSensorInfo();
    }

    private void pushSensorInfo() {
        final String js = "window.onNativeSensorStatus && window.onNativeSensorStatus({"
                + "stepSource:'" + activeStepSource + "',"
                + "sensitivity:'" + stepSensitivity + "',"
                + "hasHwStep:" + (stepDetectorSensor != null || stepCounterSensor != null) + ","
                + "hasCompass:" + (rotationVectorSensor != null || magnetometerSensor != null) + ","
                + "hasBarometer:" + (pressureSensor != null)
                + "});";
        evalJs(js);
    }

    private void pruneOldTimestamps(ArrayDeque<Long> q, long now, long maxAgeMs) {
        while (!q.isEmpty() && (now - q.peekFirst()) > maxAgeMs) {
            q.removeFirst();
        }
    }

    private void onImuStepCandidate(long now) {
        pruneOldTimestamps(recentHwSteps, now, 1000L);
        if (!recentHwSteps.isEmpty()) {
            // Hardware step sensor already emitted this step just before the IMU valley finished
            recentHwSteps.removeFirst();
            return;
        }
        lastAnyStepMs = now;
        pruneOldTimestamps(recentImuSteps, now, 4500L);
        recentImuSteps.addLast(now);
        emitStep(1);
    }

    private void onHwStepEvents(int count, long now) {
        if (count <= 0) return;
        pruneOldTimestamps(recentImuSteps, now, 4500L);
        int toEmit = 0;
        for (int i = 0; i < count; i++) {
            if (!recentImuSteps.isEmpty()) {
                // Reconcile against IMU step already displayed immediately to the user
                recentImuSteps.removeFirst();
            } else {
                toEmit++;
            }
        }
        if (toEmit > 0) {
            lastAnyStepMs = now;
            pruneOldTimestamps(recentHwSteps, now, 1000L);
            for (int i = 0; i < toEmit; i++) {
                recentHwSteps.addLast(now);
            }
            emitStep(toEmit);
        }
    }

    private void processVerticalAccel(float rawVert, long now) {
        // Low-pass smooth (~5 Hz at 50 Hz sample rate) to remove screen-tap spikes while keeping 1-3 Hz gait wave
        smoothVert = 0.62f * smoothVert + 0.38f * rawVert;

        final float peakMin;
        final float valleyMax;
        final float minSwing;
        if ("high".equals(stepSensitivity)) {
            peakMin = 0.40f;
            valleyMax = -0.22f;
            minSwing = 0.75f;
        } else if ("low".equals(stepSensitivity)) {
            peakMin = 0.90f;
            valleyMax = -0.48f;
            minSwing = 1.55f;
        } else {
            peakMin = 0.56f;
            valleyMax = -0.30f;
            minSwing = 1.02f;
        }

        if (!trackingPeak) {
            if (smoothVert >= peakMin) {
                trackingPeak = true;
                peakVal = smoothVert;
                peakMs = now;
            }
        } else {
            if (smoothVert > peakVal) {
                peakVal = smoothVert;
                peakMs = now;
            } else if (now - peakMs > 780L) {
                // Discard stale bump without a walking valley
                trackingPeak = false;
            } else if (smoothVert <= valleyMax) {
                long dt = now - peakMs;
                float swing = peakVal - smoothVert;
                trackingPeak = false;
                if (dt >= 70L && swing >= minSwing && (now - lastAnyStepMs >= 260L)) {
                    onImuStepCandidate(now);
                }
            }
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        int type = event.sensor.getType();
        long now = System.currentTimeMillis();

        // 1. Hardware Step Detector / Step Counter (fused & reconciled with Vertical IMU)
        if (type == Sensor.TYPE_STEP_DETECTOR && pedometerRequested && hwPedometerActive) {
            onHwStepEvents(1, now);
            return;
        }
        if (type == Sensor.TYPE_STEP_COUNTER && pedometerRequested && hwPedometerActive) {
            float v = event.values[0];
            if (lastStepCounterVal < 0f) {
                lastStepCounterVal = v;
            } else {
                int delta = Math.round(v - lastStepCounterVal);
                lastStepCounterVal = v;
                if (delta > 0 && delta <= 20) {
                    onHwStepEvents(delta, now);
                }
            }
            return;
        }

        // 2. Gravity-Projected Vertical IMU (gyro-stabilized Gravity + Linear Acceleration)
        if (type == Sensor.TYPE_GRAVITY && pedometerRequested && useDedicatedGravity) {
            gravVec[0] = event.values[0];
            gravVec[1] = event.values[1];
            gravVec[2] = event.values[2];
            gravInit = true;
            return;
        }

        if (type == Sensor.TYPE_LINEAR_ACCELERATION && pedometerRequested && imuPedometerActive && useDedicatedGravity) {
            if (!gravInit) return;
            float gNorm = (float) Math.sqrt(gravVec[0] * gravVec[0] + gravVec[1] * gravVec[1] + gravVec[2] * gravVec[2]);
            if (gNorm < 1f) return;
            float vert = (event.values[0] * gravVec[0] + event.values[1] * gravVec[1] + event.values[2] * gravVec[2]) / gNorm;
            processVerticalAccel(vert, now);
            return;
        }

        // 3. 3D Gravity-Separated Accelerometer (works on 100% of Android devices + fallback compass)
        if (type == Sensor.TYPE_ACCELEROMETER) {
            if (compassRequested && rotationVectorSensor == null) {
                System.arraycopy(event.values, 0, lastAccel, 0, 3);
                hasAccel = true;
                computeFallbackCompass(now);
            }
            if (pedometerRequested && imuPedometerActive && !useDedicatedGravity) {
                float ax = event.values[0], ay = event.values[1], az = event.values[2];
                if (!gravInit) {
                    gravVec[0] = ax;
                    gravVec[1] = ay;
                    gravVec[2] = az;
                    gravInit = true;
                    return;
                }
                gravVec[0] = 0.92f * gravVec[0] + 0.08f * ax;
                gravVec[1] = 0.92f * gravVec[1] + 0.08f * ay;
                gravVec[2] = 0.92f * gravVec[2] + 0.08f * az;
                float lx = ax - gravVec[0], ly = ay - gravVec[1], lz = az - gravVec[2];
                float gNorm = (float) Math.sqrt(gravVec[0] * gravVec[0] + gravVec[1] * gravVec[1] + gravVec[2] * gravVec[2]);
                if (gNorm > 1f) {
                    float vert = (lx * gravVec[0] + ly * gravVec[1] + lz * gravVec[2]) / gNorm;
                    processVerticalAccel(vert, now);
                }
            }
            return;
        }

        // 4. Compass via Rotation Vector
        if (type == Sensor.TYPE_ROTATION_VECTOR && compassRequested) {
            SensorManager.getRotationMatrixFromVector(rotMatrix, event.values);
            SensorManager.getOrientation(rotMatrix, orientationVals);
            float deg = (float) Math.toDegrees(orientationVals[0]);
            if (deg < 0f) deg += 360f;
            emitCompass(deg, now);
            return;
        }

        if (type == Sensor.TYPE_MAGNETIC_FIELD && compassRequested && rotationVectorSensor == null) {
            System.arraycopy(event.values, 0, lastMag, 0, 3);
            hasMag = true;
            computeFallbackCompass(now);
            return;
        }

        // 5. Barometer Floor Change Detector
        if (type == Sensor.TYPE_PRESSURE && barometerRequested) {
            float p = event.values[0];
            if (p <= 0f) return;
            if (smoothPressureHpa < 0f) {
                smoothPressureHpa = p;
                refPressureHpa = p;
                return;
            }
            smoothPressureHpa = 0.85f * smoothPressureHpa + 0.15f * p;
            float altDiff = SensorManager.getAltitude(SensorManager.PRESSURE_STANDARD_ATMOSPHERE, smoothPressureHpa)
                    - SensorManager.getAltitude(SensorManager.PRESSURE_STANDARD_ATMOSPHERE, refPressureHpa);
            if (Math.abs(altDiff) >= 2.9f && (now - lastFloorEventMs > 5000L)) {
                final int deltaFloors = altDiff > 0 ? 1 : -1;
                refPressureHpa = smoothPressureHpa;
                lastFloorEventMs = now;
                evalJs("window.onNativeFloorShift && window.onNativeFloorShift(" + deltaFloors + ");");
            }
        }
    }

    private void computeFallbackCompass(long now) {
        if (!hasAccel || !hasMag) return;
        if (SensorManager.getRotationMatrix(rotMatrix, null, lastAccel, lastMag)) {
            SensorManager.getOrientation(rotMatrix, orientationVals);
            float deg = (float) Math.toDegrees(orientationVals[0]);
            if (deg < 0f) deg += 360f;
            emitCompass(deg, now);
        }
    }

    private void emitCompass(float deg, long now) {
        if (smoothHeading < 0f) {
            smoothHeading = deg;
        } else {
            float diff = ((deg - smoothHeading + 540f) % 360f) - 180f;
            smoothHeading = (smoothHeading + 0.28f * diff + 360f) % 360f;
        }
        if (now - lastHeadingPushMs >= 180L) {
            lastHeadingPushMs = now;
            final int rounded = Math.round(smoothHeading) % 360;
            evalJs("window.onNativeHeading && window.onNativeHeading(" + rounded + ");");
        }
    }

    private void emitStep(final int delta) {
        evalJs("window.onNativeStep && window.onNativeStep(" + delta + ");");
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    // ==========================================================
    // QUICK CAMERA CAPTURE
    // ==========================================================
    private void launchQuickCamera(String slot) {
        pendingCameraSlot = (slot != null && !slot.isEmpty()) ? slot : "step";
        try {
            File outFile = CameraFileProvider.getCaptureFile(this, CAPTURE_FILENAME);
            if (outFile.exists()) outFile.delete();
            Uri photoUri = CameraFileProvider.getCaptureUri(CAPTURE_FILENAME);
            Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            intent.putExtra(MediaStore.EXTRA_OUTPUT, photoUri);
            intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
                intent.setClipData(ClipData.newRawUri("photo", photoUri));
            }
            startActivityForResult(intent, CAMERA_CAPTURE_REQUEST_CODE);
        } catch (Exception e) {
            deliverPhotoResult(pendingCameraSlot, "");
        }
    }

    private void handleCapturedPhoto(Intent data) {
        Bitmap bmp = null;
        try {
            File outFile = CameraFileProvider.getCaptureFile(this, CAPTURE_FILENAME);
            if (outFile.exists() && outFile.length() > 0) {
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(outFile.getAbsolutePath(), bounds);

                int sample = 1;
                int maxDim = Math.max(bounds.outWidth, bounds.outHeight);
                while (maxDim / sample > 1280) sample *= 2;
                BitmapFactory.Options decodeOpts = new BitmapFactory.Options();
                decodeOpts.inSampleSize = sample;
                bmp = BitmapFactory.decodeFile(outFile.getAbsolutePath(), decodeOpts);
                if (bmp != null) bmp = applyExifOrientation(bmp, outFile.getAbsolutePath());
                outFile.delete();
            } else if (data != null && data.getExtras() != null) {
                Object extra = data.getExtras().get("data");
                if (extra instanceof Bitmap) bmp = (Bitmap) extra;
            }

            if (bmp != null) {
                int maxW = 640;
                if (bmp.getWidth() > maxW) {
                    int newH = Math.max(1, Math.round((float) bmp.getHeight() * maxW / bmp.getWidth()));
                    Bitmap scaled = Bitmap.createScaledBitmap(bmp, maxW, newH, true);
                    if (scaled != bmp) { bmp.recycle(); bmp = scaled; }
                }
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                bmp.compress(Bitmap.CompressFormat.JPEG, 76, baos);
                bmp.recycle();
                String dataUri = "data:image/jpeg;base64," + Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP);
                deliverPhotoResult(pendingCameraSlot, dataUri);
                return;
            }
        } catch (Exception ignored) {
        }
        deliverPhotoResult(pendingCameraSlot, "");
    }

    private Bitmap applyExifOrientation(Bitmap bmp, String path) {
        try {
            ExifInterface exif = new ExifInterface(path);
            int o = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            int deg = (o == ExifInterface.ORIENTATION_ROTATE_90) ? 90 : (o == ExifInterface.ORIENTATION_ROTATE_180 ? 180 : (o == ExifInterface.ORIENTATION_ROTATE_270 ? 270 : 0));
            if (deg != 0) {
                Matrix m = new Matrix();
                m.postRotate(deg);
                Bitmap rot = Bitmap.createBitmap(bmp, 0, 0, bmp.getWidth(), bmp.getHeight(), m, true);
                if (rot != bmp) { bmp.recycle(); return rot; }
            }
        } catch (Exception ignored) {
        }
        return bmp;
    }

    private void deliverPhotoResult(final String slot, final String dataUri) {
        final String safeSlot = slot.replace("'", "");
        evalJs("window.onNativePhotoCaptured && window.onNativePhotoCaptured('" + safeSlot + "', '" + dataUri + "');");
    }

    // ==========================================================
    // VOICE NOTE RECORDER (SAVES AUDIO) + SPEECH-TO-TEXT
    // ==========================================================
    private void startVoiceRecordingInternal() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pendingStartVoiceAfterPerm = true;
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, PERM_AUDIO_REQ);
            return;
        }
        try {
            stopVoiceRecordingInternal(false);
            File outFile = new File(getCacheDir(), VOICE_FILENAME);
            if (outFile.exists()) outFile.delete();
            mediaRecorder = new MediaRecorder();
            mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            mediaRecorder.setAudioSamplingRate(16000);
            mediaRecorder.setAudioEncodingBitRate(24000);
            mediaRecorder.setMaxDuration(30000);
            mediaRecorder.setOutputFile(outFile.getAbsolutePath());
            mediaRecorder.prepare();
            mediaRecorder.start();
            isRecordingAudio = true;
            evalJs("window.onNativeAudioState && window.onNativeAudioState(true);");
        } catch (Exception e) {
            isRecordingAudio = false;
            evalJs("window.onNativeAudioState && window.onNativeAudioState(false);");
        }
    }

    private void stopVoiceRecordingInternal(boolean deliver) {
        if (mediaRecorder != null) {
            try {
                if (isRecordingAudio) mediaRecorder.stop();
            } catch (Exception ignored) {
            }
            try { mediaRecorder.release(); } catch (Exception ignored) {}
            mediaRecorder = null;
        }
        boolean wasRecording = isRecordingAudio;
        isRecordingAudio = false;
        evalJs("window.onNativeAudioState && window.onNativeAudioState(false);");

        if (deliver && wasRecording) {
            File outFile = new File(getCacheDir(), VOICE_FILENAME);
            if (outFile.exists() && outFile.length() > 0 && outFile.length() < 350000) {
                try (FileInputStream fis = new FileInputStream(outFile)) {
                    byte[] bytes = readAllBytes(fis);
                    String b64 = Base64.encodeToString(bytes, Base64.NO_WRAP);
                    evalJs("window.onNativeAudioRecorded && window.onNativeAudioRecorded('data:audio/mp4;base64," + b64 + "');");
                } catch (Exception ignored) {
                }
            }
            if (outFile.exists()) outFile.delete();
        }
    }

    private void launchSpeechToText(String lang) {
        try {
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            String localeStr = "ar".equals(lang) ? "ar-IQ" : "en-US";
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeStr);
            intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "ar".equals(lang) ? "تحدّث لتسجيل الملاحظة..." : "Speak your landmark note...");
            // Request audio capture alongside transcript when supported by the OEM recognizer
            intent.putExtra("android.speech.extra.GET_AUDIO", true);
            intent.putExtra("android.speech.extra.GET_AUDIO_FORMAT", "audio/AMR");
            startActivityForResult(intent, SPEECH_REQUEST_CODE);
        } catch (Exception e) {
            evalJs("window.onNativeSpeechText && window.onNativeSpeechText('');");
        }
    }

    private byte[] readAllBytes(InputStream is) throws Exception {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[4096];
        int n;
        while ((n = is.read(chunk)) != -1) {
            buffer.write(chunk, 0, n);
        }
        return buffer.toByteArray();
    }

    // ==========================================================
    // LIVE NOTIFICATION & HAPTICS
    // ==========================================================
    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) {
                NotificationChannel ch = new NotificationChannel(
                        NOTIF_CHANNEL_ID,
                        "Active Route Guidance",
                        NotificationManager.IMPORTANCE_LOW
                );
                ch.setDescription("Shows your current indoor step while walking");
                ch.setShowBadge(false);
                nm.createNotificationChannel(ch);
            }
        }
    }

    private void showLiveNotification(String title, String body) {
        if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            pendingNotifTitle = title;
            pendingNotifBody = body;
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, PERM_NOTIF_REQ);
            return;
        }
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm == null) return;
            Intent launch = new Intent(this, MainActivity.class);
            launch.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            int piFlags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                piFlags |= PendingIntent.FLAG_IMMUTABLE;
            }
            PendingIntent pi = PendingIntent.getActivity(this, 0, launch, piFlags);

            Notification.Builder builder = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                    ? new Notification.Builder(this, NOTIF_CHANNEL_ID)
                    : new Notification.Builder(this);

            Notification notif = builder
                    .setContentTitle(title != null ? title : "Way In Out")
                    .setContentText(body != null ? body : "")
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .setContentIntent(pi)
                    .build();
            nm.notify(NOTIF_ID, notif);
        } catch (Exception ignored) {
        }
    }

    private void cancelLiveNotification() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(NOTIF_ID);
        } catch (Exception ignored) {
        }
    }

    private void triggerVibration(String kind) {
        try {
            Vibrator v = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (v == null || !v.hasVibrator()) return;
            if ("turn".equals(kind)) {
                long[] pattern = new long[]{0, 120, 80, 160};
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v.vibrate(VibrationEffect.createWaveform(pattern, -1));
                } else {
                    v.vibrate(pattern, -1);
                }
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v.vibrate(VibrationEffect.createOneShot(28, VibrationEffect.DEFAULT_AMPLITUDE));
                } else {
                    v.vibrate(28);
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void evalJs(final String script) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (webView != null) {
                    webView.evaluateJavascript(script, null);
                }
            }
        });
    }

    private String escapeJsSingle(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("'", "\\'").replace("\n", " ").replace("\r", " ");
    }

    // ==========================================================
    // ACTIVITY & PERMISSION CALLBACKS
    // ==========================================================
    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode == PERM_ACTIVITY_REQ) {
            refreshSensors();
            return;
        }
        if (requestCode == PERM_AUDIO_REQ) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED && pendingStartVoiceAfterPerm) {
                pendingStartVoiceAfterPerm = false;
                startVoiceRecordingInternal();
            } else {
                pendingStartVoiceAfterPerm = false;
                evalJs("window.onNativeAudioState && window.onNativeAudioState(false);");
            }
            return;
        }
        if (requestCode == PERM_NOTIF_REQ) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED && pendingNotifTitle != null) {
                showLiveNotification(pendingNotifTitle, pendingNotifBody);
            }
            pendingNotifTitle = null;
            pendingNotifBody = null;
            return;
        }
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == CAMERA_CAPTURE_REQUEST_CODE) {
            if (resultCode == RESULT_OK) handleCapturedPhoto(data);
            else deliverPhotoResult(pendingCameraSlot, "");
            return;
        }
        if (requestCode == SPEECH_REQUEST_CODE) {
            if (resultCode == RESULT_OK && data != null) {
                ArrayList<String> matches = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                String text = (matches != null && !matches.isEmpty()) ? matches.get(0) : "";
                evalJs("window.onNativeSpeechText && window.onNativeSpeechText('" + escapeJsSingle(text) + "');");
                // Also attach OEM speech audio if returned
                Uri audioUri = data.getData();
                if (audioUri != null) {
                    try (InputStream is = getContentResolver().openInputStream(audioUri)) {
                        if (is != null) {
                            byte[] bytes = readAllBytes(is);
                            if (bytes.length > 0 && bytes.length < 350000) {
                                String b64 = Base64.encodeToString(bytes, Base64.NO_WRAP);
                                evalJs("window.onNativeAudioRecorded && window.onNativeAudioRecorded('data:audio/amr;base64," + b64 + "');");
                            }
                        }
                    } catch (Exception ignored) {
                    }
                }
            }
            return;
        }
        if (requestCode == BACKUP_SAVE_REQUEST_CODE) {
            boolean saved = false;
            if (resultCode == RESULT_OK && data != null && data.getData() != null && pendingBackupJson != null) {
                try (OutputStream os = getContentResolver().openOutputStream(data.getData())) {
                    if (os != null) {
                        os.write(pendingBackupJson.getBytes(StandardCharsets.UTF_8));
                        os.flush();
                        saved = true;
                    }
                } catch (Exception ignored) {
                }
            }
            pendingBackupJson = null;
            evalJs("window.onNativeBackupSaved && window.onNativeBackupSaved(" + saved + ");");
            return;
        }
        if (requestCode == FILE_CHOOSER_REQUEST_CODE) {
            if (filePathCallback != null) {
                Uri[] results = null;
                if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                    results = new Uri[]{data.getData()};
                }
                filePathCallback.onReceiveValue(results);
                filePathCallback = null;
            }
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    private void saveBackupToDevice(String filename, String json) {
        try {
            pendingBackupJson = json != null ? json : "[]";
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/json");
            intent.putExtra(Intent.EXTRA_TITLE, (filename != null && !filename.isEmpty()) ? filename : "way-in-out-backup.json");
            startActivityForResult(intent, BACKUP_SAVE_REQUEST_CODE);
        } catch (Exception e) {
            pendingBackupJson = null;
            evalJs("window.onNativeBackupSaved && window.onNativeBackupSaved(false);");
        }
    }

    private void shareBackupFileInternal(String filename, String json) {
        try {
            String safeName = (filename != null && filename.endsWith(".json")) ? filename : "way-in-out-backup.json";
            File outFile = CameraFileProvider.getCaptureFile(this, safeName);
            try (FileOutputStream fos = new FileOutputStream(outFile)) {
                fos.write((json != null ? json : "[]").getBytes(StandardCharsets.UTF_8));
                fos.flush();
            }
            Uri uri = CameraFileProvider.getCaptureUri(safeName);
            Intent sendIntent = new Intent(Intent.ACTION_SEND);
            sendIntent.setType("application/json");
            sendIntent.putExtra(Intent.EXTRA_SUBJECT, "Way In Out Backup");
            sendIntent.putExtra(Intent.EXTRA_STREAM, uri);
            sendIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            sendIntent.setClipData(ClipData.newRawUri("backup", uri));
            startActivity(Intent.createChooser(sendIntent, "Share Backup"));
        } catch (Exception e) {
            evalJs("window.onNativeBackupSaved && window.onNativeBackupSaved(false);");
        }
    }

    private void applySystemBarTheme(boolean dark, String bgHex) {
        try {
            int color = Color.parseColor((bgHex != null && bgHex.startsWith("#")) ? bgHex : (dark ? "#121110" : "#FBF8F6"));
            if (rootLayout != null) rootLayout.setBackgroundColor(color);
            if (webView != null) webView.setBackgroundColor(color);
            getWindow().setStatusBarColor(color);
            getWindow().setNavigationBarColor(color);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowInsetsController ctrl = getWindow().getInsetsController();
                if (ctrl != null) {
                    int flags = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                    ctrl.setSystemBarsAppearance(dark ? 0 : flags, flags);
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                View decor = getWindow().getDecorView();
                int vis = decor.getSystemUiVisibility();
                if (dark) vis &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                else vis |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                decor.setSystemUiVisibility(vis);
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (sensorManager != null) sensorManager.unregisterListener(this);
        if (isRecordingAudio) stopVoiceRecordingInternal(true);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (pedometerRequested || compassRequested || barometerRequested) {
            refreshSensors();
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        pedometerRequested = false;
        compassRequested = false;
        barometerRequested = false;
        if (sensorManager != null) sensorManager.unregisterListener(this);
        stopVoiceRecordingInternal(false);
        cancelLiveNotification();
        if (textToSpeech != null) { textToSpeech.stop(); textToSpeech.shutdown(); }
        if (webView != null) webView.destroy();
        super.onDestroy();
    }

    // ==========================================================
    // JAVASCRIPT BRIDGE
    // ==========================================================
    private class AndroidBridge {
        @JavascriptInterface
        public void takePhoto(final String slot) {
            runOnUiThread(new Runnable() {
                @Override public void run() { launchQuickCamera(slot); }
            });
        }

        @JavascriptInterface
        public void saveBackupFile(final String filename, final String jsonContent) {
            runOnUiThread(new Runnable() {
                @Override public void run() { saveBackupToDevice(filename, jsonContent); }
            });
        }

        @JavascriptInterface
        public void shareBackupFile(final String filename, final String jsonContent) {
            runOnUiThread(new Runnable() {
                @Override public void run() { shareBackupFileInternal(filename, jsonContent); }
            });
        }

        @JavascriptInterface
        public void setSystemBarTheme(final boolean dark, final String bgHex) {
            runOnUiThread(new Runnable() {
                @Override public void run() { applySystemBarTheme(dark, bgHex); }
            });
        }

        @JavascriptInterface
        public void setSensors(final boolean ped, final boolean compass, final boolean baro) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    boolean changed = (pedometerRequested != ped)
                            || (compassRequested != compass)
                            || (barometerRequested != baro)
                            || (ped && "none".equals(activeStepSource));
                    pedometerRequested = ped;
                    compassRequested = compass;
                    barometerRequested = baro;
                    if (ped && (stepDetectorSensor != null || stepCounterSensor != null)
                            && !hasActivityPermission() && !askedActivityPerm
                            && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        askedActivityPerm = true;
                        requestPermissions(new String[]{Manifest.permission.ACTIVITY_RECOGNITION}, PERM_ACTIVITY_REQ);
                    }
                    if (changed) {
                        refreshSensors();
                    } else {
                        pushSensorInfo();
                    }
                }
            });
        }

        @JavascriptInterface
        public void setStepSensitivity(final String level) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if ("high".equals(level) || "low".equals(level) || "normal".equals(level)) {
                        stepSensitivity = level;
                    } else {
                        stepSensitivity = "normal";
                    }
                    pushSensorInfo();
                }
            });
        }

        @JavascriptInterface
        public void startVoiceRecording() {
            runOnUiThread(new Runnable() {
                @Override public void run() { startVoiceRecordingInternal(); }
            });
        }

        @JavascriptInterface
        public void stopVoiceRecording() {
            runOnUiThread(new Runnable() {
                @Override public void run() { stopVoiceRecordingInternal(true); }
            });
        }

        @JavascriptInterface
        public void startSpeechToText(final String lang) {
            runOnUiThread(new Runnable() {
                @Override public void run() { launchSpeechToText(lang); }
            });
        }

        @JavascriptInterface
        public void setKeepScreenOn(final boolean on) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                }
            });
        }

        @JavascriptInterface
        public void vibrate(final String kind) {
            triggerVibration(kind);
        }

        @JavascriptInterface
        public void updateLiveNotification(final String title, final String body) {
            runOnUiThread(new Runnable() {
                @Override public void run() { showLiveNotification(title, body); }
            });
        }

        @JavascriptInterface
        public void clearLiveNotification() {
            runOnUiThread(new Runnable() {
                @Override public void run() { cancelLiveNotification(); }
            });
        }

        @JavascriptInterface
        public void setTtsLanguage(final String lang) {
            runOnUiThread(new Runnable() {
                @Override public void run() { applyTtsLocale(lang); }
            });
        }

        @JavascriptInterface
        public void speak(final String text) {
            if (textToSpeech != null && ttsReady && text != null) {
                textToSpeech.speak(text, TextToSpeech.QUEUE_FLUSH, null, "wayinout_step");
            }
        }

        @JavascriptInterface
        public void stopSpeaking() {
            if (textToSpeech != null) textToSpeech.stop();
        }

        @JavascriptInterface
        public void shareText(final String title, final String content) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    Intent sendIntent = new Intent(Intent.ACTION_SEND);
                    sendIntent.setType("text/plain");
                    sendIntent.putExtra(Intent.EXTRA_SUBJECT, title != null ? title : "Way In Out");
                    sendIntent.putExtra(Intent.EXTRA_TEXT, content != null ? content : "");
                    startActivity(Intent.createChooser(sendIntent, title != null ? title : "Share"));
                }
            });
        }
    }
}
