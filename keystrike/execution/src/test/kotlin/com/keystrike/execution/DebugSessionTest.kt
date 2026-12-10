package com.keystrike.execution

import com.keystrike.hidtesting.RecordingSink
import com.keystrike.language.ParseResult
import com.keystrike.language.parse
import com.keystrike.typing.UsLayout
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class DebugSessionTest {
    private fun program(src: String) = (parse(src) as ParseResult.Success).program

    @Test fun flattensRepeatIntoLinearSteps() {
        val s = DebugSession(program("REPEAT 2\nKEY A\nEND"), RecordingSink(), UsLayout)
        // REPEAT marker + 2 x KEY = 3 steps
        assertEquals(3, s.steps.size)
        assertEquals(1, s.steps[1].depth)
        assertEquals(1, s.steps[2].depth)
    }

    @Test fun stepExecutesAndTracksVariables() = runBlocking {
        val sink = RecordingSink()
        val s = DebugSession(program("LET name \"Bob\"\nTEXT name\nKEY ENTER"), sink, UsLayout)
        s.step() // LET
        assertEquals("Bob", s.snapshot().variables["name"])
        val snap = s.snapshot()
        assertEquals(1, snap.cursor)
        s.step() // TEXT
        assertTrue(sink.reports.isNotEmpty())
    }

    @Test fun continueStopsAtBreakpoint() = runBlocking {
        val sink = RecordingSink()
        val src = "KEY A\nKEY B\nKEY C"
        val s = DebugSession(program(src), sink, UsLayout)
        // breakpoint on line 3
        val snap = s.continueTo(setOf(3))
        assertEquals(3, snap.steps[snap.cursor].line)
        assertFalse(snap.finished)
    }

    @Test fun finishedAfterAllSteps() = runBlocking {
        val s = DebugSession(program("KEY A"), RecordingSink(), UsLayout)
        s.step()
        assertTrue(s.finished)
    }
}
