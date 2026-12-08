package dev.procam.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import dev.procam.camera.CaptureMode

/**
 * Mode marks on dials, badges and bars. Most modes are short symbols (☾ ● P Av …); 사진 has no symbol of its own,
 * so it gets a camera icon instead of a word, to sit with the others.
 */
val PhotoModeIcon: ImageVector get() = Icons.Filled.PhotoCamera
val CaptureMode.icon: ImageVector? get() = if (this == CaptureMode.PHOTO) PhotoModeIcon else null

/** The mode's mark as UI: the icon (sized to the text) or the glyph text. */
@Composable
fun ModeGlyph(
    m: CaptureMode, color: Color, fontSize: TextUnit, modifier: Modifier = Modifier,
    fontWeight: FontWeight = FontWeight.Bold, fontFamily: FontFamily? = null,
) {
    val ic = m.icon
    if (ic != null) {
        val d = with(LocalDensity.current) { (fontSize.toPx() * 1.25f).toDp() }
        Icon(ic, m.title, tint = color, modifier = modifier.size(d))
    } else {
        Text(m.glyph, color = color, fontSize = fontSize, fontWeight = fontWeight, fontFamily = fontFamily, maxLines = 1, modifier = modifier)
    }
}

/** Draws the mode's mark centred on [c] (canvas dials); [photo] = rememberVectorPainter(Icons.Filled.PhotoCamera). */
fun DrawScope.drawModeGlyph(m: CaptureMode, c: Offset, style: TextStyle, measurer: TextMeasurer, photo: VectorPainter) {
    if (m.icon != null) {
        val s = style.fontSize.toPx() * 1.3f
        translate(c.x - s / 2f, c.y - s / 2f) {
            with(photo) { draw(Size(s, s), colorFilter = ColorFilter.tint(style.color)) }
        }
    } else {
        val t = measurer.measure(m.glyph, style)
        drawText(t, topLeft = Offset(c.x - t.size.width / 2f, c.y - t.size.height / 2f))
    }
}
