package com.keystrike.hid

import org.junit.Assert.*
import org.junit.Test

class HidReportTest {

    @Test fun equalityComparesByteContentNotIdentity() {
        val a = HidReport(ReportKind.KEYBOARD, byteArrayOf(0, 0, 4, 0, 0, 0, 0, 0), "key:a")
        val b = HidReport(ReportKind.KEYBOARD, byteArrayOf(0, 0, 4, 0, 0, 0, 0, 0), "key:a")
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
    }

    @Test fun differentKindIsNotEqual() {
        val k = HidReport(ReportKind.KEYBOARD, byteArrayOf(1), "x")
        val m = HidReport(ReportKind.MOUSE, byteArrayOf(1), "x")
        assertNotEquals(k, m)
    }

    @Test fun labelDefaultsToEmpty() {
        assertEquals("", HidReport(ReportKind.MOUSE, ByteArray(4)).label)
    }

    @Test fun connectionStateEncodesDeviceName() {
        val s: ConnectionState = ConnectionState.Connected("Desktop PC")
        assertTrue(s is ConnectionState.Connected && s.deviceName == "Desktop PC")
        assertTrue(ConnectionState.Disconnected is ConnectionState.Disconnected)
        assertEquals("boom", (ConnectionState.Error("boom") as ConnectionState.Error).message)
    }
}
