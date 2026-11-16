package com.hidgamepad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Android 9 (API 28) can only report the cutout through the attached view's WindowInsets, not
 * through WindowMetrics or the default display. The service merges whatever each source has, so
 * the choice of hole is pure logic worth pinning: the biggest hole wins, and no hole at all
 * keeps the "top centre under the status bar" fallback.
 */
class CutoutSourceTest {

    private val insetsOnly = IslandHole(334, 0, 386, 67)

    @Test
    fun `no source reporting a cutout means no hole`() {
        assertNull(bestCutoutHole(null, null, null))
        assertNull(bestCutoutHole())
    }

    @Test
    fun `an insets-only cutout is adopted, which is the Android 9 path`() {
        assertEquals(insetsOnly, bestCutoutHole(null, null, insetsOnly))
    }

    @Test
    fun `the biggest hole wins so a stale source cannot shrink it`() {
        val small = IslandHole(0, 1000, 20, 1020)
        assertEquals(insetsOnly, bestCutoutHole(small, insetsOnly))
        assertEquals(small, bestCutoutHole(small, null))
    }

    @Test
    fun `an insets hole still places the pill on the lens`() {
        // The placement itself is unchanged; this pins the Android 9 end-to-end rule: a hole
        // that only the insets callback saw produces the centred island, not the fallback.
        val place = islandPlacement(
            cutout = bestCutoutHole(null, null, insetsOnly),
            screenWidth = 720,
            screenHeight = 1608,
            statusBarInset = 68,
            density = 1.875f,
        )
        assertEquals(295, place.x)
        assertEquals(0, place.y)
        assertEquals(130, place.width)
    }
}
