package dev.procam.ui


import dev.procam.tx
import dev.procam.txf
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.procam.CameraViewModel
import dev.procam.camera.FrameStyle
import dev.procam.camera.MarkKind
import dev.procam.camera.MarkSettings
import dev.procam.camera.PhotoMarker
import dev.procam.camera.StrapStyle
import dev.procam.camera.WmStyle

/** Design name of the current kind (empty for 일반). */
internal fun MarkSettings.styleLabel(): String = when (kind) {
    MarkKind.NONE -> ""
    MarkKind.WATERMARK -> wmStyle.label
    MarkKind.STRAP -> strap.label
    MarkKind.FRAME -> frame.label
}

/** The next design of the current kind (quick panel cycles through them). */
internal fun MarkSettings.nextStyle(): MarkSettings = when (kind) {
    MarkKind.NONE -> this
    MarkKind.WATERMARK -> copy(wmStyle = WmStyle.entries[(wmStyle.ordinal + 1) % WmStyle.entries.size])
    MarkKind.STRAP -> copy(strap = StrapStyle.entries[(strap.ordinal + 1) % StrapStyle.entries.size])
    MarkKind.FRAME -> copy(frame = FrameStyle.entries[(frame.ordinal + 1) % FrameStyle.entries.size])
}

/** Quick panel: 일반 / 워터마크 / 스트랩 / 프레임 + a chip that steps to the next design. */
@Composable
fun MarkQuickChips(vm: CameraViewModel) {
    val m = vm.mark
    MarkKind.entries.forEach { k -> Chip(k.label, m.kind == k) { vm.updateMark(m.copy(kind = k)) } }
    if (m.active) Chip(txf("디자인: {0} ›", m.styleLabel()), false) { vm.updateMark(m.nextStyle()) }
}

/** What a photo would look like with [m], drawn on a made-up landscape. */
@Composable
fun MarkPreview(m: MarkSettings, modifier: Modifier = Modifier) {
    val base = remember { PhotoMarker.sample() }
    val img = remember(m) {
        val src = base.copy(android.graphics.Bitmap.Config.ARGB_8888, true)
        val out = PhotoMarker.render(src, m, PhotoMarker.sampleInfo(Build.MODEL ?: "Phone").copy(width = 4000, height = 3000))
        out.asImageBitmap()
    }
    Box(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).testTag("markPreview"), contentAlignment = Alignment.Center) {
        Image(img, contentDescription = tx("사진 꾸미기 미리보기"), contentScale = ContentScale.Fit,
            modifier = Modifier.heightIn(max = 260.dp).clip(RoundedCornerShape(6.dp)))
    }
}
