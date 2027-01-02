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

data class LayoutSpec(
    val id: String,
    val en: String,
    val ar: String,
    val tagEn: String,
    val tagAr: String,
    val descEn: String,
    val descAr: String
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
    val textScaleMul: Float,
    val layout: String = "classic"
)

object ThemeEngine {

    val PALETTES = listOf(
        PaletteSpec("coral", "Coral", "مرجاني", c("#E84C1E"), c("#0F766E")),
        PaletteSpec("ocean", "Ocean", "محيطي", c("#1D63DC"), c("#0284C7")),
        PaletteSpec("emerald", "Emerald", "زمردي", c("#0F766E"), c("#15803D")),
        PaletteSpec("violet", "Violet", "بنفسجي", c("#6D28D9"), c("#0D9488")),
        PaletteSpec("rose", "Rose", "وردي", c("#BE123C"), c("#0F766E")),
        PaletteSpec("gold", "Gold", "ذهبي", c("#B45309"), c("#1D4ED8")),
        PaletteSpec("amoled", "AMOLED", "أموليد", c("#06B6D4"), c("#10B981")),
        PaletteSpec("nord", "Nordic", "نورديك", c("#4C6B94"), c("#88C0D0")),
        PaletteSpec("cyber", "Cyber", "سايبر", c("#C026D3"), c("#06B6D4")),
        PaletteSpec("sage", "Matcha", "ماتشا", c("#4D7C0F"), c("#0F766E")),
        PaletteSpec("sunset", "Sunset", "غروب", c("#EA580C"), c("#DB2777")),
        PaletteSpec("mocha", "Mocha", "موكا", c("#92400E"), c("#0F766E")),
        PaletteSpec("blueprint", "Blueprint", "معماري", c("#1D4ED8"), c("#0284C7")),
        PaletteSpec("aurora", "Aurora", "شفق قطبي", c("#0D9488"), c("#6366F1")),
        PaletteSpec("mono", "Swiss", "سويسري", c("#18181B"), c("#71717A"))
    )

    val PALETTE_IDS: Set<String> = PALETTES.map { it.id }.toSet() + "dynamic"

    fun supportsDynamicColor(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val LAYOUTS = listOf(
        LayoutSpec(
            "classic", "M3 Expressive", "M3 إكسبريسيف", "M3 Expressive", "قالب M3E",
            "8pt grid, tonal surfaces, scallop shapes & split buttons",
            "شبكة 8pt، تدرّج أسطح، أشكال تعبيرية وأزرار مقسّمة"
        ),
        LayoutSpec(
            "bento", "Bento Grid", "شبكة بنتو", "Figma Bento", "قالب Bento",
            "Modular stat tiles & 2-column library grid",
            "مربعات إحصائية وشبكة مكتبة بعمودين"
        ),
        LayoutSpec(
            "glass", "Liquid Glass", "زجاج مائي", "Figma Glass", "قالب Glass",
            "Frosted translucent glass cards across app",
            "بطاقات زجاجية شفافة في كامل التطبيق"
        ),
        LayoutSpec(
            "map_first", "Map Cockpit", "قمرة الخريطة", "Figma GPS", "قالب خريطة",
            "Live 2D floor map pinned on top + 4-col pad",
            "خريطة ثنائية الأبعاد بالأعلى ولوحة ٤ أعمدة"
        ),
        LayoutSpec(
            "compact", "Swiss Minimal", "سويسري مدمج", "Figma Swiss", "قالب سويسري",
            "Sharp edges, 4-col pad & dense route list",
            "زوايا حادة وقائمة مدمجة ولوحة ٤ أعمدة"
        ),
        LayoutSpec(
            "brutalist", "High-Contrast", "تباين عالي", "Figma Bold", "قالب جريء",
            "Bold frames & color bars for quick glances",
            "حدود بارزة وشريط لوني للرؤية السريعة"
        )
    )

    val LAYOUT_IDS: Set<String> = LAYOUTS.map { it.id }.toSet()

    private fun c(hex: String): Int = Color.parseColor(hex)

    fun isSystemNight(ctx: Context): Boolean =
        (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    fun colors(prefs: AppPrefs, systemNight: Boolean, ctx: Context? = null): ThemeColors {
        val dark = when (prefs.themeMode) {
            "dark" -> true
            "light" -> false
            else -> systemNight
        }
        val scale = if (prefs.textScale == "large") 1.14f else 1.0f
        val layout = if (prefs.appLayout in LAYOUT_IDS) prefs.appLayout else "classic"

        // Material You Dynamic Color (Android 12+ wallpaper-derived solid tonal system)
        if (prefs.palette == "dynamic" && ctx != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                if (!dark) {
                    val ok = c("#15803D"); val okSoft = c("#DCFCE7"); val okOnSoft = c("#166534")
                    val warn = c("#D97706"); val warnSoft = c("#FEF3C7"); val warnOnSoft = c("#92400E")
                    val danger = c("#DC2626"); val dangerSoft = c("#FEE2E2")
                    return ThemeColors(
                        isDark = false,
                        bg = ctx.getColor(android.R.color.system_neutral1_50),
                        surface = ctx.getColor(android.R.color.system_neutral1_0),
                        surfaceTonal = ctx.getColor(android.R.color.system_neutral2_100),
                        surfaceHigh = ctx.getColor(android.R.color.system_neutral2_200),
                        outline = 0x181C1917,
                        outlineStrong = 0x321C1917,
                        text = ctx.getColor(android.R.color.system_neutral1_900),
                        textMuted = ctx.getColor(android.R.color.system_neutral2_600),
                        primary = ctx.getColor(android.R.color.system_accent1_600),
                        primaryFg = Color.WHITE,
                        primarySoft = ctx.getColor(android.R.color.system_accent1_100),
                        primaryOnSoft = ctx.getColor(android.R.color.system_accent1_900),
                        go = ctx.getColor(android.R.color.system_accent2_600),
                        goFg = Color.WHITE,
                        goSoft = ctx.getColor(android.R.color.system_accent2_100),
                        goOnSoft = ctx.getColor(android.R.color.system_accent2_900),
                        ok = ok, okSoft = okSoft, okOnSoft = okOnSoft,
                        warn = warn, warnSoft = warnSoft, warnOnSoft = warnOnSoft,
                        danger = danger, dangerSoft = dangerSoft,
                        textScaleMul = scale, layout = layout
                    )
                } else {
                    val ok = c("#4ADE80"); val okSoft = c("#122D1C"); val okOnSoft = c("#BBF7D0")
                    val warn = c("#FBBF24"); val warnSoft = c("#33250E"); val warnOnSoft = c("#FDE68A")
                    val danger = c("#F87171"); val dangerSoft = c("#3B1717")
                    return ThemeColors(
                        isDark = true,
                        bg = ctx.getColor(android.R.color.system_neutral1_900),
                        surface = ctx.getColor(android.R.color.system_neutral1_800),
                        surfaceTonal = ctx.getColor(android.R.color.system_neutral2_800),
                        surfaceHigh = ctx.getColor(android.R.color.system_neutral2_700),
                        outline = 0x1EFFFFFF,
                        outlineStrong = 0x38FFFFFF,
                        text = ctx.getColor(android.R.color.system_neutral1_50),
                        textMuted = ctx.getColor(android.R.color.system_neutral2_300),
                        primary = ctx.getColor(android.R.color.system_accent1_200),
                        primaryFg = ctx.getColor(android.R.color.system_accent1_900),
                        primarySoft = ctx.getColor(android.R.color.system_accent1_800),
                        primaryOnSoft = ctx.getColor(android.R.color.system_accent1_100),
                        go = ctx.getColor(android.R.color.system_accent2_200),
                        goFg = ctx.getColor(android.R.color.system_accent2_900),
                        goSoft = ctx.getColor(android.R.color.system_accent2_800),
                        goOnSoft = ctx.getColor(android.R.color.system_accent2_100),
                        ok = ok, okSoft = okSoft, okOnSoft = okOnSoft,
                        warn = warn, warnSoft = warnSoft, warnOnSoft = warnOnSoft,
                        danger = danger, dangerSoft = dangerSoft,
                        textScaleMul = scale, layout = layout
                    )
                }
            } catch (_: Exception) {
            }
        }

        if (!dark) {
            val baseOutline = 0x161C1917
            val baseOutlineStrong = 0x301C1917
            val text = c("#1C1917")
            val muted = c("#655E58")
            val ok = c("#15803D"); val okSoft = c("#DCFCE7"); val okOnSoft = c("#166534")
            val warn = c("#D97706"); val warnSoft = c("#FEF3C7"); val warnOnSoft = c("#92400E")
            val danger = c("#DC2626"); val dangerSoft = c("#FEE2E2")
            return when (prefs.palette) {
                "ocean" -> ThemeColors(false, c("#F3F6FB"), c("#FFFFFF"), c("#E8EEF8"), c("#DCE5F4"), baseOutline, baseOutlineStrong, text, muted, c("#1D4ED8"), Color.WHITE, c("#DBEAFE"), c("#172554"), c("#0284C7"), Color.WHITE, c("#E0F2FE"), c("#075985"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale, layout)
                "emerald" -> ThemeColors(false, c("#F3F8F5"), c("#FFFFFF"), c("#E7F1EC"), c("#DAE8E1"), baseOutline, baseOutlineStrong, text, muted, c("#0F766E"), Color.WHITE, c("#CCFBF1"), c("#083B37"), c("#15803D"), Color.WHITE, c("#DCFCE7"), c("#14532D"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale, layout)
                "violet" -> ThemeColors(false, c("#F8F6FC"), c("#FFFFFF"), c("#EDE8F6"), c("#E1D8F0"), baseOutline, baseOutlineStrong, text, muted, c("#6D28D9"), Color.WHITE, c("#EDE9FE"), c("#4C1D95"), c("#0D9488"), Color.WHITE, c("#CCFBF1"), c("#115E59"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale, layout)
                "rose" -> ThemeColors(false, c("#FBF6F7"), c("#FFFFFF"), c("#F5E8EC"), c("#ECD8DE"), baseOutline, baseOutlineStrong, text, muted, c("#BE123C"), Color.WHITE, c("#FFE4E6"), c("#881337"), c("#0F766E"), Color.WHITE, c("#E6F5F3"), c("#0B5650"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale, layout)
                "gold" -> ThemeColors(false, c("#FAF7F1"), c("#FFFFFF"), c("#F0E9DC"), c("#E5DAC7"), baseOutline, baseOutlineStrong, text, muted, c("#B45309"), Color.WHITE, c("#FEF3C7"), c("#78350F"), c("#1D4ED8"), Color.WHITE, c("#DBEAFE"), c("#1E3A8A"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale, layout)
                "amoled" -> ThemeColors(false, c("#F3F6FA"), c("#FFFFFF"), c("#E7EDF5"), c("#D9E2EE"), 0x1A0F172A, 0x360F172A, c("#0F172A"), c("#526075"), c("#0891B2"), Color.WHITE, c("#CFFAFE"), c("#155E75"), c("#059669"), Color.WHITE, c("#D1FAE5"), c("#065F46"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale, layout)
                "nord" -> ThemeColors(false, c("#ECEFF4"), c("#F8FAFC"), c("#E5E9F0"), c("#D8DEE9"), 0x1D2E3440, 0x3A2E3440, c("#2E3440"), c("#5E6B7D"), c("#4C6B94"), Color.WHITE, c("#DCE6F2"), c("#2E4360"), c("#5E81AC"), Color.WHITE, c("#E1ECF6"), c("#2E4D6B"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale, layout)
                "cyber" -> ThemeColors(false, c("#FAF5FF"), c("#FFFFFF"), c("#F3E8FF"), c("#E9D5FF"), 0x1C3B0764, 0x343B0764, c("#1E1030"), c("#6B5285"), c("#C026D3"), Color.WHITE, c("#FAE8FF"), c("#86198F"), c("#0891B2"), Color.WHITE, c("#CFFAFE"), c("#155E75"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale, layout)
                "sage" -> ThemeColors(false, c("#F6F8F3"), c("#FFFFFF"), c("#EBF0E4"), c("#DEE6D4"), 0x181F2918, 0x301F2918, c("#1E2619"), c("#5B6753"), c("#4D7C0F"), Color.WHITE, c("#ECFCCB"), c("#365314"), c("#0F766E"), Color.WHITE, c("#CCFBF1"), c("#115E59"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale, layout)
                "sunset" -> ThemeColors(false, c("#FFF8F3"), c("#FFFFFF"), c("#FDECE2"), c("#FBDCC9"), 0x1A431407, 0x32431407, c("#291711"), c("#7C584C"), c("#EA580C"), Color.WHITE, c("#FFEDD5"), c("#9A3412"), c("#DB2777"), Color.WHITE, c("#FCE7F3"), c("#9D174D"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale, layout)
                "mocha" -> ThemeColors(false, c("#FAF6F1"), c("#FFFFFF"), c("#F1E8DE"), c("#E5D8C9"), 0x1A291D14, 0x34291D14, c("#261B14"), c("#6F5C4E"), c("#92400E"), Color.WHITE, c("#FDEBD0"), c("#6B2E08"), c("#0F766E"), Color.WHITE, c("#E2F4F1"), c("#0B534D"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale, layout)
                "blueprint" -> ThemeColors(false, c("#F1F6FD"), c("#FFFFFF"), c("#E2ECFA"), c("#D0E0F7"), 0x201E3A8A, 0x3C1E3A8A, c("#0F234A"), c("#4B648F"), c("#1D4ED8"), Color.WHITE, c("#DBEAFE"), c("#1E3A8A"), c("#0284C7"), Color.WHITE, c("#E0F2FE"), c("#075985"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale, layout)
                "aurora" -> ThemeColors(false, c("#F2FAF9"), c("#FFFFFF"), c("#E2F3F2"), c("#D1EAE8"), 0x180F2D2E, 0x300F2D2E, c("#10262A"), c("#4E6E73"), c("#0D9488"), Color.WHITE, c("#CCFBF1"), c("#115E59"), c("#4F46E5"), Color.WHITE, c("#E0E7FF"), c("#3730A3"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale, layout)
                "mono" -> ThemeColors(false, c("#F4F4F5"), c("#FFFFFF"), c("#E9E9EC"), c("#DDDDE2"), 0x1C18181B, 0x4218181B, c("#09090B"), c("#52525B"), c("#18181B"), Color.WHITE, c("#E4E4E7"), c("#09090B"), c("#EA580C"), Color.WHITE, c("#FFEDD5"), c("#7C2D12"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale, layout)
                else -> ThemeColors(false, c("#F7F3EE"), c("#FFFFFF"), c("#F1EAE2"), c("#E7DDD3"), baseOutline, baseOutlineStrong, text, muted, c("#D84315"), Color.WHITE, c("#FFE3D6"), c("#5C1804"), c("#0E7490"), Color.WHITE, c("#D4F1F8"), c("#073B4C"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale, layout)
            }
        } else {
            val baseOutline = 0x1AFFF8F2
            val baseOutlineStrong = 0x34FFF8F2
            val text = c("#F5F0EB")
            val muted = c("#AEA49B")
            val ok = c("#4ADE80"); val okSoft = c("#122D1C"); val okOnSoft = c("#BBF7D0")
            val warn = c("#FBBF24"); val warnSoft = c("#33250E"); val warnOnSoft = c("#FDE68A")
            val danger = c("#F87171"); val dangerSoft = c("#3B1717")
            return when (prefs.palette) {
                "ocean" -> ThemeColors(true, c("#0B101B"), c("#131A29"), c("#1C2538"), c("#26324A"), baseOutline, baseOutlineStrong, text, muted, c("#7EB0FF"), c("#081F52"), c("#173473"), c("#DBEAFE"), c("#38BDF8"), c("#062638"), c("#0D3B54"), c("#BAE6FD"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale, layout)
                "emerald" -> ThemeColors(true, c("#0B1310"), c("#131E1A"), c("#1B2A24"), c("#243730"), baseOutline, baseOutlineStrong, text, muted, c("#34D399"), c("#03291E"), c("#0E4234"), c("#C7FCEB"), c("#4ADE80"), c("#052611"), c("#122E1D"), c("#BBF7D0"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale, layout)
                "violet" -> ThemeColors(true, c("#120F1A"), c("#1B1726"), c("#252035"), c("#312A45"), baseOutline, baseOutlineStrong, text, muted, c("#A78BFA"), c("#1D0C42"), c("#2A2047"), c("#DDD6FE"), c("#2DD4BF"), c("#06211F"), c("#112F2C"), c("#99F6E4"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale, layout)
                "rose" -> ThemeColors(true, c("#160F12"), c("#21171B"), c("#2D1F25"), c("#3B2931"), baseOutline, baseOutlineStrong, text, muted, c("#FB7185"), c("#300610"), c("#3D1621"), c("#FECDD3"), c("#2DD4BF"), c("#06211F"), c("#112F2C"), c("#99F6E4"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale, layout)
                "gold" -> ThemeColors(true, c("#14120D"), c("#1E1B14"), c("#29241B"), c("#363024"), baseOutline, baseOutlineStrong, text, muted, c("#FBBF24"), c("#2B1803"), c("#382A0E"), c("#FDE68A"), c("#60A5FA"), c("#081830"), c("#162642"), c("#BFDBFE"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale, layout)
                "amoled" -> ThemeColors(true, c("#000000"), c("#0B0E12"), c("#141920"), c("#1F2630"), 0x22FFFFFF, 0x42FFFFFF, c("#F8FAFC"), c("#94A3B8"), c("#22D3EE"), c("#04242C"), c("#0A2C36"), c("#A5F3FC"), c("#34D399"), c("#04261B"), c("#0B2E22"), c("#A7F3D0"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale, layout)
                "nord" -> ThemeColors(true, c("#242933"), c("#2E3440"), c("#3B4252"), c("#434C5E"), 0x22ECEFF4, 0x40ECEFF4, c("#ECEFF4"), c("#A5B1C2"), c("#88C0D0"), c("#1B2832"), c("#2D4250"), c("#D8F1F8"), c("#81A1C1"), c("#182534"), c("#2B3B4E"), c("#D5E4F4"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale, layout)
                "cyber" -> ThemeColors(true, c("#090614"), c("#130D26"), c("#1D1438"), c("#291D4D"), 0x26E879F9, 0x48E879F9, c("#F5F3FF"), c("#B3A2CF"), c("#E879F9"), c("#2E0538"), c("#3B104A"), c("#F5D0FE"), c("#22D3EE"), c("#04252D"), c("#0B2F3B"), c("#A5F3FC"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale, layout)
                "sage" -> ThemeColors(true, c("#10140E"), c("#181F16"), c("#222B1F"), c("#2E3A2A"), 0x1EEEF7E8, 0x38EEF7E8, c("#EEF3E9"), c("#9CA894"), c("#A3E635"), c("#1B2B05"), c("#253610"), c("#D9F99D"), c("#2DD4BF"), c("#06211F"), c("#112F2C"), c("#99F6E4"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale, layout)
                "sunset" -> ThemeColors(true, c("#170F0D"), c("#231714"), c("#30201C"), c("#3E2B26"), 0x20FFEDD5, 0x3AFFEDD5, c("#FFF4EC"), c("#BFA397"), c("#FB923C"), c("#2D1103"), c("#402110"), c("#FED7AA"), c("#F472B6"), c("#32071D"), c("#42142B"), c("#FBCFE8"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale, layout)
                "mocha" -> ThemeColors(true, c("#15100D"), c("#201813"), c("#2C221B"), c("#3A2D24"), 0x20F5E6D3, 0x38F5E6D3, c("#F6EDE5"), c("#B39F90"), c("#E29A52"), c("#291605"), c("#3B2512"), c("#FBD8B2"), c("#2DD4BF"), c("#06211F"), c("#112F2C"), c("#99F6E4"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale, layout)
                "blueprint" -> ThemeColors(true, c("#08142B"), c("#0E1E3D"), c("#162B54"), c("#203A6E"), 0x2860A5FA, 0x4C60A5FA, c("#EFF6FF"), c("#93B4E0"), c("#60A5FA"), c("#071B3B"), c("#133061"), c("#DBEAFE"), c("#38BDF8"), c("#052236"), c("#0F314C"), c("#BAE6FD"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale, layout)
                "aurora" -> ThemeColors(true, c("#0A1217"), c("#111D24"), c("#192933"), c("#233745"), 0x2299F6E4, 0x3E99F6E4, c("#ECFEFF"), c("#94B3BC"), c("#2DD4BF"), c("#042421"), c("#0E3230"), c("#99F6E4"), c("#818CF8"), c("#121540"), c("#1E2252"), c("#C7D2FE"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale, layout)
                "mono" -> ThemeColors(true, c("#000000"), c("#101114"), c("#1A1C21"), c("#262930"), 0x22FFFFFF, 0x44FFFFFF, c("#FAFAFA"), c("#A1A1AA"), c("#F4F4F5"), c("#09090B"), c("#27272A"), c("#FAFAFA"), c("#FB923C"), c("#2E1102"), c("#4A210B"), c("#FFEDD5"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale, layout)
                else -> ThemeColors(true, c("#110F0D"), c("#1A1714"), c("#231F1B"), c("#2E2924"), baseOutline, baseOutlineStrong, text, muted, c("#FF8A5B"), c("#3D1000"), c("#5A1F0A"), c("#FFDCCB"), c("#4DD0E1"), c("#00363F"), c("#0B4654"), c("#C5F4FA"), ok, okSoft, okOnSoft, warn, warnSoft, warnOnSoft, danger, dangerSoft, scale, layout)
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

    // 8-Point Grid System constants (exact multiples of 8dp)
    const val SP_1 = 8f
    const val SP_2 = 16f
    const val SP_3 = 24f
    const val H_CHIP = 32f
    const val H_BTN = 48f
    const val H_CTA = 56f
    const val H_TILE = 72f

    fun concentricRadiusDp(outerDp: Float, insetDp: Float): Float = maxOf(8f, outerDp - insetDp)

    fun cardRadiusDp(tc: ThemeColors): Float = when (tc.layout) {
        "glass" -> 28f
        "bento" -> 24f
        "map_first" -> 20f
        "compact" -> 12f
        "brutalist" -> 12f
        else -> 24f // M3 Expressive 8pt-aligned 24dp card radius
    }

    fun tileRadiusDp(tc: ThemeColors): Float = when (tc.layout) {
        "glass" -> 20f
        "bento" -> 16f
        "map_first" -> 14f
        "compact" -> 8f
        "brutalist" -> 8f
        else -> 16f // Concentric inside 24dp card (24 - 8 = 16dp)
    }

    fun applyTabularNums(tv: TextView) {
        tv.fontFeatureSettings = "tnum"
    }

    fun animateSpringPop(v: View) {
        v.animate().cancel()
        v.scaleX = 0.91f
        v.scaleY = 0.91f
        v.animate()
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(280L)
            .setInterpolator(android.view.animation.OvershootInterpolator(1.75f))
            .start()
    }

    fun shapeForStep(type: String): String = when (type) {
        "turn_left", "turn_right", "uturn", "intersection" -> "scallop"
        "elevator", "stairs", "escalator", "ramp" -> "squircle"
        else -> "circle"
    }

    /**
     * Material 3 Expressive Shape-Morphing Drawable:
     * - "scallop": 10-lobe expressive soft cookie/starburst for Turns
     * - "squircle": Superellipse squircle for Vertical steps & Detached FAB
     * - "circle": Pure circle for Landmarks & Checkpoints
     */
    fun makeExpressiveShapeBg(
        ctx: Context,
        shapeName: String,
        fillColor: Int,
        strokeColor: Int = 0,
        strokeWidthDp: Float = 0f
    ): Drawable = object : Drawable() {
        private val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = fillColor
        }
        private val strokeP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = strokeColor
            strokeWidth = dpF(ctx, strokeWidthDp)
        }

        private fun buildPath(b: android.graphics.Rect): Path {
            val path = Path()
            val cx = b.exactCenterX()
            val cy = b.exactCenterY()
            val inset = if (strokeWidthDp > 0f) dpF(ctx, strokeWidthDp) else 0f
            val rx = maxOf(1f, b.width() / 2f - inset)
            val ry = maxOf(1f, b.height() / 2f - inset)
            when (shapeName) {
                "scallop" -> {
                    val lobes = 10
                    val samples = 120
                    for (i in 0..samples) {
                        val theta = (i.toDouble() / samples) * Math.PI * 2.0
                        val mod = 0.905 + 0.095 * kotlin.math.cos(lobes * theta)
                        val px = cx + (rx * mod * kotlin.math.cos(theta)).toFloat()
                        val py = cy + (ry * mod * kotlin.math.sin(theta)).toFloat()
                        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    path.close()
                }
                "squircle" -> {
                    val samples = 96
                    val n = 3.4 // Smooth superellipse exponent
                    for (i in 0..samples) {
                        val theta = (i.toDouble() / samples) * Math.PI * 2.0
                        val cosT = kotlin.math.cos(theta)
                        val sinT = kotlin.math.sin(theta)
                        val px = cx + (rx * kotlin.math.sign(cosT) * Math.pow(kotlin.math.abs(cosT), 2.0 / n)).toFloat()
                        val py = cy + (ry * kotlin.math.sign(sinT) * Math.pow(kotlin.math.abs(sinT), 2.0 / n)).toFloat()
                        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    path.close()
                }
                else -> {
                    path.addOval(RectF(cx - rx, cy - ry, cx + rx, cy + ry), Path.Direction.CW)
                }
            }
            return path
        }

        override fun draw(canvas: Canvas) {
            val b = bounds
            if (b.width() <= 0 || b.height() <= 0) return
            val path = buildPath(b)
            canvas.drawPath(path, fillP)
            if (strokeColor != 0 && strokeWidthDp > 0f) canvas.drawPath(path, strokeP)
        }

        override fun setAlpha(alpha: Int) { fillP.alpha = alpha; strokeP.alpha = alpha }
        override fun setColorFilter(cf: ColorFilter?) { fillP.colorFilter = cf; strokeP.colorFilter = cf }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    /**
     * Asymmetric rounded background helper for Material 3 Expressive Split Buttons (RTL-aware).
     */
    fun asymmetricRippleBg(
        fill: Int,
        tl: Float, tr: Float, br: Float, bl: Float,
        rippleColor: Int
    ): Drawable {
        val radii = floatArrayOf(tl, tl, tr, tr, br, br, bl, bl)
        val base = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fill)
            cornerRadii = radii
        }
        val mask = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(Color.WHITE)
            cornerRadii = radii
        }
        return RippleDrawable(ColorStateList.valueOf(rippleColor), base, mask)
    }

    /**
     * Material 3 Expressive Split Button (56dp height = 7×8pt):
     * Combines the primary CTA capsule + a docked secondary icon cap with 3dp micro-gap and spring feedback.
     */
    fun makeSplitButton(
        ctx: Context,
        label: String,
        primaryIcon: String?,
        secondaryIcon: String,
        bg: Int,
        fg: Int,
        tc: ThemeColors,
        isRtl: Boolean,
        heightDp: Float = H_CTA,
        onPrimaryClick: () -> Unit,
        onSecondaryClick: () -> Unit
    ): LinearLayout {
        val outerR = dpF(ctx, heightDp / 2f)
        val innerR = dpF(ctx, 8f)
        val ripple = if (tc.isDark) 0x33FFFFFF else 0x24000000
        val capBg = Color.argb(
            232,
            (Color.red(bg) * 0.90f).toInt().coerceIn(0, 255),
            (Color.green(bg) * 0.90f).toInt().coerceIn(0, 255),
            (Color.blue(bg) * 0.90f).toInt().coerceIn(0, 255)
        )

        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val mainBtn = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            background = if (isRtl) {
                asymmetricRippleBg(bg, innerR, outerR, outerR, innerR, ripple)
            } else {
                asymmetricRippleBg(bg, outerR, innerR, innerR, outerR, ripple)
            }
            setPadding(dp(ctx, 16f), dp(ctx, 8f), dp(ctx, 16f), dp(ctx, 8f))
            if (primaryIcon != null) {
                addView(android.widget.ImageView(ctx).apply {
                    setImageDrawable(AppIcons.create(ctx, primaryIcon, fg, 18f))
                }, LinearLayout.LayoutParams(dp(ctx, 18f), dp(ctx, 18f)).apply { marginEnd = dp(ctx, 8f) })
            }
            addView(TextView(ctx).apply {
                text = label
                setTextColor(fg)
                textSize = 14.5f * tc.textScaleMul
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                maxLines = 1
            })
            setOnClickListener {
                animateSpringPop(this)
                onPrimaryClick()
            }
        }

        val capBtn = android.widget.FrameLayout(ctx).apply {
            isClickable = true
            isFocusable = true
            background = if (isRtl) {
                asymmetricRippleBg(capBg, outerR, innerR, innerR, outerR, ripple)
            } else {
                asymmetricRippleBg(capBg, innerR, outerR, outerR, innerR, ripple)
            }
            addView(android.widget.ImageView(ctx).apply {
                setImageDrawable(AppIcons.create(ctx, secondaryIcon, fg, 20f))
            }, android.widget.FrameLayout.LayoutParams(dp(ctx, 20f), dp(ctx, 20f), Gravity.CENTER))
            setOnClickListener {
                animateSpringPop(this)
                onSecondaryClick()
            }
        }

        val hPx = dp(ctx, heightDp)
        row.addView(mainBtn, LinearLayout.LayoutParams(0, hPx, 1f).apply { marginEnd = dp(ctx, 3f) })
        row.addView(capBtn, LinearLayout.LayoutParams(dp(ctx, 56f), hPx))
        return row
    }

    fun makeCardBg(ctx: Context, tc: ThemeColors, accentBorderColor: Int = 0, radiusOverrideDp: Float? = null): Drawable {
        val r = dpF(ctx, radiusOverrideDp ?: cardRadiusDp(tc))
        return when (tc.layout) {
            "glass" -> makeLiquidGlassBg(ctx, tc, r)
            "brutalist" -> roundedBg(
                tc.surface, r,
                if (accentBorderColor != 0) accentBorderColor else tc.outlineStrong,
                dp(ctx, 2.2f).coerceAtLeast(2)
            )
            "compact" -> roundedBg(
                tc.surface, r,
                if (accentBorderColor != 0) accentBorderColor else tc.outlineStrong,
                dp(ctx, 1f).coerceAtLeast(1)
            )
            "bento" -> roundedBg(
                tc.surface, r,
                if (accentBorderColor != 0) accentBorderColor else tc.outlineStrong,
                dp(ctx, 1.3f).coerceAtLeast(1)
            )
            else -> roundedBg(
                tc.surface, r,
                if (accentBorderColor != 0) accentBorderColor else tc.outline,
                dp(ctx, 1f).coerceAtLeast(1)
            )
        }
    }

    /**
     * Renders a captured Building Photo as a soft translucent full-bleed background filling a rounded Card,
     * with center-crop scaling and a directional tonal scrim so text and controls stay crisp in Light & Dark modes.
     */
    fun makePhotoCardBg(
        ctx: Context,
        tc: ThemeColors,
        bitmap: android.graphics.Bitmap,
        isRtl: Boolean = false,
        accentBorderColor: Int = 0,
        radiusOverrideDp: Float? = null
    ): Drawable {
        val r = dpF(ctx, radiusOverrideDp ?: cardRadiusDp(tc))
        val strokeW = dpF(
            ctx,
            when (tc.layout) {
                "brutalist" -> 2.2f
                "bento" -> 1.3f
                else -> 1f
            }
        )
        val borderColor = if (accentBorderColor != 0) accentBorderColor
        else if (tc.layout == "brutalist" || tc.layout == "bento" || tc.layout == "compact") tc.outlineStrong
        else tc.outline

        return object : Drawable() {
            private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = tc.surface
            }
            private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = if (tc.isDark) 96 else 86 // Translucent photo filling the card (~35%)
            }
            private val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
            }
            private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokeW
                color = borderColor
            }
            private val clipPath = Path()
            private val srcRect = android.graphics.Rect()

            override fun draw(canvas: Canvas) {
                val b = bounds
                if (b.width() <= 0 || b.height() <= 0) return
                val halfS = strokeW / 2f
                val rf = RectF(b.left + halfS, b.top + halfS, b.right - halfS, b.bottom - halfS)
                val cr = minOf(r, minOf(rf.width(), rf.height()) / 2f)

                clipPath.reset()
                clipPath.addRoundRect(rf, cr, cr, Path.Direction.CW)

                canvas.save()
                canvas.clipPath(clipPath)

                // 1. Solid theme surface base
                canvas.drawRect(rf, basePaint)

                // 2. Center-cropped translucent Building Photo filling the entire card
                val bw = bitmap.width
                val bh = bitmap.height
                if (bw > 0 && bh > 0 && !bitmap.isRecycled) {
                    val viewRatio = rf.width() / rf.height()
                    val bmpRatio = bw.toFloat() / bh.toFloat()
                    if (bmpRatio > viewRatio) {
                        val cropW = (bh * viewRatio).toInt().coerceIn(1, bw)
                        val left = (bw - cropW) / 2
                        srcRect.set(left, 0, left + cropW, bh)
                    } else {
                        val cropH = (bw / viewRatio).toInt().coerceIn(1, bh)
                        val top = (bh - cropH) / 2
                        srcRect.set(0, top, bw, top + cropH)
                    }
                    canvas.drawBitmap(bitmap, srcRect, rf, bmpPaint)
                }

                // 3. Directional tonal scrim so text on start side is ultra-legible while photo shines through
                val sr = Color.red(tc.surface)
                val sg = Color.green(tc.surface)
                val sb = Color.blue(tc.surface)
                val cStart = Color.argb(if (tc.isDark) 215 else 210, sr, sg, sb)
                val cMid = Color.argb(if (tc.isDark) 168 else 156, sr, sg, sb)
                val cEnd = Color.argb(if (tc.isDark) 105 else 92, sr, sg, sb)
                scrimPaint.shader = android.graphics.LinearGradient(
                    if (isRtl) rf.right else rf.left,
                    rf.top,
                    if (isRtl) rf.left else rf.right,
                    rf.bottom,
                    intArrayOf(cStart, cMid, cEnd),
                    floatArrayOf(0f, 0.55f, 1f),
                    android.graphics.Shader.TileMode.CLAMP
                )
                canvas.drawRect(rf, scrimPaint)
                canvas.restore()

                // 4. Crisp rounded outline border
                canvas.drawRoundRect(rf, cr, cr, borderPaint)
            }

            override fun setAlpha(alpha: Int) { bmpPaint.alpha = alpha }
            override fun setColorFilter(cf: ColorFilter?) { bmpPaint.colorFilter = cf }
            @Deprecated("Deprecated in Java")
            override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
        }
    }

    fun makeCard(ctx: Context, tc: ThemeColors, padDp: Float = SP_2, radiusOverrideDp: Float? = null): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        background = makeCardBg(ctx, tc, 0, radiusOverrideDp)
        val effPad = when (tc.layout) {
            "compact" -> maxOf(8f, padDp - 4f)
            "bento" -> maxOf(12f, padDp)
            "glass" -> padDp
            else -> padDp
        }
        val p = dp(ctx, effPad)
        setPadding(p, p, p, p)
        // Tonal surface hierarchy (L0 -> L1) removes muddy drop shadows on solid light surfaces
        elevation = dpF(
            ctx,
            when (tc.layout) {
                "glass" -> if (tc.isDark) 5f else 4f
                "brutalist", "compact" -> 0f
                "bento" -> 0.5f
                else -> if (tc.isDark) 1.5f else 0f
            }
        )
    }

    /**
     * Live Canvas miniature phone wireframe preview for each Figma App Layout in Settings.
     * Renders in the user's currently active ThemeColors.
     */
    fun makeLayoutPreviewView(ctx: Context, layoutId: String, tc: ThemeColors, active: Boolean): View =
        object : View(ctx) {
            private val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
            private val strokeP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

            override fun onMeasure(wSpec: Int, hSpec: Int) {
                val w = MeasureSpec.getSize(wSpec)
                val h = dp(ctx, 76f)
                setMeasuredDimension(w, h)
            }

            override fun onDraw(canvas: Canvas) {
                val w = width.toFloat()
                val h = height.toFloat()
                if (w <= 0f || h <= 0f) return
                val pad = dpF(ctx, 4f)
                val frameR = dpF(ctx, 10f)

                // Mini phone screen background
                fillP.color = tc.bg
                canvas.drawRoundRect(0f, 0f, w, h, frameR, frameR, fillP)
                strokeP.strokeWidth = dpF(ctx, if (active) 1.6f else 1f)
                strokeP.color = if (active) tc.primary else tc.outlineStrong
                canvas.drawRoundRect(dpF(ctx, 0.8f), dpF(ctx, 0.8f), w - dpF(ctx, 0.8f), h - dpF(ctx, 0.8f), frameR, frameR, strokeP)

                val ix = pad + dpF(ctx, 2f)
                val iw = w - ix * 2f

                // Mini top bar line
                fillP.color = tc.primary
                canvas.drawCircle(ix + dpF(ctx, 4f), pad + dpF(ctx, 4.5f), dpF(ctx, 3f), fillP)
                fillP.color = tc.textMuted
                canvas.drawRoundRect(ix + dpF(ctx, 10f), pad + dpF(ctx, 2.5f), ix + iw * 0.48f, pad + dpF(ctx, 6.5f), dpF(ctx, 2f), dpF(ctx, 2f), fillP)

                val topY = pad + dpF(ctx, 11f)
                val botY = h - pad - dpF(ctx, 11f)
                val bodyH = maxOf(dpF(ctx, 20f), botY - topY)

                when (layoutId) {
                    "bento" -> {
                        val gap = dpF(ctx, 3.5f)
                        val r = dpF(ctx, 6f)
                        val colW = (iw - gap) / 2f
                        val row1H = bodyH * 0.46f
                        // Left hero bento tile
                        fillP.color = tc.primarySoft
                        canvas.drawRoundRect(ix, topY, ix + colW, topY + row1H, r, r, fillP)
                        fillP.color = tc.primary
                        canvas.drawRoundRect(ix + dpF(ctx, 4f), topY + dpF(ctx, 4f), ix + colW * 0.65f, topY + dpF(ctx, 8f), dpF(ctx, 2f), dpF(ctx, 2f), fillP)
                        // Right bento stat tile
                        fillP.color = tc.goSoft
                        canvas.drawRoundRect(ix + colW + gap, topY, ix + iw, topY + row1H, r, r, fillP)
                        fillP.color = tc.go
                        canvas.drawCircle(ix + colW + gap + colW * 0.5f, topY + row1H * 0.5f, dpF(ctx, 4f), fillP)
                        // Bottom 2 bento cards
                        val r2Y = topY + row1H + gap
                        val r2H = bodyH - row1H - gap
                        fillP.color = tc.surface
                        canvas.drawRoundRect(ix, r2Y, ix + colW, r2Y + r2H, r, r, fillP)
                        canvas.drawRoundRect(ix + colW + gap, r2Y, ix + iw, r2Y + r2H, r, r, fillP)
                        strokeP.strokeWidth = dpF(ctx, 0.9f); strokeP.color = tc.outlineStrong
                        canvas.drawRoundRect(ix, r2Y, ix + colW, r2Y + r2H, r, r, strokeP)
                        canvas.drawRoundRect(ix + colW + gap, r2Y, ix + iw, r2Y + r2H, r, r, strokeP)
                    }
                    "glass" -> {
                        val r = dpF(ctx, 9f)
                        // Glowing ambient orb behind glass
                        fillP.color = Color.argb(65, Color.red(tc.primary), Color.green(tc.primary), Color.blue(tc.primary))
                        canvas.drawCircle(ix + iw * 0.28f, topY + bodyH * 0.35f, dpF(ctx, 13f), fillP)
                        fillP.color = Color.argb(60, Color.red(tc.go), Color.green(tc.go), Color.blue(tc.go))
                        canvas.drawCircle(ix + iw * 0.78f, topY + bodyH * 0.65f, dpF(ctx, 11f), fillP)
                        // Translucent frosted cards
                        val gFill = if (tc.isDark) Color.argb(170, 38, 42, 52) else Color.argb(190, 255, 255, 255)
                        val gRim = if (tc.isDark) Color.argb(120, 255, 255, 255) else Color.argb(230, 255, 255, 255)
                        fillP.color = gFill
                        canvas.drawRoundRect(ix, topY, ix + iw, topY + bodyH * 0.56f, r, r, fillP)
                        canvas.drawRoundRect(ix, topY + bodyH * 0.64f, ix + iw, topY + bodyH, r, r, fillP)
                        strokeP.strokeWidth = dpF(ctx, 1.1f); strokeP.color = gRim
                        canvas.drawRoundRect(ix, topY, ix + iw, topY + bodyH * 0.56f, r, r, strokeP)
                        canvas.drawRoundRect(ix, topY + bodyH * 0.64f, ix + iw, topY + bodyH, r, r, strokeP)
                    }
                    "map_first" -> {
                        val r = dpF(ctx, 6f)
                        val mapH = bodyH * 0.62f
                        // Top Map canvas with grid + glowing path
                        fillP.color = tc.surfaceTonal
                        canvas.drawRoundRect(ix, topY, ix + iw, topY + mapH, r, r, fillP)
                        strokeP.strokeWidth = dpF(ctx, 1.8f); strokeP.color = tc.primary
                        val p = Path().apply {
                            moveTo(ix + iw * 0.18f, topY + mapH * 0.75f)
                            lineTo(ix + iw * 0.45f, topY + mapH * 0.75f)
                            lineTo(ix + iw * 0.45f, topY + mapH * 0.30f)
                            lineTo(ix + iw * 0.80f, topY + mapH * 0.30f)
                        }
                        canvas.drawPath(p, strokeP)
                        fillP.color = tc.go
                        canvas.drawCircle(ix + iw * 0.80f, topY + mapH * 0.30f, dpF(ctx, 3f), fillP)
                        // Bottom compact cockpit strip
                        fillP.color = tc.surface
                        val stripY = topY + mapH + dpF(ctx, 3f)
                        canvas.drawRoundRect(ix, stripY, ix + iw, topY + bodyH, r, r, fillP)
                        fillP.color = tc.primary
                        canvas.drawRoundRect(ix + dpF(ctx, 4f), stripY + dpF(ctx, 4f), ix + iw * 0.55f, stripY + dpF(ctx, 8f), dpF(ctx, 2f), dpF(ctx, 2f), fillP)
                    }
                    "compact" -> {
                        val r = dpF(ctx, 3.5f)
                        val rowH = (bodyH - dpF(ctx, 6f)) / 3f
                        for (i in 0 until 3) {
                            val ry = topY + i * (rowH + dpF(ctx, 3f))
                            fillP.color = tc.surface
                            canvas.drawRoundRect(ix, ry, ix + iw, ry + rowH, r, r, fillP)
                            strokeP.strokeWidth = dpF(ctx, 0.8f); strokeP.color = tc.outlineStrong
                            canvas.drawRoundRect(ix, ry, ix + iw, ry + rowH, r, r, strokeP)
                            fillP.color = if (i == 0) tc.primary else tc.textMuted
                            canvas.drawRoundRect(ix + dpF(ctx, 4f), ry + rowH * 0.32f, ix + iw * 0.62f, ry + rowH * 0.68f, dpF(ctx, 1.5f), dpF(ctx, 1.5f), fillP)
                            fillP.color = tc.goSoft
                            canvas.drawRoundRect(ix + iw - dpF(ctx, 16f), ry + dpF(ctx, 2.5f), ix + iw - dpF(ctx, 3f), ry + rowH - dpF(ctx, 2.5f), dpF(ctx, 2f), dpF(ctx, 2f), fillP)
                        }
                    }
                    "brutalist" -> {
                        val r = dpF(ctx, 3f)
                        // Bold thick-bordered card with vibrant start accent bar
                        fillP.color = tc.surface
                        canvas.drawRoundRect(ix, topY, ix + iw, topY + bodyH * 0.62f, r, r, fillP)
                        fillP.color = tc.primary
                        canvas.drawRect(ix + dpF(ctx, 1f), topY + dpF(ctx, 1f), ix + dpF(ctx, 6.5f), topY + bodyH * 0.62f - dpF(ctx, 1f), fillP)
                        strokeP.strokeWidth = dpF(ctx, 1.8f); strokeP.color = tc.text
                        canvas.drawRoundRect(ix, topY, ix + iw, topY + bodyH * 0.62f, r, r, strokeP)
                        // Lower thick-bordered button row
                        val bY = topY + bodyH * 0.70f
                        fillP.color = tc.primarySoft
                        canvas.drawRoundRect(ix, bY, ix + iw * 0.56f, topY + bodyH, r, r, fillP)
                        canvas.drawRoundRect(ix, bY, ix + iw * 0.56f, topY + bodyH, r, r, strokeP)
                        fillP.color = tc.goSoft
                        canvas.drawRoundRect(ix + iw * 0.62f, bY, ix + iw, topY + bodyH, r, r, fillP)
                        canvas.drawRoundRect(ix + iw * 0.62f, bY, ix + iw, topY + bodyH, r, r, strokeP)
                    }
                    else -> {
                        // Material 3 Classic
                        val r = dpF(ctx, 8f)
                        fillP.color = tc.surface
                        canvas.drawRoundRect(ix, topY, ix + iw, topY + bodyH * 0.58f, r, r, fillP)
                        strokeP.strokeWidth = dpF(ctx, 0.8f); strokeP.color = tc.outline
                        canvas.drawRoundRect(ix, topY, ix + iw, topY + bodyH * 0.58f, r, r, strokeP)
                        fillP.color = tc.primarySoft
                        canvas.drawRoundRect(ix + dpF(ctx, 5f), topY + dpF(ctx, 5f), ix + dpF(ctx, 19f), topY + dpF(ctx, 19f), dpF(ctx, 4f), dpF(ctx, 4f), fillP)
                        fillP.color = tc.text
                        canvas.drawRoundRect(ix + dpF(ctx, 23f), topY + dpF(ctx, 6f), ix + iw - dpF(ctx, 8f), topY + dpF(ctx, 11f), dpF(ctx, 2f), dpF(ctx, 2f), fillP)
                        fillP.color = tc.primary
                        canvas.drawRoundRect(ix, topY + bodyH * 0.68f, ix + iw, topY + bodyH, dpF(ctx, 99f), dpF(ctx, 99f), fillP)
                    }
                }

                // Mini floating dock at bottom
                fillP.color = tc.surfaceHigh
                canvas.drawRoundRect(ix + iw * 0.14f, h - pad - dpF(ctx, 7f), ix + iw * 0.86f, h - pad - dpF(ctx, 1f), dpF(ctx, 99f), dpF(ctx, 99f), fillP)
            }
        }

    fun makeChip(ctx: Context, text: String, bg: Int, fg: Int, tc: ThemeColors): TextView = TextView(ctx).apply {
        this.text = text
        setTextColor(fg)
        textSize = 12f * tc.textScaleMul
        setTypeface(typeface, android.graphics.Typeface.BOLD)
        background = roundedBg(bg, dpF(ctx, if (tc.layout == "brutalist" || tc.layout == "compact") 7f else 99f))
        setPadding(dp(ctx, 11f), dp(ctx, 4f), dp(ctx, 11f), dp(ctx, 4f))
        gravity = Gravity.CENTER
        maxLines = 1
    }

    /**
     * Crisp Material 3 Outlined monochrome icon + label pill chip (replaces all colored Unicode emojis).
     */
    fun makeIconChip(
        ctx: Context,
        iconName: String,
        text: String,
        bg: Int,
        fg: Int,
        tc: ThemeColors,
        iconSizeDp: Float = 14f,
        iconTint: Int = fg
    ): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        background = roundedBg(bg, dpF(ctx, if (tc.layout == "brutalist" || tc.layout == "compact") 7f else 99f))
        val hPad = if (text.isEmpty()) dp(ctx, 9f) else dp(ctx, 11f)
        setPadding(hPad, dp(ctx, 4f), hPad, dp(ctx, 4f))
        addView(android.widget.ImageView(ctx).apply {
            setImageDrawable(AppIcons.create(ctx, iconName, iconTint, iconSizeDp))
        }, LinearLayout.LayoutParams(dp(ctx, iconSizeDp), dp(ctx, iconSizeDp)).apply {
            if (text.isNotEmpty()) marginEnd = dp(ctx, 5f)
        })
        if (text.isNotEmpty()) {
            addView(TextView(ctx).apply {
                this.text = text
                setTextColor(fg)
                textSize = 12f * tc.textScaleMul
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                maxLines = 1
            })
        }
    }

    /**
     * Rounded-square ImageView for captured building & step photos (clean clipped corners, Center-Crop).
     */
    fun makeRoundedPhotoView(
        ctx: Context,
        bmp: android.graphics.Bitmap,
        cornerDp: Float = 10f
    ): android.widget.ImageView = android.widget.ImageView(ctx).apply {
        setImageBitmap(bmp)
        scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
        val rPx = dpF(ctx, cornerDp)
        outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: View, outline: android.graphics.Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, rPx)
            }
        }
        clipToOutline = true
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
                    "bolt" -> path {
                        moveTo(13f, 2.5f); lineTo(5f, 13.5f); lineTo(11.5f, 13.5f)
                        lineTo(10.5f, 21.5f); lineTo(19f, 10.5f); lineTo(12.5f, 10.5f); close()
                    }
                    "accessible" -> {
                        canvas.drawCircle(12f, 4.5f, 2f, paint)
                        path {
                            moveTo(12f, 8.5f); lineTo(12f, 13.5f); lineTo(16.8f, 13.5f); lineTo(18.5f, 19f)
                            moveTo(12f, 10.5f); lineTo(16.5f, 10.5f)
                            addArc(RectF(5f, 11.5f, 14.5f, 21f), 75f, 240f)
                        }
                    }
                    "note" -> path {
                        moveTo(5f, 3.5f); lineTo(15f, 3.5f); lineTo(19.5f, 8f); lineTo(19.5f, 20.5f); lineTo(5f, 20.5f); close()
                        moveTo(14.5f, 3.5f); lineTo(14.5f, 8.5f); lineTo(19.5f, 8.5f)
                        moveTo(8.5f, 12.5f); lineTo(15.5f, 12.5f)
                        moveTo(8.5f, 16f); lineTo(13.5f, 16f)
                    }
                    "compass" -> {
                        canvas.drawCircle(12f, 12f, 9f, paint)
                        path { moveTo(15.8f, 8.2f); lineTo(13.5f, 13.5f); lineTo(8.2f, 15.8f); lineTo(10.5f, 10.5f); close() }
                    }
                    "warning" -> {
                        path {
                            moveTo(12f, 3.5f); lineTo(21f, 19.5f); lineTo(3f, 19.5f); close()
                            moveTo(12f, 9.5f); lineTo(12f, 14f)
                        }
                        canvas.drawCircle(12f, 16.8f, 1f, fill)
                    }
                    "archive" -> {
                        canvas.drawRoundRect(RectF(3f, 4f, 21f, 8.5f), 1.5f, 1.5f, paint)
                        path {
                            moveTo(5f, 8.5f); lineTo(5f, 19.5f); lineTo(19f, 19.5f); lineTo(19f, 8.5f)
                            moveTo(9.5f, 13f); lineTo(14.5f, 13f)
                        }
                    }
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
                    "layout" -> {
                        canvas.drawRoundRect(RectF(3f, 3f, 10.5f, 13f), 2f, 2f, paint)
                        canvas.drawRoundRect(RectF(13.5f, 3f, 21f, 9f), 2f, 2f, paint)
                        canvas.drawRoundRect(RectF(13.5f, 12f, 21f, 21f), 2f, 2f, paint)
                        canvas.drawRoundRect(RectF(3f, 16f, 10.5f, 21f), 2f, 2f, paint)
                    }
                    "info" -> {
                        canvas.drawCircle(12f, 12f, 9f, paint)
                        canvas.drawCircle(12f, 8f, 1.1f, fill)
                        path { moveTo(12f, 11.5f); lineTo(12f, 16.5f) }
                    }
                    "update" -> path {
                        moveTo(20f, 12f)
                        addArc(RectF(4f, 4f, 20f, 20f), 0f, 285f)
                        moveTo(16.5f, 3.5f); lineTo(20.5f, 4.5f); lineTo(19.5f, 8.5f)
                    }
                    "code" -> path {
                        moveTo(8.5f, 7f); lineTo(3.5f, 12f); lineTo(8.5f, 17f)
                        moveTo(15.5f, 7f); lineTo(20.5f, 12f); lineTo(15.5f, 17f)
                        moveTo(13.5f, 5.5f); lineTo(10.5f, 18.5f)
                    }
                    "eye" -> {
                        path {
                            moveTo(2.5f, 12f); quadTo(12f, 4f, 21.5f, 12f)
                            quadTo(12f, 20f, 2.5f, 12f)
                        }
                        canvas.drawCircle(12f, 12f, 3f, paint)
                    }
                    "sparkle" -> path {
                        moveTo(12f, 3f); quadTo(12f, 12f, 21f, 12f)
                        quadTo(12f, 12f, 12f, 21f)
                        quadTo(12f, 12f, 3f, 12f)
                        quadTo(12f, 12f, 12f, 3f); close()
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
