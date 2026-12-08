package dev.procam.ui


import dev.procam.tx
import dev.procam.txf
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
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MoreHoriz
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
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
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
import dev.procam.camera.FocusMode
import dev.procam.camera.LensCaps
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/*
 * Third set of skins: RealCam 심플, 미디엄, 스냅, 옐로, 패널, 메탈, 하프.
 */


// ------------------------------------------------------------------ top bars

@Composable
internal fun Skin3TopBar(skin: Skin, vm: CameraViewModel, rot: Float, quickOpen: Boolean, onSettings: () -> Unit, onQuick: () -> Unit, onFilter: () -> Unit) {
    when (skin) {
        Skin.SIMPLE -> SimpleTop(vm, rot, quickOpen, onSettings, onQuick)
        Skin.MEDIUM -> MediumTop(vm, rot, quickOpen, onSettings, onQuick)
        Skin.SNAP -> SnapTop(vm, rot, quickOpen, onSettings, onQuick)
        Skin.YELLOW -> YellowTop(vm, quickOpen, onSettings, onQuick)
        Skin.PANEL -> PanelTop(vm, rot, quickOpen, onSettings, onQuick)
        Skin.METAL -> MetalTop(vm, rot, quickOpen, onSettings, onQuick)
        Skin.HALF -> HalfTop(vm, rot, quickOpen, onSettings, onQuick, onFilter)
        else -> Unit
    }
}

/** Only flash, a small "more" and settings. */
@Composable
private fun SimpleTop(vm: CameraViewModel, rot: Float, quickOpen: Boolean, onSettings: () -> Unit, onQuick: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (vm.lens?.hasFlash == true || vm.screenFlashAvailable)
            SkinIcon(flashIcon(vm.manual.flash), rot, tx("플래시"), tint = if (vm.manual.flash != FlashMode.OFF) Accent else Ink) { vm.cycleFlash() }
        Spacer(Modifier.weight(1f))
        SkinIcon(Icons.Filled.MoreHoriz, rot, tx("빠른 설정"), tint = if (quickOpen) Accent else Ink, onClick = onQuick)
        UpdateDot(inset = 7.dp) { SkinIcon(Icons.Outlined.Settings, rot, tx("설정"), onClick = onSettings) }
    }
}

/** Medium format: one quiet grey line — mode, exposure, battery — then MENU and the tile-menu key. */
@Composable
private fun MediumTop(vm: CameraViewModel, rot: Float, quickOpen: Boolean, onSettings: () -> Unit, onQuick: () -> Unit) {
    val p = Themes.p
    val e = expRead(vm)
    val bat = rememberBattery()
    Row(Modifier.fillMaxWidth().height(46.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        ModeGlyph(vm.mode, p.ink, 13.sp, fontWeight = FontWeight.Light)
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(e.shutter, e.f, e.iso, e.ev).forEach {
                Text(it, color = p.dim, fontSize = 13.sp, fontWeight = FontWeight.Light, maxLines = 1, modifier = Modifier.padding(end = 14.dp))
            }
        }
        BatteryGlyph(bat, p.dim)
        Spacer(Modifier.width(8.dp))
        SkinIcon(Icons.Filled.GridView, rot, tx("빠른 설정"), tint = if (quickOpen) p.accent else p.ink, size = 36.dp, onClick = onQuick)
        UpdateDot { TextKey("MENU", onSettings, color = p.ink, weight = FontWeight.Light, size = 12, tag = "skinMenu") }
    }
}

/** Street compact: mode box, snap-focus distance you tap through, battery, ADJ and the gear. */
@Composable
private fun SnapTop(vm: CameraViewModel, rot: Float, quickOpen: Boolean, onSettings: () -> Unit, onQuick: () -> Unit) {
    val p = Themes.p
    val bat = rememberBattery()
    Row(Modifier.fillMaxWidth().height(46.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        ModeGlyph(vm.mode, Color.Black, 13.sp, Modifier.background(Color.White).padding(horizontal = 5.dp, vertical = 1.dp), FontWeight.Black)
        Spacer(Modifier.width(10.dp))
        SnapFocusKey(vm)
        Spacer(Modifier.weight(1f))
        BatteryGlyph(bat, Ink)
        Spacer(Modifier.width(8.dp))
        TextKey("ADJ", onQuick, color = if (quickOpen) p.onAccent else p.accent, bg = if (quickOpen) p.accent else Color.Transparent,
            border = p.accent, size = 11, tag = "skinQuick")
        UpdateDot(inset = 5.dp) { SkinIcon(Icons.Outlined.Settings, rot, tx("설정"), size = 36.dp, onClick = onSettings) }
    }
}

private val SNAP_DIST = listOf(0f, 1f, 1.5f, 2f, 2.5f, 5f, -1f)   // 0 = off (AF), -1 = ∞

/** Snap focus: a fixed focus distance for street shooting (AF ↔ 1 m … ∞). Works in every mode. */
@Composable
private fun SnapFocusKey(vm: CameraViewModel) {
    val p = Themes.p
    val m = vm.manual
    val cur = if (m.focus != FocusMode.MANUAL) 0f else if (m.focusDiopters <= 0.01f) -1f else 1f / m.focusDiopters
    val idx = SNAP_DIST.indices.minByOrNull { abs(SNAP_DIST[it] - cur) } ?: 0
    val label = when (val d = SNAP_DIST[idx]) { 0f -> "SNAP AF"; -1f -> "SNAP ∞"; else -> "SNAP ${if (d % 1f == 0f) d.toInt().toString() else d.toString()}m" }
    val canMf = (vm.lens?.minFocusDiopters ?: 0f) > 0f
    Text(
        label, color = if (idx != 0) p.accent else Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(3.dp)).border(1.dp, Ink.copy(alpha = 0.4f), RoundedCornerShape(3.dp))
            .clickable(enabled = canMf) {
                val n = SNAP_DIST[(idx + 1) % SNAP_DIST.size]
                vm.updateManual(
                    when (n) {
                        0f -> m.copy(focus = FocusMode.CONTINUOUS)
                        -1f -> m.copy(focus = FocusMode.MANUAL, focusDiopters = 0f)
                        else -> m.copy(focus = FocusMode.MANUAL, focusDiopters = (1f / n).coerceAtMost(vm.lens?.minFocusDiopters ?: 0f))
                    },
                )
            }.semantics { role = Role.Button; contentDescription = txf("스냅 초점 · {0}", label) }.testTag("snapFocus")
            .padding(horizontal = 7.dp, vertical = 3.dp),
    )
}

/** Mirrorless info line: mode, size, flash … battery, the round i key and a yellow MENU. */
@Composable
private fun YellowTop(vm: CameraViewModel, quickOpen: Boolean, onSettings: () -> Unit, onQuick: () -> Unit) {
    val p = Themes.p
    val bat = rememberBattery()
    Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        ModeGlyph(vm.mode, Color.White, 14.sp, Modifier.border(1.5.dp, Color.White, RoundedCornerShape(3.dp)).padding(horizontal = 6.dp, vertical = 1.dp), FontWeight.Black)
        Text("  " + photoSummary(vm), color = Ink, fontSize = 12.sp, maxLines = 1, modifier = Modifier.weight(1f))
        if (vm.lens?.hasFlash == true || vm.screenFlashAvailable)
            Icon(flashIcon(vm.manual.flash), tx("플래시"), tint = if (vm.manual.flash != FlashMode.OFF) p.accent else Ink,
                modifier = Modifier.padding(end = 8.dp).size(20.dp).clickable { vm.cycleFlash() })
        BatteryGlyph(bat, Ink)
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier.size(32.dp).clip(CircleShape).background(if (quickOpen) p.accent else Color(0xFF2A2A2A)).border(1.dp, Color(0xFF555555), CircleShape)
                .clickable(onClick = onQuick).testTag("skinQuick").semantics { contentDescription = tx("빠른 설정 (i 메뉴)") },
            contentAlignment = Alignment.Center,
        ) { Text("i", color = if (quickOpen) p.onAccent else Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif) }
        Spacer(Modifier.width(6.dp))
        UpdateDot { TextKey("MENU", onSettings, color = p.accent, border = p.accent.copy(alpha = 0.6f), size = 11, tag = "skinMenu") }
    }
}

/** Mirrorless with the control panel: blue mode badge, the exposure values, battery, OK (panel) and settings. */
@Composable
private fun PanelTop(vm: CameraViewModel, rot: Float, quickOpen: Boolean, onSettings: () -> Unit, onQuick: () -> Unit) {
    val p = Themes.p
    val e = expRead(vm)
    val bat = rememberBattery()
    Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        ModeGlyph(vm.mode, Color.White, 13.sp, Modifier.clip(RoundedCornerShape(3.dp)).background(p.accent).padding(horizontal = 6.dp, vertical = 2.dp), FontWeight.Black)
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(e.shutter, e.f, e.iso, e.ev).forEach {
                Text(it, color = p.lcdInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(end = 10.dp))
            }
        }
        BatteryGlyph(bat, Ink)
        Spacer(Modifier.width(6.dp))
        TextKey("OK", onQuick, color = if (quickOpen) Color.White else Ink, bg = if (quickOpen) p.accent else Color(0xFF1B2028),
            border = Color(0xFF3A424E), size = 11, tag = "skinQuick")
        UpdateDot(inset = 5.dp) { SkinIcon(Icons.Outlined.Settings, rot, tx("설정"), size = 36.dp, onClick = onSettings) }
    }
}

/** Mechanical SLR top plate: shutter-speed dial, meter LEDs, frame counter, Q and settings on satin chrome. */
@Composable
private fun MetalTop(vm: CameraViewModel, rot: Float, quickOpen: Boolean, onSettings: () -> Unit, onQuick: () -> Unit) {
    val p = Themes.p
    val lens = vm.lens
    val m = vm.manual
    val shutterFree = vm.mode.isPro && vm.exposureProgram != CaptureMode.PROGRAM && vm.exposureProgram != CaptureMode.APERTURE && lens?.manualSensor == true
    Row(
        Modifier.fillMaxWidth().height(70.dp)
            .background(Brush.verticalGradient(if (Themes.dark) listOf(Color(0xFF3A3A3A), Color(0xFF151515)) else listOf(Color(0xFFF4F4F1), Color(0xFFBDBDB8), Color(0xFF9E9E99))))
            .drawBehind {
                // brushed lines
                var y = 0f
                while (y < size.height) { drawLine(Color.White.copy(alpha = 0.06f), Offset(0f, y), Offset(size.width, y), 1f); y += 3f }
                drawLine(Color.Black.copy(alpha = 0.4f), Offset(0f, size.height - 1f), Offset(size.width, size.height - 1f), 2f)
            }.padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val sStops = lens?.exposureRange?.let { r -> SHUTTER_STOPS.filter { it in r.lower..r.upper }.sorted() }.orEmpty()
        val sIdx = if (m.shutterAuto || !shutterFree) -1 else sStops.indices.minByOrNull { abs(sStops[it] - m.exposureNs) } ?: -1
        TopDial("SHUTTER", if (sIdx < 0) "A" else LensCaps.fmtShutter(sStops[sIdx]), enabled = shutterFree && sStops.isNotEmpty(), weight = 1.2f,
            onLocked = { vm.toast(tx("셔터 다이얼은 Tv · M · 프로 모드에서 돌립니다")) }) { d ->
            val n = (sIdx + d).coerceIn(-1, sStops.size - 1)
            if (n < 0) vm.updateManual(vm.manual.copy(shutterAuto = true))
            else vm.updateManual(vm.manual.copy(shutterAuto = false, exposureNs = sStops[n]))
        }
        MeterLeds(vm, Modifier.padding(horizontal = 6.dp))
        // frame counter window
        Box(Modifier.size(36.dp).clip(CircleShape).background(Color(0xFF111111)).padding(3.dp).clip(CircleShape).background(Color(0xFF2A2A2A)),
            contentAlignment = Alignment.Center) {
            Text("${if (vm.filmOn) vm.filmCounter else vm.shutterTick % 40}", color = Color(0xFFF2F2EF), fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.rotate(rot))
        }
        Spacer(Modifier.width(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            TextKey("Q", onQuick, color = if (quickOpen) p.onAccent else Color(0xFF1A1A1A), bg = if (quickOpen) p.accent else Color(0xFFE6E6E2),
                border = Color(0xFF555555), size = 11, tag = "skinQuick")
            Box(Modifier.updateDot().size(28.dp).clip(CircleShape).background(Color(0xFF1A1A1A)).clickable(onClick = onSettings).semantics { contentDescription = tx("설정") },
                contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Settings, null, tint = Color(0xFFE6E6E2), modifier = Modifier.size(16.dp).rotate(rot)) }
        }
    }
}

/** Match-needle style meter in three red LEDs: + (over), ● (right), − (under) from the exposure compensation and the live picture. */
@Composable
private fun MeterLeds(vm: CameraViewModel, modifier: Modifier = Modifier) {
    val luma = vm.histogram?.let { dev.procam.camera.NightMath.meanLuma(it.luma) } ?: 0.45f
    val off = (luma - 0.45f) * 6f + vm.evValue * 0.5f
    val lit = when { off > 0.5f -> 0; off < -0.5f -> 2; else -> 1 }
    Row(modifier.clip(RoundedCornerShape(4.dp)).background(Color(0xFF0E0E0E)).padding(horizontal = 6.dp, vertical = 4.dp)
        .semantics { contentDescription = tx("노출계 ") + listOf(tx("과다"), tx("적정"), tx("부족"))[lit] },
        horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf("−" to 2, "●" to 1, "+" to 0).forEach { (s, i) ->
            Text(s, color = if (i == lit) Color(0xFFFF4B3E) else Color(0xFF4A1A16), fontSize = if (i == 1) 9.sp else 14.sp, fontWeight = FontWeight.Black)
        }
    }
}

/** Half-frame camera: selenium meter honeycomb, frame counter to 72, the manual (quick) key, flash, film, settings. */
@Composable
private fun HalfTop(vm: CameraViewModel, rot: Float, quickOpen: Boolean, onSettings: () -> Unit, onQuick: () -> Unit, onFilter: () -> Unit) {
    val p = Themes.p
    Row(
        Modifier.fillMaxWidth().height(66.dp).background(p.plate).drawBehind {
            drawLine(Color(0xFFC8C3BA), Offset(0f, size.height - 1.5f), Offset(size.width, size.height - 1.5f), 3f)
        }.padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // selenium cell window
        Canvas(Modifier.size(width = 62.dp, height = 42.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF1A1816))) {
            val r = 4.dp.toPx()
            val dx = r * 1.73f
            var row = 0
            var y = r
            while (y < size.height + r) {
                var x = if (row % 2 == 0) r else r + dx / 2
                while (x < size.width + r) {
                    val hex = Path()
                    for (k in 0..5) {
                        val a = Math.toRadians(60.0 * k + 30)
                        val pt = Offset(x + r * cos(a).toFloat(), y + r * sin(a).toFloat())
                        if (k == 0) hex.moveTo(pt.x, pt.y) else hex.lineTo(pt.x, pt.y)
                    }
                    hex.close()
                    drawPath(hex, Brush.radialGradient(listOf(Color(0xFF8C8F96), Color(0xFF3C3E44)), Offset(x, y - r * 0.4f), r * 1.2f))
                    x += dx
                }
                y += r * 1.5f; row++
            }
        }
        Spacer(Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(width = 10.dp, height = 6.dp).drawBehind {
                drawPath(Path().apply { moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width / 2, size.height); close() }, p.accent)
            })
            Box(Modifier.size(40.dp).clip(CircleShape).background(Color(0xFF111111)).padding(4.dp).clip(CircleShape).background(Color(0xFFEDEAE3)),
                contentAlignment = Alignment.Center) {
                Text("${if (vm.filmOn) vm.filmCounter else vm.shutterTick % 72}", color = Color(0xFF2A2622), fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, modifier = Modifier.rotate(rot))
            }
        }
        Spacer(Modifier.weight(1f))
        TextKey(tx("설명서"), onQuick, color = Color(0xFF2A2622), bg = if (quickOpen) p.accent else Color(0xFFEDEAE3), size = 12, tag = "skinQuick")
        Spacer(Modifier.width(6.dp))
        if (vm.lens?.hasFlash == true || vm.screenFlashAvailable) {
            SkinIcon(flashIcon(vm.manual.flash), rot, tx("플래시"), tint = if (vm.manual.flash != FlashMode.OFF) p.accent else Color(0xFFEDEAE3), size = 34.dp) { vm.cycleFlash() }
        }
        UpdateDot(inset = 4.dp) { SkinIcon(Icons.Outlined.Settings, rot, tx("설정"), tint = Color(0xFFEDEAE3), size = 34.dp, onClick = onSettings) }
        @Suppress("UNUSED_VARIABLE") val f = onFilter
    }
}

// ------------------------------------------------------------------ zoom

@Composable
internal fun Skin3Zoom(skin: Skin, vm: CameraViewModel, onLensPicker: () -> Unit) {
    when (skin) {
        Skin.SIMPLE -> ZoomRow(vm, ZoomStyle.PILL, onLensPicker)
        Skin.MEDIUM, Skin.PANEL -> ZoomRow(vm, ZoomStyle.MM, onLensPicker)
        Skin.SNAP -> SnapCrops(vm, onLensPicker)
        Skin.YELLOW -> Column { ExposureLine(vm); ZoomRow(vm, ZoomStyle.MM, onLensPicker) }
        Skin.METAL, Skin.HALF -> ZoomRow(vm, ZoomStyle.RING, onLensPicker)
        else -> Unit
    }
}

/** Street compact crop keys: 28 · 35 · 50 mm (equivalent), plus the lens picker on the current focal length. */
@Composable
private fun SnapCrops(vm: CameraViewModel, onLensPicker: () -> Unit) {
    val p = Themes.p
    val curMm = vm.mmOf(vm.currentRelativeZoom)
    Row(Modifier.fillMaxWidth().height(52.dp).testTag("zoomBar"), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        listOf(28, 35, 50).forEach { mm ->
            val rel = vm.relOfMm(mm).coerceIn(vm.zoomLimits())
            val sel = abs(curMm - mm) <= 1
            Text("${mm}mm", color = if (sel) p.onAccent else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                modifier = Modifier.padding(horizontal = 4.dp).clip(RoundedCornerShape(3.dp)).background(if (sel) p.accent else Color.Black.copy(alpha = 0.55f))
                    .clickable { vm.zoomTo(rel, settle = true) }.padding(horizontal = 12.dp, vertical = 7.dp))
        }
        Text("${curMm}mm", color = Color.White, fontSize = 12.sp, maxLines = 1,
            modifier = Modifier.padding(start = 10.dp).clip(RoundedCornerShape(3.dp)).border(1.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(3.dp))
                .clickable(onClick = onLensPicker).semantics { role = Role.Button; contentDescription = tx("렌즈 선택") }.testTag("lensButton")
                .padding(horizontal = 10.dp, vertical = 6.dp))
    }
}

/** Exposure values along the bottom of the picture, the current mode's controlled value in the accent colour. */
@Composable
private fun ExposureLine(vm: CameraViewModel) {
    val e = expRead(vm)
    val p = Themes.p
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp).testTag("readout"), horizontalArrangement = Arrangement.SpaceBetween) {
        val st = TextStyle(color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, shadow = androidx.compose.ui.graphics.Shadow(Color.Black, Offset(0f, 1f), 4f))
        Text(e.shutter, style = st.copy(color = if (vm.exposureProgram == CaptureMode.SHUTTER || vm.exposureProgram == CaptureMode.MANUAL) p.accent else Color.White))
        Text(e.f, style = st.copy(color = if (vm.exposureProgram == CaptureMode.APERTURE) p.accent else Color.White))
        Text(e.ev, style = st); Text(e.iso, style = st)
    }
}

// ------------------------------------------------------------------ modes and bottom bars

/** RealCam 심플: three big words, the current one bold with a dot. */
@Composable
private fun SimpleModes(vm: CameraViewModel) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp).testTag("modeBar"), horizontalArrangement = Arrangement.spacedBy(26.dp, Alignment.CenterHorizontally)) {
        vm.modes.forEach { m ->
            val sel = vm.mode == m
            val ok = vm.modeAvailable(m) && !vm.recording
            Column(Modifier.clickable(enabled = ok) { vm.changeMode(m) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(m.label, color = if (sel) Ink else Ink.copy(alpha = if (ok) 0.5f else 0.2f), fontSize = 16.sp,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                Box(Modifier.padding(top = 4.dp).size(5.dp).clip(CircleShape).background(if (sel) Accent else Color.Transparent))
            }
        }
    }
}

/** Medium format: thin mode words, the current one with an orange rule above. */
@Composable
private fun MediumModes(vm: CameraViewModel) {
    val p = Themes.p
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp).testTag("modeBar"),
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
    ) {
        vm.modes.forEach { m ->
            val sel = vm.mode == m
            val ok = vm.modeAvailable(m) && !vm.recording
            Column(Modifier.clickable(enabled = ok) { vm.changeMode(m) }.padding(horizontal = 9.dp, vertical = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.padding(bottom = 4.dp).size(width = 20.dp, height = 2.dp).background(if (sel) p.accent else Color.Transparent))
                Text(m.label, color = if (sel) p.ink else p.dim.copy(alpha = if (ok) 1f else 0.4f), fontSize = 13.sp, fontWeight = FontWeight.Light, maxLines = 1, letterSpacing = 0.5.sp)
            }
        }
    }
}

@Composable
internal fun Skin3Bottom(skin: Skin, vm: CameraViewModel, rot: Float, dial: DialState, onQuick: () -> Unit) {
    @Composable
    fun row(g: GalleryLook, f: ShutterFace, fl: FlipLook, gs: Dp = 50.dp, fs: Dp = 50.dp, pad: Dp = 36.dp) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = pad, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
        ) { GalleryButton(vm, rot, g, gs); ShutterButton(vm, rot, f); FlipButton(vm, rot, fl, fs) }
    }
    when (skin) {
        Skin.SIMPLE -> { SimpleModes(vm); row(GalleryLook.CIRCLE, ShutterFace.RING, FlipLook.CIRCLE, gs = 52.dp, fs = 52.dp, pad = 32.dp) }
        Skin.MEDIUM -> { MediumModes(vm); row(GalleryLook.SQUARE, ShutterFace.DISC, FlipLook.SQUARE, gs = 46.dp, fs = 46.dp, pad = 34.dp) }
        Skin.SNAP -> { SkinModes(skin, vm, dial); row(GalleryLook.PLAY, ShutterFace.RUBBER, FlipLook.SQUARE, gs = 46.dp, fs = 46.dp) }
        Skin.YELLOW -> { SkinModes(skin, vm, dial); row(GalleryLook.PLAY, ShutterFace.RUBBER, FlipLook.SQUARE) }
        Skin.PANEL -> { SkinModes(skin, vm, dial); row(GalleryLook.PLAY, ShutterFace.SILVER, FlipLook.SQUARE) }
        Skin.METAL -> Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                GalleryButton(vm, rot, GalleryLook.SQUARE, 46.dp); FlipButton(vm, rot, FlipLook.WHEEL, 40.dp)
            }
            ShutterButton(vm, rot, ShutterFace.THREADED)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                ModeRoundDial(vm, 90.dp)
                DialCaption(vm)
            }
        }
        Skin.HALF -> { SkinModes(skin, vm, dial); row(GalleryLook.PRINT, ShutterFace.CHROME, FlipLook.WHEEL, gs = 52.dp, fs = 44.dp, pad = 30.dp) }
        else -> Unit
    }
}

// ------------------------------------------------------------------ viewfinder decorations

@Composable
internal fun Skin3Decor(skin: Skin) {
    val p = Themes.p
    when (skin) {
        Skin.MEDIUM -> Canvas(Modifier.fillMaxSize()) {
            // square (6×6) guide inside the frame, thin and grey
            val s = minOf(size.width, size.height) * 0.98f
            val tl = Offset((size.width - s) / 2, (size.height - s) / 2)
            drawRect(Color.White.copy(alpha = 0.28f), tl, Size(s, s), style = Stroke(1.dp.toPx()))
        }
        Skin.YELLOW -> Canvas(Modifier.fillMaxSize()) {
            // wide-area AF box in the middle
            val w = size.width * 0.34f; val h = size.height * 0.22f
            val l = 14.dp.toPx(); val sw = 2.dp.toPx()
            val col = Color.White.copy(alpha = 0.85f)
            val r = Rect(center - Offset(w / 2, h / 2), Size(w, h))
            listOf(r.topLeft to Offset(1f, 1f), r.topRight to Offset(-1f, 1f), r.bottomLeft to Offset(1f, -1f), r.bottomRight to Offset(-1f, -1f)).forEach { (o, d) ->
                drawLine(col, o, o + Offset(l * d.x, 0f), sw); drawLine(col, o, o + Offset(0f, l * d.y), sw)
            }
        }
        Skin.METAL -> Canvas(Modifier.fillMaxSize()) {
            // focusing screen: split-image circle with its horizontal split, microprism collar
            val r = size.minDimension * 0.08f
            drawCircle(Color.White.copy(alpha = 0.5f), r, center, style = Stroke(1.dp.toPx()))
            drawLine(Color.White.copy(alpha = 0.5f), center - Offset(r, 0f), center + Offset(r, 0f), 1.dp.toPx())
            drawCircle(Color.White.copy(alpha = 0.25f), r * 1.8f, center, style = Stroke(r * 0.5f))
            drawCircle(Color.White.copy(alpha = 0.3f), size.minDimension * 0.3f, center, style = Stroke(1.dp.toPx()))
        }
        Skin.HALF -> Canvas(Modifier.fillMaxSize()) {
            // bright-line frame with parallax marks
            val ix = size.width * 0.08f; val iy = size.height * 0.06f
            drawRoundRect(Color.White.copy(alpha = 0.6f), Offset(ix, iy), Size(size.width - 2 * ix, size.height - 2 * iy), CornerRadius(10.dp.toPx()), style = Stroke(1.5.dp.toPx()))
            drawLine(Color.White.copy(alpha = 0.6f), Offset(ix + 12.dp.toPx(), iy + 22.dp.toPx()), Offset(ix + 30.dp.toPx(), iy + 22.dp.toPx()), 1.5.dp.toPx())
            drawLine(Color.White.copy(alpha = 0.6f), Offset(size.width - ix - 30.dp.toPx(), iy + 22.dp.toPx()), Offset(size.width - ix - 12.dp.toPx(), iy + 22.dp.toPx()), 1.5.dp.toPx())
        }
        else -> Unit
    }
    @Suppress("UNUSED_VARIABLE") val unused = p
}

// ------------------------------------------------------------------ launch animations

fun skin3SplashMs(s: Skin): Int = when (s) {
    Skin.SIMPLE -> 750
    Skin.MEDIUM -> 1150
    Skin.SNAP -> 900
    Skin.YELLOW -> 1000
    Skin.PANEL -> 1200
    Skin.METAL -> 1200
    Skin.HALF -> 1300
    else -> 1000
}

private fun sg3(ms: Float, a: Float, b: Float) = ((ms - a) / (b - a)).coerceIn(0f, 1f)
private fun eio3(t: Float) = if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f).let { it * it * it } / 2f

private fun DrawScope.word3(tm: TextMeasurer, text: String, style: TextStyle, at: Offset, alpha: Float) {
    if (alpha <= 0f) return
    val t = tm.measure(text, style)
    drawText(t, topLeft = at - Offset(t.size.width / 2f, t.size.height / 2f), alpha = alpha.coerceIn(0f, 1f))
}

private fun DrawScope.veil3(color: Color, hole: Path.() -> Unit) {
    val p = Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(Offset.Zero, size)); hole() }
    drawPath(p, color)
}

fun DrawScope.skin3Splash(s: Skin, pal: Palette, ms: Float, tm: TextMeasurer) {
    val c = center
    val diag = hypot(size.width, size.height)
    when (s) {
        Skin.SIMPLE -> {
            // one dot, then a circle opens onto the camera
            val o = eio3(sg3(ms, 180f, 720f))
            veil3(pal.screen) { addOval(Rect(c, 6.dp.toPx() + diag * 0.55f * o)) }
            if (o < 0.05f) drawCircle(pal.ink, 6.dp.toPx(), c)
        }
        Skin.MEDIUM -> {
            // a square frame grows from the middle while leaf blades turn, then the square opens past the edges
            val grow = eio3(sg3(ms, 0f, 520f))
            val open = eio3(sg3(ms, 560f, 1120f))
            val s0 = size.minDimension * (0.12f + 0.4f * grow)
            val half = s0 / 2 + (diag / 2) * open
            veil3(Color(0xFF1B1C1E)) { addRect(Rect(c - Offset(half, half), Size(half * 2, half * 2))) }
            val a = 1f - open
            if (a > 0f) {
                drawRect(pal.accent.copy(alpha = a), c - Offset(s0 / 2, s0 / 2), Size(s0, s0), style = Stroke(2.dp.toPx()))
                for (k in 0 until 5) rotate(k * 72f + grow * 90f, c) {
                    drawArc(Color.White.copy(alpha = 0.35f * a), 0f, 60f, false, c - Offset(s0 * 0.3f, s0 * 0.3f), Size(s0 * 0.6f, s0 * 0.6f), style = Stroke(2.dp.toPx()))
                }
                word3(tm, "RealCam", TextStyle(color = Color(0xFFF2F2F2), fontSize = 16.sp, fontWeight = FontWeight.Light, letterSpacing = 6.sp),
                    c + Offset(0f, s0 / 2 + 28.dp.toPx()), a * sg3(ms, 120f, 420f))
            }
        }
        Skin.SNAP -> {
            // a green AF bracket blinks twice, locks, then a quick cut to the camera
            val cut = sg3(ms, 700f, 860f)
            drawRect(Color.Black, alpha = 1f - cut)
            val lock = ms > 480f
            val vis = if (lock) 1f else if (((ms / 120f).toInt() % 2) == 0) 1f else 0.2f
            val w = size.minDimension * (if (lock) 0.18f else 0.24f)
            val l = 14.dp.toPx(); val sw = 3.dp.toPx()
            val col = (if (lock) pal.accent else Color.White).copy(alpha = vis * (1f - cut))
            val r = Rect(c - Offset(w / 2, w / 2), Size(w, w))
            listOf(r.topLeft to Offset(1f, 1f), r.topRight to Offset(-1f, 1f), r.bottomLeft to Offset(1f, -1f), r.bottomRight to Offset(-1f, -1f)).forEach { (o, d) ->
                drawLine(col, o, o + Offset(l * d.x, 0f), sw); drawLine(col, o, o + Offset(0f, l * d.y), sw)
            }
        }
        Skin.YELLOW -> {
            // a yellow band sweeps across on the diagonal and wipes the black away behind it
            val t = eio3(sg3(ms, 150f, 950f))
            val span = size.width + size.height
            val x = -size.height + span * t
            val wipe = Path().apply { moveTo(x, 0f); lineTo(size.width + size.height, 0f); lineTo(size.width + size.height, size.height); lineTo(x + size.height, size.height); close() }
            drawPath(wipe, Color.Black)
            val band = 26.dp.toPx()
            val b = Path().apply { moveTo(x - band, 0f); lineTo(x, 0f); lineTo(x + size.height, size.height); lineTo(x + size.height - band, size.height); close() }
            drawPath(b, pal.accent, alpha = 1f - sg3(ms, 850f, 1000f))
            word3(tm, "RealCam", TextStyle(color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp), c, 1f - sg3(ms, 300f, 500f))
        }
        Skin.PANEL -> {
            // the name, shaken by the dust-reduction wobble, then a fade
            val fade = 1f - sg3(ms, 850f, 1200f)
            drawRect(Color(0xFF050608), alpha = fade)
            val shake = if (ms in 250f..650f) sin(ms / 9f) * 3.dp.toPx() * (1f - (ms - 250f) / 400f) else 0f
            word3(tm, "RealCam", TextStyle(color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Light, letterSpacing = 5.sp),
                c + Offset(shake, 0f), fade * sg3(ms, 0f, 240f))
            drawLine(pal.accent, c + Offset(-40.dp.toPx(), 22.dp.toPx()), c + Offset(40.dp.toPx(), 22.dp.toPx()), 2.dp.toPx(), alpha = fade * sg3(ms, 150f, 400f))
        }
        Skin.METAL -> {
            // meter LEDs blink + ● −, then a horizontal-travel curtain uncovers the picture from left to right
            val travel = eio3(sg3(ms, 640f, 1160f))
            val x = size.width * travel
            drawRect(Color(0xFF151515), Offset(x, 0f), Size(size.width - x + 1f, size.height))
            var sx = x + 4f
            while (sx < size.width) { drawLine(Color.White.copy(alpha = 0.07f), Offset(sx, 0f), Offset(sx, size.height), 2f); sx += 30.dp.toPx() }
            if (travel < 0.02f) {
                val lit = ((ms / 160f).toInt()) % 3
                listOf("+", "●", "−").forEachIndexed { i, t ->
                    word3(tm, t, TextStyle(color = if (i == lit) Color(0xFFFF4B3E) else Color(0xFF4A1A16), fontSize = 26.sp, fontWeight = FontWeight.Black),
                        c + Offset(0f, (i - 1) * 34.dp.toPx()), 1f)
                }
            }
        }
        Skin.HALF -> {
            // two upright half frames on a strip of film; the counter clicks, then the right one opens to the screen
            val open = eio3(sg3(ms, 700f, 1280f))
            val fh = size.height * 0.42f
            val fw = fh * 0.72f
            val right = Rect(Offset(c.x + 6.dp.toPx(), c.y - fh / 2), Size(fw, fh))
            val grow = Rect(right.left - (right.left + 30f) * open, right.top - (right.top + 30f) * open,
                right.right + (size.width - right.right + 30f) * open, right.bottom + (size.height - right.bottom + 30f) * open)
            veil3(Color(0xFF171513)) { addRoundRect(RoundRect(grow, CornerRadius(8.dp.toPx()))) }
            val a = 1f - open
            if (a > 0f) {
                val left = Rect(Offset(c.x - 6.dp.toPx() - fw, c.y - fh / 2), Size(fw, fh))
                drawRoundRect(Color(0xFF3B3632), left.topLeft, left.size, CornerRadius(8.dp.toPx()), alpha = a)
                drawRoundRect(pal.accent, right.topLeft, right.size, CornerRadius(8.dp.toPx()), alpha = a, style = Stroke(3f))
                var y = c.y - fh / 2 - 22.dp.toPx()
                for (row in 0..1) {
                    var x = c.x - fw - 10.dp.toPx()
                    while (x < c.x + fw + 10.dp.toPx()) { drawRoundRect(Color(0xFFEDEAE3), Offset(x, y), Size(8.dp.toPx(), 10.dp.toPx()), CornerRadius(2f), alpha = a); x += 16.dp.toPx() }
                    y = c.y + fh / 2 + 12.dp.toPx()
                }
                word3(tm, if (ms < 420f) "0" else "1", TextStyle(color = Color(0xFFEDEAE3), fontSize = 22.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold),
                    Offset(c.x, c.y - fh / 2 - 52.dp.toPx()), a)
            }
        }
        else -> Unit
    }
}

// ------------------------------------------------------------------ shutter face and thumbnail

/** Medium format shutter: a flat grey disc with a thin orange ring. */
internal fun DrawScope.discFace(red: Boolean) {
    val p = Themes.p
    val r = size.minDimension / 2f
    drawCircle(Color(0xFF2A2B2E), r, center)
    drawCircle(p.accent, r - 2.dp.toPx(), center, style = Stroke(1.5.dp.toPx()))
    if (!red) drawCircle(Brush.verticalGradient(listOf(Color(0xFFE6E6E6), Color(0xFFBDBDBD)), center.y - r, center.y + r), r * 0.7f, center)
}

internal fun DrawScope.thumb3(s: Skin, pal: Palette, top: Float) {
    val w = size.width
    when (s) {
        Skin.SIMPLE -> drawCircle(pal.ink, 1.6f, Offset(w * 0.12f, top / 2))
        else -> Unit
    }
}
