package com.keystrike.typing

import com.keystrike.hid.HidReport

data class TypingResult(
    val reports: List<HidReport>,
    val diagnostics: List<TypingDiagnostic>,
)

fun keyReport(usage: Int, modifiers: Int, label: String = ""): HidReport {
    val bytes = byteArrayOf(
        (modifiers and 0xFF).toByte(),
        0,
        (usage and 0xFF).toByte(),
        0, 0, 0, 0, 0,
    )
    return HidReport(com.keystrike.hid.ReportKind.KEYBOARD, bytes, label)
}

fun releaseReport(label: String = "release"): HidReport =
    HidReport(com.keystrike.hid.ReportKind.KEYBOARD, ByteArray(8), label)

fun mouseReport(buttons: Int, dx: Int, dy: Int, wheel: Int, label: String = ""): HidReport {
    fun clamp(v: Int) = v.coerceIn(-127, 127).toByte()
    return HidReport(
        com.keystrike.hid.ReportKind.MOUSE,
        byteArrayOf((buttons and 0xFF).toByte(), clamp(dx), clamp(dy), clamp(wheel)),
        label,
    )
}
