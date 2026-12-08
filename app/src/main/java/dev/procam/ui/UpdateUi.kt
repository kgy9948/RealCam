package dev.procam.ui

import dev.procam.UpdateCheck
import dev.procam.tx
import dev.procam.txf
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val DotRed = Color(0xFFFF3B30)

/**
 * Settings key of any skin with a red dot at its top-right corner while a newer release is on GitHub.
 * [inset] pulls the dot in towards the glyph of an icon-only key (its box is larger than the drawn gear).
 */
@Composable
fun UpdateDot(inset: androidx.compose.ui.unit.Dp = 0.dp, content: @Composable () -> Unit) {
    Box {
        content()
        if (UpdateCheck.available) Box(
            Modifier.align(Alignment.TopEnd).offset(x = 2.dp - inset, y = (-2).dp + inset).size(10.dp).clip(CircleShape).background(DotRed)
                .border(1.5.dp, Color.White, CircleShape).testTag("updateDot"),
        )
    }
}

/** Same dot drawn over a settings key built from a Box (put it first in the modifier chain, so it is not clipped). */
fun Modifier.updateDot(): Modifier = drawWithContent {
    drawContent()
    if (UpdateCheck.available) {
        val r = 5.dp.toPx()
        val c = Offset(size.width - r * 0.8f, r * 0.8f)
        drawCircle(DotRed, r, c)
        drawCircle(Color.White, r, c, style = Stroke(1.5.dp.toPx()))
    }
}

/** Top of the first settings page: a newer release is out, with a key to its GitHub page. */
@Composable
fun UpdateBanner() {
    if (!UpdateCheck.available) return
    val ctx = LocalContext.current
    val p = Themes.p
    val open = {
        runCatching {
            ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(UpdateCheck.latestUrl))
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        Unit
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).clip(RoundedCornerShape(p.radius.dp))
            .background(p.accent.copy(alpha = 0.14f)).border(1.dp, p.accent.copy(alpha = 0.6f), RoundedCornerShape(p.radius.dp))
            .clickable(onClick = open).padding(horizontal = 14.dp, vertical = 12.dp).testTag("updateBanner"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            Icon(Icons.Filled.SystemUpdate, null, tint = p.accent, modifier = Modifier.size(24.dp))
            Box(Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-3).dp).size(8.dp).clip(CircleShape).background(DotRed))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(txf("RealCam {0} 업데이트", UpdateCheck.latest ?: ""), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(keepAll(txf("지금 {0} · GitHub에서 새 APK 받기", UpdateCheck.current)), color = TextDim, fontSize = 12.sp, lineHeight = 16.sp)
        }
        Spacer(Modifier.width(8.dp))
        Text(tx("받기"), color = p.onAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(p.accent).padding(horizontal = 14.dp, vertical = 6.dp))
    }
}
