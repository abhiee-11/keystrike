package com.keystrike.execution

import com.keystrike.hidtesting.RecordingSink
import com.keystrike.language.parse
import com.keystrike.language.ParseResult
import com.keystrike.typing.UsLayout
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ExecutionEngineTest {
    private class FakeClock : Clock {
        var total = 0L
        override suspend fun delay(ms: Long) { total += ms }
    }

    @Test fun runsTextAndKeyIntoRecordingSink() = runBlocking {
        val sink = RecordingSink()
        val engine = ExecutionEngine(sink, FakeClock())
        val program = (parse("""TEXT "A"
KEY ENTER""".trimIndent()) as ParseResult.Success).program
        val result = engine.run(program, UsLayout)
        assertEquals(RunState.DONE, result.state)
        // "A" = shift+a + release, ENTER = enter + release => 4 reports
        assertEquals(4, sink.reports.size)
        assertEquals(4, result.reportsSent)
    }

    @Test fun cancelStopsAndReleases() = runBlocking {
        val sink = RecordingSink()
        var engineRef: ExecutionEngine? = null
        val clock = object : Clock {
            override suspend fun delay(ms: Long) { engineRef?.cancel() }
        }
        val engine = ExecutionEngine(sink, clock).also { engineRef = it }
        val program = (parse("""
            WAIT 1000
            TEXT "ABCD"
        """.trimIndent()) as ParseResult.Success).program
        val result = engine.run(program, UsLayout)
        assertEquals(RunState.CANCELLED, result.state)
        assertTrue(sink.releaseAllCount >= 1)
        assertEquals(0, sink.reports.size) // cancelled during wait, before TEXT
    }

    @Test fun unsupportedCharWarnsButNoBadReport() = runBlocking {
        val sink = RecordingSink()
        val engine = ExecutionEngine(sink, FakeClock())
        val program = (parse("""TEXT "é"""") as ParseResult.Success).program
        val result = engine.run(program, UsLayout)
        assertEquals(RunState.DONE, result.state)
        assertEquals(0, sink.reports.size)
        assertTrue(result.warnings.any { it.contains("not supported") })
    }

    @Test fun unknownCommandFailsParse() {
        val r = parse("NOPE")
        assertTrue(r is ParseResult.Failure)
    }

    @Test fun repeatAndWaitWork() = runBlocking {
        val sink = RecordingSink()
        val clock = FakeClock()
        val engine = ExecutionEngine(sink, clock)
        val program = (parse("""
            REPEAT 3
              KEY A
            END
            WAIT 500
        """.trimIndent()) as ParseResult.Success).program
        val result = engine.run(program, UsLayout)
        assertEquals(RunState.DONE, result.state)
        assertEquals(6, sink.reports.size) // 3 * (press+release)
        assertEquals(500L, clock.total)
    }
}
