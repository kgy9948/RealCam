package dev.procam.ui


import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import dev.procam.tx
import dev.procam.txf
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.procam.RemoteViewerModel
import dev.procam.RemoteViewerModel.Status
import dev.procam.camera.LensCaps
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

// The viewer is always dark (it is a monitor), with the chosen skin's accent.
private val VBg = Color(0xFF0D0E10)
private val VPanel = Color(0xFF17191C)
private val VChipBg = Color(0xFF272A2F)
private val VInk = Color(0xFFF2F3F5)
private val VDim = Color(0xFF9EA3AA)
private val VRed = Color(0xFFE5483B)
private val vAccent: Color get() = paletteOf(Themes.skin, true).accent
private val vOnAccent: Color get() = paletteOf(Themes.skin, true).onAccent

@Composable
fun RemoteViewerScreen(model: RemoteViewerModel, onCamera: (keepViewerOnly: Boolean) -> Unit = {}, onClose: () -> Unit) {
    val connected = model.status == Status.CONNECTED
    var settings by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    BackHandler { if (settings) settings = false else if (model.status != Status.IDLE || model.reconnecting) model.disconnect() else onClose() }
    DisposableEffect(connected) {
        if (!connected) model.startDiscovery()
        onDispose { model.stopDiscovery() }
    }
    // 화면 켜짐 유지 (RealConnect 설정)
    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(model.keepOn) { view.keepScreenOn = model.keepOn; onDispose { view.keepScreenOn = false } }
    // clear of the bars that are shown (nothing while they are hidden)
    Box(Modifier.fillMaxSize().background(VBg).windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.systemBars)) {
        if (connected) ViewerScreen(model) { settings = true } else ConnectScreen(model, onClose, { onCamera(true) }) { settings = true }
        if (settings) ViewerSettings(model, onBack = { settings = false }, onCamera = { onCamera(false) })
    }
}

// ------------------------------------------------------------------ connect

@Composable
private fun ConnectScreen(model: RemoteViewerModel, onClose: () -> Unit, onQrCamera: () -> Unit, onSettings: () -> Unit) {
    var picked by remember { mutableStateOf<dev.procam.remote.RemoteFinder.Found?>(null) }
    var code by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var manualCode by remember { mutableStateOf("") }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 28.dp)
                .testTag("remoteConnect"),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(CircleShape).clickable { onClose() }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Close, tx("닫기"), tint = VInk)
                }
                Text("RealConnect", color = VInk, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 6.dp).weight(1f))
                Box(Modifier.size(44.dp).clip(CircleShape).clickable { onSettings() }.testTag("viewerGear"), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Settings, tx("설정"), tint = VInk,
                        modifier = if (dev.procam.UpdateCheck.available) Modifier.updateDot() else Modifier)
                }
            }
            Text(keepAll(tx("다른 휴대폰의 RawEye 화면을 이 기기에서 보고 조작합니다. 카메라 폰에서 설정 › RealConnect › RealConnect 허용을 켜고, 두 기기를 같은 Wi-Fi(또는 카메라 폰의 핫스폿)에 연결하세요.")),
                color = VDim, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 6.dp, bottom = 10.dp))

            model.error?.let { e ->
                Text(keepAll(e), color = Color(0xFFFFB4A9), fontSize = 13.sp, lineHeight = 18.sp,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0x33E5483B)).clickable { model.clearError() }
                        .padding(12.dp).testTag("remoteError"))
                Spacer(Modifier.height(10.dp))
            }

            if (model.status == Status.CONNECTING) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(VPanel).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(color = vAccent, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                    Text(tx("연결 중…"), color = VInk, fontSize = 15.sp, modifier = Modifier.padding(start = 12.dp).weight(1f))
                    VChip(tx("취소"), false) { model.disconnect() }
                }
                return@Column
            }

            model.last?.let { l ->
                VHeader(tx("최근 연결"))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(VPanel).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(l.name.ifBlank { "RawEye" }, color = VInk, fontSize = 15.sp)
                        Text("${l.hosts.first()}:${l.port}", color = VDim, fontSize = 12.sp)
                    }
                    VChip(tx("다시 연결"), true) { model.connect(l.hosts, l.port, l.code, l.name) }
                }
            }

            VHeader(tx("같은 네트워크의 카메라"))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(VPanel)) {
                if (model.found.isEmpty()) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(color = VDim, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        Text(keepAll(tx("찾는 중… 카메라 폰에서 RawEye를 켜 두세요.")), color = VDim, fontSize = 13.sp, modifier = Modifier.padding(start = 10.dp))
                    }
                }
                model.found.forEach { f ->
                    Column(Modifier.fillMaxWidth().clickable { picked = f; code = "" }.padding(horizontal = 16.dp, vertical = 12.dp).testTag("remoteFound")) {
                        Text(f.name, color = VInk, fontSize = 15.sp)
                        Text("${f.host}:${f.port}", color = VDim, fontSize = 12.sp)
                        if (picked == f) {
                            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                CodeField(code, Modifier.weight(1f)) { code = it }
                                Spacer(Modifier.width(10.dp))
                                VChip(tx("연결"), true, enabled = code.length == 4) { model.connect(listOf(f.host), f.port, code, f.name) }
                            }
                        }
                    }
                }
            }

            VHeader(tx("QR 코드로 연결"))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(VPanel).padding(14.dp)) {
                Text(keepAll(tx("카메라 폰의 설정 › RealConnect에 나오는 QR 코드를 이 기기의 RawEye 카메라로 비추고, 화면에 뜨는 '연결'을 누르세요.")),
                    color = VDim, fontSize = 13.sp, lineHeight = 18.sp)
                Spacer(Modifier.height(8.dp))
                VChip(tx("카메라로 QR 비추기"), false) { onQrCamera() }
            }

            VHeader(tx("주소로 직접 연결"))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(VPanel).padding(14.dp)) {
                OutlinedTextField(
                    address, { address = it.take(60) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    label = { Text(tx("주소 (예: 192.168.0.10)")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), colors = fieldColors(),
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CodeField(manualCode, Modifier.weight(1f)) { manualCode = it }
                    Spacer(Modifier.width(10.dp))
                    VChip(tx("연결"), true, enabled = manualCode.length == 4 && address.isNotBlank()) { model.connectManual(address, manualCode) }
                }
            }
            Text(keepAll(tx("로컬 네트워크 안에서만 연결됩니다. 영상은 암호화하지 않으므로 공용 Wi-Fi에서는 쓰지 마세요.")),
                color = VDim, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 14.dp))
        }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = VInk, unfocusedTextColor = VInk, focusedBorderColor = vAccent, unfocusedBorderColor = VChipBg,
    focusedLabelColor = vAccent, unfocusedLabelColor = VDim, cursorColor = vAccent,
)

@Composable
private fun CodeField(value: String, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, { v -> onChange(v.filter { it.isDigit() }.take(4)) }, singleLine = true, modifier = modifier.testTag("remoteCodeField"),
        label = { Text(tx("연결 코드 4자리")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), colors = fieldColors(),
    )
}

@Composable
private fun VHeader(t: String) {
    Text(t, color = VDim, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 6.dp, top = 18.dp, bottom = 6.dp))
}

@Composable
private fun VChip(text: String, selected: Boolean, enabled: Boolean = true, tag: String? = null, onClick: () -> Unit) {
    Text(
        text, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, softWrap = false,
        color = when { !enabled -> VDim.copy(alpha = 0.5f); selected -> vOnAccent; else -> VInk },
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (selected && enabled) vAccent else VChipBg)
            .clickable(enabled = enabled) { onClick() }.then(if (tag != null) Modifier.testTag(tag) else Modifier).padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

@Composable
private fun VChipRow(content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { content() }
}

// ------------------------------------------------------------------ viewer

private fun JSONObject.pairs(key: String): List<Pair<String, String>> {
    val a = optJSONArray(key) ?: return emptyList()
    return (0 until a.length()).mapNotNull { i -> a.optJSONArray(i)?.let { it.optString(0) to it.optString(1) } }
}

private fun JSONArray?.ints(): List<Int> = if (this == null) emptyList() else (0 until length()).map { optInt(it) }

/** Frame coordinates (0..1 in the camera's portrait frame) for a point in the shown image, which is turned [d]° clockwise. */
internal fun viewToFrame(u: Float, v: Float, d: Int): Pair<Float, Float> = when (d) {
    90 -> v to 1f - u
    180 -> 1f - u to 1f - v
    270 -> 1f - v to u
    else -> u to v
}

@Composable
private fun ViewerScreen(model: RemoteViewerModel, onSettings: () -> Unit) {
    val s = model.state
    val st = connectStyle()
    // RealConnect DISP: 설정 (full panel) → 라이브 → 라이브 + 정보 → 촬영 정보 (no picture) → 최근 사진 → 설정 …
    var disp by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(Disp.SETTINGS) }
    // screens without the picture let the camera stop sending it (RealConnect 설정 › 영상 전송 멈춤)
    LaunchedEffect(disp) { model.setLiveWanted(disp != Disp.PANEL && disp != Disp.GALLERY) }
    BoxWithConstraints(Modifier.fillMaxSize().testTag("remoteViewer")) {
        val landscape = maxWidth > maxHeight
        val panelW = if (maxWidth > 900.dp) 400.dp else 340.dp
        val panelH = maxHeight * 0.5f
        when (disp) {
            Disp.SETTINGS -> if (landscape) {
                Row(Modifier.fillMaxSize()) {
                    FrameView(model, s, Modifier.weight(1f).fillMaxHeight())
                    ControlPanel(model, s, Modifier.width(panelW).fillMaxHeight())
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    FrameView(model, s, Modifier.weight(1f).fillMaxWidth())
                    ControlPanel(model, s, Modifier.fillMaxWidth().heightIn(max = panelH))
                }
            }
            Disp.LIVE, Disp.INFO -> Box(Modifier.fillMaxSize()) {
                FrameView(model, s, Modifier.fillMaxSize(), bar = disp == Disp.LIVE)
                if (disp == Disp.INFO && s != null) InfoOverlay(model, s, st)
                // on the info screen the bottom belongs to the values and their adjust strip: the shutter moves to the side
                val side = landscape || disp == Disp.INFO
                ConnectShutter(model, s, st, Modifier.align(if (side) Alignment.CenterEnd else Alignment.BottomCenter)
                    .padding(if (side) PaddingValues(end = 16.dp) else PaddingValues(bottom = 24.dp)))
                if (disp == Disp.INFO) CloseKey(model, Modifier.align(Alignment.TopStart).padding(10.dp))
            }
            Disp.PANEL -> Box(Modifier.fillMaxSize()) {
                if (s != null) InfoPanelScreen(model, s, st, landscape)
                else Text(tx("카메라 상태를 받는 중…"), color = VDim, fontSize = 13.sp, modifier = Modifier.align(Alignment.Center))
                CloseKey(model, Modifier.align(Alignment.TopStart).padding(10.dp))
            }
            Disp.GALLERY -> Box(Modifier.fillMaxSize()) {
                ConnectGallery(model, st)
                if (model.big == null) CloseKey(model, Modifier.align(Alignment.TopStart).padding(10.dp))
            }
        }
        if (!(disp == Disp.GALLERY && model.big != null))
            // landscape 설정: the control panel's own top row (shutter · flip) sits at the right edge, so the keys go
            // to the picture's top-right corner instead of covering the flip button
            Row(Modifier.align(Alignment.TopEnd).padding(top = if (disp == Disp.LIVE || disp == Disp.SETTINGS) 54.dp else 10.dp,
                end = if (disp == Disp.SETTINGS && landscape) panelW + 10.dp else 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GearKey(st, onSettings)
                DispKey(st, disp) { disp = disp.next() }
            }
        model.shot?.let { ShotReview(model, it, st) }
        model.versionNote?.let { note ->
            VersionNote(model, note, Modifier.align(Alignment.TopCenter).padding(top = 104.dp, start = 10.dp, end = 10.dp).widthIn(max = 560.dp))
        }
    }
}

/** The two phones run different RealCam versions: which one to update (with the download when it is this one). */
@Composable
private fun VersionNote(model: RemoteViewerModel, note: String, modifier: Modifier) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Row(modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xEE2A2118)).border(1.dp, Color(0xFFFFB25B), RoundedCornerShape(14.dp))
        .padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp).testTag("versionNote"), verticalAlignment = Alignment.CenterVertically) {
        Text(keepAll(note), color = Color(0xFFFFE2BF), fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.weight(1f))
        if (model.selfOlder) VChip(tx("업데이트"), true, tag = "versionUpdate") { dev.procam.UpdateInstall.start(ctx) }
        Box(Modifier.size(40.dp).clip(CircleShape).clickable { model.closeVersionNote() }, contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Close, tx("닫기"), tint = Color(0xFFFFE2BF), modifier = Modifier.size(18.dp))
        }
    }
}

/** The shot just taken on the camera phone, shown for the review time (RealConnect 설정 › 촬영 후 미리보기). */
@Composable
private fun ShotReview(model: RemoteViewerModel, shot: dev.procam.RemoteShot, st: ConnectStyle) {
    LaunchedEffect(shot) { if (model.reviewSec > 0) { delay(model.reviewSec * 1000L); model.closeReview() } }
    val img = remember(shot) { shot.bmp.asImageBitmap() }
    Box(Modifier.fillMaxSize().background(Color(0xF0000000)).clickable { model.closeReview() }.testTag("shotReview"), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Image(img, shot.name, modifier = Modifier.fillMaxSize().padding(24.dp), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
        Column(Modifier.align(Alignment.BottomCenter).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(shot.name, color = Color.White, fontSize = 12.sp, fontFamily = st.font)
            model.shotSavedAs?.let { Text(txf("이 기기에 저장됨 · {0}", it), color = st.accent, fontSize = 12.sp, fontFamily = st.font) }
            Text(if (model.reviewSec < 0) tx("탭하면 닫힙니다") else tx("잠시 후 닫힙니다 · 탭하면 바로 닫기"), color = VDim, fontSize = 11.sp)
        }
    }
}

@Composable
private fun GearKey(st: ConnectStyle, onClick: () -> Unit) {
    val shape = if (st.family == SkinFamily.CAMERA || st.family == SkinFamily.PC) st.shape else CircleShape
    Box(Modifier.size(38.dp).clip(shape).background(Color(0x88000000)).border(1.dp, Color(0x55FFFFFF), shape).clickable(onClick = onClick).testTag("viewerGear"),
        contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.Settings, tx("RealConnect 설정"), tint = Color.White,
            modifier = Modifier.size(19.dp).then(if (dev.procam.UpdateCheck.available) Modifier.updateDot() else Modifier))
    }
}

// ------------------------------------------------------------------ RealConnect settings (this viewer device)

/**
 * The viewer's own settings — only what a monitor / remote needs: back to the camera, RealConnect, and the theme.
 */
@Composable
private fun ViewerSettings(model: RemoteViewerModel, onBack: () -> Unit, onCamera: () -> Unit) {
    val connected = model.status == Status.CONNECTED
    Box(Modifier.fillMaxSize().background(VBg).clickable(enabled = false) {}.testTag("viewerSettings"), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 620.dp).fillMaxSize()) {
        // the title bar stays put; the rest scrolls under it
        Row(Modifier.fillMaxWidth().background(VBg).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).clickable { onBack() }, contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, tx("뒤로"), tint = VInk)
            }
            Text(tx("설정"), color = VInk, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 6.dp))
        }
        var tab by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
        ViewerTabs(model, tab) { tab = it }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
          if (tab == 1) ViewerLabs(model) else if (tab == 2) ViewerAbout(model) else {

            VHeader(tx("촬영 모드"))
            VCard {
                Row(Modifier.fillMaxWidth().clickable { onCamera() }.padding(14.dp).testTag("rcCamera"), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tx("촬영 모드로 전환"), color = VInk, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text(keepAll(tx("이 기기의 카메라로 RawEye를 씁니다 (처음이면 카메라 권한을 묻습니다)")), color = VDim, fontSize = 12.sp, lineHeight = 16.sp)
                    }
                    Text("›", color = VDim, fontSize = 20.sp)
                }
                VDivider()
                VToggle(tx("앱을 열면 RealConnect로 시작"), tx("이 기기를 다른 폰의 모니터 · 리모컨으로만 쓸 때"), model.viewerOnly, "rcViewerOnly") { model.updateViewerOnly(it) }
            }

            VHeader("RealConnect")
            VCard {
                Column(Modifier.fillMaxWidth().padding(14.dp).testTag("rcDevice")) {
                    Text(tx("연결된 기기"), color = VDim, fontSize = 12.sp)
                    if (connected) {
                        Text(model.cameraName, color = VInk, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 2.dp))
                        val mins = ((System.currentTimeMillis() - model.connectedAt) / 60000).coerceAtLeast(0)
                        Text(listOfNotNull(model.host, txf("연결 {0}분째", mins)).joinToString(" · "), color = VDim, fontSize = 12.sp)
                        Text(tx("수신 ") + (if (model.rateKbps >= 1000) "%.1f Mbps".format(model.rateKbps / 1000f) else "${model.rateKbps} kbps") + txf(" · 영상 {0}fps", model.rateFps),
                            color = vAccent, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
                        Row(Modifier.padding(top = 8.dp)) { VChip(tx("연결 끊기"), false) { model.disconnect(); onBack() } }
                    } else {
                        Text(if (model.reconnecting) tx("다시 연결하는 중…") else tx("연결된 카메라가 없습니다"), color = VInk, fontSize = 15.sp, modifier = Modifier.padding(top = 2.dp))
                        model.last?.let { l ->
                            Text(txf("최근: {0} · {1}", l.name.ifBlank { "RawEye" }, l.hosts.first()), color = VDim, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                VChip(tx("다시 연결"), true) { model.connect(l.hosts, l.port, l.code, l.name); onBack() }
                                VChip(tx("기록 지우기"), false) { model.forgetLast() }
                            }
                        }
                    }
                }
            }
            VLabel(tx("화질 (비트레이트)"))
            VChipRow { dev.procam.RcQuality.entries.forEach { q -> VChip(q.label, model.quality == q, tag = "rcQuality_${q.name}") { model.updateQuality(q) } } }
            VNote(model.quality.note + tx(" · 느린 Wi-Fi에서는 절약을 고르세요"))
            VLabel(tx("영상 프레임"))
            VChipRow { dev.procam.RC_FPS.forEach { f -> VChip("${f}fps", model.fps == f, tag = "rcFps_$f") { model.updateFps(f) } } }
            VLabel(tx("촬영 시 이 기기에도 저장"))
            VChipRow { dev.procam.RcSave.entries.forEach { v -> VChip(v.label, model.save == v, tag = "rcSave_${v.name}") { model.updateSave(v) } } }
            VNote(model.save.note + if (model.savedCount > 0) txf(" · 이번 연결에서 {0}장 저장", model.savedCount) else "")
            VLabel(tx("촬영 후 미리보기"))
            VChipRow {
                dev.procam.RC_REVIEW.forEach { t ->
                    VChip(when (t) { 0 -> tx("끔"); -1 -> tx("탭할 때까지"); else -> txf("{0}초", t) }, model.reviewSec == t, tag = "rcReview_$t") { model.updateReview(t) }
                }
            }
            Spacer(Modifier.height(6.dp))
            VCard {
                VToggle(tx("영상 없는 화면에서 전송 멈춤"), tx("DISP 촬영 정보 · 최근 사진에서는 프리뷰를 받지 않아 배터리와 데이터를 아낍니다"), model.saver, "rcSaver") { model.updateSaver(it) }
                VDivider()
                VToggle(tx("연결이 끊기면 다시 연결"), tx("Wi-Fi가 잠깐 끊겨도 2초 뒤 최대 5번 다시 연결합니다"), model.reconnect, "rcReconnect") { model.updateReconnect(it) }
                VDivider()
                VToggle(tx("화면 켜짐 유지"), tx("RealConnect를 쓰는 동안 이 기기의 화면이 꺼지지 않게 합니다"), model.keepOn, "rcKeepOn") { model.updateKeepOn(it) }
            }

            VHeader(tx("테마"))
            VNote(tx("DISP 버튼 · 촬영 정보 · 최근 사진이 테마에 맞춰 바뀝니다 (이 기기의 RawEye 테마도 함께 바뀝니다)"))
            SkinFamily.entries.forEach { fam ->
                val skins = Skin.entries.filter { it.family == fam }
                if (skins.isEmpty()) return@forEach
                VLabel(fam.label)
                VChipRow { skins.forEach { sk -> VChip(sk.label, Themes.skin == sk, tag = "rcSkin_${sk.name}") { model.updateSkin(sk) } } }
            }
          }
            Spacer(Modifier.height(24.dp))
        }
        }
    }
}

/** 설정 · 실험실 · 정보 · 업데이트 (a red dot when a newer RealCam is out). */
@Composable
private fun ViewerTabs(model: RemoteViewerModel, tab: Int, onTab: (Int) -> Unit) {
    val labels = listOf(tx("설정"), if (model.labCount > 0) txf("실험실 · {0}", model.labCount) else tx("실험실"), tx("정보 · 업데이트"))
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { i, l ->
            val sel = i == tab
            Box(Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (sel) vAccent else VChipBg).clickable { onTab(i) }
                .padding(vertical = 9.dp).testTag("rcTab_$i"), contentAlignment = Alignment.Center) {
                val dot = i == 2 && dev.procam.UpdateCheck.available
                Text(l, color = if (sel) vOnAccent else VInk, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                    modifier = if (dot) Modifier.updateDot().padding(end = 9.dp, top = 2.dp) else Modifier)
            }
        }
    }
}

/** RealConnect 실험실: viewer-only tools on top of the received preview; nothing changes the camera's photos. */
@Composable
private fun ViewerLabs(model: RemoteViewerModel) {
    VNote(tx("실험 중인 기능입니다. 모두 처음에 꺼져 있고 이 기기(뷰어)에서만 동작합니다. 받은 프리뷰로 계산하므로 실제 사진보다 거칠 수 있고, 카메라 폰의 사진에는 영향이 없습니다."))
    VHeader(tx("화면 보조"))
    VCard {
        VToggle(tx("포커스 피킹"), tx("초점이 맞은 윤곽을 초록색으로 칠합니다. 수동 초점(MF)을 멀리서 맞출 때"), model.labPeak, "rcLab_peak") { model.updateLab("peak", it) }
        VDivider()
        VToggle(tx("노출 경고 (지브라)"), tx("하얗게 날아간 부분에 빨간 줄무늬를 그립니다"), model.labZebra, "rcLab_zebra") { model.updateLab("zebra", it) }
        VDivider()
        VToggle(tx("히스토그램"), tx("화면 왼쪽 아래에 밝기 분포를 보여 줍니다"), model.labHist, "rcLab_hist") { model.updateLab("hist", it) }
        VDivider()
        VToggle(tx("3×3 격자"), tx("이 기기 화면에만 구도용 격자를 그립니다"), model.labGrid, "rcLab_grid") { model.updateLab("grid", it) }
        VDivider()
        VToggle(tx("좌우 반전 보기"), tx("거울처럼 보여 줍니다. 셀카 · 촬영 대상에게 화면을 보여 줄 때 (사진은 그대로)"), model.labMirror, "rcLab_mirror") { model.updateLab("mirror", it) }
    }
    VHeader(tx("조작"))
    VCard {
        VToggle(tx("두 손가락으로 줌"), tx("프리뷰를 벌리거나 오므려 카메라 폰의 줌을 바꿉니다"), model.labPinch, "rcLab_pinch") { model.updateLab("pinch", it) }
        VDivider()
        VToggle(tx("연결이 끊기면 진동"), tx("카메라와의 연결이 갑자기 끊기면 이 기기가 진동으로 알려 줍니다"), model.labBuzz, "rcLab_buzz") { model.updateLab("buzz", it) }
    }
    VLabel(tx("원격 인터벌 촬영"))
    VChipRow {
        listOf(0, 2, 5, 10, 30, 60).forEach { t ->
            VChip(if (t == 0) tx("끔") else txf("{0}초", t), model.labInterval == t, tag = "rcLabInterval_$t") { model.updateLabInterval(t) }
        }
    }
    VNote(tx("켜면 실시간 화면 왼쪽 아래에 [인터벌] 키가 생깁니다. 이 기기가 정해진 간격으로 셔터를 보냅니다 (동영상 모드 · 촬영 중에는 건너뜀). 연결이 끊기면 멈춥니다."))
    Spacer(Modifier.height(10.dp))
    Row { VChip(tx("실험실 모두 끄기"), false, tag = "rcLabsOff") { model.labsOff() } }
}

/** 정보 · 업데이트: this device's RawEye, the latest release, and the connected camera's version. */
@Composable
private fun ViewerAbout(model: RemoteViewerModel) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val cur = dev.procam.UpdateCheck.current
    val latest = dev.procam.UpdateCheck.latest
    VHeader(tx("이 기기"))
    VCard {
        Column(Modifier.fillMaxWidth().padding(14.dp).testTag("rcAbout")) {
            Text(tx("현재 버전"), color = VDim, fontSize = 12.sp)
            Text("RawEye ${cur.ifBlank { "?" }}", color = VInk, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(when {
                !dev.procam.UpdateCheck.enabled -> tx("새 버전 확인이 꺼져 있습니다")
                latest == null -> tx("아직 최신 버전을 확인하지 못했습니다")
                dev.procam.UpdateCheck.available -> txf("새 버전 {0}이 있습니다", latest)
                else -> txf("최신 버전입니다 ({0})", latest)
            }, color = if (dev.procam.UpdateCheck.available) vAccent else VDim, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp).testTag("rcAboutLine"))
            if (dev.procam.UpdateCheck.available) {
                val st = dev.procam.UpdateInstall.state
                Text(keepAll(updateLine(st)), color = if (st is dev.procam.UpdateInstall.St.Failed) VRed else VDim, fontSize = 12.sp, lineHeight = 16.sp,
                    modifier = Modifier.padding(top = 4.dp))
            }
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (dev.procam.UpdateCheck.available) VChip(tx("업데이트"), true, enabled = !dev.procam.UpdateInstall.busy, tag = "rcUpdate") { dev.procam.UpdateInstall.start(ctx) }
                VChip(tx("지금 확인"), false, enabled = dev.procam.UpdateCheck.enabled, tag = "rcCheck") { dev.procam.UpdateCheck.check(ctx, force = true) }
                VChip(tx("변경 내용 보기"), false) { dev.procam.UpdateInstall.openPage(ctx) }
            }
        }
        VDivider()
        VToggle(tx("새 버전 자동 확인"), tx("6시간마다 GitHub의 최신 릴리스를 확인합니다. 기기 정보는 보내지 않습니다"), dev.procam.UpdateCheck.enabled, "rcUpdOn") {
            dev.procam.UpdateCheck.setEnabled(ctx, it)
        }
        val again = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(dev.procam.AfterUpdate.on(ctx)) }
        VToggle(tx("업데이트한 뒤 다시 켜기"), tx("새 버전을 설치한 뒤 RawEye 를 다시 엽니다. 막히면 알림으로 알려 줍니다"), again.value, "rcUpdReopen") {
            again.value = it; dev.procam.AfterUpdate.setOn(ctx, it)
        }
    }
    VHeader(tx("연결된 카메라"))
    VCard {
        Column(Modifier.fillMaxWidth().padding(14.dp).testTag("rcCamVersion")) {
            val v = model.cameraVersion
            if (model.status != Status.CONNECTED || v == null) Text(tx("연결된 카메라가 없습니다"), color = VDim, fontSize = 13.sp)
            else {
                Text(model.cameraName, color = VInk, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text("RawEye " + v.ifBlank { tx("1.0.4 이하") }, color = VDim, fontSize = 13.sp)
                model.versionNote?.let { Text(keepAll(it), color = vAccent, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 4.dp)) }
                    ?: Text(tx("이 기기와 같은 버전입니다"), color = VDim, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
    VNote(tx("RealConnect는 두 기기의 RawEye 버전이 같을 때 가장 잘 동작합니다. 버전이 다르면 이전 버전 쪽을 업데이트하세요."))
}

@Composable
private fun VCard(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(VPanel)) { content() }
}

@Composable
private fun VDivider() = Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(1.dp).background(VChipBg))

@Composable
private fun VLabel(t: String) = Text(t, color = VInk, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 4.dp, top = 12.dp))

@Composable
private fun VNote(t: String) = Text(keepAll(t), color = VDim, fontSize = 11.sp, lineHeight = 15.sp, modifier = Modifier.padding(start = 4.dp, top = 2.dp))

@Composable
private fun VToggle(title: String, sub: String, on: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!on) }.padding(horizontal = 14.dp, vertical = 10.dp).testTag(tag), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, color = VInk, fontSize = 14.sp)
            Text(keepAll(sub), color = VDim, fontSize = 11.sp, lineHeight = 15.sp)
        }
        Switch(on, onCheckedChange = onChange, colors = SwitchDefaults.colors(checkedThumbColor = vOnAccent, checkedTrackColor = vAccent,
            uncheckedThumbColor = VDim, uncheckedTrackColor = VChipBg, uncheckedBorderColor = VChipBg))
    }
}

@Composable
private fun CloseKey(model: RemoteViewerModel, modifier: Modifier) {
    Box(modifier.size(38.dp).clip(CircleShape).background(Color(0x88000000)).clickable { model.disconnect() }.testTag("remoteClose"),
        contentAlignment = Alignment.Center) { Icon(Icons.Filled.Close, tx("연결 끊기"), tint = Color.White, modifier = Modifier.size(20.dp)) }
}

@Composable
private fun FrameView(model: RemoteViewerModel, s: JSONObject?, modifier: Modifier, bar: Boolean = true) {
    val bmp = model.frame
    val img = remember(bmp) { bmp?.asImageBitmap() }
    val rot = s?.optInt("rot") ?: 0
    // rot = how far the camera phone is turned clockwise (OrientationEventListener); turning the portrait frame
    // the same way clockwise makes it stand upright, as the photo will (cf. the JPEG orientation sensor + rot).
    val d = ((rot % 360) + 360) % 360
    var shown by remember { mutableStateOf(Rect.Zero) }
    var mark by remember { mutableStateOf<Offset?>(null) }
    var markAt by remember { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(android.os.SystemClock.uptimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(500); now = android.os.SystemClock.uptimeMillis() } }
    LaunchedEffect(markAt) { if (markAt != 0L) { delay(1200); mark = null } }
    val mirror = model.labMirror
    val stateNow = androidx.compose.runtime.rememberUpdatedState(s)
    val ov = model.overlay
    val ovImg = remember(ov) { ov?.asImageBitmap() }
    Box(modifier.background(Color.Black)) {
        Canvas(
            Modifier.fillMaxSize().pointerInput(model.labPinch) {
                // 실험실 · 두 손가락으로 줌: pinch the preview to zoom the camera (sent at most every 60 ms, settled at the end)
                if (!model.labPinch) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var z = (stateNow.value?.optDouble("zoom", 1.0) ?: 1.0).toFloat()
                    var last = 0L
                    var pinched = false
                    while (true) {
                        val ev = awaitPointerEvent()
                        if (ev.changes.count { it.pressed } >= 2) {
                            val f = ev.calculateZoom()
                            if (f != 1f) {
                                z = (z * f).coerceIn(0.5f, 100f); pinched = true
                                val t = android.os.SystemClock.uptimeMillis()
                                if (t - last > 60) { model.send("zoom", z.toDouble(), mapOf("settle" to false)); last = t }
                                ev.changes.forEach { it.consume() }
                            }
                        }
                        if (ev.changes.none { it.pressed }) break
                    }
                    if (pinched) model.send("zoom", z.toDouble(), mapOf("settle" to true))
                }
            }.pointerInput(d, mirror) {
                fun send(c: String, p0: Offset) {
                    val r = shown
                    if (r.width <= 0f || !r.contains(p0)) return
                    // 좌우 반전 보기: the picture is flipped, the camera's frame is not
                    val p = if (mirror) Offset(r.left + r.right - p0.x, p0.y) else p0
                    val (fx, fy) = viewToFrame((p.x - r.left) / r.width, (p.y - r.top) / r.height, d)
                    model.send(c, null, mapOf("x" to fx.toDouble(), "y" to fy.toDouble()))
                    mark = p0; markAt = android.os.SystemClock.uptimeMillis()
                }
                detectTapGestures(onTap = { send("tap", it) }, onLongPress = { send("lock", it) })
            },
        ) {
            val im = img ?: return@Canvas
            val swap = d == 90 || d == 270
            val iw = (if (swap) im.height else im.width).toFloat()
            val ih = (if (swap) im.width else im.height).toFloat()
            val k = minOf(size.width / iw, size.height / ih)
            val w = iw * k
            val h = ih * k
            val r = Rect(Offset((size.width - w) / 2f, (size.height - h) / 2f), Size(w, h))
            shown = r
            scale(if (mirror) -1f else 1f, 1f, pivot = r.center) {
                rotate(d.toFloat(), pivot = r.center) {
                    val dw = if (swap) h else w
                    val dh = if (swap) w else h
                    val dstOff = IntOffset((r.center.x - dw / 2f).roundToInt(), (r.center.y - dh / 2f).roundToInt())
                    val dstSz = IntSize(dw.roundToInt(), dh.roundToInt())
                    drawImage(im, srcOffset = IntOffset.Zero, srcSize = IntSize(im.width, im.height), dstOffset = dstOff, dstSize = dstSz)
                    // 실험실: focus peaking / zebra, worked out on a smaller copy of the same frame
                    if (ovImg != null && (model.labPeak || model.labZebra))
                        drawImage(ovImg, srcOffset = IntOffset.Zero, srcSize = IntSize(ovImg.width, ovImg.height), dstOffset = dstOff, dstSize = dstSz,
                            filterQuality = androidx.compose.ui.graphics.FilterQuality.None)
                }
            }
            if (model.labGrid) for (i in 1..2) {
                val gc = Color.White.copy(alpha = 0.45f)
                drawLine(gc, Offset(r.left + r.width * i / 3f, r.top), Offset(r.left + r.width * i / 3f, r.bottom), 1.dp.toPx())
                drawLine(gc, Offset(r.left, r.top + r.height * i / 3f), Offset(r.right, r.top + r.height * i / 3f), 1.dp.toPx())
            }
            mark?.let { m ->
                val a = 34.dp.toPx()
                drawRect(if (s?.optBoolean("fLock") == true) Color(0xFFFFC107) else Color.White, Offset(m.x - a / 2, m.y - a / 2), Size(a, a), style = Stroke(1.5.dp.toPx()))
            }
        }
        val stale = bmp == null || now - model.frameAt > 2500
        if (stale) {
            Text(keepAll(if (bmp == null) tx("프리뷰를 받는 중…") else tx("프리뷰가 멈췄습니다 · 카메라 폰 화면이 켜져 있는지 확인하세요")),
                color = VDim, fontSize = 13.sp, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center).clip(RoundedCornerShape(12.dp)).background(Color(0xAA000000)).padding(12.dp))
        }
        // top line: name, recording, readout (the 촬영 정보 screen draws its own)
        if (bar) Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(Color(0x88000000)).clickable { model.disconnect() }.testTag("remoteClose"),
                contentAlignment = Alignment.Center) { Icon(Icons.Filled.Close, tx("연결 끊기"), tint = Color.White, modifier = Modifier.size(20.dp)) }
            Text(model.cameraName, color = Color.White, fontSize = 13.sp, maxLines = 1, modifier = Modifier.padding(start = 8.dp)
                .clip(RoundedCornerShape(8.dp)).background(Color(0x88000000)).padding(horizontal = 8.dp, vertical = 4.dp))
            if (s?.optBoolean("rec") == true) {
                val ms = s.optLong("recMs")
                Text("● " + "%02d:%02d".format(ms / 60000, ms / 1000 % 60) + if (s.optBoolean("paused")) tx(" 일시정지") else "",
                    color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 8.dp).clip(RoundedCornerShape(8.dp)).background(VRed).padding(horizontal = 8.dp, vertical = 4.dp))
            }
            Spacer(Modifier.weight(1f))
            s?.optString("readout")?.takeIf { it.isNotBlank() }?.let {
                Text(it, color = Color.White, fontSize = 12.sp, maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0x88000000)).padding(horizontal = 8.dp, vertical = 4.dp))
            }
        }
        model.histogram?.takeIf { model.labHist }?.let { hs ->
            Canvas(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = if (model.labInterval > 0) 62.dp else 12.dp)
                .size(132.dp, 56.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x99000000)).testTag("rcHist")) {
                val mx = (hs.maxOrNull() ?: 1).coerceAtLeast(1).toFloat()
                val bw = size.width / hs.size
                hs.forEachIndexed { i, v ->
                    val bh = size.height * 0.9f * kotlin.math.sqrt(v / mx)
                    drawRect(if (i >= dev.procam.remote.FrameAnalysis.CLIP / 4) Color(0xFFFF6B5E) else Color(0xDDFFFFFF), Offset(i * bw, size.height - bh), Size(bw, bh))
                }
            }
        }
        if (model.labInterval > 0) {
            val on = model.intervalOn
            Text(if (on) txf("■ 인터벌 {0}장", model.intervalShots) else txf("인터벌 {0}초", model.labInterval),
                color = if (on) Color.White else Color(0xFFFFE2BF), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.BottomStart).padding(12.dp).clip(RoundedCornerShape(50))
                    .background(if (on) VRed else Color(0xAA000000)).border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(50))
                    .clickable { model.toggleInterval() }.padding(horizontal = 14.dp, vertical = 9.dp).testTag("rcInterval"))
        }
        val count = s?.optInt("count") ?: 0
        if (count > 0) Text("$count", color = Color.White, fontSize = 96.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Center))
        val msg = s?.optString("msg").orEmpty()
        if (msg.isNotBlank()) {
            Text(keepAll(msg), color = Color.White, fontSize = 13.sp, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xAA000000))
                    .padding(horizontal = 12.dp, vertical = 8.dp))
        }
    }
}

private enum class VTab(val label: String) { EXPOSURE(tx("노출")), WB_FOCUS(tx("WB · 초점")), SHOOT(tx("촬영 설정")), FILTER(tx("필터")) }

@Composable
private fun ControlPanel(model: RemoteViewerModel, s: JSONObject?, modifier: Modifier) {
    var tab by remember { mutableStateOf(VTab.EXPOSURE) }
    Column(modifier.background(VPanel).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 10.dp)) {
        if (s == null) {
            Text(tx("카메라 상태를 받는 중…"), color = VDim, fontSize = 13.sp, modifier = Modifier.padding(8.dp))
            return@Column
        }
        val video = s.optBoolean("video")
        val rec = s.optBoolean("rec")
        // shutter row: flash · shutter · pause/flip
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceEvenly) {
            val flashes = s.pairs("flashes")
            val cur = s.optString("flash")
            val label = flashes.firstOrNull { it.first == cur }?.second ?: "-"
            RoundKey(txf("플래시\n{0}", label), enabled = !rec || video) {
                val i = flashes.indexOfFirst { it.first == cur }
                if (flashes.isNotEmpty()) model.send("flash", flashes[(i + 1) % flashes.size].first)
            }
            val busy = s.optBoolean("busy")
            Box(
                Modifier.size(76.dp).clip(CircleShape).border(4.dp, Color.White, CircleShape).padding(7.dp).clip(CircleShape)
                    .background(if (video || rec) VRed else if (busy) VDim else Color.White).clickable { model.send("shutter") }.testTag("remoteShutter"),
                contentAlignment = Alignment.Center,
            ) {
                if (rec) Box(Modifier.size(22.dp).clip(RoundedCornerShape(4.dp)).background(Color.White))
            }
            if (rec && video) {
                Box(Modifier.size(52.dp).clip(CircleShape).background(VChipBg).clickable { model.send("pause") }, contentAlignment = Alignment.Center) {
                    Icon(if (s.optBoolean("paused")) Icons.Filled.PlayArrow else Icons.Filled.Pause, tx("일시정지"), tint = VInk)
                }
            } else {
                Box(Modifier.size(52.dp).clip(CircleShape).background(VChipBg).clickable(enabled = !rec) { model.send("flip") }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Cameraswitch, tx("카메라 전환"), tint = if (rec) VDim else VInk)
                }
            }
        }
        // modes
        val mode = s.optString("mode")
        VChipRow { s.pairs("modes").forEach { (id, lbl) -> VChip(lbl, id == mode, enabled = !rec) { model.send("mode", id) } } }
        // zoom
        ZoomControl(model, s, rec)
        // tabs
        VChipRow { VTab.entries.forEach { t -> VChip(t.label, tab == t) { tab = t } } }
        Spacer(Modifier.height(4.dp))
        when (tab) {
            VTab.EXPOSURE -> ExposureTab(model, s)
            VTab.WB_FOCUS -> WbFocusTab(model, s)
            VTab.SHOOT -> ShootTab(model, s, rec)
            VTab.FILTER -> {
                val f = s.optString("filter")
                VChipRow { s.pairs("filters").forEach { (id, lbl) -> VChip(lbl, id == f) { model.send("filter", id) } } }
            }
        }
        if (s.optBoolean("fLock")) {
            Row(Modifier.padding(top = 6.dp)) { VChip(tx("초점·노출 잠금 해제"), false) { model.send("unlock") } }
        }
        Text(keepAll(tx("화면을 탭하면 초점, 길게 누르면 초점·노출 잠금")), color = VDim, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun RoundKey(text: String, enabled: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(52.dp).clip(CircleShape).background(VChipBg).clickable(enabled = enabled) { onClick() }, contentAlignment = Alignment.Center) {
        Text(text, color = if (enabled) VInk else VDim, fontSize = 10.sp, lineHeight = 12.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun ZoomControl(model: RemoteViewerModel, s: JSONObject, rec: Boolean) {
    val zmin = s.optDouble("zmin", 1.0).toFloat().coerceAtLeast(0.1f)
    val zmax = s.optDouble("zmax", 1.0).toFloat().coerceAtLeast(zmin + 0.01f)
    val zoom = s.optDouble("zoom", 1.0).toFloat()
    fun toPos(z: Float) = (ln(z / zmin) / ln(zmax / zmin)).coerceIn(0f, 1f)
    fun toZoom(p: Float) = zmin * (zmax / zmin).pow(p)
    var drag by remember { mutableStateOf<Float?>(null) }
    var sent by remember { mutableFloatStateOf(0f) }
    VChipRow {
        val stops = s.optJSONArray("stops")
        if (stops != null) for (i in 0 until stops.length()) {
            val a = stops.optJSONArray(i) ?: continue
            val rel = a.optDouble(1).toFloat()
            VChip(a.optString(0) + "×", abs(rel - zoom) / rel < 0.03f) { model.send("zoom", rel.toDouble()) }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("%.1f×".format(drag?.let { toZoom(it) } ?: zoom), color = VInk, fontSize = 12.sp, modifier = Modifier.width(48.dp))
        Slider(
            value = drag ?: toPos(zoom),
            onValueChange = { p ->
                drag = p
                val z = toZoom(p)
                if (abs(z - sent) / z > 0.02f) { sent = z; model.send("zoom", z.toDouble(), mapOf("settle" to false)) }
            },
            onValueChangeFinished = { drag?.let { model.send("zoom", toZoom(it).toDouble()) }; drag = null },
            colors = sliderColors(), modifier = Modifier.weight(1f),
        )
        Text("${s.optInt("mm")}mm", color = VDim, fontSize = 12.sp, modifier = Modifier.width(48.dp), textAlign = TextAlign.End)
    }
    if (rec) Text(tx("녹화 중에는 렌즈를 바꾸지 않고 디지털 줌만 씁니다"), color = VDim, fontSize = 11.sp)
}

@Composable
private fun sliderColors() = SliderDefaults.colors(thumbColor = vAccent, activeTrackColor = vAccent, inactiveTrackColor = VChipBg)

@Composable
private fun Label(t: String) = Text(t, color = VDim, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp, start = 2.dp))

@Composable
private fun ExposureTab(model: RemoteViewerModel, s: JSONObject) {
    val step = s.optDouble("evStep", 0.0).toFloat()
    val lo = s.optInt("evMin"); val hi = s.optInt("evMax")
    if (hi > lo && step > 0f) {
        var drag by remember { mutableStateOf<Float?>(null) }
        val ev = drag ?: s.optInt("ev").toFloat()
        Label(tx("노출 보정 %+.1f EV").format(ev.roundToInt() * step))
        Slider(
            value = ev, valueRange = lo.toFloat()..hi.toFloat(), steps = (hi - lo - 1).coerceAtLeast(0),
            onValueChange = { drag = it }, onValueChangeFinished = { drag?.let { model.send("ev", it.roundToInt()) }; drag = null },
            colors = sliderColors(),
        )
    }
    if (!s.optBoolean("pro")) {
        Text(keepAll(tx("ISO · 셔터 스피드 · WB · 수동 초점은 프로 계열 모드(프로 · P · Av · Tv · M · 프로 동영상)에서 바꿀 수 있습니다.")),
            color = VDim, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 4.dp))
        return
    }
    if (!s.optBoolean("manualOk")) { Text(tx("이 렌즈는 수동 노출을 지원하지 않습니다"), color = VDim, fontSize = 12.sp); return }
    val isoMin = s.optInt("isoMin", 50); val isoMax = s.optInt("isoMax", 3200)
    val isoAuto = s.optBoolean("isoAuto")
    val iso = s.optInt("iso")
    Label("ISO " + if (isoAuto) "AUTO" + (s.optInt("isoLive").takeIf { it > 0 }?.let { " ($it)" } ?: "") else "$iso")
    VChipRow {
        VChip("AUTO", isoAuto) { model.send("iso", 0) }
        (ISO_STOPS.filter { it in isoMin..isoMax }).forEach { v -> VChip("$v", !isoAuto && v == iso) { model.send("iso", v) } }
    }
    val shAuto = s.optBoolean("shAuto")
    val sh = s.optLong("sh")
    Label(tx("셔터 스피드 ") + if (shAuto) "AUTO" + (s.optLong("shLive").takeIf { it > 0 }?.let { " (${LensCaps.fmtShutter(it)})" } ?: "") else LensCaps.fmtShutter(sh))
    if (s.optBoolean("lockSh")) {
        Text(tx("이 모드에서는 셔터 스피드를 카메라가 정합니다 (Tv · M 모드에서 직접 선택)"), color = VDim, fontSize = 12.sp)
    } else {
        val lo2 = s.optLong("shMin", 0L); val hi2 = s.optLong("shMax", Long.MAX_VALUE)
        VChipRow {
            VChip("AUTO", shAuto) { model.send("sh", 0L) }
            SHUTTER_STOPS.filter { it in lo2..hi2 }.sorted().forEach { v ->
                VChip(LensCaps.fmtShutter(v), !shAuto && abs(v - sh) < v / 50) { model.send("sh", v) }
            }
        }
    }
}

@Composable
private fun WbFocusTab(model: RemoteViewerModel, s: JSONObject) {
    if (!s.optBoolean("pro")) {
        Text(keepAll(tx("WB · 초점 방식은 프로 계열 모드에서 바꿀 수 있습니다. 지금은 화면을 탭해 초점을 맞추세요.")), color = VDim, fontSize = 12.sp, lineHeight = 16.sp)
        return
    }
    val wb = s.optString("wb")
    Label(tx("화이트밸런스") + if (wb == "AUTO" && s.optInt("kLive") > 0) txf(" · 지금 {0}K", s.optInt("kLive")) else "")
    VChipRow { s.pairs("wbs").forEach { (id, lbl) -> VChip(lbl, id == wb) { model.send("wb", id) } } }
    if (wb == "MANUAL") {
        var drag by remember { mutableStateOf<Float?>(null) }
        val k = drag ?: s.optInt("kelvin").toFloat()
        Label(txf("색온도 {0}K", (k / 50).roundToInt() * 50))
        Slider(k, { drag = it }, valueRange = 2000f..10000f, onValueChangeFinished = { drag?.let { model.send("kelvin", it.roundToInt()) }; drag = null }, colors = sliderColors())
    }
    val focus = s.optString("focus")
    Label(tx("초점"))
    VChipRow { listOf("CONTINUOUS" to "C-AF", "SINGLE" to "S-AF", "MANUAL" to "MF").forEach { (id, lbl) -> VChip(lbl, id == focus) { model.send("focus", id) } } }
    val fdMax = s.optDouble("fdMax", 0.0).toFloat()
    if (focus == "MANUAL") {
        if (fdMax <= 0f) Text(tx("이 렌즈는 수동 초점을 지원하지 않습니다"), color = VDim, fontSize = 12.sp) else {
            var drag by remember { mutableStateOf<Float?>(null) }
            val fd = drag ?: s.optDouble("fd", 0.0).toFloat()
            Label(tx("초점 거리 ") + if (fd <= 0.01f) "∞" else "%.2f m".format(1f / fd))
            Slider(fd.coerceIn(0f, fdMax), { drag = it }, valueRange = 0f..fdMax,
                onValueChangeFinished = { drag?.let { model.send("fd", it.toDouble()) }; drag = null }, colors = sliderColors())
        }
    }
}

@Composable
private fun ShootTab(model: RemoteViewerModel, s: JSONObject, rec: Boolean) {
    if (s.optBoolean("video")) {
        val res = s.optString("vres")
        Label(tx("해상도"))
        VChipRow { s.pairs("vresList").forEach { (id, lbl) -> VChip(lbl, id == res, enabled = !rec) { model.send("vres", id) } } }
        val fps = s.optInt("vfps")
        Label(tx("프레임"))
        VChipRow { s.optJSONArray("vfpsList").ints().forEach { f -> VChip("${f}fps", f == fps, enabled = !rec) { model.send("vfps", f) } } }
        if (rec) Text(tx("녹화 중에는 바꿀 수 없습니다"), color = VDim, fontSize = 11.sp)
    } else {
        val aspect = s.optString("aspect")
        Label(tx("비율"))
        VChipRow { s.pairs("aspects").forEach { (id, lbl) -> VChip(lbl, id == aspect, enabled = !rec) { model.send("aspect", id) } } }
        val format = s.optString("format")
        Label(tx("형식"))
        VChipRow { s.pairs("formats").forEach { (id, lbl) -> VChip(lbl, id == format, enabled = !rec) { model.send("format", id) } } }
        val timer = s.optInt("timer")
        Label(tx("타이머"))
        VChipRow { listOf(0, 3, 5, 10).forEach { t -> VChip(if (t == 0) tx("끔") else txf("{0}초", t), t == timer) { model.send("timer", t) } } }
    }
}
