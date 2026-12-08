package dev.procam.ui


import dev.procam.tx
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.procam.CameraViewModel
import dev.procam.camera.FlashMode
import dev.procam.camera.LensCaps
import kotlin.math.cos
import kotlin.math.sin

/*
 * Two more skins:
 *  INSTANT — inspired by today's instant cameras: a rounded two-tone body, a three-colour stripe of our own, a big
 *            orange-red shutter, a film-pack counter and prints that slide out.
 *  GLASS   — inspired by the newest desktop "liquid glass" look: floating translucent capsules with a bright rim, a
 *            window's three lights, a glass dock for the shutter.
 */

// ------------------------------------------------------------------ shared bits

/** The three stripe colours of the INSTANT skin (our own, not any maker's). */
internal val INSTANT_STRIPE = listOf(Color(0xFFE8452C), Color(0xFFF2A516), Color(0xFF2BA39A))

/** A piece of glass: light fill fading down, bright rim. */
internal fun Modifier.glass(shape: Shape, dark: Boolean = Themes.dark): Modifier = this
    .clip(shape)
    .background(Brush.verticalGradient(if (dark) listOf(Color.White.copy(alpha = 0.17f), Color.White.copy(alpha = 0.06f))
        else listOf(Color.White.copy(alpha = 0.82f), Color.White.copy(alpha = 0.52f))))
    .border(1.dp, Brush.verticalGradient(if (dark) listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.08f))
        else listOf(Color.White, Color.Black.copy(alpha = 0.08f))), shape)

/** The window's three lights (decoration). */
@Composable
private fun TrafficLights(modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        listOf(Color(0xFFFF5F57), Color(0xFFFEBC2E), Color(0xFF28C840)).forEach { c ->
            Box(Modifier.size(12.dp).clip(CircleShape).background(c).border(0.5.dp, Color.Black.copy(alpha = 0.15f), CircleShape))
        }
    }
}

@Composable
private fun InstantStripe(modifier: Modifier = Modifier, vertical: Boolean = false) {
    if (vertical) Column(modifier) { INSTANT_STRIPE.forEach { Box(Modifier.weight(1f).fillMaxWidth().background(it)) } }
    else Row(modifier) { INSTANT_STRIPE.forEach { Box(Modifier.weight(1f).height(4.dp).background(it)) } }
}

// ------------------------------------------------------------------ top bars

@Composable
internal fun Skin5TopBar(skin: Skin, vm: CameraViewModel, rot: Float, quickOpen: Boolean, onSettings: () -> Unit, onQuick: () -> Unit, onFilter: () -> Unit) {
    when (skin) {
        Skin.GLASS -> GlassTop(vm, rot, quickOpen, onSettings, onQuick, onFilter)
        Skin.INSTANT -> InstantTop(vm, rot, quickOpen, onSettings, onQuick)
        else -> Unit
    }
}

/** Glass: window lights at the left, a floating capsule of tools in the middle, round glass keys at the right. */
@Composable
private fun GlassTop(vm: CameraViewModel, rot: Float, quickOpen: Boolean, onSettings: () -> Unit, onQuick: () -> Unit, onFilter: () -> Unit) {
    val p = Themes.p
    Row(Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        TrafficLights(Modifier.glass(RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 9.dp))
        Spacer(Modifier.weight(1f))
        Row(Modifier.glass(RoundedCornerShape(50)).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (vm.lens?.hasFlash == true || vm.screenFlashAvailable)
                SkinIcon(flashIcon(vm.manual.flash), rot, tx("플래시"), tint = if (vm.manual.flash != FlashMode.OFF) p.accent else Ink, size = 38.dp) { vm.cycleFlash() }
            if (!vm.mode.isVideo) {
                val ph = vm.photo
                SkinIcon(Icons.Outlined.Timer, rot, tx("타이머"), tint = if (ph.timerSec > 0) p.accent else Ink, size = 38.dp) {
                    val n = listOf(0, 3, 5, 10); vm.updatePhoto(ph.copy(timerSec = n[(n.indexOf(ph.timerSec) + 1) % n.size]))
                }
            }
            SkinIcon(Icons.Filled.AutoAwesome, rot, tx("필터"), size = 38.dp, onClick = onFilter)
        }
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(40.dp).glass(CircleShape).background(if (quickOpen) p.accent.copy(alpha = 0.85f) else Color.Transparent)
            .clickable(onClick = onQuick).testTag("skinQuick").semantics { contentDescription = tx("빠른 설정") }, contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.GridView, null, tint = if (quickOpen) p.onAccent else Ink, modifier = Modifier.size(19.dp).rotate(rot))
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.updateDot().size(40.dp).glass(CircleShape).clickable(onClick = onSettings).semantics { contentDescription = tx("설정") }, contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Settings, null, tint = Ink, modifier = Modifier.size(20.dp).rotate(rot))
        }
    }
}

/** Instant: two-tone body, flash and self-timer as round body keys, the film-pack counter window, the stripe. */
@Composable
private fun InstantTop(vm: CameraViewModel, rot: Float, quickOpen: Boolean, onSettings: () -> Unit, onQuick: () -> Unit) {
    val p = Themes.p
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            @Composable
            fun bodyKey(label: String, on: Boolean, desc: String, tag: String? = null, onClick: () -> Unit) {
                Box(
                    Modifier.size(42.dp).clip(CircleShape).background(if (on) p.accent else p.plate).border(2.dp, p.hairline, CircleShape)
                        .clickable(onClick = onClick).semantics { contentDescription = desc; role = Role.Button }
                        .then(if (tag != null) Modifier.testTag(tag) else Modifier),
                    contentAlignment = Alignment.Center,
                ) { Text(label, color = if (on) p.onAccent else p.ink, fontSize = 11.sp, fontWeight = FontWeight.Black, modifier = Modifier.rotate(rot)) }
            }
            if (vm.lens?.hasFlash == true || vm.screenFlashAvailable) {
                val f = vm.manual.flash
                bodyKey(when (f) { FlashMode.OFF -> "⚡︎×"; FlashMode.AUTO -> "⚡︎A"; FlashMode.ON -> "⚡︎"; FlashMode.TORCH -> "◉" }, f != FlashMode.OFF, tx("플래시")) { vm.cycleFlash() }
                Spacer(Modifier.width(8.dp))
            }
            if (!vm.mode.isVideo) {
                val ph = vm.photo
                bodyKey(if (ph.timerSec > 0) "${ph.timerSec}s" else "⏱", ph.timerSec > 0, tx("타이머")) {
                    val n = listOf(0, 3, 5, 10); vm.updatePhoto(ph.copy(timerSec = n[(n.indexOf(ph.timerSec) + 1) % n.size]))
                }
            }
            Spacer(Modifier.weight(1f))
            // film-pack counter: shots left in an 8-shot pack, counting down with every picture of this session
            val left = if (vm.filmOn) (vm.rollSize - vm.filmCounter).coerceAtLeast(0) else 8 - (vm.shutterTick % 8)
            Row(Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xFF141414)).padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("$left", color = Color(0xFFFF8A3D), fontSize = 17.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, modifier = Modifier.rotate(rot))
                Column(Modifier.padding(start = 5.dp)) { repeat(3) { i -> Box(Modifier.padding(vertical = 1.dp).size(width = 12.dp, height = 2.dp).background(INSTANT_STRIPE[i])) } }
            }
            Spacer(Modifier.weight(1f))
            bodyKey("•••", quickOpen, tx("빠른 설정"), tag = "skinQuick", onClick = onQuick)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.updateDot().size(42.dp).clip(CircleShape).background(p.plate).border(2.dp, p.hairline, CircleShape).clickable(onClick = onSettings)
                .semantics { contentDescription = tx("설정") }, contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Settings, null, tint = p.ink, modifier = Modifier.size(21.dp).rotate(rot))
            }
        }
        InstantStripe(Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(2.dp)))
    }
}

// ------------------------------------------------------------------ zoom

@Composable
internal fun Skin5Zoom(skin: Skin, vm: CameraViewModel, onLensPicker: () -> Unit) {
    val stops = vm.zoomStops()
    if (stops.isEmpty()) return
    val cur = vm.currentRelativeZoom
    val active = stops.lastOrNull { cur >= it.relative - 0.01f } ?: stops.first()
    val p = Themes.p
    Box(Modifier.fillMaxWidth().height(56.dp).testTag("zoomBar"), contentAlignment = Alignment.Center) {
        when (skin) {
            Skin.GLASS -> Row(Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.38f)).glass(RoundedCornerShape(50), dark = true).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                stops.forEach { s ->
                    val sel = s == active
                    Text(if (sel) LensCaps.fmtZoom(cur) + "×" else s.label, color = if (sel) Color.Black else Color.White, fontSize = 13.sp,
                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (sel) Color.White.copy(alpha = 0.92f) else Color.Transparent)
                            .clickable { vm.zoomTo(s.relative, settle = true) }.padding(horizontal = 12.dp, vertical = 7.dp))
                }
                Text("◎", color = Color.White, fontSize = 15.sp, modifier = Modifier.clip(CircleShape).clickable(onClick = onLensPicker)
                    .semantics { role = Role.Button; contentDescription = tx("렌즈 선택") }.testTag("lensButton").padding(horizontal = 10.dp, vertical = 5.dp))
            }
            else -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                // INSTANT: chunky round lens keys, the picked one in the body colour with an orange ring
                stops.forEach { s ->
                    val sel = s == active
                    Box(
                        Modifier.size(if (sel) 44.dp else 36.dp).clip(CircleShape).background(if (sel) p.plate else Color(0x66000000))
                            .border(if (sel) 3.dp else 1.dp, if (sel) p.accent else Color.White.copy(alpha = 0.5f), CircleShape)
                            .clickable { vm.zoomTo(s.relative, settle = true) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(if (sel) LensCaps.fmtZoom(cur) + "×" else s.label, color = if (sel) p.ink else Color.White, fontSize = if (sel) 12.sp else 11.sp,
                            fontWeight = FontWeight.Black, maxLines = 1)
                    }
                }
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(Color(0x66000000)).clickable(onClick = onLensPicker)
                    .semantics { role = Role.Button; contentDescription = tx("렌즈 선택") }.testTag("lensButton"), contentAlignment = Alignment.Center) {
                    Text("${vm.mmOf(cur)}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ modes + bottom

@Composable
private fun GlassModes(vm: CameraViewModel) {
    val p = Themes.p
    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
        Row(Modifier.padding(horizontal = 10.dp).glass(RoundedCornerShape(50)).horizontalScroll(rememberScrollState()).padding(4.dp).testTag("modeBar")) {
            vm.modes.forEach { m ->
                val sel = vm.mode == m
                val ok = vm.modeAvailable(m) && !vm.recording
                Text(m.label, color = if (sel) p.onAccent else Ink.copy(alpha = if (ok) 0.9f else 0.3f), fontSize = 13.sp,
                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(if (sel) p.accent else Color.Transparent)
                        .clickable(enabled = ok) { vm.changeMode(m) }.padding(horizontal = 13.dp, vertical = 7.dp))
            }
        }
    }
}

/** INSTANT: the modes are printed on a strip of film tabs; the current one is pulled out (taller, stripe colour). */
@Composable
private fun InstantModes(vm: CameraViewModel) {
    val p = Themes.p
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 6.dp).testTag("modeBar"),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.Bottom,
    ) {
        vm.modes.forEachIndexed { i, m ->
            val sel = vm.mode == m
            val ok = vm.modeAvailable(m) && !vm.recording
            val col = INSTANT_STRIPE[i % INSTANT_STRIPE.size]
            Column(
                Modifier.clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                    .background(if (sel) col else p.plate).border(1.5.dp, if (sel) col else p.hairline, RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                    .clickable(enabled = ok) { vm.changeMode(m) }.padding(horizontal = 12.dp, vertical = if (sel) 9.dp else 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(m.label, color = if (sel) Color.White else p.ink.copy(alpha = if (ok) 0.85f else 0.3f), fontSize = 13.sp,
                    fontWeight = if (sel) FontWeight.Black else FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun Skin5Bottom(skin: Skin, vm: CameraViewModel, rot: Float, dial: DialState) {
    when (skin) {
        Skin.GLASS -> {
            if (skin.usesModeDial(vm.expertModes)) SkinModeDial(vm, dial) else GlassModes(vm)
            // the dock: one glass capsule holding gallery · shutter · flip
            Box(Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
                Row(Modifier.fillMaxWidth().glass(RoundedCornerShape(46.dp)).padding(horizontal = 18.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    GalleryButton(vm, rot, GalleryLook.ROUNDED, 48.dp)
                    ShutterButton(vm, rot, ShutterFace.GLASSY)
                    FlipButton(vm, rot, FlipLook.CIRCLE, 48.dp)
                }
            }
        }
        else -> {
            if (skin.usesModeDial(vm.expertModes)) SkinModeDial(vm, dial) else InstantModes(vm)
            Row(Modifier.fillMaxWidth().padding(horizontal = 30.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                GalleryButton(vm, rot, GalleryLook.PRINT, 54.dp)
                ShutterButton(vm, rot, ShutterFace.INSTANT)
                FlipButton(vm, rot, FlipLook.CHUNKY, 48.dp)
            }
        }
    }
}

// ------------------------------------------------------------------ shutter faces

internal fun DrawScope.instantFace(red: Boolean) {
    val c = center; val r = size.minDimension / 2f
    drawCircle(Color(0xFF1A1A1A), r, c)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFF7A4D), Color(0xFFE8452C), Color(0xFFB3301B)), c - Offset(r * 0.25f, r * 0.3f), r * 1.1f),
        r * (if (red) 0.5f else 0.84f), c)
    if (!red) drawArc(Color.White.copy(alpha = 0.35f), 200f, 60f, false, c - Offset(r * 0.6f, r * 0.6f), Size(r * 1.2f, r * 1.2f), style = Stroke(r * 0.08f))
}

internal fun DrawScope.glassyFace(red: Boolean) {
    val c = center; val r = size.minDimension / 2f
    drawCircle(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.12f)), c.y - r, c.y + r), r, c)
    drawCircle(Color.White.copy(alpha = 0.9f), r - 1.5f, c, style = Stroke(2f))
    drawCircle(Color.Black.copy(alpha = 0.28f), r - 0.5f, c, style = Stroke(1.5f))   // keeps the edge on a light background
    if (!red) {
        drawCircle(Color.Black.copy(alpha = 0.16f), r * 0.72f + 2f, c, style = Stroke(3f))
        drawCircle(Brush.radialGradient(listOf(Color.White, Color(0xFFE8ECF2)), c - Offset(r * 0.2f, r * 0.3f), r), r * 0.72f, c)
        // specular streak
        drawArc(Color.White, 205f, 70f, false, c - Offset(r * 0.55f, r * 0.55f), Size(r * 1.1f, r * 1.1f), style = Stroke(r * 0.07f))
    }
}

// ------------------------------------------------------------------ quick panels

/** GLASS: control-centre tiles on a glass sheet — two columns of rounded tiles, the open one spans the width. */
@Composable
internal fun QuickGlassLayout(spec: QuickSpec) {
    var sel by remember { mutableStateOf<String?>(null) }
    val p = Themes.p
    Column(
        Modifier.padding(horizontal = 12.dp, vertical = 6.dp).fillMaxWidth().glass(RoundedCornerShape(26.dp)).heightIn(max = 460.dp)
            .frameSafeVerticalScroll(rememberScrollState()).padding(10.dp).testTag("quickPanel"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        spec.items.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { it ->
                    val on = sel == it.key
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(if (on) p.accent else Ink.copy(alpha = 0.07f))
                            .clickable { it.action?.invoke() ?: run { sel = if (on) null else it.key } }.padding(horizontal = 12.dp, vertical = 9.dp),
                    ) {
                        Text(it.label, color = if (on) p.onAccent.copy(alpha = 0.85f) else TextDim, fontSize = 11.sp, maxLines = 1)
                        Text(it.value, color = if (on) p.onAccent else Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
            row.firstOrNull { it.key == sel && it.action == null }?.let { o ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ink.copy(alpha = 0.05f)).horizontalScroll(rememberScrollState())
                    .padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { o.content() }
            }
        }
        spec.notes.forEach { SmallNote(it) }
    }
}

/** INSTANT: big round bubbles in the stripe colours; the open one shows its choices on a white print card. */
@Composable
internal fun QuickBubbleLayout(spec: QuickSpec) {
    var sel by remember { mutableStateOf(spec.items.firstOrNull { it.action == null }?.key) }
    val p = Themes.p
    val opened = spec.items.firstOrNull { it.key == sel && it.action == null }
    Column(Modifier.fillMaxWidth().background(PanelBg).padding(vertical = 8.dp).testTag("quickPanel")) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            spec.items.forEachIndexed { i, it ->
                val on = sel == it.key
                val col = INSTANT_STRIPE[i % INSTANT_STRIPE.size]
                Column(Modifier.width(64.dp).clickable { it.action?.invoke() ?: run { sel = it.key } }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(52.dp).clip(CircleShape).background(if (on) col else p.plate).border(2.dp, col, CircleShape), contentAlignment = Alignment.Center) {
                        Text(it.value, color = if (on) Color.White else p.ink, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                            modifier = Modifier.padding(horizontal = 3.dp))
                    }
                    Text(it.label, color = TextDim, fontSize = 10.sp, maxLines = 1, modifier = Modifier.padding(top = 3.dp))
                }
            }
        }
        if (opened != null) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Color(0xFFFBF8F1))
                .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 18.dp)) {
                Text(opened.label, color = Color(0xFF222222), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                androidx.compose.runtime.CompositionLocalProvider(LocalInkOverride provides Color(0xFF222222)) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically) { opened.content() }
                }
            }
        }
        spec.notes.forEach { SmallNote(it) }
    }
}

// ------------------------------------------------------------------ viewfinder decor

/** INSTANT: the square print window (dim outside, rounded corners); GLASS: soft glints in two corners. */
@Composable
internal fun Skin5Decor(skin: Skin) {
    when (skin) {
        Skin.INSTANT -> Canvas(Modifier.fillMaxSize()) {
            val s = size.minDimension * 0.92f
            val r = Rect(center - Offset(s / 2, s / 2), Size(s, s))
            val path = Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(Offset.Zero, size)); addRoundRect(RoundRect(r, CornerRadius(10.dp.toPx()))) }
            drawPath(path, Color.Black.copy(alpha = 0.28f))
            drawRoundRect(Color.White.copy(alpha = 0.6f), r.topLeft, r.size, CornerRadius(10.dp.toPx()), style = Stroke(1.dp.toPx()))
        }
        Skin.GLASS -> Canvas(Modifier.fillMaxSize()) {
            val g = 90.dp.toPx()
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.10f), Color.Transparent), Offset(0f, 0f), g), g, Offset(0f, 0f))
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.08f), Color.Transparent), Offset(size.width, size.height), g), g, Offset(size.width, size.height))
        }
        else -> Unit
    }
}

// ------------------------------------------------------------------ launch animations

internal fun skin5SplashMs(s: Skin): Int = when (s) {
    Skin.INSTANT -> 1300
    else -> 1050
}

/** INSTANT: a print slides out of the slot, its picture develops from grey, then the print grows into the camera. */
internal fun DrawScope.instantSplash(ms: Float, accent: Color) {
    fun seg(a: Float, b: Float) = ((ms - a) / (b - a)).coerceIn(0f, 1f)
    fun eo(t: Float) = 1f - (1f - t) * (1f - t) * (1f - t)
    val c = center
    val eject = eo(seg(0f, 520f))
    val dev = seg(420f, 900f)
    val grow = eo(seg(880f, 1300f))
    val pw = size.width * 0.62f
    val ph = pw * 1.2f
    val slotY = size.height * 0.28f
    val top = slotY - ph + ph * eject + (c.y - ph / 2 - slotY) * grow * 0f
    val scale = 1f + grow * 2.2f
    val w = pw * scale; val h = ph * scale
    val left = c.x - w / 2
    val t = top + (c.y - h / 2 - top) * grow
    val picture = Rect(left + w * 0.06f, t + w * 0.06f, left + w * 0.94f, t + w * 0.94f)
    // body (with the hole where the picture is, once developed enough)
    val body = Path().apply {
        fillType = PathFillType.EvenOdd
        addRect(Rect(Offset.Zero, size))
        if (dev > 0f) addRect(picture)
    }
    drawPath(body, Color(0xFF151515).copy(alpha = 1f - grow))
    // the print frame
    val a = 1f - grow
    drawRect(Color(0xFFFBF8F1).copy(alpha = a), Offset(left, t), Size(w, picture.top - t))
    drawRect(Color(0xFFFBF8F1).copy(alpha = a), Offset(left, picture.top), Size(picture.left - left, picture.height))
    drawRect(Color(0xFFFBF8F1).copy(alpha = a), Offset(picture.right, picture.top), Size(left + w - picture.right, picture.height))
    drawRect(Color(0xFFFBF8F1).copy(alpha = a), Offset(left, picture.bottom), Size(w, t + h - picture.bottom))
    // undeveloped grey fading out
    drawRect(Color(0xFF6E6A63).copy(alpha = (1f - dev) * a), picture.topLeft, picture.size)
    // the slot and the stripe above it
    if (grow < 1f) {
        drawRect(Color(0xFF0A0A0A).copy(alpha = a), Offset(c.x - pw * 0.6f, slotY - 6f), Size(pw * 1.2f, 6f))
        INSTANT_STRIPE.forEachIndexed { i, col -> drawRect(col.copy(alpha = a), Offset(c.x - pw * 0.6f + i * pw * 0.4f, slotY - 22f), Size(pw * 0.4f, 8f)) }
        drawCircle(accent.copy(alpha = a), 14f * (1f - eject * 0.3f), Offset(c.x + pw * 0.45f, slotY - 60f))
    }
}

/** GLASS: a drop of glass slides in, swells into a lens with a bright rim, then the rim opens to the screen edges. */
internal fun DrawScope.glassSplash(ms: Float, accent: Color) {
    fun seg(a: Float, b: Float) = ((ms - a) / (b - a)).coerceIn(0f, 1f)
    fun eio(t: Float) = if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f).let { it * it * it } / 2f
    val c = center
    val drop = eio(seg(0f, 420f))
    val open = eio(seg(420f, 1050f))
    val diag = kotlin.math.hypot(size.width, size.height)
    val r = 18f + 70.dp.toPx() * drop + diag * 0.6f * open
    val veil = Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(Offset.Zero, size)); addOval(Rect(c - Offset(r, r), Size(r * 2, r * 2))) }
    drawPath(veil, Brush.verticalGradient(listOf(Color(0xFF1B2230), Color(0xFF0E1015))))
    val a = 1f - seg(700f, 1050f)
    drawCircle(Brush.sweepGradient(listOf(Color.White, accent, Color.White.copy(alpha = 0.3f), Color.White), c), r, c, style = Stroke(3.dp.toPx()), alpha = a)
    // specular highlight on the drop
    drawArc(Color.White.copy(alpha = 0.8f * a), 200f, 70f, false, c - Offset(r * 0.8f, r * 0.8f), Size(r * 1.6f, r * 1.6f), style = Stroke(2.dp.toPx()))
    // the three window lights travelling with the rim
    val lx = c.x - r * cos(Math.toRadians(45.0)).toFloat(); val ly = c.y - r * sin(Math.toRadians(45.0)).toFloat()
    listOf(Color(0xFFFF5F57), Color(0xFFFEBC2E), Color(0xFF28C840)).forEachIndexed { i, col ->
        drawCircle(col.copy(alpha = a * (1f - open)), 6.dp.toPx(), Offset(lx + i * 18.dp.toPx() - 60.dp.toPx() * (1f - drop), ly))
    }
}

// ------------------------------------------------------------------ theme-list miniature

internal fun DrawScope.thumb5(s: Skin, pal: Palette, top: Float) {
    val w = size.width
    when (s) {
        Skin.INSTANT -> {
            INSTANT_STRIPE.forEachIndexed { i, col -> drawRect(col, Offset(w * 0.1f + i * w * 0.08f, top * 0.78f), Size(w * 0.08f, top * 0.14f)) }
            drawRoundRect(Color(0xFF141414), Offset(w * 0.44f, top * 0.2f), Size(w * 0.12f, top * 0.46f), CornerRadius(3f))
            drawCircle(pal.accent, top * 0.22f, Offset(w * 0.85f, top * 0.45f))
        }
        else -> {
            listOf(Color(0xFFFF5F57), Color(0xFFFEBC2E), Color(0xFF28C840)).forEachIndexed { i, col -> drawCircle(col, top * 0.13f, Offset(w * 0.09f + i * top * 0.34f, top * 0.5f)) }
            drawRoundRect(Color.White.copy(alpha = if (pal.ink.red > 0.5f) 0.25f else 0.7f), Offset(w * 0.36f, top * 0.2f), Size(w * 0.32f, top * 0.6f), CornerRadius(top * 0.3f))
        }
    }
}

