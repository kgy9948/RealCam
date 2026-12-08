package dev.procam.ui


import dev.procam.tx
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
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.drawText
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.procam.CameraViewModel
import kotlin.math.abs

/*
 * Fourth set: 엑스퍼트 (German rangefinder / high-end compact inspired) and 엑스퍼트 라이트 (hybrid mirrorless inspired).
 * Only the look and the layout are borrowed from that kind of camera — no names, logos or artwork.
 */

// ------------------------------------------------------------------ top bars

/** Rangefinder high-end: red dot, mode, values in plain white type, FAV (favourites = quick menu) and MENU keys. */
@Composable
internal fun ExpertTop(vm: CameraViewModel, quickOpen: Boolean, onSettings: () -> Unit, onQuick: () -> Unit) {
    val e = expRead(vm)
    Row(Modifier.fillMaxWidth().height(50.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(11.dp).clip(CircleShape).background(Accent))
        Spacer(Modifier.width(10.dp))
        ModeGlyph(vm.mode, Ink, 15.sp, fontWeight = FontWeight.Normal)
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(start = 14.dp).testTag("readout")) {
            listOf(e.iso, e.shutter, e.f.replace("F", "f/"), e.ev).forEach {
                Text(it, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Normal, maxLines = 1, modifier = Modifier.padding(end = 13.dp))
            }
        }
        TextKey("FAV", onQuick, color = if (quickOpen) Themes.p.chipSelInk else Ink, bg = if (quickOpen) Themes.p.chipSel else Color.Transparent,
            border = Ink.copy(alpha = 0.45f), weight = FontWeight.Medium, size = 11, tag = "skinQuick")
        Spacer(Modifier.width(6.dp))
        UpdateDot { TextKey("MENU", onSettings, border = Ink.copy(alpha = 0.45f), weight = FontWeight.Medium, size = 11, tag = "skinMenu") }
    }
}

/** Hybrid mirrorless: mode in a box, values, Q.MENU key, settings. */
@Composable
internal fun ExpertLiteTop(vm: CameraViewModel, rot: Float, quickOpen: Boolean, onSettings: () -> Unit, onQuick: () -> Unit) {
    val e = expRead(vm)
    Row(Modifier.fillMaxWidth().height(50.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 34.dp, height = 26.dp).border(1.5.dp, Ink, RoundedCornerShape(3.dp)), contentAlignment = Alignment.Center) {
            ModeGlyph(vm.mode, Ink, 13.sp)
        }
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(start = 12.dp).testTag("readout"), verticalAlignment = Alignment.CenterVertically) {
            Text(e.shutter, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(end = 10.dp))
            Text(e.f, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(end = 10.dp))
            Text(e.ev, color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(end = 10.dp))
            Text(e.iso, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        TextKey("Q.MENU", onQuick, color = if (quickOpen) Color.White else Ink, bg = if (quickOpen) Accent else Color(0xFF2A2A2A),
            size = 11, tag = "skinQuick")
        Spacer(Modifier.width(4.dp))
        UpdateDot(inset = 6.dp) { SkinIcon(Icons.Outlined.Settings, rot, tx("설정"), size = 38.dp, onClick = onSettings) }
    }
}

// ------------------------------------------------------------------ zoom

/** Bright-line frames 28 · 35 · 50 · 75 (a crop of the main lens, as on a fixed-lens high-end compact) + the lens key. */
@Composable
internal fun BrightLineZoom(vm: CameraViewModel, onLensPicker: () -> Unit) {
    val base = vm.mmOf(1f).coerceAtLeast(1)
    val curMm = vm.mmOf(vm.currentRelativeZoom)
    Row(Modifier.fillMaxWidth().height(50.dp).testTag("zoomBar"), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        listOf(base, 35, 50, 75).filter { it >= base }.distinct().forEach { mm ->
            val rel = vm.relOfMm(mm).coerceIn(vm.zoomLimits())
            val sel = abs(curMm - mm) <= 1
            Column(
                Modifier.padding(horizontal = 3.dp).clickable { vm.zoomTo(rel, settle = true) }.padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("$mm", color = if (sel) Color.White else Color.White.copy(alpha = 0.6f), fontSize = 15.sp,
                    fontWeight = if (sel) FontWeight.Medium else FontWeight.Light, maxLines = 1)
                Box(Modifier.padding(top = 2.dp).size(4.dp).clip(CircleShape).background(if (sel) Accent else Color.Transparent))
            }
        }
        Text("${curMm}mm", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Light, maxLines = 1,
            modifier = Modifier.padding(start = 8.dp).clip(RoundedCornerShape(2.dp)).border(1.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(2.dp))
                .clickable(onClick = onLensPicker).semantics { role = Role.Button; contentDescription = tx("렌즈 선택") }.testTag("lensButton")
                .padding(horizontal = 10.dp, vertical = 6.dp))
    }
}

/**
 * Digital zoom on 엑스퍼트, as on a fixed-lens high-end compact: the picture keeps the lens's own view, a white
 * bright-line frame marks what the photo holds, the outside is dimmed and the focal length sits in the frame's corner.
 * [crop] is the shown photo aspect when it differs from the stream (1:1 inside a 4:3 picture).
 */
@Composable
internal fun ExpertZoomFrame(zoom: Float, mm: Int, crop: Float?) {
    val tm = androidx.compose.ui.text.rememberTextMeasurer()
    val label = tm.measure("${mm}mm", androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium,
        shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.7f), blurRadius = 4f)))
    Canvas(Modifier.fillMaxSize().testTag("frameZoom").semantics { contentDescription = tx("화각 프레임 ") + "${mm}mm" }) {
        var aw = size.width; var ah = size.height
        if (crop != null) { if (crop > aw / ah) ah = aw / crop else aw = ah * crop }
        val area = Rect(Offset((size.width - aw) / 2f, (size.height - ah) / 2f), Size(aw, ah))
        val f = dev.procam.camera.FrameZoom.fraction(zoom)
        val frame = Rect(area.center - Offset(aw * f / 2f, ah * f / 2f), Size(aw * f, ah * f))
        drawPath(Path().apply {
            fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
            addRect(area); addRect(frame)
        }, Color.Black.copy(alpha = 0.42f))
        val sw = 1.5.dp.toPx()
        drawRect(Color.White, frame.topLeft, frame.size, style = Stroke(sw))
        val pad = 6.dp.toPx()
        // the label goes inside the top-left corner, or above the frame when the frame is too small for it
        val inside = frame.width > label.size.width * 2.5f && frame.height > label.size.height * 3f
        val at = if (inside) frame.topLeft + Offset(pad, pad * 0.6f) else Offset(frame.left, frame.top - label.size.height - pad * 0.5f)
        drawText(label, topLeft = at)
    }
}

// ------------------------------------------------------------------ meter

/** Rangefinder light meter: red ▶ ● ◀ — ▶ under-exposed, ● about right, ◀ over-exposed. */
@Composable
internal fun RedMeter(vm: CameraViewModel, modifier: Modifier = Modifier) {
    val luma = vm.histogram?.let { dev.procam.camera.NightMath.meanLuma(it.luma) } ?: 0.45f
    val off = (luma - 0.45f) * 6f + vm.evValue * 0.5f
    val lit = when { off > 0.5f -> 2; off < -0.5f -> 0; else -> 1 }
    Row(
        modifier.padding(vertical = 4.dp).semantics { contentDescription = tx("노출계 ") + listOf(tx("부족"), tx("적정"), tx("과다"))[lit] },
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf("▶", "●", "◀").forEachIndexed { i, s ->
            Text(s, color = if (i == lit) Color(0xFFFF3B30) else Color(0xFF3A1210), fontSize = if (i == 1) 9.sp else 12.sp, fontWeight = FontWeight.Black)
        }
    }
}

// ------------------------------------------------------------------ bottom

@Composable
internal fun Skin4Bottom(skin: Skin, vm: CameraViewModel, rot: Float, dial: DialState) {
    @Composable
    fun row(g: GalleryLook, f: ShutterFace, fl: FlipLook, gs: androidx.compose.ui.unit.Dp, fs: androidx.compose.ui.unit.Dp, pad: androidx.compose.ui.unit.Dp) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = pad, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
        ) { GalleryButton(vm, rot, g, gs); ShutterButton(vm, rot, f); FlipButton(vm, rot, fl, fs) }
    }
    when (skin) {
        Skin.EXPERT -> {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { RedMeter(vm) }
            SkinModes(skin, vm, dial)
            row(GalleryLook.SQUARE, ShutterFace.MINIMAL, FlipLook.SQUARE, 44.dp, 44.dp, 40.dp)
        }
        Skin.EXPERT_LITE -> {
            SkinModes(skin, vm, dial)
            row(GalleryLook.PLAY, ShutterFace.RUBBER, FlipLook.SQUARE, 48.dp, 46.dp, 34.dp)
        }
        else -> Unit
    }
}

// ------------------------------------------------------------------ launch animations

internal fun skin4SplashMs(s: Skin): Int = when (s) {
    Skin.EXPERT -> 1000
    else -> 1050
}

/** EXPERT_LITE: the four frame-guide corners close in on a red tally, then spread to the screen edges as it fades. */
internal fun DrawScope.expertLiteSplash(ms: Float, accent: Color) {
    fun seg(a: Float, b: Float) = ((ms - a) / (b - a)).coerceIn(0f, 1f)
    fun eo(t: Float) = 1f - (1f - t) * (1f - t) * (1f - t)
    val inT = eo(seg(0f, 380f))
    val tally = seg(300f, 520f)
    val out = eo(seg(560f, 1050f))
    val c = center
    val fadeA = 1f - out
    // dark body behind, opening as a rectangle that grows from the guide
    val gw = size.width * (0.9f - 0.45f * inT + 0.55f * out)
    val gh = gw * 0.66f
    val hole = Rect(c - Offset(gw / 2, gh / 2), Size(gw, gh))
    val veil = Path().apply {
        fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
        addRect(Rect(Offset.Zero, size))
        if (out > 0f) addRect(Rect(c - Offset(gw / 2 * out * 3f, gh / 2 * out * 3f), Size(gw * out * 3f, gh * out * 3f)))
    }
    drawPath(veil, Color(0xFF0B0B0B))
    val l = size.minDimension * 0.07f
    val sw = 2.5.dp.toPx()
    val col = Color.White.copy(alpha = fadeA)
    listOf(hole.topLeft to Offset(1f, 1f), hole.topRight to Offset(-1f, 1f), hole.bottomLeft to Offset(1f, -1f), hole.bottomRight to Offset(-1f, -1f))
        .forEach { (o, d) -> drawLine(col, o, o + Offset(l * d.x, 0f), sw); drawLine(col, o, o + Offset(0f, l * d.y), sw) }
    // red record tally and level bars
    if (tally > 0f) {
        drawCircle(accent.copy(alpha = fadeA), 9.dp.toPx() * tally, c)
        val bw = 4.dp.toPx(); val gap = 3.dp.toPx()
        for (i in 0 until 8) {
            val lit = i < (tally * 8).toInt()
            drawRect((if (i >= 6) accent else Color.White).copy(alpha = (if (lit) 0.9f else 0.2f) * fadeA),
                Offset(c.x + 22.dp.toPx() + i * (bw + gap), c.y - 6.dp.toPx()), Size(bw, 12.dp.toPx()))
        }
    }
}

/** Theme-list miniature extras: EXPERT shows its red dot top-left, EXPERT_LITE its boxed mode. */
internal fun DrawScope.thumb4(s: Skin, top: Float) {
    when (s) {
        Skin.EXPERT -> drawCircle(Color(0xFFE3262E), top * 0.22f, Offset(size.width * 0.12f, top * 0.5f))
        Skin.EXPERT_LITE -> drawRect(Color.White, Offset(size.width * 0.06f, top * 0.22f), Size(size.width * 0.12f, top * 0.56f), style = Stroke(1.2f))
        else -> Unit
    }
}
