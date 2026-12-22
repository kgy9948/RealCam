package dev.procam.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.OrientationEventListener
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.procam.gl.Histogram
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sqrt

class Motion {
    var orientation by mutableIntStateOf(0)      // 0/90/180/270 (OrientationEventListener convention)
    var roll by mutableFloatStateOf(0f)          // degrees, clockwise device tilt
    var flat by mutableIntStateOf(0)
    /** Forward / back tilt in degrees: 0 = phone upright, +90 = lying face up (camera looking down). */
    var pitch by mutableFloatStateOf(0f)
    /** Gravity across the screen when the phone is near flat (m/s²), for the top-down level. */
    var gx by mutableFloatStateOf(0f)
    var gy by mutableFloatStateOf(0f)
    var gz by mutableFloatStateOf(9.8f)
}

/** Level geometry from the accelerometer (unit tested). */
object LevelMath {
    /** Forward/back tilt: 0 when the screen is vertical, +90 when it faces the sky (camera pointing at the ground). */
    fun pitch(x: Float, y: Float, z: Float): Float =
        Math.toDegrees(atan2(z.toDouble(), sqrt((x * x + y * y).toDouble()))).toFloat()

    /** Tilt away from straight down / up in degrees, for the top-down crosshair. */
    fun offFlat(x: Float, y: Float, z: Float): Float =
        Math.toDegrees(atan2(sqrt((x * x + y * y).toDouble()), abs(z).toDouble())).toFloat()
}

/** Tracks device orientation (for icon rotation / file orientation) and roll (for the level). */
@Composable
fun rememberMotion(onOrientation: (Int) -> Unit): Motion {
    val ctx = LocalContext.current
    val motion = remember { Motion() }
    DisposableEffect(Unit) {
        // SENSOR_DELAY_GAME (~20 ms) instead of the default ~200 ms: the turn starts as soon as the phone crosses over
        val oel = object : OrientationEventListener(ctx, SensorManager.SENSOR_DELAY_GAME) {
            var armed = false
            override fun onOrientationChanged(o: Int) {
                if (o == ORIENTATION_UNKNOWN) return
                val cur = motion.orientation
                var diff = abs(o - cur)
                if (diff > 180) diff = 360 - diff
                // on the way over: let the rotating panels take their picture now, so the turn need not wait for it
                if (diff > 30 && !armed) { armed = true; FrameTurn.prepare() } else if (diff < 25) armed = false
                if (diff > 50) {   // hysteresis
                    val snapped = ((o + 45) / 90 * 90) % 360
                    motion.orientation = snapped
                    onOrientation(snapped)
                }
            }
        }
        oel.enable()
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val acc = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var fx = 0f
        var fy = 9.8f
        var fz = 0f
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                fx = fx * 0.8f + e.values[0] * 0.2f
                fy = fy * 0.8f + e.values[1] * 0.2f
                fz = fz * 0.8f + e.values[2] * 0.2f
                motion.flat = if (sqrt(fx * fx + fy * fy) < 3f) 1 else 0
                motion.pitch = LevelMath.pitch(fx, fy, fz)
                motion.gx = fx
                motion.gy = fy
                motion.gz = fz
                motion.roll = Math.toDegrees(atan2(-fx.toDouble(), fy.toDouble())).toFloat()
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        acc?.let { sm.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
        onDispose {
            oel.disable()
            sm.unregisterListener(listener)
        }
    }
    return motion
}

/** Smoothly animated rotation for UI icons so they stay upright like the stock camera. */
@Composable
fun animatedIconRotation(orientation: Int): State<Float> {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(orientation) {
        val target = -orientation.toFloat()
        var t = target
        while (t - anim.value > 180f) t -= 360f
        while (anim.value - t > 180f) t += 360f
        anim.animateTo(t, tween(360, easing = androidx.compose.animation.core.CubicBezierEasing(0.3f, 0f, 0.1f, 1f)))
    }
    return anim.asState()
}

@Composable
fun GridOverlay(modifier: Modifier = Modifier, type: dev.procam.camera.GridType = dev.procam.camera.GridType.THIRDS) {
    Canvas(modifier.fillMaxSize()) {
        val c = Color.White.copy(alpha = 0.35f)
        val at = when (type) {
            dev.procam.camera.GridType.THIRDS -> listOf(1 / 3f, 2 / 3f)
            dev.procam.camera.GridType.GOLDEN -> listOf(0.382f, 0.618f)
            dev.procam.camera.GridType.QUARTERS -> listOf(0.25f, 0.5f, 0.75f)
            dev.procam.camera.GridType.CROSS -> listOf(0.5f)
            dev.procam.camera.GridType.DIAGONAL -> {
                drawLine(c, Offset.Zero, Offset(size.width, size.height), 1.5f)
                drawLine(c, Offset(size.width, 0f), Offset(0f, size.height), 1.5f)
                emptyList()
            }
        }
        for (k in at) {
            drawLine(c, Offset(size.width * k, 0f), Offset(size.width * k, size.height), 1.5f)
            drawLine(c, Offset(0f, size.height * k), Offset(size.width, size.height * k), 1.5f)
        }
    }
}

/**
 * 화면비 가이드: a [ratio] (width / height of the picture as the phone is held) frame centred in the picture, the rest
 * dimmed. The box is the natural (portrait) frame, so a phone held sideways turns the ratio round. The file is not cropped.
 */
@Composable
fun FrameGuideOverlay(ratio: Float, landscape: Boolean, modifier: Modifier = Modifier) {
    if (ratio <= 0f) return
    Canvas(modifier.fillMaxSize()) {
        val r = if (landscape) 1f / ratio else ratio
        var w = size.width
        var h = w / r
        if (h > size.height) { h = size.height; w = h * r }
        val left = (size.width - w) / 2f
        val top = (size.height - h) / 2f
        val dim = Color.Black.copy(alpha = 0.45f)
        drawRect(dim, Offset.Zero, androidx.compose.ui.geometry.Size(size.width, top))
        drawRect(dim, Offset(0f, top + h), androidx.compose.ui.geometry.Size(size.width, size.height - top - h))
        drawRect(dim, Offset(0f, top), androidx.compose.ui.geometry.Size(left, h))
        drawRect(dim, Offset(left + w, top), androidx.compose.ui.geometry.Size(size.width - left - w, h))
        drawRect(Color.White.copy(alpha = 0.85f), Offset(left, top), androidx.compose.ui.geometry.Size(w, h), style = Stroke(1.5.dp.toPx()))
    }
}

@Composable
fun LevelOverlay(motion: Motion, modifier: Modifier = Modifier, pitchLevel: Boolean = true) {
    if (abs(motion.pitch) > 60f) {
        if (pitchLevel) TopDownLevel(motion, modifier)
        return
    }
    if (motion.flat == 1) return
    val roll = motion.roll                              // clockwise device tilt, -180..180
    val nearest = (roll / 90f).roundToInt() * 90f       // 0 = portrait, ±90 = landscape, ±180 = upside down
    val dev = roll - nearest
    if (abs(dev) > 25f) return
    val level = abs(dev) < 0.8f
    Canvas(modifier.fillMaxSize()) {
        val cx = size.width / 2
        val cy = size.height / 2
        val len = size.minDimension * 0.2f
        val gap = len * 0.12f
        val color = if (level) Color(0xFF7CD992) else Color.White.copy(alpha = 0.9f)
        // Everything is drawn in the frame of the way the phone is being held,
        // so the reference marks are horizontal in landscape too.
        rotate(-nearest, Offset(cx, cy)) {
            val ref = Color.White.copy(alpha = if (level) 0f else 0.45f)
            drawLine(ref, Offset(cx - len * 1.3f, cy), Offset(cx - len - gap, cy), 2.5f)
            drawLine(ref, Offset(cx + len + gap, cy), Offset(cx + len * 1.3f, cy), 2.5f)
            rotate(-dev, Offset(cx, cy)) {
                drawLine(color, Offset(cx - len, cy), Offset(cx + len, cy), if (level) 4f else 2.5f)
                if (level) {
                    drawLine(color, Offset(cx - len * 1.3f, cy), Offset(cx - len - gap, cy), 4f)
                    drawLine(color, Offset(cx + len + gap, cy), Offset(cx + len * 1.3f, cy), 4f)
                }
            }
            if (pitchLevel) {
                // Vertical level: forward / back tilt (keeps buildings' verticals parallel). A dot on a short track to
                // the right of the horizon line; centred and green when the phone is upright.
                val p = motion.pitch.coerceIn(-20f, 20f)
                val upright = abs(motion.pitch) < 1f
                val tx = cx + len * 1.3f + 18.dp.toPx()
                val half = len * 0.45f
                val trackC = Color.White.copy(alpha = 0.45f)
                drawLine(trackC, Offset(tx, cy - half), Offset(tx, cy + half), 2f)
                drawLine(trackC, Offset(tx - 6.dp.toPx(), cy), Offset(tx + 6.dp.toPx(), cy), 2f)
                val dot = if (upright) Color(0xFF7CD992) else Color.White.copy(alpha = 0.95f)
                drawCircle(dot, if (upright) 5.dp.toPx() else 4.dp.toPx(), Offset(tx, cy - p / 20f * half))
            }
        }
    }
}

/**
 * Shooting straight down (flat lay) or straight up: a fixed cross in the middle and a moving cross that shows the
 * tilt; they merge and turn yellow when the camera points exactly down (like the iPhone level).
 */
@Composable
private fun TopDownLevel(motion: Motion, modifier: Modifier) {
    val off = LevelMath.offFlat(motion.gx, motion.gy, motion.gz)
    if (off > 25f) return
    val aligned = off < 1f
    Canvas(modifier.fillMaxSize()) {
        val cx = size.width / 2
        val cy = size.height / 2
        val arm = 16.dp.toPx()
        val k = 6.dp.toPx()            // px per m/s²: about 1° ≈ 1 dp
        val mx = cx - motion.gx * k
        val my = cy + motion.gy * k
        val fixed = if (aligned) Color(0xFFFFD54F) else Color.White.copy(alpha = 0.6f)
        drawLine(fixed, Offset(cx - arm, cy), Offset(cx + arm, cy), 2.5f)
        drawLine(fixed, Offset(cx, cy - arm), Offset(cx, cy + arm), 2.5f)
        if (!aligned) {
            val c = Color.White
            drawLine(c, Offset(mx - arm, my), Offset(mx + arm, my), 3f)
            drawLine(c, Offset(mx, my - arm), Offset(mx, my + arm), 3f)
        } else {
            drawCircle(fixed, arm * 1.4f, Offset(cx, cy), style = Stroke(2.5f))
        }
    }
}

@Composable
fun HistogramView(h: Histogram?, modifier: Modifier = Modifier) {
    if (h == null) return
    Box(modifier.size(132.dp, 64.dp).clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.45f))) {
        Canvas(Modifier.fillMaxSize()) {
            val n = h.luma.size
            val max = (h.luma.maxOrNull() ?: 1).coerceAtLeast(1).toFloat()
            val dx = size.width / (n - 1)
            fun path(arr: IntArray, closed: Boolean): Path = Path().apply {
                moveTo(0f, size.height)
                for (i in 0 until n) {
                    val v = (arr[i] / max).coerceAtMost(1f)
                    lineTo(i * dx, size.height - v * size.height)
                }
                if (closed) { lineTo(size.width, size.height); close() }
            }
            drawPath(path(h.luma, true), Color.White.copy(alpha = 0.45f))
            drawPath(path(h.r, false), Color(0xFFFF5252), style = Stroke(1.5f))
            drawPath(path(h.g, false), Color(0xFF69F0AE), style = Stroke(1.5f))
            drawPath(path(h.b, false), Color(0xFF448AFF), style = Stroke(1.5f))
            if (h.clippedPct > 0.5f) drawRect(Color(0xFFFF1744), Offset(size.width - 6f, 0f), androidx.compose.ui.geometry.Size(6f, size.height))
        }
    }
}

@Composable
fun FocusRing(x: Float, y: Float, locked: Boolean, key: Int) {
    val scale = remember { Animatable(1.4f) }
    val alpha = remember { Animatable(1f) }
    LaunchedEffect(key) {
        scale.snapTo(1.4f); alpha.snapTo(1f)
        scale.animateTo(1f, tween(220))
        if (!locked) alpha.animateTo(0f, tween(1200, delayMillis = 1300))
    }
    Canvas(Modifier.fillMaxSize()) {
        val r = 34.dp.toPx() * scale.value
        val c = (if (locked) Color(0xFFFFC107) else Color.White).copy(alpha = alpha.value)
        drawCircle(c, r, Offset(x, y), style = Stroke(2.dp.toPx()))
        drawCircle(c, 2.dp.toPx(), Offset(x, y))
    }
}
