package com.wayinout.app

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

object Dialogs {

    private fun createBottomSheet(ctx: Context, tc: ThemeColors, lang: String, title: String, buildBody: (LinearLayout, Dialog) -> Unit): Dialog {
        val dlg = Dialog(ctx)
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val dp = { v: Float -> ThemeEngine.dp(ctx, v) }
        val dpF = { v: Float -> ThemeEngine.dpF(ctx, v) }

        val outer = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = if (Strings.isRtl(lang)) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            background = ThemeEngine.roundedBg(tc.surface, dpF(26f), tc.outline, dp(1f).coerceAtLeast(1))
            setPadding(dp(18f), dp(10f), dp(18f), dp(20f))
        }
        // Sheet Handle
        outer.addView(View(ctx).apply {
            background = ThemeEngine.roundedBg(tc.outlineStrong, dpF(99f))
        }, LinearLayout.LayoutParams(dp(38f), dp(4f)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(10f)
        })
        // Header
        val head = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(TextView(ctx).apply {
            text = title
            setTextColor(tc.text)
            textSize = 17f * tc.textScaleMul
            setTypeface(typeface, Typeface.BOLD)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(TextView(ctx).apply {
            text = "✕"
            setTextColor(tc.textMuted)
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(dp(10f), dp(4f), dp(10f), dp(4f))
            setOnClickListener { dlg.dismiss() }
        })
        outer.addView(head, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(14f)
        })

        val scroll = ScrollView(ctx).apply { isVerticalScrollBarEnabled = false }
        val body = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(body)
        outer.addView(scroll)

        buildBody(body, dlg)

        dlg.setContentView(outer)
        dlg.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.BOTTOM)
            attributes = attributes.apply {
                y = dp(8f)
            }
        }
        dlg.show()
        return dlg
    }

    fun makeInput(ctx: Context, tc: ThemeColors, hint: String, initial: String = "", inputType: Int = InputType.TYPE_CLASS_TEXT): EditText =
        EditText(ctx).apply {
            this.hint = hint
            setText(initial)
            setTextColor(tc.text)
            setHintTextColor(tc.textMuted)
            textSize = 14f * tc.textScaleMul
            this.inputType = inputType
            background = ThemeEngine.roundedBg(tc.surfaceTonal, ThemeEngine.dpF(ctx, 14f))
            val p = ThemeEngine.dp(ctx, 13f)
            setPadding(p, p, p, p)
        }

    fun showConfirm(ctx: Context, tc: ThemeColors, lang: String, title: String, message: String, danger: Boolean = true, onOk: () -> Unit) {
        createBottomSheet(ctx, tc, lang, title) { body, dlg ->
            val dp = { v: Float -> ThemeEngine.dp(ctx, v) }
            body.addView(TextView(ctx).apply {
                text = message
                setTextColor(tc.textMuted)
                textSize = 13.5f * tc.textScaleMul
                setPadding(0, 0, 0, dp(16f))
            })
            val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(
                ThemeEngine.makePillButton(ctx, Strings.t("cancel", lang), tc.surfaceTonal, tc.text, tc, 44f) { dlg.dismiss() },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            )
            row.addView(
                ThemeEngine.makePillButton(ctx, Strings.t("confirm", lang), if (danger) tc.danger else tc.primary, Color.WHITE, tc, 44f) {
                    dlg.dismiss()
                    onOk()
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(10f) }
            )
            body.addView(row)
        }
    }

    data class ActionItem(val label: String, val danger: Boolean = false, val onClick: () -> Unit)

    fun showActionSheet(ctx: Context, tc: ThemeColors, lang: String, title: String, items: List<ActionItem>) {
        createBottomSheet(ctx, tc, lang, title) { body, dlg ->
            val dp = { v: Float -> ThemeEngine.dp(ctx, v) }
            val dpF = { v: Float -> ThemeEngine.dpF(ctx, v) }
            items.forEach { item ->
                val btn = TextView(ctx).apply {
                    text = item.label
                    setTextColor(if (item.danger) tc.danger else tc.text)
                    textSize = 14.5f * tc.textScaleMul
                    setTypeface(typeface, Typeface.BOLD)
                    background = ThemeEngine.rippleBg(Color.TRANSPARENT, dpF(14f), if (tc.isDark) 0x22FFFFFF else 0x16000000)
                    setPadding(dp(12f), dp(13f), dp(12f), dp(13f))
                    setOnClickListener {
                        dlg.dismiss()
                        item.onClick()
                    }
                }
                body.addView(btn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            }
        }
    }

    fun showRoutePicker(ctx: Context, tc: ThemeColors, lang: String, routes: List<BuildingRoute>, selectedId: String?, onPick: (BuildingRoute) -> Unit) {
        createBottomSheet(ctx, tc, lang, Strings.t("switch_route", lang)) { body, dlg ->
            val dp = { v: Float -> ThemeEngine.dp(ctx, v) }
            val dpF = { v: Float -> ThemeEngine.dpF(ctx, v) }
            routes.forEach { r ->
                val active = r.id == selectedId
                val row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = ThemeEngine.roundedBg(if (active) tc.primarySoft else Color.TRANSPARENT, dpF(14f))
                    setPadding(dp(12f), dp(11f), dp(12f), dp(11f))
                    setOnClickListener { dlg.dismiss(); onPick(r) }
                }
                val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
                col.addView(TextView(ctx).apply {
                    text = r.destination
                    setTextColor(if (active) tc.primaryOnSoft else tc.text)
                    textSize = 14f * tc.textScaleMul
                    setTypeface(typeface, Typeface.BOLD)
                })
                col.addView(TextView(ctx).apply {
                    text = "${r.building} · ${Strings.formatFloorShort(r.startFloor, lang)} → ${Strings.formatFloorShort(r.endFloor(), lang)}"
                    setTextColor(if (active) tc.primaryOnSoft else tc.textMuted)
                    textSize = 12f * tc.textScaleMul
                })
                row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                if (active) {
                    row.addView(TextView(ctx).apply {
                        text = "✓"
                        setTextColor(tc.primaryOnSoft)
                        textSize = 16f
                        setTypeface(typeface, Typeface.BOLD)
                    })
                }
                body.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(4f)
                })
            }
        }
    }

    fun showQrShare(ctx: Context, tc: ThemeColors, lang: String, route: BuildingRoute, onShareCode: (String) -> Unit) {
        val code = RouteEngine.encodeShareCode(route)
        createBottomSheet(ctx, tc, lang, Strings.t("share_qr", lang)) { body, dlg ->
            val dp = { v: Float -> ThemeEngine.dp(ctx, v) }
            val dpF = { v: Float -> ThemeEngine.dpF(ctx, v) }
            body.addView(TextView(ctx).apply {
                text = "${route.building} — ${route.destination}"
                setTextColor(tc.textMuted)
                textSize = 13f * tc.textScaleMul
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, dp(12f))
            })
            val bmp = QrCodeEngine.toBitmap(code, dp(230f))
            if (bmp != null) {
                val frame = LinearLayout(ctx).apply {
                    gravity = Gravity.CENTER
                    background = ThemeEngine.roundedBg(Color.WHITE, dpF(18f), tc.outline, dp(1f))
                    setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
                    addView(ImageView(ctx).apply { setImageBitmap(bmp) }, LinearLayout.LayoutParams(dp(220f), dp(220f)))
                }
                body.addView(frame, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                    bottomMargin = dp(14f)
                })
            } else {
                body.addView(TextView(ctx).apply {
                    text = if (lang == "ar") "المسار طويل لرمز QR — استخدم زر مشاركة رمز المسار بالأسفل." else "Route is long for QR — use Share Route Code below."
                    setTextColor(tc.textMuted)
                    gravity = Gravity.CENTER
                    setPadding(dp(12f), dp(18f), dp(12f), dp(18f))
                })
            }
            body.addView(ThemeEngine.makePillButton(ctx, Strings.t("copy_route_code", lang), tc.primary, tc.primaryFg, tc, 46f, iconName = "share") {
                dlg.dismiss()
                onShareCode(code)
            })
        }
    }

    fun showImportCode(
        ctx: Context,
        tc: ThemeColors,
        lang: String,
        onScanCamera: (() -> Unit)? = null,
        onImport: (String) -> Unit
    ) {
        createBottomSheet(ctx, tc, lang, Strings.t("import_code_title", lang)) { body, dlg ->
            val dp = { v: Float -> ThemeEngine.dp(ctx, v) }
            if (onScanCamera != null) {
                body.addView(
                    ThemeEngine.makePillButton(ctx, Strings.t("scan_qr_camera", lang), tc.go, tc.goFg, tc, 46f, iconName = "qr") {
                        dlg.dismiss()
                        onScanCamera()
                    },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(12f)
                    }
                )
            }
            body.addView(TextView(ctx).apply {
                text = Strings.t("import_code_desc", lang)
                setTextColor(tc.textMuted)
                textSize = 13f * tc.textScaleMul
                setPadding(0, 0, 0, dp(10f))
            })
            val inp = makeInput(ctx, tc, "WIO1:...", "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE).apply {
                minLines = 3
                gravity = Gravity.TOP
            }
            body.addView(inp, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(14f)
            })
            body.addView(ThemeEngine.makePillButton(ctx, Strings.t("import_btn", lang), tc.primary, tc.primaryFg, tc, 46f) {
                val code = inp.text.toString().trim()
                dlg.dismiss()
                onImport(code)
            })
        }
    }

    fun showFinishRoute(
        ctx: Context,
        tc: ThemeColors,
        lang: String,
        initialDest: String,
        initialCategory: String = "general",
        initialNote: String = "",
        onSave: (dest: String, category: String, routeNote: String) -> Unit
    ) {
        var selectedCat = if (initialCategory in BuildingRoute.CATEGORIES) initialCategory else "general"
        createBottomSheet(ctx, tc, lang, Strings.t("save_dest_title", lang)) { body, dlg ->
            val dp = { v: Float -> ThemeEngine.dp(ctx, v) }
            val dpF = { v: Float -> ThemeEngine.dpF(ctx, v) }
            body.addView(TextView(ctx).apply {
                text = Strings.t("save_dest_sub", lang)
                setTextColor(tc.textMuted)
                textSize = 13f * tc.textScaleMul
                setPadding(0, 0, 0, dp(10f))
            })
            val inp = makeInput(ctx, tc, if (lang == "ar") "مثال: عيادة العيون — غرفة 304" else "e.g. Room 304, Eye Clinic", initialDest)
            body.addView(inp, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10f)
            })

            body.addView(TextView(ctx).apply {
                text = Strings.t("category_label", lang)
                setTextColor(tc.textMuted); textSize = 12f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
                setPadding(dp(2f), dp(4f), dp(2f), dp(6f))
            })
            val catRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            fun renderCats() {
                catRow.removeAllViews()
                BuildingRoute.CATEGORIES.forEach { cat ->
                    val act = selectedCat == cat
                    catRow.addView(TextView(ctx).apply {
                        text = Strings.categoryLabel(cat, lang)
                        setTextColor(if (act) tc.primaryFg else tc.textMuted)
                        textSize = 12.5f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
                        background = ThemeEngine.roundedBg(if (act) tc.primary else tc.surfaceTonal, dpF(99f))
                        setPadding(dp(13f), dp(7f), dp(13f), dp(7f))
                        setOnClickListener { selectedCat = cat; renderCats() }
                    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6f) })
                }
            }
            renderCats()
            body.addView(
                HorizontalScrollView(ctx).apply { isHorizontalScrollBarEnabled = false; addView(catRow) },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12f) }
            )

            // Post-route Add Note field
            body.addView(TextView(ctx).apply {
                text = Strings.t("route_note_label", lang)
                setTextColor(tc.textMuted); textSize = 12f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
                setPadding(dp(2f), dp(2f), dp(2f), dp(6f))
            })
            val noteInp = makeInput(
                ctx, tc, Strings.t("route_note_ph", lang), initialNote,
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            ).apply {
                minLines = 2
                maxLines = 4
                gravity = Gravity.TOP
            }
            body.addView(noteInp, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(16f)
            })

            body.addView(ThemeEngine.makePillButton(ctx, Strings.t("save_open_exit", lang), tc.primary, tc.primaryFg, tc, 52f, iconName = "check") {
                val dest = inp.text.toString().trim()
                if (dest.isNotEmpty()) {
                    dlg.dismiss()
                    onSave(dest, selectedCat, noteInp.text.toString().trim())
                }
            })
        }
    }

    fun showRouteNoteDialog(
        ctx: Context,
        tc: ThemeColors,
        lang: String,
        route: BuildingRoute,
        onSave: (String) -> Unit
    ) {
        val title = if (route.routeNote.isBlank()) Strings.t("add_note", lang) else Strings.t("edit_route_note", lang)
        createBottomSheet(ctx, tc, lang, title) { body, dlg ->
            val dp = { v: Float -> ThemeEngine.dp(ctx, v) }
            body.addView(TextView(ctx).apply {
                text = "${route.building} · ${route.destination}"
                setTextColor(tc.textMuted)
                textSize = 13f * tc.textScaleMul
                setPadding(0, 0, 0, dp(10f))
            })
            val inp = makeInput(
                ctx, tc, Strings.t("route_note_ph", lang), route.routeNote,
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            ).apply {
                minLines = 3
                maxLines = 6
                gravity = Gravity.TOP
            }
            body.addView(inp, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(14f)
            })
            val btnRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            if (route.routeNote.isNotBlank()) {
                btnRow.addView(
                    ThemeEngine.makePillButton(ctx, Strings.t("clear_short", lang), Color.TRANSPARENT, tc.danger, tc, 48f, strokeColor = tc.danger) {
                        dlg.dismiss()
                        onSave("")
                    },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8f) }
                )
            }
            btnRow.addView(
                ThemeEngine.makePillButton(ctx, Strings.t("save", lang), tc.primary, tc.primaryFg, tc, 48f, iconName = "check") {
                    dlg.dismiss()
                    onSave(inp.text.toString().trim())
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
            body.addView(btnRow)
        }
    }

    fun showTourCompleted(
        ctx: Context,
        tc: ThemeColors,
        lang: String,
        route: BuildingRoute,
        mode: String,
        stepsWalked: Int,
        onAddNote: () -> Unit,
        onSwitchToExit: () -> Unit,
        onOpenSaved: () -> Unit,
        onRestart: () -> Unit
    ) {
        val title = Strings.t(if (mode == "go") "tour_done_go_title" else "tour_done_exit_title", lang)
        createBottomSheet(ctx, tc, lang, title) { body, dlg ->
            val dp = { v: Float -> ThemeEngine.dp(ctx, v) }
            val dpF = { v: Float -> ThemeEngine.dpF(ctx, v) }

            val hero = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(0, dp(4f), 0, dp(12f))
            }
            val badge = FrameLayout(ctx).apply {
                background = ThemeEngine.makeExpressiveShapeBg(ctx, "scallop", tc.okSoft)
                addView(ImageView(ctx).apply {
                    setImageDrawable(AppIcons.create(ctx, "check", tc.okOnSoft, 34f))
                }, FrameLayout.LayoutParams(dp(34f), dp(34f), Gravity.CENTER))
                ThemeEngine.animateSpringPop(this)
            }
            hero.addView(badge, LinearLayout.LayoutParams(dp(68f), dp(68f)).apply { bottomMargin = dp(12f) })
            hero.addView(TextView(ctx).apply {
                text = "${route.building} — ${route.destination}"
                setTextColor(tc.text)
                textSize = 16f * tc.textScaleMul
                setTypeface(typeface, Typeface.BOLD)
                gravity = Gravity.CENTER
            })
            val stats = buildString {
                if (stepsWalked > 0) append("$stepsWalked ${Strings.t("steps_word", lang)} · ")
                append(Strings.t("tour_done_sub", lang))
            }
            hero.addView(TextView(ctx).apply {
                text = stats
                setTextColor(tc.textMuted)
                textSize = 13f * tc.textScaleMul
                gravity = Gravity.CENTER
                setPadding(dp(8f), dp(6f), dp(8f), 0)
            })
            if (route.routeNote.isNotBlank()) {
                val noteBox = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = ThemeEngine.roundedBg(tc.primarySoft, dpF(14f))
                    setPadding(dp(12f), dp(8f), dp(12f), dp(8f))
                }
                noteBox.addView(ImageView(ctx).apply {
                    setImageDrawable(AppIcons.create(ctx, "note", tc.primaryOnSoft, 16f))
                }, LinearLayout.LayoutParams(dp(16f), dp(16f)).apply { marginEnd = dp(8f) })
                noteBox.addView(TextView(ctx).apply {
                    text = route.routeNote
                    setTextColor(tc.primaryOnSoft)
                    textSize = 12.5f * tc.textScaleMul
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                hero.addView(noteBox, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10f) })
            }
            body.addView(hero)

            // Primary Post-Tour Action: Add / Edit Note (M3 Outlined note icon)
            val noteLabel = if (route.routeNote.isBlank()) Strings.t("add_note", lang) else Strings.t("edit_route_note", lang)
            body.addView(
                ThemeEngine.makePillButton(ctx, noteLabel, tc.primary, tc.primaryFg, tc, 52f, iconName = "note") {
                    dlg.dismiss()
                    onAddNote()
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10f) }
            )

            // Secondary Row: Switch to Exit (if Go mode) or Saved Library + Restart
            val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            if (mode == "go") {
                row.addView(
                    ThemeEngine.makePillButton(ctx, Strings.t("switch_to_exit_btn", lang), tc.goSoft, tc.goOnSoft, tc, 44f) {
                        dlg.dismiss()
                        onSwitchToExit()
                    },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                )
                row.addView(
                    ThemeEngine.makePillButton(ctx, Strings.t("back_to_saved_btn", lang), tc.surfaceTonal, tc.text, tc, 44f) {
                        dlg.dismiss()
                        onOpenSaved()
                    },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(8f) }
                )
            } else {
                row.addView(
                    ThemeEngine.makePillButton(ctx, Strings.t("back_to_saved_btn", lang), tc.surfaceTonal, tc.text, tc, 44f) {
                        dlg.dismiss()
                        onOpenSaved()
                    },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                )
                row.addView(
                    ThemeEngine.makePillButton(ctx, Strings.t("restart_tour_btn", lang), tc.surfaceTonal, tc.textMuted, tc, 44f) {
                        dlg.dismiss()
                        onRestart()
                    },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(8f) }
                )
            }
            body.addView(row)
        }
    }

    fun showWhereAmI(
        ctx: Context,
        tc: ThemeColors,
        lang: String,
        guided: List<GuidedStep>,
        currentIdx: Int,
        onJump: (Int) -> Unit
    ) {
        createBottomSheet(ctx, tc, lang, Strings.t("where_am_i", lang)) { body, dlg ->
            val dp = { v: Float -> ThemeEngine.dp(ctx, v) }
            val dpF = { v: Float -> ThemeEngine.dpF(ctx, v) }
            body.addView(TextView(ctx).apply {
                text = Strings.t("where_am_i_sub", lang)
                setTextColor(tc.textMuted); textSize = 13f * tc.textScaleMul
                setPadding(0, 0, 0, dp(10f))
            })
            guided.forEachIndexed { idx, st ->
                val isCur = idx == currentIdx
                val row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    background = ThemeEngine.roundedBg(if (isCur) tc.primarySoft else tc.surfaceTonal, dpF(14f))
                    setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
                    setOnClickListener { dlg.dismiss(); onJump(idx) }
                }
                row.addView(ThemeEngine.makeChip(ctx, Strings.formatFloorShort(st.floor, lang), if (isCur) tc.primary else tc.surface, if (isCur) tc.primaryFg else tc.text, tc),
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(10f) })
                val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
                col.addView(TextView(ctx).apply {
                    text = "${idx + 1}. ${st.title}"
                    setTextColor(if (isCur) tc.primaryOnSoft else tc.text); textSize = 13.5f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD); maxLines = 1
                })
                if (st.detail.isNotEmpty()) {
                    col.addView(TextView(ctx).apply {
                        text = st.detail; setTextColor(tc.textMuted); textSize = 12f * tc.textScaleMul; maxLines = 1
                    })
                }
                row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                if (!st.photoPath.isNullOrEmpty()) {
                    row.addView(ImageView(ctx).apply {
                        setImageDrawable(AppIcons.create(ctx, "camera", if (isCur) tc.primaryOnSoft else tc.textMuted, 16f))
                    }, LinearLayout.LayoutParams(dp(16f), dp(16f)).apply { marginStart = dp(8f) })
                }
                body.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6f) })
            }
        }
    }

    fun showPhotoLightbox(ctx: Context, tc: ThemeColors, lang: String, photoPath: String, caption: String, media: MediaHelper) {
        val bmp = media.loadBitmap(photoPath, 1024) ?: return
        createBottomSheet(ctx, tc, lang, caption) { body, _ ->
            val dp = { v: Float -> ThemeEngine.dp(ctx, v) }
            val iv = ImageView(ctx).apply {
                setImageBitmap(bmp)
                adjustViewBounds = true
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            body.addView(iv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(340f)))
        }
    }

    fun showRestoreOptions(
        ctx: Context,
        tc: ThemeColors,
        lang: String,
        parsed: RouteDatabase.ParsedBackup,
        onExecute: (replace: Boolean, includePrefs: Boolean) -> Unit
    ) {
        val hasSettings = parsed.prefsJson != null || parsed.lang != null
        var includePrefs = hasSettings
        createBottomSheet(ctx, tc, lang, Strings.t("restore_sheet_title", lang)) { body, dlg ->
            val dp = { v: Float -> ThemeEngine.dp(ctx, v) }
            val ar = lang == "ar"
            body.addView(TextView(ctx).apply {
                text = if (ar) {
                    "تم العثور على ${parsed.routes.size} مسار${if (hasSettings) " + إعدادات وثيم التطبيق" else ""} داخل ملف النسخة الاحتياطية. كيف تريد استعادتها؟"
                } else {
                    "Found ${parsed.routes.size} route(s)${if (hasSettings) " + app settings & theme" else ""} in this backup file. How would you like to restore?"
                }
                setTextColor(tc.textMuted)
                textSize = 13.5f * tc.textScaleMul
                setPadding(0, 0, 0, dp(12f))
            })

            if (hasSettings) {
                val swRow = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(4f), 0, dp(14f))
                }
                val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
                col.addView(TextView(ctx).apply {
                    text = Strings.t("restore_include_settings", lang)
                    setTextColor(tc.text); textSize = 14f * tc.textScaleMul; setTypeface(typeface, Typeface.BOLD)
                })
                col.addView(TextView(ctx).apply {
                    text = Strings.t("restore_include_settings_sub", lang)
                    setTextColor(tc.textMuted); textSize = 12f * tc.textScaleMul
                })
                swRow.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(10f) })
                lateinit var holder: LinearLayout
                holder = LinearLayout(ctx).apply {
                    fun redraw() {
                        removeAllViews()
                        addView(ThemeEngine.makeM3Switch(ctx, includePrefs, tc) {
                            includePrefs = !includePrefs
                            redraw()
                        })
                    }
                    redraw()
                }
                swRow.addView(holder)
                body.addView(swRow)
            }

            body.addView(ThemeEngine.makePillButton(ctx, Strings.t("restore_merge", lang), tc.primary, tc.primaryFg, tc, 46f) {
                dlg.dismiss()
                onExecute(false, includePrefs)
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8f) })

            body.addView(ThemeEngine.makePillButton(ctx, Strings.t("restore_replace", lang), Color.TRANSPARENT, tc.danger, tc, 46f, strokeColor = tc.danger) {
                dlg.dismiss()
                onExecute(true, includePrefs)
            })
        }
    }

    /**
     * Quick Car Parking Bottom Sheet with pillar photo capture and level picker.
     */
    class ParkingSheetController(
        private val ctx: Context,
        private val tc: ThemeColors,
        private val lang: String,
        private val media: MediaHelper,
        private val onTakePhoto: () -> Unit,
        private val onStartFromCar: (building: String, floor: Int, bay: String, photoPath: String?) -> Unit
    ) {
        var floor: Int = -1
        var photoPath: String? = null
        private var photoPreview: ImageView? = null
        private var dialog: Dialog? = null

        fun show() {
            dialog = createBottomSheet(ctx, tc, lang, Strings.t("park_sheet_title", lang)) { body, dlg ->
                val dp = { v: Float -> ThemeEngine.dp(ctx, v) }
                val dpF = { v: Float -> ThemeEngine.dpF(ctx, v) }
                val bInp = makeInput(ctx, tc, if (lang == "ar") "مثال: مرآب المول المركزي" else "e.g. City Mall Garage")
                body.addView(label(Strings.t("building_name", lang)))
                body.addView(bInp)

                body.addView(label(Strings.t("park_floor", lang)))
                val floorRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
                fun renderFloors() {
                    floorRow.removeAllViews()
                    listOf(-3, -2, -1, 0, 1, 2, 3).forEach { f ->
                        val active = floor == f
                        val pill = TextView(ctx).apply {
                            text = Strings.formatFloorShort(f, lang)
                            setTextColor(if (active) tc.primaryFg else tc.textMuted)
                            textSize = 12.5f * tc.textScaleMul
                            setTypeface(typeface, Typeface.BOLD)
                            background = ThemeEngine.roundedBg(if (active) tc.primary else tc.surfaceTonal, dpF(99f))
                            setPadding(dp(14f), dp(7f), dp(14f), dp(7f))
                            setOnClickListener { floor = f; renderFloors() }
                        }
                        floorRow.addView(pill, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6f) })
                    }
                }
                renderFloors()
                body.addView(HorizontalScrollView(ctx).apply { isHorizontalScrollBarEnabled = false; addView(floorRow) })

                body.addView(label(Strings.t("park_bay", lang)))
                val bayInp = makeInput(ctx, tc, if (lang == "ar") "مثال: منطقة B · عمود 14" else "e.g. Zone B · Pillar 14")
                body.addView(bayInp)

                val photoRow = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(12f), 0, dp(14f))
                }
                photoRow.addView(
                    ThemeEngine.makePillButton(ctx, Strings.t("snap_pillar", lang), tc.primarySoft, tc.primaryOnSoft, tc, 42f, iconName = "camera") { onTakePhoto() },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                )
                val prev = ImageView(ctx).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    visibility = View.GONE
                }
                photoPreview = prev
                photoRow.addView(prev, LinearLayout.LayoutParams(dp(44f), dp(44f)).apply { marginStart = dp(10f) })
                body.addView(photoRow)

                body.addView(ThemeEngine.makePillButton(ctx, Strings.t("park_start_cta", lang), tc.go, tc.goFg, tc, 48f) {
                    val bName = bInp.text.toString().trim().ifEmpty { if (lang == "ar") "موقف السيارات" else "Parking Garage" }
                    val bay = bayInp.text.toString().trim().ifEmpty { if (lang == "ar") "موقف سيارتي" else "My Parked Car" }
                    dlg.dismiss()
                    onStartFromCar(bName, floor, bay, photoPath)
                })
            }
        }

        fun onPhotoCaptured(path: String) {
            photoPath = path
            media.loadBitmap(path, 256)?.let { bmp ->
                photoPreview?.setImageBitmap(bmp)
                photoPreview?.visibility = View.VISIBLE
            }
        }

        private fun label(txt: String) = TextView(ctx).apply {
            text = txt
            setTextColor(tc.textMuted)
            textSize = 12f * tc.textScaleMul
            setTypeface(typeface, Typeface.BOLD)
            setPadding(ThemeEngine.dp(ctx, 2f), ThemeEngine.dp(ctx, 10f), ThemeEngine.dp(ctx, 2f), ThemeEngine.dp(ctx, 5f))
        }
    }

    /**
     * Full Step Composer Bottom Sheet supporting both Add & Edit Mode,
     * Voice Note Audio + Arabic/English Speech-to-Text (BOTH saved!),
     * Instant/Quick Camera + Gallery, Destination Floor / Length / Side, and Steps count.
     */
    class StepComposerController(
        private val ctx: Context,
        private val tc: ThemeColors,
        private val lang: String,
        private val action: StepAction,
        private val currentFloor: Int,
        private val initialSteps: Int,
        private val presetToFloor: Int?,
        private val initialStep: RouteStep? = null,
        private val getSttIsArabic: () -> Boolean,
        private val onToggleSttLang: () -> Unit,
        private val media: MediaHelper,
        private val onToggleVoiceRecord: () -> Unit,
        private val onSpeechToText: () -> Unit,
        private val onQuickCamera: () -> Unit,
        private val onPickGallery: () -> Unit,
        private val onConfirm: (toFloor: Int, dist: String, side: String, note: String, stepsCount: Int, photoPath: String?, audioPath: String?) -> Unit
    ) {
        var toFloor: Int = initialStep?.toFloor ?: presetToFloor ?: if (currentFloor == 0) 1 else if (currentFloor > 0) currentFloor + 1 else 0
        var dist: String = initialStep?.dist ?: "medium"
        var side: String = initialStep?.side ?: "right"
        var photoPath: String? = initialStep?.photoPath
        var audioPath: String? = initialStep?.audioPath

        private var noteInput: EditText? = null
        private var voiceBtnContainer: LinearLayout? = null
        private var audioPreviewContainer: LinearLayout? = null
        private var photoPreviewContainer: LinearLayout? = null
        private var dialog: Dialog? = null

        fun show() {
            val sheetTitle = if (initialStep != null) {
                "${Strings.t("edit_step", lang)} · ${Strings.actionLabel(action.id, lang)}"
            } else {
                Strings.actionLabel(action.id, lang)
            }
            dialog = createBottomSheet(ctx, tc, lang, sheetTitle) { body, dlg ->
                val dp = { v: Float -> ThemeEngine.dp(ctx, v) }
                val dpF = { v: Float -> ThemeEngine.dpF(ctx, v) }

                fun lbl(txt: String) = TextView(ctx).apply {
                    text = txt
                    setTextColor(tc.textMuted)
                    textSize = 12f * tc.textScaleMul
                    setTypeface(typeface, Typeface.BOLD)
                    setPadding(dp(2f), dp(10f), dp(2f), dp(5f))
                }

                // 1. Vertical destination floor picker
                if (action.isVertical) {
                    body.addView(lbl(Strings.t("dest_floor", lang)))
                    val fGrid = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
                    fun renderFloors() {
                        fGrid.removeAllViews()
                        val opts = RouteEngine.FLOOR_OPTIONS.filter { it != currentFloor }.take(15)
                        opts.chunked(5).forEachIndexed { rIdx, rowVals ->
                            val r = LinearLayout(ctx).apply {
                                orientation = LinearLayout.HORIZONTAL
                                if (rIdx > 0) setPadding(0, dp(6f), 0, 0)
                            }
                            rowVals.forEachIndexed { cIdx, f ->
                                val active = toFloor == f
                                val chip = TextView(ctx).apply {
                                    text = Strings.formatFloorShort(f, lang)
                                    gravity = Gravity.CENTER
                                    setTextColor(if (active) tc.primaryFg else tc.text)
                                    textSize = 13f * tc.textScaleMul
                                    setTypeface(typeface, Typeface.BOLD)
                                    background = ThemeEngine.roundedBg(if (active) tc.primary else tc.surfaceTonal, dpF(12f))
                                    setPadding(dp(4f), dp(9f), dp(4f), dp(9f))
                                    setOnClickListener { toFloor = f; renderFloors() }
                                }
                                r.addView(chip, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                                    if (cIdx > 0) marginStart = dp(6f)
                                })
                            }
                            fGrid.addView(r)
                        }
                    }
                    renderFloors()
                    body.addView(fGrid)
                }

                // 2. Approximate length (straight / bridge)
                if (action.hasLength) {
                    body.addView(lbl(Strings.t("approx_length", lang)))
                    val dRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
                    fun renderDist() {
                        dRow.removeAllViews()
                        listOf("short" to "dist_short", "medium" to "dist_medium", "long" to "dist_long").forEachIndexed { idx, (id, key) ->
                            val active = dist == id
                            val chip = TextView(ctx).apply {
                                text = Strings.t(key, lang)
                                gravity = Gravity.CENTER
                                setTextColor(if (active) tc.primaryFg else tc.text)
                                textSize = 13f * tc.textScaleMul
                                setTypeface(typeface, Typeface.BOLD)
                                background = ThemeEngine.roundedBg(if (active) tc.primary else tc.surfaceTonal, dpF(12f))
                                setPadding(dp(6f), dp(9f), dp(6f), dp(9f))
                                setOnClickListener { dist = id; renderDist() }
                            }
                            dRow.addView(chip, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                                if (idx > 0) marginStart = dp(8f)
                            })
                        }
                    }
                    renderDist()
                    body.addView(dRow)
                }

                // 3. Side picker (landmark / intersection)
                if (action.hasSide) {
                    val sideTitle = if (lang == "ar") {
                        if (action == StepAction.INTERSECTION) "الفرع المختار (يُعكس تلقائياً عند الخروج)" else "جهة المعلم (تُعكس تلقائياً عند الخروج)"
                    } else {
                        if (action == StepAction.INTERSECTION) "Branch Taken (auto-mirrored on exit)" else "Landmark Side (auto-mirrored on exit)"
                    }
                    body.addView(lbl(sideTitle))
                    val sRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
                    fun renderSide() {
                        sRow.removeAllViews()
                        listOf("left" to "side_left", "front" to "side_front", "right" to "side_right").forEachIndexed { idx, (id, key) ->
                            val active = side == id
                            val chip = TextView(ctx).apply {
                                text = Strings.t(key, lang)
                                gravity = Gravity.CENTER
                                setTextColor(if (active) tc.primaryFg else tc.text)
                                textSize = 13f * tc.textScaleMul
                                setTypeface(typeface, Typeface.BOLD)
                                background = ThemeEngine.roundedBg(if (active) tc.primary else tc.surfaceTonal, dpF(12f))
                                setPadding(dp(6f), dp(9f), dp(6f), dp(9f))
                                setOnClickListener { side = id; renderSide() }
                            }
                            sRow.addView(chip, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                                if (idx > 0) marginStart = dp(8f)
                            })
                        }
                    }
                    renderSide()
                    body.addView(sRow)
                }

                // 4. Note + Steps Count row
                val noteStepsRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
                val noteCol = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
                noteCol.addView(lbl(Strings.t("short_note", lang)))
                val nInp = makeInput(ctx, tc, if (lang == "ar") "مثال: باب زجاجي، صيدلية..." else "e.g. Glass door, Zone B...", initialStep?.note ?: "")
                noteInput = nInp
                noteCol.addView(nInp)
                noteStepsRow.addView(noteCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

                val stCol = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
                stCol.addView(lbl(Strings.t("steps_word", lang)))
                val startSteps = initialStep?.stepsCount ?: initialSteps
                val stInp = makeInput(ctx, tc, "0", if (startSteps > 0) startSteps.toString() else "", InputType.TYPE_CLASS_NUMBER).apply {
                    gravity = Gravity.CENTER
                    setTypeface(typeface, Typeface.BOLD)
                }
                stCol.addView(stInp)
                noteStepsRow.addView(stCol, LinearLayout.LayoutParams(dp(86f), LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(8f) })
                body.addView(noteStepsRow)

                // 5. Dual Voice Row (Record Voice Audio + AR/EN Speech-to-Text — BOTH SAVED!)
                val vRow = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(12f), 0, 0)
                }
                voiceBtnContainer = vRow
                renderVoiceRow()
                body.addView(vRow)

                val aPrev = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(8f), 0, 0)
                }
                audioPreviewContainer = aPrev
                renderAudioPreview()
                body.addView(aPrev)

                // 6. Quick Camera + Gallery + Preview
                val pRow = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(10f), 0, dp(14f))
                }
                pRow.addView(
                    ThemeEngine.makePillButton(ctx, Strings.t("quick_camera", lang), tc.primarySoft, tc.primaryOnSoft, tc, 38f, iconName = "camera") { onQuickCamera() },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                )
                pRow.addView(
                    ThemeEngine.makePillButton(ctx, Strings.t("gallery", lang), tc.surfaceTonal, tc.text, tc, 38f) { onPickGallery() },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(8f) }
                )
                val pPrev = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                photoPreviewContainer = pPrev
                pRow.addView(pPrev, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(8f) })
                renderPhotoPreview()
                body.addView(pRow)

                // 7. Confirm Add/Save Step
                val ctaKey = if (initialStep != null) "save_step" else "add_step"
                body.addView(ThemeEngine.makePillButton(ctx, Strings.t(ctaKey, lang), tc.primary, tc.primaryFg, tc, 48f, iconName = "check") {
                    if (media.isRecordingAudio) {
                        media.stopVoiceRecording(true)?.let { audioPath = it }
                    }
                    val sc = stInp.text.toString().toIntOrNull()?.coerceAtLeast(0) ?: 0
                    val note = nInp.text.toString().trim()
                    dlg.dismiss()
                    onConfirm(toFloor, dist, side, note, sc, photoPath, audioPath)
                })
            }
        }

        fun renderVoiceRow() {
            val row = voiceBtnContainer ?: return
            row.removeAllViews()
            val dp = { v: Float -> ThemeEngine.dp(ctx, v) }
            val rec = media.isRecordingAudio
            val isArStt = getSttIsArabic()
            row.addView(
                ThemeEngine.makePillButton(
                    ctx,
                    Strings.t(if (rec) "stop_voice" else "record_voice", lang),
                    if (rec) tc.danger else tc.surfaceTonal,
                    if (rec) Color.WHITE else tc.text,
                    tc, 38f, iconName = "mic"
                ) { onToggleVoiceRecord() },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            )
            row.addView(
                ThemeEngine.makePillButton(
                    ctx,
                    "${Strings.t("voice_to_text", lang)} (${if (isArStt) "ع" else "EN"})",
                    tc.goSoft, tc.goOnSoft, tc, 38f
                ) { onSpeechToText() },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6f) }
            )
            row.addView(
                ThemeEngine.makePillButton(
                    ctx,
                    if (isArStt) "AR" else "EN",
                    tc.primarySoft, tc.primaryOnSoft, tc, 38f
                ) {
                    onToggleSttLang()
                    renderVoiceRow()
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(6f) }
            )
        }

        fun renderAudioPreview() {
            val wrap = audioPreviewContainer ?: return
            wrap.removeAllViews()
            val path = audioPath
            if (path.isNullOrEmpty()) {
                wrap.visibility = View.GONE
                return
            }
            wrap.visibility = View.VISIBLE
            wrap.addView(
                ThemeEngine.makePillButton(ctx, Strings.t("play_voice_note", lang), tc.goSoft, tc.goOnSoft, tc, 36f, iconName = "play") {
                    media.playAudio(path)
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            )
            wrap.addView(TextView(ctx).apply {
                text = Strings.t("remove", lang)
                setTextColor(tc.danger)
                textSize = 12.5f * tc.textScaleMul
                setTypeface(typeface, Typeface.BOLD)
                setPadding(ThemeEngine.dp(ctx, 12f), ThemeEngine.dp(ctx, 6f), ThemeEngine.dp(ctx, 6f), ThemeEngine.dp(ctx, 6f))
                setOnClickListener { audioPath = null; renderAudioPreview() }
            })
        }

        fun renderPhotoPreview() {
            val wrap = photoPreviewContainer ?: return
            wrap.removeAllViews()
            val path = photoPath ?: return
            val bmp = media.loadBitmap(path, 200) ?: return
            val dp = { v: Float -> ThemeEngine.dp(ctx, v) }
            wrap.gravity = Gravity.END or Gravity.CENTER_VERTICAL
            wrap.addView(ImageView(ctx).apply {
                setImageBitmap(bmp)
                scaleType = ImageView.ScaleType.CENTER_CROP
            }, LinearLayout.LayoutParams(dp(38f), dp(38f)))
            wrap.addView(TextView(ctx).apply {
                text = "✕"
                setTextColor(tc.danger)
                setPadding(dp(8f), dp(4f), dp(4f), dp(4f))
                setOnClickListener { photoPath = null; renderPhotoPreview() }
            })
        }

        fun appendSpeechText(text: String) {
            val inp = noteInput ?: return
            val cur = inp.text.toString().trim()
            inp.setText(if (cur.isEmpty()) text else "$cur $text")
            inp.setSelection(inp.text.length)
        }

        fun attachAudio(path: String) {
            audioPath = path
            renderVoiceRow()
            renderAudioPreview()
        }

        fun attachPhoto(path: String) {
            photoPath = path
            renderPhotoPreview()
        }
    }

    /**
     * Quick Mid-Walk Note Bottom Sheet (Guide Mode):
     * Lets the user attach an urgent note, instant photo, or voice memo onto the current step mid-exit.
     */
    class QuickNoteSheetController(
        private val ctx: Context,
        private val tc: ThemeColors,
        private val lang: String,
        private val initialNote: String,
        private val initialPhoto: String?,
        private val initialAudio: String?,
        private val media: MediaHelper,
        private val onSnapPhoto: () -> Unit,
        private val onToggleVoice: () -> Unit,
        private val onStt: () -> Unit,
        private val onSave: (note: String, photoPath: String?, audioPath: String?) -> Unit
    ) {
        var photoPath: String? = initialPhoto
        var audioPath: String? = initialAudio
        private var noteInput: EditText? = null
        private var voiceRow: LinearLayout? = null
        private var photoThumb: ImageView? = null

        fun show() {
            createBottomSheet(ctx, tc, lang, Strings.t("quick_note_title", lang)) { body, dlg ->
                val dp = { v: Float -> ThemeEngine.dp(ctx, v) }
                body.addView(TextView(ctx).apply {
                    text = Strings.t("quick_note_sub", lang)
                    setTextColor(tc.textMuted); textSize = 13f * tc.textScaleMul
                    setPadding(0, 0, 0, dp(10f))
                })
                val inp = makeInput(ctx, tc, if (lang == "ar") "مثال: الباب الجانبي مغلق بعد الظهر..." else "e.g. Side door closes after 4pm...", initialNote)
                noteInput = inp
                body.addView(inp, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10f) })

                val vRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
                voiceRow = vRow
                renderVoice()
                body.addView(vRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10f) })

                val pRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                pRow.addView(
                    ThemeEngine.makePillButton(ctx, Strings.t("instant_snap", lang), tc.primarySoft, tc.primaryOnSoft, tc, 40f, iconName = "camera") { onSnapPhoto() },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                )
                val iv = ImageView(ctx).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    visibility = View.GONE
                }
                photoThumb = iv
                pRow.addView(iv, LinearLayout.LayoutParams(dp(42f), dp(42f)).apply { marginStart = dp(10f) })
                updatePhotoPreview()
                body.addView(pRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14f) })

                body.addView(ThemeEngine.makePillButton(ctx, Strings.t("save_changes", lang), tc.primary, tc.primaryFg, tc, 46f, iconName = "check") {
                    if (media.isRecordingAudio) {
                        media.stopVoiceRecording(true)?.let { audioPath = it }
                    }
                    dlg.dismiss()
                    onSave(inp.text.toString().trim(), photoPath, audioPath)
                })
            }
        }

        fun renderVoice() {
            val row = voiceRow ?: return
            row.removeAllViews()
            val dp = { v: Float -> ThemeEngine.dp(ctx, v) }
            val rec = media.isRecordingAudio
            row.addView(
                ThemeEngine.makePillButton(
                    ctx,
                    Strings.t(if (rec) "stop_voice" else "record_voice", lang),
                    if (rec) tc.danger else tc.surfaceTonal,
                    if (rec) Color.WHITE else tc.text,
                    tc, 38f, iconName = "mic"
                ) { onToggleVoice() },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            )
            row.addView(
                ThemeEngine.makePillButton(ctx, Strings.t("voice_to_text", lang), tc.goSoft, tc.goOnSoft, tc, 38f) { onStt() },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(8f) }
            )
        }

        fun updatePhotoPreview() {
            val p = photoPath
            if (p.isNullOrEmpty()) {
                photoThumb?.visibility = View.GONE
                return
            }
            media.loadBitmap(p, 200)?.let { bmp ->
                photoThumb?.setImageBitmap(bmp)
                photoThumb?.visibility = View.VISIBLE
            }
        }

        fun attachPhoto(path: String) {
            photoPath = path
            updatePhotoPreview()
        }

        fun attachAudio(path: String) {
            audioPath = path
            renderVoice()
        }

        fun appendText(txt: String) {
            val inp = noteInput ?: return
            val cur = inp.text.toString().trim()
            inp.setText(if (cur.isEmpty()) txt else "$cur $txt")
            inp.setSelection(inp.text.length)
        }
    }

    fun showLanguagePicker(
        ctx: Context,
        tc: ThemeColors,
        currentLang: String,
        onPicked: (String) -> Unit
    ) {
        createBottomSheet(ctx, tc, currentLang, Strings.t("choose_language", currentLang)) { body, dlg ->
            val dp = { v: Float -> ThemeEngine.dp(ctx, v) }
            val dpF = { v: Float -> ThemeEngine.dpF(ctx, v) }

            val searchInput = makeInput(ctx, tc, Strings.t("search_lang_ph", currentLang), "").apply {
                setPadding(dp(14f), dp(10f), dp(14f), dp(10f))
            }
            body.addView(searchInput, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10f)
            })

            val listScroll = ScrollView(ctx).apply { isVerticalScrollBarEnabled = true }
            val listBox = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
            listScroll.addView(listBox)

            fun renderList(q: String) {
                listBox.removeAllViews()
                val needle = q.trim().lowercase()
                val matches = Strings.LANGUAGES.filter { spec ->
                    needle.isEmpty() ||
                        spec.nativeName.lowercase().contains(needle) ||
                        spec.englishName.lowercase().contains(needle) ||
                        spec.code.lowercase().contains(needle)
                }
                for (spec in matches) {
                    val active = spec.code == currentLang
                    val row = LinearLayout(ctx).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        isClickable = true
                        background = ThemeEngine.roundedBg(
                            if (active) tc.primarySoft else tc.surfaceTonal,
                            dpF(14f),
                            if (active) tc.primary else 0,
                            if (active) dp(1.5f).coerceAtLeast(1) else 0
                        )
                        setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
                        setOnClickListener {
                            dlg.dismiss()
                            onPicked(spec.code)
                        }
                    }
                    // ISO code badge
                    row.addView(TextView(ctx).apply {
                        text = spec.code.uppercase()
                        setTextColor(if (active) tc.primaryFg else tc.textMuted)
                        textSize = 10.5f * tc.textScaleMul
                        setTypeface(typeface, Typeface.BOLD)
                        gravity = Gravity.CENTER
                        background = ThemeEngine.roundedBg(if (active) tc.primary else tc.surface, dpF(8f))
                        setPadding(dp(6f), dp(4f), dp(6f), dp(4f))
                    }, LinearLayout.LayoutParams(dp(48f), ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(10f) })

                    val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
                    col.addView(TextView(ctx).apply {
                        text = spec.nativeName
                        setTextColor(if (active) tc.primaryOnSoft else tc.text)
                        textSize = 14.5f * tc.textScaleMul
                        setTypeface(typeface, Typeface.BOLD)
                        maxLines = 1
                    })
                    col.addView(TextView(ctx).apply {
                        text = spec.englishName + if (spec.rtl) " · RTL" else ""
                        setTextColor(tc.textMuted)
                        textSize = 11.5f * tc.textScaleMul
                        maxLines = 1
                    })
                    row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

                    if (active) {
                        row.addView(TextView(ctx).apply {
                            text = "✓"
                            setTextColor(tc.primary)
                            textSize = 16f * tc.textScaleMul
                            setTypeface(typeface, Typeface.BOLD)
                        })
                    }
                    listBox.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(6f)
                    })
                }
            }

            renderList("")
            searchInput.addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: android.text.Editable?) {
                    renderList(s?.toString() ?: "")
                }
            })

            val maxH = (ctx.resources.displayMetrics.heightPixels * 0.56f).toInt()
            body.addView(listScroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, maxH))
        }
    }
}
