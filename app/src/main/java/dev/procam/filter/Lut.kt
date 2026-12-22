package dev.procam.filter

import android.content.Context
import dev.procam.tx
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.Reader
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/** A 3D colour table: [size]³ entries of 8-bit RGB, red fastest (the order of a .cube file). */
class Lut(val name: String, val size: Int, val rgb: ByteArray) {
    init { require(size in 2..MAX && rgb.size == size * size * size * 3) }

    /** The table as the 2D picture the shader reads: blue slices side by side, red → right, green → down. */
    fun toTexture(): ByteArray {
        val n = size
        val out = ByteArray(n * n * n * 3)
        for (b in 0 until n) for (g in 0 until n) for (r in 0 until n) {
            val s = (r + g * n + b * n * n) * 3
            val d = (g * n * n + b * n + r) * 3
            out[d] = rgb[s]; out[d + 1] = rgb[s + 1]; out[d + 2] = rgb[s + 2]
        }
        return out
    }

    companion object {
        /** Tables are kept at 33³ at most: finer ones are resampled (the picture strip stays within every GPU's limit). */
        const val MAX = 33
        const val LOG709 = "builtin.log709"

        /** RealCam Log back to normal contrast: the exact inverse of the app's own Log curve, then the sRGB curve. */
        val log709: Lut by lazy {
            val n = MAX
            val curve = FloatArray(n) { i ->
                val y = i / (n - 1f)
                val x = ((exp(((y - 0.08f) / 0.92f) * ln(9f)) - 1f) / 8f).coerceIn(0f, 1f)
                if (x <= 0.0031308f) 12.92f * x else 1.055f * x.pow(1f / 2.4f) - 0.055f
            }
            build("RealCam Log → Rec.709", n) { r, g, b, out -> out[0] = curve[r]; out[1] = curve[g]; out[2] = curve[b] }
        }

        private fun build(name: String, n: Int, f: (Int, Int, Int, FloatArray) -> Unit): Lut {
            val rgb = ByteArray(n * n * n * 3)
            val o = FloatArray(3)
            var i = 0
            for (b in 0 until n) for (g in 0 until n) for (r in 0 until n) {
                f(r, g, b, o)
                for (c in 0..2) rgb[i++] = (o[c].coerceIn(0f, 1f) * 255f).roundToInt().toByte()
            }
            return Lut(name, n, rgb)
        }

        /** Reads a .cube file (3D or 1D, any domain). Throws [IllegalArgumentException] with a reason the user can read. */
        fun parseCube(reader: Reader, fallbackName: String): Lut {
            var name = fallbackName
            var n3 = 0; var n1 = 0
            val lo = floatArrayOf(0f, 0f, 0f); val hi = floatArrayOf(1f, 1f, 1f)
            var data = FloatArray(0)
            var k = 0
            fun three(p: List<String>, into: FloatArray) { if (p.size >= 4) for (c in 0..2) into[c] = p[c + 1].toFloatOrNull() ?: into[c] }
            reader.buffered().useLines { lines ->
                for (raw in lines) {
                    val line = raw.trim().removePrefix("\uFEFF")
                    if (line.isEmpty() || line[0] == '#') continue
                    val ch = line[0]
                    if (ch.isLetter()) {
                        val p = line.split(WS)
                        when (p[0].uppercase()) {
                            "TITLE" -> line.substringAfter('"', "").substringBeforeLast('"').trim().takeIf { it.isNotEmpty() }?.let { name = it }
                            "LUT_3D_SIZE" -> { n3 = p.getOrNull(1)?.toIntOrNull() ?: 0; require(n3 in 2..129) { tx("지원하지 않는 LUT 크기입니다") }; data = FloatArray(n3 * n3 * n3 * 3) }
                            "LUT_1D_SIZE" -> { n1 = p.getOrNull(1)?.toIntOrNull() ?: 0; require(n1 in 2..65536) { tx("지원하지 않는 LUT 크기입니다") }; data = FloatArray(n1 * 3) }
                            "DOMAIN_MIN" -> three(p, lo)
                            "DOMAIN_MAX" -> three(p, hi)
                            "LUT_3D_INPUT_RANGE", "LUT_1D_INPUT_RANGE" -> { p.getOrNull(1)?.toFloatOrNull()?.let { lo.fill(it) }; p.getOrNull(2)?.toFloatOrNull()?.let { hi.fill(it) } }
                        }
                        continue
                    }
                    require(data.isNotEmpty()) { tx("LUT 크기 정보가 없는 파일입니다") }
                    val p = line.split(WS)
                    if (p.size < 3) continue
                    require(k + 3 <= data.size) { tx("LUT 값의 개수가 맞지 않습니다") }
                    for (c in 0..2) {
                        val v = p[c].toFloatOrNull()
                        require(v != null && !v.isNaN()) { tx("LUT 값을 읽을 수 없습니다") }
                        data[k++] = v
                    }
                }
            }
            require(n3 > 0 || n1 > 0) { tx("색 테이블(.cube) 파일이 아닙니다") }
            require(k == data.size) { tx("LUT 값의 개수가 맞지 않습니다") }
            for (c in 0..2) if (hi[c] - lo[c] < 1e-6f) { lo[c] = 0f; hi[c] = 1f }
            name = name.take(40)
            if (n1 > 0) {
                fun ch1(x: Float, c: Int): Float {
                    val p = ((x - lo[c]) / (hi[c] - lo[c])).coerceIn(0f, 1f) * (n1 - 1)
                    val i = p.toInt().coerceAtMost(n1 - 2); val f = p - i
                    return data[i * 3 + c] * (1 - f) + data[(i + 1) * 3 + c] * f
                }
                return build(name, MAX) { r, g, b, o ->
                    o[0] = ch1(r / (MAX - 1f), 0); o[1] = ch1(g / (MAX - 1f), 1); o[2] = ch1(b / (MAX - 1f), 2)
                }
            }
            val n = minOf(n3, MAX)
            val idx = Array(3) { IntArray(n) }; val frac = Array(3) { FloatArray(n) }
            for (c in 0..2) for (i in 0 until n) {
                val p = ((i / (n - 1f) - lo[c]) / (hi[c] - lo[c])).coerceIn(0f, 1f) * (n3 - 1)
                idx[c][i] = p.toInt().coerceAtMost(n3 - 2); frac[c][i] = p - idx[c][i]
            }
            fun at(r: Int, g: Int, b: Int, c: Int) = data[(r + g * n3 + b * n3 * n3) * 3 + c]
            return build(name, n) { r, g, b, o ->
                val r0 = idx[0][r]; val g0 = idx[1][g]; val b0 = idx[2][b]
                val fr = frac[0][r]; val fg = frac[1][g]; val fb = frac[2][b]
                for (c in 0..2) {
                    var v = 0f
                    for (db in 0..1) for (dg in 0..1) for (dr in 0..1) {
                        val w = (if (dr == 1) fr else 1 - fr) * (if (dg == 1) fg else 1 - fg) * (if (db == 1) fb else 1 - fb)
                        if (w > 0f) v += w * at(r0 + dr, g0 + dg, b0 + db, c)
                    }
                    o[c] = v
                }
            }
        }

        private val WS = Regex("\\s+")
    }
}

/** The LUTs the user brought in, kept inside the app (the original file may be moved or deleted afterwards). */
class LutStore(ctx: Context) {
    class Entry(val id: String, val name: String)

    private val dir = File(ctx.filesDir, "luts")

    fun list(): List<Entry> = listOf(Entry(Lut.LOG709, Lut.log709.name)) +
        (dir.listFiles { f -> f.name.endsWith(".rlut") }?.sortedBy { it.lastModified() }?.mapNotNull { f ->
            try { DataInputStream(f.inputStream().buffered()).use { if (it.readInt() != MAGIC) null else Entry(f.name.removeSuffix(".rlut"), it.readUTF()) } } catch (_: Throwable) { null }
        } ?: emptyList())

    fun load(id: String): Lut? = when {
        id.isEmpty() -> null
        id == Lut.LOG709 -> Lut.log709
        else -> try {
            DataInputStream(file(id).inputStream().buffered()).use { s ->
                if (s.readInt() != MAGIC) return null
                val name = s.readUTF(); val n = s.readInt()
                if (n !in 2..Lut.MAX) return null
                Lut(name, n, ByteArray(n * n * n * 3).also { s.readFully(it) })
            }
        } catch (_: Throwable) { null }
    }

    fun add(l: Lut): String {
        dir.mkdirs()
        val id = "u" + java.util.UUID.randomUUID().toString().take(8)
        DataOutputStream(file(id).outputStream().buffered()).use { s -> s.writeInt(MAGIC); s.writeUTF(l.name); s.writeInt(l.size); s.write(l.rgb) }
        return id
    }

    fun delete(id: String) { if (id != Lut.LOG709) file(id).delete() }

    private fun file(id: String) = File(dir, id.filter { it.isLetterOrDigit() } + ".rlut")

    private companion object { const val MAGIC = 0x524C5554 }
}
