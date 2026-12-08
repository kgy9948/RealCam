package dev.procam.ui


import dev.procam.tx
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.AutoAwesomeMotion
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.VectorPainter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.procam.CameraViewModel
import dev.procam.camera.CaptureMode
import dev.procam.camera.FlashMode
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/*
 * The second set of skins: RealCam PRO, 은하수 클래식, 바나나 클래식, 프리즘, 타일, 터미널.
 * Same building blocks as Skins.kt (zoom rows, shutter gestures, quick layouts), own bars and shapes.
 */

// ------------------------------------------------------------------ top bars

@Composable
internal fun Skin2TopBar(skin: Skin, vm: CameraViewModel, rot: Float, quickOpen: Boolean, onSettings: () -> Unit, onQuick: () -> Unit, onFilter: () -> Unit) {
    when (skin) {
        Skin.PRO -> ProTop(vm, rot, quickOpen, onSettings, onQuick)
        Skin.GALAXY_CLASSIC -> GalaxyClassicTop(vm, rot, quickOpen, onSettings, onQuick, onFilter)
        Skin.BANANA_CLASSIC -> BananaClassicTop(vm, rot, quickOpen, onSettings, onQuick)
        Skin.PRISM -> PrismTop(vm, quickOpen, onSettings, onQuick)
        Skin.TILE -> TileTop(vm, rot, quickOpen, onSettings, onQuick, onFilter)
        Skin.TERMINAL -> TerminalTop(vm, rot, quickOpen, onSettings, onQuick, onFilter)
        else -> Unit
    }
}

/** PRO: exposure HUD — mode badge, live mini histogram, values in cyan, battery, Q and the gear. */
@Composable
private fun ProTop(vm: CameraViewModel, rot: Float, quickOpen: Boolean, onSettings: () -> Unit, onQuick: () -> Unit) {
    val p = Themes.p
    val e = expRead(vm)
    val bat = rememberBattery()
    Row(
        Modifier.fillMaxWidth().height(50.dp).padding(horizontal = 8.dp).drawBehind {
            drawLine(p.accent.copy(alpha = 0.5f), Offset(0f, size.height - 1f), Offset(size.width, size.height - 1f), 1f)
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ModeGlyph(vm.mode, p.onAccent, 13.sp, Modifier.clip(RoundedCornerShape(3.dp)).background(p.accent).padding(horizontal = 6.dp, vertical = 2.dp), FontWeight.Black)
        Spacer(Modifier.width(6.dp))
        MiniHistogram(vm, Modifier.size(width = 46.dp, height = 24.dp))
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(e.shutter, e.f, e.iso.removePrefix("ISO "), e.ev).forEachIndexed { i, s ->
                if (i == 2) Text("ISO", color = p.dim, fontSize = 8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 2.dp))
                Text(s, color = p.lcdInk, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, maxLines = 1,
                    modifier = Modifier.padding(end = 9.dp))
            }
        }
        BatteryGlyph(bat, p.dim)
        Spacer(Modifier.width(6.dp))
        TextKey("Q", onQuick, color = if (quickOpen) p.onAccent else p.accent, bg = if (quickOpen) p.accent else Color.Transparent,
            border = p.accent, size = 12, tag = "skinQuick")
        UpdateDot(inset = 5.dp) { SkinIcon(Icons.Outlined.Settings, rot, tx("설정"), size = 36.dp, onClick = onSettings) }
    }
}

/** Luma histogram of the live preview, drawn as a filled curve (empty frame when none yet). */
@Composable
private fun MiniHistogram(vm: CameraViewModel, modifier: Modifier) {
    val p = Themes.p
    val h = vm.histogram
    Canvas(modifier.clip(RoundedCornerShape(2.dp)).background(Color.Black.copy(alpha = 0.5f)).border(1.dp, p.hairline, RoundedCornerShape(2.dp))) {
        val l = h?.luma ?: return@Canvas
        if (l.isEmpty()) return@Canvas
        val bins = 32
        val per = (l.size / bins).coerceAtLeast(1)
        val sums = IntArray(bins) { b -> var s = 0; for (k in b * per until minOf(l.size, (b + 1) * per)) s += l[k]; s }
        val max = (sums.maxOrNull() ?: 0).coerceAtLeast(1).toFloat()
        val bw = size.width / bins
        val path = Path().apply {
            moveTo(0f, size.height)
            sums.forEachIndexed { i, s -> lineTo(i * bw + bw / 2, size.height - size.height * 0.9f * (s / max)) }
            lineTo(size.width, size.height); close()
        }
        drawPath(path, p.lcdInk.copy(alpha = 0.55f))
        if (h.clippedPct > 1f) drawRect(Color(0xFFE5393B), Offset(size.width - 3f, 0f), Size(3f, size.height))
    }
}

/** Early-2010s phone camera: a translucent black strip of bordered square icons. */
@Composable
private fun GalaxyClassicTop(vm: CameraViewModel, rot: Float, quickOpen: Boolean, onSettings: () -> Unit, onQuick: () -> Unit, onFilter: () -> Unit) {
    val p = Themes.p
    @Composable
    fun sq(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, on: Boolean = false, onClick: () -> Unit) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(3.dp))
                .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.04f))))
                .border(1.dp, if (on) p.accent else Color.White.copy(alpha = 0.45f), RoundedCornerShape(3.dp))
                .clickable(onClick = onClick).semantics { contentDescription = desc },
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = if (on) p.accent else Color.White, modifier = Modifier.size(22.dp).rotate(rot)) }
    }
    Row(
        Modifier.fillMaxWidth().height(54.dp).background(Color.Black.copy(alpha = if (Themes.dark) 0.55f else 0.78f)).padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically,
    ) {
        UpdateDot { sq(Icons.Outlined.Settings, tx("설정"), onClick = onSettings) }
        if (vm.lens?.hasFlash == true || vm.screenFlashAvailable) sq(flashIcon(vm.manual.flash), tx("플래시"), vm.manual.flash != FlashMode.OFF) { vm.cycleFlash() }
        sq(Icons.Filled.Cameraswitch, tx("카메라 전환")) { if (!vm.recording) vm.flipCamera() }
        sq(Icons.Filled.Tune, tx("빠른 설정"), quickOpen, onQuick)
        sq(Icons.Outlined.AutoAwesomeMotion, tx("필터"), vm.filterId != "original", onFilter)
    }
}

/** Skeuomorphic phone camera: a glossy black bar with pill keys — flash, 옵션, settings, flip. */
@Composable
private fun BananaClassicTop(vm: CameraViewModel, rot: Float, quickOpen: Boolean, onSettings: () -> Unit, onQuick: () -> Unit) {
    val p = Themes.p
    @Composable
    fun pill(desc: String, on: Boolean = false, tag: String? = null, onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
        Row(
            Modifier.height(32.dp).clip(RoundedCornerShape(50))
                .background(Brush.verticalGradient(listOf(Color(0xFF5A5E64), Color(0xFF2A2C30), Color(0xFF1A1B1E))))
                .border(1.dp, if (on) p.accent else Color.White.copy(alpha = 0.28f), RoundedCornerShape(50))
                .clickable(onClick = onClick).semantics { contentDescription = desc }
                .then(if (tag != null) Modifier.testTag(tag) else Modifier).padding(horizontal = 11.dp),
            verticalAlignment = Alignment.CenterVertically, content = content,
        )
    }
    Box(
        Modifier.fillMaxWidth().height(52.dp).background(Brush.verticalGradient(listOf(Color(0xFF3A3C40), Color(0xFF111214), Color(0xFF000000))))
            .drawBehind { drawLine(Color.White.copy(alpha = 0.18f), Offset(0f, 0.5f), Offset(size.width, 0.5f), 1f) },
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (vm.lens?.hasFlash == true || vm.screenFlashAvailable) pill(tx("플래시"), vm.manual.flash != FlashMode.OFF, onClick = { vm.cycleFlash() }) {
                Icon(flashIcon(vm.manual.flash), null, tint = Color.White, modifier = Modifier.size(16.dp).rotate(rot))
                Text(" " + when (vm.manual.flash) { FlashMode.OFF -> tx("끔"); FlashMode.AUTO -> tx("자동"); FlashMode.ON -> tx("켬"); FlashMode.TORCH -> tx("조명") },
                    color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            Spacer(Modifier.weight(1f))
            pill(tx("빠른 설정"), quickOpen, "skinQuick", onQuick) { Text(tx("옵션"), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
            Spacer(Modifier.weight(1f))
            UpdateDot { pill(tx("설정"), onClick = onSettings) { Icon(Icons.Outlined.Settings, null, tint = Color.White, modifier = Modifier.size(17.dp).rotate(rot)) } }
            Spacer(Modifier.width(6.dp))
            pill(tx("카메라 전환"), onClick = { if (!vm.recording) vm.flipCamera() }) {
                Icon(Icons.Filled.Cameraswitch, null, tint = Color.White, modifier = Modifier.size(17.dp).rotate(rot))
            }
        }
    }
}

/** Film SLR: the top status panel (big shutter / aperture, ISO and EV), INFO and MENU keys. */
@Composable
private fun PrismTop(vm: CameraViewModel, quickOpen: Boolean, onSettings: () -> Unit, onQuick: () -> Unit) {
    val p = Themes.p
    val e = expRead(vm)
    val bat = rememberBattery()
    Row(
        Modifier.fillMaxWidth().height(72.dp).background(p.plate).drawBehind {
            // pebbled leatherette
            var k = 0
            var y = 3f
            while (y < size.height) {
                var x = (k % 2) * 4f
                while (x < size.width) { drawCircle(Color.White.copy(alpha = 0.035f), 1.4f, Offset(x, y)); x += 8f }
                y += 5f; k++
            }
        }.padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(p.lcd)
                .border(1.5.dp, Color.Black.copy(alpha = 0.5f), RoundedCornerShape(3.dp)).padding(horizontal = 8.dp).testTag("lcd"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val big = TextStyle(color = p.lcdInk, fontFamily = FontFamily.Monospace, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            val small = TextStyle(color = p.lcdInk, fontFamily = FontFamily.Monospace, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Column(Modifier.padding(end = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                ModeGlyph(vm.mode, p.lcdInk, 12.sp, fontFamily = FontFamily.Monospace)
                if (bat >= 0) Text("▮".repeat(((bat + 24) / 25).coerceIn(0, 4)), style = small, maxLines = 1)
            }
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                Text(e.shutter, style = big, maxLines = 1)
                Text("  " + e.f, style = big, maxLines = 1)
                Column(Modifier.padding(start = 8.dp)) {
                    Text(e.iso, style = small, maxLines = 1)
                    Text("EV " + e.ev, style = small, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            PrismKey("INFO", quickOpen, "skinQuick", onQuick)
            UpdateDot { PrismKey("MENU", false, "skinMenu", onSettings) }
        }
    }
}

@Composable
private fun PrismKey(text: String, on: Boolean, tag: String, onClick: () -> Unit) {
    val p = Themes.p
    Box(
        Modifier.size(width = 54.dp, height = 24.dp).clip(RoundedCornerShape(12.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF3A3530), Color(0xFF161412))))
            .border(1.dp, if (on) p.accent else Color.White.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick).testTag(tag),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (on) p.accent else Color(0xFFEDE4D3), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp) }
}

/** Desktop window: title bar with the app name and caption-style buttons. */
@Composable
private fun TileTop(vm: CameraViewModel, rot: Float, quickOpen: Boolean, onSettings: () -> Unit, onQuick: () -> Unit, onFilter: () -> Unit) {
    val p = Themes.p
    @Composable
    fun cap(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, on: Boolean = false, onClick: () -> Unit) {
        Box(
            Modifier.size(width = 46.dp, height = 40.dp).background(if (on) p.chip else Color.Transparent)
                .clickable(onClick = onClick).semantics { contentDescription = desc },
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = if (on) p.accent else p.ink, modifier = Modifier.size(18.dp).rotate(rot))
            if (on) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp).size(width = 16.dp, height = 3.dp).clip(RoundedCornerShape(2.dp)).background(p.accent))
        }
    }
    Row(Modifier.fillMaxWidth().height(44.dp).background(p.plate).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(16.dp)) {
            // app icon: four tiles
            val g = size.width * 0.08f
            val s = (size.width - g) / 2f
            for (i in 0..1) for (j in 0..1) drawRect(if ((i + j) % 2 == 0) p.accent else p.accent.copy(alpha = 0.55f), Offset(i * (s + g), j * (s + g)), Size(s, s))
        }
        Text(tx("  카메라"), color = p.ink, fontSize = 12.sp, maxLines = 1)
        Text(" · " + vm.mode.label, color = p.dim, fontSize = 12.sp, maxLines = 1, modifier = Modifier.weight(1f))
        if (vm.lens?.hasFlash == true || vm.screenFlashAvailable) cap(flashIcon(vm.manual.flash), tx("플래시"), vm.manual.flash != FlashMode.OFF) { vm.cycleFlash() }
        cap(Icons.Outlined.AutoAwesomeMotion, tx("필터"), vm.filterId != "original", onFilter)
        cap(Icons.Filled.Tune, tx("빠른 설정"), quickOpen, onQuick)
        UpdateDot(inset = 10.dp) { cap(Icons.Outlined.Settings, tx("설정"), onClick = onSettings) }
    }
}

/** Linux desktop top panel: app menu on the left, the clock in the middle, status icons on the right. */
@Composable
private fun TerminalTop(vm: CameraViewModel, rot: Float, quickOpen: Boolean, onSettings: () -> Unit, onQuick: () -> Unit, onFilter: () -> Unit) {
    val p = Themes.p
    var clock by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val f = java.text.SimpleDateFormat(tx("M월 d일 HH:mm"), if (dev.procam.L.en) java.util.Locale.US else java.util.Locale.KOREA)
        while (true) { clock = f.format(java.util.Date()); delay(10_000) }
    }
    Box(Modifier.fillMaxWidth().height(40.dp).background(Color(0xFF111111))) {
        Row(
            Modifier.align(Alignment.CenterStart).padding(start = 6.dp).height(30.dp).clip(RoundedCornerShape(15.dp))
                .background(if (quickOpen) Color.White.copy(alpha = 0.18f) else Color.Transparent)
                .clickable(onClick = onQuick).semantics { contentDescription = tx("빠른 설정") }.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("RealCam", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(" ▾", color = Color.White, fontSize = 11.sp)
        }
        Text(clock, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.align(Alignment.Center))
        Row(Modifier.align(Alignment.CenterEnd).padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (vm.lens?.hasFlash == true || vm.screenFlashAvailable)
                SkinIcon(flashIcon(vm.manual.flash), rot, tx("플래시"), tint = if (vm.manual.flash != FlashMode.OFF) p.accent else Color.White, size = 34.dp) { vm.cycleFlash() }
            SkinIcon(Icons.Outlined.AutoAwesomeMotion, rot, tx("필터"), tint = if (vm.filterId != "original") p.accent else Color.White, size = 34.dp, onClick = onFilter)
            UpdateDot(inset = 4.dp) { SkinIcon(Icons.Outlined.Settings, rot, tx("설정"), tint = Color.White, size = 34.dp, onClick = onSettings) }
        }
    }
}

// ------------------------------------------------------------------ mode selectors

/** PRO: squared tabs; the current one has an amber cap. */
@Composable
private fun ProModeTabs(vm: CameraViewModel) {
    val p = Themes.p
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 6.dp).testTag("modeBar"),
        horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
    ) {
        vm.modes.forEach { m ->
            val sel = vm.mode == m
            val ok = vm.modeAvailable(m) && !vm.recording
            Column(
                Modifier.widthIn(min = 44.dp).clip(RoundedCornerShape(2.dp)).background(if (sel) p.card else p.chip.copy(alpha = 0.5f))
                    .clickable(enabled = ok) { vm.changeMode(m) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.fillMaxWidth().height(2.dp).background(if (sel) p.accent else Color.Transparent))
                Text(m.label, color = if (sel) p.accent else p.ink.copy(alpha = if (ok) 0.75f else 0.3f), fontSize = 12.sp,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium, maxLines = 1, modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp))
            }
        }
    }
}

/** Desktop pivot: plain labels, the current one bold with a short accent underline. */
@Composable
private fun PivotModes(vm: CameraViewModel) {
    val p = Themes.p
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp).testTag("modeBar"),
        horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
    ) {
        vm.modes.forEach { m ->
            val sel = vm.mode == m
            val ok = vm.modeAvailable(m) && !vm.recording
            Column(Modifier.clip(RoundedCornerShape(4.dp)).clickable(enabled = ok) { vm.changeMode(m) }.padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(m.label, color = if (sel) p.ink else p.dim.copy(alpha = if (ok) 1f else 0.4f), fontSize = 13.sp,
                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
                Box(Modifier.padding(top = 4.dp).size(width = 18.dp, height = 3.dp).clip(RoundedCornerShape(2.dp)).background(if (sel) p.accent else Color.Transparent))
            }
        }
    }
}

/** Old phone cameras: a photo ↔ video slide switch (the other modes come from the mode key / strip). */
@Composable
private fun PhotoVideoSwitch(vm: CameraViewModel, metal: Boolean) {
    val p = Themes.p
    val video = vm.mode.isVideo
    val knob = remember { Animatable(if (video) 1f else 0f) }
    LaunchedEffect(video) { knob.animateTo(if (video) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium)) }
    val cam = rememberVectorPainter(Icons.Filled.PhotoCamera)
    val vid = rememberVectorPainter(Icons.Filled.Videocam)
    Box(
        Modifier.size(width = 76.dp, height = 34.dp).testTag("photoVideo")
            .semantics { role = Role.Switch; contentDescription = if (video) tx("동영상 · 사진으로 전환") else tx("사진 · 동영상으로 전환") }
            .clickable(enabled = !vm.recording) { togglePhotoVideo(vm) },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val h = size.height
            val r = CornerRadius(if (metal) h / 2 else 4.dp.toPx())
            drawRoundRect(if (metal) Brush.verticalGradient(listOf(Color(0xFF6B7079), Color(0xFFB9BEC5))) else Brush.verticalGradient(listOf(Color(0xFF15191D), Color(0xFF2A3038))),
                size = size, cornerRadius = r)
            drawRoundRect(Color.Black.copy(alpha = 0.35f), size = size, cornerRadius = r, style = Stroke(1.dp.toPx()))
            val kw = size.width * 0.5f
            val kx = (size.width - kw) * knob.value
            drawRoundRect(
                if (metal) Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFD5D8DC), Color(0xFF9EA3AA)))
                else Brush.verticalGradient(listOf(p.accent.copy(alpha = 0.95f), p.accent.copy(alpha = 0.7f))),
                Offset(kx + 2f, 2f), Size(kw - 4f, h - 4f), r,
            )
            val ic = h * 0.5f
            fun icon(painter: VectorPainter, cx: Float, on: Boolean) {
                translate(cx - ic / 2, (h - ic) / 2) {
                    with(painter) { draw(Size(ic, ic), colorFilter = ColorFilter.tint(if (on) (if (metal) Color(0xFF30343A) else Color.White) else Color.White.copy(alpha = 0.75f))) }
                }
            }
            icon(cam, kw / 2, !video)
            icon(vid, size.width - kw / 2, video)
        }
    }
}

private fun togglePhotoVideo(vm: CameraViewModel) {
    val modes = vm.modes.filter { vm.modeAvailable(it) }
    val target = if (vm.mode.isVideo) modes.firstOrNull { it == CaptureMode.PHOTO || it == CaptureMode.AUTO } ?: modes.firstOrNull { !it.isVideo }
    else modes.firstOrNull { it == CaptureMode.VIDEO } ?: modes.firstOrNull { it.isVideo }
    if (target != null) vm.changeMode(target)
}

/** Steps to the next mode, wrapping round (one MODE key instead of a strip). */
private fun cycleMode(vm: CameraViewModel) {
    if (vm.recording) return
    val modes = vm.modes
    var i = modes.indexOf(vm.mode)
    repeat(modes.size) {
        i = (i + 1) % modes.size
        if (vm.modeAvailable(modes[i])) { vm.changeMode(modes[i]); return }
    }
}

/** 프리즘's green button: back to automatic exposure (shutter, ISO auto and EV 0). */
@Composable
private fun GreenButton(vm: CameraViewModel) {
    Box(
        Modifier.size(width = 58.dp, height = 30.dp).clip(RoundedCornerShape(15.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF7FA03E), Color(0xFF4E6B1E))))
            .border(1.dp, Color.Black.copy(alpha = 0.35f), RoundedCornerShape(15.dp))
            .clickable {
                vm.updateManual(vm.manual.copy(shutterAuto = true, isoAuto = true, ev = 0))
                vm.toast(tx("노출을 자동으로 되돌렸습니다"))
            }.semantics { role = Role.Button; contentDescription = tx("초록 버튼 · 노출 자동 복귀") }.testTag("greenButton"),
        contentAlignment = Alignment.Center,
    ) { Text("AUTO", color = Color(0xFFF4F1E4), fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp) }
}

// ------------------------------------------------------------------ bottom bars

@Composable
internal fun Skin2Bottom(skin: Skin, vm: CameraViewModel, rot: Float, dial: DialState, onQuick: () -> Unit) {
    val p = Themes.p
    @Composable
    fun row(g: GalleryLook, f: ShutterFace, fl: FlipLook, gs: Dp = 50.dp, fs: Dp = 50.dp, pad: Dp = 36.dp) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = pad, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
        ) { GalleryButton(vm, rot, g, gs); ShutterButton(vm, rot, f); FlipButton(vm, rot, fl, fs) }
    }
    when (skin) {
        Skin.PRO -> { ProModeTabs(vm); row(GalleryLook.SQUARE, ShutterFace.HUD, FlipLook.SQUARE, gs = 46.dp, fs = 46.dp, pad = 32.dp) }
        Skin.GALAXY_CLASSIC -> Column(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = if (Themes.dark) 0.55f else 0.78f)).padding(top = 6.dp)) {
            Text(vm.mode.title, color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp, maxLines = 1, modifier = Modifier.align(Alignment.CenterHorizontally))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(Modifier.border(2.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(3.dp)).padding(2.dp)) { GalleryButton(vm, rot, GalleryLook.SQUARE, 48.dp) }
                ShutterButton(vm, rot, ShutterFace.GLOSS)
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PhotoVideoSwitch(vm, metal = false)
                    Text("MODE", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
                        modifier = Modifier.clip(RoundedCornerShape(3.dp)).border(1.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(3.dp))
                            .clickable(enabled = !vm.recording) { cycleMode(vm) }.semantics { contentDescription = tx("다음 모드") }
                            .padding(horizontal = 14.dp, vertical = 4.dp))
                }
            }
        }
        Skin.BANANA_CLASSIC -> {
            ModeCarousel(vm, ModeStripStyle.CAPS)
            Row(
                Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(p.plate.copy(alpha = 1f), p.screen)))
                    .drawBehind {
                        // brushed metal
                        var y = 0f
                        var k = 0
                        while (y < size.height) {
                            drawLine((if (k % 3 == 0) Color.White else Color.Black).copy(alpha = 0.05f), Offset(0f, y), Offset(size.width, y), 1f)
                            y += 2f; k++
                        }
                        drawLine(Color.White.copy(alpha = 0.6f), Offset(0f, 0.5f), Offset(size.width, 0.5f), 1f)
                    }
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                GalleryButton(vm, rot, GalleryLook.SQUARE, 48.dp)
                ShutterButton(vm, rot, ShutterFace.PILL)
                PhotoVideoSwitch(vm, metal = true)
            }
        }
        Skin.PRISM -> Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    GalleryButton(vm, rot, GalleryLook.PLAY, 44.dp); FlipButton(vm, rot, FlipLook.SQUARE, 38.dp)
                }
                GreenButton(vm)
            }
            ShutterButton(vm, rot, ShutterFace.CHROME)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                ModeRoundDial(vm, 88.dp)
                DialCaption(vm)
            }
        }
        Skin.TILE -> { PivotModes(vm); row(GalleryLook.SQUARE, ShutterFace.FLUENT, FlipLook.SQUARE, gs = 46.dp, fs = 46.dp) }
        Skin.TERMINAL -> {
            ModeCarousel(vm, ModeStripStyle.DOT)
            // dock: one rounded translucent shelf holding gallery, shutter and flip, with running-app dots
            Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 2.dp)) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(if (Themes.dark) p.plate.copy(alpha = 0.85f) else Color(0xF0E4E4E4))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        GalleryButton(vm, rot, GalleryLook.ROUNDED, 48.dp)
                        Box(Modifier.padding(top = 4.dp).size(5.dp).clip(CircleShape).background(if (vm.lastUri != null) p.accent else Color.Transparent))
                    }
                    ShutterButton(vm, rot, ShutterFace.RING)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        FlipButton(vm, rot, FlipLook.TONAL, 48.dp)
                        Box(Modifier.padding(top = 4.dp).size(5.dp).clip(CircleShape).background(p.accent))
                    }
                }
            }
        }
        else -> Unit
    }
}

// ------------------------------------------------------------------ shutter faces

@Composable
/** [night]: the caller draws the moon on the shutter, so the face leaves out its own camera glyph. */
internal fun Shutter2Art(face: ShutterFace, red: Boolean, night: Boolean = false, rot: Float = 0f) {
    val p = Themes.p
    val cam = rememberVectorPainter(Icons.Filled.PhotoCamera)
    Canvas(Modifier.fillMaxSize()) {
        val c = center
        val r = size.minDimension / 2f
        fun glyph(s: Float, tint: Color) = if (night) Unit else rotate(rot, c) { translate(c.x - s / 2, c.y - s / 2) { with(cam) { draw(Size(s, s), colorFilter = ColorFilter.tint(tint)) } } }
        when (face) {
            ShutterFace.HUD -> {
                // focus-ring ticks round the white button
                for (k in 0 until 24) {
                    val a = Math.toRadians(k * 15.0)
                    val long = k % 6 == 0
                    val r0 = r - (if (long) 7.dp.toPx() else 5.dp.toPx())
                    drawLine(p.accent.copy(alpha = if (long) 1f else 0.6f), c + Offset((r0 * sin(a)).toFloat(), (-r0 * cos(a)).toFloat()),
                        c + Offset(((r - 3.dp.toPx()) * sin(a)).toFloat(), (-(r - 3.dp.toPx()) * cos(a)).toFloat()), 1.5f)
                }
            }
            ShutterFace.GLOSS -> {
                drawCircle(Brush.radialGradient(listOf(Color(0xFF4A5560), Color(0xFF12161A)), c - Offset(0f, r * 0.3f), r * 1.2f), r, c)
                drawCircle(p.accent, r - 2.dp.toPx(), c, style = Stroke(2.dp.toPx()))
                drawOval(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.45f), Color.Transparent), c.y - r * 0.85f, c.y), Offset(c.x - r * 0.62f, c.y - r * 0.85f), Size(r * 1.24f, r * 0.8f))
                if (!red) glyph(r * 0.8f, Color.White)
            }
            ShutterFace.PILL -> {
                val w = size.width; val h = size.height
                drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFD9DCE0), Color(0xFFA5ABB2), Color(0xFFC9CDD2))), size = Size(w, h), cornerRadius = CornerRadius(h / 2))
                drawRoundRect(Color.Black.copy(alpha = 0.3f), size = Size(w, h), cornerRadius = CornerRadius(h / 2), style = Stroke(1.dp.toPx()))
                drawRoundRect(Color.White.copy(alpha = 0.7f), Offset(w * 0.1f, h * 0.08f), Size(w * 0.8f, h * 0.3f), CornerRadius(h * 0.15f))
                if (!red) glyph(h * 0.55f, Color(0xFF3A3F46))
            }
            ShutterFace.CHROME -> {
                drawCircle(Color(0xFF151210), r, c)
                drawCircle(Brush.sweepGradient(listOf(Color(0xFF8E8A84), Color(0xFFF0EEEA), Color(0xFF8E8A84), Color(0xFFDCD8D2), Color(0xFF8E8A84)), c), r * 0.86f, c)
                for (k in 0 until 60) {
                    val a = Math.toRadians(k * 6.0)
                    drawLine(Color.Black.copy(alpha = 0.25f), c + Offset((r * 0.86f * sin(a)).toFloat(), (-r * 0.86f * cos(a)).toFloat()),
                        c + Offset((r * 0.74f * sin(a)).toFloat(), (-r * 0.74f * cos(a)).toFloat()), 1f)
                }
                if (!red) {
                    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFFFFF), Color(0xFFBDB9B2)), c - Offset(r * 0.15f, r * 0.2f), r * 0.7f), r * 0.6f, c)
                    drawCircle(Color.Black.copy(alpha = 0.2f), r * 0.6f, c, style = Stroke(1.dp.toPx()))
                }
            }
            ShutterFace.FLUENT -> {
                drawCircle(p.shutterFill, r * 0.84f, c)
                if (!red) glyph(r * 0.7f, p.onAccent)
            }
            ShutterFace.DISC -> discFace(red)
            ShutterFace.INSTANT -> instantFace(red)
            ShutterFace.GLASSY -> glassyFace(red)
            ShutterFace.NEX -> nexFace(red)
            ShutterFace.ATELIER -> atelierFace(red)
            else -> Unit
        }
    }
}

// ------------------------------------------------------------------ viewfinder decorations

@Composable
internal fun Skin2Decor(skin: Skin) {
    val p = Themes.p
    when (skin) {
        Skin.PRO -> Canvas(Modifier.fillMaxSize()) {
            // amber corner brackets and a small centre mark
            val i = 14.dp.toPx(); val l = 22.dp.toPx(); val sw = 2.dp.toPx()
            val col = p.accent.copy(alpha = 0.85f)
            listOf(Offset(i, i) to Offset(1f, 1f), Offset(size.width - i, i) to Offset(-1f, 1f),
                Offset(i, size.height - i) to Offset(1f, -1f), Offset(size.width - i, size.height - i) to Offset(-1f, -1f)).forEach { (o, d) ->
                drawLine(col, o, o + Offset(l * d.x, 0f), sw); drawLine(col, o, o + Offset(0f, l * d.y), sw)
            }
            val m = 7.dp.toPx()
            drawLine(col, center - Offset(m, 0f), center + Offset(m, 0f), 1.dp.toPx())
            drawLine(col, center - Offset(0f, m), center + Offset(0f, m), 1.dp.toPx())
        }
        Skin.PRISM -> Canvas(Modifier.fillMaxSize()) {
            // SLR focusing screen: microprism collar round a split-image circle
            val r = size.minDimension * 0.09f
            drawCircle(Color.White.copy(alpha = 0.35f), r * 1.7f, center, style = Stroke(1.dp.toPx()))
            drawCircle(Color.White.copy(alpha = 0.5f), r, center, style = Stroke(1.dp.toPx()))
            drawLine(Color.White.copy(alpha = 0.5f), center - Offset(r, 0f), center + Offset(r, 0f), 1.dp.toPx())
            var a = 0.0
            while (a < 360.0) {
                val rad = Math.toRadians(a)
                val o = center + Offset((r * 1.35f * cos(rad)).toFloat(), (r * 1.35f * sin(rad)).toFloat())
                drawCircle(Color.White.copy(alpha = 0.18f), 1.6f, o); a += 12.0
            }
        }
        else -> Unit
    }
}

// ------------------------------------------------------------------ launch animations

fun skin2SplashMs(s: Skin): Int = when (s) {
    Skin.PRO -> 1100
    Skin.GALAXY_CLASSIC -> 1300
    Skin.BANANA_CLASSIC -> 1000
    Skin.PRISM -> 1200
    Skin.TILE -> 1300
    Skin.TERMINAL -> 1400
    else -> 1000
}

private fun sg(ms: Float, a: Float, b: Float) = ((ms - a) / (b - a)).coerceIn(0f, 1f)
private fun eio2(t: Float) = if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f).let { it * it * it } / 2f

private fun DrawScope.word(tm: TextMeasurer, text: String, style: TextStyle, at: Offset, alpha: Float) {
    if (alpha <= 0f) return
    val t = tm.measure(text, style)
    drawText(t, topLeft = at - Offset(t.size.width / 2f, t.size.height / 2f), alpha = alpha.coerceIn(0f, 1f))
}

fun DrawScope.skin2Splash(s: Skin, pal: Palette, ms: Float, tm: TextMeasurer) {
    val c = center
    val diag = hypot(size.width, size.height)
    when (s) {
        Skin.PRO -> {
            // name and a hexagonal aperture on graphite; a cyan scan line sweeps down and uncovers the camera
            val scan = eio2(sg(ms, 480f, 1080f))
            val y = size.height * scan
            drawRect(Color(0xFF07080A), Offset(0f, y), Size(size.width, size.height - y + 1f))
            if (scan in 0.001f..0.999f) {
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, pal.lcdInk.copy(alpha = 0.5f)), y - 60f, y), Offset(0f, y - 60f), Size(size.width, 60f))
                drawLine(pal.lcdInk, Offset(0f, y), Offset(size.width, y), 3f)
            }
            val a = sg(ms, 0f, 220f) * (1f - sg(ms, 420f, 560f))
            if (a > 0f) {
                val turn = sg(ms, 0f, 520f) * 60f
                val hr = size.minDimension * 0.12f
                rotate(turn, c - Offset(0f, hr * 0.9f)) {
                    val hc = c - Offset(0f, hr * 0.9f)
                    val path = Path()
                    for (k in 0..5) {
                        val an = Math.toRadians(k * 60.0 + 30)
                        val pt = hc + Offset((hr * cos(an)).toFloat(), (hr * sin(an)).toFloat())
                        if (k == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
                    }
                    path.close()
                    drawPath(path, pal.accent, alpha = a, style = Stroke(5f))
                }
                word(tm, "RealCam PRO", TextStyle(color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp),
                    c + Offset(0f, hr * 0.7f), a)
            }
        }
        Skin.GALAXY_CLASSIC -> {
            // a four-point sparkle twinkles, the name glows blue, then everything fades onto the camera
            val fade = 1f - sg(ms, 900f, 1280f)
            drawRect(Color.Black, alpha = fade)
            val tw = sg(ms, 0f, 500f)
            val pulse = (sin(ms / 70f) * 0.5f + 0.5f)
            val sr = size.minDimension * (0.05f + 0.07f * tw) * (0.8f + 0.2f * pulse)
            val sc = c - Offset(0f, size.minDimension * 0.12f)
            val star = Path().apply {
                moveTo(sc.x, sc.y - sr); quadraticTo(sc.x, sc.y, sc.x + sr, sc.y); quadraticTo(sc.x, sc.y, sc.x, sc.y + sr)
                quadraticTo(sc.x, sc.y, sc.x - sr, sc.y); quadraticTo(sc.x, sc.y, sc.x, sc.y - sr); close()
            }
            drawCircle(Brush.radialGradient(listOf(pal.accent.copy(alpha = 0.6f), Color.Transparent), sc, sr * 2.4f), sr * 2.4f, sc, alpha = fade * tw)
            drawPath(star, Color.White, alpha = fade * tw)
            val nameA = sg(ms, 380f, 640f) * fade
            word(tm, "RealCam", TextStyle(color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Light, letterSpacing = 4.sp,
                shadow = androidx.compose.ui.graphics.Shadow(pal.accent, Offset.Zero, 24f)), c + Offset(0f, size.minDimension * 0.08f), nameA)
        }
        Skin.BANANA_CLASSIC -> {
            // six metal iris blades close over the screen, then open like the old camera shutter
            val open = eio2(sg(ms, 380f, 980f))
            val hole = diag * 0.55f * open
            val blades = 6
            for (k in 0 until blades) {
                val base = k * 360f / blades + open * 40f
                rotate(base, c) {
                    val path = Path().apply {
                        moveTo(c.x + hole * 0.5f, c.y - diag)
                        lineTo(c.x + diag, c.y - diag)
                        lineTo(c.x + diag, c.y + diag * 0.2f)
                        lineTo(c.x + hole * 0.5f + hole * 0.0f, c.y + hole * 0.866f)
                        close()
                    }
                    drawPath(path, Brush.linearGradient(listOf(Color(0xFF9EA3AA), Color(0xFF4A4E54), Color(0xFF2B2E33)), c, c + Offset(diag * 0.4f, -diag * 0.3f)))
                    drawPath(path, Color.Black.copy(alpha = 0.5f), style = Stroke(2f))
                }
            }
            if (open == 0f) drawCircle(Color.Black.copy(alpha = 0.4f), 6f, c)
        }
        Skin.PRISM -> {
            // a pentaprism outline; a ray of light passes through it and the view opens from the centre
            val open = eio2(sg(ms, 640f, 1180f))
            val rr = diag * 0.55f * open
            val p = Path().apply { fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd; addRect(Rect(Offset.Zero, size)); addOval(Rect(c, rr)) }
            drawPath(p, pal.plate)
            val a = 1f - open
            if (a > 0f) {
                val w = size.minDimension * 0.34f
                val top = c - Offset(0f, w * 0.55f)
                val prism = Path().apply {
                    moveTo(top.x, top.y); lineTo(top.x + w * 0.5f, top.y + w * 0.4f); lineTo(top.x + w * 0.38f, top.y + w); lineTo(top.x - w * 0.38f, top.y + w)
                    lineTo(top.x - w * 0.5f, top.y + w * 0.4f); close()
                }
                drawPath(prism, Color(0xFFEDE2D0), alpha = a, style = Stroke(4f))
                val ray = sg(ms, 120f, 620f)
                val y = top.y + w * 0.7f
                val x0 = 0f; val x1 = size.width * ray
                drawLine(pal.accent.copy(alpha = 0.9f * a), Offset(x0, y), Offset(minOf(x1, c.x), y), 4f)
                if (x1 > c.x) drawLine(pal.accent.copy(alpha = 0.9f * a), Offset(c.x, y), Offset(c.x, y - (x1 - c.x)), 4f)
                word(tm, "RealCam", TextStyle(color = Color(0xFFEDE2D0), fontSize = 20.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, letterSpacing = 3.sp),
                    c + Offset(0f, w * 0.75f), a * sg(ms, 100f, 400f))
            }
        }
        Skin.TILE -> {
            // five dots run round a ring on the desktop colour, then the window fades in
            val fade = 1f - sg(ms, 950f, 1280f)
            drawRect(pal.sheet, alpha = fade)
            val r = 26.dp.toPx()
            for (k in 0 until 5) {
                val t = ((ms - k * 80f) / 900f).coerceAtLeast(0f)
                // slow at the bottom, fast at the top, like the desktop spinner
                val ang = (t * 360f + 120f * sin(t * Math.PI.toFloat() * 2f)) - 90f
                val rad = Math.toRadians(ang.toDouble())
                drawCircle(pal.accent, 3.dp.toPx(), c + Offset((r * cos(rad)).toFloat(), (r * sin(rad)).toFloat()), alpha = fade * sg(ms, k * 80f, k * 80f + 120f))
            }
            word(tm, "RealCam", TextStyle(color = pal.ink, fontSize = 18.sp), c + Offset(0f, r + 34.dp.toPx()), fade * sg(ms, 200f, 450f))
        }
        Skin.TERMINAL -> {
            // aubergine boot screen: the name, five dots lighting orange one by one, then a fade to the camera
            val fade = 1f - sg(ms, 1050f, 1380f)
            drawRect(Color(0xFF2C001E), alpha = fade)
            word(tm, "RealCam", TextStyle(color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Light, letterSpacing = 1.sp), c - Offset(0f, 30f), fade * sg(ms, 0f, 260f))
            for (k in 0 until 5) {
                val lit = ms > 220f + k * 150f
                drawCircle(if (lit) pal.accent else Color.White.copy(alpha = 0.35f), 4.dp.toPx(), c + Offset((k - 2) * 18.dp.toPx(), 22.dp.toPx()), alpha = fade)
            }
        }
        else -> Unit
    }
}

// ------------------------------------------------------------------ settings preview

/** Thumbnail top strip for the REALCAM and PC families. */
internal fun DrawScope.thumb2Top(s: Skin, pal: Palette, top: Float) {
    val w = size.width
    when (s) {
        Skin.PRO -> {
            drawRect(pal.accent, Offset(w * 0.06f, top * 0.3f), Size(w * 0.12f, top * 0.4f))
            for (i in 0..2) drawLine(pal.lcdInk, Offset(w * (0.26f + i * 0.2f), top * 0.5f), Offset(w * (0.38f + i * 0.2f), top * 0.5f), 1.5f)
        }
        Skin.STANDARD -> drawRoundRect(pal.chip, Offset(w * 0.25f, top * 0.25f), Size(w * 0.5f, top * 0.5f), CornerRadius(top * 0.25f))
        Skin.TILE -> {
            drawRect(pal.plate, size = Size(w, top))
            drawRect(pal.accent, Offset(w * 0.05f, top * 0.3f), Size(top * 0.4f, top * 0.4f))
            for (i in 0..2) drawRect(pal.ink.copy(alpha = 0.7f), Offset(w * (0.62f + i * 0.12f), top * 0.45f), Size(w * 0.06f, 1.5f))
        }
        Skin.TERMINAL -> {
            drawRect(Color(0xFF111111), size = Size(w, top))
            drawLine(Color.White, Offset(w * 0.42f, top * 0.5f), Offset(w * 0.58f, top * 0.5f), 1.5f)
        }
        else -> Unit
    }
}
