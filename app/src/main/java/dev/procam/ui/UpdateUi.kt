package dev.procam.ui

import dev.procam.UpdateCheck
import dev.procam.UpdateInstall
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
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

/** Icon of the 기본 tab in the tabbed settings frames: the red dot while a newer release is out (the update banner is on that tab). */
@Composable
internal fun HomeTabDot(page: Any?, content: @Composable () -> Unit) {
    if (page == null) UpdateDot(inset = 1.dp, content) else content()
}

/** Name of the 기본 tab: "새 버전" while a newer release is out, so the tab itself says where the update notice is. */
internal fun homeTabLabel(long: Boolean = false): String = when {
    !UpdateCheck.available -> dev.procam.tx("기본")
    long -> dev.procam.txf("기본 · 새 버전 {0}", UpdateCheck.latest ?: "")
    else -> dev.procam.tx("새 버전")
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

/** Top of the first settings page: a newer release is out, with 설치 (download + system installer) right there. */
@Composable
fun UpdateBanner() {
    if (!UpdateCheck.available) return
    val ctx = LocalContext.current
    val p = Themes.p
    val st = UpdateInstall.state
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).clip(RoundedCornerShape(p.radius.dp))
            .background(p.accent.copy(alpha = 0.14f)).border(1.dp, p.accent.copy(alpha = 0.6f), RoundedCornerShape(p.radius.dp))
            .testTag("updateBanner"),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box {
                Icon(Icons.Filled.SystemUpdate, null, tint = p.accent, modifier = Modifier.size(24.dp))
                Box(Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-3).dp).size(8.dp).clip(CircleShape).background(DotRed))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(txf("RealCam {0} 업데이트", UpdateCheck.latest ?: ""), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text(keepAll(updateLine(st)), color = if (st is UpdateInstall.St.Failed) DotRed else TextDim, fontSize = 12.sp, lineHeight = 16.sp,
                    modifier = Modifier.testTag("updateLine"))
                Text(tx("변경 내용 보기"), color = p.accent, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(top = 2.dp).clip(RoundedCornerShape(4.dp)).clickable { UpdateInstall.openPage(ctx) }.padding(vertical = 2.dp))
            }
            Spacer(Modifier.width(8.dp))
            UpdateInstallKey()
        }
        if (st is UpdateInstall.St.Downloading) {
            val f = if (st.total > 0) (st.done.toFloat() / st.total).coerceIn(0f, 1f) else 0f
            Box(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 10.dp).height(3.dp).clip(RoundedCornerShape(50)).background(p.accent.copy(alpha = 0.2f))) {
                Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(p.accent))
            }
        }
    }
}

/** 설치 / 받는 중 42% / 다시 시도 key, used by the banner and 설정 › 정보. */
@Composable
fun UpdateInstallKey() {
    val ctx = LocalContext.current
    val p = Themes.p
    val st = UpdateInstall.state
    val label = when (st) {
        UpdateInstall.St.Idle -> tx("설치")
        UpdateInstall.St.NeedPermission -> tx("허용하기")
        is UpdateInstall.St.Downloading -> if (st.total > 0) "${(st.done * 100 / st.total).coerceIn(0, 100)}%" else tx("받는 중")
        UpdateInstall.St.Verifying, UpdateInstall.St.Confirm -> tx("설치 중")
        is UpdateInstall.St.Failed -> tx("다시 시도")
    }
    val enabled = !UpdateInstall.busy
    Text(label, color = p.onAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (enabled) p.accent else p.accent.copy(alpha = 0.55f))
            .clickable(enabled = enabled) { UpdateInstall.start(ctx) }.padding(horizontal = 16.dp, vertical = 7.dp).testTag("updateInstall"))
}

private fun updateLine(st: UpdateInstall.St): String = when (st) {
    UpdateInstall.St.Idle -> if (UpdateCheck.latestApk != null) txf("지금 {0} · 설치를 누르면 받아서 바로 설치합니다", UpdateCheck.current)
        else txf("지금 {0} · 설치를 누르면 GitHub에서 받을 수 있습니다", UpdateCheck.current)
    UpdateInstall.St.NeedPermission -> tx("설정에서 'RealCam 앱 설치 허용'을 켜고 돌아오면 이어서 설치합니다")
    is UpdateInstall.St.Downloading -> if (st.total > 0) txf("새 APK 받는 중 · {0} / {1} MB", mb(st.done), mb(st.total)) else tx("새 APK 받는 중")
    UpdateInstall.St.Verifying -> tx("받은 파일 확인 중 (RealCam · 같은 서명)")
    UpdateInstall.St.Confirm -> tx("설치 화면에서 '업데이트'를 누르세요. 끝나면 RealCam을 다시 여세요")
    is UpdateInstall.St.Failed -> st.msg
}

private fun mb(b: Long) = String.format(java.util.Locale.US, "%.1f", b / 1048576.0)
