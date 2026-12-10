package com.keystrike.hid

enum class ReportKind { KEYBOARD, MOUSE, CONSUMER }

data class HidReport(
    val kind: ReportKind,
    val bytes: ByteArray,
    val label: String = "",
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is HidReport) return false
        return kind == other.kind && bytes.contentEquals(other.bytes) && label == other.label
    }
    override fun hashCode(): Int = 31 * (31 * kind.hashCode() + bytes.contentHashCode()) + label.hashCode()
}

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data object Connecting : ConnectionState
    data class Connected(val deviceName: String) : ConnectionState
    data class Error(val message: String) : ConnectionState
}

data class HostDevice(val name: String, val address: String)
