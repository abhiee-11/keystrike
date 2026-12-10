package com.keystrike.di

import com.keystrike.language.ParseResult
import com.keystrike.language.parse
import com.keystrike.typing.TypingCompiler
import com.keystrike.typing.UsLayout
import com.keystrike.validation.Validator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * User-facing samples must always compile. This catches a broken template before
 * a user taps "Create & open".
 */
class TemplatesTest {

    @Test fun allTemplatesParse() {
        Templates.all.forEach { t ->
            val result = parse(t.source)
            assertTrue("template '${t.id}' failed to parse: $result", result is ParseResult.Success)
        }
    }

    @Test fun allTemplatesValidateWithoutErrors() {
        Templates.all.forEach { t ->
            val report = Validator.validate(t.source, UsLayout, "UNIVERSAL")
            assertTrue(
                "template '${t.id}' has validation errors: " +
                    report.issues.filter { it.severity.name == "ERROR" },
                report.ok,
            )
        }
    }

    @Test fun allTemplatesCompileEveryCharacterOnUsLayout() {
        val compiler = TypingCompiler(UsLayout)
        Templates.all.forEach { t ->
            val program = (parse(t.source) as ParseResult.Success).program
            compiler.compileText(t.source)
            assertTrue("template '${t.id}' produced no statements", program.statements.isNotEmpty())
        }
    }

    @Test fun templatesHaveUniqueIdsAndCategories() {
        val ids = Templates.all.map { it.id }
        assertEquals(ids.size, ids.distinct().size)
        assertTrue(Templates.all.all { it.category.isNotBlank() })
        assertTrue(Templates.all.all { it.description.isNotBlank() })
    }

    @Test fun everyDefaultScriptParses() {
        assertTrue(parse(DEFAULT_SCRIPT_FOR_TEST) is ParseResult.Success)
    }

    private val DEFAULT_SCRIPT_FOR_TEST = """
        REM KEYSTRIKE demo
        REM Types a greeting then presses Enter
        TEXT "Hello from KEYSTRIKE"
        WAIT 200
        KEY ENTER
    """.trimIndent()
}
