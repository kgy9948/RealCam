package dev.procam.ui


import dev.procam.tx
import dev.procam.txf
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.procam.RemoteShot
import dev.procam.RemoteViewerModel
import dev.procam.camera.LensCaps
import org.json.JSONObject
import kotlin.math.abs

/**
 * RealConnect (the remote viewfinder, viewer side): the DISP key steps through four screens, as a camera's DISP button
 * does — 라이브 (picture only) → 촬영 정보 (exposure readout you can change, like a camera's info display) → 최근 사진
 * (the camera phone's RealCam folder) → 설정 (the full control panel). Every theme draws them its own way.
 */
/** DISP screens: picture only, picture + info, info only (no picture, as a camera's shooting-information display), recent shots, the full panel. */
internal enum class Disp(val label: String) { LIVE(tx("라이브")), INFO(tx("라이브 + 정보")), PANEL(tx("촬영 정보")), GALLERY(tx("최근 사진")), SETTINGS(tx("설정")) }

internal fun Disp.next(): Disp = Disp.entries[(ordinal + 1) % Disp.entries.size]

/** How one theme draws RealConnect. */
internal class ConnectStyle(
    val skin: Skin,
    val disp: String,            // what the DISP key says
    val accent: Color,
    val onAccent: Color,
    val ink: Color,
    val dim: Color,
    val band: Color,             // info band / panels over the picture
    val font: FontFamily,
    val radius: Dp,
    val upper: Boolean,          // camera-like capitals
) {
    val family: SkinFamily get() = skin.family
    val shape: Shape get() = if (radius <= 0.dp) RectangleShape else RoundedCornerShape(radius)
    fun t(s: String) = if (upper) s.uppercase() else s
}

internal fun connectStyle(skin: Skin = Themes.skin): ConnectStyle {
    val p = paletteOf(skin, true)
    val disp = when (skin) {
        Skin.STANDARD, Skin.PRO, Skin.MIRAGE, Skin.MIRAGE_CLASSIC, Skin.EXPERT_LITE, Skin.SNAP, Skin.YELLOW, Skin.PRISM -> "DISP"
        Skin.ATELIER -> tx("노트")
        Skin.SIMPLE, Skin.GALAXY, Skin.TILE, Skin.GLASS -> tx("보기")
        Skin.GALAXY_CLASSIC -> tx("화면")
        Skin.BANANA, Skin.INSTANT -> tx("정보")
        Skin.BANANA_CLASSIC, Skin.MEDIUM -> "i"
        Skin.MODERN -> tx("디스플레이")
        Skin.VERDICT, Skin.EXPERT, Skin.PANEL, Skin.HALF -> "INFO"
        Skin.SILHOUETTE -> "MODE"
        Skin.FIND -> "VIEW"
        Skin.CERAMIC -> "DISPLAY"
        Skin.METAL -> "LCD"
        Skin.TERMINAL -> "disp"
    }
    val font = when {
        skin == Skin.CERAMIC || skin == Skin.TERMINAL -> FontFamily.Monospace
        skin.family == SkinFamily.CLASSIC || skin == Skin.ATELIER -> FontFamily.Serif
        else -> FontFamily.Default
    }
    val band = when (skin.family) {
        SkinFamily.CAMERA -> Color(0xD0000000)
        SkinFamily.CLASSIC -> if (skin == Skin.CERAMIC) Color(0xE0B8C4A0) else Color(0xE01C1A17)
        SkinFamily.PC -> if (skin == Skin.TERMINAL) Color(0xF02B0A1E) else Color(0xF0202020)
        SkinFamily.MOBILE -> Color(0x99101114)
        SkinFamily.REALCAM -> Color(0xB0101214)
    }
    val ink = if (skin == Skin.CERAMIC) Color(0xFF1E2616) else Color(0xFFF4F4F4)
    val dim = if (skin == Skin.CERAMIC) Color(0xFF4F5A42) else Color(0xFFA8ABB0)
    val radius = when (skin.family) {
        SkinFamily.CAMERA -> 2.dp
        SkinFamily.PC -> if (skin == Skin.TERMINAL) 0.dp else 4.dp
        SkinFamily.CLASSIC -> 6.dp
        SkinFamily.MOBILE -> if (skin == Skin.GALAXY_CLASSIC || skin == Skin.BANANA_CLASSIC) 8.dp else 22.dp
        SkinFamily.REALCAM -> 18.dp
    }
    return ConnectStyle(skin, disp, p.accent, p.onAccent, ink, dim, band, font, radius,
        upper = skin.family == SkinFamily.CAMERA || skin == Skin.METAL || skin == Skin.PRISM)
}

// ------------------------------------------------------------------ DISP key

/** The DISP key: label plus where in the four screens you are. Shaped per theme family. */
@Composable
internal fun DispKey(st: ConnectStyle, disp: Disp, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val dots: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.padding(top = 3.dp)) {
            Disp.entries.forEach { d -> Box(Modifier.size(if (d == disp) 6.dp else 4.dp).clip(CircleShape).background(if (d == disp) st.accent else st.dim)) }
        }
    }
    val base = modifier.testTag("dispKey")
    when (st.family) {
        SkinFamily.CAMERA -> Column(
            base.clip(RoundedCornerShape(3.dp)).background(Color(0xFF1A1A1A)).border(1.dp, Color(0xFF5A5A5A), RoundedCornerShape(3.dp))
                .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(st.disp, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Text("${disp.ordinal + 1}/${Disp.entries.size}", color = st.accent, fontSize = 9.sp)
        }
        SkinFamily.CLASSIC -> Column(
            base.clip(RoundedCornerShape(6.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFFE4E1DA), Color(0xFFA9A59C))))
                .border(1.dp, Color(0xFF6B675F), RoundedCornerShape(6.dp)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(st.disp, color = Color(0xFF262421), fontSize = 12.sp, fontFamily = st.font, fontWeight = FontWeight.Bold)
            dots()
        }
        SkinFamily.PC -> Row(
            base.clip(st.shape).background(st.band).border(1.dp, st.accent.copy(alpha = 0.7f), st.shape).clickable(onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(if (st.skin == Skin.TERMINAL) "\$ ${st.disp} --${disp.name.lowercase()}" else "${st.disp}: ${disp.label} ▾",
                color = st.ink, fontSize = 12.sp, fontFamily = st.font)
        }
        SkinFamily.MOBILE -> Column(
            base.clip(RoundedCornerShape(50)).background(Color(0x66000000)).border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(50))
                .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(st.disp, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            dots()
        }
        SkinFamily.REALCAM -> Row(
            base.clip(RoundedCornerShape(50)).background(Color(0x99000000)).border(1.5.dp, st.accent, RoundedCornerShape(50))
                .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(st.disp, color = st.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(6.dp))
            Text(disp.label, color = Color.White, fontSize = 11.sp)
        }
    }
}

// ------------------------------------------------------------------ 촬영 정보 (info display)

/** What the info display lets you change. */
internal enum class InfoParam { PROG, SHUTTER, APERTURE, EV, ISO, WB, FOCUS, FLASH }

/** Where the info screen's changes go: the camera phone over RealConnect, or this phone's own camera (SLR / 스냅샷). */
interface InfoLink {
    val cameraName: String
    fun send(c: String, v: Any?)
}

private val VA_STOPS = listOf(1.4f, 2f, 2.8f, 4f, 5.6f, 8f, 11f, 16f)

private fun fmtAp(f: Double): String = if (f <= 0.0) "--" else if (f >= 10) "F${f.toInt()}" else "F%.1f".format(f).replace(".0", "")

/** Value text of [p] from the camera state, and whether it can be changed now. */
private fun infoValue(s: JSONObject, p: InfoParam): Pair<String, Boolean> {
    val pro = s.optBoolean("pro") && s.optBoolean("manualOk", true)
    return when (p) {
        InfoParam.PROG -> s.optString("glyph").ifBlank { s.optString("modeLabel") } to (s.optString("vprog").isNotEmpty())
        InfoParam.SHUTTER -> {
            val auto = s.optBoolean("shAuto") || !pro
            val v = if (auto) s.optLong("shLive") else s.optLong("sh")
            (if (v > 0) LensCaps.fmtShutter(v) else "--") to (pro && !s.optBoolean("lockSh"))
        }
        InfoParam.APERTURE -> {
            val va = s.optDouble("va", 0.0)
            val ap = s.optDouble("ap", 0.0).takeIf { it > 0 } ?: s.optDouble("apLive", 0.0)
            (if (va > 0) fmtAp(va) else fmtAp(ap)) to (s.optBoolean("pro") && (va > 0 || (!s.optBoolean("lockAp") && (s.optJSONArray("aps")?.length() ?: 0) > 1)))
        }
        InfoParam.EV -> "%+.1f".format(s.optInt("ev") * s.optDouble("evStep", 0.0)) to (s.optInt("evMax") > s.optInt("evMin"))
        InfoParam.ISO -> {
            val auto = s.optBoolean("isoAuto") || !pro
            (if (auto) "AUTO" + (s.optInt("isoLive").takeIf { it > 0 }?.let { " $it" } ?: "") else "${s.optInt("iso")}") to pro
        }
        InfoParam.WB -> s.optString("wbLabel").ifBlank { "AWB" } to s.optBoolean("pro")
        InfoParam.FOCUS -> s.optString("focusLabel").ifBlank { "AF" } to s.optBoolean("pro")
        InfoParam.FLASH -> {
            val a = s.optJSONArray("flashes")
            val n = s.optString("flash")
            val label = a?.let { arr -> (0 until arr.length()).mapNotNull { arr.optJSONArray(it) }.firstOrNull { it.optString(0) == n }?.optString(1) } ?: n
            label.ifBlank { "--" } to ((a?.length() ?: 0) > 1)
        }
    }
}

private fun infoTitle(p: InfoParam) = when (p) {
    InfoParam.PROG -> tx("노출 모드"); InfoParam.SHUTTER -> tx("셔터 스피드"); InfoParam.APERTURE -> tx("조리개"); InfoParam.EV -> tx("노출 보정")
    InfoParam.ISO -> "ISO"; InfoParam.WB -> tx("화이트밸런스"); InfoParam.FOCUS -> tx("초점"); InfoParam.FLASH -> tx("플래시")
}

/** One step of [p] up (+1) or down (−1), sent to the camera. */
private fun stepParam(model: InfoLink, s: JSONObject, p: InfoParam, dir: Int) {
    when (p) {
        InfoParam.PROG -> {
            val list = s.optJSONArray("vprogs") ?: return
            val ids = (0 until list.length()).mapNotNull { list.optJSONArray(it)?.optString(0) }
            if (ids.isEmpty()) return
            val i = ids.indexOf(s.optString("vprog")).coerceAtLeast(0)
            model.send("vprog", ids[(i + dir + ids.size) % ids.size])
        }
        InfoParam.SHUTTER -> {
            val stops = SHUTTER_STOPS.filter { it in s.optLong("shMin", 0L)..s.optLong("shMax", Long.MAX_VALUE) }.sorted()
            if (stops.isEmpty()) return
            val cur = if (s.optBoolean("shAuto")) s.optLong("shLive") else s.optLong("sh")
            val i = stops.indices.minByOrNull { abs(stops[it] - cur) } ?: 0
            // right = faster shutter (shorter), as on a camera's rear dial
            model.send("sh", stops[(i - dir).coerceIn(0, stops.size - 1)])
        }
        InfoParam.APERTURE -> {
            val va = s.optDouble("va", 0.0)
            val list = if (va > 0) VA_STOPS.map { it.toDouble() } else (s.optJSONArray("aps")?.let { a -> (0 until a.length()).map { a.optDouble(it) } } ?: emptyList()).sorted()
            if (list.isEmpty()) return
            val cur = if (va > 0) va else s.optDouble("ap", 0.0).takeIf { it > 0 } ?: s.optDouble("apLive", list.first())
            val i = list.indices.minByOrNull { abs(list[it] - cur) } ?: 0
            model.send("ap", list[(i + dir).coerceIn(0, list.size - 1)])
        }
        InfoParam.EV -> model.send("ev", (s.optInt("ev") + dir).coerceIn(s.optInt("evMin"), s.optInt("evMax")))
        InfoParam.ISO -> {
            val stops = ISO_STOPS.filter { it in s.optInt("isoMin", 50)..s.optInt("isoMax", 3200) }
            if (stops.isEmpty()) return
            val cur = if (s.optBoolean("isoAuto")) s.optInt("isoLive", stops.first()) else s.optInt("iso")
            val i = stops.indices.minByOrNull { abs(stops[it] - cur) } ?: 0
            model.send("iso", stops[(i + dir).coerceIn(0, stops.size - 1)])
        }
        InfoParam.WB -> {
            val a = s.optJSONArray("wbs") ?: return
            val ids = (0 until a.length()).mapNotNull { a.optJSONArray(it)?.optString(0) }
            if (ids.isEmpty()) return
            val i = ids.indexOf(s.optString("wb")).coerceAtLeast(0)
            model.send("wb", ids[(i + dir + ids.size) % ids.size])
        }
        InfoParam.FLASH -> {
            val a = s.optJSONArray("flashes") ?: return
            val ids = (0 until a.length()).mapNotNull { a.optJSONArray(it)?.optString(0) }
            if (ids.isEmpty()) return
            val i = ids.indexOf(s.optString("flash")).coerceAtLeast(0)
            model.send("flash", ids[(i + dir + ids.size) % ids.size])
        }
        InfoParam.FOCUS -> {
            val ids = listOf("CONTINUOUS", "SINGLE", "MANUAL")
            val i = ids.indexOf(s.optString("focus")).coerceAtLeast(0)
            model.send("focus", ids[(i + dir + ids.size) % ids.size])
        }
    }
}

private fun autoOf(p: InfoParam): Pair<String, Any>? = when (p) {
    InfoParam.SHUTTER -> "sh" to 0L
    InfoParam.ISO -> "iso" to 0
    InfoParam.EV -> "ev" to 0
    InfoParam.WB -> "wb" to "AUTO"
    InfoParam.FOCUS -> "focus" to "CONTINUOUS"
    else -> null
}

/**
 * The info display drawn over the live picture: mode and status at the top, the exposure line at the bottom.
 * Tapping a value picks it; ◀ ▶ (or the ring on camera themes) then change it on the camera phone.
 */
@Composable
internal fun InfoOverlay(model: RemoteViewerModel, s: JSONObject, st: ConnectStyle, modifier: Modifier = Modifier) {
    var sel by remember { mutableStateOf<InfoParam?>(null) }
    val params = buildList {
        if (s.optString("vprog").isNotEmpty()) add(InfoParam.PROG)
        add(InfoParam.SHUTTER); add(InfoParam.APERTURE); add(InfoParam.EV); add(InfoParam.ISO); add(InfoParam.WB); add(InfoParam.FOCUS)
    }
    Box(modifier.fillMaxSize().testTag("connectInfo")) {
        // ---- top status
        Row(Modifier.align(Alignment.TopStart).padding(start = 58.dp, top = 12.dp, end = 176.dp), verticalAlignment = Alignment.CenterVertically) {
            InfoMode(s, st)
            Spacer(Modifier.width(8.dp))
            val status = listOfNotNull(
                if (s.optBoolean("video")) s.optString("vinfo").ifBlank { null } else listOf(s.optString("fmt"), s.optString("aspect").replace("R", "").replace("_", ":")).joinToString(" "),
                s.optInt("timer").takeIf { it > 0 }?.let { "⏱${it}s" },
                s.optInt("batt", -1).takeIf { it >= 0 }?.let { "▮ $it%" },
            ).joinToString("  ")
            Text(st.t(status), color = st.ink, fontSize = 11.sp, fontFamily = st.font, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clip(st.shape).background(st.band).padding(horizontal = 8.dp, vertical = 4.dp))
        }
        // ---- bottom: adjust strip + exposure line
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            sel?.let { p -> AdjustStrip(model, s, st, p) { sel = null } }
            when (st.family) {
                SkinFamily.CAMERA -> CameraInfoBand(s, st, params, sel) { sel = if (sel == it) null else it }
                SkinFamily.CLASSIC -> ClassicInfoPanel(s, st, params, sel) { sel = if (sel == it) null else it }
                SkinFamily.PC -> PcInfoWindow(s, st, params, sel) { sel = if (sel == it) null else it }
                SkinFamily.MOBILE -> MobileInfoCard(s, st, params, sel) { sel = if (sel == it) null else it }
                SkinFamily.REALCAM -> RealCamInfoPills(s, st, params, sel) { sel = if (sel == it) null else it }
            }
        }
    }
}

@Composable
private fun InfoMode(s: JSONObject, st: ConnectStyle) {
    val glyph = s.optString("glyph").ifBlank { "AUTO" }
    val video = s.optBoolean("video")
    when (st.family) {
        SkinFamily.CAMERA -> Text(glyph + if (video) " ●" else "", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.border(1.5.dp, Color.White, RoundedCornerShape(3.dp)).padding(horizontal = 6.dp, vertical = 1.dp))
        SkinFamily.CLASSIC -> Text(glyph, color = st.accent, fontSize = 18.sp, fontFamily = st.font, fontWeight = FontWeight.Bold,
            modifier = Modifier.clip(CircleShape).background(st.band).padding(horizontal = 10.dp, vertical = 2.dp))
        SkinFamily.PC -> Text("[$glyph]", color = st.accent, fontSize = 14.sp, fontFamily = st.font, fontWeight = FontWeight.Bold)
        else -> Text(s.optString("modeLabel").ifBlank { glyph } + if (glyph.length <= 2) " · $glyph" else "", color = Color.White, fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(50)).background(st.accent.copy(alpha = 0.85f)).padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

/** Value strip for the picked parameter: ◀ value ▶ (+ AUTO). */
@Composable
private fun AdjustStrip(model: InfoLink, s: JSONObject, st: ConnectStyle, p: InfoParam, onDone: () -> Unit) {
    val (value, free) = infoValue(s, p)
    Row(
        Modifier.padding(bottom = 8.dp).widthIn(max = 420.dp).clip(st.shape).background(st.band)
            .border(1.dp, st.accent.copy(alpha = 0.6f), st.shape).padding(horizontal = 6.dp, vertical = 4.dp).testTag("connectAdjust"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val key: @Composable (String, String, () -> Unit) -> Unit = { txt, tag, onClick ->
            Box(Modifier.size(40.dp).clip(if (st.family == SkinFamily.CAMERA || st.family == SkinFamily.PC) st.shape else CircleShape)
                .background(Color(0x33FFFFFF)).clickable(enabled = free, onClick = onClick).testTag(tag), contentAlignment = Alignment.Center) {
                Text(txt, color = if (free) st.ink else st.dim, fontSize = 16.sp, fontFamily = st.font)
            }
        }
        key("◀", "adjDown") { stepParam(model, s, p, -1) }
        Column(Modifier.widthIn(min = 120.dp).padding(horizontal = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(st.t(infoTitle(p)), color = st.dim, fontSize = 10.sp, fontFamily = st.font)
            Text(value, color = if (free) st.accent else st.dim, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = st.font, maxLines = 1)
            if (!free) Text(keepAll(lockNote(s, p)), color = st.dim, fontSize = 10.sp, textAlign = TextAlign.Center, lineHeight = 12.sp)
        }
        key("▶", "adjUp") { stepParam(model, s, p, +1) }
        autoOf(p)?.let { (c, v) ->
            if (free) Text("AUTO", color = st.ink, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = st.font,
                modifier = Modifier.padding(start = 6.dp).clip(st.shape).border(1.dp, st.dim, st.shape).clickable { model.send(c, v) }.padding(horizontal = 8.dp, vertical = 6.dp))
        }
        Text("✕", color = st.dim, fontSize = 14.sp, modifier = Modifier.padding(start = 4.dp).clip(CircleShape).clickable(onClick = onDone).padding(8.dp))
    }
}

private fun lockNote(s: JSONObject, p: InfoParam): String = when {
    p == InfoParam.PROG -> tx("프로 동영상(전문 모드)에서 고릅니다")
    !s.optBoolean("pro") -> tx("프로 계열 모드에서 바꿀 수 있습니다")
    p == InfoParam.SHUTTER -> tx("이 모드에서는 카메라가 정합니다")
    p == InfoParam.APERTURE -> tx("조리개 고정 렌즈 또는 자동 모드")
    else -> tx("이 렌즈에서는 바꿀 수 없습니다")
}

/** Mirrorless look: one black band, big white figures, an exposure scale under them. */
@Composable
private fun CameraInfoBand(s: JSONObject, st: ConnectStyle, params: List<InfoParam>, sel: InfoParam?, onPick: (InfoParam) -> Unit) {
    Column(Modifier.fillMaxWidth().background(st.band).padding(horizontal = 10.dp, vertical = 6.dp)) {
        EvScale(s, st, Modifier.align(Alignment.CenterHorizontally))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            params.forEach { p ->
                val (v, free) = infoValue(s, p)
                val big = p == InfoParam.SHUTTER || p == InfoParam.APERTURE || p == InfoParam.ISO || p == InfoParam.EV
                Text(if (p == InfoParam.ISO && !v.startsWith("AUTO")) "ISO $v" else if (p == InfoParam.ISO) "ISO " + v else v,
                    color = if (sel == p) st.accent else if (free) Color.White else Color(0xFFBDBDBD),
                    fontSize = if (big) 20.sp else 13.sp, fontWeight = if (big) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.padding(horizontal = 6.dp).then(if (sel == p) Modifier.border(1.5.dp, st.accent, RoundedCornerShape(2.dp)) else Modifier)
                        .clickable { onPick(p) }.testTag("info_${p.name}").padding(horizontal = 6.dp, vertical = 4.dp))
            }
        }
    }
}

/** −3 … 0 … +3 scale with a marker at the exposure compensation, drawn in camera white. */
@Composable
private fun EvScale(s: JSONObject, st: ConnectStyle, modifier: Modifier = Modifier) {
    val ev = (s.optInt("ev") * s.optDouble("evStep", 0.0)).toFloat().coerceIn(-3f, 3f)
    Canvas(modifier.width(220.dp).height(16.dp)) {
        val w = size.width; val y = size.height * 0.55f
        val ink = st.ink
        for (i in -9..9) {
            val x = w / 2 + i * (w / 2 - 4) / 9f
            val major = i % 3 == 0
            drawLine(ink, Offset(x, y - if (major) 5f else 2.5f), Offset(x, y + if (major) 5f else 2.5f), strokeWidth = if (i == 0) 2.5f else 1.5f)
        }
        val mx = w / 2 + ev / 3f * (w / 2 - 4)
        drawLine(st.accent, Offset(mx, 0f), Offset(mx, size.height), strokeWidth = 4f)
    }
}

/** Film / compact cameras: an LCD (or data-back) panel with labelled cells. */
@Composable
private fun ClassicInfoPanel(s: JSONObject, st: ConnectStyle, params: List<InfoParam>, sel: InfoParam?, onPick: (InfoParam) -> Unit) {
    Row(
        Modifier.padding(8.dp).clip(st.shape).background(st.band).border(2.dp, Color(0xFF8C877D), st.shape).padding(6.dp)
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        params.forEach { p ->
            val (v, free) = infoValue(s, p)
            Column(
                Modifier.clip(RoundedCornerShape(4.dp)).background(if (sel == p) st.accent.copy(alpha = 0.35f) else Color.Transparent)
                    .clickable { onPick(p) }.testTag("info_${p.name}").padding(horizontal = 8.dp, vertical = 3.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(st.t(shortTitle(p)), color = st.dim, fontSize = 9.sp, fontFamily = st.font)
                Text(v, color = if (free) st.ink else st.dim, fontSize = 15.sp, fontFamily = st.font, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

/** Desktop themes: a small properties window. */
@Composable
private fun PcInfoWindow(s: JSONObject, st: ConnectStyle, params: List<InfoParam>, sel: InfoParam?, onPick: (InfoParam) -> Unit) {
    val glass = st.skin == Skin.GLASS
    val term = st.skin == Skin.TERMINAL
    val frame = if (glass) Modifier.padding(10.dp).widthIn(max = 520.dp).glass(st.shape, dark = true)
        else Modifier.padding(8.dp).widthIn(max = 520.dp).clip(st.shape).background(st.band).border(1.dp, st.accent.copy(alpha = 0.5f), st.shape)
    Column(frame) {
        Row(Modifier.fillMaxWidth().background(if (glass) Color.Transparent else st.accent.copy(alpha = if (term) 0.9f else 0.25f))
            .padding(horizontal = if (glass) 12.dp else 8.dp, vertical = if (glass) 7.dp else 3.dp), verticalAlignment = Alignment.CenterVertically) {
            if (glass) {
                listOf(Color(0xFFFF5F57), Color(0xFFFEBC2E), Color(0xFF28C840)).forEach { c ->
                    Box(Modifier.padding(end = 6.dp).size(10.dp).clip(CircleShape).background(c))
                }
                Spacer(Modifier.width(6.dp))
            }
            Text(if (term) "realconnect@camera: ~/exposure" else tx("촬영 정보 — RealConnect"), color = if (term) Color.White else st.ink,
                fontSize = 11.sp, fontFamily = st.font, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (!glass) Text("─ □ ✕", color = st.dim, fontSize = 10.sp)
        }
        // values in a grid (4 a row) so none is cut off at the window edge
        Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            params.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    row.forEach { p ->
                        val (v, free) = infoValue(s, p)
                        Column(
                            Modifier.weight(1f).clip(if (glass) RoundedCornerShape(10.dp) else st.shape)
                                .background(if (sel == p) st.accent else Color.Transparent).clickable { onPick(p) }
                                .testTag("info_${p.name}").padding(horizontal = 6.dp, vertical = 4.dp),
                        ) {
                            Text(if (term) "${shortTitle(p).lowercase()}=" else shortTitle(p), color = if (sel == p) st.onAccent.copy(alpha = 0.8f) else st.dim,
                                fontSize = 10.sp, fontFamily = st.font, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(v, color = if (sel == p) st.onAccent else if (free) st.ink else st.dim, fontSize = 13.sp, fontFamily = st.font,
                                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** Phone themes: a frosted card with the values in a two-line grid. */
@Composable
private fun MobileInfoCard(s: JSONObject, st: ConnectStyle, params: List<InfoParam>, sel: InfoParam?, onPick: (InfoParam) -> Unit) {
    Row(
        Modifier.padding(10.dp).clip(st.shape).background(st.band).border(0.5.dp, Color(0x40FFFFFF), st.shape).padding(horizontal = 6.dp, vertical = 8.dp)
            .horizontalScroll(rememberScrollState()),
    ) {
        params.forEach { p ->
            val (v, free) = infoValue(s, p)
            Column(
                Modifier.clip(RoundedCornerShape(14.dp)).background(if (sel == p) st.accent else Color.Transparent).clickable { onPick(p) }
                    .testTag("info_${p.name}").padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(shortTitle(p), color = if (sel == p) st.onAccent else st.dim, fontSize = 10.sp)
                Text(v, color = if (sel == p) st.onAccent else if (free) Color.White else st.dim, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

/** RealCam themes: separate pills along the bottom, the picked one in the accent colour. */
@Composable
private fun RealCamInfoPills(s: JSONObject, st: ConnectStyle, params: List<InfoParam>, sel: InfoParam?, onPick: (InfoParam) -> Unit) {
    Row(Modifier.padding(10.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        params.forEach { p ->
            val (v, free) = infoValue(s, p)
            Text((if (p == InfoParam.ISO) "ISO " else if (p == InfoParam.EV) "EV " else "") + v,
                color = if (sel == p) st.onAccent else if (free) Color.White else st.dim, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (sel == p) st.accent else st.band)
                    .border(1.dp, if (free) st.accent.copy(alpha = 0.6f) else Color.Transparent, RoundedCornerShape(50))
                    .clickable { onPick(p) }.testTag("info_${p.name}").padding(horizontal = 12.dp, vertical = 7.dp))
        }
    }
}

private fun shortTitle(p: InfoParam) = when (p) {
    InfoParam.PROG -> tx("모드"); InfoParam.SHUTTER -> tx("셔터"); InfoParam.APERTURE -> tx("조리개"); InfoParam.EV -> "EV"
    InfoParam.ISO -> "ISO"; InfoParam.WB -> "WB"; InfoParam.FOCUS -> tx("초점"); InfoParam.FLASH -> tx("플래시")
}

// ------------------------------------------------------------------ 촬영 정보 only (no live picture)

/** Background of the info-only screen per theme. */
private fun panelBg(st: ConnectStyle): Brush = when (st.family) {
    SkinFamily.CAMERA -> SolidColor(Color.Black)
    SkinFamily.CLASSIC -> if (st.skin == Skin.CERAMIC) SolidColor(Color(0xFFA9B394)) else Brush.verticalGradient(listOf(Color(0xFF221E18), Color(0xFF12100D)))
    SkinFamily.PC -> when (st.skin) {
        Skin.TERMINAL -> SolidColor(Color(0xFF2B0A1E))
        Skin.GLASS -> Brush.linearGradient(listOf(Color(0xFF1B2A4A), Color(0xFF3A2350), Color(0xFF12324A)))
        else -> SolidColor(Color(0xFF1B1B1B))
    }
    SkinFamily.MOBILE -> Brush.verticalGradient(listOf(Color(0xFF15171B), Color(0xFF0B0C0E)))
    SkinFamily.REALCAM -> Brush.radialGradient(listOf(st.accent.copy(alpha = 0.10f), Color(0xFF0B0C0E)), radius = 1600f)
}

/**
 * DISP › 촬영 정보: the camera's shooting information without the picture, like a mirrorless / DSLR info display.
 * Big shutter speed and aperture, the exposure scale, the rest in cells; tap one to change it, shutter at the bottom.
 */
@Composable
internal fun InfoPanelScreen(model: RemoteViewerModel, s: JSONObject, st: ConnectStyle, landscape: Boolean) {
    var sel by remember { mutableStateOf<InfoParam?>(null) }
    val pick: (InfoParam) -> Unit = { sel = if (sel == it) null else it }
    val small = buildList {
        if (s.optString("vprog").isNotEmpty()) add(InfoParam.PROG)
        add(InfoParam.ISO); add(InfoParam.EV); add(InfoParam.WB); add(InfoParam.FOCUS)
    }
    Box(Modifier.fillMaxSize().background(panelBg(st)).testTag("connectPanel")) {
        Row(Modifier.align(Alignment.TopStart).padding(start = 58.dp, top = 12.dp, end = 176.dp), verticalAlignment = Alignment.CenterVertically) {
            InfoMode(s, st)
            Spacer(Modifier.width(8.dp))
            Text(st.t(model.cameraName), color = st.dim, fontSize = 12.sp, fontFamily = st.font, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(
            Modifier.fillMaxSize().padding(top = 60.dp, start = 14.dp, end = 14.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.weight(1f).widthIn(max = 640.dp).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (st.skin == Skin.TERMINAL) TerminalPanel(s, st, listOf(InfoParam.SHUTTER, InfoParam.APERTURE) + small, sel, pick)
                else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PanelCell(s, st, InfoParam.SHUTTER, sel, big = true, Modifier.weight(1f), pick)
                        PanelCell(s, st, InfoParam.APERTURE, sel, big = true, Modifier.weight(1f), pick)
                    }
                    PanelEvRow(s, st)
                    small.chunked(if (landscape) small.size else 3).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { p -> PanelCell(s, st, p, sel, big = false, Modifier.weight(1f), pick) }
                            repeat((if (landscape) small.size else 3) - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                PanelStatus(model, s, st)
            }
            sel?.let { p -> AdjustStrip(model, s, st, p) { sel = null } }
            ConnectShutter(model, s, st, Modifier.padding(top = 4.dp))
        }
        val count = s.optInt("count")
        if (count > 0) Text("$count", color = st.ink, fontSize = 96.sp, fontWeight = FontWeight.Bold, fontFamily = st.font, modifier = Modifier.align(Alignment.Center))
    }
}

/** One value on the info-only screen, drawn the theme's way. */
@Composable
private fun PanelCell(s: JSONObject, st: ConnectStyle, p: InfoParam, sel: InfoParam?, big: Boolean, modifier: Modifier, onPick: (InfoParam) -> Unit) {
    val (v, free) = infoValue(s, p)
    val on = sel == p
    val valueColor = when { on && st.family != SkinFamily.CAMERA -> st.onAccent; on -> st.accent; free -> st.ink; else -> st.dim }
    val labelColor = if (on && st.family != SkinFamily.CAMERA) st.onAccent.copy(alpha = 0.8f) else st.dim
    val shape: Shape = when (st.family) {
        SkinFamily.CAMERA -> RoundedCornerShape(2.dp)
        SkinFamily.CLASSIC -> RoundedCornerShape(6.dp)
        SkinFamily.PC -> if (st.skin == Skin.GLASS) RoundedCornerShape(16.dp) else RoundedCornerShape(4.dp)
        SkinFamily.MOBILE -> RoundedCornerShape(if (st.skin == Skin.GALAXY_CLASSIC || st.skin == Skin.BANANA_CLASSIC) 8.dp else 20.dp)
        SkinFamily.REALCAM -> if (big) RoundedCornerShape(26.dp) else RoundedCornerShape(50)
    }
    val base = modifier.clip(shape)
    val dressed = when (st.family) {
        // camera: bare figures on black, the picked one boxed in the accent colour
        SkinFamily.CAMERA -> base.then(if (on) Modifier.border(2.dp, st.accent, shape) else Modifier)
        SkinFamily.CLASSIC -> base.background(if (on) st.accent else st.band).border(1.5.dp, if (st.skin == Skin.CERAMIC) Color(0xFF5E6A4E) else Color(0xFF8C877D), shape)
        SkinFamily.PC -> if (st.skin == Skin.GLASS) base.then(if (on) Modifier.background(st.accent) else Modifier.glass(shape, dark = true))
            else base.background(if (on) st.accent else Color(0x22FFFFFF)).border(1.dp, st.accent.copy(alpha = 0.45f), shape)
        SkinFamily.MOBILE -> base.background(if (on) st.accent else Color(0x1FFFFFFF))
        SkinFamily.REALCAM -> base.background(if (on) st.accent else Color(0x14FFFFFF)).border(1.5.dp, st.accent.copy(alpha = if (on) 1f else 0.45f), shape)
    }
    Column(
        dressed.clickable { onPick(p) }.testTag("info_${p.name}").padding(horizontal = 12.dp, vertical = if (big) 12.dp else 8.dp),
        horizontalAlignment = if (st.family == SkinFamily.MOBILE || st.family == SkinFamily.PC) Alignment.Start else Alignment.CenterHorizontally,
    ) {
        // small cells sit three to a row: English uses the short names there ("Exposure comp." → "EV")
        FitText(st.t(if (big || !dev.procam.L.en) infoTitle(p) else shortTitle(p)), TextStyle(color = labelColor, fontSize = 11.sp, fontFamily = st.font),
            align = if (st.family == SkinFamily.MOBILE || st.family == SkinFamily.PC) Alignment.CenterStart else Alignment.Center)
        // the value shrinks to fit its cell (ISO 3200 / AUTO 400 in a narrow third or sixth of the row) instead of being cut
        FitText(if (p == InfoParam.ISO && st.family == SkinFamily.CAMERA && !v.startsWith("AUTO")) "ISO $v" else v,
            TextStyle(color = valueColor, fontSize = if (big) 38.sp else 19.sp, fontWeight = if (st.family == SkinFamily.CLASSIC) FontWeight.Bold else FontWeight.SemiBold,
                fontFamily = st.font),
            align = if (st.family == SkinFamily.MOBILE || st.family == SkinFamily.PC) Alignment.CenterStart else Alignment.Center)
    }
}

/** One line of text at [style]'s size, or smaller (down to 45 %) when it would not fit the width it gets. */
@Composable
internal fun FitText(text: String, style: TextStyle, modifier: Modifier = Modifier, align: Alignment = Alignment.Center) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = align) {
        val maxPx = constraints.maxWidth
        val size = remember(text, style, maxPx) {
            var fs = style.fontSize
            if (maxPx > 0 && maxPx != androidx.compose.ui.unit.Constraints.Infinity) {
                val min = style.fontSize * 0.45f
                while (fs > min && measurer.measure(text, style.copy(fontSize = fs), maxLines = 1, softWrap = false).size.width > maxPx) fs *= 0.92f
            }
            fs
        }
        Text(text, style = style.copy(fontSize = size), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
    }
}

/** The exposure scale under the big figures. */
@Composable
private fun PanelEvRow(s: JSONObject, st: ConnectStyle) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Text(st.t(tx("노출")), color = st.dim, fontSize = 11.sp, fontFamily = st.font)
        Spacer(Modifier.width(8.dp))
        EvScale(s, st)
        Spacer(Modifier.width(8.dp))
        Text("%+.1f".format(s.optInt("ev") * s.optDouble("evStep", 0.0)), color = st.ink, fontSize = 13.sp, fontFamily = st.font)
    }
}

/** TERMINAL: the values as a key = value listing. */
@Composable
private fun TerminalPanel(s: JSONObject, st: ConnectStyle, params: List<InfoParam>, sel: InfoParam?, onPick: (InfoParam) -> Unit) {
    Column(Modifier.fillMaxWidth().background(Color(0x33000000)).border(1.dp, st.accent.copy(alpha = 0.6f)).padding(10.dp)) {
        Text("\$ realconnect status --exposure", color = st.accent, fontSize = 13.sp, fontFamily = st.font)
        params.forEach { p ->
            val (v, free) = infoValue(s, p)
            Text(
                "  " + termKey(p).padEnd(9) + "= " + v + if (!free) "  (auto)" else "",
                color = if (sel == p) st.onAccent else if (free) st.ink else st.dim, fontSize = if (p == InfoParam.SHUTTER || p == InfoParam.APERTURE) 22.sp else 16.sp,
                fontFamily = st.font, maxLines = 1,
                modifier = Modifier.fillMaxWidth().background(if (sel == p) st.accent else Color.Transparent).clickable { onPick(p) }
                    .testTag("info_${p.name}").padding(vertical = 3.dp),
            )
        }
    }
}

private fun termKey(p: InfoParam) = when (p) {
    InfoParam.PROG -> "program"; InfoParam.SHUTTER -> "shutter"; InfoParam.APERTURE -> "aperture"; InfoParam.EV -> "ev"
    InfoParam.ISO -> "iso"; InfoParam.WB -> "wb"; InfoParam.FOCUS -> "focus"; InfoParam.FLASH -> "flash"
}

// ------------------------------------------------------------------ SLR / 스냅샷 on this phone

/**
 * SLR (camera themes) and 스냅샷 (classic themes): this phone's own shooting information in place of the picture, drawn
 * like RealConnect's DISP › 촬영 정보. Values are tapped to change; the theme's zoom bar and lens key stay on top of it.
 * The live picture is shown only while the shutter is held (CameraScreen).
 */
@Composable
internal fun HoldInfoScreen(vm: dev.procam.CameraViewModel, landscape: Boolean, modifier: Modifier = Modifier) {
    val st = connectStyle()
    // read like RealConnect's state stream (every 150 ms), and at once after each change made here
    var s by remember(vm) { mutableStateOf(dev.procam.remote.RemoteHost.stateOf(vm)) }
    androidx.compose.runtime.LaunchedEffect(vm) {
        while (true) { kotlinx.coroutines.delay(150); s = dev.procam.remote.RemoteHost.stateOf(vm) }
    }
    val link = remember(vm) {
        object : InfoLink {
            override val cameraName: String get() = vm.lens?.longName ?: ""
            override fun send(c: String, v: Any?) {
                dev.procam.remote.RemoteHost.applyCommand(vm, JSONObject().put("c", c).apply { if (v != null) put("v", v) })
                s = dev.procam.remote.RemoteHost.stateOf(vm)
            }
        }
    }
    var sel by remember { mutableStateOf<InfoParam?>(null) }
    val pick: (InfoParam) -> Unit = { sel = if (sel == it) null else it }
    val snap = vm.mode == dev.procam.camera.CaptureMode.SNAP
    val small = if (snap) listOf(InfoParam.EV, InfoParam.FLASH, InfoParam.ISO)
        else listOf(InfoParam.PROG, InfoParam.ISO, InfoParam.EV, InfoParam.WB, InfoParam.FOCUS, InfoParam.FLASH)
    val perRow = if (landscape) small.size else 3
    // taps on the empty panel must not reach the (hidden) viewfinder underneath: no focus taps through it
    Box(modifier.background(panelBg(st)).pointerInput(Unit) { detectTapGestures { sel = null } }.testTag("holdInfo")) {
        Column(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 92.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                InfoMode(s, st)
                Spacer(Modifier.width(8.dp))
                Text(st.t(vm.mode.title + (link.cameraName.takeIf { it.isNotBlank() }?.let { " · $it" } ?: "")), color = st.dim, fontSize = 12.sp,
                    fontFamily = st.font, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(8.dp))
            Column(Modifier.weight(1f).widthIn(max = 640.dp).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (st.skin == Skin.TERMINAL) TerminalPanel(s, st, listOf(InfoParam.SHUTTER, InfoParam.APERTURE) + small, sel, pick)
                else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PanelCell(s, st, InfoParam.SHUTTER, sel, big = true, Modifier.weight(1f), pick)
                        PanelCell(s, st, InfoParam.APERTURE, sel, big = true, Modifier.weight(1f), pick)
                    }
                    PanelEvRow(s, st)
                    small.chunked(perRow).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { p -> PanelCell(s, st, p, sel, big = false, Modifier.weight(1f), pick) }
                            repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                PanelStatus(link, s, st, showMsg = false)   // this phone shows its own toasts
                Text(keepAll(tx("셔터를 꾹 누르는 동안 실시간 화면 · 떼면 촬영 · 누른 채 옆으로 밀면 취소")), color = st.dim, fontSize = 11.sp,
                    fontFamily = st.font, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
            sel?.let { p -> AdjustStrip(link, s, st, p) { sel = null } }
        }
    }
}

/** Format, video spec, timer, battery, recording, lens. */
@Composable
private fun PanelStatus(model: InfoLink, s: JSONObject, st: ConnectStyle, showMsg: Boolean = true) {
    val items = listOfNotNull(
        if (s.optBoolean("video")) s.optString("vinfo").ifBlank { null } else listOf(s.optString("fmt"), s.optString("aspect").replace("R", "").replace("_", ":")).joinToString(" "),
        s.optInt("mm").takeIf { it > 0 }?.let { "${it}mm" },
        s.optInt("timer").takeIf { it > 0 }?.let { "⏱ ${it}s" },
        s.optInt("batt", -1).takeIf { it >= 0 }?.let { txf("배터리 {0}%", it) },
        if (s.optBoolean("rec")) s.optLong("recMs").let { "● REC %02d:%02d".format(it / 60000, it / 1000 % 60) } else null,
    )
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { t ->
            Text(st.t(t), color = if (t.startsWith("●")) Color(0xFFE5483B) else st.ink, fontSize = 12.sp, fontFamily = st.font, maxLines = 1,
                modifier = Modifier.clip(st.shape).background(st.band).padding(horizontal = 8.dp, vertical = 4.dp))
        }
    }
    val msg = s.optString("msg")
    if (showMsg && msg.isNotBlank()) Text(keepAll(msg), color = st.dim, fontSize = 12.sp, fontFamily = st.font)
}

// ------------------------------------------------------------------ 최근 사진 (camera phone's RealCam folder)

@Composable
internal fun ConnectGallery(model: RemoteViewerModel, st: ConnectStyle, modifier: Modifier = Modifier) {
    LaunchedEffect(Unit) { if (model.gallery.isEmpty() && !model.galleryLoading) model.requestGallery() }
    val bg = when (st.family) {
        SkinFamily.CAMERA -> Color.Black
        SkinFamily.CLASSIC -> if (st.skin == Skin.CERAMIC) Color(0xFF9DA889) else Color(0xFF15130F)
        SkinFamily.PC -> if (st.skin == Skin.TERMINAL) Color(0xFF2B0A1E) else Color(0xFF1B1B1B)
        else -> Color(0xFF0D0E10)
    }
    Box(modifier.fillMaxSize().background(bg).testTag("connectGallery")) {
        Column(Modifier.fillMaxSize()) {
            // header
            Row(Modifier.fillMaxWidth().padding(start = 58.dp, end = 180.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                val title = when (st.family) {
                    SkinFamily.CAMERA -> "▶ " + st.t(tx("재생")) + "  DCIM/RealCam"
                    SkinFamily.CLASSIC -> tx("필름 보관함")
                    SkinFamily.PC -> if (st.skin == Skin.TERMINAL) "\$ ls ~/DCIM/RealCam" else "📁 DCIM › RealCam"
                    else -> tx("최근 사진")
                }
                Text(title, color = st.ink, fontSize = 15.sp, fontFamily = st.font, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1)
                if (model.galleryTotal >= 0) Text("${model.gallery.size}/${model.galleryTotal}", color = st.dim, fontSize = 12.sp, fontFamily = st.font)
                Box(Modifier.padding(start = 8.dp).size(34.dp).clip(CircleShape).background(Color(0x33FFFFFF)).clickable { model.requestGallery() },
                    contentAlignment = Alignment.Center) { Icon(Icons.Filled.Refresh, tx("새로 고침"), tint = st.ink, modifier = Modifier.size(18.dp)) }
            }
            when {
                model.galleryLoading && model.gallery.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = st.accent) }
                model.gallery.isEmpty() -> Text(keepAll(tx("카메라 폰의 RealCam 폴더(DCIM/RealCam)에 사진이 없습니다")), color = st.dim, fontSize = 13.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(32.dp))
                else -> GalleryGrid(model, st)
            }
        }
        model.big?.let { b -> BigShot(model, st, b) }
    }
}

@Composable
private fun GalleryGrid(model: RemoteViewerModel, st: ConnectStyle) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val cols = (maxWidth / if (st.family == SkinFamily.PC) 120.dp else 104.dp).toInt().coerceIn(3, 8)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
            model.gallery.chunked(cols).forEachIndexed { r, row ->
                if (st.family == SkinFamily.CLASSIC && st.skin != Skin.CERAMIC) Sprockets()
                Row(Modifier.fillMaxWidth().padding(vertical = if (st.family == SkinFamily.CLASSIC) 0.dp else 3.dp), horizontalArrangement = Arrangement.spacedBy(if (st.family == SkinFamily.CLASSIC) 2.dp else 6.dp)) {
                    row.forEachIndexed { c, shot -> GalleryTile(model, st, shot, r * cols + c, Modifier.weight(1f)) }
                    repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (st.family == SkinFamily.CLASSIC && st.skin != Skin.CERAMIC) Sprockets()
            Spacer(Modifier.height(80.dp))
        }
    }
}

@Composable
private fun Sprockets() {
    Row(Modifier.fillMaxWidth().height(12.dp).background(Color(0xFF0B0A08)).padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically) {
        repeat(24) { Box(Modifier.size(width = 6.dp, height = 5.dp).clip(RoundedCornerShape(1.dp)).background(Color(0xFF6E6A60))) }
    }
}

@Composable
private fun GalleryTile(model: RemoteViewerModel, st: ConnectStyle, shot: RemoteShot, index: Int, modifier: Modifier) {
    val img = remember(shot.bmp) { shot.bmp.asImageBitmap() }
    val shape: Shape = when (st.family) { SkinFamily.MOBILE, SkinFamily.REALCAM -> RoundedCornerShape(10.dp); else -> RectangleShape }
    Column(modifier.clickable { model.openShot(shot) }.testTag("connectShot")) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(shape).then(if (st.family == SkinFamily.CAMERA) Modifier.border(1.dp, Color(0xFF444444)) else Modifier)) {
            Image(img, shot.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            if (shot.video) Text("▶", color = Color.White, fontSize = 18.sp, modifier = Modifier.align(Alignment.Center).clip(CircleShape).background(Color(0x88000000)).padding(horizontal = 9.dp, vertical = 3.dp))
            if (st.family == SkinFamily.CAMERA) Text("%04d".format(index + 1), color = Color.White, fontSize = 9.sp,
                modifier = Modifier.align(Alignment.BottomStart).background(Color(0x99000000)).padding(horizontal = 3.dp))
        }
        if (st.family == SkinFamily.PC) Text(shot.name, color = st.ink, fontSize = 10.sp, fontFamily = st.font, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun BigShot(model: RemoteViewerModel, st: ConnectStyle, b: RemoteShot) {
    val img = remember(b.bmp) { b.bmp.asImageBitmap() }
    val list = model.gallery
    val i = list.indexOfFirst { it.id == b.id }
    Box(Modifier.fillMaxSize().background(Color.Black).testTag("connectBig")) {
        Image(img, b.name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        Row(Modifier.align(Alignment.TopStart).fillMaxWidth().background(Color(0x88000000)).padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(CircleShape).clickable { model.closeShot() }.testTag("connectBigClose"), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Close, tx("닫기"), tint = Color.White)
            }
            Text(st.t(b.name), color = Color.White, fontSize = 13.sp, fontFamily = st.font, maxLines = 1, modifier = Modifier.weight(1f).padding(start = 6.dp))
            if (i >= 0) Text("${i + 1}/${list.size}", color = Color.White, fontSize = 12.sp, fontFamily = st.font)
        }
        if (i > 0) BigNav("◀", Modifier.align(Alignment.CenterStart)) { model.openShot(list[i - 1]) }
        if (i in 0 until list.size - 1) BigNav("▶", Modifier.align(Alignment.CenterEnd)) { model.openShot(list[i + 1]) }
    }
}

@Composable
private fun BigNav(t: String, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.padding(10.dp).size(44.dp).clip(CircleShape).background(Color(0x66000000)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(t, color = Color.White, fontSize = 18.sp)
    }
}

// ------------------------------------------------------------------ live / info shutter

/** Small shutter for the 라이브 and 촬영 정보 screens (the full one lives in 설정). */
@Composable
internal fun ConnectShutter(model: RemoteViewerModel, s: JSONObject?, st: ConnectStyle, modifier: Modifier = Modifier) {
    val video = s?.optBoolean("video") == true
    val rec = s?.optBoolean("rec") == true
    val fill = if (video || rec) Color(0xFFE5483B) else Color.White
    val outer: Shape = when (st.family) { SkinFamily.PC -> if (st.skin == Skin.TERMINAL) RectangleShape else RoundedCornerShape(6.dp); else -> CircleShape }
    Box(
        modifier.size(62.dp).clip(outer).border(3.dp, if (st.family == SkinFamily.CLASSIC) Color(0xFFC9C4B8) else Color.White, outer).padding(6.dp).clip(outer)
            .background(fill).clickable { model.send("shutter") }.testTag("remoteShutter"),
        contentAlignment = Alignment.Center,
    ) {
        if (rec) Box(Modifier.size(18.dp).clip(RoundedCornerShape(3.dp)).background(Color.White))
        else if (st.family == SkinFamily.PC) Text(if (video) "REC" else tx("촬영"), color = if (video) Color.White else Color.Black, fontSize = 11.sp, fontFamily = st.font)
    }
}

internal fun TextStyle.withFont(st: ConnectStyle, size: TextUnit) = copy(fontFamily = st.font, fontSize = size)
