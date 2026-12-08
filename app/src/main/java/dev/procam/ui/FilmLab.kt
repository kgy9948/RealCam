package dev.procam.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.procam.CameraViewModel
import dev.procam.tx
import dev.procam.txf
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * 실험실 film gimmicks of the classic themes (off by default, settings › 실험실):
 *  - change the film when the roll is full: FIND · PRISM · METAL turn their mode dial as a rewind crank (two turns, or
 *    a tap spins it), SILHOUETTE · HALF · CERAMIC · INSTANT load a new roll / pack with a swipe across a themed card;
 *  - wind on after every shot: lever (FIND · PRISM · METAL), thumbwheel (SILHOUETTE · HALF), slide (CERAMIC),
 *    pulling the print out (INSTANT).
 * The two never overlap: a full roll asks only for a film change, and a new roll starts wound on.
 */

/** The film control over the viewfinder: the change card / rewind hint when the roll is full, else the wind control. */
@Composable
internal fun FilmLabOverlay(vm: CameraViewModel, skin: Skin, modifier: Modifier = Modifier) {
    if (!skin.filmBody) return
    Box(modifier) {
        when {
            vm.filmOut && skin.rewindDial -> RewindHint(vm, skin, Modifier.align(Alignment.TopCenter).padding(top = 56.dp))
            vm.filmOut -> FilmChangeCard(vm, skin, Modifier.align(Alignment.Center))
            vm.needsWind -> FilmWindControl(vm, skin, Modifier.align(Alignment.CenterEnd).padding(end = 10.dp))
        }
    }
}

/** Shake on a blocked shutter press. */
@Composable
private fun nudgeOffset(vm: CameraViewModel): Float {
    val a = remember { Animatable(0f) }
    LaunchedEffect(vm.filmNudgeTick) {
        if (vm.filmNudgeTick == 0) return@LaunchedEffect
        for (x in listOf(14f, -12f, 9f, -6f, 3f, 0f)) a.animateTo(x, tween(45))
    }
    return a.value
}

private class FilmLook(val bg: Color, val ink: Color, val dim: Color, val accent: Color, val edge: Color, val font: FontFamily, val shape: RoundedCornerShape)

private fun filmLook(skin: Skin): FilmLook {
    val p = Themes.p
    return when (skin) {
        Skin.SILHOUETTE -> FilmLook(Color(0xFFF3E7CF), Color(0xFF2A1E15), Color(0xFF6E5A44), Color(0xFFB0772E), Color(0xFF9C7A45), FontFamily.Serif, RoundedCornerShape(4.dp))
        Skin.HALF -> FilmLook(Color(0xFFE4E3DF), Color(0xFF2A2622), Color(0xFF5E5A54), Color(0xFFB8432F), Color(0xFF8E8A84), FontFamily.Serif, RoundedCornerShape(3.dp))
        Skin.CERAMIC -> FilmLook(Color(0xFF9DA889), Color(0xFF1F261A), Color(0xFF3E4A34), Color(0xFF1F261A), Color(0xFF5E6A4E), FontFamily.Monospace, RoundedCornerShape(6.dp))
        Skin.INSTANT -> FilmLook(Color(0xFFFBF8F1), Color(0xFF1E1E1E), Color(0xFF6A665E), INSTANT_STRIPE[0], Color(0xFFD9D3C7), FontFamily.Default, RoundedCornerShape(18.dp))
        Skin.METAL -> FilmLook(Color(0xFF1C1C1C), Color(0xFFF2F2EF), Color(0xFFA9A9A4), p.accent, Color(0xFF6B6B6B), FontFamily.Default, RoundedCornerShape(3.dp))
        Skin.PRISM -> FilmLook(Color(0xFF151210), Color(0xFFEDE6DA), Color(0xFFA59D90), p.accent, Color(0xFF5C564E), FontFamily.Default, RoundedCornerShape(4.dp))
        else -> FilmLook(Color(0xFF2A241E), Color(0xFFF3E7CF), Color(0xFFB9A98F), p.accent, Color(0xFF8C7B62), FontFamily.Serif, RoundedCornerShape(6.dp))   // FIND
    }
}

// ------------------------------------------------------------------ film change: rewind crank (dial themes)

@Composable
private fun RewindHint(vm: CameraViewModel, skin: Skin, modifier: Modifier) {
    val l = filmLook(skin)
    val dx = nudgeOffset(vm)
    Column(
        modifier.offset { IntOffset(dx.dp.roundToPx(), 0) }.widthIn(max = 320.dp).clip(l.shape).background(l.bg.copy(alpha = 0.92f))
            .border(1.dp, l.edge, l.shape).padding(horizontal = 16.dp, vertical = 10.dp).testTag("filmOut"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(tx("필름을 갈아주세요"), color = l.accent, fontSize = 17.sp, fontWeight = FontWeight.Bold, fontFamily = l.font)
        Text(keepAll(txf("{0}장을 다 찍었습니다 · 모드 다이얼을 크랭크처럼 두 바퀴 돌려 되감으세요 (탭하면 자동)", vm.rollSize)),
            color = l.ink, fontSize = 12.sp, fontFamily = l.font, textAlign = TextAlign.Center, lineHeight = 16.sp)
    }
}

/**
 * The mode dial while the roll is full (FIND · PRISM · METAL): the same knurled dial, now with a folding rewind crank and
 * the frame counter in the hub. Two turns clockwise (or a tap: it spins by itself) rewind the film; the counter runs to 0.
 */
@Composable
internal fun RewindCrankDial(vm: CameraViewModel, size: Dp) {
    val turns = 720f
    var total by remember { mutableFloatStateOf(0f) }
    val auto = remember { Animatable(0f) }
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val measurer = rememberTextMeasurer()
    val p = Themes.p
    fun advance(to: Float) {
        val before = total
        total = to.coerceIn(0f, turns)
        if ((total / 45f).toInt() != (before / 45f).toInt()) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        vm.setFilmChangeProgress(total / turns)
        if (total >= turns) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); vm.loadNewFilm() }
    }
    fun spin() {
        scope.launch {
            auto.snapTo(total)
            auto.animateTo(turns, tween(((turns - total) / turns * 1800).toInt().coerceAtLeast(200), easing = LinearEasing)) { advance(value) }
        }
    }
    Box(
        Modifier.size(size).testTag("rewindDial")
            .semantics { contentDescription = tx("되감기 크랭크 · 돌리거나 탭하면 필름을 되감습니다"); onClick { spin(); true } }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val c = Offset(this.size.width / 2f, this.size.height / 2f)
                    fun ang(q: Offset) = Math.toDegrees(atan2((q.x - c.x).toDouble(), -(q.y - c.y).toDouble())).toFloat()
                    var last = ang(down.position)
                    var moved = false
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) break
                        val a = ang(ch.position)
                        var d = a - last
                        if (d > 180f) d -= 360f
                        if (d < -180f) d += 360f
                        last = a
                        if ((ch.position - down.position).getDistance() > 8.dp.toPx()) moved = true
                        if (!moved) continue
                        ch.consume()
                        // a rewind crank only turns one way (clockwise); turning back does not undo it
                        if (d > 0f) advance(total + d)
                    }
                    if (!moved) spin()
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val r = this.size.minDimension / 2f
            drawCircle(Color.Black.copy(alpha = 0.3f), r, c + Offset(0f, 3f))
            drawCircle(Brush.radialGradient(listOf(Color(0xFFF2EFE9), Color(0xFFB5AFA4), Color(0xFF6B655C)), c, r), r, c)
            for (k in 0 until 72) {
                val a = Math.toRadians((k * 5f + total).toDouble())
                drawLine(Color.Black.copy(alpha = 0.3f), c + Offset((r * sin(a)).toFloat(), (-r * cos(a)).toFloat()),
                    c + Offset(((r - 5f) * sin(a)).toFloat(), (-(r - 5f) * cos(a)).toFloat()), 1.2f)
            }
            drawCircle(Color(0xFF2A241E), r * 0.74f, c)
            // rewind arrow printed on the face
            drawArc(Color(0xFFFFB25B).copy(alpha = 0.8f), -60f, 240f, false, c - Offset(r * 0.58f, r * 0.58f), Size(r * 1.16f, r * 1.16f),
                style = Stroke(1.6f, cap = StrokeCap.Round))
            val tp = c + Offset((r * 0.58f * cos(Math.toRadians(180.0))).toFloat(), (r * 0.58f * sin(Math.toRadians(180.0))).toFloat())
            drawPath(Path().apply { moveTo(tp.x - 4f, tp.y - 6f); lineTo(tp.x + 4f, tp.y - 6f); lineTo(tp.x, tp.y + 2f); close() }, Color(0xFFFFB25B))
            val r9 = measurer.measure("R", TextStyle(color = Color(0xFFFFB25B), fontSize = 10.sp, fontWeight = FontWeight.Black))
            drawText(r9, topLeft = Offset(c.x - r9.size.width / 2f, c.y - r * 0.5f - r9.size.height / 2f))
            // the folding crank, turning with the dial
            rotate(total, c) {
                val end = c + Offset(0f, -r * 0.92f)
                drawLine(Color(0xFF1A1A1A), c, end, r * 0.16f, cap = StrokeCap.Round)
                drawLine(Color(0xFFD8D4CC), c, end, r * 0.09f, cap = StrokeCap.Round)
                drawCircle(Color(0xFF111111), r * 0.15f, end)
                drawCircle(Color(0xFF3A3A3A), r * 0.09f, end)
            }
            drawCircle(Color(0xFF8C877E), r * 0.24f, c)
            val n = measurer.measure("${vm.filmCounter}", TextStyle(color = Color(0xFF1A1A1A), fontSize = 10.sp, fontWeight = FontWeight.Bold))
            drawText(n, topLeft = Offset(c.x - n.size.width / 2f, c.y - n.size.height / 2f))
            drawPath(Path().apply { moveTo(c.x - 6f, 0f); lineTo(c.x + 6f, 0f); lineTo(c.x, 9f); close() }, p.accent)
        }
    }
}

/** Caption under the round mode dials (FIND · PRISM · METAL): the mode, or the rewind call while the roll is full. */
@Composable
internal fun DialCaption(vm: CameraViewModel, maxW: Dp = 100.dp) {
    if (vm.filmOut) Text(tx("↻ 되감기"), color = Themes.p.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.widthIn(max = maxW))
    else Text(vm.mode.title, color = TextDim, fontSize = 10.sp, maxLines = 1, modifier = Modifier.widthIn(max = maxW))
}

// ------------------------------------------------------------------ film change: swipe card (button themes)

/**
 * SILHOUETTE · HALF · CERAMIC · INSTANT: "필름을 갈아주세요" on a card in the theme's look; the swipe pulls the old roll (pack)
 * out of the open back and loads a new one, while the frame counter runs back to 0.
 */
@Composable
private fun FilmChangeCard(vm: CameraViewModel, skin: Skin, modifier: Modifier) {
    val l = filmLook(skin)
    val dx = nudgeOffset(vm)
    val prog = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val measurer = rememberTextMeasurer()
    val instant = skin == Skin.INSTANT
    fun finish() {
        scope.launch {
            prog.animateTo(1f, tween(((1f - prog.value) * 500).toInt().coerceAtLeast(60))) { vm.setFilmChangeProgress(value) }
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            vm.loadNewFilm()
        }
    }
    Column(
        modifier.offset { IntOffset(dx.dp.roundToPx(), 0) }.padding(16.dp).width(300.dp).clip(l.shape).background(l.bg).border(1.5.dp, l.edge, l.shape)
            .padding(14.dp).testTag("filmOut"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (instant) Box(Modifier.fillMaxWidth().height(4.dp).background(Brush.horizontalGradient(INSTANT_STRIPE.flatMap { listOf(it, it) })))
        Text(if (skin == Skin.CERAMIC) "FILM END" else tx("필름을 갈아주세요"), color = l.accent, fontSize = 19.sp, fontWeight = FontWeight.Bold,
            fontFamily = l.font, modifier = Modifier.padding(top = 6.dp))
        if (skin == Skin.CERAMIC) Text(tx("필름을 갈아주세요"), color = l.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = l.font)
        Text(keepAll(if (instant) txf("{0}장 팩을 다 찍었습니다 · 밀어서 새 필름 팩을 넣으세요", vm.rollSize)
            else txf("{0}장을 다 찍었습니다 · 밀어서 새 필름을 넣으세요", vm.rollSize)),
            color = l.dim, fontSize = 12.sp, fontFamily = l.font, textAlign = TextAlign.Center, lineHeight = 16.sp, modifier = Modifier.padding(top = 2.dp))
        Spacer(Modifier.height(8.dp))
        // the open back: old cartridge out to the left, film rewinding, new cartridge in from the right
        Canvas(Modifier.fillMaxWidth().height(86.dp)) {
            val t = prog.value
            val w = size.width; val h = size.height
            drawRoundRect(l.ink.copy(alpha = 0.12f), Offset(w * 0.18f, h * 0.08f), Size(w * 0.64f, h * 0.84f), CornerRadius(6f))
            drawRoundRect(l.edge, Offset(w * 0.18f, h * 0.08f), Size(w * 0.64f, h * 0.84f), CornerRadius(6f), style = Stroke(1.5f))
            if (instant) {
                // pack: slides down out of the door, a new pack slides up in; the dark slide pops out at the end
                val old = h * 0.14f + t.coerceAtMost(0.5f) * 2f * h
                if (t < 0.5f) drawPack(Offset(w * 0.25f, old), Size(w * 0.5f, h * 0.72f), l, darkSlide = false)
                if (t > 0.5f) {
                    val k = (t - 0.5f) * 2f
                    drawPack(Offset(w * 0.25f, h * 0.14f + (1f - k) * h), Size(w * 0.5f, h * 0.72f), l, darkSlide = k < 0.95f)
                }
            } else {
                // 35 mm: the strip winds back into the cartridge, the cartridge leaves, a fresh one drops in
                val stripLen = (1f - (t * 2f).coerceAtMost(1f)) * w * 0.4f
                if (stripLen > 1f) drawFilmStrip(Offset(w * 0.34f, h * 0.3f), Size(stripLen, h * 0.4f), l)
                val oldX = w * 0.22f - (if (t > 0.5f) (t - 0.5f) * 2f * w * 0.4f else 0f)
                if (t <= 0.95f) drawCartridge(Offset(oldX, h * 0.18f), Size(w * 0.13f, h * 0.64f), l, fresh = false)
                if (t > 0.6f) {
                    val k = ((t - 0.6f) / 0.4f).coerceIn(0f, 1f)
                    drawCartridge(Offset(w * 0.22f + (1f - k) * w * 0.7f, h * 0.18f), Size(w * 0.13f, h * 0.64f), l, fresh = true)
                }
            }
            val txt = measurer.measure("${vm.filmCounter}", TextStyle(color = l.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = l.font))
            drawRoundRect(l.bg, Offset(w - txt.size.width - 14f, 2f), Size(txt.size.width + 12f, txt.size.height + 2f), CornerRadius(4f))
            drawText(txt, topLeft = Offset(w - txt.size.width - 8f, 3f))
        }
        Spacer(Modifier.height(8.dp))
        // the swipe track
        Box(
            Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(50)).background(l.ink.copy(alpha = 0.1f)).border(1.dp, l.edge, RoundedCornerShape(50))
                .testTag("filmSwipe")
                .semantics { contentDescription = tx("밀어서 새 필름 넣기"); onClick { finish(); true } }
                .pointerInput(Unit) {
                    val knob = 46.dp.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val span = (this.size.width - knob).coerceAtLeast(1f)
                        val start = prog.value
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) break
                            ch.consume()
                            val v = (start + (ch.position.x - down.position.x) / span).coerceIn(0f, 1f)
                            scope.launch { prog.snapTo(v) }
                            vm.setFilmChangeProgress(v)
                        }
                        if (prog.value > 0.8f) finish()
                        else scope.launch {
                            prog.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium)) { vm.setFilmChangeProgress(value) }
                        }
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(if (instant) tx("밀어서 팩 교체  ▶▶") else tx("밀어서 필름 교체  ▶▶"), color = l.dim, fontSize = 12.sp, fontFamily = l.font,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Canvas(Modifier.fillMaxWidth().height(46.dp)) {
                val k = size.height
                val x = prog.value * (size.width - k)
                drawCircle(l.accent, k / 2f - 3f, Offset(x + k / 2f, k / 2f))
                // a little cartridge / pack glyph on the knob
                if (instant) drawRect(Color.White, Offset(x + k * 0.3f, k * 0.3f), Size(k * 0.4f, k * 0.4f))
                else {
                    drawRoundRect(Color.White, Offset(x + k * 0.36f, k * 0.26f), Size(k * 0.28f, k * 0.48f), CornerRadius(4f))
                    drawRect(l.accent, Offset(x + k * 0.44f, k * 0.2f), Size(k * 0.12f, k * 0.08f))
                }
            }
        }
    }
}

private fun DrawScope.drawCartridge(at: Offset, s: Size, l: FilmLook, fresh: Boolean) {
    drawRoundRect(if (fresh) l.accent else l.ink.copy(alpha = 0.7f), at, s, CornerRadius(s.width * 0.3f))
    drawRect(l.ink.copy(alpha = 0.85f), Offset(at.x + s.width * 0.3f, at.y - s.height * 0.08f), Size(s.width * 0.4f, s.height * 0.1f))
    drawRect(Color.White.copy(alpha = 0.35f), Offset(at.x + s.width * 0.15f, at.y + s.height * 0.2f), Size(s.width * 0.18f, s.height * 0.6f))
}

private fun DrawScope.drawFilmStrip(at: Offset, s: Size, l: FilmLook) {
    drawRect(Color(0xFF3A2A1A), at, s)
    val hole = s.height * 0.12f
    var x = at.x + 3f
    while (x < at.x + s.width - hole) {
        drawRect(l.bg, Offset(x, at.y + 2f), Size(hole, hole))
        drawRect(l.bg, Offset(x, at.y + s.height - hole - 2f), Size(hole, hole))
        x += hole * 2.2f
    }
}

private fun DrawScope.drawPack(at: Offset, s: Size, l: FilmLook, darkSlide: Boolean) {
    drawRoundRect(Color(0xFF1E1E1E), at, s, CornerRadius(5f))
    drawRoundRect(if (darkSlide) Color(0xFF0A0A0A) else Color(0xFFFBF8F1), Offset(at.x + s.width * 0.12f, at.y + s.height * 0.12f),
        Size(s.width * 0.76f, s.height * 0.62f), CornerRadius(3f))
    INSTANT_STRIPE.forEachIndexed { i, c -> drawRect(c, Offset(at.x + s.width * (0.12f + i * 0.08f), at.y + s.height * 0.82f), Size(s.width * 0.08f, s.height * 0.06f)) }
}

// ------------------------------------------------------------------ winding after every shot

/** The wind control of the theme, with "필름을 감아주세요" over it. */
@Composable
private fun FilmWindControl(vm: CameraViewModel, skin: Skin, modifier: Modifier) {
    val l = filmLook(skin)
    val dy = nudgeOffset(vm)
    Column(
        modifier.offset { IntOffset(0, dy.dp.roundToPx()) }.clip(l.shape).background(l.bg.copy(alpha = 0.9f)).border(1.dp, l.edge, l.shape)
            .padding(horizontal = 10.dp, vertical = 8.dp).testTag("filmWind"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(tx("필름을 감아주세요"), color = l.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = l.font)
        Text(when (skin) {
            Skin.FIND, Skin.PRISM, Skin.METAL -> tx("레버를 끝까지 젖히세요")
            Skin.SILHOUETTE, Skin.HALF -> tx("썸휠을 왼쪽으로 굴리세요")
            Skin.CERAMIC -> tx("ADV 스위치를 끝까지 미세요")
            else -> tx("나온 사진을 아래로 뽑으세요")
        }, color = l.dim, fontSize = 10.sp, fontFamily = l.font, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        when (skin) {
            Skin.FIND, Skin.PRISM, Skin.METAL -> WindLever(vm, skin, l)
            Skin.SILHOUETTE, Skin.HALF -> WindWheel(vm, skin, l)
            Skin.CERAMIC -> WindSlide(vm, l)
            else -> PullPrint(vm, l)
        }
    }
}

/** Film advance lever: swing it from rest (left) over the top to the right; it springs back. */
@Composable
private fun WindLever(vm: CameraViewModel, skin: Skin, l: FilmLook) {
    val ang = remember { Animatable(0f) }   // 0 = rest, 150 = wound
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var done by remember { mutableFloatStateOf(0f) }
    val tipColor = when (skin) { Skin.METAL -> Color(0xFF111111); Skin.PRISM -> Color(0xFF2B2622); else -> Color(0xFFE9E4DA) }
    Canvas(
        Modifier.size(width = 150.dp, height = 96.dp).testTag("windLever")
            .semantics { contentDescription = tx("필름 감기 레버"); onClick { vm.windFilm(); true } }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val pivot = Offset(this.size.width / 2f, this.size.height * 0.86f)
                    fun theta(q: Offset): Float {
                        val a = Math.toDegrees(atan2((pivot.y - q.y).toDouble(), (q.x - pivot.x).toDouble())).toFloat()   // 0 right, 90 up, 180 left
                        return (180f - (if (a < -90f) a + 360f else a)).coerceIn(0f, 165f)
                    }
                    var best = 0f
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) break
                        ch.consume()
                        val t = theta(ch.position)
                        // the lever only follows forward from where it is (no jumping ahead from a tap at the far end)
                        if (t <= best + 40f) {
                            if ((t / 30f).toInt() > (best / 30f).toInt()) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            best = maxOf(best, t)
                            scope.launch { ang.snapTo(t) }
                        }
                    }
                    if (best >= 135f) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); done += 1f; vm.windFilm() }
                    scope.launch { ang.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow)) }
                }
            },
    ) {
        val pivot = Offset(size.width / 2f, size.height * 0.86f)
        val len = size.width * 0.44f
        // travel arc
        drawArc(l.edge.copy(alpha = 0.6f), 180f, 150f, false, pivot - Offset(len, len), Size(len * 2, len * 2), style = Stroke(1.5f,
            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6f, 6f))))
        // lever: rest points left; angle runs clockwise over the top
        val a = Math.toRadians((180f - ang.value).toDouble())
        val end = pivot + Offset((len * cos(a)).toFloat(), (-len * sin(a)).toFloat())
        drawLine(Color(0xFF2A2A2A), pivot, end, 12f, cap = StrokeCap.Round)
        drawLine(Brush.linearGradient(listOf(Color(0xFFF4F4F2), Color(0xFF9A9A98)), pivot, end), pivot, end, 8f, cap = StrokeCap.Round)
        val tipEnd = pivot + Offset(((len + 14f) * cos(a)).toFloat(), (-(len + 14f) * sin(a)).toFloat())
        drawLine(tipColor, end, tipEnd, 16f, cap = StrokeCap.Round)
        drawCircle(Brush.radialGradient(listOf(Color.White, Color(0xFF8E8E8C)), pivot, 16f), 15f, pivot)
        drawCircle(Color(0xFF444444), 15f, pivot, style = Stroke(1.2f))
        // end stop mark
        val s = Math.toRadians(30.0)
        drawCircle(l.accent, 4f, pivot + Offset(((len + 8f) * cos(s)).toFloat(), (-(len + 8f) * sin(s)).toFloat()))
    }
}

/** Thumbwheel: roll it to the left until it clicks (about one and a half wheel widths). */
@Composable
private fun WindWheel(vm: CameraViewModel, skin: Skin, l: FilmLook) {
    var rolled by remember { mutableFloatStateOf(0f) }
    val haptic = LocalHapticFeedback.current
    val need = 200f   // dp
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(
            Modifier.size(width = 150.dp, height = 46.dp).testTag("windWheel")
                .semantics { contentDescription = tx("필름 감기 썸휠"); onClick { vm.windFilm(); true } }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        var last = down.position.x
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) break
                            ch.consume()
                            val d = (last - ch.position.x) / density   // leftwards in dp
                            last = ch.position.x
                            if (d > 0f) {
                                val before = rolled
                                rolled += d
                                if ((rolled / 25f).toInt() > (before / 25f).toInt()) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (rolled >= need) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); rolled = 0f; vm.windFilm(); break }
                            }
                        }
                    }
                },
        ) {
            val w = size.width; val h = size.height
            val body = if (skin == Skin.HALF) listOf(Color(0xFF3A3836), Color(0xFF8C8A86), Color(0xFF2A2826)) else listOf(Color(0xFF2A1E15), Color(0xFF6E5236), Color(0xFF1E150E))
            drawRoundRect(Brush.verticalGradient(body), Offset(0f, h * 0.12f), Size(w, h * 0.76f), CornerRadius(h * 0.2f))
            // ridges scroll with the roll (a cylinder: denser towards the edges)
            val shift = (rolled * density) % 14f
            var x = -shift
            while (x < w + 14f) {
                val u = (x / w).coerceIn(0f, 1f)
                val fade = 1f - abs(u - 0.5f) * 1.4f
                drawLine(Color.White.copy(alpha = 0.35f * fade.coerceAtLeast(0.1f)), Offset(x, h * 0.18f), Offset(x, h * 0.82f), 2f)
                drawLine(Color.Black.copy(alpha = 0.5f * fade.coerceAtLeast(0.1f)), Offset(x + 3f, h * 0.18f), Offset(x + 3f, h * 0.82f), 2f)
                x += 14f
            }
            drawRoundRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent, Color.Transparent, Color.Black.copy(alpha = 0.55f))),
                Offset(0f, h * 0.12f), Size(w, h * 0.76f), CornerRadius(h * 0.2f))
        }
        Box(Modifier.padding(top = 4.dp).size(width = 150.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(l.edge.copy(alpha = 0.4f))) {
            Box(Modifier.size(width = (150f * (rolled / need).coerceIn(0f, 1f)).dp, height = 4.dp).background(l.accent))
        }
        Text("◀◀", color = l.dim, fontSize = 10.sp)
    }
}

/** CERAMIC: the ADV slide switch — push the knob to the end of its slot; it springs back. */
@Composable
private fun WindSlide(vm: CameraViewModel, l: FilmLook) {
    val pos = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val measurer = rememberTextMeasurer()
    Canvas(
        Modifier.size(width = 160.dp, height = 44.dp).testTag("windSlide")
            .semantics { contentDescription = tx("필름 감기 ADV 스위치"); onClick { vm.windFilm(); true } }
            .pointerInput(Unit) {
                val knob = 44.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val span = (this.size.width - knob).coerceAtLeast(1f)
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) break
                        ch.consume()
                        val v = ((ch.position.x - down.position.x) / span).coerceIn(0f, 1f)
                        scope.launch { pos.snapTo(v) }
                    }
                    if (pos.value > 0.92f) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); vm.windFilm() }
                    scope.launch { pos.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium)) }
                }
            },
    ) {
        val w = size.width; val h = size.height
        drawRoundRect(Color(0xFF5E6A4E), Offset(0f, h * 0.25f), Size(w, h * 0.5f), CornerRadius(h * 0.25f))
        drawRoundRect(Color(0xFF2A3322), Offset(4f, h * 0.32f), Size(w - 8f, h * 0.36f), CornerRadius(h * 0.18f))
        val t = measurer.measure("ADV ▶", TextStyle(color = Color(0xFFB9C4A2), fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace))
        drawText(t, topLeft = Offset(w * 0.55f - t.size.width / 2f, h / 2f - t.size.height / 2f))
        val x = pos.value * (w - h)
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFE6E1D3), Color(0xFFA9A493))), Offset(x + 2f, 2f), Size(h - 4f, h - 4f), CornerRadius(8f))
        for (i in 0..2) drawLine(Color(0xFF6E6A5E), Offset(x + h * (0.35f + i * 0.15f), h * 0.3f), Offset(x + h * (0.35f + i * 0.15f), h * 0.7f), 2f)
    }
}

/** INSTANT: the print sticks out of the slot; pull it down and out. */
@Composable
private fun PullPrint(vm: CameraViewModel, l: FilmLook) {
    val pull = remember { Animatable(0f) }   // dp
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val need = 90f
    Canvas(
        Modifier.size(width = 130.dp, height = 170.dp).testTag("pullPrint")
            .semantics { contentDescription = tx("나온 사진 뽑기"); onClick { vm.windFilm(); true } }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) break
                        ch.consume()
                        val v = ((ch.position.y - down.position.y) / density).coerceIn(0f, need + 20f)
                        scope.launch { pull.snapTo(v) }
                    }
                    if (pull.value >= need) scope.launch {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        pull.animateTo(260f, tween(220))
                        vm.windFilm()
                        pull.snapTo(0f)
                    } else scope.launch { pull.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow)) }
                }
            },
    ) {
        val w = size.width
        val slotY = 12.dp.toPx()
        val py = pull.value * density
        val pw = w * 0.72f
        val ph = pw * 1.2f
        val left = (w - pw) / 2f
        val top = slotY - ph * 0.55f + py
        // print (behind the slot lip)
        drawRect(Color(0xFFFBF8F1), Offset(left, top), Size(pw, ph))
        drawRect(Color(0xFF6E6A63).copy(alpha = 0.85f), Offset(left + pw * 0.07f, top + pw * 0.07f), Size(pw * 0.86f, pw * 0.86f))
        drawRect(Color(0xFFD9D3C7), Offset(left, top), Size(pw, ph), style = Stroke(1f))
        // slot body
        drawRoundRect(Color(0xFF1E1E1E), Offset(0f, 0f), Size(w, slotY), CornerRadius(6f))
        INSTANT_STRIPE.forEachIndexed { i, c -> drawRect(c, Offset(w * (0.2f + i * 0.2f), slotY * 0.25f), Size(w * 0.2f, slotY * 0.22f)) }
        // pull arrow
        val ay = slotY + ph * 0.45f + 16f + py * 0.2f
        if (pull.value < need) drawPath(Path().apply { moveTo(w / 2f - 9f, ay); lineTo(w / 2f + 9f, ay); lineTo(w / 2f, ay + 11f); close() }, l.accent)
    }
}
