package com.hidgamepad

import org.junit.Assert.assertEquals
import org.junit.Test

/** The widget's on/off label must stay in sync with the pill state it renders. */
class WidgetLabelTest {

    @Test
    fun `widget state label matches on and off`() {
        assertEquals("On", widgetStateLabel(true))
        assertEquals("Off", widgetStateLabel(false))
    }

    @Test
    fun `widget LED is green only when a host is connected`() {
        assertEquals(WidgetLed.GREEN, widgetLed(connected = true))
        assertEquals(WidgetLed.RED, widgetLed(connected = false))
    }
}
