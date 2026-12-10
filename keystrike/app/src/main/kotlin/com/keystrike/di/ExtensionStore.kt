package com.keystrike.di

import android.content.Context
import com.keystrike.extensions.ExtensionManifest
import com.keystrike.typing.KeyStroke
import com.keystrike.typing.Layout
import org.json.JSONObject
import java.io.File

data class ExtensionInfo(
    val id: String,
    val name: String,
    val version: String,
    val type: String,
    val description: String,
    val enabled: Boolean,
    val dir: File,
)

data class Snippet(val title: String, val body: String)

/**
 * Local extension packages. Each extension is a directory with manifest.json:
 *   { "id": "...", "name": "...", "version": "1.0", "type": "snippets|layout", "description": "..." }
 * type=snippets  -> optional snippets.json: [ {"title": "...", "body": "..."} ]
 * type=layout    -> layout.json: { "name": "DVORAK", "map": { "a": {"usage": 30, "mods": 0} } }
 * No code is executed; packages only contribute data.
 */
class ExtensionStore(context: Context) {
    private val root = File(context.filesDir, "extensions").also { it.mkdirs() }
    private val prefs = context.getSharedPreferences("keystrike_extensions", Context.MODE_PRIVATE)

    fun list(): List<ExtensionInfo> = root.listFiles()?.filter { it.isDirectory }?.mapNotNull { dir ->
        val mf = File(dir, "manifest.json")
        if (!mf.exists()) return@mapNotNull null
        try {
            val j = JSONObject(mf.readText())
            ExtensionInfo(
                id = j.optString("id", dir.name),
                name = j.optString("name", dir.name),
                version = j.optString("version", "0"),
                type = j.optString("type", "snippets"),
                description = j.optString("description", ""),
                enabled = prefs.getBoolean("enabled_${dir.name}", true),
                dir = dir,
            )
        } catch (e: Exception) { null }
    }?.sortedBy { it.name } ?: emptyList()

    fun setEnabled(id: String, enabled: Boolean) = prefs.edit().putBoolean("enabled_$id", enabled).apply()

    fun remove(id: String) { File(root, id).deleteRecursively() }

    fun snippets(): List<Snippet> = list().filter { it.enabled && it.type == "snippets" }.flatMap { ext ->
        val f = File(ext.dir, "snippets.json")
        if (!f.exists()) emptyList() else try {
            val arr = org.json.JSONArray(f.readText())
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                Snippet(o.optString("title"), o.optString("body"))
            }
        } catch (e: Exception) { emptyList() }
    }

    fun layouts(): List<Layout> = list().filter { it.enabled && it.type == "layout" }.mapNotNull { ext ->
        val f = File(ext.dir, "layout.json")
        if (!f.exists()) return@mapNotNull null
        try {
            val j = JSONObject(f.readText())
            val map = mutableMapOf<Char, KeyStroke>()
            val m = j.optJSONObject("map") ?: return@mapNotNull null
            m.keys().forEach { k ->
                val o = m.optJSONObject(k) ?: return@forEach
                if (k.length == 1) map[k[0]] = KeyStroke(o.optInt("usage"), o.optInt("mods", 0))
            }
            JsonLayout(j.optString("name", ext.name), map)
        } catch (e: Exception) { null }
    }

    /** Installs from a pasted manifest; the payload files can be dropped into the created folder. */
    fun installFromManifest(json: String): Result<ExtensionInfo> = try {
        val j = JSONObject(json)
        val manifest = ExtensionManifest.fromFields(flatFields(j)).getOrElse { return Result.failure(it) }
        val dir = File(root, manifest.id).also { it.mkdirs() }
        File(dir, "manifest.json").writeText(json)
        Result.success(manifest.toInfo(dir))
    } catch (e: Exception) { Result.failure(e) }

    fun installFromZip(zipFile: File): Result<ExtensionInfo> = try {
        val tmp = File(root, "_tmp_${System.currentTimeMillis()}").also { it.mkdirs() }
        java.util.zip.ZipInputStream(zipFile.inputStream()).use { zin ->
            var e = zin.nextEntry
            while (e != null) {
                if (!e.isDirectory) {
                    val t = File(tmp, e.name)
                    t.parentFile?.mkdirs()
                    t.outputStream().use { zin.copyTo(it) }
                }
                zin.closeEntry(); e = zin.nextEntry
            }
        }
        val manifest = File(tmp, "manifest.json")
        if (!manifest.exists()) { tmp.deleteRecursively(); return Result.failure(IllegalArgumentException("manifest.json missing")) }
        val parsed = ExtensionManifest.fromFields(flatFields(JSONObject(manifest.readText())))
            .getOrElse { tmp.deleteRecursively(); return Result.failure(it) }
        val target = File(root, parsed.id)
        if (target.exists()) target.deleteRecursively()
        if (!tmp.renameTo(target)) { tmp.copyRecursively(target, overwrite = true); tmp.deleteRecursively() }
        Result.success(parsed.toInfo(target))
    } catch (e: Exception) { Result.failure(e) }

    private fun flatFields(j: JSONObject): Map<String, String> {
        val out = mutableMapOf<String, String>()
        j.keys().forEach { key ->
            if (!j.isNull(key)) {
                val v = j.get(key)
                if (v !is JSONObject && v !is org.json.JSONArray) out[key] = v.toString()
            }
        }
        return out
    }

    private fun ExtensionManifest.toInfo(dir: File) = ExtensionInfo(
        id = id,
        name = name,
        version = version,
        type = type.name.lowercase(),
        description = description,
        enabled = prefs.getBoolean("enabled_$id", true),
        dir = dir,
    )

    fun sampleSnippetManifest(): String =
        """{"id":"my_snippets","name":"My Snippets","version":"1.0","type":"snippets","description":"Personal snippets"}"""
}

class JsonLayout(override val name: String, private val map: Map<Char, KeyStroke>) : Layout {
    override fun map(char: Char): KeyStroke? = map[char]
}
