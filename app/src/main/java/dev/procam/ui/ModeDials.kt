package dev.procam.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.procam.CameraViewModel
import dev.procam.camera.CaptureMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The 전문-set mode dial differs per theme, in look and in how it is turned:
 *  WHEEL  — a big wheel seen from behind (only its top shows); swipe, it coasts on a flick (or clicks one notch per swipe)
 *  TOP    — a camera's top-plate dial seen from above; turn it with a circular drag round its centre
 *  LINEAR — a scale with a cursor; touch / slide straight to the mode you want
 *  DRUM   — a cylinder seen from the front, letters squeezed at the edges; swipe, coasts freely
 *  LENS   — a glass capsule; the letters slide under a magnifying lens; swipe
 * Every dial shows the mode card, chooses after a moment or on a tap, and springs back from modes this lens can't use.
 */
enum class DialShape { WHEEL, TOP, LINEAR, DRUM, LENS }
enum class DialGesture { COAST, DETENT, ROTARY, ABSOLUTE }
data class DialLook(val shape: DialShape, val gesture: DialGesture)

val Skin.dialLook: DialLook get() = when (this) {
    Skin.STANDARD -> DialLook(DialShape.WHEEL, DialGesture.COAST)
    Skin.MIRAGE -> DialLook(DialShape.WHEEL, DialGesture.DETENT)
    Skin.GALAXY, Skin.YELLOW -> DialLook(DialShape.LINEAR, DialGesture.ABSOLUTE)
    Skin.VERDICT, Skin.MODERN, Skin.INSTANT -> DialLook(DialShape.TOP, DialGesture.ROTARY)
    Skin.BANANA, Skin.EXPERT_LITE -> DialLook(DialShape.DRUM, DialGesture.COAST)
    Skin.PANEL -> DialLook(DialShape.DRUM, DialGesture.DETENT)
    Skin.GLASS -> DialLook(DialShape.LENS, DialGesture.COAST)
    else -> DialLook(DialShape.WHEEL, DialGesture.COAST)
}

/** Shared state of the non-wheel dials: position (in modes), pointing, choosing after the dwell. */
internal class DialCore(
    val vm: CameraViewModel, val dial: DialState, val modes: List<CaptureMode>,
    val pos: Animatable<Float, AnimationVector1D>, val scope: CoroutineScope, private val onDetent: () -> Unit,
) {
    val recording: Boolean get() = vm.recording
    var upAt = 0L
    fun current(): Int = (dial.pending?.let { modes.indexOf(it) } ?: modes.indexOf(vm.mode)).coerceAtLeast(0)
    fun point(idx: Int) {
        val m = modes[idx.coerceIn(0, modes.size - 1)]
        val next = if (m == vm.mode) null else m
        if (next != dial.pending) { dial.pending = next; onDetent() }
    }
    fun settle(target: Int, velocity: Float = 0f) {
        val t = target.coerceIn(0, modes.size - 1)
        point(t)
        scope.launch { pos.animateTo(t.toFloat(), spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow), initialVelocity = velocity) }
    }
    fun snap(v: Float) { scope.launch { pos.snapTo(v.coerceIn(-0.3f, modes.size - 0.7f)) } }
}

@Composable
internal fun rememberDialCore(vm: CameraViewModel, dial: DialState): DialCore {
    val modes = vm.modes
    val pos = remember(modes) { Animatable(modes.indexOf(vm.mode).coerceAtLeast(0).toFloat()) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(vm.mode, dial.pending, dial.dragging, modes) {
        if (dial.pending == null && !dial.dragging) pos.animateTo(modes.indexOf(vm.mode).coerceAtLeast(0).toFloat(), spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow))
    }
    LaunchedEffect(dial.pending) {
        val p = dial.pending ?: run { dial.progress = 0f; return@LaunchedEffect }
        val start = withFrameMillis { it }
        while (true) {
            val t = withFrameMillis { it } - start
            dial.progress = (t / DIAL_DWELL_MS.toFloat()).coerceAtMost(1f)
            if (t >= DIAL_DWELL_MS) break
        }
        if (dial.pending == p) {
            if (vm.modeAvailable(p)) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            commitDial(vm, dial)
        }
    }
    return remember(modes, pos, scope) { DialCore(vm, dial, modes, pos, scope) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } }
}

/** The theme's mode dial. */
@Composable
fun SkinModeDial(vm: CameraViewModel, dial: DialState) {
    val look = Themes.skin.dialLook
    if (look.shape == DialShape.WHEEL) { ModeDial(vm, dial, detent = look.gesture == DialGesture.DETENT); return }
    val core = rememberDialCore(vm, dial)
    BoxWithConstraints(Modifier.fillMaxWidth().height(STRIP_H).clipToBounds().testTag("modeDial")) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val density = LocalDensity.current
        val gestures: Modifier = when (look.gesture) {
            DialGesture.ROTARY -> topDialGeom(w, h, density).let { g -> Modifier.rotaryInput(core, g.c, g.k, TOP_STEP_DEG) }
            DialGesture.ABSOLUTE -> Modifier.absoluteInput(core) { x -> ((x - w * 0.08f) / (w * 0.84f) * (core.modes.size - 1)) }
            DialGesture.DETENT -> Modifier.swipeInput(core, with(density) { 58.dp.toPx() }, detent = true)
            DialGesture.COAST -> Modifier.swipeInput(core, with(density) { (if (look.shape == DialShape.LENS) 64.dp else 50.dp).toPx() }, detent = false)
        }
        val measurer = rememberTextMeasurer()
        val photoIcon = rememberVectorPainter(PhotoModeIcon)
        val ink = Ink; val accent = Accent; val dark = Themes.dark; val p = Themes.p
        Canvas(Modifier.fillMaxSize().then(gestures)) {
            val pos = core.pos.value
            fun glyphStyle(m: CaptureMode, centred: Boolean, fade: Float, big: Float = 1f) = TextStyle(
                fontSize = (if (m.glyph.length > 2) 13f else 18f).times(big).sp, fontWeight = FontWeight.Bold,
                color = when { !vm.modeAvailable(m) -> ink.copy(alpha = 0.25f); centred -> accent; else -> ink.copy(alpha = fade) },
            )
            when (look.shape) {
                DialShape.TOP -> {
                    // the front of a big top-plate dial seen from behind the camera: only the near rim of its face shows
                    // as a flat arc (letters ride round it, shrinking and fading away from the front), a knurled edge
                    // under it, the index notch above the front letter. Stays as low as the other strips.
                    val g = topDialGeom(size.width, size.height, density)
                    val c = g.c; val r = g.r; val k = g.k
                    val instant = Themes.skin == Skin.INSTANT
                    val edge = 6.dp.toPx()
                    val faceTop = 2.dp.toPx()
                    clipRect(top = faceTop) {
                        drawOval(if (dark) Color(0xFF26272B) else Color(0xFFB9B9C0), c + Offset(-r, -k * r + edge), Size(2 * r, 2 * k * r))
                        drawOval(Brush.verticalGradient(if (dark) listOf(Color(0xFF2C2D31), Color(0xFF4E4F55)) else listOf(Color(0xFFD6D6DC), Color(0xFFFFFFFF)),
                            faceTop, c.y + k * r), c - Offset(r, k * r), Size(2 * r, 2 * k * r))
                        for (q in -30..30) {
                            val a = Math.toRadians((q * 3f - (pos - pos.roundToInt()) * TOP_STEP_DEG).toDouble())
                            val x = c.x + r * sin(a).toFloat()
                            val y = c.y + k * r * cos(a).toFloat()
                            drawLine(ink.copy(alpha = 0.12f + 0.25f * cos(a).toFloat()), Offset(x, y + 1f), Offset(x, y + edge), 1.2f)
                        }
                        drawOval(ink.copy(alpha = 0.2f), c - Offset(r, k * r), Size(2 * r, 2 * k * r), style = Stroke(1f))
                        if (instant) core.modes.indices.forEach { i ->
                            val rr = r * 0.97f
                            drawArc(INSTANT_STRIPE[i % INSTANT_STRIPE.size], 90f - (i - pos) * TOP_STEP_DEG - TOP_STEP_DEG / 2f, TOP_STEP_DEG, false,
                                c - Offset(rr, k * rr), Size(2 * rr, 2 * k * rr), style = Stroke(3.dp.toPx()))
                        }
                        core.modes.forEachIndexed { i, m ->
                            val deg = (i - pos) * TOP_STEP_DEG
                            if (abs(deg) > 80f) return@forEachIndexed
                            val a = Math.toRadians(deg.toDouble())
                            val cs = cos(a).toFloat()
                            val rr = r * 0.78f
                            val pt = c + Offset(rr * sin(a).toFloat(), k * rr * cs)
                            scale(0.5f + 0.5f * cs, 0.55f + 0.45f * cs, pt) {
                                drawModeGlyph(m, pt, glyphStyle(m, abs(deg) < TOP_STEP_DEG / 2f, 0.15f + 0.75f * cs), measurer, photoIcon)
                            }
                        }
                    }
                    val tri = Path().apply { moveTo(c.x - 6.dp.toPx(), 0f); lineTo(c.x + 6.dp.toPx(), 0f); lineTo(c.x, 7.dp.toPx()); close() }
                    drawPath(tri, accent)
                }
                DialShape.LINEAR -> {
                    // a scale: ticks and letters evenly across, the cursor box slides to the pointed mode
                    val y = 24.dp.toPx()
                    val x0 = size.width * 0.08f; val span = size.width * 0.84f
                    val n = (core.modes.size - 1).coerceAtLeast(1)
                    drawRoundRect(ink.copy(alpha = 0.10f), Offset(x0 - 14.dp.toPx(), y - 20.dp.toPx()), Size(span + 28.dp.toPx(), 40.dp.toPx()), CornerRadius(if (Themes.skin == Skin.GALAXY) 20.dp.toPx() else 3.dp.toPx()))
                    val cx = x0 + span * pos / n
                    val box = 30.dp.toPx()
                    drawRoundRect(accent.copy(alpha = if (Themes.skin == Skin.YELLOW) 1f else 0.9f), Offset(cx - box / 2, y - box / 2), Size(box, box),
                        CornerRadius(if (Themes.skin == Skin.GALAXY) box / 2 else 3.dp.toPx()), style = if (Themes.skin == Skin.YELLOW) Stroke(2.5.dp.toPx()) else androidx.compose.ui.graphics.drawscope.Fill)
                    core.modes.forEachIndexed { i, m ->
                        val x = x0 + span * i / n
                        val on = abs(i - pos) < 0.5f
                        val st = glyphStyle(m, false, 0.85f, 0.8f).let { if (on && Themes.skin != Skin.YELLOW) it.copy(color = p.onAccent) else if (on) it.copy(color = accent) else it }
                        drawModeGlyph(m, Offset(x, y), st, measurer, photoIcon)
                        drawLine(ink.copy(alpha = 0.3f), Offset(x, y + 15.dp.toPx()), Offset(x, y + 19.dp.toPx()), 1.5f)
                    }
                }
                DialShape.DRUM -> {
                    // a cylinder: letters on its face, squeezed and dimmed towards the edges, shading at both ends
                    val c = Offset(size.width / 2f, 24.dp.toPx())
                    val rx = size.width * 0.42f
                    drawRoundRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.55f), (if (dark) Color(0xFF2C2D31) else Color(0xFFE4E4E8)), Color.Black.copy(alpha = 0.55f))),
                        Offset(c.x - rx - 10.dp.toPx(), c.y - 20.dp.toPx()), Size(rx * 2 + 20.dp.toPx(), 40.dp.toPx()), CornerRadius(6.dp.toPx()))
                    core.modes.forEachIndexed { i, m ->
                        val deg = (i - pos) * DRUM_STEP_DEG
                        if (abs(deg) > 88f) return@forEachIndexed
                        val a = Math.toRadians(deg.toDouble())
                        val x = c.x + rx * sin(a).toFloat()
                        val sq = cos(a).toFloat()
                        scale(sq.coerceAtLeast(0.15f), 1f, Offset(x, c.y)) {
                            drawModeGlyph(m, Offset(x, c.y), glyphStyle(m, abs(deg) < DRUM_STEP_DEG / 2f, 0.3f + 0.6f * sq), measurer, photoIcon)
                        }
                    }
                    drawLine(accent, Offset(c.x - 18.dp.toPx(), c.y + 19.dp.toPx()), Offset(c.x + 18.dp.toPx(), c.y + 19.dp.toPx()), 3.dp.toPx())
                    drawLine(accent, Offset(c.x - 18.dp.toPx(), c.y - 19.dp.toPx()), Offset(c.x + 18.dp.toPx(), c.y - 19.dp.toPx()), 3.dp.toPx())
                }
                DialShape.LENS -> {
                    // a glass capsule; the letters slide underneath, the one under the lens is magnified
                    val c = Offset(size.width / 2f, 24.dp.toPx())
                    val gap = 52.dp.toPx()
                    val capH = 40.dp.toPx()
                    drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = if (dark) 0.16f else 0.75f), Color.White.copy(alpha = if (dark) 0.05f else 0.45f))),
                        Offset(16.dp.toPx(), c.y - capH / 2), Size(size.width - 32.dp.toPx(), capH), CornerRadius(capH / 2))
                    drawRoundRect(Color.White.copy(alpha = 0.6f), Offset(16.dp.toPx(), c.y - capH / 2), Size(size.width - 32.dp.toPx(), capH), CornerRadius(capH / 2), style = Stroke(1.dp.toPx()))
                    core.modes.forEachIndexed { i, m ->
                        val x = c.x + (i - pos) * gap
                        if (x < 20.dp.toPx() || x > size.width - 20.dp.toPx()) return@forEachIndexed
                        val d = abs(i - pos)
                        val mag = (1.2f - 0.3f * d.coerceAtMost(1f))
                        drawModeGlyph(m, Offset(x, c.y), glyphStyle(m, d < 0.5f, (0.85f - d * 0.12f).coerceAtLeast(0.25f), mag), measurer, photoIcon)
                    }
                    // the lens: a rounded glass pill wide enough for the longest glyph
                    val lw = 30.dp.toPx(); val lh = 17.dp.toPx()
                    val tl = c - Offset(lw, lh)
                    drawRoundRect(Color.White.copy(alpha = 0.10f), tl, Size(lw * 2, lh * 2), CornerRadius(lh))
                    drawRoundRect(Brush.sweepGradient(listOf(Color.White, accent.copy(alpha = 0.7f), Color.White.copy(alpha = 0.3f), Color.White), c), tl, Size(lw * 2, lh * 2),
                        CornerRadius(lh), style = Stroke(1.5.dp.toPx()))
                    drawArc(Color.White.copy(alpha = 0.85f), 200f, 50f, false, tl + Offset(4.dp.toPx(), 3.dp.toPx()), Size(lh * 1.6f, lh * 1.6f), style = Stroke(2.dp.toPx()))
                }
                DialShape.WHEEL -> Unit
            }
        }
        val shown = dial.pending ?: vm.mode
        Text(
            shown.title, color = Ink.copy(alpha = 0.9f), fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp).clip(RoundedCornerShape(50))
                .background(ScreenBg.copy(alpha = 0.7f)).padding(horizontal = 10.dp, vertical = 2.dp),
        )
    }
}

/** Every non-wheel dial is a strip this tall (the band, then the mode name under it). */
private val STRIP_H = 64.dp
private const val TOP_STEP_DEG = 36f
private const val DRUM_STEP_DEG = 26f

/** Swipe sideways: follows the thumb; [detent] = one notch per swipe, otherwise it coasts after a flick. */
private fun Modifier.swipeInput(core: DialCore, pxPerStep: Float, detent: Boolean): Modifier = this
    .pointerInput(core) {
        // sees the lift before the drag handler: a thumb that rested before lifting must not coast on
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                e.changes.firstOrNull { !it.pressed && it.previousPressed }?.let { core.upAt = it.uptimeMillis }
            }
        }
    }
    .pointerInput(core) {
        var start = 0
        var moved = 0L
        val vt = androidx.compose.ui.input.pointer.util.VelocityTracker()
        detectHorizontalDragGestures(
            onDragStart = { if (!core.recording) core.dial.dragging = true; start = core.current(); vt.resetTracking() },
            onDragEnd = {
                core.dial.dragging = false
                if (detent) {
                    val d = core.pos.value - start
                    core.settle(start + if (abs(d) > 0.25f) (if (d > 0) 1 else -1) else 0)
                } else {
                    val v = if (core.upAt - moved > 90L) 0f else vt.calculateVelocity().x
                    core.settle((core.pos.value - v / pxPerStep * 0.22f).roundToInt(), -v / pxPerStep)
                }
            },
            onDragCancel = { core.dial.dragging = false },
        ) { change, dx ->
            if (core.recording) return@detectHorizontalDragGestures
            change.consume()
            vt.addPosition(change.uptimeMillis, change.position)
            moved = change.uptimeMillis
            var v = core.pos.value - dx / pxPerStep
            if (detent) v = v.coerceIn(start - 1f, start + 1f)
            core.snap(v)
            core.point(v.roundToInt())
        }
    }
    .pointerInput(core) { detectTapGestures { o -> tapSides(core, o.x, size.width.toFloat()) } }

/** Turn round [centre]: the angle the finger sweeps turns the dial (clockwise = next mode). */
/** The big top dial: centre (above the strip), radius and flattening, in a strip of [w] px. */
internal class TopDialGeom(val c: Offset, val r: Float, val k: Float)
internal fun topDialGeom(w: Float, @Suppress("UNUSED_PARAMETER") h: Float, density: androidx.compose.ui.unit.Density): TopDialGeom {
    val r = w * 0.62f
    val ky = with(density) { 66.dp.toPx() }          // half height of the flattened face
    val front = with(density) { 36.dp.toPx() }      // where its near rim sits in the strip
    return TopDialGeom(Offset(w / 2f, front - ky), r, ky / r)
}

/** Angle of a touch round the tilted dial (the flattened y is stretched back to a circle). */
private fun Modifier.rotaryInput(core: DialCore, centre: Offset, tilt: Float, stepDeg: Float): Modifier = this
    .pointerInput(core) {
        var last = 0.0
        detectDragGestures(
            onDragStart = { o -> if (!core.recording) core.dial.dragging = true; last = Math.toDegrees(atan2(((o.y - centre.y) / tilt).toDouble(), (o.x - centre.x).toDouble())) },
            onDragEnd = { core.dial.dragging = false; core.settle(core.pos.value.roundToInt()) },
            onDragCancel = { core.dial.dragging = false },
        ) { change, _ ->
            if (core.recording) return@detectDragGestures
            change.consume()
            val now = Math.toDegrees(atan2(((change.position.y - centre.y) / tilt).toDouble(), (change.position.x - centre.x).toDouble()))
            var d = now - last
            if (d > 180) d -= 360.0
            if (d < -180) d += 360.0
            last = now
            // turning the dial clockwise brings the next letter (to its left) under the index
            val v = core.pos.value + (d / stepDeg).toFloat()
            core.snap(v)
            core.point(v.roundToInt())
        }
    }
    .pointerInput(core) { detectTapGestures { o -> tapSides(core, o.x, size.width.toFloat()) } }

/** Touch the scale where the mode is: the cursor jumps there and follows the finger. */
private fun Modifier.absoluteInput(core: DialCore, toIndex: (Float) -> Float): Modifier = this.pointerInput(core) {
    awaitEachGesture {
        val down = awaitFirstDown()
        if (core.recording) return@awaitEachGesture
        core.dial.dragging = true
        var v = toIndex(down.position.x)
        core.snap(v); core.point(v.roundToInt())
        while (true) {
            val e = awaitPointerEvent()
            val c = e.changes.firstOrNull { it.id == down.id } ?: break
            if (!c.pressed) break
            c.consume()
            v = toIndex(c.position.x)
            core.snap(v); core.point(v.roundToInt())
        }
        core.dial.dragging = false
        core.settle(v.roundToInt())
    }
}

private fun tapSides(core: DialCore, x: Float, w: Float) {
    if (core.recording) return
    val cur = core.current()
    val third = w / 3f
    when {
        x < third -> core.settle(cur - 1)
        x > 2 * third -> core.settle(cur + 1)
        else -> commitDial(core.vm, core.dial)
    }
}
