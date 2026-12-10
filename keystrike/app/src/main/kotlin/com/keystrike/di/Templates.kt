package com.keystrike.di

/**
 * Built-in starting points. Each template is real KEYSTRIKE source that parses
 * and validates; nothing here is a stub.
 */
data class ScriptTemplate(
    val id: String,
    val name: String,
    val category: String,
    val description: String,
    val source: String,
)

object Templates {
    val all: List<ScriptTemplate> = listOf(
        ScriptTemplate(
            id = "hello",
            name = "Hello World",
            category = "Basics",
            description = "Type a line of text and press Enter.",
            source = """
                REM Hello World
                TEXT "Hello from KEYSTRIKE"
                KEY ENTER
            """.trimIndent()
        ),
        ScriptTemplate(
            id = "launch_terminal",
            name = "Open Terminal (Linux)",
            category = "Basics",
            description = "Ctrl+Alt+T, wait, then type a command.",
            source = """
                REM Opens a terminal on most Linux desktops
                COMBO CTRL+ALT+T
                WAIT 1200
                TEXT "echo keystrike"
                KEY ENTER
            """.trimIndent()
        ),
        ScriptTemplate(
            id = "run_dialog",
            name = "Windows Run Dialog",
            category = "Basics",
            description = "Win+R, type a command, run it.",
            source = """
                REM Windows Run dialog
                COMBO META+R
                WAIT 700
                TEXT "notepad"
                KEY ENTER
            """.trimIndent()
        ),
        ScriptTemplate(
            id = "repeat_keys",
            name = "Repeat Keystrokes",
            category = "Control flow",
            description = "Loop a key press a fixed number of times with a delay.",
            source = """
                REM Press Down ten times
                REPEAT 10
                  KEY DOWN
                  WAIT 120
                END
            """.trimIndent()
        ),
        ScriptTemplate(
            id = "params",
            name = "Parameterised Script",
            category = "Control flow",
            description = "Declare runtime parameters and substitute them with LET.",
            source = """
                REM Fill the parameter at run time in Execute
                PARAM username "alice"
                PARAM target "example.com"

                TEXT username
                KEY TAB
                TEXT target
                KEY ENTER
            """.trimIndent()
        ),
        ScriptTemplate(
            id = "hold_modifier",
            name = "Hold & Release",
            category = "Control flow",
            description = "Explicitly hold modifiers across steps, then release everything.",
            source = """
                REM Shift-select a range, then release
                HOLD SHIFT
                KEY DOWN
                KEY DOWN
                KEY DOWN
                RELEASE ALL
            """.trimIndent()
        ),
        ScriptTemplate(
            id = "mouse",
            name = "Mouse Gesture",
            category = "Mouse",
            description = "Move the pointer, click, and scroll.",
            source = """
                REM Mouse basics (relative movement)
                MOUSE MOVE 40 0
                MOUSE CLICK LEFT
                WAIT 200
                MOUSE SCROLL -3
            """.trimIndent()
        ),
        ScriptTemplate(
            id = "shortcut_sheet",
            name = "Common Shortcuts",
            category = "Reference",
            description = "Copy, paste, select-all, save and close.",
            source = """
                REM A small shortcut drill
                COMBO CTRL+A
                COMBO CTRL+C
                WAIT 100
                COMBO CTRL+V
                COMBO CTRL+S
                COMBO ALT+F4
            """.trimIndent()
        ),
    )

    fun byId(id: String): ScriptTemplate? = all.firstOrNull { it.id == id }
}
