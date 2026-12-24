package dev.procam

import android.app.Application
import android.content.Context
import android.os.Build

/**
 * UI language. The source text is Korean; English comes from `assets/i18n/en.tsv` (Korean runtime string → English,
 * `\n` escaped, `{0}`, `{1}` … for the values a template fills in). Chosen once per process ([init]); changing the
 * setting restarts the app, so every label (enum labels, built-in names) is read again in the new language.
 */
object L {
    const val PREF = "app.lang"
    const val FOLLOW = 0
    const val KO = 1
    const val EN = 2

    /** True when the UI is in English. */
    @Volatile var en = false
        private set
    private var map: Map<String, String> = emptyMap()
    private var back: Map<String, String> = emptyMap()

    fun choice(ctx: Context): Int = ctx.getSharedPreferences("procam", Context.MODE_PRIVATE).getInt(PREF, FOLLOW)

    fun init(ctx: Context) {
        val forced = System.getProperty("realcam.lang")
        val robo = Build.FINGERPRINT == "robolectric"
        val wantEn = when {
            forced == "en" -> true
            forced == "ko" || robo -> false
            else -> when (choice(ctx)) {
                KO -> false
                EN -> true
                else -> ctx.resources.configuration.locales[0]?.language != "ko"
            }
        }
        load(ctx)   // in Korean too: [ko] needs it for names saved while the app was in English
        en = wantEn && map.isNotEmpty()
    }

    private fun load(ctx: Context) {
        val m = HashMap<String, String>(2048)
        runCatching {
            ctx.assets.open("i18n/en.tsv").bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.forEach { line ->
                    val tab = line.indexOf('\t')
                    if (tab > 0) m[unesc(line.substring(0, tab))] = unesc(line.substring(tab + 1))
                }
            }
        }
        map = m
        back = m.entries.associate { (k, v) -> v to k }
    }

    private fun unesc(s: String): String = if ('\\' !in s) s else buildString {
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (s[i + 1]) { 'n' -> append('\n'); 't' -> append('\t'); else -> append(s[i + 1]) }
                i += 2
            } else { append(c); i++ }
        }
    }

    fun t(ko: String): String = album(if (en) map[ko] ?: ko else ko)

    /** Texts say DCIM/RawEye; phones that kept their old album show its real name. */
    private fun album(s: String): String = if (dev.procam.media.MediaStoreSaver.FOLDER != dev.procam.media.MediaStoreSaver.NEW_FOLDER && "DCIM/RawEye" in s)
        s.replace("DCIM/RawEye", dev.procam.media.MediaStoreSaver.FOLDER) else s

    /** The Korean source of a string that may already be translated (for names stored in prefs). */
    fun ko(s: String): String = back[s] ?: s

    fun f(key: String, args: Array<out Any?>): String {
        var s = t(key)
        for (i in args.indices) s = s.replace("{$i}", args[i].toString())
        return s
    }
}

/** Translated UI text. */
fun tx(ko: String): String = L.t(ko)

/** Translated UI text with values: the key has `{0}`, `{1}` … where the Korean template had its `${…}`. */
fun txf(key: String, vararg a: Any?): String = L.f(key, a)

class RealCamApp : Application() {
    override fun onCreate() {
        super.onCreate()
        dev.procam.media.MediaStoreSaver.init(this)
        L.init(this)
        UpdateCheck.init(this)
    }
}
