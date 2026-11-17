package com.hidgamepad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Settings preview is only useful if it is the service's own geometry scaled down. These
 * tests pin that: same functions, same screen, aspect ratio preserved.
 */
class IslandPreviewTest {

    private fun preview(
        custom: PillCustomization? = null,
        canvasWidth: Float = 300f,
        canvasHeight: Float = 700f,
    ) = islandPreview(
        screenWidth = 720,
        screenHeight = 1608,
        hole = IslandHole(334, 0, 386, 67),
        statusBarInset = 68,
        density = 1.875f,
        custom = custom,
        canvasWidth = canvasWidth,
        canvasHeight = canvasHeight,
    )

    @Test
    fun `a default pill previews where the service would put it`() {
        val p = preview()
        // scale = min(300/720, 700/1608) = 0.4166667; the phone is centred vertically.
        val scale = 300f / 720f
        assertEquals("phone keeps its aspect ratio", 1608f * scale, p.screen.height, 0.5f)
        // Default placement on this screen: a 130x67 pill at (295, 0), centred on the lens.
        // The canvas is 700 tall for a 670-tall phone, so everything is shifted down by 15.
        val offsetY = (700f - 1608f * scale) / 2f
        assertEquals(295f * scale, p.pill.left, 0.5f)
        assertEquals(offsetY, p.pill.top, 0.5f)
        assertEquals(130f * scale, p.pill.width, 0.5f)
        assertEquals(67f * scale, p.pill.height, 0.5f)
        assertEquals("the lens is drawn", 52f * scale, p.hole!!.width, 0.5f)
    }

    @Test
    fun `the pill is centred on the lens in the preview too`() {
        val p = preview()
        val pillCentre = p.pill.left + p.pill.width / 2f
        val holeCentre = p.hole!!.left + p.hole!!.width / 2f
        assertEquals("preview must show the same centring the overlay does", holeCentre, pillCentre, 0.5f)
    }

    @Test
    fun `a custom pill previews with its anchor and drop`() {
        val p = preview(custom = PillCustomization(IslandAnchor.RIGHT, 160, 64, 200))
        val scale = 300f / 720f
        // islandCustomPlacement: x = 720 - 300 = 420, y = 375 (measured from the screen top),
        // size 300x120.
        assertEquals(420f * scale, p.pill.left, 0.5f)
        assertEquals(375f * scale + (700f - 1608f * scale) / 2f, p.pill.top, 0.5f)
        assertEquals(300f * scale, p.pill.width, 0.5f)
        assertEquals(120f * scale, p.pill.height, 0.5f)
    }

    @Test
    fun `the preview never draws the pill outside the phone`() {
        for (custom in listOf(
            null,
            PillCustomization(IslandAnchor.LEFT, 48, 24, 0),
            PillCustomization(IslandAnchor.RIGHT, 160, 64, 200),
        )) {
            val p = preview(custom)
            assertTrue("pill inside screen", p.pill.left >= p.screen.left - 0.5f)
            assertTrue("pill inside screen", p.pill.right <= p.screen.right + 0.5f)
            assertTrue("pill inside screen", p.pill.top >= p.screen.top - 0.5f)
            assertTrue("pill inside screen", p.pill.bottom <= p.screen.bottom + 0.5f)
        }
    }
}
