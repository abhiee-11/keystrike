package com.hidgamepad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSectionsTest {

    @Test
    fun `there are six sections in order`() {
        assertEquals(
            listOf(
                SettingsSection.CONNECTION,
                SettingsSection.CONTROLS,
                SettingsSection.NOTCHPAD,
                SettingsSection.RGB,
                SettingsSection.INFORMATION,
                SettingsSection.PAYLOAD,
            ),
            settingsSections,
        )
    }

    @Test
    fun `NotchPad is its own section, not a stray switch on the list`() {
        val notchpad = SettingsSection.NOTCHPAD
        assertEquals("NotchPad", notchpad.title)
        assertEquals("Pill, position, overlay", notchpad.summary)
        assertTrue("the pill belongs next to the controls", settingsSections.indexOf(notchpad) == 2)
    }

    @Test
    fun `Payload is the last section`() {
        val payload = SettingsSection.PAYLOAD
        assertEquals("Keystrike", payload.title)
        assertEquals("Type a script to the host", payload.summary)
        assertEquals("Payload must sit last", settingsSections.size - 1, settingsSections.indexOf(payload))
    }

    @Test
    fun `every section has a title and a summary`() {
        for (section in settingsSections) {
            assertTrue("${section.name} needs a title", section.title.isNotBlank())
            assertTrue("${section.name} needs a summary", section.summary.isNotBlank())
        }
    }

    @Test
    fun `back from a page returns to the list`() {
        assertEquals(SettingsBack.TO_LIST, settingsBackStep(SettingsSection.CONNECTION))
        assertEquals(SettingsBack.TO_LIST, settingsBackStep(SettingsSection.RGB))
    }

    @Test
    fun `back from the list closes settings`() {
        assertEquals(SettingsBack.CLOSE, settingsBackStep(null))
    }
}
