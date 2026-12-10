package com.keystrike.storage

import org.junit.Assert.*
import org.junit.Test

class TsvTest {

    @Test fun roundTripsTabsAndNewlines() {
        val fields = listOf("name", "line1\nline2", "tab\there", "back\\slash")
        val encoded = Tsv.encode(fields)
        assertEquals(fields, Tsv.decode(encoded))
    }

    @Test fun keepsEmptyFields() {
        assertEquals(listOf("a", "", "c"), Tsv.decode("a\t\tc"))
    }

    @Test fun decodesDocumentsSkippingBlankRows() {
        val doc = Tsv.encode("one", "1") + "\n\n" + Tsv.encode("two", "2")
        val rows = Tsv.decodeAll(doc)
        assertEquals(2, rows.size)
        assertEquals("two", rows[1][0])
    }

    @Test fun escapingIsReversibleForControlChars() {
        val s = "a\rb\rc"
        assertEquals(s, Tsv.unescape(Tsv.escape(s)))
    }
}
