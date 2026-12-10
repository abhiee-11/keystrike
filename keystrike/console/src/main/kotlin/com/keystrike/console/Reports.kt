package com.keystrike.console

import com.keystrike.hid.HidReport

/** Formatting for recorded HID reports. Pure functions: no UI, no state. */
object Reports {

    private const val HEX = "0123456789abcdef"

    fun hex(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        val out = StringBuilder(bytes.size * 3 - 1)
        for (i in bytes.indices) {
            if (i > 0) out.append(' ')
            val v = bytes[i].toInt() and 0xFF
            out.append(HEX[v ushr 4]).append(HEX[v and 0x0F])
        }
        return out.toString()
    }

    fun line(report: HidReport): String = buildString {
        append(report.kind.name.lowercase())
        append(' ')
        append(report.label.ifBlank { "-" })
        append("  ")
        append(hex(report.bytes))
    }

    fun dump(reports: List<HidReport>, limit: Int = 50): String {
        if (reports.isEmpty()) return "(no reports recorded)"
        val shown = reports.take(limit)
        return buildString {
            shown.forEach { appendLine(line(it)) }
            if (reports.size > shown.size) append("… ${reports.size - shown.size} more")
        }.trimEnd()
    }

    /** Compact statistic for headers, e.g. "12 reports (8 key, 4 mouse)". */
    fun summary(reports: List<HidReport>): String {
        if (reports.isEmpty()) return "0 reports"
        val byKind = reports.groupingBy { it.kind }.eachCount()
        val detail = byKind.entries.joinToString(", ") { (k, v) -> "$v ${k.name.lowercase()}" }
        return "${reports.size} reports ($detail)"
    }

    /** Non-zero byte count, useful to prove a report actually carries payload. */
    fun payloadBytes(reports: List<HidReport>): Int =
        reports.sumOf { r -> r.bytes.count { it.toInt() != 0 } }
}
