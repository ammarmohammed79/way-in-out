package com.wayinout.app

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.view.Gravity
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Built-in 100% offline Camera2 QR Code Scanner bottom sheet.
 * Streams live YUV luma frames to QrDecoder with zero external libraries.
 */
object QrScannerDialog {

    @SuppressLint("MissingPermission")
    fun show(
        ctx: Context,
        tc: ThemeColors,
        lang: String,
        onScanned: (String) -> Unit,
        onPasteInstead: () -> Unit
    ) {
        val dlg = Dialog(ctx)
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val dp = { v: Float -> ThemeEngine.dp(ctx, v) }
        val dpF = { v: Float -> ThemeEngine.dpF(ctx, v) }
        val mainHandler = Handler(Looper.getMainLooper())

        val bgThread = HandlerThread("WayInOutQrScan").apply { start() }
        val bgHandler = Handler(bgThread.looper)

        var camDevice: CameraDevice? = null
        var captureSession: CameraCaptureSession? = null
        var yuvReader: ImageReader? = null
        val closed = AtomicBoolean(false)
        val decoding = AtomicBoolean(false)
        var lastDecodeMs = 0L

        fun releaseCamera() {
            if (!closed.compareAndSet(false, true)) return
            try { captureSession?.close() } catch (_: Exception) {}
            try { camDevice?.close() } catch (_: Exception) {}
            try { yuvReader?.close() } catch (_: Exception) {}
            try { bgThread.quitSafely() } catch (_: Exception) {}
        }

        val outer = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = if (lang == "ar") View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            background = ThemeEngine.roundedBg(tc.surface, dpF(26f), tc.outline, dp(1f).coerceAtLeast(1))
            setPadding(dp(18f), dp(12f), dp(18f), dp(20f))
        }

        // Handle
        outer.addView(View(ctx).apply {
            background = ThemeEngine.roundedBg(tc.outlineStrong, dpF(99f))
        }, LinearLayout.LayoutParams(dp(38f), dp(4f)).apply {
            gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(10f)
        })

        // Header
        val head = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(TextView(ctx).apply {
            text = Strings.t("scan_qr_title", lang)
            setTextColor(tc.text); textSize = 17f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(TextView(ctx).apply {
            text = "✕"; setTextColor(tc.textMuted); textSize = 16f
            setPadding(dp(10f), dp(4f), dp(10f), dp(4f))
            setOnClickListener { dlg.dismiss() }
        })
        outer.addView(head, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10f)
        })

        // Camera preview frame + viewfinder overlay
        val previewFrame = FrameLayout(ctx).apply {
            background = ThemeEngine.roundedBg(Color.BLACK, dpF(18f))
            clipToOutline = true
        }
        val textureView = TextureView(ctx)
        previewFrame.addView(textureView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        // Targeting square overlay
        val targetBox = View(ctx).apply {
            background = ThemeEngine.roundedBg(Color.TRANSPARENT, dpF(16f), tc.primary, dp(3f))
        }
        previewFrame.addView(targetBox, FrameLayout.LayoutParams(dp(190f), dp(190f), Gravity.CENTER))

        val statusTxt = TextView(ctx).apply {
            text = Strings.t("scan_qr_hint", lang)
            setTextColor(Color.WHITE)
            textSize = 12f * tc.textScaleMul
            gravity = Gravity.CENTER
            background = ThemeEngine.roundedBg(0x99000000.toInt(), dpF(99f))
            setPadding(dp(12f), dp(6f), dp(12f), dp(6f))
        }
        previewFrame.addView(statusTxt, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        ).apply { bottomMargin = dp(12f) })

        outer.addView(previewFrame, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(300f)).apply {
            bottomMargin = dp(14f)
        })

        // Paste Code Fallback Button
        outer.addView(ThemeEngine.makePillButton(ctx, Strings.t("paste_code_instead", lang), tc.surfaceTonal, tc.text, tc, 44f) {
            dlg.dismiss()
            onPasteInstead()
        })

        fun startPreview(st: SurfaceTexture) {
            bgHandler.post {
                try {
                    val camMgr = ctx.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return@post
                    var camId: String? = null
                    for (id in camMgr.cameraIdList) {
                        val c = camMgr.getCameraCharacteristics(id)
                        if (c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK) {
                            camId = id; break
                        }
                    }
                    if (camId == null) camId = camMgr.cameraIdList.firstOrNull() ?: return@post

                    st.setDefaultBufferSize(640, 480)
                    val previewSurface = Surface(st)
                    yuvReader = ImageReader.newInstance(640, 480, ImageFormat.YUV_420_888, 2)
                    yuvReader?.setOnImageAvailableListener({ reader ->
                        val img = try { reader.acquireLatestImage() } catch (_: Exception) { null } ?: return@setOnImageAvailableListener
                        val now = System.currentTimeMillis()
                        if (closed.get() || now - lastDecodeMs < 180L || !decoding.compareAndSet(false, true)) {
                            img.close()
                            return@setOnImageAvailableListener
                        }
                        lastDecodeMs = now
                        try {
                            val w = img.width
                            val h = img.height
                            val yPlane = img.planes[0]
                            val rowStride = yPlane.rowStride
                            val buf = yPlane.buffer
                            val luma = ByteArray(w * h)
                            if (rowStride == w) {
                                buf.get(luma, 0, w * h)
                            } else {
                                for (row in 0 until h) {
                                    buf.position(row * rowStride)
                                    buf.get(luma, row * w, w)
                                }
                            }
                            img.close()
                            val decoded = QrDecoder.decodeLuma(luma, w, h)
                            if (decoded != null && decoded.isNotBlank() && !closed.get()) {
                                mainHandler.post {
                                    releaseCamera()
                                    dlg.dismiss()
                                    onScanned(decoded)
                                }
                            }
                        } catch (_: Exception) {
                            try { img.close() } catch (_: Exception) {}
                        } finally {
                            decoding.set(false)
                        }
                    }, bgHandler)

                    camMgr.openCamera(camId, object : CameraDevice.StateCallback() {
                        override fun onOpened(camera: CameraDevice) {
                            if (closed.get()) { camera.close(); return }
                            camDevice = camera
                            try {
                                @Suppress("DEPRECATION")
                                camera.createCaptureSession(
                                    listOf(previewSurface, yuvReader!!.surface),
                                    object : CameraCaptureSession.StateCallback() {
                                        override fun onConfigured(session: CameraCaptureSession) {
                                            if (closed.get()) { session.close(); return }
                                            captureSession = session
                                            try {
                                                val req = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                                                    addTarget(previewSurface)
                                                    addTarget(yuvReader!!.surface)
                                                    set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                                                    set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                                                }.build()
                                                session.setRepeatingRequest(req, null, bgHandler)
                                            } catch (_: Exception) {}
                                        }
                                        override fun onConfigureFailed(session: CameraCaptureSession) {}
                                    },
                                    bgHandler
                                )
                            } catch (_: Exception) {}
                        }
                        override fun onDisconnected(camera: CameraDevice) { releaseCamera() }
                        override fun onError(camera: CameraDevice, error: Int) { releaseCamera() }
                    }, bgHandler)
                } catch (_: Exception) {}
            }
        }

        textureView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                startPreview(st)
            }
            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) = Unit
            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                releaseCamera()
                return true
            }
            override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
        }

        dlg.setOnDismissListener { releaseCamera() }
        dlg.setContentView(outer)
        dlg.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.BOTTOM)
            attributes = attributes.apply { y = dp(8f) }
        }
        dlg.show()
    }
}
