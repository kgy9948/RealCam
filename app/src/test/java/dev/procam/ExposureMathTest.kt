package dev.procam

import dev.procam.camera.Bracket
import dev.procam.camera.ExposureMath
import dev.procam.camera.TweakCodec
import dev.procam.camera.Tweaks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.log2

class ExposureMathTest {
    private val ms = 1_000_000L
    private fun ev(iso: Int, exp: Long) = log2(iso.toDouble() * exp)
    private fun limit(iso: Int, exp: Long, cap: Int, maxExp: Long) = ExposureMath.limit(iso, exp, cap, maxExp, 50, 6400, 100_000L, 1_000_000_000L)

    @Test fun shutterLimitTradesForIso() {
        val (i, e) = limit(400, 66 * ms, 0, 8 * ms)          // 1/15 s → 1/125 s
        assertEquals(8 * ms, e)
        assertTrue(abs(ev(i, e) - ev(400, 66 * ms)) < 0.02)    // same brightness
    }

    @Test fun isoCapTradesForShutter() {
        val (i, e) = limit(3200, 20 * ms, 800, 0)
        assertEquals(800, i)
        assertEquals(80 * ms, e)
    }

    @Test fun isoCapStopsAtQuarterSecond() {
        val (i, e) = limit(6400, 66 * ms, 400, 0)
        assertEquals(400, i)
        assertEquals(250 * ms, e)                               // darker rather than a blurry 1 s frame
    }

    @Test fun bothLimitsRespectedEvenIfDarker() {
        val (i, e) = limit(3200, 66 * ms, 800, 16 * ms)
        assertEquals(800, i); assertEquals(16 * ms, e)
    }

    @Test fun noLimitsNoChange() {
        assertEquals(320 to 10 * ms, limit(320, 10 * ms, 0, 0))
        assertEquals(320 to 10 * ms, limit(320, 10 * ms, 800, 33 * ms))
    }

    @Test fun bracketShiftsByStops() {
        val base = 200 to 10 * ms
        for (s in listOf(-2f, -1f, 1f, 2f)) {
            val (i, e) = ExposureMath.shift(base.first, base.second, s, 50, 6400, 100_000L, 1_000_000_000L)
            assertTrue("ev $s", abs(ev(i, e) - ev(base.first, base.second) - s) < 0.03)
        }
        // shutter at its minimum: ISO makes up the rest
        val (i, e) = ExposureMath.shift(400, 200_000L, -2f, 50, 6400, 100_000L, 1_000_000_000L)
        assertEquals(100_000L, e); assertEquals(200, i)
    }

    @Test fun focusBracketNearToFar() {
        val f = ExposureMath.focusSteps(10f, 5)
        assertEquals(5, f.size)
        assertTrue(f.first() > 9f && f.last() == 0f)
        assertTrue(f.zipWithNext().all { (a, b) -> a > b })
        assertEquals(listOf(0f), ExposureMath.focusSteps(0f, 5))   // fixed-focus lens
    }

    @Test fun bracketPlans() {
        assertEquals(3, Bracket.EV3_2.evSteps.size)
        assertEquals(5, Bracket.EV5_1.evSteps.size)
        assertEquals(10, Bracket.FOCUS10.focusSteps)
    }

    @Test fun newTweaksRoundTrip() {
        val t = Tweaks(bracket = Bracket.FOCUS5, isoCap = 1600, maxShutterNs = 8 * ms, intervalSec = 10, intervalCount = 30)
        assertEquals(t, TweakCodec.decode(TweakCodec.encode(t)))
        assertEquals(t, TweakCodec.parse(TweakCodec.shareText(t)))
        val bad = TweakCodec.decode(TweakCodec.encode(t) + mapOf("bracket" to "NOPE", "isocap" to "-5"))
        assertEquals(Bracket.OFF, bad.bracket)
        assertEquals(0, bad.isoCap)
    }
}

class LevelMathTest {
    private val g = 9.81f
    @Test fun uprightPhoneIsLevel() {
        assertEquals(0f, dev.procam.ui.LevelMath.pitch(0f, g, 0f), 0.01f)
        assertEquals(0f, dev.procam.ui.LevelMath.pitch(g, 0f, 0f), 0.01f)       // landscape
    }
    @Test fun lyingFlatIsNinety() {
        assertEquals(90f, dev.procam.ui.LevelMath.pitch(0f, 0f, g), 0.01f)
        assertEquals(0f, dev.procam.ui.LevelMath.offFlat(0f, 0f, -g), 0.01f)
    }
    @Test fun tiltBackTenDegrees() {
        val r = Math.toRadians(10.0)
        val p = dev.procam.ui.LevelMath.pitch(0f, (g * Math.cos(r)).toFloat(), (g * Math.sin(r)).toFloat())
        assertEquals(10f, p, 0.01f)
    }
}
