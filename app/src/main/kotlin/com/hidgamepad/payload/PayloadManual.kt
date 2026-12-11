package com.hidgamepad.payload

/**
 * The payload language reference.
 *
 * One source of truth for two consumers: the commands sheet in the app, and the clipboard text
 * handed to another writer ("copy this"). Keep it accurate - a wrong syntax here produces scripts
 * that fail on the phone.
 */
object PayloadManual {

    data class Command(val syntax: String, val summary: String)

    /** Pairing and reconnection, in the order the user does it. */
    val connectionSteps: List<String> = listOf(
        "Turn the HID controller switch ON (top of the Settings list, or the master switch).",
        "Open Devices / Settings > Connection (controller app) or this screen's Choose host list.",
        "Put the phone in pairing mode, then pair from the host (lines below).",
        "Confirm the pairing code on both devices.",
        "Back in the app, pick the host in Devices and tap Connect.",
    )

    val pairingLines: List<String> = listOf(
        "Windows: Settings > Bluetooth & devices > Add device > Bluetooth > the phone",
        "macOS: System Settings > Bluetooth > Connect beside the phone",
        "Linux: bluetoothctl scan on; pair <MAC>; trust <MAC>; connect <MAC>",
        "Android: Settings > Bluetooth > pair",
    )

    val connectionNotes: List<String> = listOf(
        "Run needs the status line to read Connected: <host>.",
        "After sleep or a dropped link: turn HID off and on, then Connect again.",
        "One host is connected at a time; the phone may stay bonded to several.",
        "Host type (Windows PC / Android / Other) changes mapping only, never the HID " +
            "descriptor, so switching it never needs a re-pair.",
        "If a host stops recognising the phone, remove the pairing on the host and pair again.",
    )

    /** Per-host shortcuts: the same keystroke means different things on each OS. */
    data class HostShortcut(
        val host: String,
        val guiKey: String,
        val lock: String,
        val terminal: String,
        val searchOrRun: String,
    )

    val hosts: List<HostShortcut> = listOf(
        HostShortcut(
            host = "Windows",
            guiKey = "WIN",
            lock = "COMBO WIN+L",
            terminal = "COMBO WIN+R, TEXT cmd, KEY ENTER",
            searchOrRun = "COMBO WIN+R",
        ),
        HostShortcut(
            host = "macOS",
            guiKey = "WIN = Command",
            lock = "COMBO CTRL+WIN+Q",
            terminal = "COMBO WIN+SPACE, TEXT Terminal, KEY ENTER",
            searchOrRun = "COMBO WIN+SPACE (Spotlight)",
        ),
        HostShortcut(
            host = "Linux (GNOME/KDE)",
            guiKey = "WIN = Super",
            lock = "COMBO WIN+L",
            terminal = "COMBO CTRL+ALT+T",
            searchOrRun = "COMBO ALT+F2",
        ),
    )

    /** Rubber Ducky Script (DuckyScript) compatibility, line by line. */
    val duckyCompatibility: List<String> = listOf(
        "Classic Rubber Ducky lines work alongside the commands above; nothing else changes.",
        "- REM comment                            same",
        "- REM_BLOCK ... END_REM                  comment block",
        "- STRING <text>                          = TEXT",
        "- STRINGLN <text>                        type text then Enter",
        "- DELAY <ms>                             = WAIT (aliases DELAY, SLEEP)",
        "- DEFAULTDELAY <ms>                      = DEFAULT_DELAY",
        "- REPEAT <n>                             repeat previous line n more times",
        "- Bare key lines: ENTER, RETURN, TAB, ESC, ESCAPE, BACKSPACE, BKSP, SPACE,",
        "  SPACEBAR, F1-F24, UP/DOWN/LEFT/RIGHT, UPARROW/DOWNARROW/LEFTARROW/RIGHTARROW,",
        "  HOME, END, PAGEUP, PAGEDOWN, INSERT, INS, DELETE, DEL, CAPSLOCK, NUMLOCK,",
        "  SCROLLLOCK, PRINTSCREEN, PAUSE, BREAK, MENU, APP, every key in KEY NAMES.",
        "- Modifier combos, one key per line, separated by space, hyphen or plus:",
        "  CTRL ALT DELETE   CTRL-ALT-DELETE   CTRL+ALT+DELETE   CTRL SHIFT ESC   GUI r",
        "  Modifier aliases: CTRL/CONTROL/LCTRL/LCONTROL  SHIFT/LSHIFT",
        "  ALT/LALT/OPTION  GUI/WIN/CMD/META/SUPER/WINDOWS/COMMAND/LWIN",
        "  right side: RCTRL/RCONTROL  RSHIFT  RALT/ROPTION  RGUI/RWIN/RMETA/RCMD/",
        "  RWINDOWS/RCOMMAND. A lone modifier presses that modifier alone.",
        "- GUI, WINDOWS or COMMAND = WIN; on macOS WIN = Command. OPTION = ALT.",
        "- Keystrike uses COMBO for explicit combos; KEYDOWN/KEYUP, KEYCODE, RAW and",
        "  DEFAULT_DELAY forms are Keystrike extras. DuckyScript commands not listed",
        "  here are rejected with a line number, not silently skipped.",
    )

    val commands: List<Command> = listOf(
        Command(
            "# text    // text    REM text",
            "Comment. Ignored, including the rest of the line.",
        ),
        Command(
            "TEXT <text>",
            "Type the text on a US layout. Aliases STRING and TYPE. " +
                "Escapes: \\n, \\t, \\\\, \\\". Quotes are optional.",
        ),
        Command(
            "KEY <name>",
            "Press and release one key, e.g. KEY ENTER.",
        ),
        Command(
            "KEYCODE <usage>",
            "The same by numeric HID usage, decimal or 0x, e.g. KEYCODE 0x2C (space).",
        ),
        Command(
            "COMBO <MOD+...+KEY>",
            "Hold modifiers for one key, then release all, e.g. COMBO CTRL+SHIFT+T.",
        ),
        Command(
            "KEYDOWN <MOD+...+KEY>",
            "Press and keep holding. Nothing is released until KEYUP or Stop. Alias HOLD.",
        ),
        Command(
            "KEYUP <MOD+...+KEY> | ALL",
            "Release one held key, or everything with KEYUP ALL. Alias RELEASE.",
        ),
        Command(
            "RAW <8 hex bytes>",
            "Send report ID 1 verbatim: modifiers, 0, then six usages.",
        ),
        Command("WAIT <ms>", "Pause 0-60000 ms. Aliases DELAY and SLEEP."),
        Command("REPEAT <n>", "Repeat the previous command line n more times (1-1000)."),
        Command("DEFAULT_DELAY <ms>", "Pause after every key sent from this line on (0-60000)."),
        Command("STRINGLN <text>", "Rubber Ducky: type the text, then press Enter."),
        Command("REM_BLOCK", "Rubber Ducky: comment lines until END_REM."),
        Command("END_REM", "Ends a REM_BLOCK comment block."),
    )

    val keyNames: String = listOf(
        "Letters A-Z and digits 0-9.",
        "ENTER/RETURN, ESC/ESCAPE, BACKSPACE/BKSP, TAB, SPACE, DELETE/DEL, INSERT/INS, " +
            "HOME, END, PAGEUP/PGUP, PAGEDOWN/PGDN, UP, DOWN, LEFT, RIGHT.",
        "CAPSLOCK/CAPS, NUMLOCK, SCROLLLOCK, PRINTSCREEN/PRTSC, PAUSE/BREAK, " +
            "MENU/APPLICATION/APP.",
        "Function keys F1 to F24.",
        "Punctuation by name: MINUS, EQUAL, LBRACKET, RBRACKET, BACKSLASH, SEMICOLON, QUOTE, " +
            "GRAVE, COMMA, PERIOD, SLASH.",
        "Keypad: KP_0 to KP_9, KP_SLASH, KP_ASTERISK, KP_MINUS, KP_PLUS, KP_ENTER, " +
            "KP_PERIOD, KP_EQUAL, KP_COMMA.",
        "Keyboard-page extras: EXECUTE, HELP, STOP, AGAIN, UNDO, CUT, COPY, PASTE, FIND, " +
            "MUTE, VOLUP, VOLDOWN.",
        "International and language: INT1-INT9, LANG1-LANG9.",
        "Anything else on the keyboard page: KEYCODE <0x04-0xFF>.",
    ).joinToString("\n")

    /**
     * What gets copied. Written for an assistant that has never seen this app: identity,
     * transport, execution model, grammar, limits, examples. No host-specific names.
     */
    val text: String = buildString {
        appendLine("BLUETOOTH CONTROLLER - KEYSTRIKE SCRIPT REFERENCE")
        appendLine("====================================================")
        appendLine()
        appendLine("WHAT THIS IS")
        appendLine("Keystrike is a Bluetooth HID keyboard runner (BadUSB class): the phone types,")
        appendLine("the host executes what a keyboard could type.")
        appendLine()
        appendLine("BEFORE WRITING A SCRIPT (AI ASSISTANTS)")
        appendLine("Do not write a script yet. Ask the user:")
        appendLine("  1. Which host is it for: Windows, macOS or Linux?")
        appendLine("  2. Which keyboard layout is that host set to? (Assume US only when told.)")
        appendLine("  3. What should the script do, and does the host need time to open a window?")
        appendLine("Then use only that host's shortcuts. The same script does not work across")
        appendLine("hosts: WIN means Super on Linux and Command on macOS.")
        appendLine()
        appendLine("TRANSPORT")
        appendLine("- Bluetooth Classic HID, one composite descriptor; keyboard is report ID 1.")
        appendLine("- Report is 8 bytes: [modifiers][reserved 0][key1]..[key6] (USB HID keyboard).")
        appendLine("- Maximum 6 simultaneous keys. Extra keys are sent lowest usage first.")
        appendLine("- Run is triggered in the app; a connected, paired host is required.")
        appendLine("- Ctrl+Alt+Del is not injectable by HID; on Windows use WIN+L to lock.")
        appendLine()
        appendLine("CONNECTING A HOST")
        connectionSteps.forEachIndexed { index, step ->
            appendLine("  " + (index + 1) + ". " + step)
        }
        appendLine("  Pairing from the host:")
        for (line in pairingLines) appendLine("    " + line)
        appendLine("  Notes:")
        for (note in connectionNotes) appendLine("    - " + note)
        appendLine()
        appendLine("HOW A SCRIPT RUNS")
        appendLine("- Text -> parser/compiler -> report runner -> Bluetooth HID -> host.")
        appendLine("- Compilation is all-or-nothing. An unknown command, unknown key, or a character")
        appendLine("  the US layout cannot type rejects the whole script and names the line.")
        appendLine("- Dry run compiles and records reports without sending them.")
        appendLine()
        appendLine("COMMANDS (one per line, case-insensitive command word)")
        for (command in commands) {
            appendLine("  " + command.syntax)
            appendLine("      " + command.summary)
        }
        appendLine()
        appendLine("HOST SHORTCUTS")
        for (host in hosts) {
            appendLine("  " + host.host + "  (GUI key: " + host.guiKey + ")")
            appendLine("    lock:      " + host.lock)
            appendLine("    terminal:  " + host.terminal)
            appendLine("    run/search: " + host.searchOrRun)
        }
        appendLine("  Android hosts: text fields accept typing; shortcuts vary by ROM.")
        appendLine()
        appendLine("KEY NAMES")
        appendLine(keyNames)
        appendLine()
        appendLine("MODIFIERS")
        appendLine("  CTRL, SHIFT, ALT, WIN (aliases: CONTROL, CMD, GUI, META, SUPER)")
        appendLine("  Right side: RCTRL, RSHIFT, RALT, RWIN. Left side explicitly: LCTRL, LSHIFT,")
        appendLine("  LALT, LWIN.")
        appendLine("  Combine with + before a key: COMBO CTRL+ALT+T, KEYDOWN SHIFT+CTRL.")
        appendLine()
        appendLine("RULES")
        appendLine("1. Blank lines and comments (#, //, REM) are ignored.")
        appendLine("2. TEXT is US layout; the host must be set to US too, or use KEYCODE/RAW.")
        appendLine("   Characters outside the layout are refused, never substituted.")
        appendLine("3. WAIT and DEFAULT_DELAY are milliseconds, 0-60000. REPEAT is 1-1000.")
        appendLine("4. COMBO needs at least one modifier.")
        appendLine("5. KEYDOWN holds a key; KEYUP <spec> releases that key; KEYUP ALL clears all.")
        appendLine("6. RAW is exactly 8 hex bytes and is sent verbatim as report ID 1.")
        appendLine("7. There are no variables, conditions or loops. REPEAT is the only repetition.")
        appendLine()
        appendLine("RUBBER DUCKY SCRIPT COMPATIBILITY (DuckyScript)")
        for (line in duckyCompatibility) appendLine(line)
        appendLine()
        appendLine("EXAMPLES")
        appendLine("# open Notepad on the host")
        appendLine("WAIT 500")
        appendLine("COMBO WIN+R")
        appendLine("WAIT 800")
        appendLine("TEXT notepad")
        appendLine("KEY ENTER")
        appendLine("WAIT 1200")
        appendLine("TEXT Hello from the phone")
        appendLine()
        appendLine("# lock, Windows or Linux")
        appendLine("WAIT 300")
        appendLine("COMBO WIN+L")
        appendLine()
        appendLine("# lock, macOS")
        appendLine("WAIT 300")
        appendLine("COMBO CTRL+WIN+Q")
        appendLine()
        appendLine("# hold Shift across two keys")
        appendLine("KEYDOWN SHIFT")
        appendLine("KEY A")
        appendLine("KEY B")
        appendLine("KEYUP SHIFT")
        appendLine()
        appendLine("# raw report: Shift + A")
        appendLine("RAW 02 00 04 00 00 00 00 00")
        appendLine()
        appendLine("Write new scripts using only the commands above.")
    }
}

