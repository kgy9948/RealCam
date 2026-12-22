package dev.procam.ui


import dev.procam.tx
import dev.procam.txf
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.procam.CameraViewModel
import dev.procam.camera.Aspect
import dev.procam.camera.BitrateLevel
import dev.procam.camera.CaptureMode
import dev.procam.camera.FlashMode
import dev.procam.camera.PhotoFormat
import dev.procam.camera.Processing
import dev.procam.camera.Stabilization
import dev.procam.camera.ToneProfile
import dev.procam.camera.VideoCodec
import dev.procam.camera.VideoRes
import dev.procam.media.VideoRecorder

/**
 * One entry of the quick menu: what it is, its current value as text, and the control that changes it.
 * Each skin lays the same items out its own way (list, accordion, Fn grid, Q column, strip + drum, LCD menu …).
 */
class QuickItem(
    val key: String,
    val label: String,
    val value: String,
    /** Choice chips / slider that change the value (shown when the item is opened). */
    val content: @Composable () -> Unit,
    /** Instead of opening: do this (e.g. open the filter strip). */
    val action: (() -> Unit)? = null,
)

class QuickSpec(val items: List<QuickItem>, val notes: List<String>)

private val SIMPLE_QUICK = setOf("aspect", "night", "timer", "res", "vaspect", "fps")

private fun timerText(t: Int) = if (t == 0) tx("끔") else txf("{0}초", t)

/**
 * The quick-menu items for the current mode. [extras] adds flash and filters (skins whose top bar has no buttons
 * for them); [onFilter] opens the filter strip.
 */
@Composable
fun quickSpec(vm: CameraViewModel, extras: Boolean, onFilter: () -> Unit): QuickSpec {
    val lens = vm.lens
    val items = mutableListOf<QuickItem>()
    val notes = mutableListOf<String>()
    fun add(key: String, label: String, value: String, content: @Composable () -> Unit) { items += QuickItem(key, label, value, content) }
    if (extras) {
        if (lens?.hasFlash == true || vm.screenFlashAvailable) {
            val m = vm.manual
            val opts = when {
                vm.mode.isVideo -> listOf(FlashMode.OFF, FlashMode.TORCH)
                lens?.hasFlash != true -> listOf(FlashMode.OFF, FlashMode.AUTO, FlashMode.ON)
                else -> FlashMode.entries
            }
            add("flash", tx("플래시"), m.flash.label) { opts.forEach { f -> Chip(f.label, m.flash == f) { vm.updateManual(vm.manual.copy(flash = f)) } } }
        }
    }
    when (vm.mode) {
        CaptureMode.NIGHT -> {
            val p = vm.photo
            add("aspect", tx("비율"), p.aspect.label) { Aspect.entries.forEach { a -> Chip(a.label, p.aspect == a) { vm.updatePhoto(p.copy(aspect = a)) } } }
            add("night", tx("밝기"), if (p.nightBright) tx("밝게") else tx("자연스럽게")) {
                Chip(tx("밝게"), p.nightBright) { vm.updatePhoto(p.copy(nightBright = true)) }
                Chip(tx("자연스럽게"), !p.nightBright) { vm.updatePhoto(p.copy(nightBright = false)) }
            }
            add("proc", tx("처리"), if (p.processing == Processing.AI_MAX) tx("AI 최대") else tx("RealCam 합성")) {
                Chip(tx("RealCam 합성"), p.processing != Processing.AI_MAX) { vm.updatePhoto(p.copy(processing = Processing.NATURAL)) }
                Chip(tx("AI 최대"), p.processing == Processing.AI_MAX) { vm.updatePhoto(p.copy(processing = Processing.AI_MAX)) }
            }
            add("timer", tx("타이머"), timerText(p.timerSec)) { listOf(0, 3, 5, 10).forEach { t -> Chip(timerText(t), p.timerSec == t) { vm.updatePhoto(p.copy(timerSec = t)) } } }
            add("mark", tx("꾸미기"), vm.mark.kind.label) { MarkQuickChips(vm) }
            notes += tx("손으로 들면 최대 1/4초 × 15장(약 3초), 폰을 내려놓거나 삼각대에 올리면 자이로가 감지해 최대 1초 × 15장으로 찍습니다.")
        }
        CaptureMode.VIDEO, CaptureMode.PRO_VIDEO -> {
            val v = vm.video
            if (vm.mode == CaptureMode.PRO_VIDEO && vm.expertModes) add("vprog", tx("노출 모드"), vm.exposureProgram.glyph) {
                dev.procam.VIDEO_PROGRAMS.forEach { pg -> Chip(pg.glyph, vm.exposureProgram == pg, enabled = vm.videoProgramAvailable(pg)) { vm.changeVideoProgram(pg) } }
            }
            if (vm.videoPresets.isNotEmpty()) {
                val act = vm.activeVideoPreset
                add("preset", tx("프리셋"), act?.name ?: tx("직접 설정")) {
                    vm.videoPresets.forEach { pr -> Chip(pr.name, pr == act, enabled = !vm.recording) { vm.applyVideoPreset(pr) } }
                }
            }
            val vc = VideoChoice(vm)
            val cur = vc.cur
            // slow motion brings its own size and rate; everything else keeps the usual rows
            val slow = if (v.speed == dev.procam.camera.VideoSpeed.SLOW) vm.slowOption() else null
            if (slow == null) add("res", tx("해상도"), vc.res.label) {
                vc.resolutions.forEach { r -> Chip(r.label + if (vc.forced(r)) " ⚠" else "", r == vc.res) { pickVideo(vm, vc.modes, r, vc.aspect) } }
            }
            if (slow == null) add("vaspect", tx("비율"), vc.aspect.label) {
                VIDEO_ASPECTS.forEach { a -> Chip(a.label, a == vc.aspect, enabled = a in vc.aspects) { pickVideo(vm, vc.modes, vc.res, a) } }
            }
            val fpsNow = vm.activeSpec?.video?.fps ?: v.fps
            if (slow == null) add("fps", tx("프레임"), "$fpsNow") {
                cur?.fps?.forEach { f -> Chip("$f" + if (f in cur.forcedFps) " ⚠" else "", fpsNow == f) { vm.updateVideo(v.copy(fps = f)) } }
            }
            add("speed", tx("속도"), speedText(vm)) { SpeedChips(vm) }
            if (vm.mode == CaptureMode.PRO_VIDEO) {
                add("bitrate", tx("비트레이트"), if (v.customMbps > 0) "${v.customMbps}M" else v.bitrate.label) {
                    BitrateLevel.entries.forEach { b ->
                        val mbps = cur?.let { VideoRecorder.bitrateFor(v.codec.mime, it.size.width, it.size.height, v.fps, b.bitsPerPixel, v.hdr10) / 1_000_000 } ?: 0
                        Chip(if (mbps > 0) "${b.label} ${mbps}M" else b.label, v.customMbps == 0 && v.bitrate == b) { vm.updateVideo(v.copy(bitrate = b, customMbps = 0)) }
                    }
                    if (v.customMbps > 0) Chip("${v.customMbps}M", true) {}
                }
            }
            if (lens?.hlg10 == true && v.speed == dev.procam.camera.VideoSpeed.NORMAL) add("hdr", "HDR", if (v.hdr10) "HLG" else "SDR") {
                Chip("SDR", !v.hdr10) { vm.updateVideo(v.copy(hdr10 = false)) }
                Chip("HLG 10-bit", v.hdr10) { vm.updateVideo(v.copy(hdr10 = true, codec = VideoCodec.HEVC)) }
            }
            fun stabLabel(s: Stabilization) = when (s) { Stabilization.OFF -> tx("끔"); Stabilization.OIS -> "OIS"; Stabilization.STANDARD -> tx("표준"); Stabilization.PREVIEW -> tx("강력") }
            add("stab", tx("손떨림"), stabLabel(v.stabilization)) {
                Stabilization.entries.forEach { s ->
                    Chip(stabLabel(s), v.stabilization == s, enabled = s != Stabilization.PREVIEW || lens?.previewStabilization == true) { vm.updateVideo(v.copy(stabilization = s)) }
                }
            }
            if (vm.mode == CaptureMode.PRO_VIDEO && lens?.toneCurveSupported == true) add("tone", tx("톤"), v.tone.label) {
                ToneProfile.entries.forEach { t -> Chip(t.label, v.tone == t, enabled = !v.hdr10) { vm.updateVideo(v.copy(tone = t)) } }
            }
            if (vm.mode == CaptureMode.PRO_VIDEO && lens?.hasFlash == true) {
                add("fstr", tx("플래시 밝기"), flashStrengthText(vm)) { FlashStrengthControl(vm) }
            }
            if (vm.mode == CaptureMode.VIDEO) notes += tx("비트레이트·톤(Log)은 프로 동영상 모드에서 고릅니다.")
        }
        else -> {
            val p = vm.photo
            val m = vm.mode
            add("aspect", tx("비율"), p.aspect.label) { Aspect.entries.forEach { a -> Chip(a.label, p.aspect == a) { vm.updatePhoto(p.copy(aspect = a)) } } }
            if (m != CaptureMode.AUTO_AI) add("format", tx("형식"), p.format.label) {
                PhotoFormat.entries.forEach { f -> Chip(f.label, p.format == f, enabled = !f.raw || lens?.raw == true) { vm.updatePhoto(p.copy(format = f)) } }
            }
            if (m != CaptureMode.AUTO_AI) {
                val t = vm.tweaks
                add("merge", tx("합성"), if (t.merge) txf("{0}장", t.mergeFrames) else tx("끔")) {
                    val possible = p.format == PhotoFormat.JPEG && !p.hiRes
                    Chip(tx("끔"), !t.merge) { vm.updateTweaks(t.copy(merge = false)) }
                    listOf(4, 8, 12).forEach { n -> Chip(txf("{0}장", n), t.merge && t.mergeFrames == n, enabled = possible) { vm.updateTweaks(t.copy(merge = true, mergeFrames = n)) } }
                }
            }
            if (m.isPro || m == CaptureMode.PHOTO) add("proc", tx("처리"), p.processing.label) {
                listOf(Processing.NATURAL, Processing.STANDARD, Processing.AI_MAX).forEach { pr -> Chip(pr.label, p.processing == pr) { vm.updatePhoto(p.copy(processing = pr)) } }
            }
            add("timer", tx("타이머"), timerText(p.timerSec)) { listOf(0, 3, 5, 10).forEach { t -> Chip(timerText(t), p.timerSec == t) { vm.updatePhoto(p.copy(timerSec = t)) } } }
            if (p.format != PhotoFormat.RAW) add("mark", tx("꾸미기"), vm.mark.kind.label) { MarkQuickChips(vm) }
            lens?.hiResJpegSize()?.let { hi ->
                val mp = "${hi.width.toLong() * hi.height / 1_000_000}MP"
                add("hires", tx("화소"), if (p.hiRes) mp else tx("기본")) {
                    Chip(tx("기본"), !p.hiRes) { vm.updatePhoto(p.copy(hiRes = false)) }
                    Chip(mp, p.hiRes) { vm.updatePhoto(p.copy(hiRes = true)) }
                }
            }
            if (m.isPro && lens?.hasFlash == true) add("fstr", tx("플래시 밝기"), flashStrengthText(vm)) { FlashStrengthControl(vm) }
            // 가상 조리개: 전문 set only (Av · M on a fixed lens, in the pro controls)
            if (vm.usesVirtual) add("va", tx("가상 조리개"),
                if (vm.virtualFHere > 0f) dev.procam.camera.VirtualAperture.label(vm.virtualFHere) else tx("끔")) { VirtualApertureControl(vm, allowOff = m != CaptureMode.APERTURE) }
            when (m) {
                CaptureMode.AUTO_AI -> notes += tx("스마트 촬영 모드: AI 처리·합성(8장 이상)·JPEG를 RealCam이 정합니다. 직접 고르려면 P·Av·Tv·M을 쓰세요.")
                CaptureMode.AUTO -> notes += tx("일반 촬영 모드: 기기 표준 처리 + 합성. 처리 방식(자연스럽게·AI 최대)은 P·Av·Tv·M에서 고릅니다.")
                else -> Unit
            }
        }
    }
    if (extras) items += QuickItem("filter", tx("필터"), vm.currentPreset.name, {}, action = onFilter)
    // RealCam 심플 keeps the quick menu to the few everyday choices
    if (Themes.skin == Skin.SIMPLE) return QuickSpec(items.filter { it.key in SIMPLE_QUICK ||
        it.key == "speed" && vm.video.speed != dev.procam.camera.VideoSpeed.NORMAL }, emptyList())   // the way back to normal speed
    return QuickSpec(items, notes)
}

private fun flashStrengthText(vm: CameraViewModel): String =
    vm.manual.flashStrength.let { if (it <= 0f) tx("기본") else "${(it * 100).toInt()}%" }

/** Chip row that wraps (used by every layout for an opened item). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickOptions(item: QuickItem, modifier: Modifier = Modifier) {
    FlowRow(
        modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) { item.content() }
}

/** Opens [item] (or runs its action). */
private fun open(item: QuickItem, sel: String?, set: (String?) -> Unit) {
    item.action?.let { it(); return }
    set(if (sel == item.key) null else item.key)
}

// ------------------------------------------------------------------ layouts

/** STANDARD: every row open, chips beside the label. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickListLayout(spec: QuickSpec) {
    Column(
        Modifier.padding(horizontal = 10.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(PanelBg).padding(vertical = 10.dp).testTag("quickPanel"),
    ) {
        spec.items.forEach { it ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(it.label, color = TextDim, fontSize = 12.sp, maxLines = 1, softWrap = false,
                    modifier = Modifier.padding(start = 16.dp, end = 8.dp).widthIn(min = 46.dp))
                if (it.action != null) {
                    Row(Modifier.weight(1f).padding(end = 12.dp)) { Chip(it.value + " ›", false) { it.action.invoke() } }
                } else FlowRow(
                    Modifier.weight(1f).padding(end = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) { it.content() }
            }
        }
        spec.notes.forEach { SmallNote(it) }
    }
}

/** GALAXY: settings-list accordion — label left, value right, tap to open its choices underneath. */
@Composable
fun QuickAccordionLayout(spec: QuickSpec) {
    var sel by remember { mutableStateOf<String?>(null) }
    Column(
        Modifier.padding(horizontal = 12.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(CardRadius))
            .background(PanelBg).heightIn(max = 420.dp).frameSafeVerticalScroll(rememberScrollState()).padding(vertical = 6.dp).testTag("quickPanel"),
    ) {
        spec.items.forEachIndexed { i, it ->
            if (i > 0) Box(Modifier.padding(horizontal = 18.dp).fillMaxWidth().height(1.dp).background(Hairline))
            Row(
                Modifier.fillMaxWidth().clickable { open(it, sel) { k -> sel = k } }.padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(it.label, color = Ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Text(it.value, color = Accent, fontSize = 14.sp, maxLines = 1)
                Icon(Icons.Filled.KeyboardArrowDown, null, tint = TextDim,
                    modifier = Modifier.padding(start = 4.dp).size(18.dp).rotate(if (sel == it.key) 180f else if (it.action != null) -90f else 0f))
            }
            if (sel == it.key) QuickOptions(it, Modifier.padding(bottom = 8.dp))
        }
        spec.notes.forEach { SmallNote(it) }
    }
}

/** BANANA: a row of round controls above the shutter; one opens its choices in a strip over the row. */
@Composable
fun QuickControlRowLayout(spec: QuickSpec) {
    var sel by remember { mutableStateOf<String?>(null) }
    val opened = spec.items.firstOrNull { it.key == sel }
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).testTag("quickPanel"), horizontalAlignment = Alignment.CenterHorizontally) {
        if (opened != null) {
            Column(
                Modifier.padding(horizontal = 12.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(GlassBg).padding(vertical = 4.dp),
            ) {
                Text(opened.label, color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 16.dp, top = 6.dp))
                QuickOptions(opened)
            }
            Spacer(Modifier.height(6.dp))
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            spec.items.forEach { it ->
                val on = sel == it.key
                Column(
                    Modifier.width(60.dp).clip(RoundedCornerShape(14.dp)).clickable { open(it, sel) { k -> sel = k } }.padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.size(42.dp).clip(CircleShape).background(if (on) Themes.p.chipSel else Color.Black.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(it.value.take(5), color = if (on) Themes.p.chipSelInk else Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                            maxLines = 1, textAlign = TextAlign.Center)
                    }
                    Text(it.label, color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 3.dp))
                }
            }
        }
    }
}

/** MODERN: drop-down sheet; each item is a title over a connected segmented button group. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickSegmentedLayout(spec: QuickSpec) {
    Column(
        Modifier.padding(horizontal = 12.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp))
            .background(PanelBg).heightIn(max = 440.dp).frameSafeVerticalScroll(rememberScrollState()).padding(vertical = 12.dp).testTag("quickPanel"),
    ) {
        spec.items.forEach { it ->
            Text(it.label, color = TextDim, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 20.dp, top = 6.dp))
            if (it.action != null) {
                Text(it.value + "  ›", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(50))
                        .background(Themes.p.chip).clickable { it.action.invoke() }.padding(horizontal = 16.dp, vertical = 8.dp))
            } else FlowRow(
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(50)).border(1.dp, Themes.p.dim.copy(alpha = 0.5f), RoundedCornerShape(50)).padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) { it.content() }
        }
        spec.notes.forEach { SmallNote(it) }
    }
}

/** MIRAGE: dense Fn grid (6 per row) of label/value cells; the chosen cell's options run along the bottom in orange. */
@Composable
fun QuickFnGridLayout(spec: QuickSpec) {
    var sel by remember { mutableStateOf(spec.items.firstOrNull { it.action == null }?.key) }
    val opened = spec.items.firstOrNull { it.key == sel }
    Column(
        Modifier.padding(horizontal = 6.dp, vertical = 4.dp).fillMaxWidth().background(PanelBg).border(1.dp, Hairline).padding(4.dp).testTag("quickPanel"),
    ) {
        spec.items.chunked(6).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { it ->
                    val on = it.key == sel
                    Column(
                        Modifier.weight(1f).padding(2.dp).height(54.dp).border(if (on) 2.dp else 1.dp, if (on) Accent else Hairline)
                            .background(if (on) Accent.copy(alpha = 0.14f) else Color.Transparent)
                            .clickable { open(it, sel) { k -> sel = k ?: it.key } }.padding(3.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(it.label, color = TextDim, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Clip)
                        Spacer(Modifier.weight(1f))
                        Text(it.value, color = Ink, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                repeat(6 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (opened != null && opened.action == null) {
            Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(1.dp).background(Accent))
            Text(opened.label, color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp, top = 4.dp))
            QuickOptions(opened)
        }
        spec.notes.forEach { SmallNote(it) }
    }
}

/** VERDICT: Q screen — settings down the left edge, the chosen one's choices along the bottom. */
@Composable
fun QuickQLayout(spec: QuickSpec, modifier: Modifier = Modifier) {
    var sel by remember { mutableStateOf(spec.items.firstOrNull { it.action == null }?.key) }
    val opened = spec.items.firstOrNull { it.key == sel }
    Box(modifier.testTag("quickPanel")) {
        Column(
            Modifier.align(Alignment.TopStart).padding(8.dp).width(116.dp).heightIn(max = 400.dp)
                .frameSafeVerticalScroll(rememberScrollState()).background(PanelBg),
        ) {
            Text("Q", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.fillMaxWidth().background(Accent).padding(horizontal = 8.dp, vertical = 3.dp))
            spec.items.forEach { it ->
                val on = it.key == sel
                Column(
                    Modifier.fillMaxWidth().border(if (on) 2.dp else 0.dp, if (on) Accent else Color.Transparent)
                        .clickable { open(it, sel) { k -> sel = k ?: it.key } }.padding(horizontal = 8.dp, vertical = 5.dp),
                ) {
                    Text(it.label, color = TextDim, fontSize = 10.sp, maxLines = 1)
                    Text(it.value, color = if (on) Accent else Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (opened != null && opened.action == null) Column(
            Modifier.align(Alignment.BottomCenter).padding(start = 130.dp, end = 8.dp, bottom = 8.dp).fillMaxWidth().background(PanelBg)
                .border(1.dp, Accent.copy(alpha = 0.6f)).padding(vertical = 4.dp),
        ) {
            Text(opened.label, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp, top = 2.dp))
            QuickOptions(opened)
            spec.notes.forEach { SmallNote(it) }
        }
    }
}

/** EXPERT: one-line Q.MENU strip; the chosen item's values roll in a drum below it. */
@Composable
fun QuickStripLayout(spec: QuickSpec) {
    var sel by remember { mutableStateOf(spec.items.firstOrNull { it.action == null }?.key) }
    val opened = spec.items.firstOrNull { it.key == sel }
    Column(Modifier.fillMaxWidth().background(PanelBg).padding(vertical = 6.dp).testTag("quickPanel")) {
        if (opened != null && opened.action == null) {
            AnimatedContent(opened.key, label = "drum", transitionSpec = { fadeIn() togetherWith fadeOut() }) { k ->
                @Suppress("NAME_SHADOWING") val opened = spec.items.firstOrNull { it.key == k } ?: opened
                Column {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(5.dp).clip(CircleShape).background(Accent))
                        Text(opened.label.uppercase(), color = Ink, fontSize = 11.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Light,
                            modifier = Modifier.padding(start = 6.dp))
                    }
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { opened.content() }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            spec.items.forEach { it ->
                val on = it.key == sel
                Column(
                    Modifier.clickable { open(it, sel) { k -> sel = k ?: it.key } }.padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(it.label, color = TextDim, fontSize = 10.sp, fontWeight = FontWeight.Light, maxLines = 1)
                    Text(it.value, color = Ink, fontSize = 14.sp, fontWeight = if (on) FontWeight.Medium else FontWeight.Light, maxLines = 1)
                    Box(Modifier.padding(top = 3.dp).size(width = 18.dp, height = 2.dp).background(if (on) Accent else Color.Transparent))
                }
            }
        }
        spec.notes.forEach { SmallNote(it) }
    }
}

/** SILHOUETTE: the instruction sheet that came with the camera — serif headings and tick boxes on cream paper. */
@Composable
fun QuickPaperLayout(spec: QuickSpec) {
    val p = Themes.p
    Column(
        Modifier.padding(horizontal = 14.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(p.lcd)
            .border(1.dp, p.lcdInk.copy(alpha = 0.35f), RoundedCornerShape(4.dp)).heightIn(max = 440.dp)
            .frameSafeVerticalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 10.dp).testTag("quickPanel"),
    ) {
        Text(tx("사용 설명서"), color = p.lcdInk, fontSize = 17.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 10.dp))
        Box(Modifier.padding(horizontal = 10.dp, vertical = 4.dp).fillMaxWidth().height(2.dp).background(p.lcdInk.copy(alpha = 0.6f)))
        spec.items.forEachIndexed { i, it ->
            Text("${i + 1}. ${it.label}", color = p.lcdInk, fontSize = 13.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 10.dp, top = 6.dp))
            if (it.action != null) Text(txf("→ {0} (눌러서 고르기)", it.value), color = p.lcdInk, fontSize = 13.sp, fontFamily = FontFamily.Serif,
                modifier = Modifier.padding(start = 16.dp).clickable { it.action.invoke() }.padding(4.dp))
            else androidx.compose.runtime.CompositionLocalProvider(LocalInkOverride provides p.lcdInk) { QuickOptions(it, Modifier.padding(start = 4.dp)) }
        }
        spec.notes.forEach { Text("※ " + keepAll(it), color = p.lcdInk.copy(alpha = 0.75f), fontSize = 11.sp, fontFamily = FontFamily.Serif,
            lineHeight = 15.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)) }
    }
}

/** FIND: Q grid of 4 square tiles per row; the open tile's choices appear under the grid. */
@Composable
fun QuickTileGridLayout(spec: QuickSpec) {
    var sel by remember { mutableStateOf<String?>(null) }
    val opened = spec.items.firstOrNull { it.key == sel }
    Column(
        Modifier.padding(horizontal = 10.dp, vertical = 6.dp).fillMaxWidth().background(PanelBg).border(1.dp, Hairline)
            .padding(6.dp).testTag("quickPanel"),
    ) {
        spec.items.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { it ->
                    val on = it.key == sel
                    BoxWithConstraints(Modifier.weight(1f).padding(3.dp)) {
                        Column(
                            Modifier.fillMaxWidth().height(maxWidth.coerceAtMost(86.dp)).background(if (on) Themes.p.chipSel else Themes.p.chip)
                                .clickable { open(it, sel) { k -> sel = k } }.padding(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(it.label.uppercase(), color = if (on) Themes.p.chipSelInk.copy(alpha = 0.7f) else TextDim, fontSize = 9.sp,
                                letterSpacing = 0.6.sp, maxLines = 1)
                            Spacer(Modifier.weight(1f))
                            Text(it.value, color = if (on) Themes.p.chipSelInk else Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                maxLines = 2, textAlign = TextAlign.Center, lineHeight = 14.sp)
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (opened != null) QuickOptions(opened)
        spec.notes.forEach { SmallNote(it) }
    }
}

/** CERAMIC: monospace LCD menu with a ▶ cursor; the cursor line's choices show as LCD cells. */
@Composable
fun QuickLcdLayout(spec: QuickSpec) {
    val p = Themes.p
    var sel by remember { mutableStateOf(spec.items.firstOrNull { it.action == null }?.key) }
    Column(
        Modifier.padding(horizontal = 14.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(p.lcd)
            .border(3.dp, p.plate, RoundedCornerShape(6.dp)).heightIn(max = 440.dp).frameSafeVerticalScroll(rememberScrollState())
            .padding(10.dp).testTag("quickPanel"),
    ) {
        Text("[ MENU ]", color = p.lcdInk, fontSize = 13.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        spec.items.forEach { it ->
            val on = it.key == sel
            Row(
                Modifier.fillMaxWidth().clickable { open(it, sel) { k -> sel = k } }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (on) "▶" else " ", color = p.lcdInk, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                Text(it.label.padEnd(6, '　').take(6), color = p.lcdInk, fontFamily = FontFamily.Monospace, fontSize = 13.sp,
                    modifier = Modifier.padding(start = 4.dp).weight(1f))
                Text(":" + it.value, color = p.lcdInk, fontFamily = FontFamily.Monospace, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            if (on && it.action == null) QuickOptions(it, Modifier.padding(start = 10.dp))
        }
        spec.notes.forEach { Text("* " + keepAll(it), color = p.lcdInk.copy(alpha = 0.8f), fontFamily = FontFamily.Monospace, fontSize = 10.sp, lineHeight = 14.sp) }
    }
}
