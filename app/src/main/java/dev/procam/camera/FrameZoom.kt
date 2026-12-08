package dev.procam.camera

/**
 * 엑스퍼트 theme's bright-line digital zoom (as on a fixed-lens high-end compact): while the zoom is a digital crop
 * of the lens up to [MAX_MM], the live picture keeps the lens's own field of view and a frame marks what the photo
 * will hold; the still itself is taken at the real zoom (camera zoom, same quality as before). Only below the next optical
 * lens ([limit]): from there (the 3× telephoto on the S24 Ultra) the picture is really zoomed, else the still would be a
 * crop of the wide sensor (checked on the phone: the HAL keeps the preview's lens for a single still). Pure rule, unit-tested.
 */
object FrameZoom {
    /** Longest focal length (35 mm equivalent) still shown as a frame; the 75 key lands just under it. */
    const val MAX_MM = 77f

    /**
     * True when [zoom] (of a lens whose own view is [equivMm]) is shown as a frame instead of a magnified picture.
     * [limit] = zoom of the next optical lens (0 = frames off, infinity = no longer lens).
     */
    fun framed(limit: Float, front: Boolean, equivMm: Float, zoom: Float): Boolean =
        limit > 0f && !front && equivMm > 0f && zoom > 1.01f && zoom < limit * 0.98f && equivMm * zoom <= MAX_MM

    /** The frame's size as a fraction of the picture's width and height. */
    fun fraction(zoom: Float): Float = (1f / zoom).coerceIn(0f, 1f)
}
