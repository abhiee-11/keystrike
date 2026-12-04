package com.hidgamepad

import org.junit.Assert.assertEquals
import org.junit.Test

private fun pt(id: Long, x: Float, y: Float) = PadPoint(id, x, y)
private fun fr(t: Long, vararg pts: PadPoint) = PadFrame(t, pts.toList())
private fun recog() = TouchpadGestureRecognizer(density = 1f, sensitivity = 1f)

/** Only three gestures survive: double-tap right click, two-finger tap left click, two-finger scroll. */
class TouchpadGestureTest {

    @Test
    fun `one finger below slop emits nothing`() {
        val r = recog()
        assertEquals(emptyList<PadAction>(), r.frame(fr(0, pt(1, 100f, 100f))))
        assertEquals(emptyList<PadAction>(), r.frame(fr(16, pt(1, 104f, 100f))))
    }

    @Test
    fun `drag past slop flushes buffered delta then moves per frame`() {
        val r = recog()
        r.frame(fr(0, pt(1, 100f, 100f)))
        r.frame(fr(16, pt(1, 104f, 100f)))
        assertEquals(listOf(PadAction.Move(9, 0)), r.frame(fr(32, pt(1, 109f, 100f))))
        assertEquals(listOf(PadAction.Move(5, 0)), r.frame(fr(48, pt(1, 114f, 100f))))
    }

    @Test
    fun `a single tap emits nothing`() {
        val r = recog()
        r.frame(fr(0, pt(1, 100f, 100f)))
        assertEquals(emptyList<PadAction>(), r.frame(fr(120)))
    }

    @Test
    fun `jitter inside slop still emits no click`() {
        val r = recog()
        r.frame(fr(0, pt(1, 100f, 100f)))
        assertEquals(emptyList<PadAction>(), r.frame(fr(16, pt(1, 103f, 100f))))
        assertEquals(emptyList<PadAction>(), r.frame(fr(60)))
    }

    @Test
    fun `a double tap emits exactly one right click`() {
        val r = recog()
        r.frame(fr(0, pt(1, 100f, 100f)))
        assertEquals(emptyList<PadAction>(), r.frame(fr(100)))
        r.frame(fr(150, pt(1, 101f, 100f)))
        assertEquals(listOf(PadAction.Click(2)), r.frame(fr(250)))
    }

    @Test
    fun `a late second tap is not a double tap`() {
        val r = recog()
        r.frame(fr(0, pt(1, 100f, 100f)))
        r.frame(fr(100))
        r.frame(fr(450, pt(1, 100f, 100f)))
        assertEquals(emptyList<PadAction>(), r.frame(fr(550)))
    }

    @Test
    fun `a movement gesture does not leave a pending double tap`() {
        val r = recog()
        r.frame(fr(0, pt(1, 100f, 100f)))
        r.frame(fr(100))
        r.frame(fr(150, pt(1, 100f, 100f)))
        assertEquals(listOf(PadAction.Move(30, 0)), r.frame(fr(200, pt(1, 130f, 100f))))
        assertEquals(emptyList<PadAction>(), r.frame(fr(250)))
        r.frame(fr(300, pt(1, 100f, 100f)))
        assertEquals(emptyList<PadAction>(), r.frame(fr(400)))
    }

    @Test
    fun `two finger vertical drag scrolls in notches`() {
        val r = recog()
        r.frame(fr(0, pt(1, 100f, 200f), pt(2, 140f, 200f)))
        r.frame(fr(50, pt(1, 100f, 200f), pt(2, 140f, 200f)))
        assertEquals(emptyList<PadAction>(), r.frame(fr(66, pt(1, 100f, 195f), pt(2, 140f, 195f))))
        assertEquals(
            listOf(PadAction.Scroll(wheel = -2, hPan = 0)),
            r.frame(fr(82, pt(1, 100f, 180f), pt(2, 140f, 180f))),
        )
    }

    @Test
    fun `two finger sideways drag pans horizontally`() {
        val r = recog()
        r.frame(fr(0, pt(1, 100f, 200f), pt(2, 100f, 240f)))
        r.frame(fr(50, pt(1, 100f, 200f), pt(2, 100f, 240f)))
        assertEquals(
            listOf(PadAction.Scroll(wheel = 0, hPan = 2)),
            r.frame(fr(70, pt(1, 120f, 200f), pt(2, 120f, 240f))),
        )
    }

    @Test
    fun `the scroll step follows the sensitivity`() {
        val fast = TouchpadGestureRecognizer(density = 1f, sensitivity = 2f)
        fast.frame(fr(0, pt(1, 100f, 200f), pt(2, 140f, 200f)))
        fast.frame(fr(50, pt(1, 100f, 200f), pt(2, 140f, 200f)))
        assertEquals(
            listOf(PadAction.Scroll(wheel = -4, hPan = 0)),
            fast.frame(fr(70, pt(1, 100f, 180f), pt(2, 140f, 180f))),
        )
    }

    @Test
    fun `two finger tap is a left click`() {
        val r = recog()
        r.frame(fr(0, pt(1, 100f, 200f), pt(2, 140f, 200f)))
        assertEquals(listOf(PadAction.Click(1)), r.frame(fr(120)))
    }

    @Test
    fun `two fingers landing in separate frames still tap left click`() {
        val r = recog()
        r.frame(fr(0, pt(1, 100f, 200f)))
        r.frame(fr(20, pt(1, 100f, 200f), pt(2, 140f, 200f)))
        assertEquals(listOf(PadAction.Click(1)), r.frame(fr(140)))
    }

    @Test
    fun `two finger tap with a staggered lift is still left click`() {
        val r = recog()
        r.frame(fr(0, pt(1, 100f, 200f), pt(2, 140f, 200f)))
        r.frame(fr(50, pt(1, 100f, 200f), pt(2, 140f, 200f)))
        assertEquals(emptyList<PadAction>(), r.frame(fr(70, pt(1, 100f, 200f))))
        assertEquals(listOf(PadAction.Click(1)), r.frame(fr(100)))
    }

    @Test
    fun `two fingers moving apart emit no zoom actions`() {
        val r = recog()
        r.frame(fr(0, pt(1, 100f, 200f), pt(2, 140f, 200f)))
        r.frame(fr(50, pt(1, 100f, 200f), pt(2, 140f, 200f)))
        assertEquals(
            emptyList<PadAction>(),
            r.frame(fr(70, pt(1, 85f, 200f), pt(2, 155f, 200f))),
        )
        assertEquals(emptyList<PadAction>(), r.frame(fr(90)))
    }

    @Test
    fun `three finger tap and swipe emit nothing`() {
        val r = recog()
        r.frame(fr(0, pt(1, 100f, 200f), pt(2, 140f, 200f), pt(3, 180f, 200f)))
        r.frame(fr(50, pt(1, 100f, 200f), pt(2, 140f, 200f), pt(3, 180f, 200f)))
        assertEquals(
            emptyList<PadAction>(),
            r.frame(fr(70, pt(1, 50f, 200f), pt(2, 90f, 200f), pt(3, 130f, 200f))),
        )
        assertEquals(emptyList<PadAction>(), r.frame(fr(120)))
    }

    @Test
    fun `tick and reset emit nothing`() {
        val r = recog()
        r.frame(fr(0, pt(1, 100f, 100f)))
        assertEquals(emptyList<PadAction>(), r.tick(400))
        assertEquals(emptyList<PadAction>(), r.reset())
    }

    @Test
    fun `four fingers emit nothing`() {
        val r = recog()
        r.frame(fr(0, pt(1, 100f, 200f), pt(2, 140f, 200f), pt(3, 180f, 200f), pt(4, 220f, 200f)))
        assertEquals(emptyList<PadAction>(), r.frame(fr(120)))
    }
}
