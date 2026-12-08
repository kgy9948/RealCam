package dev.procam.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Launch animation of each skin (every start after the first-run intro). Each one ends fully transparent over the
 * live camera. The STANDARD skin keeps the aperture opening drawn in Intro.kt.
 */
fun skinSplashMs(s: Skin): Int = when (s) {
    Skin.STANDARD -> 950
    Skin.GALAXY, Skin.MODERN, Skin.EXPERT -> 1000
    Skin.EXPERT_LITE -> skin4SplashMs(s)
    Skin.BANANA -> 900
    Skin.MIRAGE, Skin.VERDICT -> 1100
    Skin.FIND, Skin.CERAMIC -> 1200
    Skin.SILHOUETTE -> 1300
    Skin.PRO, Skin.GALAXY_CLASSIC, Skin.BANANA_CLASSIC, Skin.PRISM, Skin.TILE, Skin.TERMINAL -> skin2SplashMs(s)
    Skin.SIMPLE, Skin.MEDIUM, Skin.SNAP, Skin.YELLOW, Skin.PANEL, Skin.METAL, Skin.HALF -> skin3SplashMs(s)
    Skin.INSTANT, Skin.GLASS -> skin5SplashMs(s)
    Skin.MIRAGE_CLASSIC, Skin.ATELIER -> skin6SplashMs(s)
}

private fun seg(ms: Float, a: Float, b: Float) = ((ms - a) / (b - a)).coerceIn(0f, 1f)
private fun eo(t: Float) = 1f - (1f - t) * (1f - t) * (1f - t)
private fun eio(t: Float) = if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f).let { it * it * it } / 2f

/** Fills everything except [hole] (the camera shows through it). */
private fun DrawScope.veil(color: Color, hole: Path.() -> Unit) {
    val p = Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(Offset.Zero, size)); hole() }
    drawPath(p, color)
}

fun DrawScope.skinSplash(s: Skin, pal: Palette, ms: Float, tm: TextMeasurer) {
    val c = center
    val diag = hypot(size.width, size.height)
    when (s) {
        Skin.GALAXY -> {
            // a blue point swells into a rounded window that grows past the screen edges
            val o = eio(seg(ms, 200f, 900f))
            val w = 24f + (diag * 1.15f) * o
            val r = w * 0.28f
            val rect = Rect(c - Offset(w / 2, w / 2), Size(w, w))
            veil(Color.Black) { addRoundRect(RoundRect(rect, CornerRadius(r))) }
            val glow = 1f - seg(ms, 500f, 950f)
            drawRoundRect(pal.accent.copy(alpha = 0.9f * glow), rect.topLeft, rect.size, CornerRadius(r), style = Stroke(6f))
            val dot = 1f - seg(ms, 180f, 320f)
            if (dot > 0f) drawCircle(pal.accent, 10f + 8f * sin(ms / 60f).coerceAtLeast(0f), c, alpha = dot)
        }
        Skin.BANANA -> {
            // the shutter ring pops up where the shutter sits, then the picture opens out from it
            val sc = Offset(c.x, size.height * 0.86f)
            val pop = eo(seg(ms, 0f, 260f))
            val o = eio(seg(ms, 260f, 860f))
            val r = 38f + diag * o
            veil(Color.Black) { addOval(Rect(sc, r)) }
            val ring = 1f - seg(ms, 420f, 880f)
            drawCircle(Color.White, (28f + 10f * pop) * (1f + o * 4f), sc, alpha = ring, style = Stroke(9f))
            drawCircle(pal.accent, r, sc, alpha = ring * 0.8f, style = Stroke(4f))
        }
        Skin.MODERN -> {
            // three tonal dots bounce, join, and open as a circle
            val join = eio(seg(ms, 300f, 520f))
            val o = eio(seg(ms, 520f, 1000f))
            val r = diag * o
            veil(pal.screen) { addOval(Rect(c, r)) }
            if (o < 0.25f) {
                val cols = listOf(pal.accent, pal.chipSel, pal.dim)
                for (i in 0..2) {
                    val x = c.x + (i - 1) * 34f * (1f - join)
                    val y = c.y - 18f * kotlin.math.abs(sin(ms / 110f + i)) * (1f - join)
                    drawCircle(cols[i], 13f + 8f * join, Offset(x, y), alpha = 1f - o * 4f)
                }
            }
        }
        Skin.MIRAGE -> {
            // power-on: a thin name with an orange rule, then the focal-plane shutter curtain drops away
            val drop = eio(seg(ms, 520f, 1080f))
            val top = size.height * drop
            drawRect(Color.Black, Offset(0f, top), Size(size.width, size.height - top + 1f))
            // curtain slats
            var y = top + 2f
            while (y < size.height) { drawLine(Color.White.copy(alpha = 0.06f), Offset(0f, y), Offset(size.width, y), 1f); y += 22f }
            val a = seg(ms, 0f, 260f) * (1f - seg(ms, 480f, 620f))
            if (a > 0f) {
                val t = tm.measure("RealCam", TextStyle(color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Light, letterSpacing = 6.sp))
                drawText(t, topLeft = c - Offset(t.size.width / 2f, t.size.height / 2f), alpha = a)
                val w = t.size.width * eo(seg(ms, 100f, 420f))
                drawRect(pal.accent, Offset(c.x - w / 2, c.y + t.size.height / 2f + 8f), Size(w, 3f), alpha = a)
            }
        }
        Skin.VERDICT -> {
            // mirror flips up: a red seam glows, the two halves part
            val o = eio(seg(ms, 420f, 1060f))
            val half = size.height / 2f
            drawRect(Color(0xFF0A0A0A), Offset.Zero, Size(size.width, half * (1f - o)))
            drawRect(Color(0xFF0A0A0A), Offset(0f, half + half * o), Size(size.width, half * (1f - o) + 1f))
            val seam = seg(ms, 80f, 360f) * (1f - o)
            if (seam > 0f) {
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, pal.accent.copy(alpha = 0.7f), Color.Transparent), half - 40f, half + 40f),
                    Offset(0f, half - 40f), Size(size.width * seg(ms, 80f, 360f), 80f), alpha = seam)
                drawLine(pal.accent, Offset(0f, half), Offset(size.width * seg(ms, 80f, 360f), half), 3f, alpha = seam)
            }
        }
        Skin.EXPERT_LITE -> expertLiteSplash(ms, pal.accent)
        Skin.EXPERT -> {
            // a red dot, a hairline drawn from it, then the hairline opens like a letterbox
            val dot = eo(seg(ms, 0f, 180f))
            val line = eio(seg(ms, 160f, 480f))
            val open = eio(seg(ms, 480f, 1000f))
            val hh = size.height / 2f * open
            veil(Color(0xFF0C0C0C)) { addRect(Rect(Offset(0f, c.y - hh), Size(size.width, hh * 2f))) }
            val la = 1f - open
            drawLine(Color.White.copy(alpha = 0.9f * la), Offset(c.x - size.width / 2f * line, c.y - hh), Offset(c.x + size.width / 2f * line, c.y - hh), 1.5f)
            if (open < 1f) drawLine(Color.White.copy(alpha = 0.9f * la), Offset(c.x - size.width / 2f * line, c.y + hh), Offset(c.x + size.width / 2f * line, c.y + hh), 1.5f)
            drawCircle(pal.accent, 9f * dot, Offset(c.x, c.y - hh - 26f), alpha = la)
        }
        Skin.SILHOUETTE -> {
            // film advances across the body, the counter clicks to 1, then a frame opens onto the camera
            val adv = eio(seg(ms, 0f, 700f))
            val open = eio(seg(ms, 700f, 1280f))
            val bandH = size.width * 0.62f
            val fw = bandH * 1.2f
            val frame = Rect(c - Offset(fw / 2, bandH * 0.36f), Size(fw, bandH * 0.72f))
            val grow = Rect(frame.left - (frame.left + 40f) * open, frame.top - (frame.top + 40f) * open,
                frame.right + (size.width - frame.right + 40f) * open, frame.bottom + (size.height - frame.bottom + 40f) * open)
            veil(pal.plate) { addRoundRect(RoundRect(grow, CornerRadius(22f + 30f * open))) }
            val a = 1f - open
            if (a > 0f) {
                // film band with sprocket holes, scrolling left
                val bandTop = c.y - bandH / 2
                drawRect(Color(0xFF1A120C), Offset(0f, bandTop), Size(size.width, bandH * 0.14f), alpha = a)
                drawRect(Color(0xFF1A120C), Offset(0f, c.y + bandH * 0.36f), Size(size.width, bandH * 0.14f), alpha = a)
                val shift = -adv * fw
                var x = (shift % 46f) - 46f
                while (x < size.width) {
                    drawRoundRect(Color(0xFFE9D9BC), Offset(x, bandTop + bandH * 0.04f), Size(22f, bandH * 0.06f), CornerRadius(4f), alpha = a)
                    drawRoundRect(Color(0xFFE9D9BC), Offset(x, c.y + bandH * 0.40f), Size(22f, bandH * 0.06f), CornerRadius(4f), alpha = a)
                    x += 46f
                }
                drawRoundRect(Color(0xFFE0B25A), frame.topLeft, frame.size, CornerRadius(22f), alpha = a * 0.9f, style = Stroke(4f))
                val n = if (adv < 0.85f) "0" else "1"
                val t = tm.measure(n, TextStyle(color = Color(0xFF2A1E15), fontSize = 30.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold))
                val wc = Offset(c.x, frame.top - 70f)
                drawCircle(Color(0xFF1A120C), 46f, wc, alpha = a)
                drawCircle(Color(0xFFF3E7CF), 38f, wc, alpha = a)
                drawText(t, topLeft = wc - Offset(t.size.width / 2f, t.size.height / 2f), alpha = a)
            }
        }
        Skin.FIND -> {
            // rangefinder: the double image in the focus patch merges, then the bright-line frame opens to the edges
            val merge = eio(seg(ms, 0f, 600f))
            val open = eio(seg(ms, 600f, 1180f))
            val pw = size.minDimension * 0.28f
            val ph = pw * 0.7f
            val fr = Rect(
                c.x - pw / 2 - (c.x - pw / 2 + 4f) * open, c.y - ph / 2 - (c.y - ph / 2 + 4f) * open,
                c.x + pw / 2 + (size.width - c.x - pw / 2 + 4f) * open, c.y + ph / 2 + (size.height - c.y - ph / 2 + 4f) * open,
            )
            veil(pal.plate) { addRect(fr) }
            val a = 1f - open
            if (merge < 1f || a > 0f) {
                val off = (1f - merge) * pw * 0.35f
                drawCircle(Color(0xFFFFD98A), ph * 0.32f, c - Offset(off, 0f), alpha = 0.55f * a)
                drawCircle(Color(0xFFEDE2D0), ph * 0.32f, c + Offset(off, 0f), alpha = 0.55f * a)
            }
            val l = 26f + 30f * open
            val col = Color.White.copy(alpha = 0.95f * a.coerceAtLeast(0.15f))
            listOf(fr.topLeft to Offset(1f, 1f), fr.topRight to Offset(-1f, 1f), fr.bottomLeft to Offset(1f, -1f), fr.bottomRight to Offset(-1f, -1f)).forEach { (o, d) ->
                drawLine(col, o, o + Offset(l * d.x, 0f), 4f); drawLine(col, o, o + Offset(0f, l * d.y), 4f)
            }
        }
        Skin.CERAMIC -> {
            // LCD power-on: a line spreads into the backlight, READY blinks, then the screen dissolves block by block
            val on = eio(seg(ms, 0f, 340f))
            val dissolve = seg(ms, 760f, 1200f)
            val cell = size.width / 12f
            val cols = 12
            val rows = (size.height / cell).toInt() + 1
            var k = 0
            for (r in 0 until rows) for (col in 0 until cols) {
                val order = ((r * 7919 + col * 104729 + k * 31) % 1000) / 1000f
                k++
                if (dissolve > order) continue
                val x = col * cell; val y = r * cell
                val bandH = size.height * on
                val top = maxOf(y, c.y - bandH / 2); val bot = minOf(y + cell, c.y + bandH / 2)
                drawRect(Color(0xFF0E0B07), Offset(x, y), Size(cell + 1f, cell + 1f))
                if (bot > top) drawRect(pal.lcd, Offset(x, top), Size(cell + 1f, bot - top))
            }
            val blink = seg(ms, 360f, 420f) * (if (((ms - 360f) / 140f).toInt() % 2 == 0) 1f else 0.25f) * (1f - dissolve * 2f).coerceAtLeast(0f)
            if (blink > 0f) {
                val t = tm.measure("READY", TextStyle(color = pal.lcdInk, fontSize = 26.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, letterSpacing = 4.sp))
                drawText(t, topLeft = c - Offset(t.size.width / 2f, t.size.height / 2f), alpha = blink)
            }
        }
        Skin.PRO, Skin.GALAXY_CLASSIC, Skin.BANANA_CLASSIC, Skin.PRISM, Skin.TILE, Skin.TERMINAL -> skin2Splash(s, pal, ms, tm)
        Skin.SIMPLE, Skin.MEDIUM, Skin.SNAP, Skin.YELLOW, Skin.PANEL, Skin.METAL, Skin.HALF -> skin3Splash(s, pal, ms, tm)
        Skin.INSTANT -> instantSplash(ms, pal.accent)
        Skin.GLASS -> glassSplash(ms, pal.accent)
        Skin.MIRAGE_CLASSIC -> mirageClassicSplash(ms, pal.accent, tm)
        Skin.ATELIER -> atelierSplash(ms, pal)
        Skin.STANDARD -> Unit
    }
}
