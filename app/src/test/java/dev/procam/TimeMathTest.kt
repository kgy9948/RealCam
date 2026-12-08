package dev.procam

import dev.procam.media.TimeMath
import org.junit.Assert.assertEquals
import org.junit.Test

class TimeMathTest {
    private val mono = 1_000_000_000L          // 1000 s since boot, awake time
    private val boot = mono + 7_200_000_000L   // phone slept 2 h

    @Test fun monotonicFramesUntouched() = assertEquals(0L, TimeMath.shiftToMonotonic(mono - 30_000, mono, boot))

    @Test fun boottimeFramesMovedOntoMonotonic() {
        val pts = boot - 30_000
        assertEquals(mono - 30_000, pts + TimeMath.shiftToMonotonic(pts, mono, boot))
    }

    @Test fun unknownBaseAnchoredToNow() {
        val pts = 12_345L
        assertEquals(mono, pts + TimeMath.shiftToMonotonic(pts, mono, boot))
    }


    @Test fun pausesAreCutOut() {
        val pauses = listOf(longArrayOf(1_000_000, 3_000_000), longArrayOf(5_000_000, 5_500_000))
        assertEquals(0L, TimeMath.pausedBefore(500_000, pauses, -1))
        assertEquals(null, TimeMath.pausedBefore(2_000_000, pauses, -1))           // inside the first pause: dropped
        assertEquals(2_000_000L, TimeMath.pausedBefore(4_000_000, pauses, -1))
        assertEquals(2_500_000L, TimeMath.pausedBefore(6_000_000, pauses, -1))
        assertEquals(null, TimeMath.pausedBefore(7_000_000, pauses, 6_500_000))     // pause still running
        assertEquals(2_500_000L, TimeMath.pausedBefore(6_400_000, pauses, 6_500_000))
    }
}
