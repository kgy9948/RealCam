package dev.procam.camera


import dev.procam.tx
import dev.procam.txf
import android.content.Context
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraCharacteristics.*
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.params.DynamicRangeProfiles
import android.hardware.camera2.params.StreamConfigurationMap
import android.media.MediaRecorder
import android.util.Range
import android.util.Size
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class VideoMode(val size: Size, val fps: List<Int>, val forcedFps: Set<Int> = emptySet())

/**
 * A Camera2 vendor extension (the phone maker's own processing: multi-frame, AI noise reduction / detail, night,
 * HDR, bokeh) as offered to third-party apps through CameraExtensionCharacteristics.
 */
class ExtCaps(
    val ext: Int,
    val previewSizes: List<Size>,
    val jpegSizes: List<Size>,
    /** Request keys the extension accepts (API 34+, e.g. zoom / AF regions). */
    val requestKeys: Set<android.hardware.camera2.CaptureRequest.Key<*>>,
) {
    companion object {
        fun name(ext: Int): String = when (ext) {
            android.hardware.camera2.CameraExtensionCharacteristics.EXTENSION_AUTOMATIC -> tx("자동")
            android.hardware.camera2.CameraExtensionCharacteristics.EXTENSION_HDR -> "HDR"
            android.hardware.camera2.CameraExtensionCharacteristics.EXTENSION_NIGHT -> tx("야간")
            android.hardware.camera2.CameraExtensionCharacteristics.EXTENSION_BOKEH -> tx("인물(보케)")
            android.hardware.camera2.CameraExtensionCharacteristics.EXTENSION_FACE_RETOUCH -> tx("얼굴 보정")
            else -> "#$ext"
        }
    }
}

/** Everything the camera HAL exposes for one camera id, in a UI-friendly form. */
class LensCaps(
    val id: String,
    val chars: CameraCharacteristics,
    val hidden: Boolean = false,
    /** Set for a physical lens that is only reachable through its logical multi-camera. */
    val parentId: String? = null,
) {
    /** The camera id that is actually opened (the logical parent for physical lenses). */
    val openId: String get() = parentId ?: id

    /** One unreadable or vendor-broken key must never drop the whole camera from the list. */
    private fun <T> g(key: CameraCharacteristics.Key<T>): T? = try { chars.get(key) } catch (_: Throwable) { null }
    val isPhysical: Boolean get() = parentId != null
    val facing: Int = g(LENS_FACING) ?: LENS_FACING_BACK
    val isFront get() = facing == LENS_FACING_FRONT
    val sensorOrientation: Int = g(SENSOR_ORIENTATION) ?: 90
    val focalLengths: FloatArray = g(LENS_INFO_AVAILABLE_FOCAL_LENGTHS) ?: floatArrayOf(0f)
    val apertures: FloatArray = g(LENS_INFO_AVAILABLE_APERTURES) ?: floatArrayOf()
    private val caps: IntArray = g(REQUEST_AVAILABLE_CAPABILITIES) ?: intArrayOf()
    fun has(c: Int) = caps.contains(c)

    val manualSensor = has(REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR)
    val manualPost = has(REQUEST_AVAILABLE_CAPABILITIES_MANUAL_POST_PROCESSING)
    val raw = has(REQUEST_AVAILABLE_CAPABILITIES_RAW)
    val logical = has(REQUEST_AVAILABLE_CAPABILITIES_LOGICAL_MULTI_CAMERA)
    val ultraHighRes = has(REQUEST_AVAILABLE_CAPABILITIES_ULTRA_HIGH_RESOLUTION_SENSOR)
    val tenBit = has(REQUEST_AVAILABLE_CAPABILITIES_DYNAMIC_RANGE_TEN_BIT)
    val highSpeedCap = has(REQUEST_AVAILABLE_CAPABILITIES_CONSTRAINED_HIGH_SPEED_VIDEO)
    val hardwareLevel: Int = g(INFO_SUPPORTED_HARDWARE_LEVEL) ?: INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED
    val physicalIds: Set<String> = if (logical) (try { chars.physicalCameraIds } catch (_: Throwable) { emptySet() }) else emptySet()

    val isoRange: Range<Int>? = g(SENSOR_INFO_SENSITIVITY_RANGE)
    val exposureRange: Range<Long>? = g(SENSOR_INFO_EXPOSURE_TIME_RANGE)
    val minFocusDiopters: Float = g(LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
    val zoomRange: Range<Float> = if (parentId != null) Range(1f, 1f) else g(CONTROL_ZOOM_RATIO_RANGE)
        ?: Range(1f, g(SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 1f)
    val evRange: Range<Int> = g(CONTROL_AE_COMPENSATION_RANGE) ?: Range(0, 0)
    val evStep: Float = g(CONTROL_AE_COMPENSATION_STEP)?.toFloat() ?: 1f

    /** Vendor extensions this camera id offers (filled by [LensCatalog.load]; only for directly opened ids). */
    var extensions: Map<Int, ExtCaps> = emptyMap()
        internal set

    /** The extension "AI 최대" uses for ordinary photos: automatic, else HDR. */
    val photoExtension: ExtCaps? get() =
        extensions[android.hardware.camera2.CameraExtensionCharacteristics.EXTENSION_AUTOMATIC]
            ?: extensions[android.hardware.camera2.CameraExtensionCharacteristics.EXTENSION_HDR]
    val nightExtension: ExtCaps? get() = extensions[android.hardware.camera2.CameraExtensionCharacteristics.EXTENSION_NIGHT]
    val hasFlash: Boolean = g(FLASH_INFO_AVAILABLE) == true
    /** Flash brightness levels (Android 15+, only where the maker supports it): 1 = no control. */
    val flashSingleMax: Int = if (hasFlash && android.os.Build.VERSION.SDK_INT >= 35) (g(FLASH_SINGLE_STRENGTH_MAX_LEVEL) ?: 1) else 1
    val flashTorchMax: Int = if (hasFlash && android.os.Build.VERSION.SDK_INT >= 35) (g(FLASH_TORCH_STRENGTH_MAX_LEVEL) ?: 1) else 1
    val flashStrength: Boolean get() = flashSingleMax > 1 || flashTorchMax > 1
    val activeArray: Rect = g(SENSOR_INFO_ACTIVE_ARRAY_SIZE) ?: Rect(0, 0, 4000, 3000)
    val afModes: IntArray = g(CONTROL_AF_AVAILABLE_MODES) ?: intArrayOf()
    val awbModes: IntArray = g(CONTROL_AWB_AVAILABLE_MODES) ?: intArrayOf()
    val nrModes: IntArray = g(NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES) ?: intArrayOf()
    val edgeModes: IntArray = g(EDGE_AVAILABLE_EDGE_MODES) ?: intArrayOf()
    val oisModes: IntArray = g(LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION) ?: intArrayOf()
    val videoStabModes: IntArray = g(CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES) ?: intArrayOf()
    val tonemapModes: IntArray = g(TONEMAP_AVAILABLE_TONE_MAP_MODES) ?: intArrayOf()
    val maxCurvePoints: Int = g(TONEMAP_MAX_CURVE_POINTS) ?: 0
    val aeFpsRanges: Array<Range<Int>> = g(CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES) ?: arrayOf()
    val timestampRealtime: Boolean = g(SENSOR_INFO_TIMESTAMP_SOURCE) == SENSOR_INFO_TIMESTAMP_SOURCE_REALTIME
    val maxAeRegions: Int = g(CONTROL_MAX_REGIONS_AE) ?: 0
    val maxAfRegions: Int = g(CONTROL_MAX_REGIONS_AF) ?: 0
    val requestKeys: List<CaptureRequest.Key<*>> = try { chars.availableCaptureRequestKeys } catch (_: Throwable) { null } ?: emptyList()
    val zslSupported: Boolean = requestKeys.contains(CaptureRequest.CONTROL_ENABLE_ZSL)
    val shadingModes: IntArray = g(SHADING_AVAILABLE_MODES) ?: intArrayOf()
    val hotPixelModes: IntArray = g(HOT_PIXEL_AVAILABLE_HOT_PIXEL_MODES) ?: intArrayOf()
    val aberrationModes: IntArray = g(COLOR_CORRECTION_AVAILABLE_ABERRATION_MODES) ?: intArrayOf()
    val distortionModes: IntArray = g(DISTORTION_CORRECTION_AVAILABLE_MODES) ?: intArrayOf()
    val antibandingModes: IntArray = g(CONTROL_AE_AVAILABLE_ANTIBANDING_MODES) ?: intArrayOf()

    val map: StreamConfigurationMap? = g(SCALER_STREAM_CONFIGURATION_MAP)
    val maxResMap: StreamConfigurationMap? =
        if (ultraHighRes) g(SCALER_STREAM_CONFIGURATION_MAP_MAXIMUM_RESOLUTION) else null

    val dynamicProfiles: DynamicRangeProfiles? = if (tenBit) g(REQUEST_AVAILABLE_DYNAMIC_RANGE_PROFILES) else null
    val hlg10: Boolean = dynamicProfiles?.supportedProfiles?.contains(DynamicRangeProfiles.HLG10) == true
    val previewStabilization: Boolean = videoStabModes.contains(CONTROL_VIDEO_STABILIZATION_MODE_PREVIEW_STABILIZATION)
    val toneCurveSupported: Boolean = tonemapModes.contains(TONEMAP_MODE_CONTRAST_CURVE) && maxCurvePoints >= 16

    /** 35 mm equivalent focal length (uses the sensor's physical size). */
    val equivFocal: Float = run {
        val ps = g(SENSOR_INFO_PHYSICAL_SIZE)
        val f = focalLengths.firstOrNull() ?: 0f
        if (ps == null || ps.width <= 0f) f * 6f
        else f * 43.27f / sqrt(ps.width * ps.width + ps.height * ps.height)
    }

    val whiteBalance by lazy { WhiteBalance(chars) }

    /** Relative zoom factor vs the main wide camera, set by [LensCatalog]. */
    var relZoom: Float = 1f
    /** A logical multi-camera's own lenses (35 mm-equivalent focal lengths), known even when they are not listed as lenses. */
    var subMm: List<Float> = emptyList()
    val shortName: String
        get() = if (isFront) tx("전면") else "${fmtZoom(relZoom)}x"
    val longName: String
        get() = buildString {
            append(if (isFront) tx("전면") else when {
                relZoom < 0.9f -> tx("초광각")
                relZoom > 1.5f -> tx("망원")
                else -> tx("광각")
            })
            append(" ${equivFocal.roundToInt()}mm")
            apertures.firstOrNull()?.let { append(" f/$it") }
            append(" · ID $id")
            if (logical) append(tx(" · 논리 멀티"))
            if (parentId != null) append(txf(" · 물리 렌즈 직접 (논리 {0})", parentId))
            if (hidden) append(tx(" · 숨김 ID"))
        }

    // ---------- photo sizes ----------
    private fun matches(s: Size, ratio: Float) = abs(s.width.toFloat() / s.height - ratio) < 0.02f

    /**
     * Largest JPEG of [aspect]. If the sensor has none (1:1 on most phones) returns the largest 4:3 (or any) size and
     * the caller centre-crops in software, so the square keeps the full sensor height.
     */
    fun jpegSize(aspect: Aspect): Size {
        val sizes = map?.getOutputSizes(ImageFormat.JPEG)?.takeIf { it.isNotEmpty() } ?: arrayOf(Size(4000, 3000), Size(4000, 2252))
        return sizes.filter { matches(it, aspect.ratio) }.maxByOrNull { it.width.toLong() * it.height }
            ?: sizes.filter { matches(it, 4f / 3f) }.maxByOrNull { it.width.toLong() * it.height }
            ?: sizes.maxBy { it.width.toLong() * it.height }
    }

    /** Largest YUV size of this aspect up to ~13 MP: the input of the multi-frame merge. */
    fun yuvSize(aspect: Aspect): Size? {
        val sizes = map?.getOutputSizes(ImageFormat.YUV_420_888)?.filter { it.width.toLong() * it.height <= 13_000_000L } ?: return null
        return sizes.filter { matches(it, aspect.ratio) }.maxByOrNull { it.width.toLong() * it.height }
            ?: if (aspect == Aspect.R1_1) sizes.filter { matches(it, 4f / 3f) }.maxByOrNull { it.width.toLong() * it.height } else null
    }

    /** Full-sensor (e.g. 200 MP / 50 MP) JPEG size, only on ULTRA_HIGH_RESOLUTION sensors. */
    fun hiResJpegSize(): Size? = maxResMap?.getOutputSizes(ImageFormat.JPEG)?.maxByOrNull { it.width.toLong() * it.height }

    fun rawSize(): Size? = map?.getOutputSizes(ImageFormat.RAW_SENSOR)?.maxByOrNull { it.width.toLong() * it.height }

    fun previewSize(ratio: Float, maxW: Int = 1920): Size {
        val sizes = map?.getOutputSizes(SurfaceTexture::class.java)?.takeIf { it.isNotEmpty() } ?: return if (ratio > 1.5f) Size(1920, 1080) else Size(1440, 1080)
        return sizes.filter { matches(it, ratio) && it.width <= maxW }.maxByOrNull { it.width.toLong() * it.height }
            ?: sizes.filter { matches(it, 4f / 3f) && it.width <= maxW }.maxByOrNull { it.width.toLong() * it.height }
            ?: sizes.filter { it.width <= maxW }.maxByOrNull { it.width.toLong() * it.height }
            ?: sizes.first()
    }

    // ---------- video ----------
    val videoModes: List<VideoMode> by lazy {
        val m = map ?: return@lazy emptyList()
        val rec = m.getOutputSizes(MediaRecorder::class.java)?.toSet() ?: emptySet()
        val tex = m.getOutputSizes(SurfaceTexture::class.java)?.toSet() ?: emptySet()
        (rec intersect tex)
            .filter { minOf(it.width, it.height) >= 720 && (matches(it, 16f / 9f) || matches(it, 4f / 3f) || matches(it, 1f)) }
            .sortedByDescending { it.width.toLong() * it.height }
            .mapNotNull { size ->
                // some HALs (and test fakes) publish sizes without durations: treat that as "30 fps"
                val minFd = try { m.getOutputMinFrameDuration(SurfaceTexture::class.java, size) } catch (_: Throwable) { 0L }
                val maxFps = if (minFd > 0) 1e9 / minFd else 30.0
                val fps = CANDIDATE_FPS.filter { f -> f <= maxFps + 0.5 && fpsRangeFor(f) != null }
                if (fps.isEmpty()) null else VideoMode(size, fps)
            }
    }

    /** (size, fps) combinations for constrained high-speed (slow motion) sessions. */
    val highSpeedModes: List<VideoMode> by lazy {
        if (!highSpeedCap) return@lazy emptyList()
        try {
            val m = map ?: return@lazy emptyList()
            m.highSpeedVideoSizes.map { s ->
                val fps = m.getHighSpeedVideoFpsRangesFor(s).filter { it.lower == it.upper && it.upper >= 120 }
                    .map { it.upper }.distinct().sorted()
                VideoMode(s, fps)
            }.filter { it.fps.isNotEmpty() }.sortedByDescending { it.size.width }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    /** Advertised modes plus, optionally, common modes the HAL did not advertise (may be refused). */
    fun videoModes(force: Boolean): List<VideoMode> {
        if (!force) return videoModes
        val extras = listOf(
            Size(7680, 4320) to listOf(24, 30),
            Size(3840, 2160) to listOf(24, 30, 60, 120),
            Size(1920, 1080) to listOf(30, 60, 120, 240),
        )
        val out = videoModes.toMutableList()
        for ((size, fps) in extras) {
            val i = out.indexOfFirst { it.size == size }
            if (i >= 0) {
                val cur = out[i]
                val add = fps.filter { it !in cur.fps }
                if (add.isNotEmpty()) out[i] = VideoMode(size, (cur.fps + add).sorted(), add.toSet())
            } else out += VideoMode(size, fps, fps.toSet())
        }
        return out.sortedByDescending { it.size.width.toLong() * it.size.height }
    }

    fun fpsRangeFor(fps: Int): Range<Int>? =
        aeFpsRanges.firstOrNull { it.lower == fps && it.upper == fps } ?: aeFpsRanges.filter { it.upper == fps }.maxByOrNull { it.lower }

    fun describe(): String = buildString {
        appendLine(longName)
        appendLine(tx("하드웨어 레벨: ") + when (hardwareLevel) {
            INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL_3"
            INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL"
            INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED"
            INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> "EXTERNAL"
            else -> "LEGACY"
        })
        appendLine(txf("수동 센서: {0} · 수동 후처리: {1} · RAW: {2}", manualSensor, manualPost, raw))
        appendLine(txf("ISO: {0} · 셔터: {1}", isoRange ?: "-", exposureRange?.let { "${fmtShutter(it.lower)} ~ ${fmtShutter(it.upper)}" } ?: "-"))
        appendLine(txf("최소 초점거리: {0}", if (minFocusDiopters > 0) "%.1f cm".format(100f / minFocusDiopters) else tx("고정 초점")))
        appendLine(txf("줌 배율: {0} ~ {1}", zoomRange.lower, zoomRange.upper))
        appendLine(txf("JPEG 최대: {0} · 초고해상도: {1} · RAW: {2}", jpegSize(Aspect.R4_3), hiResJpegSize() ?: tx("미노출"), rawSize() ?: "-"))
        appendLine(txf("10-bit HDR(HLG): {0} · 톤커브: {1} · 미리보기 안정화: {2}", hlg10, toneCurveSupported, previewStabilization))
        appendLine("OIS: ${oisModes.contains(LENS_OPTICAL_STABILIZATION_MODE_ON)} · ZSL: $zslSupported")
        appendLine(txf("합성 입력(YUV): {0} · 톤맵 모드: {1} · 셰이딩: {2}", yuvSize(Aspect.R4_3) ?: "-", tonemapModes.joinToString(), shadingModes.joinToString()))
        appendLine(txf("핫픽셀: {0} · 색수차: {1} · 왜곡: {2}", hotPixelModes.joinToString(), aberrationModes.joinToString(), distortionModes.joinToString().ifEmpty { "-" }))
        appendLine(txf("물리 카메라: {0}", if (physicalIds.isEmpty()) "-" else physicalIds.joinToString()))
        appendLine(tx("동영상: ") + videoModes.joinToString { "${it.size.width}x${it.size.height}@${it.fps.joinToString("/")}" })
        appendLine(tx("제조사 확장(AI 처리): ") + extensions.keys.sorted().joinToString { ExtCaps.name(it) }.ifEmpty { "-" })
        appendLine(tx("고속: ") + highSpeedModes.joinToString { "${it.size.width}x${it.size.height}@${it.fps.joinToString("/")}" }.ifEmpty { "-" })
        appendLine(tx("AE FPS 범위: ") + aeFpsRanges.joinToString())
        val vendor = requestKeys.map { it.name }.filter { !it.startsWith("android.") }
        appendLine(txf("제조사 전용 요청 키({0}): ", vendor.size) + vendor.joinToString().ifEmpty { "-" })
    }

    companion object {
        val CANDIDATE_FPS = listOf(24, 25, 30, 48, 50, 60, 120)
        fun fmtZoom(z: Float): String = if (abs(z - z.roundToInt()) < 0.05f) z.roundToInt().toString() else "%.1f".format(z)
        fun fmtShutter(ns: Long): String = if (ns >= 500_000_000L) "%.1f\"".format(ns / 1e9) else "1/${(1e9 / ns).roundToInt()}"
    }
}

object LensCatalog {
    /** Why cameras were skipped on the last [load] (shown in settings when the list comes back empty). */
    @Volatile var lastErrors: List<String> = emptyList(); private set

    private fun loadExtensions(cm: CameraManager, id: String): Map<Int, ExtCaps> = try {
        val ec = cm.getCameraExtensionCharacteristics(id)
        ec.supportedExtensions.mapNotNull { ext ->
            try {
                val prev = ec.getExtensionSupportedSizes(ext, android.graphics.SurfaceTexture::class.java)
                val jpeg = ec.getExtensionSupportedSizes(ext, android.graphics.ImageFormat.JPEG)
                if (prev.isEmpty() || jpeg.isEmpty()) return@mapNotNull null
                val keys: Set<android.hardware.camera2.CaptureRequest.Key<*>> =
                    if (android.os.Build.VERSION.SDK_INT >= 34) try { ec.getAvailableCaptureRequestKeys(ext) } catch (_: Throwable) { emptySet() } else emptySet()
                ext to ExtCaps(ext, prev, jpeg, keys)
            } catch (_: Throwable) { null }
        }.toMap()
    } catch (_: Throwable) { emptyMap() }

    fun load(ctx: Context, probeHidden: Boolean, physical: Boolean): List<LensCaps> {
        val errors = ArrayList<String>()
        val cm = ctx.getSystemService(CameraManager::class.java)
        val result = ArrayList<LensCaps>()
        val listed = try { cm.cameraIdList.toList() } catch (t: Throwable) { errors += txf("카메라 목록: {0} {1}", t.javaClass.simpleName, t.message); emptyList() }
        if (listed.isEmpty()) errors += tx("시스템이 카메라 ID를 하나도 알려주지 않았습니다")
        for (id in listed) {
            try { result += LensCaps(id, cm.getCameraCharacteristics(id)) }
            catch (t: Throwable) { errors += "ID $id: ${t.javaClass.simpleName} ${t.message}" }
        }
        if (probeHidden) {
            // Some OEMs expose extra physical lenses under unlisted ids. Opening them may or may not be allowed.
            for (i in 0..63) {
                val id = i.toString()
                if (id in listed) continue
                try {
                    val c = LensCaps(id, cm.getCameraCharacteristics(id), hidden = true)
                    val dup = result.any { it.facing == c.facing && abs(it.equivFocal - c.equivFocal) < 1f }
                    if (!dup) result += c
                } catch (_: Throwable) {}
            }
        }
        for (logical in result.filter { it.logical && it.parentId == null }) {
            logical.subMm = logical.physicalIds.mapNotNull { pid ->
                try { LensCaps(pid, cm.getCameraCharacteristics(pid), parentId = logical.id).equivFocal.takeIf { it > 0f } } catch (_: Throwable) { null }
            }
        }
        if (physical) {
            // Lenses hidden inside a logical multi-camera can be streamed directly via setPhysicalCameraId.
            for (logical in result.filter { it.logical && it.parentId == null }.toList()) {
                for (pid in logical.physicalIds) {
                    if (result.any { it.id == pid && it.parentId == null }) continue
                    try { result += LensCaps(pid, cm.getCameraCharacteristics(pid), parentId = logical.id) } catch (_: Throwable) {}
                }
            }
        }
        for (l in result) if (!l.isPhysical) l.extensions = loadExtensions(cm, l.id)
        val mainBack = result.firstOrNull { it.facing == CameraCharacteristics.LENS_FACING_BACK && it.id == "0" && it.parentId == null }
            ?: result.filter { it.facing == CameraCharacteristics.LENS_FACING_BACK && it.parentId == null }.minByOrNull { abs(it.equivFocal - 24f) }
        for (l in result) {
            l.relZoom = if (mainBack == null || mainBack.equivFocal <= 0f || l.equivFocal <= 0f) 1f else l.equivFocal / mainBack.equivFocal
        }
        lastErrors = errors
        return result.sortedWith(compareBy({ it.isFront }, { it.relZoom }))
    }
}
