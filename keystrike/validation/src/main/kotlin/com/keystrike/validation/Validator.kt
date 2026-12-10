package com.keystrike.validation

import com.keystrike.compatibility.AdviceLevel
import com.keystrike.compatibility.CompatibilityAdvisor
import com.keystrike.compatibility.OsProfile
import com.keystrike.language.*
import com.keystrike.typing.*

data class ValidationIssue(
    val severity: Severity,
    val line: Int?,
    val message: String,
)
enum class Severity { ERROR, WARNING, INFO }

data class ValidationReport(val issues: List<ValidationIssue>) {
    val errors get() = issues.filter { it.severity == Severity.ERROR }
    val warnings get() = issues.filter { it.severity == Severity.WARNING }
    val ok get() = errors.isEmpty()
}

object Validator {
    fun validate(source: String, layout: Layout = UsLayout, osProfile: String = "UNIVERSAL"): ValidationReport {
        val issues = mutableListOf<ValidationIssue>()
        if (source.isBlank()) {
            issues += ValidationIssue(Severity.ERROR, null, "Script is empty.")
            return ValidationReport(issues)
        }
        val parsed = parse(source)
        val program = when (parsed) {
            is ParseResult.Failure -> {
                parsed.errors.forEach { issues += ValidationIssue(Severity.ERROR, it.pos.line, it.message) }
                return ValidationReport(issues)
            }
            is ParseResult.Success -> parsed.program
        }
        if (program.statements.none { it !is RemStmt && it !is ParamStmt }) {
            issues += ValidationIssue(Severity.WARNING, null, "Script has no executable statements.")
        }
        val compiler = TypingCompiler(layout)
        fun walk(stmts: List<Stmt>) {
            for (s in stmts) when (s) {
                is TextStmt -> compiler.compileText(s.value).diagnostics.forEach {
                    issues += ValidationIssue(Severity.WARNING, s.pos.line, it.message)
                }
                is TextLnStmt -> compiler.compileText(s.value).diagnostics.forEach {
                    issues += ValidationIssue(Severity.WARNING, s.pos.line, it.message)
                }
                is KeyStmt -> compiler.compileKey(s.key).diagnostics.forEach {
                    issues += ValidationIssue(Severity.ERROR, s.pos.line, it.message)
                }
                is ComboStmt -> compiler.compileCombo(s.parts).diagnostics.forEach {
                    issues += ValidationIssue(Severity.ERROR, s.pos.line, it.message)
                }
                is HoldStmt -> compiler.compileHold(s.key).diagnostics.forEach {
                    issues += ValidationIssue(Severity.ERROR, s.pos.line, it.message)
                }
                is WaitStmt -> if (s.ms > 600_000) issues += ValidationIssue(Severity.WARNING, s.pos.line, "Wait is very long (${s.ms}ms).")
                is RepeatStmt -> {
                    if (s.count > 10000) issues += ValidationIssue(Severity.WARNING, s.pos.line, "Repeat count is very large (${s.count}).")
                    walk(s.body)
                }
                is MouseMoveStmt -> if (s.x !in -127..127 || s.y !in -127..127) issues += ValidationIssue(Severity.WARNING, s.pos.line, "Mouse move values should be in -127..127 for one HID report.")
                else -> {}
            }
        }
        walk(program.statements)
        CompatibilityAdvisor.advise(source, OsProfile.byName(osProfile)).forEach { advice ->
            issues += ValidationIssue(
                if (advice.level == AdviceLevel.WARNING) Severity.WARNING else Severity.INFO,
                null,
                advice.message,
            )
        }
        if (issues.isEmpty()) issues += ValidationIssue(Severity.INFO, null, "No issues found. ${program.statements.size} statement(s).")
        return ValidationReport(issues)
    }
}
