package com.keystrike.debugger

import com.keystrike.language.RemStmt
import com.keystrike.language.RepeatStmt
import com.keystrike.language.Stmt

/**
 * One linear, executable step. REPEAT bodies are expanded up front so the
 * debugger can step forward and backward without a call-stack interpreter.
 */
data class FlatStep(
    val index: Int,
    val line: Int,
    val depth: Int,
    val stmt: Stmt,
    val loopIteration: Int = 0,
    val loopTotal: Int = 0,
)

object StepFlattener {

    const val DEFAULT_LIMIT = 20_000

    fun flatten(statements: List<Stmt>, limit: Int = DEFAULT_LIMIT): List<FlatStep> {
        val out = ArrayList<FlatStep>(statements.size + 8)
        append(statements, 0, 0, 0, limit, out)
        return out
    }

    private fun append(
        statements: List<Stmt>,
        depth: Int,
        startIndex: Int,
        iteration: Int,
        limit: Int,
        out: MutableList<FlatStep>,
        total: Int = 0,
    ) {
        for (s in statements) {
            if (out.size >= limit) return
            when (s) {
                is RepeatStmt -> {
                    val index = out.size
                    out += FlatStep(index, s.pos.line, depth, s, iteration, total)
                    if (s.count > 0) {
                        repeat(s.count) { n ->
                            if (out.size >= limit) return
                            append(s.body, depth + 1, out.size, n + 1, limit, out, s.count)
                        }
                    }
                }
                else -> out += FlatStep(out.size, s.pos.line, depth, s, iteration, total)
            }
        }
    }

    /** Steps grouped by source line, for a line-number gutter. */
    fun lineMap(steps: List<FlatStep>): Map<Int, Int> =
        steps.groupingBy { it.line }.eachCount()

    /** True when a REPEAT expands to nothing, which is almost always a bug. */
    fun emptyLoops(statements: List<Stmt>): List<RepeatStmt> =
        statements.filterIsInstance<RepeatStmt>().filter { it.count == 0 || it.body.isEmpty() } +
            statements.filterIsInstance<RepeatStmt>().flatMap { emptyLoops(it.body) }

    fun describe(stmt: Stmt): String = when (stmt) {
        is RemStmt -> "REM ${stmt.text.take(40)}"
        is RepeatStmt -> "REPEAT ${stmt.count}"
        else -> stmt::class.simpleName ?: "STEP"
    }
}
