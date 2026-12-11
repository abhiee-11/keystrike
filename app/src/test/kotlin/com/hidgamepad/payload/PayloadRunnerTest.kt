package com.hidgamepad.payload

import com.hidgamepad.KeyboardState
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PayloadRunnerTest {

    private val events = listOf(
        PayloadEvent.Press(PayloadKey(0x04)),
        PayloadEvent.Wait(5),
        PayloadEvent.Press(PayloadKey(0x05)),
    )

    @Test
    fun `every press is sent and followed by a release`() = runBlocking {
        val sent = mutableListOf<KeyboardState>()
        val runner = PayloadRunner(send = { sent += it }, keyHoldMs = 1, gapMs = 1)

        val count = runner.run(events)

        assertEquals(2, count)
        // press, release, press, release — plus the final safety release.
        assertEquals(KeyboardState(), sent.last())
        assertTrue("a press must carry its key", sent.any { it.pressedKeys == setOf(0x04) })
        assertTrue("a release must be empty", sent.count { it == KeyboardState() } >= 2)
    }

    @Test
    fun `stopping mid-run releases the keys`() = runBlocking {
        val sent = mutableListOf<KeyboardState>()
        // A long hold keeps the first key down while the job is cancelled.
        val runner = PayloadRunner(send = { sent += it }, keyHoldMs = 10_000, gapMs = 10_000)

        val job = launch { runner.run(events) }
        delay(100)
        job.cancelAndJoin()

        assertTrue("something was sent before stopping", sent.isNotEmpty())
        assertEquals("the last report must release everything", KeyboardState(), sent.last())
    }

    @Test
    fun `raw reports are forwarded untouched`() = runBlocking {
        val raw = mutableListOf<ByteArray>()
        val runner = PayloadRunner(send = {}, sendRaw = { raw += it }, keyHoldMs = 1, gapMs = 1)
        val bytes = byteArrayOf(0x02, 0x00, 0x04, 0x00, 0x00, 0x00, 0x00, 0x00)

        val count = runner.run(listOf(PayloadEvent.Raw(bytes)))

        assertEquals(1, count)
        assertArrayEquals(bytes, raw.single())
    }

    @Test
    fun `keydown holds through later presses and keyup clears it`() = runBlocking {
        val sent = mutableListOf<KeyboardState>()
        val runner = PayloadRunner(send = { sent += it }, keyHoldMs = 1, gapMs = 1)

        runner.run(
            listOf(
                PayloadEvent.KeyDown(PayloadKey(0x04, 0x01)),
                PayloadEvent.Press(PayloadKey(0x05)),
                PayloadEvent.KeyUp(PayloadKey(0x04, 0x01)),
            ),
        )

        assertTrue(
            "the held key and its modifier must be down before the press",
            sent.any { it.pressedKeys == setOf(0x04) && it.modifiers == 0x01 },
        )
        assertTrue(
            "a press must not release a held key",
            sent.any { it.pressedKeys == setOf(0x04, 0x05) && it.modifiers == 0x01 },
        )
        assertEquals(KeyboardState(), sent.last())
    }

    @Test
    fun `stopping with a held key releases it`() = runBlocking {
        val sent = mutableListOf<KeyboardState>()
        val runner = PayloadRunner(send = { sent += it }, keyHoldMs = 1, gapMs = 1)

        val job = launch {
            runner.run(
                listOf(
                    PayloadEvent.KeyDown(PayloadKey(0x04, 0x01)),
                    PayloadEvent.Wait(10_000),
                ),
            )
        }
        delay(100)
        job.cancelAndJoin()

        assertEquals(KeyboardState(), sent.last())
    }
}
