package com.keystrike.console

import com.keystrike.hid.HidReport
import com.keystrike.hid.ReportKind
import org.junit.Assert.*
import org.junit.Test

class ReportsTest {

    private fun key(vararg b: Int) = HidReport(ReportKind.KEYBOARD, ByteArray(b.size) { b[it].toByte() }, "key:a")
    private fun mouse(vararg b: Int) = HidReport(ReportKind.MOUSE, ByteArray(b.size) { b[it].toByte() }, "mouse:move")

    @Test fun hexIsLowercaseAndPadded() {
        assertEquals("00 0a ff", Reports.hex(byteArrayOf(0, 10, -1)))
        assertEquals("", Reports.hex(ByteArray(0)))
    }

    @Test fun lineIncludesKindLabelAndBytes() {
        assertEquals("keyboard key:a  02 00", Reports.line(key(2, 0)))
    }

    @Test fun dumpTruncatesAndCountsTheRest() {
        val many = List(5) { key(1) }
        val out = Reports.dump(many, limit = 2)
        assertTrue(out.contains("3 more"))
        assertEquals(3, out.lines().size)
    }

    @Test fun emptyDumpIsExplicit() {
        assertEquals("(no reports recorded)", Reports.dump(emptyList()))
    }

    @Test fun summaryBreaksDownByKind() {
        val s = Reports.summary(listOf(key(1), key(1), mouse(0)))
        assertTrue(s.startsWith("3 reports"))
        assertTrue(s.contains("2 keyboard"))
        assertTrue(s.contains("1 mouse"))
        assertEquals("0 reports", Reports.summary(emptyList()))
    }

    @Test fun payloadCountIgnoresZeroBytes() {
        assertEquals(3, Reports.payloadBytes(listOf(key(0, 1, 0, 2, 3, 0, 0, 0))))
    }
}
