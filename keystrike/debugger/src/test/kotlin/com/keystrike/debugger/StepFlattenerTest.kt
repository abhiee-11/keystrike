package com.keystrike.debugger

import com.keystrike.language.ParseResult
import com.keystrike.language.RemStmt
import com.keystrike.language.parse
import org.junit.Assert.*
import org.junit.Test

class StepFlattenerTest {

    private fun program(src: String) = (parse(src) as ParseResult.Success).program

    @Test fun repeatsExpandIntoLinearSteps() {
        val steps = StepFlattener.flatten(program("REPEAT 2\nKEY A\nKEY B\nEND").statements)
        // 1 REPEAT marker + 2 iterations x 2 keys
        assertEquals(5, steps.size)
        assertEquals(0, steps[0].depth)
        assertEquals(1, steps[1].depth)
        assertEquals(listOf(1, 1, 2, 2), steps.drop(1).map { it.loopIteration })
        assertTrue(steps.drop(1).all { it.loopTotal == 2 })
    }

    @Test fun nestingIncreasesDepth() {
        val steps = StepFlattener.flatten(program("REPEAT 1\nREPEAT 2\nKEY A\nEND\nEND").statements)
        assertEquals(0, steps[0].depth)
        assertEquals(1, steps[1].depth)
        assertEquals(2, steps[2].depth)
    }

    @Test fun indexIsSequentialAndMatchesPosition() {
        val steps = StepFlattener.flatten(program("KEY A\nWAIT 10\nTEXT \"x\"").statements)
        assertEquals(listOf(0, 1, 2), steps.map { it.index })
        assertEquals(listOf(1, 2, 3), steps.map { it.line })
    }

    @Test fun limitIsRespected() {
        val steps = StepFlattener.flatten(program("REPEAT 100\nKEY A\nEND").statements, limit = 10)
        assertEquals(10, steps.size)
    }

    @Test fun emptyRepeatIsFlagged() {
        val loops = StepFlattener.emptyLoops(program("REPEAT 0\nKEY A\nEND").statements)
        assertEquals(1, loops.size)
    }

    @Test fun lineMapCountsStepsPerLine() {
        val steps = StepFlattener.flatten(program("REPEAT 3\nKEY A\nEND").statements)
        assertEquals(3, StepFlattener.lineMap(steps).getValue(2))
    }

    @Test fun describeIsHumanReadable() {
        val stmt = RemStmt("hello", program("REM hello").statements.first().pos)
        assertEquals("REM hello", StepFlattener.describe(stmt))
    }
}
