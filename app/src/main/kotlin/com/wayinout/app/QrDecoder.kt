package com.wayinout.app

import android.graphics.Bitmap
import java.nio.charset.StandardCharsets
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Pure Kotlin 100% Offline QR Code Decoder (ISO/IEC 18004, Versions 1..20, ECC Levels L/M, Byte Mode).
 * Includes adaptive integral-image binarization, 1:1:3:1:1 finder pattern detection,
 * alignment-assisted perspective sampling, BCH format decoding, and GF(256) Reed-Solomon error correction.
 */
object QrDecoder {

    private val EXP = IntArray(512)
    private val LOG = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            EXP[i] = x
            LOG[x] = i
            x = x shl 1
            if (x >= 256) x = x xor 0x11d
        }
        for (i in 255 until 512) EXP[i] = EXP[i - 255]
    }

    private fun gfMul(a: Int, b: Int): Int = if (a == 0 || b == 0) 0 else EXP[LOG[a] + LOG[b]]
    private fun gfDiv(a: Int, b: Int): Int = if (a == 0) 0 else EXP[LOG[a] - LOG[b] + 255]

    // [totalDataCodewords, ecPerBlock, b1, d1, b2, d2] for ECC L (format ecc=1) and ECC M (format ecc=0)
    private val VER_L = arrayOf(
        null,
        intArrayOf(19, 7, 1, 19, 0, 0),
        intArrayOf(34, 10, 1, 34, 0, 0),
        intArrayOf(55, 15, 1, 55, 0, 0),
        intArrayOf(80, 20, 1, 80, 0, 0),
        intArrayOf(108, 26, 1, 108, 0, 0),
        intArrayOf(136, 18, 2, 68, 0, 0),
        intArrayOf(156, 20, 2, 78, 0, 0),
        intArrayOf(194, 24, 2, 97, 0, 0),
        intArrayOf(232, 30, 2, 116, 0, 0),
        intArrayOf(274, 18, 2, 68, 2, 69),
        intArrayOf(324, 20, 4, 81, 0, 0),
        intArrayOf(370, 24, 2, 92, 2, 93),
        intArrayOf(428, 26, 4, 107, 0, 0),
        intArrayOf(461, 30, 3, 115, 1, 116),
        intArrayOf(523, 22, 5, 87, 1, 88),
        intArrayOf(589, 24, 5, 98, 1, 99),
        intArrayOf(647, 28, 1, 107, 5, 108),
        intArrayOf(721, 30, 5, 120, 1, 121),
        intArrayOf(795, 28, 3, 113, 4, 114),
        intArrayOf(861, 28, 3, 107, 5, 108)
    )

    private val VER_M = arrayOf(
        null,
        intArrayOf(16, 10, 1, 16, 0, 0),
        intArrayOf(28, 16, 1, 28, 0, 0),
        intArrayOf(44, 26, 1, 44, 0, 0),
        intArrayOf(64, 18, 2, 32, 0, 0),
        intArrayOf(86, 24, 2, 43, 0, 0),
        intArrayOf(108, 16, 4, 27, 0, 0),
        intArrayOf(124, 18, 4, 31, 0, 0),
        intArrayOf(154, 22, 2, 38, 2, 39),
        intArrayOf(182, 22, 3, 36, 2, 37),
        intArrayOf(216, 26, 4, 43, 1, 44),
        intArrayOf(254, 30, 1, 50, 4, 51),
        intArrayOf(290, 22, 6, 36, 2, 37),
        intArrayOf(334, 22, 8, 37, 1, 38),
        intArrayOf(365, 24, 4, 40, 5, 41),
        intArrayOf(415, 24, 5, 41, 5, 42),
        intArrayOf(453, 28, 7, 45, 3, 46),
        intArrayOf(507, 28, 10, 46, 1, 47),
        intArrayOf(563, 26, 9, 43, 4, 44),
        intArrayOf(627, 26, 3, 44, 11, 45),
        intArrayOf(669, 26, 3, 41, 13, 42)
    )

    private val ALIGN = arrayOf(
        intArrayOf(), intArrayOf(),
        intArrayOf(6, 18), intArrayOf(6, 22), intArrayOf(6, 26), intArrayOf(6, 30), intArrayOf(6, 34),
        intArrayOf(6, 22, 38), intArrayOf(6, 24, 42), intArrayOf(6, 26, 46), intArrayOf(6, 28, 50),
        intArrayOf(6, 30, 54), intArrayOf(6, 32, 58), intArrayOf(6, 34, 62), intArrayOf(6, 26, 46, 66),
        intArrayOf(6, 26, 48, 70), intArrayOf(6, 26, 50, 74), intArrayOf(6, 30, 54, 78),
        intArrayOf(6, 30, 56, 82), intArrayOf(6, 30, 58, 86), intArrayOf(6, 34, 62, 90)
    )

    private val VALID_FORMATS = IntArray(32) { d ->
        var r = d
        for (i in 0 until 10) r = (r shl 1) xor ((r ushr 9) * 0x537)
        ((d shl 10) or r) xor 0x5412
    }

    data class Finder(var x: Float, var y: Float, var modSize: Float, var count: Int = 1)

    fun decodeBitmap(bmp: Bitmap): String? {
        val w = bmp.width
        val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        val luma = ByteArray(w * h) { i ->
            val p = px[i]
            val r = (p ushr 16) and 0xFF
            val g = (p ushr 8) and 0xFF
            val b = p and 0xFF
            ((r * 77 + g * 150 + b * 29) ushr 8).toByte()
        }
        return decodeLuma(luma, w, h)
    }

    fun decodeLuma(luma: ByteArray, w: Int, h: Int): String? {
        if (w < 64 || h < 64 || luma.size < w * h) return null
        val bin = binarizeAdaptive(luma, w, h)
        val finders = detectFinders(bin, w, h)
        if (finders.size < 3) return null

        // Order top-3 strongest finders into (BL, TL, TR) using largest triangle distance
        val top = finders.sortedByDescending { it.count }.take(6)
        for (i in 0 until top.size) {
            for (j in i + 1 until top.size) {
                for (k in j + 1 until top.size) {
                    val res = tryDecodeTriple(bin, w, h, top[i], top[j], top[k])
                    if (res != null) return res
                }
            }
        }
        return null
    }

    private fun binarizeAdaptive(luma: ByteArray, w: Int, h: Int): BooleanArray {
        val integral = IntArray((w + 1) * (h + 1))
        val stride = w + 1
        for (y in 0 until h) {
            var rowSum = 0
            val yOff = y * w
            val iRow = (y + 1) * stride
            val pRow = y * stride
            for (x in 0 until w) {
                rowSum += luma[yOff + x].toInt() and 0xFF
                integral[iRow + x + 1] = integral[pRow + x + 1] + rowSum
            }
        }
        val radius = maxOf(14, minOf(w, h) / 8)
        val out = BooleanArray(w * h)
        for (y in 0 until h) {
            val y1 = maxOf(0, y - radius)
            val y2 = minOf(h, y + radius + 1)
            val off = y * w
            val r1 = y1 * stride
            val r2 = y2 * stride
            for (x in 0 until w) {
                val x1 = maxOf(0, x - radius)
                val x2 = minOf(w, x + radius + 1)
                val area = (x2 - x1) * (y2 - y1)
                val sum = integral[r2 + x2] - integral[r1 + x2] - integral[r2 + x1] + integral[r1 + x1]
                val mean = sum / area
                val v = luma[off + x].toInt() and 0xFF
                out[off + x] = v < (mean - 6)
            }
        }
        return out
    }

    private fun checkRatio(c: IntArray): Boolean {
        val total = c[0] + c[1] + c[2] + c[3] + c[4]
        if (total < 7) return false
        val mod = total / 7f
        val maxVar = mod * 0.65f
        return abs(mod - c[0]) < maxVar &&
            abs(mod - c[1]) < maxVar &&
            abs(3f * mod - c[2]) < 3f * maxVar &&
            abs(mod - c[3]) < maxVar &&
            abs(mod - c[4]) < maxVar
    }

    private fun detectFinders(bin: BooleanArray, w: Int, h: Int): List<Finder> {
        val clusters = mutableListOf<Finder>()
        val rowStep = maxOf(1, h / 220)
        val state = IntArray(5)
        var y = rowStep
        while (y < h - 1) {
            state.fill(0)
            var cur = 0
            val off = y * w
            for (x in 0 until w) {
                if (bin[off + x]) {
                    if (cur % 2 == 1) cur++
                    state[cur]++
                } else {
                    if (cur % 2 == 0) {
                        if (cur == 4) {
                            if (checkRatio(state)) {
                                val total = state[0] + state[1] + state[2] + state[3] + state[4]
                                val cx = x - state[4] - state[3] - state[2] / 2f
                                val estMod = total / 7f
                                val cy = crossCheckVertical(bin, w, h, y, cx.toInt(), state[2], total)
                                if (cy >= 0f) {
                                    val cx2 = crossCheckHorizontal(bin, w, h, cx.toInt(), cy.toInt(), state[2], total)
                                    if (cx2 >= 0f) {
                                        mergeCluster(clusters, cx2, cy, estMod)
                                    }
                                }
                                state.fill(0)
                                cur = 0
                            } else {
                                state[0] = state[2]; state[1] = state[3]; state[2] = state[4]
                                state[3] = 1; state[4] = 0; cur = 3
                            }
                        } else {
                            cur++
                            state[cur]++
                        }
                    } else {
                        state[cur]++
                    }
                }
            }
            if (cur == 4 && checkRatio(state)) {
                val total = state[0] + state[1] + state[2] + state[3] + state[4]
                val cx = w - state[4] - state[3] - state[2] / 2f
                val cy = crossCheckVertical(bin, w, h, y, cx.toInt(), state[2], total)
                if (cy >= 0f) mergeCluster(clusters, cx, cy, total / 7f)
            }
            y += rowStep
        }
        return clusters.filter { it.count >= 2 }
    }

    private fun crossCheckVertical(bin: BooleanArray, w: Int, h: Int, startY: Int, cx: Int, maxCenter: Int, origTotal: Int): Float {
        if (cx !in 0 until w) return -1f
        val c = IntArray(5)
        var y = startY
        while (y >= 0 && bin[y * w + cx]) { c[2]++; y-- }
        if (y < 0) return -1f
        while (y >= 0 && !bin[y * w + cx] && c[1] <= maxCenter) { c[1]++; y-- }
        if (y < 0 || c[1] > maxCenter) return -1f
        while (y >= 0 && bin[y * w + cx] && c[0] <= maxCenter) { c[0]++; y-- }
        if (c[0] > maxCenter) return -1f

        y = startY + 1
        while (y < h && bin[y * w + cx]) { c[2]++; y++ }
        if (y == h) return -1f
        while (y < h && !bin[y * w + cx] && c[3] <= maxCenter) { c[3]++; y++ }
        if (y == h || c[3] > maxCenter) return -1f
        while (y < h && bin[y * w + cx] && c[4] <= maxCenter) { c[4]++; y++ }
        if (c[4] > maxCenter) return -1f

        val total = c[0] + c[1] + c[2] + c[3] + c[4]
        if (5 * abs(total - origTotal) >= 2 * origTotal) return -1f
        return if (checkRatio(c)) y - c[4] - c[3] - c[2] / 2f else -1f
    }

    private fun crossCheckHorizontal(bin: BooleanArray, w: Int, h: Int, startX: Int, cy: Int, maxCenter: Int, origTotal: Int): Float {
        if (cy !in 0 until h) return -1f
        val off = cy * w
        val c = IntArray(5)
        var x = startX
        while (x >= 0 && bin[off + x]) { c[2]++; x-- }
        if (x < 0) return -1f
        while (x >= 0 && !bin[off + x] && c[1] <= maxCenter) { c[1]++; x-- }
        if (x < 0 || c[1] > maxCenter) return -1f
        while (x >= 0 && bin[off + x] && c[0] <= maxCenter) { c[0]++; x-- }
        if (c[0] > maxCenter) return -1f

        x = startX + 1
        while (x < w && bin[off + x]) { c[2]++; x++ }
        if (x == w) return -1f
        while (x < w && !bin[off + x] && c[3] <= maxCenter) { c[3]++; x++ }
        if (x == w || c[3] > maxCenter) return -1f
        while (x < w && bin[off + x] && c[4] <= maxCenter) { c[4]++; x++ }
        if (c[4] > maxCenter) return -1f

        val total = c[0] + c[1] + c[2] + c[3] + c[4]
        if (5 * abs(total - origTotal) >= 2 * origTotal) return -1f
        return if (checkRatio(c)) x - c[4] - c[3] - c[2] / 2f else -1f
    }

    private fun mergeCluster(list: MutableList<Finder>, x: Float, y: Float, mod: Float) {
        for (f in list) {
            if (abs(f.x - x) <= mod * 2f && abs(f.y - y) <= mod * 2f && abs(f.modSize - mod) <= maxOf(1.5f, mod * 0.5f)) {
                val n = f.count + 1
                f.x = (f.x * f.count + x) / n
                f.y = (f.y * f.count + y) / n
                f.modSize = (f.modSize * f.count + mod) / n
                f.count = n
                return
            }
        }
        list.add(Finder(x, y, mod, 1))
    }

    private fun tryDecodeTriple(bin: BooleanArray, w: Int, h: Int, a: Finder, b: Finder, c: Finder): String? {
        val dab = hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble())
        val dbc = hypot((b.x - c.x).toDouble(), (b.y - c.y).toDouble())
        val dca = hypot((c.x - a.x).toDouble(), (c.y - a.y).toDouble())

        var tl: Finder
        var p1: Finder
        var p2: Finder
        when {
            dbc >= dab && dbc >= dca -> { tl = a; p1 = b; p2 = c }
            dca >= dab && dca >= dbc -> { tl = b; p1 = a; p2 = c }
            else -> { tl = c; p1 = a; p2 = b }
        }
        // Cross product to determine TR vs BL: (TR - TL) x (BL - TL) > 0 in screen coordinates (y down)
        val cross = (p1.x - tl.x) * (p2.y - tl.y) - (p1.y - tl.y) * (p2.x - tl.x)
        val tr = if (cross > 0f) p1 else p2
        val bl = if (cross > 0f) p2 else p1

        val avgMod = (tl.modSize + tr.modSize + bl.modSize) / 3f
        if (avgMod < 1.2f) return null

        val distTop = hypot((tr.x - tl.x).toDouble(), (tr.y - tl.y).toDouble()).toFloat()
        val distLeft = hypot((bl.x - tl.x).toDouble(), (bl.y - tl.y).toDouble()).toFloat()
        if (distTop < avgMod * 10f || distLeft < avgMod * 10f) return null
        val ratio = distTop / distLeft
        if (ratio !in 0.72f..1.38f) return null

        val estDim = ((distTop + distLeft) / (2f * avgMod)).roundToInt() + 7
        val baseVer = ((estDim - 17) / 4f).roundToInt().coerceIn(1, 20)

        // Try baseVer and +/-1 in case of slight perspective foreshortening
        val candidates = listOf(baseVer, baseVer - 1, baseVer + 1).filter { it in 1..20 }.distinct()
        for (ver in candidates) {
            val size = ver * 4 + 17
            // 1. Try fast exact affine sampling first
            val affineMat = sampleMatrix(bin, w, h, tl, tr, bl, size, avgMod, useHomography = false)
            decodeMatrix(affineMat, ver)?.let { return it }
            // 2. Try alignment-assisted perspective homography for tilted camera frames
            if (size >= 25) {
                val perspMat = sampleMatrix(bin, w, h, tl, tr, bl, size, avgMod, useHomography = true)
                decodeMatrix(perspMat, ver)?.let { return it }
            }
        }
        return null
    }

    private fun sampleMatrix(
        bin: BooleanArray,
        w: Int,
        h: Int,
        tl: Finder,
        tr: Finder,
        bl: Finder,
        size: Int,
        avgMod: Float,
        useHomography: Boolean
    ): Array<BooleanArray> {
        val span = (size - 7).toFloat()
        val ux = (tr.x - tl.x) / span
        val uy = (tr.y - tl.y) / span
        val vx = (bl.x - tl.x) / span
        val vy = (bl.y - tl.y) / span

        val mat = Array(size) { BooleanArray(size) }
        if (useHomography && size >= 25) {
            val estBrX = tl.x + ux * (size - 10f) + vx * (size - 10f)
            val estBrY = tl.y + uy * (size - 10f) + vy * (size - 10f)
            val refined = findAlignmentCenter(bin, w, h, estBrX, estBrY, avgMod)
            if (refined != null) {
                val H = computeHomography(
                    3.5f, 3.5f, tl.x, tl.y,
                    size - 3.5f, 3.5f, tr.x, tr.y,
                    3.5f, size - 3.5f, bl.x, bl.y,
                    size - 6.5f, size - 6.5f, refined.first, refined.second
                )
                if (H != null) {
                    for (r in 0 until size) {
                        val my = r + 0.5f
                        for (c in 0 until size) {
                            val mx = c + 0.5f
                            val denom = H[6] * mx + H[7] * my + 1.0
                            if (abs(denom) > 1e-6) {
                                val ix = ((H[0] * mx + H[1] * my + H[2]) / denom).roundToInt()
                                val iy = ((H[3] * mx + H[4] * my + H[5]) / denom).roundToInt()
                                if (ix in 0 until w && iy in 0 until h) {
                                    mat[r][c] = bin[iy * w + ix]
                                }
                            }
                        }
                    }
                    return mat
                }
            }
        }

        for (r in 0 until size) {
            val dr = r + 0.5f - 3.5f
            for (c in 0 until size) {
                val dc = c + 0.5f - 3.5f
                val ix = (tl.x + ux * dc + vx * dr).roundToInt()
                val iy = (tl.y + uy * dc + vy * dr).roundToInt()
                if (ix in 0 until w && iy in 0 until h) {
                    mat[r][c] = bin[iy * w + ix]
                }
            }
        }
        return mat
    }

    private fun findAlignmentCenter(bin: BooleanArray, w: Int, h: Int, estX: Float, estY: Float, mod: Float): Pair<Float, Float>? {
        val searchR = (mod * 4.5f).roundToInt().coerceIn(8, 60)
        val x0 = maxOf(2, estX.roundToInt() - searchR)
        val x1 = minOf(w - 3, estX.roundToInt() + searchR)
        val y0 = maxOf(2, estY.roundToInt() - searchR)
        val y1 = minOf(h - 3, estY.roundToInt() + searchR)
        val c = IntArray(3)
        for (y in y0..y1) {
            val off = y * w
            c.fill(0)
            var state = 0
            for (x in x0..x1) {
                val dark = bin[off + x]
                when (state) {
                    0 -> if (!dark) c[0]++ else { if (c[0] > 0) { state = 1; c[1] = 1 } }
                    1 -> if (dark) c[1]++ else { state = 2; c[2] = 1 }
                    2 -> if (!dark) c[2]++ else {
                        if (abs(c[0] - mod) < mod * 0.7f && abs(c[1] - mod) < mod * 0.7f && abs(c[2] - mod) < mod * 0.7f) {
                            val cx = x - c[2] - c[1] / 2f
                            // Quick vertical check: center should be dark, 1 mod up/down light, 2 mod up/down dark
                            val m1 = mod.roundToInt().coerceAtLeast(1)
                            val m2 = (mod * 2f).roundToInt().coerceAtLeast(2)
                            val ixc = cx.roundToInt()
                            if (y - m2 >= 0 && y + m2 < h && ixc in 0 until w) {
                                if (bin[y * w + ixc] && !bin[(y - m1) * w + ixc] && !bin[(y + m1) * w + ixc] &&
                                    bin[(y - m2) * w + ixc] && bin[(y + m2) * w + ixc]
                                ) {
                                    return cx to y.toFloat()
                                }
                            }
                        }
                        c[0] = c[2]; c[1] = 1; c[2] = 0; state = 1
                    }
                }
            }
        }
        return null
    }

    private fun computeHomography(
        x0: Float, y0: Float, u0: Float, v0: Float,
        x1: Float, y1: Float, u1: Float, v1: Float,
        x2: Float, y2: Float, u2: Float, v2: Float,
        x3: Float, y3: Float, u3: Float, v3: Float
    ): DoubleArray? {
        val xs = doubleArrayOf(x0.toDouble(), x1.toDouble(), x2.toDouble(), x3.toDouble())
        val ys = doubleArrayOf(y0.toDouble(), y1.toDouble(), y2.toDouble(), y3.toDouble())
        val us = doubleArrayOf(u0.toDouble(), u1.toDouble(), u2.toDouble(), u3.toDouble())
        val vs = doubleArrayOf(v0.toDouble(), v1.toDouble(), v2.toDouble(), v3.toDouble())
        val a = Array(8) { DoubleArray(9) }
        for (i in 0 until 4) {
            a[2 * i][0] = xs[i]; a[2 * i][1] = ys[i]; a[2 * i][2] = 1.0
            a[2 * i][6] = -xs[i] * us[i]; a[2 * i][7] = -ys[i] * us[i]; a[2 * i][8] = us[i]
            a[2 * i + 1][3] = xs[i]; a[2 * i + 1][4] = ys[i]; a[2 * i + 1][5] = 1.0
            a[2 * i + 1][6] = -xs[i] * vs[i]; a[2 * i + 1][7] = -ys[i] * vs[i]; a[2 * i + 1][8] = vs[i]
        }
        for (col in 0 until 8) {
            var pivot = col
            for (r in col + 1 until 8) if (abs(a[r][col]) > abs(a[pivot][col])) pivot = r
            if (abs(a[pivot][col]) < 1e-9) return null
            val tmp = a[col]; a[col] = a[pivot]; a[pivot] = tmp
            val div = a[col][col]
            for (c in col..8) a[col][c] /= div
            for (r in 0 until 8) {
                if (r != col) {
                    val f = a[r][col]
                    for (c in col..8) a[r][c] -= f * a[col][c]
                }
            }
        }
        return DoubleArray(8) { i -> a[i][8] }
    }

    private fun decodeMatrix(mat: Array<BooleanArray>, ver: Int): String? {
        val size = mat.size
        // Read format info copy 1 (top-left) and copy 2 (split)
        var fmt1 = 0
        for (i in 0..5) fmt1 = (fmt1 shl 1) or if (mat[8][i]) 1 else 0
        fmt1 = (fmt1 shl 1) or if (mat[8][7]) 1 else 0
        fmt1 = (fmt1 shl 1) or if (mat[8][8]) 1 else 0
        fmt1 = (fmt1 shl 1) or if (mat[7][8]) 1 else 0
        for (i in 5 downTo 0) fmt1 = (fmt1 shl 1) or if (mat[i][8]) 1 else 0

        var fmt2 = 0
        for (i in 0 until 7) fmt2 = (fmt2 shl 1) or if (mat[size - 1 - i][8]) 1 else 0
        for (i in 7 downTo 0) fmt2 = (fmt2 shl 1) or if (mat[8][size - 1 - i]) 1 else 0

        var bestFmtIdx = -1
        var bestDist = 4
        for (idx in VALID_FORMATS.indices) {
            val d1 = Integer.bitCount(fmt1 xor VALID_FORMATS[idx])
            val d2 = Integer.bitCount(fmt2 xor VALID_FORMATS[idx])
            val d = minOf(d1, d2)
            if (d < bestDist) {
                bestDist = d
                bestFmtIdx = idx
            }
        }
        if (bestFmtIdx < 0) return null
        val eccBits = (bestFmtIdx ushr 3) and 3 // 01=L, 00=M, 11=Q, 10=H
        val maskId = bestFmtIdx and 7

        val spec = when (eccBits) {
            1 -> VER_L[ver]
            0 -> VER_M[ver]
            else -> return null
        } ?: return null

        val isFunc = buildFunctionMask(ver, size)
        val totalCodewords = spec[0] + spec[1] * (spec[2] + spec[4])
        val rawCW = IntArray(totalCodewords)
        var bitCount = 0
        var cwIdx = 0
        var curByte = 0

        var up = true
        var col = size - 1
        while (col >= 1 && cwIdx < totalCodewords) {
            if (col == 6) col--
            for (step in 0 until size) {
                val r = if (up) size - 1 - step else step
                for (dc in 0..1) {
                    val c = col - dc
                    if (!isFunc[r][c] && cwIdx < totalCodewords) {
                        var bit = mat[r][c]
                        if (applyMask(maskId, r, c)) bit = !bit
                        curByte = (curByte shl 1) or if (bit) 1 else 0
                        bitCount++
                        if (bitCount == 8) {
                            rawCW[cwIdx++] = curByte
                            curByte = 0
                            bitCount = 0
                        }
                    }
                }
            }
            up = !up
            col -= 2
        }
        if (cwIdx < totalCodewords) return null

        // De-interleave blocks & RS error-correct each block
        val ecPerBlock = spec[1]
        val b1 = spec[2]; val d1 = spec[3]
        val b2 = spec[4]; val d2 = spec[5]
        val numBlocks = b1 + b2
        val blocks = Array(numBlocks) { i -> IntArray((if (i < b1) d1 else d2) + ecPerBlock) }
        val dataLens = IntArray(numBlocks) { i -> if (i < b1) d1 else d2 }

        var ptr = 0
        val maxD = maxOf(d1, d2)
        for (pos in 0 until maxD) {
            for (b in 0 until numBlocks) {
                if (pos < dataLens[b]) blocks[b][pos] = rawCW[ptr++]
            }
        }
        for (pos in 0 until ecPerBlock) {
            for (b in 0 until numBlocks) {
                blocks[b][dataLens[b] + pos] = rawCW[ptr++]
            }
        }

        val dataBytes = ArrayList<Int>(spec[0])
        for (b in 0 until numBlocks) {
            if (!rsCorrect(blocks[b], ecPerBlock)) return null
            for (i in 0 until dataLens[b]) dataBytes.add(blocks[b][i])
        }

        return parseByteModeStream(dataBytes, ver)
    }

    private fun applyMask(maskId: Int, r: Int, c: Int): Boolean = when (maskId) {
        0 -> (r + c) % 2 == 0
        1 -> r % 2 == 0
        2 -> c % 3 == 0
        3 -> (r + c) % 3 == 0
        4 -> (r / 2 + c / 3) % 2 == 0
        5 -> (r * c) % 2 + (r * c) % 3 == 0
        6 -> ((r * c) % 2 + (r * c) % 3) % 2 == 0
        else -> ((r + c) % 2 + (r * c) % 3) % 2 == 0
    }

    private fun buildFunctionMask(ver: Int, size: Int): Array<BooleanArray> {
        val f = Array(size) { BooleanArray(size) }
        fun markFinder(tr: Int, tc: Int) {
            for (r in -1..7) for (c in -1..7) {
                val rr = tr + r; val cc = tc + c
                if (rr in 0 until size && cc in 0 until size) f[rr][cc] = true
            }
        }
        markFinder(0, 0); markFinder(0, size - 7); markFinder(size - 7, 0)
        for (i in 8 until size - 8) { f[6][i] = true; f[i][6] = true }
        val centers = ALIGN[ver]
        for (r in centers) for (c in centers) {
            if ((r == 6 && c == 6) || (r == 6 && c == size - 7) || (r == size - 7 && c == 6)) continue
            for (dr in -2..2) for (dc in -2..2) f[r + dr][c + dc] = true
        }
        for (i in 0..8) { f[8][i] = true; f[i][8] = true }
        for (i in size - 8 until size) { f[8][i] = true; f[i][8] = true }
        if (ver >= 7) {
            for (i in 0 until 18) {
                val a = size - 11 + (i % 3)
                val b = i / 3
                f[a][b] = true; f[b][a] = true
            }
        }
        return f
    }

    /**
     * Reed-Solomon Berlekamp-Massey + Chien search + Forney error correction over GF(256).
     */
    private fun rsCorrect(cw: IntArray, ecCount: Int): Boolean {
        val n = cw.size
        val syn = IntArray(ecCount)
        var hasErr = false
        for (i in 0 until ecCount) {
            var s = 0
            val alpha = EXP[i]
            for (b in cw) s = gfMul(s, alpha) xor b
            syn[i] = s
            if (s != 0) hasErr = true
        }
        if (!hasErr) return true

        // Berlekamp-Massey
        var sigma = IntArray(ecCount + 1).apply { this[0] = 1 }
        var oldSigma = IntArray(ecCount + 1).apply { this[0] = 1 }
        var errCount = 0
        var m = 1
        var bVal = 1
        for (i in 0 until ecCount) {
            var d = syn[i]
            for (j in 1..errCount) d = d xor gfMul(sigma[j], syn[i - j])
            if (d == 0) {
                m++
            } else {
                val temp = sigma.copyOf()
                val scale = gfDiv(d, bVal)
                for (j in 0 until oldSigma.size) {
                    if (j + m < sigma.size && oldSigma[j] != 0) {
                        sigma[j + m] = sigma[j + m] xor gfMul(scale, oldSigma[j])
                    }
                }
                if (2 * errCount <= i) {
                    errCount = i + 1 - errCount
                    oldSigma = temp
                    bVal = d
                    m = 1
                } else {
                    m++
                }
            }
        }
        if (errCount > ecCount / 2) return false

        // Chien search for error positions
        val errPos = IntArray(errCount)
        var found = 0
        for (i in 0 until n) {
            val xInv = EXP[255 - i]
            var eval = 1
            var xPow = 1
            for (j in 1..errCount) {
                xPow = gfMul(xPow, xInv)
                eval = eval xor gfMul(sigma[j], xPow)
            }
            if (eval == 0) {
                if (found >= errCount) return false
                errPos[found++] = i
            }
        }
        if (found != errCount) return false

        // Error evaluator polynomial Omega = (S * Sigma) mod x^ecCount
        val omega = IntArray(ecCount)
        for (i in 0 until ecCount) {
            var v = 0
            for (j in 0..minOf(i, errCount)) v = v xor gfMul(sigma[j], syn[i - j])
            omega[i] = v
        }

        // Forney algorithm
        for (k in 0 until errCount) {
            val pos = errPos[k]
            val xInv = EXP[255 - pos]
            var num = 0
            var xPow = 1
            for (j in 0 until ecCount) {
                num = num xor gfMul(omega[j], xPow)
                xPow = gfMul(xPow, xInv)
            }
            var den = 0
            xPow = 1
            var j = 1
            while (j <= errCount) {
                den = den xor gfMul(sigma[j], xPow)
                xPow = gfMul(xPow, gfMul(xInv, xInv))
                j += 2
            }
            if (den == 0) return false
            val errMag = gfMul(EXP[pos], gfDiv(num, den))
            val idx = n - 1 - pos
            if (idx !in 0 until n) return false
            cw[idx] = cw[idx] xor errMag
        }
        return true
    }

    private fun parseByteModeStream(bytes: List<Int>, ver: Int): String? {
        var bitPos = 0
        val totalBits = bytes.size * 8
        fun readBits(count: Int): Int {
            if (bitPos + count > totalBits) return -1
            var v = 0
            for (i in 0 until count) {
                val bIdx = bitPos ushr 3
                val bOff = 7 - (bitPos and 7)
                v = (v shl 1) or ((bytes[bIdx] ushr bOff) and 1)
                bitPos++
            }
            return v
        }

        val sb = StringBuilder()
        while (bitPos + 4 <= totalBits) {
            val mode = readBits(4)
            if (mode == 0) break // terminator
            if (mode == 0b0100) { // Byte mode
                val countBits = if (ver <= 9) 8 else 16
                val len = readBits(countBits)
                if (len < 0 || bitPos + len * 8 > totalBits) return null
                val out = ByteArray(len)
                for (i in 0 until len) out[i] = readBits(8).toByte()
                sb.append(String(out, StandardCharsets.UTF_8))
            } else {
                return null
            }
        }
        val res = sb.toString()
        return if (res.isEmpty()) null else res
    }
}
