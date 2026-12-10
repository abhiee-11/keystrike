package com.keystrike.compatibility

/** Target operating system. KEYSTRIKE never guesses this; the user selects it. */
enum class OsProfile(val label: String) {
    UNIVERSAL("Universal"),
    WINDOWS("Windows"),
    MACOS("macOS"),
    LINUX("Linux");

    companion object {
        fun byName(name: String?): OsProfile =
            entries.firstOrNull { it.name.equals(name, true) } ?: UNIVERSAL
    }
}

enum class AdviceLevel { INFO, WARNING }

data class Advice(val level: AdviceLevel, val message: String)

/**
 * Host-OS conventions that cannot be derived from HID alone. These are advisory:
 * the report bytes are always exactly what the script asked for.
 */
object CompatibilityAdvisor {

    fun advise(source: String, profile: OsProfile): List<Advice> {
        if (profile == OsProfile.UNIVERSAL) return emptyList()
        val out = mutableListOf<Advice>()
        val upper = source.uppercase()

        val usesMeta = Regex("\\b(META|GUI|WIN|CMD|SUPER)\\b").containsMatchIn(upper)
        val usesCtrl = Regex("\\bCTRL\\b").containsMatchIn(upper)
        val usesAltGraph = upper.contains("ALTGR")
        val usesMenuKey = Regex("\\bKEY\\s+(MENU|CONTEXT)\\b").containsMatchIn(upper)

        when (profile) {
            OsProfile.MACOS -> {
                if (usesCtrl) out += Advice(
                    AdviceLevel.INFO,
                    "macOS: most application shortcuts use CMD (META). CTRL is sent literally and still works in terminals.",
                )
                if (usesMeta) out += Advice(
                    AdviceLevel.INFO,
                    "macOS: META is mapped to Command by the host. Windows-key shortcuts will not behave the same.",
                )
                if (usesAltGraph) out += Advice(
                    AdviceLevel.WARNING,
                    "macOS has no AltGr; characters that need it are unmapped on this profile.",
                )
            }
            OsProfile.WINDOWS -> {
                if (usesMeta) out += Advice(
                    AdviceLevel.INFO,
                    "Windows: META is the Windows key. COMBO META+R opens Run.",
                )
                if (usesCtrl && upper.contains("CTRL+ALT+T")) out += Advice(
                    AdviceLevel.INFO,
                    "Ctrl+Alt+T does not open a terminal on Windows by default.",
                )
                if (usesMenuKey) out += Advice(
                    AdviceLevel.INFO,
                    "Windows: MENU is the context-menu key.",
                )
            }
            OsProfile.LINUX -> {
                if (usesMeta) out += Advice(
                    AdviceLevel.INFO,
                    "Linux: META is usually the Super key, which desktop environments bind heavily.",
                )
                if (usesCtrl && upper.contains("COMBO CTRL+ALT+")) out += Advice(
                    AdviceLevel.INFO,
                    "Ctrl+Alt+<key> often switches virtual terminals; the host may leave the GUI.",
                )
            }
            OsProfile.UNIVERSAL -> Unit
        }
        return out
    }

    /** Human-readable one-liner about what a modifier becomes on a host. */
    fun modifierLabel(modifier: String, profile: OsProfile): String {
        val m = modifier.uppercase()
        return when {
            m in setOf("META", "GUI", "WIN", "CMD", "SUPER") -> when (profile) {
                OsProfile.WINDOWS -> "Windows key"
                OsProfile.MACOS -> "Command"
                OsProfile.LINUX -> "Super"
                OsProfile.UNIVERSAL -> "Meta/GUI key (host-dependent)"
            }
            m == "CTRL" -> if (profile == OsProfile.MACOS) "Control (not Command)" else "Control"
            m == "ALT" -> if (profile == OsProfile.MACOS) "Option" else "Alt"
            m == "SHIFT" -> "Shift"
            else -> modifier
        }
    }
}
