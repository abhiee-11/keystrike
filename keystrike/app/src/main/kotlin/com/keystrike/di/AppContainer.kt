package com.keystrike.di

import android.content.Context
import com.keystrike.execution.ExecutionEngine
import com.keystrike.hid.BluetoothHidSink
import com.keystrike.hid.ConnectionState
import com.keystrike.hid.HostDevice
import com.keystrike.hid.HidReport
import com.keystrike.hid.HidSink
import com.keystrike.hidtesting.RecordingSink
import com.keystrike.hostregistry.HostRegistryCodec
import com.keystrike.hostregistry.SavedHost
import com.keystrike.projects.ProjectNaming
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
    val history = RunHistoryStore(context)
    val queue = QueueStore(context)
    val backups = BackupManager(context)
    val extensions = ExtensionStore(context)

    init {
        settings.extensionLayouts = { extensions.layouts() }
    }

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
        val safe = ProjectNaming.sanitize(name)
        val file = File(dir, "$safe.keystrike")
        file.writeText(content)
        refresh()
        return ScriptFile(safe, content, file.lastModified(), file)
    }

    fun load(name: String): ScriptFile? {
        val safe = ProjectNaming.sanitize(name)
        val file = File(dir, "$safe.keystrike")
        return if (file.exists()) ScriptFile(safe, file.readText(), file.lastModified(), file) else null
    }

    fun delete(name: String) {
        val safe = ProjectNaming.sanitize(name)
        File(dir, "$safe.keystrike").delete()
        refresh()
    }

    fun rename(old: String, new: String) {
        val content = load(old)?.content ?: return
        val safeNew = ProjectNaming.sanitize(new)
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
        val safe = ProjectNaming.sanitize(name)
        val ts = java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.US).format(java.util.Date())
        val f = File(snapDir, "${safe}_$ts.keystrike")
        f.writeText(content)
        return f
    }

    fun listSnapshots(): List<File> = snapDir.listFiles()?.sortedByDescending { it.lastModified() }?.toList() ?: emptyList()
}

data class ScriptFile(val name: String, val content: String, val modified: Long, val file: File)

class HostStore(context: Context) {
    private val prefs = context.getSharedPreferences("keystrike_hosts", Context.MODE_PRIVATE)
    private val _hosts = MutableStateFlow(load())
    val hosts: StateFlow<List<SavedHost>> = _hosts.asStateFlow()

    private fun load(): List<SavedHost> =
        HostRegistryCodec.decode(prefs.getString("hosts", "") ?: "")

    private fun persist(list: List<SavedHost>) {
        prefs.edit().putString("hosts", HostRegistryCodec.encode(list)).apply()
        _hosts.value = list
    }

    fun add(name: String, address: String) {
        if (!HostRegistryCodec.isMacAddress(address)) return
        persist(HostRegistryCodec.upsert(_hosts.value, SavedHost(name.ifBlank { address }, address)))
    }

    fun remove(address: String) { persist(HostRegistryCodec.remove(_hosts.value, address)) }
}

class QueueStore(context: Context) {
    private val prefs = context.getSharedPreferences("keystrike_queue", Context.MODE_PRIVATE)
    private val _items = MutableStateFlow(load())
    val items: StateFlow<List<String>> = _items.asStateFlow()
    private fun load(): List<String> =
        prefs.getString("items", "")?.lines()?.filter { it.isNotBlank() } ?: emptyList()
    private fun persist(v: List<String>) {
        prefs.edit().putString("items", v.joinToString("\n")).apply()
        _items.value = v
    }
    fun add(name: String) { if (!_items.value.contains(name)) persist(_items.value + name) }
    fun remove(name: String) { persist(_items.value - name) }
    fun move(index: Int, delta: Int) {
        val list = _items.value.toMutableList()
        val to = index + delta
        if (index in list.indices && to in list.indices) {
            val t = list[index]; list[index] = list[to]; list[to] = t; persist(list)
        }
    }
    fun clear() = persist(emptyList())
}

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("keystrike_settings", Context.MODE_PRIVATE)
    private val _layoutName = MutableStateFlow(prefs.getString("layout", "US") ?: "US")
    val layoutName: StateFlow<String> = _layoutName.asStateFlow()
    private val _defaultDelay = MutableStateFlow(prefs.getInt("default_delay", 50))
    val defaultDelay: StateFlow<Int> = _defaultDelay.asStateFlow()
    private val _osProfile = MutableStateFlow(prefs.getString("os_profile", "UNIVERSAL") ?: "UNIVERSAL")
    val osProfile: StateFlow<String> = _osProfile.asStateFlow()
    private val _consoleFont = MutableStateFlow(prefs.getInt("console_font", 12))
    val consoleFont: StateFlow<Int> = _consoleFont.asStateFlow()
    private val _consoleColor = MutableStateFlow(prefs.getString("console_color", "amber") ?: "amber")
    val consoleColor: StateFlow<String> = _consoleColor.asStateFlow()

    var extensionLayouts: () -> List<Layout> = { emptyList() }

    fun setLayout(name: String) { prefs.edit().putString("layout", name).apply(); _layoutName.value = name }
    fun setDefaultDelay(ms: Int) { prefs.edit().putInt("default_delay", ms).apply(); _defaultDelay.value = ms }
    fun setOsProfile(p: String) { prefs.edit().putString("os_profile", p).apply(); _osProfile.value = p }
    fun setConsoleFont(size: Int) { prefs.edit().putInt("console_font", size).apply(); _consoleFont.value = size }
    fun setConsoleColor(name: String) { prefs.edit().putString("console_color", name).apply(); _consoleColor.value = name }

    fun layout(): Layout =
        extensionLayouts().firstOrNull { it.name.equals(_layoutName.value, true) }
            ?: Layouts.byName(_layoutName.value)

    fun allLayoutNames(): List<String> = Layouts.all.map { it.name } + extensionLayouts().map { it.name }
}
