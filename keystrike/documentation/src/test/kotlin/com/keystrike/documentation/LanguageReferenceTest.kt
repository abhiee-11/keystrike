package com.keystrike.documentation

import org.junit.Assert.*
import org.junit.Test

class LanguageReferenceTest {

    @Test fun everyEntryHasSignatureAndDescription() {
        assertTrue(LanguageReference.entries.size >= 20)
        LanguageReference.entries.forEach {
            assertTrue("empty signature in ${it.section}", it.signature.isNotBlank())
            assertTrue("empty description for ${it.signature}", it.description.isNotBlank())
            assertTrue("empty section for ${it.signature}", it.section.isNotBlank())
        }
    }

    @Test fun blankQueryReturnsEverything() {
        assertEquals(LanguageReference.entries.size, LanguageReference.search("   ").size)
    }

    @Test fun searchMatchesSignatureCaseInsensitively() {
        val hits = LanguageReference.search("repeat")
        assertTrue(hits.any { it.signature.contains("REPEAT", true) })
    }

    @Test fun searchMatchesBodyAndExample() {
        assertTrue(LanguageReference.search("scancode").isNotEmpty())
        assertTrue(LanguageReference.search("ping example.com").isNotEmpty())
    }

    @Test fun unknownQueryReturnsNothing() {
        assertTrue(LanguageReference.search("zzzz-not-a-command").isEmpty())
    }

    @Test fun sectionsAreDistinct() {
        assertEquals(LanguageReference.sections.size, LanguageReference.sections.distinct().size)
    }
}
