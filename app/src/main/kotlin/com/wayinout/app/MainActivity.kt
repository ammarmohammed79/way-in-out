package com.wayinout.app

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class MainActivity : Activity(), SensorEngine.Listener, SettingsScreen.Host {

    companion object {
        private const val REQ_CAMERA = 1001
        private const val REQ_GALLERY = 1002
        private const val REQ_SPEECH = 1003
        private const val REQ_BACKUP_SAVE = 1004
        private const val REQ_BACKUP_RESTORE = 1005
        private const val PERM_ACTIVITY = 2001
        private const val PERM_AUDIO = 2002
        private const val PERM_NOTIF = 2003
    }

    override lateinit var db: RouteDatabase
    override lateinit var prefs: AppPrefs
    override var routes: MutableList<BuildingRoute> = mutableListOf()
    override lateinit var tc: ThemeColors

    private lateinit var sensors: SensorEngine
    private lateinit var media: MediaHelper

    // Navigation & Guide State
    private var activeTab = "guide"
    private var selectedRouteId: String? = null
    private var guideMode = "exit"
    private var guideStepIdx = 0
    private var guideSubView = "steps" // "steps" | "map2d" | "stack"
    private var selectedMapFloor: Int? = null
    private var libraryQuery = ""

    // Recorder Draft State
    private var editingRouteId: String? = null
    private var draftActive = false
    private var oneTapFast = false
    private var recSubTab = "steps" // "steps" | "map"
    private var draftBuilding = ""
    private var draftDestination = ""
    private var draftEntrance = "Main Entrance"
    private var draftBuildingPhoto: String? = null
    private var draftStartFloor = 0
    private var draftSteps: MutableList<RouteStep> = mutableListOf()

    // Live Sensor & Pedometer State
    private var pedRecRunning = false
    private var pedRecSegment = 0
    private var pedGuideRunning = true
    private var pedGuideSteps = 0
    private var pedGuideStepStart = 0
    private var alertedForStepIdx = -1
    private var currentHeading: Int? = null
    private var refHeading: Int? = null
    private var pendingAutoTurn: String? = null
    private var pendingBaroDelta = 0
    private var askedActivityPerm = false

    // Active Sheet / Async Slots
    private var activeCameraSlot = "step" // "building" | "parking" | "step"
    private var pendingBackupJson: String? = null
    private var pendingVoiceRecordAfterPerm = false
    private var activeComposer: Dialogs.StepComposerController? = null
    private var activeParking: Dialogs.ParkingSheetController? = null

    // Live-updated View references (to update Steps/Compass without rebuilding the full scroll view!)
    private lateinit var rootLayout: LinearLayout
    private lateinit var contentHost: FrameLayout
    private lateinit var bottomNavBar: LinearLayout
    private var guideStepsChipTv: TextView? = null
    private var guideCompassChipTv: TextView? = null
    private var guideTurnAlertBox: View? = null
    private var recSegNumTv: TextView? = null
    private var recTotalTv: TextView? = null
    private var recSensorSrcTv: TextView? = null
    private var recCompassChipTv: TextView? = null
    private var recAutoTurnBanner: LinearLayout? = null
    private var recAutoTurnTv: TextView? = null
    private var recBaroBanner: LinearLayout? = null
    private var recBaroTv: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = RouteDatabase(this)
        prefs = db.loadPrefs()
        routes = db.loadRoutes()
        selectedRouteId = routes.firstOrNull()?.id
        oneTapFast = prefs.defaultOneTap
        pedGuideRunning = prefs.autoGuideSteps
        draftStartFloor = prefs.defaultStartFloor

        sensors = SensorEngine(this).apply {
            sensitivity = prefs.sensitivity
            listener = this@MainActivity
        }
        media = MediaHelper(this, db).apply {
            setTtsLanguage(prefs.lang)
        }
        WalkingService.createChannel(this)

        buildShell()
        refreshThemeAndUi()
        syncSensors()
        syncWakeLock()
    }

    private fun buildShell() {
        tc = ThemeEngine.colors(prefs, ThemeEngine.isSystemNight(this))
        rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(tc.bg)
            layoutDirection = if (prefs.lang == "ar") View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            setOnApplyWindowInsetsListener { v, insets ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val bars = insets.getInsets(WindowInsets.Type.systemBars())
                    v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                } else {
                    @Suppress("DEPRECATION")
                    v.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop, insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
                }
                insets
            }
        }
        setContentView(rootLayout)
        rebuildChrome()
    }

    private fun rebuildChrome() {
        tc = ThemeEngine.colors(prefs, ThemeEngine.isSystemNight(this))
        ThemeEngine.applySystemBars(this, tc)
        rootLayout.setBackgroundColor(tc.bg)
        rootLayout.layoutDirection = if (prefs.lang == "ar") View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        rootLayout.removeAllViews()

        val dp = { v: Float -> ThemeEngine.dp(this, v) }
        val dpF = { v: Float -> ThemeEngine.dpF(this, v) }

        // Top App Bar
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(tc.bg)
            setPadding(dp(16f), dp(10f), dp(16f), dp(10f))
        }
        topBar.addView(ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher)
            scaleType = ImageView.ScaleType.CENTER_CROP
        }, LinearLayout.LayoutParams(dp(34f), dp(34f)).apply { marginEnd = dp(10f) })
        topBar.addView(TextView(this).apply {
            text = "Way In Out"
            setTextColor(tc.text)
            textSize = 18f * tc.textScaleMul
            setTypeface(typeface, Typeface.BOLD)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val newBtn = FrameLayout(this).apply {
            background = ThemeEngine.rippleBg(tc.surfaceTonal, dpF(99f), if (tc.isDark) 0x33FFFFFF else 0x22000000)
            isClickable = true
            addView(ImageView(this@MainActivity).apply {
                setImageDrawable(AppIcons.create(this@MainActivity, "plus", tc.text, 20f))
            }, FrameLayout.LayoutParams(dp(20f), dp(20f), Gravity.CENTER))
            setOnClickListener {
                resetDraft()
                switchTab("record")
            }
        }
        topBar.addView(newBtn, LinearLayout.LayoutParams(dp(40f), dp(40f)))
        rootLayout.addView(topBar)
        rootLayout.addView(View(this).apply {
            setBackgroundColor(tc.outline)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1f).coerceAtLeast(1))
        })

        // Main Content Host
        contentHost = FrameLayout(this)
        rootLayout.addView(contentHost, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        // Bottom Navigation Divider + Bar
        rootLayout.addView(View(this).apply {
            setBackgroundColor(tc.outline)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1f).coerceAtLeast(1))
        })
        bottomNavBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(tc.surface)
            setPadding(dp(8f), dp(6f), dp(8f), dp(8f))
        }
        rootLayout.addView(bottomNavBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(68f)))
    }

    private fun renderBottomNav() {
        val dp = { v: Float -> ThemeEngine.dp(this, v) }
        val dpF = { v: Float -> ThemeEngine.dpF(this, v) }
        val lang = prefs.lang
        bottomNavBar.removeAllViews()

        val tabs = listOf(
            Triple("guide", "guide", "nav_guide"),
            Triple("record", "record", "nav_record"),
            Triple("library", "saved", "nav_saved"),
            Triple("settings", "settings", "nav_settings")
        )
        for ((id, icon, key) in tabs) {
            val active = activeTab == id
            val btn = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                setOnClickListener { switchTab(id) }
            }
            val pill = FrameLayout(this).apply {
                background = if (active) ThemeEngine.roundedBg(tc.primarySoft, dpF(99f)) else null
            }
            pill.addView(ImageView(this).apply {
                setImageDrawable(AppIcons.create(this@MainActivity, icon, if (active) tc.primaryOnSoft else tc.textMuted, 20f))
            }, FrameLayout.LayoutParams(dp(20f), dp(20f), Gravity.CENTER))

            if (id == "library") {
                val badge = TextView(this).apply {
                    text = routes.size.toString()
                    setTextColor(tc.primaryFg)
                    textSize = 9.5f
                    setTypeface(typeface, Typeface.BOLD)
                    gravity = Gravity.CENTER
                    background = ThemeEngine.roundedBg(tc.primary, dpF(99f))
                    setPadding(dp(4f), 0, dp(4f), 0)
                    minWidth = dp(16f)
                }
                pill.addView(badge, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(16f), Gravity.TOP or Gravity.END).apply {
                    marginEnd = dp(6f)
                })
            }
            btn.addView(pill, LinearLayout.LayoutParams(dp(58f), dp(30f)))
            btn.addView(TextView(this).apply {
                text = Strings.t(key, lang)
                setTextColor(if (active) tc.text else tc.textMuted)
                textSize = 11.5f * tc.textScaleMul
                setTypeface(typeface, Typeface.BOLD)
                setPadding(0, dp(2f), 0, 0)
            })
            bottomNavBar.addView(btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        }
    }

    private fun refreshThemeAndUi() {
        rebuildChrome()
        renderActiveTab()
    }

    private fun switchTab(tab: String) {
        activeTab = tab
        syncSensors()
        syncWakeLock()
        syncLiveNotification()
        renderActiveTab()
    }

    private fun renderActiveTab() {
        renderBottomNav()
        clearLiveRefs()
        contentHost.removeAllViews()
        val view = when (activeTab) {
            "record" -> buildRecordView()
            "library" -> buildLibraryView()
            "settings" -> SettingsScreen.build(this, this)
            else -> buildGuideView()
        }
        contentHost.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        syncLiveNotification()
    }

    private fun clearLiveRefs() {
        guideStepsChipTv = null
        guideCompassChipTv = null
        guideTurnAlertBox = null
        recSegNumTv = null
        recTotalTv = null
        recSensorSrcTv = null
        recCompassChipTv = null
        recAutoTurnBanner = null
        recAutoTurnTv = null
        recBaroBanner = null
        recBaroTv = null
    }

    // =========================================================================
    // TAB 1: GUIDE VIEW (TURN-BY-TURN EXIT & GO PATH)
    // =========================================================================
    private fun getSelectedRoute(): BuildingRoute? {
        if (routes.isEmpty()) return null
        val found = routes.firstOrNull { it.id == selectedRouteId }
        if (found != null) return found
        selectedRouteId = routes[0].id
        return routes[0]
    }

    private fun buildGuideView(): View {
        val lang = prefs.lang
        val ar = lang == "ar"
        val dp = { v: Float -> ThemeEngine.dp(this, v) }
        val dpF = { v: Float -> ThemeEngine.dpF(this, v) }

        val scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16f), dp(14f), dp(16f), dp(28f))
        }
        scroll.addView(root)

        val route = getSelectedRoute()
        if (route == null) {
            val emptyCard = ThemeEngine.makeCard(this, tc, 24f).apply { gravity = Gravity.CENTER_HORIZONTAL }
            val ico = FrameLayout(this).apply {
                background = ThemeEngine.roundedBg(tc.primarySoft, dpF(18f))
                addView(ImageView(this@MainActivity).apply {
                    setImageDrawable(AppIcons.create(this@MainActivity, "guide", tc.primaryOnSoft, 28f))
                }, FrameLayout.LayoutParams(dp(28f), dp(28f), Gravity.CENTER))
            }
            emptyCard.addView(ico, LinearLayout.LayoutParams(dp(56f), dp(56f)).apply { bottomMargin = dp(12f) })
            emptyCard.addView(TextView(this).apply {
                text = Strings.t("empty_title", lang)
                setTextColor(tc.text); textSize = 18f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD); gravity = Gravity.CENTER
            })
            emptyCard.addView(TextView(this).apply {
                text = Strings.t("empty_desc", lang)
                setTextColor(tc.textMuted); textSize = 13.5f * tc.textScaleMul; gravity = Gravity.CENTER
                setPadding(dp(8f), dp(6f), dp(8f), dp(16f))
            })
            emptyCard.addView(ThemeEngine.makePillButton(this, Strings.t("empty_cta", lang), tc.primary, tc.primaryFg, tc, 46f) {
                resetDraft(); switchTab("record")
            })
            root.addView(emptyCard)
            return scroll
        }

        // 1. Route Header Card + Exit/Go Switcher
        val headerCard = ThemeEngine.makeCard(this, tc, 14f)
        val headerTop = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        if (!route.buildingPhotoPath.isNullOrEmpty()) {
            media.loadBitmap(route.buildingPhotoPath, 200)?.let { bmp ->
                headerTop.addView(ImageView(this).apply {
                    setImageBitmap(bmp)
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    setOnClickListener { Dialogs.showPhotoLightbox(this@MainActivity, tc, lang, route.buildingPhotoPath, route.building, media) }
                }, LinearLayout.LayoutParams(dp(42f), dp(42f)).apply { marginEnd = dp(10f) })
            }
        }
        val titleBtn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            setOnClickListener {
                Dialogs.showRoutePicker(this@MainActivity, tc, lang, routes, route.id) { picked ->
                    selectedRouteId = picked.id
                    guideStepIdx = 0; selectedMapFloor = null
                    pedGuideSteps = 0; pedGuideStepStart = 0; alertedForStepIdx = -1
                    renderActiveTab()
                }
            }
        }
        val endF = route.endFloor()
        val span = if (guideMode == "exit") {
            "${Strings.formatFloorShort(endF, lang)} → ${Strings.formatFloorShort(route.startFloor, lang)}"
        } else {
            "${Strings.formatFloorShort(route.startFloor, lang)} → ${Strings.formatFloorShort(endF, lang)}"
        }
        val totSteps = route.totalStepsCount()
        titleBtn.addView(TextView(this).apply {
            text = "${route.building} · $span" + if (totSteps > 0) " · ~$totSteps ${Strings.t("steps_word", lang)}" else ""
            setTextColor(tc.textMuted); textSize = 12f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
        })
        titleBtn.addView(TextView(this).apply {
            text = "${route.destination} ▾"
            setTextColor(tc.text); textSize = 16f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
        })
        headerTop.addView(titleBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        headerTop.addView(FrameLayout(this).apply {
            isClickable = true
            background = ThemeEngine.rippleBg(Color.TRANSPARENT, dpF(99f), if (tc.isDark) 0x22FFFFFF else 0x18000000)
            addView(ImageView(this@MainActivity).apply {
                setImageDrawable(AppIcons.create(this@MainActivity, "menu", tc.textMuted, 20f))
            }, FrameLayout.LayoutParams(dp(20f), dp(20f), Gravity.CENTER))
            setOnClickListener { openGuideRouteMenu(route) }
        }, LinearLayout.LayoutParams(dp(40f), dp(40f)))
        headerCard.addView(headerTop)

        // Exit Path / Go Path Segmented Bar
        val modeBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = ThemeEngine.roundedBg(tc.surfaceTonal, dpF(99f))
            val p = dp(4f); setPadding(p, p, p, p)
        }
        val exitActive = guideMode == "exit"
        modeBar.addView(
            ThemeEngine.makePillButton(
                this, Strings.t("exit_path", lang),
                if (exitActive) tc.primary else Color.TRANSPARENT,
                if (exitActive) tc.primaryFg else tc.textMuted,
                tc, 38f, iconName = "exit"
            ) {
                guideMode = "exit"; guideStepIdx = 0; selectedMapFloor = null
                pedGuideSteps = 0; pedGuideStepStart = 0; alertedForStepIdx = -1
                renderActiveTab()
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        modeBar.addView(
            ThemeEngine.makePillButton(
                this, Strings.t("go_path", lang),
                if (!exitActive) tc.go else Color.TRANSPARENT,
                if (!exitActive) tc.goFg else tc.textMuted,
                tc, 38f, iconName = "guide"
            ) {
                guideMode = "go"; guideStepIdx = 0; selectedMapFloor = null
                pedGuideSteps = 0; pedGuideStepStart = 0; alertedForStepIdx = -1
                renderActiveTab()
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        headerCard.addView(modeBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12f) })
        root.addView(headerCard)

        // 2. Hero Turn-by-Turn Card
        val guided = RouteEngine.buildGuidedSteps(route, guideMode, lang)
        guideStepIdx = guideStepIdx.coerceIn(0, guided.lastIndex)
        val cur = guided[guideStepIdx]
        val accent = if (guideMode == "go") tc.go else tc.primary
        val accentFg = if (guideMode == "go") tc.goFg else tc.primaryFg

        val heroCard = ThemeEngine.makeCard(this, tc, 18f)
        val topRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        topRow.addView(TextView(this).apply {
            text = if (ar) "الخطوة ${guideStepIdx + 1} من ${guided.size}" else "Step ${guideStepIdx + 1} of ${guided.size}"
            setTextColor(tc.textMuted); textSize = 12f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
        })
        topRow.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))

        // Compass Chip
        val compTv = ThemeEngine.makeChip(
            this,
            currentHeading?.let { "$it° ${Strings.headingCardinal(it, lang)}" } ?: "",
            tc.surfaceTonal, tc.text, tc
        ).apply {
            visibility = if (prefs.compassEnabled && currentHeading != null) View.VISIBLE else View.GONE
        }
        guideCompassChipTv = compTv
        topRow.addView(compTv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(5f) })

        // Live Steps Chip (clickable toggle)
        val stepWalked = maxOf(0, pedGuideSteps - pedGuideStepStart)
        val liveStepsText = if (cur.stepsCount > 0) "$stepWalked/${cur.stepsCount} ${Strings.t("steps_word", lang)}" else "$pedGuideSteps ${Strings.t("steps_word", lang)}"
        val stChip = ThemeEngine.makeChip(
            this, liveStepsText,
            if (pedGuideRunning) tc.okSoft else tc.surfaceTonal,
            if (pedGuideRunning) tc.okOnSoft else tc.textMuted,
            tc
        ).apply {
            setOnClickListener {
                pedGuideRunning = !pedGuideRunning
                syncSensors()
                renderActiveTab()
                toast(if (pedGuideRunning) (if (ar) "عداد الخطوات يعمل" else "Steps counter active") else (if (ar) "تم إيقاف العداد" else "Steps counter paused"))
            }
        }
        guideStepsChipTv = stChip
        topRow.addView(stChip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(5f) })

        topRow.addView(ThemeEngine.makeChip(this, Strings.formatFloorShort(cur.floor, lang), tc.surfaceTonal, tc.text, tc))
        heroCard.addView(topRow)

        // Progress Bar
        val progTrack = FrameLayout(this).apply { background = ThemeEngine.roundedBg(tc.surfaceTonal, dpF(99f)) }
        val pct = if (guided.size > 1) guideStepIdx.toFloat() / (guided.size - 1) else 1f
        val progFill = View(this).apply { background = ThemeEngine.roundedBg(accent, dpF(99f)) }
        progTrack.addView(progFill, FrameLayout.LayoutParams(0, dp(4f)))
        progTrack.post {
            val w = (progTrack.width * pct).toInt().coerceAtLeast(dp(12f))
            progFill.layoutParams = FrameLayout.LayoutParams(w, dp(4f))
        }
        heroCard.addView(progTrack, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(4f)).apply {
            topMargin = dp(10f); bottomMargin = dp(14f)
        })

        // Approaching Turn Alert Banner
        val turnThreshold = if (cur.stepsCount >= 4) maxOf(3, (cur.stepsCount * (prefs.turnAlertPct / 100f)).toInt()) else Int.MAX_VALUE
        val alertBanner = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = ThemeEngine.roundedBg(tc.warnSoft, dpF(12f))
            setPadding(dp(12f), dp(8f), dp(12f), dp(8f))
            visibility = if (stepWalked >= turnThreshold) View.VISIBLE else View.GONE
            addView(TextView(this@MainActivity).apply {
                text = "⚠  ${Strings.t("approaching_turn", lang)}"
                setTextColor(tc.warnOnSoft); textSize = 13f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
            })
        }
        guideTurnAlertBox = alertBanner
        heroCard.addView(alertBanner, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(12f)
        })

        // Hero Body (Icon + Title + Detail + Voice Audio + Landmark Photo)
        val heroBody = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.TOP }
        val (tileBg, tileFg) = toneColors(cur.tone)
        val iconTile = FrameLayout(this).apply {
            background = ThemeEngine.roundedBg(tileBg, dpF(18f))
            addView(ImageView(this@MainActivity).apply {
                setImageDrawable(AppIcons.create(this@MainActivity, cur.type, tileFg, 28f))
            }, FrameLayout.LayoutParams(dp(28f), dp(28f), Gravity.CENTER))
        }
        heroBody.addView(iconTile, LinearLayout.LayoutParams(dp(58f), dp(58f)).apply { marginEnd = dp(14f) })

        val heroTextCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val badgesRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        badgesRow.addView(ThemeEngine.makeChip(this, cur.badge, tileBg, tileFg, tc))
        if (!cur.mirrorChip.isNullOrEmpty()) {
            badgesRow.addView(ThemeEngine.makeChip(this, cur.mirrorChip, tc.surfaceTonal, tc.textMuted, tc), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(6f) })
        }
        if (cur.stepsCount > 0) {
            badgesRow.addView(ThemeEngine.makeChip(this, "~${cur.stepsCount} ${Strings.t("steps_word", lang)}", tc.surfaceTonal, tc.text, tc), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(6f) })
        }
        heroTextCol.addView(badgesRow)
        heroTextCol.addView(TextView(this).apply {
            text = cur.title
            setTextColor(tc.text); textSize = 20f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(6f), 0, dp(4f))
        })
        if (cur.detail.isNotEmpty()) {
            heroTextCol.addView(TextView(this).apply {
                text = cur.detail
                setTextColor(tc.textMuted); textSize = 14f * tc.textScaleMul
            })
        }
        if (!cur.audioPath.isNullOrEmpty()) {
            heroTextCol.addView(
                ThemeEngine.makePillButton(this, Strings.t("play_voice_note", lang), tc.goSoft, tc.goOnSoft, tc, 36f, iconName = "play") {
                    if (!media.playAudio(cur.audioPath)) toast(if (ar) "تعذر تشغيل الصوت" else "Could not play audio")
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8f) }
            )
        }
        heroBody.addView(heroTextCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        if (!cur.photoPath.isNullOrEmpty()) {
            media.loadBitmap(cur.photoPath, 240)?.let { bmp ->
                heroBody.addView(ImageView(this).apply {
                    setImageBitmap(bmp)
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    setOnClickListener { Dialogs.showPhotoLightbox(this@MainActivity, tc, lang, cur.photoPath, cur.title, media) }
                }, LinearLayout.LayoutParams(dp(64f), dp(64f)).apply { marginStart = dp(10f) })
            }
        }
        heroCard.addView(heroBody)

        // Hero Controls (Prev, Voice Toggle, Next Step)
        val ctrlRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val prevBtn = FrameLayout(this).apply {
            background = ThemeEngine.rippleBg(tc.surfaceTonal, dpF(99f), if (tc.isDark) 0x33FFFFFF else 0x22000000)
            alpha = if (guideStepIdx == 0) 0.38f else 1f
            isEnabled = guideStepIdx > 0
            addView(ImageView(this@MainActivity).apply {
                setImageDrawable(AppIcons.create(this@MainActivity, if (ar) "next" else "prev", tc.text, 20f))
            }, FrameLayout.LayoutParams(dp(20f), dp(20f), Gravity.CENTER))
            setOnClickListener {
                if (guideStepIdx > 0) {
                    guideStepIdx--; selectedMapFloor = null; pedGuideStepStart = pedGuideSteps; alertedForStepIdx = -1
                    renderActiveTab()
                    if (prefs.voiceEnabled) media.speak("${guided[guideStepIdx].title}. ${guided[guideStepIdx].detail}")
                }
            }
        }
        ctrlRow.addView(prevBtn, LinearLayout.LayoutParams(dp(48f), dp(48f)).apply { marginEnd = dp(8f) })

        val voiceBtn = FrameLayout(this).apply {
            background = ThemeEngine.rippleBg(if (prefs.voiceEnabled) tc.primarySoft else tc.surfaceTonal, dpF(99f), if (tc.isDark) 0x33FFFFFF else 0x22000000)
            addView(ImageView(this@MainActivity).apply {
                setImageDrawable(AppIcons.create(this@MainActivity, "speaker", if (prefs.voiceEnabled) tc.primaryOnSoft else tc.text, 20f))
            }, FrameLayout.LayoutParams(dp(20f), dp(20f), Gravity.CENTER))
            setOnClickListener {
                prefs.voiceEnabled = !prefs.voiceEnabled
                db.savePrefs(prefs)
                if (prefs.voiceEnabled) media.speak("${cur.title}. ${cur.detail}") else media.stopSpeaking()
                renderActiveTab()
            }
        }
        ctrlRow.addView(voiceBtn, LinearLayout.LayoutParams(dp(48f), dp(48f)).apply { marginEnd = dp(8f) })

        val isLast = guideStepIdx == guided.lastIndex
        val nextLbl = if (isLast) (if (guideMode == "go") Strings.t("arrived_exit", lang) else Strings.t("done", lang)) else Strings.t("next_step", lang)
        ctrlRow.addView(
            ThemeEngine.makePillButton(this, nextLbl, accent, accentFg, tc, 48f, iconName = if (isLast) "check" else (if (ar) "prev" else "next")) {
                if (guideStepIdx < guided.lastIndex) {
                    guideStepIdx++; selectedMapFloor = null; pedGuideStepStart = pedGuideSteps; alertedForStepIdx = -1
                    renderActiveTab()
                    if (prefs.voiceEnabled) media.speak("${guided[guideStepIdx].title}. ${guided[guideStepIdx].detail}")
                } else if (guideMode == "go") {
                    guideMode = "exit"; guideStepIdx = 0; selectedMapFloor = null; pedGuideSteps = 0; pedGuideStepStart = 0; alertedForStepIdx = -1
                    toast(if (ar) "طريق الخروج جاهز" else "Exit path is ready")
                    renderActiveTab()
                } else {
                    toast(if (ar) "وصلت للمخرج بنجاح!" else "You made it out!")
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        heroCard.addView(ctrlRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(16f) })
        root.addView(heroCard, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12f) })

        // 3. Sub-view Tabs (Steps / Floor Map / Floors)
        val subBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = ThemeEngine.roundedBg(tc.surfaceTonal, dpF(99f))
            val p = dp(4f); setPadding(p, p, p, p)
        }
        listOf("steps" to "tab_steps", "map2d" to "tab_map", "stack" to "tab_floors").forEach { (id, key) ->
            val act = guideSubView == id
            subBar.addView(TextView(this).apply {
                text = Strings.t(key, lang)
                gravity = Gravity.CENTER
                textSize = 13f * tc.textScaleMul
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(if (act) tc.text else tc.textMuted)
                background = if (act) ThemeEngine.roundedBg(tc.surface, dpF(99f)) else null
                setPadding(dp(8f), dp(8f), dp(8f), dp(8f))
                setOnClickListener { guideSubView = id; renderActiveTab() }
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        root.addView(subBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12f) })

        // 4. Sub-view Content Card
        val subCard = ThemeEngine.makeCard(this, tc, 14f)
        when (guideSubView) {
            "steps" -> {
                val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(4f), 0, dp(4f), dp(8f)) }
                head.addView(TextView(this).apply { text = Strings.t("route_timeline", lang); setTextColor(tc.text); textSize = 14f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                head.addView(TextView(this).apply { text = Strings.t("tap_any_step", lang); setTextColor(tc.textMuted); textSize = 12f * tc.textScaleMul })
                subCard.addView(head)

                guided.forEachIndexed { idx, st ->
                    val isCur = idx == guideStepIdx
                    val isDone = idx < guideStepIdx
                    val row = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                        background = ThemeEngine.roundedBg(if (isCur) (if (guideMode == "go") tc.goSoft else tc.primarySoft) else Color.TRANSPARENT, dpF(14f))
                        setPadding(dp(10f), dp(10f), dp(10f), dp(10f))
                        setOnClickListener {
                            guideStepIdx = idx; selectedMapFloor = null; pedGuideStepStart = pedGuideSteps; alertedForStepIdx = -1
                            renderActiveTab()
                        }
                    }
                    val dot = TextView(this).apply {
                        text = if (isDone) "✓" else (idx + 1).toString()
                        gravity = Gravity.CENTER
                        textSize = 12f; setTypeface(typeface, Typeface.BOLD)
                        setTextColor(when { isCur -> accentFg; isDone -> tc.okOnSoft; else -> tc.textMuted })
                        background = ThemeEngine.roundedBg(when { isCur -> accent; isDone -> tc.okSoft; else -> tc.surfaceTonal }, dpF(99f))
                    }
                    row.addView(dot, LinearLayout.LayoutParams(dp(28f), dp(28f)).apply { marginEnd = dp(10f) })
                    val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                    col.addView(TextView(this).apply {
                        text = st.title + (if (!st.audioPath.isNullOrEmpty()) " 🎙" else "") + (if (!st.photoPath.isNullOrEmpty()) " 📷" else "")
                        setTextColor(if (isDone) tc.textMuted else tc.text)
                        textSize = 13.5f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
                        maxLines = 1
                    })
                    col.addView(TextView(this).apply {
                        text = st.detail + (if (st.stepsCount > 0) " · ~${st.stepsCount} ${Strings.t("steps_word", lang)}" else "")
                        setTextColor(tc.textMuted); textSize = 12f * tc.textScaleMul; maxLines = 1
                    })
                    row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    row.addView(TextView(this).apply {
                        text = Strings.formatFloorShort(st.floor, lang)
                        setTextColor(tc.textMuted); textSize = 12f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
                        setPadding(dp(8f), 0, 0, 0)
                    })
                    subCard.addView(row)
                }
            }
            "map2d" -> {
                val mapView = FloorMapView(this)
                val floors = mapView.getFloorsInRoute(route)
                val dispF = if (selectedMapFloor != null && floors.contains(selectedMapFloor)) selectedMapFloor!! else cur.floor
                val fRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                floors.forEach { f ->
                    val act = f == dispF
                    fRow.addView(TextView(this).apply {
                        text = Strings.formatFloor(f, lang) + if (f == cur.floor) (if (ar) " · هنا" else " · Here") else ""
                        setTextColor(if (act) tc.primaryFg else tc.textMuted)
                        textSize = 12f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
                        background = ThemeEngine.roundedBg(if (act) tc.primary else tc.surfaceTonal, dpF(99f))
                        setPadding(dp(12f), dp(6f), dp(12f), dp(6f))
                        setOnClickListener { selectedMapFloor = f; renderActiveTab() }
                    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6f) })
                }
                subCard.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(fRow) })

                val doneSet = (0 until guideStepIdx).map { guided[it].sourceStepIndex }.toSet()
                mapView.background = ThemeEngine.roundedBg(tc.bg, dpF(16f), tc.outline, dp(1f))
                mapView.setMapData(route, dispF, cur.sourceStepIndex, guideMode, doneSet, lang, tc)
                subCard.addView(mapView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(260f)).apply { topMargin = dp(10f) })
            }
            "stack" -> {
                val mapView = FloorMapView(this)
                val floors = mapView.getFloorsInRoute(route).sortedDescending()
                floors.forEach { f ->
                    val isCurF = f == cur.floor
                    val cnt = route.steps.count { it.floor == f }
                    val row = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                        background = ThemeEngine.roundedBg(if (isCurF) tc.primarySoft else tc.surfaceTonal, dpF(14f), if (isCurF) tc.primary else 0, if (isCurF) dp(1.5f) else 0)
                        setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
                        setOnClickListener { selectedMapFloor = f; guideSubView = "map2d"; renderActiveTab() }
                    }
                    row.addView(ThemeEngine.makeChip(this, Strings.formatFloorShort(f, lang), if (isCurF) tc.primary else tc.surface, if (isCurF) tc.primaryFg else tc.text, tc))
                    val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10f), 0, dp(10f), 0) }
                    col.addView(TextView(this).apply {
                        text = Strings.formatFloor(f, lang) + if (isCurF) (if (ar) " · أنت هنا" else " · Here") else ""
                        setTextColor(tc.text); textSize = 14f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
                    })
                    col.addView(TextView(this).apply {
                        text = if (ar) "$cnt حركات" else "$cnt ${if (cnt == 1) "action" else "actions"}"
                        setTextColor(tc.textMuted); textSize = 12f * tc.textScaleMul
                    })
                    row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    if (f == route.startFloor) row.addView(ThemeEngine.makeChip(this, if (guideMode == "exit") (if (ar) "المخرج" else "Exit") else (if (ar) "المدخل" else "Entrance"), tc.surface, tc.text, tc))
                    if (f == endF) row.addView(ThemeEngine.makeChip(this, if (ar) "الوجهة" else "Destination", tc.surface, tc.text, tc), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(4f) })
                    subCard.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8f) })
                }
            }
        }
        root.addView(subCard, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12f) })
        return scroll
    }

    private fun openGuideRouteMenu(route: BuildingRoute) {
        val lang = prefs.lang
        val ar = lang == "ar"
        Dialogs.showActionSheet(
            this, tc, lang, route.destination, listOf(
                Dialogs.ActionItem(if (ar) "إعادة من الخطوة 1" else "Restart from Step 1") {
                    guideStepIdx = 0; selectedMapFloor = null; pedGuideSteps = 0; pedGuideStepStart = 0; alertedForStepIdx = -1
                    renderActiveTab()
                },
                Dialogs.ActionItem(Strings.t("share_qr", lang)) {
                    Dialogs.showQrShare(this, tc, lang, route) { code -> sharePlainText("Way In Out Route Code", code) }
                },
                Dialogs.ActionItem(if (ar) "مشاركة التعليمات كنص" else "Share Directions as Text") {
                    sharePlainText(route.destination, RouteEngine.buildDirectionsText(route, guideMode, lang))
                },
                Dialogs.ActionItem(if (ar) "تعديل هذا المسار" else "Edit This Route") { editRoute(route) },
                Dialogs.ActionItem(if (ar) "حذف المسار" else "Delete Route", danger = true) { confirmDeleteRoute(route) }
            )
        )
    }

    // =========================================================================
    // TAB 2: RECORD VIEW (PARKING + BUILDING SETUP + 15-ACTION WALKING PAD)
    // =========================================================================
    private fun getCurrentDraftFloor(): Int {
        var f = draftStartFloor
        for (s in draftSteps) if (s.action().isVertical && s.toFloor != null) f = s.toFloor
        return f
    }

    private fun getRecTotalSteps(): Int = draftSteps.sumOf { it.stepsCount } + pedRecSegment

    private fun buildRecordView(): View {
        val lang = prefs.lang
        val ar = lang == "ar"
        val dp = { v: Float -> ThemeEngine.dp(this, v) }
        val dpF = { v: Float -> ThemeEngine.dpF(this, v) }

        val scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16f), dp(14f), dp(16f), dp(28f))
        }
        scroll.addView(root)

        if (!draftActive) {
            // Quick Car Parking Banner
            val parkBanner = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                background = ThemeEngine.roundedBg(tc.goSoft, dpF(18f))
                setPadding(dp(14f), dp(12f), dp(14f), dp(12f))
            }
            parkBanner.addView(ImageView(this).apply {
                setImageDrawable(AppIcons.create(this@MainActivity, "parking", tc.goOnSoft, 22f))
            }, LinearLayout.LayoutParams(dp(24f), dp(24f)).apply { marginEnd = dp(10f) })
            val pCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            pCol.addView(TextView(this).apply { text = Strings.t("park_banner_title", lang); setTextColor(tc.goOnSoft); textSize = 14f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD) })
            pCol.addView(TextView(this).apply { text = Strings.t("park_banner_sub", lang); setTextColor(tc.goOnSoft); textSize = 12f * tc.textScaleMul; alpha = 0.85f })
            parkBanner.addView(pCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8f) })
            parkBanner.addView(ThemeEngine.makePillButton(this, Strings.t("park_btn", lang), tc.go, tc.goFg, tc, 36f) { openParkingSheet() })
            root.addView(parkBanner, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14f) })

            // Phase 1: Building Setup Card
            val card = ThemeEngine.makeCard(this, tc, 18f)
            card.addView(TextView(this).apply {
                text = if (editingRouteId != null) (if (ar) "تعديل بيانات المسار" else "Edit Route Info") else Strings.t("start_route_title", lang)
                setTextColor(tc.text); textSize = 20f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
            })
            card.addView(TextView(this).apply {
                text = Strings.t("start_route_sub", lang)
                setTextColor(tc.textMuted); textSize = 13f * tc.textScaleMul; setPadding(0, dp(4f), 0, dp(12f))
            })

            fun lbl(k: String) = TextView(this).apply {
                text = Strings.t(k, lang); setTextColor(tc.textMuted); textSize = 12f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
                setPadding(dp(2f), dp(10f), dp(2f), dp(5f))
            }

            card.addView(lbl("building_name"))
            val bInp = Dialogs.makeInput(this, tc, if (ar) "مثال: مستشفى المدينة، المول المركزي" else "e.g. City General Hospital, Central Mall", draftBuilding)
            bInp.addTextChangedListener(simpleWatcher { draftBuilding = it })
            card.addView(bInp)

            // Building Photo Quick Camera + Gallery
            card.addView(lbl("building_photo"))
            if (draftBuildingPhoto.isNullOrEmpty()) {
                val bpRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    background = ThemeEngine.roundedBg(tc.surfaceTonal, dpF(14f))
                    setPadding(dp(10f), dp(10f), dp(10f), dp(10f))
                }
                bpRow.addView(ThemeEngine.makePillButton(this, Strings.t("take_building_photo", lang), tc.primarySoft, tc.primaryOnSoft, tc, 38f, iconName = "camera") {
                    activeCameraSlot = "building"; launchCameraSlot()
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                bpRow.addView(ThemeEngine.makePillButton(this, Strings.t("gallery", lang), tc.surface, tc.text, tc, 38f) {
                    activeCameraSlot = "building"; launchGallerySlot()
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(8f) })
                card.addView(bpRow)
            } else {
                media.loadBitmap(draftBuildingPhoto, 640)?.let { bmp ->
                    card.addView(ImageView(this).apply {
                        setImageBitmap(bmp); scaleType = ImageView.ScaleType.CENTER_CROP
                    }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(130f)).apply { bottomMargin = dp(8f) })
                }
                val bpBtns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                bpBtns.addView(ThemeEngine.makePillButton(this, Strings.t("retake_photo", lang), tc.surfaceTonal, tc.text, tc, 36f) {
                    activeCameraSlot = "building"; launchCameraSlot()
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                bpBtns.addView(ThemeEngine.makePillButton(this, Strings.t("remove", lang), Color.TRANSPARENT, tc.danger, tc, 36f, strokeColor = tc.danger) {
                    draftBuildingPhoto = null; renderActiveTab()
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(8f) })
                card.addView(bpBtns)
            }

            // Starting Floor Pills
            card.addView(lbl("starting_floor"))
            val fRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            listOf(-2, -1, 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10).forEach { f ->
                val act = draftStartFloor == f
                fRow.addView(TextView(this).apply {
                    text = Strings.formatFloorShort(f, lang)
                    setTextColor(if (act) tc.primaryFg else tc.textMuted)
                    textSize = 12.5f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
                    background = ThemeEngine.roundedBg(if (act) tc.primary else tc.surfaceTonal, dpF(99f))
                    setPadding(dp(13f), dp(7f), dp(13f), dp(7f))
                    setOnClickListener { draftStartFloor = f; renderActiveTab() }
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6f) })
            }
            card.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(fRow) })

            card.addView(lbl("entry_point"))
            val entInp = Dialogs.makeInput(this, tc, if (ar) "المدخل الرئيسي" else "Main Entrance", draftEntrance)
            entInp.addTextChangedListener(simpleWatcher { draftEntrance = it })
            card.addView(entInp)

            card.addView(ThemeEngine.makePillButton(this, Strings.t("start_walking", lang), tc.primary, tc.primaryFg, tc, 48f, iconName = if (ar) "prev" else "next") {
                val b = draftBuilding.trim()
                if (b.isEmpty()) {
                    toast(if (ar) "أدخل اسم المبنى أولاً" else "Enter a building name first")
                    bInp.requestFocus()
                    return@makePillButton
                }
                draftBuilding = b
                draftEntrance = draftEntrance.trim().ifEmpty { if (ar) "المدخل الرئيسي" else "Main Entrance" }
                draftActive = true
                pedRecRunning = true
                syncSensors(); syncWakeLock(); syncLiveNotification()
                renderActiveTab()
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(16f) })

            root.addView(card)
            return scroll
        }

        // Phase 2: Active Walking Recorder HUD
        val curF = getCurrentDraftFloor()
        val statusCard = ThemeEngine.makeCard(this, tc, 12f)
        val statusRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        statusRow.addView(View(this).apply { background = ThemeEngine.roundedBg(tc.danger, dpF(99f)) }, LinearLayout.LayoutParams(dp(10f), dp(10f)).apply { marginEnd = dp(10f) })
        val stCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        stCol.addView(TextView(this).apply { text = draftBuilding; setTextColor(tc.text); textSize = 14.5f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD); maxLines = 1 })
        stCol.addView(TextView(this).apply {
            text = if (ar) "${draftSteps.size} حركة مسجّلة" else "${draftSteps.size} ${if (draftSteps.size == 1) "action" else "actions"} logged"
            setTextColor(tc.textMuted); textSize = 12f * tc.textScaleMul
        })
        statusRow.addView(stCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val rComp = ThemeEngine.makeChip(
            this,
            currentHeading?.let { "$it° ${Strings.headingCardinal(it, lang)}" } ?: "",
            tc.surfaceTonal, tc.text, tc
        ).apply { visibility = if (prefs.compassEnabled && currentHeading != null) View.VISIBLE else View.GONE }
        recCompassChipTv = rComp
        statusRow.addView(rComp, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(5f) })
        statusRow.addView(ThemeEngine.makeChip(this, Strings.formatFloorShort(curF, lang), tc.primarySoft, tc.primaryOnSoft, tc), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6f) })

        // Undo & Discard buttons
        statusRow.addView(FrameLayout(this).apply {
            background = ThemeEngine.rippleBg(tc.surfaceTonal, dpF(99f), if (tc.isDark) 0x33FFFFFF else 0x22000000)
            alpha = if (draftSteps.isEmpty()) 0.38f else 1f
            addView(ImageView(this@MainActivity).apply { setImageDrawable(AppIcons.create(this@MainActivity, "undo", tc.text, 18f)) }, FrameLayout.LayoutParams(dp(18f), dp(18f), Gravity.CENTER))
            setOnClickListener {
                if (draftSteps.isNotEmpty()) {
                    draftSteps.removeAt(draftSteps.lastIndex)
                    toast(if (ar) "تم التراجع" else "Last action undone")
                    renderActiveTab()
                }
            }
        }, LinearLayout.LayoutParams(dp(36f), dp(36f)).apply { marginEnd = dp(4f) })
        statusRow.addView(TextView(this).apply {
            text = "✕"; setTextColor(tc.textMuted); textSize = 16f; gravity = Gravity.CENTER
            setOnClickListener {
                Dialogs.showConfirm(this@MainActivity, tc, lang, if (ar) "مسح المسودة" else "Discard Route", if (ar) "هل تريد مسح جميع الخطوات المسجلة؟" else "Discard this draft and clear logged Steps?") {
                    resetDraft(); renderActiveTab()
                }
            }
        }, LinearLayout.LayoutParams(dp(34f), dp(36f)))
        statusCard.addView(statusRow)
        root.addView(statusCard)

        // Hybrid Steps Pedometer Strip
        val pedCard = ThemeEngine.makeCard(this, tc, 12f)
        val pedRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val pedIco = FrameLayout(this).apply {
            background = ThemeEngine.roundedBg(if (pedRecRunning) tc.okSoft else tc.goSoft, dpF(12f))
            addView(ImageView(this@MainActivity).apply {
                setImageDrawable(AppIcons.create(this@MainActivity, "steps", if (pedRecRunning) tc.okOnSoft else tc.goOnSoft, 18f))
            }, FrameLayout.LayoutParams(dp(18f), dp(18f), Gravity.CENTER))
        }
        pedRow.addView(pedIco, LinearLayout.LayoutParams(dp(38f), dp(38f)).apply { marginEnd = dp(10f) })
        val pedTextCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val segLine = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.BOTTOM }
        val segTv = TextView(this).apply {
            text = pedRecSegment.toString()
            setTextColor(tc.text); textSize = 19f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
        }
        recSegNumTv = segTv
        segLine.addView(segTv)
        segLine.addView(TextView(this).apply {
            text = " ${Strings.t("steps_word", lang)}"
            setTextColor(tc.textMuted); textSize = 12f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
        })
        pedTextCol.addView(segLine)

        val subLine = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val totTv = TextView(this).apply {
            text = "${Strings.t("total_word", lang)}: ${getRecTotalSteps()} · "
            setTextColor(tc.textMuted); textSize = 11.5f * tc.textScaleMul
        }
        recTotalTv = totTv
        val srcTv = TextView(this).apply {
            text = Strings.sensorSourceLabel(sensors.activeStepSource, pedRecRunning, lang)
            setTextColor(tc.textMuted); textSize = 11.5f * tc.textScaleMul
        }
        recSensorSrcTv = srcTv
        subLine.addView(totTv); subLine.addView(srcTv)
        pedTextCol.addView(subLine)

        pedTextCol.addView(TextView(this).apply {
            text = Strings.sensitivityShort(prefs.sensitivity, lang)
            setTextColor(tc.primary); textSize = 11.5f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(2f), 0, 0)
            setOnClickListener {
                val order = listOf("normal", "high", "low")
                prefs.sensitivity = order[(order.indexOf(prefs.sensitivity) + 1) % order.size]
                db.savePrefs(prefs)
                sensors.sensitivity = prefs.sensitivity
                toast(Strings.sensitivityShort(prefs.sensitivity, lang))
                renderActiveTab()
            }
        })
        pedRow.addView(pedTextCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        pedRow.addView(ThemeEngine.makePillButton(this, "+1", tc.surfaceTonal, tc.text, tc, 34f) {
            pedRecSegment++; updateLivePedText(); syncLiveNotification()
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(5f) })
        pedRow.addView(ThemeEngine.makePillButton(this, Strings.t(if (pedRecRunning) "pause" else "resume", lang), tc.goSoft, tc.goOnSoft, tc, 34f) {
            pedRecRunning = !pedRecRunning; syncSensors(); renderActiveTab()
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(4f) })
        pedRow.addView(FrameLayout(this).apply {
            isClickable = true
            addView(ImageView(this@MainActivity).apply { setImageDrawable(AppIcons.create(this@MainActivity, "reset", tc.textMuted, 16f)) }, FrameLayout.LayoutParams(dp(16f), dp(16f), Gravity.CENTER))
            setOnClickListener { pedRecSegment = 0; updateLivePedText(); syncLiveNotification() }
        }, LinearLayout.LayoutParams(dp(32f), dp(34f)))
        pedCard.addView(pedRow)
        root.addView(pedCard, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10f) })

        // Auto-Turn Compass Suggestion Banner
        val autoTurnBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = ThemeEngine.roundedBg(tc.primarySoft, dpF(16f))
            setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
            visibility = if (pendingAutoTurn != null) View.VISIBLE else View.GONE
        }
        val atTv = TextView(this).apply {
            text = autoTurnLabel(pendingAutoTurn, lang)
            setTextColor(tc.primaryOnSoft); textSize = 13f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
        }
        recAutoTurnTv = atTv; recAutoTurnBanner = autoTurnBox
        autoTurnBox.addView(atTv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8f) })
        autoTurnBox.addView(ThemeEngine.makePillButton(this, Strings.t("log_now", lang), tc.primary, tc.primaryFg, tc, 32f) {
            pendingAutoTurn?.let { quickLogStep(StepAction.fromId(it)) }
        })
        autoTurnBox.addView(TextView(this).apply {
            text = "✕"; setTextColor(tc.primaryOnSoft); setPadding(dp(10f), dp(4f), dp(4f), dp(4f))
            setOnClickListener { pendingAutoTurn = null; refHeading = currentHeading; autoTurnBox.visibility = View.GONE }
        })
        root.addView(autoTurnBox, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10f) })

        // Barometer Floor Change Banner
        val baroBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = ThemeEngine.roundedBg(tc.warnSoft, dpF(16f))
            setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
            visibility = if (pendingBaroDelta != 0) View.VISIBLE else View.GONE
        }
        val bTv = TextView(this).apply {
            text = baroLabel(pendingBaroDelta, lang)
            setTextColor(tc.warnOnSoft); textSize = 13f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
        }
        recBaroTv = bTv; recBaroBanner = baroBox
        baroBox.addView(bTv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6f) })
        baroBox.addView(ThemeEngine.makePillButton(this, Strings.t("act_elevator", lang), tc.primary, tc.primaryFg, tc, 32f) {
            val target = getCurrentDraftFloor() + (if (pendingBaroDelta == 0) 1 else pendingBaroDelta)
            pendingBaroDelta = 0; baroBox.visibility = View.GONE
            openStepComposer(StepAction.ELEVATOR, target)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(5f) })
        baroBox.addView(ThemeEngine.makePillButton(this, Strings.t("act_stairs", lang), tc.surface, tc.text, tc, 32f) {
            val target = getCurrentDraftFloor() + (if (pendingBaroDelta == 0) 1 else pendingBaroDelta)
            pendingBaroDelta = 0; baroBox.visibility = View.GONE
            openStepComposer(StepAction.STAIRS, target)
        })
        baroBox.addView(TextView(this).apply {
            text = "✕"; setTextColor(tc.warnOnSoft); setPadding(dp(8f), dp(4f), dp(2f), dp(4f))
            setOnClickListener { pendingBaroDelta = 0; baroBox.visibility = View.GONE }
        })
        root.addView(baroBox, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10f) })

        // 15-Tile Walking Action Pad (3x5 Grid) + 1-Tap Toggle
        val padCard = ThemeEngine.makeCard(this, tc, 14f)
        val padHead = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, dp(10f)) }
        padHead.addView(TextView(this).apply {
            text = Strings.t("tap_as_you_walk", lang); setTextColor(tc.text); textSize = 14.5f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        padHead.addView(ThemeEngine.makeChip(
            this,
            "⚡ ${Strings.t(if (oneTapFast) "onetap_on" else "onetap_off", lang)}",
            if (oneTapFast) tc.primarySoft else tc.surfaceTonal,
            if (oneTapFast) tc.primaryOnSoft else tc.text,
            tc
        ).apply {
            setOnClickListener {
                oneTapFast = !oneTapFast
                toast(if (oneTapFast) (if (ar) "الوضع السريع بضغطة واحدة مفعل" else "1-Tap Fast on (long-press for details)") else (if (ar) "تم إيقاف الوضع السريع" else "1-Tap Fast off"))
                renderActiveTab()
            }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8f) })
        padHead.addView(TextView(this).apply {
            text = Strings.t("edit_info", lang); setTextColor(tc.primary); textSize = 12.5f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
            setOnClickListener { draftActive = false; syncSensors(); renderActiveTab() }
        })
        padCard.addView(padHead)

        StepAction.values().toList().chunked(3).forEachIndexed { rIdx, rowActs ->
            val r = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                if (rIdx > 0) setPadding(0, dp(8f), 0, 0)
            }
            rowActs.forEachIndexed { cIdx, act ->
                val (bg, fg) = when (act.padTone) {
                    "vertical" -> tc.warnSoft to tc.warnOnSoft
                    "turn" -> tc.primarySoft to tc.primaryOnSoft
                    "mark" -> tc.goSoft to tc.goOnSoft
                    else -> tc.surfaceTonal to tc.text
                }
                val tile = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                    isClickable = true; isLongClickable = true
                    background = ThemeEngine.rippleBg(bg, dpF(14f), if (tc.isDark) 0x33FFFFFF else 0x22000000)
                    setPadding(dp(4f), dp(10f), dp(4f), dp(10f))
                    addView(ImageView(this@MainActivity).apply {
                        setImageDrawable(AppIcons.create(this@MainActivity, act.id, fg, 21f))
                    }, LinearLayout.LayoutParams(dp(22f), dp(22f)).apply { bottomMargin = dp(5f) })
                    addView(TextView(this@MainActivity).apply {
                        text = Strings.actionLabel(act.id, lang)
                        setTextColor(fg); textSize = 11.5f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
                        gravity = Gravity.CENTER; maxLines = 2
                    })
                    setOnClickListener {
                        if (oneTapFast && act.instantOneTap) quickLogStep(act) else openStepComposer(act, null)
                    }
                    setOnLongClickListener {
                        media.vibrate("tick")
                        openStepComposer(act, null)
                        true
                    }
                }
                r.addView(tile, LinearLayout.LayoutParams(0, dp(72f), 1f).apply { if (cIdx > 0) marginStart = dp(8f) })
            }
            padCard.addView(r)
        }
        root.addView(padCard, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10f) })

        // Finish Route CTA
        root.addView(
            ThemeEngine.makePillButton(
                this, Strings.t(if (editingRouteId != null) "save_changes" else "finish_save", lang),
                tc.primary, tc.primaryFg, tc, 48f, iconName = "check"
            ) {
                if (draftSteps.isEmpty()) {
                    toast(if (ar) "سجّل خطوة واحدة على الأقل" else "Log at least one action first")
                    return@makePillButton
                }
                Dialogs.showFinishRoute(this, tc, lang, draftDestination) { dest ->
                    saveFinishedRoute(dest)
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12f) }
        )

        // Logged Steps & Live 2D Map Card
        val logCard = ThemeEngine.makeCard(this, tc, 14f)
        val tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = ThemeEngine.roundedBg(tc.surfaceTonal, dpF(99f))
            val p = dp(3f); setPadding(p, p, p, p)
        }
        listOf("steps" to "logged_steps", "map" to "live_map").forEach { (id, key) ->
            val act = recSubTab == id
            tabBar.addView(TextView(this).apply {
                text = Strings.t(key, lang); gravity = Gravity.CENTER
                textSize = 12.5f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
                setTextColor(if (act) tc.text else tc.textMuted)
                background = if (act) ThemeEngine.roundedBg(tc.surface, dpF(99f)) else null
                setPadding(dp(8f), dp(7f), dp(8f), dp(7f))
                setOnClickListener { recSubTab = id; renderActiveTab() }
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        logCard.addView(tabBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10f) })

        if (recSubTab == "steps") {
            if (draftSteps.isEmpty()) {
                logCard.addView(TextView(this).apply {
                    text = Strings.t("rec_empty_hint", lang); setTextColor(tc.textMuted); textSize = 13f * tc.textScaleMul; gravity = Gravity.CENTER
                    setPadding(dp(12f), dp(20f), dp(12f), dp(20f))
                })
            } else {
                draftSteps.forEachIndexed { idx, s ->
                    val info = RouteEngine.formatInboundStep(s, idx, lang)
                    val row = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                        background = ThemeEngine.roundedBg(tc.bg, dpF(12f))
                        setPadding(dp(10f), dp(9f), dp(10f), dp(9f))
                    }
                    row.addView(TextView(this).apply {
                        text = (idx + 1).toString(); gravity = Gravity.CENTER; textSize = 12f; setTypeface(typeface, Typeface.BOLD)
                        setTextColor(tc.textMuted); background = ThemeEngine.roundedBg(tc.surfaceTonal, dpF(99f))
                    }, LinearLayout.LayoutParams(dp(26f), dp(26f)).apply { marginEnd = dp(10f) })
                    val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                    col.addView(TextView(this).apply {
                        text = info.title + (if (!s.audioPath.isNullOrEmpty()) " 🎙" else "") + (if (!s.photoPath.isNullOrEmpty()) " 📷" else "")
                        setTextColor(tc.text); textSize = 13f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD); maxLines = 1
                    })
                    col.addView(TextView(this).apply {
                        text = Strings.formatFloorShort(info.floor, lang) + (if (s.stepsCount > 0) " · ${s.stepsCount} ${Strings.t("steps_word", lang)}" else "") + (if (info.detail.isNotEmpty()) " · ${info.detail}" else "")
                        setTextColor(tc.textMuted); textSize = 12f * tc.textScaleMul; maxLines = 1
                    })
                    row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    row.addView(TextView(this).apply {
                        text = "✕"; setTextColor(tc.textMuted); setPadding(dp(10f), dp(4f), dp(4f), dp(4f))
                        setOnClickListener { draftSteps.removeAt(idx); renderActiveTab() }
                    })
                    logCard.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6f) })
                }
            }
        } else {
            val liveMap = FloorMapView(this)
            val tmpRoute = BuildingRoute("draft", false, draftBuilding, "", draftEntrance, draftBuildingPhoto, draftStartFloor, "", draftSteps)
            liveMap.background = ThemeEngine.roundedBg(tc.bg, dpF(14f), tc.outline, dp(1f))
            liveMap.setMapData(tmpRoute, curF, draftSteps.lastIndex.takeIf { it >= 0 }, "go", emptySet(), lang, tc)
            logCard.addView(liveMap, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(220f)))
        }
        root.addView(logCard, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12f) })
        return scroll
    }

    // =========================================================================
    // TAB 3: SAVED BUILDINGS LIBRARY VIEW
    // =========================================================================
    private fun buildLibraryView(): View {
        val lang = prefs.lang
        val ar = lang == "ar"
        val dp = { v: Float -> ThemeEngine.dp(this, v) }
        val dpF = { v: Float -> ThemeEngine.dpF(this, v) }

        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16f), dp(14f), dp(16f), 0)
        }

        val listContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(12f), 0, dp(28f))
        }

        fun populateList() {
            listContainer.removeAllViews()
            val q = libraryQuery.trim().lowercase(Locale.getDefault())
            val filtered = routes.filter { r ->
                if (q.isEmpty()) true
                else (listOf(r.building, r.destination, r.entrance) + r.steps.map { it.note }).joinToString(" ").lowercase(Locale.getDefault()).contains(q)
            }
            if (filtered.isEmpty()) {
                val empty = ThemeEngine.makeCard(this, tc, 24f).apply { gravity = Gravity.CENTER }
                empty.addView(TextView(this).apply {
                    text = if (ar) "لا توجد نتائج مطابقة" else "No matching routes"
                    setTextColor(tc.textMuted); textSize = 15f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
                })
                listContainer.addView(empty)
                return
            }
            val grouped = LinkedHashMap<String, MutableList<BuildingRoute>>()
            for (r in filtered) {
                val key = r.building.ifBlank { if (ar) "مبنى غير مسمى" else "Unnamed Building" }
                grouped.getOrPut(key) { mutableListOf() }.add(r)
            }
            for ((bName, list) in grouped) {
                val bHead = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(4f), dp(6f), dp(4f), dp(8f))
                }
                val bPhoto = list.firstNotNullOfOrNull { it.buildingPhotoPath }
                if (bPhoto != null) {
                    media.loadBitmap(bPhoto, 160)?.let { bmp ->
                        bHead.addView(ImageView(this).apply {
                            setImageBitmap(bmp); scaleType = ImageView.ScaleType.CENTER_CROP
                            setOnClickListener { Dialogs.showPhotoLightbox(this@MainActivity, tc, lang, bPhoto, bName, media) }
                        }, LinearLayout.LayoutParams(dp(28f), dp(28f)).apply { marginEnd = dp(8f) })
                    }
                } else {
                    bHead.addView(ImageView(this).apply {
                        setImageDrawable(AppIcons.create(this@MainActivity, "saved", tc.textMuted, 16f))
                    }, LinearLayout.LayoutParams(dp(18f), dp(18f)).apply { marginEnd = dp(8f) })
                }
                bHead.addView(TextView(this).apply {
                    text = bName; setTextColor(tc.textMuted); textSize = 14f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                bHead.addView(ThemeEngine.makeChip(this, list.size.toString(), tc.surfaceTonal, tc.textMuted, tc))
                listContainer.addView(bHead)

                for (r in list) {
                    val card = ThemeEngine.makeCard(this, tc, 14f)
                    val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.TOP }
                    val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                    col.addView(TextView(this).apply {
                        text = r.destination; setTextColor(tc.text); textSize = 15f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
                    })
                    val tot = r.totalStepsCount()
                    col.addView(TextView(this).apply {
                        text = "${Strings.formatFloorShort(r.startFloor, lang)} → ${Strings.formatFloorShort(r.endFloor(), lang)}" +
                            (if (tot > 0) " · ~$tot ${Strings.t("steps_word", lang)}" else " · ${r.steps.size}") +
                            " · ${r.entrance}"
                        setTextColor(tc.textMuted); textSize = 12f * tc.textScaleMul; setPadding(0, dp(3f), 0, 0)
                    })
                    top.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    top.addView(FrameLayout(this).apply {
                        isClickable = true
                        addView(ImageView(this@MainActivity).apply { setImageDrawable(AppIcons.create(this@MainActivity, "menu", tc.textMuted, 18f)) }, FrameLayout.LayoutParams(dp(18f), dp(18f), Gravity.CENTER))
                        setOnClickListener {
                            Dialogs.showActionSheet(this@MainActivity, tc, lang, r.destination, listOf(
                                Dialogs.ActionItem(Strings.t("share_qr", lang)) { Dialogs.showQrShare(this@MainActivity, tc, lang, r) { code -> sharePlainText("Way In Out Route Code", code) } },
                                Dialogs.ActionItem(if (ar) "تعديل المسار" else "Edit Route") { editRoute(r) },
                                Dialogs.ActionItem(if (ar) "مشاركة طريق الخروج" else "Share Exit Directions") { sharePlainText(r.destination, RouteEngine.buildDirectionsText(r, "exit", lang)) },
                                Dialogs.ActionItem(if (ar) "مشاركة طريق الذهاب" else "Share Go Directions") { sharePlainText(r.destination, RouteEngine.buildDirectionsText(r, "go", lang)) },
                                Dialogs.ActionItem(if (ar) "حذف المسار" else "Delete Route", danger = true) { confirmDeleteRoute(r) }
                            ))
                        }
                    }, LinearLayout.LayoutParams(dp(36f), dp(36f)))
                    card.addView(top)

                    val acts = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(10f), 0, 0) }
                    acts.addView(ThemeEngine.makePillButton(this, Strings.t("exit_path", lang), tc.primarySoft, tc.primaryOnSoft, tc, 38f) {
                        selectedRouteId = r.id; guideMode = "exit"; guideStepIdx = 0; selectedMapFloor = null
                        pedGuideSteps = 0; pedGuideStepStart = 0; alertedForStepIdx = -1
                        switchTab("guide")
                    }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    acts.addView(ThemeEngine.makePillButton(this, Strings.t("go_path", lang), tc.goSoft, tc.goOnSoft, tc, 38f) {
                        selectedRouteId = r.id; guideMode = "go"; guideStepIdx = 0; selectedMapFloor = null
                        pedGuideSteps = 0; pedGuideStepStart = 0; alertedForStepIdx = -1
                        switchTab("guide")
                    }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(8f) })
                    card.addView(acts)
                    listContainer.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10f) })
                }
            }
        }

        // Toolbar (Search + Parking + Menu)
        val tb = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val search = Dialogs.makeInput(this, tc, Strings.t("search_ph", lang), libraryQuery).apply {
            background = ThemeEngine.roundedBg(tc.surface, dpF(99f), tc.outline, dp(1f))
            setPadding(dp(16f), dp(10f), dp(16f), dp(10f))
            addTextChangedListener(simpleWatcher { libraryQuery = it; populateList() })
        }
        tb.addView(search, LinearLayout.LayoutParams(0, dp(46f), 1f))
        tb.addView(FrameLayout(this).apply {
            isClickable = true
            background = ThemeEngine.rippleBg(tc.surfaceTonal, dpF(99f), if (tc.isDark) 0x33FFFFFF else 0x22000000)
            addView(ImageView(this@MainActivity).apply { setImageDrawable(AppIcons.create(this@MainActivity, "parking", tc.text, 20f)) }, FrameLayout.LayoutParams(dp(20f), dp(20f), Gravity.CENTER))
            setOnClickListener { openParkingSheet() }
        }, LinearLayout.LayoutParams(dp(46f), dp(46f)).apply { marginStart = dp(8f) })
        tb.addView(FrameLayout(this).apply {
            isClickable = true
            background = ThemeEngine.rippleBg(tc.surfaceTonal, dpF(99f), if (tc.isDark) 0x33FFFFFF else 0x22000000)
            addView(ImageView(this@MainActivity).apply { setImageDrawable(AppIcons.create(this@MainActivity, "menu", tc.text, 20f)) }, FrameLayout.LayoutParams(dp(20f), dp(20f), Gravity.CENTER))
            setOnClickListener {
                Dialogs.showActionSheet(this@MainActivity, tc, lang, Strings.t("nav_saved", lang), listOf(
                    Dialogs.ActionItem(if (ar) "مسار مبنى جديد" else "New Building Route") { resetDraft(); switchTab("record") },
                    Dialogs.ActionItem(Strings.t("park_sheet_title", lang)) { openParkingSheet() },
                    Dialogs.ActionItem(Strings.t("import_code_title", lang)) { onImportQrCode() },
                    Dialogs.ActionItem(Strings.t("btn_backup_save", lang)) { onBackupSave() },
                    Dialogs.ActionItem(Strings.t("btn_restore", lang)) { onBackupRestorePick() },
                    Dialogs.ActionItem(Strings.t("nav_settings", lang)) { switchTab("settings") }
                ))
            }
        }, LinearLayout.LayoutParams(dp(46f), dp(46f)).apply { marginStart = dp(6f) })
        outer.addView(tb)

        populateList()
        val scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(listContainer) }
        outer.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        return outer
    }

    // =========================================================================
    // ACTIONS, COMPOSER, PARKING, RECORDING & ROUTE MANAGEMENT
    // =========================================================================
    private fun quickLogStep(
        action: StepAction,
        toFloor: Int? = null,
        dist: String = "medium",
        side: String = "right",
        note: String = "",
        stepsCount: Int = pedRecSegment,
        photoPath: String? = null,
        audioPath: String? = null
    ) {
        val curF = getCurrentDraftFloor()
        val step = RouteStep(
            id = "st-${System.currentTimeMillis()}-${(100..999).random()}",
            type = action.id,
            floor = curF,
            fromFloor = if (action.isVertical) curF else null,
            toFloor = if (action.isVertical) (toFloor ?: (curF + 1)) else null,
            dist = if (action.hasLength) dist else null,
            side = if (action.hasSide) side else null,
            stepsCount = stepsCount,
            heading = currentHeading,
            note = note,
            photoPath = photoPath,
            audioPath = audioPath
        )
        draftSteps.add(step)
        pedRecSegment = 0
        if (currentHeading != null) refHeading = currentHeading
        pendingAutoTurn = null
        media.vibrate("tick")
        toast(Strings.actionLabel(action.id, prefs.lang) + if (stepsCount > 0) " ($stepsCount ${Strings.t("steps_word", prefs.lang)})" else " ✓")
        renderActiveTab()
    }

    private fun openStepComposer(action: StepAction, presetToFloor: Int?) {
        val ctrl = Dialogs.StepComposerController(
            ctx = this,
            tc = tc,
            lang = prefs.lang,
            action = action,
            currentFloor = getCurrentDraftFloor(),
            initialSteps = pedRecSegment,
            presetToFloor = presetToFloor,
            media = media,
            onToggleVoiceRecord = { handleVoiceRecordToggle() },
            onSpeechToText = {
                if (!media.launchSpeechToText(prefs.lang, REQ_SPEECH)) {
                    toast(if (prefs.lang == "ar") "الإملاء الصوتي غير متوفر" else "Speech-to-text unavailable")
                }
            },
            onQuickCamera = { activeCameraSlot = "step"; launchCameraSlot() },
            onPickGallery = { activeCameraSlot = "step"; launchGallerySlot() },
            onConfirm = { tf, d, sd, note, sc, ph, au ->
                activeComposer = null
                quickLogStep(action, tf, d, sd, note, sc, ph, au)
            }
        )
        activeComposer = ctrl
        ctrl.show()
    }

    private fun handleVoiceRecordToggle() {
        if (media.isRecordingAudio) {
            val saved = media.stopVoiceRecording(true)
            if (saved != null) {
                activeComposer?.attachAudio(saved)
                toast(if (prefs.lang == "ar") "تم حفظ التسجيل الصوتي" else "Voice note saved")
            } else {
                activeComposer?.renderVoiceRow()
            }
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pendingVoiceRecordAfterPerm = true
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), PERM_AUDIO)
            return
        }
        if (media.startVoiceRecording()) {
            activeComposer?.renderVoiceRow()
        } else {
            toast(if (prefs.lang == "ar") "تعذر بدء التسجيل الصوتي" else "Could not start voice recording")
        }
    }

    private fun openParkingSheet() {
        val ctrl = Dialogs.ParkingSheetController(
            ctx = this,
            tc = tc,
            lang = prefs.lang,
            media = media,
            onTakePhoto = { activeCameraSlot = "parking"; launchCameraSlot() },
            onStartFromCar = { bName, fl, bay, photo ->
                activeParking = null
                resetDraft()
                draftBuilding = bName
                draftEntrance = "$bay (${Strings.formatFloorShort(fl, prefs.lang)})"
                draftBuildingPhoto = photo
                draftStartFloor = fl
                draftSteps.add(RouteStep("st-park-${System.currentTimeMillis()}", "parking", fl, stepsCount = 0, note = bay, photoPath = photo))
                draftActive = true
                pedRecRunning = true
                switchTab("record")
                toast(if (prefs.lang == "ar") "تم حفظ السيارة — ابدأ المشي الآن" else "Car spot saved — walk in!")
            }
        )
        activeParking = ctrl
        ctrl.show()
    }

    private fun saveFinishedRoute(dest: String) {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        val routeObj = BuildingRoute(
            id = editingRouteId ?: "rt-${System.currentTimeMillis()}",
            isDemo = false,
            building = draftBuilding.ifBlank { "My Building" },
            destination = dest,
            entrance = draftEntrance.ifBlank { "Main Entrance" },
            buildingPhotoPath = draftBuildingPhoto,
            startFloor = draftStartFloor,
            updatedAt = sdf.format(Date()),
            steps = draftSteps.toMutableList()
        )
        val editId = editingRouteId
        if (editId != null) {
            val i = routes.indexOfFirst { it.id == editId }
            if (i >= 0) routes[i] = routeObj else routes.add(0, routeObj)
        } else {
            routes.add(0, routeObj)
        }
        db.saveAllRoutes(routes)
        selectedRouteId = routeObj.id
        guideMode = "exit"; guideStepIdx = 0; selectedMapFloor = null
        pedGuideSteps = 0; pedGuideStepStart = 0; alertedForStepIdx = -1
        resetDraft()
        switchTab("guide")
        toast(if (prefs.lang == "ar") "تم الحفظ! طريق الخروج جاهز" else "Saved! Reversed exit path ready")
    }

    private fun editRoute(r: BuildingRoute) {
        editingRouteId = r.id
        draftBuilding = r.building
        draftDestination = r.destination
        draftEntrance = r.entrance
        draftBuildingPhoto = r.buildingPhotoPath
        draftStartFloor = r.startFloor
        draftSteps = r.steps.map { it.copy() }.toMutableList()
        draftActive = true
        recSubTab = "steps"
        pedRecRunning = true
        pedRecSegment = 0
        switchTab("record")
    }

    private fun confirmDeleteRoute(r: BuildingRoute) {
        val ar = prefs.lang == "ar"
        Dialogs.showConfirm(this, tc, prefs.lang, if (ar) "حذف المسار" else "Delete Route", if (ar) "حذف \"${r.destination}\" نهائياً؟" else "Permanently delete \"${r.destination}\"?") {
            routes.removeAll { it.id == r.id }
            db.saveAllRoutes(routes)
            if (selectedRouteId == r.id) { selectedRouteId = routes.firstOrNull()?.id; guideStepIdx = 0 }
            renderActiveTab()
            toast(if (ar) "تم حذف المسار" else "Route deleted")
        }
    }

    private fun resetDraft() {
        editingRouteId = null
        draftActive = false
        oneTapFast = prefs.defaultOneTap
        pedRecRunning = false
        pedRecSegment = 0
        refHeading = null
        pendingAutoTurn = null
        pendingBaroDelta = 0
        draftBuilding = ""
        draftDestination = ""
        draftEntrance = if (prefs.lang == "ar") "المدخل الرئيسي" else "Main Entrance"
        draftBuildingPhoto = null
        draftStartFloor = prefs.defaultStartFloor
        draftSteps = mutableListOf()
        syncSensors(); syncWakeLock(); syncLiveNotification()
    }

    // =========================================================================
    // SENSOR CALLBACKS, WAKE LOCK & BACKGROUND LIVE NOTIFICATION
    // =========================================================================
    private fun syncSensors() {
        val needPed = (activeTab == "record" && draftActive && pedRecRunning) || (activeTab == "guide" && pedGuideRunning)
        val needCompass = prefs.compassEnabled && ((activeTab == "record" && draftActive) || activeTab == "guide")
        val needBaro = prefs.barometerEnabled && (activeTab == "record" && draftActive)

        if (needPed && sensors.hasHwStepSensor() && !sensors.hasActivityPermission() && !askedActivityPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            askedActivityPerm = true
            requestPermissions(arrayOf(Manifest.permission.ACTIVITY_RECOGNITION), PERM_ACTIVITY)
        }
        sensors.sensitivity = prefs.sensitivity
        sensors.configure(needPed, needCompass, needBaro)
    }

    private fun syncWakeLock() {
        val active = prefs.keepAwake && (activeTab == "guide" || (activeTab == "record" && draftActive))
        if (active) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun syncLiveNotification() {
        if (!prefs.liveNotif) {
            WalkingService.stop(this)
            return
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), PERM_NOTIF)
            return
        }
        val lang = prefs.lang
        if (activeTab == "record" && draftActive) {
            WalkingService.update(this, "Way In Out · $draftBuilding", "${Strings.formatFloor(getCurrentDraftFloor(), lang)} · ${getRecTotalSteps()} ${Strings.t("steps_word", lang)}")
        } else if (activeTab == "guide") {
            val r = getSelectedRoute()
            if (r != null) {
                val st = RouteEngine.buildGuidedSteps(r, guideMode, lang).getOrNull(guideStepIdx)
                if (st != null) {
                    val hdr = "${if (guideMode == "exit") Strings.t("exit_path", lang) else Strings.t("go_path", lang)} · ${Strings.formatFloorShort(st.floor, lang)}"
                    WalkingService.update(this, hdr, "${st.title} ($pedGuideSteps ${Strings.t("steps_word", lang)})")
                }
            }
        }
    }

    private fun updateLivePedText() {
        val lang = prefs.lang
        recSegNumTv?.text = pedRecSegment.toString()
        recTotalTv?.text = "${Strings.t("total_word", lang)}: ${getRecTotalSteps()} · "
        recSensorSrcTv?.text = Strings.sensorSourceLabel(sensors.activeStepSource, pedRecRunning, lang)

        val r = getSelectedRoute()
        val cur = r?.let { RouteEngine.buildGuidedSteps(it, guideMode, lang).getOrNull(guideStepIdx) }
        val walked = maxOf(0, pedGuideSteps - pedGuideStepStart)
        guideStepsChipTv?.text = if (cur != null && cur.stepsCount > 0) "$walked/${cur.stepsCount} ${Strings.t("steps_word", lang)}" else "$pedGuideSteps ${Strings.t("steps_word", lang)}"

        if (cur != null && cur.stepsCount >= 4) {
            val threshold = maxOf(3, (cur.stepsCount * (prefs.turnAlertPct / 100f)).toInt())
            if (walked >= threshold) {
                guideTurnAlertBox?.visibility = View.VISIBLE
                if (alertedForStepIdx != guideStepIdx) {
                    alertedForStepIdx = guideStepIdx
                    if (prefs.hapticTurnAlert) media.vibrate("turn")
                }
            } else {
                guideTurnAlertBox?.visibility = View.GONE
            }
        }
    }

    override fun onStepDetected(delta: Int) {
        runOnUiThread {
            if (activeTab == "record" && draftActive && pedRecRunning) {
                pedRecSegment += delta
                updateLivePedText()
                syncLiveNotification()
            } else if (activeTab == "guide" && pedGuideRunning) {
                pedGuideSteps += delta
                updateLivePedText()
                syncLiveNotification()
            }
        }
    }

    override fun onHeadingChanged(degrees: Int) {
        if (!prefs.compassEnabled) return
        runOnUiThread {
            currentHeading = degrees
            val lbl = "$degrees° ${Strings.headingCardinal(degrees, prefs.lang)}"
            guideCompassChipTv?.apply { text = lbl; visibility = View.VISIBLE }
            recCompassChipTv?.apply { text = lbl; visibility = View.VISIBLE }

            if (activeTab == "record" && draftActive) {
                val ref = refHeading
                if (ref == null) {
                    refHeading = degrees
                } else {
                    val diff = ((degrees - ref + 540) % 360) - 180
                    if (abs(diff) in 65..145) {
                        val turn = if (diff > 0) "turn_right" else "turn_left"
                        if (pendingAutoTurn != turn) {
                            pendingAutoTurn = turn
                            recAutoTurnTv?.text = autoTurnLabel(turn, prefs.lang)
                            recAutoTurnBanner?.visibility = View.VISIBLE
                        }
                    }
                }
            }
        }
    }

    override fun onFloorShiftDetected(deltaFloors: Int) {
        if (!prefs.barometerEnabled || !(activeTab == "record" && draftActive)) return
        runOnUiThread {
            pendingBaroDelta = deltaFloors
            recBaroTv?.text = baroLabel(deltaFloors, prefs.lang)
            recBaroBanner?.visibility = View.VISIBLE
            media.vibrate("tick")
        }
    }

    override fun onSensorSourceChanged(source: String) {
        runOnUiThread {
            recSensorSrcTv?.text = Strings.sensorSourceLabel(source, pedRecRunning, prefs.lang)
        }
    }

    // =========================================================================
    // SETTINGS HOST CALLBACKS & NATIVE BACKUP / RESTORE
    // =========================================================================
    override fun onPrefsUpdated(rebuildAll: Boolean, restartSensors: Boolean) {
        db.savePrefs(prefs)
        media.setTtsLanguage(prefs.lang)
        sensors.sensitivity = prefs.sensitivity
        pedGuideRunning = prefs.autoGuideSteps
        oneTapFast = prefs.defaultOneTap
        if (!draftActive) draftStartFloor = prefs.defaultStartFloor
        syncWakeLock()
        syncLiveNotification()
        if (restartSensors) syncSensors()
        if (rebuildAll) refreshThemeAndUi() else renderActiveTab()
    }

    override fun onBackupSave() {
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        pendingBackupJson = db.buildBackupJson(routes, prefs)
        try {
            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/json"
                putExtra(Intent.EXTRA_TITLE, "way-in-out-backup-$dateStr.json")
            }
            startActivityForResult(intent, REQ_BACKUP_SAVE)
        } catch (_: Exception) {
            pendingBackupJson = null
            onBackupShare()
        }
    }

    override fun onBackupShare() {
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val name = "way-in-out-backup-$dateStr.json"
        val json = db.buildBackupJson(routes, prefs)
        try {
            val outFile = CameraFileProvider.getCaptureFile(this, name)
            FileOutputStream(outFile).use { it.write(json.toByteArray(StandardCharsets.UTF_8)) }
            val uri = CameraFileProvider.getCaptureUri(name)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_SUBJECT, "Way In Out Backup")
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                clipData = ClipData.newRawUri("backup", uri)
            }
            startActivity(Intent.createChooser(send, Strings.t("btn_backup_share", prefs.lang)))
        } catch (_: Exception) {
            toast(if (prefs.lang == "ar") "تعذرت مشاركة النسخة الاحتياطية" else "Could not share backup")
        }
    }

    override fun onBackupRestorePick() {
        try {
            val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
            }
            startActivityForResult(Intent.createChooser(intent, Strings.t("btn_restore", prefs.lang)), REQ_BACKUP_RESTORE)
        } catch (_: Exception) {
            toast(if (prefs.lang == "ar") "تعذر فتح مدير الملفات" else "Could not open file picker")
        }
    }

    override fun onImportQrCode() {
        Dialogs.showImportCode(this, tc, prefs.lang) { code ->
            val route = RouteEngine.decodeShareCode(code)
            if (route == null) {
                toast(if (prefs.lang == "ar") "رمز غير صالح" else "Invalid route code")
            } else {
                routes.add(0, route)
                db.saveAllRoutes(routes)
                selectedRouteId = route.id; guideMode = "go"; guideStepIdx = 0
                switchTab("guide")
                toast(if (prefs.lang == "ar") "تم استيراد المسار بنجاح" else "Route imported!")
            }
        }
    }

    override fun onResetDemos() {
        val ids = routes.map { it.id }.toSet()
        var added = 0
        for (d in RouteEngine.createDemoRoutes()) {
            if (!ids.contains(d.id)) { routes.add(d); added++ }
        }
        db.saveAllRoutes(routes)
        if (selectedRouteId == null) selectedRouteId = routes.firstOrNull()?.id
        renderActiveTab()
        toast(
            if (prefs.lang == "ar") (if (added > 0) "تمت استعادة المسارات التجريبية" else "المسارات التجريبية موجودة بالفعل")
            else (if (added > 0) "Demo routes restored" else "Demo routes are already present")
        )
    }

    override fun onClearAllRoutes() {
        val ar = prefs.lang == "ar"
        Dialogs.showConfirm(
            this, tc, prefs.lang,
            if (ar) "مسح جميع المسارات" else "Clear All Routes",
            if (ar) "سيتم حذف جميع المسارات والمباني المحفوظة نهائياً. يُنصح بحفظ نسخة احتياطية أولاً!" else "All saved buildings and routes will be permanently deleted. Consider saving a backup first!"
        ) {
            routes.clear()
            selectedRouteId = null; guideStepIdx = 0
            db.saveAllRoutes(routes)
            renderActiveTab()
            toast(if (ar) "تم مسح جميع المسارات" else "All routes cleared")
        }
    }

    // =========================================================================
    // ACTIVITY RESULTS, PERMISSIONS & LIFECYCLE
    // =========================================================================
    private fun launchCameraSlot() {
        if (!media.launchCamera(REQ_CAMERA)) {
            toast(if (prefs.lang == "ar") "تعذر فتح الكاميرا" else "Could not open camera")
        }
    }

    private fun launchGallerySlot() {
        try {
            val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
            }
            startActivityForResult(Intent.createChooser(intent, Strings.t("gallery", prefs.lang)), REQ_GALLERY)
        } catch (_: Exception) {
        }
    }

    private fun applyPhotoToSlot(path: String) {
        when (activeCameraSlot) {
            "building" -> {
                draftBuildingPhoto = path
                renderActiveTab()
                toast(if (prefs.lang == "ar") "تم حفظ صورة المبنى" else "Building photo saved")
            }
            "parking" -> {
                activeParking?.onPhotoCaptured(path)
                toast(if (prefs.lang == "ar") "تم تصوير الموقف" else "Parking photo saved")
            }
            else -> {
                activeComposer?.attachPhoto(path)
                toast(if (prefs.lang == "ar") "تم إرفاق الصورة" else "Photo attached")
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            REQ_CAMERA -> if (resultCode == RESULT_OK) {
                media.processCameraResult(data)?.let { applyPhotoToSlot(it) }
            }
            REQ_GALLERY -> if (resultCode == RESULT_OK && data?.data != null) {
                media.importGalleryImage(data.data!!)?.let { applyPhotoToSlot(it) }
            }
            REQ_SPEECH -> if (resultCode == RESULT_OK && data != null) {
                val matches = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                val text = matches?.firstOrNull().orEmpty()
                if (text.isNotEmpty()) {
                    activeComposer?.appendSpeechText(text)
                    toast(if (prefs.lang == "ar") "تم تحويل الصوت إلى نص" else "Speech converted to text")
                }
                media.extractSpeechAudio(data)?.let { audioPath ->
                    activeComposer?.attachAudio(audioPath)
                }
            }
            REQ_BACKUP_SAVE -> {
                val json = pendingBackupJson
                pendingBackupJson = null
                if (resultCode == RESULT_OK && data?.data != null && json != null) {
                    try {
                        contentResolver.openOutputStream(data.data!!)?.use { os ->
                            os.write(json.toByteArray(StandardCharsets.UTF_8))
                            os.flush()
                        }
                        toast(if (prefs.lang == "ar") "تم حفظ النسخة الاحتياطية بنجاح!" else "Backup saved successfully!")
                    } catch (_: Exception) {
                        toast(if (prefs.lang == "ar") "فشل حفظ الملف" else "Failed to save backup file")
                    }
                }
            }
            REQ_BACKUP_RESTORE -> if (resultCode == RESULT_OK && data?.data != null) {
                try {
                    val raw = contentResolver.openInputStream(data.data!!)?.use {
                        String(it.readBytes(), StandardCharsets.UTF_8)
                    } ?: ""
                    val parsed = db.parseBackupJson(raw)
                    if (parsed == null) {
                        toast(if (prefs.lang == "ar") "ملف النسخة الاحتياطية غير صالح" else "Invalid backup file")
                    } else {
                        Dialogs.showRestoreOptions(this, tc, prefs.lang, parsed) { replace, includePrefs ->
                            if (replace) {
                                routes = parsed.routes.toMutableList()
                            } else {
                                val ids = routes.map { it.id }.toSet()
                                parsed.routes.forEachIndexed { idx, item ->
                                    val id = if (ids.contains(item.id)) "imp-${System.currentTimeMillis()}-$idx" else item.id
                                    routes.add(0, item.copy(id = id))
                                }
                            }
                            db.saveAllRoutes(routes)
                            selectedRouteId = routes.firstOrNull()?.id
                            guideStepIdx = 0
                            if (includePrefs && parsed.prefsJson != null) {
                                prefs.applyFromJson(parsed.prefsJson, parsed.lang, parsed.sensitivity)
                                db.savePrefs(prefs)
                                onPrefsUpdated(rebuildAll = true, restartSensors = true)
                            } else {
                                renderActiveTab()
                            }
                            toast(if (prefs.lang == "ar") "تمت استعادة ${parsed.routes.size} مسار بنجاح!" else "Restored ${parsed.routes.size} route(s)!")
                        }
                    }
                } catch (_: Exception) {
                    toast(if (prefs.lang == "ar") "ملف النسخة الاحتياطية غير صالح" else "Invalid backup file")
                }
            }
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        when (requestCode) {
            PERM_ACTIVITY -> sensors.refresh()
            PERM_AUDIO -> {
                if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED && pendingVoiceRecordAfterPerm) {
                    pendingVoiceRecordAfterPerm = false
                    handleVoiceRecordToggle()
                } else {
                    pendingVoiceRecordAfterPerm = false
                }
            }
            PERM_NOTIF -> {
                if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) syncLiveNotification()
            }
        }
    }

    override fun onPause() {
        super.onPause()
        // Keep sensors running in background if Live Notification / Background Steps is ON!
        if (!prefs.liveNotif) sensors.stopAll()
        if (media.isRecordingAudio) {
            media.stopVoiceRecording(true)?.let { activeComposer?.attachAudio(it) }
        }
    }

    override fun onResume() {
        super.onResume()
        syncSensors()
    }

    override fun onDestroy() {
        sensors.stopAll()
        media.release()
        WalkingService.stop(this)
        super.onDestroy()
    }

    // =========================================================================
    // HELPERS
    // =========================================================================
    private fun toneColors(tone: String): Pair<Int, Int> = when (tone) {
        "primary" -> tc.primarySoft to tc.primaryOnSoft
        "go" -> tc.goSoft to tc.goOnSoft
        "warn" -> tc.warnSoft to tc.warnOnSoft
        "ok" -> tc.okSoft to tc.okOnSoft
        else -> tc.surfaceTonal to tc.text
    }

    private fun autoTurnLabel(turn: String?, lang: String): String = if (lang == "ar") {
        if (turn == "turn_right") "البوصلة رصدت انعطافاً يميناً — تسجيل؟" else "البوصلة رصدت انعطافاً يساراً — تسجيل؟"
    } else {
        if (turn == "turn_right") "Compass detected Right Turn?" else "Compass detected Left Turn?"
    }

    private fun baroLabel(delta: Int, lang: String): String = if (lang == "ar") {
        if (delta > 0) "تم رصد صعود طابق — تسجيل؟" else "تم رصد نزول طابق — تسجيل؟"
    } else {
        if (delta > 0) "Moved up 1 floor?" else "Moved down 1 floor?"
    }

    private fun sharePlainText(title: String, content: String) {
        try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TEXT, content)
            }
            startActivity(Intent.createChooser(intent, title))
        } catch (_: Exception) {
        }
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    private fun simpleWatcher(onChanged: (String) -> Unit) = object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
        override fun afterTextChanged(s: Editable?) { onChanged(s?.toString() ?: "") }
    }
}
