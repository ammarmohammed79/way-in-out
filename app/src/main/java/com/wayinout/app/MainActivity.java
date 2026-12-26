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
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Locale;

public class MainActivity extends Activity implements SensorEventListener {

    private static final int FILE_CHOOSER_REQUEST_CODE = 1001;
    private static final int CAMERA_CAPTURE_REQUEST_CODE = 1002;
    private static final int SPEECH_REQUEST_CODE = 1003;
    private static final int PERM_ACTIVITY_REQ = 2001;
    private static final int PERM_AUDIO_REQ = 2002;
    private static final int PERM_NOTIF_REQ = 2003;

    private static final String CAPTURE_FILENAME = "wayinout_snap.jpg";
    private static final String VOICE_FILENAME = "wayinout_voice.m4a";
    private static final String NOTIF_CHANNEL_ID = "wayinout_nav";
    private static final int NOTIF_ID = 4041;

    private WebView webView;
    private ValueCallback<Uri[]> filePathCallback;
    private TextToSpeech textToSpeech;
    private boolean ttsReady = false;
    private String currentLang = "en";

    private String pendingCameraSlot = "step";
    private boolean pendingStartVoiceAfterPerm = false;
    private String pendingNotifTitle = null;
    private String pendingNotifBody = null;

    // MediaRecorder for offline Voice Notes
    private MediaRecorder mediaRecorder;
    private boolean isRecordingAudio = false;

    // Multi-Sensor Fusion (Steps + Compass + Barometer)
    private SensorManager sensorManager;
    private Sensor stepDetectorSensor;
    private Sensor linearAccelSensor;
    private Sensor accelerometerSensor;
    private Sensor rotationVectorSensor;
    private Sensor magnetometerSensor;
    private Sensor pressureSensor;

    private boolean pedometerRequested = false;
    private boolean compassRequested = false;
    private boolean barometerRequested = false;
    private String activeStepSource = "none";

    // Enhanced Peak-Valley Cadence Step Filter (fallback when HW step detector unavailable)
    private float filteredGravity = 9.81f;
    private boolean stepPeakArmed = false;
    private long lastStepMs = 0L;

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

        FrameLayout root = new FrameLayout(this);
        boolean dark = isNightMode();
        root.setBackgroundColor(dark ? Color.parseColor("#121110") : Color.parseColor("#FBF8F6"));

        webView = new WebView(this);
        webView.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        webView.setBackgroundColor(dark ? Color.parseColor("#121110") : Color.parseColor("#FBF8F6"));

        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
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

        root.addView(webView);
        setContentView(root);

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
                if (acceptTypes != null && acceptTypes.length > 0 && acceptTypes[0] != null && !acceptTypes[0].isEmpty()) {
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
    // SENSORS REGISTRATION & FUSION
    // ==========================================================
    private boolean hasActivityPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return true;
        return checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED;
    }

    private void refreshSensors() {
        if (sensorManager == null) return;
        sensorManager.unregisterListener(this);
        activeStepSource = "none";

        if (pedometerRequested) {
            if (stepDetectorSensor != null && hasActivityPermission()) {
                sensorManager.registerListener(this, stepDetectorSensor, SensorManager.SENSOR_DELAY_FASTEST);
                activeStepSource = "hw_step";
            } else if (linearAccelSensor != null) {
                stepPeakArmed = false;
                sensorManager.registerListener(this, linearAccelSensor, SensorManager.SENSOR_DELAY_GAME);
                activeStepSource = "linear_accel";
            } else if (accelerometerSensor != null) {
                filteredGravity = 9.81f;
                stepPeakArmed = false;
                sensorManager.registerListener(this, accelerometerSensor, SensorManager.SENSOR_DELAY_GAME);
                activeStepSource = "accel";
            }
        }

        if (compassRequested) {
            if (rotationVectorSensor != null) {
                sensorManager.registerListener(this, rotationVectorSensor, SensorManager.SENSOR_DELAY_UI);
            } else {
                if (accelerometerSensor != null) {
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
                + "hasHwStep:" + (stepDetectorSensor != null) + ","
                + "hasCompass:" + (rotationVectorSensor != null || magnetometerSensor != null) + ","
                + "hasBarometer:" + (pressureSensor != null)
                + "});";
        evalJs(js);
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        int type = event.sensor.getType();
        long now = System.currentTimeMillis();

        // 1. Hardware Step Detector (highest accuracy!)
        if (type == Sensor.TYPE_STEP_DETECTOR && pedometerRequested && "hw_step".equals(activeStepSource)) {
            emitStep(1);
            return;
        }

        // 2. Sensor-fused Linear Acceleration (gravity already removed by gyroscope/IMU!)
        if (type == Sensor.TYPE_LINEAR_ACCELERATION && pedometerRequested && "linear_accel".equals(activeStepSource)) {
            float x = event.values[0], y = event.values[1], z = event.values[2];
            float mag = (float) Math.sqrt(x * x + y * y + z * z);
            if (mag > 1.85f && !stepPeakArmed) {
                stepPeakArmed = true;
                if (now - lastStepMs > 300L) {
                    lastStepMs = now;
                    emitStep(1);
                }
            } else if (mag < 0.55f) {
                stepPeakArmed = false;
            }
            return;
        }

        // 3. Filtered Accelerometer (fallback + magnetometer compass support)
        if (type == Sensor.TYPE_ACCELEROMETER) {
            if (compassRequested && rotationVectorSensor == null) {
                System.arraycopy(event.values, 0, lastAccel, 0, 3);
                hasAccel = true;
                computeFallbackCompass(now);
            }
            if (pedometerRequested && "accel".equals(activeStepSource)) {
                float x = event.values[0], y = event.values[1], z = event.values[2];
                float mag = (float) Math.sqrt(x * x + y * y + z * z);
                filteredGravity = 0.88f * filteredGravity + 0.12f * mag;
                float delta = mag - filteredGravity;
                if (delta > 1.65f && !stepPeakArmed) {
                    stepPeakArmed = true;
                    if (now - lastStepMs > 310L) {
                        lastStepMs = now;
                        emitStep(1);
                    }
                } else if (delta < 0.55f) {
                    stepPeakArmed = false;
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
        public void setSensors(final boolean ped, final boolean compass, final boolean baro) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    pedometerRequested = ped;
                    compassRequested = compass;
                    barometerRequested = baro;
                    if (ped && stepDetectorSensor != null && !hasActivityPermission() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        requestPermissions(new String[]{Manifest.permission.ACTIVITY_RECOGNITION}, PERM_ACTIVITY_REQ);
                    }
                    refreshSensors();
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
