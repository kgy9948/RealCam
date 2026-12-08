package dev.procam.camera

import java.util.stream.IntStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/** One planar 8-bit YUV 4:2:0 frame (chroma planes are (w+1)/2 x (h+1)/2). */
class YuvFrame(val w: Int, val h: Int, val y: ByteArray, val u: ByteArray, val v: ByteArray) {
    val cw = (w + 1) / 2
    val ch = (h + 1) / 2
}

/** Merge result with 4 extra bits of precision (values are 16x the 8-bit scale). */
class MergedImage(val w: Int, val h: Int, val y: ShortArray, val u: ShortArray, val v: ShortArray, val frames: Int) {
    val cw = (w + 1) / 2
}

/**
 * Burst merge in the spirit of HDR+ (Hasinoff et al. 2016), without any learned model:
 *  1. coarse-to-fine alignment: global shift on a 1/16 pyramid level, then per 64x64 tile on 1/4 and full resolution;
 *  2. robust merge: every 4x4 block of an aligned frame is compared with the reference and its weight falls
 *     to zero when the difference is larger than the sensor noise explains (moving subjects are not ghosted);
 *  3. averaging N frames reduces noise by up to sqrt(N), which is what lets the burst be underexposed for HDR.
 */
class BurstMerger(private val ref: YuvFrame, deghost: Float = 1.25f) {
    val w = ref.w
    val h = ref.h
    private val cw = ref.cw
    private val ch = ref.ch
    private val bw = (w + 3) / 4
    private val bh = (h + 3) / 4
    private val tilesX = (bw + TILE - 1) / TILE
    private val tilesY = (bh + TILE - 1) / TILE

    private val accY = IntArray(w * h)
    private val accU = IntArray(cw * ch)
    private val accV = IntArray(cw * ch)
    private val wsum = IntArray(bw * bh)
    private val refL1: IntArray = down4(ref.y, w, h)
    private val refL2: IntArray = down4i(refL1, bw, bh)
    private val l2w = (bw + 3) / 4
    private val l2h = (bh + 3) / 4

    /** Estimated per-pixel noise standard deviation of the reference (8-bit units). */
    val sigma: Float = estimateNoise()
    private val t1 = deghost * (1.75f * sigma + 1.0f)
    private val t2 = t1 * 2.2f

    var frames = 1; private set
    /** Global shift (x, y) found for the most recent frame, in pixels. */
    var lastGlobal = 0 to 0; private set
    /** Fraction of blocks accepted for the most recent frame (diagnostics). */
    var lastAccepted = 1f; private set

    private val offX = IntArray(tilesX * tilesY)
    private val offY = IntArray(tilesX * tilesY)

    init {
        for (i in 0 until w * h) accY[i] = (ref.y[i].toInt() and 0xFF) * FULL
        for (i in 0 until cw * ch) {
            accU[i] = (ref.u[i].toInt() and 0xFF) * FULL
            accV[i] = (ref.v[i].toInt() and 0xFF) * FULL
        }
        wsum.fill(FULL)
    }

    fun add(alt: YuvFrame) {
        require(alt.w == w && alt.h == h) { "frame size changed" }
        val altL1 = down4(alt.y, w, h)
        val altL2 = down4i(altL1, bw, bh)
        val (gx, gy) = globalShift(altL2)
        lastGlobal = gx * 16 to gy * 16
        alignTiles(alt, altL1, gx * 4, gy * 4)
        lastAccepted = mergeFrame(alt)
        frames++
    }

    fun result(): MergedImage {
        val oy = ShortArray(w * h)
        for (y in 0 until h) {
            val brow = (y shr 2) * bw
            val row = y * w
            for (x in 0 until w) {
                val ws = wsum[brow + (x shr 2)]
                oy[row + x] = ((accY[row + x] * 16 + ws / 2) / ws).toShort()
            }
        }
        val ou = ShortArray(cw * ch)
        val ov = ShortArray(cw * ch)
        for (cy in 0 until ch) {
            val brow = min(cy shr 1, bh - 1) * bw
            for (cx in 0 until cw) {
                val ws = wsum[brow + min(cx shr 1, bw - 1)]
                val i = cy * cw + cx
                ou[i] = ((accU[i] * 16 + ws / 2) / ws).toShort()
                ov[i] = ((accV[i] * 16 + ws / 2) / ws).toShort()
            }
        }
        return MergedImage(w, h, oy, ou, ov, frames)
    }

    // ------------------------------------------------------------------ alignment

    private fun globalShift(altL2: IntArray): Pair<Int, Int> {
        val r = min(GLOBAL_RADIUS, min(l2w, l2h) / 4)
        var best = Long.MAX_VALUE
        var bx = 0; var by = 0
        for (dy in -r..r) for (dx in -r..r) {
            var sad = 0L
            for (y in r until l2h - r) {
                val ro = y * l2w
                val ao = (y + dy) * l2w + dx
                for (x in r until l2w - r) sad += abs(refL2[ro + x] - altL2[ao + x])
            }
            sad += (abs(dx) + abs(dy)).toLong() * 2   // prefer small motion on ties (flat scenes)
            if (sad < best) { best = sad; bx = dx; by = dy }
        }
        return bx to by
    }

    private fun alignTiles(alt: YuvFrame, altL1: IntArray, cx: Int, cy: Int) {
        // Tiles are independent: one tile row per task across all cores.
        IntStream.range(0, tilesY).parallel().forEach { ty -> for (tx in 0 until tilesX) alignTile(alt, altL1, cx, cy, tx, ty) }
    }

    private fun alignTile(alt: YuvFrame, altL1: IntArray, cx: Int, cy: Int, tx: Int, ty: Int) {
        run {
            val bx0 = tx * TILE; val by0 = ty * TILE
            val bx1 = min(bx0 + TILE, bw); val by1 = min(by0 + TILE, bh)
            // 1/4 resolution: +-4 blocks (+-16 px) around the global estimate AND around "no motion"
            // (the 1/16 level can alias on fine repetitive detail, hand shake is usually small).
            var best = Long.MAX_VALUE
            var ox = cx; var oy = cy
            val r = L1_RADIUS
            for (dy in min(cy, 0) - r..max(cy, 0) + r) for (dx in min(cx, 0) - r..max(cx, 0) + r) {
                val nearG = abs(dx - cx) <= r && abs(dy - cy) <= r
                val nearZ = abs(dx) <= r && abs(dy) <= r
                if (!nearG && !nearZ) continue
                var sad = 0L
                for (y in by0 until by1) {
                    val ay = clamp(y + dy, bh)
                    val ro = y * bw
                    val ao = ay * bw
                    for (x in bx0 until bx1) sad += abs(refL1[ro + x] - altL1[ao + clamp(x + dx, bw)])
                    if (sad >= best) break
                }
                sad += min(abs(dx - cx) + abs(dy - cy), abs(dx) + abs(dy)).toLong() * 4
                if (sad < best) { best = sad; ox = dx; oy = dy }
            }
            // full resolution: +-2 px around 4x the coarse estimate, sampled every 2nd pixel
            val px0 = bx0 * 4; val py0 = by0 * 4
            val px1 = min(bx1 * 4, w); val py1 = min(by1 * 4, h)
            var best0 = Long.MAX_VALUE
            var fx = ox * 4; var fy = oy * 4
            for (dy in oy * 4 - 2..oy * 4 + 2) for (dx in ox * 4 - 2..ox * 4 + 2) {
                var sad = 0L
                var y = py0
                while (y < py1) {
                    val ro = y * w
                    val ao = clamp(y + dy, h) * w
                    var x = px0
                    while (x < px1) {
                        sad += abs((ref.y[ro + x].toInt() and 0xFF) - (alt.y[ao + clamp(x + dx, w)].toInt() and 0xFF))
                        x += 2
                    }
                    y += 2
                }
                if (sad < best0) { best0 = sad; fx = dx; fy = dy }
            }
            offX[ty * tilesX + tx] = fx
            offY[ty * tilesX + tx] = fy
        }
    }

    // ------------------------------------------------------------------ robust merge

    private fun mergeFrame(alt: YuvFrame): Float {
        val acceptedPerRow = IntArray(tilesY)
        // Each task owns one tile row of blocks (and therefore its own rows of the accumulators).
        IntStream.range(0, tilesY).parallel().forEach { tr ->
            var accepted = 0
            for (by in tr * TILE until min((tr + 1) * TILE, bh)) mergeBlockRow(alt, by) { accepted++ }
            acceptedPerRow[tr] = accepted
        }
        return acceptedPerRow.sum().toFloat() / (bw * bh)
    }

    private inline fun mergeBlockRow(alt: YuvFrame, by: Int, onAccept: () -> Unit) {
        run {
            val ty = by / TILE
            for (bx in 0 until bw) {
                val t = ty * tilesX + bx / TILE
                val ox = offX[t]; val oy = offY[t]
                val x0 = bx * 4; val y0 = by * 4
                val x1 = min(x0 + 4, w); val y1 = min(y0 + 4, h)
                var diff = 0; var n = 0
                for (y in y0 until y1) {
                    val ro = y * w
                    val ao = clamp(y + oy, h) * w
                    for (x in x0 until x1) {
                        diff += abs((ref.y[ro + x].toInt() and 0xFF) - (alt.y[ao + clamp(x + ox, w)].toInt() and 0xFF))
                        n++
                    }
                }
                val d = diff.toFloat() / n
                val wq = when {
                    d <= t1 -> FULL
                    d >= t2 -> 0
                    else -> (FULL * (t2 - d) / (t2 - t1)).toInt()
                }
                if (wq == 0) continue
                onAccept()
                wsum[by * bw + bx] += wq
                for (y in y0 until y1) {
                    val ro = y * w
                    val ao = clamp(y + oy, h) * w
                    for (x in x0 until x1) accY[ro + x] += wq * (alt.y[ao + clamp(x + ox, w)].toInt() and 0xFF)
                }
                // the 2x2 chroma samples of this block
                val cox = Math.floorDiv(ox, 2); val coy = Math.floorDiv(oy, 2)
                for (cy in (y0 shr 1) until min((y1 + 1) shr 1, ch)) {
                    val ro = cy * cw
                    val ao = clamp(cy + coy, ch) * cw
                    for (cx in (x0 shr 1) until min((x1 + 1) shr 1, cw)) {
                        val ai = ao + clamp(cx + cox, cw)
                        accU[ro + cx] += wq * (alt.u[ai].toInt() and 0xFF)
                        accV[ro + cx] += wq * (alt.v[ai].toInt() and 0xFF)
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ helpers

    /** Robust noise estimate: median absolute Laplacian over a sparse grid (flat areas dominate the median). */
    private fun estimateNoise(): Float {
        val hist = IntArray(1021)
        var count = 0
        var y = 2
        while (y < h - 2) {
            var x = 2 + (y % 5)
            while (x < w - 2) {
                val i = y * w + x
                val c = ref.y[i].toInt() and 0xFF
                val lap = 4 * c - (ref.y[i - 1].toInt() and 0xFF) - (ref.y[i + 1].toInt() and 0xFF) -
                    (ref.y[i - w].toInt() and 0xFF) - (ref.y[i + w].toInt() and 0xFF)
                hist[min(abs(lap), 1020)]++
                count++
                x += 5
            }
            y += 5
        }
        if (count == 0) return 2f
        var acc = 0; var median = 0
        for (i in hist.indices) { acc += hist[i]; if (acc * 2 >= count) { median = i; break } }
        // Laplacian of white noise has std sqrt(20)*sigma; median(|N(0,s)|) = 0.6745 s
        return (median / 0.6745f / sqrt(20f)).coerceIn(0.6f, 12f)
    }

    companion object {
        /** Tile size in 4x4 blocks (64 px). */
        const val TILE = 16
        const val GLOBAL_RADIUS = 6
        const val L1_RADIUS = 4
        const val FULL = 16

        private fun clamp(v: Int, size: Int) = if (v < 0) 0 else if (v >= size) size - 1 else v

        /** 4x4 box downsample of an 8-bit plane. */
        fun down4(src: ByteArray, w: Int, h: Int): IntArray {
            val ow = (w + 3) / 4; val oh = (h + 3) / 4
            val out = IntArray(ow * oh)
            val cnt = IntArray(ow * oh)
            for (y in 0 until h) {
                val ro = (y shr 2) * ow
                val so = y * w
                for (x in 0 until w) {
                    out[ro + (x shr 2)] += src[so + x].toInt() and 0xFF
                    cnt[ro + (x shr 2)]++
                }
            }
            for (i in out.indices) out[i] /= max(1, cnt[i])
            return out
        }

        fun down4i(src: IntArray, w: Int, h: Int): IntArray {
            val ow = (w + 3) / 4; val oh = (h + 3) / 4
            val out = IntArray(ow * oh)
            val cnt = IntArray(ow * oh)
            for (y in 0 until h) for (x in 0 until w) {
                val o = (y shr 2) * ow + (x shr 2)
                out[o] += src[y * w + x]; cnt[o]++
            }
            for (i in out.indices) out[i] /= max(1, cnt[i])
            return out
        }
    }
}

/**
 * Turns a merged (possibly underexposed) frame into display-referred RGB.
 * The burst was shot [ev] stops darker to keep highlights; shadows are brought back up with a
 * highlight-preserving curve (extended Reinhard with the white point at the original clip level).
 */
class ToneMapper(ev: Float) {
    /** Gain applied to RGB for each merged luma value (index = 16x 8-bit luma). */
    private val gain = FloatArray(4096)

    init {
        val g = 2.0.pow(ev.toDouble())
        val wp2 = g * g
        for (i in gain.indices) {
            val y = (i / 16.0 / 255.0).coerceIn(0.0, 1.0)
            if (ev <= 0.01f || y <= 0.0) { gain[i] = if (ev <= 0.01f) 1f else g.pow(1 / 2.2).toFloat(); continue }
            val lin = y.pow(2.2) * g
            val mapped = lin * (1 + lin / wp2) / (1 + lin)
            gain[i] = (mapped.pow(1 / 2.2) / y).toFloat()
        }
    }

    /** Converts one row of [m] to ARGB_8888 (full-range BT.601, as camera YUV / JFIF uses). */
    fun row(m: MergedImage, y: Int, out: IntArray) {
        val w = m.w
        val ro = y * w
        val co = (y shr 1) * m.cw
        for (x in 0 until w) {
            val yy = m.y[ro + x].toInt()
            val ci = co + (x shr 1)
            val u = (m.u[ci] - 2048) / 16f
            val v = (m.v[ci] - 2048) / 16f
            val l = yy / 16f
            val k = gain[yy.coerceIn(0, 4095)]
            val r = (l + 1.402f * v) * k
            val gg = (l - 0.344136f * u - 0.714136f * v) * k
            val b = (l + 1.772f * u) * k
            out[x] = (0xFF shl 24) or (c8(r) shl 16) or (c8(gg) shl 8) or c8(b)
        }
    }

    private fun c8(v: Float): Int = if (v <= 0f) 0 else if (v >= 255f) 255 else (v + 0.5f).toInt()
}
