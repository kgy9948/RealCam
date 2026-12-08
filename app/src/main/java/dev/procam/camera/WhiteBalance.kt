package dev.procam.camera

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.params.ColorSpaceTransform
import android.hardware.camera2.params.RggbChannelVector
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow

/**
 * Physically based manual white balance: uses the sensor's own colour calibration
 * (the same data written into DNG files) to compute channel gains for a target
 * colour temperature, and to estimate the temperature the auto-WB chose.
 */
class WhiteBalance(chars: CameraCharacteristics) {
    private val cm1 = chars.get(CameraCharacteristics.SENSOR_COLOR_TRANSFORM1)
    private val cm2 = chars.get(CameraCharacteristics.SENSOR_COLOR_TRANSFORM2)
    private val cc1 = chars.get(CameraCharacteristics.SENSOR_CALIBRATION_TRANSFORM1)
    private val cc2 = chars.get(CameraCharacteristics.SENSOR_CALIBRATION_TRANSFORM2)
    private val t1 = illuminantKelvin(chars.get(CameraCharacteristics.SENSOR_REFERENCE_ILLUMINANT1)?.toInt())
    private val t2 = illuminantKelvin(chars.get(CameraCharacteristics.SENSOR_REFERENCE_ILLUMINANT2)?.toInt())

    val calibrated: Boolean = cm1 != null && t1 > 0

    /** Gains that make an object lit by [kelvin] neutral. [tint] -50..50 (positive = magenta). */
    fun gainsFor(kelvin: Int, tint: Int): RggbChannelVector? {
        val n = neutral(kelvin.toDouble()) ?: return null
        val g = 1.0 - tint / 200.0
        val r = (n[1] / n[0]).toFloat()
        val b = (n[1] / n[2]).toFloat()
        val gg = g.toFloat()
        val norm = minOf(r, gg, b)
        return RggbChannelVector(r / norm, gg / norm, gg / norm, b / norm)
    }

    /** Estimate the correlated colour temperature from AWB gains reported by the camera. */
    fun estimateKelvin(gains: RggbChannelVector?): Int {
        if (gains == null || !calibrated) return 0
        val target = ln((gains.red / gains.blue).toDouble())
        var best = 0
        var bestErr = Double.MAX_VALUE
        var k = 2000
        while (k <= 12000) {
            val n = neutral(k.toDouble())
            if (n != null) {
                val err = abs(ln(n[2] / n[0]) - target)
                if (err < bestErr) { bestErr = err; best = k }
            }
            k += 50
        }
        return best
    }

    private fun neutral(kelvin: Double): DoubleArray? {
        val m1 = cm1 ?: return null
        val xyz = kelvinToXyz(kelvin.coerceIn(1700.0, 20000.0))
        val a = mat(m1, cc1)
        val m = if (cm2 != null && t2 > 0 && t1 != t2) {
            val b = mat(cm2, cc2)
            val inv = 1.0 / kelvin
            val w = ((inv - 1.0 / t2) / (1.0 / t1 - 1.0 / t2)).coerceIn(0.0, 1.0)
            DoubleArray(9) { i -> w * a[i] + (1 - w) * b[i] }
        } else a
        val r = m[0] * xyz[0] + m[1] * xyz[1] + m[2] * xyz[2]
        val g = m[3] * xyz[0] + m[4] * xyz[1] + m[5] * xyz[2]
        val bl = m[6] * xyz[0] + m[7] * xyz[1] + m[8] * xyz[2]
        if (r <= 0 || g <= 0 || bl <= 0) return null
        return doubleArrayOf(r, g, bl)
    }

    private fun mat(cm: ColorSpaceTransform, cc: ColorSpaceTransform?): DoubleArray {
        val a = DoubleArray(9) { i -> cm.getElement(i % 3, i / 3).toDouble() }
        if (cc == null) return a
        val c = DoubleArray(9) { i -> cc.getElement(i % 3, i / 3).toDouble() }
        return DoubleArray(9) { i ->
            val row = i / 3; val col = i % 3
            c[row * 3] * a[col] + c[row * 3 + 1] * a[3 + col] + c[row * 3 + 2] * a[6 + col]
        }
    }

    companion object {
        /** Kang et al. (2002) Planckian-locus approximation, returns XYZ with Y = 1. */
        fun kelvinToXyz(t: Double): DoubleArray {
            val x = if (t <= 4000) {
                -0.2661239e9 / t.pow(3) - 0.2343589e6 / t.pow(2) + 0.8776956e3 / t + 0.179910
            } else {
                -3.0258469e9 / t.pow(3) + 2.1070379e6 / t.pow(2) + 0.2226347e3 / t + 0.240390
            }
            val y = when {
                t <= 2222 -> -1.1063814 * x.pow(3) - 1.34811020 * x.pow(2) + 2.18555832 * x - 0.20219683
                t <= 4000 -> -0.9549476 * x.pow(3) - 1.37418593 * x.pow(2) + 2.09137015 * x - 0.16748867
                else -> 3.0817580 * x.pow(3) - 5.87338670 * x.pow(2) + 3.75112997 * x - 0.37001483
            }
            return doubleArrayOf(x / y, 1.0, (1 - x - y) / y)
        }

        fun illuminantKelvin(v: Int?): Double = when (v) {
            CameraMetadata.SENSOR_REFERENCE_ILLUMINANT1_DAYLIGHT -> 5500.0
            CameraMetadata.SENSOR_REFERENCE_ILLUMINANT1_FLUORESCENT -> 4150.0
            CameraMetadata.SENSOR_REFERENCE_ILLUMINANT1_TUNGSTEN -> 2850.0
            CameraMetadata.SENSOR_REFERENCE_ILLUMINANT1_FLASH -> 5500.0
            CameraMetadata.SENSOR_REFERENCE_ILLUMINANT1_FINE_WEATHER -> 5500.0
            CameraMetadata.SENSOR_REFERENCE_ILLUMINANT1_CLOUDY_WEATHER -> 6500.0
            CameraMetadata.SENSOR_REFERENCE_ILLUMINANT1_SHADE -> 7500.0
            CameraMetadata.SENSOR_REFERENCE_ILLUMINANT1_DAYLIGHT_FLUORESCENT -> 6430.0
            CameraMetadata.SENSOR_REFERENCE_ILLUMINANT1_DAY_WHITE_FLUORESCENT -> 5000.0
            CameraMetadata.SENSOR_REFERENCE_ILLUMINANT1_COOL_WHITE_FLUORESCENT -> 4230.0
            CameraMetadata.SENSOR_REFERENCE_ILLUMINANT1_WHITE_FLUORESCENT -> 3450.0
            CameraMetadata.SENSOR_REFERENCE_ILLUMINANT1_STANDARD_A -> 2856.0
            CameraMetadata.SENSOR_REFERENCE_ILLUMINANT1_STANDARD_B -> 4874.0
            CameraMetadata.SENSOR_REFERENCE_ILLUMINANT1_STANDARD_C -> 6774.0
            CameraMetadata.SENSOR_REFERENCE_ILLUMINANT1_D55 -> 5503.0
            CameraMetadata.SENSOR_REFERENCE_ILLUMINANT1_D65 -> 6504.0
            CameraMetadata.SENSOR_REFERENCE_ILLUMINANT1_D75 -> 7504.0
            CameraMetadata.SENSOR_REFERENCE_ILLUMINANT1_D50 -> 5003.0
            CameraMetadata.SENSOR_REFERENCE_ILLUMINANT1_ISO_STUDIO_TUNGSTEN -> 3200.0
            else -> 0.0
        }
    }
}
