package com.keystrike.typing

object KeyMap {
    const val MOD_LCTRL = 0x01
    const val MOD_LSHIFT = 0x02
    const val MOD_LALT = 0x04
    const val MOD_LMETA = 0x08
    const val MOD_RCTRL = 0x10
    const val MOD_RSHIFT = 0x20
    const val MOD_RALT = 0x40
    const val MOD_RMETA = 0x80

    val MODIFIERS: Map<String, Int> = mapOf(
        "CTRL" to MOD_LCTRL, "CONTROL" to MOD_LCTRL, "LCTRL" to MOD_LCTRL,
        "SHIFT" to MOD_LSHIFT, "LSHIFT" to MOD_LSHIFT,
        "ALT" to MOD_LALT, "LALT" to MOD_LALT, "OPTION" to MOD_LALT,
        "META" to MOD_LMETA, "GUI" to MOD_LMETA, "WIN" to MOD_LMETA, "CMD" to MOD_LMETA, "SUPER" to MOD_LMETA,
        "RCTRL" to MOD_RCTRL, "RSHIFT" to MOD_RSHIFT, "RALT" to MOD_RALT, "RMETA" to MOD_RMETA,
    )

    // name -> usage id
    val KEYS: Map<String, Int> = buildMap {
        // letters
        for (c in 'A'..'Z') put(c.toString(), 0x04 + (c - 'A'))
        // numbers
        put("1", 0x1E); put("2", 0x1F); put("3", 0x20); put("4", 0x21); put("5", 0x22)
        put("6", 0x23); put("7", 0x24); put("8", 0x25); put("9", 0x26); put("0", 0x27)
        put("ENTER", 0x28); put("RETURN", 0x28)
        put("ESC", 0x29); put("ESCAPE", 0x29)
        put("BACKSPACE", 0x2A); put("BKSP", 0x2A)
        put("TAB", 0x2B)
        put("SPACE", 0x2C)
        put("MINUS", 0x2D); put("-", 0x2D)
        put("EQUAL", 0x2E); put("=", 0x2E)
        put("LBRACKET", 0x2F); put("[", 0x2F)
        put("RBRACKET", 0x30); put("]", 0x30)
        put("BACKSLASH", 0x31); put("\\", 0x31)
        put("SEMICOLON", 0x33); put(";", 0x33)
        put("QUOTE", 0x34); put("'", 0x34); put("APOSTROPHE", 0x34)
        put("GRAVE", 0x35); put("`", 0x35)
        put("COMMA", 0x36); put(",", 0x36)
        put("DOT", 0x37); put(".", 0x37); put("PERIOD", 0x37)
        put("SLASH", 0x38); put("/", 0x38)
        put("CAPSLOCK", 0x39)
        for (i in 1..12) put("F$i", 0x3A + (i - 1))
        put("PRINTSCREEN", 0x46); put("SCROLLLOCK", 0x47); put("PAUSE", 0x48)
        put("INSERT", 0x49); put("HOME", 0x4A); put("PAGEUP", 0x4B)
        put("DELETE", 0x4C); put("END", 0x4D); put("PAGEDOWN", 0x4E)
        put("RIGHT", 0x4F); put("LEFT", 0x50); put("DOWN", 0x51); put("UP", 0x52)
        put("NUMLOCK", 0x53)
    }

    fun modifierOf(name: String): Int? = MODIFIERS[name.uppercase()]
    fun usageOf(name: String): Int? = KEYS[name.uppercase()] ?: KEYS[name]
}
