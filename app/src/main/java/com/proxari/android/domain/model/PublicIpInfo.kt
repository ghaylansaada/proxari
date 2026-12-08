package com.proxari.android.domain.model

/**
 * Cached public IP and when it was last **assigned** (rotation or first fetch with a new address).
 *
 * [assignedAtEpochMs] is `null` when the address is not known or has never been persisted.
 */
data class PublicIpInfo(
    val address: String,
    val assignedAtEpochMs: Long?,
) {
    companion object {
        val Unknown = PublicIpInfo(address = "Unknown", assignedAtEpochMs = null)
    }
}
