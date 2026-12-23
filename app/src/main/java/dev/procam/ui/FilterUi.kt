package dev.procam.ui


import dev.procam.tx
import dev.procam.txf
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.procam.CameraViewModel
import dev.procam.camera.CaptureMode
import dev.procam.filter.FilterCategory
import dev.procam.filter.FilterParams
import dev.procam.filter.FilterPreset
import dev.procam.filter.FilterPresets
import dev.procam.filter.Rgb
import kotlin.math.abs
import kotlin.math.roundToInt

// ------------------------------------------------------------------ strip

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FilterStrip(vm: CameraViewModel, onEdit: () -> Unit) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val current = vm.currentPreset
    var cat by remember { mutableStateOf(current.category) }
    var actionsFor by remember { mutableStateOf<String?>(null) }

    val items: List<FilterPreset> = when (cat) {
        FilterCategory.MINE -> buildList {
            if (!vm.customParams.isIdentity) vm.presetById(CameraViewModel.CUSTOM_ID)?.let { add(it) }
            vm.userPresets.forEach { add(it.asPreset()) }
        }
        FilterCategory.LAB -> FilterPresets.lab
        else -> FilterPresets.all.filter { it.category == cat }
    }

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp).clip(RoundedCornerShape(20.dp))
            .background(PanelBg).padding(vertical = 8.dp),
    ) {
        // category tabs + import
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterCategory.entries.filter { it != FilterCategory.LAB || vm.lab.labPresets }.forEach { c ->
                val sel = c == cat
                Text(
                    c.label + if (c == FilterCategory.MINE && vm.userPresets.isNotEmpty()) " ${vm.userPresets.size}" else "",
                    color = if (sel) Ink else TextDim, fontSize = 12.sp,
                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(if (sel) Chip else Color.Transparent)
                        .clickable { cat = c; actionsFor = null }.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.size(32.dp).clip(CircleShape).clickable { dev.procam.LockCamera.inApp(ctx, null) { vm.importCode(clipboard.getText()?.text); cat = FilterCategory.MINE } },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.ContentPaste, tx("가져오기"), tint = Ink, modifier = Modifier.size(18.dp)) }
        }
        Spacer(Modifier.height(6.dp))
        val fling = rememberFrameSafeFling()
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            flingBehavior = fling,
            modifier = Modifier.fillMaxWidth().trackFling(fling, vertical = false).padding(horizontal = 12.dp),
        ) {
            if (cat == FilterCategory.MINE) {
                item(key = "new") {
                    Tile(tx("새로 만들기"), null, selected = false, onClick = onEdit, onLongClick = onEdit) {
                        Icon(Icons.Filled.Add, null, tint = Ink, modifier = Modifier.size(22.dp))
                    }
                }
            }
            items(items, key = { it.id }) { f ->
                Tile(f.name, f, selected = vm.filterId == f.id,
                    onClick = { if (vm.filterId == f.id) actionsFor = if (actionsFor == f.id) null else f.id else { vm.selectFilter(f.id); actionsFor = null } },
                    onLongClick = { vm.selectFilter(f.id); actionsFor = f.id })
            }
        }
        if (cat == FilterCategory.MINE && items.isEmpty()) {
            SmallNote(tx("‘새로 만들기’로 나만의 룩을 만들거나, 친구가 보낸 코드를 복사한 뒤 ⧉(가져오기)를 누르세요."))
        }

        val act = actionsFor
        if (act != null) {
            val isUser = vm.userPresets.any { it.id == act }
            ChipRow {
                Chip(tx("편집"), false) { actionsFor = null; onEdit() }
                Chip(tx("공유"), false) { vm.shareTextFor(act)?.let { shareText(ctx, it, tx("프리셋 공유")) } }
                if (!isUser) Chip(tx("내 프리셋으로 복제"), false) { dev.procam.LockCamera.inApp(ctx, null) { vm.duplicateToUser(act); cat = FilterCategory.MINE; actionsFor = null } }
                if (isUser || act == CameraViewModel.CUSTOM_ID) Chip(tx("삭제"), false) {
                    dev.procam.LockCamera.inApp(ctx, null) {
                        if (act == CameraViewModel.CUSTOM_ID) vm.selectFilter(FilterPresets.ORIGINAL.id) else vm.deleteUserPreset(act)
                        actionsFor = null
                    }
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.weight(1f)) {
                if (vm.filterId != FilterPresets.ORIGINAL.id) {
                    LabeledSlider(tx("강도"), vm.filterIntensity, 0f..1f, "${(vm.filterIntensity * 100).toInt()}%") { vm.setIntensity(it) }
                } else SmallNote(tx("수학적 색 변환만 사용 · AI·장면 인식 없음"))
            }
            Text(
                tx("편집"), color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(end = 12.dp).clip(RoundedCornerShape(50)).background(Chip)
                    .clickable(onClick = onEdit).padding(horizontal = 14.dp, vertical = 7.dp),
            )
        }
        val note = when {
            vm.mode.isVideo && vm.video.hdr10 -> tx("10-bit HDR은 센서 원본으로 기록 (필터는 미리보기만)")
            vm.mode.isVideo && !vm.video.filterInVideo -> tx("클린 기록 경로 사용 중 (필터는 미리보기만)")
            current.note.isNotEmpty() -> current.note
            else -> null
        }
        note?.let { SmallNote(it) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Tile(
    name: String,
    preset: FilterPreset?,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    icon: (@Composable () -> Unit)? = null,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(66.dp).clip(RoundedCornerShape(12.dp)).combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        val shape = RoundedCornerShape(14.dp)
        Box(
            Modifier.size(48.dp).clip(shape)
                .background(if (preset != null) swatchBrush(preset) else Brush.linearGradient(listOf(Chip, Chip)))
                .border(if (selected) 2.dp else 0.dp, if (selected) Ink else Color.Transparent, shape),
            contentAlignment = Alignment.Center,
        ) {
            if (icon != null) icon()
            else if (preset != null && preset.params.grain >= 0.2f) {
                Text("•••", color = Color.White.copy(alpha = 0.55f), fontSize = 9.sp, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp))
            }
        }
        Spacer(Modifier.height(4.dp))
        // Two lines so "UltraMax 400" / "새로 만들기" show in full instead of being cut at the tile edge.
        Text(keepAll(name), color = if (selected) Ink else TextDim, fontSize = 10.sp, lineHeight = 12.sp, maxLines = 2,
            textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
    }
}

/** Swatch: the preset's shadow → highlight character as a diagonal gradient. */
private fun swatchBrush(p: FilterPreset): Brush {
    val base = Color(p.swatch)
    val prm = p.params
    fun tone(c: Rgb, l: Float) = Color(
        (l + (c.r - 0.5f) * 1.6f).coerceIn(0f, 1f), (l + (c.g - 0.5f) * 1.6f).coerceIn(0f, 1f), (l + (c.b - 0.5f) * 1.6f).coerceIn(0f, 1f),
    )
    val dark = if (prm.split > 0.05f) tone(prm.shadowColor, 0.22f) else base.copy(red = base.red * 0.45f, green = base.green * 0.45f, blue = base.blue * 0.45f)
    return Brush.linearGradient(listOf(dark, base))
}

// ------------------------------------------------------------------ editor

private enum class EditTab(val label: String) { TONE(tx("톤")), COLOR(tx("색")), GRAIN(tx("그레인")), EFFECT(tx("효과")), MONO(tx("흑백")) }

/**
 * Full look editor. Changes render live in the viewfinder; ‘적용’ keeps them as the unnamed “편집됨” look,
 * ‘저장’ names it as a preset that can be shared.
 */
@Composable
fun LookEditor(vm: CameraViewModel) {
    val e = vm.editor ?: return
    val p = e.draft
    var tab by remember { mutableStateOf(EditTab.TONE) }
    var naming by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf(if (e.editingId != null) e.baseName else "") }
    fun set(n: FilterParams) = vm.updateDraft(n)
    BackHandler { if (naming) naming = false else vm.cancelEditor() }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val landscape = maxWidth > maxHeight
        val sheet = if (landscape) Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(maxWidth * 0.5f)
        else Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = maxHeight * 0.6f)
        Column(
            sheet.clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = if (landscape) 22.dp else 0.dp))
                .background(CardBg.copy(alpha = 0.97f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(top = 10.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tx("룩 편집"), color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text(txf("기반: {0}", e.baseName), color = TextDim, fontSize = 11.sp, maxLines = 1)
                }
                Chip(tx("취소"), false) { vm.cancelEditor() }
                Spacer(Modifier.width(6.dp))
                Chip(tx("적용"), false) { vm.applyDraft() }
                Spacer(Modifier.width(6.dp))
                Chip(tx("저장"), true) { naming = !naming }
            }
            if (naming) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = name, onValueChange = { name = it.take(40) }, singleLine = true,
                        placeholder = { Text(tx("프리셋 이름"), color = TextDim) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { vm.saveDraft(name, overwrite = false) }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Ink, unfocusedTextColor = Ink,
                            focusedBorderColor = Accent, unfocusedBorderColor = Hairline, cursorColor = Accent,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Chip(tx("새로 저장"), true) { vm.saveDraft(name, overwrite = false) }
                        if (e.editingId != null) { Spacer(Modifier.height(4.dp)); Chip(tx("덮어쓰기"), false) { vm.saveDraft(name, overwrite = true) } }
                    }
                }
            }
            ChipRow(Modifier.padding(top = 4.dp)) {
                EditTab.entries.forEach { t -> Chip(t.label, tab == t) { tab = t } }
                Chip(tx("초기화"), false) { set(FilterParams.IDENTITY) }
            }
            Column(Modifier.fillMaxWidth().frameSafeVerticalScroll(rememberScrollState()).padding(bottom = 18.dp)) {
                when (tab) {
                    EditTab.TONE -> {
                        Adj(tx("노출"), p.exposure, -2f..2f) { set(p.copy(exposure = it)) }
                        Adj(tx("대비"), p.contrast, -1f..1f) { set(p.copy(contrast = it)) }
                        Adj(tx("하이라이트"), p.highlights, -1f..1f) { set(p.copy(highlights = it)) }
                        Adj(tx("섀도"), p.shadows, -1f..1f) { set(p.copy(shadows = it)) }
                        Adj(tx("필름 커브"), p.filmCurve, 0f..1f) { set(p.copy(filmCurve = it)) }
                        Adj(tx("페이드"), p.fade, 0f..1f) { set(p.copy(fade = it)) }
                    }
                    EditTab.COLOR -> {
                        Adj(tx("색온도"), p.temperature, -1f..1f) { set(p.copy(temperature = it)) }
                        Adj(tx("틴트"), p.tint, -1f..1f) { set(p.copy(tint = it)) }
                        Adj(tx("채도"), p.saturation, -1f..1f) { set(p.copy(saturation = it)) }
                        Adj(tx("자연 채도"), p.vibrance, -1f..1f) { set(p.copy(vibrance = it)) }
                        Adj(tx("섀도 채도"), p.shadowSat, -1f..1f) { set(p.copy(shadowSat = it)) }
                        Adj(tx("하이라이트 채도"), p.highlightSat, -1f..1f) { set(p.copy(highlightSat = it)) }
                        SectionLabel(tx("스플릿 토닝"))
                        val (sh, ss) = p.shadowColor.toneHueStrength()
                        val (hh, hs) = p.highlightColor.toneHueStrength()
                        HueSlider(tx("섀도 색"), sh) { set(p.copy(shadowColor = Rgb.tone(it, maxOf(ss, 0.5f)), split = if (p.split < 0.05f) 0.4f else p.split)) }
                        Adj(tx("섀도 강도"), ss, 0f..1f) { set(p.copy(shadowColor = Rgb.tone(sh, it))) }
                        HueSlider(tx("하이라이트 색"), hh) { set(p.copy(highlightColor = Rgb.tone(it, maxOf(hs, 0.5f)), split = if (p.split < 0.05f) 0.4f else p.split)) }
                        Adj(tx("하이라이트 강도"), hs, 0f..1f) { set(p.copy(highlightColor = Rgb.tone(hh, it))) }
                        Adj(tx("스플릿 양"), p.split, 0f..1f) { set(p.copy(split = it)) }
                        SectionLabel(tx("채널 믹서 (필름 염료 반응)"))
                        Adj(tx("빨강"), p.mixR.r - 1f, -0.3f..0.3f) { set(p.copy(mixR = mixRow(0, 1f + it))) }
                        Adj(tx("초록"), p.mixG.g - 1f, -0.3f..0.3f) { set(p.copy(mixG = mixRow(1, 1f + it))) }
                        Adj(tx("파랑"), p.mixB.b - 1f, -0.3f..0.3f) { set(p.copy(mixB = mixRow(2, 1f + it))) }
                    }
                    EditTab.GRAIN -> {
                        Adj(tx("양"), p.grain, 0f..1f) { set(p.copy(grain = it)) }
                        Adj(tx("크기"), p.grainSize, 0.5f..3f, center = 1f) { set(p.copy(grainSize = it)) }
                        Adj(tx("거칠기"), p.grainRough, 0f..1f, center = 0.5f) { set(p.copy(grainRough = it)) }
                        Adj(tx("컬러 그레인"), p.grainColor, 0f..1f) { set(p.copy(grainColor = it)) }
                        SectionLabel(tx("필름 입자 프리셋"))
                        ChipRow {
                            GRAIN_LOOKS.forEach { (label, g) ->
                                Chip(label, abs(p.grain - g[0]) < 0.01f && abs(p.grainSize - g[1]) < 0.01f) {
                                    set(p.copy(grain = g[0], grainSize = g[1], grainRough = g[2], grainColor = g[3]))
                                }
                            }
                        }
                        SmallNote(tx("입자 크기는 화면 높이 기준이라 미리보기·사진·영상에서 같은 크기로 보입니다. 영상에서는 프레임마다 새로 생성됩니다."))
                    }
                    EditTab.EFFECT -> {
                        Adj(tx("할레이션"), p.halation, 0f..1f) { set(p.copy(halation = it)) }
                        Adj(tx("비네팅"), p.vignette, 0f..1f) { set(p.copy(vignette = it)) }
                        Adj(tx("선명도"), p.sharpen, 0f..1f) { set(p.copy(sharpen = it)) }
                        SmallNote(tx("할레이션: 시네마 필름처럼 밝은 빛 주변에 붉은 번짐을 만듭니다."))
                    }
                    EditTab.MONO -> {
                        Adj(tx("흑백"), p.mono, 0f..1f) { set(p.copy(mono = it)) }
                        SectionLabel(tx("흑백 컬러 필터"))
                        ChipRow {
                            MONO_FILTERS.forEach { (label, mix) -> Chip(label, p.monoMix == mix) { set(p.copy(monoMix = mix, mono = if (p.mono < 0.5f) 1f else p.mono)) } }
                        }
                        SectionLabel(tx("컬러 포인트 · 한 색만 남기기"))
                        Adj(tx("나머지 색 지우기"), p.keep, 0f..1f) { set(p.copy(keep = it)) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.padding(start = 14.dp).size(14.dp).clip(CircleShape).background(Color.hsv(p.keepHue % 360f, 0.85f, 0.95f)))
                            Box(Modifier.weight(1f)) {
                                LabeledSlider(tx("남길 색"), p.keepHue, 0f..360f, "${p.keepHue.roundToInt()}°") {
                                    set(p.copy(keepHue = it, keep = if (p.keep == 0f) 1f else p.keep))
                                }
                            }
                        }
                        LabeledSlider(tx("색 범위"), p.keepWidth, 6f..70f, "±${p.keepWidth.roundToInt()}°") { set(p.copy(keepWidth = it)) }
                        ChipRow {
                            KEEP_HUES.forEach { (label, h) ->
                                Chip(label, p.keep > 0f && kotlin.math.abs(p.keepHue - h) < 1f) { set(p.copy(keep = if (p.keep == 0f) 1f else p.keep, keepHue = h)) }
                            }
                        }
                        SmallNote(tx("고른 색 계열만 컬러로 남고 나머지는 회색이 됩니다. 흰색·회색처럼 채도가 낮은 부분은 항상 회색입니다."))
                    }
                }
            }
        }
    }
}

private val KEEP_HUES = listOf(tx("빨강") to 0f, tx("주황") to 28f, tx("노랑") to 55f, tx("초록") to 115f, tx("하늘") to 195f, tx("파랑") to 225f, tx("보라") to 275f, tx("분홍") to 330f)

private val GRAIN_LOOKS = listOf(
    "ISO 100" to floatArrayOf(0.07f, 0.65f, 0.25f, 0.15f),
    "ISO 400" to floatArrayOf(0.25f, 1.05f, 0.45f, 0.3f),
    "ISO 800" to floatArrayOf(0.38f, 1.3f, 0.6f, 0.4f),
    "ISO 3200" to floatArrayOf(0.65f, 1.8f, 0.85f, 0.35f),
    "16mm" to floatArrayOf(0.5f, 2.3f, 0.7f, 0.5f),
)

private val MONO_FILTERS = listOf(
    tx("없음") to Rgb.LUMA,
    tx("빨강") to Rgb(0.6f, 0.32f, 0.08f),
    tx("노랑") to Rgb(0.42f, 0.48f, 0.1f),
    tx("초록") to Rgb(0.2f, 0.7f, 0.1f),
    tx("파랑") to Rgb(0.15f, 0.35f, 0.5f),
)

/** Channel-mixer row that boosts one channel and borrows evenly from the others (keeps neutrals neutral). */
private fun mixRow(ch: Int, k: Float): Rgb {
    val o = (1f - k) / 2f
    return when (ch) { 0 -> Rgb(k, o, o); 1 -> Rgb(o, k, o); else -> Rgb(o, o, k) }
}

@Composable
private fun SectionLabel(t: String) {
    Text(t, color = TextDim, fontSize = 11.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 2.dp))
}

@Composable
private fun Adj(name: String, v: Float, range: ClosedFloatingPointRange<Float>, center: Float = 0f, onChange: (Float) -> Unit) {
    val shown = if (range.endInclusive >= 2f) "%.2f".format(v) else "%+d".format(((v - center) * 100).roundToInt())
    LabeledSlider(name, v, range, shown) { x -> onChange(if (abs(x - center) < (range.endInclusive - range.start) * 0.015f) center else x) }
}

@Composable
private fun HueSlider(name: String, hue: Float, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val c = Rgb.tone(hue, 1f)
        Box(Modifier.padding(start = 14.dp).size(10.dp).clip(CircleShape)
            .background(Color(((c.r - 0.5f) * 3f + 0.5f).coerceIn(0f, 1f), ((c.g - 0.5f) * 3f + 0.5f).coerceIn(0f, 1f), ((c.b - 0.5f) * 3f + 0.5f).coerceIn(0f, 1f))))
        Box(Modifier.weight(1f)) { LabeledSlider(name, hue, 0f..360f, "${hue.roundToInt()}°", onChange) }
    }
}
