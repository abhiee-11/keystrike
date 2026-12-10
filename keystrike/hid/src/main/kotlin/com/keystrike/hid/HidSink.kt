package com.keystrike.hid

import kotlinx.coroutines.flow.StateFlow

interface HidSink {
    val state: StateFlow<ConnectionState>
    suspend fun connect(device: HostDevice): Result<Unit>
    suspend fun send(report: HidReport): Result<Unit>
    suspend fun releaseAll()
    suspend fun disconnect()
}
