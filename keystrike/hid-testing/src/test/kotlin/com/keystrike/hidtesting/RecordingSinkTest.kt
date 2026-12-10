package com.keystrike.hidtesting

import com.keystrike.hid.ConnectionState
import com.keystrike.hid.HidReport
import com.keystrike.hid.HostDevice
import com.keystrike.hid.ReportKind
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingSinkTest {
    @Test
    fun recordsReportsInOrderAndReleaseAll() = runBlocking {
        val sink = RecordingSink()
        assertTrue(sink.state.value is ConnectionState.Disconnected)

        sink.connect(HostDevice("PC", "AA:BB"))
        assertTrue(sink.state.value is ConnectionState.Connected)

        val r1 = HidReport(ReportKind.KEYBOARD, byteArrayOf(0, 0, 4, 0, 0, 0, 0, 0), "a")
        val r2 = HidReport(ReportKind.KEYBOARD, byteArrayOf(0, 0, 0, 0, 0, 0, 0, 0), "release")
        sink.send(r1)
        sink.send(r2)
        sink.releaseAll()

        assertEquals(2, sink.reports.size)
        assertEquals("a", sink.reports[0].label)
        assertEquals("release", sink.reports[1].label)
        assertEquals(1, sink.releaseAllCount)
    }
}
