package dev.procam.ui


import dev.procam.tx
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Settings frames of the INSTANT (PRINTS) and GLASS (GLASSPANE) skins.
 *  GLASSPANE — a desktop settings window of frosted glass: soft colour wash behind, window lights in the bar,
 *              rounded glass groups, coloured rounded-square page icons, a sidebar when wide.
 *  PRINTS    — instant prints: every page is a print (picture area in a stripe colour, the title on the wide
 *              bottom margin), the stripe under the bar, chunky white cards.
 */

private val GLASS_ICON_COLORS = listOf(0xFF0A7AFF, 0xFF34C759, 0xFFFF9F0A, 0xFF5E5CE6, 0xFFFF375F, 0xFF64D2FF, 0xFFBF5AF2, 0xFF8E8E93, 0xFFFF453A, 0xFF30D158)

internal fun Modifier.frame3Background(f: SetFrame): Modifier = when (f) {
    SetFrame.GLASSPANE -> this.background(SheetBg).drawBehind {
        // colour wash the glass sits on
        val d = Themes.dark
        drawCircle(Brush.radialGradient(listOf(Color(0xFF6E9BFF).copy(alpha = if (d) 0.22f else 0.30f), Color.Transparent), Offset(size.width * 0.1f, size.height * 0.08f), size.width * 0.8f),
            size.width * 0.8f, Offset(size.width * 0.1f, size.height * 0.08f))
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFF8AC2).copy(alpha = if (d) 0.16f else 0.22f), Color.Transparent), Offset(size.width, size.height * 0.75f), size.width * 0.9f),
            size.width * 0.9f, Offset(size.width, size.height * 0.75f))
    }
    SetFrame.PRINTS -> this.background(SheetBg)
    else -> this
}

@Composable
internal fun Frame3Bar(f: SetFrame, title: String?, onBack: () -> Unit) {
    val p = Themes.p
    val t = title ?: tx("설정")
    when (f) {
        SetFrame.GLASSPANE -> Box(Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(Modifier.align(Alignment.CenterStart), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.glass(RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    listOf(Color(0xFFFF5F57), Color(0xFFFEBC2E), Color(0xFF28C840)).forEach { c -> Box(Modifier.size(12.dp).clip(CircleShape).background(c)) }
                }
                Spacer(Modifier.size(8.dp))
                Box(Modifier.size(38.dp).glass(CircleShape).clickable(onClick = onBack).semantics { contentDescription = tx("뒤로") }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.ChevronLeft, null, tint = Ink, modifier = Modifier.size(22.dp))
                }
            }
            Text(t, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center).widthIn(max = 200.dp))
        }
        else -> Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(42.dp).clip(CircleShape).background(p.plate).border(2.dp, p.hairline, CircleShape).clickable(onClick = onBack)
                    .semantics { contentDescription = tx("뒤로") }, contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Ink, modifier = Modifier.size(20.dp))
                }
                Text(t, color = Ink, fontSize = 21.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 12.dp).weight(1f))
                Box(Modifier.size(10.dp).clip(CircleShape).background(p.accent))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(2.dp))) {
                INSTANT_STRIPE.forEach { Box(Modifier.weight(1f).height(4.dp).background(it)) }
            }
        }
    }
}

@Composable
internal fun Frame3PageList(f: SetFrame, pages: List<Page>, summary: (Page) -> String, current: Page?, open: (Page) -> Unit) {
    val p = Themes.p
    when (f) {
        SetFrame.GLASSPANE -> Column(frame3GroupModifier(f)) {
            pages.forEachIndexed { i, page ->
                val sel = current == page
                Row(
                    Modifier.fillMaxWidth().padding(4.dp).clip(RoundedCornerShape(12.dp)).background(if (sel) p.accent else Color.Transparent)
                        .clickable { open(page) }.padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(Color(GLASS_ICON_COLORS[i % GLASS_ICON_COLORS.size])),
                        contentAlignment = Alignment.Center) { Icon(page.icon, null, tint = Color.White, modifier = Modifier.size(17.dp)) }
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(page.title, color = if (sel) p.onAccent else Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(summary(page), color = if (sel) p.onAccent.copy(alpha = 0.8f) else TextDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.Filled.ChevronRight, null, tint = if (sel) p.onAccent else TextDim, modifier = Modifier.size(18.dp))
                }
            }
        }
        else -> Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            pages.chunked(2).forEachIndexed { r, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEachIndexed { c, page ->
                        val i = r * 2 + c
                        val col = INSTANT_STRIPE[i % INSTANT_STRIPE.size]
                        // an instant print: small even border, wide bottom margin with the title
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(4.dp)).background(Color(0xFFFBF8F1))
                                .border(if (current == page) 2.dp else 0.5.dp, if (current == page) p.accent else Color(0x33000000), RoundedCornerShape(4.dp))
                                .clickable { open(page) }.padding(start = 7.dp, end = 7.dp, top = 7.dp, bottom = 10.dp),
                        ) {
                            Box(Modifier.fillMaxWidth().aspectRatio(1.25f).background(Brush.verticalGradient(listOf(col.copy(alpha = 0.85f), col))),
                                contentAlignment = Alignment.Center) { Icon(page.icon, null, tint = Color.White, modifier = Modifier.size(30.dp)) }
                            Text(page.title, color = Color(0xFF222222), fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 8.dp))
                            Text(summary(page), color = Color(0xFF77736B), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
internal fun Frame3Header(f: SetFrame, t: String) {
    val p = Themes.p
    when (f) {
        SetFrame.GLASSPANE -> Text(t, color = TextDim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 26.dp, top = 18.dp, bottom = 6.dp))
        else -> Row(Modifier.padding(start = 18.dp, top = 20.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(p.accent))
            Text("  $t", color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Black)
        }
    }
}

internal fun frame3GroupModifier(f: SetFrame): Modifier = when (f) {
    SetFrame.GLASSPANE -> Modifier.fillMaxWidth().padding(horizontal = 12.dp).glass(RoundedCornerShape(16.dp))
    else -> Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(20.dp)).background(CardBg)
        .border(2.dp, Themes.p.hairline, RoundedCornerShape(20.dp))
}
