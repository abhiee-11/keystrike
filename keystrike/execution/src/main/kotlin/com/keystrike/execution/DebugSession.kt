package com.keystrike.execution

import com.keystrike.debugger.StepFlattener
import com.keystrike.hid.HidSink
import com.keystrike.language.*
import com.keystrike.typing.*

/** One flattened, executable step. REPEAT bodies are expanded up front so stepping is linear. */
data class DebugStep(
    val index: Int,
    val line: Int,
    val depth: Int,
    val description: String,
    val stmt: Stmt,
)

data class DebugSnapshot(
    val steps: List<DebugStep>,
    val cursor: Int,
    val variables: Map<String, String>,
    val finished: Boolean,
    val lastMessage: String,
    val reportsSent: Int,
)

class DebugSession(
    private val program: Program,
    private val sink: HidSink,
    private val layout: Layout = UsLayout,
    private val maxSteps: Int = 20_000,
) {
    private val compiler = TypingCompiler(layout)
    private val variables = linkedMapOf<String, String>()
    private var reports = 0
    private var cursor = 0
    val steps: List<DebugStep> = flatten(program.statements)

    init {
        program.statements.filterIsInstance<ParamStmt>().forEach { p ->
            val d = p.defaultValue
            if (d != null) variables[p.name] = d
        }
    }

    /** Sets variables supplied by the runtime parameter form. */
    fun setParameters(params: Map<String, String>) { variables.putAll(params) }

    val current: DebugStep? get() = steps.getOrNull(cursor)
    val finished: Boolean get() = cursor >= steps.size

    suspend fun step(): DebugSnapshot {
        val s = current ?: return snapshot("End of script.")
        cursor++
        var msg = s.description
        try {
            msg = execute(s.stmt, msg)
        } catch (e: Exception) {
            msg = "Error at line ${s.line}: ${e.message}"
        }
        return snapshot(msg)
    }

    /** Executes until the next instruction sits on a breakpoint line, or the script ends. */
    suspend fun continueTo(breakpoints: Set<Int>, maxHop: Int = maxSteps): DebugSnapshot {
        var hops = 0
        while (!finished) {
            hop()
            hops++
            val next = current ?: break
            if (next.line in breakpoints) return snapshot("Paused at line ${next.line} (breakpoint)")
            if (hops > maxHop) return snapshot("Hop limit reached")
        }
        return snapshot("Finished.")
    }

    private suspend fun hop() {
        val s = steps.getOrNull(cursor) ?: return
        cursor++
        try { execute(s.stmt, s.description) } catch (_: Exception) {}
    }

    private suspend fun execute(stmt: Stmt, fallback: String): String {
        return when (stmt) {
            is TextStmt -> {
                val v = resolve(stmt.value)
                val r = compiler.compileText(v)
                r.reports.forEach { sink.send(it); reports++ }
                "TEXT \"${v.take(30)}\" -> ${r.reports.size} reports, ${r.diagnostics.size} warnings"
            }
            is TextLnStmt -> {
                val v = resolve(stmt.value)
                val r = compiler.compileText(v + "\n")
                r.reports.forEach { sink.send(it); reports++ }
                "TEXTLN -> ${r.reports.size} reports"
            }
            is KeyStmt -> {
                val r = compiler.compileKey(stmt.key)
                r.reports.forEach { sink.send(it); reports++ }
                "KEY ${stmt.key} -> ${r.reports.size} reports"
            }
            is ComboStmt -> {
                val r = compiler.compileCombo(stmt.parts)
                r.reports.forEach { sink.send(it); reports++ }
                "COMBO ${stmt.parts.joinToString("+")} -> ${r.reports.size} reports"
            }
            is HoldStmt -> {
                val r = compiler.compileHold(stmt.key)
                r.reports.forEach { sink.send(it); reports++ }
                "HOLD ${stmt.key}"
            }
            is ReleaseStmt -> {
                sink.releaseAll(); "RELEASE ${stmt.target}"
            }
            is WaitStmt -> "WAIT ${stmt.ms}ms (skipped in debugger)"
            is ParamStmt -> "PARAM ${stmt.name}"
            is LetStmt -> { val v = resolve(stmt.value); variables[stmt.name] = v; "LET ${stmt.name} = $v" }
            is RepeatStmt -> "REPEAT ${stmt.count}"
            is RemStmt -> "REM"
            is MouseMoveStmt -> { sink.send(mouseReport(0, stmt.x, stmt.y, 0, "mouse:move")); reports++; "MOUSE MOVE" }
            is MouseClickStmt -> {
                val b = when (stmt.button.uppercase()) { "RIGHT" -> 2; "MIDDLE" -> 4; else -> 1 }
                sink.send(mouseReport(b, 0, 0, 0, "mouse:down")); sink.send(mouseReport(0, 0, 0, 0, "mouse:up")); reports += 2
                "MOUSE CLICK ${stmt.button}"
            }
            is MouseScrollStmt -> { sink.send(mouseReport(0, 0, 0, stmt.amount, "mouse:scroll")); reports++; "MOUSE SCROLL ${stmt.amount}" }
        }
    }

    private fun resolve(v: String): String = variables[v] ?: v

    fun snapshot(message: String = "") = DebugSnapshot(
        steps = steps,
        cursor = cursor,
        variables = variables.toMap(),
        finished = finished,
        lastMessage = message,
        reportsSent = reports,
    )

    private fun flatten(stmts: List<Stmt>): List<DebugStep> =
        StepFlattener.flatten(stmts, maxSteps).map {
            DebugStep(it.index, it.line, it.depth, describe(it.stmt), it.stmt)
        }

    private fun describe(s: Stmt): String = when (s) {
        is RemStmt -> "REM ${s.text.take(40)}"
        is TextStmt -> "TEXT \"${s.value.take(30)}\""
        is TextLnStmt -> "TEXTLN \"${s.value.take(30)}\""
        is KeyStmt -> "KEY ${s.key}"
        is ComboStmt -> "COMBO ${s.parts.joinToString("+")}"
        is HoldStmt -> "HOLD ${s.key}"
        is ReleaseStmt -> "RELEASE ${s.target}"
        is WaitStmt -> "WAIT ${s.ms}ms"
        is ParamStmt -> "PARAM ${s.name}"
        is LetStmt -> "LET ${s.name} = ${s.value}"
        is RepeatStmt -> "REPEAT ${s.count}"
        is MouseMoveStmt -> "MOUSE MOVE ${s.x} ${s.y}"
        is MouseClickStmt -> "MOUSE CLICK ${s.button}"
        is MouseScrollStmt -> "MOUSE SCROLL ${s.amount}"
    }
}
