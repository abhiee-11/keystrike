package com.keystrike.compatibility

import org.junit.Assert.*
import org.junit.Test

class CompatibilityAdvisorTest {

    @Test fun universalProducesNoAdvice() {
        assertTrue(CompatibilityAdvisor.advise("COMBO CTRL+ALT+T", OsProfile.UNIVERSAL).isEmpty())
    }

    @Test fun macOsWarnsAboutControlVsCommand() {
        val advice = CompatibilityAdvisor.advise("COMBO CTRL+A", OsProfile.MACOS)
        assertTrue(advice.any { it.message.contains("CMD", true) })
    }

    @Test fun altGrWarningOnlyOnMac() {
        assertTrue(CompatibilityAdvisor.advise("TEXT \"@\"\nMOUSE CLICK LEFT", OsProfile.MACOS).none { it.message.contains("AltGr") })
        assertTrue(CompatibilityAdvisor.advise("KEY ALTGR", OsProfile.MACOS).any { it.message.contains("AltGr") })
    }

    @Test fun linuxFlagsCtrlAltCombo() {
        val advice = CompatibilityAdvisor.advise("COMBO CTRL+ALT+F3", OsProfile.LINUX)
        assertTrue(advice.any { it.message.contains("virtual terminal", true) })
    }

    @Test fun modifierLabelsFollowHostConventions() {
        assertEquals("Command", CompatibilityAdvisor.modifierLabel("META", OsProfile.MACOS))
        assertEquals("Windows key", CompatibilityAdvisor.modifierLabel("WIN", OsProfile.WINDOWS))
        assertEquals("Super", CompatibilityAdvisor.modifierLabel("META", OsProfile.LINUX))
        assertTrue(CompatibilityAdvisor.modifierLabel("CTRL", OsProfile.MACOS).contains("not Command"))
    }

    @Test fun profileLookupIsCaseInsensitiveAndFallsBack() {
        assertEquals(OsProfile.MACOS, OsProfile.byName("macos"))
        assertEquals(OsProfile.UNIVERSAL, OsProfile.byName("beos"))
        assertEquals(OsProfile.UNIVERSAL, OsProfile.byName(null))
    }
}
