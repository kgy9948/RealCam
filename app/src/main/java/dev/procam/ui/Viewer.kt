package dev.procam.ui


import dev.procam.LockCamera
import dev.procam.tx
import dev.procam.txf
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as GSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.procam.CameraViewModel
import dev.procam.camera.GalleryTap
import dev.procam.camera.PhotoOpen
import dev.procam.media.RealCamMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ------------------------------------------------------------------ gallery button

/** The gallery button: the phone's gallery app, or the latest RealCam shot (in RealCam's viewer or another app). */
fun onGalleryButton(ctx: Context, vm: CameraViewModel) {
    if (vm.lockMode) { vm.viewerOpen = true; return }   // over the lock screen: this session's shots, in RealCam's own viewer
    when (vm.assist.galleryTap) {
        GalleryTap.APP -> openGalleryApp(ctx, vm)
        GalleryTap.LATEST -> when {
            vm.assist.photoOpen == PhotoOpen.VIEWER -> vm.viewerOpen = true
            vm.lastUri != null -> openExternally(ctx, vm, vm.lastUri!!)
            else -> { vm.toast(tx("아직 RealCam으로 찍은 사진이 없어 갤러리 앱을 엽니다")); openGalleryApp(ctx, vm) }
        }
    }
}

/** Gallery app: the system's gallery choice, then the phone maker's / Google's gallery, then any picture viewer. */
fun openGalleryApp(ctx: Context, vm: CameraViewModel) = LockCamera.guard(ctx) {
    val tries = listOf(
        { Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY) },
        { ctx.packageManager.getLaunchIntentForPackage("com.sec.android.gallery3d") },
        { ctx.packageManager.getLaunchIntentForPackage("com.google.android.apps.photos") },
        { Intent(Intent.ACTION_VIEW).setDataAndType(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "image/*") },
    )
    for (make in tries) {
        val i = try { make() } catch (_: Throwable) { null } ?: continue
        try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return@guard } catch (_: Throwable) {}
    }
    vm.toast(tx("갤러리 앱을 열 수 없습니다"))
}

fun openExternally(ctx: Context, vm: CameraViewModel, uri: Uri) = LockCamera.guard(ctx) {
    try {
        val type = ctx.contentResolver.getType(uri) ?: "image/*"
        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, type)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Throwable) {
        vm.toast(tx("이 사진을 열 앱이 없어 갤러리 앱을 엽니다"))
        openGalleryApp(ctx, vm)
    }
}

// ------------------------------------------------------------------ viewer

/**
 * RealCam's own viewer of DCIM/RealCam, newest first: swipe sideways, tap to hide the bars, a strip of thumbnails.
 * Its frame follows the theme family (RealCam · phone gallery · camera playback · film contact sheet · desktop window)
 * in the theme's colours.
 */
@Composable
fun PhotoViewer(vm: CameraViewModel, sample: List<RealCamMedia.Item>? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<RealCamMedia.Item>?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    val shots = vm.lockShots
    LaunchedEffect(reload, shots) { items = sample ?: withContext(Dispatchers.IO) { if (vm.lockMode) RealCamMedia.items(ctx, shots) else RealCamMedia.list(ctx) } }
    var playing by remember { mutableStateOf<Uri?>(null) }
    var index by remember { mutableIntStateOf(0) }
    var chrome by remember { mutableStateOf(true) }
    var confirmDelete by remember { mutableStateOf(false) }
    val close = { vm.viewerOpen = false }
    BackHandler { if (playing != null) playing = null else if (confirmDelete) confirmDelete = false else close() }
    val askDelete = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        reload++; vm.refreshLatest()
    }
    val skin = Themes.skin
    val p = Themes.p
    val fam = skin.family
    val list = items
    val bg = when (fam) { SkinFamily.CLASSIC -> p.plate; SkinFamily.PC -> p.sheet; else -> Color.Black }

    fun delete(item: RealCamMedia.Item) {
        scope.launch {
            val ok = withContext(Dispatchers.IO) { try {
                if (android.provider.DocumentsContract.isDocumentUri(ctx, item.uri)) android.provider.DocumentsContract.deleteDocument(ctx.contentResolver, item.uri)
                else ctx.contentResolver.delete(item.uri, null, null) > 0
            } catch (_: SecurityException) { false } catch (_: Throwable) { false } }
            if (ok) { reload++; vm.refreshLatest(); vm.toast(tx("삭제했습니다")) }
            else if (vm.lockMode) vm.toast(tx("삭제할 수 없습니다"))
            else try {
                // not RealCam's own file (e.g. from an earlier install): the system asks
                val req = MediaStore.createDeleteRequest(ctx.contentResolver, listOf(item.uri))
                askDelete.launch(IntentSenderRequest.Builder(req.intentSender).build())
            } catch (_: Throwable) { vm.toast(tx("삭제할 수 없습니다")) }
        }
    }

    Box(Modifier.fillMaxSize().background(bg).testTag("photoViewer").pointerInput(Unit) { detectTapGestures { } }) {
        when {
            list == null -> Unit
            list.isEmpty() && vm.lockMode -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(tx("이번에 찍은 사진이 없습니다"), color = viewerInk(fam, p), fontSize = 15.sp)
                Spacer(Modifier.height(14.dp))
                Text(tx("잠금 해제하고 모두 보기"), color = p.chipSelInk, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(p.chipSel).clickable { LockCamera.inApp(ctx, LockCamera.GALLERY) {} }
                        .testTag("lockAll").padding(horizontal = 18.dp, vertical = 10.dp))
                Spacer(Modifier.height(10.dp))
                Text(tx("닫기"), color = viewerInk(fam, p), fontSize = 14.sp, modifier = Modifier.clickable { close() }.padding(10.dp))
            }
            list.isEmpty() -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(tx("RealCam 폴더에 사진이 없습니다"), color = viewerInk(fam, p), fontSize = 15.sp)
                Spacer(Modifier.height(14.dp))
                Text(tx("갤러리 앱 열기"), color = p.chipSelInk, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(p.chipSel).clickable { openGalleryApp(ctx, vm) }.padding(horizontal = 18.dp, vertical = 10.dp))
                Spacer(Modifier.height(10.dp))
                Text(tx("닫기"), color = viewerInk(fam, p), fontSize = 14.sp, modifier = Modifier.clickable { close() }.padding(10.dp))
            }
            else -> {
                val i = index.coerceIn(0, list.size - 1)
                val item = list[i]
                val actions = ViewerActions(
                    close = close,
                    share = { shareMedia(ctx, item.uri) },
                    open = { openExternally(ctx, vm, item.uri) },
                    delete = { confirmDelete = true },
                )
                Column(Modifier.fillMaxSize()) {
                    if (chrome) ViewerTop(fam, i, list.size, item, actions)
                    if (chrome && vm.lockMode) LockStrip(viewerInk(fam, p)) { LockCamera.inApp(ctx, LockCamera.GALLERY) {} }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        SwipePhotos(list, i, { index = it }, { chrome = !chrome }) { if (vm.lockMode) playing = it.uri else openExternally(ctx, vm, it.uri) }
                        if (fam == SkinFamily.CAMERA && chrome) CameraPlaybackInfo(i, list.size, item, Modifier.align(Alignment.TopStart))
                    }
                    if (chrome) ViewerBottom(fam, list, i, { index = it }, actions)
                }
                if (confirmDelete) ConfirmDelete(item.video, onCancel = { confirmDelete = false }) {
                    confirmDelete = false
                    if (i >= list.size - 1) index = (list.size - 2).coerceAtLeast(0)
                    delete(item)
                }
                playing?.let { u -> ClipPlayer(u, onError = { playing = null; vm.toast(tx("이 동영상을 재생할 수 없습니다")) }) { playing = null } }
            }
        }
    }
}

/** Over the lock screen: says why only these are listed, and offers the rest after an unlock. */
@Composable
private fun LockStrip(ink: Color, onAll: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(tx("이번에 찍은 것만 보입니다"), color = ink.copy(alpha = 0.7f), fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text(tx("잠금 해제하고 모두 보기"), color = ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, ink.copy(alpha = 0.5f), RoundedCornerShape(50)).clickable(onClick = onAll)
                .testTag("lockAll").padding(horizontal = 12.dp, vertical = 6.dp))
    }
}

/** Plays a clip of this session inside RealCam (another player would need the phone unlocked). A tap or the end closes it. */
@Composable
private fun ClipPlayer(uri: Uri, onError: () -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val player = remember(uri) { android.media.MediaPlayer() }
    var ratio by remember(uri) { mutableFloatStateOf(0f) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(uri, owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) onClose() }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs); player.release() }
    }
    Box(Modifier.fillMaxSize().background(Color.Black).testTag("clipPlayer").pointerInput(Unit) { detectTapGestures { onClose() } }, contentAlignment = Alignment.Center) {
        androidx.compose.ui.viewinterop.AndroidView(
            modifier = if (ratio > 0f) Modifier.aspectRatio(ratio) else Modifier.fillMaxSize(),
            factory = {
                android.view.TextureView(ctx).apply {
                    surfaceTextureListener = object : android.view.TextureView.SurfaceTextureListener {
                        var surface: android.view.Surface? = null
                        override fun onSurfaceTextureAvailable(st: android.graphics.SurfaceTexture, w: Int, h: Int) {
                            val s = android.view.Surface(st); surface = s
                            try {
                                player.setSurface(s)
                                player.setDataSource(ctx, uri)
                                player.setOnVideoSizeChangedListener { _, vw, vh -> if (vw > 0 && vh > 0) ratio = vw / vh.toFloat() }
                                player.setOnPreparedListener { it.start() }
                                player.setOnCompletionListener { onClose() }
                                player.setOnErrorListener { _, _, _ -> onError(); true }
                                player.prepareAsync()
                            } catch (_: Throwable) { onError() }
                        }
                        override fun onSurfaceTextureSizeChanged(st: android.graphics.SurfaceTexture, w: Int, h: Int) {}
                        override fun onSurfaceTextureDestroyed(st: android.graphics.SurfaceTexture): Boolean { surface?.release(); surface = null; return true }
                        override fun onSurfaceTextureUpdated(st: android.graphics.SurfaceTexture) {}
                    }
                }
            },
        )
    }
}

private class ViewerActions(val close: () -> Unit, val share: () -> Unit, val open: () -> Unit, val delete: () -> Unit)

private fun viewerInk(f: SkinFamily, p: Palette): Color = if (f == SkinFamily.CLASSIC || f == SkinFamily.PC) p.ink else Color.White

private val dateFmt get() = if (dev.procam.L.en) SimpleDateFormat("MMM d, yyyy h:mm a", Locale.US) else SimpleDateFormat("yyyy. M. d. a h:mm", Locale.KOREA)

/** Picture area: follows the finger sideways, lets go onto the next / previous one; a tap hides the bars. */
@Composable
private fun SwipePhotos(list: List<RealCamMedia.Item>, index: Int, go: (Int) -> Unit, toggle: () -> Unit, playVideo: (RealCamMedia.Item) -> Unit) {
    val scope = rememberCoroutineScope()
    val drag = remember { Animatable(0f) }
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .pointerInput(list.size, index) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val w = size.width.toFloat()
                        val d = drag.value
                        val next = when { d < -w * 0.18f && index < list.size - 1 -> index + 1; d > w * 0.18f && index > 0 -> index - 1; else -> index }
                        scope.launch {
                            if (next != index) { drag.animateTo(if (next > index) -w else w); go(next); drag.snapTo(0f) } else drag.animateTo(0f)
                        }
                    },
                    onDragCancel = { scope.launch { drag.animateTo(0f) } },
                ) { ch, dx -> ch.consume(); scope.launch { drag.snapTo(drag.value + dx) } }
            }
            .pointerInput(index) { detectTapGestures(onTap = { toggle() }) },
    ) {
        val w = constraints.maxWidth.toFloat()
        // full-screen photos are decoded at the screen's own size (either way round, so turning the phone stays sharp)
        val screenPx = maxOf(constraints.maxWidth, constraints.maxHeight).coerceIn(1080, 4096)
        for (k in -1..1) {
            val j = index + k
            if (j !in list.indices) continue
            Box(Modifier.fillMaxSize().graphicsLayer { translationX = drag.value + k * w }, contentAlignment = Alignment.Center) {
                Picture(list[j], screenPx, full = true)
                if (list[j].video) Box(
                    Modifier.size(68.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)).clickable { playVideo(list[j]) }
                        .semantics { contentDescription = tx("동영상 재생") },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(40.dp)) }
            }
        }
    }
}

/**
 * A photo (or a video's frame) scaled down to about [px] — loaded off the main thread, kept while on screen.
 * [full]: the photo itself, decoded from the file at [px] on its long side. MediaStore thumbnails are small cached
 * copies (Samsung hands back ~512 px whatever size is asked), which looked blocky and broken when shown full screen.
 */
@Composable
private fun Picture(item: RealCamMedia.Item, px: Int, modifier: Modifier = Modifier.fillMaxSize(), crop: Boolean = false, full: Boolean = false) {
    val ctx = LocalContext.current
    val bmp by produceState<Bitmap?>(null, item.uri, px, full) {
        value = withContext(Dispatchers.IO) {
            (if (full && !item.video) decodeFull(ctx, item.uri, px) else null)
                ?: try { ctx.contentResolver.loadThumbnail(item.uri, Size(px, px), null) } catch (_: Throwable) { null }
        }
    }
    val b = bmp
    if (b != null) Image(b.asImageBitmap(), item.name, contentScale = if (crop) ContentScale.Crop else ContentScale.Fit, modifier = modifier)
    else Box(modifier.then(if (crop) Modifier else Modifier.aspectRatio(if (item.width > 0 && item.height > 0) item.width / item.height.toFloat() else 0.75f))
        .background(Color(0xFF2A2D33)))   // while it loads
}

/** The photo file decoded with its EXIF orientation applied, scaled so the long side is at most [maxSide]. */
private fun decodeFull(ctx: android.content.Context, uri: android.net.Uri, maxSide: Int): Bitmap? = try {
    android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
        val sw = info.size.width; val sh = info.size.height
        val k = minOf(1f, maxSide / maxOf(sw, sh).toFloat())
        if (k < 1f) d.setTargetSize(maxOf(1, (sw * k).toInt()), maxOf(1, (sh * k).toInt()))
        // default (hardware) memory and full colour: LOW_RAM would drop to RGB_565 and band the sky
    }
} catch (_: Throwable) { null }

// ------------------------------------------------------------------ frames by family

@Composable
private fun ViewerTop(f: SkinFamily, i: Int, n: Int, item: RealCamMedia.Item, a: ViewerActions) {
    val p = Themes.p
    val date = dateFmt.format(Date(item.taken))
    when (f) {
        SkinFamily.PC -> Row(   // desktop window title bar
            Modifier.fillMaxWidth().height(40.dp).background(p.plate).drawBehind { drawLine(p.hairline, Offset(0f, size.height), Offset(size.width, size.height), 1f) }
                .padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (Themes.skin == Skin.GLASS) Row(Modifier.padding(end = 12.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(7.dp)) {
                listOf(Color(0xFFFF5F57), Color(0xFFFEBC2E), Color(0xFF28C840)).forEach { c -> Box(Modifier.size(12.dp).clip(CircleShape).background(c)) }
            }
            Text(txf("사진 — {0}", item.name), color = p.ink, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Box(Modifier.size(width = 46.dp, height = 40.dp).clickable(onClick = a.close).background(Color(0xFFC42B1C).copy(alpha = 0.0f))
                .semantics { contentDescription = tx("닫기") }, contentAlignment = Alignment.Center) { Icon(Icons.Filled.Close, null, tint = p.ink, modifier = Modifier.size(18.dp)) }
        }
        SkinFamily.CLASSIC -> Row(   // contact sheet heading
            Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ViewerKey(Icons.AutoMirrored.Filled.ArrowBack, tx("닫기"), p.ink, a.close)
            Column(Modifier.weight(1f)) {
                if (Themes.skin == Skin.INSTANT) Row(Modifier.padding(bottom = 2.dp)) { INSTANT_STRIPE.forEach { Box(Modifier.size(width = 14.dp, height = 3.dp).background(it)) } }
                Text(if (Themes.skin == Skin.INSTANT) txf("인화 {0}", n - i) else "No. ${n - i}", color = p.ink, fontSize = 17.sp,
                    fontFamily = if (Themes.skin == Skin.INSTANT) FontFamily.Default else FontFamily.Serif, fontWeight = FontWeight.Bold)
                Text(date, color = p.dim, fontSize = 11.sp, fontFamily = FontFamily.Serif)
            }
            Text("${i + 1} / $n", color = p.dim, fontSize = 12.sp, fontFamily = FontFamily.Serif, modifier = Modifier.padding(end = 10.dp))
        }
        SkinFamily.CAMERA -> Row(   // playback: thin black bar with the keys at the right
            Modifier.fillMaxWidth().height(46.dp).background(Color.Black).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("▶", color = p.accent, fontSize = 15.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(start = 8.dp, end = 6.dp))
            Text(tx("재생"), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            ViewerKey(Icons.Filled.Close, tx("닫기"), Color.White, a.close)
        }
        SkinFamily.MOBILE -> Box(Modifier.fillMaxWidth().height(56.dp)) {   // phone gallery: date centred, back at the left
            Box(Modifier.align(Alignment.CenterStart).padding(start = 4.dp)) { ViewerKey(Icons.AutoMirrored.Filled.ArrowBack, tx("닫기"), Color.White, a.close) }
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(SimpleDateFormat(tx("yyyy년 M월 d일"), if (dev.procam.L.en) Locale.US else Locale.KOREA).format(Date(item.taken)), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(SimpleDateFormat("a h:mm", if (dev.procam.L.en) Locale.US else Locale.KOREA).format(Date(item.taken)), color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
            }
        }
        SkinFamily.REALCAM -> Row(
            Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ViewerKey(Icons.AutoMirrored.Filled.ArrowBack, tx("닫기"), Color.White, a.close)
            Column(Modifier.weight(1f)) {
                Text(date, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text(item.name, color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text("${i + 1}/$n", color = p.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 12.dp))
        }
    }
}

/** Camera playback overlay: file number, frame count, size — like the info display of a camera's playback screen. */
@Composable
private fun CameraPlaybackInfo(i: Int, n: Int, item: RealCamMedia.Item, modifier: Modifier) {
    val st = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
        shadow = androidx.compose.ui.graphics.Shadow(Color.Black, Offset(0f, 1f), 3f))
    Column(modifier.padding(10.dp)) {
        Text("100-${"%04d".format(n - i)}   ${i + 1}/$n", style = st)
        if (item.width > 0) Text("${item.width}×${item.height}" + if (item.video) "  ● MOV" else "", style = st.copy(fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.85f)))
    }
}

@Composable
private fun ViewerBottom(f: SkinFamily, list: List<RealCamMedia.Item>, i: Int, go: (Int) -> Unit, a: ViewerActions) {
    val p = Themes.p
    val ink = viewerInk(f, p)
    Column(Modifier.fillMaxWidth().then(if (f == SkinFamily.CAMERA) Modifier.background(Color.Black) else Modifier)) {
        if (f != SkinFamily.CAMERA) ThumbStrip(f, list, i, go)
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically) {
            if (f == SkinFamily.CAMERA) {
                CamKey("◀", tx("이전")) { if (i > 0) go(i - 1) }
                CamKey(tx("공유"), tx("공유"), onClick = a.share)
                CamKey(tx("열기"), tx("다른 앱으로 열기"), onClick = a.open)
                CamKey(tx("삭제"), tx("삭제"), red = true, onClick = a.delete)
                CamKey("▶", tx("다음")) { if (i < list.size - 1) go(i + 1) }
            } else {
                ViewerKey(Icons.Filled.Share, tx("공유"), ink, a.share, label = if (f == SkinFamily.MOBILE || f == SkinFamily.PC) tx("공유") else null)
                ViewerKey(Icons.AutoMirrored.Filled.OpenInNew, tx("다른 앱으로 열기"), ink, a.open, label = if (f == SkinFamily.MOBILE || f == SkinFamily.PC) tx("열기") else null)
                ViewerKey(Icons.Filled.Delete, tx("삭제"), ink, a.delete, label = if (f == SkinFamily.MOBILE || f == SkinFamily.PC) tx("삭제") else null)
            }
        }
    }
}

/** Thumbnails along the bottom: rounded (phone), framed with sprocket holes (film), square (RealCam / desktop). */
@Composable
private fun ThumbStrip(f: SkinFamily, list: List<RealCamMedia.Item>, i: Int, go: (Int) -> Unit) {
    val p = Themes.p
    val state = rememberLazyListState()
    LaunchedEffect(i) { state.animateScrollToItem((i - 2).coerceAtLeast(0)) }
    val film = f == SkinFamily.CLASSIC
    LazyRow(
        Modifier.fillMaxWidth().height(if (film) 74.dp else 60.dp)
            .then(if (film) Modifier.background(Color(0xFF1A1510)).drawBehind {
                // sprocket holes along both edges of the strip
                val hole = 5.dp.toPx(); var x = 4.dp.toPx()
                while (x < size.width) {
                    drawRoundRect(Color(0xFFE8DCC4).copy(alpha = 0.8f), Offset(x, 3.dp.toPx()), GSize(hole, hole * 0.8f), CornerRadius(1.5f))
                    drawRoundRect(Color(0xFFE8DCC4).copy(alpha = 0.8f), Offset(x, size.height - 3.dp.toPx() - hole * 0.8f), GSize(hole, hole * 0.8f), CornerRadius(1.5f))
                    x += 11.dp.toPx()
                }
            } else Modifier),
        state = state,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = if (film) 13.dp else 6.dp),
        horizontalArrangement = Arrangement.spacedBy(if (film) 4.dp else 5.dp),
    ) {
        itemsIndexed(list, key = { _, it -> it.uri.toString() }) { k, it ->
            val sel = k == i
            val shape = when (f) { SkinFamily.MOBILE -> RoundedCornerShape(8.dp); else -> RoundedCornerShape(2.dp) }
            Box(
                Modifier.fillMaxHeight().aspectRatio(if (film) 1.4f else 1f).clip(shape)
                    .border(if (sel) 2.dp else 0.dp, if (sel) p.accent else Color.Transparent, shape)
                    .clickable { go(k) }.graphicsLayer { alpha = if (sel) 1f else 0.75f },
            ) { Picture(it, 160, Modifier.fillMaxSize(), crop = true) }
        }
    }
}

@Composable
private fun ViewerKey(icon: ImageVector, desc: String, tint: Color, onClick: () -> Unit, label: String? = null) {
    Column(
        Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).semantics { contentDescription = desc }.padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp))
        if (label != null) Text(label, color = tint, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun CamKey(text: String, desc: String, red: Boolean = false, onClick: () -> Unit) {
    val p = Themes.p
    Text(
        text, color = if (red) Color(0xFFFF5A4F) else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(p.radius.dp)).background(Color(0xFF1E1E1E)).border(1.dp, Color(0xFF3A3A3A), RoundedCornerShape(p.radius.dp))
            .clickable(onClick = onClick).semantics { contentDescription = desc }.padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

@Composable
private fun ConfirmDelete(video: Boolean, onCancel: () -> Unit, onDelete: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).pointerInput(Unit) { detectTapGestures { onCancel() } }, contentAlignment = Alignment.Center) {
        Column(
            Modifier.padding(32.dp).widthIn(max = 360.dp).clip(RoundedCornerShape(CardRadius)).background(SheetBg).padding(20.dp)
                .pointerInput(Unit) { detectTapGestures { } },
        ) {
            Text(if (video) tx("이 동영상을 삭제할까요?") else tx("이 사진을 삭제할까요?"), color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(keepAll(tx("휴대폰에서 완전히 지워지며 되돌릴 수 없습니다.")), color = TextDim, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.End) {
                Text(tx("취소"), color = Ink, fontSize = 14.sp, modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onCancel).padding(horizontal = 16.dp, vertical = 10.dp))
                Spacer(Modifier.width(6.dp))
                Text(tx("삭제"), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFD93025)).clickable(onClick = onDelete).padding(horizontal = 18.dp, vertical = 10.dp))
            }
        }
    }
}
