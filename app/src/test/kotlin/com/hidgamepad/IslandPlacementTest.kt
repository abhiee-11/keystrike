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
        assertEquals("the pill sits on the top edge", 0, place.y)
        assertEquals("dot pinned near the left tip", 30, place.dotStart)
        assertEquals(186, place.width)
        assertEquals("slim like a Dynamic Island: the hole, not hole plus a gap", 66, place.height)
        // The lens must be dead centre of the pill, the way a Dynamic Island wraps a camera:
        // hole centre 540, so a 186-wide pill starts at 447 and the hole sits at its middle.
        assertEquals("the hole is centred in the pill", 540, place.x + place.width / 2)
        assertEquals(447, place.x)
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
        assertEquals("the default height is slim", 66, place.height)
        assertEquals("dot pinned near the left tip", 30, place.dotStart)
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
        assertEquals("vertically centred on the hole", 997, place.y)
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
        assertEquals(997, place.y)
    }

    @Test
    fun `a tall top camera bar still gets a slim island`() {
        val place = islandPlacement(
            cutout = IslandHole(100, 0, 900, 900),
            screenWidth = screenWidth,
            screenHeight = screenHeight,
            statusBarInset = statusBar,
            density = density,
        )
        assertEquals("a top hole stays on the top edge", 0, place.y)
        assertEquals("the pill is capped, not drawn at the hole's height", 144, place.height)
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

    /** The user's custom resting spot: anchor, width, height and drop below the status bar. */
    @Test
    fun `a custom pill rests at the chosen anchor under the status bar`() {
        for ((anchor, expectedX) in listOf(
            IslandAnchor.LEFT to 0,
            IslandAnchor.CENTER to (1080 - 144) / 2,
            IslandAnchor.RIGHT to 1080 - 144,
        )) {
            val place = islandCustomPlacement(
                custom = PillCustomization(anchor = anchor, widthDp = 48, heightDp = 24, offsetYDp = 8),
                screenWidth = screenWidth,
                screenHeight = screenHeight,
                density = density,
            )
            assertEquals("anchor $anchor", expectedX, place.x)
            assertEquals("the drop is measured from the top of the screen", 24, place.y)
            assertEquals(144, place.width)
            assertEquals(72, place.height)
            assertEquals("dot near left tip on a narrow custom pill", 30, place.dotStart)
        }
    }

    @Test
    fun `a custom pill never leaves the screen`() {
        val place = islandCustomPlacement(
            custom = PillCustomization(anchor = IslandAnchor.RIGHT, widthDp = 160, heightDp = 64, offsetYDp = 200),
            screenWidth = screenWidth,
            screenHeight = screenHeight,
            density = density,
        )
        assertTrue("x on screen", place.x >= 0 && place.x + place.width <= screenWidth)
        assertTrue("y on screen", place.y >= 0 && place.y + place.height <= screenHeight)
    }

    @Test
    fun `stored customization values are clamped into range`() {
        val wild = pillCustomizationFromStorage(
            anchor = "RIGHT",
            widthDp = 999f,
            heightDp = 1f,
            offsetYDp = -50f,
        )
        assertEquals(IslandAnchor.RIGHT, wild.anchor)
        assertEquals(160, wild.widthDp)
        assertEquals(16, wild.heightDp)
        assertEquals(0, wild.offsetYDp)
    }

    @Test
    fun `an unknown anchor falls back to the centre`() {
        assertEquals(IslandAnchor.CENTER, pillCustomizationFromStorage("diagonal", 72f, 34f, 8f).anchor)
        assertEquals(IslandAnchor.LEFT, pillCustomizationFromStorage("LEFT", 72f, 34f, 8f).anchor)
    }

    @Test
    fun `the preview uses the measured status bar when geometry is unknown`() {
        assertEquals(84, previewStatusBarInset(known = true, recorded = 84, measured = 120))
        assertEquals(120, previewStatusBarInset(known = false, recorded = 84, measured = 120))
    }
}
