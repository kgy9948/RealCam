package dev.procam

import android.content.Context
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.net.HttpURLConnection
import java.net.URL

/**
 * Asks GitHub for the newest RealCam release (github.com/kgy9948/RealCam, latest release tag "vX.Y.Z") at most every
 * [EVERY_MS], on a background thread. Only a plain GET with a generic User-Agent: nothing about the user or the
 * device is sent. The answer is kept in prefs, so the settings dot shows even when offline.
 */
object UpdateCheck {
    const val REPO = "kgy9948/RealCam"
    const val RELEASES = "https://github.com/$REPO/releases/latest"
    private const val API = "https://api.github.com/repos/$REPO/releases/latest"
    private const val EVERY_MS = 6 * 60 * 60 * 1000L
    private const val PREFS = "procam"

    /** Newest release version ("1.0.1"), null until known. */
    var latest by mutableStateOf<String?>(null)
    /** Page of that release (falls back to [RELEASES]). */
    var latestUrl by mutableStateOf(RELEASES)
    /** This app's versionName. */
    var current by mutableStateOf("")
    var enabled by mutableStateOf(true)
        private set

    val available: Boolean get() = enabled && latest?.let { newer(it, current) } == true

    fun init(ctx: Context) {
        current = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: ""
        val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        enabled = sp.getBoolean("upd.on", true)
        latest = sp.getString("upd.tag", null)
        latestUrl = sp.getString("upd.url", null) ?: RELEASES
    }

    fun setEnabled(ctx: Context, on: Boolean) {
        enabled = on
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("upd.on", on).apply()
        if (on) check(ctx, force = true)
    }

    /** Looks for a new release in the background (no-op when off, recently checked, or under Robolectric). */
    fun check(ctx: Context, force: Boolean = false) {
        if (!enabled || Build.FINGERPRINT == "robolectric") return
        val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!force && System.currentTimeMillis() - sp.getLong("upd.time", 0L) < EVERY_MS) return
        val app = ctx.applicationContext
        Thread({
            val r = runCatching { fetch() }.getOrNull() ?: return@Thread
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("upd.tag", r.first).putString("upd.url", r.second).putLong("upd.time", System.currentTimeMillis()).apply()
            android.os.Handler(android.os.Looper.getMainLooper()).post { latest = r.first; latestUrl = r.second }
        }, "update-check").apply { isDaemon = true }.start()
    }

    private fun fetch(): Pair<String, String>? {
        val c = URL(API).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 5000; c.readTimeout = 5000
            c.setRequestProperty("Accept", "application/vnd.github+json")
            c.setRequestProperty("User-Agent", "RealCam-update-check")
            if (c.responseCode != 200) return null
            val body = c.inputStream.bufferedReader().use { it.readText() }
            val j = org.json.JSONObject(body)
            val tag = j.optString("tag_name").trim().removePrefix("v").removePrefix("V")
            if (tag.isEmpty() || j.optBoolean("draft") || j.optBoolean("prerelease")) return null
            return tag to (j.optString("html_url").takeIf { it.startsWith("https://github.com/") } ?: RELEASES)
        } finally { c.disconnect() }
    }

    /** True when version [a] is newer than [b] ("1.0.10" > "1.0.9"; missing parts count as 0). */
    fun newer(a: String, b: String): Boolean {
        fun parts(s: String) = s.trim().removePrefix("v").split('.', '-', '+').map { p -> p.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
        val x = parts(a); val y = parts(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }
}
