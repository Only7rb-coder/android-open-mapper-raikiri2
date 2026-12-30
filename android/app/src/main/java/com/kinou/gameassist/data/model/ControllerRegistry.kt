package com.kinou.gameassist.data.model

/** Connection paths are recorded separately: the same controller can expose different IDs per mode. */
enum class ControllerTransport { USB_C, WIRELESS_2_4_GHZ, BLUETOOTH, UNKNOWN }

/** An observed Android InputDevice identity. No hardware identity is inferred from its marketing name. */
data class ControllerIdentity(
    val vendorId: Int,
    val productId: Int,
    val descriptor: String,
    val displayName: String,
    val transport: ControllerTransport
)

/** Explicitly verified VID/PID values for one transport. Null values are never treated as wildcards. */
data class VerifiedControllerEntry(
    val manufacturer: String,
    val model: String,
    val transport: ControllerTransport,
    val vendorId: Int,
    val productId: Int,
    val evidence: String
) {
    init {
        require(vendorId in 1..0xffff) { "vendorId must be a verified 16-bit nonzero value" }
        require(productId in 1..0xffff) { "productId must be a verified 16-bit nonzero value" }
        require(evidence.isNotBlank()) { "A source/evidence note is required for verified IDs" }
    }

    fun matches(identity: ControllerIdentity): Boolean =
        vendorId == identity.vendorId &&
            productId == identity.productId &&
            (transport == ControllerTransport.UNKNOWN || transport == identity.transport)
}

/**
 * Registry stays empty until a real device capture has been reviewed. In particular, the ASUS ROG
 * Raikiri II is not assigned guessed IDs: USB-C, 2.4 GHz receiver and Bluetooth may enumerate
 * differently and must be captured independently.
 */
object ControllerRegistry {
    val verifiedEntries: List<VerifiedControllerEntry> = emptyList()

    fun findMatch(identity: ControllerIdentity, entries: List<VerifiedControllerEntry> = verifiedEntries): VerifiedControllerEntry? =
        entries.firstOrNull { it.matches(identity) }
}
