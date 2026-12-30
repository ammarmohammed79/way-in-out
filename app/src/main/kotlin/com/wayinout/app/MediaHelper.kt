package com.wayinout.app

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.MediaStore
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.os.Bundle
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale

class MediaHelper(private val activity: Activity, private val db: RouteDatabase) {

    companion object {
        const val CAPTURE_FILENAME = "wayinout_snap.jpg"
        const val VOICE_FILENAME = "wayinout_voice.m4a"
    }

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var currentLang = "en"

    private var recorder: MediaRecorder? = null
    private var player: MediaPlayer? = null
    private var inlineStt: SpeechRecognizer? = null
    var isRecordingAudio = false
        private set
    var isListeningInlineStt = false
        private set

    init {
        tts = TextToSpeech(activity) { status ->
            if (status == TextToSpeech.SUCCESS) setTtsLanguage(currentLang)
        }
    }

    fun setTtsLanguage(lang: String) {
        currentLang = if (lang in Strings.LANGUAGE_CODES) lang else "en"
        val engine = tts ?: return
        val loc = Locale.forLanguageTag(currentLang)
        var res = engine.setLanguage(loc)
        ttsReady = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
        if (!ttsReady && currentLang == "ar") {
            res = engine.setLanguage(Locale("ar", "SA"))
            ttsReady = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
        }
        if (!ttsReady && currentLang != "en") {
            res = engine.setLanguage(Locale.US)
            ttsReady = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
        }
    }

    fun speak(text: String) {
        if (ttsReady) tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "wayinout_step")
    }

    fun stopSpeaking() {
        tts?.stop()
    }

    fun vibrate(kind: String) {
        try {
            @Suppress("DEPRECATION")
            val v = activity.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
            if (!v.hasVibrator()) return
            if (kind == "turn") {
                val pattern = longArrayOf(0, 120, 80, 160)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v.vibrate(VibrationEffect.createWaveform(pattern, -1))
                } else {
                    @Suppress("DEPRECATION")
                    v.vibrate(pattern, -1)
                }
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v.vibrate(VibrationEffect.createOneShot(28, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    v.vibrate(28)
                }
            }
        } catch (_: Exception) {
        }
    }

    fun launchCamera(requestCode: Int): Boolean {
        return try {
            val outFile = CameraFileProvider.getCaptureFile(activity, CAPTURE_FILENAME)
            if (outFile.exists()) outFile.delete()
            val uri = CameraFileProvider.getCaptureUri(CAPTURE_FILENAME)
            val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                putExtra(MediaStore.EXTRA_OUTPUT, uri)
                addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                clipData = ClipData.newRawUri("photo", uri)
            }
            activity.startActivityForResult(intent, requestCode)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun storeJpegBytes(bytes: ByteArray): String? {
        return try {
            val tmp = File(activity.cacheDir, "instant_tmp_${System.nanoTime()}.jpg")
            tmp.writeBytes(bytes)
            var bmp = decodeScaledFile(tmp.absolutePath, 960)
            if (bmp != null) bmp = applyExifOrientation(bmp, tmp.absolutePath)
            tmp.delete()
            bmp?.let { compressAndStoreBitmap(it) }
        } catch (_: Exception) {
            null
        }
    }

    fun processCameraResult(data: Intent?): String? {
        var bmp: Bitmap? = null
        try {
            val outFile = CameraFileProvider.getCaptureFile(activity, CAPTURE_FILENAME)
            if (outFile.exists() && outFile.length() > 0) {
                bmp = decodeScaledFile(outFile.absolutePath, 960)
                if (bmp != null) bmp = applyExifOrientation(bmp, outFile.absolutePath)
                outFile.delete()
            } else {
                @Suppress("DEPRECATION")
                val extra = data?.extras?.get("data")
                if (extra is Bitmap) bmp = extra
            }
            if (bmp != null) return compressAndStoreBitmap(bmp)
        } catch (_: Exception) {
        }
        return null
    }

    fun importGalleryImage(uri: Uri): String? {
        return try {
            val bytes = activity.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            storeJpegBytes(bytes)
        } catch (_: Exception) {
            null
        }
    }

    private fun decodeScaledFile(path: String, maxDimTarget: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
        while (maxDim / sample > maxDimTarget) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeFile(path, opts)
    }

    private fun compressAndStoreBitmap(src: Bitmap): String {
        var bmp = src
        val maxW = 720
        if (bmp.width > maxW) {
            val newH = maxOf(1, Math.round(bmp.height.toFloat() * maxW / bmp.width))
            val scaled = Bitmap.createScaledBitmap(bmp, maxW, newH, true)
            if (scaled != bmp) { bmp.recycle(); bmp = scaled }
        }
        val baos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 78, baos)
        bmp.recycle()
        return db.saveMediaBytes(baos.toByteArray(), "jpg")
    }

    private fun applyExifOrientation(bmp: Bitmap, path: String): Bitmap {
        try {
            val exif = ExifInterface(path)
            val deg = when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            if (deg != 0f) {
                val m = Matrix().apply { postRotate(deg) }
                val rot = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
                if (rot != bmp) { bmp.recycle(); return rot }
            }
        } catch (_: Exception) {
        }
        return bmp
    }

    fun loadBitmap(path: String?, maxDim: Int = 640): Bitmap? {
        if (path.isNullOrEmpty()) return null
        return try {
            val f = File(path)
            if (!f.exists()) null else decodeScaledFile(f.absolutePath, maxDim)
        } catch (_: Exception) {
            null
        }
    }

    fun startVoiceRecording(): Boolean {
        stopVoiceRecording(false)
        return try {
            val outFile = File(activity.cacheDir, VOICE_FILENAME)
            if (outFile.exists()) outFile.delete()
            @Suppress("DEPRECATION")
            val mr = MediaRecorder().apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(16000)
                setAudioEncodingBitRate(24000)
                setMaxDuration(45000)
                setOutputFile(outFile.absolutePath)
                prepare()
                start()
            }
            recorder = mr
            isRecordingAudio = true
            true
        } catch (_: Exception) {
            isRecordingAudio = false
            false
        }
    }

    fun stopVoiceRecording(save: Boolean): String? {
        val wasRecording = isRecordingAudio
        recorder?.let { mr ->
            try { if (wasRecording) mr.stop() } catch (_: Exception) {}
            try { mr.release() } catch (_: Exception) {}
        }
        recorder = null
        isRecordingAudio = false
        val outFile = File(activity.cacheDir, VOICE_FILENAME)
        var savedPath: String? = null
        if (save && wasRecording && outFile.exists() && outFile.length() > 0) {
            try {
                savedPath = db.saveMediaBytes(outFile.readBytes(), "m4a")
            } catch (_: Exception) {
            }
        }
        if (outFile.exists()) outFile.delete()
        return savedPath
    }

    /**
     * Resolves effective STT locale tag.
     * Supports Arabic ("ar-SA" + "ar-IQ"/"ar-EG" hints) even when UI/system language is English!
     */
    fun resolveSttIsArabic(sttLangPref: String, uiLang: String): Boolean = when (sttLangPref) {
        "ar" -> true
        "en" -> false
        else -> uiLang == "ar"
    }

    private fun buildSttIntent(isArabic: Boolean): Intent {
        val localeTag = if (isArabic) "ar-SA" else "en-US"
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, true)
            if (isArabic) {
                putExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", arrayOf("ar-IQ", "ar-SA", "ar-EG"))
            }
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(
                RecognizerIntent.EXTRA_PROMPT,
                if (isArabic) "تحدّث بالعربية لتسجيل الملاحظة..." else "Speak your landmark note..."
            )
            putExtra("android.speech.extra.GET_AUDIO", true)
            putExtra("android.speech.extra.GET_AUDIO_FORMAT", "audio/AMR")
        }
    }

    fun launchSpeechToText(sttLangPref: String, uiLang: String, requestCode: Int): Boolean {
        return try {
            val isAr = resolveSttIsArabic(sttLangPref, uiLang)
            activity.startActivityForResult(buildSttIntent(isAr), requestCode)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun startInlineSpeechToText(
        sttLangPref: String,
        uiLang: String,
        onPartial: (String) -> Unit,
        onResult: (String) -> Unit,
        onFallbackToIntent: () -> Unit
    ) {
        if (!SpeechRecognizer.isRecognitionAvailable(activity)) {
            onFallbackToIntent()
            return
        }
        stopInlineSpeechToText()
        try {
            val isAr = resolveSttIsArabic(sttLangPref, uiLang)
            val sr = SpeechRecognizer.createSpeechRecognizer(activity)
            inlineStt = sr
            isListeningInlineStt = true
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = Unit
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() { isListeningInlineStt = false }
                override fun onError(error: Int) {
                    isListeningInlineStt = false
                    stopInlineSpeechToText()
                    // Fall back cleanly to system RecognizerIntent modal if inline recognizer fails
                    if (error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                        onFallbackToIntent()
                    }
                }
                override fun onResults(results: Bundle?) {
                    isListeningInlineStt = false
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()
                    stopInlineSpeechToText()
                    if (!text.isNullOrEmpty()) onResult(text)
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()
                    if (!text.isNullOrEmpty()) onPartial(text)
                }
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
            sr.startListening(buildSttIntent(isAr))
        } catch (_: Exception) {
            isListeningInlineStt = false
            onFallbackToIntent()
        }
    }

    fun stopInlineSpeechToText() {
        isListeningInlineStt = false
        inlineStt?.let { sr ->
            try { sr.stopListening() } catch (_: Exception) {}
            try { sr.destroy() } catch (_: Exception) {}
        }
        inlineStt = null
    }

    fun extractSpeechAudio(data: Intent?): String? {
        val audioUri = data?.data ?: return null
        return try {
            val bytes = activity.contentResolver.openInputStream(audioUri)?.use { it.readBytes() }
            if (bytes != null && bytes.isNotEmpty() && bytes.size < 400_000) {
                db.saveMediaBytes(bytes, "amr")
            } else null
        } catch (_: Exception) {
            null
        }
    }

    fun playAudio(path: String?, onComplete: (() -> Unit)? = null): Boolean {
        if (path.isNullOrEmpty()) return false
        val f = File(path)
        if (!f.exists()) return false
        return try {
            stopAudio()
            player = MediaPlayer().apply {
                setDataSource(f.absolutePath)
                setOnCompletionListener {
                    stopAudio()
                    onComplete?.invoke()
                }
                prepare()
                start()
            }
            true
        } catch (_: Exception) {
            stopAudio()
            false
        }
    }

    fun stopAudio() {
        player?.let { mp ->
            try { if (mp.isPlaying) mp.stop() } catch (_: Exception) {}
            try { mp.release() } catch (_: Exception) {}
        }
        player = null
    }

    fun release() {
        stopInlineSpeechToText()
        stopVoiceRecording(false)
        stopAudio()
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
