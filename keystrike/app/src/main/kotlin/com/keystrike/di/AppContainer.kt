package com.keystrike.di

import android.content.Context
import com.keystrike.execution.ExecutionEngine
import com.keystrike.hid.BluetoothHidSink
import com.keystrike.hid.ConnectionState
import com.keystrike.hid.HostDevice
import com.keystrike.hid.HidReport
import com.keystrike.hid.HidSink
import com.keystrike.hidtesting.RecordingSink
import com.keystrike.typing.Layout
import com.keystrike.typing.Layouts
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

class AppContainer(context: Context) {
    val recordingSink = RecordingSink()
    val bluetoothSink: HidSink = BluetoothHidSink(context)
    val activeSink: SwitchableSink = SwitchableSink(recordingSink)
    val engine = ExecutionEngine(activeSink)

    val scriptStore = ScriptStore(context)
    val settings = SettingsStore(context)
    val hostStore = HostStore(context)

    fun engineForDryRun(): ExecutionEngine = ExecutionEngine(recordingSink)
}

class SwitchableSink(initial: HidSink) : HidSink {
    private val _delegate = MutableStateFlow(initial)
    val delegate: StateFlow<HidSink> = _delegate.asStateFlow()
    override val state: StateFlow<ConnectionState> get() = _delegate.value.state
    fun set(sink: HidSink) { _delegate.value = sink }
    override suspend fun connect(device: HostDevice) = _delegate.value.connect(device)
    override suspend fun send(report: HidReport) = _delegate.value.send(report)
    override suspend fun releaseAll() = _delegate.value.releaseAll()
    override suspend fun disconnect() = _delegate.value.disconnect()
}

/** Placeholder holder until BluetoothHidSink is wired; exposes state for UI. */
class BluetoothHidSinkHolder(private val context: Context) : HidSink {
    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val state: StateFlow<ConnectionState> = _state.asStateFlow()
    var realSink: HidSink? = null

    override suspend fun connect(device: HostDevice): Result<Unit> {
        val r = realSink
        return if (r != null) r.connect(device) else {
            _state.value = ConnectionState.Error("Bluetooth HID not available on this build/device")
            Result.failure(IllegalStateException("Bluetooth HID not wired"))
        }
    }
    override suspend fun send(report: HidReport): Result<Unit> = realSink?.send(report)
        ?: Result.failure(IllegalStateException("Not connected"))
    override suspend fun releaseAll() { realSink?.releaseAll() }
    override suspend fun disconnect() { realSink?.disconnect(); _state.value = ConnectionState.Disconnected }
}

class ScriptStore(context: Context) {
    private val dir = File(context.filesDir, "scripts").also { it.mkdirs() }
    private val snapDir = File(context.filesDir, "snapshots").also { it.mkdirs() }
    private val _scripts = MutableStateFlow(listScripts())
    val scripts: StateFlow<List<ScriptFile>> = _scripts.asStateFlow()

    fun listScripts(): List<ScriptFile> = dir.listFiles { f -> f.isFile && f.extension == "keystrike" }
        ?.sortedByDescending { it.lastModified() }
        ?.map { ScriptFile(it.nameWithoutExtension, it.readText(), it.lastModified(), it) } ?: emptyList()

    fun refresh() { _scripts.value = listScripts() }

    fun save(name: String, content: String): ScriptFile {
        val safe = name.ifBlank { "untitled" }.replace(Regex("[^A-Za-z0-9._ -]"), "_")
        val file = File(dir, "$safe.keystrike")
        file.writeText(content)
        refresh()
        return ScriptFile(safe, content, file.lastModified(), file)
    }

    fun load(name: String): ScriptFile? {
        val safe = name.replace(Regex("[^A-Za-z0-9._ -]"), "_")
        val file = File(dir, "$safe.keystrike")
        return if (file.exists()) ScriptFile(safe, file.readText(), file.lastModified(), file) else null
    }

    fun delete(name: String) {
        val safe = name.replace(Regex("[^A-Za-z0-9._ -]"), "_")
        File(dir, "$safe.keystrike").delete()
        refresh()
    }

    fun rename(old: String, new: String) {
        val content = load(old)?.content ?: return
        val safeNew = new.replace(Regex("[^A-Za-z0-9._ -]"), "_")
        if (safeNew == old) return
        save(safeNew, content)
        if (safeNew != old) delete(old)
    }

    fun exportAll(target: File? = null): File {
        val out = target ?: File(dir.parentFile, "exports").also { it.mkdirs() }
        out.mkdirs()
        listScripts().forEach { File(out, "${it.name}.keystrike").writeText(it.content) }
        return out
    }

    fun importRaw(name: String, content: String): ScriptFile = save(name, content)

    fun snapshot(name: String, content: String): File {
        val safe = name.ifBlank { "untitled" }.replace(Regex("[^A-Za-z0-9._ -]"), "_")
        val ts = java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.US).format(java.util.Date())
        val f = File(snapDir, "${safe}_$ts.keystrike")
        f.writeText(content)
        return f
    }

    fun listSnapshots(): List<File> = snapDir.listFiles()?.sortedByDescending { it.lastModified() }?.toList() ?: emptyList()
}

data class ScriptFile(val name: String, val content: String, val modified: Long, val file: File)

data class SavedHost(val name: String, val address: String)

class HostStore(context: Context) {
    private val prefs = context.getSharedPreferences("keystrike_hosts", Context.MODE_PRIVATE)
    private val _hosts = MutableStateFlow(load())
    val hosts: StateFlow<List<SavedHost>> = _hosts.asStateFlow()

    private fun load(): List<SavedHost> {
        val raw = prefs.getString("hosts", "") ?: ""
        if (raw.isBlank()) return emptyList()
        return raw.lines().filter { it.contains("|") }.map {
            val p = it.split("|", limit = 2); SavedHost(p[0], p.getOrElse(1) { "" })
        }
    }
    private fun persist(list: List<SavedHost>) {
        prefs.edit().putString("hosts", list.joinToString("\n") { "${it.name}|${it.address}" }).apply()
        _hosts.value = list
    }
    fun add(name: String, address: String) {
        val list = _hosts.value.filterNot { it.address == address } + SavedHost(name, address)
        persist(list)
    }
    fun remove(address: String) { persist(_hosts.value.filterNot { it.address == address }) }
}

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("keystrike_settings", Context.MODE_PRIVATE)
    private val _layoutName = MutableStateFlow(prefs.getString("layout", "US") ?: "US")
    val layoutName: StateFlow<String> = _layoutName.asStateFlow()
    private val _defaultDelay = MutableStateFlow(prefs.getInt("default_delay", 50))
    val defaultDelay: StateFlow<Int> = _defaultDelay.asStateFlow()

    fun setLayout(name: String) { prefs.edit().putString("layout", name).apply(); _layoutName.value = name }
    fun setDefaultDelay(ms: Int) { prefs.edit().putInt("default_delay", ms).apply(); _defaultDelay.value = ms }
    fun layout(): Layout = Layouts.byName(_layoutName.value)
}
