package com.keystrike.execution

import com.keystrike.hid.HidReport

enum class RunState { IDLE, RUNNING, PAUSED, DONE, ERROR, CANCELLED }

sealed interface ExecutionEvent {
    data class Started(val totalStatements: Int) : ExecutionEvent
    data class InstructionStarted(val line: Int, val description: String) : ExecutionEvent
    data class ReportSent(val report: HidReport) : ExecutionEvent
    data class Warning(val message: String, val line: Int? = null) : ExecutionEvent
    data class Error(val message: String, val line: Int? = null) : ExecutionEvent
    data class Delay(val ms: Long, val line: Int) : ExecutionEvent
    data class Finished(val reportsSent: Int, val durationMs: Long) : ExecutionEvent
    data object Cancelled : ExecutionEvent
}

data class RunResult(
    val state: RunState,
    val reportsSent: Int,
    val warnings: List<String>,
    val error: String? = null,
)

interface Clock {
    suspend fun delay(ms: Long)
}

object SystemClock : Clock {
    override suspend fun delay(ms: Long) { kotlinx.coroutines.delay(ms) }
}
