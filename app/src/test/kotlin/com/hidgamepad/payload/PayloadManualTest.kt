package com.hidgamepad.payload

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PayloadManualTest {

    @Test
    fun `every command has syntax and a summary`() {
        assertTrue("the sheet must not be empty", PayloadManual.commands.isNotEmpty())
        for (command in PayloadManual.commands) {
            assertTrue("syntax must not be blank", command.syntax.isNotBlank())
            assertTrue("summary must not be blank", command.summary.isNotBlank())
        }
    }

    @Test
    fun `the copied reference is branded Keystrike`() {
        val text = PayloadManual.text
        assertTrue("title must name the feature", text.contains("KEYSTRIKE"))
        assertFalse(
            "the old Payload title must be gone",
            text.contains("PAYLOAD LANGUAGE REFERENCE"),
        )
    }

    @Test
    fun `the copied reference documents every command`() {
        val text = PayloadManual.text
        for (command in PayloadManual.commands) {
            val word = command.syntax.substringBefore(' ').trim()
            assertTrue("the reference must mention $word", text.contains(word))
        }
    }

    @Test
    fun `the copied reference explains the report layout and the lock shortcut`() {
        val text = PayloadManual.text
        assertTrue("writers need the report size", text.contains("8 bytes"))
        assertTrue("writers need the modifier byte layout", text.contains("[modifiers]"))
        assertTrue("writers need the Windows lock route", text.contains("WIN+L"))
        assertTrue("writers need the key name list", text.contains("KEY NAMES"))
        assertTrue("writers need examples", text.contains("EXAMPLES"))
    }

    @Test
    fun `the copied reference tells an AI to ask for the host first`() {
        val text = PayloadManual.text
        assertTrue("must address the reader as an AI", text.contains("AI ASSISTANTS"))
        assertTrue("must ask for the host", text.contains("Which host"))
        for (host in listOf("Windows", "macOS", "Linux")) {
            assertTrue("must name $host", text.contains(host))
        }
        assertTrue("must explain Command on macOS", text.contains("Command on macOS"))
        assertTrue("must give the macOS lock combo", text.contains("COMBO CTRL+WIN+Q"))
        assertTrue("must give the Windows lock combo", text.contains("COMBO WIN+L"))
    }

    @Test
    fun `every host has a lock and a terminal shortcut`() {
        assertEquals(3, PayloadManual.hosts.size)
        for (host in PayloadManual.hosts) {
            assertTrue(host.host.isNotBlank())
            assertTrue(host.guiKey.isNotBlank())
            assertTrue(host.lock.isNotBlank())
            assertTrue(host.terminal.isNotBlank())
            assertTrue(host.searchOrRun.isNotBlank())
        }
    }

    @Test
    fun `the copied reference explains how to connect a host`() {
        val text = PayloadManual.text
        assertTrue("needs a connection section", text.contains("CONNECTING A HOST"))
        assertTrue("needs the in-app path", text.contains("Settings > Connection"))
        assertTrue("needs the pairing step", text.contains("pairing mode"))
        assertTrue("needs the Linux command", text.contains("bluetoothctl"))
        assertTrue("needs the connected state", text.contains("Connected: <host>"))
        assertTrue("steps must not be empty", PayloadManual.connectionSteps.isNotEmpty())
        assertTrue("pairing lines must not be empty", PayloadManual.pairingLines.isNotEmpty())
        assertTrue("notes must not be empty", PayloadManual.connectionNotes.isNotEmpty())
    }
}
