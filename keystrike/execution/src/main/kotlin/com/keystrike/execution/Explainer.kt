package com.keystrike.execution

import com.keystrike.language.*

data class Explanation(val lines: List<String>, val estimatedMs: Long, val keyReports: Int)

object Explainer {
    fun explain(program: Program): Explanation {
        val lines = mutableListOf<String>()
        var ms = 0L
        var keys = 0
        fun walk(stmts: List<Stmt>, indent: String = "") {
            for (s in stmts) when (s) {
                is RemStmt -> lines += "${indent}Comment: ${s.text}"
                is TextStmt -> { lines += "${indent}Type text: \"${s.value}\""; keys += s.value.length * 2 }
                is TextLnStmt -> { lines += "${indent}Type text + Enter: \"${s.value}\""; keys += (s.value.length + 1) * 2 }
                is KeyStmt -> { lines += "${indent}Press key: ${s.key}"; keys += 2 }
                is ComboStmt -> { lines += "${indent}Press combo: ${s.parts.joinToString("+")}"; keys += 2 }
                is HoldStmt -> { lines += "${indent}Hold key: ${s.key}"; keys += 1 }
                is ReleaseStmt -> { lines += "${indent}Release: ${s.target}"; keys += 1 }
                is WaitStmt -> { lines += "${indent}Wait ${s.ms} ms"; ms += s.ms }
                is RepeatStmt -> { lines += "${indent}Repeat ${s.count} times:"; repeat(s.count) { walk(s.body, "$indent  ") } }
                is ParamStmt -> lines += "${indent}Parameter: ${s.name}${s.defaultValue?.let { " (default: $it)" } ?: ""}"
                is LetStmt -> lines += "${indent}Set ${s.name} = ${s.value}"
                is MouseMoveStmt -> { lines += "${indent}Mouse move dx=${s.x} dy=${s.y}"; keys += 1 }
                is MouseClickStmt -> { lines += "${indent}Mouse click ${s.button}"; keys += 2 }
                is MouseScrollStmt -> { lines += "${indent}Mouse scroll ${s.amount}"; keys += 1 }
            }
        }
        walk(program.statements)
        return Explanation(lines, ms, keys)
    }
}
