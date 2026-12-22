package dev.procam.ui


import dev.procam.tx
import dev.procam.txf
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.procam.CameraViewModel
import dev.procam.camera.FocusMode
import dev.procam.camera.FlashMode
import dev.procam.camera.CaptureMode
import dev.procam.camera.LensCaps
import dev.procam.camera.ShutterAngle
import dev.procam.camera.WbMode
import kotlin.math.abs
import kotlin.math.roundToInt


private enum class ProParam(val label: String) { ISO("ISO"), SHUTTER(tx("셔터")), APERTURE(tx("조리개")), EV("EV"), WB("WB"), FOCUS(tx("초점")) }

/** What the mode leaves to the camera (P: shutter + aperture, A: shutter, S: aperture), with the reason shown on tap. */
private fun lockedReason(mode: CaptureMode, p: ProParam): String? = when {
    mode == CaptureMode.PROGRAM && p == ProParam.SHUTTER -> tx("프로그램 촬영 모드(P)에서는 셔터 스피드를 카메라가 정합니다. 직접 바꾸려면 셔터 스피드 수동(Tv) 또는 프로(M) 모드로 바꾸세요.")
    mode == CaptureMode.PROGRAM && p == ProParam.APERTURE -> tx("프로그램 촬영 모드(P)에서는 조리개를 카메라가 정합니다. 직접 바꾸려면 조리개 수동(Av) 또는 프로(M) 모드로 바꾸세요.")
    mode == CaptureMode.APERTURE && p == ProParam.SHUTTER -> tx("조리개 수동 모드(Av)에서는 셔터 스피드가 자동입니다. 조리개·ISO·EV를 바꾸면 밝기에 맞춰 따라옵니다.")
    mode == CaptureMode.SHUTTER && p == ProParam.APERTURE -> tx("셔터 스피드 수동 모드(Tv)에서는 조리개가 자동입니다 (조리개가 고정인 렌즈는 고정값).")
    else -> null
}

internal val ISO_STOPS = listOf(50, 64, 80, 100, 125, 160, 200, 250, 320, 400, 500, 640, 800, 1000, 1250, 1600, 2000, 2500,
    3200, 4000, 5000, 6400, 8000, 10000, 12800, 16000, 20000, 25600, 32000, 51200)

internal val SHUTTER_STOPS: List<Long> = listOf(8000, 6400, 5000, 4000, 3200, 2500, 2000, 1600, 1250, 1000, 800, 640, 500, 400,
    320, 250, 200, 160, 125, 100, 80, 60, 50, 48, 40, 30, 25, 24, 20, 15, 13, 10, 8, 6, 5, 4).map { 1_000_000_000L / it } +
    listOf(0.3, 0.4, 0.5, 0.6, 0.8, 1.0, 1.3, 1.6, 2.0, 2.5, 3.2, 4.0, 5.0, 6.0, 8.0, 10.0, 13.0, 15.0, 20.0, 25.0, 30.0)
        .map { (it * 1e9).toLong() }

@Composable
fun ProPanel(vm: CameraViewModel, rotation: Float, landscape: Boolean = false) {
    val lens = vm.lens ?: return
    val m = vm.manual
    val live = vm.liveInfo
    var sel by remember { mutableStateOf<ProParam?>(null) }
    var tool by remember { mutableStateOf<ProTool?>(null) }
    val toolShown = tool != null && vm.mode == CaptureMode.PRO_VIDEO
    DisposableEffect(toolShown) { vm.proToolOpen = toolShown; onDispose { vm.proToolOpen = false } }
    // sideways there is little height: an open tool takes the place of the exposure values
    val values = !(landscape && toolShown)
    val isVideo = vm.mode.isVideo
    val fps = vm.activeSpec?.video?.fps ?: 30

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp).clip(RoundedCornerShape(20.dp))
            .background(PanelBg).padding(vertical = 4.dp),
    ) {
        // 프로 동영상 in the 전문 set: exposure program P / Av / Tv / M
        if (vm.mode == CaptureMode.PRO_VIDEO && vm.expertModes && values) Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp).testTag("videoProgram"),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(tx("노출"), color = TextDim, fontSize = 10.sp, modifier = Modifier.rotate(rotation))
            dev.procam.VIDEO_PROGRAMS.forEach { pg ->
                val on = vm.exposureProgram == pg
                val ok = vm.videoProgramAvailable(pg)
                Text(pg.glyph, color = when { on -> Themes.p.chipSelInk; ok -> Ink; else -> Ink.copy(alpha = 0.3f) }, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (on) Themes.p.chipSel else Chip)
                        .clickable { vm.changeVideoProgram(pg) }.testTag("vprog_${pg.name}").padding(vertical = 5.dp).rotate(rotation))
            }
        }
        if (vm.mode == CaptureMode.PRO_VIDEO) tool?.let {
            Column(Modifier.heightIn(max = if (landscape) 164.dp else 240.dp).frameSafeVerticalScroll(rememberScrollState())) { ProToolBody(vm, it) }
        }
        val locked = sel?.let { lockedReason(vm.exposureProgram, it) }
        val autoOnly = vm.activeSpec?.video?.highSpeed == true && (sel == ProParam.ISO || sel == ProParam.SHUTTER || sel == ProParam.APERTURE)
        if (autoOnly) SmallNote(tx("이 슬로 모션 속도에서는 카메라가 노출을 자동으로만 맞춥니다. 밝기는 EV로 조절하세요."))
        else if (locked != null) SmallNote(locked) else when (sel) {
            ProParam.APERTURE -> {
                val stops = lens.apertures.sorted()
                if (stops.size <= 1 && vm.usesVirtual) VirtualApertureControl(vm, allowOff = vm.mode != CaptureMode.APERTURE)
                else if (stops.size <= 1) SmallNote(txf("이 렌즈는 조리개가 고정(f/{0})입니다. 밝기는 ISO·셔터로 조절하세요.", stops.firstOrNull() ?: "-")) else {
                    val cur = if (m.aperture > 0f) m.aperture else (live.aperture.takeIf { it > 0f } ?: stops.first())
                    ChipRow {
                        stops.forEach { f -> Chip("f/$f", abs(cur - f) < 0.05f) { vm.updateManual(m.copy(aperture = f)) } }
                        if (vm.exposureProgram != CaptureMode.APERTURE) Chip(tx("자동"), m.aperture == 0f) { vm.updateManual(m.copy(aperture = 0f)) }
                    }
                }
            }
            ProParam.ISO -> {
                val r = lens.isoRange
                if (r == null || !lens.manualSensor) NotSupported() else {
                    val stops = (ISO_STOPS.filter { it in r.lower..r.upper } + r.lower + r.upper).distinct().sorted()
                    StopSlider(
                        auto = m.isoAuto,
                        onAuto = { vm.updateManual(m.copy(isoAuto = it, iso = if (!it) live.iso.coerceIn(r.lower, r.upper) else m.iso)) },
                        count = stops.size,
                        index = stops.indexOfFirst { it >= (if (m.isoAuto) live.iso else m.iso) }.coerceAtLeast(0),
                        label = { "ISO ${stops[it]}" },
                        onIndex = { vm.updateManual(m.copy(isoAuto = false, iso = stops[it], shutterAuto = m.shutterAuto)) },
                    )
                }
            }
            ProParam.SHUTTER -> {
                val r = lens.exposureRange
                if (r == null || !lens.manualSensor) NotSupported() else {
                    val maxExp = if (isVideo) 1_000_000_000L / fps else r.upper
                    // 동영상: the shutter as a time or as an angle of the frame
                    if (isVideo) ChipRow {
                        val angle = m.shutterAngle > 0f
                        Chip(tx("속도"), !angle) { vm.updateManual(m.copy(shutterAngle = 0f)) }
                        Chip(tx("각도"), angle) {
                            val from = if (m.shutterAuto) live.exposureNs else m.exposureNs
                            vm.updateManual(m.copy(shutterAuto = false, shutterAngle = ShutterAngle.nearest(ShutterAngle.angleOf(from, fps))))
                        }
                        if (angle) Chip("180°", !m.shutterAuto && m.shutterAngle == 180f) { vm.updateManual(m.copy(shutterAuto = false, shutterAngle = 180f)) }
                    }
                    if (isVideo && m.shutterAngle > 0f) {
                        val angles = ShutterAngle.STOPS.filter { ShutterAngle.exposureNs(it, fps) in r.lower..r.upper }
                        val cur = if (m.shutterAuto) ShutterAngle.angleOf(live.exposureNs, fps) else m.shutterAngle
                        if (angles.isNotEmpty()) StopSlider(
                            auto = m.shutterAuto,
                            onAuto = { vm.updateManual(m.copy(shutterAuto = it, shutterAngle = if (it) m.shutterAngle else ShutterAngle.nearest(cur))) },
                            count = angles.size,
                            index = angles.indices.minByOrNull { abs(angles[it] - cur) } ?: 0,
                            label = { ShutterAngle.label(angles[it]) },
                            onIndex = { vm.updateManual(m.copy(shutterAuto = false, shutterAngle = angles[it])) },
                        )
                        return@Column
                    }
                    val stops = SHUTTER_STOPS.filter { it in r.lower..maxExp }.sorted()
                    if (stops.isNotEmpty()) {
                        val cur = if (m.shutterAuto) live.exposureNs else m.exposureNs
                        StopSlider(
                            auto = m.shutterAuto,
                            onAuto = { vm.updateManual(m.copy(shutterAuto = it, exposureNs = if (!it) nearest(stops, live.exposureNs) else m.exposureNs)) },
                            count = stops.size,
                            index = stops.indices.minByOrNull { abs(stops[it] - cur) } ?: 0,
                            label = { LensCaps.fmtShutter(stops[it]) },
                            onIndex = { vm.updateManual(m.copy(shutterAuto = false, exposureNs = stops[it])) },
                        )
                    }
                }
            }
            ProParam.EV -> {
                val r = lens.evRange
                if (r.lower == r.upper) NotSupported() else Column {
                    StopSlider(
                        auto = m.ev == 0,
                        onAuto = { if (it) vm.updateManual(m.copy(ev = 0)) },
                        count = r.upper - r.lower + 1,
                        index = m.ev - r.lower,
                        label = { "%+.1f EV".format((it + r.lower) * lens.evStep) },
                        onIndex = { vm.updateManual(m.copy(ev = it + r.lower)) },
                        autoLabel = "0",
                    )
                    if (m.manualExposure && !m.appMetered) SmallNote(tx("ISO와 셔터가 모두 수동이면 EV 보정이 적용되지 않습니다 (한쪽을 AUTO로 두면 적용)"))
                    ChipRow {
                        Chip(tx("AE 잠금"), m.aeLock) { vm.updateManual(m.copy(aeLock = !m.aeLock)) }
                    }
                }
            }
            ProParam.WB -> Column {
                ChipRow {
                    WbMode.entries.forEach { w -> Chip(w.label, m.wb == w) { vm.updateManual(m.copy(wb = w, kelvin = if (w == WbMode.MANUAL && live.kelvin > 0 && m.wb == WbMode.AUTO) live.kelvin else m.kelvin)) } }
                    Chip(tx("AWB 잠금"), m.awbLock) { vm.updateManual(m.copy(awbLock = !m.awbLock)) }
                }
                if (m.wb == WbMode.MANUAL) {
                    if (!lens.manualPost || !lens.whiteBalance.calibrated) SmallNote(tx("이 렌즈는 정밀 켈빈 제어를 노출하지 않아 가장 가까운 프리셋을 사용합니다"))
                    LabeledSlider(tx("색온도"), m.kelvin.toFloat(), 2000f..10000f, "${m.kelvin}K") { vm.updateManual(m.copy(kelvin = ((it / 50).roundToInt() * 50))) }
                    LabeledSlider(tx("틴트"), m.tint.toFloat(), -50f..50f, "${if (m.tint > 0) "+" else ""}${m.tint}") { vm.updateManual(m.copy(tint = it.roundToInt())) }
                }
            }
            ProParam.FOCUS -> Column {
                ChipRow {
                    FocusMode.entries.forEach { f ->
                        Chip(f.label, m.focus == f) {
                            vm.updateManual(m.copy(focus = f, focusDiopters = if (f == FocusMode.MANUAL) live.focusDiopters else m.focusDiopters))
                        }
                    }
                    Chip(tx("피킹"), vm.assist.peaking) { vm.updateAssist(vm.assist.copy(peaking = !vm.assist.peaking)) }
                }
                if (m.focus == FocusMode.MANUAL) {
                    if (lens.minFocusDiopters <= 0f) NotSupported() else {
                        LabeledSlider(tx("초점 거리"), m.focusDiopters, 0f..lens.minFocusDiopters, fmtFocus(m.focusDiopters)) {
                            vm.updateManual(m.copy(focusDiopters = it))
                        }
                    }
                }
            }
            null -> Unit
        }

        if (values) Row(
            Modifier.fillMaxWidth().padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            val virtual = lens.apertures.size <= 1 && vm.usesVirtual
            ProParam.entries.filter { it != ProParam.APERTURE || lens.apertures.size > 1 || virtual }.forEach { p ->
                val isLocked = lockedReason(vm.exposureProgram, p) != null
                val value = when (p) {
                    ProParam.APERTURE -> if (virtual) dev.procam.camera.VirtualAperture.label(vm.virtualFHere)
                        else if (m.aperture > 0f) "f/${m.aperture}" else "A ${if (live.aperture > 0) "f/${live.aperture}" else "-"}"
                    ProParam.ISO -> if (m.isoAuto) "A ${if (live.iso > 0) live.iso else "-"}" else "${m.iso}"
                    ProParam.SHUTTER -> if (isVideo && m.shutterAngle > 0f && !m.shutterAuto) ShutterAngle.label(m.shutterAngle) else if (m.shutterAuto) "A ${if (live.exposureNs > 0) LensCaps.fmtShutter(live.exposureNs) else "-"}" else LensCaps.fmtShutter(m.exposureNs)
                    ProParam.EV -> "%+.1f".format(m.ev * lens.evStep)
                    ProParam.WB -> when (m.wb) {
                        WbMode.AUTO -> "A ${if (live.kelvin > 0) "${live.kelvin}K" else ""}"
                        WbMode.MANUAL -> "${m.kelvin}K"
                        else -> m.wb.label
                    }
                    ProParam.FOCUS -> if (m.focus == FocusMode.MANUAL) fmtFocus(m.focusDiopters) else m.focus.label
                }
                Column(
                    Modifier.clip(RoundedCornerShape(8.dp)).clickable { sel = if (sel == p) null else p; tool = null }.padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text((if (p == ProParam.APERTURE && virtual) tx("가상 조리개") else p.label) + if (isLocked) " 🔒" else "", color = if (sel == p) Accent else TextDim, fontSize = 10.sp, modifier = Modifier.rotate(rotation))
                    Text(value, color = when { sel == p -> Accent; isLocked -> Ink.copy(alpha = 0.45f); else -> Ink }, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.rotate(rotation))
                }
            }
        }
        if (vm.mode == CaptureMode.PRO_VIDEO) ProToolRow(vm, tool) { t -> tool = if (tool == t) null else t; sel = null }
    }
}

private fun nearest(stops: List<Long>, v: Long): Long = stops.minByOrNull { abs(it - v) } ?: v

fun fmtFocus(d: Float): String = if (d <= 0.02f) "∞" else {
    val cm = 100f / d
    if (cm >= 100f) "%.1fm".format(cm / 100f) else "${cm.roundToInt()}cm"
}

@Composable
private fun StopSlider(
    auto: Boolean,
    onAuto: (Boolean) -> Unit,
    count: Int,
    index: Int,
    label: (Int) -> String,
    onIndex: (Int) -> Unit,
    autoLabel: String = "AUTO",
) {
    if (count <= 0) return
    val idx = index.coerceIn(0, count - 1)
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            autoLabel,
            color = if (auto) Themes.p.chipSelInk else Ink,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(if (auto) Themes.p.chipSel else Chip)
                .clickable { onAuto(!auto) }.padding(horizontal = 10.dp, vertical = 6.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(label(idx), color = if (auto) Color.Gray else Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.width(78.dp), textAlign = TextAlign.Center)
        Slider(
            value = idx.toFloat(),
            onValueChange = { v -> val i = v.roundToInt().coerceIn(0, count - 1); if (i != idx || auto) onIndex(i) },
            valueRange = 0f..(count - 1).coerceAtLeast(1).toFloat(),
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(thumbColor = if (Themes.dark) Ink else Accent, activeTrackColor = (if (Themes.dark) Ink else Accent).copy(alpha = 0.85f), inactiveTrackColor = Ink.copy(alpha = 0.15f)),
        )
    }
}

@Composable
private fun NotSupported() = SmallNote(tx("이 렌즈는 해당 수동 제어를 서드파티 앱에 제공하지 않습니다"))

/**
 * 가상 조리개 f-number picker (also used by the 사진 quick panel). Shows where the segmentation model stands and,
 * while it is on, whether the preview currently finds a subject.
 */
@Composable
fun VirtualApertureControl(vm: CameraViewModel, allowOff: Boolean) {
    val cur = vm.virtualFHere
    ChipRow {
        if (allowOff) Chip(tx("끔"), cur <= 0f) { vm.updateVirtualF(0f) }
        dev.procam.camera.VirtualAperture.STOPS.forEach { f ->
            Chip(dev.procam.camera.VirtualAperture.label(f), abs(cur - f) < 0.05f, enabled = vm.virtualAvailable) { vm.updateVirtualF(f) }
        }
    }
    val note = when {
        !vm.virtualAvailable -> tx("이 기기에서는 가상 조리개를 쓸 수 없습니다 (Google Play 서비스의 피사체 분리 모델 필요).")
        cur > 0f && vm.vaState == dev.procam.camera.VaState.DOWNLOADING -> tx("피사체 분리 모델을 받는 중… (한 번만, Google Play 서비스)")
        cur > 0f && vm.vaState != dev.procam.camera.VaState.READY -> tx("가상 조리개 준비 중…")
        cur > 0f && !vm.vaSubject -> tx("피사체를 찾는 중 – 사람·동물·물건이 화면에 있어야 배경이 흐려집니다.")
        else -> tx("가상 조리개: 피사체를 분리해 배경만 F값만큼 흐립니다 (밝기는 그대로). 숫자가 작을수록 많이 흐립니다. JPEG 사진에 적용되며 RAW·동영상에는 적용되지 않습니다.")
    }
    SmallNote(note)
}

/** Flash brightness for the pro / expert modes (Android 15 FLASH_STRENGTH_LEVEL where the phone supports it). */
@Composable
fun FlashStrengthControl(vm: CameraViewModel) {
    val lens = vm.lens ?: return
    if (!lens.hasFlash) return
    val m = vm.manual
    if (!lens.flashStrength) {
        SmallNote(tx("플래시 밝기: 이 기기는 조절을 지원하지 않습니다 (Android 15 이상 + 제조사 지원 필요)."))
        return
    }
    ChipRow {
        Chip(tx("기본"), m.flashStrength <= 0f) { vm.updateManual(m.copy(flashStrength = 0f)) }
        FLASH_STEPS.forEach { f -> Chip("${(f * 100).toInt()}%", abs(m.flashStrength - f) < 0.01f) { vm.updateManual(m.copy(flashStrength = f)) } }
    }
    val video = vm.mode.isVideo
    SmallNote(when {
        video -> tx("동영상에서는 플래시를 '상시'로 켜면 이 밝기로 비춥니다.")
        m.flash == FlashMode.OFF || m.flash == FlashMode.AUTO -> tx("플래시를 '켜기'나 '상시'로 두면 적용됩니다. 밝기를 정하면 프리플래시 측광 없이 그 세기로 터집니다.")
        else -> txf("플래시가 정한 세기로 터집니다 (최대 {0}단계 중).", if (m.flash == FlashMode.TORCH) lens.flashTorchMax else lens.flashSingleMax)
    })
}

private val FLASH_STEPS = listOf(0.2f, 0.4f, 0.6f, 0.8f, 1f)
