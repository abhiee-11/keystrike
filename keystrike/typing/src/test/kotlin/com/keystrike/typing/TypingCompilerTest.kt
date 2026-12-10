package com.keystrike.typing

import com.keystrike.hid.ReportKind
import org.junit.Assert.*
import org.junit.Test

class TypingCompilerTest {
    @Test fun compilesHiToExpectedReports() {
        val r = TypingCompiler(UsLayout).compileText("Hi")
        assertTrue(r.diagnostics.isEmpty())
        // H = shift + h, release, i, release
        assertEquals(4, r.reports.size)
        val h = r.reports[0].bytes
        assertEquals(KeyMap.MOD_LSHIFT.toByte(), h[0])
        assertEquals(0x0B.toByte(), h[2]) // 'H'/'h' usage
        val hRel = r.reports[1].bytes
        assertEquals(0.toByte(), hRel[0])
        assertEquals(0.toByte(), hRel[2])
        val i = r.reports[2].bytes
        assertEquals(0.toByte(), i[0])
        assertEquals(0x0C.toByte(), i[2]) // 'i'
    }

    @Test fun unsupportedCharProducesDiagnosticNoReport() {
        val r = TypingCompiler(UsLayout).compileText("é")
        assertEquals(0, r.reports.size)
        assertEquals(1, r.diagnostics.size)
        assertEquals(CharKind.UNSUPPORTED, r.diagnostics[0].kind)
        assertTrue(r.diagnostics[0].message.contains("é"))
    }

    @Test fun keyReportBuildsCorrectBytes() {
        val report = keyReport(0x28, 0, "enter")
        assertEquals(ReportKind.KEYBOARD, report.kind)
        assertArrayEquals(byteArrayOf(0, 0, 0x28, 0, 0, 0, 0, 0), report.bytes)
    }

    @Test fun comboCompilesCtrlAltT() {
        val r = TypingCompiler(UsLayout).compileCombo(listOf("CTRL", "ALT", "T"))
        assertTrue(r.diagnostics.isEmpty())
        assertEquals(2, r.reports.size)
        val b = r.reports[0].bytes
        assertEquals((KeyMap.MOD_LCTRL or KeyMap.MOD_LALT).toByte(), b[0])
        assertEquals(0x17.toByte(), b[2]) // T
    }

    @Test fun unknownKeyProducesDiagnostic() {
        val r = TypingCompiler(UsLayout).compileKey("NOSUCHKEY")
        assertTrue(r.reports.isEmpty())
        assertEquals(1, r.diagnostics.size)
    }
}
