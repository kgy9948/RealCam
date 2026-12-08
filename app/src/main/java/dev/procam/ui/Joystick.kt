package dev.procam.ui


import dev.procam.tx
import dev.procam.CameraViewModel
import dev.procam.camera.CaptureMode
import dev.procam.camera.FocusMode
import dev.procam.camera.JoyAxis
import dev.procam.camera.LensCaps
import dev.procam.camera.WbMode
import kotlin.math.abs
import kotlin.math.pow

/**
 * Shutter-as-joystick (셔터 꾹 누르기 › 조이스틱): each axis drives one control at a rate — the further the shutter is
 * pushed from its centre, the faster the value changes. Stepped values (EV, ISO, shutter) move one stop at a time.
 */
class JoyDrive {
    private val acc = FloatArray(JoyAxis.entries.size)

    fun reset() = acc.fill(0f)

    /** [push] -1..1 along the axis (positive = more / up / right), [dt] seconds since the last frame. */
    fun drive(vm: CameraViewModel, axis: JoyAxis, push: Float, dt: Float) {
        val dead = 0.18f
        if (abs(push) < dead || !joyUsable(vm, axis)) { acc[axis.ordinal] = 0f; return }
        val k = (abs(push) - dead) / (1f - dead) * (if (push > 0) 1f else -1f)
        val m = vm.manual
        val lens = vm.lens
        when (axis) {
            JoyAxis.ZOOM -> vm.zoomTo((vm.currentRelativeZoom * 2f.pow(k * 1.6f * dt)).coerceIn(vm.zoomLimits()), settle = false)
            JoyAxis.EV -> step(axis, k * 5f * dt) { up -> vm.stepEv(up, announce = false) }
            JoyAxis.ISO -> step(axis, k * 4f * dt) { up ->
                val r = lens?.isoRange ?: return@step
                val stops = (ISO_STOPS.filter { it in r.lower..r.upper } + r.lower + r.upper).distinct().sorted()
                val cur = if (vm.manual.isoAuto) (vm.liveInfo.iso.takeIf { it > 0 } ?: 100) else vm.manual.iso
                val i = stops.indexOfFirst { it >= cur }.let { if (it < 0) stops.size - 1 else it }
                val n = (i + if (up) 1 else -1).coerceIn(0, stops.size - 1)
                vm.updateManual(vm.manual.copy(isoAuto = false, iso = stops[n]))
            }
            JoyAxis.SHUTTER -> step(axis, k * 4f * dt) { up ->
                val r = lens?.exposureRange ?: return@step
                val stops = SHUTTER_STOPS.filter { it in r.lower..r.upper }.sorted()
                if (stops.isEmpty()) return@step
                val cur = if (vm.manual.shutterAuto) (vm.liveInfo.exposureNs.takeIf { it > 0 } ?: 10_000_000L) else vm.manual.exposureNs
                val i = stops.indices.minByOrNull { abs(stops[it] - cur) } ?: 0
                val n = (i + if (up) 1 else -1).coerceIn(0, stops.size - 1)   // up = longer = brighter
                vm.updateManual(vm.manual.copy(shutterAuto = false, exposureNs = stops[n]))
            }
            JoyAxis.FOCUS -> {
                val max = lens?.minFocusDiopters ?: 0f
                if (max <= 0f) return
                val start = if (m.focus == FocusMode.MANUAL) m.focusDiopters else vm.liveInfo.focusDiopters
                // up / right = nearer (more dioptres); a full push crosses the whole range in about 2 s
                vm.updateManual(m.copy(focus = FocusMode.MANUAL, focusDiopters = (start + k * max / 2f * dt).coerceIn(0f, max)))
            }
            JoyAxis.WB -> {
                val start = if (m.wb == WbMode.MANUAL) m.kelvin.toFloat() else (vm.liveInfo.kelvin.takeIf { it > 0 } ?: m.kelvin).toFloat()
                val raw = (acc[axis.ordinal].takeIf { it != 0f } ?: start) + k * 2500f * dt
                acc[axis.ordinal] = raw.coerceIn(2000f, 10000f)
                val kv = (acc[axis.ordinal] / 50f).toInt() * 50
                if (kv != m.kelvin || m.wb != WbMode.MANUAL) vm.updateManual(m.copy(wb = WbMode.MANUAL, kelvin = kv))
            }
            JoyAxis.NONE -> Unit
        }
    }

    private inline fun step(axis: JoyAxis, add: Float, apply: (Boolean) -> Unit) {
        acc[axis.ordinal] += add
        while (abs(acc[axis.ordinal]) >= 1f) {
            val up = acc[axis.ordinal] > 0f
            apply(up)
            acc[axis.ordinal] -= if (up) 1f else -1f
        }
    }
}

/** Whether [axis] can be driven in the current mode on this lens. */
fun joyUsable(vm: CameraViewModel, axis: JoyAxis): Boolean {
    val lens = vm.lens ?: return false
    val pro = vm.mode.isPro && lens.manualSensor
    return when (axis) {
        JoyAxis.ZOOM -> true
        JoyAxis.EV -> lens.evRange?.let { it.lower != it.upper } == true
        JoyAxis.ISO -> pro
        JoyAxis.SHUTTER -> pro && vm.exposureProgram != CaptureMode.PROGRAM && vm.exposureProgram != CaptureMode.APERTURE
        JoyAxis.FOCUS -> vm.mode.isPro && lens.minFocusDiopters > 0f
        JoyAxis.WB -> vm.mode.isPro
        JoyAxis.NONE -> false
    }
}

/** Current value of [axis] for the label over the joystick. */
fun joyValue(vm: CameraViewModel, axis: JoyAxis): String {
    if (axis == JoyAxis.NONE) return ""
    if (!joyUsable(vm, axis)) return axis.short + tx(" (프로 모드)")
    val m = vm.manual
    return when (axis) {
        JoyAxis.ZOOM -> LensCaps.fmtZoom(vm.currentRelativeZoom) + "×"
        JoyAxis.EV -> "EV " + "%+.1f".format(vm.evValue)
        JoyAxis.ISO -> "ISO " + if (m.isoAuto) "A" else "${m.iso}"
        JoyAxis.SHUTTER -> if (m.shutterAuto) tx("셔터 A") else LensCaps.fmtShutter(m.exposureNs)
        JoyAxis.FOCUS -> if (m.focus == FocusMode.MANUAL) "MF " + (if (m.focusDiopters <= 0.01f) "∞" else "%.0fcm".format(100f / m.focusDiopters)) else "AF"
        JoyAxis.WB -> if (m.wb == WbMode.MANUAL) "${m.kelvin}K" else "WB A"
        JoyAxis.NONE -> ""
    }
}

/** "2.0× ↕ · EV +0.3 ↔" for the hint over the shutter. */
fun joyLabel(vm: CameraViewModel): String {
    val a = vm.assist
    return listOfNotNull(
        a.joyVertical.takeIf { it != JoyAxis.NONE }?.let { "↕ " + joyValue(vm, it) },
        a.joyHorizontal.takeIf { it != JoyAxis.NONE }?.let { "↔ " + joyValue(vm, it) },
    ).joinToString("  ·  ").ifEmpty { tx("조이스틱 기능 없음 (설정 › 촬영 보조)") }
}
