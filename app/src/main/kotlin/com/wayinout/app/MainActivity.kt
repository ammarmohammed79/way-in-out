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
import android.view.KeyEvent
import android.view.MotionEvent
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
        private const val PERM_CAMERA = 2004
        private const val ACTION_PARK_CAR = "com.wayinout.app.ACTION_PARK_CAR"
        private const val ACTION_NEW_ROUTE = "com.wayinout.app.ACTION_NEW_ROUTE"
        private const val ACTION_LAST_EXIT = "com.wayinout.app.ACTION_LAST_EXIT"
    }

    override lateinit var db: RouteDatabase
    override lateinit var prefs: AppPrefs
    override var routes: MutableList<BuildingRoute> = mutableListOf()
    override lateinit var tc: ThemeColors

    private lateinit var sensors: SensorEngine
    private lateinit var media: MediaHelper
    private lateinit var instantCam: InstantCamera

    // Navigation & Guide State
    private var activeTab = "guide"
    private var selectedRouteId: String? = null
    private var guideMode = "exit"
    private var guideStepIdx = 0
    private var guideSubView = "steps" // "steps" | "map2d" | "stack"
    private var selectedMapFloor: Int? = null
    private var libraryQuery = ""
    private var libraryFilter = "all" // "all" | "fav" | category id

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
    private var draftCategory = "general"
    private var draftRouteNote = ""
    private var draftParkedAtMs: Long? = null
    private var draftSteps: MutableList<RouteStep> = mutableListOf()

    // Live Sensor & Pedometer State
    private var pedRecRunning = false
    private var pedRecSegment = 0
    private var pedGuideRunning = true
    private var pedGuideSteps = 0
    private var pedGuideStepStart = 0
    private var alertedForStepIdx = -1
    private var autoAdvancedForStepIdx = -1
    private var currentHeading: Int? = null
    private var refHeading: Int? = null
    private var pendingAutoTurn: String? = null
    private var pendingBaroDelta = 0
    private var askedActivityPerm = false

    // Active Sheet / Async Slots
    private var activeCameraSlot = "step" // "building" | "parking" | "step" | "quick_record" | "quick_note"
    private var sttTarget = "composer" // "composer" | "quick_record" | "quick_note"
    private var pendingBackupJson: String? = null
    private var pendingAudioAction: String? = null
    private var pendingCameraAction: String? = null
    private var activeComposer: Dialogs.StepComposerController? = null
    private var activeParking: Dialogs.ParkingSheetController? = null
    private var activeQuickNote: Dialogs.QuickNoteSheetController? = null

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
    private var quickHoldBtn: LinearLayout? = null
    private var quickHoldTv: TextView? = null
    private var quickHoldIv: ImageView? = null
    private var mapHeadingUp = false
    private var guideBaroConfirmed = false
    private var guideBaroBanner: LinearLayout? = null
    private var activeMapView: FloorMapView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Strings.init(this)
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
        instantCam = InstantCamera(this, media)
        WalkingService.createChannel(this)

        buildShell()
        refreshThemeAndUi()
        syncSensors()
        syncWakeLock()
        handleShortcutIntent(intent)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (intent != null) handleShortcutIntent(intent)
    }

    private fun handleShortcutIntent(intent: Intent?) {
        when (intent?.action) {
            ACTION_PARK_CAR -> {
                switchTab("record")
                openParkingSheet()
            }
            ACTION_NEW_ROUTE -> {
                resetDraft()
                switchTab("record")
            }
            ACTION_LAST_EXIT -> {
                if (routes.isNotEmpty()) {
                    selectedRouteId = routes.first().id
                    guideMode = "exit"
                    guideStepIdx = 0
                    pedGuideSteps = 0; pedGuideStepStart = 0
                    alertedForStepIdx = -1; autoAdvancedForStepIdx = -1
                }
                switchTab("guide")
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (prefs.volumeKeysMode && event.action == KeyEvent.ACTION_DOWN) {
            val code = event.keyCode
            if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN) {
                if (activeTab == "record" && draftActive) {
                    if (code == KeyEvent.KEYCODE_VOLUME_UP) {
                        triggerQuickRecordInstantSnap()
                    } else {
                        toggleQuickRecordVoiceNote()
                    }
                    return true
                } else if (activeTab == "guide" && getSelectedRoute() != null) {
                    if (code == KeyEvent.KEYCODE_VOLUME_UP) advanceGuideStep(1) else advanceGuideStep(-1)
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun buildShell() {
        tc = ThemeEngine.colors(prefs, ThemeEngine.isSystemNight(this), this)
        rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(tc.bg)
            layoutDirection = if (Strings.isRtl(prefs.lang)) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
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

    private fun applyDockContentPadding(target: View, baseH: Float = 16f, baseTop: Float = 16f, baseBot: Float = 24f) {
        val dp = { v: Float -> ThemeEngine.dp(this, v) }
        val isFloating = prefs.dockStyle != "classic"
        val pos = prefs.dockPosition
        val sizeBoost = when (prefs.dockSize) {
            "large" -> 16f
            "small" -> -8f
            else -> 0f
        }
        val labelBoost = if (prefs.dockShowLabels || prefs.dockStyle == "expressive") 8f else 0f
        val topPad = if (isFloating && pos == "top") baseTop + 72f + sizeBoost + labelBoost else baseTop
        val botPad = if (isFloating && pos == "bottom") baseBot + 72f + sizeBoost + labelBoost else baseBot
        val leftPad = if (isFloating && pos == "left") baseH + 72f + sizeBoost else baseH
        val rightPad = if (isFloating && pos == "right") baseH + 72f + sizeBoost else baseH
        target.setPadding(dp(leftPad), dp(topPad), dp(rightPad), dp(botPad))
    }

    private fun rebuildChrome() {
        tc = ThemeEngine.colors(prefs, ThemeEngine.isSystemNight(this), this)
        ThemeEngine.applySystemBars(this, tc)
        rootLayout.setBackgroundColor(tc.bg)
        rootLayout.layoutDirection = if (Strings.isRtl(prefs.lang)) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        rootLayout.removeAllViews()

        val dp = { v: Float -> ThemeEngine.dp(this, v) }
        val dpF = { v: Float -> ThemeEngine.dpF(this, v) }

        // Top App Bar (8pt grid aligned, layout-aware)
        val isCompactLayout = tc.layout == "compact"
        val isBrutalist = tc.layout == "brutalist"
        val isExpressiveDock = prefs.dockStyle == "expressive"
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(tc.bg)
            setPadding(dp(16f), dp(if (isCompactLayout) 8f else 12f), dp(16f), dp(if (isCompactLayout) 8f else 12f))
        }
        topBar.addView(ImageView(this).apply {
            setImageResource(R.drawable.app_brand_icon)
            scaleType = ImageView.ScaleType.CENTER_CROP
        }, LinearLayout.LayoutParams(dp(32f), dp(32f)).apply { marginEnd = dp(12f) })
        topBar.addView(TextView(this).apply {
            text = "Way In Out"
            setTextColor(tc.text)
            textSize = (if (isCompactLayout) 17f else 19f) * tc.textScaleMul
            setTypeface(typeface, Typeface.BOLD)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val newBtnRadius = when (tc.layout) {
            "brutalist" -> dpF(8f)
            "compact" -> dpF(10f)
            else -> dpF(99f)
        }
        val newBtn = FrameLayout(this).apply {
            background = if (tc.layout == "glass") {
                ThemeEngine.makeLiquidGlassBg(this@MainActivity, tc, dpF(99f))
            } else {
                ThemeEngine.rippleBg(
                    tc.surfaceTonal, newBtnRadius,
                    if (tc.isDark) 0x33FFFFFF else 0x22000000,
                    if (isBrutalist) tc.outlineStrong else 0,
                    if (isBrutalist) dp(2f) else 0
                )
            }
            isClickable = true
            addView(ImageView(this@MainActivity).apply {
                setImageDrawable(AppIcons.create(this@MainActivity, "plus", tc.text, 20f))
            }, FrameLayout.LayoutParams(dp(20f), dp(20f), Gravity.CENTER))
            setOnClickListener {
                ThemeEngine.animateSpringPop(this)
                resetDraft()
                switchTab("record")
            }
        }
        topBar.addView(newBtn, LinearLayout.LayoutParams(dp(40f), dp(40f)))
        rootLayout.addView(topBar)
        rootLayout.addView(View(this).apply {
            setBackgroundColor(if (isBrutalist) tc.primary else tc.outline)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(if (isBrutalist) 2.5f else 1f).coerceAtLeast(1))
        })

        // Dock Geometry & Styling
        val isVerticalDock = prefs.dockPosition == "left" || prefs.dockPosition == "right"
        val isFloating = prefs.dockStyle != "classic"
        val showLabels = prefs.dockShowLabels

        val barThicknessDp = when {
            isExpressiveDock -> 64f // Exact 8×8pt M3 Expressive Floating Toolbar
            prefs.dockSize == "small" -> if (showLabels) 56f else 48f
            prefs.dockSize == "large" -> if (showLabels) 76f else 64f
            else -> if (showLabels) 64f else 56f
        }
        val railWidthDp = when {
            isExpressiveDock -> 64f
            prefs.dockSize == "small" -> if (showLabels) 62f else 52f
            prefs.dockSize == "large" -> if (showLabels) 82f else 68f
            else -> if (showLabels) 72f else 60f
        }
        val radiusPx = when {
            !isFloating -> 0f
            isExpressiveDock -> dpF(99f)
            prefs.dockShape == "rounded" -> dpF(20f)
            else -> dpF(99f)
        }

        contentHost = FrameLayout(this)
        bottomNavBar = LinearLayout(this).apply {
            orientation = if (isVerticalDock) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            val hPad = dp(if (isExpressiveDock) 8f else if (prefs.dockShape == "compact" && isFloating) 10f else 8f)
            val vPad = dp(6f)
            setPadding(hPad, vPad, hPad, vPad)
            when (prefs.dockStyle) {
                "expressive" -> {
                    background = ThemeEngine.roundedBg(tc.surface, radiusPx, tc.outlineStrong, dp(1f).coerceAtLeast(1))
                    elevation = dpF(12f)
                }
                "liquid" -> {
                    background = ThemeEngine.makeLiquidGlassBg(this@MainActivity, tc, radiusPx)
                    elevation = dpF(14f)
                }
                "floating" -> {
                    background = ThemeEngine.roundedBg(tc.surface, radiusPx, tc.outlineStrong, dp(1f).coerceAtLeast(1))
                    elevation = dpF(10f)
                }
                else -> {
                    setBackgroundColor(tc.surface)
                    elevation = 0f
                }
            }
        }

        if (!isFloating) {
            // Classic edge-to-edge Dock (Bottom / Top / Left / Right)
            val divider = View(this).apply { setBackgroundColor(tc.outline) }
            if (isVerticalDock) {
                val hWrap = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutDirection = View.LAYOUT_DIRECTION_LTR
                }
                val divLp = LinearLayout.LayoutParams(dp(1f).coerceAtLeast(1), LinearLayout.LayoutParams.MATCH_PARENT)
                val dockLp = LinearLayout.LayoutParams(dp(railWidthDp), LinearLayout.LayoutParams.MATCH_PARENT)
                val contLp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
                if (prefs.dockPosition == "left") {
                    hWrap.addView(bottomNavBar, dockLp)
                    hWrap.addView(divider, divLp)
                    hWrap.addView(contentHost, contLp)
                } else {
                    hWrap.addView(contentHost, contLp)
                    hWrap.addView(divider, divLp)
                    hWrap.addView(bottomNavBar, dockLp)
                }
                rootLayout.addView(hWrap, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            } else {
                val divLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1f).coerceAtLeast(1))
                val dockLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(barThicknessDp))
                val contLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
                if (prefs.dockPosition == "top") {
                    rootLayout.addView(bottomNavBar, dockLp)
                    rootLayout.addView(divider, divLp)
                    rootLayout.addView(contentHost, contLp)
                } else {
                    rootLayout.addView(contentHost, contLp)
                    rootLayout.addView(divider, divLp)
                    rootLayout.addView(bottomNavBar, dockLp)
                }
            }
        } else {
            // Floating / Liquid Glass / M3 Expressive (+ Detached Squircle FAB) Overlay Dock
            val bodyFrame = FrameLayout(this).apply {
                clipChildren = false
                clipToPadding = false
            }
            bodyFrame.addView(contentHost, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

            if (isExpressiveDock) {
                // Material 3 Expressive: Detached Floating Toolbar + Squircle '+' Quick-Action FAB (56x56dp)
                val dockCluster = LinearLayout(this).apply {
                    orientation = if (isVerticalDock) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER
                    clipChildren = false
                    clipToPadding = false
                }
                val toolbarLp = if (isVerticalDock) {
                    LinearLayout.LayoutParams(dp(railWidthDp), ViewGroup.LayoutParams.WRAP_CONTENT)
                } else {
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(barThicknessDp))
                }
                dockCluster.addView(bottomNavBar, toolbarLp)

                val fab = FrameLayout(this).apply {
                    isClickable = true
                    isFocusable = true
                    background = ThemeEngine.makeExpressiveShapeBg(this@MainActivity, "squircle", tc.primary)
                    elevation = dpF(12f)
                    addView(ImageView(this@MainActivity).apply {
                        setImageDrawable(AppIcons.create(this@MainActivity, "plus", tc.primaryFg, 24f))
                    }, FrameLayout.LayoutParams(dp(24f), dp(24f), Gravity.CENTER))
                    setOnClickListener {
                        ThemeEngine.animateSpringPop(this)
                        resetDraft()
                        switchTab("record")
                    }
                }
                val fabLp = LinearLayout.LayoutParams(dp(56f), dp(56f)).apply {
                    if (isVerticalDock) topMargin = dp(12f) else marginStart = dp(12f)
                }
                dockCluster.addView(fab, fabLp)

                val clusterGravity = when (prefs.dockPosition) {
                    "top" -> Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    "left" -> Gravity.LEFT or Gravity.CENTER_VERTICAL
                    "right" -> Gravity.RIGHT or Gravity.CENTER_VERTICAL
                    else -> Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                }
                val clusterLp = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    clusterGravity
                ).apply {
                    when (prefs.dockPosition) {
                        "top" -> setMargins(dp(12f), dp(12f), dp(12f), 0)
                        "left" -> setMargins(dp(12f), dp(12f), 0, dp(12f))
                        "right" -> setMargins(0, dp(12f), dp(12f), dp(12f))
                        else -> setMargins(dp(12f), 0, dp(12f), dp(16f))
                    }
                }
                bodyFrame.addView(dockCluster, clusterLp)
            } else {
                val isCompact = prefs.dockShape == "compact"
                val dockLp = when (prefs.dockPosition) {
                    "top" -> FrameLayout.LayoutParams(
                        if (isCompact) ViewGroup.LayoutParams.WRAP_CONTENT else ViewGroup.LayoutParams.MATCH_PARENT,
                        dp(barThicknessDp),
                        Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    ).apply {
                        val side = dp(if (isCompact) 24f else 16f)
                        setMargins(side, dp(12f), side, 0)
                    }
                    "left" -> FrameLayout.LayoutParams(
                        dp(railWidthDp),
                        if (isCompact) ViewGroup.LayoutParams.WRAP_CONTENT else dp(320f),
                        Gravity.LEFT or Gravity.CENTER_VERTICAL
                    ).apply {
                        setMargins(dp(12f), dp(16f), 0, dp(16f))
                    }
                    "right" -> FrameLayout.LayoutParams(
                        dp(railWidthDp),
                        if (isCompact) ViewGroup.LayoutParams.WRAP_CONTENT else dp(320f),
                        Gravity.RIGHT or Gravity.CENTER_VERTICAL
                    ).apply {
                        setMargins(0, dp(16f), dp(12f), dp(16f))
                    }
                    else -> FrameLayout.LayoutParams(
                        if (isCompact) ViewGroup.LayoutParams.WRAP_CONTENT else ViewGroup.LayoutParams.MATCH_PARENT,
                        dp(barThicknessDp),
                        Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                    ).apply {
                        val side = dp(if (isCompact) 24f else 16f)
                        setMargins(side, 0, side, dp(16f))
                    }
                }
                bodyFrame.addView(bottomNavBar, dockLp)
            }
            rootLayout.addView(bodyFrame, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        }
    }

    private fun renderBottomNav() {
        val dp = { v: Float -> ThemeEngine.dp(this, v) }
        val dpF = { v: Float -> ThemeEngine.dpF(this, v) }
        val lang = prefs.lang
        bottomNavBar.removeAllViews()

        val isVerticalDock = prefs.dockPosition == "left" || prefs.dockPosition == "right"
        val isExpressive = prefs.dockStyle == "expressive"
        val isCompact = prefs.dockStyle != "classic" && prefs.dockShape == "compact"
        val isLiquid = prefs.dockStyle == "liquid"
        val showLabels = prefs.dockShowLabels

        val tabs = listOf(
            Triple("guide", "guide", "nav_guide"),
            Triple("record", "record", "nav_record"),
            Triple("library", "saved", "nav_saved"),
            Triple("settings", "settings", "nav_settings")
        )

        if (isExpressive) {
            // Material 3 Expressive Expanding Active Pill Toolbar
            for ((id, icon, key) in tabs) {
                val active = activeTab == id
                val pillBtn = LinearLayout(this).apply {
                    orientation = if (isVerticalDock) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER
                    isClickable = true
                    isFocusable = true
                    background = if (active) ThemeEngine.roundedBg(tc.primarySoft, dpF(99f)) else null
                    val hP = dp(if (active && !isVerticalDock) 14f else 12f)
                    val vP = dp(if (isVerticalDock) 10f else 0f)
                    setPadding(hP, vP, hP, vP)
                    setOnClickListener {
                        ThemeEngine.animateSpringPop(this)
                        switchTab(id)
                    }
                }
                val icoBox = FrameLayout(this).apply {
                    addView(ImageView(this@MainActivity).apply {
                        setImageDrawable(AppIcons.create(this@MainActivity, icon, if (active) tc.primaryOnSoft else tc.textMuted, 20f))
                    }, FrameLayout.LayoutParams(dp(20f), dp(20f), Gravity.CENTER))
                    if (id == "library") {
                        val badge = TextView(this@MainActivity).apply {
                            text = routes.size.toString()
                            setTextColor(tc.primaryFg); textSize = 9f; setTypeface(typeface, Typeface.BOLD)
                            ThemeEngine.applyTabularNums(this)
                            gravity = Gravity.CENTER
                            background = ThemeEngine.roundedBg(tc.primary, dpF(99f))
                            setPadding(dp(3.5f), 0, dp(3.5f), 0)
                            minWidth = dp(15f)
                        }
                        addView(badge, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(15f), Gravity.TOP or Gravity.END))
                    }
                }
                pillBtn.addView(icoBox, LinearLayout.LayoutParams(dp(28f), dp(28f)))
                if (active && showLabels && !isVerticalDock) {
                    pillBtn.addView(TextView(this).apply {
                        text = Strings.t(key, lang)
                        setTextColor(tc.primaryOnSoft)
                        textSize = 12f * tc.textScaleMul
                        setTypeface(typeface, Typeface.BOLD)
                        maxLines = 1; isSingleLine = true
                        setPadding(dp(6f), 0, 0, 0)
                    })
                }
                val lp = if (isVerticalDock) {
                    LinearLayout.LayoutParams(dp(48f), ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(2f); bottomMargin = dp(2f) }
                } else {
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48f)).apply { marginEnd = dp(2f) }
                }
                bottomNavBar.addView(pillBtn, lp)
                if (active) ThemeEngine.animateSpringPop(pillBtn)
            }
            return
        }

        val iconDp = when (prefs.dockSize) {
            "small" -> 18f
            "large" -> 24f
            else -> 20f
        }
        val pillW = when (prefs.dockSize) {
            "small" -> if (isVerticalDock) 40f else 48f
            "large" -> if (isVerticalDock) 52f else 62f
            else -> if (isVerticalDock) 46f else 54f
        }
        val pillH = when (prefs.dockSize) {
            "small" -> 26f
            "large" -> 36f
            else -> 30f
        }
        val labelSp = when (prefs.dockSize) {
            "small" -> 10.5f
            "large" -> 12.5f
            else -> 11.5f
        }

        for ((id, icon, key) in tabs) {
            val active = activeTab == id
            val btn = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                if (isCompact) {
                    val cp = dp(if (isVerticalDock) 6f else 10f)
                    setPadding(cp, dp(4f), cp, dp(4f))
                }
                setOnClickListener { switchTab(id) }
            }
            val pill = FrameLayout(this).apply {
                background = when {
                    !active -> null
                    isLiquid -> ThemeEngine.makeLiquidActivePillBg(this@MainActivity, tc, dpF(99f))
                    else -> ThemeEngine.roundedBg(tc.primarySoft, dpF(99f))
                }
            }
            pill.addView(ImageView(this).apply {
                setImageDrawable(AppIcons.create(this@MainActivity, icon, if (active) tc.primaryOnSoft else tc.textMuted, iconDp))
            }, FrameLayout.LayoutParams(dp(iconDp), dp(iconDp), Gravity.CENTER))

            if (id == "library") {
                val badge = TextView(this).apply {
                    text = routes.size.toString()
                    setTextColor(tc.primaryFg)
                    textSize = 9.5f
                    setTypeface(typeface, Typeface.BOLD)
                    ThemeEngine.applyTabularNums(this)
                    gravity = Gravity.CENTER
                    background = ThemeEngine.roundedBg(tc.primary, dpF(99f))
                    setPadding(dp(4f), 0, dp(4f), 0)
                    minWidth = dp(16f)
                }
                pill.addView(badge, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(16f), Gravity.TOP or Gravity.END).apply {
                    marginEnd = dp(3f)
                })
            }
            btn.addView(pill, LinearLayout.LayoutParams(dp(pillW), dp(pillH)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            })

            if (showLabels) {
                val titleTv = TextView(this).apply {
                    text = Strings.t(key, lang)
                    setTextColor(if (active) tc.text else tc.textMuted)
                    textSize = labelSp * tc.textScaleMul
                    setTypeface(typeface, Typeface.BOLD)
                    gravity = Gravity.CENTER
                    textAlignment = View.TEXT_ALIGNMENT_CENTER
                    maxLines = 1
                    isSingleLine = true
                    ellipsize = android.text.TextUtils.TruncateAt.END
                }
                btn.addView(titleTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                    topMargin = dp(2f)
                })
            }

            val itemLp = when {
                isCompact -> LinearLayout.LayoutParams(
                    if (isVerticalDock) LinearLayout.LayoutParams.MATCH_PARENT else LinearLayout.LayoutParams.WRAP_CONTENT,
                    if (isVerticalDock) LinearLayout.LayoutParams.WRAP_CONTENT else LinearLayout.LayoutParams.MATCH_PARENT
                ).apply {
                    if (isVerticalDock) { topMargin = dp(4f); bottomMargin = dp(4f) }
                }
                isVerticalDock -> LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
                else -> LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            }
            bottomNavBar.addView(btn, itemLp)
        }
    }

    private val tabScrollY = HashMap<String, Int>()

    private fun findScrollView(v: View?): ScrollView? {
        if (v == null) return null
        if (v is ScrollView) return v
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) {
                findScrollView(v.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    private fun saveCurrentTabScroll() {
        if (!::contentHost.isInitialized || contentHost.childCount == 0) return
        val sv = findScrollView(contentHost.getChildAt(0)) ?: return
        tabScrollY[activeTab] = sv.scrollY
    }

    private fun refreshThemeAndUi() {
        saveCurrentTabScroll()
        rebuildChrome()
        renderActiveTab(captureCurrentScroll = false)
    }

    private fun switchTab(tab: String) {
        if (tab != activeTab) saveCurrentTabScroll()
        activeTab = tab
        syncSensors()
        syncWakeLock()
        syncLiveNotification()
        renderActiveTab(captureCurrentScroll = false)
    }

    private fun renderActiveTab(captureCurrentScroll: Boolean = true) {
        if (captureCurrentScroll) saveCurrentTabScroll()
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

        val savedY = tabScrollY[activeTab] ?: 0
        if (savedY > 0) {
            findScrollView(view)?.let { sv ->
                val vto = sv.viewTreeObserver
                vto.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
                    override fun onPreDraw(): Boolean {
                        if (sv.viewTreeObserver.isAlive) sv.viewTreeObserver.removeOnPreDrawListener(this)
                        sv.scrollTo(0, savedY)
                        return true
                    }
                })
                sv.post { sv.scrollTo(0, savedY) }
            }
        }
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
        quickHoldBtn = null
        quickHoldTv = null
        quickHoldIv = null
        guideBaroBanner = null
        activeMapView = null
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

    private fun announceGuideStep(step: GuidedStep) {
        if (prefs.voiceEnabled) {
            media.speak("${step.title}. ${step.detail}")
        }
        if (prefs.autoPlayVoiceNotes && !step.audioPath.isNullOrEmpty()) {
            val delay = if (prefs.voiceEnabled) 1200L else 120L
            rootLayout.postDelayed({
                if (activeTab == "guide") media.playAudio(step.audioPath)
            }, delay)
        }
    }

    private fun advanceGuideStep(delta: Int) {
        val route = getSelectedRoute() ?: return
        val guided = RouteEngine.buildGuidedSteps(route, guideMode, prefs.lang)
        val target = guideStepIdx + delta
        if (target in guided.indices) {
            guideStepIdx = target
            selectedMapFloor = null
            pedGuideStepStart = pedGuideSteps
            alertedForStepIdx = -1
            autoAdvancedForStepIdx = -1
            guideBaroConfirmed = false
            media.vibrate("tick")
            renderActiveTab()
            announceGuideStep(guided[guideStepIdx])
        } else if (delta > 0) {
            media.vibrate("turn")
            val finishedMode = guideMode
            Dialogs.showTourCompleted(
                ctx = this,
                tc = tc,
                lang = prefs.lang,
                route = route,
                mode = finishedMode,
                stepsWalked = pedGuideSteps,
                onAddNote = { openRouteNoteEditor(route) },
                onSwitchToExit = {
                    guideMode = "exit"; guideStepIdx = 0; selectedMapFloor = null
                    pedGuideSteps = 0; pedGuideStepStart = 0; alertedForStepIdx = -1; autoAdvancedForStepIdx = -1
                    guideBaroConfirmed = false
                    toast(if (prefs.lang == "ar") "طريق الخروج جاهز" else "Exit path is ready")
                    renderActiveTab()
                },
                onOpenSaved = { switchTab("saved") },
                onRestart = {
                    guideStepIdx = 0; selectedMapFloor = null
                    pedGuideSteps = 0; pedGuideStepStart = 0; alertedForStepIdx = -1; autoAdvancedForStepIdx = -1
                    guideBaroConfirmed = false
                    renderActiveTab()
                }
            )
        }
    }

    private fun buildGuideView(): View {
        val lang = prefs.lang
        val ar = lang == "ar"
        val dp = { v: Float -> ThemeEngine.dp(this, v) }
        val dpF = { v: Float -> ThemeEngine.dpF(this, v) }

        val scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            applyDockContentPadding(this)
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

        // 1. Route Header Card + ETA + Parking Timer + Exit/Go Switcher
        val headerCard = ThemeEngine.makeCard(this, tc, 14f)
        val headerTop = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        if (!route.buildingPhotoPath.isNullOrEmpty()) {
            media.loadBitmap(route.buildingPhotoPath, 200)?.let { bmp ->
                headerTop.addView(ThemeEngine.makeRoundedPhotoView(this, bmp, 12f).apply {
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
                    pedGuideSteps = 0; pedGuideStepStart = 0; alertedForStepIdx = -1; autoAdvancedForStepIdx = -1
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
        titleBtn.addView(TextView(this).apply {
            text = "${route.building} · $span · ${Strings.formatEta(route, lang)}"
            setTextColor(tc.textMuted); textSize = 12f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
            ThemeEngine.applyTabularNums(this)
            maxLines = 1
        })
        titleBtn.addView(TextView(this).apply {
            text = "${route.destination} ▾"
            setTextColor(tc.text); textSize = 16.5f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
        })
        headerTop.addView(titleBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        // 1-Tap Glanceable Walk Mode toggle
        headerTop.addView(FrameLayout(this).apply {
            isClickable = true
            background = ThemeEngine.rippleBg(
                if (prefs.glanceableWalkMode) tc.primarySoft else tc.surfaceTonal,
                dpF(99f),
                if (tc.isDark) 0x22FFFFFF else 0x18000000
            )
            addView(ImageView(this@MainActivity).apply {
                setImageDrawable(AppIcons.create(this@MainActivity, "eye", if (prefs.glanceableWalkMode) tc.primaryOnSoft else tc.textMuted, 19f))
            }, FrameLayout.LayoutParams(dp(19f), dp(19f), Gravity.CENTER))
            setOnClickListener {
                ThemeEngine.animateSpringPop(this)
                prefs.glanceableWalkMode = !prefs.glanceableWalkMode
                db.savePrefs(prefs)
                renderActiveTab()
            }
        }, LinearLayout.LayoutParams(dp(40f), dp(40f)).apply { marginEnd = dp(4f) })
        headerTop.addView(FrameLayout(this).apply {
            isClickable = true
            background = ThemeEngine.rippleBg(Color.TRANSPARENT, dpF(99f), if (tc.isDark) 0x22FFFFFF else 0x18000000)
            addView(ImageView(this@MainActivity).apply {
                setImageDrawable(AppIcons.create(this@MainActivity, "menu", tc.textMuted, 20f))
            }, FrameLayout.LayoutParams(dp(20f), dp(20f), Gravity.CENTER))
            setOnClickListener { openGuideRouteMenu(route) }
        }, LinearLayout.LayoutParams(dp(40f), dp(40f)))
        headerCard.addView(headerTop)

        // Optional Parking Timer, Category & Step-Free Accessibility chip bar
        val parkTimerText = Strings.formatElapsedParking(route.parkedAtMs, lang)
        val stepFree = route.isStepFree()
        if (parkTimerText != null || route.category != "general" || stepFree) {
            val metaRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(8f), 0, 0)
            }
            if (route.category != "general") {
                metaRow.addView(ThemeEngine.makeChip(this, Strings.categoryLabel(route.category, lang), tc.surfaceTonal, tc.textMuted, tc),
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6f) })
            }
            if (stepFree) {
                metaRow.addView(ThemeEngine.makeChip(this, Strings.t("step_free_badge", lang), tc.goSoft, tc.goOnSoft, tc),
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6f) })
            }
            if (parkTimerText != null) {
                metaRow.addView(ThemeEngine.makeChip(this, parkTimerText, tc.okSoft, tc.okOnSoft, tc))
            }
            headerCard.addView(metaRow)
        }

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
                pedGuideSteps = 0; pedGuideStepStart = 0; alertedForStepIdx = -1; autoAdvancedForStepIdx = -1; guideBaroConfirmed = false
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
                pedGuideSteps = 0; pedGuideStepStart = 0; alertedForStepIdx = -1; autoAdvancedForStepIdx = -1; guideBaroConfirmed = false
                renderActiveTab()
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        headerCard.addView(modeBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10f) })
        root.addView(headerCard)

        // 2. Hero Turn-by-Turn Card (with Swipe ← / → Gesture Support!)
        val guided = RouteEngine.buildGuidedSteps(route, guideMode, lang)
        guideStepIdx = guideStepIdx.coerceIn(0, guided.lastIndex)
        val cur = guided[guideStepIdx]
        val accent = if (guideMode == "go") tc.go else tc.primary
        val accentFg = if (guideMode == "go") tc.goFg else tc.primaryFg
        val accentSoft = if (guideMode == "go") tc.goSoft else tc.primarySoft
        val accentOnSoft = if (guideMode == "go") tc.goOnSoft else tc.primaryOnSoft

        // Layout-specific Guide enhancements (Figma Templates)
        if (tc.layout == "map_first") {
            val cockpitCard = ThemeEngine.makeCard(this, tc, 12f)
            val cTop = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 0, 0, dp(8f))
            }
            cTop.addView(TextView(this).apply {
                text = Strings.t("cockpit_live_map", lang)
                setTextColor(tc.text); textSize = 13f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val cockpitMap = FloorMapView(this)
            activeMapView = cockpitMap
            cTop.addView(ThemeEngine.makeIconChip(
                this,
                "compass",
                Strings.t(if (mapHeadingUp) "map_heading_up" else "map_north_up", lang),
                if (mapHeadingUp) tc.primarySoft else tc.surfaceTonal,
                if (mapHeadingUp) tc.primaryOnSoft else tc.text,
                tc,
                14f,
                tc.text
            ).apply {
                setOnClickListener {
                    mapHeadingUp = !mapHeadingUp
                    cockpitMap.headingUp = mapHeadingUp
                    cockpitMap.updateLiveHeading(currentHeading)
                    renderActiveTab()
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(5f) })
            cTop.addView(ThemeEngine.makeChip(this, "−", tc.surfaceTonal, tc.text, tc).apply {
                setOnClickListener { cockpitMap.zoomBy(0.78f) }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(4f) })
            cTop.addView(ThemeEngine.makeChip(this, "+", tc.surfaceTonal, tc.text, tc).apply {
                setOnClickListener { cockpitMap.zoomBy(1.28f) }
            })
            cockpitCard.addView(cTop)

            val doneIndices = (0 until guideStepIdx).map { guided[it].sourceStepIndex }.toSet()
            cockpitMap.background = ThemeEngine.roundedBg(tc.bg, dpF(14f), tc.outline, dp(1f))
            cockpitMap.headingUp = mapHeadingUp
            cockpitMap.updateLiveHeading(currentHeading)
            cockpitMap.setMapData(route, cur.floor, cur.sourceStepIndex, guideMode, doneIndices, lang, tc)
            cockpitCard.addView(cockpitMap, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(200f)))
            root.addView(cockpitCard, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10f) })
        } else if (tc.layout == "bento") {
            val bentoRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val progPct = if (guided.size > 1) ((guideStepIdx * 100) / (guided.size - 1)) else 100
            val tiles = listOf(
                Triple(Strings.formatFloorShort(cur.floor, lang), Strings.t("bento_floor", lang), accentSoft to accentOnSoft),
                Triple("$progPct%", Strings.t("bento_progress", lang), tc.surfaceTonal to tc.text),
                Triple("~${route.estimateWalkMinutes()}m", Strings.t("bento_eta", lang), tc.goSoft to tc.goOnSoft),
                Triple("${route.totalStepsCount()}", Strings.t("bento_steps", lang), tc.warnSoft to tc.warnOnSoft)
            )
            tiles.forEachIndexed { idx, (v, l, cols) ->
                val box = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                    background = ThemeEngine.roundedBg(cols.first, dpF(16f), tc.outlineStrong, dp(1f))
                    setPadding(dp(6f), dp(9f), dp(6f), dp(9f))
                    addView(TextView(this@MainActivity).apply {
                        text = v; setTextColor(cols.second); textSize = 15f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD); maxLines = 1
                    })
                    addView(TextView(this@MainActivity).apply {
                        text = l; setTextColor(tc.textMuted); textSize = 10.5f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD); maxLines = 1
                    })
                }
                bentoRow.addView(box, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) marginStart = dp(6f)
                })
            }
            root.addView(bentoRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10f) })
        }

        val swipeDetector = android.view.GestureDetector(this, object : android.view.GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
                if (e1 == null) return false
                val dx = e2.x - e1.x
                val dy = e2.y - e1.y
                if (abs(dx) > dp(46f) && abs(dx) > abs(dy) * 1.25f) {
                    val forward = if (Strings.isRtl(lang)) dx > 0 else dx < 0
                    advanceGuideStep(if (forward) 1 else -1)
                    return true
                }
                return false
            }
        })
        val glance = prefs.glanceableWalkMode
        val heroCardPad = when {
            glance -> 24f
            tc.layout == "map_first" -> 16f
            tc.layout == "compact" -> 16f
            else -> 24f // 3×8pt generous negative space
        }
        val heroCardRadius = if (tc.layout == "brutalist" || tc.layout == "compact") ThemeEngine.cardRadiusDp(tc) else 28f
        val heroCard = ThemeEngine.makeCard(this, tc, heroCardPad, radiusOverrideDp = heroCardRadius).apply {
            if (tc.layout == "brutalist") {
                background = ThemeEngine.makeCardBg(this@MainActivity, tc, accent, radiusOverrideDp = heroCardRadius)
            }
            setOnTouchListener { _, ev -> swipeDetector.onTouchEvent(ev) }
        }
        if (tc.layout == "brutalist") {
            heroCard.addView(View(this).apply {
                background = ThemeEngine.roundedBg(accent, dpF(3f))
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(5f)).apply { bottomMargin = dp(12f) })
        }
        val topRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        topRow.addView(TextView(this).apply {
            text = Strings.tf("step_of", lang, guideStepIdx + 1, guided.size)
            setTextColor(tc.textMuted); textSize = 12f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
            ThemeEngine.applyTabularNums(this)
            maxLines = 1
        })
        topRow.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))

        // Compass Chip (Tabular Numerals)
        val compTv = ThemeEngine.makeChip(
            this,
            currentHeading?.let { "$it° ${Strings.headingCardinal(it, lang)}" } ?: "",
            tc.surfaceTonal, tc.text, tc
        ).apply {
            ThemeEngine.applyTabularNums(this)
            visibility = if (prefs.compassEnabled && currentHeading != null) View.VISIBLE else View.GONE
        }
        guideCompassChipTv = compTv
        topRow.addView(compTv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6f) })

        // Live Steps Chip (Tabular Numerals, clickable toggle)
        val stepWalked = maxOf(0, pedGuideSteps - pedGuideStepStart)
        val liveStepsText = if (cur.stepsCount > 0) "$stepWalked/${cur.stepsCount} ${Strings.t("steps_word", lang)}" else "$pedGuideSteps ${Strings.t("steps_word", lang)}"
        val stChip = ThemeEngine.makeChip(
            this, liveStepsText,
            if (pedGuideRunning) tc.okSoft else tc.surfaceTonal,
            if (pedGuideRunning) tc.okOnSoft else tc.textMuted,
            tc
        ).apply {
            ThemeEngine.applyTabularNums(this)
            setOnClickListener {
                pedGuideRunning = !pedGuideRunning
                syncSensors()
                renderActiveTab()
                toast(if (pedGuideRunning) (if (ar) "عداد الخطوات يعمل" else "Steps counter active") else (if (ar) "تم إيقاف العداد" else "Steps counter paused"))
            }
        }
        guideStepsChipTv = stChip
        topRow.addView(stChip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6f) })

        topRow.addView(ThemeEngine.makeChip(this, Strings.formatFloorShort(cur.floor, lang), tc.surfaceTonal, tc.text, tc).apply {
            ThemeEngine.applyTabularNums(this)
        })
        heroCard.addView(topRow)

        // Material 3 Expressive Segmented Progress Track (6dp rounded segments)
        if (guided.size in 2..16) {
            val segRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (i in guided.indices) {
                val seg = View(this).apply {
                    background = ThemeEngine.roundedBg(if (i <= guideStepIdx) accent else tc.surfaceHigh, dpF(99f))
                }
                segRow.addView(seg, LinearLayout.LayoutParams(0, dp(6f), 1f).apply {
                    if (i > 0) marginStart = dp(4f)
                })
            }
            heroCard.addView(segRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(6f)).apply {
                topMargin = dp(12f); bottomMargin = dp(16f)
            })
        } else {
            val progTrack = FrameLayout(this).apply { background = ThemeEngine.roundedBg(tc.surfaceHigh, dpF(99f)) }
            val pct = if (guided.size > 1) guideStepIdx.toFloat() / (guided.size - 1) else 1f
            val progFill = View(this).apply { background = ThemeEngine.roundedBg(accent, dpF(99f)) }
            progTrack.addView(progFill, FrameLayout.LayoutParams(0, dp(6f)))
            progTrack.post {
                val w = (progTrack.width * pct).toInt().coerceAtLeast(dp(16f))
                progFill.layoutParams = FrameLayout.LayoutParams(w, dp(6f))
            }
            heroCard.addView(progTrack, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(6f)).apply {
                topMargin = dp(12f); bottomMargin = dp(16f)
            })
        }

        // Approaching Turn Alert Banner
        val turnThreshold = if (cur.stepsCount >= 4) maxOf(3, (cur.stepsCount * (prefs.turnAlertPct / 100f)).toInt()) else Int.MAX_VALUE
        val alertBanner = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = ThemeEngine.roundedBg(tc.warnSoft, dpF(16f))
            setPadding(dp(12f), dp(8f), dp(12f), dp(8f))
            visibility = if (stepWalked >= turnThreshold) View.VISIBLE else View.GONE
            addView(ImageView(this@MainActivity).apply {
                setImageDrawable(AppIcons.create(this@MainActivity, "warning", tc.warnOnSoft, 16f))
            }, LinearLayout.LayoutParams(dp(16f), dp(16f)).apply { marginEnd = dp(8f) })
            addView(TextView(this@MainActivity).apply {
                text = Strings.t("approaching_turn", lang)
                setTextColor(tc.warnOnSoft); textSize = 13f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
            })
        }
        guideTurnAlertBox = alertBanner
        heroCard.addView(alertBanner, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(12f)
        })

        // Barometer Auto-Floor Confirmation Banner (for Elevator / Stairs / Escalator / Ramp steps)
        val gBaroBanner = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = ThemeEngine.roundedBg(tc.okSoft, dpF(16f))
            setPadding(dp(12f), dp(8f), dp(10f), dp(8f))
            visibility = if (guideBaroConfirmed) View.VISIBLE else View.GONE
            addView(TextView(this@MainActivity).apply {
                text = "✓  ${Strings.t("baro_guide_detected", lang)}"
                setTextColor(tc.okOnSoft); textSize = 12.5f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8f) })
            addView(ThemeEngine.makePillButton(this@MainActivity, Strings.t("baro_guide_advance", lang), tc.ok, Color.WHITE, tc, 32f) {
                advanceGuideStep(1)
            })
        }
        guideBaroBanner = gBaroBanner
        heroCard.addView(gBaroBanner, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(12f)
        })

        // Hero Body (M3 Expressive Shape-Morphing Emblem + Display Typography + Voice Audio + Photo)
        val isRtl = Strings.isRtl(lang)
        val (tileBg, tileFg) = toneColors(cur.tone)
        val morphShape = ThemeEngine.shapeForStep(cur.type)
        val emblemSize = if (glance) 80f else 64f
        val emblemIconSize = if (glance) 38f else 30f
        val iconTile = FrameLayout(this).apply {
            background = ThemeEngine.makeExpressiveShapeBg(this@MainActivity, morphShape, tileBg)
            addView(ImageView(this@MainActivity).apply {
                setImageDrawable(AppIcons.create(this@MainActivity, cur.type, tileFg, emblemIconSize))
            }, FrameLayout.LayoutParams(dp(emblemIconSize), dp(emblemIconSize), Gravity.CENTER))
            ThemeEngine.animateSpringPop(this)
        }

        val badgesRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = if (glance) Gravity.CENTER_HORIZONTAL else Gravity.START
        }
        badgesRow.addView(ThemeEngine.makeChip(this, cur.badge, tileBg, tileFg, tc))
        if (!cur.mirrorChip.isNullOrEmpty()) {
            badgesRow.addView(ThemeEngine.makeChip(this, cur.mirrorChip, tc.surfaceTonal, tc.textMuted, tc), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(6f) })
        }
        if (cur.stepsCount > 0) {
            badgesRow.addView(ThemeEngine.makeChip(this, "~${cur.stepsCount} ${Strings.t("steps_word", lang)}", tc.surfaceTonal, tc.text, tc).apply {
                ThemeEngine.applyTabularNums(this)
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(6f) })
        }

        val heroTitleTv = TextView(this).apply {
            text = cur.title
            setTextColor(tc.text)
            textSize = (if (glance) 30f else 24f) * tc.textScaleMul
            setTypeface(typeface, Typeface.BOLD)
            gravity = if (glance) Gravity.CENTER_HORIZONTAL else Gravity.START
            setPadding(0, dp(8f), 0, dp(4f))
        }
        val heroDetailTv = if (cur.detail.isNotEmpty()) TextView(this).apply {
            text = cur.detail
            setTextColor(tc.textMuted)
            textSize = (if (glance) 15f else 14f) * tc.textScaleMul
            gravity = if (glance) Gravity.CENTER_HORIZONTAL else Gravity.START
        } else null

        if (glance) {
            val glanceCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(0, dp(8f), 0, dp(8f))
            }
            glanceCol.addView(iconTile, LinearLayout.LayoutParams(dp(emblemSize), dp(emblemSize)).apply { bottomMargin = dp(16f) })
            glanceCol.addView(badgesRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            glanceCol.addView(heroTitleTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            heroDetailTv?.let { glanceCol.addView(it, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4f) }) }
            if (!cur.audioPath.isNullOrEmpty()) {
                glanceCol.addView(
                    ThemeEngine.makePillButton(this, Strings.t("play_voice_note", lang), tc.goSoft, tc.goOnSoft, tc, 40f, iconName = "play") {
                        if (!media.playAudio(cur.audioPath)) toast(if (ar) "تعذر تشغيل الصوت" else "Could not play audio")
                    },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12f) }
                )
            }
            if (!cur.photoPath.isNullOrEmpty()) {
                media.loadBitmap(cur.photoPath, 420)?.let { bmp ->
                    glanceCol.addView(ThemeEngine.makeRoundedPhotoView(this, bmp, 14f).apply {
                        setOnClickListener { Dialogs.showPhotoLightbox(this@MainActivity, tc, lang, cur.photoPath, cur.title, media) }
                    }, LinearLayout.LayoutParams(dp(120f), dp(84f)).apply { topMargin = dp(12f) })
                }
            }
            heroCard.addView(glanceCol)
        } else {
            val heroBody = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.TOP }
            heroBody.addView(iconTile, LinearLayout.LayoutParams(dp(emblemSize), dp(emblemSize)).apply { marginEnd = dp(16f) })

            val heroTextCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            heroTextCol.addView(badgesRow)
            heroTextCol.addView(heroTitleTv)
            heroDetailTv?.let { heroTextCol.addView(it) }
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
                    heroBody.addView(ThemeEngine.makeRoundedPhotoView(this, bmp, 14f).apply {
                        setOnClickListener { Dialogs.showPhotoLightbox(this@MainActivity, tc, lang, cur.photoPath, cur.title, media) }
                    }, LinearLayout.LayoutParams(dp(64f), dp(64f)).apply { marginStart = dp(12f) })
                }
            }
            heroCard.addView(heroBody)
        }

        // One-Handed Thumb-Zone Controls (56dp Squircle Prev + 56dp M3E Split Button: Next Step | Speak)
        val ctrlRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val prevBtn = FrameLayout(this).apply {
            background = ThemeEngine.makeExpressiveShapeBg(this@MainActivity, "squircle", tc.surfaceTonal)
            alpha = if (guideStepIdx == 0) 0.38f else 1f
            isEnabled = guideStepIdx > 0
            addView(ImageView(this@MainActivity).apply {
                setImageDrawable(AppIcons.create(this@MainActivity, if (isRtl) "next" else "prev", tc.text, 22f))
            }, FrameLayout.LayoutParams(dp(22f), dp(22f), Gravity.CENTER))
            setOnClickListener {
                ThemeEngine.animateSpringPop(this)
                advanceGuideStep(-1)
            }
        }
        ctrlRow.addView(prevBtn, LinearLayout.LayoutParams(dp(56f), dp(56f)).apply { marginEnd = dp(8f) })

        val isLast = guideStepIdx == guided.lastIndex
        val nextLbl = if (isLast) (if (guideMode == "go") Strings.t("arrived_exit", lang) else Strings.t("done", lang)) else Strings.t("next_step", lang)
        val splitCta = ThemeEngine.makeSplitButton(
            ctx = this,
            label = nextLbl,
            primaryIcon = if (isLast) "check" else (if (isRtl) "prev" else "next"),
            secondaryIcon = "speaker",
            bg = accent,
            fg = accentFg,
            tc = tc,
            isRtl = isRtl,
            heightDp = ThemeEngine.H_CTA,
            onPrimaryClick = { advanceGuideStep(1) },
            onSecondaryClick = {
                prefs.voiceEnabled = !prefs.voiceEnabled
                db.savePrefs(prefs)
                if (prefs.voiceEnabled) media.speak("${cur.title}. ${cur.detail}") else media.stopSpeaking()
                toast(if (prefs.voiceEnabled) Strings.t("set_voice", lang) + " ✓" else Strings.t("set_voice", lang) + " ✕")
                renderActiveTab()
            }
        )
        ctrlRow.addView(splitCta, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        heroCard.addView(ctrlRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(20f) })

        if (glance) {
            root.addView(heroCard, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(16f) })
            root.addView(
                ThemeEngine.makePillButton(this, Strings.t("glanceable_short", lang) + " · " + Strings.t("where_am_i", lang), tc.surfaceTonal, tc.textMuted, tc, 40f, iconName = "eye") {
                    prefs.glanceableWalkMode = false
                    db.savePrefs(prefs)
                    renderActiveTab()
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                    topMargin = dp(16f)
                }
            )
            return scroll
        }

        // Quick Guide Tools Row: "Where Am I?" + "+ Quick Note" (40dp concentric pills)
        val utilRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        utilRow.addView(
            ThemeEngine.makePillButton(this, Strings.t("where_am_i", lang), tc.surfaceTonal, tc.text, tc, 40f, iconName = "target") {
                Dialogs.showWhereAmI(this, tc, lang, guided, guideStepIdx) { jumpedIdx ->
                    guideStepIdx = jumpedIdx
                    selectedMapFloor = null
                    pedGuideStepStart = pedGuideSteps
                    alertedForStepIdx = -1
                    autoAdvancedForStepIdx = -1
                    renderActiveTab()
                    toast(if (ar) "تمت المعايرة عند الخطوة ${jumpedIdx + 1}" else "Recalibrated to Step ${jumpedIdx + 1}")
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        if (cur.sourceStepIndex in route.steps.indices) {
            utilRow.addView(
                ThemeEngine.makePillButton(this, Strings.t("quick_note_now", lang), tc.primarySoft, tc.primaryOnSoft, tc, 40f) {
                    openQuickMidWalkNote(route, cur.sourceStepIndex)
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(8f) }
            )
        }
        heroCard.addView(utilRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12f) })
        root.addView(heroCard, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(16f) })

        // Saved Route Note Banner OR End-of-Tour Add Note Prompt (M3 Outlined note icon)
        if (route.routeNote.isNotBlank() || isLast) {
            val noteCard = ThemeEngine.makeCard(this, tc, 14f).apply {
                isClickable = true
                setOnClickListener { openRouteNoteEditor(route) }
            }
            val nRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            nRow.addView(FrameLayout(this).apply {
                background = ThemeEngine.roundedBg(tc.surfaceTonal, dpF(12f))
                addView(ImageView(this@MainActivity).apply {
                    setImageDrawable(AppIcons.create(this@MainActivity, "note", tc.text, 18f))
                }, FrameLayout.LayoutParams(dp(18f), dp(18f), Gravity.CENTER))
            }, LinearLayout.LayoutParams(dp(36f), dp(36f)).apply { marginEnd = dp(10f) })
            val nCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            nCol.addView(TextView(this).apply {
                text = if (route.routeNote.isNotBlank()) Strings.t("edit_route_note", lang) else Strings.t("add_note", lang)
                setTextColor(tc.text); textSize = 13.5f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
            })
            nCol.addView(TextView(this).apply {
                text = if (route.routeNote.isNotBlank()) route.routeNote else Strings.t("tour_done_sub", lang)
                setTextColor(tc.textMuted); textSize = 12.5f * tc.textScaleMul
                setPadding(0, dp(2f), 0, 0)
            })
            nRow.addView(nCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8f) })
            nRow.addView(ThemeEngine.makeChip(
                this,
                if (route.routeNote.isNotBlank()) (if (ar) "تعديل" else "Edit") else Strings.t("add_note", lang),
                tc.primarySoft, tc.primaryOnSoft, tc
            ))
            noteCard.addView(nRow)
            root.addView(noteCard, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12f) })
        }

        // 2.5 Visual Photo Breadcrumb Strip (all photos along this route in Exit/Go order!)
        val photoItems = guided.mapIndexedNotNull { idx, st ->
            val p = st.photoPath
            if (!p.isNullOrEmpty()) idx to st else null
        }
        if (photoItems.isNotEmpty()) {
            val trailCard = ThemeEngine.makeCard(this, tc, 12f)
            trailCard.addView(TextView(this).apply {
                text = "${Strings.t("photo_trail", lang)} (${photoItems.size})"
                setTextColor(tc.textMuted); textSize = 12f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
                setPadding(dp(2f), 0, dp(2f), dp(8f))
            })
            val stripRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            photoItems.forEach { (idx, st) ->
                val bmp = media.loadBitmap(st.photoPath, 200) ?: return@forEach
                val activeThumb = idx == guideStepIdx
                val cell = FrameLayout(this).apply {
                    background = ThemeEngine.roundedBg(
                        if (activeThumb) accent else tc.surfaceTonal,
                        dpF(12f),
                        if (activeThumb) accent else tc.outline,
                        if (activeThumb) dp(2f) else dp(1f)
                    )
                    val pad = dp(2f); setPadding(pad, pad, pad, pad)
                    isClickable = true; isLongClickable = true
                    setOnClickListener {
                        guideStepIdx = idx; selectedMapFloor = null
                        pedGuideStepStart = pedGuideSteps; alertedForStepIdx = -1; autoAdvancedForStepIdx = -1
                        renderActiveTab()
                    }
                    setOnLongClickListener {
                        Dialogs.showPhotoLightbox(this@MainActivity, tc, lang, st.photoPath!!, st.title, media)
                        true
                    }
                }
                cell.addView(ThemeEngine.makeRoundedPhotoView(this, bmp, 10f), FrameLayout.LayoutParams(dp(64f), dp(64f)))
                cell.addView(TextView(this).apply {
                    text = "${idx + 1}"
                    setTextColor(Color.WHITE); textSize = 10f; setTypeface(typeface, Typeface.BOLD)
                    gravity = Gravity.CENTER
                    background = ThemeEngine.roundedBg(if (activeThumb) accent else 0xAA000000.toInt(), dpF(99f))
                    setPadding(dp(5f), dp(1f), dp(5f), dp(1f))
                }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START).apply {
                    setMargins(dp(4f), dp(4f), 0, 0)
                })
                stripRow.addView(cell, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8f) })
            }
            trailCard.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(stripRow) })
            root.addView(trailCard, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10f) })
        }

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
                        text = st.title
                        setTextColor(if (isDone) tc.textMuted else tc.text)
                        textSize = 13.5f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
                        maxLines = 1
                    })
                    col.addView(TextView(this).apply {
                        text = st.detail + (if (st.stepsCount > 0) " · ~${st.stepsCount} ${Strings.t("steps_word", lang)}" else "")
                        setTextColor(tc.textMuted); textSize = 12f * tc.textScaleMul; maxLines = 1
                    })
                    row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    if (!st.audioPath.isNullOrEmpty()) {
                        row.addView(ImageView(this).apply {
                            setImageDrawable(AppIcons.create(this@MainActivity, "mic", tc.textMuted, 14f))
                        }, LinearLayout.LayoutParams(dp(14f), dp(14f)).apply { marginStart = dp(6f) })
                    }
                    if (!st.photoPath.isNullOrEmpty()) {
                        row.addView(ImageView(this).apply {
                            setImageDrawable(AppIcons.create(this@MainActivity, "camera", tc.textMuted, 14f))
                        }, LinearLayout.LayoutParams(dp(14f), dp(14f)).apply { marginStart = dp(6f) })
                    }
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
                activeMapView = mapView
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

                // Interactive Map Controls Bar (Heading-Up Compass Rotation + Zoom + / - / Reset)
                val mapCtrl = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(8f), 0, 0)
                }
                mapCtrl.addView(ThemeEngine.makeIconChip(
                    this,
                    "compass",
                    Strings.t(if (mapHeadingUp) "map_heading_up" else "map_north_up", lang),
                    if (mapHeadingUp) tc.primarySoft else tc.surfaceTonal,
                    if (mapHeadingUp) tc.primaryOnSoft else tc.text,
                    tc,
                    14f,
                    tc.text
                ).apply {
                    setOnClickListener {
                        mapHeadingUp = !mapHeadingUp
                        mapView.headingUp = mapHeadingUp
                        mapView.updateLiveHeading(currentHeading)
                        renderActiveTab()
                    }
                })
                mapCtrl.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
                mapCtrl.addView(ThemeEngine.makeChip(this, "−", tc.surfaceTonal, tc.text, tc).apply {
                    setOnClickListener { mapView.zoomBy(0.78f) }
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(5f) })
                mapCtrl.addView(ThemeEngine.makeChip(this, "+", tc.surfaceTonal, tc.text, tc).apply {
                    setOnClickListener { mapView.zoomBy(1.28f) }
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(5f) })
                mapCtrl.addView(ThemeEngine.makeChip(this, Strings.t("map_reset", lang), tc.surfaceTonal, tc.textMuted, tc).apply {
                    setOnClickListener { mapView.resetTransform() }
                })
                subCard.addView(mapCtrl)

                val doneSet = (0 until guideStepIdx).map { guided[it].sourceStepIndex }.toSet()
                mapView.background = ThemeEngine.roundedBg(tc.bg, dpF(16f), tc.outline, dp(1f))
                mapView.headingUp = mapHeadingUp
                mapView.updateLiveHeading(currentHeading)
                mapView.setMapData(route, dispF, cur.sourceStepIndex, guideMode, doneSet, lang, tc)
                subCard.addView(mapView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(290f)).apply { topMargin = dp(8f) })
                subCard.addView(TextView(this).apply {
                    text = Strings.t("map_zoom_hint", lang)
                    setTextColor(tc.textMuted); textSize = 11f * tc.textScaleMul; gravity = Gravity.CENTER
                    setPadding(0, dp(6f), 0, 0)
                })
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
                    guideStepIdx = 0; selectedMapFloor = null; pedGuideSteps = 0; pedGuideStepStart = 0; alertedForStepIdx = -1; autoAdvancedForStepIdx = -1; guideBaroConfirmed = false
                    renderActiveTab()
                },
                Dialogs.ActionItem(Strings.t(if (route.routeNote.isBlank()) "add_note" else "edit_route_note", lang)) { openRouteNoteEditor(route) },
                Dialogs.ActionItem(Strings.t(if (route.isArchived) "unarchive_route" else "archive_route", lang)) { toggleArchiveRoute(route) },
                Dialogs.ActionItem(Strings.t("export_pdf", lang)) { shareRouteAsPdf(route, guideMode) },
                Dialogs.ActionItem(Strings.t("share_qr", lang)) {
                    Dialogs.showQrShare(this, tc, lang, route) { code -> sharePlainText("Way In Out Route Code", code) }
                },
                Dialogs.ActionItem(if (ar) "مشاركة التعليمات كنص" else "Share Directions as Text") {
                    sharePlainText(route.destination, RouteEngine.buildDirectionsText(route, guideMode, lang))
                },
                Dialogs.ActionItem(Strings.t("duplicate_branch", lang)) { duplicateAndBranchRoute(route) },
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
            applyDockContentPadding(this)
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
                    card.addView(ThemeEngine.makeRoundedPhotoView(this, bmp, 14f), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(130f)).apply { bottomMargin = dp(8f) })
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
            ThemeEngine.applyTabularNums(this)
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
            ThemeEngine.applyTabularNums(this)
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

        // Fast Capture Bar (v3.6.0 M3E): 48dp height (6×8pt) + Concentric Radii (R_in = R_out - 8dp)
        val fastCard = ThemeEngine.makeCard(this, tc, 8f)
        val fastInnerR = dpF(ThemeEngine.concentricRadiusDp(ThemeEngine.cardRadiusDp(tc), 8f))
        val fastRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val barBtnH = dp(ThemeEngine.H_BTN)
        val fastRipple = if (tc.isDark) 0x33FFFFFF else 0x22000000

        fun makeFastPill(
            bg: Int,
            fg: Int,
            label: String,
            iconName: String? = null
        ): Triple<LinearLayout, TextView, ImageView?> {
            var iconView: ImageView? = null
            val tv = TextView(this).apply {
                text = label
                setTextColor(fg)
                textSize = 12f * tc.textScaleMul
                setTypeface(typeface, Typeface.BOLD)
                gravity = Gravity.CENTER
                maxLines = 1
                isSingleLine = true
                ellipsize = android.text.TextUtils.TruncateAt.END
            }
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                background = ThemeEngine.rippleBg(bg, fastInnerR, fastRipple)
                setPadding(dp(10f), 0, dp(10f), 0)
                if (iconName != null) {
                    val iv = ImageView(this@MainActivity).apply {
                        setImageDrawable(AppIcons.create(this@MainActivity, iconName, fg, 15f))
                    }
                    iconView = iv
                    addView(iv, LinearLayout.LayoutParams(dp(16f), dp(16f)).apply { marginEnd = dp(5f) })
                }
                addView(tv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }
            return Triple(box, tv, iconView)
        }

        val (snapBtn, _, _) = makeFastPill(tc.primarySoft, tc.primaryOnSoft, Strings.t("instant_snap", lang), "camera")
        snapBtn.setOnClickListener { triggerQuickRecordInstantSnap() }
        fastRow.addView(snapBtn, LinearLayout.LayoutParams(0, barBtnH, 1.05f))

        val recNow = media.isRecordingAudio
        val (holdBox, holdTv, holdIv) = makeFastPill(
            if (recNow) tc.danger else tc.goSoft,
            if (recNow) Color.WHITE else tc.goOnSoft,
            Strings.t(if (recNow) "release_to_save" else "hold_to_talk", lang),
            "mic"
        )
        holdBox.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                    startQuickHoldVoice()
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.parent?.requestDisallowInterceptTouchEvent(false)
                    stopQuickHoldVoice()
                    true
                }
                else -> false
            }
        }
        quickHoldBtn = holdBox
        quickHoldTv = holdTv
        quickHoldIv = holdIv
        fastRow.addView(holdBox, LinearLayout.LayoutParams(0, barBtnH, 1.15f).apply { marginStart = dp(6f) })

        val isArStt = media.resolveSttIsArabic(prefs.sttLang, lang)
        val (sttBtn, _, _) = makeFastPill(tc.surfaceTonal, tc.text, if (isArStt) "ع STT" else "EN STT", null)
        sttBtn.setOnClickListener { triggerQuickRecordStt() }
        fastRow.addView(sttBtn, LinearLayout.LayoutParams(0, barBtnH, 0.72f).apply { marginStart = dp(6f) })

        fastCard.addView(fastRow)
        root.addView(fastCard, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10f) })

        // Map-First Cockpit: Live 2D Floor Map right above Action Pad
        if (tc.layout == "map_first") {
            val recCockpit = ThemeEngine.makeCard(this, tc, 10f)
            val recMap = FloorMapView(this)
            activeMapView = recMap
            val tmpRoute = BuildingRoute(
                id = "draft", isDemo = false, building = draftBuilding, destination = "",
                entrance = draftEntrance, buildingPhotoPath = draftBuildingPhoto,
                startFloor = draftStartFloor, updatedAt = "", steps = draftSteps
            )
            recMap.background = ThemeEngine.roundedBg(tc.bg, dpF(12f), tc.outline, dp(1f))
            recMap.headingUp = mapHeadingUp
            recMap.updateLiveHeading(currentHeading)
            recMap.setMapData(tmpRoute, curF, draftSteps.lastIndex.takeIf { it >= 0 }, "go", emptySet(), lang, tc)
            recCockpit.addView(recMap, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(155f)))
            root.addView(recCockpit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10f) })
        }

        // 15-Tile Walking Action Pad (3-col or 4-col depending on Figma Layout) + 1-Tap Toggle
        val padCard = ThemeEngine.makeCard(this, tc, 14f)
        val padHead = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, dp(10f)) }
        padHead.addView(TextView(this).apply {
            text = Strings.t("tap_as_you_walk", lang); setTextColor(tc.text); textSize = 14.5f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        padHead.addView(ThemeEngine.makeIconChip(
            this,
            "bolt",
            Strings.t(if (oneTapFast) "onetap_on" else "onetap_off", lang),
            if (oneTapFast) tc.primarySoft else tc.surfaceTonal,
            if (oneTapFast) tc.primaryOnSoft else tc.text,
            tc,
            14f,
            tc.text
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

        val padCols = if (tc.layout == "compact" || tc.layout == "map_first") 4 else 3
        val tileRadius = dpF(ThemeEngine.tileRadiusDp(tc))
        val tileHeight = dp(if (padCols == 4) 62f else 72f)
        val tileStroke = if (tc.layout == "brutalist") dp(1.6f).coerceAtLeast(2) else 0
        val tileGap = dp(if (padCols == 4) 6f else 8f)

        StepAction.values().toList().chunked(padCols).forEachIndexed { rIdx, rowActs ->
            val r = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                if (rIdx > 0) setPadding(0, tileGap, 0, 0)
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
                    background = ThemeEngine.rippleBg(bg, tileRadius, if (tc.isDark) 0x33FFFFFF else 0x22000000, if (tileStroke > 0) tc.outlineStrong else 0, tileStroke)
                    setPadding(dp(3f), dp(if (padCols == 4) 7f else 10f), dp(3f), dp(if (padCols == 4) 7f else 10f))
                    addView(ImageView(this@MainActivity).apply {
                        setImageDrawable(AppIcons.create(this@MainActivity, act.id, fg, if (padCols == 4) 19f else 21f))
                    }, LinearLayout.LayoutParams(dp(if (padCols == 4) 20f else 22f), dp(if (padCols == 4) 20f else 22f)).apply { bottomMargin = dp(4f) })
                    addView(TextView(this@MainActivity).apply {
                        text = Strings.actionLabel(act.id, lang)
                        setTextColor(fg); textSize = (if (padCols == 4) 10.5f else 11.5f) * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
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
                r.addView(tile, LinearLayout.LayoutParams(0, tileHeight, 1f).apply { if (cIdx > 0) marginStart = tileGap })
            }
            // Pad trailing empty slots on last row of 4-col grid so tiles keep uniform width
            for (extra in rowActs.size until padCols) {
                r.addView(View(this), LinearLayout.LayoutParams(0, tileHeight, 1f).apply { marginStart = tileGap })
            }
            padCard.addView(r)
        }
        root.addView(padCard, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10f) })

        // Finish Route CTA (56dp M3E Pill)
        root.addView(
            ThemeEngine.makePillButton(
                this, Strings.t(if (editingRouteId != null) "save_changes" else "finish_save", lang),
                tc.primary, tc.primaryFg, tc, ThemeEngine.H_CTA, iconName = "check"
            ) {
                if (draftSteps.isEmpty()) {
                    toast(if (ar) "سجّل خطوة واحدة على الأقل" else "Log at least one action first")
                    return@makePillButton
                }
                Dialogs.showFinishRoute(this, tc, lang, draftDestination, draftCategory, draftRouteNote) { dest, cat, note ->
                    draftCategory = cat
                    draftRouteNote = note
                    saveFinishedRoute(dest, cat, note)
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12f) }
        )

        // Logged Steps (Editable & Reorderable!) & Live 2D Map Card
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
                        background = ThemeEngine.rippleBg(tc.bg, dpF(12f), if (tc.isDark) 0x22FFFFFF else 0x14000000)
                        setPadding(dp(10f), dp(9f), dp(8f), dp(9f))
                        isClickable = true
                        setOnClickListener { openStepComposerForEdit(idx) }
                    }
                    row.addView(TextView(this).apply {
                        text = (idx + 1).toString(); gravity = Gravity.CENTER; textSize = 12f; setTypeface(typeface, Typeface.BOLD)
                        setTextColor(tc.textMuted); background = ThemeEngine.roundedBg(tc.surfaceTonal, dpF(99f))
                    }, LinearLayout.LayoutParams(dp(26f), dp(26f)).apply { marginEnd = dp(10f) })
                    val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                    col.addView(TextView(this).apply {
                        text = info.title
                        setTextColor(tc.text); textSize = 13f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD); maxLines = 1
                    })
                    col.addView(TextView(this).apply {
                        text = Strings.formatFloorShort(info.floor, lang) + (if (s.stepsCount > 0) " · ${s.stepsCount} ${Strings.t("steps_word", lang)}" else "") + (if (info.detail.isNotEmpty()) " · ${info.detail}" else "")
                        setTextColor(tc.textMuted); textSize = 12f * tc.textScaleMul; maxLines = 1
                    })
                    row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    if (!s.audioPath.isNullOrEmpty()) {
                        row.addView(ImageView(this).apply {
                            setImageDrawable(AppIcons.create(this@MainActivity, "mic", tc.textMuted, 14f))
                        }, LinearLayout.LayoutParams(dp(14f), dp(14f)).apply { marginEnd = dp(4f) })
                    }
                    if (!s.photoPath.isNullOrEmpty()) {
                        row.addView(ImageView(this).apply {
                            setImageDrawable(AppIcons.create(this@MainActivity, "camera", tc.textMuted, 14f))
                        }, LinearLayout.LayoutParams(dp(14f), dp(14f)).apply { marginEnd = dp(4f) })
                    }
                    // Move Up / Down reorder buttons
                    if (idx > 0) {
                        row.addView(TextView(this).apply {
                            text = "▲"; setTextColor(tc.textMuted); textSize = 12f; setPadding(dp(6f), dp(4f), dp(6f), dp(4f))
                            setOnClickListener {
                                val item = draftSteps.removeAt(idx)
                                draftSteps.add(idx - 1, item)
                                renderActiveTab()
                            }
                        })
                    }
                    if (idx < draftSteps.lastIndex) {
                        row.addView(TextView(this).apply {
                            text = "▼"; setTextColor(tc.textMuted); textSize = 12f; setPadding(dp(6f), dp(4f), dp(6f), dp(4f))
                            setOnClickListener {
                                val item = draftSteps.removeAt(idx)
                                draftSteps.add(idx + 1, item)
                                renderActiveTab()
                            }
                        })
                    }
                    row.addView(TextView(this).apply {
                        text = "✕"; setTextColor(tc.danger); setPadding(dp(8f), dp(4f), dp(4f), dp(4f))
                        setOnClickListener { draftSteps.removeAt(idx); renderActiveTab() }
                    })
                    logCard.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6f) })
                }
            }
        } else {
            val liveMap = FloorMapView(this)
            activeMapView = liveMap
            val tmpRoute = BuildingRoute(
                id = "draft", isDemo = false, building = draftBuilding, destination = "",
                entrance = draftEntrance, buildingPhotoPath = draftBuildingPhoto,
                startFloor = draftStartFloor, updatedAt = "", steps = draftSteps
            )
            liveMap.background = ThemeEngine.roundedBg(tc.bg, dpF(14f), tc.outline, dp(1f))
            liveMap.headingUp = mapHeadingUp
            liveMap.updateLiveHeading(currentHeading)
            liveMap.setMapData(tmpRoute, curF, draftSteps.lastIndex.takeIf { it >= 0 }, "go", emptySet(), lang, tc)

            val mapTools = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            mapTools.addView(ThemeEngine.makeIconChip(
                this,
                "compass",
                Strings.t(if (mapHeadingUp) "map_heading_up" else "map_north_up", lang),
                if (mapHeadingUp) tc.primarySoft else tc.surfaceTonal,
                if (mapHeadingUp) tc.primaryOnSoft else tc.text,
                tc,
                14f,
                tc.text
            ).apply {
                setOnClickListener {
                    mapHeadingUp = !mapHeadingUp
                    liveMap.headingUp = mapHeadingUp
                    liveMap.updateLiveHeading(currentHeading)
                    renderActiveTab()
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6f) })
            mapTools.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
            mapTools.addView(ThemeEngine.makeChip(this, "−", tc.surfaceTonal, tc.text, tc).apply {
                setOnClickListener { liveMap.zoomBy(0.78f) }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(4f) })
            mapTools.addView(ThemeEngine.makeChip(this, "+", tc.surfaceTonal, tc.text, tc).apply {
                setOnClickListener { liveMap.zoomBy(1.28f) }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(4f) })
            mapTools.addView(ThemeEngine.makeChip(this, Strings.t("map_reset", lang), tc.surfaceTonal, tc.textMuted, tc).apply {
                setOnClickListener { liveMap.resetTransform() }
            })
            logCard.addView(mapTools, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8f) })
            logCard.addView(liveMap, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(240f)))
        }
        root.addView(logCard, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12f) })
        return scroll
    }

    // =========================================================================
    // TAB 3: SAVED BUILDINGS LIBRARY VIEW (FAVORITES + CATEGORIES + PARKING TIMER)
    // =========================================================================
    private fun buildLibraryView(): View {
        val lang = prefs.lang
        val ar = lang == "ar"
        val dp = { v: Float -> ThemeEngine.dp(this, v) }
        val dpF = { v: Float -> ThemeEngine.dpF(this, v) }

        val isFloating = prefs.dockStyle != "classic"
        val dockPos = prefs.dockPosition
        val topPad = if (isFloating && dockPos == "top") 86f else 14f
        val leftPad = if (isFloating && dockPos == "left") 86f else 16f
        val rightPad = if (isFloating && dockPos == "right") 86f else 16f
        val botPad = if (isFloating && dockPos == "bottom") 108f else 28f

        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(leftPad), dp(topPad), dp(rightPad), 0)
        }

        val listContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(10f), 0, dp(botPad))
        }

        val isRtl = Strings.isRtl(lang)
        lateinit var renderFiltersFn: () -> Unit

        fun applyCardBackdrop(card: LinearLayout, r: BuildingRoute) {
            if (!prefs.savedPhotoBackdrop) return
            val p = r.buildingPhotoPath?.takeIf { it.isNotEmpty() } ?: return
            val bmp = media.loadBitmap(p, 640) ?: return
            card.background = ThemeEngine.makePhotoCardBg(this, tc, bmp, isRtl)
        }

        fun populateList() {
            listContainer.removeAllViews()
            val q = libraryQuery.trim().lowercase(Locale.getDefault())
            val filtered = routes.filter { r ->
                val matchArchive = if (libraryFilter == "archived") r.isArchived else !r.isArchived
                val matchCat = when (libraryFilter) {
                    "all", "archived" -> true
                    "fav" -> r.isFavorite
                    "step_free" -> r.isStepFree()
                    else -> r.category == libraryFilter
                }
                val matchQ = if (q.isEmpty()) true else {
                    (listOf(r.building, r.destination, r.entrance, r.routeNote, Strings.categoryLabel(r.category, lang)) + r.steps.map { it.note })
                        .joinToString(" ").lowercase(Locale.getDefault()).contains(q)
                }
                matchArchive && matchCat && matchQ
            }.sortedByDescending { it.isFavorite }

            if (filtered.isEmpty()) {
                val empty = ThemeEngine.makeCard(this, tc, 24f).apply { gravity = Gravity.CENTER }
                empty.addView(TextView(this).apply {
                    text = if (libraryFilter == "archived") {
                        if (ar) "لا توجد مسارات مؤرشفة" else "No archived routes"
                    } else {
                        if (ar) "لا توجد نتائج مطابقة" else "No matching routes"
                    }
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
                    setPadding(dp(4f), dp(8f), dp(4f), dp(8f))
                }
                val bPhoto = list.firstNotNullOfOrNull { it.buildingPhotoPath }
                if (bPhoto != null) {
                    media.loadBitmap(bPhoto, 160)?.let { bmp ->
                        bHead.addView(ThemeEngine.makeRoundedPhotoView(this, bmp, 10f).apply {
                            setOnClickListener { Dialogs.showPhotoLightbox(this@MainActivity, tc, lang, bPhoto, bName, media) }
                        }, LinearLayout.LayoutParams(dp(34f), dp(34f)).apply { marginEnd = dp(10f) })
                    }
                } else {
                    bHead.addView(ImageView(this).apply {
                        setImageDrawable(AppIcons.create(this@MainActivity, "saved", tc.textMuted, 16f))
                    }, LinearLayout.LayoutParams(dp(18f), dp(18f)).apply { marginEnd = dp(8f) })
                }
                bHead.addView(TextView(this).apply {
                    text = bName; setTextColor(tc.textMuted); textSize = 14f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                bHead.addView(ThemeEngine.makeChip(this, list.size.toString(), tc.surfaceTonal, tc.textMuted, tc).apply {
                    ThemeEngine.applyTabularNums(this)
                })
                listContainer.addView(bHead)

                fun launchRoute(r: BuildingRoute, mode: String) {
                    selectedRouteId = r.id; guideMode = mode; guideStepIdx = 0; selectedMapFloor = null
                    pedGuideSteps = 0; pedGuideStepStart = 0; alertedForStepIdx = -1; autoAdvancedForStepIdx = -1; guideBaroConfirmed = false
                    switchTab("guide")
                }

                fun openRouteMenu(r: BuildingRoute) {
                    Dialogs.showActionSheet(this@MainActivity, tc, lang, r.destination, listOf(
                        Dialogs.ActionItem(Strings.t("exit_path", lang)) { launchRoute(r, "exit") },
                        Dialogs.ActionItem(Strings.t("go_path", lang)) { launchRoute(r, "go") },
                        Dialogs.ActionItem(Strings.t(if (r.routeNote.isBlank()) "add_note" else "edit_route_note", lang)) { openRouteNoteEditor(r) },
                        Dialogs.ActionItem(Strings.t(if (r.isArchived) "unarchive_route" else "archive_route", lang)) { toggleArchiveRoute(r) },
                        Dialogs.ActionItem(Strings.t("export_pdf", lang)) { shareRouteAsPdf(r, "exit") },
                        Dialogs.ActionItem(Strings.t("share_qr", lang)) { Dialogs.showQrShare(this@MainActivity, tc, lang, r) { code -> sharePlainText("Way In Out Route Code", code) } },
                        Dialogs.ActionItem(Strings.t("duplicate_branch", lang)) { duplicateAndBranchRoute(r) },
                        Dialogs.ActionItem(if (ar) "تعديل المسار" else "Edit Route") { editRoute(r) },
                        Dialogs.ActionItem(if (ar) "مشاركة طريق الخروج" else "Share Exit Directions") { sharePlainText(r.destination, RouteEngine.buildDirectionsText(r, "exit", lang)) },
                        Dialogs.ActionItem(if (ar) "مشاركة طريق الذهاب" else "Share Go Directions") { sharePlainText(r.destination, RouteEngine.buildDirectionsText(r, "go", lang)) },
                        Dialogs.ActionItem(if (ar) "حذف المسار" else "Delete Route", danger = true) { confirmDeleteRoute(r) }
                    ))
                }

                fun buildDetailedCard(r: BuildingRoute, compactMode: Boolean = false): LinearLayout {
                    val card = ThemeEngine.makeCard(this, tc, if (compactMode) 12f else 16f).apply {
                        isClickable = true
                        setOnClickListener { launchRoute(r, "exit") }
                    }
                    applyCardBackdrop(card, r)

                    if (tc.layout == "brutalist") {
                        card.addView(View(this).apply {
                            background = ThemeEngine.roundedBg(if (r.isFavorite) tc.warn else tc.primary, dpF(2f))
                        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(4f)).apply { bottomMargin = dp(8f) })
                    }

                    val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.TOP }
                    val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                    col.addView(TextView(this).apply {
                        text = r.destination
                        setTextColor(tc.text)
                        textSize = (if (compactMode) 14.5f else 16f) * tc.textScaleMul
                        setTypeface(typeface, Typeface.BOLD)
                        maxLines = 2
                    })
                    val stepsMeta = r.totalStepsCount().let { sc -> if (sc > 0) " · $sc ${Strings.t("steps_word", lang)}" else "" }
                    col.addView(TextView(this).apply {
                        text = "${Strings.formatFloorShort(r.startFloor, lang)} → ${Strings.formatFloorShort(r.endFloor(), lang)} · ${Strings.formatEta(r, lang)}$stepsMeta · ${r.entrance}"
                        setTextColor(tc.textMuted)
                        textSize = (if (compactMode) 11.5f else 12.5f) * tc.textScaleMul
                        setPadding(0, dp(4f), 0, 0)
                        ThemeEngine.applyTabularNums(this)
                    })

                    val badges = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(6f), 0, 0) }
                    if (r.isArchived) {
                        badges.addView(ThemeEngine.makeIconChip(this, "archive", Strings.t("archived_badge", lang), tc.warnSoft, tc.warnOnSoft, tc, 14f, tc.text),
                            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6f) })
                    }
                    if (r.category != "general") {
                        badges.addView(ThemeEngine.makeChip(this, Strings.categoryLabel(r.category, lang), tc.surfaceTonal, tc.textMuted, tc),
                            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6f) })
                    }
                    if (r.isStepFree()) {
                        badges.addView(ThemeEngine.makeIconChip(this, "accessible", Strings.t("step_free_badge", lang), tc.goSoft, tc.goOnSoft, tc, 14f, tc.text),
                            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6f) })
                    }
                    if (!r.buildingPhotoPath.isNullOrEmpty()) {
                        badges.addView(ThemeEngine.makeIconChip(this, "camera", "", tc.primarySoft, tc.primaryOnSoft, tc, 15f, tc.text).apply {
                            isClickable = true
                            setOnClickListener { Dialogs.showPhotoLightbox(this@MainActivity, tc, lang, r.buildingPhotoPath, r.building, media) }
                        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6f) })
                    }
                    Strings.formatElapsedParking(r.parkedAtMs, lang)?.let { pt ->
                        badges.addView(ThemeEngine.makeIconChip(this, "parking", pt, tc.okSoft, tc.okOnSoft, tc, 14f, tc.text))
                    }
                    if (badges.childCount > 0) col.addView(badges)

                    if (r.routeNote.isNotBlank()) {
                        val notePill = LinearLayout(this).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            isClickable = true
                            background = ThemeEngine.roundedBg(if (tc.isDark) Color.argb(140, 0, 0, 0) else Color.argb(175, 255, 255, 255), dpF(10f))
                            setPadding(dp(8f), dp(5f), dp(8f), dp(5f))
                            setOnClickListener { openRouteNoteEditor(r) }
                        }
                        notePill.addView(ImageView(this).apply {
                            setImageDrawable(AppIcons.create(this@MainActivity, "note", tc.text, 14f))
                        }, LinearLayout.LayoutParams(dp(14f), dp(14f)).apply { marginEnd = dp(6f) })
                        notePill.addView(TextView(this).apply {
                            text = r.routeNote
                            setTextColor(tc.text)
                            textSize = 12f * tc.textScaleMul
                            maxLines = 2
                            ellipsize = android.text.TextUtils.TruncateAt.END
                        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                        col.addView(notePill, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6f) })
                    }

                    top.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4f) })

                    // Favorite Star Toggle (generous 40dp touch target, M3 Outlined ink)
                    top.addView(FrameLayout(this).apply {
                        isClickable = true
                        background = ThemeEngine.rippleBg(Color.TRANSPARENT, dpF(99f), if (tc.isDark) 0x33FFFFFF else 0x1A000000)
                        addView(ImageView(this@MainActivity).apply {
                            setImageDrawable(AppIcons.create(this@MainActivity, if (r.isFavorite) "star" else "star_outline", if (r.isFavorite) tc.text else tc.textMuted, 20f))
                        }, FrameLayout.LayoutParams(dp(20f), dp(20f), Gravity.CENTER))
                        setOnClickListener {
                            r.isFavorite = !r.isFavorite
                            db.saveAllRoutes(routes)
                            populateList()
                        }
                    }, LinearLayout.LayoutParams(dp(40f), dp(40f)))

                    // Full Route Actions Menu (Open / Note / Archive / PDF / QR / Share / Edit / Delete)
                    top.addView(FrameLayout(this).apply {
                        isClickable = true
                        background = ThemeEngine.rippleBg(Color.TRANSPARENT, dpF(99f), if (tc.isDark) 0x33FFFFFF else 0x1A000000)
                        addView(ImageView(this@MainActivity).apply {
                            setImageDrawable(AppIcons.create(this@MainActivity, "menu", tc.text, 20f))
                        }, FrameLayout.LayoutParams(dp(20f), dp(20f), Gravity.CENTER))
                        setOnClickListener { openRouteMenu(r) }
                    }, LinearLayout.LayoutParams(dp(40f), dp(40f)))
                    card.addView(top)

                    // Bottom Action Pills: Exit Path + Go Path + Quick M3 Outlined Note Button
                    val acts = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(10f), 0, 0) }
                    acts.addView(ThemeEngine.makePillButton(this, Strings.t(if (compactMode) "exit_short" else "exit_path", lang), tc.primarySoft, tc.primaryOnSoft, tc, if (compactMode) 36f else 40f) {
                        launchRoute(r, "exit")
                    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    acts.addView(ThemeEngine.makePillButton(this, Strings.t(if (compactMode) "go_short" else "go_path", lang), tc.goSoft, tc.goOnSoft, tc, if (compactMode) 36f else 40f) {
                        launchRoute(r, "go")
                    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(8f) })
                    if (!compactMode) {
                        acts.addView(FrameLayout(this).apply {
                            isClickable = true
                            background = ThemeEngine.rippleBg(tc.surfaceTonal, dpF(99f), if (tc.isDark) 0x33FFFFFF else 0x22000000)
                            addView(ImageView(this@MainActivity).apply {
                                setImageDrawable(AppIcons.create(this@MainActivity, "note", tc.text, 19f))
                            }, FrameLayout.LayoutParams(dp(19f), dp(19f), Gravity.CENTER))
                            setOnClickListener { openRouteNoteEditor(r) }
                        }, LinearLayout.LayoutParams(dp(40f), dp(40f)).apply { marginStart = dp(8f) })
                    }
                    card.addView(acts)
                    return card
                }

                if (tc.layout == "bento") {
                    // Figma Bento Modular Grid (WRAP_CONTENT height prevents 0px collapse!)
                    list.chunked(2).forEach { pair ->
                        if (pair.size == 1) {
                            val singleCard = buildDetailedCard(pair[0], compactMode = false)
                            listContainer.addView(singleCard, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12f) })
                        } else {
                            val gridRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                            pair.forEachIndexed { idx, r ->
                                val tile = buildDetailedCard(r, compactMode = true)
                                gridRow.addView(tile, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                                    if (idx > 0) marginStart = dp(8f)
                                })
                            }
                            listContainer.addView(gridRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10f) })
                        }
                    }
                } else {
                    for (r in list) {
                        val card = buildDetailedCard(r, compactMode = (tc.layout == "compact"))
                        listContainer.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                            bottomMargin = dp(if (tc.layout == "compact") 8f else 12f)
                        })
                    }
                }
            }
        }

        // Toolbar (M3E 56dp Borderless L2 Search Bar + 48dp Tonal Action Buttons)
        val tb = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val search = Dialogs.makeInput(this, tc, Strings.t("search_ph", lang), libraryQuery).apply {
            background = ThemeEngine.roundedBg(tc.surfaceTonal, dpF(99f))
            setPadding(dp(20f), dp(12f), dp(20f), dp(12f))
            addTextChangedListener(simpleWatcher { libraryQuery = it; populateList() })
        }
        tb.addView(search, LinearLayout.LayoutParams(0, dp(ThemeEngine.H_CTA), 1f))
        tb.addView(FrameLayout(this).apply {
            isClickable = true
            background = ThemeEngine.rippleBg(tc.surfaceTonal, dpF(99f), if (tc.isDark) 0x33FFFFFF else 0x22000000)
            addView(ImageView(this@MainActivity).apply { setImageDrawable(AppIcons.create(this@MainActivity, "qr", tc.text, 20f)) }, FrameLayout.LayoutParams(dp(20f), dp(20f), Gravity.CENTER))
            setOnClickListener { ThemeEngine.animateSpringPop(this); onScanQrCamera() }
        }, LinearLayout.LayoutParams(dp(ThemeEngine.H_BTN), dp(ThemeEngine.H_BTN)).apply { marginStart = dp(8f) })
        tb.addView(FrameLayout(this).apply {
            isClickable = true
            background = ThemeEngine.rippleBg(tc.surfaceTonal, dpF(99f), if (tc.isDark) 0x33FFFFFF else 0x22000000)
            addView(ImageView(this@MainActivity).apply { setImageDrawable(AppIcons.create(this@MainActivity, "parking", tc.text, 20f)) }, FrameLayout.LayoutParams(dp(20f), dp(20f), Gravity.CENTER))
            setOnClickListener { ThemeEngine.animateSpringPop(this); openParkingSheet() }
        }, LinearLayout.LayoutParams(dp(ThemeEngine.H_BTN), dp(ThemeEngine.H_BTN)).apply { marginStart = dp(8f) })
        tb.addView(FrameLayout(this).apply {
            isClickable = true
            background = ThemeEngine.rippleBg(tc.surfaceTonal, dpF(99f), if (tc.isDark) 0x33FFFFFF else 0x22000000)
            addView(ImageView(this@MainActivity).apply { setImageDrawable(AppIcons.create(this@MainActivity, "menu", tc.text, 20f)) }, FrameLayout.LayoutParams(dp(20f), dp(20f), Gravity.CENTER))
            setOnClickListener {
                ThemeEngine.animateSpringPop(this)
                Dialogs.showActionSheet(this@MainActivity, tc, lang, Strings.t("nav_saved", lang), listOf(
                    Dialogs.ActionItem(if (ar) "مسار مبنى جديد" else "New Building Route") { resetDraft(); switchTab("record") },
                    Dialogs.ActionItem(
                        Strings.t("toggle_photo_backdrop", lang) + if (prefs.savedPhotoBackdrop) " ✓" else ""
                    ) {
                        prefs.savedPhotoBackdrop = !prefs.savedPhotoBackdrop
                        db.savePrefs(prefs)
                        populateList()
                    },
                    Dialogs.ActionItem(Strings.t("park_sheet_title", lang)) { openParkingSheet() },
                    Dialogs.ActionItem(Strings.t("scan_qr_camera", lang)) { onScanQrCamera() },
                    Dialogs.ActionItem(Strings.t("import_code_title", lang)) { onImportQrCode() },
                    Dialogs.ActionItem(Strings.t("btn_backup_save", lang)) { onBackupSave() },
                    Dialogs.ActionItem(Strings.t("btn_restore", lang)) { onBackupRestorePick() },
                    Dialogs.ActionItem(Strings.t("nav_settings", lang)) { switchTab("settings") }
                ))
            }
        }, LinearLayout.LayoutParams(dp(ThemeEngine.H_BTN), dp(ThemeEngine.H_BTN)).apply { marginStart = dp(8f) })
        outer.addView(tb)

        // Category, Favorites, Step-Free & Archived Filter Strip (32dp 4×8pt Chips with M3 Outlined icons)
        val filterRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(12f), 0, dp(4f)) }
        renderFiltersFn = {
            filterRow.removeAllViews()
            val archivedCount = routes.count { it.isArchived }
            val archLbl = Strings.t("cat_archived", lang) + if (archivedCount > 0) " ($archivedCount)" else ""
            val chips = listOf(
                Triple("all", Strings.t("cat_all", lang), null),
                Triple("fav", Strings.t("cat_fav", lang), "star_outline"),
                Triple("step_free", Strings.t("cat_step_free", lang), "accessible"),
                Triple("archived", archLbl, "archive")
            ) + BuildingRoute.CATEGORIES.map { Triple(it, Strings.categoryLabel(it, lang), null) }
            chips.forEach { (id, lbl, iconName) ->
                val act = libraryFilter == id
                val chipFg = if (act) tc.primaryFg else tc.textMuted
                val chipIconTint = if (act) tc.primaryFg else tc.text
                val chipBg = if (act) tc.primary else tc.surfaceTonal
                val chipView: View = if (iconName != null) {
                    ThemeEngine.makeIconChip(this, iconName, lbl, chipBg, chipFg, tc, 14f, chipIconTint).apply {
                        setPadding(dp(12f), 0, dp(14f), 0)
                    }
                } else {
                    TextView(this).apply {
                        text = lbl
                        gravity = Gravity.CENTER
                        setTextColor(chipFg)
                        textSize = 12f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
                        background = ThemeEngine.roundedBg(chipBg, dpF(99f))
                        setPadding(dp(14f), 0, dp(14f), 0)
                    }
                }
                chipView.setOnClickListener {
                    libraryFilter = id
                    renderFiltersFn()
                    populateList()
                }
                filterRow.addView(chipView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(ThemeEngine.H_CHIP)).apply { marginEnd = dp(8f) })
            }
        }
        renderFiltersFn()
        outer.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(filterRow) })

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

    private fun toggleSttLangQuick() {
        val curAr = media.resolveSttIsArabic(prefs.sttLang, prefs.lang)
        prefs.sttLang = if (curAr) "en" else "ar"
        db.savePrefs(prefs)
        toast(if (prefs.sttLang == "ar") "لغة الإملاء: العربية" else "STT Language: English")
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
            initialStep = null,
            getSttIsArabic = { media.resolveSttIsArabic(prefs.sttLang, prefs.lang) },
            onToggleSttLang = { toggleSttLangQuick() },
            media = media,
            onToggleVoiceRecord = { handleVoiceRecordToggle("composer") },
            onSpeechToText = { launchSttForTarget("composer") },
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

    private fun openStepComposerForEdit(index: Int) {
        val existing = draftSteps.getOrNull(index) ?: return
        val act = existing.action()
        val ctrl = Dialogs.StepComposerController(
            ctx = this,
            tc = tc,
            lang = prefs.lang,
            action = act,
            currentFloor = existing.floor,
            initialSteps = existing.stepsCount,
            presetToFloor = existing.toFloor,
            initialStep = existing,
            getSttIsArabic = { media.resolveSttIsArabic(prefs.sttLang, prefs.lang) },
            onToggleSttLang = { toggleSttLangQuick() },
            media = media,
            onToggleVoiceRecord = { handleVoiceRecordToggle("composer") },
            onSpeechToText = { launchSttForTarget("composer") },
            onQuickCamera = { activeCameraSlot = "step"; launchCameraSlot() },
            onPickGallery = { activeCameraSlot = "step"; launchGallerySlot() },
            onConfirm = { tf, d, sd, note, sc, ph, au ->
                activeComposer = null
                draftSteps[index] = existing.copy(
                    fromFloor = if (act.isVertical) existing.floor else null,
                    toFloor = if (act.isVertical) tf else null,
                    dist = if (act.hasLength) d else null,
                    side = if (act.hasSide) sd else null,
                    note = note,
                    stepsCount = sc,
                    photoPath = ph,
                    audioPath = au
                )
                toast(if (prefs.lang == "ar") "تم تحديث الخطوة ✓" else "Step updated ✓")
                renderActiveTab()
            }
        )
        activeComposer = ctrl
        ctrl.show()
    }

    private fun openQuickMidWalkNote(route: BuildingRoute, stepIndex: Int) {
        val st = route.steps.getOrNull(stepIndex) ?: return
        val ctrl = Dialogs.QuickNoteSheetController(
            ctx = this,
            tc = tc,
            lang = prefs.lang,
            initialNote = st.note,
            initialPhoto = st.photoPath,
            initialAudio = st.audioPath,
            media = media,
            onSnapPhoto = { activeCameraSlot = "quick_note"; launchCameraSlot() },
            onToggleVoice = { handleVoiceRecordToggle("quick_note") },
            onStt = { launchSttForTarget("quick_note") },
            onSave = { note, ph, au ->
                activeQuickNote = null
                route.steps[stepIndex] = st.copy(note = note, photoPath = ph, audioPath = au)
                db.saveAllRoutes(routes)
                renderActiveTab()
                toast(if (prefs.lang == "ar") "تم حفظ الملاحظة على الخطوة ✓" else "Note saved to step ✓")
            }
        )
        activeQuickNote = ctrl
        ctrl.show()
    }

    // Fast Record Bar Actions (Instant Snap, Hold-to-Talk Voice, Quick AR/EN STT)
    private fun triggerQuickRecordInstantSnap() {
        activeCameraSlot = "quick_record"
        launchCameraSlot()
    }

    private fun startQuickHoldVoice() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pendingAudioAction = "quick_hold"
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), PERM_AUDIO)
            return
        }
        if (media.startVoiceRecording()) {
            media.vibrate("tick")
            val ripple = if (tc.isDark) 0x33FFFFFF else 0x22000000
            quickHoldBtn?.background = ThemeEngine.rippleBg(tc.danger, ThemeEngine.dpF(this, 99f), ripple)
            quickHoldTv?.apply {
                text = Strings.t("release_to_save", prefs.lang)
                setTextColor(Color.WHITE)
            }
            quickHoldIv?.setImageDrawable(AppIcons.create(this, "mic", Color.WHITE, 15f))
        }
    }

    private fun stopQuickHoldVoice() {
        if (!media.isRecordingAudio) return
        val saved = media.stopVoiceRecording(true)
        val ripple = if (tc.isDark) 0x33FFFFFF else 0x22000000
        quickHoldBtn?.background = ThemeEngine.rippleBg(tc.goSoft, ThemeEngine.dpF(this, 99f), ripple)
        quickHoldTv?.apply {
            text = Strings.t("hold_to_talk", prefs.lang)
            setTextColor(tc.goOnSoft)
        }
        quickHoldIv?.setImageDrawable(AppIcons.create(this, "mic", tc.goOnSoft, 15f))
        if (saved != null) {
            attachQuickMediaToRecord(photoPath = null, audioPath = saved, noteText = null)
        }
    }

    private fun toggleQuickRecordVoiceNote() {
        if (media.isRecordingAudio) stopQuickHoldVoice() else startQuickHoldVoice()
    }

    private fun triggerQuickRecordStt() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pendingAudioAction = "quick_stt"
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), PERM_AUDIO)
            return
        }
        val isAr = media.resolveSttIsArabic(prefs.sttLang, prefs.lang)
        toast(if (isAr) "تحدّث بالعربية الآن..." else "Listening... Speak now")
        media.startInlineSpeechToText(
            sttLangPref = prefs.sttLang,
            uiLang = prefs.lang,
            onPartial = {},
            onResult = { text ->
                attachQuickMediaToRecord(photoPath = null, audioPath = null, noteText = text)
            },
            onFallbackToIntent = {
                launchSttForTarget("quick_record")
            }
        )
    }

    private fun attachQuickMediaToRecord(photoPath: String?, audioPath: String?, noteText: String?) {
        val last = draftSteps.lastOrNull()
        val canAttachToLast = last != null &&
            ((photoPath != null && last.photoPath.isNullOrEmpty()) ||
                (audioPath != null && last.audioPath.isNullOrEmpty()) ||
                (noteText != null && last.note.isEmpty()))
        if (canAttachToLast && last != null) {
            draftSteps[draftSteps.lastIndex] = last.copy(
                photoPath = photoPath ?: last.photoPath,
                audioPath = audioPath ?: last.audioPath,
                note = if (!noteText.isNullOrEmpty()) noteText else last.note
            )
            media.vibrate("tick")
            val ar = prefs.lang == "ar"
            toast(
                when {
                    photoPath != null -> if (ar) "تم إرفاق اللقطة بآخر خطوة" else "Instant snap attached to last step"
                    audioPath != null -> if (ar) "تم حفظ الصوت على آخر خطوة" else "Voice note attached to last step"
                    else -> if (ar) "تم حفظ الملاحظة: $noteText" else "Note saved: $noteText"
                }
            )
            renderActiveTab()
        } else {
            val defaultNote = noteText ?: when {
                photoPath != null -> if (prefs.lang == "ar") "لقطة فورية" else "Instant photo"
                audioPath != null -> if (prefs.lang == "ar") "ملاحظة صوتية" else "Voice memo"
                else -> ""
            }
            quickLogStep(StepAction.LANDMARK, side = "front", note = defaultNote, stepsCount = pedRecSegment, photoPath = photoPath, audioPath = audioPath)
        }
    }

    private fun launchSttForTarget(target: String) {
        sttTarget = target
        if (!media.launchSpeechToText(prefs.sttLang, prefs.lang, REQ_SPEECH)) {
            toast(if (prefs.lang == "ar") "الإملاء الصوتي غير متوفر على هذا الجهاز" else "Speech-to-text unavailable on this device")
        }
    }

    private fun handleVoiceRecordToggle(target: String) {
        if (media.isRecordingAudio) {
            val saved = media.stopVoiceRecording(true)
            if (saved != null) {
                if (target == "quick_note") activeQuickNote?.attachAudio(saved) else activeComposer?.attachAudio(saved)
                toast(if (prefs.lang == "ar") "تم حفظ التسجيل الصوتي" else "Voice note saved")
            } else {
                if (target == "quick_note") activeQuickNote?.renderVoice() else activeComposer?.renderVoiceRow()
            }
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pendingAudioAction = target
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), PERM_AUDIO)
            return
        }
        if (media.startVoiceRecording()) {
            if (target == "quick_note") activeQuickNote?.renderVoice() else activeComposer?.renderVoiceRow()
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
                draftCategory = "parking"
                draftParkedAtMs = System.currentTimeMillis()
                draftSteps.add(RouteStep("st-park-${System.currentTimeMillis()}", "parking", fl, stepsCount = 0, note = bay, photoPath = photo))
                draftActive = true
                pedRecRunning = true
                switchTab("record")
                toast(if (prefs.lang == "ar") "تم حفظ السيارة وبدء المؤقت — ابدأ المشي الآن" else "Car spot & timer saved — walk in!")
            }
        )
        activeParking = ctrl
        ctrl.show()
    }

    private fun saveFinishedRoute(dest: String, category: String = draftCategory, routeNote: String = draftRouteNote) {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        val existing = editingRouteId?.let { id -> routes.firstOrNull { it.id == id } }
        val routeObj = BuildingRoute(
            id = editingRouteId ?: "rt-${System.currentTimeMillis()}",
            isDemo = false,
            building = draftBuilding.ifBlank { "My Building" },
            destination = dest,
            entrance = draftEntrance.ifBlank { "Main Entrance" },
            buildingPhotoPath = draftBuildingPhoto,
            startFloor = draftStartFloor,
            updatedAt = sdf.format(Date()),
            isFavorite = existing?.isFavorite ?: false,
            isArchived = existing?.isArchived ?: false,
            routeNote = routeNote,
            category = category,
            parkedAtMs = draftParkedAtMs,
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
        pedGuideSteps = 0; pedGuideStepStart = 0; alertedForStepIdx = -1; autoAdvancedForStepIdx = -1
        resetDraft()
        switchTab("guide")
        toast(if (prefs.lang == "ar") "تم الحفظ! طريق الخروج جاهز" else "Saved! Reversed exit path ready")
    }

    private fun openRouteNoteEditor(r: BuildingRoute) {
        Dialogs.showRouteNoteDialog(this, tc, prefs.lang, r) { newNote ->
            r.routeNote = newNote
            db.saveAllRoutes(routes)
            renderActiveTab()
            toast(Strings.t("route_note_saved", prefs.lang))
        }
    }

    private fun toggleArchiveRoute(r: BuildingRoute) {
        r.isArchived = !r.isArchived
        db.saveAllRoutes(routes)
        if (r.isArchived && selectedRouteId == r.id) {
            selectedRouteId = routes.firstOrNull { !it.isArchived }?.id ?: routes.firstOrNull()?.id
            guideStepIdx = 0
        }
        renderActiveTab()
        toast(Strings.t(if (r.isArchived) "route_archived_toast" else "route_unarchived_toast", prefs.lang))
    }

    private fun editRoute(r: BuildingRoute) {
        editingRouteId = r.id
        draftBuilding = r.building
        draftDestination = r.destination
        draftEntrance = r.entrance
        draftBuildingPhoto = r.buildingPhotoPath
        draftStartFloor = r.startFloor
        draftCategory = r.category
        draftRouteNote = r.routeNote
        draftParkedAtMs = r.parkedAtMs
        draftSteps = r.steps.map { it.copy() }.toMutableList()
        draftActive = true
        recSubTab = "steps"
        pedRecRunning = true
        pedRecSegment = 0
        switchTab("record")
    }

    private fun duplicateAndBranchRoute(r: BuildingRoute) {
        val ar = prefs.lang == "ar"
        editingRouteId = null // Creates a brand-new branched route without overwriting the original!
        draftBuilding = r.building
        draftDestination = "${r.destination} (${if (ar) "نسخة" else "Copy"})"
        draftEntrance = r.entrance
        draftBuildingPhoto = r.buildingPhotoPath
        draftStartFloor = r.startFloor
        draftCategory = r.category
        draftRouteNote = r.routeNote
        draftParkedAtMs = null
        draftSteps = r.steps.map { it.copy(id = "st-${System.nanoTime()}-${(10..99).random()}") }.toMutableList()
        draftActive = true
        recSubTab = "steps"
        pedRecRunning = true
        pedRecSegment = 0
        switchTab("record")
        toast(if (ar) "تم نسخ المسار — عدّل آخر الخطوات واحفظه كوجهة جديدة" else "Route duplicated — edit the last steps & save as a new destination")
    }

    private fun shareRouteAsPdf(route: BuildingRoute, mode: String) {
        val ar = prefs.lang == "ar"
        val res = RoutePdfExporter.exportRoutePdf(this, route, mode, prefs.lang, media)
        if (res == null) {
            toast(if (ar) "تعذر تصدير ملف PDF" else "Could not export PDF")
            return
        }
        try {
            val (_, fileName) = res
            val uri = CameraFileProvider.getCaptureUri(fileName)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_SUBJECT, "Way In Out — ${route.destination}")
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                clipData = ClipData.newRawUri("route_pdf", uri)
            }
            startActivity(Intent.createChooser(send, Strings.t("export_pdf", prefs.lang)))
        } catch (_: Exception) {
            toast(if (ar) "تعذرت مشاركة ملف PDF" else "Could not share PDF")
        }
    }

    private fun confirmDeleteRoute(r: BuildingRoute) {
        val ar = prefs.lang == "ar"
        Dialogs.showConfirm(this, tc, prefs.lang, if (ar) "حذف المسار" else "Delete Route", if (ar) "حذف \"${r.destination}\" نهائياً؟" else "Permanently delete \"${r.destination}\"?") {
            routes.removeAll { it.id == r.id }
            db.saveAllRoutes(routes)
            if (selectedRouteId == r.id) { selectedRouteId = routes.firstOrNull { !it.isArchived }?.id ?: routes.firstOrNull()?.id; guideStepIdx = 0 }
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
        draftCategory = "general"
        draftRouteNote = ""
        draftParkedAtMs = null
        draftSteps = mutableListOf()
        syncSensors(); syncWakeLock(); syncLiveNotification()
    }

    // =========================================================================
    // SENSOR CALLBACKS, WAKE LOCK & BACKGROUND LIVE NOTIFICATION
    // =========================================================================
    private fun syncSensors() {
        val needPed = (activeTab == "record" && draftActive && pedRecRunning) || (activeTab == "guide" && pedGuideRunning)
        val needCompass = prefs.compassEnabled && ((activeTab == "record" && draftActive) || activeTab == "guide")
        val needBaro = prefs.barometerEnabled && ((activeTab == "record" && draftActive) || activeTab == "guide")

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
        val guided = r?.let { RouteEngine.buildGuidedSteps(it, guideMode, lang) }
        val cur = guided?.getOrNull(guideStepIdx)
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
            // Auto-Advance to Next Step when live Steps reach 100%
            if (prefs.autoAdvanceGuide && activeTab == "guide" && walked >= cur.stepsCount &&
                autoAdvancedForStepIdx != guideStepIdx && guideStepIdx < guided.lastIndex
            ) {
                autoAdvancedForStepIdx = guideStepIdx
                advanceGuideStep(1)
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
            activeMapView?.updateLiveHeading(degrees)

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
        if (!prefs.barometerEnabled) return
        runOnUiThread {
            if (activeTab == "record" && draftActive) {
                pendingBaroDelta = deltaFloors
                recBaroTv?.text = baroLabel(deltaFloors, prefs.lang)
                recBaroBanner?.visibility = View.VISIBLE
                media.vibrate("tick")
            } else if (activeTab == "guide") {
                val r = getSelectedRoute() ?: return@runOnUiThread
                val guided = RouteEngine.buildGuidedSteps(r, guideMode, prefs.lang)
                val cur = guided.getOrNull(guideStepIdx) ?: return@runOnUiThread
                if (StepAction.fromId(cur.type).isVertical && !guideBaroConfirmed) {
                    guideBaroConfirmed = true
                    guideBaroBanner?.visibility = View.VISIBLE
                    media.vibrate("turn")
                    if (prefs.autoAdvanceGuide && guideStepIdx < guided.lastIndex) {
                        rootLayout.postDelayed({
                            if (activeTab == "guide" && guideBaroConfirmed) advanceGuideStep(1)
                        }, 700L)
                    }
                }
            }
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

    private fun importDecodedShareCode(code: String) {
        val route = RouteEngine.decodeShareCode(code)
        if (route == null) {
            toast(if (prefs.lang == "ar") "رمز غير صالح" else "Invalid route code")
        } else {
            routes.add(0, route)
            db.saveAllRoutes(routes)
            selectedRouteId = route.id; guideMode = "go"; guideStepIdx = 0
            pedGuideSteps = 0; pedGuideStepStart = 0; alertedForStepIdx = -1; autoAdvancedForStepIdx = -1; guideBaroConfirmed = false
            media.vibrate("tick")
            switchTab("guide")
            toast(if (prefs.lang == "ar") "تم استيراد المسار بنجاح ✓" else "Route imported ✓")
        }
    }

    override fun onImportQrCode() {
        Dialogs.showImportCode(this, tc, prefs.lang, onScanCamera = { onScanQrCamera() }) { code ->
            importDecodedShareCode(code)
        }
    }

    override fun onScanQrCamera() {
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            pendingCameraAction = "qr_scan"
            requestPermissions(arrayOf(Manifest.permission.CAMERA), PERM_CAMERA)
            return
        }
        QrScannerDialog.show(
            ctx = this,
            tc = tc,
            lang = prefs.lang,
            onScanned = { code -> importDecodedShareCode(code) },
            onPasteInstead = { onImportQrCode() }
        )
    }

    private fun activeDraftMediaPaths(): Set<String> {
        val keep = HashSet<String>()
        draftBuildingPhoto?.takeIf { it.isNotEmpty() }?.let { keep.add(java.io.File(it).absolutePath) }
        for (s in draftSteps) {
            s.photoPath?.takeIf { it.isNotEmpty() }?.let { keep.add(java.io.File(it).absolutePath) }
            s.audioPath?.takeIf { it.isNotEmpty() }?.let { keep.add(java.io.File(it).absolutePath) }
        }
        return keep
    }

    override fun getOrphanStats(): RouteDatabase.OrphanStats =
        db.scanOrphanMedia(routes, activeDraftMediaPaths())

    override fun onCleanUnusedMedia() {
        val ar = prefs.lang == "ar"
        val cleaned = db.cleanOrphanMedia(routes, activeDraftMediaPaths())
        renderActiveTab()
        if (cleaned.fileCount > 0) {
            toast(
                if (ar) "تم تنظيف ${cleaned.fileCount} ملف وتوفير ${Strings.formatBytesHuman(cleaned.bytes)} ✓"
                else "Cleaned ${cleaned.fileCount} unused file(s), freed ${Strings.formatBytesHuman(cleaned.bytes)} ✓"
            )
        } else {
            toast(if (ar) "لا توجد ملفات غير مستخدمة للتنظيف" else "No unused media files found")
        }
    }

    override fun onOpenExternalUrl(url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))
            startActivity(intent)
        } catch (_: Exception) {
            toast(if (prefs.lang == "ar") "تعذّر فتح الرابط في المتصفح" else "Could not open link in browser")
        }
    }

    override fun onOpenLanguagePicker() {
        Dialogs.showLanguagePicker(this, tc, prefs.lang) { picked ->
            if (prefs.lang != picked) {
                prefs.lang = picked
                onPrefsUpdated(rebuildAll = true)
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
    // ACTIVITY RESULTS, INSTANT CAMERA, PERMISSIONS & LIFECYCLE
    // =========================================================================
    private fun launchCameraSlot() {
        if (prefs.instantNoPreviewCamera) {
            if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                pendingCameraAction = "instant_capture"
                requestPermissions(arrayOf(Manifest.permission.CAMERA), PERM_CAMERA)
                return
            }
            toast(if (prefs.lang == "ar") "جارٍ التقاط لقطة فورية..." else "Snapping instant photo...")
            instantCam.captureNow(
                onSuccess = { savedPath ->
                    media.vibrate("tick")
                    applyPhotoToSlot(savedPath)
                },
                onFallback = {
                    if (!media.launchCamera(REQ_CAMERA)) {
                        toast(if (prefs.lang == "ar") "تعذر فتح الكاميرا" else "Could not open camera")
                    }
                }
            )
            return
        }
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
                toast(if (prefs.lang == "ar") "تم حفظ صورة المبنى ✓" else "Building photo saved ✓")
            }
            "parking" -> {
                activeParking?.onPhotoCaptured(path)
                toast(if (prefs.lang == "ar") "تم تصوير الموقف ✓" else "Parking photo saved ✓")
            }
            "quick_record" -> {
                attachQuickMediaToRecord(photoPath = path, audioPath = null, noteText = null)
            }
            "quick_note" -> {
                activeQuickNote?.attachPhoto(path)
                toast(if (prefs.lang == "ar") "تم التقاط الصورة ✓" else "Photo attached ✓")
            }
            else -> {
                activeComposer?.attachPhoto(path)
                toast(if (prefs.lang == "ar") "تم إرفاق الصورة ✓" else "Photo attached ✓")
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
                val text = matches?.firstOrNull().orEmpty().trim()
                val audioPath = media.extractSpeechAudio(data)
                when (sttTarget) {
                    "quick_record" -> {
                        if (text.isNotEmpty() || audioPath != null) {
                            attachQuickMediaToRecord(photoPath = null, audioPath = audioPath, noteText = text.ifEmpty { null })
                        }
                    }
                    "quick_note" -> {
                        if (text.isNotEmpty()) activeQuickNote?.appendText(text)
                        if (audioPath != null) activeQuickNote?.attachAudio(audioPath)
                    }
                    else -> {
                        if (text.isNotEmpty()) {
                            activeComposer?.appendSpeechText(text)
                            toast(if (prefs.lang == "ar") "تم تحويل الصوت إلى نص ✓" else "Speech converted to text ✓")
                        }
                        if (audioPath != null) activeComposer?.attachAudio(audioPath)
                    }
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
        val granted = grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED
        when (requestCode) {
            PERM_ACTIVITY -> sensors.refresh()
            PERM_AUDIO -> {
                val act = pendingAudioAction
                pendingAudioAction = null
                if (granted && act != null) {
                    when (act) {
                        "quick_hold" -> startQuickHoldVoice()
                        "quick_stt" -> triggerQuickRecordStt()
                        else -> handleVoiceRecordToggle(act)
                    }
                }
            }
            PERM_CAMERA -> {
                val act = pendingCameraAction
                pendingCameraAction = null
                if (granted) {
                    when (act) {
                        "qr_scan" -> onScanQrCamera()
                        "instant_capture" -> launchCameraSlot()
                    }
                } else if (act == "instant_capture") {
                    // Gracefully fall back to system camera if user declined direct CAMERA permission
                    media.launchCamera(REQ_CAMERA)
                }
            }
            PERM_NOTIF -> {
                if (granted) syncLiveNotification()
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
