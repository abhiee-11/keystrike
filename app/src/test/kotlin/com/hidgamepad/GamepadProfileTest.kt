package com.hidgamepad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GamepadProfileTest {

    @Test
    fun `gamepad only report is thirteen bytes`() {
        // The constant is the contract, so pin it literally and tie the encoder to it:
        // the two must not drift apart.
        assertEquals(13, GAMEPAD_ONLY_REPORT_SIZE)
        assertEquals(GAMEPAD_ONLY_REPORT_SIZE, encodeGamepadOnlyReport(GamepadState()).size)
    }

    @Test
    fun `gamepad only report puts the buttons in the w3c standard order`() {
        // W3C standard layout: 0=A 1=B 2=X 3=Y 4=L1 5=R1 8=SELECT 9=START 10=L3 11=R3 12=MODE
        val state = GamepadState(buttons = 1 shl Btn.X)
        val report = encodeGamepadOnlyReport(state)
        assertEquals(0b0000_0100, report[0].toInt() and 0xFF)
    }

    @Test
    fun `every canonical button reaches a distinct w3c wire bit`() {
        val canonical = listOf(
            Btn.A, Btn.B, Btn.X, Btn.Y, Btn.L1, Btn.R1,
            Btn.SELECT, Btn.START, Btn.L3, Btn.R3, Btn.MODE,
        )
        val wires = canonical.map { w3cWireBit(it) }
        assertEquals(wires.size, wires.toSet().size)
        assertEquals(0, w3cWireBit(Btn.A))
        assertEquals(1, w3cWireBit(Btn.B))
        assertEquals(2, w3cWireBit(Btn.X))
        assertEquals(3, w3cWireBit(Btn.Y))
        assertEquals(4, w3cWireBit(Btn.L1))
        assertEquals(5, w3cWireBit(Btn.R1))
        assertEquals(8, w3cWireBit(Btn.SELECT))
        assertEquals(9, w3cWireBit(Btn.START))
        assertEquals(10, w3cWireBit(Btn.L3))
        assertEquals(11, w3cWireBit(Btn.R3))
        assertEquals(12, w3cWireBit(Btn.MODE))
    }

    @Test
    fun `sticks are signed sixteen bit and centred at zero`() {
        val report = encodeGamepadOnlyReport(GamepadState(lx = 0f, ly = 0f))
        assertEquals(0, report[2].toInt())
        assertEquals(0, report[3].toInt())
        assertEquals(0, report[4].toInt())
        assertEquals(0, report[5].toInt())
    }

    @Test
    fun `right stick is at axes two and three`() {
        val report = encodeGamepadOnlyReport(GamepadState(rx = 1f, ry = -1f))
        assertEquals(32767, axisWord(report, 6))
        assertEquals(-32767, axisWord(report, 8))
    }

    @Test
    fun `triggers are unsigned bytes at bytes ten and eleven`() {
        val report = encodeGamepadOnlyReport(GamepadState(lt = 1f, rt = 0f))
        assertEquals(255, report[10].toInt() and 0xFF)
        assertEquals(0, report[11].toInt() and 0xFF)
    }

    @Test
    fun `the descriptor declares a gamepad collection and no keyboard`() {
        val text = GAMEPAD_ONLY_DESCRIPTOR.toHex()
        assertTrue("usage page generic desktop", text.contains("05 01"))
        assertTrue("usage gamepad", text.contains("09 05"))
        assertTrue("must not declare a keyboard collection", !text.contains("05 07"))
        assertTrue("must not declare a mouse collection", !text.contains("09 02"))
    }

    @Test
    fun `the descriptor axes are X Y Rx Ry then Z and Rz`() {
        // Presence alone would pass even if the axes were reordered, so parse the fields and
        // assert the declared order.
        val fields = parseDescriptor(GAMEPAD_ONLY_DESCRIPTOR).fieldsFor(GAMEPAD_REPORT_ID)
        val wide = fields.filter { it.reportSize == 16 }.flatMap { it.usages }
        val narrow = fields.filter { it.reportSize == 8 }.flatMap { it.usages }
        assertEquals(listOf(0x30, 0x31, 0x33, 0x34), wide) // X, Y, Rx, Ry
        assertEquals(listOf(0x32, 0x35), narrow)           // Z, Rz
    }

    @Test
    fun `the descriptor uses sixteen bit axes and eight bit triggers`() {
        val text = GAMEPAD_ONLY_DESCRIPTOR.toHex()
        // Report Size 16 for the sticks, Report Size 8 for the triggers.
        assertTrue("sixteen bit axes", text.contains("75 10"))
        assertTrue("eight bit triggers", text.contains("75 08"))
        // Sixteen one-bit buttons.
        assertTrue("sixteen buttons", text.contains("95 10"))
    }

    @Test
    fun `the gamepad-only descriptor parses to exactly a thirteen byte report`() {
        // A byte-level parse catches short-item size mistakes that substring checks cannot:
        // 0x27 is a four-byte item, so it would swallow the following Report Size byte.
        val summary = parseDescriptor(GAMEPAD_ONLY_DESCRIPTOR)
        assertEquals(
            GAMEPAD_ONLY_REPORT_SIZE * 8,
            summary.bitsFor(GAMEPAD_REPORT_ID),
        )
        val wide = summary.fieldsFor(GAMEPAD_REPORT_ID).filter { it.reportSize == 16 }
        assertEquals("one sixteen-bit field", 1, wide.size)
        assertEquals("four sixteen-bit axes", 4, wide[0].reportCount)
    }

    @Test
    fun `profile names are stable across versions`() {
        // The storage key is what a user's paired host was registered with; renaming an enum
        // entry would silently re-pair them onto the wrong descriptor.
        assertEquals("COMPOSITE", HidProfile.COMPOSITE.name)
        assertEquals("GAMEPAD_ONLY", HidProfile.GAMEPAD_ONLY.name)
    }

    @Test
    fun `profile labels name the collections the profile carries`() {
        assertEquals("Keyboard + mouse + gamepad", profileLabel(HidProfile.COMPOSITE))
        assertEquals("Gamepad only", profileLabel(HidProfile.GAMEPAD_ONLY))
    }

    @Test
    fun `every host type gets the composite descriptor`() {
        // One descriptor for every host. A Windows PC must still receive the mouse, the
        // keyboard and the WASD page; its gamepad button layout is a property of the report
        // (see buttonOrderForHostType), not of the descriptor.
        assertEquals(HidProfile.COMPOSITE, profileForHostType(HostType.ANDROID))
        assertEquals(HidProfile.COMPOSITE, profileForHostType(HostType.WINDOWS))
    }

    @Test
    fun `switching the host type never asks for a re-pair`() {
        // Both host types register the same descriptor, so a switch cannot leave the host
        // holding a descriptor it did not pair with.
        assertFalse(
            profileNeedsRepair(
                current = profileForHostType(HostType.WINDOWS),
                registered = profileForHostType(HostType.ANDROID),
            ),
        )
    }

    @Test
    fun `the host type chooses the gamepad button order`() {
        assertEquals(ButtonOrder.W3C, buttonOrderForHostType(HostType.WINDOWS))
        assertEquals(ButtonOrder.POSITIONAL, buttonOrderForHostType(HostType.ANDROID))
    }

    @Test
    fun `windows reads X and Y on the W3C positions`() {
        val x = reportForHost(HidProfile.COMPOSITE, HidProfile.COMPOSITE, ButtonOrder.W3C, GamepadState(buttons = 1 shl Btn.X))
        assertEquals(0x04, x[0].toInt() and 0xFF)
        val y = reportForHost(HidProfile.COMPOSITE, HidProfile.COMPOSITE, ButtonOrder.W3C, GamepadState(buttons = 1 shl Btn.Y))
        assertEquals(0x08, y[0].toInt() and 0xFF)
    }

    @Test
    fun `android keeps the canonical button positions`() {
        val x = reportForHost(HidProfile.COMPOSITE, HidProfile.COMPOSITE, ButtonOrder.POSITIONAL, GamepadState(buttons = 1 shl Btn.X))
        assertEquals(0x08, x[0].toInt() and 0xFF)
    }

    @Test
    fun `windows reads start and select on the W3C positions`() {
        val start = reportForHost(
            HidProfile.COMPOSITE,
            HidProfile.COMPOSITE, ButtonOrder.W3C,
            GamepadState(buttons = 1 shl Btn.START),
        )
        assertEquals(0x02, start[1].toInt() and 0xFF)
        val select = reportForHost(
            HidProfile.COMPOSITE,
            HidProfile.COMPOSITE, ButtonOrder.W3C,
            GamepadState(buttons = 1 shl Btn.SELECT),
        )
        assertEquals(0x01, select[1].toInt() and 0xFF)
    }

    @Test
    fun `no host type can produce the 13 byte gamepad only report`() {
        // The report a composite host misparses: every host now gets the 9-byte layout.
        for (host in HostType.entries) {
            val profile = profileForHostType(host)
            val report = reportForHost(profile, profile, buttonOrderForHostType(host), GamepadState())
            assertEquals(9, report.size)
        }
    }

    @Test
    fun `a legacy paired host keeps its thirteen byte report until re-paired`() {
        val report = reportForHost(
            selected = HidProfile.COMPOSITE,
            paired = HidProfile.GAMEPAD_ONLY,
            order = ButtonOrder.W3C,
            state = GamepadState(),
        )
        assertEquals(GAMEPAD_ONLY_REPORT_SIZE, report.size)
    }

    @Test
    fun `the canonical mask survives both encoders without stray bits`() {
        // The two profiles must not corrupt each other: a canonical button must land on
        // exactly one wire bit in each profile, and no unused canonical bit may leak.
        val composite = reportFor(
            HidProfile.COMPOSITE,
            ButtonOrder.POSITIONAL,
            GamepadState(buttons = 1 shl Btn.X),
        )
        assertEquals(0x08, composite[0].toInt() and 0xFF)

        val only = reportFor(HidProfile.GAMEPAD_ONLY, ButtonOrder.W3C, GamepadState(buttons = 1 shl Btn.X))
        assertEquals(0x04, only[0].toInt() and 0xFF)
        assertEquals(0, only[1].toInt() and 0xFF)
    }

    @Test
    fun `an empty mask produces no button bits in either profile`() {
        for (profile in HidProfile.entries) {
            val report = reportFor(profile, ButtonOrder.POSITIONAL, GamepadState())
            assertEquals(0, report[0].toInt() and 0xFF)
            assertEquals(0, report[1].toInt() and 0xFF)
        }
    }

    @Test
    fun `a stored gamepad only pairing is preserved until the host is re-paired`() {
        assertEquals(HidProfile.GAMEPAD_ONLY, pairedProfileFromStorage("GAMEPAD_ONLY", HidProfile.COMPOSITE))
    }

    @Test
    fun `a stored composite pairing stays composite`() {
        assertEquals(HidProfile.COMPOSITE, pairedProfileFromStorage("COMPOSITE", HidProfile.COMPOSITE))
    }

    @Test
    fun `an unrecognised stored pairing falls back to the selected one`() {
        assertEquals(HidProfile.COMPOSITE, pairedProfileFromStorage("nonsense", HidProfile.COMPOSITE))
    }

    @Test
    fun `an unknown host gets the generic profile and the W3C order`() {
        assertEquals(HidProfile.COMPOSITE, profileForHostType(HostType.OTHER))
        assertEquals(ButtonOrder.W3C, buttonOrderForHostType(HostType.OTHER))
    }

    @Test
    fun `a fresh install defaults to the generic host`() {
        assertEquals(HostType.OTHER, hostTypeFromStorage(null))
        assertEquals(HostType.WINDOWS, hostTypeFromStorage("WINDOWS"))
        assertEquals(HostType.OTHER, hostTypeFromStorage("OTHER"))
    }

    @Test
    fun `every host type is described in the pairing instructions`() {
        for (host in HostType.entries) {
            assertTrue(pairInstructions(host).isNotBlank())
        }
    }
}

private fun axisWord(report: ByteArray, offset: Int): Int {
    val lo = report[offset].toInt() and 0xFF
    val hi = report[offset + 1].toInt()
    return (hi shl 8) or lo
}

private fun ByteArray.toHex(): String = joinToString(" ") { "%02X".format(it) }
