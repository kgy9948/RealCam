package dev.procam.ui


import dev.procam.tx
import dev.procam.txf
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
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.procam.CameraViewModel

/**
 * How the settings screen is framed for each skin: navigation, top bar, section headers and cards.
 * The pages' content (choices, toggles, sliders) is the same everywhere; PLAIN is RealCam's own settings.
 */
enum class SetFrame {
    PLAIN,       // RealCam: back arrow, list of pages
    HUD,         // RealCam PRO: mono header, two-column page tiles, accent-edged cards
    ONEUI,       // big title area, rounded cards, coloured round icons
    HOLO,        // early-2010s phone: dark action bar with blue rule, full-width lists, blue section headers
    IOS,         // grouped inset lists, "‹ 설정" text back key, centred title, large title on the first page
    IOS_CLASSIC, // pinstripe background, glossy blue-grey bar, bordered white groups
    MATERIAL,    // large title, tonal cards, icons without boxes
    TABS,        // camera menu: tab strip (rail in landscape) instead of a page list
    MANUAL,      // printed manual: contents page with chapter numbers, serif headings, paper cards
    WIN,         // desktop settings: navigation pane + content (one column when narrow), breadcrumb title
    GNOME,       // desktop settings: header bar with centred title, sidebar list when wide
    SIMPLE,      // RealCam 심플: big title, plain text rows, no icons
    NUMTABS,     // DSLR menu: coloured category tabs with numbers (red shooting, purple custom, blue playback, yellow set-up)
    MINIMAL,     // minimal high-end: thin centred title, hairline rows, values at the right
    TILES,       // medium format: large touch tiles
    BOTTOMTABS,  // street compact: black screen, icon tabs along the bottom
    RAIL,        // mirrorless: icon rail down the left, yellow selection
    LETTERS,     // mirrorless: lettered tabs A B C … down the left
    LEATHER,     // rangefinder: leatherette, chrome bar, film-box rows
    LCD,         // 90s digital camera: mono LCD menu with ▶ cursor
    CFN,         // film SLR: CUSTOM / C.Fn numbers on LCD tags
    ENGRAVED,    // mechanical SLR: brushed chrome, engraved type, shutter-speed index
    BOOKLET,     // half-frame camera: pocket booklet, pages as two upright halves
    GLASSPANE,   // liquid-glass desktop: frosted sidebar, window lights, capsule groups
    PRINTS,      // instant camera: pages as instant prints, stripe header, round chunky rows
    SIDEMENU,    // hybrid mirrorless: tab column with coloured icons down the left, red cursor, page counter n/N
    ICONMENU,    // early mirrorless: big icon tiles on a dark gradient, silver soft-key bar, orange selection
    NOTEBOOK,    // Claude Edition (아틀리에): ivory notebook, terracotta margin line, serif index with dotted leaders
}

val Skin.setFrame: SetFrame get() = when (this) {
    Skin.STANDARD -> SetFrame.PLAIN
    Skin.SIMPLE -> SetFrame.SIMPLE
    Skin.PRO -> SetFrame.HUD
    Skin.GALAXY -> SetFrame.ONEUI
    Skin.GALAXY_CLASSIC -> SetFrame.HOLO
    Skin.BANANA -> SetFrame.IOS
    Skin.BANANA_CLASSIC -> SetFrame.IOS_CLASSIC
    Skin.MODERN -> SetFrame.MATERIAL
    Skin.MIRAGE -> SetFrame.TABS
    Skin.VERDICT -> SetFrame.NUMTABS
    Skin.EXPERT -> SetFrame.MINIMAL
    Skin.EXPERT_LITE -> SetFrame.SIDEMENU
    Skin.MEDIUM -> SetFrame.TILES
    Skin.SNAP -> SetFrame.BOTTOMTABS
    Skin.YELLOW -> SetFrame.RAIL
    Skin.PANEL -> SetFrame.LETTERS
    Skin.SILHOUETTE -> SetFrame.MANUAL
    Skin.FIND -> SetFrame.LEATHER
    Skin.CERAMIC -> SetFrame.LCD
    Skin.PRISM -> SetFrame.CFN
    Skin.METAL -> SetFrame.ENGRAVED
    Skin.HALF -> SetFrame.BOOKLET
    Skin.TILE -> SetFrame.WIN
    Skin.TERMINAL -> SetFrame.GNOME
    Skin.INSTANT -> SetFrame.PRINTS
    Skin.GLASS -> SetFrame.GLASSPANE
    Skin.MIRAGE_CLASSIC -> SetFrame.ICONMENU
    Skin.ATELIER -> SetFrame.NOTEBOOK
}

val LocalSetFrame = staticCompositionLocalOf { SetFrame.PLAIN }

internal val SetFrame.chips: ChipStyle get() = when (this) {
    SetFrame.HUD, SetFrame.HOLO, SetFrame.TABS, SetFrame.WIN, SetFrame.NUMTABS, SetFrame.TILES, SetFrame.BOTTOMTABS,
    SetFrame.RAIL, SetFrame.LETTERS, SetFrame.CFN, SetFrame.SIDEMENU -> ChipStyle.SQUARE
    SetFrame.MANUAL, SetFrame.LEATHER, SetFrame.ENGRAVED, SetFrame.BOOKLET -> ChipStyle.TAG
    SetFrame.LCD -> ChipStyle.LCD
    else -> ChipStyle.PILL
}

/** Two panes (navigation + page) for the frames that have them, from this width (landscape, tablets). */
internal val WIDE = 600.dp

// ------------------------------------------------------------------ background and top bar

internal fun Modifier.frameBackground(f: SetFrame): Modifier = when (f) {
    SetFrame.GLASSPANE, SetFrame.PRINTS, SetFrame.ICONMENU, SetFrame.NOTEBOOK -> this.frame3Background(f)
    SetFrame.IOS_CLASSIC -> this.background(SheetBg).drawBehind {
        // pinstripes
        var x = 0f
        val step = 7.dp.toPx()
        while (x < size.width) { drawLine(Color.Black.copy(alpha = if (Themes.dark) 0.18f else 0.05f), Offset(x, 0f), Offset(x, size.height), 2.dp.toPx()); x += step }
    }
    SetFrame.MANUAL -> this.background(SheetBg).drawBehind {
        var y = 0f
        val step = 24.dp.toPx()
        while (y < size.height) { drawLine(Ink.copy(alpha = 0.035f), Offset(0f, y), Offset(size.width, y), 1f); y += step }
    }
    else -> this.frame2Background(f)
}

/** Back key with the content description the rest of the app (and the tests) use. */
@Composable
private fun BackKey(onBack: () -> Unit, tint: Color = Ink, close: Boolean = false) {
    Box(
        Modifier.size(44.dp).clip(RoundedCornerShape(50)).clickable(onClick = onBack).semantics { contentDescription = tx("뒤로") },
        contentAlignment = Alignment.Center,
    ) { Icon(if (close) Icons.Filled.Close else Icons.AutoMirrored.Filled.ArrowBack, null, tint = tint) }
}

/** The top bar of [f]; [title] is the page's title or null on the first page. */
@Composable
internal fun FrameBar(f: SetFrame, title: String?, chapter: Int, onBack: () -> Unit) {
    val p = Themes.p
    val t = title ?: tx("설정")
    when (f) {
        SetFrame.GLASSPANE, SetFrame.PRINTS, SetFrame.ICONMENU, SetFrame.NOTEBOOK -> Frame3Bar(f, title, onBack)
        SetFrame.PLAIN, SetFrame.MATERIAL -> Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            BackKey(onBack)
            Text(t, color = Ink, fontSize = if (f == SetFrame.MATERIAL) 22.sp else 20.sp, fontWeight = if (f == SetFrame.MATERIAL) FontWeight.Normal else FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp))
        }
        SetFrame.HUD -> Row(
            Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 6.dp).drawBehind {
                drawLine(p.accent.copy(alpha = 0.6f), Offset(0f, size.height - 1f), Offset(size.width, size.height - 1f), 1f)
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BackKey(onBack)
            Text("SETTINGS", color = p.accent, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            if (title != null) Text("  /  $title", color = p.lcdInk, fontSize = 14.sp, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        SetFrame.ONEUI -> Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) { BackKey(onBack) }
            // the large title area of the first page; pages keep a smaller one
            Box(Modifier.fillMaxWidth().height(if (title == null) 120.dp else 64.dp).padding(horizontal = 26.dp), contentAlignment = Alignment.BottomStart) {
                Text(t, color = Ink, fontSize = if (title == null) 34.sp else 24.sp, fontWeight = FontWeight.Normal, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 12.dp))
            }
        }
        SetFrame.HOLO -> Row(
            Modifier.fillMaxWidth().height(52.dp).background(p.plate).drawBehind {
                drawRect(p.accent, Offset(0f, size.height - 2.dp.toPx()), androidx.compose.ui.geometry.Size(size.width, 2.dp.toPx()))
            }.padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BackKey(onBack)
            Box(Modifier.size(26.dp).clip(RoundedCornerShape(4.dp)).background(p.accent), contentAlignment = Alignment.Center) {
                Text("R", color = p.onAccent, fontSize = 14.sp, fontWeight = FontWeight.Black)
            }
            Text("  $t", color = Ink, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        SetFrame.IOS -> Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(46.dp)) {
                Row(
                    Modifier.align(Alignment.CenterStart).padding(start = 6.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onBack)
                        .semantics { contentDescription = tx("뒤로") }.padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) { Text("‹ " + if (title == null) tx("닫기") else tx("설정"), color = p.accent, fontSize = 17.sp, maxLines = 1) }
                if (title != null) Text(title, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.Center).widthIn(max = 220.dp))
            }
            if (title == null) Text(tx("설정"), color = Ink, fontSize = 32.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 20.dp, bottom = 6.dp))
        }
        SetFrame.IOS_CLASSIC -> Box(
            Modifier.fillMaxWidth().height(48.dp).background(
                Brush.verticalGradient(if (Themes.dark) listOf(Color(0xFF4A4D52), Color(0xFF1C1D20)) else listOf(Color(0xFFB2BED0), Color(0xFF6D84A2)))
            ).drawBehind { drawLine(Color.Black.copy(alpha = 0.5f), Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f) },
        ) {
            Text(
                if (title == null) tx("닫기") else tx("설정"), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 8.dp).clip(RoundedCornerShape(6.dp))
                    .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.25f), Color.Black.copy(alpha = 0.15f))))
                    .border(1.dp, Color.Black.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                    .clickable(onClick = onBack).semantics { contentDescription = tx("뒤로") }.padding(horizontal = 12.dp, vertical = 6.dp),
            )
            Text(t, style = TextStyle(color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, shadow = Shadow(Color.Black.copy(alpha = 0.5f), Offset(0f, -2f), 1f)),
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.Center).widthIn(max = 220.dp))
        }
        SetFrame.TABS -> Row(
            Modifier.fillMaxWidth().height(48.dp).background(p.plate).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("MENU", color = p.onAccent, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp,
                modifier = Modifier.padding(start = 6.dp).clip(RoundedCornerShape(3.dp)).background(p.accent).padding(horizontal = 7.dp, vertical = 3.dp))
            Text("  $t", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            BackKey(onBack, close = true)
        }
        SetFrame.MANUAL -> Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            BackKey(onBack)
            Text(if (title == null) tx("사용 설명서") else txf("제{0}장  {1}", chapter, title), color = Ink, fontSize = 19.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp))
        }
        SetFrame.WIN -> Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            BackKey(onBack)
            Text(if (title == null) tx("설정") else txf("설정  ›  {0}", title), color = Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 6.dp))
        }
        SetFrame.GNOME -> Box(Modifier.fillMaxWidth().height(48.dp).background(p.card).drawBehind {
            drawLine(Hairline, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f)
        }) {
            Box(
                Modifier.align(Alignment.CenterStart).padding(start = 8.dp).size(34.dp).clip(RoundedCornerShape(8.dp)).background(p.chip)
                    .clickable(onClick = onBack).semantics { contentDescription = tx("뒤로") },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Ink, modifier = Modifier.size(18.dp)) }
            Text(t, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center).widthIn(max = 220.dp))
        }
        else -> Frame2Bar(f, title, chapter, onBack)
    }
}

/** "RealCam 일반 설정으로 보기" (or back to the skin's own frame) at the top of settings. */
@Composable
internal fun FrameSwitch(vm: CameraViewModel) {
    val skin = Themes.skin
    if (skin == Skin.STANDARD) return
    val plain = vm.plainSettings
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clip(RoundedCornerShape(50)).background(Chip)
            .clickable { vm.updatePlainSettings(!plain) }.testTag("frameSwitch").padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.SwapHoriz, null, tint = Accent, modifier = Modifier.size(18.dp))
        Text(if (plain) txf("  {0} 스타일 설정으로 보기", skin.label) else tx("  RealCam 일반 설정으로 보기…"), color = Ink, fontSize = 13.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Icon(Icons.Filled.ChevronRight, null, tint = TextDim, modifier = Modifier.size(18.dp))
    }
}

// ------------------------------------------------------------------ page lists

/** Page list on the first page of the list-type frames. */
@Composable
internal fun FramePageList(f: SetFrame, pages: List<Page>, summary: (Page) -> String, current: Page? = null, open: (Page) -> Unit) {
    val p = Themes.p
    when (f) {
        SetFrame.GLASSPANE, SetFrame.PRINTS, SetFrame.ICONMENU, SetFrame.NOTEBOOK -> Frame3PageList(f, pages, summary, current, open)
        SetFrame.HUD -> Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            pages.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { page ->
                        Column(
                            Modifier.weight(1f).heightIn(min = 92.dp).clip(RoundedCornerShape(p.radius.dp)).background(p.card)
                                .border(1.dp, if (current == page) p.accent else p.hairline, RoundedCornerShape(p.radius.dp))
                                .clickable { open(page) }.padding(12.dp),
                        ) {
                            Icon(page.icon, null, tint = p.accent, modifier = Modifier.size(20.dp))
                            Text(page.title, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, modifier = Modifier.padding(top = 8.dp))
                            Text(summary(page), color = p.lcdInk.copy(alpha = 0.8f), fontSize = 10.sp, fontFamily = FontFamily.Monospace, maxLines = 2,
                                overflow = TextOverflow.Ellipsis, lineHeight = 13.sp)
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        SetFrame.MANUAL -> FrameGroup {
            Text(tx("차례"), color = Ink, fontSize = 17.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 6.dp))
            pages.forEachIndexed { i, page ->
                Row(Modifier.fillMaxWidth().clickable { open(page) }.padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.Bottom) {
                    Text("${i + 1}.", color = Accent, fontSize = 15.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, modifier = Modifier.width(30.dp))
                    Column(Modifier.weight(1f)) {
                        Text(page.title, color = Ink, fontSize = 15.sp, fontFamily = FontFamily.Serif, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(summary(page), color = TextDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(" ··· p.${(i + 1) * 4}", color = TextDim, fontSize = 12.sp, fontFamily = FontFamily.Serif, maxLines = 1)
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        SetFrame.SIMPLE, SetFrame.MINIMAL, SetFrame.TILES, SetFrame.LEATHER, SetFrame.LCD, SetFrame.CFN, SetFrame.ENGRAVED, SetFrame.BOOKLET ->
            Frame2PageList(f, pages, summary, current, open)
        else -> FrameGroup {
            pages.forEachIndexed { i, page ->
                if (i > 0) FrameDivider()
                val sel = current == page
                Row(
                    Modifier.fillMaxWidth().background(if (sel) p.chip else Color.Transparent).clickable { open(page) }
                        .padding(horizontal = 16.dp, vertical = if (f == SetFrame.MATERIAL) 16.dp else 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (sel && (f == SetFrame.WIN || f == SetFrame.GNOME)) Box(Modifier.padding(end = 8.dp).size(width = 3.dp, height = 18.dp).clip(RoundedCornerShape(2.dp)).background(p.accent))
                    PageIcon(f, page, i)
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(page.title, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(summary(page), color = TextDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (f != SetFrame.WIN) Icon(Icons.Filled.ChevronRight, null, tint = TextDim)
                }
            }
        }
    }
}

private val IOS_COLORS = listOf(0xFF8E8E93, 0xFF34C759, 0xFFFF9500, 0xFF007AFF, 0xFFAF52DE, 0xFF5856D6, 0xFFFF3B30, 0xFF30B0C7, 0xFF8E8E93)
private val ONEUI_COLORS = listOf(0xFF6B7BFF, 0xFF3DB48C, 0xFFF0644B, 0xFF4A90E2, 0xFF9B6BDB, 0xFF2BB3C0, 0xFFF5A623, 0xFF5C6BC0, 0xFF78909C)

@Composable
private fun PageIcon(f: SetFrame, page: Page, i: Int) {
    val p = Themes.p
    when (f) {
        SetFrame.IOS, SetFrame.IOS_CLASSIC -> Box(Modifier.size(30.dp).clip(RoundedCornerShape(7.dp)).background(Color(IOS_COLORS[i % IOS_COLORS.size])),
            contentAlignment = Alignment.Center) { Icon(page.icon, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
        SetFrame.ONEUI -> Box(Modifier.size(34.dp).clip(CircleShape).background(Color(ONEUI_COLORS[i % ONEUI_COLORS.size])),
            contentAlignment = Alignment.Center) { Icon(page.icon, null, tint = Color.White, modifier = Modifier.size(19.dp)) }
        SetFrame.HOLO, SetFrame.MATERIAL, SetFrame.WIN, SetFrame.GNOME -> Icon(page.icon, null, tint = if (f == SetFrame.HOLO) p.accent else Ink, modifier = Modifier.size(22.dp))
        else -> Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(Chip), contentAlignment = Alignment.Center) {
            Icon(page.icon, null, tint = if (page == Page.LABS || page == Page.TWEAK) Accent else Ink, modifier = Modifier.size(19.dp))
        }
    }
}

/** Camera menu tabs: a strip across the top (portrait) or a rail down the side (landscape). The first tab is the menu's home. */
@Composable
internal fun FrameTabs(f: SetFrame, pages: List<Page>, current: Page?, vertical: Boolean, open: (Page?) -> Unit) {
    if (f != SetFrame.TABS) { Frame2Tabs(f, pages, current, vertical, open); return }
    val p = Themes.p
    @Composable
    fun tab(page: Page?, label: String, mod: Modifier) {
        val sel = current == page
        Column(
            mod.background(if (sel) p.card else Color.Transparent).clickable { open(page) }
                .padding(horizontal = if (vertical) 14.dp else 12.dp, vertical = if (vertical) 10.dp else 8.dp),
            horizontalAlignment = if (vertical) Alignment.Start else Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HomeTabDot(page) { Icon(page?.icon ?: Icons.Filled.Home, null, tint = if (sel) p.accent else TextDim, modifier = Modifier.size(if (vertical) 22.dp else 23.dp)) }
                if (vertical) Text(label, color = if (sel) Ink else TextDim, fontSize = 15.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 10.dp))
            }
            if (!vertical) Text(label, color = if (sel) Ink else TextDim, fontSize = 12.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1, modifier = Modifier.padding(top = 2.dp))
            Box(Modifier.padding(top = 4.dp).then(if (vertical) Modifier.fillMaxWidth() else Modifier.width(28.dp)).height(2.dp).background(if (sel) p.accent else Color.Transparent))
        }
    }
    val all = listOf<Page?>(null) + pages
    if (vertical) Column(Modifier.width(196.dp).fillMaxHeight().background(p.plate).verticalScroll(rememberScrollState()).padding(vertical = 6.dp)) {
        all.forEach { pg -> tab(pg, pg?.title ?: homeTabLabel(long = true), Modifier.fillMaxWidth()) }
    } else Row(Modifier.fillMaxWidth().background(p.plate).horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp)) {
        all.forEach { pg -> tab(pg, pg?.short ?: homeTabLabel(), Modifier) }
    }
}

// ------------------------------------------------------------------ headers, groups, dividers

@Composable
internal fun FrameHeader(t: String) {
    val p = Themes.p
    when (LocalSetFrame.current) {
        SetFrame.GLASSPANE, SetFrame.PRINTS, SetFrame.ICONMENU, SetFrame.NOTEBOOK -> Frame3Header(LocalSetFrame.current, t)
        SetFrame.HUD -> Text(t, color = p.accent, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp,
            modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 6.dp))
        SetFrame.HOLO -> Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
            Text(t, color = p.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, bottom = 4.dp))
            HorizontalDivider(color = p.accent.copy(alpha = 0.6f), thickness = 1.dp)
        }
        SetFrame.MATERIAL -> Text(t, color = p.accent, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 28.dp, top = 20.dp, bottom = 8.dp))
        SetFrame.IOS_CLASSIC -> Text(t, style = TextStyle(color = if (Themes.dark) Ink else Color(0xFF4C566C), fontSize = 15.sp, fontWeight = FontWeight.Bold,
            shadow = Shadow(if (Themes.dark) Color.Black else Color.White, Offset(0f, 1.5f), 0f)), modifier = Modifier.padding(start = 24.dp, top = 18.dp, bottom = 6.dp))
        SetFrame.TABS -> Row(Modifier.padding(start = 14.dp, top = 16.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(width = 3.dp, height = 13.dp).background(p.accent))
            Text("  $t", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        SetFrame.MANUAL -> Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 20.dp, bottom = 6.dp)) {
            Text("§ $t", color = Ink, fontSize = 15.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
            HorizontalDivider(color = Ink.copy(alpha = 0.4f), thickness = 1.dp, modifier = Modifier.padding(top = 3.dp))
        }
        SetFrame.WIN -> Text(t, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 16.dp, top = 18.dp, bottom = 6.dp))
        SetFrame.GNOME -> Text(t, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 24.dp, top = 18.dp, bottom = 6.dp))
        SetFrame.PLAIN, SetFrame.ONEUI, SetFrame.IOS -> Text(t, color = TextDim, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 28.dp, top = 18.dp, bottom = 6.dp))
        else -> Frame2Header(LocalSetFrame.current, t)
    }
}

@Composable
internal fun FrameGroup(content: @Composable () -> Unit) {
    val p = Themes.p
    val r = RoundedCornerShape(CardRadius)
    val mod = when (LocalSetFrame.current) {
        SetFrame.GLASSPANE, SetFrame.PRINTS, SetFrame.ICONMENU, SetFrame.NOTEBOOK -> frame3GroupModifier(LocalSetFrame.current)
        SetFrame.HOLO -> Modifier.fillMaxWidth().background(CardBg)
        SetFrame.HUD -> Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(r).background(CardBg).border(1.dp, p.hairline, r)
            .drawBehind { drawRect(p.accent, size = androidx.compose.ui.geometry.Size(2.dp.toPx(), size.height)) }
        SetFrame.IOS_CLASSIC -> Modifier.fillMaxWidth().padding(horizontal = 10.dp).clip(r).background(CardBg).border(1.dp, Hairline, r)
        SetFrame.TABS -> Modifier.fillMaxWidth().padding(horizontal = 8.dp).background(CardBg).border(1.dp, Hairline)
        SetFrame.MANUAL -> Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(2.dp)).background(CardBg)
            .border(1.dp, Ink.copy(alpha = 0.25f), RoundedCornerShape(2.dp))
        SetFrame.WIN, SetFrame.GNOME -> Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(r).background(CardBg).border(1.dp, Hairline, r)
        else -> frame2GroupModifier(LocalSetFrame.current)
    }
    Column(mod) { content() }
}

@Composable
internal fun FrameDivider() = when (LocalSetFrame.current) {
    SetFrame.HOLO, SetFrame.TABS -> HorizontalDivider(color = Hairline, thickness = 1.dp)
    SetFrame.SIMPLE, SetFrame.TILES, SetFrame.LCD, SetFrame.MINIMAL -> Frame2Divider(LocalSetFrame.current)
    SetFrame.MANUAL -> HorizontalDivider(color = Ink.copy(alpha = 0.15f), thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 16.dp))
    else -> HorizontalDivider(color = Hairline, thickness = 0.5.dp, modifier = Modifier.padding(start = 16.dp))
}
