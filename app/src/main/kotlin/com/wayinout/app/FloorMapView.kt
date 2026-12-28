package com.wayinout.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

class FloorMapView(context: Context) : View(context) {

    private data class Seg(val x1: Float, val y1: Float, val x2: Float, val y2: Float, val sourceIdx: Int)
    private data class MapNode(val x: Float, val y: Float, val sourceIdx: Int, val kind: String, val label: String)
    private data class LandmarkPin(val ax: Float, val ay: Float, val x: Float, val y: Float, val sourceIdx: Int, val label: String)
    private data class FloorGeom(
        val segments: MutableList<Seg> = mutableListOf(),
        val nodes: MutableList<MapNode> = mutableListOf(),
        val landmarks: MutableList<LandmarkPin> = mutableListOf()
    )

    private var route: BuildingRoute? = null
    private var targetFloor: Int = 0
    private var activeSourceIdx: Int? = null
    private var mode: String = "exit"
    private var doneSourceIndices: Set<Int> = emptySet()
    private var lang: String = "en"
    private var colors: ThemeColors = ThemeEngine.colors(AppPrefs(), false)

    private val wallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }

    fun setMapData(
        route: BuildingRoute?,
        targetFloor: Int,
        activeSourceIdx: Int?,
        mode: String,
        doneSourceIndices: Set<Int>,
        lang: String,
        colors: ThemeColors
    ) {
        this.route = route
        this.targetFloor = targetFloor
        this.activeSourceIdx = activeSourceIdx
        this.mode = mode
        this.doneSourceIndices = doneSourceIndices
        this.lang = lang
        this.colors = colors
        invalidate()
    }

    fun getFloorsInRoute(r: BuildingRoute): List<Int> = buildGeometry(r).keys.toList()

    private fun buildGeometry(r: BuildingRoute): LinkedHashMap<Int, FloorGeom> {
        val map = LinkedHashMap<Int, FloorGeom>()
        fun ensure(f: Int): FloorGeom = map.getOrPut(f) { FloorGeom() }

        var curF = r.startFloor
        var x = 0f
        var y = 0f
        var angle = -Math.PI / 2.0
        val baseHeading = r.steps.firstOrNull { it.heading != null }?.heading

        val ar = lang == "ar"
        ensure(curF).nodes.add(MapNode(x, y, -1, "entrance", if (ar) "المدخل" else "Entrance"))

        fun advance(len: Float, idx: Int) {
            val nx = x + (cos(angle) * len).toFloat()
            val ny = y + (sin(angle) * len).toFloat()
            ensure(curF).segments.add(Seg(x, y, nx, ny, idx))
            x = nx
            y = ny
        }

        r.steps.forEachIndexed { idx, s ->
            if (s.heading != null && baseHeading != null && !s.action().isVertical) {
                angle = -Math.PI / 2.0 + Math.toRadians((s.heading - baseHeading).toDouble())
            }
            when (s.type) {
                "straight", "bridge" -> {
                    val len = when {
                        s.stepsCount > 0 -> max(36f, min(115f, s.stepsCount * 2.1f))
                        s.dist == "short" -> 48f
                        s.dist == "long" -> 108f
                        else -> 76f
                    }
                    advance(len, idx)
                    ensure(curF).nodes.add(MapNode(x, y, idx, "point", ""))
                }
                "turn_right" -> {
                    if (s.heading == null) angle += Math.PI / 2.0
                    advance(56f, idx)
                    ensure(curF).nodes.add(MapNode(x, y, idx, "turn", ""))
                }
                "turn_left" -> {
                    if (s.heading == null) angle -= Math.PI / 2.0
                    advance(56f, idx)
                    ensure(curF).nodes.add(MapNode(x, y, idx, "turn", ""))
                }
                "uturn" -> {
                    angle += Math.PI / 2.0
                    advance(28f, idx)
                    angle += Math.PI / 2.0
                    advance(52f, idx)
                    ensure(curF).nodes.add(MapNode(x, y, idx, "turn", ""))
                }
                "intersection" -> {
                    if (s.side == "right") angle += Math.PI / 4.0
                    else if (s.side == "left") angle -= Math.PI / 4.0
                    advance(58f, idx)
                    ensure(curF).nodes.add(MapNode(x, y, idx, "turn", ""))
                }
                "door", "security", "lobby", "parking" -> {
                    advance(34f, idx)
                    val lbl = s.note.take(15).let { if (s.note.length > 15) "$it…" else it }
                    ensure(curF).nodes.add(MapNode(x, y, idx, "door", lbl))
                }
                "landmark" -> {
                    advance(28f, idx)
                    val sideA = when (s.side) {
                        "right" -> angle + Math.PI / 2.0
                        "left" -> angle - Math.PI / 2.0
                        else -> angle
                    }
                    val lx = x + (cos(sideA) * 32.0).toFloat()
                    val ly = y + (sin(sideA) * 32.0).toFloat()
                    val raw = s.note.ifEmpty { Strings.actionLabel("landmark", lang) }
                    val lbl = if (raw.length > 16) raw.take(15) + "…" else raw
                    ensure(curF).landmarks.add(LandmarkPin(x, y, lx, ly, idx, lbl))
                }
                "elevator", "stairs", "escalator", "ramp" -> {
                    val toF = s.toFloor ?: (curF + 1)
                    val sym = when (s.type) {
                        "elevator" -> if (ar) "مصعد" else "Elev"
                        "stairs" -> if (ar) "درج" else "Stairs"
                        "escalator" -> if (ar) "كهربائي" else "Esc"
                        else -> if (ar) "منحدر" else "Ramp"
                    }
                    advance(26f, idx)
                    ensure(curF).nodes.add(MapNode(x, y, idx, "portal-out", "$sym → ${Strings.formatFloorShort(toF, lang)}"))
                    curF = toF
                    x = 0f; y = 0f
                    ensure(curF).nodes.add(MapNode(x, y, idx, "portal-in", "$sym (${Strings.formatFloorShort(toF, lang)})"))
                }
            }
        }
        ensure(curF).nodes.add(MapNode(x, y, r.steps.size, "destination", if (ar) "الوجهة" else "Destination"))
        return map
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val r = route ?: return
        val geom = buildGeometry(r)[targetFloor]
        val dp = resources.displayMetrics.density

        if (geom == null || geom.nodes.isEmpty()) {
            textPaint.color = colors.textMuted
            textPaint.textSize = 13f * dp
            val msg = if (lang == "ar") "سجّل خطوات لمعاينة المخطط" else "Log Steps to preview the floor schematic"
            canvas.drawText(msg, width / 2f, height / 2f, textPaint)
            return
        }

        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (n in geom.nodes) {
            minX = min(minX, n.x); maxX = max(maxX, n.x)
            minY = min(minY, n.y); maxY = max(maxY, n.y)
        }
        for (l in geom.landmarks) {
            minX = min(minX, l.x); maxX = max(maxX, l.x)
            minY = min(minY, l.y); maxY = max(maxY, l.y)
        }

        val padX = 76f
        val padY = 48f
        val spanW = max(180f, (maxX - minX) + padX * 2f)
        val spanH = max(140f, (maxY - minY) + padY * 2f)
        val scale = min((width - 24f * dp) / spanW, (height - 24f * dp) / spanH)
        val cxWorld = (minX + maxX) / 2f
        val cyWorld = (minY + maxY) / 2f
        val cxView = width / 2f
        val cyView = height / 2f

        fun sx(wx: Float): Float = cxView + (wx - cxWorld) * scale
        fun sy(wy: Float): Float = cyView + (wy - cyWorld) * scale

        val accent = if (mode == "go") colors.go else colors.primary

        // 1. Corridor background walls
        wallPaint.color = colors.surfaceHigh
        wallPaint.strokeWidth = max(12f * dp, 16f * scale)
        for (seg in geom.segments) {
            canvas.drawLine(sx(seg.x1), sy(seg.y1), sx(seg.x2), sy(seg.y2), wallPaint)
        }

        // 2. Colored route segments + directional chevrons
        val dash = DashPathEffect(floatArrayOf(6f * dp, 5f * dp), 0f)
        for (seg in geom.segments) {
            val isCur = activeSourceIdx != null && seg.sourceIdx == activeSourceIdx
            val isDone = doneSourceIndices.contains(seg.sourceIdx)
            val col = when {
                isCur -> accent
                isDone -> colors.ok
                activeSourceIdx == null -> accent
                else -> colors.textMuted
            }
            linePaint.color = col
            linePaint.strokeWidth = (if (isCur) 4.5f else 3f) * dp
            linePaint.pathEffect = if (!isCur && !isDone && activeSourceIdx != null) dash else null
            val x1 = sx(seg.x1); val y1 = sy(seg.y1)
            val x2 = sx(seg.x2); val y2 = sy(seg.y2)
            canvas.drawLine(x1, y1, x2, y2, linePaint)

            // Direction chevron at midpoint
            val mx = (x1 + x2) / 2f
            val my = (y1 + y2) / 2f
            var deg = Math.toDegrees(atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())).toFloat()
            if (mode == "exit") deg += 180f
            canvas.save()
            canvas.translate(mx, my)
            canvas.rotate(deg)
            linePaint.pathEffect = null
            linePaint.strokeWidth = 2f * dp
            val p = Path().apply {
                moveTo(-4f * dp, -3.5f * dp)
                lineTo(3f * dp, 0f)
                lineTo(-4f * dp, 3.5f * dp)
            }
            canvas.drawPath(p, linePaint)
            canvas.restore()
        }

        // 3. Landmark pins
        textPaint.textSize = 11f * dp
        for (lm in geom.landmarks) {
            val isCur = activeSourceIdx != null && lm.sourceIdx == activeSourceIdx
            val ax = sx(lm.ax); val ay = sy(lm.ay)
            val lx = sx(lm.x); val ly = sy(lm.y)
            linePaint.color = colors.outlineStrong
            linePaint.strokeWidth = 1.4f * dp
            linePaint.pathEffect = DashPathEffect(floatArrayOf(3f * dp, 2.5f * dp), 0f)
            canvas.drawLine(ax, ay, lx, ly, linePaint)
            linePaint.pathEffect = null

            val rad = (if (isCur) 6.5f else 5f) * dp
            fillPaint.color = colors.surface
            canvas.drawCircle(lx, ly, rad, fillPaint)
            strokePaint.color = if (isCur) accent else colors.ok
            strokePaint.strokeWidth = 2.3f * dp
            canvas.drawCircle(lx, ly, rad, strokePaint)
            textPaint.color = colors.text
            canvas.drawText(lm.label, lx, ly - 10f * dp, textPaint)
        }

        // 4. Nodes (Entrance, Destination, Portals, Doors, Active)
        val ar = lang == "ar"
        for (node in geom.nodes) {
            val nx = sx(node.x)
            val ny = sy(node.y)
            val isCur = activeSourceIdx != null && node.sourceIdx == activeSourceIdx
            if (isCur) {
                fillPaint.color = (accent and 0x00FFFFFF) or 0x44000000
                canvas.drawCircle(nx, ny, 14f * dp, fillPaint)
            }
            when (node.kind) {
                "entrance" -> {
                    fillPaint.color = if (mode == "exit") colors.ok else accent
                    canvas.drawCircle(nx, ny, 7.5f * dp, fillPaint)
                    strokePaint.color = colors.bg; strokePaint.strokeWidth = 2.2f * dp
                    canvas.drawCircle(nx, ny, 7.5f * dp, strokePaint)
                    textPaint.color = colors.text
                    canvas.drawText(if (mode == "exit") (if (ar) "المخرج" else "Exit") else (if (ar) "المدخل" else "Entrance"), nx, ny + 20f * dp, textPaint)
                }
                "destination" -> {
                    fillPaint.color = if (mode == "exit") colors.warn else colors.ok
                    canvas.drawCircle(nx, ny, 7.5f * dp, fillPaint)
                    strokePaint.color = colors.bg; strokePaint.strokeWidth = 2.2f * dp
                    canvas.drawCircle(nx, ny, 7.5f * dp, strokePaint)
                    textPaint.color = colors.text
                    canvas.drawText(if (ar) "الوجهة" else "Destination", nx, ny - 12f * dp, textPaint)
                }
                "portal-out", "portal-in" -> {
                    val half = 7.5f * dp
                    val rect = RectF(nx - half, ny - half, nx + half, ny + half)
                    fillPaint.color = colors.warn
                    canvas.drawRoundRect(rect, 3.5f * dp, 3.5f * dp, fillPaint)
                    strokePaint.color = colors.bg; strokePaint.strokeWidth = 2f * dp
                    canvas.drawRoundRect(rect, 3.5f * dp, 3.5f * dp, strokePaint)
                    textPaint.color = colors.text
                    val ty = if (node.kind == "portal-out") ny - 12f * dp else ny + 20f * dp
                    canvas.drawText(node.label, nx, ty, textPaint)
                }
                "door" -> {
                    val overlaps = geom.nodes.any {
                        (it.kind == "destination" || it.kind == "entrance") && hypot(it.x - node.x, it.y - node.y) < 16f
                    }
                    fillPaint.color = colors.surface
                    canvas.drawCircle(nx, ny, 5.5f * dp, fillPaint)
                    strokePaint.color = if (isCur) accent else colors.text
                    strokePaint.strokeWidth = 2.2f * dp
                    canvas.drawCircle(nx, ny, 5.5f * dp, strokePaint)
                    if (node.label.isNotEmpty() && !overlaps) {
                        textPaint.color = colors.textMuted
                        canvas.drawText(node.label, nx, ny - 10f * dp, textPaint)
                    }
                }
                else -> if (isCur) {
                    fillPaint.color = accent
                    canvas.drawCircle(nx, ny, 6.5f * dp, fillPaint)
                    strokePaint.color = colors.bg; strokePaint.strokeWidth = 2f * dp
                    canvas.drawCircle(nx, ny, 6.5f * dp, strokePaint)
                }
            }
        }
    }
}
