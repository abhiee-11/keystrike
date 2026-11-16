package com.hidgamepad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The custom drop is the one setting that can push the pill down the screen, so it is also the
 * one that can park it on the navigation bar or the gesture handle. The clamp uses the real
 * navigation-bar inset, and it is the only thing standing between "maximum drop" and a pill
 * nobody can tap.
 */
class NavBarClampTest {

    private val density = 1.875f
    private val custom = PillCustomization(IslandAnchor.CENTER, 72, 34, 200)

    @Test
    fun `the maximum drop on a short screen stops above the navigation bar`() {
        val place = islandCustomPlacement(
            custom = custom,
            screenWidth = 720,
            screenHeight = 400,
            navBarInset = 60,
            density = density,
        )
        // y would be 375 (200 dp), but the tallest allowed is 400 - 60 - 63.
        assertEquals(277, place.y)
        assertEquals("the pill stays above the bar", 400 - 60, place.y + place.height)
    }

    @Test
    fun `a tall screen with a normal drop is left alone`() {
        val place = islandCustomPlacement(
            custom = custom,
            screenWidth = 720,
            screenHeight = 1608,
            navBarInset = 100,
            density = density,
        )
        assertEquals("nothing to clamp here", 375, place.y)
    }

    @Test
    fun `a drop of zero puts the pill on the camera, covering the cutout`() {
        val place = islandCustomPlacement(
            custom = PillCustomization(IslandAnchor.CENTER, 72, 34, 0),
            screenWidth = 720,
            screenHeight = 1608,
            navBarInset = 100,
            density = density,
        )
        // The drop is measured from the top of the screen, not from below the status bar: at 0
        // the pill starts on the cutout, which is the whole point of a custom spot.
        assertEquals(0, place.y)
    }

    @Test
    fun `no navigation-bar inset keeps the old behaviour`() {
        val place = islandCustomPlacement(
            custom = custom,
            screenWidth = 720,
            screenHeight = 1608,
            navBarInset = 0,
            density = density,
        )
        assertEquals(375, place.y)
    }

    @Test
    fun `a pill taller than the free space still starts on screen`() {
        val place = islandCustomPlacement(
            custom = custom,
            screenWidth = 720,
            screenHeight = 100,
            navBarInset = 100,
            density = density,
        )
        assertEquals(0, place.y)
        assertTrue("never negative", place.y >= 0)
    }
}
