package com.wayinout.app

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowInsetsController
import android.widget.LinearLayout
import android.widget.TextView

data class PaletteSpec(
    val id: String,
    val en: String,
    val ar: String,
    val c1: Int,
    val c2: Int
)

data class ThemeColors(
    val isDark: Boolean,
    val bg: Int,
    val surface: Int,
    val surfaceTonal: Int,
    val surfaceHigh: Int,
    val outline: Int,
    val outlineStrong: Int,
    val text: Int,
    val textMuted: Int,
    val primary: Int,
    val primaryFg: Int,
    val primarySoft: Int,
    val primaryOnSoft: Int,
    val go: Int,
    val goFg: Int,
    val goSoft: Int,
    val goOnSoft: Int,
    val ok: Int,
    val okSoft: Int,
    val okOnSoft: Int,
    val warn: Int,
    val warnSoft: Int,
    val warnOnSoft: Int,
    val danger: Int,
    val dangerSoft: Int,
    val textScaleMul: Float
)

object ThemeEngine {

    val PALETTES = listOf(
        PaletteSpec("coral", "Coral", "مرجاني", c("#E84C1E"), c("#0F766E")),
        PaletteSpec("ocean", "Ocean", "محيطي", c("#1D63DC"), c("#0284C7")),
        PaletteSpec("emerald", "Emerald", "زمردي", c("#0F766E"), c("#15803D")),
        PaletteSpec("violet", "Violet", "بنفسجي", c("#6D28D9"), c("#0D9488")),
        PaletteSpec("rose", "Rose", "وردي", c("#BE123C"), c("#0F766E")),
        PaletteSpec("gold", "Gold", "ذهبي", c("#B45309"), c("#1D4ED8"))
    )

    private fun c(hex: String): Int = Color.parseColor(hex)

    fun isSystemNight(ctx: Context): Boolean =
        (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    fun colors(prefs: AppPrefs, systemNight: Boolean): ThemeColors {
        val dark = when (prefs.themeMode) {
            "dark" -> true
            "light" -> false
            else -> systemNight
        }
        val scale = if (prefs.textScale == "large") 1.14f else 1.0f
        if (!dark) {
            val baseOutline = 0x181C1917
            val baseOutlineStrong = 0x2B1C1917
            val text = c("#1C1917")
            val muted = c("#6C645E")
            val ok = c("#15803D"); val okSoft = c("#DCFCE7"); val okOnSoft = c("#166534")
            val warn = c("#D97706"); val warnSoft = c("#FEF3C7"); val warnOnSoft = c("#92400E")
            val danger = c("#DC2626"); val dangerSoft = c("#FEE2E2")
            return when (prefs.palette) {
                "ocean" -> ThemeColors(false, c("#F5F8FC"), c("#FFFFFF"), c("#EAEFF8"), c("#DDE6F4"), baseOutline, baseOutlineStrong, text, muted, c("#1D63DC"), Color.WHITE, c("#E6F0FF"), c("#103C8C"), c("#0284C7"), Color.WHITE, c("#E0F2FE"), c("#075985"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale)
                "emerald" -> ThemeColors(false, c("#F4FAF7"), c("#FFFFFF"), c("#E6F2EC"), c("#D7E9E0"), baseOutline, baseOutlineStrong, text, muted, c("#0F766E"), Color.WHITE, c("#DFF5F0"), c("#0B4C47"), c("#15803D"), Color.WHITE, c("#DCFCE7"), c("#14532D"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale)
                "violet" -> ThemeColors(false, c("#F9F7FC"), c("#FFFFFF"), c("#EFEAF7"), c("#E3DBF2"), baseOutline, baseOutlineStrong, text, muted, c("#6D28D9"), Color.WHITE, c("#EDE9FE"), c("#4C1D95"), c("#0D9488"), Color.WHITE, c("#CCFBF1"), c("#115E59"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale)
                "rose" -> ThemeColors(false, c("#FCF7F8"), c("#FFFFFF"), c("#F6EAED"), c("#EDDBE0"), baseOutline, baseOutlineStrong, text, muted, c("#BE123C"), Color.WHITE, c("#FFE4E6"), c("#881337"), c("#0F766E"), Color.WHITE, c("#E6F5F3"), c("#0B5650"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale)
                "gold" -> ThemeColors(false, c("#FBF9F4"), c("#FFFFFF"), c("#F2ECE0"), c("#E7DECB"), baseOutline, baseOutlineStrong, text, muted, c("#B45309"), Color.WHITE, c("#FEF3C7"), c("#78350F"), c("#1D4ED8"), Color.WHITE, c("#DBEAFE"), c("#1E3A8A"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale)
                else -> ThemeColors(false, c("#FBF8F6"), c("#FFFFFF"), c("#F3EDE8"), c("#E9E1DA"), baseOutline, baseOutlineStrong, text, muted, c("#E84C1E"), Color.WHITE, c("#FFEFE9"), c("#9C2B0A"), c("#0F766E"), Color.WHITE, c("#E6F5F3"), c("#0B5650"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale)
            }
        } else {
            val baseOutline = 0x1AFFF8F2
            val baseOutlineStrong = 0x2EFFF8F2
            val text = c("#F5F2EF")
            val muted = c("#A69E97")
            val ok = c("#4ADE80"); val okSoft = c("#122D1C"); val okOnSoft = c("#BBF7D0")
            val warn = c("#FBBF24"); val warnSoft = c("#33250E"); val warnOnSoft = c("#FDE68A")
            val danger = c("#F87171"); val dangerSoft = c("#3B1717")
            return when (prefs.palette) {
                "ocean" -> ThemeColors(true, c("#0D1117"), c("#161B22"), c("#1F2631"), c("#2A3342"), baseOutline, baseOutlineStrong, text, muted, c("#60A5FA"), c("#081830"), c("#172742"), c("#BFDBFE"), c("#38BDF8"), c("#062133"), c("#102A3C"), c("#BAE6FD"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale)
                "emerald" -> ThemeColors(true, c("#0D1412"), c("#141F1C"), c("#1D2B27"), c("#273934"), baseOutline, baseOutlineStrong, text, muted, c("#2DD4BF"), c("#042421"), c("#11302C"), c("#99F6E4"), c("#4ADE80"), c("#052611"), c("#122E1D"), c("#BBF7D0"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale)
                "violet" -> ThemeColors(true, c("#120F1A"), c("#1B1726"), c("#252035"), c("#312A45"), baseOutline, baseOutlineStrong, text, muted, c("#A78BFA"), c("#1D0C42"), c("#2A2047"), c("#DDD6FE"), c("#2DD4BF"), c("#06211F"), c("#112F2C"), c("#99F6E4"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale)
                "rose" -> ThemeColors(true, c("#160F12"), c("#21171B"), c("#2D1F25"), c("#3B2931"), baseOutline, baseOutlineStrong, text, muted, c("#FB7185"), c("#300610"), c("#3D1621"), c("#FECDD3"), c("#2DD4BF"), c("#06211F"), c("#112F2C"), c("#99F6E4"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale)
                "gold" -> ThemeColors(true, c("#14120D"), c("#1E1B14"), c("#29241B"), c("#363024"), baseOutline, baseOutlineStrong, text, muted, c("#FBBF24"), c("#2B1803"), c("#382A0E"), c("#FDE68A"), c("#60A5FA"), c("#081830"), c("#162642"), c("#BFDBFE"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale)
                else -> ThemeColors(true, c("#121110"), c("#1C1A18"), c("#262320"), c("#332F2B"), baseOutline, baseOutlineStrong, text, muted, c("#FF7043"), c("#1A0C08"), c("#381E15"), c("#FFB8A1"), c("#2DD4BF"), c("#06211F"), c("#112F2C"), c("#99F6E4"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale)
            }
        }
    }

    fun applySystemBars(activity: Activity, tc: ThemeColors) {
        try {
            activity.window.statusBarColor = tc.bg
            activity.window.navigationBarColor = tc.surface
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                activity.window.insetsController?.let { ctrl ->
                    val flags = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                    ctrl.setSystemBarsAppearance(if (tc.isDark) 0 else flags, flags)
                }
            } else {
                @Suppress("DEPRECATION")
                val decor = activity.window.decorView
                @Suppress("DEPRECATION")
                var vis = decor.systemUiVisibility
                @Suppress("DEPRECATION")
                vis = if (tc.isDark) vis and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
                else vis or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                @Suppress("DEPRECATION")
                decor.systemUiVisibility = vis
            }
        } catch (_: Exception) {
        }
    }

    fun dp(ctx: Context, value: Float): Int = (value * ctx.resources.displayMetrics.density).toInt()
    fun dpF(ctx: Context, value: Float): Float = value * ctx.resources.displayMetrics.density

    fun roundedBg(fill: Int, radiusPx: Float, strokeColor: Int = 0, strokeWidthPx: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fill)
            cornerRadius = radiusPx
            if (strokeWidthPx > 0 && strokeColor != 0) setStroke(strokeWidthPx, strokeColor)
        }

    fun rippleBg(fill: Int, radiusPx: Float, rippleColor: Int, strokeColor: Int = 0, strokeWidthPx: Int = 0): Drawable {
        val base = roundedBg(fill, radiusPx, strokeColor, strokeWidthPx)
        val mask = roundedBg(Color.WHITE, radiusPx)
        return RippleDrawable(ColorStateList.valueOf(rippleColor), base, mask)
    }

    /**
     * Translucent Liquid Glass Drawable with frosted water refraction sheen,
     * specular top highlight rim, inner luminance bloom, and glossy glass border.
     */
    fun makeLiquidGlassBg(ctx: Context, tc: ThemeColors, radiusPx: Float): Drawable {
        val strokeW = dpF(ctx, 1.25f)
        val innerPad = dpF(ctx, 1.5f)
        return object : Drawable() {
            private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            private val glossPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokeW
            }
            private val specLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = dpF(ctx, 1.1f)
            }

            override fun draw(canvas: Canvas) {
                val b = bounds
                if (b.width() <= 0 || b.height() <= 0) return
                val rf = RectF(b.left + strokeW / 2f, b.top + strokeW / 2f, b.right - strokeW / 2f, b.bottom - strokeW / 2f)
                val r = minOf(radiusPx, minOf(rf.width(), rf.height()) / 2f)

                // 1. Frosted liquid translucent base gradient
                val topBase = if (tc.isDark) {
                    Color.argb(206, Color.red(tc.surfaceHigh), Color.green(tc.surfaceHigh), Color.blue(tc.surfaceHigh))
                } else {
                    Color.argb(214, 255, 255, 255)
                }
                val midBase = if (tc.isDark) {
                    Color.argb(188, Color.red(tc.surface), Color.green(tc.surface), Color.blue(tc.surface))
                } else {
                    Color.argb(194, Color.red(tc.surface), Color.green(tc.surface), Color.blue(tc.surface))
                }
                val botBase = if (tc.isDark) {
                    Color.argb(212, Color.red(tc.surface), Color.green(tc.surface), Color.blue(tc.surface))
                } else {
                    Color.argb(208, Color.red(tc.surfaceTonal), Color.green(tc.surfaceTonal), Color.blue(tc.surfaceTonal))
                }
                fillPaint.shader = android.graphics.LinearGradient(
                    rf.left, rf.top, rf.left, rf.bottom,
                    intArrayOf(topBase, midBase, botBase),
                    floatArrayOf(0f, 0.45f, 1f),
                    android.graphics.Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(rf, r, r, fillPaint)

                // 2. Soft liquid specular top water-sheen reflection
                val glossRect = RectF(rf.left + innerPad, rf.top + innerPad, rf.right - innerPad, rf.top + rf.height() * 0.52f)
                val gTop = if (tc.isDark) Color.argb(56, 255, 255, 255) else Color.argb(135, 255, 255, 255)
                val gBot = Color.argb(0, 255, 255, 255)
                glossPaint.shader = android.graphics.LinearGradient(
                    glossRect.left, glossRect.top, glossRect.left, glossRect.bottom,
                    gTop, gBot, android.graphics.Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(glossRect, r, r, glossPaint)

                // 3. Subtle chromatic accent caustics along bottom edge
                val causticColor = Color.argb(if (tc.isDark) 34 else 24, Color.red(tc.primary), Color.green(tc.primary), Color.blue(tc.primary))
                val causticRect = RectF(rf.left + innerPad, rf.bottom - rf.height() * 0.42f, rf.right - innerPad, rf.bottom - innerPad)
                glossPaint.shader = android.graphics.LinearGradient(
                    causticRect.left, causticRect.top, causticRect.left, causticRect.bottom,
                    Color.argb(0, Color.red(tc.primary), Color.green(tc.primary), Color.blue(tc.primary)),
                    causticColor,
                    android.graphics.Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(causticRect, r, r, glossPaint)

                // 4. Crisp luminous refraction border (brighter at top-left, softer at bottom-right)
                val rimTop = if (tc.isDark) Color.argb(120, 255, 255, 255) else Color.argb(235, 255, 255, 255)
                val rimMid = if (tc.isDark) Color.argb(46, 255, 255, 255) else Color.argb(64, 28, 25, 23)
                val rimBot = if (tc.isDark) Color.argb(72, Color.red(tc.primary), Color.green(tc.primary), Color.blue(tc.primary)) else Color.argb(48, 28, 25, 23)
                rimPaint.shader = android.graphics.LinearGradient(
                    rf.left, rf.top, rf.right, rf.bottom,
                    intArrayOf(rimTop, rimMid, rimBot),
                    floatArrayOf(0f, 0.55f, 1f),
                    android.graphics.Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(rf, r, r, rimPaint)

                // 5. Inner micro-specular rim
                val innerRf = RectF(rf.left + strokeW, rf.top + strokeW, rf.right - strokeW, rf.bottom - strokeW)
                specLinePaint.color = if (tc.isDark) Color.argb(24, 255, 255, 255) else Color.argb(90, 255, 255, 255)
                canvas.drawRoundRect(innerRf, maxOf(0f, r - strokeW), maxOf(0f, r - strokeW), specLinePaint)
            }

            override fun setAlpha(alpha: Int) = Unit
            override fun setColorFilter(cf: ColorFilter?) = Unit
            @Deprecated("Deprecated in Java")
            override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
        }
    }

    /**
     * Liquid droplet active tab indicator with translucent theme tint and glass top rim.
     */
    fun makeLiquidActivePillBg(ctx: Context, tc: ThemeColors, radiusPx: Float): Drawable {
        val strokeW = dpF(ctx, 1f)
        return object : Drawable() {
            private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokeW
            }

            override fun draw(canvas: Canvas) {
                val b = bounds
                if (b.width() <= 0 || b.height() <= 0) return
                val rf = RectF(b.left + strokeW / 2f, b.top + strokeW / 2f, b.right - strokeW / 2f, b.bottom - strokeW / 2f)
                val r = minOf(radiusPx, minOf(rf.width(), rf.height()) / 2f)
                val cTop = Color.argb(if (tc.isDark) 96 else 56, Color.red(tc.primary), Color.green(tc.primary), Color.blue(tc.primary))
                val cBot = Color.argb(if (tc.isDark) 52 else 30, Color.red(tc.primary), Color.green(tc.primary), Color.blue(tc.primary))
                fillPaint.shader = android.graphics.LinearGradient(
                    rf.left, rf.top, rf.left, rf.bottom,
                    cTop, cBot, android.graphics.Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(rf, r, r, fillPaint)
                rimPaint.color = if (tc.isDark) Color.argb(92, 255, 255, 255) else Color.argb(175, 255, 255, 255)
                canvas.drawRoundRect(rf, r, r, rimPaint)
            }

            override fun setAlpha(alpha: Int) = Unit
            override fun setColorFilter(cf: ColorFilter?) = Unit
            @Deprecated("Deprecated in Java")
            override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
        }
    }

    fun makeCard(ctx: Context, tc: ThemeColors, padDp: Float = 16f): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        background = roundedBg(tc.surface, dpF(ctx, 22f), tc.outline, dp(ctx, 1f).coerceAtLeast(1))
        val p = dp(ctx, padDp)
        setPadding(p, p, p, p)
        elevation = dpF(ctx, if (tc.isDark) 3f else 2f)
    }

    fun makeChip(ctx: Context, text: String, bg: Int, fg: Int, tc: ThemeColors): TextView = TextView(ctx).apply {
        this.text = text
        setTextColor(fg)
        textSize = 12f * tc.textScaleMul
        setTypeface(typeface, android.graphics.Typeface.BOLD)
        background = roundedBg(bg, dpF(ctx, 99f))
        setPadding(dp(ctx, 11f), dp(ctx, 4f), dp(ctx, 11f), dp(ctx, 4f))
        gravity = Gravity.CENTER
        maxLines = 1
    }

    fun makePillButton(
        ctx: Context,
        label: String,
        bg: Int,
        fg: Int,
        tc: ThemeColors,
        heightDp: Float = 44f,
        strokeColor: Int = 0,
        iconName: String? = null,
        onClick: () -> Unit
    ): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        isClickable = true
        isFocusable = true
        val ripple = if (tc.isDark) 0x33FFFFFF else 0x22000000
        background = rippleBg(bg, dpF(ctx, 99f), ripple, strokeColor, if (strokeColor != 0) dp(ctx, 1.2f).coerceAtLeast(1) else 0)
        minimumHeight = dp(ctx, heightDp)
        setPadding(dp(ctx, 14f), dp(ctx, 8f), dp(ctx, 14f), dp(ctx, 8f))
        if (iconName != null) {
            val iv = android.widget.ImageView(ctx).apply {
                setImageDrawable(AppIcons.create(ctx, iconName, fg, 16f))
            }
            addView(iv, LinearLayout.LayoutParams(dp(ctx, 17f), dp(ctx, 17f)).apply {
                marginEnd = dp(ctx, 7f)
            })
        }
        val tv = TextView(ctx).apply {
            text = label
            setTextColor(fg)
            textSize = 13.5f * tc.textScaleMul
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            maxLines = 2
        }
        addView(tv)
        setOnClickListener { onClick() }
    }

    fun makeM3Switch(ctx: Context, checked: Boolean, tc: ThemeColors, onToggle: () -> Unit): View =
        object : View(ctx) {
            private val p = Paint(Paint.ANTI_ALIAS_FLAG)
            override fun onMeasure(wSpec: Int, hSpec: Int) {
                setMeasuredDimension(dp(ctx, 48f), dp(ctx, 28f))
            }
            override fun onDraw(canvas: Canvas) {
                val r = height / 2f
                p.style = Paint.Style.FILL
                p.color = if (checked) tc.primary else tc.surfaceHigh
                canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), r, r, p)
                if (!checked) {
                    p.style = Paint.Style.STROKE
                    p.strokeWidth = dpF(ctx, 1.4f)
                    p.color = tc.outlineStrong
                    canvas.drawRoundRect(dpF(ctx, 0.8f), dpF(ctx, 0.8f), width - dpF(ctx, 0.8f), height - dpF(ctx, 0.8f), r, r, p)
                }
                val isRtl = layoutDirection == LAYOUT_DIRECTION_RTL
                val onLeft = (checked && isRtl) || (!checked && !isRtl)
                val cx = if (onLeft) r else (width - r)
                p.style = Paint.Style.FILL
                p.color = if (checked) tc.primaryFg else tc.textMuted
                canvas.drawCircle(cx, r, dpF(ctx, 9.5f), p)
            }
        }.apply {
            isClickable = true
            isFocusable = true
            setOnClickListener { onToggle() }
        }
}

/**
 * Crisp Canvas-rendered Material-style vector icon drawables (DPI-independent, zero asset bloat).
 */
object AppIcons {
    fun create(ctx: Context, name: String, color: Int, sizeDp: Float = 22f): Drawable {
        val px = ThemeEngine.dp(ctx, sizeDp)
        return object : Drawable() {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                style = Paint.Style.FILL
            }

            override fun getIntrinsicWidth(): Int = px
            override fun getIntrinsicHeight(): Int = px

            override fun draw(canvas: Canvas) {
                val b = bounds
                val s = minOf(b.width(), b.height()).toFloat() / 24f
                if (s <= 0f) return
                canvas.save()
                canvas.translate(b.left + (b.width() - 24f * s) / 2f, b.top + (b.height() - 24f * s) / 2f)
                canvas.scale(s, s)
                paint.strokeWidth = 2.2f

                fun path(block: Path.() -> Unit) = canvas.drawPath(Path().apply(block), paint)

                when (name) {
                    "guide" -> path { moveTo(3f, 11f); lineTo(22f, 2f); lineTo(13f, 21f); lineTo(11f, 13f); close() }
                    "record" -> {
                        canvas.drawCircle(12f, 12f, 9f, paint)
                        canvas.drawCircle(12f, 12f, 3.2f, fill)
                    }
                    "saved" -> path {
                        moveTo(3f, 21f); lineTo(21f, 21f)
                        moveTo(5f, 21f); lineTo(5f, 7f); lineTo(12f, 3f); lineTo(19f, 7f); lineTo(19f, 21f)
                    }
                    "settings" -> {
                        canvas.drawCircle(12f, 12f, 3.5f, paint)
                        canvas.drawCircle(12f, 12f, 8.2f, paint)
                        for (a in 0 until 8) {
                            val rad = Math.toRadians(a * 45.0)
                            canvas.drawLine(
                                (12 + kotlin.math.cos(rad) * 8.2).toFloat(),
                                (12 + kotlin.math.sin(rad) * 8.2).toFloat(),
                                (12 + kotlin.math.cos(rad) * 10.6).toFloat(),
                                (12 + kotlin.math.sin(rad) * 10.6).toFloat(),
                                paint
                            )
                        }
                    }
                    "plus" -> path { moveTo(12f, 5f); lineTo(12f, 19f); moveTo(5f, 12f); lineTo(19f, 12f) }
                    "menu" -> {
                        canvas.drawCircle(12f, 5f, 1.6f, fill)
                        canvas.drawCircle(12f, 12f, 1.6f, fill)
                        canvas.drawCircle(12f, 19f, 1.6f, fill)
                    }
                    "exit" -> path {
                        moveTo(9f, 21f); lineTo(5f, 21f); lineTo(5f, 3f); lineTo(9f, 3f)
                        moveTo(16f, 17f); lineTo(21f, 12f); lineTo(16f, 7f)
                        moveTo(21f, 12f); lineTo(9f, 12f)
                    }
                    "straight" -> path {
                        moveTo(12f, 19f); lineTo(12f, 5f)
                        moveTo(6f, 11f); lineTo(12f, 5f); lineTo(18f, 11f)
                    }
                    "turn_left" -> path {
                        moveTo(9f, 9f); lineTo(4f, 14f); lineTo(9f, 19f)
                        moveTo(20f, 4f); lineTo(20f, 11f); quadTo(20f, 14f, 16f, 14f); lineTo(4f, 14f)
                    }
                    "turn_right" -> path {
                        moveTo(15f, 9f); lineTo(20f, 14f); lineTo(15f, 19f)
                        moveTo(4f, 4f); lineTo(4f, 11f); quadTo(4f, 14f, 8f, 14f); lineTo(20f, 14f)
                    }
                    "uturn" -> path {
                        moveTo(9f, 14f); lineTo(4f, 9f); lineTo(9f, 4f)
                        moveTo(4f, 9f); lineTo(14.5f, 9f); quadTo(20f, 9f, 20f, 14.5f); quadTo(20f, 20f, 14.5f, 20f); lineTo(11f, 20f)
                    }
                    "elevator" -> {
                        canvas.drawRoundRect(RectF(4f, 3f, 20f, 21f), 2.5f, 2.5f, paint)
                        path { moveTo(9f, 10.5f); lineTo(12f, 7.5f); lineTo(15f, 10.5f); moveTo(9f, 14.5f); lineTo(12f, 17.5f); lineTo(15f, 14.5f) }
                    }
                    "stairs" -> path { moveTo(4f, 20f); lineTo(8f, 20f); lineTo(8f, 16f); lineTo(12f, 16f); lineTo(12f, 12f); lineTo(16f, 12f); lineTo(16f, 8f); lineTo(20f, 8f); lineTo(20f, 4f) }
                    "escalator" -> {
                        path { moveTo(4f, 18f); lineTo(8f, 18f); lineTo(16f, 8f); lineTo(20f, 8f) }
                        canvas.drawCircle(11f, 7f, 1.8f, fill)
                    }
                    "ramp" -> path { moveTo(3f, 19f); lineTo(21f, 19f); lineTo(21f, 7f); close() }
                    "door" -> {
                        canvas.drawRoundRect(RectF(5f, 3f, 18f, 21f), 2f, 2f, paint)
                        canvas.drawCircle(14.5f, 12f, 1.3f, fill)
                    }
                    "bridge" -> path {
                        moveTo(2f, 15f); lineTo(22f, 15f)
                        moveTo(4f, 15f); lineTo(4f, 19f); moveTo(20f, 15f); lineTo(20f, 19f)
                        moveTo(4f, 15f); quadTo(12f, 7f, 20f, 15f)
                        moveTo(12f, 11f); lineTo(12f, 15f)
                    }
                    "intersection" -> {
                        path { moveTo(7f, 20f); lineTo(7f, 4f); moveTo(4f, 7f); lineTo(7f, 4f); lineTo(10f, 7f); moveTo(7f, 14f); quadTo(15f, 14f, 18f, 8f) }
                        canvas.drawCircle(18f, 6f, 2.2f, paint)
                    }
                    "security" -> path {
                        moveTo(12f, 21f); quadTo(4f, 17f, 4f, 10f); lineTo(4f, 5f); lineTo(12f, 2.5f); lineTo(20f, 5f); lineTo(20f, 10f); quadTo(20f, 17f, 12f, 21f)
                        moveTo(9f, 12f); lineTo(11f, 14f); lineTo(15.5f, 9.5f)
                    }
                    "lobby" -> {
                        canvas.drawRoundRect(RectF(3f, 4f, 21f, 20f), 2f, 2f, paint)
                        path { moveTo(3f, 10f); lineTo(21f, 10f); moveTo(9f, 20f); lineTo(9f, 14f); lineTo(15f, 14f); lineTo(15f, 20f) }
                    }
                    "landmark" -> {
                        path { moveTo(12f, 21f); quadTo(5f, 15f, 5f, 10f); quadTo(5f, 3f, 12f, 3f); quadTo(19f, 3f, 19f, 10f); quadTo(19f, 15f, 12f, 21f) }
                        canvas.drawCircle(12f, 10f, 2.5f, paint)
                    }
                    "parking" -> {
                        canvas.drawRoundRect(RectF(3f, 3f, 21f, 21f), 4f, 4f, paint)
                        path { moveTo(9.5f, 17f); lineTo(9.5f, 7f); lineTo(13.5f, 7f); quadTo(16.5f, 7f, 16.5f, 10f); quadTo(16.5f, 13f, 13.5f, 13f); lineTo(9.5f, 13f) }
                    }
                    "camera" -> {
                        canvas.drawRoundRect(RectF(2.5f, 7f, 21.5f, 19.5f), 2.5f, 2.5f, paint)
                        path { moveTo(7.5f, 7f); lineTo(9.5f, 4.5f); lineTo(14.5f, 4.5f); lineTo(16.5f, 7f) }
                        canvas.drawCircle(12f, 13.2f, 3.2f, paint)
                    }
                    "mic" -> {
                        canvas.drawRoundRect(RectF(9f, 2.5f, 15f, 13f), 3f, 3f, paint)
                        path { moveTo(5.5f, 11f); quadTo(5.5f, 17f, 12f, 17f); quadTo(18.5f, 17f, 18.5f, 11f); moveTo(12f, 17f); lineTo(12f, 21.5f); moveTo(8.5f, 21.5f); lineTo(15.5f, 21.5f) }
                    }
                    "speaker" -> path {
                        moveTo(11f, 5f); lineTo(6f, 9f); lineTo(2.5f, 9f); lineTo(2.5f, 15f); lineTo(6f, 15f); lineTo(11f, 19f); close()
                        moveTo(15.5f, 8.5f); quadTo(18.5f, 12f, 15.5f, 15.5f)
                        moveTo(18.5f, 6f); quadTo(22f, 12f, 18.5f, 18f)
                    }
                    "play" -> canvas.drawPath(Path().apply { moveTo(6f, 4f); lineTo(20f, 12f); lineTo(6f, 20f); close() }, fill)
                    "steps" -> {
                        canvas.drawOval(RectF(5f, 3f, 11f, 12.5f), paint)
                        canvas.drawCircle(8f, 16f, 2.2f, fill)
                        canvas.drawOval(RectF(13f, 7f, 19f, 16.5f), paint)
                        canvas.drawCircle(16f, 20f, 2.2f, fill)
                    }
                    "undo" -> path {
                        moveTo(4f, 7f); lineTo(4f, 13f); lineTo(10f, 13f)
                        moveTo(20f, 17f); quadTo(19f, 9f, 11f, 9f); quadTo(7f, 9f, 4f, 13f)
                    }
                    "reset" -> path {
                        moveTo(4f, 4f); lineTo(4f, 9.5f); lineTo(9.5f, 9.5f)
                        addArc(RectF(4.5f, 4.5f, 19.5f, 19.5f), 205f, 295f)
                    }
                    "check", "finish" -> path { moveTo(4.5f, 12.5f); lineTo(9.5f, 17.5f); lineTo(19.5f, 6.5f) }
                    "prev" -> path { moveTo(15f, 18f); lineTo(9f, 12f); lineTo(15f, 6f) }
                    "next" -> path { moveTo(9f, 18f); lineTo(15f, 12f); lineTo(9f, 6f) }
                    "backup" -> path { moveTo(4f, 16f); lineTo(4f, 20f); lineTo(20f, 20f); lineTo(20f, 16f); moveTo(12f, 3f); lineTo(12f, 15f); moveTo(7.5f, 10.5f); lineTo(12f, 15f); lineTo(16.5f, 10.5f) }
                    "restore" -> path { moveTo(4f, 16f); lineTo(4f, 20f); lineTo(20f, 20f); lineTo(20f, 16f); moveTo(12f, 15f); lineTo(12f, 3f); moveTo(7.5f, 7.5f); lineTo(12f, 3f); lineTo(16.5f, 7.5f) }
                    "share" -> {
                        canvas.drawCircle(18f, 5f, 2.5f, paint)
                        canvas.drawCircle(6f, 12f, 2.5f, paint)
                        canvas.drawCircle(18f, 19f, 2.5f, paint)
                        path { moveTo(8.3f, 10.7f); lineTo(15.7f, 6.3f); moveTo(8.3f, 13.3f); lineTo(15.7f, 17.7f) }
                    }
                    "qr" -> {
                        canvas.drawRect(3.5f, 3.5f, 10f, 10f, paint)
                        canvas.drawRect(14f, 3.5f, 20.5f, 10f, paint)
                        canvas.drawRect(3.5f, 14f, 10f, 20.5f, paint)
                        canvas.drawRect(14f, 14f, 17f, 17f, fill)
                        canvas.drawRect(17.5f, 17.5f, 20.5f, 20.5f, fill)
                    }
                    "palette" -> {
                        canvas.drawCircle(12f, 12f, 9f, paint)
                        canvas.drawCircle(9f, 9f, 1.5f, fill)
                        canvas.drawCircle(15f, 9f, 1.5f, fill)
                        canvas.drawCircle(8.5f, 14f, 1.5f, fill)
                        canvas.drawCircle(14.5f, 14.5f, 1.5f, fill)
                    }
                    "star" -> {
                        val p = Path().apply {
                            moveTo(12f, 2.5f); lineTo(14.9f, 8.6f); lineTo(21.5f, 9.4f)
                            lineTo(16.6f, 14f); lineTo(17.9f, 20.6f); lineTo(12f, 17.3f)
                            lineTo(6.1f, 20.6f); lineTo(7.4f, 14f); lineTo(2.5f, 9.4f)
                            lineTo(9.1f, 8.6f); close()
                        }
                        canvas.drawPath(p, fill)
                    }
                    "star_outline" -> path {
                        moveTo(12f, 2.5f); lineTo(14.9f, 8.6f); lineTo(21.5f, 9.4f)
                        lineTo(16.6f, 14f); lineTo(17.9f, 20.6f); lineTo(12f, 17.3f)
                        lineTo(6.1f, 20.6f); lineTo(7.4f, 14f); lineTo(2.5f, 9.4f)
                        lineTo(9.1f, 8.6f); close()
                    }
                    "bolt" -> canvas.drawPath(Path().apply {
                        moveTo(13f, 2f); lineTo(4.5f, 13.5f); lineTo(11.5f, 13.5f)
                        lineTo(10.5f, 22f); lineTo(19.5f, 10.5f); lineTo(12.5f, 10.5f); close()
                    }, fill)
                    "target" -> {
                        canvas.drawCircle(12f, 12f, 7.5f, paint)
                        canvas.drawCircle(12f, 12f, 2.5f, fill)
                        path { moveTo(12f, 2f); lineTo(12f, 5f); moveTo(12f, 19f); lineTo(12f, 22f); moveTo(2f, 12f); lineTo(5f, 12f); moveTo(19f, 12f); lineTo(22f, 12f) }
                    }
                    "dock" -> {
                        canvas.drawRoundRect(RectF(2.5f, 13.5f, 21.5f, 20.5f), 3.5f, 3.5f, paint)
                        canvas.drawCircle(7f, 17f, 1.4f, fill)
                        canvas.drawCircle(12f, 17f, 1.4f, fill)
                        canvas.drawCircle(17f, 17f, 1.4f, fill)
                        path { moveTo(6f, 8.5f); lineTo(18f, 8.5f); moveTo(9f, 4.5f); lineTo(15f, 4.5f) }
                    }
                    else -> {
                        canvas.drawCircle(12f, 12f, 8.5f, paint)
                        canvas.drawPath(Path().apply { moveTo(10f, 8f); lineTo(16f, 12f); lineTo(10f, 16f); close() }, fill)
                    }
                }
                canvas.restore()
            }

            override fun setAlpha(alpha: Int) { paint.alpha = alpha; fill.alpha = alpha }
            override fun setColorFilter(cf: ColorFilter?) { paint.colorFilter = cf; fill.colorFilter = cf }
            @Deprecated("Deprecated in Java")
            override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
        }
    }
}
