package com.wayinout.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class RouteDatabase(private val ctx: Context) : SQLiteOpenHelper(ctx, "wayinout.db", null, 1) {

    private val prefsStore = ctx.getSharedPreferences("wayinout_prefs", Context.MODE_PRIVATE)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE routes (
                id TEXT PRIMARY KEY,
                sort_order INTEGER NOT NULL,
                json TEXT NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun mediaDir(): File {
        val dir = File(ctx.filesDir, "media")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun saveMediaBytes(bytes: ByteArray, ext: String): String {
        val file = File(mediaDir(), "wio_${System.currentTimeMillis()}_${(100..999).random()}.$ext")
        FileOutputStream(file).use { it.write(bytes) }
        return file.absolutePath
    }

    fun importDataUriToMedia(dataUri: String, defaultExt: String): String? {
        return try {
            val comma = dataUri.indexOf(',')
            if (comma < 0) return null
            val header = dataUri.substring(0, comma).lowercase(Locale.US)
            val ext = when {
                header.contains("audio/amr") -> "amr"
                header.contains("audio/webm") -> "webm"
                header.contains("audio/") -> "m4a"
                header.contains("image/png") -> "png"
                else -> defaultExt
            }
            val bytes = Base64.decode(dataUri.substring(comma + 1), Base64.DEFAULT)
            if (bytes.isEmpty()) null else saveMediaBytes(bytes, ext)
        } catch (_: Exception) {
            null
        }
    }

    fun mediaFileToDataUri(path: String): String? {
        return try {
            if (path.startsWith("data:")) return path
            val f = File(path)
            if (!f.exists() || f.length() <= 0 || f.length() > 1_500_000) return null
            val mime = when {
                path.endsWith(".m4a", true) || path.endsWith(".mp4", true) -> "audio/mp4"
                path.endsWith(".amr", true) -> "audio/amr"
                path.endsWith(".webm", true) -> "audio/webm"
                path.endsWith(".png", true) -> "image/png"
                else -> "image/jpeg"
            }
            val b64 = Base64.encodeToString(f.readBytes(), Base64.NO_WRAP)
            "data:$mime;base64,$b64"
        } catch (_: Exception) {
            null
        }
    }

    fun loadRoutes(): MutableList<BuildingRoute> {
        val initialized = prefsStore.getBoolean("db_initialized", false)
        val out = mutableListOf<BuildingRoute>()
        readableDatabase.rawQuery("SELECT json FROM routes ORDER BY sort_order ASC", null).use { c ->
            while (c.moveToNext()) {
                try {
                    val r = BuildingRoute.fromJson(JSONObject(c.getString(0)))
                    if (r != null) out.add(r)
                } catch (_: Exception) {
                }
            }
        }
        if (!initialized && out.isEmpty()) {
            val demos = RouteEngine.createDemoRoutes()
            saveAllRoutes(demos)
            prefsStore.edit().putBoolean("db_initialized", true).apply()
            return demos
        }
        if (!initialized) prefsStore.edit().putBoolean("db_initialized", true).apply()
        return out
    }

    fun saveAllRoutes(routes: List<BuildingRoute>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("routes", null, null)
            routes.forEachIndexed { idx, r ->
                val cv = ContentValues().apply {
                    put("id", r.id)
                    put("sort_order", idx)
                    put("json", r.toJson().toString())
                }
                db.insert("routes", null, cv)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        prefsStore.edit().putBoolean("db_initialized", true).apply()
    }

    fun loadPrefs(): AppPrefs {
        val p = AppPrefs()
        p.lang = prefsStore.getString("lang", "en") ?: "en"
        p.themeMode = prefsStore.getString("themeMode", "auto") ?: "auto"
        p.palette = prefsStore.getString("palette", "coral") ?: "coral"
        p.textScale = prefsStore.getString("textScale", "normal") ?: "normal"
        p.sensitivity = prefsStore.getString("sensitivity", "normal") ?: "normal"
        p.autoGuideSteps = prefsStore.getBoolean("autoGuideSteps", true)
        p.hapticTurnAlert = prefsStore.getBoolean("hapticTurnAlert", true)
        p.turnAlertPct = prefsStore.getInt("turnAlertPct", 85)
        p.compassEnabled = prefsStore.getBoolean("compassEnabled", true)
        p.barometerEnabled = prefsStore.getBoolean("barometerEnabled", true)
        p.defaultOneTap = prefsStore.getBoolean("defaultOneTap", false)
        p.voiceEnabled = prefsStore.getBoolean("voiceEnabled", false)
        p.keepAwake = prefsStore.getBoolean("keepAwake", true)
        p.liveNotif = prefsStore.getBoolean("liveNotif", false)
        p.defaultStartFloor = prefsStore.getInt("defaultStartFloor", 0)
        p.instantNoPreviewCamera = prefsStore.getBoolean("instantNoPreviewCamera", true)
        p.sttLang = prefsStore.getString("sttLang", "auto") ?: "auto"
        p.autoPlayVoiceNotes = prefsStore.getBoolean("autoPlayVoiceNotes", false)
        p.volumeKeysMode = prefsStore.getBoolean("volumeKeysMode", false)
        p.autoAdvanceGuide = prefsStore.getBoolean("autoAdvanceGuide", false)
        p.dockStyle = prefsStore.getString("dockStyle", "liquid") ?: "liquid"
        p.dockShowLabels = prefsStore.getBoolean("dockShowLabels", true)
        p.dockShape = prefsStore.getString("dockShape", "pill") ?: "pill"
        p.dockPosition = prefsStore.getString("dockPosition", "bottom") ?: "bottom"
        p.dockSize = prefsStore.getString("dockSize", "medium") ?: "medium"
        p.appLayout = prefsStore.getString("appLayout", "classic") ?: "classic"
        p.glanceableWalkMode = prefsStore.getBoolean("glanceableWalkMode", false)
        p.savedPhotoBackdrop = prefsStore.getBoolean("savedPhotoBackdrop", true)
        return p
    }

    fun savePrefs(p: AppPrefs) {
        prefsStore.edit()
            .putString("lang", p.lang)
            .putString("themeMode", p.themeMode)
            .putString("palette", p.palette)
            .putString("textScale", p.textScale)
            .putString("sensitivity", p.sensitivity)
            .putBoolean("autoGuideSteps", p.autoGuideSteps)
            .putBoolean("hapticTurnAlert", p.hapticTurnAlert)
            .putInt("turnAlertPct", p.turnAlertPct)
            .putBoolean("compassEnabled", p.compassEnabled)
            .putBoolean("barometerEnabled", p.barometerEnabled)
            .putBoolean("defaultOneTap", p.defaultOneTap)
            .putBoolean("voiceEnabled", p.voiceEnabled)
            .putBoolean("keepAwake", p.keepAwake)
            .putBoolean("liveNotif", p.liveNotif)
            .putInt("defaultStartFloor", p.defaultStartFloor)
            .putBoolean("instantNoPreviewCamera", p.instantNoPreviewCamera)
            .putString("sttLang", p.sttLang)
            .putBoolean("autoPlayVoiceNotes", p.autoPlayVoiceNotes)
            .putBoolean("volumeKeysMode", p.volumeKeysMode)
            .putBoolean("autoAdvanceGuide", p.autoAdvanceGuide)
            .putString("dockStyle", p.dockStyle)
            .putBoolean("dockShowLabels", p.dockShowLabels)
            .putString("dockShape", p.dockShape)
            .putString("dockPosition", p.dockPosition)
            .putString("dockSize", p.dockSize)
            .putString("appLayout", p.appLayout)
            .putBoolean("glanceableWalkMode", p.glanceableWalkMode)
            .putBoolean("savedPhotoBackdrop", p.savedPhotoBackdrop)
            .apply()
    }

    fun computeStorageBytes(): Long {
        var total = ctx.getDatabasePath("wayinout.db").let { if (it.exists()) it.length() else 0L }
        mediaDir().listFiles()?.forEach { total += it.length() }
        return total
    }

    data class OrphanStats(val fileCount: Int, val bytes: Long)

    private fun referencedMediaPaths(routes: List<BuildingRoute>, extraKeep: Set<String>): Set<String> {
        val refs = HashSet<String>(extraKeep)
        for (r in routes) {
            r.buildingPhotoPath?.takeIf { it.isNotEmpty() }?.let { refs.add(File(it).absolutePath) }
            for (s in r.steps) {
                s.photoPath?.takeIf { it.isNotEmpty() }?.let { refs.add(File(it).absolutePath) }
                s.audioPath?.takeIf { it.isNotEmpty() }?.let { refs.add(File(it).absolutePath) }
            }
        }
        return refs
    }

    fun scanOrphanMedia(routes: List<BuildingRoute>, extraKeep: Set<String> = emptySet()): OrphanStats {
        val refs = referencedMediaPaths(routes, extraKeep)
        var count = 0
        var bytes = 0L
        mediaDir().listFiles()?.forEach { f ->
            if (f.isFile && !refs.contains(f.absolutePath)) {
                count++
                bytes += f.length()
            }
        }
        return OrphanStats(count, bytes)
    }

    fun cleanOrphanMedia(routes: List<BuildingRoute>, extraKeep: Set<String> = emptySet()): OrphanStats {
        val refs = referencedMediaPaths(routes, extraKeep)
        var count = 0
        var bytes = 0L
        mediaDir().listFiles()?.forEach { f ->
            if (f.isFile && !refs.contains(f.absolutePath)) {
                val len = f.length()
                if (f.delete()) {
                    count++
                    bytes += len
                }
            }
        }
        return OrphanStats(count, bytes)
    }

    fun buildBackupJson(routes: List<BuildingRoute>, prefs: AppPrefs): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val root = JSONObject()
        root.put("app", "Way In Out")
        root.put("version", "3.6.2")
        root.put("exportedAt", sdf.format(Date()))
        root.put("lang", prefs.lang)
        root.put("sensitivity", prefs.sensitivity)
        root.put("prefs", prefs.toJson())
        val arr = JSONArray()
        for (r in routes) {
            arr.put(r.toJson { path -> mediaFileToDataUri(path) })
        }
        root.put("routes", arr)
        return root.toString(2)
    }

    data class ParsedBackup(
        val routes: List<BuildingRoute>,
        val prefsJson: JSONObject?,
        val lang: String?,
        val sensitivity: String?
    )

    fun parseBackupJson(rawText: String): ParsedBackup? {
        val trimmed = rawText.trim()
        return try {
            val routesList = mutableListOf<BuildingRoute>()
            var prefsObj: JSONObject? = null
            var lang: String? = null
            var sens: String? = null
            val arr: JSONArray = if (trimmed.startsWith("[")) {
                JSONArray(trimmed)
            } else {
                val root = JSONObject(trimmed)
                prefsObj = root.optJSONObject("prefs")
                lang = root.optString("lang", "").takeIf { it == "ar" || it == "en" }
                sens = root.optString("sensitivity", "").takeIf { it in setOf("low", "normal", "high") }
                root.optJSONArray("routes") ?: return null
            }
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val r = BuildingRoute.fromJson(obj) { uri, ext -> importDataUriToMedia(uri, ext) }
                if (r != null) routesList.add(r)
            }
            if (routesList.isEmpty() && prefsObj == null) null else ParsedBackup(routesList, prefsObj, lang, sens)
        } catch (_: Exception) {
            null
        }
    }
}
