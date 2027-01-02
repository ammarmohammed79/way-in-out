package com.wayinout.app

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets

enum class StepAction(
    val id: String,
    val qrCode: String,
    val isVertical: Boolean = false,
    val hasLength: Boolean = false,
    val hasSide: Boolean = false,
    val instantOneTap: Boolean = false,
    val padTone: String = "neutral"
) {
    STRAIGHT("straight", "s", hasLength = true, instantOneTap = true, padTone = "neutral"),
    TURN_LEFT("turn_left", "l", instantOneTap = true, padTone = "turn"),
    TURN_RIGHT("turn_right", "r", instantOneTap = true, padTone = "turn"),
    ELEVATOR("elevator", "e", isVertical = true, padTone = "vertical"),
    STAIRS("stairs", "t", isVertical = true, padTone = "vertical"),
    ESCALATOR("escalator", "c", isVertical = true, padTone = "vertical"),
    DOOR("door", "d", instantOneTap = true, padTone = "mark"),
    BRIDGE("bridge", "b", hasLength = true, padTone = "mark"),
    RAMP("ramp", "m", isVertical = true, padTone = "vertical"),
    INTERSECTION("intersection", "j", hasSide = true, padTone = "turn"),
    SECURITY("security", "g", instantOneTap = true, padTone = "mark"),
    LOBBY("lobby", "h", instantOneTap = true, padTone = "neutral"),
    LANDMARK("landmark", "k", hasSide = true, padTone = "mark"),
    PARKING("parking", "p", padTone = "neutral"),
    UTURN("uturn", "u", instantOneTap = true, padTone = "neutral");

    companion object {
        fun fromId(id: String?): StepAction = values().firstOrNull { it.id == id } ?: STRAIGHT
        fun fromQr(code: String?): StepAction = values().firstOrNull { it.qrCode == code } ?: STRAIGHT
    }
}

data class RouteStep(
    val id: String,
    val type: String,
    val floor: Int,
    val fromFloor: Int? = null,
    val toFloor: Int? = null,
    val dist: String? = null,
    val side: String? = null,
    val stepsCount: Int = 0,
    val heading: Int? = null,
    val note: String = "",
    val photoPath: String? = null,
    val audioPath: String? = null
) {
    fun action(): StepAction = StepAction.fromId(type)

    fun toJson(embedMedia: ((String) -> String?)? = null): JSONObject {
        val o = JSONObject()
        o.put("id", id)
        o.put("type", type)
        o.put("floor", floor)
        if (fromFloor != null) o.put("fromFloor", fromFloor)
        if (toFloor != null) o.put("toFloor", toFloor)
        if (!dist.isNullOrEmpty()) o.put("dist", dist)
        if (!side.isNullOrEmpty()) o.put("side", side)
        o.put("stepsCount", stepsCount)
        if (heading != null) o.put("heading", heading)
        if (note.isNotEmpty()) o.put("note", note)
        if (!photoPath.isNullOrEmpty()) {
            val outPhoto = embedMedia?.invoke(photoPath) ?: photoPath
            if (outPhoto.isNotEmpty()) o.put("photo", outPhoto)
        }
        if (!audioPath.isNullOrEmpty()) {
            val outAudio = embedMedia?.invoke(audioPath) ?: audioPath
            if (outAudio.isNotEmpty()) o.put("audio", outAudio)
        }
        return o
    }

    companion object {
        fun fromJson(o: JSONObject, importMedia: ((String, String) -> String?)? = null): RouteStep {
            val rawPhoto = o.optString("photo", "").ifEmpty { o.optString("photoPath", "") }
            val rawAudio = o.optString("audio", "").ifEmpty { o.optString("audioPath", "") }
            val resolvedPhoto = if (rawPhoto.isNotEmpty()) {
                if (rawPhoto.startsWith("data:") && importMedia != null) importMedia(rawPhoto, "jpg") else rawPhoto
            } else null
            val resolvedAudio = if (rawAudio.isNotEmpty()) {
                if (rawAudio.startsWith("data:") && importMedia != null) importMedia(rawAudio, "m4a") else rawAudio
            } else null
            return RouteStep(
                id = o.optString("id", "st-${System.nanoTime()}"),
                type = o.optString("type", "straight"),
                floor = o.optInt("floor", 0),
                fromFloor = if (o.has("fromFloor") && !o.isNull("fromFloor")) o.optInt("fromFloor") else null,
                toFloor = if (o.has("toFloor") && !o.isNull("toFloor")) o.optInt("toFloor") else null,
                dist = o.optString("dist", "").ifEmpty { null },
                side = o.optString("side", "").ifEmpty { null },
                stepsCount = o.optInt("stepsCount", 0),
                heading = if (o.has("heading") && !o.isNull("heading")) o.optInt("heading") else null,
                note = o.optString("note", ""),
                photoPath = resolvedPhoto,
                audioPath = resolvedAudio
            )
        }
    }
}

data class BuildingRoute(
    val id: String,
    val isDemo: Boolean = false,
    val building: String,
    val destination: String,
    val entrance: String = "Main Entrance",
    val buildingPhotoPath: String? = null,
    val startFloor: Int = 0,
    val updatedAt: String = "",
    var isFavorite: Boolean = false,
    var isArchived: Boolean = false,
    var routeNote: String = "",
    var category: String = "general",
    var parkedAtMs: Long? = null,
    val steps: MutableList<RouteStep> = mutableListOf()
) {
    fun endFloor(): Int {
        var f = startFloor
        for (s in steps) {
            if (s.action().isVertical && s.toFloor != null) f = s.toFloor
        }
        return f
    }

    fun totalStepsCount(): Int = steps.sumOf { it.stepsCount }

    fun estimateWalkMinutes(): Int {
        val sc = totalStepsCount()
        return if (sc > 0) maxOf(1, kotlin.math.round(sc / 95.0).toInt())
        else maxOf(1, kotlin.math.ceil(steps.size / 3.0).toInt())
    }

    fun isStepFree(): Boolean = steps.none { it.type == "stairs" || it.type == "escalator" }

    fun toJson(embedMedia: ((String) -> String?)? = null): JSONObject {
        val o = JSONObject()
        o.put("id", id)
        o.put("isDemo", isDemo)
        o.put("building", building)
        o.put("destination", destination)
        o.put("entrance", entrance)
        if (!buildingPhotoPath.isNullOrEmpty()) {
            val outPhoto = embedMedia?.invoke(buildingPhotoPath) ?: buildingPhotoPath
            if (outPhoto.isNotEmpty()) o.put("buildingPhoto", outPhoto)
        }
        o.put("startFloor", startFloor)
        o.put("updatedAt", updatedAt)
        o.put("isFavorite", isFavorite)
        if (isArchived) o.put("isArchived", true)
        if (routeNote.isNotEmpty()) o.put("routeNote", routeNote)
        o.put("category", category)
        if (parkedAtMs != null) o.put("parkedAtMs", parkedAtMs)
        val arr = JSONArray()
        for (s in steps) arr.put(s.toJson(embedMedia))
        o.put("steps", arr)
        return o
    }

    companion object {
        val CATEGORIES = listOf("general", "hospital", "parking", "government", "mall", "work")

        fun fromJson(o: JSONObject, importMedia: ((String, String) -> String?)? = null): BuildingRoute? {
            val building = o.optString("building", "").trim()
            val destination = o.optString("destination", "").trim()
            val arr = o.optJSONArray("steps") ?: return null
            if (building.isEmpty() || destination.isEmpty()) return null
            val rawBp = o.optString("buildingPhoto", "").ifEmpty { o.optString("buildingPhotoPath", "") }
            val resolvedBp = if (rawBp.isNotEmpty()) {
                if (rawBp.startsWith("data:") && importMedia != null) importMedia(rawBp, "jpg") else rawBp
            } else null
            val list = mutableListOf<RouteStep>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                list.add(RouteStep.fromJson(obj, importMedia))
            }
            val rawCat = o.optString("category", "general")
            val validCat = if (rawCat in CATEGORIES) rawCat else "general"
            val parkedAt = if (o.has("parkedAtMs") && !o.isNull("parkedAtMs")) o.optLong("parkedAtMs", 0L).takeIf { it > 0L } else null
            return BuildingRoute(
                id = o.optString("id", "rt-${System.currentTimeMillis()}"),
                isDemo = o.optBoolean("isDemo", false),
                building = building,
                destination = destination,
                entrance = o.optString("entrance", "Main Entrance"),
                buildingPhotoPath = resolvedBp,
                startFloor = o.optInt("startFloor", 0),
                updatedAt = o.optString("updatedAt", ""),
                isFavorite = o.optBoolean("isFavorite", false),
                isArchived = o.optBoolean("isArchived", false),
                routeNote = o.optString("routeNote", ""),
                category = validCat,
                parkedAtMs = parkedAt,
                steps = list
            )
        }
    }
}

data class GuidedStep(
    val id: String,
    val sourceStepIndex: Int,
    val type: String,
    val floor: Int,
    val badge: String,
    val tone: String,
    val title: String,
    val detail: String,
    val stepsCount: Int = 0,
    val mirrorChip: String? = null,
    val photoPath: String? = null,
    val audioPath: String? = null
)

data class AppPrefs(
    var lang: String = "en",
    var themeMode: String = "auto", // "auto" | "light" | "dark"
    var palette: String = "coral",  // "coral" | "ocean" | "emerald" | "violet" | "rose" | "gold"
    var textScale: String = "normal", // "normal" | "large"
    var sensitivity: String = "normal", // "low" | "normal" | "high"
    var autoGuideSteps: Boolean = true,
    var hapticTurnAlert: Boolean = true,
    var turnAlertPct: Int = 85,
    var compassEnabled: Boolean = true,
    var barometerEnabled: Boolean = true,
    var defaultOneTap: Boolean = false,
    var voiceEnabled: Boolean = false,
    var keepAwake: Boolean = true,
    var liveNotif: Boolean = false,
    var defaultStartFloor: Int = 0,
    var instantNoPreviewCamera: Boolean = true,
    var sttLang: String = "auto", // "auto" | "ar" | "en"
    var autoPlayVoiceNotes: Boolean = false,
    var volumeKeysMode: Boolean = false,
    var autoAdvanceGuide: Boolean = false,
    var dockStyle: String = "liquid", // "liquid" | "floating" | "classic"
    var dockShowLabels: Boolean = true,
    var dockShape: String = "pill", // "pill" | "rounded" | "compact"
    var dockPosition: String = "bottom", // "bottom" | "top" | "left" | "right"
    var dockSize: String = "medium", // "small" | "medium" | "large"
    var appLayout: String = "classic", // "classic" | "bento" | "glass" | "map_first" | "compact" | "brutalist"
    var glanceableWalkMode: Boolean = false,
    var savedPhotoBackdrop: Boolean = true
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("themeMode", themeMode)
        put("palette", palette)
        put("appLayout", appLayout)
        put("textScale", textScale)
        put("hapticTurnAlert", hapticTurnAlert)
        put("turnAlertPct", turnAlertPct)
        put("compassEnabled", compassEnabled)
        put("barometerEnabled", barometerEnabled)
        put("autoGuideSteps", autoGuideSteps)
        put("defaultOneTap", defaultOneTap)
        put("voiceEnabled", voiceEnabled)
        put("keepAwake", keepAwake)
        put("liveNotif", liveNotif)
        put("defaultStartFloor", defaultStartFloor)
        put("instantNoPreviewCamera", instantNoPreviewCamera)
        put("sttLang", sttLang)
        put("autoPlayVoiceNotes", autoPlayVoiceNotes)
        put("volumeKeysMode", volumeKeysMode)
        put("autoAdvanceGuide", autoAdvanceGuide)
        put("dockStyle", dockStyle)
        put("dockShowLabels", dockShowLabels)
        put("dockShape", dockShape)
        put("dockPosition", dockPosition)
        put("dockSize", dockSize)
        put("glanceableWalkMode", glanceableWalkMode)
        put("savedPhotoBackdrop", savedPhotoBackdrop)
    }

    fun applyFromJson(o: JSONObject, langOverride: String? = null, sensOverride: String? = null) {
        o.optString("themeMode", "").takeIf { it in setOf("auto", "light", "dark") }?.let { themeMode = it }
        o.optString("palette", "").takeIf { it in ThemeEngine.PALETTE_IDS }?.let { palette = it }
        o.optString("appLayout", "").takeIf { it in ThemeEngine.LAYOUT_IDS }?.let { appLayout = it }
        o.optString("textScale", "").takeIf { it in setOf("normal", "large") }?.let { textScale = it }
        if (o.has("hapticTurnAlert")) hapticTurnAlert = o.optBoolean("hapticTurnAlert", true)
        if (o.has("turnAlertPct")) turnAlertPct = o.optInt("turnAlertPct", 85).coerceIn(70, 95)
        if (o.has("compassEnabled")) compassEnabled = o.optBoolean("compassEnabled", true)
        if (o.has("barometerEnabled")) barometerEnabled = o.optBoolean("barometerEnabled", true)
        if (o.has("autoGuideSteps")) autoGuideSteps = o.optBoolean("autoGuideSteps", true)
        if (o.has("defaultOneTap")) defaultOneTap = o.optBoolean("defaultOneTap", false)
        if (o.has("voiceEnabled")) voiceEnabled = o.optBoolean("voiceEnabled", false)
        if (o.has("keepAwake")) keepAwake = o.optBoolean("keepAwake", true)
        if (o.has("liveNotif")) liveNotif = o.optBoolean("liveNotif", false)
        if (o.has("defaultStartFloor")) defaultStartFloor = o.optInt("defaultStartFloor", 0)
        if (o.has("instantNoPreviewCamera")) instantNoPreviewCamera = o.optBoolean("instantNoPreviewCamera", true)
        o.optString("sttLang", "").takeIf { it in setOf("auto", "ar", "en") }?.let { sttLang = it }
        if (o.has("autoPlayVoiceNotes")) autoPlayVoiceNotes = o.optBoolean("autoPlayVoiceNotes", false)
        if (o.has("volumeKeysMode")) volumeKeysMode = o.optBoolean("volumeKeysMode", false)
        if (o.has("autoAdvanceGuide")) autoAdvanceGuide = o.optBoolean("autoAdvanceGuide", false)
        o.optString("dockStyle", "").takeIf { it in setOf("expressive", "liquid", "floating", "classic") }?.let { dockStyle = it }
        if (o.has("dockShowLabels")) dockShowLabels = o.optBoolean("dockShowLabels", true)
        o.optString("dockShape", "").takeIf { it in setOf("pill", "rounded", "compact") }?.let { dockShape = it }
        o.optString("dockPosition", "").takeIf { it in setOf("bottom", "top", "left", "right") }?.let { dockPosition = it }
        o.optString("dockSize", "").takeIf { it in setOf("small", "medium", "large") }?.let { dockSize = it }
        if (o.has("glanceableWalkMode")) glanceableWalkMode = o.optBoolean("glanceableWalkMode", false)
        if (o.has("savedPhotoBackdrop")) savedPhotoBackdrop = o.optBoolean("savedPhotoBackdrop", true)
        if (langOverride != null && langOverride in Strings.LANGUAGE_CODES) lang = langOverride
        if (sensOverride in setOf("low", "normal", "high") && sensOverride != null) sensitivity = sensOverride
    }
}

object RouteEngine {

    val FLOOR_OPTIONS = listOf(-3, -2, -1, 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 15, 20)

    fun createDemoRoutes(): MutableList<BuildingRoute> = mutableListOf(
        BuildingRoute(
            id = "demo-hospital-eye",
            isDemo = true,
            building = "City General Medical Center",
            destination = "Ophthalmology Clinic — Room 304",
            entrance = "Main Entrance (East Lobby)",
            startFloor = 0,
            updatedAt = "2026-12-20T09:30:00Z",
            category = "hospital",
            steps = mutableListOf(
                RouteStep("s1", "straight", 0, dist = "medium", stepsCount = 25, note = "Walk straight across the main atrium"),
                RouteStep("s2", "landmark", 0, side = "right", stepsCount = 10, note = "Reception Desk & Outpatient Pharmacy"),
                RouteStep("s3", "turn_right", 0, stepsCount = 8, note = "At the green overhead directory sign"),
                RouteStep("s4", "door", 0, stepsCount = 12, note = "Double glass doors into Elevator Hall"),
                RouteStep("s5", "elevator", 0, fromFloor = 0, toFloor = 3, note = "Elevator Bank B (Clinics)"),
                RouteStep("s6", "turn_left", 3, stepsCount = 6, note = "Immediately after stepping out of the elevator"),
                RouteStep("s7", "straight", 3, dist = "long", stepsCount = 45, note = "Blue Wing main corridor"),
                RouteStep("s8", "landmark", 3, side = "left", stepsCount = 14, note = "Coffee kiosk & waiting lounge"),
                RouteStep("s9", "door", 3, stepsCount = 10, note = "Room 304 — Eye Clinic Check-in")
            )
        ),
        BuildingRoute(
            id = "demo-civic-center",
            isDemo = true,
            building = "Metro Civic Services Complex",
            destination = "Passport Renewal Desk — Window 12",
            entrance = "South Visitor Gate",
            startFloor = 0,
            updatedAt = "2026-12-22T11:15:00Z",
            category = "government",
            steps = mutableListOf(
                RouteStep("p1", "security", 0, stepsCount = 10, note = "Security screening turnstiles"),
                RouteStep("p2", "turn_left", 0, stepsCount = 12, note = "Head toward West Wing signage"),
                RouteStep("p3", "landmark", 0, side = "left", stepsCount = 14, note = "Document copy & photo booth"),
                RouteStep("p4", "stairs", 0, fromFloor = 0, toFloor = 1, stepsCount = 22, note = "Wide marble staircase"),
                RouteStep("p5", "bridge", 1, dist = "medium", stepsCount = 30, note = "Glass skybridge connecting wings"),
                RouteStep("p6", "stairs", 1, fromFloor = 1, toFloor = 2, stepsCount = 20, note = "Side stairwell next to water fountain"),
                RouteStep("p7", "turn_right", 2, stepsCount = 10, note = "Follow arrows to Public Services Hall"),
                RouteStep("p8", "door", 2, stepsCount = 12, note = "Passport Hall entrance — Window 12")
            )
        )
    )

    fun mirrorSide(side: String?): String = when (side) {
        "right" -> "left"
        "left" -> "right"
        else -> "front"
    }

    fun buildGuidedSteps(route: BuildingRoute, mode: String, lang: String): List<GuidedStep> {
        val ar = lang == "ar"
        val out = mutableListOf<GuidedStep>()
        val startF = route.startFloor
        val endF = route.endFloor()
        val ent = route.entrance.ifBlank { if (ar) "المدخل الرئيسي" else "Main Entrance" }

        if (mode == "go") {
            out.add(
                GuidedStep(
                    id = "start", sourceStepIndex = -1, type = "start", floor = startF,
                    badge = if (ar) "البداية" else "Start", tone = "go",
                    title = (if (ar) "ابدأ من: " else "Start at ") + ent,
                    detail = Strings.formatFloor(startF, lang) + " · " + (if (ar) "متجه إلى " else "Heading to ") + route.destination,
                    photoPath = route.buildingPhotoPath
                )
            )
            route.steps.forEachIndexed { idx, s -> out.add(formatInboundStep(s, idx, lang)) }
            out.add(
                GuidedStep(
                    id = "finish", sourceStepIndex = route.steps.size, type = "finish", floor = endF,
                    badge = if (ar) "وصلت" else "Arrived", tone = "ok",
                    title = (if (ar) "وصلت إلى: " else "Arrived at ") + route.destination,
                    detail = Strings.formatFloor(endF, lang) + " · " + (if (ar) "بدّل إلى طريق الخروج عند المغادرة." else "Switch to Exit Path whenever you are ready to leave.")
                )
            )
        } else {
            out.add(
                GuidedStep(
                    id = "exit-start", sourceStepIndex = route.steps.size, type = "start", floor = endF,
                    badge = if (ar) "بدء الخروج" else "Exit Start", tone = "primary",
                    title = (if (ar) "استدر للخلف للخروج من: " else "Turn around to exit ") + route.destination,
                    detail = Strings.formatFloor(endF, lang) + " · " + (if (ar) "تم عكس الانعطافات والطوابق والمعالم تلقائياً نحو " else "All turns, floors, and landmarks are mirrored back to ") + ent,
                    mirrorChip = if (ar) "معكوس تلقائياً" else "Auto-reversed"
                )
            )
            for (i in route.steps.indices.reversed()) {
                out.add(formatReversedExitStep(route.steps[i], i, lang))
            }
            out.add(
                GuidedStep(
                    id = "exit-finish", sourceStepIndex = -1, type = "finish", floor = startF,
                    badge = if (ar) "المخرج" else "Exit Reached", tone = "ok",
                    title = (if (ar) "وصلت إلى: " else "Reached ") + ent,
                    detail = Strings.formatFloor(startF, lang) + (if (ar) " — الحمد لله على السلامة!" else " — you made it out!"),
                    photoPath = route.buildingPhotoPath
                )
            )
        }
        return out
    }

    fun formatInboundStep(s: RouteStep, idx: Int, lang: String): GuidedStep {
        val ar = lang == "ar"
        val sc = s.stepsCount
        val stepsWord = Strings.t("steps_word", lang)
        fun mk(badge: String, tone: String, title: String, detail: String, floor: Int = s.floor, type: String = s.type, mirror: String? = null) =
            GuidedStep(s.id, idx, type, floor, badge, tone, title, detail, sc, mirror, s.photoPath, s.audioPath)

        return when (s.type) {
            "straight" -> mk(
                Strings.actionLabel("straight", lang), "neutral",
                if (ar) "سِر للأمام مباشرة" else "Walk straight ahead",
                (if (s.note.isNotEmpty()) "${s.note} · " else "") + (if (sc > 0) "$sc $stepsWord" else Strings.distLabel(s.dist, lang))
            )
            "turn_right" -> mk(
                Strings.actionLabel("turn_right", lang), "go",
                if (ar) "انعطف يميناً" else "Turn right",
                s.note.ifEmpty { if (ar) "خذ الممر نحو اليمين" else "Take the corridor on your right" }
            )
            "turn_left" -> mk(
                Strings.actionLabel("turn_left", lang), "go",
                if (ar) "انعطف يساراً" else "Turn left",
                s.note.ifEmpty { if (ar) "خذ الممر نحو اليسار" else "Take the corridor on your left" }
            )
            "uturn" -> mk(
                Strings.actionLabel("uturn", lang), "warn",
                if (ar) "التفّ للخلف (180°)" else "Make a U-turn",
                s.note.ifEmpty { if (ar) "عد إلى الممر الموازي" else "Turn 180° into the parallel corridor" }
            )
            "elevator", "stairs", "escalator", "ramp" -> {
                val fromF = s.fromFloor ?: s.floor
                val toF = s.toFloor ?: (fromF + 1)
                val up = toF > fromF
                val verb = when (s.type) {
                    "elevator" -> if (ar) (if (up) "اصعد بالمصعد" else "انزل بالمصعد") else ("Elevator " + if (up) "up" else "down")
                    "stairs" -> if (ar) (if (up) "اصعد الدرج" else "انزل الدرج") else (if (up) "Go up stairs" else "Go down stairs")
                    "escalator" -> if (ar) (if (up) "اصعد السلم الكهربائي" else "انزل السلم الكهربائي") else ("Escalator " + if (up) "up" else "down")
                    else -> if (ar) (if (up) "اصعد المنحدر" else "انزل المنحدر") else ("Follow ramp " + if (up) "up" else "down")
                }
                mk(
                    Strings.actionLabel(s.type, lang), "warn",
                    verb + (if (ar) " إلى " else " to ") + Strings.formatFloor(toF, lang),
                    (if (s.note.isNotEmpty()) "${s.note} · " else "") + Strings.formatFloorShort(fromF, lang) + " → " + Strings.formatFloorShort(toF, lang),
                    floor = fromF
                )
            }
            "door" -> mk(
                Strings.actionLabel("door", lang), "neutral",
                (if (ar) "اعبر الباب: " else "Go through ") + s.note.ifEmpty { if (ar) "الباب أمامك" else "door ahead" },
                Strings.formatFloor(s.floor, lang)
            )
            "bridge" -> mk(
                Strings.actionLabel("bridge", lang), "go",
                (if (ar) "اعبر الممر: " else "Cross ") + s.note.ifEmpty { if (ar) "الجسر الداخلي" else "connecting corridor" },
                if (sc > 0) "$sc $stepsWord" else Strings.distLabel(s.dist, lang)
            )
            "intersection" -> mk(
                Strings.actionLabel("intersection", lang), "go",
                (if (ar) "اتجه عبر " else "Take the ") + Strings.branchLabel(s.side, lang),
                s.note.ifEmpty { if (ar) "عند تقاطع الممرات" else "At the corridor intersection" }
            )
            "security" -> mk(
                Strings.actionLabel("security", lang), "neutral",
                (if (ar) "مرّ عبر: " else "Pass ") + s.note.ifEmpty { if (ar) "نقطة الأمن / الاستعلامات" else "security / reception" },
                Strings.formatFloor(s.floor, lang)
            )
            "lobby" -> mk(
                Strings.actionLabel("lobby", lang), "neutral",
                (if (ar) "اعبر: " else "Cross ") + s.note.ifEmpty { if (ar) "البهو / الصالة" else "lobby / hall" },
                Strings.formatFloor(s.floor, lang)
            )
            "parking" -> mk(
                Strings.actionLabel("parking", lang), "ok",
                s.note.ifEmpty { if (ar) "موقع السيارة / الموقف" else "Parking zone / pillar" },
                Strings.formatFloor(s.floor, lang)
            )
            "landmark" -> mk(
                Strings.actionLabel("landmark", lang), "ok",
                s.note.ifEmpty { if (ar) "معلم مميز" else "Visual landmark" },
                (if (ar) "ستجد هذا المعلم " else "Confirm this landmark is ") + Strings.sideLabel(s.side, lang),
                mirror = Strings.sideLabel(s.side, lang)
            )
            else -> mk(Strings.t("tab_steps", lang), "neutral", s.note, "")
        }
    }

    fun formatReversedExitStep(s: RouteStep, idx: Int, lang: String): GuidedStep {
        val ar = lang == "ar"
        val sc = s.stepsCount
        val stepsWord = Strings.t("steps_word", lang)
        fun mk(badge: String, tone: String, title: String, detail: String, floor: Int = s.floor, type: String = s.type, mirror: String? = null) =
            GuidedStep("${s.id}-rev", idx, type, floor, badge, tone, title, detail, sc, mirror, s.photoPath, s.audioPath)

        return when (s.type) {
            "straight" -> mk(
                if (ar) "عودة مستقيمة" else "Straight Back", "neutral",
                if (ar) "عُد للأمام مباشرة" else "Walk straight back",
                (if (s.note.isNotEmpty()) "${s.note} · " else "") + (if (sc > 0) "$sc $stepsWord" else Strings.distLabel(s.dist, lang))
            )
            "turn_right" -> mk(
                Strings.actionLabel("turn_left", lang), "primary",
                if (ar) "انعطف يساراً" else "Turn left",
                s.note.ifEmpty { if (ar) "للعودة إلى المسار السابق" else "Turn left to retrace your path" },
                type = "turn_left",
                mirror = if (ar) "معكوس من يمين" else "Mirrored from Right"
            )
            "turn_left" -> mk(
                Strings.actionLabel("turn_right", lang), "primary",
                if (ar) "انعطف يميناً" else "Turn right",
                s.note.ifEmpty { if (ar) "للعودة إلى المسار السابق" else "Turn right to retrace your path" },
                type = "turn_right",
                mirror = if (ar) "معكوس من يسار" else "Mirrored from Left"
            )
            "uturn" -> mk(
                Strings.actionLabel("uturn", lang), "warn",
                if (ar) "التفّ للخلف (180°)" else "Make a U-turn",
                s.note.ifEmpty { if (ar) "اعكس اتجاهك للخروج" else "Reverse direction to continue out" }
            )
            "elevator", "stairs", "escalator", "ramp" -> {
                val fromF = s.toFloor ?: (s.floor + 1)
                val toF = s.fromFloor ?: s.floor
                val up = toF > fromF
                val verb = when (s.type) {
                    "elevator" -> if (ar) (if (up) "اصعد بالمصعد" else "انزل بالمصعد") else ("Elevator " + if (up) "up" else "down")
                    "stairs" -> if (ar) (if (up) "اصعد الدرج" else "انزل الدرج") else (if (up) "Go up stairs" else "Go down stairs")
                    "escalator" -> if (ar) (if (up) "اصعد السلم الكهربائي" else "انزل السلم الكهربائي") else ("Escalator " + if (up) "up" else "down")
                    else -> if (ar) (if (up) "اصعد المنحدر" else "انزل المنحدر") else ("Follow ramp " + if (up) "up" else "down")
                }
                mk(
                    Strings.actionLabel(s.type, lang), "warn",
                    verb + (if (ar) " إلى " else " to ") + Strings.formatFloor(toF, lang),
                    (if (s.note.isNotEmpty()) "${s.note} · " else "") + Strings.formatFloorShort(fromF, lang) + " → " + Strings.formatFloorShort(toF, lang),
                    floor = fromF,
                    mirror = if (ar) "معكوس" else "Reversed"
                )
            }
            "door" -> mk(
                if (ar) "باب الخروج" else "Exit Door", "neutral",
                (if (ar) "اخرج عبر: " else "Exit through ") + s.note.ifEmpty { if (ar) "الباب" else "door" },
                Strings.formatFloor(s.floor, lang)
            )
            "bridge" -> mk(
                Strings.actionLabel("bridge", lang), "primary",
                (if (ar) "عُد عبر: " else "Cross back over ") + s.note.ifEmpty { if (ar) "الممر الرابط" else "connecting corridor" },
                if (sc > 0) "$sc $stepsWord" else Strings.distLabel(s.dist, lang)
            )
            "intersection" -> {
                val rev = mirrorSide(s.side)
                mk(
                    Strings.actionLabel("intersection", lang), "primary",
                    (if (ar) "اتجه عبر " else "Take the ") + Strings.branchLabel(rev, lang),
                    s.note.ifEmpty { if (ar) "عند تقاطع الممرات" else "At the corridor intersection" },
                    mirror = if (s.side != "front") (if (ar) "معكوس تلقائياً" else "Mirrored") else null
                )
            }
            "security" -> mk(
                Strings.actionLabel("security", lang), "neutral",
                (if (ar) "اخرج عبر: " else "Exit past ") + s.note.ifEmpty { if (ar) "نقطة الأمن" else "security / reception" },
                Strings.formatFloor(s.floor, lang)
            )
            "lobby" -> mk(
                Strings.actionLabel("lobby", lang), "neutral",
                (if (ar) "عُد عبر: " else "Cross back through ") + s.note.ifEmpty { if (ar) "البهو" else "lobby / hall" },
                Strings.formatFloor(s.floor, lang)
            )
            "parking" -> mk(
                Strings.actionLabel("parking", lang), "ok",
                (if (ar) "عُد إلى موقف سيارتك: " else "Return to parked spot: ") + s.note,
                Strings.formatFloor(s.floor, lang)
            )
            "landmark" -> {
                val rev = mirrorSide(s.side)
                mk(
                    Strings.actionLabel("landmark", lang), "ok",
                    (if (ar) "ستمرّ بجانب: " else "Pass ") + s.note.ifEmpty { if (ar) "المعلم" else "saved landmark" },
                    (if (ar) "سيكون الآن " else "Now appears ") + Strings.sideLabel(rev, lang),
                    mirror = if (s.side != "front") Strings.sideLabel(rev, lang) else null
                )
            }
            else -> mk(Strings.t("tab_steps", lang), "neutral", s.note, "")
        }
    }

    fun buildDirectionsText(route: BuildingRoute, mode: String, lang: String): String {
        val steps = buildGuidedSteps(route, mode, lang)
        val heading = if (mode == "exit") Strings.t("exit_path", lang) else Strings.t("go_path", lang)
        val sb = StringBuilder()
        sb.append("Way In Out: ").append(route.building).append(" — ").append(route.destination).append("\n")
        sb.append(heading).append(":\n")
        steps.forEachIndexed { idx, s ->
            sb.append("${idx + 1}. [${Strings.formatFloor(s.floor, lang)}] ${s.title}")
            if (s.stepsCount > 0) sb.append(" (~${s.stepsCount} ${Strings.t("steps_word", lang)})")
            if (s.detail.isNotEmpty()) sb.append(" — ${s.detail}")
            sb.append("\n")
        }
        return sb.toString().trim()
    }

    fun encodeShareCode(route: BuildingRoute): String {
        val arr = JSONArray()
        arr.put(route.building.take(40))
        arr.put(route.destination.take(40))
        arr.put(route.entrance.ifBlank { "Main" }.take(28))
        arr.put(route.startFloor)
        val stepsArr = JSONArray()
        for (st in route.steps) {
            val row = JSONArray()
            row.put(st.action().qrCode)
            row.put(st.floor)
            row.put(st.toFloor ?: "")
            row.put(st.side?.firstOrNull()?.toString() ?: "")
            row.put(st.stepsCount)
            row.put(st.note.take(28))
            stepsArr.put(row)
        }
        arr.put(stepsArr)
        val bytes = arr.toString().toByteArray(StandardCharsets.UTF_8)
        return "WIO1:" + Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    fun decodeShareCode(code: String): BuildingRoute? {
        val trimmed = code.trim()
        if (!trimmed.startsWith("WIO1:")) return null
        return try {
            val bytes = Base64.decode(trimmed.substring(5), Base64.DEFAULT)
            val arr = JSONArray(String(bytes, StandardCharsets.UTF_8))
            if (arr.length() < 5) return null
            val stepsArr = arr.optJSONArray(4) ?: return null
            val steps = mutableListOf<RouteStep>()
            val sideMap = mapOf("l" to "left", "r" to "right", "f" to "front")
            val ts = System.currentTimeMillis()
            for (i in 0 until stepsArr.length()) {
                val r = stepsArr.optJSONArray(i) ?: continue
                val act = StepAction.fromQr(r.optString(0, "s"))
                val fl = r.optInt(1, 0)
                val rawTo = r.optString(2, "")
                val toF = rawTo.toIntOrNull()
                val side = sideMap[r.optString(3, "")]
                val sc = r.optInt(4, 0)
                val note = r.optString(5, "")
                steps.add(
                    RouteStep(
                        id = "qst-$i-$ts",
                        type = act.id,
                        floor = fl,
                        fromFloor = if (toF != null) fl else null,
                        toFloor = toF,
                        side = side,
                        stepsCount = sc,
                        note = note
                    )
                )
            }
            BuildingRoute(
                id = "qr-$ts",
                isDemo = false,
                building = arr.optString(0, "Building"),
                destination = arr.optString(1, "Destination"),
                entrance = arr.optString(2, "Main Entrance"),
                startFloor = arr.optInt(3, 0),
                steps = steps
            )
        } catch (_: Exception) {
            null
        }
    }
}
