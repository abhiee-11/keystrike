package com.hidgamepad.payload

import com.hidgamepad.KeyboardState
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Turns compiled payload events into HID keyboard reports.
 *
 * Sending is injected so the same runner drives the real host and the dry run. Held keys are
 * tracked with a reference count per modifier bit, so releasing one key cannot release a modifier
 * another held key still needs (and cannot leave one stuck). Every exit path — finished, stopped,
 * or failed — releases all keys, so a cancelled payload can never leave the host with a modifier
 * down.
 */
class PayloadRunner(
    private val send: suspend (KeyboardState) -> Unit,
    private val sendRaw: suspend (ByteArray) -> Unit = {},
    private val keyHoldMs: Long = 6,
    private val gapMs: Long = 6,
) {

    private val heldKeys = LinkedHashSet<Int>()
    private val modifierRefs = IntArray(8)

    /** Returns the number of key presses and raw reports delivered. */
    suspend fun run(events: List<PayloadEvent>, onProgress: suspend (String) -> Unit = {}): Int {
        var sent = 0
        try {
            for (event in events) {
                when (event) {
                    is PayloadEvent.Press -> {
                        val key = event.key
                        send(
                            KeyboardState(
                                modifiers = key.modifiers or heldModifiers(),
                                pressedKeys = heldKeys + key.usage,
                            ),
                        )
                        delay(keyHoldMs)
                        // Back to whatever was held before, so HOLD survives a KEY inside it.
                        send(currentState())
                        sent++
                        delay(gapMs)
                    }

                    is PayloadEvent.KeyDown -> {
                        heldKeys += event.key.usage
                        addModifiers(event.key.modifiers)
                        send(currentState())
                        sent++
                    }

                    is PayloadEvent.KeyUp -> {
                        heldKeys -= event.key.usage
                        removeModifiers(event.key.modifiers)
                        send(currentState())
                    }

                    PayloadEvent.ReleaseAll -> {
                        releaseEverything()
                        send(KeyboardState())
                    }

                    is PayloadEvent.Raw -> {
                        sendRaw(event.bytes)
                        sent++
                    }

                    is PayloadEvent.Wait -> {
                        onProgress("waiting ${event.millis} ms")
                        delay(event.millis)
                    }
                }
            }
        } finally {
            // NonCancellable matters: a plain suspend call in a cancelled coroutine throws at the
            // first suspension point, which would skip the release this block exists for.
            releaseEverything()
            withContext(NonCancellable) { runCatching { send(KeyboardState()) } }
        }
        return sent
    }

    private fun currentState(): KeyboardState =
        KeyboardState(modifiers = heldModifiers(), pressedKeys = heldKeys.toSet())

    private fun heldModifiers(): Int {
        var modifiers = 0
        for (bit in 0 until 8) {
            if (modifierRefs[bit] > 0) modifiers = modifiers or (1 shl bit)
        }
        return modifiers
    }

    private fun addModifiers(modifiers: Int) {
        for (bit in 0 until 8) {
            if (modifiers and (1 shl bit) != 0) modifierRefs[bit]++
        }
    }

    private fun removeModifiers(modifiers: Int) {
        for (bit in 0 until 8) {
            if (modifiers and (1 shl bit) != 0) {
                modifierRefs[bit] = (modifierRefs[bit] - 1).coerceAtLeast(0)
            }
        }
    }

    private fun releaseEverything() {
        heldKeys.clear()
        modifierRefs.fill(0)
    }
}
