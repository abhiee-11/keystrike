package com.keystrike.di

import android.content.Context
import com.keystrike.execution.RunResult
import com.keystrike.storage.Tsv
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class RunEntry(
    val timestamp: Long,
    val script: String,
    val mode: String,
    val state: String,
    val reports: Int,
    val warnings: Int,
    val error: String?,
    val note: String = "",
) {
    fun toLine(): String = Tsv.encode(
        listOf(
            timestamp.toString(), script, mode, state, reports.toString(),
            warnings.toString(), error ?: "", note,
        )
    )

    fun display(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(timestamp)) +
            "  $mode  $state  ${reports}r"

    companion object {
        fun fromLine(line: String): RunEntry? {
            val p = Tsv.decode(line)
            if (p.size < 8) return null
            return RunEntry(
                timestamp = p[0].toLongOrNull() ?: 0L,
                script = p[1], mode = p[2], state = p[3],
                reports = p[4].toIntOrNull() ?: 0, warnings = p[5].toIntOrNull() ?: 0,
                error = p[6].ifBlank { null }, note = p[7],
            )
        }
    }
}

class RunHistoryStore(context: Context) {
    private val file = File(context.filesDir, "history/runs.tsv").also { it.parentFile?.mkdirs() }
    private val _entries = MutableStateFlow(load())
    val entries: StateFlow<List<RunEntry>> = _entries.asStateFlow()

    private fun load(): List<RunEntry> =
        if (!file.exists()) emptyList()
        else file.readLines().mapNotNull { RunEntry.fromLine(it) }.asReversed()

    fun entryFor(script: String, mode: String, result: RunResult, reports: Int): RunEntry = RunEntry(
        timestamp = System.currentTimeMillis(),
        script = script, mode = mode, state = result.state.name,
        reports = reports, warnings = result.warnings.size, error = result.error,
    )

    fun add(entry: RunEntry) {
        file.appendText(entry.toLine() + "\n")
        _entries.value = listOf(entry) + _entries.value
    }

    fun clear() {
        file.writeText("")
        _entries.value = emptyList()
    }

    fun export(): File {
        val out = File(file.parentFile, "runs-export.tsv")
        out.writeText(_entries.value.joinToString("\n") { it.toLine() })
        return out
    }
}
