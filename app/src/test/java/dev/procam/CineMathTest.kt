package dev.procam

import androidx.compose.ui.unit.dp
import dev.procam.camera.AudioMath
import dev.procam.camera.LapseGate
import dev.procam.camera.LapseMath
import dev.procam.camera.MoveMath
import dev.procam.camera.MovePoint
import dev.procam.camera.ShutterAngle
import dev.procam.camera.SlowMotion
import dev.procam.camera.Timecode
import dev.procam.camera.VideoCodec
import dev.procam.camera.VideoPreset
import dev.procam.camera.VideoPresets
import dev.procam.camera.VideoSettings
import dev.procam.camera.VideoSpeed
import dev.procam.filter.Lut
import dev.procam.media.Mp4Timecode
import dev.procam.ui.NaturalInsets
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** 전문가 녹화 (1.4.0): the numbers behind the shutter angle, time-lapse, audio, timecode, moves, LUTs and system bars. */
class CineMathTest {
    @Test fun shutterAngle() {
        assertEquals(1_000_000_000L / 60, ShutterAngle.exposureNs(180f, 30), 1)
        assertEquals(1_000_000_000L / 48, ShutterAngle.exposureNs(180f, 24), 1)
        assertEquals(1_000_000_000L / 30, ShutterAngle.exposureNs(360f, 30), 1)
        for (fps in listOf(24, 30, 60)) for (a in ShutterAngle.STOPS) assertEquals(a, ShutterAngle.angleOf(ShutterAngle.exposureNs(a, fps), fps), 0.01f)
        assertEquals(180f, ShutterAngle.nearest(183f)); assertEquals("172.8°", ShutterAngle.label(172.8f)); assertEquals("180°", ShutterAngle.label(180f))
    }
    private fun assertEquals(a: Long, b: Long, d: Long) = assertTrue("$a ~ $b", kotlin.math.abs(a - b) <= d)

    @Test fun timeLapseKeepsOneFramePerInterval() {
        val gate = LapseGate(1_000_000_000L, 30)
        val frame = 33_333_333L
        val out = (0 until 300).mapNotNull { gate.take(5_000L + it * frame) }   // 10 s of 30 fps
        assertEquals(10, out.size)
        out.zipWithNext().forEach { (a, b) -> assertEquals(1_000_000_000L / 30, b - a) }
        // after a pause: one frame at once, no burst to catch up
        val late = 5_000L + 60_000_000_000L
        assertEquals(1, (0 until 20).mapNotNull { gate.take(late + it * frame) }.size)
        assertEquals(20_000L, LapseMath.clipMs(600_000, 1f, 30)); assertEquals(30, LapseMath.speedUp(1f, 30)); assertEquals("0.5", LapseMath.label(0.5f))
        assertEquals(30, SlowMotion.playFps(120)); assertEquals(24, SlowMotion.playFps(24))
    }

    @Test fun audioLevels() {
        fun pcm(vararg s: Int) = ByteBuffer.allocate(s.size * 2).order(ByteOrder.LITTLE_ENDIAN).also { b -> s.forEach { b.putShort(it.toShort()) } }
        val b = pcm(1000, -2000, 3000, -4000)
        val untouched = b.array().copyOf()
        AudioMath.applyGain(b, 8, AudioMath.gain(0))
        assertArrayEquals(untouched, b.array())
        AudioMath.applyGain(b, 8, 2f)
        assertEquals(2000.0, b.getShort(0).toDouble(), 1.0); assertEquals(-8000.0, b.getShort(6).toDouble(), 1.0)
        val loud = pcm(30000, -30000)
        AudioMath.applyGain(loud, 4, AudioMath.gain(24))
        assertTrue(loud.getShort(0) in 32000..32767 && loud.getShort(2) in -32767..-32000)   // bends, never wraps
        val (l, r) = AudioMath.peaks(pcm(16384, 100, -8192, 50), 8)
        assertEquals(0.5f, l, 0.001f); assertTrue(r < 0.01f)
        assertEquals(-6.02f, AudioMath.db(0.5f), 0.02f); assertEquals(1f, AudioMath.bar(1f), 0f); assertEquals(0f, AudioMath.bar(0f), 0f)
    }

    @Test fun timecode() {
        assertEquals("01:02:03:15", Timecode.text(Timecode.frames(3_723_500, 30), 30))
        assertEquals("00:00:00:00", Timecode.text(86_400L * 24, 24)); assertEquals("23:59:59:23", Timecode.text(-1, 24))
    }

    @Test fun moves() {
        val a = MovePoint(1f, 0f); val b = MovePoint(4f, 10f)
        assertEquals(a.zoom, MoveMath.at(a, b, 0f).zoom, 0.001f); assertEquals(b, MoveMath.at(a, b, 1f))
        val m = MoveMath.at(a, b, 0.5f)
        assertEquals(2f, m.zoom, 0.001f); assertEquals(5f, m.focus, 0.001f)
        var last = 0f
        for (i in 0..100) MoveMath.at(a, b, i / 100f).zoom.let { assertTrue(it >= last); last = it }
    }

    @Test fun cubeFiles() {
        fun cube(n: Int, extra: String = "") = buildString {
            append("# comment\nTITLE \"Test look\"\n$extra\nLUT_3D_SIZE $n\n")
            for (b in 0 until n) for (g in 0 until n) for (r in 0 until n) append("${r / (n - 1f)} ${g / (n - 1f)} ${b / (n - 1f)}\n")
        }
        val l = Lut.parseCube(cube(5).reader(), "x")
        assertEquals("Test look", l.name); assertEquals(5, l.size)
        val at = { r: Int, g: Int, b: Int -> List(3) { l.rgb[(r + g * 5 + b * 25) * 3 + it].toInt() and 0xFF } }
        assertEquals(listOf(0, 0, 0), at(0, 0, 0)); assertEquals(listOf(255, 0, 0), at(4, 0, 0)); assertEquals(listOf(0, 128, 255), at(0, 2, 4))
        val one = Lut.parseCube("LUT_1D_SIZE 2\n1 1 1\n0 0 0\n".reader(), "inverse")
        assertEquals("inverse", one.name); assertEquals(255, one.rgb[0].toInt() and 0xFF)
        assertTrue(Lut.parseCube(cube(65).reader(), "big").size <= 33)
        for (bad in listOf("", "hello world", "LUT_3D_SIZE 3\n0 0 0\n", "LUT_3D_SIZE 9999\n", "0 0 0\n"))
            assertThrows(IllegalArgumentException::class.java) { Lut.parseCube(bad.reader(), "bad") }
    }

    @Test fun presetsRoundTripAndOldOnesStillLoad() {
        val v = VideoSettings(codec = VideoCodec.AV1, speed = VideoSpeed.LAPSE, lapseSec = 5f, customMbps = 120, audioGainDb = 6)
        val p = VideoPreset(id = "u.1", name = "t", pro = true, v = v)
        val back = VideoPresets.parse(VideoPresets.shareText(p))!!
        assertTrue(back.sameAs(true, v))
        val slow = VideoSettings(speed = VideoSpeed.SLOW, slowW = 1920, slowH = 1080, slowFps = 120)
        assertTrue(VideoPresets.fromLine(VideoPresets.toLine(p.copy(v = slow)))!!.sameAs(true, slow))
        // a preset that uses nothing new carries no new key: older versions can still read it
        val plain = VideoPresets.encode(p.copy(v = VideoSettings()))
        assertEquals(VideoSettings(), VideoPresets.decode(plain, "u.2")!!.v)
        assertFalse(plain.keys.any { it.startsWith("sp") || it.startsWith("lapse") || it == "mbps" || it == "gain" })
    }

    @Test fun insetsTurnWithThePanels() {
        val i = NaturalInsets(1.dp, 2.dp, 3.dp, 4.dp)
        assertEquals(i, i.turned(0)); assertEquals(i, i.turned(90).turned(-90)); assertEquals(i, i.turned(90).turned(270))
        val q = i.turned(90)
        assertEquals(setOf(1.dp, 2.dp, 3.dp, 4.dp), setOf(q.top, q.bottom, q.left, q.right))
        assertEquals(i.turned(180), i.turned(90).turned(90))
    }

    @Test fun timecodeTrackIsAddedAndTheRestStays() {
        val src = CineMathTest::class.java.getResourceAsStream("/tiny.mp4")!!.readBytes()
        val f = File.createTempFile("realcam", ".mp4")
        try {
            f.writeBytes(src)
            RandomAccessFile(f, "rw").use { assertTrue(Mp4Timecode.embed(it.channel, it.channel, 108_000L, 30)) }
            val out = f.readBytes()
            val text = String(out, Charsets.ISO_8859_1)
            assertTrue(text.contains("tmcd") && text.contains("free"))
            val old = String(src, Charsets.ISO_8859_1).indexOf("moov")
            // everything before the end of the old file is unchanged except the four letters of the old index
            for (n in src.indices) if (n !in old until old + 4) assertEquals(src[n], out[n])
            f.copyTo(File("build/tiny-tc.mp4"), true)   // for a look with ffprobe
            // damaged files are left alone
            f.writeBytes(src.copyOf(src.size - 5))
            RandomAccessFile(f, "rw").use { assertFalse(Mp4Timecode.embed(it.channel, it.channel, 0, 30)) }
            assertEquals(src.size - 5L, f.length())
        } finally { f.delete() }
    }
}
