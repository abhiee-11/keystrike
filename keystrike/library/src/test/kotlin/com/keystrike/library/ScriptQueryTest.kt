package com.keystrike.library

import org.junit.Assert.*
import org.junit.Test

class ScriptQueryTest {

    private val entries = listOf(
        ScriptQuery.Entry("alpha", "KEY A\n", 1L),
        ScriptQuery.Entry("beta", "TEXT \"alpha\"\n", 3L),
        ScriptQuery.Entry("Gamma", "REM x\n", 2L),
    )

    @Test fun blankQueryReturnsEverything() {
        assertEquals(3, ScriptQuery.search(entries, "  ").size)
    }

    @Test fun nameSearchIsCaseInsensitive() {
        assertEquals(listOf("alpha"), ScriptQuery.search(entries, "ALP").map { it.name })
    }

    @Test fun contentSearchIsOptIn() {
        assertEquals(1, ScriptQuery.search(entries, "alpha", inContent = false).size)
        assertEquals(2, ScriptQuery.search(entries, "alpha", inContent = true).size)
    }

    @Test fun sortingIsCaseInsensitive() {
        assertEquals(listOf("alpha", "beta", "Gamma"), ScriptQuery.sortByName(entries).map { it.name })
        assertEquals(listOf("beta", "Gamma", "alpha"), ScriptQuery.sortByModified(entries).map { it.name })
    }

    @Test fun statsCountCommandsNotComments() {
        val s = ScriptQuery.stats(ScriptQuery.Entry("x", "REM note\nKEY A\nKEY B", 0))
        assertEquals(3, s.lines)
        assertEquals(2, s.commands)
        assertEquals(20, s.characters)
    }

    @Test fun bucketingGroupsByFirstLetter() {
        val buckets = ScriptQuery.bucket(entries)
        assertEquals(listOf('A', 'B', 'G'), buckets.keys.toList())
    }
}
