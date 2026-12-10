package com.keystrike.hostregistry

import com.keystrike.storage.Tsv

data class SavedHost(val name: String, val address: String)

/**
 * Persistence format for the host list: one TSV row per host, so it can be
 * inspected, diffed and backed up without a database.
 */
object HostRegistryCodec {

    private val MAC = Regex("^([0-9A-Fa-f]{2}[:-]){5}[0-9A-Fa-f]{2}$")

    fun isMacAddress(value: String): Boolean = MAC.matches(value.trim())

    fun normalise(address: String): String =
        address.trim().uppercase().replace('-', ':')

    fun encode(hosts: List<SavedHost>): String =
        hosts.joinToString("\n") { Tsv.encode(it.name, normalise(it.address)) }

    fun decode(text: String): List<SavedHost> =
        Tsv.decodeAll(text).mapNotNull { row ->
            if (row.size < 2 || row[1].isBlank()) null
            else SavedHost(row[0].ifBlank { row[1] }, row[1])
        }.distinctBy { it.address }

    /** Adds or replaces by address, keeping user ordering stable. */
    fun upsert(hosts: List<SavedHost>, host: SavedHost): List<SavedHost> {
        val normalised = host.copy(address = normalise(host.address))
        val existing = hosts.indexOfFirst { normalise(it.address) == normalised.address }
        return if (existing >= 0) hosts.toMutableList().also { it[existing] = normalised }
        else hosts + normalised
    }

    fun remove(hosts: List<SavedHost>, address: String): List<SavedHost> =
        hosts.filterNot { normalise(it.address) == normalise(address) }
}
