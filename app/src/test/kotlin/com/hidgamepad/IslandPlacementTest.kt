package com.hidgamepad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The collapsed pill is anchored to the camera cutout, not to a hardcoded margin: the hole is
 * in a different place on every phone and moves to a side edge in landscape.
 */
class IslandPlacementTest {

    private val density = 3f
    private val screenWidth = 1080
    private val screenHeight = 2400
    private val statusBar = 90

    @Test
    fun `a top punch hole is covered by a pill centred on it`() {
        val place = islandPlacement(
            cutout = IslandHole(510, 0, 570, 60),
            screenWidth = screenWidth,
            screenHeight = screenHeight,
            statusBarInset = statusBar,
            density = density,
        )
        assertEquals("the pill starts one margin left of the hole", 492, place.x)
        assertEquals("the pill sits on the top edge", 0, place.y)
        assertEquals("the dot starts after the margin, the hole and the gap", 102, place.dotStart)
        assertEquals(144, place.width)
        assertEquals(102, place.height)
        // The hole must be inside the pill: x .. x+width covers 510 .. 570.
        assertEquals(true, place.x <= 510 && place.x + place.width >= 570)
    }

    @Test
    fun `no cutout falls back to the top centre under the status bar`() {
        val place = islandPlacement(
            cutout = null,
            screenWidth = screenWidth,
            screenHeight = screenHeight,
            statusBarInset = statusBar,
            density = density,
        )
        assertEquals(432, place.x)
        assertEquals("below the status bar, not on it", 114, place.y)
        assertEquals(216, place.width)
        assertEquals(102, place.height)
        assertEquals("the dot is centred when there is no hole to avoid", 97, place.dotStart)
    }

    @Test
    fun `a landscape cutout on the left edge keeps the pill on that edge`() {
        val place = islandPlacement(
            cutout = IslandHole(0, 1000, 60, 1060),
            screenWidth = 2400,
            screenHeight = 1080,
            statusBarInset = statusBar,
            density = density,
        )
        assertEquals(0, place.x)
        assertEquals("vertically centred on the hole", 979, place.y)
        assertEquals(144, place.width)
    }

    @Test
    fun `a landscape cutout on the right edge follows it`() {
        val place = islandPlacement(
            cutout = IslandHole(2340, 1000, 2400, 1060),
            screenWidth = 2400,
            screenHeight = 1080,
            statusBarInset = statusBar,
            density = density,
        )
        assertEquals(2256, place.x)
        assertEquals(979, place.y)
    }

    @Test
    fun `the expanded panel stays below the status bar`() {
        val place = islandPanelPlacement(
            screenWidth = screenWidth,
            screenHeight = screenHeight,
            statusBarInset = statusBar,
            density = density,
        )
        assertEquals(43, place.x)
        assertEquals("never over the clock", 114, place.y)
        assertEquals(993, place.width)
        assertEquals(912, place.height)
    }

    /**
     * The pill is never shown in landscape, on any device: the decision is the real window
     * shape, not an app's requested orientation and not the phone's natural one.
     */
    @Test
    fun `a portrait screen shows the pill`() {
        assertTrue(islandVisibleOn(screenWidth = 1080, screenHeight = 2400))
    }

    @Test
    fun `a landscape screen hides the pill`() {
        assertFalse(islandVisibleOn(screenWidth = 2400, screenHeight = 1080))
    }

    @Test
    fun `a square screen shows the pill`() {
        assertTrue(islandVisibleOn(screenWidth = 2000, screenHeight = 2000))
    }

    @Test
    fun `a naturally wide tablet hides the pill`() {
        assertFalse(islandVisibleOn(screenWidth = 2560, screenHeight = 1600))
    }
}
