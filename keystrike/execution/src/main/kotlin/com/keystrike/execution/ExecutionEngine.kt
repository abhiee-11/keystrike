package com.keystrike.execution

import com.keystrike.hid.HidSink
import com.keystrike.language.*
import com.keystrike.typing.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

class ExecutionEngine(
    private val sink: HidSink,
    private val clock: Clock = SystemClock,
) {
    private val _state = MutableStateFlow(RunState.IDLE)
    val state: StateFlow<RunState> = _state.asStateFlow()

    private val _events = MutableStateFlow<ExecutionEvent?>(null)
    val events: StateFlow<ExecutionEvent?> = _events.asStateFlow()

    private val cancelled = AtomicBoolean(false)
    @Volatile private var paused = false

    fun cancel() { cancelled.set(true) }
    fun pause() { paused = true; _state.value = RunState.PAUSED }
    fun resume() { paused = false; if (_state.value == RunState.PAUSED) _state.value = RunState.RUNNING }
    fun reset() { cancelled.set(false); paused = false; _state.value = RunState.IDLE }

    suspend fun run(
        program: Program,
        layout: Layout = UsLayout,
        params: Map<String, String> = emptyMap(),
        maxSteps: Int = 100_000,
        onEvent: ((ExecutionEvent) -> Unit)? = null,
    ): RunResult {
        cancelled.set(false)
        paused = false
        onEventCb = onEvent
        _state.value = RunState.RUNNING
        val compiler = TypingCompiler(layout)
        val warnings = mutableListOf<String>()
        var reportsSent = 0
        var steps = 0
        val start = System.currentTimeMillis()
        val vars = params.toMutableMap()
        // collect defaults from PARAM statements
        for (s in program.statements) {
            if (s is ParamStmt && !vars.containsKey(s.name)) {
                val def = s.defaultValue
                if (def != null) vars[s.name] = def
            }
        }
        emit(ExecutionEvent.Started(program.statements.size))

        suspend fun exec(stmts: List<Stmt>) {
            for (s in stmts) {
                if (cancelled.get()) return
                while (paused && !cancelled.get()) { clock.delay(50) }
                if (cancelled.get()) return
                steps++
                if (steps > maxSteps) throw ExecutionLimit("Step limit reached ($maxSteps)")
                when (s) {
                    is RemStmt -> { /* no-op */ }
                    is ParamStmt -> { /* handled */ }
                    is LetStmt -> { vars[s.name] = resolve(s.value, vars) }
                    is TextStmt -> {
                        emit(ExecutionEvent.InstructionStarted(s.pos.line, "TEXT \"${preview(resolve(s.value, vars))}\""))
                        val r = compiler.compileText(resolve(s.value, vars))
                        for (d in r.diagnostics) { val m = "Line ${s.pos.line}: ${d.message}"; warnings.add(m); emit(ExecutionEvent.Warning(m, s.pos.line)) }
                        for (rep in r.reports) { if (cancelled.get()) return; sink.send(rep); reportsSent++; emit(ExecutionEvent.ReportSent(rep)) }
                    }
                    is TextLnStmt -> {
                        emit(ExecutionEvent.InstructionStarted(s.pos.line, "TEXTLN"))
                        val r = compiler.compileText(resolve(s.value, vars) + "\n")
                        for (d in r.diagnostics) { val m = "Line ${s.pos.line}: ${d.message}"; warnings.add(m); emit(ExecutionEvent.Warning(m, s.pos.line)) }
                        for (rep in r.reports) { if (cancelled.get()) return; sink.send(rep); reportsSent++; emit(ExecutionEvent.ReportSent(rep)) }
                    }
                    is KeyStmt -> {
                        emit(ExecutionEvent.InstructionStarted(s.pos.line, "KEY ${s.key}"))
                        val r = compiler.compileKey(s.key)
                        if (r.diagnostics.isNotEmpty()) { val m = "Line ${s.pos.line}: ${r.diagnostics.first().message}"; warnings.add(m); emit(ExecutionEvent.Error(m, s.pos.line)); throw ExecutionError(m) }
                        for (rep in r.reports) { sink.send(rep); reportsSent++; emit(ExecutionEvent.ReportSent(rep)) }
                    }
                    is ComboStmt -> {
                        emit(ExecutionEvent.InstructionStarted(s.pos.line, "COMBO ${s.parts.joinToString("+")}"))
                        val r = compiler.compileCombo(s.parts)
                        if (r.diagnostics.isNotEmpty()) { val m = "Line ${s.pos.line}: ${r.diagnostics.first().message}"; warnings.add(m); emit(ExecutionEvent.Error(m, s.pos.line)); throw ExecutionError(m) }
                        for (rep in r.reports) { sink.send(rep); reportsSent++; emit(ExecutionEvent.ReportSent(rep)) }
                    }
                    is HoldStmt -> {
                        emit(ExecutionEvent.InstructionStarted(s.pos.line, "HOLD ${s.key}"))
                        val r = compiler.compileHold(s.key)
                        if (r.diagnostics.isNotEmpty()) { val m = "Line ${s.pos.line}: ${r.diagnostics.first().message}"; emit(ExecutionEvent.Error(m, s.pos.line)); throw ExecutionError(m) }
                        for (rep in r.reports) { sink.send(rep); reportsSent++; emit(ExecutionEvent.ReportSent(rep)) }
                    }
                    is ReleaseStmt -> {
                        emit(ExecutionEvent.InstructionStarted(s.pos.line, "RELEASE ${s.target}"))
                        val r = compiler.compileRelease(s.target)
                        for (rep in r.reports) { sink.send(rep); reportsSent++; emit(ExecutionEvent.ReportSent(rep)) }
                        sink.releaseAll()
                    }
                    is WaitStmt -> {
                        emit(ExecutionEvent.InstructionStarted(s.pos.line, "WAIT ${s.ms}"))
                        emit(ExecutionEvent.Delay(s.ms, s.pos.line))
                        var remaining = s.ms
                        while (remaining > 0) {
                            if (cancelled.get()) return
                            val chunk = minOf(remaining, 100L)
                            clock.delay(chunk)
                            remaining -= chunk
                        }
                    }
                    is RepeatStmt -> {
                        emit(ExecutionEvent.InstructionStarted(s.pos.line, "REPEAT ${s.count}"))
                        repeat(s.count) { if (cancelled.get()) return; exec(s.body) }
                    }
                    is MouseMoveStmt -> {
                        emit(ExecutionEvent.InstructionStarted(s.pos.line, "MOUSE MOVE ${s.x} ${s.y}"))
                        sink.send(mouseReport(0, s.x, s.y, 0, "mouse:move"))
                        reportsSent++; emit(ExecutionEvent.ReportSent(mouseReport(0, s.x, s.y, 0, "mouse:move")))
                    }
                    is MouseClickStmt -> {
                        emit(ExecutionEvent.InstructionStarted(s.pos.line, "MOUSE CLICK ${s.button}"))
                        val btn = when (s.button.uppercase()) { "RIGHT" -> 2; "MIDDLE" -> 4; else -> 1 }
                        val down = mouseReport(btn, 0, 0, 0, "mouse:down")
                        val up = mouseReport(0, 0, 0, 0, "mouse:up")
                        sink.send(down); reportsSent++; emit(ExecutionEvent.ReportSent(down))
                        sink.send(up); reportsSent++; emit(ExecutionEvent.ReportSent(up))
                    }
                    is MouseScrollStmt -> {
                        emit(ExecutionEvent.InstructionStarted(s.pos.line, "MOUSE SCROLL ${s.amount}"))
                        val rep = mouseReport(0, 0, 0, s.amount, "mouse:scroll")
                        sink.send(rep); reportsSent++; emit(ExecutionEvent.ReportSent(rep))
                    }
                }
            }
        }

        return try {
            exec(program.statements)
            val duration = System.currentTimeMillis() - start
            if (cancelled.get()) {
                sink.releaseAll()
                _state.value = RunState.CANCELLED
                emit(ExecutionEvent.Cancelled)
                RunResult(RunState.CANCELLED, reportsSent, warnings, "Cancelled")
            } else {
                _state.value = RunState.DONE
                emit(ExecutionEvent.Finished(reportsSent, duration))
                RunResult(RunState.DONE, reportsSent, warnings)
            }
        } catch (e: ExecutionError) {
            sink.releaseAll()
            _state.value = RunState.ERROR
            emit(ExecutionEvent.Error(e.message ?: "Execution error", null))
            RunResult(RunState.ERROR, reportsSent, warnings, e.message)
        } catch (e: ExecutionLimit) {
            sink.releaseAll()
            _state.value = RunState.ERROR
            val msg = e.message ?: "Limit reached"
            emit(ExecutionEvent.Error(msg, null))
            RunResult(RunState.ERROR, reportsSent, warnings, msg)
        } catch (e: Exception) {
            sink.releaseAll()
            _state.value = RunState.ERROR
            val msg = e.message ?: "Unexpected error"
            emit(ExecutionEvent.Error(msg, null))
            RunResult(RunState.ERROR, reportsSent, warnings, msg)
        }
    }

    private fun resolve(value: String, vars: Map<String, String>): String = vars[value] ?: value
    private fun preview(s: String): String = if (s.length <= 24) s else s.take(24) + "..."
    private var onEventCb: ((ExecutionEvent) -> Unit)? = null
    private fun emit(e: ExecutionEvent) { _events.value = e; onEventCb?.invoke(e) }
}

class ExecutionError(message: String) : RuntimeException(message)
class ExecutionLimit(message: String) : RuntimeException(message)
