package com.hidgamepad

import kotlin.math.roundToInt

/**
 * Which HID descriptor the phone registers. The host caches the descriptor at pairing
 * time, so a profile is fixed until the user re-pairs.
 */
enum class HidProfile {
    /** Keyboard + mouse + gamepad + consumer over one link. The Android/tablet profile. */
    COMPOSITE,

    /**
     * A dedicated gamepad whose buttons and axes follow the W3C standard layout, so
     * DirectInput hosts expose a real gamepad.
     */
    GAMEPAD_ONLY,
}

/** The gamepad-only report: 2 button bytes, four 16-bit axes, two trigger bytes, one hat. */
const val GAMEPAD_ONLY_REPORT_SIZE = 13

/**
 * The profile the host was last paired with, read from storage.
 *
 * A host caches its descriptor at pairing. Preserve an old gamepad-only pairing until the
 * person explicitly confirms that it was re-paired; otherwise an app update would send a
 * 9-byte composite report to a host that still expects the 13-byte gamepad-only report.
 */
fun pairedProfileFromStorage(name: String?, selected: HidProfile): HidProfile =
    name?.let { runCatching { HidProfile.valueOf(it) }.getOrNull() } ?: selected

/**
 * The order the host expects the gamepad's buttons in, inside the shared 9-byte report.
 *
 * Both hosts map buttons positionally, but they disagree about the positions: Android's kernel
 * wants this app's canonical order (A, B, _, X, Y …), while Windows/DirectInput expects the
 * W3C standard layout (A, B, X, Y …). This used to be solved by registering a second,
 * gamepad-only descriptor for Windows — which silently made the mouse, the keyboard and the
 * WASD page dead there, because that descriptor has no such collections. The ordering is a
 * property of the *report*, not of the descriptor, so it is applied here instead.
 */
enum class ButtonOrder { POSITIONAL, W3C }

fun buttonOrderForHostType(hostType: HostType): ButtonOrder = when (hostType) {
    HostType.ANDROID -> ButtonOrder.POSITIONAL
    // Anything we cannot identify gets the desktop convention: a generic HID host is far more
    // likely a Windows/Mac/Linux box than an Android one, and a gamepad report in the wrong
    // order scrambles the buttons on a host the user cannot fix from the phone.
    HostType.WINDOWS, HostType.OTHER -> ButtonOrder.W3C
}

/**
 * The HID descriptor the phone registers. Every host gets the composite descriptor
 * (keyboard + mouse + gamepad + consumer), so no controller page is ever dead on a host that
 * speaks HID: a Windows PC gets a working mouse, keyboard and WASD page as well as the
 * gamepad, and Android keeps the same descriptor it always had.
 *
 * Windows-specific gamepad behaviour is handled by [buttonOrderForHostType], not by
 * registering a different descriptor, so switching host type never requires a re-pair.
 */
fun profileForHostType(hostType: HostType): HidProfile = HidProfile.COMPOSITE

/** Maps a canonical button bit to its W3C standard-layout wire bit, or -1 if unmapped. */
fun w3cWireBit(canonicalBit: Int): Int = when (canonicalBit) {
    Btn.A -> 0
    Btn.B -> 1
    Btn.X -> 2
    Btn.Y -> 3
    Btn.L1 -> 4
    Btn.R1 -> 5
    Btn.SELECT -> 8
    Btn.START -> 9
    Btn.L3 -> 10
    Btn.R3 -> 11
    Btn.MODE -> 12
    else -> -1
}

/** The whole button mask re-expressed in W3C positions; unmapped buttons have no slot. */
fun w3cButtons(buttons: Int): Int {
    var wire = 0
    for (bit in 0..15) {
        if (buttons and (1 shl bit) == 0) continue
        val position = w3cWireBit(bit)
        if (position >= 0) wire = wire or (1 shl position)
    }
    return wire
}

/**
 * True when the profile the host type derives is not the one the host was paired with.
 *
 * The host caches the report descriptor at pairing time, so a host-type change only takes
 * effect after the user removes the phone and pairs it again. Until then the app has to
 * say so, or the user sees "nothing changed" and concludes the feature is broken.
 */
fun profileNeedsRepair(current: HidProfile, registered: HidProfile): Boolean =
    current != registered

/** The descriptor the phone registers for the given profile. */
fun descriptorFor(profile: HidProfile): ByteArray = when (profile) {
    HidProfile.COMPOSITE -> COMBINED_HID_DESCRIPTOR
    HidProfile.GAMEPAD_ONLY -> GAMEPAD_ONLY_DESCRIPTOR
}

/**
 * The Bluetooth HID subclass the phone registers with.
 *
 * The composite profile uses SUBCLASS1_NONE so the descriptor speaks for itself: Android's
 * InputReader then reads each collection separately instead of collapsing them under
 * GAMEPAD, which is what suppressed SOURCE_MOUSE. The gamepad-only profile uses
 * SUBCLASS2_GAMEPAD, because a device that carries nothing but a gamepad should say so.
 */
fun subclassFor(profile: HidProfile): Byte = when (profile) {
    HidProfile.COMPOSITE -> 0x00
    HidProfile.GAMEPAD_ONLY -> 0x02
}

/** The report the phone sends for the given profile and host button order. */
fun reportFor(profile: HidProfile, order: ButtonOrder, state: GamepadState): ByteArray = when (profile) {
    HidProfile.COMPOSITE -> state.encodeReport(order)
    HidProfile.GAMEPAD_ONLY -> encodeGamepadOnlyReport(state)
}

/**
 * The report to send for the current inputs.
 *
 * [paired] is the descriptor the host actually cached. [selected] is retained as an explicit
 * parameter to document that a changed selection does not take effect until re-pairing.
 */
fun reportForHost(
    selected: HidProfile,
    paired: HidProfile,
    order: ButtonOrder,
    state: GamepadState,
): ByteArray {
    // Keep selected in the contract: callers must make an intentional re-pair decision rather
    // than accidentally sending whatever descriptor the settings screen currently shows.
    @Suppress("UNUSED_VARIABLE") val selectedForPairing = selected
    return reportFor(paired, order, state)
}

/**
 * Encodes a gamepad snapshot into the gamepad-only report.
 *
 * The button bytes follow the W3C standard layout, so a browser's Gamepad API and
 * DirectInput both see a conventional gamepad. The axes are X, Y, Rx, Ry then the two
 * triggers, which is the order the standard layout expects.
 */
fun encodeGamepadOnlyReport(state: GamepadState): ByteArray {
    val wireButtons = w3cButtons(state.buttons)
    return byteArrayOf(
        (wireButtons and 0xFF).toByte(),
        ((wireButtons shr 8) and 0xFF).toByte(),
        *axisWord(state.lx),
        *axisWord(state.ly),
        *axisWord(state.rx),
        *axisWord(state.ry),
        triggerByte(state.lt),
        triggerByte(state.rt),
        (state.hat and 0x0F).toByte(),
    )
}

/** -1..1 -> signed 16-bit word, low byte first. */
private fun axisWord(v: Float): ByteArray {
    val scaled = (v * 32767f).roundToInt().coerceIn(-32767, 32767)
    val bits = scaled and 0xFFFF
    return byteArrayOf((bits and 0xFF).toByte(), ((bits shr 8) and 0xFF).toByte())
}

/**
 * A gamepad-only descriptor: one gamepad collection whose buttons and axes follow the
 * W3C standard layout.
 *
 * A host derives a gamepad's identity from its collection order and button order. The
 * composite descriptor puts the keyboard and the mouse first and the gamepad's buttons in
 * Android's positional order, so no host can derive a standard layout from it. This
 * descriptor exists to be the only thing in the device.
 */
val GAMEPAD_ONLY_DESCRIPTOR: ByteArray = intArrayOf(
        // ================= Gamepad collection (report ID 3) =================
        0x05, 0x01,       // Usage Page (Generic Desktop)
        0x09, 0x05,       // Usage (Gamepad)
        0xA1, 0x01,       // Collection (Application)
        0x85, 0x03,       //   Report ID (3)

        // --- 16 buttons: bits 0-15 (report bytes 0-1), W3C standard order ---
        0x05, 0x09,       //   Usage Page (Button)
        0x19, 0x01,       //   Usage Minimum (Button 1)
        0x29, 0x10,       //   Usage Maximum (Button 16)
        0x15, 0x00,       //   Logical Minimum (0)
        0x25, 0x01,       //   Logical Maximum (1)
        0x95, 0x10,       //   Report Count (16)
        0x75, 0x01,       //   Report Size (1)
        0x81, 0x02,       //   Input (Data, Variable, Absolute)

        // --- signed 16-bit sticks: X, Y (left), Rx, Ry (right) ---
        0x05, 0x01,       //   Usage Page (Generic Desktop)
        0x09, 0x30,       //   Usage (X)
        0x09, 0x31,       //   Usage (Y)
        0x09, 0x33,       //   Usage (Rx)
        0x09, 0x34,       //   Usage (Ry)
        0x16, 0x80, 0x80, //   Logical Minimum (-32768)
        0x26, 0xFF, 0x7F, //   Logical Maximum (32767)
        0x75, 0x10,       //   Report Size (16)
        0x95, 0x04,       //   Report Count (4)
        0x81, 0x02,       //   Input (Data, Variable, Absolute)

        // --- analog triggers on Generic Desktop Z and Rz (report bytes 10-11) ---
        0x09, 0x32,       //   Usage (Z)
        0x09, 0x35,       //   Usage (Rz)
        0x15, 0x00,       //   Logical Minimum (0)
        0x26, 0xFF, 0x00, //   Logical Maximum (255)
        0x75, 0x08,       //   Report Size (8)
        0x95, 0x02,       //   Report Count (2)
        0x81, 0x02,       //   Input (Data, Variable, Absolute)

        // --- hat switch: low nibble of byte 12 ---
        0x09, 0x39,       //   Usage (Hat switch)
        0x15, 0x00,       //   Logical Minimum (0)
        0x25, 0x07,       //   Logical Maximum (7)
        0x35, 0x00,       //   Physical Minimum (0 deg)
        0x46, 0x3B, 0x01, //   Physical Maximum (315 deg)
        0x65, 0x14,       //   Unit (English degrees)
        0x75, 0x04,       //   Report Size (4)
        0x95, 0x01,       //   Report Count (1)
        0x81, 0x42,       //   Input (Data, Variable, Absolute, Null State)
        0x65, 0x00,       //   Unit (None)
        0x75, 0x04,       //   Report Size (4)
        0x95, 0x01,       //   Report Count (1)
        0x81, 0x03,       //   Input (Constant, Variable, Absolute)

        0xC0,             // End Collection
).map { it.toByte() }.toByteArray()
