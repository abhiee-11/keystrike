package com.keystrike.projects

import org.junit.Assert.*
import org.junit.Test

class ProjectNamingTest {

    @Test fun sanitizeStripsIllegalCharacters() {
        assertEquals("a_b_c", ProjectNaming.sanitize("a/b\\c"))
        assertEquals("untitled", ProjectNaming.sanitize("   "))
        assertEquals("dots", ProjectNaming.sanitize("..dots.."))
    }

    @Test fun sanitizeCapsLength() {
        assertTrue(ProjectNaming.sanitize("x".repeat(200)).length <= 64)
    }

    @Test fun validateReportsSpecificProblems() {
        assertNull(ProjectNaming.validate("good_name"))
        assertNotNull(ProjectNaming.validate(""))
        assertNotNull(ProjectNaming.validate("bad/name"))
        assertNotNull(ProjectNaming.validate(".."))
        assertNotNull(ProjectNaming.validate(".hidden"))
    }

    @Test fun uniqueAppendsCounter() {
        assertEquals("demo", ProjectNaming.unique("demo", listOf("other")))
        assertEquals("demo_2", ProjectNaming.unique("demo", listOf("demo")))
        assertEquals("demo_3", ProjectNaming.unique("demo", listOf("demo", "DEMO_2")))
    }

    @Test fun displayNameDropsExtension() {
        assertEquals("my_script", ProjectNaming.displayName("my_script.ks"))
        assertEquals("plain", ProjectNaming.displayName("plain"))
    }
}
