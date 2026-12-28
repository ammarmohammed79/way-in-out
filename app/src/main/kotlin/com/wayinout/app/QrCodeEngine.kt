package com.wayinout.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import java.nio.charset.StandardCharsets

/**
 * Pure Kotlin Offline QR Code Encoder (ISO/IEC 18004, Versions 1..20, ECC Level L, Byte Mode).
 */
object QrCodeEngine {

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

    private fun polyMul(p: IntArray, q: IntArray): IntArray {
        val r = IntArray(p.size + q.size - 1)
        for (i in p.indices) {
            for (j in q.indices) {
                r[i + j] = r[i + j] xor gfMul(p[i], q[j])
            }
        }
        return r
    }

    private fun rsGenerator(ecCount: Int): IntArray {
        var g = intArrayOf(1)
        for (i in 0 until ecCount) g = polyMul(g, intArrayOf(1, EXP[i]))
        return g
    }

    private fun rsEncode(data: IntArray, ecCount: Int): IntArray {
        val gen = rsGenerator(ecCount)
        val out = IntArray(data.size + ecCount)
        System.arraycopy(data, 0, out, 0, data.size)
        for (i in data.indices) {
            val coef = out[i]
            if (coef != 0) {
                for (j in 1 until gen.size) {
                    out[i + j] = out[i + j] xor gfMul(gen[j], coef)
                }
            }
        }
        return out.copyOfRange(data.size, out.size)
    }

    // [totalDataCodewords, ecPerBlock, numBlocksGroup1, dataPerBlockG1, numBlocksGroup2, dataPerBlockG2]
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

    private val ALIGN = arrayOf(
        intArrayOf(), intArrayOf(),
        intArrayOf(6, 18), intArrayOf(6, 22), intArrayOf(6, 26), intArrayOf(6, 30), intArrayOf(6, 34),
        intArrayOf(6, 22, 38), intArrayOf(6, 24, 42), intArrayOf(6, 26, 46), intArrayOf(6, 28, 50),
        intArrayOf(6, 30, 54), intArrayOf(6, 32, 58), intArrayOf(6, 34, 62), intArrayOf(6, 26, 46, 66),
        intArrayOf(6, 26, 48, 70), intArrayOf(6, 26, 50, 74), intArrayOf(6, 30, 54, 78),
        intArrayOf(6, 30, 56, 82), intArrayOf(6, 30, 58, 86), intArrayOf(6, 34, 62, 90)
    )

    private fun chooseVersion(byteLen: Int): Int {
        for (v in 1..20) {
            val headerBits = 4 + if (v <= 9) 8 else 16
            val cap = VER_L[v]!![0]
            if (headerBits + byteLen * 8 <= cap * 8) return v
        }
        return -1
    }

    private fun encodeMatrix(text: String): Array<BooleanArray>? {
        val raw = text.toByteArray(StandardCharsets.UTF_8)
        val ver = chooseVersion(raw.size)
        if (ver < 0) return null
        val spec = VER_L[ver]!!
        val totalData = spec[0]
        val ecPerBlock = spec[1]
        val b1 = spec[2]
        val d1 = spec[3]
        val b2 = spec[4]
        val d2 = spec[5]

        val bits = ArrayList<Int>(totalData * 8)
        fun pushBits(v: Int, len: Int) {
            for (i in len - 1 downTo 0) bits.add((v ushr i) and 1)
        }
        pushBits(0b0100, 4)
        pushBits(raw.size, if (ver <= 9) 8 else 16)
        for (b in raw) pushBits(b.toInt() and 0xFF, 8)
        val maxBits = totalData * 8
        for (i in 0 until 4) if (bits.size < maxBits) bits.add(0)
        while (bits.size % 8 != 0) bits.add(0)
        var padIdx = 0
        while (bits.size < maxBits) {
            pushBits(if (padIdx % 2 == 0) 0xEC else 0x11, 8)
            padIdx++
        }

        val dataCW = IntArray(totalData) { idx ->
            var v = 0
            for (b in 0 until 8) v = (v shl 1) or bits[idx * 8 + b]
            v
        }

        val blocks = ArrayList<IntArray>()
        val ecBlocks = ArrayList<IntArray>()
        var off = 0
        for (i in 0 until b1) {
            val blk = dataCW.copyOfRange(off, off + d1)
            off += d1
            blocks.add(blk)
            ecBlocks.add(rsEncode(blk, ecPerBlock))
        }
        for (i in 0 until b2) {
            val blk = dataCW.copyOfRange(off, off + d2)
            off += d2
            blocks.add(blk)
            ecBlocks.add(rsEncode(blk, ecPerBlock))
        }

        val finalBytes = ArrayList<Int>()
        val maxDataLen = maxOf(d1, d2)
        for (i in 0 until maxDataLen) {
            for (blk in blocks) if (i < blk.size) finalBytes.add(blk[i])
        }
        for (i in 0 until ecPerBlock) {
            for (eb in ecBlocks) if (i < eb.size) finalBytes.add(eb[i])
        }

        val size = ver * 4 + 17
        val mat = Array(size) { BooleanArray(size) }
        val isFunc = Array(size) { BooleanArray(size) }

        fun setMod(r: Int, c: Int, dark: Boolean, func: Boolean) {
            if (r in 0 until size && c in 0 until size) {
                mat[r][c] = dark
                if (func) isFunc[r][c] = true
            }
        }

        fun drawFinder(tr: Int, tc: Int) {
            for (r in -1..7) {
                for (c in -1..7) {
                    val rr = tr + r
                    val cc = tc + c
                    if (rr !in 0 until size || cc !in 0 until size) continue
                    val inside = r in 0..6 && c in 0..6
                    val dark = inside && (r == 0 || r == 6 || c == 0 || c == 6 || (r in 2..4 && c in 2..4))
                    setMod(rr, cc, dark, true)
                }
            }
        }

        drawFinder(0, 0)
        drawFinder(0, size - 7)
        drawFinder(size - 7, 0)

        for (i in 8 until size - 8) {
            setMod(6, i, i % 2 == 0, true)
            setMod(i, 6, i % 2 == 0, true)
        }

        val centers = ALIGN[ver]
        for (r in centers) {
            for (c in centers) {
                if ((r == 6 && c == 6) || (r == 6 && c == size - 7) || (r == size - 7 && c == 6)) continue
                for (dr in -2..2) {
                    for (dc in -2..2) {
                        val dark = kotlin.math.abs(dr) == 2 || kotlin.math.abs(dc) == 2 || (dr == 0 && dc == 0)
                        setMod(r + dr, c + dc, dark, true)
                    }
                }
            }
        }

        for (i in 0..8) {
            if (i != 6) {
                isFunc[8][i] = true
                isFunc[i][8] = true
            }
        }
        for (i in size - 8 until size) {
            isFunc[8][i] = true
            isFunc[i][8] = true
        }
        setMod(size - 8, 8, true, true)

        if (ver >= 7) {
            var rem = ver
            for (i in 0 until 12) rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25)
            val vBits = (ver shl 12) or rem
            for (i in 0 until 18) {
                val bit = ((vBits ushr i) and 1) != 0
                val a = size - 11 + (i % 3)
                val b = i / 3
                setMod(a, b, bit, true)
                setMod(b, a, bit, true)
            }
        }

        var bitIdx = 0
        val totalBits = finalBytes.size * 8
        var up = true
        var col = size - 1
        while (col >= 1) {
            if (col == 6) col--
            for (step in 0 until size) {
                val r = if (up) size - 1 - step else step
                for (dc in 0..1) {
                    val c = col - dc
                    if (!isFunc[r][c]) {
                        var dark = false
                        if (bitIdx < totalBits) {
                            dark = ((finalBytes[bitIdx ushr 3] ushr (7 - (bitIdx and 7))) and 1) != 0
                            bitIdx++
                        }
                        if ((r + c) % 2 == 0) dark = !dark
                        mat[r][c] = dark
                    }
                }
            }
            up = !up
            col -= 2
        }

        // Format info: ECC Level L (01), Mask 0 (000) -> 01000
        val fmtData = 0b01000
        var fRem = fmtData
        for (i in 0 until 10) fRem = (fRem shl 1) xor ((fRem ushr 9) * 0x537)
        val fmt = ((fmtData shl 10) or fRem) xor 0x5412

        for (i in 0..5) mat[8][i] = ((fmt ushr (14 - i)) and 1) != 0
        mat[8][7] = ((fmt ushr 8) and 1) != 0
        mat[8][8] = ((fmt ushr 7) and 1) != 0
        mat[7][8] = ((fmt ushr 6) and 1) != 0
        for (i in 9 until 15) mat[14 - i][8] = ((fmt ushr (14 - i)) and 1) != 0
        for (i in 0 until 8) mat[8][size - 1 - i] = ((fmt ushr i) and 1) != 0
        for (i in 8 until 15) mat[size - 15 + i][8] = ((fmt ushr i) and 1) != 0

        return mat
    }

    fun toBitmap(text: String, pxSize: Int = 560): Bitmap? {
        val mat = encodeMatrix(text) ?: return null
        val n = mat.size
        val quiet = 4
        val total = n + quiet * 2
        val bmp = Bitmap.createBitmap(pxSize, pxSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        val paint = Paint().apply {
            color = Color.parseColor("#111111")
            style = Paint.Style.FILL
            isAntiAlias = false
        }
        val cell = pxSize.toFloat() / total
        for (r in 0 until n) {
            for (c in 0 until n) {
                if (mat[r][c]) {
                    val x = (c + quiet) * cell
                    val y = (r + quiet) * cell
                    canvas.drawRect(x, y, x + cell + 0.4f, y + cell + 0.4f, paint)
                }
            }
        }
        return bmp
    }
}
