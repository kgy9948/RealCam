package dev.procam.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.procam.CameraViewModel
import dev.procam.camera.FlashMode
import dev.procam.camera.LensCaps
import dev.procam.tx
import dev.procam.txf
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.sin

/*
 * Two more skins:
 *  MIRAGE_CLASSIC — the early mirrorless screen of our own: black picture area, soft keys in a charcoal-to-silver
 *                   gradient, a strip of shooting-mode tiles, the rear control wheel drawn on the screen (turn it for the
 *                   mode, tap its sides), a W–T power-zoom bar, big icon tiles in the menu, orange selection.
 *  ATELIER        — "Claude Edition", designed whole by Claude: an artist's notebook. Ivory paper and warm ink, a
 *                   terracotta accent, serif type, the current mode circled by hand, scrapbook photo corners on the
 *                   picture, a notebook quick menu, a pencil-stroke shutter sound and an ink-circle start animation.
 */

// ================================================================== shared

private val SoftKeyShape = RoundedCornerShape(8.dp)
private fun softKeyBrush(on: Boolean) = if (on) Brush.verticalGradient(listOf(Color(0xFFFFB04D), Color(0xFFE07F12)))
    else Brush.verticalGradient(listOf(Color(0xFF55585E), Color(0xFF2A2C31), Color(0xFF1C1D21)))

/** A soft key of the early mirrorless screen. */
@Composable
private fun SoftKey(text: String, on: Boolean = false, tag: String? = null, desc: String? = null, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(
        text, color = if (on) Color.Black else Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        modifier = modifier.clip(SoftKeyShape).background(softKeyBrush(on)).border(1.dp, Color(0xFF7A7D84).copy(alpha = 0.7f), SoftKeyShape)
            .clickable(onClick = onClick).then(if (tag != null) Modifier.testTag(tag) else Modifier)
            .then(if (desc != null) Modifier.semantics { contentDescription = desc } else Modifier)
            .padding(horizontal = 11.dp, vertical = 6.dp),
    )
}

/** Atelier: a key drawn as an ink circle on the paper. */
@Composable
private fun InkKey(desc: String, on: Boolean = false, size: Dp = 38.dp, tag: String? = null, modifier: Modifier = Modifier, onClick: () -> Unit, content: @Composable () -> Unit) {
    val p = Themes.p
    Box(
        modifier.size(size).clip(CircleShape).background(if (on) p.accent else Color.Transparent)
            .border(1.3.dp, if (on) p.accent else p.ink.copy(alpha = 0.55f), CircleShape)
            .clickable(onClick = onClick).semantics { contentDescription = desc; role = Role.Button }
            .then(if (tag != null) Modifier.testTag(tag) else Modifier),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Hand-drawn line: a gentle wave with a slightly thicker middle (the terracotta rule under the Atelier bar). */
private fun DrawScope.inkStroke(from: Offset, to: Offset, color: Color, width: Float, wave: Float = 2.5f) {
    val path = Path()
    val n = 24
    for (i in 0..n) {
        val t = i / n.toFloat()
        val x = from.x + (to.x - from.x) * t
        val y = from.y + (to.y - from.y) * t + sin(t * 9.4f + 0.6f) * wave * (0.4f + 0.6f * sin(t * 3.14f))
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    drawPath(path, color, style = Stroke(width, cap = StrokeCap.Round))
}

/** A loose hand-drawn ellipse round [r] (two passes, a little off each other, the second not quite closed). */
private fun DrawScope.sketchOval(r: Rect, color: Color, width: Float) {
    fun pass(dx: Float, dy: Float, start: Float, sweep: Float, grow: Float) {
        val path = Path()
        val c = r.center
        val steps = 40
        for (i in 0..steps) {
            val a = Math.toRadians((start + sweep * i / steps).toDouble())
            val wob = 1f + 0.04f * sin(i * 0.7f)
            val x = c.x + dx + (r.width / 2f + grow) * cos(a).toFloat() * wob
            val y = c.y + dy + (r.height / 2f + grow * 0.6f) * sin(a).toFloat() * wob
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color, style = Stroke(width, cap = StrokeCap.Round))
    }
    rotate(-4f, r.center) {
        pass(0f, 0f, 200f, 350f, 3f)
        pass(1.5f, -1f, 160f, 300f, 6f)
    }
}

// ================================================================== top bars

@Composable
internal fun Skin6TopBar(skin: Skin, vm: CameraViewModel, rot: Float, quickOpen: Boolean, onSettings: () -> Unit, onQuick: () -> Unit, onFilter: () -> Unit) {
    when (skin) {
        Skin.MIRAGE_CLASSIC -> MirageClassicTop(vm, rot, quickOpen, onSettings, onQuick)
        else -> AtelierTop(vm, rot, quickOpen, onSettings, onQuick, onFilter)
    }
}

/** Mode badge, exposure line, battery and the soft keys (옵션 = quick menu, MENU = settings). */
@Composable
private fun MirageClassicTop(vm: CameraViewModel, rot: Float, quickOpen: Boolean, onSettings: () -> Unit, onQuick: () -> Unit) {
    val p = Themes.p
    val e = expRead(vm)
    Row(Modifier.fillMaxWidth().height(54.dp).background(Color.Black).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.clip(RoundedCornerShape(6.dp)).border(1.5.dp, p.accent, RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 2.dp).rotate(rot)) {
            ModeGlyph(vm.mode, Color.White, 13.sp, fontWeight = FontWeight.Black)
        }
        // one line that shrinks to fit (ISO 3200 / 1/4000 must not drop off the end)
        FitText(listOf(e.shutter, e.f, e.ev, e.iso).joinToString("  "), androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
            Modifier.weight(1f).padding(start = 10.dp, end = 4.dp).testTag("readout"), align = Alignment.CenterStart)
        if (vm.lens?.hasFlash == true || vm.screenFlashAvailable) {
            Text(flashShort(vm.manual.flash).let { "⚡$it" }, color = if (vm.manual.flash != FlashMode.OFF) p.accent else Color(0xFFB0B2B6), fontSize = 11.sp,
                fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(end = 8.dp).clip(RoundedCornerShape(4.dp)).clickable { vm.cycleFlash() }
                    .semantics { contentDescription = tx("플래시") }.padding(4.dp))
        }
        BatteryGlyph(rememberBattery(), Color.White)
        Spacer(Modifier.width(8.dp))
        SoftKey(tx("옵션"), on = quickOpen, tag = "skinQuick", desc = tx("빠른 설정"), onClick = onQuick)
        Spacer(Modifier.width(6.dp))
        UpdateDot(inset = 2.dp) { SoftKey("MENU", tag = "skinMenu", desc = tx("설정"), onClick = onSettings) }
    }
}

/** Notebook header: ink-circle keys, the mode as a serif italic title, a terracotta rule drawn by hand underneath. */
@Composable
private fun AtelierTop(vm: CameraViewModel, rot: Float, quickOpen: Boolean, onSettings: () -> Unit, onQuick: () -> Unit, onFilter: () -> Unit) {
    val p = Themes.p
    Column(Modifier.fillMaxWidth().background(p.screen)) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (vm.lens?.hasFlash == true || vm.screenFlashAvailable)
                InkKey(tx("플래시"), on = vm.manual.flash != FlashMode.OFF, onClick = { vm.cycleFlash() }) {
                    Icon(flashIcon(vm.manual.flash), null, tint = if (vm.manual.flash != FlashMode.OFF) p.onAccent else p.ink, modifier = Modifier.size(19.dp).rotate(rot))
                }
            if (!vm.mode.isVideo) {
                Spacer(Modifier.width(8.dp))
                val ph = vm.photo
                InkKey(tx("타이머"), on = ph.timerSec > 0, onClick = {
                    val n = listOf(0, 3, 5, 10); vm.updatePhoto(ph.copy(timerSec = n[(n.indexOf(ph.timerSec) + 1) % n.size]))
                }) {
                    if (ph.timerSec > 0) Text("${ph.timerSec}″", color = p.onAccent, fontSize = 13.sp, fontFamily = FontFamily.Serif, modifier = Modifier.rotate(rot))
                    else Icon(Icons.Outlined.Timer, null, tint = p.ink, modifier = Modifier.size(19.dp).rotate(rot))
                }
            }
            Column(Modifier.weight(1f).padding(horizontal = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(vm.mode.label, color = p.ink, fontSize = 17.sp, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic, maxLines = 1)
                Text("${vm.mmOf(vm.currentRelativeZoom)}mm · ${photoSummary(vm)}", color = p.dim, fontSize = 10.sp, fontFamily = FontFamily.Serif, maxLines = 1)
            }
            InkKey(tx("필터"), onClick = onFilter) { Icon(Icons.Filled.AutoAwesome, null, tint = p.ink, modifier = Modifier.size(18.dp).rotate(rot)) }
            Spacer(Modifier.width(8.dp))
            InkKey(tx("빠른 설정"), on = quickOpen, tag = "skinQuick", onClick = onQuick) {
                Text("≡", color = if (quickOpen) p.onAccent else p.ink, fontSize = 20.sp, fontFamily = FontFamily.Serif)
            }
            Spacer(Modifier.width(8.dp))
            InkKey(tx("설정"), modifier = Modifier.updateDot(), onClick = onSettings) {
                Icon(Icons.Outlined.Settings, null, tint = p.ink, modifier = Modifier.size(19.dp).rotate(rot))
            }
        }
        Canvas(Modifier.fillMaxWidth().height(6.dp)) {
            inkStroke(Offset(size.width * 0.06f, size.height / 2), Offset(size.width * 0.94f, size.height / 2), p.accent.copy(alpha = 0.75f), 1.6.dp.toPx(), wave = 1.6f)
        }
    }
}

// ================================================================== zoom

@Composable
internal fun Skin6Zoom(skin: Skin, vm: CameraViewModel, onLensPicker: () -> Unit) {
    val stops = vm.zoomStops()
    if (stops.isEmpty()) return
    when (skin) {
        Skin.MIRAGE_CLASSIC -> PowerZoomBar(vm, stops, onLensPicker)
        else -> AtelierZoom(vm, stops, onLensPicker)
    }
}

/** W ▭▭▭▭ T power-zoom bar: drag along it, or tap near a lens mark; the mm box opens the lens list. */
@Composable
private fun PowerZoomBar(vm: CameraViewModel, stops: List<dev.procam.ZoomStop>, onLensPicker: () -> Unit) {
    val p = Themes.p
    val lo = stops.first().relative
    val hi = maxOf(stops.last().relative, lo * 1.01f)
    fun pos(z: Float) = (ln(z / lo) / ln(hi / lo)).coerceIn(0f, 1f)
    fun zoomAt(t: Float) = lo * exp(ln(hi / lo) * t.coerceIn(0f, 1f))
    val cur = vm.currentRelativeZoom
    val vmNow by rememberUpdatedState(vm)
    Row(Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 14.dp).testTag("zoomBar"), verticalAlignment = Alignment.CenterVertically) {
        Text("W", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Canvas(
            Modifier.weight(1f).height(34.dp).padding(horizontal = 8.dp)
                .pointerInput(stops) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        var moved = false
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) break
                            if (abs(ch.position.x - down.position.x) > 6.dp.toPx()) moved = true
                            if (moved) { ch.consume(); vmNow.zoomTo(zoomAt(ch.position.x / size.width), settle = false) }
                        }
                        if (moved) vmNow.zoomTo(vmNow.currentRelativeZoom, settle = true)
                        else {
                            val t = down.position.x / size.width
                            val s = stops.minByOrNull { abs(pos(it.relative) - t) } ?: return@awaitEachGesture
                            vmNow.zoomTo(s.relative, settle = true)
                        }
                    }
                },
        ) {
            val y = size.height / 2
            drawRoundRect(Color(0xFF2B2D32), Offset(0f, y - 5.dp.toPx()), Size(size.width, 10.dp.toPx()), CornerRadius(5.dp.toPx()))
            drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFB0B3B9), p.accent)), Offset(0f, y - 5.dp.toPx()), Size(size.width * pos(cur), 10.dp.toPx()), CornerRadius(5.dp.toPx()))
            stops.forEach { s ->
                val x = size.width * pos(s.relative)
                drawLine(Color.White.copy(alpha = 0.85f), Offset(x, y - 10.dp.toPx()), Offset(x, y - 6.dp.toPx()), 1.5.dp.toPx())
            }
            drawCircle(Color.White, 7.dp.toPx(), Offset(size.width * pos(cur), y))
            drawCircle(Color.Black.copy(alpha = 0.4f), 7.dp.toPx(), Offset(size.width * pos(cur), y), style = Stroke(1.dp.toPx()))
        }
        Text("T", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(10.dp))
        Text("${vm.mmOf(cur)}mm", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            modifier = Modifier.clip(SoftKeyShape).background(softKeyBrush(false)).border(1.dp, Color(0xFF7A7D84).copy(alpha = 0.7f), SoftKeyShape)
                .clickable(onClick = onLensPicker).semantics { role = Role.Button; contentDescription = tx("렌즈 선택") }.testTag("lensButton")
                .padding(horizontal = 9.dp, vertical = 6.dp))
    }
}

/** Serif numbers on a pencil line; the chosen one in terracotta, underlined by hand. */
@Composable
private fun AtelierZoom(vm: CameraViewModel, stops: List<dev.procam.ZoomStop>, onLensPicker: () -> Unit) {
    val p = Themes.p
    val cur = vm.currentRelativeZoom
    val active = stops.lastOrNull { cur >= it.relative - 0.01f } ?: stops.first()
    Box(Modifier.fillMaxWidth().height(56.dp).testTag("zoomBar"), contentAlignment = Alignment.Center) {
        Row(
            Modifier.clip(RoundedCornerShape(28.dp)).background(p.panel).border(1.dp, p.ink.copy(alpha = 0.18f), RoundedCornerShape(28.dp))
                .padding(horizontal = 10.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            stops.forEach { s ->
                val sel = s == active
                Box(
                    Modifier.clip(RoundedCornerShape(10.dp)).clickable { vm.zoomTo(s.relative, settle = true) }
                        .drawBehind {
                            if (sel) inkStroke(Offset(size.width * 0.18f, size.height - 7.dp.toPx()), Offset(size.width * 0.82f, size.height - 6.dp.toPx()),
                                p.accent, 2.dp.toPx(), wave = 1.2f)
                        }
                        .padding(horizontal = 9.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (sel) LensCaps.fmtZoom(cur) + "×" else s.label, color = if (sel) p.accent else p.ink, fontSize = if (sel) 16.sp else 14.sp,
                        fontFamily = FontFamily.Serif, fontStyle = if (sel) FontStyle.Italic else FontStyle.Normal, maxLines = 1)
                }
            }
            Text("${vm.mmOf(cur)}", color = p.dim, fontSize = 12.sp, fontFamily = FontFamily.Serif, maxLines = 1,
                modifier = Modifier.clip(CircleShape).clickable(onClick = onLensPicker).semantics { role = Role.Button; contentDescription = tx("렌즈 선택") }
                    .testTag("lensButton").padding(horizontal = 8.dp, vertical = 8.dp))
        }
    }
}

// ================================================================== modes + bottom

/** A strip of shooting-mode tiles; the current tile is orange and a little taller. */
/** A horizontal mode strip that keeps the current mode in view (centred) as it changes, also when the dial / wheel turns. */
private class ModeStripScroll(val scroll: androidx.compose.foundation.ScrollState) {
    val spans = HashMap<dev.procam.camera.CaptureMode, IntRange>()
    var width = 0
    fun item(m: dev.procam.camera.CaptureMode) = Modifier.onPlaced { c ->
        val x = c.positionInParent().x.toInt(); spans[m] = x..(x + c.size.width)
    }
}

@Composable
private fun rememberModeStrip(vm: CameraViewModel): ModeStripScroll {
    val s = remember { ModeStripScroll(androidx.compose.foundation.ScrollState(0)) }
    LaunchedEffect(vm.mode, vm.modes.size) {
        kotlinx.coroutines.delay(16)
        s.spans[vm.mode]?.let { r -> s.scroll.animateScrollTo(((r.first + r.last) / 2 - s.width / 2).coerceIn(0, s.scroll.maxValue)) }
    }
    return s
}

@Composable
private fun MirageClassicModes(vm: CameraViewModel) {
    val p = Themes.p
    val strip = rememberModeStrip(vm)
    Row(
        Modifier.fillMaxWidth().onSizeChanged { strip.width = it.width }.horizontalScroll(strip.scroll).padding(horizontal = 12.dp, vertical = 5.dp).testTag("modeBar"),
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.Bottom,
    ) {
        vm.modes.forEach { m ->
            val sel = vm.mode == m
            val ok = vm.modeAvailable(m) && !vm.recording
            Column(
                strip.item(m).clip(RoundedCornerShape(6.dp)).background(if (sel) Brush.verticalGradient(listOf(Color(0xFFFFB04D), Color(0xFFE07F12))) else softKeyBrush(false))
                    .border(1.dp, if (sel) p.accent else Color(0xFF55585E), RoundedCornerShape(6.dp))
                    .clickable(enabled = ok) { vm.changeMode(m) }.semantics { contentDescription = m.title }
                    .padding(horizontal = 9.dp, vertical = if (sel) 7.dp else 5.dp).widthIn(min = 34.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ModeGlyph(m, if (sel) Color.Black else Color.White.copy(alpha = if (ok) 0.95f else 0.3f), 13.sp, fontWeight = FontWeight.Black)
                if (sel) Text(m.label, color = Color.Black, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

/**
 * The rear control wheel drawn on the screen: turn it round for the mode (a click every 40°), tap ◀ ▶ to step,
 * DISP (top) for the grid, ⏱ (bottom) for the self-timer, the centre button for the quick menu.
 */
@Composable
private fun ControlWheel(vm: CameraViewModel, onQuick: () -> Unit, size: Dp = 96.dp) {
    val p = Themes.p
    val haptic = LocalHapticFeedback.current
    var spin by remember { mutableStateOf(0f) }
    val measurer = rememberTextMeasurer()
    val vmNow by rememberUpdatedState(vm)
    val quickNow by rememberUpdatedState(onQuick)
    Canvas(
        Modifier.size(size).testTag("controlWheel")
            .semantics { contentDescription = txf("컨트롤 휠 · {0}", vm.mode.title) }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val c = Offset(this.size.width / 2f, this.size.height / 2f)
                    fun ang(q: Offset) = Math.toDegrees(atan2((q.x - c.x).toDouble(), -(q.y - c.y).toDouble())).toFloat()
                    var last = ang(down.position)
                    var acc = 0f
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
                        acc += d; spin += d
                        while (acc >= 40f) { acc -= 40f; stepMode(vmNow, 1); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                        while (acc <= -40f) { acc += 40f; stepMode(vmNow, -1); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                    }
                    if (!moved) {
                        val v = down.position - c
                        val r = this.size.width / 2f
                        when {
                            v.getDistance() < r * 0.38f -> quickNow()
                            abs(v.x) > abs(v.y) -> stepMode(vmNow, if (v.x > 0) 1 else -1)
                            v.y < 0 -> vmNow.updateAssist(vmNow.assist.copy(grid = !vmNow.assist.grid))
                            else -> { val ph = vmNow.photo; val n = listOf(0, 3, 5, 10); vmNow.updatePhoto(ph.copy(timerSec = n[(n.indexOf(ph.timerSec) + 1) % n.size])) }
                        }
                    }
                }
            },
    ) {
        val c = center
        val r = this.size.minDimension / 2f
        drawCircle(Color.Black.copy(alpha = 0.35f), r, c + Offset(0f, 2f))
        drawCircle(Brush.radialGradient(listOf(Color(0xFF3A3C42), Color(0xFF15161A)), c, r), r, c)
        drawCircle(Color(0xFF6A6D74), r - 1.5f, c, style = Stroke(1.5f))
        // ridges on the rim turn with the finger
        for (k in 0 until 48) {
            val a = Math.toRadians((k * 7.5f + spin).toDouble())
            drawLine(Color.White.copy(alpha = 0.18f), c + Offset(((r - 3f) * sin(a)).toFloat(), (-(r - 3f) * cos(a)).toFloat()),
                c + Offset(((r - 8f) * sin(a)).toFloat(), (-(r - 8f) * cos(a)).toFloat()), 1.2f)
        }
        fun label(t: String, at: Offset, color: Color = Color.White) {
            val m = measurer.measure(t, TextStyle(color = color, fontSize = 9.sp, fontWeight = FontWeight.Bold))
            drawText(m, topLeft = at - Offset(m.size.width / 2f, m.size.height / 2f))
        }
        label("DISP", c + Offset(0f, -r * 0.64f), if (vm.assist.grid) p.accent else Color.White)
        label("⏱" + if (vm.photo.timerSec > 0) "${vm.photo.timerSec}" else "", c + Offset(0f, r * 0.64f), if (vm.photo.timerSec > 0) p.accent else Color.White)
        label("◀", c + Offset(-r * 0.64f, 0f)); label("▶", c + Offset(r * 0.64f, 0f))
        drawCircle(Brush.radialGradient(listOf(Color(0xFFF2F3F5), Color(0xFFA9ACB2)), c - Offset(r * 0.08f, r * 0.1f), r * 0.4f), r * 0.32f, c)
        drawCircle(Color.Black.copy(alpha = 0.3f), r * 0.32f, c, style = Stroke(1f))
        val t = measurer.measure(vm.mode.glyph.take(4), TextStyle(color = Color(0xFF1A1A1A), fontSize = 9.sp, fontWeight = FontWeight.Black))
        drawText(t, topLeft = c - Offset(t.size.width / 2f, t.size.height / 2f))
    }
}

/** The modes as serif words; the current one circled in terracotta by hand. */
@Composable
private fun AtelierModes(vm: CameraViewModel) {
    val p = Themes.p
    val strip = rememberModeStrip(vm)
    Row(
        Modifier.fillMaxWidth().onSizeChanged { strip.width = it.width }.horizontalScroll(strip.scroll).padding(horizontal = 16.dp, vertical = 6.dp).testTag("modeBar"),
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        vm.modes.forEach { m ->
            val sel = vm.mode == m
            val ok = vm.modeAvailable(m) && !vm.recording
            Text(
                m.label, color = if (sel) p.accent else p.ink.copy(alpha = if (ok) 0.8f else 0.3f), fontSize = if (sel) 15.sp else 14.sp,
                fontFamily = FontFamily.Serif, fontStyle = if (sel) FontStyle.Italic else FontStyle.Normal, maxLines = 1,
                modifier = strip.item(m).clip(RoundedCornerShape(12.dp)).clickable(enabled = ok) { vm.changeMode(m) }
                    .drawBehind { if (sel) sketchOval(Rect(Offset.Zero, size).deflate(3.dp.toPx()), p.accent, 1.5.dp.toPx()) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
internal fun Skin6Bottom(skin: Skin, vm: CameraViewModel, rot: Float, onQuick: () -> Unit) {
    when (skin) {
        Skin.MIRAGE_CLASSIC -> {
            MirageClassicModes(vm)
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    GalleryButton(vm, rot, GalleryLook.PLAY, 46.dp); FlipButton(vm, rot, FlipLook.SQUARE, 38.dp)
                }
                ShutterButton(vm, rot, ShutterFace.NEX)
                ControlWheel(vm, onQuick)
            }
        }
        else -> {
            AtelierModes(vm)
            Row(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                GalleryButton(vm, rot, GalleryLook.PRINT, 52.dp)
                ShutterButton(vm, rot, ShutterFace.ATELIER)
                FlipButton(vm, rot, FlipLook.CIRCLE, 48.dp)
            }
        }
    }
}

// ================================================================== shutter faces

/** Early mirrorless: flat silver button in a dark collar with a thin bright edge. */
internal fun DrawScope.nexFace(red: Boolean) {
    val c = center; val r = size.minDimension / 2f
    drawCircle(Brush.verticalGradient(listOf(Color(0xFF4A4C52), Color(0xFF18191C)), c.y - r, c.y + r), r, c)
    drawCircle(Color(0xFF8A8D94), r - 1f, c, style = Stroke(1.5f))
    if (!red) {
        drawCircle(Brush.verticalGradient(listOf(Color(0xFFFAFAFB), Color(0xFFC9CBCF), Color(0xFF9EA1A7)), c.y - r * 0.7f, c.y + r * 0.7f), r * 0.7f, c)
        drawCircle(Color.Black.copy(alpha = 0.25f), r * 0.7f, c, style = Stroke(1f))
        drawArc(Color.White.copy(alpha = 0.8f), 200f, 80f, false, c - Offset(r * 0.6f, r * 0.6f), Size(r * 1.2f, r * 1.2f), style = Stroke(1.5f))
    }
}

/** Atelier: a terracotta disc in a double ink ring drawn by hand, a dab of light on the paint. */
internal fun DrawScope.atelierFace(red: Boolean) {
    val p = Themes.p
    val c = center; val r = size.minDimension / 2f
    sketchOval(Rect(c - Offset(r - 5f, r - 5f), Size((r - 5f) * 2, (r - 5f) * 2)), p.shutterRing.copy(alpha = 0.85f), 2.dp.toPx())
    if (!red) {
        drawCircle(p.shutterFill, r * 0.68f, c)
        drawCircle(Color.White.copy(alpha = 0.35f), r * 0.12f, c - Offset(r * 0.3f, r * 0.3f))
    }
}

// ================================================================== quick panel (Atelier notebook)

/** ATELIER: a page of the notebook — ruled rows, a terracotta margin, the open row's choices written under it. */
@Composable
internal fun QuickNotebookLayout(spec: QuickSpec) {
    var sel by remember { mutableStateOf<String?>(null) }
    val p = Themes.p
    Column(
        Modifier.padding(horizontal = 12.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.card)
            .border(1.dp, p.ink.copy(alpha = 0.15f), RoundedCornerShape(14.dp)).heightIn(max = 460.dp)
            .drawBehind { drawLine(p.accent.copy(alpha = 0.6f), Offset(34.dp.toPx(), 0f), Offset(34.dp.toPx(), size.height), 1.dp.toPx()) }
            .frameSafeVerticalScroll(rememberScrollState()).padding(vertical = 6.dp).testTag("quickPanel"),
    ) {
        spec.items.forEachIndexed { i, it ->
            val on = sel == it.key
            Row(
                Modifier.fillMaxWidth().clickable { it.action?.invoke() ?: run { sel = if (on) null else it.key } }
                    .drawBehind { drawLine(p.ink.copy(alpha = 0.1f), Offset(0f, size.height), Offset(size.width, size.height), 1f) }
                    .padding(start = 8.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${i + 1}", color = p.accent, fontSize = 11.sp, fontFamily = FontFamily.Serif, modifier = Modifier.width(26.dp))
                Text(it.label, color = p.dim, fontSize = 14.sp, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic, maxLines = 1,
                    modifier = Modifier.padding(start = 8.dp).weight(1f))
                Text(it.value, color = if (on) p.accent else p.ink, fontSize = 15.sp, fontFamily = FontFamily.Serif, maxLines = 1)
            }
            if (on && it.action == null) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 42.dp, end = 10.dp, top = 4.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { it.content() }
            }
        }
        spec.notes.forEach { SmallNote(it, Modifier.padding(start = 40.dp, end = 10.dp)) }
    }
}

// ================================================================== viewfinder decor

/** MIRAGE_CLASSIC: the centre focus-area brackets; ATELIER: scrapbook photo corners holding the picture. */
@Composable
internal fun Skin6Decor(skin: Skin) {
    val p = Themes.p
    when (skin) {
        Skin.MIRAGE_CLASSIC -> Canvas(Modifier.fillMaxSize()) {
            val w = size.width * 0.34f; val h = size.height * 0.3f
            val l = center.x - w / 2; val t = center.y - h / 2
            val k = 14.dp.toPx(); val s = 1.5.dp.toPx()
            val col = Color.White.copy(alpha = 0.75f)
            for ((x, y, dx, dy) in listOf(listOf(l, t, 1f, 1f), listOf(l + w, t, -1f, 1f), listOf(l, t + h, 1f, -1f), listOf(l + w, t + h, -1f, -1f))) {
                drawLine(col, Offset(x, y), Offset(x + k * dx, y), s); drawLine(col, Offset(x, y), Offset(x, y + k * dy), s)
            }
        }
        else -> Canvas(Modifier.fillMaxSize()) {
            val k = 26.dp.toPx()
            val paper = p.plate
            val edge = p.ink.copy(alpha = 0.25f)
            fun corner(o: Offset, dx: Float, dy: Float) {
                val path = Path().apply { moveTo(o.x, o.y); lineTo(o.x + k * dx, o.y); lineTo(o.x, o.y + k * dy); close() }
                drawPath(path, paper)
                drawPath(path, edge, style = Stroke(1f))
                drawLine(p.accent.copy(alpha = 0.5f), Offset(o.x + k * 0.55f * dx, o.y + 3f * dy), Offset(o.x + 3f * dx, o.y + k * 0.55f * dy), 1f)
            }
            corner(Offset(0f, 0f), 1f, 1f); corner(Offset(size.width, 0f), -1f, 1f)
            corner(Offset(0f, size.height), 1f, -1f); corner(Offset(size.width, size.height), -1f, -1f)
        }
    }
}

// ================================================================== launch animations

internal fun skin6SplashMs(s: Skin): Int = if (s == Skin.MIRAGE_CLASSIC) 1100 else 1250

/** MIRAGE_CLASSIC: a lens mount with three bayonet tabs turns and locks, then its throat opens to the picture. */
internal fun DrawScope.mirageClassicSplash(ms: Float, accent: Color, tm: TextMeasurer) {
    fun seg(a: Float, b: Float) = ((ms - a) / (b - a)).coerceIn(0f, 1f)
    fun eo(t: Float) = 1f - (1f - t) * (1f - t) * (1f - t)
    val c = center
    val appear = eo(seg(0f, 380f))
    val lock = eo(seg(380f, 620f))
    val open = eo(seg(650f, 1100f))
    val diag = hypot(size.width, size.height)
    val r0 = size.minDimension * 0.28f
    val hole = r0 * 0.72f + diag * open
    val veil = Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(Offset.Zero, size)); addOval(Rect(c - Offset(hole, hole), Size(hole * 2, hole * 2))) }
    drawPath(veil, Color.Black)
    val a = 1f - open
    if (a <= 0f) return
    val r = r0 * (0.6f + 0.4f * appear)
    drawCircle(Brush.sweepGradient(listOf(Color(0xFF8E9197), Color(0xFFE8E9EB), Color(0xFF8E9197), Color(0xFFCFD1D4), Color(0xFF8E9197)), c), r, c, alpha = a * appear,
        style = Stroke(r * 0.16f))
    rotate(-30f + 30f * lock, c) {
        for (k in 0 until 3) {
            rotate(k * 120f, c) {
                drawArc(Color(0xFFBFC1C5).copy(alpha = a * appear), -110f, 40f, false, c - Offset(r * 0.82f, r * 0.82f), Size(r * 1.64f, r * 1.64f), style = Stroke(r * 0.12f))
            }
        }
    }
    drawCircle(accent.copy(alpha = a * lock), 4.dp.toPx(), c + Offset(0f, -r * 1.18f))
}

/** ATELIER: an ink circle draws itself on the paper, fills with terracotta, then opens to the picture. */
internal fun DrawScope.atelierSplash(ms: Float, pal: Palette) {
    fun seg(a: Float, b: Float) = ((ms - a) / (b - a)).coerceIn(0f, 1f)
    fun eio(t: Float) = if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f).let { it * it * it } / 2f
    val c = center
    val draw = eio(seg(0f, 520f))
    val fill = eio(seg(480f, 760f))
    val open = eio(seg(760f, 1250f))
    val diag = hypot(size.width, size.height)
    val r0 = size.minDimension * 0.16f
    val hole = r0 * fill * open + diag * 0.6f * open
    val veil = Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(Offset.Zero, size)); if (open > 0f) addOval(Rect(c - Offset(hole, hole), Size(hole * 2, hole * 2))) }
    drawPath(veil, pal.screen)
    val a = 1f - open
    if (a <= 0f) return
    if (fill > 0f) drawCircle(pal.accent.copy(alpha = a), r0 * (0.4f + 0.6f * fill), c)
    // the stroke: a little past a full turn, starting at the upper left like a hand would
    drawArc(pal.ink.copy(alpha = a), 215f, 380f * draw, false, c - Offset(r0, r0), Size(r0 * 2, r0 * 2), style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round))
    inkStroke(Offset(c.x - r0 * 1.4f, c.y + r0 * 1.5f), Offset(c.x - r0 * 1.4f + r0 * 2.8f * draw, c.y + r0 * 1.5f), pal.accent.copy(alpha = a * 0.8f), 1.6.dp.toPx(), wave = 2f)
}

// ================================================================== theme-list miniature

internal fun DrawScope.thumb6(s: Skin, pal: Palette, top: Float) {
    val w = size.width
    when (s) {
        Skin.MIRAGE_CLASSIC -> {
            drawRoundRect(pal.accent, Offset(w * 0.06f, top * 0.25f), Size(w * 0.12f, top * 0.5f), CornerRadius(2f), style = Stroke(1.2f))
            drawLine(Color.White.copy(alpha = 0.8f), Offset(w * 0.24f, top * 0.5f), Offset(w * 0.55f, top * 0.5f), 1.5f)
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF55585E), Color(0xFF1C1D21))), Offset(w * 0.66f, top * 0.18f), Size(w * 0.28f, top * 0.64f), CornerRadius(3f))
        }
        else -> {
            drawLine(pal.ink.copy(alpha = 0.6f), Offset(w * 0.3f, top * 0.5f), Offset(w * 0.7f, top * 0.5f), 1.5f)
            drawCircle(pal.ink.copy(alpha = 0.6f), top * 0.22f, Offset(w * 0.1f, top * 0.5f), style = Stroke(1f))
            drawLine(pal.accent, Offset(w * 0.08f, top * 0.95f), Offset(w * 0.92f, top * 0.95f), 1.2f)
        }
    }
}
