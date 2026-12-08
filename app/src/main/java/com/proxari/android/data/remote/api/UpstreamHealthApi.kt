package com.proxari.android.data.remote.api

import com.proxari.android.data.local.entity.ConfigEntity
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Url

/**
 * Retrofit service for probing upstream reachability with a simple GET.
 *
 * The response body is often HTML or arbitrary bytes; callers should rely on status code
 * and must close [ResponseBody] when finished.
 */
interface UpstreamHealthApi {
    /**
     * Opens a GET to [url] (typically [ConfigEntity.healthCheckUrl]) and returns the raw response.
     *
     * @param url Absolute URL of the health endpoint.
     */
    @GET
    suspend fun get(@Url url: String): Response<ResponseBody>
}
