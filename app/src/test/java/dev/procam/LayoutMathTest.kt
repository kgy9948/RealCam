package dev.procam

import dev.procam.camera.CropMath
import dev.procam.ui.keepAll
import org.junit.Assert.assertEquals
import org.junit.Test

class LayoutMathTest {
    @Test
    fun squareCropKeepsFullHeight() {
        assertEquals(3000 to 3000, CropMath.fit(4000, 3000, 1f))
        // portrait-stored JPEG
        assertEquals(3000 to 3000, CropMath.fit(3000, 4000, 1f))
        // already the right ratio: untouched
        assertEquals(4000 to 3000, CropMath.fit(4000, 3000, 4f / 3f))
        // 16:9 from 4:3 crops height, even sizes for the JPEG encoder
        val (w, h) = CropMath.fit(4000, 3000, 16f / 9f)
        assertEquals(4000, w); assertEquals(2250, h)
    }

    @Test
    fun keepAllOnlyGluesInsideWords() {
        val wj = '⁠'
        assertEquals("멀${wj}티${wj}프${wj}레${wj}임 합${wj}성", keepAll("멀티프레임 합성"))
        assertEquals("Portra 400", keepAll("Portra 400"))
        assertEquals("ISO·${wj}셔${wj}터", keepAll("ISO·셔터"))
        assertEquals("새${wj}로 만${wj}들${wj}기", keepAll("새로 만들기"))
        assertEquals("가", keepAll("가"))
    }
}
