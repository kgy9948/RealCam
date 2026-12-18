package dev.procam.media

import android.os.Environment
import android.os.StatFs
import dev.procam.camera.PhotoFormat
import dev.procam.tx
import dev.procam.txf

/**
 * 남은 저장 공간: free space on the phone's shared storage (where DCIM/RealCam lives) and rough estimates of how many
 * photos / how much video still fit. Estimates only (JPEG size depends on the scene); the numbers are rounded down.
 */
object StorageInfo {
    /** Below this the camera warns once when it opens. */
    const val LOW_BYTES = 1L shl 30            // 1 GB
    /** A recording is ended and saved when free space drops below this (the file and the system need room). */
    const val STOP_BYTES = 300L shl 20         // 300 MB

    fun freeBytes(): Long = try {
        StatFs(Environment.getExternalStorageDirectory().path).availableBytes
    } catch (_: Throwable) { -1L }

    /** Bytes one photo of [pixels] takes in [format] (JPEG ≈ 0.42 B/px at quality 95+, DNG 2 B/px, both = sum). */
    fun photoBytes(pixels: Long, format: PhotoFormat, quality: Int): Long {
        if (pixels <= 0) return 0
        val jpeg = (pixels * (0.18 + 0.26 * ((quality - 50).coerceIn(0, 50) / 50.0))).toLong()
        val raw = pixels * 2 + 64_000
        return (if (format.jpeg) jpeg else 0L) + (if (format.raw) raw else 0L)
    }

    /** Seconds of video at [bitrate] bit/s (+ AAC audio) that fit in [free] bytes. */
    fun videoSeconds(free: Long, bitrate: Int): Long =
        if (free <= 0 || bitrate <= 0) 0 else (free - STOP_BYTES).coerceAtLeast(0) * 8 / (bitrate.toLong() + 256_000)

    fun sizeText(b: Long): String = when {
        b < 0 -> tx("알 수 없음")
        b >= 10L shl 30 -> txf("{0}GB", b shr 30)
        b >= 1L shl 30 -> "%.1fGB".format(b / (1L shl 30).toDouble())
        else -> txf("{0}MB", b shr 20)
    }

    fun durationText(sec: Long): String = when {
        sec >= 3600 -> txf("{0}시간 {1}분", sec / 3600, (sec / 60) % 60)
        else -> txf("{0}분", sec / 60)
    }
}
