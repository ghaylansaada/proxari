package com.proxari.android.data.remote.dto

import com.google.gson.annotations.SerializedName

/**
 * Gson DTO for common `{"ip":"…"}` public-IP JSON responses (e.g. ipify).
 *
 * @property ip Public IPv4 or IPv6 string returned by the service.
 */
data class IpResponseDto(
    @SerializedName("ip")
    val ip: String,
)
