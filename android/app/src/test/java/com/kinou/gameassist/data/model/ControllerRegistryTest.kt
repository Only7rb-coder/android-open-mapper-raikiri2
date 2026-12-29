package com.kinou.gameassist.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ControllerRegistryTest {
    private val usbEntry = VerifiedControllerEntry(
        manufacturer = "ASUS",
        model = "ROG Raikiri II Xbox",
        transport = ControllerTransport.USB_C,
        vendorId = 0x1234,
        productId = 0x5678,
        evidence = "Test fixture only; not a real Raikiri II hardware ID"
    )

    @Test
    fun registryDoesNotShipGuessedHardwareIds() {
        assertTrue(ControllerRegistry.verifiedEntries.isEmpty())
    }

    @Test
    fun exactIdsAndTransportMustMatch() {
        val identity = ControllerIdentity(0x1234, 0x5678, "device-descriptor", "Gamepad", ControllerTransport.USB_C)
        assertEquals(usbEntry, ControllerRegistry.findMatch(identity, listOf(usbEntry)))
        assertNull(ControllerRegistry.findMatch(identity.copy(productId = 0x5679), listOf(usbEntry)))
        assertNull(ControllerRegistry.findMatch(identity.copy(transport = ControllerTransport.BLUETOOTH), listOf(usbEntry)))
    }

    @Test
    fun unknownTransportEntryCanMatchKnownIdsOnly() {
        val transportAgnostic = usbEntry.copy(transport = ControllerTransport.UNKNOWN)
        val wireless = ControllerIdentity(0x1234, 0x5678, "descriptor", "Gamepad", ControllerTransport.WIRELESS_2_4_GHZ)
        assertEquals(transportAgnostic, ControllerRegistry.findMatch(wireless, listOf(transportAgnostic)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun zeroVendorIdIsRejected() {
        usbEntry.copy(vendorId = 0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun entriesRequireEvidence() {
        usbEntry.copy(evidence = " ")
    }
}
