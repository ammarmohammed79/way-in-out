package com.wayinout.app

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

object SettingsScreen {

    interface Host {
        val prefs: AppPrefs
        val routes: List<BuildingRoute>
        val tc: ThemeColors
        val db: RouteDatabase
        fun onPrefsUpdated(rebuildAll: Boolean = false, restartSensors: Boolean = false)
        fun onBackupSave()
        fun onBackupShare()
        fun onBackupRestorePick()
        fun onImportQrCode()
        fun onScanQrCamera()
        fun onCleanUnusedMedia()
        fun getOrphanStats(): RouteDatabase.OrphanStats
        fun onResetDemos()
        fun onClearAllRoutes()
        fun onOpenExternalUrl(url: String)
        fun onOpenLanguagePicker()
    }

    fun build(ctx: Context, host: Host): View {
        val tc = host.tc
        val lang = host.prefs.lang
        val dp = { v: Float -> ThemeEngine.dp(ctx, v) }
        val dpF = { v: Float -> ThemeEngine.dpF(ctx, v) }

        val scroll = ScrollView(ctx).apply { isVerticalScrollBarEnabled = false }
        val isFloating = host.prefs.dockStyle != "classic"
        val pos = host.prefs.dockPosition
        val extraTop = if (isFloating && pos == "top") 86f else 14f
        val extraBot = if (isFloating && pos == "bottom") 108f else 28f
        val extraLeft = if (isFloating && pos == "left") 86f else 16f
        val extraRight = if (isFloating && pos == "right") 86f else 16f
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(extraLeft), dp(extraTop), dp(extraRight), dp(extraBot))
        }
        scroll.addView(root)

        fun gap(v: Float = 14f) = View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(v))
        }

        fun sectionHeader(card: LinearLayout, icon: String, titleKey: String, subKey: String) {
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val badge = LinearLayout(ctx).apply {
                gravity = Gravity.CENTER
                background = ThemeEngine.roundedBg(tc.primarySoft, dpF(11f))
                addView(ImageView(ctx).apply { setImageDrawable(AppIcons.create(ctx, icon, tc.primaryOnSoft, 18f)) })
            }
            row.addView(badge, LinearLayout.LayoutParams(dp(36f), dp(36f)).apply { marginEnd = dp(10f) })
            val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
            col.addView(TextView(ctx).apply {
                text = Strings.t(titleKey, lang)
                setTextColor(tc.text)
                textSize = 15f * tc.textScaleMul
                setTypeface(typeface, Typeface.BOLD)
            })
            col.addView(TextView(ctx).apply {
                text = Strings.t(subKey, lang)
                setTextColor(tc.textMuted)
                textSize = 12f * tc.textScaleMul
            })
            row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            card.addView(row)
        }

        fun fieldLabel(card: LinearLayout, key: String) {
            card.addView(TextView(ctx).apply {
                text = Strings.t(key, lang)
                setTextColor(tc.textMuted)
                textSize = 12f * tc.textScaleMul
                setTypeface(typeface, Typeface.BOLD)
                setPadding(dp(2f), dp(12f), dp(2f), dp(6f))
            })
        }

        fun segmentedRow(card: LinearLayout, items: List<Pair<String, String>>, activeId: String, onPick: (String) -> Unit) {
            val bar = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                background = ThemeEngine.roundedBg(tc.surfaceTonal, dpF(99f))
                val p = dp(4f)
                setPadding(p, p, p, p)
            }
            val labelSp = if (items.size >= 4) 11.5f else 13f
            for ((id, label) in items) {
                val active = id == activeId
                val btn = TextView(ctx).apply {
                    text = label
                    gravity = Gravity.CENTER
                    textSize = labelSp * tc.textScaleMul
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(if (active) tc.primaryFg else tc.textMuted)
                    background = if (active) ThemeEngine.roundedBg(tc.primary, dpF(99f)) else null
                    maxLines = 1
                    isSingleLine = true
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setPadding(dp(6f), dp(9f), dp(6f), dp(9f))
                    setOnClickListener { onPick(id) }
                }
                bar.addView(btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            }
            card.addView(bar)
        }

        fun switchRow(card: LinearLayout, titleKey: String, descKey: String, checked: Boolean, topDivider: Boolean = true, onToggle: () -> Unit) {
            if (topDivider) {
                card.addView(View(ctx).apply {
                    setBackgroundColor(tc.outline)
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1f).coerceAtLeast(1)).apply {
                        topMargin = dp(10f); bottomMargin = dp(10f)
                    }
                })
            }
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
            col.addView(TextView(ctx).apply {
                text = Strings.t(titleKey, lang)
                setTextColor(tc.text)
                textSize = 14f * tc.textScaleMul
                setTypeface(typeface, Typeface.BOLD)
            })
            col.addView(TextView(ctx).apply {
                text = Strings.t(descKey, lang)
                setTextColor(tc.textMuted)
                textSize = 12f * tc.textScaleMul
            })
            row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(12f) })
            row.addView(ThemeEngine.makeM3Switch(ctx, checked, tc, onToggle))
            card.addView(row)
        }

        // ======================================================
        // CARD 1: APPEARANCE & LANGUAGE
        // ======================================================
        val c1 = ThemeEngine.makeCard(ctx, tc)
        sectionHeader(c1, "palette", "set_appearance", "set_appearance_sub")

        fieldLabel(c1, "set_lang_label")
        val curSpec = Strings.findLanguage(host.prefs.lang)
        val langBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            background = ThemeEngine.roundedBg(tc.surfaceTonal, dpF(16f), tc.outlineStrong, dp(1f).coerceAtLeast(1))
            setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
            setOnClickListener { host.onOpenLanguagePicker() }
        }
        langBox.addView(TextView(ctx).apply {
            text = curSpec.code.uppercase()
            setTextColor(tc.primaryFg)
            textSize = 11f * tc.textScaleMul
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = ThemeEngine.roundedBg(tc.primary, dpF(9f))
            setPadding(dp(7f), dp(4f), dp(7f), dp(4f))
        }, LinearLayout.LayoutParams(dp(48f), ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(10f) })
        val langCol = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        langCol.addView(TextView(ctx).apply {
            text = curSpec.nativeName
            setTextColor(tc.text)
            textSize = 14.5f * tc.textScaleMul
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
        })
        langCol.addView(TextView(ctx).apply {
            text = "${curSpec.englishName} · ${Strings.t("all_langs_btn", lang)}"
            setTextColor(tc.textMuted)
            textSize = 11.5f * tc.textScaleMul
            maxLines = 1
        })
        langBox.addView(langCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8f) })
        langBox.addView(ThemeEngine.makeChip(ctx, "${Strings.LANGUAGES.size} ▾", tc.primarySoft, tc.primaryOnSoft, tc))
        c1.addView(langBox)

        // Quick-switch favorite language chips
        val qLangScroll = HorizontalScrollView(ctx).apply { isHorizontalScrollBarEnabled = false }
        val qLangRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(8f), 0, 0) }
        listOf("en" to "English", "ar" to "العربية", "ckb" to "کوردی", "tr" to "Türkçe", "fr" to "Français", "es" to "Español").forEach { (code, lbl) ->
            val act = host.prefs.lang == code
            qLangRow.addView(TextView(ctx).apply {
                text = lbl
                setTextColor(if (act) tc.primaryFg else tc.textMuted)
                textSize = 11.5f * tc.textScaleMul
                setTypeface(typeface, Typeface.BOLD)
                background = ThemeEngine.roundedBg(if (act) tc.primary else tc.surfaceTonal, dpF(99f))
                setPadding(dp(11f), dp(5f), dp(11f), dp(5f))
                setOnClickListener {
                    if (host.prefs.lang != code) {
                        host.prefs.lang = code
                        host.onPrefsUpdated(rebuildAll = true)
                    }
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6f) })
        }
        qLangRow.addView(TextView(ctx).apply {
            text = "+${Strings.LANGUAGES.size - 6}…"
            setTextColor(tc.primaryOnSoft)
            textSize = 11.5f * tc.textScaleMul
            setTypeface(typeface, Typeface.BOLD)
            background = ThemeEngine.roundedBg(tc.primarySoft, dpF(99f))
            setPadding(dp(11f), dp(5f), dp(11f), dp(5f))
            setOnClickListener { host.onOpenLanguagePicker() }
        })
        qLangScroll.addView(qLangRow)
        c1.addView(qLangScroll)

        fieldLabel(c1, "set_mode_label")
        segmentedRow(
            c1,
            listOf("auto" to Strings.t("theme_auto", lang), "light" to Strings.t("theme_light", lang), "dark" to Strings.t("theme_night", lang)),
            host.prefs.themeMode
        ) { picked ->
            host.prefs.themeMode = picked
            host.onPrefsUpdated(rebuildAll = true)
        }

        fieldLabel(c1, "set_palette_label")
        // Material You Dynamic Color (Android 12+ wallpaper-synced solid tonal palette)
        val dynAvail = ThemeEngine.supportsDynamicColor()
        val dynActive = host.prefs.palette == "dynamic"
        val dynCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = dynAvail
            alpha = if (dynAvail) 1f else 0.56f
            setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
            background = ThemeEngine.roundedBg(
                if (dynActive) tc.primarySoft else tc.surfaceTonal,
                dpF(16f),
                if (dynActive) tc.primary else tc.outline,
                if (dynActive) dp(2f) else dp(1f).coerceAtLeast(1)
            )
            setOnClickListener {
                if (dynAvail) {
                    host.prefs.palette = "dynamic"
                    ThemeEngine.animateSpringPop(this)
                    host.onPrefsUpdated(rebuildAll = true)
                }
            }
        }
        val dynBadge = LinearLayout(ctx).apply {
            gravity = Gravity.CENTER
            background = ThemeEngine.makeExpressiveShapeBg(ctx, "scallop", if (dynActive) tc.primary else tc.primarySoft)
            addView(ImageView(ctx).apply {
                setImageDrawable(AppIcons.create(ctx, "sparkle", if (dynActive) tc.primaryFg else tc.primaryOnSoft, 18f))
            })
        }
        dynCard.addView(dynBadge, LinearLayout.LayoutParams(dp(40f), dp(40f)).apply { marginEnd = dp(12f) })
        val dynCol = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        dynCol.addView(TextView(ctx).apply {
            text = Strings.t("dynamic_color_title", lang)
            setTextColor(if (dynActive) tc.primaryOnSoft else tc.text)
            textSize = 14f * tc.textScaleMul
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
        })
        dynCol.addView(TextView(ctx).apply {
            text = Strings.t(if (dynAvail) "dynamic_color_sub" else "dynamic_color_unavail", lang)
            setTextColor(tc.textMuted)
            textSize = 11.5f * tc.textScaleMul
            maxLines = 2
        })
        dynCard.addView(dynCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8f) })
        if (dynActive) {
            dynCard.addView(ThemeEngine.makeChip(ctx, "✓", tc.primary, tc.primaryFg, tc))
        }
        c1.addView(dynCard, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10f) })

        val palRows = ThemeEngine.PALETTES.chunked(3)
        palRows.forEachIndexed { rIdx, rowSpecs ->
            val rLayout = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                if (rIdx > 0) setPadding(0, dp(8f), 0, 0)
            }
            rowSpecs.forEachIndexed { cIdx, spec ->
                val active = host.prefs.palette == spec.id
                val item = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(dp(6f), dp(10f), dp(6f), dp(10f))
                    background = ThemeEngine.roundedBg(
                        if (active) tc.primarySoft else tc.surfaceTonal,
                        dpF(14f),
                        if (active) tc.primary else 0,
                        if (active) dp(2f) else 0
                    )
                    setOnClickListener {
                        host.prefs.palette = spec.id
                        host.onPrefsUpdated(rebuildAll = true)
                    }
                }
                val swatch = TextView(ctx).apply {
                    text = if (active) "✓" else ""
                    setTextColor(Color.WHITE)
                    textSize = 14f
                    setTypeface(typeface, Typeface.BOLD)
                    gravity = Gravity.CENTER
                    background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(spec.c1, spec.c2)).apply {
                        shape = GradientDrawable.OVAL
                        setStroke(dp(2f), tc.surface)
                    }
                }
                item.addView(swatch, LinearLayout.LayoutParams(dp(34f), dp(34f)).apply { bottomMargin = dp(6f) })
                item.addView(TextView(ctx).apply {
                    text = if (lang == "ar") spec.ar else spec.en
                    setTextColor(if (active) tc.primaryOnSoft else tc.text)
                    textSize = 12f * tc.textScaleMul
                    setTypeface(typeface, Typeface.BOLD)
                    maxLines = 1
                })
                rLayout.addView(item, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (cIdx > 0) marginStart = dp(8f)
                })
            }
            c1.addView(rLayout)
        }

        fieldLabel(c1, "set_text_size")
        segmentedRow(
            c1,
            listOf("normal" to Strings.t("scale_normal", lang), "large" to Strings.t("scale_large", lang)),
            host.prefs.textScale
        ) { picked ->
            host.prefs.textScale = picked
            host.onPrefsUpdated(rebuildAll = true)
        }
        switchRow(c1, "set_photo_backdrop", "set_photo_backdrop_sub", host.prefs.savedPhotoBackdrop) {
            host.prefs.savedPhotoBackdrop = !host.prefs.savedPhotoBackdrop
            host.onPrefsUpdated()
        }
        root.addView(c1)
        root.addView(gap())

        // ======================================================
        // CARD 1.2: FIGMA APP LAYOUTS (v3.4.0)
        // ======================================================
        val cLayout = ThemeEngine.makeCard(ctx, tc)
        sectionHeader(cLayout, "layout", "set_layout_title", "set_layout_sub")
        cLayout.addView(gap(10f))

        ThemeEngine.LAYOUTS.chunked(2).forEachIndexed { rIdx, rowLayouts ->
            val lRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                if (rIdx > 0) setPadding(0, dp(8f), 0, 0)
            }
            rowLayouts.forEachIndexed { cIdx, spec ->
                val active = host.prefs.appLayout == spec.id
                val tile = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(10f), dp(10f), dp(10f), dp(10f))
                    background = ThemeEngine.roundedBg(
                        if (active) tc.primarySoft else tc.surfaceTonal,
                        dpF(16f),
                        if (active) tc.primary else tc.outline,
                        if (active) dp(2f) else dp(1f).coerceAtLeast(1)
                    )
                    setOnClickListener {
                        if (host.prefs.appLayout != spec.id) {
                            host.prefs.appLayout = spec.id
                            // Pair Liquid Glass layout with Liquid Glass dock smoothly if user was on classic dock
                            if (spec.id == "glass" && host.prefs.dockStyle == "classic") {
                                host.prefs.dockStyle = "liquid"
                            }
                            host.onPrefsUpdated(rebuildAll = true)
                        }
                    }
                }
                // Live Figma Wireframe Canvas Preview
                tile.addView(
                    ThemeEngine.makeLayoutPreviewView(ctx, spec.id, tc, active),
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(76f)).apply { bottomMargin = dp(8f) }
                )
                // Tag + Active checkmark row
                val tagRow = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                tagRow.addView(TextView(ctx).apply {
                    text = if (lang == "ar") spec.tagAr else spec.tagEn
                    setTextColor(if (active) tc.primaryFg else tc.primaryOnSoft)
                    textSize = 10f * tc.textScaleMul
                    setTypeface(typeface, Typeface.BOLD)
                    background = ThemeEngine.roundedBg(if (active) tc.primary else tc.primarySoft, dpF(99f))
                    setPadding(dp(7f), dp(2f), dp(7f), dp(2f))
                    maxLines = 1
                })
                if (active) {
                    tagRow.addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
                    tagRow.addView(TextView(ctx).apply {
                        text = "✓"
                        setTextColor(tc.primary)
                        textSize = 13f * tc.textScaleMul
                        setTypeface(typeface, Typeface.BOLD)
                    })
                }
                tile.addView(tagRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(4f) })

                tile.addView(TextView(ctx).apply {
                    text = if (lang == "ar") spec.ar else spec.en
                    setTextColor(if (active) tc.primaryOnSoft else tc.text)
                    textSize = 13.5f * tc.textScaleMul
                    setTypeface(typeface, Typeface.BOLD)
                    maxLines = 1
                })
                tile.addView(TextView(ctx).apply {
                    text = if (lang == "ar") spec.descAr else spec.descEn
                    setTextColor(tc.textMuted)
                    textSize = 11f * tc.textScaleMul
                    maxLines = 2
                    setPadding(0, dp(2f), 0, 0)
                })
                lRow.addView(tile, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (cIdx > 0) marginStart = dp(8f)
                })
            }
            cLayout.addView(lRow)
        }
        root.addView(cLayout)
        root.addView(gap())

        // ======================================================
        // CARD 1.5: NAVIGATION DOCK CUSTOMIZATION (v3.2.0)
        // ======================================================
        val cDock = ThemeEngine.makeCard(ctx, tc)
        sectionHeader(cDock, "dock", "set_dock_title", "set_dock_sub")

        fieldLabel(cDock, "dock_style_label")
        segmentedRow(
            cDock,
            listOf(
                "expressive" to Strings.t("dock_style_expressive", lang),
                "liquid" to Strings.t("dock_style_liquid", lang),
                "floating" to Strings.t("dock_style_floating", lang),
                "classic" to Strings.t("dock_style_classic", lang)
            ),
            host.prefs.dockStyle
        ) { picked ->
            host.prefs.dockStyle = picked
            host.onPrefsUpdated(rebuildAll = true)
        }

        switchRow(cDock, "dock_show_labels", "dock_show_labels_sub", host.prefs.dockShowLabels) {
            host.prefs.dockShowLabels = !host.prefs.dockShowLabels
            host.onPrefsUpdated(rebuildAll = true)
        }

        fieldLabel(cDock, "dock_shape_label")
        segmentedRow(
            cDock,
            listOf(
                "pill" to Strings.t("dock_shape_pill", lang),
                "rounded" to Strings.t("dock_shape_rounded", lang),
                "compact" to Strings.t("dock_shape_compact", lang)
            ),
            host.prefs.dockShape
        ) { picked ->
            host.prefs.dockShape = picked
            host.onPrefsUpdated(rebuildAll = true)
        }

        fieldLabel(cDock, "dock_pos_label")
        segmentedRow(
            cDock,
            listOf(
                "bottom" to Strings.t("dock_pos_bottom", lang),
                "top" to Strings.t("dock_pos_top", lang),
                "left" to Strings.t("dock_pos_left", lang),
                "right" to Strings.t("dock_pos_right", lang)
            ),
            host.prefs.dockPosition
        ) { picked ->
            host.prefs.dockPosition = picked
            host.onPrefsUpdated(rebuildAll = true)
        }

        fieldLabel(cDock, "dock_size_label")
        segmentedRow(
            cDock,
            listOf(
                "small" to Strings.t("dock_size_small", lang),
                "medium" to Strings.t("dock_size_medium", lang),
                "large" to Strings.t("dock_size_large", lang)
            ),
            host.prefs.dockSize
        ) { picked ->
            host.prefs.dockSize = picked
            host.onPrefsUpdated(rebuildAll = true)
        }

        root.addView(cDock)
        root.addView(gap())

        // ======================================================
        // CARD 2: STEPS & SENSORS
        // ======================================================
        val c2 = ThemeEngine.makeCard(ctx, tc)
        sectionHeader(c2, "steps", "set_sensors", "set_sensors_sub")

        fieldLabel(c2, "set_step_sens")
        segmentedRow(
            c2,
            listOf("low" to Strings.t("sens_low", lang), "normal" to Strings.t("sens_normal", lang), "high" to Strings.t("sens_high", lang)),
            host.prefs.sensitivity
        ) { picked ->
            host.prefs.sensitivity = picked
            host.onPrefsUpdated(restartSensors = true)
        }

        switchRow(c2, "set_auto_guide_steps", "set_auto_guide_steps_sub", host.prefs.autoGuideSteps) {
            host.prefs.autoGuideSteps = !host.prefs.autoGuideSteps
            host.onPrefsUpdated(restartSensors = true)
        }
        switchRow(c2, "set_haptic_alert", "set_haptic_alert_sub", host.prefs.hapticTurnAlert) {
            host.prefs.hapticTurnAlert = !host.prefs.hapticTurnAlert
            host.onPrefsUpdated()
        }

        fieldLabel(c2, "set_alert_pct")
        segmentedRow(c2, listOf("75" to "75%", "85" to "85%", "95" to "95%"), host.prefs.turnAlertPct.toString()) { picked ->
            host.prefs.turnAlertPct = picked.toIntOrNull() ?: 85
            host.onPrefsUpdated()
        }

        switchRow(c2, "set_compass", "set_compass_sub", host.prefs.compassEnabled) {
            host.prefs.compassEnabled = !host.prefs.compassEnabled
            host.onPrefsUpdated(restartSensors = true)
        }
        switchRow(c2, "set_baro", "set_baro_sub", host.prefs.barometerEnabled) {
            host.prefs.barometerEnabled = !host.prefs.barometerEnabled
            host.onPrefsUpdated(restartSensors = true)
        }
        root.addView(c2)
        root.addView(gap())

        // ======================================================
        // CARD 2.5: FAST CAPTURE & VOICE (v3.1.0)
        // ======================================================
        val cCap = ThemeEngine.makeCard(ctx, tc)
        sectionHeader(cCap, "camera", "set_capture_title", "set_capture_sub")
        cCap.addView(gap(8f))
        switchRow(cCap, "set_instant_cam", "set_instant_cam_sub", host.prefs.instantNoPreviewCamera, topDivider = false) {
            host.prefs.instantNoPreviewCamera = !host.prefs.instantNoPreviewCamera
            host.onPrefsUpdated()
        }
        fieldLabel(cCap, "stt_lang_label")
        segmentedRow(
            cCap,
            listOf("auto" to Strings.t("stt_auto", lang), "ar" to Strings.t("stt_ar", lang), "en" to Strings.t("stt_en", lang)),
            host.prefs.sttLang
        ) { picked ->
            host.prefs.sttLang = picked
            host.onPrefsUpdated()
        }
        switchRow(cCap, "set_autoplay_voice", "set_autoplay_voice_sub", host.prefs.autoPlayVoiceNotes) {
            host.prefs.autoPlayVoiceNotes = !host.prefs.autoPlayVoiceNotes
            host.onPrefsUpdated()
        }
        root.addView(cCap)
        root.addView(gap())

        // ======================================================
        // CARD 3: WALKING & GUIDANCE
        // ======================================================
        val c3 = ThemeEngine.makeCard(ctx, tc)
        sectionHeader(c3, "guide", "set_guidance", "set_guidance_sub")
        c3.addView(gap(8f))
        switchRow(c3, "set_default_onetap", "set_default_onetap_sub", host.prefs.defaultOneTap, topDivider = false) {
            host.prefs.defaultOneTap = !host.prefs.defaultOneTap
            host.onPrefsUpdated()
        }
        switchRow(c3, "set_glanceable", "set_glanceable_sub", host.prefs.glanceableWalkMode) {
            host.prefs.glanceableWalkMode = !host.prefs.glanceableWalkMode
            host.onPrefsUpdated()
        }
        switchRow(c3, "set_auto_advance", "set_auto_advance_sub", host.prefs.autoAdvanceGuide) {
            host.prefs.autoAdvanceGuide = !host.prefs.autoAdvanceGuide
            host.onPrefsUpdated()
        }
        switchRow(c3, "set_volume_keys", "set_volume_keys_sub", host.prefs.volumeKeysMode) {
            host.prefs.volumeKeysMode = !host.prefs.volumeKeysMode
            host.onPrefsUpdated()
        }
        switchRow(c3, "set_voice", "set_voice_sub", host.prefs.voiceEnabled) {
            host.prefs.voiceEnabled = !host.prefs.voiceEnabled
            host.onPrefsUpdated()
        }
        switchRow(c3, "set_awake", "set_awake_sub", host.prefs.keepAwake) {
            host.prefs.keepAwake = !host.prefs.keepAwake
            host.onPrefsUpdated()
        }
        switchRow(c3, "set_notif", "set_notif_sub", host.prefs.liveNotif) {
            host.prefs.liveNotif = !host.prefs.liveNotif
            host.onPrefsUpdated()
        }

        fieldLabel(c3, "set_def_floor")
        val fScroll = HorizontalScrollView(ctx).apply { isHorizontalScrollBarEnabled = false }
        val fRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(-2, -1, 0, 1, 2, 3, 4, 5).forEach { f ->
            val active = host.prefs.defaultStartFloor == f
            val pill = TextView(ctx).apply {
                text = Strings.formatFloorShort(f, lang)
                setTextColor(if (active) tc.primaryFg else tc.textMuted)
                textSize = 12.5f * tc.textScaleMul
                setTypeface(typeface, Typeface.BOLD)
                background = ThemeEngine.roundedBg(if (active) tc.primary else tc.surfaceTonal, dpF(99f))
                setPadding(dp(14f), dp(7f), dp(14f), dp(7f))
                setOnClickListener {
                    host.prefs.defaultStartFloor = f
                    host.onPrefsUpdated()
                }
            }
            fRow.addView(pill, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(6f)
            })
        }
        fScroll.addView(fRow)
        c3.addView(fScroll)
        root.addView(c3)
        root.addView(gap())

        // ======================================================
        // CARD 4: BACKUP & RESTORE
        // ======================================================
        val c4 = ThemeEngine.makeCard(ctx, tc)
        sectionHeader(c4, "backup", "set_backup_title", "set_backup_sub")
        c4.addView(gap(12f))

        // Storage Stats
        val buildingsCount = host.routes.map { it.building.trim() }.filter { it.isNotEmpty() }.toSet().size
        val storageBytes = host.db.computeStorageBytes()
        val statsRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(
            buildingsCount.toString() to Strings.t("stat_buildings", lang),
            host.routes.size.toString() to Strings.t("stat_routes", lang),
            Strings.formatBytesHuman(storageBytes) to Strings.t("stat_storage", lang)
        ).forEachIndexed { idx, (v, l) ->
            val box = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = ThemeEngine.roundedBg(tc.surfaceTonal, dpF(14f))
                setPadding(dp(8f), dp(10f), dp(8f), dp(10f))
                addView(TextView(ctx).apply {
                    text = v
                    setTextColor(tc.text)
                    textSize = 16.5f * tc.textScaleMul
                    setTypeface(typeface, Typeface.BOLD)
                })
                addView(TextView(ctx).apply {
                    text = l
                    setTextColor(tc.textMuted)
                    textSize = 11f * tc.textScaleMul
                    setTypeface(typeface, Typeface.BOLD)
                })
            }
            statsRow.addView(box, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx > 0) marginStart = dp(8f)
            })
        }
        c4.addView(statsRow)
        c4.addView(gap(12f))

        // 2x2 Backup & Restore Buttons
        val bRow1 = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        bRow1.addView(
            ThemeEngine.makePillButton(ctx, Strings.t("btn_backup_save", lang), tc.primary, tc.primaryFg, tc, 42f, iconName = "backup") { host.onBackupSave() },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        bRow1.addView(
            ThemeEngine.makePillButton(ctx, Strings.t("btn_backup_share", lang), tc.primarySoft, tc.primaryOnSoft, tc, 42f, iconName = "share") { host.onBackupShare() },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(8f) }
        )
        c4.addView(bRow1)
        c4.addView(gap(8f))

        val bRow2 = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        bRow2.addView(
            ThemeEngine.makePillButton(ctx, Strings.t("btn_restore", lang), tc.go, tc.goFg, tc, 42f, iconName = "restore") { host.onBackupRestorePick() },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        bRow2.addView(
            ThemeEngine.makePillButton(ctx, Strings.t("scan_qr_camera", lang), tc.surfaceTonal, tc.text, tc, 42f, iconName = "qr") { host.onScanQrCamera() },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(8f) }
        )
        c4.addView(bRow2)

        // Reset Demos & Clear All
        fun actionRow(titleKey: String, descKey: String, btnKey: String, danger: Boolean, onClick: () -> Unit) {
            c4.addView(View(ctx).apply {
                setBackgroundColor(tc.outline)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1f).coerceAtLeast(1)).apply {
                    topMargin = dp(12f); bottomMargin = dp(12f)
                }
            })
            val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
            col.addView(TextView(ctx).apply {
                text = Strings.t(titleKey, lang)
                setTextColor(if (danger) tc.danger else tc.text)
                textSize = 14f * tc.textScaleMul
                setTypeface(typeface, Typeface.BOLD)
            })
            col.addView(TextView(ctx).apply {
                text = Strings.t(descKey, lang)
                setTextColor(tc.textMuted)
                textSize = 12f * tc.textScaleMul
            })
            row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(10f) })
            row.addView(
                ThemeEngine.makePillButton(
                    ctx, Strings.t(btnKey, lang),
                    if (danger) Color.TRANSPARENT else tc.surfaceTonal,
                    if (danger) tc.danger else tc.text,
                    tc, 36f,
                    strokeColor = if (danger) tc.danger else 0,
                    onClick = onClick
                )
            )
            c4.addView(row)
        }

        val orphans = host.getOrphanStats()
        val orphanSummary = if (orphans.fileCount > 0) {
            if (lang == "ar") "${orphans.fileCount} ملف غير مستخدم (${Strings.formatBytesHuman(orphans.bytes)})"
            else "${orphans.fileCount} (${Strings.formatBytesHuman(orphans.bytes)})"
        } else {
            Strings.t("storage_clean", lang)
        }
        // Smart Media Cleaner Row
        run {
            c4.addView(View(ctx).apply {
                setBackgroundColor(tc.outline)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1f).coerceAtLeast(1)).apply {
                    topMargin = dp(12f); bottomMargin = dp(12f)
                }
            })
            val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
            col.addView(TextView(ctx).apply {
                text = Strings.t("btn_clean_media", lang)
                setTextColor(tc.text); textSize = 14f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
            })
            col.addView(TextView(ctx).apply {
                text = orphanSummary
                setTextColor(if (orphans.fileCount > 0) tc.primary else tc.textMuted)
                textSize = 12f * tc.textScaleMul
            })
            row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(10f) })
            row.addView(
                ThemeEngine.makePillButton(
                    ctx, Strings.t("clean_short", lang),
                    if (orphans.fileCount > 0) tc.primarySoft else tc.surfaceTonal,
                    if (orphans.fileCount > 0) tc.primaryOnSoft else tc.textMuted,
                    tc, 36f
                ) { host.onCleanUnusedMedia() }
            )
            c4.addView(row)
        }

        actionRow("btn_reset_demos", "btn_reset_demos_sub", "restore_short", false) { host.onResetDemos() }
        actionRow("btn_clear_all", "btn_clear_all_sub", "clear_short", true) { host.onClearAllRoutes() }
        root.addView(c4)
        root.addView(gap())

        // ======================================================
        // CARD 5: ABOUT WAY IN OUT (Dynamic Version + Updates + Source Code)
        // ======================================================
        val c5 = ThemeEngine.makeCard(ctx, tc)
        sectionHeader(c5, "info", "about_title", "about_sub")
        c5.addView(gap(12f))

        val (appVerName, appVerCode) = try {
            @Suppress("DEPRECATION")
            val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
            val vName = pi.versionName ?: "3.6.1"
            val vCode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                pi.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pi.versionCode.toLong()
            }
            vName to vCode
        } catch (_: Exception) {
            "3.6.1" to 17L
        }

        val aboutRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        aboutRow.addView(ImageView(ctx).apply {
            setImageResource(R.drawable.app_brand_icon)
            scaleType = ImageView.ScaleType.CENTER_CROP
        }, LinearLayout.LayoutParams(dp(48f), dp(48f)).apply { marginEnd = dp(12f) })
        val aboutCol = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val titleLine = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        titleLine.addView(TextView(ctx).apply {
            text = "Way In Out"
            setTextColor(tc.text)
            textSize = 16.5f * tc.textScaleMul
            setTypeface(typeface, Typeface.BOLD)
        })
        titleLine.addView(
            ThemeEngine.makeChip(ctx, "v$appVerName", tc.primarySoft, tc.primaryOnSoft, tc),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(8f) }
        )
        aboutCol.addView(titleLine)
        aboutCol.addView(TextView(ctx).apply {
            text = "${Strings.t("about_version_label", lang)}: v$appVerName ($appVerCode) · ${Strings.t("about_desc", lang)}"
            setTextColor(tc.textMuted)
            textSize = 12f * tc.textScaleMul
            setPadding(0, dp(3f), 0, 0)
        })
        aboutRow.addView(aboutCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        c5.addView(aboutRow)

        fun aboutLinkRow(iconName: String, titleKey: String, subText: String, accentBg: Int, accentFg: Int, url: String) {
            c5.addView(View(ctx).apply {
                setBackgroundColor(tc.outline)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1f).coerceAtLeast(1)).apply {
                    topMargin = dp(12f); bottomMargin = dp(10f)
                }
            })
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                setOnClickListener { host.onOpenExternalUrl(url) }
            }
            val ico = LinearLayout(ctx).apply {
                gravity = Gravity.CENTER
                background = ThemeEngine.roundedBg(accentBg, dpF(10f))
                addView(ImageView(ctx).apply { setImageDrawable(AppIcons.create(ctx, iconName, accentFg, 17f)) })
            }
            row.addView(ico, LinearLayout.LayoutParams(dp(34f), dp(34f)).apply { marginEnd = dp(10f) })
            val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
            col.addView(TextView(ctx).apply {
                text = Strings.t(titleKey, lang)
                setTextColor(tc.text)
                textSize = 14f * tc.textScaleMul
                setTypeface(typeface, Typeface.BOLD)
            })
            col.addView(TextView(ctx).apply {
                text = subText
                setTextColor(tc.textMuted)
                textSize = 12f * tc.textScaleMul
                maxLines = 1
            })
            row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8f) })
            row.addView(
                ThemeEngine.makePillButton(ctx, Strings.t("about_open_btn", lang), accentBg, accentFg, tc, 34f) {
                    host.onOpenExternalUrl(url)
                }
            )
            c5.addView(row)
        }

        aboutLinkRow(
            "update",
            "about_check_updates",
            "v$appVerName · ${Strings.t("about_check_updates_sub", lang)}",
            tc.primarySoft,
            tc.primaryOnSoft,
            "https://github.com/ammarmohammed79/way-in-out/releases/latest"
        )
        aboutLinkRow(
            "code",
            "about_source_code",
            Strings.t("about_source_code_sub", lang),
            tc.goSoft,
            tc.goOnSoft,
            "https://github.com/ammarmohammed79/way-in-out"
        )

        root.addView(c5)

        return scroll
    }
}
