package com.keystrike.di

import android.content.Context
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Workspace backup: scripts, snapshots, history and host list in one zip. */
class BackupManager(private val context: Context) {
    private val root = context.filesDir

    fun createBackup(): File {
        val out = File(root, "backups/keystrike-backup-${System.currentTimeMillis()}.zip")
        out.parentFile?.mkdirs()
        ZipOutputStream(out.outputStream().buffered()).use { zip ->
            listOf("scripts", "snapshots", "history").forEach { dir ->
                val d = File(root, dir)
                if (d.exists()) addDir(zip, d, dir)
            }
            val hosts = File(root, "shared_prefs/keystrike_hosts.xml")
            if (hosts.exists()) {
                zip.putNextEntry(ZipEntry("hosts.xml"))
                hosts.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        return out
    }

    fun restore(zipFile: File): Result<Int> = try {
        var restored = 0
        ZipInputStream(zipFile.inputStream().buffered()).use { zin ->
            var e = zin.nextEntry
            while (e != null) {
                if (!e.isDirectory) {
                    val name = e.name.removePrefix("/")
                    if (name.startsWith("scripts/") || name.startsWith("snapshots/") || name.startsWith("history/")) {
                        val target = File(root, name)
                        target.parentFile?.mkdirs()
                        target.outputStream().use { zin.copyTo(it) }
                        restored++
                    } else if (name == "hosts.xml") {
                        val target = File(root, "shared_prefs/keystrike_hosts.xml")
                        target.parentFile?.mkdirs()
                        target.outputStream().use { zin.copyTo(it) }
                        restored++
                    }
                }
                zin.closeEntry()
                e = zin.nextEntry
            }
        }
        Result.success(restored)
    } catch (ex: Exception) {
        Result.failure(ex)
    }

    private fun addDir(zip: ZipOutputStream, dir: File, base: String) {
        dir.listFiles()?.forEach { f ->
            if (f.isDirectory) addDir(zip, f, "$base/${f.name}")
            else {
                zip.putNextEntry(ZipEntry("$base/${f.name}"))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    fun listBackups(): List<File> =
        File(root, "backups").listFiles()?.sortedByDescending { it.lastModified() }?.toList() ?: emptyList()
}
