package com.hidgamepad

import android.bluetooth.BluetoothDevice
import android.content.Context
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val PanelBlack = Color(0xFF0B0B0F)
private val PanelLine = Color(0xFF2C2C2E)
private val PanelText = Color(0xFFF2F2F7)
private val PanelSecondary = Color(0xFF9A9AA1)

/**
 * The expanded NotchPad. A handle strip on top collapses it; the body is either the touchpad
 * (when a host is connected) or only the setup steps that are actually missing.
 *
 * Any touch resets the idle clock, and eight seconds without one collapses the panel back to the
 * pill — that keeps a forgotten overlay from sitting on top of another app for ever.
 */
@Composable
fun IslandPanel(
    status: HidGamepadManager.Status,
    permissionGranted: Boolean,
    onStep: (IslandStep) -> Unit,
    onCollapse: () -> Unit,
    onConnect: (BluetoothDevice) -> Unit,
    bondedDevices: () -> List<BluetoothDevice>,
    onMouseState: (MouseState) -> Unit,
    onKeyboardState: (KeyboardState) -> Unit,
    onConsumerState: (ConsumerState) -> Unit,
    onReleaseAllInputs: () -> Unit,
    onOpenApp: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("hid_gamepad", Context.MODE_PRIVATE) }
    var lastTouch by remember { mutableStateOf(SystemClock.uptimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(500)
            if (islandCollapses(SystemClock.uptimeMillis() - lastTouch)) {
                onCollapse()
                break
            }
        }
    }

    val steps = islandSteps(status, permissionGranted)
    Column(
        Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(22.dp))
            .background(PanelBlack)
            // Initial pass: observe the touch for the idle clock without consuming it, so the
            // touchpad still receives the same events.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.isNotEmpty()) lastTouch = SystemClock.uptimeMillis()
                    }
                }
            },
    ) {
        HandleStrip(onCollapse)
        if (steps.isEmpty() && status is HidGamepadManager.Status.Connected) {
            GestureTouchpad(
                sensitivity = readFloatPref(prefs, "mouse_sensitivity", 1f),
                hostType = hostTypeFromStorage(prefs.getString("host_type", null)),
                hostConnected = true,
                hapticsEnabled = prefs.getBoolean("haptics_on", true),
                hapticsStrength = readFloatPref(prefs, "haptics_strength", 1f),
                onMouseState = onMouseState,
                onKeyboardState = onKeyboardState,
                onConsumerState = onConsumerState,
                modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 4.dp),
            )
        } else {
            SetupBody(
                steps = steps,
                status = status,
                permissionGranted = permissionGranted,
                onStep = onStep,
                onConnect = onConnect,
                bondedDevices = bondedDevices,
                onReleaseAllInputs = onReleaseAllInputs,
                onOpenApp = onOpenApp,
            )
        }
    }
}

/** Chrome, not a pad gesture: a one-finger drag on the pad is cursor movement. */
@Composable
private fun HandleStrip(onCollapse: () -> Unit) {
    var dragged by remember { mutableStateOf(0f) }
    val threshold = 24.dp
    Box(
        Modifier
            .fillMaxWidth()
            .height(28.dp)
            .pointerInput(Unit) {
                val limit = threshold.toPx()
                detectVerticalDragGestures(
                    onDragStart = { dragged = 0f },
                    onDragEnd = { if (dragged < -limit) onCollapse() },
                    onDragCancel = { dragged = 0f },
                ) { change, amount ->
                    dragged += amount
                    change.consume()
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .width(44.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(PanelLine),
        )
    }
}

@Composable
private fun SetupBody(
    steps: List<IslandStep>,
    status: HidGamepadManager.Status,
    permissionGranted: Boolean,
    onStep: (IslandStep) -> Unit,
    onConnect: (BluetoothDevice) -> Unit,
    bondedDevices: () -> List<BluetoothDevice>,
    onReleaseAllInputs: () -> Unit,
    onOpenApp: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when {
            status is HidGamepadManager.Status.Unsupported -> {
                Text("This phone cannot act as a Bluetooth HID device", color = PanelText, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text("There is nothing to set up: the Bluetooth stack here does not support HID Device.", color = PanelSecondary, fontSize = 12.sp)
            }
            IslandStep.BLUETOOTH in steps -> {
                StepTitle("Turn on Bluetooth")
                Text("NotchPad reaches the host over Bluetooth, and it is switched off.", color = PanelSecondary, fontSize = 12.sp)
                Button(onClick = { onStep(IslandStep.BLUETOOTH) }, modifier = Modifier.height(48.dp)) {
                    Text("Turn on Bluetooth")
                }
            }
            IslandStep.HID in steps -> {
                StepTitle("Enable HID")
                Text(
                    if (permissionGranted) {
                        "The HID device is not registered, so nothing can connect to it yet."
                    } else {
                        "The Bluetooth permission has to be granted in the app before HID can start."
                    },
                    color = PanelSecondary,
                    fontSize = 12.sp,
                )
                Button(onClick = { onStep(IslandStep.HID) }, modifier = Modifier.height(48.dp)) {
                    Text(if (permissionGranted) "Enable HID" else "Finish setup in the app")
                }
            }
            IslandStep.HOST in steps -> {
                StepTitle("Choose your host")
                val devices = remember(steps) { runCatching { bondedDevices() }.getOrDefault(emptyList()) }
                Text(
                    if (devices.isEmpty()) {
                        "No paired devices yet. Pair this phone from the other device's Bluetooth settings."
                    } else {
                        "Tap the device to connect."
                    },
                    color = PanelSecondary,
                    fontSize = 12.sp,
                )
                for (device in devices.take(4)) {
                    // The list only shows when BLUETOOTH_CONNECT is granted, but the host can
                    // still refuse the name — a fallback label beats a crash either way.
                    val name = try {
                        device.name ?: "Paired device"
                    } catch (_: SecurityException) {
                        "Paired device"
                    }
                    Button(
                        onClick = { onConnect(device) },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text(name) }
                }
                if (status is HidGamepadManager.Status.Connecting) {
                    Text("Connecting to ${status.deviceName}…", color = PanelSecondary, fontSize = 12.sp)
                }
            }
            else -> {
                StepTitle("Not connected")
                Text("Open the controller app to check the Bluetooth state.", color = PanelSecondary, fontSize = 12.sp)
            }
        }
        TextButton(onClick = { onReleaseAllInputs(); onOpenApp() }) { Text("Open controller app") }
    }
}

@Composable
private fun StepTitle(text: String) {
    Text(text, color = PanelText, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
}
