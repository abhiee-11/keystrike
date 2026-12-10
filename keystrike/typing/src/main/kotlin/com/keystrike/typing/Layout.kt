package com.keystrike.typing

data class KeyStroke(val usage: Int, val modifiers: Int)

enum class CharKind { DIRECT, OS_FALLBACK, UNSUPPORTED, HOST_DEPENDENT }

data class TypingDiagnostic(val char: Char, val kind: CharKind, val message: String)

interface Layout {
    val name: String
    fun map(char: Char): KeyStroke?
}

object UsLayout : Layout {
    override val name: String = "US"
    private val map: Map<Char, KeyStroke> = buildMap {
        fun put(c: Char, usage: Int, mods: Int = 0) { put(c, KeyStroke(usage, mods)) }
        // letters
        for (c in 'a'..'z') put(c, 0x04 + (c - 'a'), 0)
        for (c in 'A'..'Z') put(c, 0x04 + (c - 'A'), KeyMap.MOD_LSHIFT)
        // digits
        "1234567890".forEachIndexed { i, c -> put(c, 0x1E + i, 0) }
        // shifted digits
        put('!', 0x1E, KeyMap.MOD_LSHIFT); put('@', 0x1F, KeyMap.MOD_LSHIFT)
        put('#', 0x20, KeyMap.MOD_LSHIFT); put('$', 0x21, KeyMap.MOD_LSHIFT)
        put('%', 0x22, KeyMap.MOD_LSHIFT); put('^', 0x23, KeyMap.MOD_LSHIFT)
        put('&', 0x24, KeyMap.MOD_LSHIFT); put('*', 0x25, KeyMap.MOD_LSHIFT)
        put('(', 0x26, KeyMap.MOD_LSHIFT); put(')', 0x27, KeyMap.MOD_LSHIFT)
        // punctuation
        put(' ', 0x2C, 0); put('\n', 0x28, 0); put('\t', 0x2B, 0)
        put('-', 0x2D, 0); put('_', 0x2D, KeyMap.MOD_LSHIFT)
        put('=', 0x2E, 0); put('+', 0x2E, KeyMap.MOD_LSHIFT)
        put('[', 0x2F, 0); put('{', 0x2F, KeyMap.MOD_LSHIFT)
        put(']', 0x30, 0); put('}', 0x30, KeyMap.MOD_LSHIFT)
        put('\\', 0x31, 0); put('|', 0x31, KeyMap.MOD_LSHIFT)
        put(';', 0x33, 0); put(':', 0x33, KeyMap.MOD_LSHIFT)
        put('\'', 0x34, 0); put('"', 0x34, KeyMap.MOD_LSHIFT)
        put('`', 0x35, 0); put('~', 0x35, KeyMap.MOD_LSHIFT)
        put(',', 0x36, 0); put('<', 0x36, KeyMap.MOD_LSHIFT)
        put('.', 0x37, 0); put('>', 0x37, KeyMap.MOD_LSHIFT)
        put('/', 0x38, 0); put('?', 0x38, KeyMap.MOD_LSHIFT)
    }

    override fun map(char: Char): KeyStroke? = map[char]
}

// Simple table-driven layout for common variants (P1: UK/DE/FR minimal overrides)
class TableLayout(
    override val name: String,
    base: Layout = UsLayout,
    overrides: Map<Char, KeyStroke>,
    private val unsupported: Set<Char> = emptySet(),
) : Layout {
    private val merged = buildMap {
        // copy base by probing printable ASCII range
        for (c in 32..126) { val ch = c.toChar(); base.map(ch)?.let { put(ch, it) } }
        put('\n', base.map('\n') ?: KeyStroke(0x28, 0))
        put('\t', base.map('\t') ?: KeyStroke(0x2B, 0))
        putAll(overrides)
        unsupported.forEach { remove(it) }
    }
    override fun map(char: Char): KeyStroke? = merged[char]
}

object Layouts {
    val US = UsLayout
    val UK = TableLayout("UK", UsLayout, mapOf(
        '"' to KeyStroke(0x1F, KeyMap.MOD_LSHIFT), // shift+2
        '@' to KeyStroke(0x34, KeyMap.MOD_LSHIFT), // shift+'
        '#' to KeyStroke(0x31, 0),                  // backslash key on US
        '~' to KeyStroke(0x31, KeyMap.MOD_LSHIFT),
        '\\' to KeyStroke(0x64, 0),
        '|' to KeyStroke(0x64, KeyMap.MOD_LSHIFT),
        '£' to KeyStroke(0x20, KeyMap.MOD_LSHIFT),
    ))
    val DE = TableLayout("DE", UsLayout, mapOf(
        'y' to KeyStroke(0x1D, 0), 'z' to KeyStroke(0x1C, 0),
        'Y' to KeyStroke(0x1D, KeyMap.MOD_LSHIFT), 'Z' to KeyStroke(0x1C, KeyMap.MOD_LSHIFT),
        '"' to KeyStroke(0x1F, KeyMap.MOD_LSHIFT),
        '@' to KeyStroke(0x14, KeyMap.MOD_RALT),
        '&' to KeyStroke(0x23, KeyMap.MOD_LSHIFT),
        '(' to KeyStroke(0x25, KeyMap.MOD_LSHIFT),
        ')' to KeyStroke(0x26, KeyMap.MOD_LSHIFT),
        '-' to KeyStroke(0x38, 0),
        '_' to KeyStroke(0x38, KeyMap.MOD_LSHIFT),
        '/' to KeyStroke(0x24, KeyMap.MOD_LSHIFT),
        ':' to KeyStroke(0x37, KeyMap.MOD_LSHIFT),
        ';' to KeyStroke(0x36, KeyMap.MOD_LSHIFT),
        '=' to KeyStroke(0x27, KeyMap.MOD_LSHIFT),
        '?' to KeyStroke(0x2D, KeyMap.MOD_LSHIFT),
        '+' to KeyStroke(0x30, 0),
        '*' to KeyStroke(0x30, KeyMap.MOD_LSHIFT),
        '#' to KeyStroke(0x31, 0),
        '\'' to KeyStroke(0x31, KeyMap.MOD_LSHIFT),
    ))
    val FR = TableLayout("FR", UsLayout, mapOf(
        'a' to KeyStroke(0x14, 0), 'q' to KeyStroke(0x04, 0),
        'A' to KeyStroke(0x14, KeyMap.MOD_LSHIFT), 'Q' to KeyStroke(0x04, KeyMap.MOD_LSHIFT),
        'z' to KeyStroke(0x1A, 0), 'w' to KeyStroke(0x1D, 0),
        'Z' to KeyStroke(0x1A, KeyMap.MOD_LSHIFT), 'W' to KeyStroke(0x1D, KeyMap.MOD_LSHIFT),
        'm' to KeyStroke(0x33, 0), 'M' to KeyStroke(0x33, KeyMap.MOD_LSHIFT),
        ',' to KeyStroke(0x10, 0), '?' to KeyStroke(0x10, KeyMap.MOD_LSHIFT),
        ';' to KeyStroke(0x36, 0), '.' to KeyStroke(0x36, KeyMap.MOD_LSHIFT),
        ':' to KeyStroke(0x37, 0), '/' to KeyStroke(0x37, KeyMap.MOD_LSHIFT),
        '!' to KeyStroke(0x38, 0),
        '"' to KeyStroke(0x20, 0),
        '\'' to KeyStroke(0x21, 0),
        '(' to KeyStroke(0x22, 0),
        '-' to KeyStroke(0x23, 0),
        '&' to KeyStroke(0x1E, 0),
    ))

    fun byName(name: String): Layout = when (name.uppercase()) {
        "US" -> US
        "UK", "GB" -> UK
        "DE", "GERMAN" -> DE
        "FR", "FRENCH", "AZERTY" -> FR
        else -> US
    }

    val all: List<Layout> = listOf(US, UK, DE, FR)
}
