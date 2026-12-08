package dev.procam

import dev.procam.camera.NightMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NightMathTest {
    private fun plan(iso: Int, expMs: Long, luma: Float, tripod: Boolean) =
        NightMath.plan(iso, expMs * 1_000_000, luma, 50, 3200, 125_000L, 30_000_000_000L, tripod, bright = true)

    @Test fun darkStreetHandHeld() {
        val p = plan(3200, 66, 0.12f, tripod = false)           // AE maxed out, picture still dark
        assertEquals(NightMath.HANDHELD_MAX_NS, p.exposureNs)    // longest hand-held frame
        assertTrue(p.frames in 10..15)
        assertTrue("total ${p.totalMs}", p.totalMs in 2500..4000)
        assertTrue(p.toneEv > 1.5f)
    }

    @Test fun tripodUsesLongLowGainFrames() {
        val hand = plan(3200, 66, 0.12f, tripod = false)
        val tri = plan(3200, 66, 0.12f, tripod = true)
        assertTrue(tri.exposureNs > hand.exposureNs)
        assertTrue("iso ${tri.iso} vs ${hand.iso}", tri.iso < hand.iso)
    }

    @Test fun dimRoomStaysShortAndClean() {
        val p = plan(800, 33, 0.4f, tripod = false)
        assertTrue(p.iso <= 400)
        assertTrue(p.exposureNs <= NightMath.HANDHELD_MAX_NS)
        assertEquals(1.8f, p.toneEv, 0.01f)                     // 1 stop under + bright look, nothing missing
    }

    @Test fun meanLumaOfHistogram() {
        val bins = IntArray(64); bins[0] = 10; bins[63] = 10
        assertEquals(0.5f, NightMath.meanLuma(bins), 0.01f)
    }
}
