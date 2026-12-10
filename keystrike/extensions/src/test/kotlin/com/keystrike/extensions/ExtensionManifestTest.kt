package com.keystrike.extensions

import org.junit.Assert.*
import org.junit.Test

class ExtensionManifestTest {

    @Test fun parsesAValidManifest() {
        val m = ExtensionManifest.fromFields(
            mapOf("id" to "my_snippets", "name" to "My Snippets", "type" to "snippets", "description" to "x")
        ).getOrThrow()
        assertEquals("my_snippets", m.id)
        assertEquals(ExtensionType.SNIPPETS, m.type)
        assertEquals("1.0.0", m.version)
    }

    @Test fun rejectsMissingOrInvalidId() {
        assertTrue(ExtensionManifest.fromFields(mapOf("name" to "X", "type" to "snippets")).isFailure)
        assertTrue(ExtensionManifest.fromFields(mapOf("id" to "bad id!", "name" to "X", "type" to "snippets")).isFailure)
    }

    @Test fun rejectsUnknownType() {
        val r = ExtensionManifest.fromFields(mapOf("id" to "x", "name" to "X", "type" to "malware"))
        assertTrue(r.isFailure)
        assertTrue(r.exceptionOrNull()!!.message!!.contains("type must be one of"))
    }

    @Test fun acceptsLayoutAndTheme() {
        assertEquals(ExtensionType.LAYOUT, ExtensionManifest.fromFields(mapOf("id" to "a", "name" to "A", "type" to "layout")).getOrThrow().type)
        assertEquals(ExtensionType.THEME, ExtensionManifest.fromFields(mapOf("id" to "b", "name" to "B", "type" to "theme")).getOrThrow().type)
    }

    @Test fun snippetRulesReportEmptyBodies() {
        val problems = SnippetRules.validate(listOf(SnippetRules.Snippet("ok", "KEY A"), SnippetRules.Snippet("bad", " ")))
        assertEquals(1, problems.size)
        assertTrue(problems[0].contains("bad"))
        assertTrue(SnippetRules.validate(emptyList()).isNotEmpty())
    }
}
