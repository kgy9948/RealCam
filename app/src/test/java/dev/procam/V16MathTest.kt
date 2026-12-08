package dev.procam

import dev.procam.camera.Aspect
import dev.procam.camera.CaptureMode
import dev.procam.camera.ExposureMath
import dev.procam.camera.VideoPick
import dev.procam.camera.VideoRes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.ln

class V16MathTest {
    private val sizes = listOf(7680 to 4320, 3840 to 2160, 2880 to 2160, 2160 to 2160, 1920 to 1080, 1440 to 1080, 1080 to 1080, 1280 to 720, 1000 to 700)
    private val id: (Pair<Int, Int>) -> Pair<Int, Int> = { it }

    @Test fun resolutionsAndAspects() {
        assertEquals(listOf(VideoRes.R8K, VideoRes.R4K, VideoRes.FHD, VideoRes.HD), VideoPick.resolutions(sizes, id))
        assertEquals(listOf(Aspect.R16_9, Aspect.R4_3, Aspect.R1_1), VideoPick.aspects(sizes, VideoRes.R4K, id))
        assertEquals(listOf(Aspect.R16_9), VideoPick.aspects(sizes, VideoRes.R8K, id))
    }

    @Test fun pickKeepsShapeOrFallsBack() {
        assertEquals(2160 to 2160, VideoPick.pick(sizes, VideoRes.R4K, Aspect.R1_1, id))
        assertEquals(1440 to 1080, VideoPick.pick(sizes, VideoRes.FHD, Aspect.R4_3, id))
        // 8K has no 1:1 → 16:9 of the same resolution
        assertEquals(7680 to 4320, VideoPick.pick(sizes, VideoRes.R8K, Aspect.R1_1, id))
        // QHD does not exist → next smaller resolution
        assertEquals(1920 to 1080, VideoPick.pick(sizes, VideoRes.QHD, Aspect.R16_9, id))
        assertNull(VideoPick.pick(emptyList(), VideoRes.R4K, Aspect.R16_9, id))
    }

    private fun stops(a: Double, b: Double) = ln(a / b) / ln(2.0)

    @Test fun meterRaisesIsoInShutterPriority() {
        // dark preview (luma 0.2) with fixed 1/250 s: ISO must go up, shutter must not move
        val r = ExposureMath.meter(100, 4_000_000L, 0.2f, 0f, isoFree = true, expFree = false, 50, 3200, 100_000L, 250_000_000L, 16_666_667L)
        assertNotNull(r); r!!
        assertEquals(4_000_000L, r.second)
        assertTrue("ISO up: ${r.first}", r.first > 150)
    }

    @Test fun meterLengthensShutterWithFixedIso() {
        val r = ExposureMath.meter(400, 2_000_000L, 0.15f, 0f, isoFree = false, expFree = true, 50, 3200, 100_000L, 250_000_000L, 16_666_667L)!!
        assertEquals(400, r.first)
        assertTrue(r.second > 2_000_000L)
    }

    @Test fun meterHoldsWhenOnTarget() {
        // mid grey (0.46 sRGB ≈ 0.18 linear) at 0 EV: no change
        assertNull(ExposureMath.meter(100, 10_000_000L, 0.46f, 0f, true, false, 50, 3200, 100_000L, 250_000_000L, 16_666_667L))
        // nothing free: never meters
        assertNull(ExposureMath.meter(100, 10_000_000L, 0.05f, 0f, false, false, 50, 3200, 100_000L, 250_000_000L, 16_666_667L))
    }

    @Test fun meterEvCompensationBrightens() {
        // a bright frame, so neither step hits the ±2-stop clamp
        val base = ExposureMath.meter(100, 10_000_000L, 0.75f, 0f, true, false, 50, 3200, 100_000L, 250_000_000L, 16_666_667L)!!
        val plus = ExposureMath.meter(100, 10_000_000L, 0.75f, 1f, true, false, 50, 3200, 100_000L, 250_000_000L, 16_666_667L)!!
        assertTrue(abs(stops(plus.first.toDouble(), base.first.toDouble()) - 0.7) < 0.15)   // damped 0.7 per step
    }

    @Test fun meterApertureModeShutterFirstThenIso() {
        // both free: shutter grows to the hand-held limit before ISO rises
        val r = ExposureMath.meter(800, 16_666_667L, 0.05f, 0f, true, true, 50, 3200, 100_000L, 250_000_000L, 16_666_667L)!!
        assertEquals(16_666_667L, r.second)
        assertTrue(r.first > 800)
        val bright = ExposureMath.meter(100, 16_666_667L, 0.9f, 0f, true, true, 50, 3200, 100_000L, 250_000_000L, 16_666_667L)!!
        assertEquals(50, bright.first)              // base ISO first when there is light
        assertTrue(bright.second < 16_666_667L)
    }

    @Test fun modeSetsAndMapping() {
        assertEquals(listOf(CaptureMode.NIGHT, CaptureMode.PHOTO, CaptureMode.VIDEO, CaptureMode.PRO, CaptureMode.PRO_VIDEO), CaptureMode.NORMAL_SET)
        assertEquals(CaptureMode.AUTO, CaptureMode.mapTo(CaptureMode.PHOTO, true))
        assertEquals(CaptureMode.MANUAL, CaptureMode.mapTo(CaptureMode.PRO, true))
        assertEquals(CaptureMode.PRO, CaptureMode.mapTo(CaptureMode.SHUTTER, false))
        assertEquals(CaptureMode.PHOTO, CaptureMode.mapTo(CaptureMode.AUTO_AI, false))
        assertEquals(CaptureMode.VIDEO, CaptureMode.mapTo(CaptureMode.VIDEO, true))
        CaptureMode.EXPERT_SET.forEach { assertTrue(it in CaptureMode.EXPERT_SET) }
    }
}
