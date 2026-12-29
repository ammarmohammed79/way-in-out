package com.wayinout.app

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.File
import java.io.FileOutputStream

/**
 * 100% Offline Pure-Kotlin PDF Route Card Exporter using android.graphics.pdf.PdfDocument.
 * Exports a clean multi-page A4 visual guide with 2D floor schematic, step-by-step directions,
 * Walk ETA, Step-Free badge, and embedded landmark photos for easy WhatsApp/Telegram sharing.
 */
object RoutePdfExporter {

    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN = 32f

    fun exportRoutePdf(
        ctx: Context,
        route: BuildingRoute,
        mode: String,
        lang: String,
        media: MediaHelper
    ): Pair<File, String>? {
        val ar = lang == "ar"
        val lightColors = ThemeEngine.colors(AppPrefs(lang = lang, themeMode = "light", palette = "coral"), false)
        val accent = if (mode == "go") lightColors.go else lightColors.primary
        val guided = RouteEngine.buildGuidedSteps(route, mode, lang)

        val doc = PdfDocument()
        try {
            val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
            val strokeP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1f
                color = Color.parseColor("#E5DED8")
            }
            val titleP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1C1917")
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val bodyP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#57534E")
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val whiteBoldP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }

            var pageNum = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create())
            var canvas = page.canvas
            var y = MARGIN

            fun startNextPage() {
                // Footer on finished page
                bodyP.textSize = 9f
                bodyP.textAlign = Paint.Align.CENTER
                canvas.drawText("Way In Out · Offline Indoor Navigator · Page $pageNum", PAGE_W / 2f, PAGE_H - 18f, bodyP)
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create())
                canvas = page.canvas
                fillP.color = Color.WHITE
                canvas.drawRect(0f, 0f, PAGE_W.toFloat(), PAGE_H.toFloat(), fillP)
                y = MARGIN
            }

            // White page background
            fillP.color = Color.WHITE
            canvas.drawRect(0f, 0f, PAGE_W.toFloat(), PAGE_H.toFloat(), fillP)

            // 1. Header Banner Card
            val headerH = 104f
            fillP.color = accent
            canvas.drawRoundRect(RectF(MARGIN, y, PAGE_W - MARGIN, y + headerH), 16f, 16f, fillP)

            val bBmp = media.loadBitmap(route.buildingPhotoPath, 240)
            val hasBPhoto = bBmp != null
            val textRightX = if (ar) (if (hasBPhoto) PAGE_W - MARGIN - 16f - 84f else PAGE_W - MARGIN - 16f) else (MARGIN + 18f)
            val align = if (ar) Paint.Align.RIGHT else Paint.Align.LEFT

            if (bBmp != null) {
                val px = if (ar) PAGE_W - MARGIN - 86f else PAGE_W - MARGIN - 86f
                val dst = RectF(px, y + 14f, px + 72f, y + 86f)
                canvas.drawBitmap(bBmp, null, dst, null)
                bBmp.recycle()
            }

            val modeLabel = if (mode == "exit") Strings.t("exit_path", lang) else Strings.t("go_path", lang)
            whiteBoldP.textAlign = align
            whiteBoldP.textSize = 11f
            canvas.drawText("WAY IN OUT  ·  $modeLabel", textRightX, y + 26f, whiteBoldP)

            whiteBoldP.textSize = 17f
            val destShort = if (route.destination.length > 42) route.destination.take(41) + "…" else route.destination
            canvas.drawText(destShort, textRightX, y + 50f, whiteBoldP)

            val span = if (mode == "exit") {
                "${Strings.formatFloorShort(route.endFloor(), lang)} → ${Strings.formatFloorShort(route.startFloor, lang)}"
            } else {
                "${Strings.formatFloorShort(route.startFloor, lang)} → ${Strings.formatFloorShort(route.endFloor(), lang)}"
            }
            val stepFreeTag = if (route.isStepFree()) "  ·  ${Strings.t("step_free_badge", lang)}" else ""
            whiteBoldP.textSize = 10.5f
            canvas.drawText("${route.building}  ·  $span  ·  ${Strings.formatEta(route, lang)}$stepFreeTag", textRightX, y + 72f, whiteBoldP)
            canvas.drawText("${Strings.t("entry_point", lang).substringBefore(" (")}: ${route.entrance}", textRightX, y + 90f, whiteBoldP)

            y += headerH + 16f

            // 2. Embedded 2D Floor Map Schematic Snapshot
            val mapView = FloorMapView(ctx)
            val focusFloor = if (mode == "exit") route.endFloor() else route.startFloor
            mapView.setMapData(route, focusFloor, null, mode, emptySet(), lang, lightColors)
            val mapBmp = mapView.renderSnapshotBitmap(960, 360)
            val mapCardH = 186f
            fillP.color = lightColors.bg
            val mapRect = RectF(MARGIN, y, PAGE_W - MARGIN, y + mapCardH)
            canvas.drawRoundRect(mapRect, 14f, 14f, fillP)
            canvas.drawRoundRect(mapRect, 14f, 14f, strokeP)
            canvas.drawBitmap(mapBmp, Rect(0, 0, mapBmp.width, mapBmp.height), RectF(MARGIN + 6f, y + 22f, PAGE_W - MARGIN - 6f, y + mapCardH - 6f), null)
            mapBmp.recycle()

            bodyP.textAlign = align
            bodyP.textSize = 10f
            val mapTitleX = if (ar) PAGE_W - MARGIN - 12f else MARGIN + 12f
            canvas.drawText("${Strings.t("indoor_map", lang)} — ${Strings.formatFloor(focusFloor, lang)}", mapTitleX, y + 16f, bodyP)

            y += mapCardH + 16f

            // 3. Step-by-Step Cards
            titleP.textAlign = align
            titleP.textSize = 13f
            canvas.drawText("${Strings.t("route_timeline", lang)} (${guided.size})", if (ar) PAGE_W - MARGIN else MARGIN, y + 12f, titleP)
            y += 22f

            guided.forEachIndexed { idx, st ->
                val stepBmp = media.loadBitmap(st.photoPath, 200)
                val rowH = if (stepBmp != null) 64f else 48f
                if (y + rowH > PAGE_H - 36f) {
                    stepBmp?.recycle()
                    startNextPage()
                }
                val cardR = RectF(MARGIN, y, PAGE_W - MARGIN, y + rowH)
                fillP.color = if (idx % 2 == 0) Color.parseColor("#FAF7F4") else Color.WHITE
                canvas.drawRoundRect(cardR, 10f, 10f, fillP)
                canvas.drawRoundRect(cardR, 10f, 10f, strokeP)

                // Step number circle
                val numCx = if (ar) PAGE_W - MARGIN - 20f else MARGIN + 20f
                val numCy = y + rowH / 2f
                fillP.color = accent
                canvas.drawCircle(numCx, numCy, 11f, fillP)
                whiteBoldP.textAlign = Paint.Align.CENTER
                whiteBoldP.textSize = 10f
                canvas.drawText("${idx + 1}", numCx, numCy + 3.5f, whiteBoldP)

                // Optional photo thumbnail on opposite edge
                var photoReserve = 12f
                if (stepBmp != null) {
                    val tx = if (ar) MARGIN + 8f else PAGE_W - MARGIN - 56f
                    canvas.drawBitmap(stepBmp, null, RectF(tx, y + 8f, tx + 48f, y + 56f), null)
                    stepBmp.recycle()
                    photoReserve = 64f
                }

                // Floor chip + Title + Detail
                val contentX = if (ar) PAGE_W - MARGIN - 40f else MARGIN + 40f
                val maxChars = if (photoReserve > 20f) 52 else 64
                val floorStr = "[${Strings.formatFloorShort(st.floor, lang)}] "
                val fullTitle = floorStr + st.title + (if (st.stepsCount > 0) " (~${st.stepsCount} ${Strings.t("steps_word", lang)})" else "")
                titleP.textAlign = align
                titleP.textSize = 11.5f
                canvas.drawText(if (fullTitle.length > maxChars) fullTitle.take(maxChars - 1) + "…" else fullTitle, contentX, y + 20f, titleP)

                if (st.detail.isNotEmpty()) {
                    bodyP.textAlign = align
                    bodyP.textSize = 10f
                    val det = if (st.detail.length > maxChars + 8) st.detail.take(maxChars + 7) + "…" else st.detail
                    canvas.drawText(det, contentX, y + 36f, bodyP)
                }

                y += rowH + 7f
            }

            // Final page footer
            bodyP.textSize = 9f
            bodyP.textAlign = Paint.Align.CENTER
            canvas.drawText("Way In Out · Offline Indoor Navigator · Page $pageNum", PAGE_W / 2f, PAGE_H - 18f, bodyP)
            doc.finishPage(page)

            val safeName = "WayInOut_${route.destination.replace(Regex("[^A-Za-z0-9]+"), "_").take(24)}_${mode}.pdf"
            val outFile = CameraFileProvider.getCaptureFile(ctx, safeName)
            FileOutputStream(outFile).use { doc.writeTo(it) }
            return outFile to safeName
        } catch (_: Exception) {
            return null
        } finally {
            doc.close()
        }
    }
}
