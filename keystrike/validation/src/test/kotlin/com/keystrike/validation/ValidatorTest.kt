package com.keystrike.validation

import com.keystrike.typing.UsLayout
import org.junit.Assert.*
import org.junit.Test

class ValidatorTest {
    @Test fun emptyScriptErrors() {
        val r = Validator.validate("   ", UsLayout)
        assertFalse(r.ok)
    }

    @Test fun validScriptPasses() {
        val r = Validator.validate("TEXT \"hi\"\nKEY ENTER\n", UsLayout)
        assertTrue(r.ok)
    }

    @Test fun unsupportedCharWarns() {
        val r = Validator.validate("TEXT \"é\"", UsLayout)
        assertTrue(r.warnings.any { it.message.contains("not supported") })
    }

    @Test fun unknownCommandErrors() {
        val r = Validator.validate("NOPE", UsLayout)
        assertFalse(r.ok)
    }

    @Test fun duckyImportConvertsBasic() {
        val r = DuckyImport.convert("DELAY 500\nSTRING hello\nENTER\nGUI r")
        assertTrue(r.output.contains("WAIT 500"))
        assertTrue(r.output.contains("TEXT \"hello\""))
        assertTrue(r.output.contains("KEY ENTER"))
        assertTrue(r.output.contains("COMBO META+R"))
    }
}
