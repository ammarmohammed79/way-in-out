package com.wayinout.app

import android.content.Context
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

data class LanguageSpec(
    val code: String,
    val nativeName: String,
    val englishName: String,
    val rtl: Boolean = false
)

object Strings {

    val LANGUAGES: List<LanguageSpec> = listOf(
        LanguageSpec("en", "English", "English", false),
        LanguageSpec("ar", "العربية", "Arabic", true),
        LanguageSpec("ckb", "کوردی سۆرانی", "Kurdish (Sorani)", true),
        LanguageSpec("kmr", "Kurdî Kurmancî", "Kurdish (Kurmanji)", false),
        LanguageSpec("tr", "Türkçe", "Turkish", false),
        LanguageSpec("fa", "فارسی", "Persian", true),
        LanguageSpec("ur", "اردو", "Urdu", true),
        LanguageSpec("he", "עברית", "Hebrew", true),
        LanguageSpec("ps", "پښتو", "Pashto", true),
        LanguageSpec("sd", "سنڌي", "Sindhi", true),
        LanguageSpec("fr", "Français", "French", false),
        LanguageSpec("es", "Español", "Spanish", false),
        LanguageSpec("de", "Deutsch", "German", false),
        LanguageSpec("it", "Italiano", "Italian", false),
        LanguageSpec("pt", "Português", "Portuguese", false),
        LanguageSpec("nl", "Nederlands", "Dutch", false),
        LanguageSpec("ru", "Русский", "Russian", false),
        LanguageSpec("uk", "Українська", "Ukrainian", false),
        LanguageSpec("pl", "Polski", "Polish", false),
        LanguageSpec("cs", "Čeština", "Czech", false),
        LanguageSpec("sk", "Slovenčina", "Slovak", false),
        LanguageSpec("hu", "Magyar", "Hungarian", false),
        LanguageSpec("ro", "Română", "Romanian", false),
        LanguageSpec("bg", "Български", "Bulgarian", false),
        LanguageSpec("el", "Ελληνικά", "Greek", false),
        LanguageSpec("sv", "Svenska", "Swedish", false),
        LanguageSpec("no", "Norsk", "Norwegian", false),
        LanguageSpec("da", "Dansk", "Danish", false),
        LanguageSpec("fi", "Suomi", "Finnish", false),
        LanguageSpec("is", "Íslenska", "Icelandic", false),
        LanguageSpec("hr", "Hrvatski", "Croatian", false),
        LanguageSpec("sr", "Српски", "Serbian", false),
        LanguageSpec("sl", "Slovenščina", "Slovenian", false),
        LanguageSpec("sq", "Shqip", "Albanian", false),
        LanguageSpec("lt", "Lietuvių", "Lithuanian", false),
        LanguageSpec("lv", "Latviešu", "Latvian", false),
        LanguageSpec("et", "Eesti", "Estonian", false),
        LanguageSpec("ca", "Català", "Catalan", false),
        LanguageSpec("eu", "Euskara", "Basque", false),
        LanguageSpec("ga", "Gaeilge", "Irish", false),
        LanguageSpec("zh", "中文 (简体)", "Chinese (Simplified)", false),
        LanguageSpec("zh-TW", "中文 (繁體)", "Chinese (Traditional)", false),
        LanguageSpec("ja", "日本語", "Japanese", false),
        LanguageSpec("ko", "한국어", "Korean", false),
        LanguageSpec("hi", "हिन्दी", "Hindi", false),
        LanguageSpec("bn", "বাংলা", "Bengali", false),
        LanguageSpec("ta", "தமிழ்", "Tamil", false),
        LanguageSpec("te", "తెలుగు", "Telugu", false),
        LanguageSpec("mr", "मराठी", "Marathi", false),
        LanguageSpec("gu", "ગુજરાતી", "Gujarati", false),
        LanguageSpec("pa", "ਪੰਜਾਬੀ", "Punjabi", false),
        LanguageSpec("vi", "Tiếng Việt", "Vietnamese", false),
        LanguageSpec("th", "ไทย", "Thai", false),
        LanguageSpec("id", "Bahasa Indonesia", "Indonesian", false),
        LanguageSpec("ms", "Bahasa Melayu", "Malay", false),
        LanguageSpec("tl", "Filipino", "Filipino (Tagalog)", false),
        LanguageSpec("sw", "Kiswahili", "Swahili", false),
        LanguageSpec("am", "አማርኛ", "Amharic", false),
        LanguageSpec("az", "Azərbaycanca", "Azerbaijani", false),
        LanguageSpec("uz", "Oʻzbekcha", "Uzbek", false)
    )

    val LANGUAGE_CODES: Set<String> = LANGUAGES.map { it.code }.toSet()

    private val RTL_CODES: Set<String> = LANGUAGES.filter { it.rtl }.map { it.code }.toSet()

    private var appCtx: Context? = null
    private val cache = ConcurrentHashMap<String, Map<String, String>>()

    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
        loadPack("en")
    }

    fun isRtl(lang: String): Boolean = lang in RTL_CODES

    fun findLanguage(code: String): LanguageSpec =
        LANGUAGES.firstOrNull { it.code == code } ?: LANGUAGES.first()

    private fun loadPack(code: String): Map<String, String> {
        cache[code]?.let { return it }
        val ctx = appCtx ?: return emptyMap()
        val safeCode = if (code in LANGUAGE_CODES) code else "en"
        val map = HashMap<String, String>()
        try {
            ctx.assets.open("i18n/$safeCode.json").bufferedReader(Charsets.UTF_8).use { br ->
                val obj = JSONObject(br.readText())
                val it = obj.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    map[k] = obj.optString(k, "")
                }
            }
        } catch (_: Exception) {
        }
        cache[safeCode] = map
        return map
    }

    fun t(key: String, lang: String): String {
        val safe = if (lang in LANGUAGE_CODES) lang else "en"
        val pack = loadPack(safe)
        pack[key]?.takeIf { it.isNotEmpty() }?.let { return it }
        if (safe != "en") {
            loadPack("en")[key]?.takeIf { it.isNotEmpty() }?.let { return it }
        }
        return key
    }

    fun tf(key: String, lang: String, vararg args: Any): String {
        var s = t(key, lang)
        args.forEachIndexed { i, v ->
            s = s.replace("{$i}", v.toString())
        }
        return s
    }

    fun actionLabel(type: String, lang: String): String = t("act_$type", lang)

    fun categoryLabel(cat: String, lang: String): String = t("cat_$cat", lang)

    fun formatEta(route: BuildingRoute, lang: String): String {
        val mins = route.estimateWalkMinutes()
        val sc = route.totalStepsCount()
        val minW = t("min_short", lang)
        val stepsW = t("steps_word", lang)
        return if (sc > 0) "~$mins $minW · $sc $stepsW" else "~$mins $minW"
    }

    fun formatElapsedParking(parkedAtMs: Long?, lang: String): String? {
        if (parkedAtMs == null || parkedAtMs <= 0L) return null
        val diffMin = maxOf(0L, (System.currentTimeMillis() - parkedAtMs) / 60_000L)
        val hrs = diffMin / 60L
        val mins = diffMin % 60L
        val minW = t("min_short", lang)
        return when {
            diffMin < 1L -> "🅿 ${t("parked_just_now", lang)}"
            hrs == 0L -> "🅿 ${tf("parked_ago", lang, "$mins$minW")}"
            else -> "🅿 ${tf("parked_ago", lang, "${hrs}h ${mins}$minW")}"
        }
    }

    fun formatFloor(f: Int, lang: String): String = when {
        f == 0 -> t("floor_ground", lang)
        f < 0 -> "${tf("floor_basement", lang, -f)} (B${-f})"
        else -> tf("floor_num", lang, f)
    }

    fun formatFloorShort(f: Int, lang: String): String = when {
        f == 0 -> if (lang == "ar") "أرضي" else "G"
        f < 0 -> "B${-f}"
        else -> (if (lang == "ar") "ط " else "F") + f
    }

    fun sideLabel(side: String?, lang: String): String = when (side) {
        "right" -> t("side_on_right", lang)
        "left" -> t("side_on_left", lang)
        else -> t("side_ahead", lang)
    }

    fun branchLabel(side: String?, lang: String): String = when (side) {
        "right" -> t("branch_right", lang)
        "left" -> t("branch_left", lang)
        else -> t("branch_center", lang)
    }

    fun distLabel(d: String?, lang: String): String {
        val sw = t("steps_word", lang)
        return when (d) {
            "short" -> "${t("dist_short", lang)} (~10 $sw)"
            "long" -> "${t("dist_long", lang)} (~50 $sw)"
            else -> "${t("dist_medium", lang)} (~25 $sw)"
        }
    }

    fun headingCardinal(deg: Int, lang: String): String {
        val dirs = if (lang == "ar") {
            arrayOf("ش", "ش.ق", "ق", "ج.ق", "ج", "ج.غ", "غ", "ش.غ")
        } else {
            arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        }
        val norm = ((deg % 360) + 360) % 360
        return dirs[((norm + 22) / 45) % 8]
    }

    fun sensorSourceLabel(source: String, running: Boolean, lang: String): String = if (lang == "ar") {
        when {
            !running -> "متوقف مؤقتاً"
            source == "hybrid" -> "حساس مدمج + حركة"
            source == "hw_step" -> "حساس خطوات مدمج"
            source == "vertical_imu" -> "حساس حركة ذكي"
            source == "accel" -> "حساس تسارع ذكي"
            else -> "عداد نشط"
        }
    } else {
        when {
            !running -> t("pause", lang)
            source == "hybrid" -> "HW + IMU"
            source == "hw_step" -> "HW Step Sensor"
            source == "vertical_imu" -> "Smart IMU"
            source == "accel" -> "Smart Accel"
            else -> t("steps_word", lang)
        }
    }

    fun sensitivityShort(sens: String, lang: String): String = when (sens) {
        "high" -> t("sens_high", lang)
        "low" -> t("sens_low", lang)
        else -> t("sens_normal", lang)
    }

    fun formatBytesHuman(bytes: Long): String = when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format("%.1f KB", bytes / 1024.0)
        else -> String.format("%.2f MB", bytes / (1024.0 * 1024.0))
    }
}
