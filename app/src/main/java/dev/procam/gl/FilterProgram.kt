package dev.procam.gl

import android.opengl.GLES11Ext
import android.opengl.GLES20
import dev.procam.filter.FilterParams
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/** Optional preview-only assist overlays drawn by the same shader pass. */
data class Overlays(
    val peaking: Float = 0f,   // edge threshold, 0 = off
    val zebra: Float = 0f,     // clip threshold (0..1), 0 = off
    val peakR: Float = 1f, val peakG: Float = 0.15f, val peakB: Float = 0.1f,
    val falseColor: Boolean = false,
    /** LUT strength (0 = off) and its strip texture ([dev.procam.filter.Lut.toTexture]); the renderer fills in the texture. */
    val lut: Float = 0f,
    val lutTex: Int = 0,
    val lutSize: Int = 0,
)

/**
 * 가상 조리개 for one draw. [mode] 0 = off; 1 = write the background blur (drawn into a small FBO); 2 = composite:
 * background from [bgTex] (made by a mode-1 pass), the subject from the source, blended by the mask in [maskTex].
 * [radius] is a fraction of the frame height, [aspect] the upright frame's width / height. [maskFlip] = the mask's
 * row 0 is the top of the picture while the output's v = 0 is the bottom (preview frames).
 */
data class BokehPass(
    val mode: Int = 0,
    val radius: Float = 0f,
    val taps: Int = 0,
    val aspect: Float = 1f,
    val maskTex: Int = 0,
    val maskFlip: Boolean = false,
    val bgTex: Int = 0,
) {
    companion object { val OFF = BokehPass() }
}

/**
 * The single colour pipeline used everywhere (preview, recording, photo).
 * [external] = true samples the camera's OES texture, false a regular 2D texture (photos).
 */
class FilterProgram(private val external: Boolean) {
    private val program: Int
    private val aPos: Int
    private val aTex: Int
    private val u = HashMap<String, Int>()

    init {
        val header = if (external) {
            "#extension GL_OES_EGL_image_external : require\nprecision highp float;\nuniform samplerExternalOES uTexture;\n"
        } else {
            "precision highp float;\nuniform sampler2D uTexture;\n"
        }
        program = link(VERTEX, header + FRAGMENT)
        aPos = GLES20.glGetAttribLocation(program, "aPos")
        aTex = GLES20.glGetAttribLocation(program, "aTex")
        for (n in UNIFORMS) u[n] = GLES20.glGetUniformLocation(program, n)
    }

    fun draw(
        texId: Int,
        texMatrix: FloatArray,
        mvp: FloatArray,
        params: FilterParams,
        intensity: Float,
        overlays: Overlays,
        texelW: Float,
        texelH: Float,
        outW: Int,
        outH: Int,
        timeSec: Float,
        bokeh: BokehPass = BokehPass.OFF,
    ) {
        GLES20.glUseProgram(program)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(if (external) GLES11Ext.GL_TEXTURE_EXTERNAL_OES else GLES20.GL_TEXTURE_2D, texId)
        GLES20.glUniform1i(u["uTexture"]!!, 0)
        GLES20.glUniformMatrix4fv(u["uMvp"]!!, 1, false, mvp, 0)
        GLES20.glUniformMatrix4fv(u["uTexM"]!!, 1, false, texMatrix, 0)
        val p = params
        val enabled = !p.isIdentity && intensity > 0.001f
        GLES20.glUniform1f(u["uEnabled"]!!, if (enabled) 1f else 0f)
        GLES20.glUniform1f(u["uExposure"]!!, p.exposure)
        GLES20.glUniform1f(u["uContrast"]!!, p.contrast)
        GLES20.glUniform1f(u["uHighlights"]!!, p.highlights)
        GLES20.glUniform1f(u["uShadows"]!!, p.shadows)
        GLES20.glUniform1f(u["uSaturation"]!!, p.saturation)
        GLES20.glUniform1f(u["uVibrance"]!!, p.vibrance)
        GLES20.glUniform1f(u["uTemp"]!!, p.temperature)
        GLES20.glUniform1f(u["uTint"]!!, p.tint)
        GLES20.glUniform1f(u["uFade"]!!, p.fade)
        GLES20.glUniform1f(u["uFilm"]!!, p.filmCurve)
        GLES20.glUniform1f(u["uGrain"]!!, p.grain)
        // Grain cells per image height: resolution independent so preview, video and photo look the same,
        // but never finer than ~1.2 output pixels (otherwise it aliases into flat noise).
        GLES20.glUniform1f(u["uGrainCells"]!!, minOf(900f / p.grainSize.coerceAtLeast(0.3f), outH / 1.2f))
        GLES20.glUniform1f(u["uGrainRough"]!!, p.grainRough)
        GLES20.glUniform1f(u["uGrainColor"]!!, p.grainColor)
        GLES20.glUniform1f(u["uHalation"]!!, if (enabled) p.halation else 0f)
        GLES20.glUniform1f(u["uShSat"]!!, p.shadowSat)
        GLES20.glUniform1f(u["uHiSat"]!!, p.highlightSat)
        GLES20.glUniformMatrix3fv(u["uMix"]!!, 1, false, floatArrayOf(
            p.mixR.r, p.mixG.r, p.mixB.r,
            p.mixR.g, p.mixG.g, p.mixB.g,
            p.mixR.b, p.mixG.b, p.mixB.b,
        ), 0)
        GLES20.glUniform1f(u["uVignette"]!!, p.vignette)
        GLES20.glUniform1f(u["uSharpen"]!!, if (enabled) p.sharpen * intensity else 0f)
        GLES20.glUniform1f(u["uSplit"]!!, p.split)
        GLES20.glUniform1f(u["uMono"]!!, p.mono)
        GLES20.glUniform1f(u["uKeep"]!!, p.keep)
        GLES20.glUniform1f(u["uKeepHue"]!!, ((p.keepHue % 360f) + 360f) % 360f / 360f)
        GLES20.glUniform1f(u["uKeepWidth"]!!, p.keepWidth / 360f)
        GLES20.glUniform3f(u["uShadowCol"]!!, p.shadowColor.r, p.shadowColor.g, p.shadowColor.b)
        GLES20.glUniform3f(u["uHighCol"]!!, p.highlightColor.r, p.highlightColor.g, p.highlightColor.b)
        val mixSum = (p.monoMix.r + p.monoMix.g + p.monoMix.b).coerceAtLeast(0.001f)
        GLES20.glUniform3f(u["uMonoMix"]!!, p.monoMix.r / mixSum, p.monoMix.g / mixSum, p.monoMix.b / mixSum)
        GLES20.glUniform1f(u["uIntensity"]!!, intensity)
        GLES20.glUniform1f(u["uTime"]!!, timeSec)
        GLES20.glUniform2f(u["uTexel"]!!, texelW, texelH)
        GLES20.glUniform2f(u["uResolution"]!!, outW.toFloat(), outH.toFloat())
        GLES20.glUniform1f(u["uPeaking"]!!, overlays.peaking)
        GLES20.glUniform1f(u["uZebra"]!!, overlays.zebra)
        GLES20.glUniform3f(u["uPeakCol"]!!, overlays.peakR, overlays.peakG, overlays.peakB)
        GLES20.glUniform1f(u["uFalse"]!!, if (overlays.falseColor) 1f else 0f)
        val lutOn = overlays.lut > 0f && overlays.lutTex != 0 && overlays.lutSize > 1
        GLES20.glUniform1f(u["uLut"]!!, if (lutOn) overlays.lut else 0f)
        GLES20.glUniform1f(u["uLutSize"]!!, overlays.lutSize.toFloat())
        GLES20.glUniform1f(u["uBokehMode"]!!, bokeh.mode.toFloat())
        GLES20.glUniform1f(u["uBokeh"]!!, bokeh.radius)
        GLES20.glUniform1f(u["uBokehTaps"]!!, bokeh.taps.coerceIn(1, 96).toFloat())
        GLES20.glUniform1f(u["uFrameAspect"]!!, bokeh.aspect.coerceAtLeast(0.01f))
        GLES20.glUniform1f(u["uMaskFlip"]!!, if (bokeh.maskFlip) 1f else 0f)
        // always point the 2D samplers at their own units, never at unit 0 (an OES texture lives there in preview)
        GLES20.glUniform1i(u["uMask"]!!, 1)
        GLES20.glUniform1i(u["uBg"]!!, 2)
        GLES20.glUniform1i(u["uLutTex"]!!, 3)
        if (lutOn) {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE3)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, overlays.lutTex)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        }
        if (bokeh.mode != 0) {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, bokeh.maskTex)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE2)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, bokeh.bgTex)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        }

        GLES20.glEnableVertexAttribArray(aPos)
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 0, QUAD_POS)
        GLES20.glEnableVertexAttribArray(aTex)
        GLES20.glVertexAttribPointer(aTex, 2, GLES20.GL_FLOAT, false, 0, QUAD_TEX)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(aPos)
        GLES20.glDisableVertexAttribArray(aTex)
    }

    fun release() = GLES20.glDeleteProgram(program)

    companion object {
        private val UNIFORMS = listOf(
            "uTexture", "uMvp", "uTexM", "uEnabled", "uExposure", "uContrast", "uHighlights", "uShadows",
            "uSaturation", "uVibrance", "uTemp", "uTint", "uFade", "uFilm", "uGrain", "uVignette", "uSharpen",
            "uSplit", "uMono", "uShadowCol", "uHighCol", "uMonoMix", "uIntensity", "uTime", "uTexel",
            "uResolution", "uPeaking", "uZebra", "uGrainCells", "uGrainRough", "uGrainColor", "uHalation",
            "uShSat", "uHiSat", "uMix", "uKeep", "uKeepHue", "uKeepWidth",
            "uBokehMode", "uBokeh", "uBokehTaps", "uFrameAspect", "uMaskFlip", "uMask", "uBg",
            "uPeakCol", "uFalse", "uLut", "uLutSize", "uLutTex",
        )

        private fun fb(vararg v: Float): FloatBuffer =
            ByteBuffer.allocateDirect(v.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(v); position(0) }

        private val QUAD_POS = fb(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
        private val QUAD_TEX = fb(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f)

        private const val VERTEX = """
uniform mat4 uMvp;
uniform mat4 uTexM;
attribute vec4 aPos;
attribute vec4 aTex;
varying vec2 vTex;
varying vec2 vUv;
void main() {
    gl_Position = uMvp * aPos;
    vTex = (uTexM * aTex).xy;
    vUv = aTex.xy;
}
"""

        private const val FRAGMENT = """
varying vec2 vTex;
varying vec2 vUv;
uniform float uEnabled;
uniform float uExposure;
uniform float uContrast;
uniform float uHighlights;
uniform float uShadows;
uniform float uSaturation;
uniform float uVibrance;
uniform float uTemp;
uniform float uTint;
uniform float uFade;
uniform float uFilm;
uniform float uGrain;
uniform float uVignette;
uniform float uSharpen;
uniform float uSplit;
uniform float uMono;
uniform float uKeep;
uniform float uKeepHue;
uniform float uKeepWidth;
uniform vec3 uShadowCol;
uniform vec3 uHighCol;
uniform vec3 uMonoMix;
uniform float uIntensity;
uniform float uTime;
uniform vec2 uTexel;
uniform vec2 uResolution;
uniform float uPeaking;
uniform float uZebra;
uniform float uGrainCells;
uniform float uGrainRough;
uniform float uGrainColor;
uniform float uHalation;
uniform float uShSat;
uniform float uHiSat;
uniform mat3 uMix;
uniform mat4 uTexM;
uniform float uBokehMode;
uniform float uBokeh;
uniform float uBokehTaps;
uniform float uFrameAspect;
uniform float uMaskFlip;
uniform sampler2D uMask;
uniform sampler2D uBg;
uniform vec3 uPeakCol;
uniform float uFalse;
uniform float uLut;
uniform float uLutSize;
uniform sampler2D uLutTex;

float luma(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }

// Sine-free hash (stable on mobile GPUs at large coordinates).
float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

// Smooth value noise in [-0.5, 0.5]: soft, round "silver halide clumps" instead of per-pixel static.
float vnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    float a = hash12(i);
    float b = hash12(i + vec2(1.0, 0.0));
    float c = hash12(i + vec2(0.0, 1.0));
    float d = hash12(i + vec2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y) - 0.5;
}

vec3 filmGrain(vec3 c) {
    vec2 gp = vec2(vUv.x * uResolution.x / uResolution.y, vUv.y) * uGrainCells;
    // New pattern every frame for video; photos use a fixed seed.
    vec2 seed = floor(vec2(fract(uTime * 7.31), fract(uTime * 3.17)) * 517.0);
    float g1 = vnoise(gp + seed);
    float g2 = vnoise(gp * 2.31 + seed.yx + 17.0);
    float g = mix(g1 * 1.25, g1 * 0.75 + g2 * 0.9, uGrainRough);
    vec3 n = vec3(g);
    if (uGrainColor > 0.0) {
        vec2 q = gp * 1.37 + seed;
        vec3 dye = vec3(vnoise(q + 41.0), vnoise(q + 83.0), vnoise(q + 127.0)) * 1.25;
        n = mix(n, dye, uGrainColor * 0.7);
    }
    // Grain is most visible in the mid-tones and shadows, nearly absent in clipped whites and deep blacks.
    float l = clamp(luma(c), 0.0, 1.0);
    float resp = pow(clamp(4.0 * l * (1.0 - l), 0.0, 1.0), 0.55) * (1.0 - 0.35 * l);
    return c + n * uGrain * 0.32 * resp;
}

// HSV of an sRGB colour (branch-free).
vec3 hsvOf(vec3 c) {
    vec4 K = vec4(0.0, -1.0 / 3.0, 2.0 / 3.0, -1.0);
    vec4 p = mix(vec4(c.bg, K.wz), vec4(c.gb, K.xy), step(c.b, c.g));
    vec4 q = mix(vec4(p.xyw, c.r), vec4(c.r, p.yzx), step(p.x, c.r));
    float d = q.x - min(q.w, q.y);
    return vec3(abs(q.z + (q.w - q.y) / (6.0 * d + 1.0e-10)), d / (q.x + 1.0e-10), q.x);
}

vec3 grade(vec3 c, float halo) {
    // Exposure + white-balance shift + channel mixer in (approximately) linear light.
    vec3 lin = pow(max(c, vec3(0.0)), vec3(2.2));
    lin *= exp2(uExposure);
    lin *= vec3(1.0 + uTemp * 0.18, 1.0 - uTint * 0.12, 1.0 - uTemp * 0.18);
    lin = max(uMix * lin, vec3(0.0));
    c = pow(lin, vec3(1.0 / 2.2));

    float l = luma(c);
    float sh = uShadows * 0.25 * (1.0 - smoothstep(0.0, 0.6, l));
    float hi = uHighlights * 0.25 * smoothstep(0.4, 1.0, l);
    c += vec3(sh + hi);

    c = (c - 0.5) * (1.0 + uContrast) + 0.5;
    c = clamp(c, 0.0, 1.0);
    c = mix(c, c * c * (3.0 - 2.0 * c), uFilm);

    l = luma(c);
    float sat = max(c.r, max(c.g, c.b)) - min(c.r, min(c.g, c.b));
    float zone = uShSat * (1.0 - smoothstep(0.0, 0.5, l)) + uHiSat * smoothstep(0.5, 1.0, l);
    c = mix(vec3(l), c, max(0.0, 1.0 + uSaturation + zone + uVibrance * (1.0 - sat)));
    c = clamp(c, 0.0, 1.0);

    // Colour point: pixels near the chosen hue (and actually coloured) stay, the rest turn grey. Soft edges both in
    // hue and in saturation so skin / reflections don't flicker between colour and grey.
    if (uKeep > 0.0) {
        vec3 h = hsvOf(c);
        float dh = abs(fract(h.x - uKeepHue + 0.5) - 0.5);
        float inHue = 1.0 - smoothstep(uKeepWidth, uKeepWidth + 0.045, dh);
        float colourful = smoothstep(0.10, 0.28, h.y) * smoothstep(0.04, 0.12, h.z);
        c = mix(c, vec3(dot(c, uMonoMix)), uKeep * (1.0 - inHue * colourful));
    }

    float m = dot(c, uMonoMix);
    c = mix(c, vec3(m), uMono);

    l = clamp(luma(c), 0.0, 1.0);
    c += (uShadowCol - 0.5) * (1.0 - l) * (1.0 - l) * uSplit;
    c += (uHighCol - 0.5) * l * l * uSplit;

    // Halation: highlights bleed a red-orange glow into their surroundings (screen blend).
    if (halo > 0.0) {
        vec3 h = vec3(1.0, 0.28, 0.08) * halo;
        c = 1.0 - (1.0 - clamp(c, 0.0, 1.0)) * (1.0 - h);
    }

    c = mix(c, c * 0.82 + 0.1, uFade);

    float r = length((vUv - 0.5) * 2.0) * 0.7071;
    c *= mix(1.0, 1.0 - smoothstep(0.35, 1.05, r) * 0.75, uVignette);

    if (uGrain > 0.0) c = filmGrain(c);
    return clamp(c, 0.0, 1.0);
}

// 가상 조리개 -------------------------------------------------------------
float maskAt(vec2 uv) { return texture2D(uMask, vec2(uv.x, mix(uv.y, 1.0 - uv.y, uMaskFlip))).r; }

// Disc blur of the background only (subject pixels get almost no weight, so it never bleeds a halo), in roughly
// linear light with bright points boosted so they turn into round bokeh discs. Golden-angle spiral of taps.
vec3 bokehBlur() {
    vec2 rad = vec2(uBokeh / uFrameAspect, uBokeh);
    float rot = hash12(gl_FragCoord.xy) * 0.6;
    vec3 acc = vec3(0.0);
    float wsum = 0.0;
    for (int i = 0; i < 96; i++) {
        if (float(i) >= uBokehTaps) break;
        float r = sqrt((float(i) + 0.5) / uBokehTaps);
        float a = float(i) * 2.3999632 + rot;
        vec2 uv = clamp(vUv + vec2(cos(a), sin(a)) * r * rad, 0.0, 1.0);
        vec3 s = texture2D(uTexture, (uTexM * vec4(uv, 0.0, 1.0)).xy).rgb;
        float w = 1.0 - maskAt(uv) * 0.97;
        w *= 1.0 + 5.0 * smoothstep(0.72, 1.0, luma(s));
        acc += s * s * w;
        wsum += w;
    }
    return sqrt(acc / max(wsum, 1.0e-4));
}

// 3D LUT as a strip of blue slices: two bilinear reads, mixed along blue.
vec3 lutAt(vec3 c) {
    float n = uLutSize;
    c = clamp(c, 0.0, 1.0) * (n - 1.0);
    float b0 = floor(c.b);
    float b1 = min(b0 + 1.0, n - 1.0);
    vec2 uv = vec2((c.r + 0.5) / (n * n), (c.g + 0.5) / n);
    return mix(texture2D(uLutTex, uv + vec2(b0 / n, 0.0)).rgb, texture2D(uLutTex, uv + vec2(b1 / n, 0.0)).rgb, c.b - b0);
}

// Bands of dev.procam.camera.FalseBand; everything between them stays grey.
vec3 falseColor(float l) {
    if (l < 0.03) return vec3(0.45, 0.10, 0.65);
    if (l < 0.12) return vec3(0.10, 0.30, 0.90);
    if (l >= 0.97) return vec3(1.0, 0.10, 0.10);
    if (l >= 0.90) return vec3(1.0, 0.88, 0.10);
    if (l >= 0.42 && l < 0.50) return vec3(0.20, 0.75, 0.30);
    if (l >= 0.58 && l < 0.66) return vec3(0.95, 0.60, 0.65);
    return vec3(l);
}

float haloAt(vec2 t) { return smoothstep(0.75, 0.98, luma(texture2D(uTexture, t).rgb)); }

void main() {
    if (uBokehMode > 0.5 && uBokehMode < 1.5) { gl_FragColor = vec4(bokehBlur(), 1.0); return; }
    vec3 orig = texture2D(uTexture, vTex).rgb;
    float fg = 1.0;
    vec3 bgc = orig;
    if (uBokehMode > 1.5) { fg = maskAt(vUv); bgc = texture2D(uBg, vUv).rgb; }
    vec3 src = mix(bgc, orig, fg);
    vec3 c = src;
    if (uSharpen > 0.0) {
        vec3 b = texture2D(uTexture, vTex + vec2(uTexel.x, 0.0)).rgb
               + texture2D(uTexture, vTex - vec2(uTexel.x, 0.0)).rgb
               + texture2D(uTexture, vTex + vec2(0.0, uTexel.y)).rgb
               + texture2D(uTexture, vTex - vec2(0.0, uTexel.y)).rgb;
        c = clamp(c + (orig - b * 0.25) * uSharpen * 1.5 * fg, 0.0, 1.0);
    }
    // LUT first (it turns a Log / flat signal into a normal picture), the look on top. Zebra and false colour read the signal.
    if (uLut > 0.0) { c = mix(c, lutAt(c), uLut); src = mix(src, lutAt(src), uLut); }
    vec3 sig = mix(bgc, orig, fg);
    if (uEnabled > 0.5) {
        float halo = 0.0;
        if (uHalation > 0.0) {
            // Three rings of 8 taps (inner glow + wide bleed); radius scales with the frame so preview == photo.
            vec2 rad = vec2(uResolution.y / uResolution.x, 1.0) * 0.012;
            float h = 0.0;
            for (int i = 0; i < 8; i++) {
                float a = float(i) * 0.7853982 + 0.39;
                vec2 o = vec2(cos(a), sin(a)) * rad;
                h += haloAt(vTex + o) + 0.7 * haloAt(vTex + o * 2.2) + 0.45 * haloAt(vTex + o * 4.0);
            }
            halo = clamp(h / 8.0, 0.0, 1.0) * uHalation * 1.1 * (1.0 - 0.5 * haloAt(vTex));
        }
        c = mix(src, grade(c, halo), uIntensity);
    }
    if (uFalse > 0.5) c = falseColor(luma(sig));
    if (uZebra > 0.0) {
        if (max(sig.r, max(sig.g, sig.b)) >= uZebra) {
            float s = mod(gl_FragCoord.x + gl_FragCoord.y + uTime * 40.0, 14.0);
            if (s < 7.0) c = vec3(0.05);
        }
    }
    if (uPeaking > 0.0) {
        float tl = luma(texture2D(uTexture, vTex + vec2(-uTexel.x,  uTexel.y)).rgb);
        float t  = luma(texture2D(uTexture, vTex + vec2(0.0,        uTexel.y)).rgb);
        float tr = luma(texture2D(uTexture, vTex + vec2( uTexel.x,  uTexel.y)).rgb);
        float le = luma(texture2D(uTexture, vTex + vec2(-uTexel.x, 0.0)).rgb);
        float ri = luma(texture2D(uTexture, vTex + vec2( uTexel.x, 0.0)).rgb);
        float bl = luma(texture2D(uTexture, vTex + vec2(-uTexel.x, -uTexel.y)).rgb);
        float bo = luma(texture2D(uTexture, vTex + vec2(0.0,       -uTexel.y)).rgb);
        float br = luma(texture2D(uTexture, vTex + vec2( uTexel.x, -uTexel.y)).rgb);
        float gx = -tl - 2.0 * le - bl + tr + 2.0 * ri + br;
        float gy = -tl - 2.0 * t - tr + bl + 2.0 * bo + br;
        if (sqrt(gx * gx + gy * gy) > uPeaking) c = uPeakCol;
    }
    gl_FragColor = vec4(c, 1.0);
}
"""

        private fun compile(type: Int, src: String): Int {
            val s = GLES20.glCreateShader(type)
            GLES20.glShaderSource(s, src)
            GLES20.glCompileShader(s)
            val ok = IntArray(1)
            GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
            if (ok[0] == 0) {
                val log = GLES20.glGetShaderInfoLog(s)
                GLES20.glDeleteShader(s)
                throw IllegalStateException("shader compile failed: $log")
            }
            return s
        }

        private fun link(vs: String, fs: String): Int {
            val p = GLES20.glCreateProgram()
            GLES20.glAttachShader(p, compile(GLES20.GL_VERTEX_SHADER, vs))
            GLES20.glAttachShader(p, compile(GLES20.GL_FRAGMENT_SHADER, fs))
            GLES20.glLinkProgram(p)
            val ok = IntArray(1)
            GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
            if (ok[0] == 0) throw IllegalStateException("program link failed: " + GLES20.glGetProgramInfoLog(p))
            return p
        }
    }
}
