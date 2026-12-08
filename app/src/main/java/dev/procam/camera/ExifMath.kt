package dev.procam.camera

/** EXIF orientation arithmetic (unit tested). */
object ExifMath {
    /**
     * The orientation that shows the same picture mirrored left-right as it is displayed (after rotation), the way the
     * front camera preview looks. 1 <-> 2, 3 <-> 4, 6 (90° CW) <-> 5 (transpose), 8 (270° CW) <-> 7 (transverse).
     */
    fun mirrored(o: Int): Int = when (o) {
        1 -> 2; 2 -> 1
        3 -> 4; 4 -> 3
        6 -> 5; 5 -> 6
        8 -> 7; 7 -> 8
        else -> 2
    }
}
