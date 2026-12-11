package com.hidgamepad

import android.bluetooth.BluetoothDevice
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hidgamepad.payload.PayloadCompile
import com.hidgamepad.payload.PayloadManual
import com.hidgamepad.payload.PayloadRunner
import com.hidgamepad.payload.PayloadScript
import com.hidgamepad.payload.ScriptUndo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Keystrike: a script of keystrokes sent to the host the controller is already paired
 * with.
 *
 * Portrait only, and only here: the controller is locked to landscape in the manifest and must not
 * be recreated on a layout change, so the feature gets its own activity instead of flipping
 * [MainActivity]'s orientation.
 *
 * It reuses the one registered composite HID profile through [HidGamepadManager.updateKeyboard]
 * (and [HidGamepadManager.sendRawKeyboardReport] for RAW). Registering a second descriptor would
 * make every host re-pair.
 */
class PayloadActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val manager = HidRuntime.get(this)
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)

        setContent {
            PayloadScreen(
                manager = manager,
                initialScript = prefs.getString(KEY_SCRIPT, null) ?: PayloadScript.DEFAULT,
                initialDryRun = prefs.getBoolean(KEY_DRY_RUN, false),
                initialLogBytes = prefs.getBoolean(KEY_LOG_BYTES, false),
                onScriptChange = { prefs.edit().putString(KEY_SCRIPT, it).apply() },
                onDryRunChange = { prefs.edit().putBoolean(KEY_DRY_RUN, it).apply() },
                onLogBytesChange = { prefs.edit().putBoolean(KEY_LOG_BYTES, it).apply() },
                onClose = { finish() },
            )
        }
    }

    override fun onDestroy() {
        // Leaving the screen must never strand a held key on the host. The runner releases on every
        // exit path; this covers the activity being closed while nothing is running.
        runCatching { HidRuntime.manager?.updateKeyboard(KeyboardState()) }
        super.onDestroy()
    }

    private companion object {
        const val PREFS = "payload"
        const val KEY_SCRIPT = "script"
        const val KEY_DRY_RUN = "dry_run"
        const val KEY_LOG_BYTES = "log_bytes"
    }
}

@Composable
internal fun PayloadScreen(
    manager: HidGamepadManager,
    initialScript: String,
    initialDryRun: Boolean,
    initialLogBytes: Boolean,
    onScriptChange: (String) -> Unit,
    onDryRunChange: (Boolean) -> Unit,
    onLogBytesChange: (Boolean) -> Unit,
    onClose: () -> Unit,
    hidEnabled: Boolean? = null,
    onHidEnabledChange: ((Boolean) -> Unit)? = null,
) {
    val status by manager.status.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val log = remember { mutableStateListOf<String>() }
    val logScroll = rememberScrollState()

    var script by remember { mutableStateOf(initialScript) }
    var dryRun by remember { mutableStateOf(initialDryRun) }
    var logBytes by remember { mutableStateOf(initialLogBytes) }
    var running by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<Job?>(null) }
    var showHelp by remember { mutableStateOf(false) }
    var showDevices by remember { mutableStateOf(false) }

    val undo = remember { ScriptUndo() }
    // Undo is not Compose state, so mirror its availability for the button.
    var canUndo by remember { mutableStateOf(false) }

    fun applyScript(next: String) {
        if (next == script) return
        undo.record(script)
        canUndo = undo.canUndo
        script = next
        onScriptChange(next)
    }

    val logLine: suspend (String) -> Unit = { message ->
        withContext(Dispatchers.Main) {
            if (log.size >= MAX_LOG_LINES) log.removeRange(0, log.size - MAX_LOG_LINES + 1)
            log.add(message)
        }
    }

    LaunchedEffect(log.size) { logScroll.animateScrollTo(logScroll.maxValue) }

    fun appendLine(message: String) {
        if (log.size >= MAX_LOG_LINES) log.removeRange(0, log.size - MAX_LOG_LINES + 1)
        log.add(message)
    }

    fun copyReference() {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(
            ClipData.newPlainText("Keystrike reference", PayloadManual.text),
        )
        // Android 13 and later show the system's own copy confirmation.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(context, "Reference copied", Toast.LENGTH_SHORT).show()
        }
    }

    fun run() {
        if (running) return
        when (val compiled = PayloadScript.compile(script)) {
            is PayloadCompile.Rejected -> {
                log.clear()
                appendLine("Not run â€” fix ${compiled.problems.size} line(s):")
                compiled.problems.forEach { appendLine("  line ${it.line}: ${it.message}") }
            }

            is PayloadCompile.Ready -> {
                val connected = manager.status.value is HidGamepadManager.Status.Connected
                if (!dryRun && !connected) {
                    appendLine("Not connected. Connect a host on the controller screen, or switch dry run on.")
                    return
                }
                running = true
                log.clear()
                appendLine(
                    if (dryRun) "Dry run â€” ${compiled.keyCount} step(s), nothing is sent"
                    else "Sending ${compiled.keyCount} step(s) to the hostâ€¦",
                )
                job = scope.launch(Dispatchers.IO) {
                    var reports = 0
                    val runner = PayloadRunner(
                        send = { state ->
                            val report = state.encodeReport()
                            if (dryRun) {
                                reports++
                                if (logBytes) logLine("> " + hex(report))
                            } else {
                                // The manager's report path assumes the main thread.
                                withContext(Dispatchers.Main) { manager.updateKeyboard(state) }
                                reports++
                                if (logBytes) logLine("> " + hex(report))
                            }
                        },
                        sendRaw = { bytes ->
                            if (dryRun) {
                                reports++
                                if (logBytes) logLine("> " + hex(bytes))
                            } else {
                                val accepted = withContext(Dispatchers.Main) {
                                    manager.sendRawKeyboardReport(bytes)
                                }
                                if (accepted) {
                                    reports++
                                    if (logBytes) logLine("> " + hex(bytes))
                                } else {
                                    logLine("RAW dropped â€” host not connected")
                                }
                            }
                        },
                    )
                    val startedAt = SystemClock.elapsedRealtime()
                    try {
                        val sent = runner.run(compiled.events) { logLine(it) }
                        val elapsed = SystemClock.elapsedRealtime() - startedAt
                        logLine(
                            if (dryRun) "DONE â€” $sent step(s), $reports report(s), ${elapsed}ms"
                            else "DONE â€” $sent step(s) sent, ${elapsed}ms",
                        )
                    } catch (cancelled: CancellationException) {
                        logLine("STOPPED â€” keys released")
                        throw cancelled
                    } catch (error: Throwable) {
                        logLine("FAILED â€” ${error.message ?: error.javaClass.simpleName}")
                    } finally {
                        withContext(NonCancellable + Dispatchers.Main) { running = false }
                    }
                }
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(PadColors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "KEYSTRIKE",
                color = PadColors.accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
            )
            Box(Modifier.weight(1f))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PadOutlinedButton(
                    onClick = { showHelp = true },
                    modifier = Modifier.height(32.dp),
                ) {
                    Text("Commands", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }
                PadOutlinedButton(
                    onClick = { copyReference() },
                    accent = true,
                    modifier = Modifier.height(32.dp),
                ) {
                    Text("Copy", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }
                PadOutlinedButton(
                    onClick = onClose,
                    modifier = Modifier.height(32.dp),
                ) {
                    Text("Close", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }
            }
        }

        if (hidEnabled != null && onHidEnabledChange != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(PadColors.surface, RoundedCornerShape(10.dp))
                    .border(1.dp, PadColors.border, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "HID controller: ${if (hidEnabled) "ON" else "OFF"}",
                    color = PadColors.secondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.weight(1f),
                )
                HidMasterSwitch(checked = hidEnabled, onCheckedChange = onHidEnabledChange)
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .clickable { showDevices = true },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                statusLabel(status),
                modifier = Modifier.weight(1f),
                color = if (status is HidGamepadManager.Status.Connected) {
                    PadColors.connected
                } else {
                    PadColors.secondary
                },
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
            )
            Text(
                "Choose host â–¾",
                color = PadColors.accent,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
            )
        }

        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(PadColors.surface, RoundedCornerShape(10.dp))
                .border(1.dp, PadColors.border, RoundedCornerShape(10.dp))
                .padding(10.dp),
        ) {
            BasicTextField(
                value = script,
                onValueChange = { applyScript(it) },
                modifier = Modifier.fillMaxSize(),
                textStyle = TextStyle(
                    color = PadColors.text,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontFamily = FontFamily.Monospace,
                ),
                cursorBrush = SolidColor(PadColors.accent),
            )
        }

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = { run() },
                enabled = !running,
                modifier = Modifier.height(40.dp),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, PadColors.accent),
            ) { Text("Run") }
            PadOutlinedButton(
                onClick = { job?.cancel() },
                enabled = running,
                modifier = Modifier.height(40.dp),
            ) { Text("Stop") }
            PadOutlinedButton(
                onClick = {
                    undo.undo()?.let {
                        script = it
                        onScriptChange(it)
                        canUndo = undo.canUndo
                    }
                },
                enabled = canUndo && !running,
                modifier = Modifier.height(40.dp),
            ) { Text("Undo") }
            PadOutlinedButton(
                onClick = { applyScript("") },
                enabled = script.isNotEmpty() && !running,
                modifier = Modifier.height(40.dp),
            ) { Text("Clear") }
        }

        // Two full-width rows: four controls plus two switches on one line overflow a 360dp
        // portrait screen, which clipped the second switch.
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Dry run", color = PadColors.secondary, fontSize = 11.sp)
            Switch(
                checked = dryRun,
                onCheckedChange = {
                    dryRun = it
                    onDryRunChange(it)
                },
                enabled = !running,
            )
            Box(Modifier.weight(1f))
            Text("Log bytes", color = PadColors.secondary, fontSize = 11.sp)
            Switch(
                checked = logBytes,
                onCheckedChange = {
                    logBytes = it
                    onLogBytesChange(it)
                },
            )
        }

        Box(
            Modifier
                .fillMaxWidth()
                .height(112.dp)
                .background(PadColors.surface, RoundedCornerShape(10.dp))
                .border(1.dp, PadColors.border, RoundedCornerShape(10.dp))
                .padding(8.dp)
                .verticalScroll(logScroll),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (log.isEmpty()) {
                    Text(
                        "# comment, TEXT, KEY, KEYCODE, COMBO, KEYDOWN, KEYUP, RAW,\n" +
                            "WAIT, REPEAT, DEFAULT_DELAY â€” Commands explains each one.",
                        color = PadColors.secondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                }
                log.forEach { line ->
                    Text(
                        line,
                        color = PadColors.secondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
        }
    }

    if (showHelp) {
        AlertDialog(
            onDismissRequest = { showHelp = false },
            containerColor = PadColors.surface,
            titleContentColor = PadColors.text,
            textContentColor = PadColors.secondary,
            title = {
                Text(
                    "Keystrike commands",
                    color = PadColors.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (command in PayloadManual.commands) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                command.syntax,
                                color = PadColors.accent,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                            Text(
                                command.summary,
                                color = PadColors.secondary,
                                fontSize = 11.sp,
                            )
                        }
                    }
                    Text(
                        "KEY NAMES",
                        color = PadColors.text,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace,
                    )
                    Text(
                        PayloadManual.keyNames,
                        color = PadColors.secondary,
                        fontSize = 11.sp,
                    )
                    Text(
                        "RUBBER DUCKY SCRIPT COMPATIBILITY",
                        color = PadColors.text,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace,
                    )
                    PayloadManual.duckyCompatibility.forEach { line ->
                        Text(line, color = PadColors.secondary, fontSize = 10.sp)
                    }
                    Text(
                        "HOST SHORTCUTS",
                        color = PadColors.text,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace,
                    )
                    for (host in PayloadManual.hosts) {
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                "${host.host} Â· GUI = ${host.guiKey}",
                                color = PadColors.accent,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                            Text(
                                "lock ${host.lock} Â· terminal ${host.terminal}",
                                color = PadColors.secondary,
                                fontSize = 10.sp,
                            )
                        }
                    }
                    Text(
                        "CONNECTION",
                        color = PadColors.text,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace,
                    )
                    PayloadManual.connectionSteps.forEachIndexed { index, step ->
                        Text(
                            "${index + 1}. $step",
                            color = PadColors.secondary,
                            fontSize = 10.sp,
                        )
                    }
                    PayloadManual.pairingLines.forEach { line ->
                        Text(line, color = PadColors.secondary, fontSize = 10.sp)
                    }
                    PayloadManual.connectionNotes.forEach { note ->
                        Text("- $note", color = PadColors.secondary, fontSize = 10.sp)
                    }
                    Text(
                        "Copy asks an AI to confirm the host (Windows, macOS or Linux) and the " +
                            "host's keyboard layout before writing a script.",
                        color = PadColors.secondary,
                        fontSize = 10.sp,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { copyReference() },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, PadColors.accent),
                ) { Text("Copy reference") }
            },
            dismissButton = {
                PadOutlinedButton(onClick = { showHelp = false }) { Text("Close") }
            },
        )
    }

    if (showDevices) {
        // Rebuilt each time the sheet opens so a host paired in the meantime appears. The same
        // filter the controller's Devices sheet uses: Computer/Phone classes, not headsets.
        val bonded = remember(showDevices) { plausibleHosts(manager.bondedDevices()) }
        val connectedName = (status as? HidGamepadManager.Status.Connected)?.deviceName
        AlertDialog(
            onDismissRequest = { showDevices = false },
            containerColor = PadColors.surface,
            titleContentColor = PadColors.text,
            textContentColor = PadColors.secondary,
            title = {
                Text(
                    "Choose host",
                    color = PadColors.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (bonded.isEmpty()) {
                        Text(
                            "No bonded hosts. Turn Bluetooth on, then pair the phone from the " +
                                "controller screen: Devices.",
                            color = PadColors.secondary,
                            fontSize = 11.sp,
                        )
                    } else {
                        for (device in bonded) {
                            val name = manager.deviceName(device)
                            val isConnected = connectedName != null && connectedName == name
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        manager.connect(device)
                                        showDevices = false
                                    }
                                    .padding(vertical = 10.dp, horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    name,
                                    modifier = Modifier.weight(1f),
                                    color = if (isConnected) PadColors.connected else PadColors.text,
                                    fontSize = 13.sp,
                                    fontFamily = FontFamily.Monospace,
                                )
                                Text(
                                    if (isConnected) "Connected" else "Connect",
                                    color = PadColors.accent,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                    }
                    Text(
                        "Pair new hosts from your Bluetooth settings.",
                        color = PadColors.secondary,
                        fontSize = 10.sp,
                    )
                }
            },
            confirmButton = {
                PadOutlinedButton(onClick = { showDevices = false }) { Text("Close") }
            },
        )
    }
}

/**
 * Action button with a visible outline: this screen's secondary actions (Commands, Copy, Close,
 * Stop) were plain text buttons and did not read as buttons at all.
 */
@Composable
private fun PadOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accent: Boolean = false,
    content: @Composable () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (accent) PadColors.accent else PadColors.border),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = if (accent) PadColors.accent else PadColors.text,
            disabledContentColor = PadColors.secondary,
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
    ) { content() }
}

private fun hex(bytes: ByteArray): String =
    bytes.joinToString(" ") { "%02X".format(it) }

private const val MAX_LOG_LINES = 200

