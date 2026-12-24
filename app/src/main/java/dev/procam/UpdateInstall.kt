package dev.procam

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * 설치 key of the update banner: downloads the release APK from GitHub ([UpdateCheck.latestApk]) into the cache, checks it
 * is RealCam (same package, newer versionCode, same signing certificate) and hands it to the system installer through a
 * [PackageInstaller] session. Android always shows its own "update this app?" screen; the first time it also asks to allow
 * installs from RealCam (설정 › 이 출처 허용), after which [onResume] carries on by itself.
 */
object UpdateInstall {
    sealed interface St {
        data object Idle : St
        /** Waiting for the user to allow "install unknown apps" for RealCam. */
        data object NeedPermission : St
        data class Downloading(val done: Long, val total: Long) : St
        data object Verifying : St
        /** The system install screen is up (or about to be). */
        data object Confirm : St
        data class Failed(val msg: String) : St
    }

    var state by mutableStateOf<St>(St.Idle)

    val busy: Boolean get() = state is St.Downloading || state == St.Verifying || state == St.Confirm

    private const val MAX_BYTES = 200L * 1024 * 1024
    private val main = Handler(Looper.getMainLooper())

    /** The banner / info page 설치 key. Without an APK in the release it opens the release page instead. */
    fun start(ctx: Context) {
        if (busy) return
        val url = UpdateCheck.latestApk
        if (url == null) { openPage(ctx); return }
        val pm = ctx.packageManager
        if (!pm.canRequestPackageInstalls()) {
            state = St.NeedPermission
            runCatching {
                ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure { state = St.Failed(tx("설치 허용 화면을 열지 못했습니다")) }
            return
        }
        val app = ctx.applicationContext
        AfterUpdate.ask(ctx)
        state = St.Downloading(0, 0)
        Thread({
            val r = runCatching { download(app, url) }
            val file = r.getOrNull()
            if (file == null) {
                post { state = St.Failed(tx("내려받지 못했습니다. 인터넷 연결을 확인하세요")) }
                return@Thread
            }
            post { state = St.Verifying }
            val bad = verify(app, file)
            if (bad != null) { file.delete(); post { state = St.Failed(bad) }; return@Thread }
            AfterUpdate.mark(app)
            val err = runCatching { commit(app, file) }.exceptionOrNull()
            post { state = if (err == null) St.Confirm else St.Failed(tx("설치를 시작하지 못했습니다")) }
        }, "update-install").apply { isDaemon = true }.start()
    }

    /** Back from the "allow from this source" screen: carry on when it was allowed. */
    fun onResume(ctx: Context) {
        if (state == St.NeedPermission && ctx.packageManager.canRequestPackageInstalls()) { state = St.Idle; start(ctx) }
    }

    fun openPage(ctx: Context) {
        runCatching {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(UpdateCheck.latestUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun post(f: () -> Unit) { main.post(f) }

    private fun download(ctx: Context, url: String): File? {
        val dir = File(ctx.cacheDir, "update").apply { deleteRecursively(); mkdirs() }
        val out = File(dir, "RawEye-update.apk")
        val c = URL(url).openConnection() as HttpURLConnection   // github.com → release-assets host (https → https redirect)
        try {
            c.connectTimeout = 10_000; c.readTimeout = 20_000
            c.setRequestProperty("User-Agent", "RawEye-update-check")
            if (c.responseCode != 200) return null
            val total = c.contentLengthLong
            if (total > MAX_BYTES) return null
            var done = 0L; var lastPost = 0L
            c.inputStream.use { inp ->
                out.outputStream().use { o ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = inp.read(buf); if (n < 0) break
                        o.write(buf, 0, n); done += n
                        if (done > MAX_BYTES) return null
                        if (done - lastPost > 128 * 1024) { lastPost = done; val d = done; post { state = St.Downloading(d, total) } }
                    }
                }
            }
            if (total > 0 && done != total) return null
            return out
        } finally { c.disconnect() }
    }

    /** Null when [file] is a newer RealCam signed with the installed key, else the reason to show. */
    private fun verify(ctx: Context, file: File): String? {
        val pm = ctx.packageManager
        @Suppress("DEPRECATION")
        val info = pm.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNING_CERTIFICATES)
            ?: return tx("받은 파일이 올바른 APK가 아닙니다")
        if (info.packageName != ctx.packageName) return tx("받은 파일이 RawEye가 아닙니다")
        val cur = runCatching { pm.getPackageInfo(ctx.packageName, 0).longVersionCode }.getOrDefault(0L)
        if (info.longVersionCode <= cur) return tx("이미 같거나 더 새 버전이 설치되어 있습니다")
        // The installer refuses a different key anyway; checking here gives a clear message instead of a bare "failed".
        val signers = info.signingInfo?.apkContentsSigners
        if (signers != null && signers.none { pm.hasSigningCertificate(ctx.packageName, it.toByteArray(), PackageManager.CERT_INPUT_RAW_X509) })
            return tx("서명이 지금 앱과 달라 설치할 수 없습니다")
        return null
    }

    private fun commit(ctx: Context, file: File) {
        val installer = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(ctx.packageName)
            setSize(file.length())
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { s ->
            s.openWrite("base.apk", 0, file.length()).use { o ->
                file.inputStream().use { it.copyTo(o) }
                s.fsync(o)
            }
            val pi = PendingIntent.getBroadcast(
                ctx, id, Intent(ctx, UpdateInstallReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            s.commit(pi.intentSender)
        }
    }

    internal fun onStatus(ctx: Context, intent: Intent) {
        when (val st = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                if (confirm == null) { state = St.Failed(tx("설치를 시작하지 못했습니다")); return }
                state = St.Confirm
                runCatching { ctx.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    .onFailure { state = St.Failed(tx("설치 화면을 열지 못했습니다")) }
            }
            PackageInstaller.STATUS_SUCCESS -> state = St.Idle      // the new version replaces this process
            PackageInstaller.STATUS_FAILURE_ABORTED -> state = St.Idle   // 취소
            else -> state = St.Failed(
                if (st == PackageInstaller.STATUS_FAILURE_CONFLICT || st == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE)
                    tx("지금 앱과 맞지 않아 설치할 수 없습니다") else tx("설치하지 못했습니다"),
            )
        }
    }
}

/** Result of the install session (not exported: only the system installer, through our PendingIntent, reaches it). */
class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = UpdateInstall.onStatus(context, intent)
}
