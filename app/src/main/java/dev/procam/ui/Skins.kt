package dev.procam.ui


import dev.procam.tx
import dev.procam.txf
import kotlinx.coroutines.launch
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.AutoAwesomeMotion
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.procam.CameraViewModel
import dev.procam.camera.Aspect
import dev.procam.camera.CaptureMode
import dev.procam.camera.FlashMode
import dev.procam.camera.LensCaps
import dev.procam.camera.PhotoFormat
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

// ------------------------------------------------------------------ what each skin uses

/** The quick menu also carries flash and filters (no top-bar buttons for them in this skin). */
val Skin.quickExtras: Boolean get() = this != Skin.STANDARD && this != Skin.GALAXY && this != Skin.SILHOUETTE && this != Skin.SIMPLE

/** Quick menu sits above the zoom control instead of under the top bar. */
val Skin.quickAtBottom: Boolean get() = this == Skin.BANANA || this == Skin.MIRAGE || this == Skin.EXPERT_LITE

/** The skin prints its own exposure readout (the small ISO / shutter tag on the picture is hidden). */
val Skin.ownReadout: Boolean get() = family == SkinFamily.CAMERA || this == Skin.CERAMIC || this == Skin.FIND || this == Skin.PRO || this == Skin.PRISM

/** Mode selector is the turning mode dial (with its description card). */
fun Skin.usesModeDial(expertSet: Boolean): Boolean = when (this) {
    Skin.MIRAGE, Skin.VERDICT, Skin.YELLOW, Skin.PANEL, Skin.EXPERT_LITE -> true
    Skin.STANDARD, Skin.GALAXY, Skin.BANANA, Skin.MODERN, Skin.GLASS, Skin.INSTANT -> expertSet
    else -> false
}

@Composable
fun SkinQuickPanel(skin: Skin, spec: QuickSpec, modifier: Modifier = Modifier) {
    Box(modifier) {
        when (skin) {
            Skin.STANDARD -> QuickListLayout(spec)
            Skin.GALAXY -> QuickAccordionLayout(spec)
            Skin.BANANA -> QuickControlRowLayout(spec)
            Skin.MODERN -> QuickSegmentedLayout(spec)
            Skin.MIRAGE -> QuickFnGridLayout(spec)
            Skin.VERDICT -> QuickQLayout(spec, Modifier.fillMaxSize())
            Skin.EXPERT -> QuickListLayout(spec)
            Skin.EXPERT_LITE -> QuickStripLayout(spec)
            Skin.SILHOUETTE -> QuickPaperLayout(spec)
            Skin.FIND -> QuickTileGridLayout(spec)
            Skin.CERAMIC -> QuickLcdLayout(spec)
            Skin.PRO -> QuickTileGridLayout(spec)
            Skin.GALAXY_CLASSIC, Skin.TERMINAL -> QuickListLayout(spec)
            Skin.BANANA_CLASSIC -> QuickSegmentedLayout(spec)
            Skin.PRISM -> QuickFnGridLayout(spec)
            Skin.TILE -> QuickAccordionLayout(spec)
            Skin.SIMPLE -> QuickListLayout(spec)
            Skin.MEDIUM, Skin.PANEL -> QuickTileGridLayout(spec)
            Skin.SNAP -> QuickStripLayout(spec)
            Skin.YELLOW -> QuickFnGridLayout(spec)
            Skin.METAL, Skin.HALF -> QuickPaperLayout(spec)
            Skin.INSTANT -> QuickBubbleLayout(spec)
            Skin.GLASS -> QuickGlassLayout(spec)
            Skin.MIRAGE_CLASSIC -> QuickTileGridLayout(spec)
            Skin.ATELIER -> QuickNotebookLayout(spec)
        }
    }
}

// ------------------------------------------------------------------ shared readouts

class ExpRead(val shutter: String, val f: String, val ev: String, val iso: String, val evValue: Float)

fun expRead(vm: CameraViewModel): ExpRead {
    val li = vm.liveInfo
    val m = vm.manual
    val pro = vm.mode.isPro
    val sh = if (pro && !m.shutterAuto) m.exposureNs else li.exposureNs
    val iso = if (pro && !m.isoAuto) m.iso else li.iso
    val f = if (m.aperture > 0f) m.aperture else li.aperture.takeIf { it > 0f } ?: (vm.lens?.apertures?.firstOrNull() ?: 0f)
    return ExpRead(
        if (sh > 0) LensCaps.fmtShutter(sh) else "--",
        if (f > 0f) "F%.1f".format(f) else "F--",
        "%+.1f".format(vm.evValue),
        if (iso > 0) "ISO $iso" else "ISO --",
        vm.evValue,
    )
}

fun flashIcon(f: FlashMode): ImageVector = when (f) {
    FlashMode.OFF -> Icons.Filled.FlashOff
    FlashMode.AUTO -> Icons.Filled.FlashAuto
    FlashMode.ON -> Icons.Filled.FlashOn
    FlashMode.TORCH -> Icons.Filled.FlashlightOn
}

fun flashShort(f: FlashMode): String = when (f) { FlashMode.OFF -> "OFF"; FlashMode.AUTO -> "AUTO"; FlashMode.ON -> "ON"; FlashMode.TORCH -> "TORCH" }

/** Battery percentage, refreshed every half minute (camera skins show it like a real camera). */
@Composable
fun rememberBattery(): Int {
    val ctx = LocalContext.current
    var pct by remember { mutableIntStateOf(-1) }
    LaunchedEffect(Unit) {
        while (true) {
            pct = try {
                val i: Intent? = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                val l = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val s = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
                if (l >= 0 && s > 0) l * 100 / s else -1
            } catch (_: Throwable) { -1 }
            delay(30_000)
        }
    }
    return pct
}

@Composable
internal fun BatteryGlyph(pct: Int, color: Color) {
    if (pct < 0) return
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(width = 22.dp, height = 11.dp)) {
            val w = size.width - 2.dp.toPx()
            drawRoundRect(color, size = Size(w, size.height), cornerRadius = CornerRadius(2.dp.toPx()), style = Stroke(1.2.dp.toPx()))
            drawRect(color, Offset(w, size.height * 0.3f), Size(2.dp.toPx(), size.height * 0.4f))
            val bars = ((pct + 24) / 25).coerceIn(0, 4)
            val bw = (w - 3.dp.toPx() - 3 * 1.dp.toPx()) / 4f
            for (i in 0 until bars) drawRect(if (pct <= 15) Color(0xFFE5393B) else color,
                Offset(1.5.dp.toPx() + i * (bw + 1.dp.toPx()), 1.5.dp.toPx()), Size(bw, size.height - 3.dp.toPx()))
        }
        Text(" $pct%", color = color, fontSize = 11.sp)
    }
}

/** Moves to the next usable mode in [dir] (D-pad, slide switch, round dial). */
fun stepMode(vm: CameraViewModel, dir: Int) {
    if (vm.recording) return
    val modes = vm.modes
    var i = modes.indexOf(vm.mode) + dir
    while (i in modes.indices && !vm.modeAvailable(modes[i])) i += dir
    if (i in modes.indices) vm.changeMode(modes[i])
}

internal fun photoSummary(vm: CameraViewModel): String = if (vm.mode.isVideo) {
    val vc = VideoChoice(vm)
    (if (vm.activeSpec?.video?.recorder?.let { it.stretch != 1f } == true) vm.slowOption()?.label else null) ?: "${vc.res.label} ${vc.aspect.label} ${vm.activeSpec?.video?.fps ?: vm.video.fps}p"
} else "${vm.effPhoto.aspect.label} ${when (vm.effPhoto.format) { PhotoFormat.JPEG -> "JPEG"; PhotoFormat.RAW_JPEG -> "RAW+J"; PhotoFormat.RAW -> "RAW" }}"

@Composable
internal fun SkinIcon(icon: ImageVector, rot: Float, desc: String, tint: Color = Ink, size: Dp = 40.dp, bg: Color = Color.Transparent,
                     shape: androidx.compose.ui.graphics.Shape = CircleShape, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(shape).background(bg).clickable(onClick = onClick).semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp).rotate(rot)) }
}

@Composable
internal fun TextKey(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Ink, bg: Color = Color.Transparent,
                    border: Color? = null, size: Int = 12, weight: FontWeight = FontWeight.Bold, tag: String? = null) {
    Text(
        text, color = color, fontSize = size.sp, fontWeight = weight, maxLines = 1,
        modifier = modifier.clip(RoundedCornerShape(Themes.p.radius.dp)).background(bg)
            .then(if (border != null) Modifier.border(1.dp, border, RoundedCornerShape(Themes.p.radius.dp)) else Modifier)
            .clickable(onClick = onClick).then(if (tag != null) Modifier.testTag(tag) else Modifier)
            .padding(horizontal = 9.dp, vertical = 5.dp),
    )
}

// ------------------------------------------------------------------ top bars

@Composable
fun SkinTopBar(skin: Skin, vm: CameraViewModel, rot: Float, quickOpen: Boolean, onSettings: () -> Unit, onQuick: () -> Unit, onFilter: () -> Unit) {
    when (skin) {
        Skin.GALAXY -> GalaxyTop(vm, rot, quickOpen, onSettings, onQuick, onFilter)
        Skin.BANANA -> BananaTop(vm, rot, quickOpen, onSettings, onQuick)
        Skin.MODERN -> ModernTop(rot, quickOpen, onSettings, onQuick)
        Skin.MIRAGE -> MirageTop(vm, quickOpen, onSettings, onQuick)
        Skin.VERDICT -> VerdictTop(vm, onSettings)
        Skin.EXPERT -> ExpertTop(vm, quickOpen, onSettings, onQuick)
        Skin.EXPERT_LITE -> ExpertLiteTop(vm, rot, quickOpen, onSettings, onQuick)
        Skin.SILHOUETTE -> SilhouetteTop(vm, rot, quickOpen, onSettings, onQuick, onFilter)
        Skin.FIND -> FindTop(vm, rot, quickOpen, onSettings, onQuick, onFilter)
        Skin.CERAMIC -> CeramicTop(vm, onSettings, onQuick)
        Skin.PRO, Skin.GALAXY_CLASSIC, Skin.BANANA_CLASSIC, Skin.PRISM, Skin.TILE, Skin.TERMINAL ->
            Skin2TopBar(skin, vm, rot, quickOpen, onSettings, onQuick, onFilter)
        Skin.SIMPLE, Skin.MEDIUM, Skin.SNAP, Skin.YELLOW, Skin.PANEL, Skin.METAL, Skin.HALF ->
            Skin3TopBar(skin, vm, rot, quickOpen, onSettings, onQuick, onFilter)
        Skin.INSTANT, Skin.GLASS -> Skin5TopBar(skin, vm, rot, quickOpen, onSettings, onQuick, onFilter)
        Skin.MIRAGE_CLASSIC, Skin.ATELIER -> Skin6TopBar(skin, vm, rot, quickOpen, onSettings, onQuick, onFilter)
        Skin.STANDARD -> Unit
    }
}

/** Phone-maker style: one even row of icons — settings, flash, timer, ratio, more, filters. */
@Composable
private fun GalaxyTop(vm: CameraViewModel, rot: Float, quickOpen: Boolean, onSettings: () -> Unit, onQuick: () -> Unit, onFilter: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        UpdateDot(inset = 7.dp) { SkinIcon(Icons.Outlined.Settings, rot, tx("설정"), onClick = onSettings) }
        if (vm.lens?.hasFlash == true || vm.screenFlashAvailable)
            SkinIcon(flashIcon(vm.manual.flash), rot, tx("플래시"), tint = if (vm.manual.flash != FlashMode.OFF) Accent else Ink) { vm.cycleFlash() }
        if (!vm.mode.isVideo) {
            val p = vm.photo
            Box(Modifier.size(40.dp).clip(CircleShape).clickable {
                val n = listOf(0, 3, 5, 10); vm.updatePhoto(p.copy(timerSec = n[(n.indexOf(p.timerSec) + 1) % n.size]))
            }.semantics { contentDescription = tx("타이머") }, contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Timer, null, tint = if (p.timerSec > 0) Accent else Ink, modifier = Modifier.size(22.dp).rotate(rot))
                if (p.timerSec > 0) Text("${p.timerSec}", color = Accent, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 4.dp))
            }
            TextKey(p.aspect.label, {
                vm.updatePhoto(p.copy(aspect = Aspect.entries[(p.aspect.ordinal + 1) % Aspect.entries.size]))
            }, modifier = Modifier.rotate(rot), border = Ink.copy(alpha = 0.6f), size = 11)
        } else TextKey(VideoChoice(vm).res.label, onQuick, modifier = Modifier.rotate(rot), border = Ink.copy(alpha = 0.6f), size = 11)
        SkinIcon(Icons.Filled.Tune, rot, tx("빠른 설정"), tint = if (quickOpen) Accent else Ink, onClick = onQuick)
        SkinIcon(Icons.Outlined.AutoAwesomeMotion, rot, tx("필터"), tint = if (vm.filterId != "original") Accent else Ink, onClick = onFilter)
    }
}

/** Minimal: flash on the left, a small chevron that opens the control row, settings on the right. */
@Composable
private fun BananaTop(vm: CameraViewModel, rot: Float, quickOpen: Boolean, onSettings: () -> Unit, onQuick: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(50.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        if (vm.lens?.hasFlash == true || vm.screenFlashAvailable)
            SkinIcon(flashIcon(vm.manual.flash), rot, tx("플래시"), size = 36.dp, bg = Chip,
                tint = if (vm.manual.flash != FlashMode.OFF) Accent else Ink) { vm.cycleFlash() }
        else Spacer(Modifier.size(36.dp))
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.size(width = 46.dp, height = 28.dp).clip(RoundedCornerShape(50)).background(if (quickOpen) Themes.p.chipSel else Chip)
                .clickable(onClick = onQuick).semantics { contentDescription = tx("빠른 설정") },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.KeyboardArrowDown, null, tint = if (quickOpen) Themes.p.chipSelInk else Ink, modifier = Modifier.size(20.dp).rotate(if (quickOpen) 0f else 180f)) }
        Spacer(Modifier.weight(1f))
        UpdateDot { SkinIcon(Icons.Outlined.Settings, rot, tx("설정"), size = 36.dp, bg = Chip, onClick = onSettings) }
    }
}

/** Material: tonal rounded-square buttons — quick settings on the left, full settings on the right. */
@Composable
private fun ModernTop(rot: Float, quickOpen: Boolean, onSettings: () -> Unit, onQuick: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.height(44.dp).clip(RoundedCornerShape(16.dp)).background(if (quickOpen) Themes.p.chipSel else Themes.p.plate)
                .clickable(onClick = onQuick).padding(horizontal = 14.dp).semantics { contentDescription = tx("빠른 설정") },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Tune, null, tint = if (quickOpen) Themes.p.chipSelInk else Ink, modifier = Modifier.size(20.dp).rotate(rot))
            Text(tx("  설정 패널"), color = if (quickOpen) Themes.p.chipSelInk else Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.weight(1f))
        UpdateDot { SkinIcon(Icons.Outlined.Settings, rot, tx("설정"), size = 44.dp, bg = Themes.p.plate, shape = RoundedCornerShape(16.dp), onClick = onSettings) }
    }
}

/** Mirrorless info screen: MENU · mode · size · flash · battery … Fn. Text, not icons. */
@Composable
private fun MirageTop(vm: CameraViewModel, quickOpen: Boolean, onSettings: () -> Unit, onQuick: () -> Unit) {
    val bat = rememberBattery()
    Row(Modifier.fillMaxWidth().height(46.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        UpdateDot { TextKey("MENU", onSettings, border = Ink.copy(alpha = 0.5f), size = 11, tag = "skinMenu") }
        Spacer(Modifier.width(8.dp))
        ModeGlyph(vm.mode, Color.Black, 13.sp, Modifier.background(Ink).padding(horizontal = 5.dp, vertical = 1.dp), FontWeight.Black)
        Text("  " + photoSummary(vm), color = Ink, fontSize = 12.sp, maxLines = 1)
        if (vm.lens?.hasFlash == true || vm.screenFlashAvailable)
            Text("  ⚡" + flashShort(vm.manual.flash), color = if (vm.manual.flash != FlashMode.OFF) Accent else Ink, fontSize = 12.sp,
                modifier = Modifier.clickable { vm.cycleFlash() })
        Spacer(Modifier.weight(1f))
        BatteryGlyph(bat, Ink)
        Spacer(Modifier.width(8.dp))
        TextKey("Fn", onQuick, color = if (quickOpen) Color.Black else Accent, bg = if (quickOpen) Accent else Color.Transparent, border = Accent, tag = "skinQuick")
    }
}

/** DSLR live view top line: mode badge, size, flash, battery, red MENU tab. (Q lives in the info strip.) */
@Composable
private fun VerdictTop(vm: CameraViewModel, onSettings: () -> Unit) {
    val bat = rememberBattery()
    Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        ModeGlyph(vm.mode, Color.Black, 15.sp, Modifier.clip(RoundedCornerShape(5.dp)).background(Ink).padding(horizontal = 7.dp, vertical = 2.dp), FontWeight.Black)
        Text("   " + photoSummary(vm), color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        if (vm.lens?.hasFlash == true || vm.screenFlashAvailable)
            Icon(flashIcon(vm.manual.flash), tx("플래시"), tint = if (vm.manual.flash != FlashMode.OFF) Accent else Ink,
                modifier = Modifier.padding(start = 10.dp).size(20.dp).clickable { vm.cycleFlash() })
        Spacer(Modifier.weight(1f))
        BatteryGlyph(bat, Ink)
        Spacer(Modifier.width(10.dp))
        UpdateDot { TextKey("MENU", onSettings, color = Color.White, bg = Accent, size = 11, tag = "skinMenu") }
    }
}

/** Point-and-shoot top plate: screw-head settings key, the frame counter window, manual tab, flash with ready lamp, film. */
@Composable
private fun SilhouetteTop(vm: CameraViewModel, rot: Float, quickOpen: Boolean, onSettings: () -> Unit, onQuick: () -> Unit, onFilter: () -> Unit) {
    val p = Themes.p
    Box(Modifier.fillMaxWidth().height(66.dp).background(p.plate).drawBehind {
        // leatherette grain
        var y = 2f
        while (y < size.height) { drawLine(Color.Black.copy(alpha = 0.10f), Offset(0f, y), Offset(size.width, y + 3f), 1f); y += 4.dp.toPx() }
        drawLine(Color(0xFFC9A777), Offset(0f, size.height - 1.5f), Offset(size.width, size.height - 1.5f), 3f)
    }) {
        Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.updateDot().size(38.dp).clip(CircleShape).background(Brush.radialGradient(listOf(Color(0xFFF1DDB4), Color(0xFF9C7A45))))
                .clickable(onClick = onSettings).semantics { contentDescription = tx("설정") }, contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Settings, null, tint = Color(0xFF3A2717), modifier = Modifier.size(20.dp).rotate(rot))
            }
            Spacer(Modifier.weight(1f))
            // frame counter window
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(width = 10.dp, height = 6.dp).drawBehind {
                    drawPath(Path().apply { moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width / 2, size.height); close() }, Color(0xFFE0B25A))
                })
                Box(Modifier.size(44.dp).clip(CircleShape).background(Color(0xFF1A120C)).padding(4.dp).clip(CircleShape).background(Color(0xFFF3E7CF)),
                    contentAlignment = Alignment.Center) {
                    Text("${vm.filmCounter % 100}", color = Color(0xFF2A1E15), fontSize = 17.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif,
                        modifier = Modifier.rotate(rot))
                }
            }
            Spacer(Modifier.weight(1f))
            TextKey(tx("설명서"), onQuick, color = Color(0xFF2A1E15), bg = if (quickOpen) Color(0xFFE0B25A) else Color(0xFFF3E7CF), size = 12, tag = "skinQuick")
            Spacer(Modifier.width(8.dp))
            if (vm.lens?.hasFlash == true || vm.screenFlashAvailable) {
                val on = vm.manual.flash != FlashMode.OFF
                Column(Modifier.clickable { vm.cycleFlash() }.semantics { contentDescription = tx("플래시") }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(if (on) Color(0xFFFF6B3D) else Color(0xFF4A3A2A)))
                    Text(flashShort(vm.manual.flash), color = Color(0xFFF3E7CF), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(8.dp))
            }
            TextKey(tx("필름"), onFilter, color = Color(0xFFF3E7CF), border = Color(0xFFC9A777), size = 12)
        }
    }
}

/** Rangefinder top plate: shutter-speed, ISO and EV dials you roll sideways, film button, Q and settings. */
@Composable
private fun FindTop(vm: CameraViewModel, rot: Float, quickOpen: Boolean, onSettings: () -> Unit, onQuick: () -> Unit, onFilter: () -> Unit) {
    val p = Themes.p
    val lens = vm.lens
    val m = vm.manual
    val live = vm.liveInfo
    val shutterFree = vm.mode.isPro && vm.exposureProgram != CaptureMode.PROGRAM && vm.exposureProgram != CaptureMode.APERTURE && lens?.manualSensor == true
    val isoFree = vm.mode.isPro && lens?.manualSensor == true
    Row(
        Modifier.fillMaxWidth().height(70.dp).background(p.plate).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // shutter speed dial: A, then stops
        val sStops = lens?.exposureRange?.let { r ->
            val maxExp = if (vm.mode.isVideo) 1_000_000_000L / (vm.activeSpec?.video?.fps ?: 30) else r.upper
            SHUTTER_STOPS.filter { it in r.lower..maxExp }.sorted()
        }.orEmpty()
        val sIdx = if (m.shutterAuto || !shutterFree) -1 else sStops.indices.minByOrNull { abs(sStops[it] - m.exposureNs) } ?: -1
        TopDial("S", if (sIdx < 0) "A" else LensCaps.fmtShutter(sStops[sIdx]), enabled = shutterFree && sStops.isNotEmpty(), weight = 1f,
            onLocked = { vm.toast(tx("셔터 다이얼은 Tv · M · 프로 · 프로 동영상 모드에서 돌립니다")) }) { d ->
            val n = (sIdx + d).coerceIn(-1, sStops.size - 1)
            if (n < 0) vm.updateManual(vm.manual.copy(shutterAuto = true))
            else vm.updateManual(vm.manual.copy(shutterAuto = false, exposureNs = sStops[n]))
        }
        val iStops = lens?.isoRange?.let { r -> (ISO_STOPS.filter { it in r.lower..r.upper } + r.lower + r.upper).distinct().sorted() }.orEmpty()
        val iIdx = if (m.isoAuto || !isoFree) -1 else iStops.indexOfFirst { it >= m.iso }.coerceAtLeast(0)
        TopDial("ISO", if (iIdx < 0) "A" else "${iStops[iIdx]}", enabled = isoFree && iStops.isNotEmpty(), weight = 1f,
            onLocked = { vm.toast(tx("ISO 다이얼은 P · Av · Tv · M · 프로 모드에서 돌립니다")) }) { d ->
            val n = (iIdx + d).coerceIn(-1, iStops.size - 1)
            if (n < 0) vm.updateManual(vm.manual.copy(isoAuto = true))
            else vm.updateManual(vm.manual.copy(isoAuto = false, iso = iStops[n]))
        }
        TopDial("EV", "%+.1f".format(vm.evValue), enabled = (lens?.evRange?.let { it.lower != it.upper } == true), weight = 1f, onLocked = {}) { d ->
            repeat(abs(d)) { vm.stepEv(d > 0, announce = false) }
        }
        Column(Modifier.padding(start = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextKey("Q", onQuick, color = if (quickOpen) p.chipSelInk else Ink, bg = if (quickOpen) p.chipSel else Color.Transparent,
                    border = Ink.copy(alpha = 0.5f), size = 11, tag = "skinQuick")
                Box(Modifier.updateDot().size(28.dp).clip(RoundedCornerShape(4.dp)).clickable(onClick = onSettings).semantics { contentDescription = tx("설정") },
                    contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Settings, null, tint = Ink, modifier = Modifier.size(18.dp).rotate(rot)) }
            }
            TextKey(if (dev.procam.L.en) vm.currentPreset.name.take(9) else tx("필름 ") + vm.currentPreset.name.take(5), onFilter, color = p.lcdInk, bg = p.lcd, size = 10)
        }
    }
}

/** One top-plate dial seen edge-on: a knurled drum; roll it sideways one click per detent. */
@Composable
internal fun RowScope.TopDial(label: String, value: String, enabled: Boolean, weight: Float, onLocked: () -> Unit, onStep: (Int) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val stepPx = with(LocalDensity.current) { 18.dp.toPx() }
    var phase by remember { mutableFloatStateOf(0f) }
    val p = Themes.p
    Column(Modifier.weight(weight).padding(horizontal = 3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().height(34.dp).clip(RoundedCornerShape(6.dp)).testTag("dial_$label")
                .pointerInput(enabled) {
                    var acc = 0f
                    detectHorizontalDragGestures(onDragStart = { acc = 0f; if (!enabled) onLocked() }) { ch, dx ->
                        if (!enabled) return@detectHorizontalDragGestures
                        ch.consume()
                        acc += dx; phase += dx
                        while (abs(acc) >= stepPx) {
                            val d = if (acc > 0) -1 else 1     // roll left = faster / higher, like turning the dial away
                            onStep(d); acc += if (acc > 0) -stepPx else stepPx
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                }
                .pointerInput(enabled) { detectTapGestures { if (!enabled) onLocked() } }
                .drawBehind {
                    drawRect(Brush.verticalGradient(listOf(Color(0xFFEDEBE6), Color(0xFF8C877E), Color(0xFF5E5A53))))
                    val gap = 4.dp.toPx()
                    var x = (phase % gap + gap) % gap
                    while (x < size.width) {
                        val edge = 1f - abs(x / size.width - 0.5f) * 1.6f
                        drawLine(Color.Black.copy(alpha = 0.35f * edge.coerceAtLeast(0.1f)), Offset(x, 0f), Offset(x, size.height), 1.2f)
                        x += gap
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(value, color = if (enabled) Color(0xFF1A1511) else Color(0xFF1A1511).copy(alpha = 0.6f), fontSize = 13.sp, fontWeight = FontWeight.Black,
                maxLines = 1, modifier = Modifier.clip(RoundedCornerShape(3.dp)).background(Color(0xCCF6F2EA)).padding(horizontal = 5.dp))
        }
        Text(label, color = p.dim, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
    }
}

/** 90s digital camera: segment LCD with mode, size, flash, exposure and shot counter; MENU / SET keys beside it. */
@Composable
private fun CeramicTop(vm: CameraViewModel, onSettings: () -> Unit, onQuick: () -> Unit) {
    val p = Themes.p
    val e = expRead(vm)
    val bat = rememberBattery()
    Row(Modifier.fillMaxWidth().height(70.dp).background(p.plate).padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(
            Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(p.lcd).border(2.dp, Color.Black.copy(alpha = 0.35f), RoundedCornerShape(4.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp).testTag("lcd"),
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            val mono = TextStyle(color = p.lcdInk, fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                ModeGlyph(vm.mode, p.lcdInk, 12.sp, fontFamily = FontFamily.Monospace)
                Text(" ".repeat((5 - vm.mode.glyph.length).coerceAtLeast(1).let { if (vm.mode.icon != null) 2 else it }) +
                    "${photoSummary(vm)}  ⚡${flashShort(vm.manual.flash)}", style = mono, maxLines = 1)
            }
            Text("${e.shutter} ${e.f} ${e.ev}  [${"%03d".format(vm.filmCounter % 1000)}] " + if (bat >= 0) "▮".repeat(((bat + 24) / 25).coerceIn(0, 4)) else "",
                style = mono, maxLines = 1)
        }
        Spacer(Modifier.width(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ChunkyKey("MENU", Modifier.size(width = 56.dp, height = 25.dp), tag = "skinQuick", onClick = onQuick)
            UpdateDot { ChunkyKey("SET", Modifier.size(width = 56.dp, height = 25.dp), tag = "skinMenu", onClick = onSettings) }
        }
    }
}

@Composable
internal fun ChunkyKey(text: String, modifier: Modifier, tag: String? = null, onClick: () -> Unit) {
    val p = Themes.p
    Box(
        modifier.shadow(2.dp, RoundedCornerShape(8.dp)).clip(RoundedCornerShape(8.dp))
            .background(Brush.verticalGradient(listOf(p.card, p.plate))).clickable(onClick = onClick)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Ink, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace) }
}

// ------------------------------------------------------------------ zoom

@Composable
fun SkinZoom(skin: Skin, vm: CameraViewModel, onLensPicker: () -> Unit) {
    when (skin) {
        Skin.STANDARD -> ZoomRow(vm, ZoomStyle.PILL, onLensPicker)
        Skin.GALAXY -> ZoomRow(vm, ZoomStyle.CIRCLES, onLensPicker)
        Skin.BANANA -> ZoomRow(vm, ZoomStyle.IOS, onLensPicker)
        Skin.MODERN -> ZoomRow(vm, ZoomStyle.TONAL, onLensPicker)
        Skin.MIRAGE -> Column {
            MirageReadout(vm)
            ZoomRow(vm, ZoomStyle.MM, onLensPicker)
        }
        Skin.VERDICT -> ZoomRocker(vm, onLensPicker)
        Skin.EXPERT -> BrightLineZoom(vm, onLensPicker)
        Skin.EXPERT_LITE -> ZoomRow(vm, ZoomStyle.RULER, onLensPicker)
        Skin.SILHOUETTE, Skin.FIND -> ZoomRow(vm, ZoomStyle.RING, onLensPicker)
        Skin.CERAMIC -> ZoomRow(vm, ZoomStyle.LCD, onLensPicker)
        Skin.PRO -> ZoomRow(vm, ZoomStyle.RULER, onLensPicker)
        Skin.GALAXY_CLASSIC, Skin.TILE -> ZoomRow(vm, ZoomStyle.TONAL, onLensPicker)
        Skin.BANANA_CLASSIC -> ZoomRow(vm, ZoomStyle.IOS, onLensPicker)
        Skin.PRISM -> ZoomRow(vm, ZoomStyle.MM, onLensPicker)
        Skin.TERMINAL -> ZoomRow(vm, ZoomStyle.PILL, onLensPicker)
        Skin.SIMPLE, Skin.MEDIUM, Skin.SNAP, Skin.YELLOW, Skin.PANEL, Skin.METAL, Skin.HALF -> Skin3Zoom(skin, vm, onLensPicker)
        Skin.INSTANT, Skin.GLASS -> Skin5Zoom(skin, vm, onLensPicker)
        Skin.MIRAGE_CLASSIC, Skin.ATELIER -> Skin6Zoom(skin, vm, onLensPicker)
    }
}

/** The mirrorless exposure line along the bottom of the picture. */
@Composable
private fun MirageReadout(vm: CameraViewModel) {
    val e = expRead(vm)
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp).testTag("readout"), horizontalArrangement = Arrangement.SpaceBetween) {
        val st = TextStyle(color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            shadow = androidx.compose.ui.graphics.Shadow(Color.Black, Offset(0f, 1f), 4f))
        Text(e.shutter, style = st); Text(e.f, style = st); Text(e.ev, style = st); Text(e.iso, style = st)
    }
}

/** DSLR-style W / T keys (hold to zoom) around the focal length; tap the number for the lens picker. */
@Composable
private fun ZoomRocker(vm: CameraViewModel, onLensPicker: () -> Unit) {
    var hold by remember { mutableIntStateOf(0) }
    LaunchedEffect(hold) {
        if (hold == 0) return@LaunchedEffect
        var last = 0L
        while (true) {
            val now = withFrameNanos { it }
            val dt = if (last == 0L) 0f else (now - last) / 1e9f
            last = now
            vm.zoomTo((vm.currentRelativeZoom * 2f.pow(hold * 1.1f * dt)).coerceIn(vm.zoomLimits()), settle = false)
        }
    }
    @Composable
    fun key(label: String, dir: Int) {
        Box(
            Modifier.size(width = 54.dp, height = 40.dp).clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.6f))
                .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(8.dp)).testTag("zoom_$label")
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown()
                        hold = dir
                        while (true) { val ev = awaitPointerEvent(); if (ev.changes.none { it.pressed }) break }
                        hold = 0
                        vm.zoomTo(vm.currentRelativeZoom, settle = true)
                    }
                },
            contentAlignment = Alignment.Center,
        ) { Text(label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black) }
    }
    Row(Modifier.fillMaxWidth().height(56.dp).testTag("zoomBar"), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        key("W", -1)
        Column(
            Modifier.padding(horizontal = 14.dp).clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.6f))
                .clickable(onClick = onLensPicker).semantics { role = Role.Button; contentDescription = tx("렌즈 선택") }
                .testTag("lensButton").padding(horizontal = 14.dp, vertical = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("${vm.mmOf(vm.currentRelativeZoom)}mm", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(LensCaps.fmtZoom(vm.currentRelativeZoom) + "×", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        key("T", 1)
    }
}

// ------------------------------------------------------------------ mode selectors

@Composable
fun SkinModes(skin: Skin, vm: CameraViewModel, dial: DialState) {
    when {
        skin.usesModeDial(vm.expertModes) -> SkinModeDial(vm, dial)
        skin == Skin.GALAXY -> ModeCarousel(vm, ModeStripStyle.PILL)
        skin == Skin.BANANA -> ModeCarousel(vm, ModeStripStyle.CAPS)
        skin == Skin.MODERN -> ModeSegmented(vm)
        skin == Skin.EXPERT || skin == Skin.SNAP -> ModeLetters(vm)
        skin == Skin.SILHOUETTE || skin == Skin.HALF -> ModeSlideSwitch(vm)
        else -> ModeCarousel(vm, ModeStripStyle.DOT)
    }
}

/** Material segmented container of mode chips. */
@Composable
private fun ModeSegmented(vm: CameraViewModel) {
    val p = Themes.p
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Row(
            Modifier.padding(horizontal = 12.dp).clip(RoundedCornerShape(50)).background(p.plate).horizontalScroll(rememberScrollState())
                .padding(4.dp).testTag("modeBar"),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            vm.modes.forEach { m ->
                val sel = vm.mode == m
                val ok = vm.modeAvailable(m)
                Text(m.label, color = if (sel) p.chipSelInk else Ink.copy(alpha = if (ok && !vm.recording) 0.85f else 0.3f), fontSize = 13.sp,
                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(if (sel) p.chipSel else Color.Transparent)
                        .clickable(enabled = ok && !vm.recording) { vm.changeMode(m) }.padding(horizontal = 14.dp, vertical = 8.dp))
            }
        }
    }
}

/** Minimal letter keys (P A S M …) with a red underline on the current one. */
@Composable
private fun ModeLetters(vm: CameraViewModel) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 8.dp).testTag("modeBar"),
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
    ) {
        vm.modes.forEach { m ->
            val sel = vm.mode == m
            val ok = vm.modeAvailable(m) && !vm.recording
            Column(
                Modifier.widthIn(min = 38.dp).clickable(enabled = ok) { vm.changeMode(m) }.padding(horizontal = 6.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ModeGlyph(m, if (sel) Ink else Ink.copy(alpha = if (ok) 0.5f else 0.2f), 16.sp, fontWeight = if (sel) FontWeight.Normal else FontWeight.Light)
                Box(Modifier.padding(top = 3.dp).size(width = 16.dp, height = 2.dp).background(if (sel) Accent else Color.Transparent))
            }
        }
    }
}

/** Point-and-shoot slide switch: notches with the mode glyphs, a brass knob you slide or tap. */
@Composable
private fun ModeSlideSwitch(vm: CameraViewModel) {
    val modes = vm.modes
    val sel = modes.indexOf(vm.mode).coerceAtLeast(0)
    val knob = remember(modes) { Animatable(sel.toFloat()) }
    LaunchedEffect(sel) { knob.animateTo(sel.toFloat(), spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow)) }
    val p = Themes.p
    val measurer = rememberTextMeasurer()
    val photoIcon = androidx.compose.ui.graphics.vector.rememberVectorPainter(PhotoModeIcon)
    Box(
        Modifier.fillMaxWidth().height(66.dp).padding(horizontal = 18.dp, vertical = 6.dp).testTag("modeBar")
            .pointerInput(modes) {
                detectTapGestures { pos ->
                    val i = (pos.x / size.width * modes.size).toInt().coerceIn(0, modes.size - 1)
                    if (vm.modeAvailable(modes[i]) && !vm.recording) vm.changeMode(modes[i])
                }
            }
            .pointerInput(modes) {
                detectHorizontalDragGestures { ch, _ ->
                    ch.consume()
                    val i = (ch.position.x / size.width * modes.size).toInt().coerceIn(0, modes.size - 1)
                    if (modes[i] != vm.mode && vm.modeAvailable(modes[i]) && !vm.recording) vm.changeMode(modes[i])
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val cell = size.width / modes.size
            val trackY = size.height * 0.68f
            drawRoundRect(Color.Black.copy(alpha = 0.35f), Offset(cell / 2 - 10f, trackY - 7f), Size(cell * (modes.size - 1) + 20f, 14f), CornerRadius(7f))
            modes.forEachIndexed { i, m ->
                val cx = cell * (i + 0.5f)
                drawLine(p.ink.copy(alpha = 0.5f), Offset(cx, trackY - 12f), Offset(cx, trackY - 9f), 2f)
                val ok = vm.modeAvailable(m)
                val st = TextStyle(color = if (i == sel) p.accent else p.ink.copy(alpha = if (ok) 0.85f else 0.3f),
                    fontSize = if (modes.size >= 10) 10.sp else 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)   // 10 stops with 스냅샷
                drawModeGlyph(m, Offset(cx, 9.sp.toPx()), st, measurer, photoIcon)
            }
            val kx = cell * (knob.value + 0.5f)
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFF3DDAF), Color(0xFF9C7A45)), startY = trackY - 13f, endY = trackY + 13f),
                Offset(kx - 16f, trackY - 13f), Size(32f, 26f), CornerRadius(6f))
            for (k in -1..1) drawLine(Color(0x664A3420), Offset(kx + k * 7f, trackY - 8f), Offset(kx + k * 7f, trackY + 8f), 1.5f)
        }
    }
}

/** Rangefinder drive dial seen from above; turn it by swiping, or tap a side. */
@Composable
fun ModeRoundDial(vm: CameraViewModel, size: Dp = 96.dp) {
    // 실험실 film change: the dial becomes the rewind crank until the new roll is in
    if (vm.filmOut) { RewindCrankDial(vm, size); return }
    val modes = vm.modes
    val sel = modes.indexOf(vm.mode).coerceAtLeast(0)
    val step = 360f / modes.size.coerceAtLeast(1)
    val angle = remember(modes) { Animatable(-sel * step) }
    var turning by remember { mutableStateOf(false) }
    LaunchedEffect(sel, modes, turning) { if (!turning) angle.animateTo(-sel * step, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow)) }
    val measurer = rememberTextMeasurer()
    val photoIcon = androidx.compose.ui.graphics.vector.rememberVectorPainter(PhotoModeIcon)
    val p = Themes.p
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    Box(
        Modifier.size(size).testTag("modeBar")
            .pointerInput(modes) {
                // Turn it round with a finger, like the real dial: the rim follows the angle of the finger around the
                // centre and clicks into the next mode every [step] degrees.
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val c = Offset(this.size.width / 2f, this.size.height / 2f)
                    fun ang(p: Offset) = Math.toDegrees(kotlin.math.atan2((p.x - c.x).toDouble(), -(p.y - c.y).toDouble())).toFloat()
                    var last = ang(down.position)
                    var turned = 0f
                    var moved = false
                    val base = angle.value
                    val startSel = modes.indexOf(vm.mode).coerceAtLeast(0)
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
                        turning = true
                        ch.consume()
                        turned += d
                        scope.launch { angle.snapTo(base + turned) }
                        // turning clockwise brings the next mode (to the left) under the index
                        val target = (startSel + (-turned / step).roundToInt()).coerceIn(0, modes.size - 1)
                        if (modes[target] != vm.mode && vm.modeAvailable(modes[target]) && !vm.recording) {
                            vm.changeMode(modes[target]); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                    if (!moved) stepMode(vm, if (down.position.x > this.size.width / 2) 1 else -1)
                    turning = false
                    scope.launch { angle.animateTo(-modes.indexOf(vm.mode).coerceAtLeast(0) * step, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow)) }
                }
            }
            .semantics { contentDescription = txf("모드 다이얼 · {0}", vm.mode.title) },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val r = this.size.minDimension / 2f
            drawCircle(Color.Black.copy(alpha = 0.3f), r, c + Offset(0f, 3f))
            drawCircle(Brush.radialGradient(listOf(Color(0xFFF2EFE9), Color(0xFFB5AFA4), Color(0xFF6B655C)), c, r), r, c)
            // knurled rim
            for (k in 0 until 72) {
                val a = Math.toRadians((k * 5f + angle.value).toDouble())
                drawLine(Color.Black.copy(alpha = 0.3f), c + Offset((r * sin(a)).toFloat(), (-r * cos(a)).toFloat()),
                    c + Offset(((r - 5f) * sin(a)).toFloat(), (-(r - 5f) * cos(a)).toFloat()), 1.2f)
            }
            drawCircle(Color(0xFF2A241E), r * 0.74f, c)
            val rr = r * 0.57f
            // Each label gets the arc of its own stop; long ones (AUTO, SNAP, PRO●) shrink to fit it, so 9–10 stops
            // (expert set + 스냅샷) do not run into each other.
            val slot = rr * Math.toRadians(step.toDouble()).toFloat() * 0.84f
            modes.forEachIndexed { i, m ->
                val deg = i * step + angle.value
                val a = Math.toRadians(deg.toDouble())
                val pos = c + Offset((rr * sin(a)).toFloat(), (-rr * cos(a)).toFloat())
                val color = if (i == sel) Color(0xFFFFB25B) else Color(0xFFEDE2D0).copy(alpha = if (vm.modeAvailable(m)) 0.9f else 0.3f)
                var fs = if (m.glyph.length > 2) 8f else 11f
                if (m.icon == null) {
                    val w = measurer.measure(m.glyph, TextStyle(fontSize = fs.sp, fontWeight = FontWeight.Bold)).size.width
                    if (w > slot) fs = (fs * slot / w).coerceAtLeast(5.5f)
                }
                val st = TextStyle(color = color, fontSize = fs.sp, fontWeight = FontWeight.Bold, letterSpacing = if (fs < 7.5f) (-0.2).sp else 0.sp)
                rotate(deg, pos) { drawModeGlyph(m, pos, st, measurer, photoIcon) }
            }
            drawCircle(Color(0xFF8C877E), r * 0.2f, c)
            // 실험실 roll: the frame counter in the hub
            if (vm.filmOn) {
                val n = measurer.measure("${vm.filmCounter}", TextStyle(color = Color(0xFF1A1A1A), fontSize = 8.sp, fontWeight = FontWeight.Bold))
                drawText(n, topLeft = Offset(c.x - n.size.width / 2f, c.y - n.size.height / 2f))
            }
            // index mark
            drawPath(Path().apply { moveTo(c.x - 6f, 0f); lineTo(c.x + 6f, 0f); lineTo(c.x, 9f); close() }, p.accent)
        }
    }
}

/** Four-way rubber pad: ▲▼ zoom (hold), ◀▶ mode, centre = menu. */
@Composable
fun DPad(vm: CameraViewModel, onMenu: () -> Unit, size: Dp = 128.dp) {
    var hold by remember { mutableIntStateOf(0) }
    LaunchedEffect(hold) {
        if (hold == 0) return@LaunchedEffect
        var last = 0L
        while (true) {
            val now = withFrameNanos { it }
            val dt = if (last == 0L) 0f else (now - last) / 1e9f
            last = now
            vm.zoomTo((vm.currentRelativeZoom * 2f.pow(hold * 1.1f * dt)).coerceIn(vm.zoomLimits()), settle = false)
        }
    }
    val p = Themes.p
    Box(Modifier.size(size).testTag("dpad")) {
        Canvas(Modifier.fillMaxSize()) {
            val s = this.size.width
            val arm = s / 3f
            val path = Path().apply {
                addRoundRect(RoundRect(Rect(arm, 0f, 2 * arm, s), CornerRadius(14f)))
                addRoundRect(RoundRect(Rect(0f, arm, s, 2 * arm), CornerRadius(14f)))
            }
            drawPath(path, Color.Black.copy(alpha = 0.25f), alpha = 1f)
            translate(top = -3f) { drawPath(path, Brush.verticalGradient(listOf(p.card, p.plate))) }
            drawCircle(p.plate.copy(alpha = 1f), arm * 0.42f, center)
            drawCircle(Color.Black.copy(alpha = 0.25f), arm * 0.42f, center, style = Stroke(2f))
        }
        @Composable
        fun BoxScope.key(align: Alignment, text: String, desc: String, onPress: () -> Unit, onRelease: () -> Unit = {}) {
            Box(
                Modifier.align(align).size(size / 3).semantics { role = Role.Button; contentDescription = desc; onClick { onPress(); onRelease(); true } }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(); onPress()
                            while (true) { val ev = awaitPointerEvent(); if (ev.changes.none { it.pressed }) break }
                            onRelease()
                        }
                    },
                contentAlignment = Alignment.Center,
            ) { Text(text, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace) }
        }
        key(Alignment.TopCenter, "T", tx("줌 확대"), { hold = 1 }, { hold = 0; vm.zoomTo(vm.currentRelativeZoom, settle = true) })
        key(Alignment.BottomCenter, "W", tx("줌 축소"), { hold = -1 }, { hold = 0; vm.zoomTo(vm.currentRelativeZoom, settle = true) })
        key(Alignment.CenterStart, "◀", tx("이전 모드"), { stepMode(vm, -1) })
        key(Alignment.CenterEnd, "▶", tx("다음 모드"), { stepMode(vm, 1) })
        key(Alignment.Center, "OK", tx("메뉴"), onMenu)
    }
}

// ------------------------------------------------------------------ bottom bars

@Composable
fun SkinBottomBar(skin: Skin, vm: CameraViewModel, rot: Float, bottomInset: Dp, dial: DialState, onQuick: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(if (skin.family == SkinFamily.CLASSIC) Themes.p.screen else ScreenBg).padding(bottom = bottomInset + 10.dp)) {
        @Composable
        fun row(g: GalleryLook, f: ShutterFace, fl: FlipLook, gs: Dp = 50.dp, fs: Dp = 50.dp, pad: Dp = 36.dp) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = pad, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
            ) { GalleryButton(vm, rot, g, gs); ShutterButton(vm, rot, f); FlipButton(vm, rot, fl, fs) }
        }
        when (skin) {
            Skin.GALAXY -> { SkinModes(skin, vm, dial); row(GalleryLook.CIRCLE, ShutterFace.RING, FlipLook.CIRCLE) }
            Skin.BANANA -> { SkinModes(skin, vm, dial); row(GalleryLook.SQUARE, ShutterFace.IOS, FlipLook.CIRCLE, gs = 46.dp, fs = 46.dp, pad = 30.dp) }
            Skin.MODERN -> { Spacer(Modifier.height(6.dp)); row(GalleryLook.CIRCLE, ShutterFace.PIXEL, FlipLook.TONAL, gs = 54.dp, fs = 54.dp, pad = 28.dp); SkinModes(skin, vm, dial) }
            Skin.MIRAGE -> { SkinModes(skin, vm, dial); row(GalleryLook.PLAY, ShutterFace.SILVER, FlipLook.SQUARE) }
            Skin.VERDICT -> { VerdictInfoStrip(vm, onQuick); SkinModes(skin, vm, dial); row(GalleryLook.PLAY, ShutterFace.RUBBER, FlipLook.SQUARE) }
            Skin.EXPERT, Skin.EXPERT_LITE -> Skin4Bottom(skin, vm, rot, dial)
            Skin.SILHOUETTE -> { SkinModes(skin, vm, dial); row(GalleryLook.PRINT, ShutterFace.BRASS, FlipLook.WHEEL, gs = 54.dp, fs = 46.dp, pad = 30.dp) }
            Skin.FIND -> Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    GalleryButton(vm, rot, GalleryLook.SQUARE, 48.dp); FlipButton(vm, rot, FlipLook.SQUARE, 38.dp)
                }
                ShutterButton(vm, rot, ShutterFace.THREADED)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    ModeRoundDial(vm)
                    DialCaption(vm, 110.dp)
                }
            }
            Skin.CERAMIC -> Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    GalleryButton(vm, rot, GalleryLook.CHUNKY, 48.dp); FlipButton(vm, rot, FlipLook.CHUNKY, 48.dp)
                }
                ShutterButton(vm, rot, ShutterFace.OVAL)
                DPad(vm, onQuick)
            }
            Skin.PRO, Skin.GALAXY_CLASSIC, Skin.BANANA_CLASSIC, Skin.PRISM, Skin.TILE, Skin.TERMINAL -> Skin2Bottom(skin, vm, rot, dial, onQuick)
            Skin.SIMPLE, Skin.MEDIUM, Skin.SNAP, Skin.YELLOW, Skin.PANEL, Skin.METAL, Skin.HALF -> Skin3Bottom(skin, vm, rot, dial, onQuick)
            Skin.INSTANT, Skin.GLASS -> Skin5Bottom(skin, vm, rot, dial)
            Skin.MIRAGE_CLASSIC, Skin.ATELIER -> Skin6Bottom(skin, vm, rot, onQuick)
            Skin.STANDARD -> Unit
        }
    }
}

/** DSLR info strip under the picture: Q key, shutter, aperture, the −3…+3 exposure level scale, ISO. */
@Composable
private fun VerdictInfoStrip(vm: CameraViewModel, onQuick: () -> Unit) {
    val e = expRead(vm)
    val p = Themes.p
    Row(Modifier.fillMaxWidth().height(40.dp).background(p.lcd).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Q", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black,
            modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(Accent).clickable(onClick = onQuick).testTag("skinQuick")
                .padding(horizontal = 10.dp, vertical = 3.dp))
        Text("  " + e.shutter, color = p.lcdInk, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text("  " + e.f, color = p.lcdInk, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        val measurer = rememberTextMeasurer()
        Canvas(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 10.dp)) {
            val y = size.height * 0.42f
            val w = size.width
            for (k in -9..9) {
                val x = w / 2f + k / 9f * (w / 2f - 6f)
                val major = k % 3 == 0
                drawLine(p.lcdInk.copy(alpha = if (major) 0.9f else 0.5f), Offset(x, y - if (major) 6f else 3f), Offset(x, y + if (major) 6f else 3f), if (major) 2f else 1.2f)
                if (major) {
                    val t = measurer.measure(if (k == 0) "0" else "${abs(k / 3)}", TextStyle(color = p.lcdInk, fontSize = 8.sp))
                    drawText(t, topLeft = Offset(x - t.size.width / 2f, y + 6f))
                }
            }
            val ev = e.evValue.coerceIn(-3f, 3f)
            val px = w / 2f + ev / 3f * (w / 2f - 6f)
            drawPath(Path().apply { moveTo(px - 5f, y - 13f); lineTo(px + 5f, y - 13f); lineTo(px, y - 6f); close() }, Accent)
        }
        Text(e.iso, color = p.lcdInk, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

// ------------------------------------------------------------------ shutter faces

/** Drawing of the shutter for faces that are not a plain ring (the red record square is drawn by the caller). */
@Composable
fun ShutterFaceArt(face: ShutterFace, red: Boolean, night: Boolean = false, rot: Float = 0f) {
    if (face.ordinal >= ShutterFace.HUD.ordinal) { Shutter2Art(face, red, night, rot); return }
    val p = Themes.p
    Canvas(Modifier.fillMaxSize()) {
        val c = center
        val r = size.minDimension / 2f
        when (face) {
            ShutterFace.SILVER -> {
                drawCircle(Color(0xFF2A2A2A), r, c)
                // zoom-lever collar with W / T marks
                drawCircle(Brush.sweepGradient(listOf(Color(0xFF6A6A6A), Color(0xFFBDBDBD), Color(0xFF6A6A6A)), c), r - 2f, c, style = Stroke(r * 0.18f))
                if (!red) drawCircle(Brush.radialGradient(listOf(Color(0xFFFFFFFF), Color(0xFFD0D0D0), Color(0xFF8A8A8A)), c - Offset(r * 0.2f, r * 0.25f), r * 0.9f), r * 0.66f, c)
            }
            ShutterFace.RUBBER -> {
                drawCircle(Brush.radialGradient(listOf(Color(0xFF4A4A4A), Color(0xFF161616)), c - Offset(r * 0.25f, r * 0.3f), r * 1.2f), r, c)
                drawCircle(p.accent.copy(alpha = 0.85f), r - 3f, c, style = Stroke(2.5f))
                if (!red) drawCircle(Color.White.copy(alpha = 0.06f), r * 0.55f, c - Offset(r * 0.15f, r * 0.2f))
            }
            ShutterFace.MINIMAL -> {
                if (!red) drawCircle(p.shutterFill, r * 0.62f, c)
                if (!red) drawCircle(p.accent, r * 0.09f, c + Offset(r * 0.42f, -r * 0.42f))
            }
            ShutterFace.BRASS -> {
                drawCircle(Color(0xFF5C3A21), r, c)
                drawCircle(Brush.radialGradient(listOf(Color(0xFFF7E3B8), Color(0xFFC9A777), Color(0xFF7A5A32)), c - Offset(r * 0.25f, r * 0.3f), r), r * 0.84f, c)
                if (!red) drawCircle(Color(0x334A3420), r * 0.6f, c, style = Stroke(2f))
            }
            ShutterFace.THREADED -> {
                drawCircle(Brush.radialGradient(listOf(Color(0xFFF4F1EB), Color(0xFFAFA89C), Color(0xFF6E685F)), c - Offset(r * 0.2f, r * 0.25f), r * 1.1f), r, c)
                if (!red) {
                    var rr = r * 0.32f
                    while (rr < r * 0.52f) { drawCircle(Color.Black.copy(alpha = 0.28f), rr, c, style = Stroke(1.2f)); rr += 3.2f }
                    drawCircle(Color(0xFF2A241E), r * 0.14f, c)
                }
            }
            ShutterFace.OVAL -> {
                val w = size.width; val h = size.height
                drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFE6D9C2), Color(0xFFB39B7C), Color(0xFF7D6B55))), size = Size(w, h), cornerRadius = CornerRadius(h / 2))
                drawRoundRect(Color.White.copy(alpha = 0.25f), Offset(w * 0.12f, h * 0.12f), Size(w * 0.76f, h * 0.22f), CornerRadius(h * 0.11f))
            }
            else -> Unit
        }
    }
}

// ------------------------------------------------------------------ viewfinder decorations

/** Drawn over the picture (no touch): rangefinder bright-line frame, film-camera viewfinder window. */
@Composable
fun SkinViewfinderDecor(skin: Skin) {
    when (skin) {
        Skin.FIND -> Canvas(Modifier.fillMaxSize()) {
            val ix = size.width * 0.07f; val iy = size.height * 0.06f
            val l = size.minDimension * 0.08f
            val col = Color.White.copy(alpha = 0.75f)
            val sw = 1.5.dp.toPx()
            listOf(Offset(ix, iy) to Offset(1f, 1f), Offset(size.width - ix, iy) to Offset(-1f, 1f),
                Offset(ix, size.height - iy) to Offset(1f, -1f), Offset(size.width - ix, size.height - iy) to Offset(-1f, -1f)).forEach { (o, d) ->
                drawLine(col, o, o + Offset(l * d.x, 0f), sw); drawLine(col, o, o + Offset(0f, l * d.y), sw)
            }
            // rangefinder focus patch
            drawRect(col.copy(alpha = 0.35f), center - Offset(size.minDimension * 0.07f, size.minDimension * 0.05f),
                Size(size.minDimension * 0.14f, size.minDimension * 0.1f), style = Stroke(1.dp.toPx()))
        }
        Skin.SILHOUETTE -> {
            val bg = Themes.p.screen
            Canvas(Modifier.fillMaxSize()) {
                val rr = 26.dp.toPx()
                val path = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(Rect(Offset.Zero, size))
                    addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(rr)))
                }
                drawPath(path, bg)
            }
        }
        Skin.MEDIUM, Skin.YELLOW, Skin.METAL, Skin.HALF -> Skin3Decor(skin)
        Skin.INSTANT, Skin.GLASS -> Skin5Decor(skin)
        Skin.MIRAGE_CLASSIC, Skin.ATELIER -> Skin6Decor(skin)
        else -> Skin2Decor(skin)
    }
}

// ------------------------------------------------------------------ settings preview

/** Miniature of a skin for the theme list: its bars, picture, shutter shape and accent. */
@Composable
fun SkinThumb(s: Skin, pal: Palette, modifier: Modifier = Modifier.size(width = 58.dp, height = 44.dp)) {
    Canvas(modifier.clip(RoundedCornerShape(8.dp)).border(1.dp, Hairline, RoundedCornerShape(8.dp))) {
        val w = size.width; val h = size.height
        drawRect(pal.screen)
        val top = h * 0.2f
        drawRect(if (s.family == SkinFamily.CLASSIC) pal.plate else pal.screen, size = Size(w, top))
        drawRect(Color(0xFF3B4A55), Offset(0f, top), Size(w, h * 0.5f))
        when (s.family) {
            SkinFamily.CAMERA -> if (s == Skin.MIRAGE_CLASSIC) thumb6(s, pal, top) else if (s == Skin.EXPERT || s == Skin.EXPERT_LITE) thumb4(s, top) else for (i in 0..3) drawLine(pal.ink.copy(alpha = 0.8f), Offset(w * (0.08f + i * 0.22f), top * 0.5f), Offset(w * (0.2f + i * 0.22f), top * 0.5f), 1.5f)
            SkinFamily.CLASSIC -> if (s == Skin.INSTANT) thumb5(s, pal, top) else drawCircle(Color(0xFFF3E7CF), top * 0.36f, Offset(w / 2, top / 2))
            SkinFamily.MOBILE -> for (i in 0..3) drawCircle(pal.ink.copy(alpha = 0.8f), 1.6f, Offset(w * (0.2f + i * 0.2f), top / 2))
            SkinFamily.REALCAM, SkinFamily.PC -> if (s == Skin.ATELIER) thumb6(s, pal, top) else if (s == Skin.SIMPLE) thumb3(s, pal, top) else if (s == Skin.GLASS) thumb5(s, pal, top) else thumb2Top(s, pal, top)
        }
        val sc = Offset(w / 2, h * 0.85f)
        val sr = h * 0.12f
        when (s) {
            Skin.CERAMIC -> drawRoundRect(pal.shutterFill, sc - Offset(sr * 1.6f, sr * 0.8f), Size(sr * 3.2f, sr * 1.6f), CornerRadius(sr))
            Skin.SILHOUETTE, Skin.FIND -> drawCircle(Brush.radialGradient(listOf(Color(0xFFF7E3B8), Color(0xFF9C7A45)), sc, sr), sr, sc)
            Skin.VERDICT -> { drawCircle(Color(0xFF222222), sr, sc); drawCircle(pal.accent, sr, sc, style = Stroke(1.5f)) }
            Skin.MIRAGE -> drawCircle(Color(0xFFCFCFCF), sr, sc)
            Skin.BANANA_CLASSIC -> drawRoundRect(Brush.verticalGradient(listOf(Color.White, Color(0xFFA5ABB2)), sc.y - sr * 0.7f, sc.y + sr * 0.7f),
                sc - Offset(sr * 1.7f, sr * 0.7f), Size(sr * 3.4f, sr * 1.4f), CornerRadius(sr * 0.7f))
            Skin.PRISM -> { drawCircle(Color(0xFF151210), sr, sc); drawCircle(Color(0xFFDCD8D2), sr * 0.8f, sc) }
            Skin.GALAXY_CLASSIC -> { drawCircle(Color(0xFF1E252C), sr, sc); drawCircle(pal.accent, sr, sc, style = Stroke(1.5f)) }
            Skin.TILE -> drawCircle(pal.shutterFill, sr, sc)
            Skin.MEDIUM -> { drawCircle(Color(0xFF2A2B2E), sr, sc); drawCircle(pal.accent, sr, sc, style = Stroke(1.5f)); drawCircle(Color(0xFFD8D8D8), sr * 0.7f, sc) }
            Skin.SNAP, Skin.YELLOW -> { drawCircle(Color(0xFF1A1A1A), sr, sc); drawCircle(Color(0xFF3A3A3A), sr * 0.8f, sc) }
            Skin.PANEL -> drawCircle(Brush.radialGradient(listOf(Color.White, Color(0xFF8E959E)), sc, sr), sr, sc)
            Skin.METAL, Skin.HALF -> { drawCircle(Brush.radialGradient(listOf(Color.White, Color(0xFF9EA2A8)), sc, sr), sr, sc); drawCircle(Color(0xFF555555), sr, sc, style = Stroke(1f)) }
            Skin.INSTANT -> { drawCircle(Color(0xFF1A1A1A), sr, sc); drawCircle(pal.accent, sr * 0.8f, sc) }
            Skin.MIRAGE_CLASSIC -> { drawCircle(Color(0xFF2A2C31), sr, sc); drawCircle(Color(0xFFDADCDF), sr * 0.7f, sc) }
            Skin.ATELIER -> { drawCircle(pal.ink, sr, sc, style = Stroke(1.5f)); drawCircle(pal.accent, sr * 0.68f, sc) }
            Skin.GLASS -> { drawCircle(Color.White.copy(alpha = 0.45f), sr, sc); drawCircle(Color.White, sr, sc, style = Stroke(1.5f)); drawCircle(Color.White, sr * 0.65f, sc) }
            else -> { drawCircle(pal.shutterRing, sr, sc, style = Stroke(2f)); drawCircle(pal.shutterFill, sr * 0.7f, sc) }
        }
        drawCircle(pal.accent, h * 0.05f, Offset(w * 0.86f, h * 0.85f))
    }
}
