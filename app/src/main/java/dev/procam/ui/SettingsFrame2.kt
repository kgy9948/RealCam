package dev.procam.ui


import dev.procam.tx
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Settings frames of the skins added after the first set — one frame per skin, so every skin's settings look like
 * that skin and not only like its family. The pages' content is shared (see SettingsScreen).
 */

/** Frames whose page navigation is a row or column of tabs that stays on screen. */
val SetFrame.tabbed: Boolean get() = this == SetFrame.TABS || this == SetFrame.NUMTABS || this == SetFrame.BOTTOMTABS ||
    this == SetFrame.RAIL || this == SetFrame.LETTERS || this == SetFrame.SIDEMENU

private val Mono = FontFamily.Monospace

/** Chrome plate of the mechanical camera frames. */
private val chromeBrush: Brush get() = Brush.verticalGradient(
    if (Themes.dark) listOf(Color(0xFF4A4A4A), Color(0xFF232323)) else listOf(Color(0xFFF4F4F1), Color(0xFFC4C4BF), Color(0xFFA2A29D)),
)
private val chromeInk: Color get() = if (Themes.dark) Color(0xFFEDEDEA) else Color(0xFF1A1A1A)

@Composable
private fun Back2(onBack: () -> Unit, tint: Color = Ink, close: Boolean = false, size: Dp = 44.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(50)).clickable(onClick = onBack).semantics { contentDescription = tx("뒤로") },
        contentAlignment = Alignment.Center,
    ) { Icon(if (close) Icons.Filled.Close else Icons.AutoMirrored.Filled.ArrowBack, null, tint = tint) }
}

// ------------------------------------------------------------------ background

internal fun Modifier.frame2Background(f: SetFrame): Modifier = when (f) {
    SetFrame.LEATHER, SetFrame.ENGRAVED -> this.background(SheetBg).drawBehind {
        // leatherette grain: a fine irregular dot pattern
        val step = 5.dp.toPx()
        var y = 0f; var row = 0
        while (y < size.height) {
            var x = if (row % 2 == 0) 0f else step / 2
            while (x < size.width) { drawCircle(Color.Black.copy(alpha = if (Themes.dark) 0.35f else 0.06f), 1.1f, Offset(x, y)); x += step }
            y += step * 0.86f; row++
        }
    }
    SetFrame.LCD -> this.background(SheetBg).drawBehind {
        // pixel grid of an old LCD
        val step = 3.dp.toPx()
        var y = 0f
        while (y < size.height) { drawLine(Themes.p.lcdInk.copy(alpha = 0.04f), Offset(0f, y), Offset(size.width, y), 1f); y += step }
    }
    SetFrame.BOOKLET -> this.background(SheetBg).drawBehind {
        // fold line of a pocket booklet down the middle
        drawLine(Ink.copy(alpha = 0.06f), Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), 2.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
    }
    else -> this.background(SheetBg)
}

// ------------------------------------------------------------------ top bars

@Composable
internal fun Frame2Bar(f: SetFrame, title: String?, chapter: Int, onBack: () -> Unit) {
    val p = Themes.p
    val t = title ?: tx("설정")
    when (f) {
        SetFrame.SIMPLE -> Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Back2(onBack)
                if (title != null) Text(title, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (title == null) Text(tx("설정"), color = Ink, fontSize = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 22.dp, bottom = 10.dp))
        }
        SetFrame.NUMTABS -> Row(
            Modifier.fillMaxWidth().height(46.dp).background(Color(0xFF101010)).drawBehind {
                drawRect(p.accent, Offset(0f, size.height - 2.dp.toPx()), Size(size.width, 2.dp.toPx()))
            }.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(t, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text("MENU", color = TextDim, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.padding(end = 4.dp))
            Back2(onBack, Color.White, close = true, size = 40.dp)
        }
        SetFrame.MINIMAL -> Box(Modifier.fillMaxWidth().height(54.dp).drawBehind {
            drawLine(Hairline, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f)
        }) {
            Box(Modifier.align(Alignment.CenterStart).padding(start = 6.dp)) { Back2(onBack) }
            Text(t, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Light, letterSpacing = 3.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center).widthIn(max = 230.dp))
            Box(Modifier.align(Alignment.CenterEnd).padding(end = 20.dp).size(7.dp).clip(CircleShape).background(p.accent))
        }
        SetFrame.TILES -> Row(Modifier.fillMaxWidth().height(56.dp).padding(start = 20.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(t, color = Ink, fontSize = 19.sp, fontWeight = FontWeight.Light, letterSpacing = 1.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Back2(onBack, close = title == null)
        }
        SetFrame.BOTTOMTABS -> Row(Modifier.fillMaxWidth().height(46.dp).background(Color.Black).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(width = 4.dp, height = 18.dp).background(p.accent))
            Text("  $t", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Back2(onBack, Color.White, close = true, size = 40.dp)
        }
        SetFrame.RAIL -> Row(
            Modifier.fillMaxWidth().height(46.dp).background(Color(0xFF151515)).drawBehind {
                drawLine(Color(0xFF3A3A3A), Offset(0f, size.height - 1f), Offset(size.width, size.height - 1f), 1f)
            }.padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(t, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Back2(onBack, Color.White, close = true, size = 40.dp)
        }
        SetFrame.SIDEMENU -> Row(
            Modifier.fillMaxWidth().height(48.dp).background(Color(0xFF1B1B1B)).drawBehind {
                drawRect(Color(0xFF2E2E2E), Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx()))
            }.padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("MENU", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp,
                modifier = Modifier.clip(RoundedCornerShape(2.dp)).background(p.accent).padding(horizontal = 6.dp, vertical = 2.dp))
            Text("  $t", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text("${maxOf(chapter, 0) + 1}/${Page.entries.size + 1}", color = Color(0xFFBDBDBD), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(end = 6.dp))
            Back2(onBack, Color.White, close = true, size = 40.dp)
        }
        SetFrame.LETTERS -> Row(Modifier.fillMaxWidth().height(46.dp).background(p.plate).padding(start = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(26.dp).clip(RoundedCornerShape(3.dp)).background(p.accent), contentAlignment = Alignment.Center) {
                Text(if (chapter <= 0) "⌂" else letterOf(chapter - 1), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Text("  $t", color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Back2(onBack, close = true, size = 40.dp)
        }
        SetFrame.LEATHER -> Row(
            Modifier.fillMaxWidth().height(54.dp).background(chromeBrush).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Back2(onBack, chromeInk)
            Text(if (title == null) tx("SET UP  ·  설정") else title, color = chromeInk, fontSize = 16.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        SetFrame.LCD -> Row(Modifier.fillMaxWidth().height(50.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Back2(onBack, p.lcdInk)
            Text(if (title == null) "[ MENU ]" else "[ MENU ] ▶ $title", color = p.lcdInk, fontSize = 15.sp, fontFamily = Mono, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        SetFrame.CFN -> Row(
            Modifier.fillMaxWidth().height(50.dp).background(Color(0xFF141210)).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Back2(onBack, Color(0xFFDCD8D2))
            Text(if (title == null) "CUSTOM" else "C.Fn-%02d".format(chapter), color = Color(0xFFDCD8D2), fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp,
                modifier = Modifier.border(1.dp, Color(0xFFDCD8D2), RoundedCornerShape(2.dp)).padding(horizontal = 6.dp, vertical = 2.dp))
            Text("  $t", color = Color(0xFFDCD8D2), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        SetFrame.ENGRAVED -> Row(
            Modifier.fillMaxWidth().height(56.dp).background(chromeBrush).drawBehind {
                var y = 0f
                while (y < size.height) { drawLine(Color.White.copy(alpha = 0.06f), Offset(0f, y), Offset(size.width, y), 1f); y += 3f }
            }.padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Back2(onBack, chromeInk)
            Text(t, color = chromeInk, fontSize = 17.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f))
            // the red index triangle of the dial
            Box(Modifier.padding(end = 14.dp).size(width = 12.dp, height = 9.dp).drawBehind {
                drawPath(Path().apply { moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width / 2, size.height); close() }, Color(0xFFD0312D))
            })
        }
        SetFrame.BOOKLET -> Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Back2(onBack)
            Text(if (title == null) tx("작은 사용 설명서") else "$chapter · $title", color = Ink, fontSize = 18.sp, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic,
                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        else -> Unit
    }
}

internal fun letterOf(i: Int): String = ('A' + i).toString()

// ------------------------------------------------------------------ page lists (first page of the list frames)

private val SPEEDS = listOf("1", "2", "4", "8", "15", "30", "60", "125", "250", "500", "1000", "2000")

@Composable
internal fun Frame2PageList(f: SetFrame, pages: List<Page>, summary: (Page) -> String, current: Page?, open: (Page) -> Unit) {
    val p = Themes.p
    when (f) {
        SetFrame.SIMPLE -> Column(Modifier.padding(horizontal = 8.dp)) {
            pages.forEach { page ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (current == page) Chip else Color.Transparent)
                        .clickable { open(page) }.padding(horizontal = 14.dp, vertical = 15.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(page.title, color = Ink, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Icon(Icons.Filled.ChevronRight, null, tint = TextDim)
                }
            }
        }
        SetFrame.MINIMAL -> Column(Modifier.padding(horizontal = 20.dp)) {
            pages.forEach { page ->
                Row(
                    Modifier.fillMaxWidth().clickable { open(page) }.drawBehind {
                        drawLine(Hairline, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f)
                    }.padding(vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(page.title, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Light, maxLines = 1, modifier = Modifier.weight(1f))
                    Text(summary(page), color = TextDim, fontSize = 11.sp, fontWeight = FontWeight.Light, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 170.dp))
                }
            }
        }
        SetFrame.TILES -> BoxWithTiles(pages, cols = 2, tileH = 112.dp) { page, mod ->
            Column(
                mod.clip(RoundedCornerShape(4.dp)).background(if (current == page) p.chip else CardBg).clickable { open(page) }.padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Icon(page.icon, null, tint = Ink, modifier = Modifier.size(28.dp))
                Column {
                    Text(page.title, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Light, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(summary(page), color = TextDim, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        SetFrame.LEATHER -> Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            pages.forEachIndexed { i, page ->
                // each page as a film box end: a coloured band and the name
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(CardBg).border(1.dp, Color(0xFF9A9A96), RoundedCornerShape(6.dp))
                        .clickable { open(page) }.height(IntrinsicSize.Min),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(10.dp).fillMaxHeight().background(Color(FILM_BANDS[i % FILM_BANDS.size])))
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp, vertical = 11.dp)) {
                        Text(page.title, color = Ink, fontSize = 15.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(summary(page), color = TextDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text("${(i + 1) * 100}", color = p.accent, fontSize = 13.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 14.dp))
                }
            }
        }
        SetFrame.LCD -> Column(
            Modifier.padding(horizontal = 12.dp).fillMaxWidth().border(2.dp, p.lcdInk.copy(alpha = 0.6f)).padding(vertical = 4.dp),
        ) {
            pages.forEachIndexed { i, page ->
                val sel = current == page
                Row(
                    Modifier.fillMaxWidth().background(if (sel) p.lcdInk else Color.Transparent).clickable { open(page) }.padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val ink = if (sel) SheetBg else p.lcdInk
                    Text("▶ %02d ".format(i + 1), color = ink, fontSize = 13.sp, fontFamily = Mono, fontWeight = FontWeight.Bold)
                    Text(page.title, color = ink, fontSize = 14.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
                    Text(summary(page).take(14), color = ink.copy(alpha = 0.75f), fontSize = 11.sp, fontFamily = Mono, maxLines = 1)
                }
            }
        }
        SetFrame.CFN -> Column(Modifier.padding(horizontal = 12.dp).clip(RoundedCornerShape(2.dp)).background(CardBg)) {
            pages.forEachIndexed { i, page ->
                if (i > 0) HorizontalDivider(color = Hairline, thickness = 0.5.dp)
                Row(Modifier.fillMaxWidth().clickable { open(page) }.padding(horizontal = 12.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("%02d".format(i + 1), color = p.lcdInk, fontSize = 14.sp, fontFamily = Mono, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(2.dp)).background(p.lcd).padding(horizontal = 6.dp, vertical = 3.dp))
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(page.title, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                        Text(summary(page), color = TextDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        SetFrame.ENGRAVED -> Column(Modifier.padding(horizontal = 12.dp).clip(RoundedCornerShape(4.dp)).background(CardBg).border(1.dp, Color(0xFF8E8E8A), RoundedCornerShape(4.dp))) {
            pages.forEachIndexed { i, page ->
                val sel = current == page
                Row(Modifier.fillMaxWidth().clickable { open(page) }.padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    // shutter-speed numbers as the page index, the chosen one under the red mark
                    Text(SPEEDS[i % SPEEDS.size], color = if (sel) Color(0xFFFF4B3E) else Ink, fontSize = 14.sp, fontWeight = FontWeight.Black,
                        modifier = Modifier.width(46.dp))
                    Text(page.title, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, maxLines = 1, modifier = Modifier.weight(1f))
                    Text(summary(page), color = TextDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 150.dp))
                }
            }
        }
        SetFrame.BOOKLET -> BoxWithTiles(pages, cols = 2, tileH = 150.dp) { page, mod ->
            // two upright half-frame pages side by side
            val i = pages.indexOf(page)
            Column(
                mod.clip(RoundedCornerShape(10.dp)).background(CardBg).border(1.dp, Ink.copy(alpha = 0.2f), RoundedCornerShape(10.dp))
                    .clickable { open(page) }.padding(12.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(page.title, color = Ink, fontSize = 16.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, maxLines = 2)
                    Box(Modifier.padding(vertical = 5.dp).size(width = 22.dp, height = 2.dp).background(p.accent))
                    Text(summary(page), color = TextDim, fontSize = 11.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, lineHeight = 14.sp)
                }
                Text("${i + 1} / ${pages.size}", color = TextDim, fontSize = 11.sp, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic,
                    modifier = Modifier.align(Alignment.End))
            }
        }
        else -> Unit
    }
}

private val FILM_BANDS = listOf(0xFF2E7D32, 0xFFC62828, 0xFFF9A825, 0xFF1565C0, 0xFF6A1B9A, 0xFF00838F, 0xFFEF6C00, 0xFF455A64, 0xFF8D6E63, 0xFF37474F)

/** A grid of [cols] columns (one more when there is room) of equal tiles. */
@Composable
private fun BoxWithTiles(pages: List<Page>, cols: Int, tileH: Dp, tile: @Composable (Page, Modifier) -> Unit) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        val n = if (maxWidth > 520.dp) cols + 1 else cols
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            pages.chunked(n).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { pg -> tile(pg, Modifier.weight(1f).height(tileH)) }
                    repeat(n - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ tabs

private fun tabColor(page: Page?): Color = when (page) {
    null -> Color(0xFF5A5A5A)
    Page.PHOTO, Page.VIDEO, Page.TWEAK -> Color(0xFFC8201E)       // shooting
    Page.ASSIST, Page.LENS -> Color(0xFF7A3FA0)                   // custom
    Page.STORAGE, Page.REMOTE -> Color(0xFF2F6FB5)                // playback / connection
    Page.DESIGN, Page.INFO -> Color(0xFFC89A12)                   // set-up
    Page.LABS -> Color(0xFF2E9A6A)                                // experiments
}

/** Tabs of the tabbed frames other than TABS (strip / rail of [FrameTabs]). */
@Composable
internal fun Frame2Tabs(f: SetFrame, pages: List<Page>, current: Page?, vertical: Boolean, open: (Page?) -> Unit) {
    val p = Themes.p
    val all = listOf<Page?>(null) + pages
    when (f) {
        SetFrame.NUMTABS -> {
            @Composable
            fun tab(pg: Page?, i: Int, mod: Modifier) {
                val sel = current == pg
                val c = tabColor(pg)
                val num = if (pg == null) "★" else "$i"
                val box = Modifier.padding(2.dp).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)).background(if (sel) c else c.copy(alpha = 0.28f))
                    .clickable { open(pg) }.semantics { contentDescription = pg?.title ?: homeTabLabel(long = true) }
                val ink = if (sel) Color.White else Color.White.copy(alpha = 0.75f)
                if (vertical) Row(mod.then(box).padding(horizontal = 10.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    HomeTabDot(pg) { Icon(pg?.icon ?: Icons.Filled.Home, null, tint = ink, modifier = Modifier.size(22.dp)) }
                    Text(num, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp).width(18.dp))
                    Text(pg?.short ?: homeTabLabel(), color = ink, fontSize = 14.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                } else Column(mod.then(box).padding(horizontal = 11.dp, vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    HomeTabDot(pg) { Icon(pg?.icon ?: Icons.Filled.Home, null, tint = ink, modifier = Modifier.size(22.dp)) }
                    Text("$num ${pg?.short ?: homeTabLabel()}", color = ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
                }
            }
            if (vertical) Column(Modifier.width(150.dp).fillMaxHeight().background(Color(0xFF101010)).verticalScroll(rememberScrollState()).padding(4.dp)) {
                all.forEachIndexed { i, pg -> tab(pg, i, Modifier.fillMaxWidth()) }
            } else Row(Modifier.fillMaxWidth().background(Color(0xFF101010)).horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp, vertical = 2.dp)) {
                all.forEachIndexed { i, pg -> tab(pg, i, Modifier) }
            }
        }
        SetFrame.BOTTOMTABS -> Row(
            Modifier.fillMaxWidth().background(Color.Black).drawBehind { drawLine(Color(0xFF333333), Offset.Zero, Offset(size.width, 0f), 1f) }
                .horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp),
        ) {
            all.forEach { pg ->
                val sel = current == pg
                Column(
                    Modifier.drawBehind { if (sel) drawRect(p.accent, size = Size(size.width, 3.dp.toPx())) }.clickable { open(pg) }
                        .padding(horizontal = 13.dp, vertical = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    HomeTabDot(pg) { Icon(pg?.icon ?: Icons.Filled.Home, null, tint = if (sel) p.accent else Color(0xFFA8A8A8), modifier = Modifier.size(24.dp)) }
                    Text(pg?.short ?: homeTabLabel(), color = if (sel) Color.White else Color(0xFFA8A8A8), fontSize = 12.sp,
                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
                }
            }
        }
        SetFrame.RAIL -> Column(Modifier.width(78.dp).fillMaxHeight().background(Color(0xFF151515)).verticalScroll(rememberScrollState()).padding(vertical = 4.dp)) {
            all.forEach { pg ->
                val sel = current == pg
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 3.dp).clip(RoundedCornerShape(3.dp))
                        .background(if (sel) p.accent else Color.Transparent).clickable { open(pg) }.semantics { contentDescription = pg?.title ?: homeTabLabel(long = true) }
                        .padding(vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    HomeTabDot(pg) { Icon(pg?.icon ?: Icons.Filled.Home, null, tint = if (sel) Color.Black else Color(0xFFC8C8C8), modifier = Modifier.size(24.dp)) }
                    Text(pg?.short ?: homeTabLabel(), color = if (sel) Color.Black else Color(0xFFC8C8C8), fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, modifier = Modifier.padding(top = 2.dp))
                }
            }
        }
        SetFrame.SIDEMENU -> Column(Modifier.width(76.dp).fillMaxHeight().background(Color(0xFF1B1B1B)).verticalScroll(rememberScrollState()).padding(vertical = 4.dp)) {
            all.forEach { pg ->
                val sel = current == pg
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 2.dp).background(if (sel) Color(0xFF3A3A3A) else Color.Transparent)
                        .clickable { open(pg) }.semantics { contentDescription = pg?.title ?: homeTabLabel(long = true) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // red cursor bar on the chosen tab
                    Box(Modifier.size(width = 4.dp, height = 52.dp).background(if (sel) p.accent else Color.Transparent))
                    Column(Modifier.weight(1f).padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        HomeTabDot(pg) { Icon(pg?.icon ?: Icons.Filled.Home, null, tint = if (sel) Color.White else tabColor(pg).copy(alpha = 0.95f), modifier = Modifier.size(24.dp)) }
                        Text(pg?.short ?: homeTabLabel(), color = if (sel) Color.White else Color(0xFFB0B0B0), fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, modifier = Modifier.padding(top = 2.dp))
                    }
                }
            }
        }
        SetFrame.LETTERS -> Column(Modifier.width(72.dp).fillMaxHeight().background(p.plate).verticalScroll(rememberScrollState()).padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            all.forEachIndexed { i, pg ->
                val sel = current == pg
                Column(
                    Modifier.padding(vertical = 3.dp).clickable { open(pg) }.semantics { contentDescription = pg?.title ?: homeTabLabel(long = true) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.size(38.dp).clip(RoundedCornerShape(3.dp)).background(if (sel) p.accent else Color(0xFF2A2F37)), contentAlignment = Alignment.Center) {
                        Text(if (pg == null) "⌂" else letterOf(i - 1), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(pg?.short ?: homeTabLabel(), color = if (sel) Ink else TextDim, fontSize = 11.sp, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
                }
            }
        }
        else -> Unit
    }
}

// ------------------------------------------------------------------ headers, groups, dividers

@Composable
internal fun Frame2Header(f: SetFrame, t: String) {
    val p = Themes.p
    when (f) {
        SetFrame.SIMPLE -> Text(t, color = TextDim, fontSize = 13.sp, modifier = Modifier.padding(start = 24.dp, top = 22.dp, bottom = 6.dp))
        SetFrame.NUMTABS -> Text(t, color = p.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 14.dp, top = 16.dp, bottom = 5.dp))
        SetFrame.MINIMAL -> Text(t, color = TextDim, fontSize = 11.sp, fontWeight = FontWeight.Light, letterSpacing = 2.sp,
            modifier = Modifier.padding(start = 22.dp, top = 22.dp, bottom = 6.dp))
        SetFrame.TILES -> Text(t, color = TextDim, fontSize = 12.sp, fontWeight = FontWeight.Light, letterSpacing = 1.sp,
            modifier = Modifier.padding(start = 18.dp, top = 20.dp, bottom = 6.dp))
        SetFrame.BOTTOMTABS -> Text("■ $t", color = p.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 14.dp, top = 16.dp, bottom = 5.dp))
        SetFrame.RAIL -> Text(t, color = p.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 14.dp, top = 16.dp, bottom = 5.dp))
        SetFrame.SIDEMENU -> Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 16.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(t, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Box(Modifier.padding(start = 8.dp).weight(1f).height(1.dp).background(Color(0xFF3A3A3A)))
        }
        SetFrame.LETTERS -> Row(Modifier.padding(start = 12.dp, top = 16.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(width = 14.dp, height = 3.dp).background(p.accent))
            Text("  $t", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        SetFrame.LEATHER -> Text(t, color = Color(0xFFB9B9B4), fontSize = 13.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
            modifier = Modifier.padding(start = 18.dp, top = 18.dp, bottom = 6.dp))
        SetFrame.LCD -> Text("-- $t --", color = p.lcdInk, fontSize = 13.sp, fontFamily = Mono, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 5.dp))
        SetFrame.CFN -> Text(t, color = Color(0xFFDCD8D2), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
            modifier = Modifier.padding(top = 16.dp, bottom = 4.dp).fillMaxWidth().background(Color(0xFF141210)).padding(horizontal = 16.dp, vertical = 5.dp))
        SetFrame.ENGRAVED -> Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 6.dp)) {
            Text(t, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
            Box(Modifier.padding(top = 3.dp).fillMaxWidth().height(2.dp).background(chromeBrush))
        }
        SetFrame.BOOKLET -> Row(Modifier.padding(start = 18.dp, top = 20.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(t, color = Ink, fontSize = 15.sp, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Bold)
            Box(Modifier.padding(start = 8.dp).size(width = 26.dp, height = 2.dp).background(p.accent))
        }
        else -> Unit
    }
}

internal fun frame2GroupModifier(f: SetFrame): Modifier {
    val p = Themes.p
    return when (f) {
        SetFrame.SIMPLE -> Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(18.dp)).background(CardBg)
        SetFrame.NUMTABS, SetFrame.RAIL -> Modifier.fillMaxWidth().background(CardBg)
        SetFrame.SIDEMENU -> Modifier.fillMaxWidth().padding(horizontal = 8.dp).background(CardBg).border(1.dp, Color(0xFF2E2E2E))
        SetFrame.MINIMAL -> Modifier.fillMaxWidth().padding(horizontal = 12.dp).drawBehind {
            drawLine(Hairline, Offset.Zero, Offset(size.width, 0f), 1f)
            drawLine(Hairline, Offset(0f, size.height), Offset(size.width, size.height), 1f)
        }
        SetFrame.TILES -> Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(4.dp)).background(CardBg)
        SetFrame.BOTTOMTABS -> Modifier.fillMaxWidth().padding(horizontal = 8.dp).background(CardBg).border(1.dp, Color(0xFF333333))
        SetFrame.LETTERS -> Modifier.fillMaxWidth().padding(horizontal = 8.dp).clip(RoundedCornerShape(2.dp)).background(CardBg)
            .drawBehind { drawRect(p.accent, size = Size(3.dp.toPx(), size.height)) }
        SetFrame.LEATHER -> Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(6.dp)).background(CardBg)
            .border(1.dp, Color(0xFF9A9A96), RoundedCornerShape(6.dp))
        SetFrame.LCD -> Modifier.fillMaxWidth().padding(horizontal = 12.dp).border(2.dp, p.lcdInk.copy(alpha = 0.6f)).background(CardBg)
        SetFrame.CFN -> Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(2.dp)).background(CardBg)
        SetFrame.ENGRAVED -> Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(4.dp)).background(CardBg)
            .border(1.dp, Color(0xFF8E8E8A), RoundedCornerShape(4.dp))
        SetFrame.BOOKLET -> Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(10.dp)).background(CardBg)
            .border(1.dp, Ink.copy(alpha = 0.2f), RoundedCornerShape(10.dp))
        else -> Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(CardRadius)).background(CardBg)
    }
}

@Composable
internal fun Frame2Divider(f: SetFrame) {
    when (f) {
        SetFrame.SIMPLE, SetFrame.TILES -> Unit
        SetFrame.LCD -> HorizontalDivider(color = Themes.p.lcdInk.copy(alpha = 0.3f), thickness = 1.dp, modifier = Modifier.padding(horizontal = 10.dp))
        SetFrame.MINIMAL -> HorizontalDivider(color = Hairline, thickness = 0.5.dp)
        else -> HorizontalDivider(color = Hairline, thickness = 0.5.dp, modifier = Modifier.padding(start = 16.dp))
    }
}
