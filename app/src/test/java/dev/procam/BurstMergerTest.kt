package dev.procam

import dev.procam.camera.BurstMerger
import dev.procam.camera.ToneMapper
import dev.procam.camera.YuvFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class BurstMergerTest {
    private val W = 640
    private val H = 480

    /** Clean synthetic scene with edges, gradients and fine texture, sampled at a (sub)pixel shift. */
    private fun scene(x: Int, y: Int): Int {
        val base = 60 + (x * 120 / W) + (y * 40 / H)
        val stripes = if (((x / 23) + (y / 31)) % 2 == 0) 35 else -10
        val tex = (18 * sin(x * 0.21) * sin(y * 0.17)).toInt()
        val disc = if ((x - 400) * (x - 400) + (y - 200) * (y - 200) < 60 * 60) 70 else 0
        return (base + stripes + tex + disc).coerceIn(0, 255)
    }

    private fun frame(dx: Int, dy: Int, noise: Double, rnd: Random, ghost: Boolean = false): YuvFrame {
        val y = ByteArray(W * H)
        for (j in 0 until H) for (i in 0 until W) {
            var v = scene((i + dx).coerceIn(0, W - 1), (j + dy).coerceIn(0, H - 1)).toDouble()
            if (ghost && i in 100..180 && j in 300..380) v = 250.0
            v += rnd.nextGaussian() * noise
            y[j * W + i] = v.toInt().coerceIn(0, 255).toByte()
        }
        val cw = (W + 1) / 2; val ch = (H + 1) / 2
        val u = ByteArray(cw * ch) { (128 + rnd.nextGaussian() * noise / 2).toInt().coerceIn(0, 255).toByte() }
        val v = ByteArray(cw * ch) { 140.toByte() }
        return YuvFrame(W, H, y, u, v)
    }

    private fun rmse(m: dev.procam.camera.MergedImage, region: (Int, Int) -> Boolean = { _, _ -> true }): Double {
        var s = 0.0; var n = 0
        for (j in 40 until H - 40) for (i in 40 until W - 40) {
            if (!region(i, j)) continue
            val d = m.y[j * W + i] / 16.0 - scene(i, j)
            s += d * d; n++
        }
        return sqrt(s / n)
    }

    @Test
    fun alignsShiftedFramesAndReducesNoise() {
        val rnd = Random(1)
        val sigma = 8.0
        val ref = frame(0, 0, sigma, rnd)
        val m = BurstMerger(ref)
        assertTrue("noise estimate ${m.sigma}", abs(m.sigma - sigma) < 4.0)
        val shifts = listOf(3 to -2, -7 to 5, 12 to 9, -1 to -14, 20 to 3, 5 to 5, -9 to -4)
        for ((dx, dy) in shifts) {
            m.add(frame(dx, dy, sigma, rnd))
            assertTrue("accepted ${m.lastAccepted} for $dx,$dy", m.lastAccepted > 0.8f)
        }
        val single = BurstMerger(ref).result()
        val merged = m.result()
        val e1 = rmse(single); val e8 = rmse(merged)
        println("single rmse=$e1 merged rmse=$e8 sigma=${m.sigma}")
        assertTrue("merge should cut noise ~sqrt(8): $e1 -> $e8", e8 < e1 / 2.5)
        assertEquals(8, merged.frames)
    }

    @Test
    fun rejectsMovingObjects() {
        val rnd = Random(2)
        val ref = frame(0, 0, 5.0, rnd)
        val m = BurstMerger(ref)
        m.add(frame(2, 1, 5.0, rnd, ghost = true))
        m.add(frame(-3, 2, 5.0, rnd))
        val out = m.result()
        // inside the ghost square the result must stay close to the scene, not drift toward 250
        var maxDev = 0.0
        for (j in 310..370) for (i in 110..170) maxDev = maxOf(maxDev, out.y[j * W + i] / 16.0 - scene(i, j))
        assertTrue("ghost leaked: $maxDev", maxDev < 40)
    }

    @Test
    fun toneMapperKeepsWhiteAndLiftsShadows() {
        val tm = ToneMapper(1f)
        val one = dev.procam.camera.MergedImage(3, 1,
            shortArrayOf((255 * 16).toShort(), (60 * 16).toShort(), 0), shortArrayOf(2048, 2048), shortArrayOf(2048, 2048), 1)
        val out = IntArray(3)
        tm.row(one, 0, out)
        assertEquals(255, out[0] and 0xFF)
        val lifted = out[1] and 0xFF
        assertTrue("shadow lift $lifted", lifted in 75..95)
        val flat = IntArray(3)
        ToneMapper(0f).row(one, 0, flat)
        assertEquals(60, flat[1] and 0xFF)
    }
}
