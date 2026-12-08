package dev.procam

import dev.procam.filter.FilterParams
import dev.procam.filter.FilterPresets
import dev.procam.filter.PresetCodec
import dev.procam.filter.Rgb
import dev.procam.filter.ShareCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PresetCodecTest {
    @Test
    fun roundTripsEveryBuiltInPreset() {
        for (p in FilterPresets.all) {
            val text = PresetCodec.shareText(p.name, p.params)
            val back = PresetCodec.parse("친구가 보낸 메시지:\n$text\n끝")
            assertNotNull(p.id, back)
            assertEquals(p.id, PresetCodec.encodeParams(p.params), PresetCodec.encodeParams(back!!.params))
            assertEquals(p.name, back.name)
        }
    }

    @Test
    fun storageLinesKeepIds() {
        val u = dev.procam.filter.UserPreset("u_abc", "내 필름 ; = % 테스트", FilterParams(grain = 0.4f, mixR = Rgb(1.1f, -0.1f, 0f)))
        val back = PresetCodec.fromLine(PresetCodec.toLine(u))!!
        assertEquals(u.id, back.id)
        assertEquals(u.name, back.name)
        assertEquals(PresetCodec.encodeParams(u.params), PresetCodec.encodeParams(back.params))
    }

    @Test
    fun rejectsGarbageAndClampsValues() {
        assertNull(PresetCodec.parse("hello"))
        assertNull(PresetCodec.parse("ProCam:preset:1:!!!!!!!!!!"))
        val evil = ShareCode.wrap("preset", mapOf("name" to "x", "ex" to "99", "gz" to "NaN", "xr" to "1,2"))
        val p = PresetCodec.parse(evil)!!.params
        assertEquals(2f, p.exposure)
        assertEquals(1f, p.grainSize)
        assertEquals(Rgb.RED, p.mixR)
        assertNull(PresetCodec.parse(ShareCode.wrap("config", mapOf("a" to "b"))))
    }

    @Test
    fun toneHueRoundTrip() {
        for (h in listOf(10f, 95f, 200f, 300f)) {
            val (hue, s) = Rgb.tone(h, 0.6f).toneHueStrength()
            assertTrue("$h -> $hue", kotlin.math.abs(hue - h) < 0.5f)
            assertTrue(kotlin.math.abs(s - 0.6f) < 0.01f)
        }
    }

    /** Writes the presets for the WebGL shader harness (build/presets.json). */
    @Test
    fun dumpPresetsForShaderHarness() {
        val json = FilterPresets.all.joinToString(",\n", "[\n", "\n]") { p ->
            val kv = PresetCodec.encodeParams(p.params).entries.joinToString(",") { (k, v) -> "\"$k\":\"$v\"" }
            "{\"id\":\"${p.id}\",\"name\":\"${p.name}\",\"p\":{$kv}}"
        }
        File("build").mkdirs()
        File("build/presets.json").writeText(json)
    }

    @Test
    fun colourPointAndOldProCamCodes() {
        val p = FilterParams(keep = 0.8f, keepHue = 225f, keepWidth = 30f)
        val text = PresetCodec.shareText("파랑", p)
        assertTrue(text.contains("RealCam:preset:1:"))
        val back = PresetCodec.parse(text)!!.params
        assertEquals(0.8f, back.keep, 0.01f); assertEquals(225f, back.keepHue, 0.5f); assertEquals(30f, back.keepWidth, 0.5f)
        // codes shared before the rename still import
        val old = text.substring(text.indexOf("RealCam:")).substringBefore("\n").replace("RealCam:", "ProCam:")
        assertEquals(225f, PresetCodec.parse(old)!!.params.keepHue, 0.5f)
    }
}
