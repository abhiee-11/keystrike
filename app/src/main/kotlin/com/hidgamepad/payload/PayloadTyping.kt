package com.hidgamepad.payload

import com.hidgamepad.MOD_LEFT_ALT
import com.hidgamepad.MOD_LEFT_CTRL
import com.hidgamepad.MOD_LEFT_GUI
import com.hidgamepad.MOD_LEFT_SHIFT
import com.hidgamepad.MOD_RIGHT_ALT
import com.hidgamepad.MOD_RIGHT_CTRL
import com.hidgamepad.MOD_RIGHT_GUI
import com.hidgamepad.MOD_RIGHT_SHIFT

/** One key press: a HID usage id and the modifier bits held down with it. */
data class PayloadKey(val usage: Int, val modifiers: Int = 0)

/**
 * Maps a script to real HID keyboard usages.
 *
 * The layout for [forChar] is US, matching the descriptor the app registers. Characters outside
 * the map are never guessed at: [PayloadScript] rejects them so the user sees exactly what the
 * host would not receive. [forName] covers the whole keyboard usage page, so a research script is
 * not limited to what a US layout can spell; [PayloadScript] also accepts raw usage numbers.
 */
object PayloadTyping {

    const val KEY_ENTER = 0x28
    const val KEY_ESCAPE = 0x29
    const val KEY_BACKSPACE = 0x2A
    const val KEY_TAB = 0x2B
    const val KEY_SPACE = 0x2C

    /** Usages 0x00-0x03 are reserved or "no event"; 0x04-0xFF can be sent. */
    fun isValidUsage(usage: Int): Boolean = usage in 0x04..0xFF

    /** Null means "this layout cannot type that character". */
    fun forChar(c: Char): PayloadKey? = when (c) {
        '\n', '\r' -> PayloadKey(KEY_ENTER)
        '\t' -> PayloadKey(KEY_TAB)
        ' ' -> PayloadKey(KEY_SPACE)
        in 'a'..'z' -> PayloadKey(0x04 + (c - 'a'))
        in 'A'..'Z' -> PayloadKey(0x04 + (c - 'A'), MOD_LEFT_SHIFT)
        in '1'..'9' -> PayloadKey(0x1E + (c - '1'))
        '0' -> PayloadKey(0x27)
        '-' -> PayloadKey(0x2D)
        '=' -> PayloadKey(0x2E)
        '[' -> PayloadKey(0x2F)
        ']' -> PayloadKey(0x30)
        '\\' -> PayloadKey(0x31)
        ';' -> PayloadKey(0x33)
        '\'' -> PayloadKey(0x34)
        '`' -> PayloadKey(0x35)
        ',' -> PayloadKey(0x36)
        '.' -> PayloadKey(0x37)
        '/' -> PayloadKey(0x38)
        '!' -> PayloadKey(0x1E, MOD_LEFT_SHIFT)
        '@' -> PayloadKey(0x1F, MOD_LEFT_SHIFT)
        '#' -> PayloadKey(0x20, MOD_LEFT_SHIFT)
        '$' -> PayloadKey(0x21, MOD_LEFT_SHIFT)
        '%' -> PayloadKey(0x22, MOD_LEFT_SHIFT)
        '^' -> PayloadKey(0x23, MOD_LEFT_SHIFT)
        '&' -> PayloadKey(0x24, MOD_LEFT_SHIFT)
        '*' -> PayloadKey(0x25, MOD_LEFT_SHIFT)
        '(' -> PayloadKey(0x26, MOD_LEFT_SHIFT)
        ')' -> PayloadKey(0x27, MOD_LEFT_SHIFT)
        '_' -> PayloadKey(0x2D, MOD_LEFT_SHIFT)
        '+' -> PayloadKey(0x2E, MOD_LEFT_SHIFT)
        '{' -> PayloadKey(0x2F, MOD_LEFT_SHIFT)
        '}' -> PayloadKey(0x30, MOD_LEFT_SHIFT)
        '|' -> PayloadKey(0x31, MOD_LEFT_SHIFT)
        ':' -> PayloadKey(0x33, MOD_LEFT_SHIFT)
        '\"' -> PayloadKey(0x34, MOD_LEFT_SHIFT)
        '~' -> PayloadKey(0x35, MOD_LEFT_SHIFT)
        '<' -> PayloadKey(0x36, MOD_LEFT_SHIFT)
        '>' -> PayloadKey(0x37, MOD_LEFT_SHIFT)
        '?' -> PayloadKey(0x38, MOD_LEFT_SHIFT)
        else -> null
    }

    private val named: Map<String, Int> = buildMap {
        // Letters and digits.
        for (c in 'A'..'Z') put("$c", 0x04 + (c - 'A'))
        for (c in '0'..'9') put("$c", if (c == '0') 0x27 else 0x1E + (c - '1'))

        // Control and editing.
        put("ENTER", KEY_ENTER); put("RETURN", KEY_ENTER)
        put("ESC", KEY_ESCAPE); put("ESCAPE", KEY_ESCAPE)
        put("BACKSPACE", KEY_BACKSPACE); put("BKSP", KEY_BACKSPACE)
        put("TAB", KEY_TAB); put("SPACE", KEY_SPACE); put("SPACEBAR", KEY_SPACE)
        put("DELETE", 0x4C); put("DEL", 0x4C)
        put("INSERT", 0x49); put("INS", 0x49)
        put("HOME", 0x4A); put("END", 0x4D)
        put("PAGEUP", 0x4B); put("PGUP", 0x4B)
        put("PAGEDOWN", 0x4E); put("PGDN", 0x4E)
        put("UP", 0x52); put("DOWN", 0x51); put("LEFT", 0x50); put("RIGHT", 0x4F)
        put("CAPSLOCK", 0x39); put("CAPS", 0x39)
        put("NUMLOCK", 0x53)
        put("SCROLLLOCK", 0x47)
        put("PRINTSCREEN", 0x46); put("PRTSC", 0x46)
        put("PAUSE", 0x48); put("BREAK", 0x48)
        put("MENU", 0x65); put("APPLICATION", 0x65); put("APP", 0x65)
        // Rubber Ducky Script key aliases.
        put("UPARROW", 0x52); put("DOWNARROW", 0x51)
        put("LEFTARROW", 0x50); put("RIGHTARROW", 0x4F)

        // Function keys: F1-F12 are contiguous, then F13-F24 sit after PrintScreen.
        for (i in 1..12) put("F$i", 0x3A + (i - 1))
        for (i in 13..24) put("F$i", 0x68 + (i - 13))

        // Punctuation by name, for layouts that need the usage rather than the character.
        put("MINUS", 0x2D); put("EQUAL", 0x2E)
        put("LBRACKET", 0x2F); put("LEFTBRACKET", 0x2F)
        put("RBRACKET", 0x30); put("RIGHTBRACKET", 0x30)
        put("BACKSLASH", 0x31)
        put("SEMICOLON", 0x33)
        put("QUOTE", 0x34); put("APOSTROPHE", 0x34)
        put("GRAVE", 0x35); put("BACKTICK", 0x35)
        put("COMMA", 0x36); put("PERIOD", 0x37); put("DOT", 0x37)
        put("SLASH", 0x38)

        // Keypad.
        put("KP_SLASH", 0x54); put("KP_ASTERISK", 0x55)
        put("KP_MINUS", 0x56); put("KP_PLUS", 0x57)
        put("KP_ENTER", 0x58)
        for (i in 1..9) put("KP_$i", 0x58 + i)
        put("KP_0", 0x62); put("KP_PERIOD", 0x63)
        put("KP_EQUAL", 0x67); put("KP_COMMA", 0x85)

        // Editing / media keys that live on the keyboard page.
        put("EXECUTE", 0x74); put("HELP", 0x75)
        put("STOP", 0x78); put("AGAIN", 0x79)
        put("UNDO", 0x7A); put("CUT", 0x7B)
        put("COPY", 0x7C); put("PASTE", 0x7D)
        put("FIND", 0x7E); put("MUTE", 0x7F)
        put("VOLUP", 0x80); put("VOLUMEUP", 0x80)
        put("VOLDOWN", 0x81); put("VOLUMEDOWN", 0x81)

        // International keys and language keys.
        for (i in 1..9) put("INT$i", 0x86 + i)
        for (i in 1..9) put("LANG$i", 0x8F + i)
    }

    /** A key by name: `KEY ENTER`, `KEY F5`, `KEY A`, `KEY KP_7`. Null when unknown. */
    fun forName(name: String): PayloadKey? =
        named[name.trim().uppercase()]?.let { PayloadKey(it) }

    /** Modifier names accepted inside `COMBO`, `KEYDOWN` and `KEYUP`. */
    fun modifierForName(name: String): Int? = when (name.trim().uppercase()) {
        "CTRL", "CONTROL", "LCTRL", "LCONTROL" -> MOD_LEFT_CTRL
        "RCTRL", "RCONTROL", "RIGHTCONTROL" -> MOD_RIGHT_CTRL
        "SHIFT", "LSHIFT" -> MOD_LEFT_SHIFT
        "RSHIFT" -> MOD_RIGHT_SHIFT
        "ALT", "LALT", "OPTION" -> MOD_LEFT_ALT
        "RALT", "ROPTION" -> MOD_RIGHT_ALT
        "WIN", "META", "CMD", "GUI", "SUPER", "LWIN", "WINDOWS", "COMMAND" -> MOD_LEFT_GUI
        "RWIN", "RMETA", "RCMD", "RGUI", "RWINDOWS", "RCOMMAND" -> MOD_RIGHT_GUI
        else -> null
    }
}
