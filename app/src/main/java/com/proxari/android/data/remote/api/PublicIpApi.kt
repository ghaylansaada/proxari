package com.proxari.android.data.remote.api

import com.proxari.android.data.local.entity.ConfigEntity
import com.proxari.android.data.remote.dto.IpResponseDto
import retrofit2.http.GET
import retrofit2.http.Url

/**
 * Retrofit service for fetching the device’s public IP as JSON.
 *
 * Pass [url] to override the default ipify endpoint; callers may later source a URL from [ConfigEntity] if added.
 */
interface PublicIpApi {
    /**
     * Performs an HTTP GET against [url] and decodes the body as [IpResponseDto].
     *
     * @param url Absolute HTTPS URL; defaults to the ipify JSON API.
     */
    @GET
    suspend fun fetchIp(
        @Url url: String = "https://api.ipify.org?format=json",
    ): IpResponseDto
}
