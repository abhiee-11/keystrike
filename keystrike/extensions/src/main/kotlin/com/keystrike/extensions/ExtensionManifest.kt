package com.keystrike.extensions

/** What an extension package is allowed to contribute. */
enum class ExtensionType {
    SNIPPETS, LAYOUT, THEME, UNKNOWN;

    companion object {
        fun byName(value: String?): ExtensionType = when (value?.lowercase()) {
            "snippets" -> SNIPPETS
            "layout", "keyboard" -> LAYOUT
            "theme" -> THEME
            else -> UNKNOWN
        }
    }
}

data class ExtensionManifest(
    val id: String,
    val name: String,
    val version: String,
    val type: ExtensionType,
    val description: String,
) {
    companion object {
        /** Parses the flat key/value form of manifest.json using a caller-supplied field map. */
        fun fromFields(fields: Map<String, String>): Result<ExtensionManifest> {
            val id = fields["id"]?.trim().orEmpty()
            val name = fields["name"]?.trim().orEmpty()
            if (id.isEmpty()) return Result.failure(ManifestError("manifest is missing \"id\""))
            if (name.isEmpty()) return Result.failure(ManifestError("manifest is missing \"name\""))
            if (!ID.matches(id)) return Result.failure(
                ManifestError("id must use letters, digits, dot, dash or underscore (got \"$id\")")
            )
            val type = ExtensionType.byName(fields["type"])
            if (type == ExtensionType.UNKNOWN) return Result.failure(
                ManifestError("type must be one of snippets, layout, theme (got \"${fields["type"]}\")")
            )
            return Result.success(
                ExtensionManifest(
                    id = id,
                    name = name,
                    version = fields["version"]?.trim().orEmpty().ifEmpty { "1.0.0" },
                    type = type,
                    description = fields["description"]?.trim().orEmpty(),
                )
            )
        }

        private val ID = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,63}$")
    }
}

class ManifestError(message: String) : IllegalArgumentException(message)

/** Validates snippet payloads loaded from an extension. */
object SnippetRules {

    data class Snippet(val title: String, val body: String)

    fun validate(snippets: List<Snippet>): List<String> {
        val problems = mutableListOf<String>()
        if (snippets.isEmpty()) problems += "extension declares no snippets"
        snippets.forEachIndexed { i, s ->
            if (s.title.isBlank()) problems += "snippet #${i + 1} has an empty title"
            if (s.body.isBlank()) problems += "snippet #${i + 1} (${s.title.ifBlank { "untitled" }}) has an empty body"
            if (s.title.length > 60) problems += "snippet #${i + 1} title is longer than 60 characters"
        }
        return problems
    }
}
