package dev.procam

import dev.procam.camera.PhotoFormat
import dev.procam.media.SoundMath
import dev.procam.media.StorageInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageSoundMathTest {
    @Test fun rawPlusJpegIsBiggerThanEither() {
        val px = 12_000_000L
        val j = StorageInfo.photoBytes(px, PhotoFormat.JPEG, 97)
        val r = StorageInfo.photoBytes(px, PhotoFormat.RAW, 97)
        assertTrue(j in 3_000_000L..7_000_000L)
        assertEquals(j + r, StorageInfo.photoBytes(px, PhotoFormat.RAW_JPEG, 97))
    }

    @Test fun videoSecondsKeepsReserve() {
        assertEquals(0L, StorageInfo.videoSeconds(StorageInfo.STOP_BYTES, 50_000_000))
        // 1 GB above the reserve at ~50 Mbit/s ≈ 170 s
        val s = StorageInfo.videoSeconds(StorageInfo.STOP_BYTES + (1L shl 30), 50_000_000)
        assertTrue(s in 150L..180L)
    }

    @Test fun clapTriggersQuietRoomDoesNot() {
        assertTrue(SoundMath.isTrigger(30_000, 9_000.0, 300.0))
        assertFalse(SoundMath.isTrigger(4_000, 1_000.0, 300.0))
        // already loud background (music): a peak that is not well above it does not fire
        assertFalse(SoundMath.isTrigger(20_000, 6_000.0, 3_000.0))
    }

    @Test fun backgroundBarelyMovesOnOneLoudBlock() {
        val bg = SoundMath.nextBackground(300.0, 12_000.0)
        assertTrue(bg < 400.0)
    }
}
