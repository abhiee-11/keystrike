package com.keystrike.language

import org.junit.Assert.*
import org.junit.Test

class ParserTest {
    @Test fun parsesBasicScript() {
        val r = parse("""
            REM hello
            TEXT "Hello"
            WAIT 500
            KEY ENTER
        """.trimIndent())
        val p = (r as ParseResult.Success).program
        assertEquals(4, p.statements.size)
        assertTrue(p.statements[0] is RemStmt)
        assertEquals("Hello", (p.statements[1] as TextStmt).value)
        assertEquals(500L, (p.statements[2] as WaitStmt).ms)
        assertEquals("ENTER", (p.statements[3] as KeyStmt).key)
    }

    @Test fun parsesComboAndRepeat() {
        val r = parse("""
            COMBO CTRL+ALT+T
            REPEAT 2
              KEY A
            END
        """.trimIndent())
        val p = (r as ParseResult.Success).program
        val combo = p.statements[0] as ComboStmt
        assertEquals(listOf("CTRL", "ALT", "T"), combo.parts)
        val rep = p.statements[1] as RepeatStmt
        assertEquals(2, rep.count)
        assertEquals(1, rep.body.size)
        assertEquals("A", (rep.body[0] as KeyStmt).key)
    }

    @Test fun unknownCommandReturnsErrorWithLine() {
        val r = parse("FOOBAR x")
        val f = r as ParseResult.Failure
        assertTrue(f.errors.any { it.pos.line == 1 && it.message.contains("Unknown command") })
    }

    @Test fun parsesParamAndRelease() {
        val r = parse("""
            PARAM name "world"
            TEXT name
            RELEASE ALL
        """.trimIndent())
        val p = (r as ParseResult.Success).program
        val param = p.statements[0] as ParamStmt
        assertEquals("name", param.name)
        assertEquals("world", param.defaultValue)
        assertEquals("ALL", (p.statements[2] as ReleaseStmt).target)
    }
}
