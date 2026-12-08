package dev.procam.gl

import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLUtils
import android.opengl.Matrix
import dev.procam.filter.FilterParams
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Applies exactly the same shader as the viewfinder to a full-resolution still,
 * using an off-screen EGL context. Returns null if the image is too large for the GPU.
 */
object PhotoFilterProcessor {

    @Synchronized
    /**
     * [mask] (same orientation as [src], row 0 = top) + [bokehRadius] > 0 add the 가상 조리개: the background is blurred
     * at a reduced size (smooth discs, cheap) and composited with the sharp subject at full resolution.
     */
    fun apply(src: Bitmap, params: FilterParams, intensity: Float, mask: dev.procam.camera.Mask? = null, bokehRadius: Float = 0f): Bitmap? {
        val w = src.width
        val h = src.height
        val egl = EglCore(recordable = false)
        val pb = egl.createPbuffer(1, 1)
        try {
            egl.makeCurrent(pb)
            val maxTex = IntArray(1)
            GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, maxTex, 0)
            if (w > maxTex[0] || h > maxTex[0]) return null

            val tex = IntArray(2)
            GLES20.glGenTextures(2, tex, 0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[0])
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, src, 0)

            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[1])
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
            val fbo = IntArray(1)
            GLES20.glGenFramebuffers(1, fbo, 0)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo[0])
            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, tex[1], 0)
            if (GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) != GLES20.GL_FRAMEBUFFER_COMPLETE) return null

            val program = FilterProgram(external = false)
            val ident = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
            var bk = BokehPass.OFF
            val extra = IntArray(3)   // mask texture, background texture, background FBO
            if (mask != null && bokehRadius > 0f) {
                GLES20.glGenTextures(2, extra, 0)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, extra[0])
                linear()
                GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1)
                GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE, mask.w, mask.h, 0, GLES20.GL_LUMINANCE,
                    GLES20.GL_UNSIGNED_BYTE, ByteBuffer.wrap(mask.data))
                GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 4)
                val long = maxOf(w, h)
                val bw = (w * BG_LONG / long).coerceIn(8, w)
                val bh = (h * BG_LONG / long).coerceIn(8, h)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, extra[1])
                linear()
                GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, bw, bh, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
                val bf = IntArray(1)
                GLES20.glGenFramebuffers(1, bf, 0)
                extra[2] = bf[0]
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, bf[0])
                GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, extra[1], 0)
                // the source photo is sampled with bilinear filtering for the blur pass
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[0])
                linear()
                GLES20.glViewport(0, 0, bw, bh)
                val aspect = w.toFloat() / h
                program.draw(tex[0], ident, ident, FilterParams.IDENTITY, 0f, Overlays(), 1f / w, 1f / h, bw, bh, 0.37f,
                    BokehPass(mode = 1, radius = bokehRadius, taps = 96, aspect = aspect, maskTex = extra[0]))
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[0])
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo[0])
                bk = BokehPass(mode = 2, radius = bokehRadius, aspect = aspect, maskTex = extra[0], bgTex = extra[1])
            }
            GLES20.glViewport(0, 0, w, h)
            program.draw(tex[0], ident, ident, params, intensity, Overlays(), 1f / w, 1f / h, w, h, 0.37f, bk)
            GLES20.glFinish()
            if (extra[2] != 0) GLES20.glDeleteFramebuffers(1, intArrayOf(extra[2]), 0)
            if (extra[0] != 0) GLES20.glDeleteTextures(2, extra, 0)

            val buf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
            GLES20.glReadPixels(0, 0, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
            buf.rewind()
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            out.copyPixelsFromBuffer(buf)

            program.release()
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            GLES20.glDeleteFramebuffers(1, fbo, 0)
            GLES20.glDeleteTextures(2, tex, 0)
            return out
        } catch (t: Throwable) {
            return null
        } finally {
            egl.releaseSurface(pb)
            egl.release()
        }
    }

    private fun linear() {
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
    }

    /** Long side of the background-blur buffer for photos. */
    private const val BG_LONG = 1280
}
