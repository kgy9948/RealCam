package dev.procam.gl

import android.graphics.SurfaceTexture
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.Matrix
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import dev.procam.filter.FilterParams
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class Histogram(val r: IntArray, val g: IntArray, val b: IntArray, val luma: IntArray, val clippedPct: Float)

/**
 * GPU pipeline: camera -> SurfaceTexture (OES) -> filter shader -> {viewfinder, video encoder}.
 * Runs on its own thread; the camera never waits for the UI.
 */
class PreviewRenderer(private val callback: Callback) {

    interface Callback {
        fun onSurfaceTextureReady(st: SurfaceTexture)
        fun onHistogram(h: Histogram)
        /** A small upright grey image of the unfiltered preview, for QR detection. Return quickly. */
        fun onScanFrame(lum: ByteArray, w: Int, h: Int) {}
        /** A small upright colour frame for subject segmentation (가상 조리개). Clear [segBusy] when done with it. */
        fun onSegFrame(bmp: android.graphics.Bitmap) {}
        /** The filtered preview for RealConnect (upright, reused bitmap). Clear [remoteBusy] when done with it. */
        fun onRemoteFrame(bmp: android.graphics.Bitmap) {}
    }

    private val thread = HandlerThread("RealCam-GL").apply { start() }
    val handler = Handler(thread.looper)

    private var egl: EglCore? = null
    private var pbuffer: EGLSurface? = null
    private var program: FilterProgram? = null
    private var oesTex = 0
    private var surfaceTexture: SurfaceTexture? = null

    private var display: EGLSurface? = null
    private var displayW = 0
    private var displayH = 0

    private var encoder: EGLSurface? = null
    private var encW = 0
    private var encH = 0
    private var encRotation = 0f

    @Volatile private var bufW = 1920
    @Volatile private var bufH = 1080
    @Volatile private var sensorOrientation = 90

    @Volatile var params: FilterParams = FilterParams.IDENTITY
    @Volatile var intensity: Float = 1f
    @Volatile var overlays: Overlays = Overlays()
    /** If false, video frames are written without the filter (true "clean" recording). */
    @Volatile var filterInRecording: Boolean = true
    @Volatile var histogramEnabled: Boolean = true
    /** Bake the LUT into the recording (else it is only shown). */
    @Volatile var lutInRecording: Boolean = false
    private var lutTex = 0
    private var lutSize = 0
    @Volatile private var lutWanted: dev.procam.filter.Lut? = null
    private var lutUp: dev.procam.filter.Lut? = null
    /** Time-lapse: which frames the encoder gets (null = all); [encoderHold] = a paused time-lapse gets none. */
    private var lapse: dev.procam.camera.LapseGate? = null
    @Volatile var encoderHold: Boolean = false
    /** Hand a grey frame to [Callback.onScanFrame] every few frames (QR codes); [scanBusy] skips while one is decoded. */
    @Volatile var scanEnabled: Boolean = false
    val scanBusy = java.util.concurrent.atomic.AtomicBoolean(false)
    private var scanFbo = 0
    private var scanTex = 0
    private var scanW = 0
    private var scanH = 0
    private var scanBuf: ByteBuffer? = null

    /** 가상 조리개 blur radius (fraction of the frame height); 0 = off. Applied only once a mask has arrived. */
    @Volatile var bokehRadius: Float = 0f
    /** Hand colour frames to [Callback.onSegFrame] while the virtual aperture is on. */
    @Volatile var segEnabled: Boolean = false
    val segBusy = java.util.concurrent.atomic.AtomicBoolean(false)
    private var segFbo = 0
    private var segTex = 0
    private var segW = 0
    private var segH = 0
    private var segBuf: ByteBuffer? = null
    private var maskTex = 0
    private var maskValid = false
    private var bgFbo = 0
    private var bgTex = 0
    private var bgW = 0
    private var bgH = 0
    private val identM = FloatArray(16).also { Matrix.setIdentityM(it, 0) }

    /** RealConnect: hand the filtered preview to [Callback.onRemoteFrame] at most every [remoteIntervalMs]. */
    @Volatile var remoteEnabled: Boolean = false
    @Volatile var remoteIntervalMs: Long = 66L
    /** Long side of the RealConnect frames (RealConnect 화질). */
    @Volatile var remoteLong: Int = 960
    val remoteBusy = java.util.concurrent.atomic.AtomicBoolean(false)
    private var remoteFbo = 0
    private var remoteTex = 0
    private var remoteW = 0
    private var remoteH = 0
    private var remoteBuf: ByteBuffer? = null
    private var remoteBmp: android.graphics.Bitmap? = null
    private var remoteLast = 0L
    private val flipM = FloatArray(16).also { Matrix.setIdentityM(it, 0); Matrix.scaleM(it, 0, 1f, -1f, 1f) }

    private val pendingFrames = AtomicInteger(0)
    private val texMatrix = FloatArray(16)
    private val mvp = FloatArray(16)
    private var frameCount = 0L
    private val startNs = System.nanoTime()

    private var histFbo = 0
    private var histTex = 0
    private val histBuf: ByteBuffer = ByteBuffer.allocateDirect(HIST_W * HIST_H * 4).order(ByteOrder.nativeOrder())

    fun start() = handler.post {
        val e = EglCore()
        egl = e
        val pb = e.createPbuffer(1, 1)
        pbuffer = pb
        e.makeCurrent(pb)
        program = FilterProgram(external = true)
        val tex = IntArray(1)
        GLES20.glGenTextures(1, tex, 0)
        oesTex = tex[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTex)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        setupHistogramFbo()
        val st = SurfaceTexture(oesTex)
        // Coalesce frame callbacks: at 120/240 fps the GPU must never build up a backlog.
        st.setOnFrameAvailableListener { if (pendingFrames.getAndIncrement() == 0) handler.post { drawFrame() } }
        surfaceTexture = st
        callback.onSurfaceTextureReady(st)
    }

    /** Size of the camera buffers feeding the SurfaceTexture (sensor orientation, i.e. landscape). */
    fun setContentSize(w: Int, h: Int, sensorOrientation: Int) {
        bufW = w
        bufH = h
        this.sensorOrientation = sensorOrientation
    }

    fun setDisplaySurface(surface: Surface?, w: Int, h: Int) = runBlocking {
        val e = egl ?: return@runBlocking
        if (surface == null) {
            display?.let { e.makeCurrent(pbuffer!!); e.releaseSurface(it) }
            display = null
            return@runBlocking
        }
        if (display == null) {
            val s = e.createWindowSurface(surface)
            display = s
            e.makeCurrent(s)
            e.setSwapInterval(0)   // never block the camera/encoder path on display vsync
        }
        displayW = w
        displayH = h
    }

    /** Starts mirroring frames into a MediaCodec input surface. [rotationCcw] rotates the upright preview image. */
    fun attachEncoder(surface: Surface, w: Int, h: Int, rotationCcw: Float, lapse: dev.procam.camera.LapseGate? = null) = runBlocking {
        val e = egl ?: return@runBlocking
        encoder?.let { e.makeCurrent(pbuffer!!); e.releaseSurface(it) }
        encoder = e.createWindowSurface(surface)
        encW = w
        encH = h
        encRotation = rotationCcw
        this.lapse = lapse
        encoderHold = false
    }

    fun detachEncoder() = runBlocking {
        val e = egl ?: return@runBlocking
        encoder?.let { e.makeCurrent(pbuffer!!); e.releaseSurface(it) }
        encoder = null
    }

    /** The colour table for the video modes (null = none). */
    fun setLut(l: dev.procam.filter.Lut?) { lutWanted = l }

    /** Uploads the wanted table when it changed (GL thread, a surface is current). Also after the renderer was started anew. */
    private fun syncLut() {
        val l = lutWanted
        if (l === lutUp) return
        lutUp = l
        try {
            if (l == null) { lutSize = 0; return }
            if (lutTex == 0) { val t = IntArray(1); GLES20.glGenTextures(1, t, 0); lutTex = t[0] }
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTex)
            for (k in intArrayOf(GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_TEXTURE_MAG_FILTER)) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, k, GLES20.GL_LINEAR)
            for (k in intArrayOf(GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_TEXTURE_WRAP_T)) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, k, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1)
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGB, l.size * l.size, l.size, 0, GLES20.GL_RGB, GLES20.GL_UNSIGNED_BYTE,
                ByteBuffer.wrap(l.toTexture()))
            GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 4)
            lutSize = l.size
        } catch (_: Throwable) { lutSize = 0 }
    }

    fun release() {
        runBlocking {
            val e = egl ?: return@runBlocking
            e.makeCurrent(pbuffer!!)
            display?.let { e.releaseSurface(it) }
            encoder?.let { e.releaseSurface(it) }
            display = null
            encoder = null
            surfaceTexture?.release()
            surfaceTexture = null
            program?.release()
            freeScanFbo()
            freeBokeh()
            freeRemote()
            if (lutTex != 0) { GLES20.glDeleteTextures(1, intArrayOf(lutTex), 0); lutTex = 0; lutSize = 0; lutUp = null }
            if (histFbo != 0) {
                GLES20.glDeleteFramebuffers(1, intArrayOf(histFbo), 0)
                GLES20.glDeleteTextures(1, intArrayOf(histTex), 0)
            }
            GLES20.glDeleteTextures(1, intArrayOf(oesTex), 0)
            pbuffer?.let { e.releaseSurface(it) }
            e.release()
            egl = null
        }
        thread.quitSafely()
    }

    private fun runBlocking(block: () -> Unit) {
        if (Thread.currentThread() == thread) {
            block(); return
        }
        val latch = CountDownLatch(1)
        handler.post {
            try { block() } finally { latch.countDown() }
        }
        latch.await(2, TimeUnit.SECONDS)
    }

    private fun setupHistogramFbo() {
        val t = IntArray(1)
        GLES20.glGenTextures(1, t, 0)
        histTex = t[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, histTex)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, HIST_W, HIST_H, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        val f = IntArray(1)
        GLES20.glGenFramebuffers(1, f, 0)
        histFbo = f[0]
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, histFbo)
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, histTex, 0)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
    }

    private fun drawFrame() {
        val e = egl ?: return
        val st = surfaceTexture ?: return
        val prog = program ?: return
        val available = pendingFrames.getAndSet(0)
        try {
            e.makeCurrent(display ?: pbuffer!!)
            repeat(maxOf(1, available)) { st.updateTexImage() }
        } catch (t: Throwable) {
            return
        }
        syncLut()
        st.getTransformMatrix(texMatrix)
        val ts = st.timestamp
        frameCount++
        val time = (System.nanoTime() - startNs) / 1e9f
        val p = params
        val inten = intensity
        val rotated = sensorOrientation % 180 != 0
        val cw = if (rotated) bufH else bufW
        val ch = if (rotated) bufW else bufH
        val texelW = 1f / bufW
        val texelH = 1f / bufH

        val lutNow = if (lutSize > 0) overlays.lut else 0f
        val view = if (lutNow > 0f) overlays.copy(lutTex = lutTex, lutSize = lutSize) else if (overlays.lut > 0f) overlays.copy(lut = 0f) else overlays
        val bk = bokehPass(prog, cw, ch, texelW, texelH, time)
        display?.let { s ->
            try {
                e.makeCurrent(s)
                GLES20.glViewport(0, 0, displayW, displayH)
                GLES20.glClearColor(0f, 0f, 0f, 1f)
                GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
                val ca = cw.toFloat() / ch
                val va = displayW.toFloat() / displayH.coerceAtLeast(1)
                Matrix.setIdentityM(mvp, 0)
                if (ca > va) Matrix.scaleM(mvp, 0, 1f, va / ca, 1f) else Matrix.scaleM(mvp, 0, ca / va, 1f, 1f)
                prog.draw(oesTex, texMatrix, mvp, p, inten, view, texelW, texelH, displayW, displayH, time, bk)
                e.swap(s)
            } catch (_: Throwable) {
            }
        }

        encoder?.let { s ->
            // time-lapse: only one frame per interval, stamped with its place in the clip
            val gate = lapse
            val stamp = if (gate == null) ts else if (encoderHold) null else gate.take(ts)
            if (stamp != null) try {
                e.makeCurrent(s)
                GLES20.glViewport(0, 0, encW, encH)
                Matrix.setIdentityM(mvp, 0)
                Matrix.rotateM(mvp, 0, encRotation, 0f, 0f, 1f)
                val fp = if (filterInRecording) p else FilterParams.IDENTITY
                val baked = if (lutInRecording && lutNow > 0f) Overlays(lut = lutNow, lutTex = lutTex, lutSize = lutSize) else Overlays()
                prog.draw(oesTex, texMatrix, mvp, fp, inten, baked, texelW, texelH, encW, encH, time)
                e.setPresentationTime(s, stamp)
                e.swap(s)
            } catch (_: Throwable) {
            }
        }

        if (histogramEnabled && frameCount % 4 == 0L) computeHistogram(prog, p, inten, texelW, texelH, time)
        if (scanEnabled && frameCount % 10 == 5L && !scanBusy.get()) scanFrame(prog, cw, ch, texelW, texelH, time)
        if (segEnabled && frameCount % 5 == 2L && !segBusy.get()) segFrame(prog, cw, ch, texelW, texelH, time)
        if (remoteEnabled && !remoteBusy.get()) {
            val now = android.os.SystemClock.uptimeMillis()
            if (now - remoteLast >= remoteIntervalMs) { remoteLast = now; remoteFrame(prog, p, inten, view, cw, ch, texelW, texelH, time, bk) }
        }
    }

    // ------------------------------------------------------------------ RealConnect

    private fun freeRemote() {
        if (remoteFbo != 0) { GLES20.glDeleteFramebuffers(1, intArrayOf(remoteFbo), 0); GLES20.glDeleteTextures(1, intArrayOf(remoteTex), 0) }
        remoteFbo = 0; remoteTex = 0; remoteW = 0; remoteH = 0
    }

    private fun remoteFrame(prog: FilterProgram, p: FilterParams, inten: Float, view: Overlays, cw: Int, ch: Int, tw: Float, th: Float, time: Float, bk: BokehPass) {
        try {
            val e = egl ?: return
            e.makeCurrent(display ?: pbuffer!!)
            val long = maxOf(cw, ch).coerceAtLeast(1)
            val rl = remoteLong
            val w = (cw * rl / long) and 1.inv()
            val h = (ch * rl / long) and 1.inv()
            if (w <= 0 || h <= 0) return
            if (w != remoteW || h != remoteH || remoteFbo == 0) {
                freeRemote()
                val (f, t) = makeTarget(w, h); remoteFbo = f; remoteTex = t; remoteW = w; remoteH = h
                remoteBuf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
                remoteBmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
            }
            val buf = remoteBuf ?: return
            val bmp = remoteBmp ?: return
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, remoteFbo)
            GLES20.glViewport(0, 0, w, h)
            // Drawn upside down so the bottom-up GL rows come out top-down: a straight copy into the bitmap.
            prog.draw(oesTex, texMatrix, flipM, p, inten, view, tw, th, w, h, time, bk)
            buf.position(0)
            GLES20.glReadPixels(0, 0, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            buf.position(0)
            bmp.copyPixelsFromBuffer(buf)
            remoteBusy.set(true)
            callback.onRemoteFrame(bmp)
        } catch (_: Throwable) {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        }
    }

    // ------------------------------------------------------------------ 가상 조리개

    /** New subject mask from segmentation (row 0 = top of the upright frame); null = no subject, no blur. */
    fun setMask(m: dev.procam.camera.Mask?) = handler.post {
        val e = egl ?: return@post
        try {
            e.makeCurrent(display ?: pbuffer!!)
            if (m == null) { maskValid = false; return@post }
            if (maskTex == 0) {
                val t = IntArray(1); GLES20.glGenTextures(1, t, 0); maskTex = t[0]
            }
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, maskTex)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1)
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE, m.w, m.h, 0, GLES20.GL_LUMINANCE,
                GLES20.GL_UNSIGNED_BYTE, ByteBuffer.wrap(m.data))
            GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 4)
            maskValid = true
        } catch (_: Throwable) {
            maskValid = false
        }
    }

    private fun freeBokeh() {
        if (segFbo != 0) { GLES20.glDeleteFramebuffers(1, intArrayOf(segFbo), 0); GLES20.glDeleteTextures(1, intArrayOf(segTex), 0) }
        if (bgFbo != 0) { GLES20.glDeleteFramebuffers(1, intArrayOf(bgFbo), 0); GLES20.glDeleteTextures(1, intArrayOf(bgTex), 0) }
        if (maskTex != 0) GLES20.glDeleteTextures(1, intArrayOf(maskTex), 0)
        segFbo = 0; segTex = 0; bgFbo = 0; bgTex = 0; maskTex = 0; maskValid = false
    }

    private fun makeTarget(w: Int, h: Int): Pair<Int, Int> {
        val t = IntArray(1); GLES20.glGenTextures(1, t, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t[0])
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        val f = IntArray(1); GLES20.glGenFramebuffers(1, f, 0)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, f[0])
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, t[0], 0)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        return f[0] to t[0]
    }

    /**
     * Renders the blurred background into a small texture (cheap and smooth) and returns the composite pass for the
     * viewfinder, or [BokehPass.OFF]. The recording never gets the blur (가상 조리개 is a photo feature).
     */
    private fun bokehPass(prog: FilterProgram, cw: Int, ch: Int, tw: Float, th: Float, time: Float): BokehPass {
        val r = bokehRadius
        if (r <= 0f || !maskValid || maskTex == 0) return BokehPass.OFF
        return try {
            val long = maxOf(cw, ch).coerceAtLeast(1)
            val w = (cw * BG_LONG / long).coerceAtLeast(8)
            val h = (ch * BG_LONG / long).coerceAtLeast(8)
            if (w != bgW || h != bgH || bgFbo == 0) {
                if (bgFbo != 0) { GLES20.glDeleteFramebuffers(1, intArrayOf(bgFbo), 0); GLES20.glDeleteTextures(1, intArrayOf(bgTex), 0) }
                val (f, t) = makeTarget(w, h); bgFbo = f; bgTex = t; bgW = w; bgH = h
            }
            val aspect = cw.toFloat() / ch.coerceAtLeast(1)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, bgFbo)
            GLES20.glViewport(0, 0, w, h)
            prog.draw(oesTex, texMatrix, identM, FilterParams.IDENTITY, 0f, Overlays(), tw, th, w, h, time,
                BokehPass(mode = 1, radius = r, taps = 40, aspect = aspect, maskTex = maskTex, maskFlip = true))
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            BokehPass(mode = 2, radius = r, taps = 0, aspect = aspect, maskTex = maskTex, maskFlip = true, bgTex = bgTex)
        } catch (_: Throwable) {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            BokehPass.OFF
        }
    }

    private fun segFrame(prog: FilterProgram, cw: Int, ch: Int, tw: Float, th: Float, time: Float) {
        try {
            val e = egl ?: return
            e.makeCurrent(display ?: pbuffer!!)
            val long = maxOf(cw, ch).coerceAtLeast(1)
            val w = (cw * SEG_LONG / long) and 3.inv()
            val h = (ch * SEG_LONG / long) and 3.inv()
            if (w <= 0 || h <= 0) return
            if (w != segW || h != segH || segFbo == 0) {
                if (segFbo != 0) { GLES20.glDeleteFramebuffers(1, intArrayOf(segFbo), 0); GLES20.glDeleteTextures(1, intArrayOf(segTex), 0) }
                val (f, t) = makeTarget(w, h); segFbo = f; segTex = t; segW = w; segH = h
                segBuf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
            }
            val buf = segBuf ?: return
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, segFbo)
            GLES20.glViewport(0, 0, w, h)
            prog.draw(oesTex, texMatrix, identM, FilterParams.IDENTITY, 0f, Overlays(), tw, th, w, h, time)
            buf.position(0)
            GLES20.glReadPixels(0, 0, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            // GL rows run bottom-up: flip into an upright ARGB bitmap
            val px = IntArray(w * h)
            for (y in 0 until h) {
                val src = (h - 1 - y) * w * 4
                val dst = y * w
                for (x in 0 until w) {
                    val i = src + x * 4
                    px[dst + x] = (0xFF shl 24) or ((buf.get(i).toInt() and 0xFF) shl 16) or
                        ((buf.get(i + 1).toInt() and 0xFF) shl 8) or (buf.get(i + 2).toInt() and 0xFF)
                }
            }
            segBusy.set(true)
            callback.onSegFrame(android.graphics.Bitmap.createBitmap(px, w, h, android.graphics.Bitmap.Config.ARGB_8888))
        } catch (_: Throwable) {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        }
    }

    private fun freeScanFbo() {
        if (scanFbo != 0) {
            GLES20.glDeleteFramebuffers(1, intArrayOf(scanFbo), 0)
            GLES20.glDeleteTextures(1, intArrayOf(scanTex), 0)
            scanFbo = 0; scanTex = 0
        }
    }

    private fun scanFrame(prog: FilterProgram, cw: Int, ch: Int, tw: Float, th: Float, time: Float) {
        try {
            val e = egl ?: return
            e.makeCurrent(display ?: pbuffer!!)
            // Upright image, long side SCAN_LONG px, same aspect as the camera frame (QR modules stay square).
            val long = maxOf(cw, ch).coerceAtLeast(1)
            val w = (cw * SCAN_LONG / long) and 3.inv()
            val h = (ch * SCAN_LONG / long) and 3.inv()
            if (w <= 0 || h <= 0) return
            if (w != scanW || h != scanH || scanFbo == 0) {
                freeScanFbo()
                val t = IntArray(1); GLES20.glGenTextures(1, t, 0); scanTex = t[0]
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, scanTex)
                GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
                val f = IntArray(1); GLES20.glGenFramebuffers(1, f, 0); scanFbo = f[0]
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, scanFbo)
                GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, scanTex, 0)
                scanW = w; scanH = h
                scanBuf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
            }
            val buf = scanBuf ?: return
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, scanFbo)
            GLES20.glViewport(0, 0, w, h)
            Matrix.setIdentityM(mvp, 0)
            prog.draw(oesTex, texMatrix, mvp, FilterParams.IDENTITY, 0f, Overlays(), tw, th, w, h, time)
            buf.position(0)
            GLES20.glReadPixels(0, 0, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            // GL rows run bottom-up: flip while converting to luma, or the code would be mirrored.
            val lum = ByteArray(w * h)
            for (y in 0 until h) {
                val src = (h - 1 - y) * w * 4
                val dst = y * w
                for (x in 0 until w) {
                    val i = src + x * 4
                    val r = buf.get(i).toInt() and 0xFF
                    val g = buf.get(i + 1).toInt() and 0xFF
                    val b = buf.get(i + 2).toInt() and 0xFF
                    lum[dst + x] = ((r * 77 + g * 150 + b * 29) shr 8).toByte()
                }
            }
            scanBusy.set(true)
            callback.onScanFrame(lum, w, h)
        } catch (_: Throwable) {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        }
    }

    private fun computeHistogram(prog: FilterProgram, p: FilterParams, inten: Float, tw: Float, th: Float, time: Float) {
        try {
            val e = egl ?: return
            e.makeCurrent(display ?: pbuffer!!)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, histFbo)
            GLES20.glViewport(0, 0, HIST_W, HIST_H)
            Matrix.setIdentityM(mvp, 0)
            prog.draw(oesTex, texMatrix, mvp, p.copy(grain = 0f), inten, Overlays(), tw, th, HIST_W, HIST_H, time)
            histBuf.position(0)
            GLES20.glReadPixels(0, 0, HIST_W, HIST_H, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, histBuf)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            val r = IntArray(BINS); val g = IntArray(BINS); val b = IntArray(BINS); val l = IntArray(BINS)
            var clipped = 0
            val n = HIST_W * HIST_H
            for (i in 0 until n) {
                val rv = histBuf.get(i * 4).toInt() and 0xFF
                val gv = histBuf.get(i * 4 + 1).toInt() and 0xFF
                val bv = histBuf.get(i * 4 + 2).toInt() and 0xFF
                val lv = (rv * 54 + gv * 183 + bv * 19) shr 8
                r[rv * BINS / 256]++; g[gv * BINS / 256]++; b[bv * BINS / 256]++; l[lv * BINS / 256]++
                if (rv >= 254 || gv >= 254 || bv >= 254) clipped++
            }
            callback.onHistogram(Histogram(r, g, b, l, clipped * 100f / n))
        } catch (_: Throwable) {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        }
    }

    companion object {
        private const val HIST_W = 128
        private const val HIST_H = 96
        private const val SCAN_LONG = 800
        private const val SEG_LONG = 384
        private const val BG_LONG = 540
        const val BINS = 64
    }
}
