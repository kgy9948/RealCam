package dev.procam.ui


import dev.procam.tx
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Settings frames of the INSTANT (PRINTS), GLASS (GLASSPANE), MIRAGE_CLASSIC (ICONMENU) and ATELIER (NOTEBOOK) skins.
 *  ICONMENU  — the early mirrorless menu: big icon tiles on a dark gradient, a silver soft-key bar, orange selection.
 *  NOTEBOOK  — Claude Edition: ruled ivory paper with a terracotta margin, serif contents with dotted leaders.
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
    SetFrame.ICONMENU -> this.background(Brush.verticalGradient(listOf(Color(0xFF1A1C22), Color(0xFF060708))))
    SetFrame.NOTEBOOK -> this.background(SheetBg).drawBehind {
        // ruled paper with a terracotta margin
        var y = 64.dp.toPx()
        val step = 28.dp.toPx()
        while (y < size.height) { drawLine(Ink.copy(alpha = 0.06f), Offset(0f, y), Offset(size.width, y), 1f); y += step }
        drawLine(Themes.p.accent.copy(alpha = 0.45f), Offset(40.dp.toPx(), 0f), Offset(40.dp.toPx(), size.height), 1.dp.toPx())
    }
    else -> this
}

@Composable
internal fun Frame3Bar(f: SetFrame, title: String?, onBack: () -> Unit) {
    val p = Themes.p
    val t = title ?: tx("설정")
    when (f) {
        SetFrame.ICONMENU -> Row(
            Modifier.fillMaxWidth().height(52.dp).background(Brush.verticalGradient(listOf(Color(0xFF5A5D63), Color(0xFF2A2C31), Color(0xFF1B1C20))))
                .drawBehind { drawLine(Color(0xFFF59A23), Offset(0f, size.height - 1.dp.toPx()), Offset(size.width, size.height - 1.dp.toPx()), 2.dp.toPx()) }
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("MENU", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xFFF59A23)).padding(horizontal = 8.dp, vertical = 3.dp))
            Text("  $t", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(tx("뒤로"), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Brush.verticalGradient(listOf(Color(0xFF55585E), Color(0xFF1C1D21))))
                    .border(1.dp, Color(0xFF7A7D84), RoundedCornerShape(8.dp)).clickable(onClick = onBack).semantics { contentDescription = tx("뒤로") }
                    .padding(horizontal = 12.dp, vertical = 6.dp))
        }
        SetFrame.NOTEBOOK -> Row(
            Modifier.fillMaxWidth().height(60.dp).drawBehind {
                drawLine(p.accent.copy(alpha = 0.8f), Offset(size.width * 0.04f, size.height - 3.dp.toPx()), Offset(size.width * 0.96f, size.height - 2.dp.toPx()), 1.5.dp.toPx())
            }.padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("←", color = p.accent, fontSize = 24.sp, fontFamily = FontFamily.Serif,
                modifier = Modifier.clip(CircleShape).clickable(onClick = onBack).semantics { contentDescription = tx("뒤로") }.padding(horizontal = 10.dp, vertical = 4.dp))
            Text(t, color = Ink, fontSize = 22.sp, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 4.dp))
            Text("Claude Edition", color = TextDim, fontSize = 10.sp, fontFamily = FontFamily.Serif, maxLines = 1, modifier = Modifier.padding(end = 10.dp))
        }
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
        SetFrame.ICONMENU -> Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // the big icon tiles of the early mirrorless menu
            pages.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { page ->
                        val sel = current == page
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                                .background(if (sel) Brush.verticalGradient(listOf(Color(0xFFFFB04D), Color(0xFFE07F12)))
                                    else Brush.verticalGradient(listOf(Color(0xFF3A3C42), Color(0xFF1C1D21))))
                                .border(1.dp, if (sel) Color(0xFFF59A23) else Color(0xFF4A4C52), RoundedCornerShape(10.dp))
                                .clickable { open(page) }.padding(vertical = 14.dp, horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(page.icon, null, tint = if (sel) Color.Black else Color.White, modifier = Modifier.size(34.dp))
                            Text(page.short, color = if (sel) Color.Black else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                            Text(summary(page), color = if (sel) Color.Black.copy(alpha = 0.7f) else Color(0xFFA2A4A8), fontSize = 9.sp, lineHeight = 11.sp,
                                maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        SetFrame.NOTEBOOK -> Column(Modifier.fillMaxWidth().padding(start = 48.dp, end = 14.dp)) {
            Text(tx("차례"), color = p.accent, fontSize = 16.sp, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
            pages.forEachIndexed { i, page ->
                Row(Modifier.fillMaxWidth().clickable { open(page) }.padding(vertical = 9.dp), verticalAlignment = Alignment.Bottom) {
                    Text("%02d".format(i + 1), color = p.accent, fontSize = 13.sp, fontFamily = FontFamily.Serif, modifier = Modifier.width(30.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(page.title, color = Ink, fontSize = 16.sp, fontFamily = FontFamily.Serif, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            // dotted leader to the right edge
                            Box(Modifier.weight(1f).height(14.dp).padding(start = 6.dp).drawBehind {
                                var x = 0f
                                while (x < size.width) { drawCircle(Ink.copy(alpha = 0.35f), 1f, Offset(x, size.height - 2f)); x += 6f }
                            })
                        }
                        Text(summary(page), color = TextDim, fontSize = 11.sp, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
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
        SetFrame.ICONMENU -> Row(Modifier.padding(start = 16.dp, top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(width = 4.dp, height = 15.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFF59A23)))
            Text("  $t", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        SetFrame.NOTEBOOK -> Text(t, color = p.accent, fontSize = 16.sp, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic,
            modifier = Modifier.padding(start = 48.dp, top = 20.dp, bottom = 6.dp))
        SetFrame.GLASSPANE -> Text(t, color = TextDim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 26.dp, top = 18.dp, bottom = 6.dp))
        else -> Row(Modifier.padding(start = 18.dp, top = 20.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(p.accent))
            Text("  $t", color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Black)
        }
    }
}

internal fun frame3GroupModifier(f: SetFrame): Modifier = when (f) {
    SetFrame.ICONMENU -> Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF1B1C20))
        .border(1.dp, Color(0xFF3A3C42), RoundedCornerShape(10.dp))
    SetFrame.NOTEBOOK -> Modifier.fillMaxWidth().padding(start = 44.dp, end = 12.dp).clip(RoundedCornerShape(12.dp)).background(CardBg)
        .border(1.dp, Ink.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
    SetFrame.GLASSPANE -> Modifier.fillMaxWidth().padding(horizontal = 12.dp).glass(RoundedCornerShape(16.dp))
    else -> Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(20.dp)).background(CardBg)
        .border(2.dp, Themes.p.hairline, RoundedCornerShape(20.dp))
}
