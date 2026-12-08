package dev.procam.remote

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import dev.procam.CameraViewModel
import dev.procam.camera.Aspect
import dev.procam.camera.CaptureMode
import dev.procam.camera.FlashMode
import dev.procam.camera.FocusMode
import dev.procam.camera.LensCaps
import dev.procam.camera.PhotoFormat
import dev.procam.camera.VideoPick
import dev.procam.camera.VideoRes
import dev.procam.camera.WbMode
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import kotlin.math.abs

/**
 * Glue between [CameraViewModel] and [RemoteServer]: runs the server while RealConnect is on and RealCam is in front,
 * turns the preview into JPEGs, publishes the camera state and applies the viewer's commands on the main thread.
 */
class RemoteHost(private val vm: CameraViewModel, private val server: RemoteServer) {
    private val main = Handler(Looper.getMainLooper())
    private val jpegExec = Executors.newSingleThreadExecutor { r -> Thread(r, "RealCam-remote-jpeg").apply { priority = Thread.NORM_PRIORITY - 1 } }
    private val jpegOut = ByteArrayOutputStream(256 * 1024)
    private var lastState = ""
    private var stateLoop: Runnable? = null

    // What the viewer asked for (RealConnect settings on the viewer): stream quality and whether it wants the shots.
    @Volatile private var jpegQ = 72
    @Volatile private var live = true
    /** "off", "preview" (a 2048 px copy) or "full" (the original JPEG). */
    @Volatile private var review = "off"

    /** Called with each preview frame the renderer hands over (GL thread). */
    fun onFrame(bmp: Bitmap) {
        if (!server.wantsFrame()) { vm.renderer.remoteBusy.set(false); return }
        try {
            jpegExec.execute {
                try {
                    jpegOut.reset()
                    bmp.compress(Bitmap.CompressFormat.JPEG, jpegQ, jpegOut)
                    server.sendFrame(jpegOut.toByteArray())
                } catch (_: Throwable) {
                } finally { vm.renderer.remoteBusy.set(false) }
            }
        } catch (_: Throwable) { vm.renderer.remoteBusy.set(false) }
    }

    fun start(code: String) {
        server.start(code, android.os.Build.MODEL ?: "RealCam")
    }

    fun stop() {
        stopStateLoop()
        vm.renderer.remoteEnabled = false
        server.stop()
    }

    /** A viewer came or went (network thread). */
    fun viewerChanged(connected: Boolean) = main.post {
        // every viewer starts from the defaults and sends its own settings right after connecting
        jpegQ = 72; live = true; review = "off"
        vm.renderer.remoteLong = 960; vm.renderer.remoteIntervalMs = 66L
        vm.renderer.remoteEnabled = connected
        lastState = ""
        if (connected) startStateLoop() else stopStateLoop()
    }

    private fun startStateLoop() {
        stopStateLoop()
        val r = object : Runnable {
            override fun run() {
                if (!server.hasViewer) return
                val s = try { state().toString() } catch (_: Throwable) { "" }
                if (s.isNotEmpty() && s != lastState) { lastState = s; server.sendState(s) }
                main.postDelayed(this, 150)
            }
        }
        stateLoop = r
        main.post(r)
    }

    private fun stopStateLoop() { stateLoop?.let { main.removeCallbacks(it) }; stateLoop = null }

    // ------------------------------------------------------------------ state

    /** Everything the viewer draws, as one JSON object (main thread). */
    fun state(): JSONObject = stateOf(vm)

    // ------------------------------------------------------------------ RealConnect gallery

    private var galleryItems: List<dev.procam.media.RealCamMedia.Item> = emptyList()

    /** The newest RealCam pictures as small JPEGs, one message each (newest first). */
    private fun sendGallery() = jpegExec.execute {
        val ctx = vm.getApplication<android.app.Application>()
        val items = dev.procam.media.RealCamMedia.list(ctx, 30)
        galleryItems = items
        if (items.isEmpty()) { server.sendThumb(JSONObject().put("n", 0).toString(), ByteArray(0)); return@execute }
        items.forEachIndexed { i, it -> sendPicture(ctx, it, i, items.size, 220, big = false) }
    }

    private fun sendPicture(ctx: android.content.Context, it: dev.procam.media.RealCamMedia.Item, i: Int, n: Int, px: Int, big: Boolean) {
        val bmp = try { ctx.contentResolver.loadThumbnail(it.uri, android.util.Size(px, px), null) } catch (_: Throwable) { null } ?: return
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, if (big) 85 else 70, out)
        val meta = JSONObject().put("id", it.uri.lastPathSegment ?: "$i").put("i", i).put("n", n).put("video", it.video)
            .put("name", it.name).put("taken", it.taken).put("big", big)
        server.sendThumb(meta.toString(), out.toByteArray())
    }

    private fun sendBig(id: String) = jpegExec.execute {
        val ctx = vm.getApplication<android.app.Application>()
        val i = galleryItems.indexOfFirst { it.uri.lastPathSegment == id }
        if (i >= 0) sendPicture(ctx, galleryItems[i], i, galleryItems.size, 1280, big = true)
    }

    // ------------------------------------------------------------------ shots for the viewer

    /** A photo was saved on this phone: send it to the viewer if it wants to review or keep it. */
    fun onShotSaved(uri: android.net.Uri) {
        val want = review
        if (want == "off" || !server.hasViewer) return
        jpegExec.execute {
            val ctx = vm.getApplication<android.app.Application>()
            val cr = ctx.contentResolver
            val name = try {
                cr.query(uri, arrayOf(android.provider.MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
            } catch (_: Throwable) { null } ?: "RealCam_${System.currentTimeMillis()}.jpg"
            var bytes: ByteArray? = null
            var full = false
            if (want == "full" && cr.getType(uri) == "image/jpeg") {
                bytes = try { cr.openInputStream(uri)?.use { s -> s.readBytes() } } catch (_: Throwable) { null }
                    ?.takeIf { it.size <= RemoteProto.MAX_FRAME - 4096 }
                full = bytes != null
            }
            if (bytes == null) {
                val bmp = try { cr.loadThumbnail(uri, android.util.Size(2048, 2048), null) } catch (_: Throwable) { null } ?: return@execute
                val out = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
                bytes = out.toByteArray()
            }
            val meta = JSONObject().put("name", name.substringBeforeLast('.') + ".jpg").put("taken", System.currentTimeMillis()).put("full", full)
            server.sendShot(meta.toString(), bytes)
        }
    }

    // ------------------------------------------------------------------ commands

    /** A command from the viewer (network thread) → applied on the main thread. */
    fun onCommand(c: JSONObject) = main.post { try { apply(c) } catch (_: Throwable) {} }

    private fun apply(c: JSONObject) {
        when (c.optString("c")) {
            "stream" -> {
                jpegQ = c.optInt("q", 72).coerceIn(40, 92)
                vm.renderer.remoteLong = c.optInt("long", 960).let { v -> listOf(640, 960, 1280).minByOrNull { abs(it - v) } ?: 960 }
                vm.renderer.remoteIntervalMs = 1000L / c.optInt("fps", 15).coerceIn(5, 30)
                live = c.optBoolean("live", true)
                vm.renderer.remoteEnabled = server.hasViewer && live
            }
            "review" -> c.optString("v").takeIf { it in listOf("off", "preview", "full") }?.let { review = it }
            "gallery" -> sendGallery()
            "photo" -> sendBig(c.optString("v"))
            else -> applyCommand(vm, c)
        }
    }

    fun release() { stop(); jpegExec.shutdownNow() }

    companion object {
    private fun arr(items: List<Pair<String, String>>) = JSONArray().apply { items.forEach { put(JSONArray().put(it.first).put(it.second)) } }

    /** Everything the viewer draws, as one JSON object (main thread). */
    fun stateOf(vm: CameraViewModel): JSONObject {
        val l = vm.lens
        val m = vm.manual
        val li = vm.liveInfo
        val mode = vm.mode
        val o = JSONObject()
        o.put("rot", vm.deviceOrientation.let { if (it < 0) 0 else ((it + 45) / 90 * 90) % 360 })
        o.put("mode", mode.name)
        o.put("modes", arr(vm.modes.filter { vm.modeAvailable(it) }.map { it.name to it.label }))
        o.put("video", mode.isVideo)
        o.put("rec", vm.recording)
        o.put("recMs", if (vm.recording) vm.recordedMs(System.currentTimeMillis()) else 0L)
        o.put("paused", vm.recordPaused)
        o.put("count", vm.countdown)
        o.put("busy", vm.processing > 0 || vm.nightProgress != null)
        o.put("msg", vm.message ?: "")
        o.put("tick", vm.shutterTick)
        o.put("switching", vm.switching)
        // lens + zoom
        o.put("front", l?.isFront == true)
        o.put("zoom", vm.currentRelativeZoom.toDouble())
        val lim = vm.zoomLimits()
        o.put("zmin", lim.start.toDouble()); o.put("zmax", lim.endInclusive.toDouble())
        o.put("stops", JSONArray().apply { vm.zoomStops().forEach { put(JSONArray().put(it.label).put(it.relative.toDouble())) } })
        o.put("mm", vm.mmOf(vm.currentRelativeZoom))
        // flash
        o.put("flash", m.flash.name)
        val flashes = if (mode.isVideo) listOf(FlashMode.OFF, FlashMode.TORCH)
            else if (l?.hasFlash != true) listOf(FlashMode.OFF, FlashMode.AUTO, FlashMode.ON) else FlashMode.entries
        o.put("flashes", arr(flashes.map { it.name to it.label }))
        // exposure
        o.put("pro", mode.isPro)
        val ev = l?.evRange
        o.put("evStep", (l?.evStep ?: 0f).toDouble()); o.put("evMin", ev?.lower ?: 0); o.put("evMax", ev?.upper ?: 0); o.put("ev", m.ev)
        o.put("manualOk", l?.manualSensor == true)
        o.put("isoAuto", m.isoAuto); o.put("iso", m.iso); o.put("isoLive", li.iso)
        l?.isoRange?.let { o.put("isoMin", it.lower); o.put("isoMax", it.upper) }
        o.put("shAuto", m.shutterAuto); o.put("sh", m.exposureNs); o.put("shLive", li.exposureNs)
        l?.exposureRange?.let { r ->
            val maxExp = if (mode.isVideo) 1_000_000_000L / (vm.activeSpec?.video?.fps ?: 30) else r.upper
            o.put("shMin", r.lower); o.put("shMax", maxExp)
        }
        o.put("lockSh", vm.exposureProgram == CaptureMode.PROGRAM || vm.exposureProgram == CaptureMode.APERTURE)
        o.put("wb", m.wb.name); o.put("kelvin", m.kelvin); o.put("kLive", li.kelvin)
        o.put("wbs", arr(WbMode.entries.map { it.name to it.label }))
        o.put("focus", m.focus.name); o.put("fd", m.focusDiopters.toDouble()); o.put("fdLive", li.focusDiopters.toDouble())
        o.put("fdMax", (l?.minFocusDiopters ?: 0f).toDouble()); o.put("fLock", vm.focusLocked)
        // photo
        val p = vm.effPhoto
        o.put("aspect", p.aspect.name)
        o.put("aspects", arr(Aspect.entries.map { it.name to it.label }))
        o.put("format", p.format.name)
        o.put("formats", arr(PhotoFormat.entries.filter { !it.raw || l?.raw == true }.map { it.name to it.label }))
        o.put("timer", p.timerSec)
        // video
        if (l != null) {
            val modes = vm.videoModes(l)
            val v = vm.video
            val res = VideoRes.of(v.width, v.height)
            o.put("vres", res?.name ?: "")
            o.put("vresList", arr(VideoPick.resolutions(modes) { it.size.width to it.size.height }.map { it.name to it.label }))
            val cur = modes.firstOrNull { it.size.width == v.width && it.size.height == v.height }
            o.put("vfps", v.fps)
            o.put("vfpsList", JSONArray().apply { (cur?.fps ?: listOf(v.fps)).sorted().forEach { put(it) } })
        }
        // filter
        o.put("filter", vm.filterId)
        o.put("filters", arr((dev.procam.filter.FilterPresets.all + vm.userPresets.map { it.asPreset() }).map { it.id to it.name }))
        // RealConnect shooting-info screen (DISP)
        o.put("glyph", vm.exposureProgram.glyph)
        o.put("modeLabel", mode.label)
        o.put("vprog", if (mode == CaptureMode.PRO_VIDEO && vm.assist.expertModes || mode == CaptureMode.SLR) vm.exposureProgram.name else "")
        o.put("vprogs", arr(when {
            mode == CaptureMode.PRO_VIDEO && vm.assist.expertModes -> dev.procam.VIDEO_PROGRAMS.filter { vm.videoProgramAvailable(it) }.map { it.name to it.glyph }
            mode == CaptureMode.SLR -> dev.procam.VIDEO_PROGRAMS.filter { vm.modeAvailable(it) }.map { it.name to it.glyph }
            else -> emptyList()
        }))
        o.put("lockAp", vm.exposureProgram == CaptureMode.PROGRAM || vm.exposureProgram == CaptureMode.SHUTTER || !mode.isPro)
        o.put("ap", m.aperture.toDouble()); o.put("apLive", li.aperture.toDouble())
        o.put("aps", JSONArray().apply { (l?.apertures?.sorted() ?: emptyList()).forEach { put(it.toDouble()) } })
        o.put("va", if (vm.usesVirtual) vm.virtualFHere.toDouble() else 0.0)
        o.put("wbLabel", if (m.wb == WbMode.MANUAL) "${m.kelvin}K" else m.wb.label)
        o.put("focusLabel", m.focus.label)
        o.put("fmt", vm.effPhoto.format.label)
        o.put("timer", vm.photo.timerSec)
        o.put("vinfo", vm.activeSpec?.video?.let { "${VideoRes.of(it.size.width, it.size.height)?.label ?: "${it.size.height}p"} ${it.fps}p" } ?: "")
        o.put("batt", battery(vm))
        o.put("lens", l?.longName ?: "")
        // readout line, as on the camera
        o.put("readout", listOfNotNull(
            if (li.iso > 0) "ISO ${li.iso}" else null,
            if (li.exposureNs > 0) LensCaps.fmtShutter(li.exposureNs) else null,
            if (li.aperture > 0f) "f/${li.aperture}" else null,
            "%+.1f EV".format((l?.evStep ?: 0f) * m.ev),
        ).joinToString("  "))
        return o
    }

    private fun battery(vm: CameraViewModel): Int = try {
        (vm.getApplication<android.app.Application>().getSystemService(android.content.Context.BATTERY_SERVICE) as android.os.BatteryManager)
            .getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)
    } catch (_: Throwable) { -1 }

    /** A RealConnect command that only changes the camera (also used by the SLR / 스냅샷 info screen on this phone). */
    fun applyCommand(vm: CameraViewModel, c: JSONObject) {
        val m = vm.manual
        val l = vm.lens
        when (c.optString("c")) {
            "shutter" -> vm.onShutterPressed()
            "pause" -> vm.togglePause()
            "vprog" -> CaptureMode.entries.firstOrNull { it.name == c.optString("v") }?.let { if (vm.mode == CaptureMode.SLR) vm.changeSlrProgram(it) else vm.changeVideoProgram(it) }
            "ap" -> if (vm.mode.isPro && l != null) {
                val f = c.optDouble("v", 0.0).toFloat()
                if (vm.usesVirtual) { if (f > 0f) vm.updateVirtualF(f) }
                else if (l.apertures.size > 1 && vm.exposureProgram != CaptureMode.PROGRAM && vm.exposureProgram != CaptureMode.SHUTTER)
                    vm.updateManual(m.copy(aperture = l.apertures.minByOrNull { abs(it - f) } ?: 0f))
            }
            "flip" -> if (!vm.recording) vm.flipCamera()
            "mode" -> CaptureMode.entries.firstOrNull { it.name == c.optString("v") }?.let { if (it in vm.modes) vm.changeMode(it) }
            "zoom" -> vm.zoomTo(c.optDouble("v", 1.0).toFloat(), settle = c.optBoolean("settle", true))
            "tap" -> vm.tapFocus(c.optDouble("x", .5).toFloat().coerceIn(0f, 1f), c.optDouble("y", .5).toFloat().coerceIn(0f, 1f))
            "lock" -> vm.lockFocus(c.optDouble("x", .5).toFloat().coerceIn(0f, 1f), c.optDouble("y", .5).toFloat().coerceIn(0f, 1f))
            "unlock" -> vm.clearFocusLock()
            "ev" -> l?.let { vm.updateManual(m.copy(ev = c.optInt("v").coerceIn(it.evRange.lower, it.evRange.upper))) }
            "flash" -> FlashMode.entries.firstOrNull { it.name == c.optString("v") }?.let { vm.updateManual(m.copy(flash = it)) }
            "filter" -> c.optString("v").takeIf { it.isNotEmpty() }?.let { id -> if (vm.presetById(id) != null) vm.selectFilter(id) }
            "iso" -> if (vm.mode.isPro && l?.manualSensor == true) {
                val r = l.isoRange ?: return
                val v = c.optInt("v")
                vm.updateManual(if (v <= 0) m.copy(isoAuto = true) else m.copy(isoAuto = false, iso = v.coerceIn(r.lower, r.upper)))
            }
            "sh" -> if (vm.mode.isPro && l?.manualSensor == true && vm.exposureProgram != CaptureMode.PROGRAM && vm.exposureProgram != CaptureMode.APERTURE) {
                val r = l.exposureRange ?: return
                val v = c.optLong("v")
                vm.updateManual(if (v <= 0) m.copy(shutterAuto = true) else m.copy(shutterAuto = false, exposureNs = v.coerceIn(r.lower, r.upper)))
            }
            "wb" -> if (vm.mode.isPro) WbMode.entries.firstOrNull { it.name == c.optString("v") }?.let { w ->
                val li = vm.liveInfo
                vm.updateManual(m.copy(wb = w, kelvin = if (w == WbMode.MANUAL && li.kelvin > 0 && m.wb == WbMode.AUTO) li.kelvin else m.kelvin))
            }
            "kelvin" -> if (vm.mode.isPro) vm.updateManual(m.copy(wb = WbMode.MANUAL, kelvin = (c.optInt("v") / 50 * 50).coerceIn(2000, 10000)))
            "focus" -> if (vm.mode.isPro) FocusMode.entries.firstOrNull { it.name == c.optString("v") }?.let { f ->
                vm.updateManual(m.copy(focus = f, focusDiopters = if (f == FocusMode.MANUAL) vm.liveInfo.focusDiopters else m.focusDiopters))
            }
            "fd" -> if (vm.mode.isPro && l != null && l.minFocusDiopters > 0f) {
                vm.updateManual(m.copy(focus = FocusMode.MANUAL, focusDiopters = c.optDouble("v").toFloat().coerceIn(0f, l.minFocusDiopters)))
            }
            "aspect" -> Aspect.entries.firstOrNull { it.name == c.optString("v") }?.let { if (!vm.recording) vm.updatePhoto(vm.photo.copy(aspect = it)) }
            "format" -> PhotoFormat.entries.firstOrNull { it.name == c.optString("v") }?.let { f ->
                if (!vm.recording && (!f.raw || l?.raw == true)) vm.updatePhoto(vm.photo.copy(format = f))
            }
            "timer" -> c.optInt("v").takeIf { it in listOf(0, 3, 5, 10) }?.let { vm.updatePhoto(vm.photo.copy(timerSec = it)) }
            "vres" -> if (l != null && !vm.recording) VideoRes.entries.firstOrNull { it.name == c.optString("v") }?.let { res ->
                val modes = vm.videoModes(l)
                val v = vm.video
                val aspect = VideoPick.aspectOf(v.width, v.height) ?: Aspect.R16_9
                val mo = VideoPick.pick(modes, res, aspect) { it.size.width to it.size.height } ?: return
                val fps = if (v.fps in mo.fps) v.fps else mo.fps.filter { it <= v.fps }.maxOrNull() ?: mo.fps.first()
                vm.updateVideo(v.copy(width = mo.size.width, height = mo.size.height, fps = fps))
            }
            "vfps" -> if (l != null && !vm.recording) {
                val v = vm.video
                val mo = vm.videoModes(l).firstOrNull { it.size.width == v.width && it.size.height == v.height } ?: return
                val f = c.optInt("v")
                if (f in mo.fps) vm.updateVideo(v.copy(fps = f))
            }
        }
    }

        /** Index of the stop closest to [v]. */
        fun nearest(stops: List<Long>, v: Long): Int = stops.indices.minByOrNull { abs(stops[it] - v) } ?: 0
    }
}
