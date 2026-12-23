package dev.procam.ui

import dev.procam.LockCamera
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.procam.CameraViewModel
import dev.procam.camera.AudioInput
import dev.procam.camera.AudioMath
import dev.procam.camera.CaptureMode
import dev.procam.camera.FalseBand
import dev.procam.camera.GridType
import dev.procam.camera.LapseMath
import dev.procam.camera.MoveMath
import dev.procam.camera.MovePoint
import dev.procam.camera.PeakColor
import dev.procam.camera.PeakLevel
import dev.procam.camera.SlowMotion
import dev.procam.camera.TimecodeMode
import dev.procam.camera.VideoSpeed
import dev.procam.filter.Lut
import dev.procam.media.StorageInfo
import dev.procam.tx
import dev.procam.txf
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/*
 * 전문가 녹화 도구: the controls shared by the pro panel (one tap from the shutter), the quick menu and the settings.
 * Everything is a plain chip / slider, so it takes the shape of the theme it is shown in.
 */

// ------------------------------------------------------------------ 촬영 속도

fun speedText(vm: CameraViewModel): String = when (vm.video.speed) {
    VideoSpeed.NORMAL -> vm.video.speed.label
    VideoSpeed.SLOW -> vm.slowOption()?.let { "${it.fps}→${SlowMotion.playFps(vm.video.fps)}" } ?: VideoSpeed.NORMAL.label
    VideoSpeed.LAPSE -> txf("{0}초", LapseMath.label(vm.video.lapseSec))
}

/** Speed chips and, for the chosen speed, its rates / intervals. Goes inside a wrapping chip row. */
@Composable
fun SpeedChips(vm: CameraViewModel) {
    val v = vm.video
    val slow = vm.slowOptions()
    val free = !vm.recording
    VideoSpeed.entries.forEach { s ->
        Chip(s.label, v.speed == s, enabled = free && (s != VideoSpeed.SLOW || slow.isNotEmpty())) { vm.updateVideo(v.copy(speed = s)) }
    }
    when (v.speed) {
        VideoSpeed.SLOW -> {
            val cur = vm.slowOption()
            slow.forEach { o -> Chip(o.label, o == cur, enabled = free) { vm.updateVideo(v.copy(slowW = o.size.width, slowH = o.size.height, slowFps = o.fps)) } }
        }
        VideoSpeed.LAPSE -> LapseMath.OPTIONS.forEach { sec ->
            Chip(txf("{0}초", LapseMath.label(sec)), v.lapseSec == sec, enabled = free) { vm.updateVideo(v.copy(lapseSec = sec)) }
        }
        VideoSpeed.NORMAL -> Unit
    }
}

fun speedNote(vm: CameraViewModel): String {
    val v = vm.video
    val play = SlowMotion.playFps(v.fps)
    return when (v.speed) {
        VideoSpeed.NORMAL -> if (vm.slowOptions().isEmpty()) tx("이 렌즈는 슬로 모션에 쓸 빠른 프레임을 앱에 제공하지 않습니다.") else tx("슬로 모션과 타임랩스는 소리 없이 기록합니다.")
        VideoSpeed.SLOW -> vm.slowOption()?.let { o ->
            txf("{0}fps로 찍어 {1}fps로 재생합니다 ({2}배 느리게). 소리 · 필터 · LUT는 들어가지 않습니다.", o.fps, play, "%.1f".format(o.fps / play.toFloat()).removeSuffix(".0")) +
                if (o.highSpeed) tx(" 이 속도에서는 노출이 자동입니다.") else ""
        } ?: tx("이 렌즈는 슬로 모션에 쓸 빠른 프레임을 앱에 제공하지 않습니다.")
        VideoSpeed.LAPSE -> txf("{0}초마다 한 장면씩 담아 {1}배 빠르게 재생합니다. 10분을 찍으면 {2}초짜리 영상이 됩니다. 소리는 없습니다.", LapseMath.label(v.lapseSec),
            LapseMath.speedUp(v.lapseSec, play), LapseMath.clipMs(600_000, v.lapseSec, play) / 1000)
    }
}

// ------------------------------------------------------------------ 화면 보조

/** On / off chips of the aids drawn over the picture (none of them is recorded). */
@Composable
fun MonitorChips(vm: CameraViewModel) {
    val a = vm.assist
    Chip(tx("제브라"), a.zebra) { vm.updateAssist(a.copy(zebra = !a.zebra)) }
    Chip(tx("피킹"), a.peaking) { vm.updateAssist(a.copy(peaking = !a.peaking)) }
    Chip(tx("폴스 컬러"), a.falseColor) { vm.updateAssist(a.copy(falseColor = !a.falseColor)) }
    Chip(tx("히스토그램"), a.histogram) { vm.updateAssist(a.copy(histogram = !a.histogram)) }
    Chip(tx("격자"), a.grid) { vm.updateAssist(a.copy(grid = !a.grid)) }
    Chip(tx("안전 영역"), a.safeArea) { vm.updateAssist(a.copy(safeArea = !a.safeArea)) }
    Chip(tx("수평계"), a.level) { vm.updateAssist(a.copy(level = !a.level)) }
    if (vm.mode.isVideo) {
        Chip(tx("오디오 미터"), a.audioMeter) { vm.updateAssist(a.copy(audioMeter = !a.audioMeter)) }
        Chip(tx("상태 표시"), a.statusStrip) { vm.updateAssist(a.copy(statusStrip = !a.statusStrip)) }
    }
}

fun monitorText(vm: CameraViewModel): String {
    val a = vm.assist
    val n = listOf(a.zebra, a.peaking, a.falseColor, a.histogram, a.grid, a.safeArea, a.level, a.audioMeter, a.statusStrip).count { it }
    return if (n == 0) tx("끔") else txf("{0}개", n)
}

/** LUT picker: none, the built-in one, imported ones, import. */
@Composable
fun LutChips(vm: CameraViewModel, manage: Boolean = false) {
    val a = vm.assist
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { vm.importLut(it) }
    val fixed = vm.recording && a.lutInVideo
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Chip(tx("LUT 없음"), a.lut.isEmpty(), enabled = !fixed) { vm.updateAssist(a.copy(lut = "")) }
    vm.luts.forEach { l -> Chip(l.name, a.lut == l.id, enabled = !fixed) { vm.updateAssist(a.copy(lut = l.id)) } }
    Chip(tx("불러오기"), false, enabled = !vm.recording) {
        LockCamera.inApp(ctx, null) { try { pick.launch(arrayOf("*/*")) } catch (_: Throwable) { vm.toast(tx("파일 선택 화면을 열 수 없습니다")) } }
    }
    if (a.lut.isNotEmpty()) Chip(tx("녹화에 입히기"), a.lutInVideo, enabled = !vm.recording) { vm.updateAssist(a.copy(lutInVideo = !a.lutInVideo)) }
    if (manage && a.lut.isNotEmpty() && a.lut != Lut.LOG709) Chip(tx("이 LUT 삭제"), false, enabled = !vm.recording) { vm.deleteLut(a.lut) }
}

fun lutNote(vm: CameraViewModel): String {
    val a = vm.assist
    val direct = vm.activeSpec?.video?.direct == true
    return when {
        a.lut.isEmpty() -> tx(".cube 파일을 불러와 동영상 화면에 색을 입혀 봅니다. Log로 찍을 때는 'RealCam Log → Rec.709'로 보통 화면처럼 볼 수 있습니다.")
        a.lutInVideo && direct -> tx("10-bit HDR과 슬로 모션에는 LUT를 입힐 수 없어 화면에만 보입니다.")
        a.lutInVideo -> tx("보이는 색 그대로 녹화합니다.")
        else -> tx("화면에만 입히고, 녹화 파일은 원래 색으로 남깁니다.")
    }
}

// ------------------------------------------------------------------ 오디오

@Composable
fun AudioControls(vm: CameraViewModel, inputs: Boolean = true) {
    val v = vm.video
    if (inputs) ChipRow { AudioInput.entries.forEach { i -> Chip(i.label, v.audio == i, enabled = !vm.recording) { vm.updateVideo(v.copy(audio = i)) } } }
    if (v.audio != AudioInput.OFF) {
        LabeledSlider(tx("녹음 음량"), v.audioGainDb.toFloat(), AudioMath.MIN_DB.toFloat()..AudioMath.MAX_DB.toFloat(),
            if (v.audioGainDb == 0) tx("0 dB (원래대로)") else "%+d dB".format(v.audioGainDb)) { vm.setAudioGain(it.roundToInt()) }
        ChipRow {
            Chip(tx("오디오 미터"), vm.assist.audioMeter) { vm.updateAssist(vm.assist.copy(audioMeter = !vm.assist.audioMeter)) }
            Chip("0 dB", v.audioGainDb == 0) { vm.setAudioGain(0) }
        }
        if (!vm.recordsSound) SmallNote(tx("슬로 모션과 타임랩스는 소리 없이 기록합니다."))
    }
}

// ------------------------------------------------------------------ 초점 · 줌 이동

@Composable
fun MoveControls(vm: CameraViewModel) {
    val lens = vm.lens ?: return
    fun text(p: MovePoint?): String = if (p == null) tx("비어 있음") else
        "${dev.procam.camera.LensCaps.fmtZoom(p.zoom * lens.relZoom)}×" + if (lens.minFocusDiopters > 0f) " · ${fmtFocus(p.focus)}" else ""
    @Composable
    fun point(name: String, a: Boolean, p: MovePoint?) = Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(name, color = if (vm.moveProgress >= 0f && vm.moveTarget == name[0]) Accent else Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(text(p), color = if (p == null) TextDim else Ink, fontSize = 12.sp, maxLines = 1, modifier = Modifier.weight(1f))
        Chip(tx("여기로 지정"), false) { vm.storeMovePoint(a) }
        Chip(txf("{0}로 이동", name), vm.moveProgress >= 0f && vm.moveTarget == name[0], enabled = p != null) { vm.startMove(a) }
    }
    Column(Modifier.testTag("moveControls")) {
        point("A", true, vm.moveA)
        point("B", false, vm.moveB)
        ChipRow {
            MoveMath.SECONDS.forEach { s -> Chip(txf("{0}초", s), vm.moveSec == s) { vm.moveSec = s } }
            if (vm.moveProgress >= 0f) Chip(tx("멈춤"), true) { vm.cancelMove() }
            else if (vm.moveA != null || vm.moveB != null) Chip(tx("지우기"), false) { vm.clearMovePoints() }
        }
        SmallNote(if (lens.minFocusDiopters > 0f) tx("줌과 초점을 맞추고 A, 다시 맞추고 B로 지정하면 두 지점 사이를 부드럽게 오갑니다. 녹화 중에도 됩니다.")
            else tx("이 렌즈는 초점이 고정이라 줌만 움직입니다."))
    }
}

// ------------------------------------------------------------------ over the picture

/** 폴스 컬러 legend: what each colour stands for. */
@Composable
fun FalseColorLegend(modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.5f)).padding(horizontal = 7.dp, vertical = 5.dp).testTag("falseLegend"),
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        FalseBand.entries.reversed().forEach { b ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).clip(RoundedCornerShape(2.dp)).background(Color(b.argb)))
                Text(b.label, color = Color.White, fontSize = 9.sp, maxLines = 1, modifier = Modifier.padding(start = 5.dp))
            }
        }
    }
}

/** 안전 영역: 90 % (picture) and 80 % (titles) of the frame. */
@Composable
fun SafeAreaOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        for ((k, alpha) in listOf(0.9f to 0.75f, 0.8f to 0.45f)) {
            val w = size.width * k; val h = size.height * k
            drawRect(Color.White.copy(alpha = alpha), Offset((size.width - w) / 2, (size.height - h) / 2), Size(w, h), style = Stroke(1.dp.toPx()))
        }
        val c = Offset(size.width / 2, size.height / 2)
        val arm = 7.dp.toPx()
        drawLine(Color.White.copy(alpha = 0.6f), Offset(c.x - arm, c.y), Offset(c.x + arm, c.y), 1.dp.toPx())
        drawLine(Color.White.copy(alpha = 0.6f), Offset(c.x, c.y - arm), Offset(c.x, c.y + arm), 1.dp.toPx())
    }
}

/** Timecode, room left, battery, temperature and the level meter: a small block under the histogram, only what is switched on. */
@Composable
fun MonitorBlock(vm: CameraViewModel, modifier: Modifier = Modifier) {
    if (!vm.mode.isVideo) return
    val a = vm.assist
    val meter = a.audioMeter && vm.recordsSound
    val tc = a.timecode != TimecodeMode.OFF
    if (!meter && !tc && !a.statusStrip) return
    Column(modifier.width(132.dp).clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 7.dp, vertical = 5.dp).testTag("monitorBlock"),
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (tc) TimecodeText(vm)
        if (a.statusStrip) {
            val white = Color.White.copy(alpha = 0.92f)
            @Composable fun line(t: String, warn: Boolean = false) = Text(t, color = if (warn) Color(0xFFFFB74D) else white, fontSize = 10.sp, lineHeight = 13.sp, maxLines = 1)
            if (vm.freeBytes >= 0) {
                val left = vm.videoSecondsLeft
                line(txf("{0} · {1} 남음", StorageInfo.sizeText(vm.freeBytes), StorageInfo.durationText(left)), left < 30 * 60)
            }
            vm.battery?.let { b ->
                line(txf("배터리 {0}%", b.percent) + (if (b.charging) " ⚡" else "") + if (b.celsius > 0f) " · %.0f°C".format(b.celsius) else "",
                    b.percent <= 15 && !b.charging || b.celsius >= 43f)
            }
            if (vm.thermal >= android.os.PowerManager.THERMAL_STATUS_MODERATE)
                line(if (vm.thermal >= android.os.PowerManager.THERMAL_STATUS_SEVERE) tx("발열 심함") else tx("발열 있음"), true)
        }
        if (meter) LevelMeter(vm)
    }
}

@Composable
private fun TimecodeText(vm: CameraViewModel) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(50); now = System.currentTimeMillis() } }
    Text(vm.timecodeText(now), color = if (vm.recording) Color(0xFFFF6B6B) else Color.White, fontSize = 13.sp, fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.testTag("timecode"))
}

/** Two bars (left, right) from -60 to 0 dB: green, yellow above -18, red above -6; a tick holds the last peak. */
@Composable
private fun LevelMeter(vm: CameraViewModel) {
    val p = vm.audioPeaks
    val h = vm.audioHold
    val db = AudioMath.db(maxOf(h.first, h.second)).roundToInt()
    val name = tx("오디오 미터")
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics { contentDescription = name; stateDescription = "$db dB" }) {
        Canvas(Modifier.weight(1f).height(13.dp)) {
            val bh = (size.height - 3.dp.toPx()) / 2
            val yellow = AudioMath.bar(0.1259f); val red = AudioMath.bar(0.5012f)   // -18 dB, -6 dB
            listOf(p.first to h.first, p.second to h.second).forEachIndexed { i, (v, hold) ->
                val y = i * (bh + 3.dp.toPx())
                drawRect(Color.White.copy(alpha = 0.18f), Offset(0f, y), Size(size.width, bh))
                val b = AudioMath.bar(v)
                fun seg(from: Float, to: Float, c: Color) { if (b > from) drawRect(c, Offset(size.width * from, y), Size(size.width * (minOf(b, to) - from), bh)) }
                seg(0f, yellow, Color(0xFF66BB6A)); seg(yellow, red, Color(0xFFFFD54F)); seg(red, 1f, Color(0xFFEF5350))
                val hx = AudioMath.bar(hold) * size.width
                if (hx > 2f) drawRect(if (hold > 0.5012f) Color(0xFFEF5350) else Color.White, Offset(hx - 2f, y), Size(2f, bh))
            }
        }
        Text(if (db <= -60) "-∞" else "$db", color = Color.White, fontSize = 9.sp, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 5.dp).width(18.dp))
    }
}

/** "What will be recorded" for the two special speeds, at the top of the picture while not recording. */
@Composable
fun SpeedBadge(vm: CameraViewModel) {
    val r = vm.activeSpec?.video?.recorder ?: return
    val t = when {
        r.stretch != 1f -> txf("슬로 모션 {0}fps → {1}fps", r.captureFps, r.playFps)
        r.lapse -> txf("타임랩스 {0}초 간격 · {1}배", LapseMath.label(r.lapseSec), LapseMath.speedUp(r.lapseSec, r.playFps))
        else -> return
    }
    Text(t, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(GlassBg).padding(horizontal = 10.dp, vertical = 4.dp).testTag("speedBadge"))
}

// ------------------------------------------------------------------ the pro panel's second row

internal enum class ProTool(val label: String) { MONITOR(tx("화면 보조")), LUT("LUT"), AUDIO(tx("오디오")), MOVE(tx("초점 · 줌 이동")) }

/** 프로 동영상: tools beside the exposure values, one row right above the shutter. */
@Composable
internal fun ProToolRow(vm: CameraViewModel, sel: ProTool?, onPick: (ProTool) -> Unit) {
    val a = vm.assist
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp).testTag("proTools"), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ProTool.entries.forEach { t ->
            val inUse = when (t) {
                ProTool.MONITOR -> a.zebra || a.peaking || a.falseColor || a.safeArea
                ProTool.LUT -> a.lut.isNotEmpty()
                ProTool.AUDIO -> a.audioMeter || vm.video.audioGainDb != 0
                ProTool.MOVE -> vm.moveA != null || vm.moveB != null
            }
            val on = sel == t
            Text(t.label, color = if (on) Themes.p.chipSelInk else if (inUse) Accent else Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.weight(if (t == ProTool.LUT) 0.6f else 1f).clip(RoundedCornerShape(10.dp)).background(if (on) Themes.p.chipSel else Chip)
                    .clickable { onPick(t) }.testTag("tool_${t.name}").padding(vertical = 7.dp))
        }
    }
}

@Composable
internal fun ProToolBody(vm: CameraViewModel, tool: ProTool) {
    when (tool) {
        ProTool.MONITOR -> ChipRow { MonitorChips(vm) }
        ProTool.LUT -> Column { ChipRow { LutChips(vm) }; SmallNote(lutNote(vm)) }
        ProTool.AUDIO -> Column { AudioControls(vm) }
        ProTool.MOVE -> MoveControls(vm)
    }
}
