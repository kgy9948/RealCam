package dev.procam.media

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/**
 * Adds a timecode track ('tmcd', the kind editors read) to a finished MP4. Android's muxer cannot write one.
 *
 * Nothing already in the file moves: a small data box and a complete new index (moov) are appended, and only when both
 * are written is the old index renamed to 'free'. If anything goes wrong before that last 4-byte write, the file still
 * plays from its old index.
 */
object Mp4Timecode {
    private class Box(val type: String, val start: Int, val size: Int, val body: Int)

    fun embed(input: FileChannel, output: FileChannel, startFrame: Long, fps: Int): Boolean {
        val end = input.size()
        var pos = 0L
        var moovPos = -1L; var moovSize = 0L
        val head = ByteBuffer.allocate(16)
        while (pos + 8 <= end) {
            head.clear(); input.read(head, pos); head.flip()
            if (head.remaining() < 8) return false
            var size = head.int.toLong() and 0xFFFFFFFFL
            val type = ByteArray(4).also { head.get(it) }.toString(Charsets.ISO_8859_1)
            if (size == 1L) { if (head.remaining() < 8) return false; size = head.long }
            if (size < 8 || pos + size > end) return false   // open-ended or damaged: leave the file alone
            if (type == "moov") { moovPos = pos; moovSize = size }
            pos += size
        }
        if (moovPos < 0 || pos != end || moovSize > 64L * 1024 * 1024) return false
        val moov = ByteArray(moovSize.toInt())
        val mb = ByteBuffer.wrap(moov)
        while (mb.hasRemaining()) if (input.read(mb, moovPos + mb.position()) <= 0) return false
        val neu = rebuild(moov, end + 8, startFrame, fps) ?: return false
        val tail = ByteBuffer.allocate(12 + neu.size)
        tail.putInt(12).put("mdat".toByteArray()).putInt((startFrame and 0xFFFFFFFFL).toInt()).put(neu).flip()
        var at = end
        while (tail.hasRemaining()) at += output.write(tail, at)
        output.force(false)
        output.write(ByteBuffer.wrap("free".toByteArray()), moovPos + 4)
        return true
    }

    private fun children(b: ByteArray, from: Int, to: Int): List<Box> {
        val out = ArrayList<Box>()
        val bb = ByteBuffer.wrap(b)
        var p = from
        while (p + 8 <= to) {
            val size = bb.getInt(p)
            if (size < 8 || p + size > to) break
            out += Box(String(b, p + 4, 4, Charsets.ISO_8859_1), p, size, p + 8)
            p += size
        }
        return out
    }

    /** The old index with a timecode track added; [sampleAt] is where its single 4-byte sample lies in the file. */
    private fun rebuild(moov: ByteArray, sampleAt: Long, startFrame: Long, fps: Int): ByteArray? {
        val bb = ByteBuffer.wrap(moov)
        val kids = children(moov, 8, moov.size)
        val mvhd = kids.firstOrNull { it.type == "mvhd" } ?: return null
        val v1 = moov[mvhd.body].toInt() == 1
        val scale = bb.getInt(mvhd.body + if (v1) 20 else 12).toLong() and 0xFFFFFFFFL
        val dur = if (v1) bb.getLong(mvhd.body + 24) else bb.getInt(mvhd.body + 16).toLong() and 0xFFFFFFFFL
        val nextAt = mvhd.start + mvhd.size - 4
        if (scale <= 0) return null
        val video = kids.firstOrNull { it.type == "trak" && handler(moov, it) == "vide" } ?: return null
        if (kids.any { it.type == "trak" && handler(moov, it) == "tmcd" }) return null
        val ids = kids.filter { it.type == "trak" }.mapNotNull { t ->
            children(moov, t.body, t.start + t.size).firstOrNull { it.type == "tkhd" }?.let { bb.getInt(it.body + if (moov[it.body].toInt() == 1) 20 else 12) }
        }
        val id = maxOf(bb.getInt(nextAt).coerceAtLeast(1), (ids.maxOrNull() ?: 0) + 1)
        val frames = maxOf(1L, dur * fps / scale)
        val out = Out()
        for (k in kids) when {
            k === mvhd -> out.raw(moov.copyOfRange(k.start, k.start + k.size - 4)).i32(id + 1)
            k === video -> {
                val ref = box("tref") { raw(box("tmcd") { i32(id) }) }
                out.i32(k.size + ref.size).raw(moov.copyOfRange(k.start + 4, k.start + k.size)).raw(ref)
            }
            else -> out.raw(moov.copyOfRange(k.start, k.start + k.size))
        }
        out.raw(track(id, dur, frames, fps, sampleAt))
        return box("moov") { raw(out.bytes()) }
    }

    private fun handler(b: ByteArray, trak: Box): String? {
        val mdia = children(b, trak.body, trak.start + trak.size).firstOrNull { it.type == "mdia" } ?: return null
        val h = children(b, mdia.body, mdia.start + mdia.size).firstOrNull { it.type == "hdlr" } ?: return null
        return String(b, h.body + 8, 4, Charsets.ISO_8859_1)
    }

    private fun track(id: Int, movieDur: Long, frames: Long, fps: Int, sampleAt: Long): ByteArray = box("trak") {
        raw(box("tkhd") {
            i32(0x01000000 or 0x3).i64(0).i64(0).i32(id).i32(0).i64(movieDur).i64(0).i16(0).i16(0).i16(0).i16(0)
            for (m in intArrayOf(0x10000, 0, 0, 0, 0x10000, 0, 0, 0, 0x40000000)) i32(m)
            i32(0).i32(0)
        })
        raw(box("mdia") {
            raw(box("mdhd") { i32(0x01000000).i64(0).i64(0).i32(fps).i64(frames).i16(0x55C4).i16(0) })
            raw(box("hdlr") { i32(0).i32(0).raw("tmcd".toByteArray()).i32(0).i32(0).i32(0).raw("TimeCodeHandler".toByteArray()).i8(0) })
            raw(box("minf") {
                raw(box("gmhd") {
                    raw(box("gmin") { i32(0).i16(0x40).i16(0x8000).i16(0x8000).i16(0x8000).i16(0).i16(0) })
                    raw(box("tmcd") {
                        raw(box("tcmi") { i32(0).i16(0).i16(0).i16(12).i16(0).i16(0).i16(0).i16(0).i16(0xFFFF).i16(0xFFFF).i16(0xFFFF).i8(0) })
                    })
                })
                raw(box("dinf") { raw(box("dref") { i32(0).i32(1).raw(box("url ") { i32(1) }) }) })
                raw(box("stbl") {
                    raw(box("stsd") {
                        i32(0).i32(1).raw(box("tmcd") { i32(0).i16(0).i16(1).i32(0).i32(2).i32(fps).i32(1).i8(fps).i8(0) })
                    })
                    raw(box("stts") { i32(0).i32(1).i32(1).i32(frames.toInt()) })
                    raw(box("stsc") { i32(0).i32(1).i32(1).i32(1).i32(1) })
                    raw(box("stsz") { i32(0).i32(4).i32(1) })
                    if (sampleAt > 0xFFFFFFFFL) raw(box("co64") { i32(0).i32(1).i64(sampleAt) })
                    else raw(box("stco") { i32(0).i32(1).i32(sampleAt.toInt()) })
                })
            })
        })
    }

    private class Out {
        private val o = ByteArrayOutputStream()
        fun i8(v: Int) = apply { o.write(v) }
        fun i16(v: Int) = apply { o.write(v shr 8); o.write(v) }
        fun i32(v: Int) = apply { i16(v ushr 16); i16(v and 0xFFFF) }
        fun i64(v: Long) = apply { i32((v ushr 32).toInt()); i32(v.toInt()) }
        fun raw(b: ByteArray) = apply { o.write(b, 0, b.size) }
        fun bytes(): ByteArray = o.toByteArray()
    }

    private fun box(type: String, f: Out.() -> Unit): ByteArray {
        val body = Out().apply(f).bytes()
        return Out().i32(body.size + 8).raw(type.toByteArray(Charsets.ISO_8859_1)).raw(body).bytes()
    }
}
