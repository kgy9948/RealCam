package dev.procam

import dev.procam.camera.BitrateLevel
import dev.procam.camera.KeyAction
import dev.procam.camera.KeyPreset
import dev.procam.camera.Mask
import dev.procam.camera.VideoCodec
import dev.procam.camera.VideoPresets
import dev.procam.camera.VirtualAperture
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.6.0 later additions: 가상 조리개 math, recording preset codes, volume-key presets. */
class V16bFeatureTest {

    @Test fun virtualApertureRadius() {
        assertEquals(0f, VirtualAperture.radius(0f, 2f), 0f)
        assertEquals(0f, VirtualAperture.radius(16f, 3f), 1e-6f)
        // wider aperture → more blur, closer subject → more blur
        val stops = VirtualAperture.STOPS
        for (i in 1 until stops.size) assertTrue(VirtualAperture.radius(stops[i - 1], 1f) > VirtualAperture.radius(stops[i], 1f))
        assertTrue(VirtualAperture.radius(2.8f, 3f) > VirtualAperture.radius(2.8f, 0.2f))
        assertTrue(VirtualAperture.radius(1.4f, 10f) <= 0.03f + 1e-6f)
        assertEquals("f/2.8", VirtualAperture.label(2.8f))
        assertEquals("f/4", VirtualAperture.label(4f))
        assertEquals("끔", VirtualAperture.label(0f))
    }

    @Test fun maskWithoutSubjectIsNull() {
        assertNull(VirtualAperture.toMask(FloatArray(100) { 0.1f }, 10, 10))
        val conf = FloatArray(100) { if (it % 10 in 3..6 && it / 10 in 3..6) 1f else 0f }
        val m = VirtualAperture.toMask(conf, 10, 10)
        assertNotNull(m)
        m!!
        assertEquals(255, m.data[5 * 10 + 5].toInt() and 0xFF)
        assertEquals(0, m.data[0].toInt() and 0xFF)
    }

    @Test fun maskRotationRoundTrips() {
        // 3×2: rows "1 2 3" / "4 5 6"
        val m = Mask(byteArrayOf(1, 2, 3, 4, 5, 6), 3, 2)
        val r90 = VirtualAperture.rotate(m, 90)
        assertEquals(2, r90.w); assertEquals(3, r90.h)
        assertArrayEquals(byteArrayOf(4, 1, 5, 2, 6, 3), r90.data)   // clockwise: left column becomes the top row
        val r180 = VirtualAperture.rotate(m, 180)
        assertArrayEquals(byteArrayOf(6, 5, 4, 3, 2, 1), r180.data)
        for (d in listOf(90, 180, 270)) {
            val back = VirtualAperture.rotate(VirtualAperture.rotate(m, d), 360 - d)
            assertArrayEquals("rotate $d and back", m.data, back.data)
            assertEquals(3, back.w)
        }
    }

    @Test fun builtInPresets() {
        val yt = VideoPresets.YOUTUBE
        assertTrue(yt.pro && yt.v.width == 3840 && yt.v.height == 2160 && yt.v.fps == 30 && yt.v.bitrate == BitrateLevel.HIGH)
        val sh = VideoPresets.SHORTS
        assertTrue(!sh.pro && sh.v.width == 1920 && sh.v.codec == VideoCodec.AVC && !sh.v.hdr10)
    }

    @Test fun presetShareCodeRoundTrip() {
        val p = VideoPresets.YOUTUBE.copy(name = "내 4K; 브이로그=1")
        val text = VideoPresets.shareText(p)
        assertTrue(text.contains("RealCam:video:1:"))
        val back = VideoPresets.parse("친구가 보낸 메시지\n$text")!!
        assertEquals(p.name, back.name)
        assertEquals(p.v, back.v)
        assertEquals(p.pro, back.pro)
        assertTrue(back.id != p.id && !back.builtIn)
        // stored line keeps id and built-in flag
        val line = VideoPresets.fromLine(VideoPresets.toLine(VideoPresets.SHORTS))!!
        assertEquals(VideoPresets.SHORTS.id, line.id)
        assertTrue(line.builtIn)
        assertNull(VideoPresets.parse("RealCam:config:1:abcdefghij"))
    }

    @Test fun keyPresets() {
        assertEquals(KeyAction.ZOOM_IN, KeyPreset.ZOOM.up)
        assertEquals(KeyAction.ZOOM_OUT, KeyPreset.ZOOM.down)
        assertTrue(KeyAction.ZOOM_IN.repeats && KeyAction.EV_DOWN.repeats && !KeyAction.SHUTTER.repeats)
        assertEquals(KeyAction.ZOOM_IN, dev.procam.camera.AssistSettings().volUp)
    }
}
