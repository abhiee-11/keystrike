package com.keystrike.documentation

data class DocEntry(
    val section: String,
    val signature: String,
    val description: String,
    val example: String = "",
)

/** Single source of truth for the in-app language reference. */
object LanguageReference {

    val entries: List<DocEntry> = listOf(
        DocEntry("Text", "TEXT \"hello\"", "Types text with the selected keyboard layout. Characters the layout cannot produce are reported, never replaced silently."),
        DocEntry("Text", "TEXTLN \"hello\"", "Types text and presses Enter.", "TEXTLN \"ping example.com\""),
        DocEntry("Keys", "KEY ENTER", "Presses and releases a named key: ENTER, TAB, ESC, BACKSPACE, DELETE, HOME, END, PAGEUP, PAGEDOWN, arrows, F1-F12, SPACE."),
        DocEntry("Keys", "COMBO CTRL+ALT+T", "Holds the modifiers, taps the final key, then releases everything.", "COMBO META+R"),
        DocEntry("Keys", "HOLD SHIFT", "Holds a key or modifier until RELEASE or the end of the script.", "HOLD CTRL\nKEY A\nRELEASE ALL"),
        DocEntry("Keys", "RELEASE ALL", "Releases every held key and mouse button. Always safe to call."),
        DocEntry("Timing", "WAIT 500", "Pauses for N milliseconds. DELAY and SLEEP are aliases.", "WAIT 1200"),
        DocEntry("Flow", "REPEAT 3 ... END", "Repeats the enclosed block N times. Blocks nest.", "REPEAT 5\n  KEY DOWN\n  WAIT 100\nEND"),
        DocEntry("Flow", "PARAM name \"default\"", "Declares a runtime parameter. The value can be changed on the Execute screen before running."),
        DocEntry("Flow", "LET name \"value\"", "Binds a variable. TEXT and TEXTLN substitute a variable when the whole value matches the name.", "LET user \"alice\"\nTEXT user"),
        DocEntry("Mouse", "MOUSE MOVE dx dy", "Moves the pointer by relative HID units, -127..127 per call."),
        DocEntry("Mouse", "MOUSE CLICK LEFT", "Clicks LEFT, RIGHT or MIDDLE."),
        DocEntry("Mouse", "MOUSE SCROLL n", "Scrolls the wheel; negative scrolls down."),
        DocEntry("Syntax", "REM comment", "Comment line. # and // work the same way."),
        DocEntry("Syntax", "Labels and case", "Keywords are case-insensitive. One statement per line."),
        DocEntry("Execution", "Dry run", "Runs the real parser, compiler and interpreter against a recording sink. Nothing reaches Bluetooth, but the report bytes are the ones a device would send."),
        DocEntry("Execution", "Bluetooth run", "Sends the same reports over Bluetooth Classic HID to the connected host."),
        DocEntry("Execution", "Emergency stop", "Stop cancels the run and releases every held key and mouse button before the connection is kept open."),
        DocEntry("Layouts", "US / UK / DE / FR", "Character-to-scancode tables. A character missing from the layout produces a warning naming the character and the line."),
        DocEntry("Safety", "No auto-run", "Opening the app never transmits. Execution starts only from an explicit run action."),
    )

    val sections: List<String> = entries.map { it.section }.distinct()

    fun search(query: String): List<DocEntry> {
        if (query.isBlank()) return entries
        val q = query.trim()
        return entries.filter {
            it.signature.contains(q, true) ||
                it.description.contains(q, true) ||
                it.section.contains(q, true) ||
                it.example.contains(q, true)
        }
    }
}
