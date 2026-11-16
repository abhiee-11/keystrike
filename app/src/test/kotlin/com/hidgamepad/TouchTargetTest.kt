package com.hidgamepad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The overlay window *is* the hit area, so a 34 dp pill gets an invisible band under it to reach
 * the 48 dp touch-target guideline. The band only ever grows downward: the pill's top edge never
 * moves, so a pill anchored to the camera stays on the camera.
 */
class TouchTargetTest {

    private val density = 1.875f // the 720x1608 phone

    @Test
    fun `a 34 dp pill gets a 48 dp window`() {
        val pill = (34 * density).toInt() // 63 px
        val window = touchWindowHeight(pill, density)
        assertEquals((48 * density).toInt(), window) // 90 px
        assertTrue("the window must not shrink the pill", window >= pill)
    }

    @Test
    fun `a pill that is already tall enough keeps its height`() {
        val pill = (64 * density).toInt() // 120 px
        assertEquals(pill, touchWindowHeight(pill, density))
    }

    @Test
    fun `the extra band goes below the pill, never above it`() {
        val pill = (34 * density).toInt()
        val window = touchWindowHeight(pill, density)
        assertEquals("the pill starts at the window's top edge", 0, touchWindowTop(pill, window))
        assertEquals("the band is the remainder", window - pill, touchWindowBottomBand(pill, window))
    }

    @Test
    fun `a short pill still ends up with 48 dp of glass`() {
        val pill = (24 * density).toInt() // the smallest the custom spot allows
        assertTrue(touchWindowHeight(pill, density) >= (48 * density).toInt())
    }
}
