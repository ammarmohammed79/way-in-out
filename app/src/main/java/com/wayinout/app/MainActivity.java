package com.wayinout.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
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
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.speech.tts.TextToSpeech;
import android.util.Base64;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.Locale;

public class MainActivity extends Activity implements SensorEventListener {

    private static final int FILE_CHOOSER_REQUEST_CODE = 1001;
    private static final int CAMERA_CAPTURE_REQUEST_CODE = 1002;
    private static final String CAPTURE_FILENAME = "wayinout_snap.jpg";

    private WebView webView;
    private ValueCallback<Uri[]> filePathCallback;
    private TextToSpeech textToSpeech;
    private boolean ttsReady = false;

    // Native Quick Camera state
    private String pendingCameraSlot = "step";

    // Native Zero-Permission Accelerometer Step Counter (Pedometer)
    private SensorManager sensorManager;
    private Sensor accelerometer;
    private boolean pedometerActive = false;
    private float filteredMag = 9.81f;
    private boolean wasAboveThreshold = false;
    private long lastStepTimeMs = 0L;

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

        // Safe system bar insets for Android 15 edge-to-edge compliance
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

        // Native offline Android Text-to-Speech engine
        textToSpeech = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
            @Override
            public void onInit(int status) {
                if (status == TextToSpeech.SUCCESS) {
                    int res = textToSpeech.setLanguage(Locale.US);
                    ttsReady = (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED);
                }
            }
        });

        // Accelerometer for offline zero-permission step counter
        sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (sensorManager != null) {
            accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        }

        webView.addJavascriptInterface(new AndroidBridge(), "AndroidBridge");
        webView.loadUrl("file:///android_asset/www/index.html");
    }

    private boolean isNightMode() {
        int uiMode = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return uiMode == Configuration.UI_MODE_NIGHT_YES;
    }

    private void launchQuickCamera(String slot) {
        pendingCameraSlot = (slot != null && !slot.isEmpty()) ? slot : "step";
        try {
            File outFile = CameraFileProvider.getCaptureFile(this, CAPTURE_FILENAME);
            if (outFile.exists()) {
                outFile.delete();
            }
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
                while (maxDim / sample > 1280) {
                    sample *= 2;
                }
                BitmapFactory.Options decodeOpts = new BitmapFactory.Options();
                decodeOpts.inSampleSize = sample;
                bmp = BitmapFactory.decodeFile(outFile.getAbsolutePath(), decodeOpts);

                if (bmp != null) {
                    bmp = applyExifOrientation(bmp, outFile.getAbsolutePath());
                }
                outFile.delete();
            } else if (data != null && data.getExtras() != null) {
                Object extra = data.getExtras().get("data");
                if (extra instanceof Bitmap) {
                    bmp = (Bitmap) extra;
                }
            }

            if (bmp != null) {
                int maxW = 640;
                if (bmp.getWidth() > maxW) {
                    int newH = Math.max(1, Math.round((float) bmp.getHeight() * maxW / bmp.getWidth()));
                    Bitmap scaled = Bitmap.createScaledBitmap(bmp, maxW, newH, true);
                    if (scaled != bmp) {
                        bmp.recycle();
                        bmp = scaled;
                    }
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
            int orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            int degrees = 0;
            if (orientation == ExifInterface.ORIENTATION_ROTATE_90) degrees = 90;
            else if (orientation == ExifInterface.ORIENTATION_ROTATE_180) degrees = 180;
            else if (orientation == ExifInterface.ORIENTATION_ROTATE_270) degrees = 270;
            if (degrees != 0) {
                Matrix m = new Matrix();
                m.postRotate(degrees);
                Bitmap rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.getWidth(), bmp.getHeight(), m, true);
                if (rotated != bmp) {
                    bmp.recycle();
                    return rotated;
                }
            }
        } catch (Exception ignored) {
        }
        return bmp;
    }

    private void deliverPhotoResult(final String slot, final String dataUri) {
        final String safeSlot = slot.replace("'", "");
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (webView != null) {
                    webView.evaluateJavascript(
                            "window.onNativePhotoCaptured && window.onNativePhotoCaptured('" + safeSlot + "', '" + dataUri + "');",
                            null
                    );
                }
            }
        });
    }

    // Accelerometer peak-detection step counter
    private void setPedometerEnabled(boolean enabled) {
        if (sensorManager == null || accelerometer == null) return;
        if (enabled && !pedometerActive) {
            filteredMag = 9.81f;
            wasAboveThreshold = false;
            sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_GAME);
            pedometerActive = true;
        } else if (!enabled && pedometerActive) {
            sensorManager.unregisterListener(this);
            pedometerActive = false;
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (!pedometerActive || event.sensor.getType() != Sensor.TYPE_ACCELEROMETER) return;
        float x = event.values[0];
        float y = event.values[1];
        float z = event.values[2];
        float mag = (float) Math.sqrt(x * x + y * y + z * z);

        // Low-pass filter baseline gravity
        filteredMag = 0.85f * filteredMag + 0.15f * mag;
        float delta = mag - filteredMag;

        long now = System.currentTimeMillis();
        if (delta > 1.65f && !wasAboveThreshold) {
            wasAboveThreshold = true;
            if (now - lastStepTimeMs > 320L) {
                lastStepTimeMs = now;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (webView != null) {
                            webView.evaluateJavascript("window.onNativeStep && window.onNativeStep(1);", null);
                        }
                    }
                });
            }
        } else if (delta < 0.6f) {
            wasAboveThreshold = false;
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        // Not needed
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == CAMERA_CAPTURE_REQUEST_CODE) {
            if (resultCode == RESULT_OK) {
                handleCapturedPhoto(data);
            } else {
                deliverPhotoResult(pendingCameraSlot, "");
            }
            return;
        }
        if (requestCode == FILE_CHOOSER_REQUEST_CODE) {
            if (filePathCallback != null) {
                Uri[] results = null;
                if (resultCode == RESULT_OK && data != null) {
                    Uri uri = data.getData();
                    if (uri != null) {
                        results = new Uri[]{uri};
                    }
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
        if (pedometerActive && sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (pedometerActive && sensorManager != null && accelerometer != null) {
            sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_GAME);
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        setPedometerEnabled(false);
        if (textToSpeech != null) {
            textToSpeech.stop();
            textToSpeech.shutdown();
        }
        if (webView != null) {
            webView.destroy();
        }
        super.onDestroy();
    }

    private class AndroidBridge {
        @JavascriptInterface
        public void takePhoto(final String slot) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    launchQuickCamera(slot);
                }
            });
        }

        @JavascriptInterface
        public void startPedometer() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    setPedometerEnabled(true);
                }
            });
        }

        @JavascriptInterface
        public void stopPedometer() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    setPedometerEnabled(false);
                }
            });
        }

        @JavascriptInterface
        public boolean hasAccelerometer() {
            return accelerometer != null;
        }

        @JavascriptInterface
        public void speak(final String text) {
            if (textToSpeech != null && ttsReady && text != null) {
                textToSpeech.speak(text, TextToSpeech.QUEUE_FLUSH, null, "wayinout_step");
            }
        }

        @JavascriptInterface
        public void stopSpeaking() {
            if (textToSpeech != null) {
                textToSpeech.stop();
            }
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

        @JavascriptInterface
        public boolean isDarkMode() {
            return isNightMode();
        }
    }
}
