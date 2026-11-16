package com.hidgamepad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchpadDotGridTest {

    @Test
    fun `a normal pad produces a deterministic grid`() {
        val a = touchpadDotGrid(1080f, 1200f)
        val b = touchpadDotGrid(1080f, 1200f)
        assertEquals(a, b)
        assertTrue("the pad must show its dot texture", a.isNotEmpty())
    }

    @Test
    fun `a degenerate canvas has no dots`() {
        // Called before the first layout pass, where the size is still zero.
        assertTrue(touchpadDotGrid(0f, 0f).isEmpty())
        assertTrue(touchpadDotGrid(30f, 30f).isEmpty())
    }

    @Test
    fun `every dot stays inside the pad border`() {
        // The grid is inset for the halo; a dot on the border would read as a blemish.
        val dots = touchpadDotGrid(1000f, 800f)
        assertTrue(dots.isNotEmpty())
        assertTrue(dots.all { it.x > 18f && it.x < 1000f - 18f })
        assertTrue(dots.all { it.y > 18f && it.y < 800f - 18f })
    }
}
