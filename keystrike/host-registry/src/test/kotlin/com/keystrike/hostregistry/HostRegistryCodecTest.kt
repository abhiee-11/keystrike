package com.keystrike.hostregistry

import org.junit.Assert.*
import org.junit.Test

class HostRegistryCodecTest {

    @Test fun normalisesSeparatorsAndCase() {
        assertEquals("AA:BB:CC:DD:EE:FF", HostRegistryCodec.normalise("aa-bb-cc-dd-ee-ff"))
    }

    @Test fun rejectsMalformedAddresses() {
        assertTrue(HostRegistryCodec.isMacAddress("AA:BB:CC:DD:EE:FF"))
        assertTrue(HostRegistryCodec.isMacAddress("aa-bb-cc-dd-ee-ff"))
        assertFalse(HostRegistryCodec.isMacAddress("AA:BB:CC:DD:EE"))
        assertFalse(HostRegistryCodec.isMacAddress("not a mac"))
    }

    @Test fun encodeDecodeRoundTrip() {
        val hosts = listOf(SavedHost("Desktop PC", "AA:BB:CC:DD:EE:FF"), SavedHost("Laptop", "11:22:33:44:55:66"))
        assertEquals(hosts, HostRegistryCodec.decode(HostRegistryCodec.encode(hosts)))
    }

    @Test fun upsertReplacesSameAddressWithoutDuplicating() {
        val base = listOf(SavedHost("Old", "AA:BB:CC:DD:EE:FF"))
        val updated = HostRegistryCodec.upsert(base, SavedHost("New", "aa-bb-cc-dd-ee-ff"))
        assertEquals(1, updated.size)
        assertEquals("New", updated[0].name)
        assertEquals("AA:BB:CC:DD:EE:FF", updated[0].address)
    }

    @Test fun removeIsAddressBased() {
        val hosts = listOf(SavedHost("A", "AA:BB:CC:DD:EE:FF"), SavedHost("B", "11:22:33:44:55:66"))
        assertEquals(1, HostRegistryCodec.remove(hosts, "aa:bb:cc:dd:ee:ff").size)
    }
}
