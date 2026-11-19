package com.hidgamepad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A cutout that reaches a corner cannot host an island: centring a pill on a hole at (0,0)
 * would put most of it off the glass. The team decision is to fall back to the ordinary top
 * centre under the status bar, and this pins that.
 */
class CornerCutoutTest {

    private val density = 3f
    private val screenWidth = 1080
    private val screenHeight = 2400
    private val statusBar = 90

    @Test
    fun `a top left corner cutout is detected`() {
        assertTrue(islandHoleTouchesCorner(IslandHole(0, 0, 60, 60), screenWidth))
    }

    @Test
    fun `a top right corner cutout is detected`() {
        assertTrue(islandHoleTouchesCorner(IslandHole(1020, 0, 1080, 60), screenWidth))
    }

    @Test
    fun `a centred punch hole is not a corner`() {
        assertFalse(islandHoleTouchesCorner(IslandHole(510, 0, 570, 60), screenWidth))
    }

    @Test
    fun `a landscape side cutout is not a corner`() {
        assertFalse(islandHoleTouchesCorner(IslandHole(0, 1000, 60, 1060), screenWidth))
    }

    @Test
    fun `a corner cutout places the pill at top centre under the status bar`() {
        val place = islandPlacement(
            cutout = IslandHole(0, 0, 60, 60),
            screenWidth = screenWidth,
            screenHeight = screenHeight,
            statusBarInset = statusBar,
            density = density,
        )
        // Exactly the no-cutout fallback: centred below the status bar, dot off the camera centre.
        assertEquals(432, place.x)
        assertEquals(statusBar + 24, place.y)
        assertEquals(216, place.width)
        assertEquals(165, place.dotStart)
    }
}
