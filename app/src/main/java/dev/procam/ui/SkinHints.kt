package dev.procam.ui

import dev.procam.tx
import dev.procam.txf
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.procam.CameraViewModel
import dev.procam.camera.CaptureMode

/*
 * Per-theme look and place of two small viewfinder helpers:
 *  - the night hint ("어두워요 · 야간 모드" in the dark, the night plan in night mode),
 *  - the tap adjust sliders (밝기 = AE compensation, 그림자 = shadow lift) shown after a focus tap.
 * Every skin gets its own combination of place, shape, slider drawing, labels and font.
 */

/** Where a helper sits over the viewfinder. BOTTOM* go in the column above the zoom bar; the rest float. */
enum class HintPlace { BOTTOM, BOTTOM_START, BOTTOM_END, RIGHT, TOP, TOP_END }

enum class NightLead { MOON, DOT, LED, NONE }

/** What the suggestion says (the night plan in night mode is the same text in every skin). */
enum class NightWords { FULL, SHORT, CAPS, WARN, PROMPT, LCD, PAPER, LOW, TOAST }

class NightSpec(
    val place: HintPlace,
    val shape: Shape,
    val bg: Color,
    val border: Color?,
    val ink: Color,
    val icon: Color,
    val words: NightWords = NightWords.FULL,
    val lead: NightLead = NightLead.MOON,
    val font: FontFamily = FontFamily.Default,
    val size: TextUnit = 12.sp,
    val weight: FontWeight = FontWeight.Medium,
    /** Icon in a button with a small label under it (only for the suggestion). */
    val stack: Dp = 0.dp,
)

/** How a slider is drawn. */
enum class SlideLook { LINE, BLOCK, THICK, SUN, RULER, LEVEL, SEGMENTS, LEDS, WHEEL, TEXT, STRIPES, KNOB, GLASS }

enum class AdjLabel { ICON, TEXT, SHORT }

class AdjustSpec(
    val place: HintPlace,
    val look: SlideLook,
    val bg: Color,
    val border: Color?,
    val shape: Shape,
    val ink: Color,
    val accent: Color,
    val track: Color,
    val label: AdjLabel = AdjLabel.ICON,
    val font: FontFamily = FontFamily.Default,
    val title: Boolean = false,
    /** Numbers / ± at the ends of the scale. */
    val marks: Boolean = false,
) {
    val vertical: Boolean get() = place == HintPlace.RIGHT
}

private val Smoke = Color(0x6B000000)
private val Ink9 = Color(0xE6000000)

fun nightSpec(s: Skin): NightSpec {
    val p = Themes.p
    return when (s) {
        Skin.STANDARD -> NightSpec(HintPlace.BOTTOM, RoundedCornerShape(50), Smoke, null, Color.White, Color(0xFFFFD54F))
        Skin.SIMPLE -> NightSpec(HintPlace.BOTTOM_END, CircleShape, p.panel, p.hairline, p.ink, p.accent, NightWords.SHORT, stack = 44.dp)
        Skin.PRO -> NightSpec(HintPlace.TOP_END, RoundedCornerShape(3.dp), Color(0x99000000), p.accent, p.accent, p.accent, NightWords.CAPS,
            font = FontFamily.Monospace, size = 11.sp, weight = FontWeight.Bold)
        Skin.GALAXY -> NightSpec(HintPlace.RIGHT, CircleShape, Color(0x66000000), null, Color.White, p.accent, NightWords.SHORT, stack = 44.dp)
        Skin.GALAXY_CLASSIC -> NightSpec(HintPlace.BOTTOM_START, RoundedCornerShape(4.dp), Color(0x99000000), Color(0x55FFFFFF), Color.White, Color.White,
            size = 11.sp)
        Skin.BANANA -> NightSpec(HintPlace.TOP_END, CircleShape, Color(0x59000000), null, p.accent, p.accent, NightWords.SHORT, stack = 40.dp)
        Skin.BANANA_CLASSIC -> NightSpec(HintPlace.BOTTOM, RoundedCornerShape(10.dp), Color(0xFFD9DCE1), Color(0xFF8A8F99), Color(0xFF22252A),
            Color(0xFF3A5BA0), weight = FontWeight.SemiBold)
        Skin.MODERN -> NightSpec(HintPlace.BOTTOM, RoundedCornerShape(8.dp), p.panel, p.hairline, p.ink, p.accent, NightWords.WARN, size = 13.sp)
        Skin.MIRAGE_CLASSIC -> NightSpec(HintPlace.BOTTOM, RoundedCornerShape(8.dp), Color(0xD915161A), Color(0x66C8CACE), Color.White, p.accent, NightWords.WARN, size = 12.sp)
        Skin.ATELIER -> NightSpec(HintPlace.BOTTOM, RoundedCornerShape(14.dp), p.panel, p.accent.copy(alpha = 0.55f), p.ink, p.accent, NightWords.FULL,
            NightLead.DOT, FontFamily.Serif, 13.sp, FontWeight.Normal)
        Skin.MIRAGE -> NightSpec(HintPlace.TOP_END, RoundedCornerShape(2.dp), Color(0xB3000000), p.accent, Color.White, p.accent, NightWords.WARN, size = 11.sp)
        Skin.VERDICT -> NightSpec(HintPlace.BOTTOM_START, RectangleShape, Color(0xCC000000), p.accent, Color.White, Color.White, NightWords.WARN,
            size = 11.sp, weight = FontWeight.Bold)
        Skin.EXPERT -> NightSpec(HintPlace.TOP_END, RectangleShape, Color.Transparent, null, Color.White, p.accent, NightWords.CAPS,
            lead = NightLead.DOT, font = p.font, weight = FontWeight.SemiBold)
        Skin.EXPERT_LITE -> NightSpec(HintPlace.BOTTOM_END, RoundedCornerShape(6.dp), Color(0xE6202020), p.accent, Color.White, p.accent, NightWords.SHORT)
        Skin.MEDIUM -> NightSpec(HintPlace.RIGHT, RoundedCornerShape(14.dp), p.panel, null, p.ink, p.accent, NightWords.SHORT, stack = 58.dp)
        Skin.SNAP -> NightSpec(HintPlace.BOTTOM_START, RoundedCornerShape(50), Color(0x66000000), p.accent, p.accent, p.accent, NightWords.CAPS,
            font = FontFamily.Monospace, weight = FontWeight.Bold)
        Skin.YELLOW -> NightSpec(HintPlace.TOP_END, RoundedCornerShape(4.dp), Color(0xCC000000), null, p.accent, p.accent, NightWords.SHORT, stack = 40.dp)
        Skin.PANEL -> NightSpec(HintPlace.BOTTOM, RoundedCornerShape(2.dp), Color(0xE6101418), p.accent, Color.White, p.accent, NightWords.WARN)
        Skin.SILHOUETTE -> NightSpec(HintPlace.BOTTOM, RoundedCornerShape(2.dp), Color(0xF2F1E9D8), Color(0xFF6B5843), Color(0xFF3B2F22), Color(0xFF3B2F22),
            NightWords.PAPER, font = FontFamily.Serif)
        Skin.FIND -> NightSpec(HintPlace.RIGHT, CircleShape, p.plate, p.dim, p.ink, p.accent, NightWords.SHORT, stack = 44.dp)
        Skin.CERAMIC -> NightSpec(HintPlace.BOTTOM_END, RoundedCornerShape(3.dp), p.lcd, Color.Black, p.lcdInk, p.lcdInk, NightWords.LCD,
            lead = NightLead.NONE, font = FontFamily.Monospace, weight = FontWeight.Bold)
        Skin.PRISM -> NightSpec(HintPlace.BOTTOM_START, CircleShape, Color(0xFF2E7D32), Color(0xFF1B5E20), Color.White, Color.White, NightWords.SHORT, stack = 42.dp)
        Skin.METAL -> NightSpec(HintPlace.TOP_END, RoundedCornerShape(2.dp), Color(0xE61C1C1C), Color(0xFF8C8C8C), Color(0xFFE0E0E0), Color(0xFFFF3B30),
            NightWords.LOW, lead = NightLead.LED, font = FontFamily.Monospace, size = 11.sp, weight = FontWeight.Bold)
        Skin.HALF -> NightSpec(HintPlace.BOTTOM, RoundedCornerShape(50), p.plate, p.dim, p.ink, p.accent, font = p.font)
        Skin.INSTANT -> NightSpec(HintPlace.BOTTOM_END, CircleShape, p.accent, Color.White, Color.White, Color.White, NightWords.SHORT, stack = 50.dp)
        Skin.TILE -> NightSpec(HintPlace.BOTTOM_END, RoundedCornerShape(8.dp), p.panel, p.hairline, p.ink, p.accent, NightWords.TOAST)
        Skin.TERMINAL -> NightSpec(HintPlace.BOTTOM_START, RectangleShape, Color(0xCC000000), null, Color(0xFF8AE234), p.accent, NightWords.PROMPT,
            lead = NightLead.NONE, font = FontFamily.Monospace)
        Skin.GLASS -> NightSpec(HintPlace.TOP_END, RoundedCornerShape(50), Color(0x33FFFFFF), Color(0x66FFFFFF), Color.White, Color.White)
    }
}

fun adjustSpec(s: Skin): AdjustSpec {
    val p = Themes.p
    val w = Color.White
    return when (s) {
        Skin.STANDARD -> AdjustSpec(HintPlace.BOTTOM, SlideLook.LINE, Smoke, null, RoundedCornerShape(18.dp), w, w, w.copy(alpha = 0.25f))
        Skin.SIMPLE -> AdjustSpec(HintPlace.BOTTOM, SlideLook.THICK, p.panel, null, RoundedCornerShape(24.dp), p.ink, p.accent, p.chip)
        Skin.PRO -> AdjustSpec(HintPlace.RIGHT, SlideLook.RULER, Color(0x99000000), p.accent.copy(alpha = 0.5f), RoundedCornerShape(4.dp), p.accent,
            p.accent, w.copy(alpha = 0.55f), AdjLabel.SHORT, FontFamily.Monospace)
        Skin.GALAXY -> AdjustSpec(HintPlace.BOTTOM, SlideLook.SUN, Color.Transparent, null, RectangleShape, w, Color(0xFFFFD54F), w.copy(alpha = 0.6f))
        Skin.GALAXY_CLASSIC -> AdjustSpec(HintPlace.TOP, SlideLook.BLOCK, Color(0x99000000), Color(0x55FFFFFF), RoundedCornerShape(4.dp), w, w,
            w.copy(alpha = 0.3f), AdjLabel.TEXT)
        Skin.BANANA -> AdjustSpec(HintPlace.RIGHT, SlideLook.SUN, Color.Transparent, null, RectangleShape, p.accent, p.accent, p.accent.copy(alpha = 0.45f))
        Skin.BANANA_CLASSIC -> AdjustSpec(HintPlace.BOTTOM, SlideLook.KNOB, Color(0xE6D9DCE1), Color(0xFF8A8F99), RoundedCornerShape(10.dp),
            Color(0xFF22252A), Color(0xFF3A5BA0), Color(0xFF9AA0AA), AdjLabel.TEXT)
        Skin.MODERN -> AdjustSpec(HintPlace.TOP, SlideLook.THICK, p.panel, null, RoundedCornerShape(16.dp), p.ink, p.accent, p.chip, AdjLabel.TEXT)
        Skin.MIRAGE_CLASSIC -> AdjustSpec(HintPlace.BOTTOM, SlideLook.BLOCK, Color(0xD915161A), Color(0x66C8CACE), RoundedCornerShape(8.dp), w, p.accent,
            w.copy(alpha = 0.3f), AdjLabel.TEXT, title = true)
        Skin.ATELIER -> AdjustSpec(HintPlace.RIGHT, SlideLook.KNOB, p.panel, p.accent.copy(alpha = 0.5f), RoundedCornerShape(14.dp), p.ink, p.accent,
            p.ink.copy(alpha = 0.3f), AdjLabel.ICON, FontFamily.Serif)
        Skin.MIRAGE -> AdjustSpec(HintPlace.BOTTOM, SlideLook.RULER, Color(0xB3000000), null, RoundedCornerShape(2.dp), w, p.accent, w.copy(alpha = 0.7f),
            AdjLabel.SHORT, marks = true)
        Skin.VERDICT -> AdjustSpec(HintPlace.TOP, SlideLook.LEVEL, Color(0xCC000000), null, RectangleShape, w, p.accent, w.copy(alpha = 0.8f),
            AdjLabel.SHORT, marks = true)
        Skin.EXPERT -> AdjustSpec(HintPlace.RIGHT, SlideLook.RULER, Color.Transparent, null, RectangleShape, w, p.accent, w.copy(alpha = 0.85f),
            AdjLabel.SHORT, p.font)
        Skin.EXPERT_LITE -> AdjustSpec(HintPlace.BOTTOM, SlideLook.BLOCK, Color(0xE6202020), null, RoundedCornerShape(6.dp), w, p.accent,
            w.copy(alpha = 0.25f), AdjLabel.TEXT)
        Skin.MEDIUM -> AdjustSpec(HintPlace.BOTTOM, SlideLook.THICK, p.panel, null, RoundedCornerShape(14.dp), p.ink, p.accent, p.chip, AdjLabel.TEXT)
        Skin.SNAP -> AdjustSpec(HintPlace.TOP, SlideLook.LINE, Color(0x80000000), p.accent, RoundedCornerShape(50), p.accent, p.accent,
            p.accent.copy(alpha = 0.3f), AdjLabel.SHORT, FontFamily.Monospace)
        Skin.YELLOW -> AdjustSpec(HintPlace.RIGHT, SlideLook.LEVEL, Color(0xCC000000), null, RoundedCornerShape(4.dp), w, p.accent, w.copy(alpha = 0.7f),
            AdjLabel.SHORT)
        Skin.PANEL -> AdjustSpec(HintPlace.BOTTOM, SlideLook.SEGMENTS, Color(0xE6101418), p.accent, RoundedCornerShape(2.dp), w, p.accent,
            w.copy(alpha = 0.15f), AdjLabel.TEXT)
        Skin.SILHOUETTE -> AdjustSpec(HintPlace.BOTTOM, SlideLook.LINE, Color(0xF2F1E9D8), Color(0xFF6B5843), RoundedCornerShape(2.dp),
            Color(0xFF3B2F22), Color(0xFF8C3B1E), Color(0x553B2F22), AdjLabel.TEXT, FontFamily.Serif)
        Skin.FIND -> AdjustSpec(HintPlace.TOP, SlideLook.RULER, p.plate.copy(alpha = 0.94f), p.dim, RoundedCornerShape(6.dp), p.ink, p.accent,
            p.ink.copy(alpha = 0.6f), AdjLabel.TEXT, p.font, marks = true)
        Skin.CERAMIC -> AdjustSpec(HintPlace.BOTTOM, SlideLook.SEGMENTS, p.lcd, Color.Black, RoundedCornerShape(3.dp), p.lcdInk, p.lcdInk,
            p.lcdInk.copy(alpha = 0.15f), AdjLabel.SHORT, FontFamily.Monospace)
        Skin.PRISM -> AdjustSpec(HintPlace.RIGHT, SlideLook.BLOCK, p.plate.copy(alpha = 0.94f), p.dim, RoundedCornerShape(6.dp), p.ink, Color(0xFF2E7D32),
            p.ink.copy(alpha = 0.25f), AdjLabel.ICON)
        Skin.METAL -> AdjustSpec(HintPlace.BOTTOM, SlideLook.LEDS, Color(0xE61C1C1C), Color(0xFF8C8C8C), RoundedCornerShape(2.dp), Color(0xFFE0E0E0),
            Color(0xFFFF3B30), Color(0xFF4A4A4A), AdjLabel.SHORT, FontFamily.Monospace)
        Skin.HALF -> AdjustSpec(HintPlace.RIGHT, SlideLook.WHEEL, p.plate.copy(alpha = 0.94f), p.dim, RoundedCornerShape(8.dp), p.ink, p.accent,
            p.ink.copy(alpha = 0.5f), AdjLabel.ICON)
        Skin.INSTANT -> AdjustSpec(HintPlace.BOTTOM, SlideLook.STRIPES, p.panel, null, RoundedCornerShape(24.dp), p.ink, p.accent, p.chip, AdjLabel.ICON)
        Skin.TILE -> AdjustSpec(HintPlace.TOP, SlideLook.LINE, p.panel, p.hairline, RoundedCornerShape(8.dp), p.ink, p.accent, p.ink.copy(alpha = 0.25f),
            AdjLabel.TEXT, title = true)
        Skin.TERMINAL -> AdjustSpec(HintPlace.BOTTOM, SlideLook.TEXT, Color(0xCC000000), null, RectangleShape, Color(0xFF8AE234), p.accent,
            Color(0xFF8AE234).copy(alpha = 0.4f), AdjLabel.SHORT, FontFamily.Monospace)
        Skin.GLASS -> AdjustSpec(HintPlace.RIGHT, SlideLook.GLASS, Color.Transparent, null, RectangleShape, w, w.copy(alpha = 0.85f), w.copy(alpha = 0.18f))
    }
}

// ------------------------------------------------------------------ night hint

/** Night hint of the current skin, if it belongs at [places]. */
@Composable
fun SkinNightHint(vm: CameraViewModel, places: Set<HintPlace>, modifier: Modifier = Modifier) {
    if (vm.nightProgress != null || vm.recording) return
    val spec = nightSpec(Themes.skin)
    if (spec.place !in places) return
    val plan: String?
    when {
        vm.mode == CaptureMode.NIGHT && vm.aiExtensionActive -> plan = tx("삼성 야간 처리 (AI 최대)")
        vm.mode == CaptureMode.NIGHT -> {
            val p = vm.nightPlanPreview()
            val sec = p?.let { ((it.totalMs + 500) / 1000).coerceAtLeast(1) }
            plan = (if (vm.onTripod) tx("삼각대 감지") else tx("손으로 들고")) + (sec?.let { txf(" · 약 {0}초", it) } ?: "")
        }
        // 스냅샷 / SLR show shooting info instead of the picture: the hint would cover it
        vm.suggestNight && !vm.mode.holdView -> plan = null
        else -> return
    }
    val go = { vm.changeMode(CaptureMode.NIGHT) }
    val align = when (spec.place) {
        HintPlace.BOTTOM_START -> Alignment.CenterStart
        HintPlace.BOTTOM_END -> Alignment.CenterEnd
        else -> Alignment.Center
    }
    val outer = when (spec.place) {
        HintPlace.BOTTOM, HintPlace.BOTTOM_START, HintPlace.BOTTOM_END -> Modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(bottom = 4.dp)
        else -> Modifier
    }
    Box(modifier.then(outer).testTag("nightHint"), contentAlignment = align) {
        if (plan == null && spec.stack > 0.dp) NightStack(spec, go)
        else if (plan == null && spec.words == NightWords.TOAST) NightToast(spec, go)
        else NightRow(spec, plan ?: nightWords(spec.words), if (plan == null) go else null)
    }
}

private fun nightWords(w: NightWords): String = when (w) {
    NightWords.FULL -> tx("어두워요 · 야간 모드")
    NightWords.SHORT -> tx("야간")
    NightWords.CAPS -> "NIGHT"
    NightWords.WARN -> tx("어두움 · 야간 모드 권장")
    NightWords.PROMPT -> "$ night-mode? [Y/n]"
    NightWords.LCD -> "NIGHT ?"
    NightWords.PAPER -> tx("어두운 곳에서는 야간 모드")
    NightWords.LOW -> "LOW LIGHT · NIGHT"
    NightWords.TOAST -> tx("어두워요 · 야간 모드")
}

@Composable
private fun NightLeadMark(spec: NightSpec, size: Dp = 15.dp) {
    when (spec.lead) {
        NightLead.MOON -> Icon(Icons.Filled.NightsStay, null, tint = spec.icon, modifier = Modifier.size(size))
        NightLead.DOT -> Box(Modifier.size(8.dp).clip(CircleShape).background(spec.icon))
        NightLead.LED -> Canvas(Modifier.size(10.dp)) {
            drawCircle(spec.icon.copy(alpha = 0.35f), this.size.minDimension / 2f)
            drawCircle(spec.icon, this.size.minDimension / 3.2f)
        }
        NightLead.NONE -> return
    }
    Spacer(Modifier.width(6.dp))
}

@Composable
private fun NightRow(spec: NightSpec, text: String, onClick: (() -> Unit)?) {
    Row(
        Modifier.clip(spec.shape).background(spec.bg)
            .then(if (spec.border != null) Modifier.border(1.dp, spec.border, spec.shape) else Modifier)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = if (spec.bg == Color.Transparent) 4.dp else 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NightLeadMark(spec)
        Text(text, color = spec.ink, fontSize = spec.size, fontWeight = spec.weight, fontFamily = spec.font, maxLines = 1,
            style = if (spec.bg.alpha < 0.3f) TextStyle(shadow = Shadow(Color.Black, Offset(0f, 1f), 4f)) else TextStyle.Default)
    }
}

/** Round / square key with the moon, its label underneath. */
@Composable
private fun NightStack(spec: NightSpec, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick).padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(spec.stack).clip(spec.shape).background(spec.bg)
                .then(if (spec.border != null) Modifier.border(1.dp, spec.border, spec.shape) else Modifier),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.NightsStay, tx("야간"), tint = spec.icon, modifier = Modifier.size(spec.stack * 0.5f)) }
        Spacer(Modifier.height(3.dp))
        Text(nightWords(spec.words), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, fontFamily = spec.font, maxLines = 1,
            style = TextStyle(shadow = Shadow(Color.Black, Offset(0f, 1f), 4f)))
    }
}

/** Desktop notification card. */
@Composable
private fun NightToast(spec: NightSpec, onClick: () -> Unit) {
    Column(
        Modifier.width(230.dp).clip(spec.shape).background(spec.bg)
            .then(if (spec.border != null) Modifier.border(1.dp, spec.border, spec.shape) else Modifier)
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 9.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.NightsStay, null, tint = spec.icon, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(6.dp))
            Text("RealCam", color = spec.ink.copy(alpha = 0.7f), fontSize = 10.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(4.dp))
        Text(tx("어두워요. 야간 모드로 찍을까요?"), color = spec.ink, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Text(tx("야간 모드로"), color = spec.icon, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.align(Alignment.End).padding(top = 4.dp))
    }
}

// ------------------------------------------------------------------ tap adjust

/** Brightness + shadows after a focus tap, in the current skin's look. Shown only when the skin puts it at [places]. */
@Composable
fun SkinTapAdjust(vm: CameraViewModel, places: Set<HintPlace>, modifier: Modifier = Modifier) {
    val spec = adjustSpec(Themes.skin)
    if (spec.place !in places) return
    val evR = vm.tapBrightnessRange()
    val ev = vm.tapBrightnessEv
    val sh = vm.tapShadows
    val evText = (if (ev > 0.04f) "+" else "") + "%.1f".format(ev)
    val shText = (if (sh > 0.004f) "+" else "") + (sh * 100).toInt()
    val hasEv = evR.endInclusive > evR.start
    val showReset = sh != 0f || vm.manual.ev != 0
    val measurer = rememberTextMeasurer()
    val boxMod = Modifier.clip(spec.shape).background(spec.bg)
        .then(if (spec.border != null) Modifier.border(1.dp, spec.border, spec.shape) else Modifier)
    @Composable
    fun label(bright: Boolean) {
        when (spec.label) {
            AdjLabel.ICON -> Icon(if (bright) Icons.Filled.WbSunny else Icons.Filled.Contrast, if (bright) tx("밝기") else tx("그림자"),
                tint = spec.ink, modifier = Modifier.size(16.dp))
            AdjLabel.TEXT -> Text(if (bright) tx("밝기") else tx("그림자"), color = spec.ink, fontSize = 11.sp, fontFamily = spec.font,
                fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
            AdjLabel.SHORT -> Text(if (bright) "EV" else "SHDW", color = spec.ink, fontSize = 10.sp, fontFamily = spec.font,
                fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        }
    }
    @Composable
    fun reset(m: Modifier) {
        Text(tx("초기화"), color = spec.ink.copy(alpha = 0.85f), fontSize = 11.sp, fontWeight = FontWeight.Medium, fontFamily = spec.font,
            modifier = m.clip(RoundedCornerShape(50)).clickable { vm.resetTapAdjust() }.padding(horizontal = 8.dp, vertical = 2.dp))
    }
    val textStyle = TextStyle(color = spec.ink, fontSize = 11.sp, fontFamily = spec.font, fontWeight = FontWeight.Medium,
        shadow = if (spec.bg.alpha < 0.3f) Shadow(Color.Black, Offset(0f, 1f), 4f) else null)
    if (spec.vertical) {
        Column(modifier.padding(end = 10.dp).then(boxMod).padding(horizontal = 8.dp, vertical = 10.dp).testTag("tapAdjust"),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (hasEv) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    label(true); Spacer(Modifier.height(6.dp))
                    SkinSlider(spec, ev, evR, true, measurer) { vm.setTapBrightness(it) }
                    Spacer(Modifier.height(6.dp)); Text(evText, style = textStyle, maxLines = 1)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    label(false); Spacer(Modifier.height(6.dp))
                    SkinSlider(spec, sh, -1f..1f, true, measurer) { vm.changeTapShadows(it) }
                    Spacer(Modifier.height(6.dp)); Text(shText, style = textStyle, maxLines = 1)
                }
            }
            if (showReset) { Spacer(Modifier.height(6.dp)); reset(Modifier) }
        }
        return
    }
    val outer = if (spec.place == HintPlace.TOP) modifier.padding(top = 10.dp).widthIn(max = 360.dp).fillMaxWidth().padding(horizontal = 22.dp)
        else modifier.fillMaxWidth().padding(horizontal = 28.dp).padding(bottom = 6.dp)
    Column(outer.then(boxMod).padding(horizontal = 12.dp, vertical = 4.dp).testTag("tapAdjust")) {
        if (spec.title) {
            Row(Modifier.padding(top = 4.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(tx("밝기 · 그림자"), color = spec.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (showReset) reset(Modifier)
            }
        }
        @Composable
        fun row(bright: Boolean, v: Float, r: ClosedFloatingPointRange<Float>, t: String, set: (Float) -> Unit) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(when { spec.label == AdjLabel.ICON -> 18.dp; spec.label == AdjLabel.TEXT && dev.procam.L.en -> 66.dp; else -> 40.dp })) { label(bright) }
                SkinSlider(spec, v, r, false, measurer, Modifier.weight(1f).padding(horizontal = 6.dp), set)
                Text(t, style = textStyle, maxLines = 1, softWrap = false, textAlign = TextAlign.End, modifier = Modifier.width(34.dp))
            }
        }
        if (hasEv) row(true, ev, evR, evText) { vm.setTapBrightness(it) }
        row(false, sh, -1f..1f, shText) { vm.changeTapShadows(it) }
        if (showReset && !spec.title) reset(Modifier.align(Alignment.End))
    }
}

/**
 * One slider in a skin's drawing. Values run left → right, or bottom → top when [vertical]; the filled part runs
 * from 0 to the value (both sliders are ±).
 */
@Composable
fun SkinSlider(
    spec: AdjustSpec, value: Float, range: ClosedFloatingPointRange<Float>, vertical: Boolean, measurer: TextMeasurer,
    modifier: Modifier = Modifier, onChange: (Float) -> Unit,
) {
    val lo = range.start
    val hi = range.endInclusive
    val span = (hi - lo).coerceAtLeast(1e-4f)
    val cross = when (spec.look) {
        SlideLook.GLASS -> 40.dp
        SlideLook.WHEEL -> 30.dp
        SlideLook.KNOB, SlideLook.SUN -> 30.dp
        SlideLook.RULER, SlideLook.LEVEL -> if (spec.marks) 34.dp else 28.dp
        else -> 26.dp
    }
    val sizeMod = if (vertical) Modifier.width(cross).height(if (spec.look == SlideLook.GLASS) 150.dp else 170.dp)
        else Modifier.fillMaxWidth().height(cross)
    Canvas(
        modifier.then(sizeMod).pointerInput(range, vertical) {
            fun set(o: Offset) {
                val pad = 10.dp.toPx()
                val t = if (vertical) 1f - (o.y - pad) / (size.height - 2 * pad) else (o.x - pad) / (size.width - 2 * pad)
                onChange(lo + t.coerceIn(0f, 1f) * span)
            }
            awaitEachGesture {
                val d = awaitFirstDown()
                set(d.position); d.consume()
                drag(d.id) { set(it.position); it.consume() }
            }
        },
    ) {
        val f = ((value - lo) / span).coerceIn(0f, 1f)
        val z = ((0f - lo) / span).coerceIn(0f, 1f)
        if (vertical) {
            // draw the horizontal picture turned a quarter left: its left end lands at the bottom
            val w = size.height
            val h = size.width
            rotate(-90f, center) {
                translate(left = center.x - w / 2f, top = center.y - h / 2f) { drawSlide(spec, f, z, w, h, measurer, lo, hi) }
            }
        } else drawSlide(spec, f, z, size.width, size.height, measurer, lo, hi)
    }
}

private fun DrawScope.drawSlide(s: AdjustSpec, f: Float, z: Float, w: Float, h: Float, tm: TextMeasurer, lo: Float, hi: Float) {
    val pad = 10.dp.toPx()
    val len = w - 2 * pad
    val cy = h / 2f
    fun x(t: Float) = pad + t * len
    val a = minOf(f, z)
    val b = maxOf(f, z)
    when (s.look) {
        SlideLook.LINE -> {
            drawLine(s.track, Offset(x(0f), cy), Offset(x(1f), cy), 3.dp.toPx(), StrokeCap.Round)
            drawLine(s.accent, Offset(x(a), cy), Offset(x(b), cy), 3.dp.toPx(), StrokeCap.Round)
            drawCircle(s.accent, 2.dp.toPx(), Offset(x(z), cy))
            drawCircle(s.accent, 8.dp.toPx(), Offset(x(f), cy))
            drawCircle(Color.Black.copy(alpha = 0.25f), 8.dp.toPx(), Offset(x(f), cy), style = Stroke(1.dp.toPx()))
        }
        SlideLook.BLOCK -> {
            val t = 4.dp.toPx()
            drawRect(s.track, Offset(x(0f), cy - t / 2), Size(len, t))
            drawRect(s.accent, Offset(x(a), cy - t / 2), Size(x(b) - x(a), t))
            drawRect(s.ink.copy(alpha = 0.6f), Offset(x(z) - 1f, cy - 6.dp.toPx()), Size(2f, 12.dp.toPx()))
            val tw = 10.dp.toPx(); val th = 20.dp.toPx()
            drawRect(s.accent, Offset(x(f) - tw / 2, cy - th / 2), Size(tw, th))
            drawRect(Color.Black.copy(alpha = 0.35f), Offset(x(f) - tw / 2, cy - th / 2), Size(tw, th), style = Stroke(1.dp.toPx()))
        }
        SlideLook.THICK -> {
            val t = 12.dp.toPx()
            drawRoundRect(s.track, Offset(x(0f) - t / 2, cy - t / 2), Size(len + t, t), CornerRadius(t / 2))
            drawRoundRect(s.accent, Offset(x(a) - t / 2, cy - t / 2), Size(x(b) - x(a) + t, t), CornerRadius(t / 2))
            drawCircle(Color.White, t * 0.32f, Offset(x(f), cy))
        }
        SlideLook.SUN -> {
            drawLine(s.track, Offset(x(0f), cy), Offset(x(1f), cy), 1.5.dp.toPx())
            drawLine(s.accent, Offset(x(a), cy), Offset(x(b), cy), 2.5.dp.toPx())
            drawLine(s.track, Offset(x(z), cy - 5.dp.toPx()), Offset(x(z), cy + 5.dp.toPx()), 1.5.dp.toPx())
            val c = Offset(x(f), cy)
            val r = 5.5.dp.toPx()
            drawCircle(Color.Black.copy(alpha = 0.3f), r + 6.dp.toPx(), c)
            drawCircle(s.accent, r, c)
            for (k in 0 until 8) {
                val ang = Math.toRadians(k * 45.0)
                val d = Offset(kotlin.math.cos(ang).toFloat(), kotlin.math.sin(ang).toFloat())
                drawLine(s.accent, c + d * (r + 2.dp.toPx()), c + d * (r + 5.dp.toPx()), 1.6.dp.toPx(), StrokeCap.Round)
            }
        }
        SlideLook.RULER, SlideLook.LEVEL -> {
            val n = 13
            val base = if (s.marks) cy - 2.dp.toPx() else cy
            for (i in 0 until n) {
                val t = i / (n - 1f)
                val major = i % 3 == 0
                val hh = (if (i == n / 2) 11 else if (major) 8 else 5).dp.toPx()
                drawLine(s.track, Offset(x(t), base - hh / 2), Offset(x(t), base + hh / 2), (if (major) 1.6f else 1.1f).dp.toPx())
            }
            if (s.look == SlideLook.LEVEL) {
                val t = 4.dp.toPx()
                drawRect(s.accent, Offset(x(a), base + 7.dp.toPx()), Size((x(b) - x(a)).coerceAtLeast(2f), t))
            }
            val mx = x(f)
            val tri = Path().apply {
                val ty = base + 6.dp.toPx()
                moveTo(mx, ty); lineTo(mx - 5.dp.toPx(), ty + 7.dp.toPx()); lineTo(mx + 5.dp.toPx(), ty + 7.dp.toPx()); close()
            }
            if (s.look == SlideLook.RULER) drawPath(tri, s.accent)
            drawLine(s.accent, Offset(mx, base - 8.dp.toPx()), Offset(mx, base + 5.dp.toPx()), 2.dp.toPx())
            if (s.marks) {
                val st = TextStyle(color = s.ink, fontSize = 9.sp, fontFamily = s.font, fontWeight = FontWeight.Bold)
                val l = tm.measure(if (lo < 0f) "−" else "0", st)
                val r = tm.measure("+", st)
                drawText(l, topLeft = Offset(x(0f) - l.size.width / 2f, h - l.size.height.toFloat()))
                drawText(r, topLeft = Offset(x(1f) - r.size.width / 2f, h - r.size.height.toFloat()))
            }
        }
        SlideLook.SEGMENTS -> {
            val n = 15
            val gap = 2.dp.toPx()
            val bw = (len - gap * (n - 1)) / n
            val bh = 10.dp.toPx()
            for (i in 0 until n) {
                val t0 = i / n.toFloat(); val t1 = (i + 1) / n.toFloat()
                val lit = t1 > a + 1e-4f && t0 < b - 1e-4f || (i == (z * n).toInt().coerceAtMost(n - 1))
                drawRect(if (lit) s.accent else s.track, Offset(pad + i * (bw + gap), cy - bh / 2), Size(bw, bh))
            }
        }
        SlideLook.LEDS -> {
            val n = 9
            val k = kotlin.math.round(f * (n - 1)).toInt()
            val mid = kotlin.math.round(z * (n - 1)).toInt()
            for (i in 0 until n) {
                val c = Offset(x(i / (n - 1f)), cy)
                val on = i == k
                val col = if (i == mid) Color(0xFF4CD964) else s.accent
                drawCircle(Color.Black, 6.dp.toPx(), c)
                drawCircle(if (on) col else col.copy(alpha = 0.18f), 4.5.dp.toPx(), c)
                if (on) drawCircle(col.copy(alpha = 0.3f), 8.dp.toPx(), c)
                drawCircle(s.track, 6.dp.toPx(), c, style = Stroke(1.dp.toPx()))
            }
        }
        SlideLook.WHEEL -> {
            val body = Brush.verticalGradient(listOf(Color(0xFF6A6A6A), Color(0xFF2A2A2A), Color(0xFF6A6A6A)), 0f, h)
            drawRoundRect(body, Offset(pad - 4.dp.toPx(), 2.dp.toPx()), Size(len + 8.dp.toPx(), h - 4.dp.toPx()), CornerRadius(4.dp.toPx()))
            val step = 6.dp.toPx()
            val shift = (f * len * 1.5f) % step
            var xx = pad + shift
            while (xx < pad + len) {
                // ridges crowd towards the edges, like a drum seen from the front
                val t = (xx - pad) / len
                val alpha = (0.25f + 0.6f * kotlin.math.sin(t * Math.PI).toFloat())
                drawLine(Color.Black.copy(alpha = alpha), Offset(xx, 4.dp.toPx()), Offset(xx, h - 4.dp.toPx()), 1.4.dp.toPx())
                xx += step
            }
            drawLine(s.accent, Offset(x(f), 0f), Offset(x(f), h), 2.5.dp.toPx())
        }
        SlideLook.TEXT -> {
            val n = 16
            val ka = (a * n).toInt(); val kb = kotlin.math.round(b * n).toInt()
            val zi = (z * n).toInt().coerceAtMost(n - 1)
            val bar = buildString {
                append('[')
                for (i in 0 until n) append(if (i == zi && ka == kb) '|' else if (i in ka until kb) '#' else '·')
                append(']')
            }
            val st = TextStyle(color = s.accent, fontSize = 13.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
            val t = tm.measure(bar, st)
            drawText(t, topLeft = Offset((w - t.size.width) / 2f, cy - t.size.height / 2f))
        }
        SlideLook.STRIPES -> {
            val t = 12.dp.toPx()
            drawRoundRect(s.track, Offset(x(0f) - t / 2, cy - t / 2), Size(len + t, t), CornerRadius(t / 2))
            val cols = listOf(Color(0xFFE85D2A), Color(0xFFF2B33D), Color(0xFF3D8FD6))
            val bw = x(b) - x(a)
            cols.forEachIndexed { i, c ->
                drawRect(c, Offset(x(a), cy - t / 2 + i * t / 3), Size(bw, t / 3))
            }
            drawCircle(Color.White, 9.dp.toPx(), Offset(x(f), cy))
            drawCircle(Color.Black.copy(alpha = 0.3f), 9.dp.toPx(), Offset(x(f), cy), style = Stroke(1.dp.toPx()))
        }
        SlideLook.KNOB -> {
            val t = 6.dp.toPx()
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF7A808A), Color(0xFFC9CDD3)), cy - t / 2, cy + t / 2),
                Offset(x(0f), cy - t / 2), Size(len, t), CornerRadius(t / 2))
            drawRoundRect(s.accent, Offset(x(a), cy - t / 2), Size(x(b) - x(a), t), CornerRadius(t / 2))
            val c = Offset(x(f), cy)
            drawCircle(Color.Black.copy(alpha = 0.25f), 11.dp.toPx(), c + Offset(0f, 1.5.dp.toPx()))
            drawCircle(Brush.radialGradient(listOf(Color.White, Color(0xFFB9BEC6)), c - Offset(3.dp.toPx(), 3.dp.toPx()), 14.dp.toPx()), 11.dp.toPx(), c)
            drawCircle(Color(0xFF8A8F99), 11.dp.toPx(), c, style = Stroke(1.dp.toPx()))
        }
        SlideLook.GLASS -> {
            val cr = CornerRadius(h / 2.4f)
            drawRoundRect(s.track, Offset(pad - 6.dp.toPx(), 0f), Size(len + 12.dp.toPx(), h), cr)
            drawRoundRect(s.accent, Offset(x(a), 3.dp.toPx()), Size((x(b) - x(a)).coerceAtLeast(3f), h - 6.dp.toPx()), CornerRadius(h / 3f))
            drawRoundRect(Color.White.copy(alpha = 0.45f), Offset(pad - 6.dp.toPx(), 0f), Size(len + 12.dp.toPx(), h), cr, style = Stroke(1.dp.toPx()))
            drawLine(Color.White, Offset(x(f), 6.dp.toPx()), Offset(x(f), h - 6.dp.toPx()), 3.dp.toPx(), StrokeCap.Round)
        }
    }
}

/** The floating helpers (side / top) of the current skin; the bottom ones live in the column above the zoom bar. */
@Composable
fun BoxScope.SkinFloatingHints(vm: CameraViewModel, adjustVisible: Boolean) {
    val skin = Themes.skin
    val ns = nightSpec(skin)
    when (ns.place) {
        HintPlace.RIGHT -> SkinNightHint(vm, setOf(HintPlace.RIGHT), Modifier.align(Alignment.CenterEnd).padding(end = 8.dp))
        HintPlace.TOP_END -> SkinNightHint(vm, setOf(HintPlace.TOP_END), Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = 10.dp))
        HintPlace.TOP -> SkinNightHint(vm, setOf(HintPlace.TOP), Modifier.align(Alignment.TopCenter).padding(top = 10.dp))
        else -> Unit
    }
    val ap = adjustSpec(skin).place
    if (ap == HintPlace.RIGHT || ap == HintPlace.TOP) {
        androidx.compose.animation.AnimatedVisibility(
            visible = adjustVisible,
            modifier = Modifier.align(if (ap == HintPlace.RIGHT) Alignment.CenterEnd else Alignment.TopCenter),
            enter = androidx.compose.animation.fadeIn(), exit = androidx.compose.animation.fadeOut(),
        ) { SkinTapAdjust(vm, setOf(ap)) }
    }
}
