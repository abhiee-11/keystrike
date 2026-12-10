package com.keystrike.hidtesting

import com.keystrike.hid.ConnectionState
import com.keystrike.hid.HidReport
import com.keystrike.hid.HidSink
import com.keystrike.hid.HostDevice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class RecordingSink : HidSink {
    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val state: StateFlow<ConnectionState> = _state.asStateFlow()

    private val mutex = Mutex()
    private val _reports = mutableListOf<HidReport>()
    val reports: List<HidReport> get() = _reports.toList()
    var releaseAllCount: Int = 0
        private set

    override suspend fun connect(device: HostDevice): Result<Unit> {
        _state.value = ConnectionState.Connected(device.name)
        return Result.success(Unit)
    }

    override suspend fun send(report: HidReport): Result<Unit> = mutex.withLock {
        _reports.add(report)
        Result.success(Unit)
    }

    override suspend fun releaseAll() {
        mutex.withLock { releaseAllCount++ }
    }

    override suspend fun disconnect() {
        _state.value = ConnectionState.Disconnected
    }

    suspend fun clear() = mutex.withLock {
        _reports.clear()
        releaseAllCount = 0
    }
}
