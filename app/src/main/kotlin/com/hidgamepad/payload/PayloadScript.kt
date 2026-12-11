package com.hidgamepad.payload

/** One line's worth of problem, with the line number the user sees in the editor. */
data class PayloadProblem(val line: Int, val message: String)

/** What the runner executes. */
sealed interface PayloadEvent {
    /** Press and release, leaving held keys alone. */
    data class Press(val key: PayloadKey) : PayloadEvent

    /** Press and keep holding until [KeyUp] or [ReleaseAll]. */
    data class KeyDown(val key: PayloadKey) : PayloadEvent

    /** Release a key held by [KeyDown]. */
    data class KeyUp(val key: PayloadKey) : PayloadEvent

    data object ReleaseAll : PayloadEvent

    data class Wait(val millis: Long) : PayloadEvent

    /** An 8-byte keyboard report sent verbatim. */
    class Raw(val bytes: ByteArray) : PayloadEvent {
        override fun equals(other: Any?): Boolean = other is Raw && bytes.contentEquals(other.bytes)
        override fun hashCode(): Int = bytes.contentHashCode()
        override fun toString(): String = "Raw(${bytes.joinToString(" ") { "%02X".format(it) }})"
    }
}

sealed interface PayloadCompile {
    data class Ready(val events: List<PayloadEvent>, val keyCount: Int) : PayloadCompile
    data class Rejected(val problems: List<PayloadProblem>) : PayloadCompile
}

/**
 * The payload language: keystrokes and report timing, nothing hidden.
 *
 * ```
 * # comment                    REM comment also works
 * TEXT Hello world             type each character on the US layout (aliases STRING, TYPE)
 * KEY ENTER                    one key press and release
 * KEYCODE 0x2C                 the same, by numeric HID usage
 * COMBO CTRL+SHIFT+T           modifiers held for one key press
 * KEYDOWN CTRL                hold a key down
 * KEYUP CTRL                  release it (KEYUP ALL releases everything)
 * RAW 02 00 04 00 00 00 00 00  send report ID 1 verbatim
 * WAIT 250                     pause in milliseconds
 * REPEAT 3                     repeat the previous line three more times
 * DEFAULT_DELAY 25             pause after every key from here on
 * ```
 *
 * Compilation is total: either every character can be typed on a US layout, or the whole script
 * is rejected with the offending lines. Nothing is ever silently dropped or substituted.
 */
object PayloadScript {

    const val DEFAULT = """# Keystrike: keystrokes sent to the connected host
TEXT Hello from Bluetooth Controller
KEY ENTER
WAIT 250
COMBO CTRL+A
"""

    const val MAX_WAIT_MS = 60_000L
    const val MAX_DEFAULT_DELAY_MS = 60_000L
    const val MAX_REPEAT = 1_000
    const val MAX_EVENTS = 20_000
    private const val MAX_PROBLEMS = 12

    fun compile(source: String): PayloadCompile {
        val events = mutableListOf<PayloadEvent>()
        val problems = mutableListOf<PayloadProblem>()
        var defaultDelay = 0L
        var lastLine: List<PayloadEvent> = emptyList()
        var inCommentBlock = false

        source.lineSequence().forEachIndexed { index, raw ->
            if (problems.size >= MAX_PROBLEMS) return@forEachIndexed
            val line = index + 1
            val trimmed = raw.trim()
            // Rubber Ducky `REM_BLOCK` ... `END_REM` comment blocks.
            if (inCommentBlock) {
                if (trimmed.equals("END_REM", ignoreCase = true)) inCommentBlock = false
                return@forEachIndexed
            }
            if (trimmed.equals("REM_BLOCK", ignoreCase = true)) {
                inCommentBlock = true
                return@forEachIndexed
            }
            val text = trimmed
            if (text.isEmpty() || isComment(text)) return@forEachIndexed

            val command = text.substringBefore(' ').uppercase()
            val rest = text.substringAfter(' ', "").trim()
            val problemsBefore = problems.size
            val produced = mutableListOf<PayloadEvent>()

            fun emitLine(event: PayloadEvent) {
                produced += event
                if (defaultDelay > 0 &&
                    (event is PayloadEvent.Press || event is PayloadEvent.Raw)
                ) {
                    produced += PayloadEvent.Wait(defaultDelay)
                }
            }

            when (command) {
                "TEXT", "STRING", "TYPE" -> {
                    if (rest.isEmpty()) {
                        problems += PayloadProblem(line, "$command needs something to type")
                    } else {
                        for (c in unquote(rest)) {
                            val key = PayloadTyping.forChar(c)
                            if (key == null) {
                                problems += PayloadProblem(
                                    line,
                                    "cannot type ${describe(c)} on a US layout",
                                )
                            } else {
                                emitLine(PayloadEvent.Press(key))
                            }
                        }
                    }
                }

                // Rubber Ducky STRINGLN: type the text, then press Enter.
                "STRINGLN" -> {
                    if (rest.isEmpty()) {
                        problems += PayloadProblem(line, "$command needs something to type")
                    } else {
                        for (c in unquote(rest)) {
                            val key = PayloadTyping.forChar(c)
                            if (key == null) {
                                problems += PayloadProblem(
                                    line,
                                    "cannot type ${describe(c)} on a US layout",
                                )
                            } else {
                                emitLine(PayloadEvent.Press(key))
                            }
                        }
                        emitLine(PayloadEvent.Press(PayloadKey(PayloadTyping.KEY_ENTER)))
                    }
                }

                "KEY" -> when (val parsed = parseKeySpec(rest)) {
                    is ParsedKey.Ok -> emitLine(PayloadEvent.Press(parsed.key))
                    is ParsedKey.Error -> problems += PayloadProblem(line, parsed.message)
                }

                "KEYCODE" -> {
                    val usage = parseUsage(rest)
                    if (usage == null) {
                        problems += PayloadProblem(
                            line,
                            "KEYCODE needs a usage from 0x04 to 0xFF, e.g. KEYCODE 0x2C",
                        )
                    } else {
                        emitLine(PayloadEvent.Press(PayloadKey(usage)))
                    }
                }

                "COMBO" -> when (val parsed = parseKeySpec(rest)) {
                    is ParsedKey.Ok ->
                        if (parsed.key.modifiers == 0) {
                            problems += PayloadProblem(
                                line,
                                "COMBO needs at least one modifier, e.g. CTRL+T",
                            )
                        } else {
                            emitLine(PayloadEvent.Press(parsed.key))
                        }
                    is ParsedKey.Error -> problems += PayloadProblem(line, parsed.message)
                }

                "KEYDOWN", "HOLD" -> when (val parsed = parseKeySpec(rest)) {
                    is ParsedKey.Ok -> emitLine(PayloadEvent.KeyDown(parsed.key))
                    is ParsedKey.Error -> problems += PayloadProblem(line, parsed.message)
                }

                "KEYUP", "RELEASE" -> {
                    if (rest.equals("ALL", ignoreCase = true)) {
                        emitLine(PayloadEvent.ReleaseAll)
                    } else {
                        when (val parsed = parseKeySpec(rest)) {
                            is ParsedKey.Ok -> emitLine(PayloadEvent.KeyUp(parsed.key))
                            is ParsedKey.Error ->
                                problems += PayloadProblem(line, parsed.message)
                        }
                    }
                }

                "RAW" -> {
                    val bytes = parseReport(rest)
                    when {
                        bytes == null -> problems += PayloadProblem(
                            line,
                            "RAW needs exactly 8 hex bytes, e.g. RAW 02 00 04 00 00 00 00 00",
                        )
                        else -> emitLine(PayloadEvent.Raw(bytes))
                    }
                }

                "WAIT", "DELAY", "SLEEP" -> {
                    val ms = rest.toLongOrNull()
                    when {
                        ms == null || ms < 0 ->
                            problems += PayloadProblem(line, "WAIT needs milliseconds, e.g. WAIT 250")
                        ms > MAX_WAIT_MS ->
                            problems += PayloadProblem(line, "WAIT is capped at $MAX_WAIT_MS ms")
                        else -> emitLine(PayloadEvent.Wait(ms))
                    }
                }

                "REPEAT" -> {
                    val times = rest.toIntOrNull()
                    when {
                        lastLine.isEmpty() ->
                            problems += PayloadProblem(line, "REPEAT has nothing to repeat")
                        times == null || times < 1 || times > MAX_REPEAT ->
                            problems += PayloadProblem(
                                line,
                                "REPEAT needs 1 to $MAX_REPEAT, e.g. REPEAT 3",
                            )
                        events.size + lastLine.size * times > MAX_EVENTS ->
                            problems += PayloadProblem(line, "script is too large after REPEAT")
                        else -> repeat(times) { events += lastLine }
                    }
                }

                "DEFAULT_DELAY", "DEFAULTDELAY" -> {
                    val ms = rest.toLongOrNull()
                    when {
                        ms == null || ms < 0 ->
                            problems += PayloadProblem(line, "DEFAULT_DELAY needs milliseconds")
                        ms > MAX_DEFAULT_DELAY_MS ->
                            problems += PayloadProblem(
                                line,
                                "DEFAULT_DELAY is capped at $MAX_DEFAULT_DELAY_MS ms",
                            )
                        else -> defaultDelay = ms
                    }
                }

                else -> when (val parsed = parseBareDuckyKey(command, rest)) {
                    // Rubber Ducky bare key lines: `ENTER`, `GUI r`, `CTRL ALT DELETE`, ...
                    null -> problems += PayloadProblem(line, "unknown command '$command'")
                    is ParsedKey.Ok -> emitLine(PayloadEvent.Press(parsed.key))
                    is ParsedKey.Error -> problems += PayloadProblem(line, parsed.message)
                }
            }

            if (produced.isNotEmpty()) {
                events += produced
                // REPEAT refers to the line before it, so it must not become the new "previous".
                if (command != "REPEAT" && problems.size == problemsBefore) {
                    lastLine = produced
                }
            }
        }

        if (problems.isNotEmpty()) return PayloadCompile.Rejected(problems)
        if (events.isEmpty()) {
            return PayloadCompile.Rejected(listOf(PayloadProblem(1, "the script has nothing to send")))
        }
        val keyCount = events.count {
            it is PayloadEvent.Press || it is PayloadEvent.KeyDown || it is PayloadEvent.Raw
        }
        return PayloadCompile.Ready(events, keyCount)
    }

    private sealed interface ParsedKey {
        data class Ok(val key: PayloadKey) : ParsedKey
        data class Error(val message: String) : ParsedKey
    }

    /**
     * `CTRL+SHIFT+T`, `T`, or a lone modifier. Modifier aliases are resolved by
     * [PayloadTyping.modifierForName]; the last part must be a key name.
     */
    private fun parseKeySpec(spec: String): ParsedKey {
        val parts = spec.split('+').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return ParsedKey.Error("needs a key")

        // A lone token may be a key name or a bare modifier (KEYDOWN CTRL holds Ctrl alone,
        // which is a valid report with no key bytes).
        if (parts.size == 1) {
            val single = parts[0]
            PayloadTyping.forName(single)?.let { return ParsedKey.Ok(it) }
            val modifier = PayloadTyping.modifierForName(single)
                ?: return ParsedKey.Error("unknown key '$single'")
            return ParsedKey.Ok(PayloadKey(usage = 0, modifiers = modifier))
        }

        val key = PayloadTyping.forName(parts.last())
            ?: return ParsedKey.Error("unknown key '${parts.last()}'")
        var modifiers = 0
        for (name in parts.dropLast(1)) {
            val bit = PayloadTyping.modifierForName(name)
                ?: return ParsedKey.Error("unknown modifier '$name'")
            modifiers = modifiers or bit
        }
        return ParsedKey.Ok(PayloadKey(key.usage, modifiers))
    }

    /**
     * Classic Rubber Ducky bare-key lines. `command` is the first word; `rest` any remainder.
     * Forms: `ENTER`, `GUI`, `GUI r`, `CTRL ALT DELETE`, `CTRL-ALT-DELETE`, `CTRL SHIFT ESC`.
     * Returns null when the line is not a key line at all; [ParsedKey.Error] when it starts like
     * one but is malformed.
     */
    private fun parseBareDuckyKey(command: String, rest: String): ParsedKey? {
        val tokens = (listOf(command) + rest.split(Regex("\\s+")).filter { it.isNotEmpty() })
            .flatMap { piece -> piece.split('-', '+').filter { it.isNotEmpty() } }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { it.uppercase() }
        if (tokens.isEmpty()) return null

        val firstIsKey = PayloadTyping.forName(tokens[0]) != null
        val firstIsModifier = PayloadTyping.modifierForName(tokens[0]) != null
        if (tokens.size == 1) {
            if (firstIsKey) return ParsedKey.Ok(PayloadTyping.forName(tokens[0])!!)
            if (firstIsModifier) {
                return ParsedKey.Ok(PayloadKey(usage = 0, modifiers = PayloadTyping.modifierForName(tokens[0])!!))
            }
            return null
        }
        if (!firstIsKey && !firstIsModifier) return null

        var modifiers = 0
        var keyName: String? = null
        var keyUsage: Int? = null
        for (token in tokens) {
            val bit = PayloadTyping.modifierForName(token)
            if (bit != null) {
                if (keyName != null) return ParsedKey.Error("modifier '$token' after key '$keyName'")
                modifiers = modifiers or bit
                continue
            }
            val key = PayloadTyping.forName(token)
            if (key == null) return ParsedKey.Error("unknown key '$token'")
            if (keyName != null) return ParsedKey.Error("only one key per line, extra '$token'")
            keyName = token
            keyUsage = key.usage
        }
        val kn = keyName ?: return ParsedKey.Error("modifier combo needs a key, e.g. CTRL+A")
        val usage = keyUsage ?: return ParsedKey.Error("unknown key '$kn'")
        return ParsedKey.Ok(PayloadKey(usage, modifiers))
    }

    /** Decimal or `0x`-prefixed usage; null when out of range or not a number. */
    private fun parseUsage(text: String): Int? {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || trimmed.contains(' ')) return null
        val value = when {
            trimmed.startsWith("0x", ignoreCase = true) ->
                trimmed.substring(2).toIntOrNull(16)
            else -> trimmed.toIntOrNull()
        } ?: return null
        return if (PayloadTyping.isValidUsage(value)) value else null
    }

    /** Exactly 8 bytes: modifiers, reserved, then six usages. */
    private fun parseReport(text: String): ByteArray? {
        val tokens = text.split(' ', '\t', ',').filter { it.isNotEmpty() }
        if (tokens.size != 8) return null
        val bytes = ByteArray(8)
        for (i in tokens.indices) {
            val token = tokens[i].removePrefix("0x").removePrefix("0X")
            if (token.isEmpty() || token.length > 2) return null
            bytes[i] = token.toIntOrNull(16)?.toByte() ?: return null
        }
        return bytes
    }

    private fun isComment(text: String): Boolean =
        text.startsWith("#") || text.startsWith("//") ||
            text == "REM" || text.startsWith("REM ") || text.startsWith("rem ")

    /** Strips one pair of surrounding quotes and resolves the three escapes worth having. */
    private fun unquote(text: String): String {
        val body = if (text.length >= 2 && text.first() == '"' && text.last() == '"') {
            text.substring(1, text.length - 1)
        } else {
            text
        }
        return buildString(body.length) {
            var i = 0
            while (i < body.length) {
                val c = body[i]
                if (c == '\\' && i + 1 < body.length) {
                    when (val next = body[i + 1]) {
                        'n' -> { append('\n'); i += 2 }
                        't' -> { append('\t'); i += 2 }
                        '\\' -> { append('\\'); i += 2 }
                        '"' -> { append('"'); i += 2 }
                        else -> { append(c); i++ }
                    }
                } else {
                    append(c)
                    i++
                }
            }
        }
    }

    private fun describe(c: Char): String {
        val hex = c.code.toString(16).uppercase().padStart(4, '0')
        return when {
            c.isWhitespace() -> "'$c' (U+$hex)"
            c.code < 0x20 -> "control character U+$hex"
            else -> "'$c' (U+$hex)"
        }
    }
}
