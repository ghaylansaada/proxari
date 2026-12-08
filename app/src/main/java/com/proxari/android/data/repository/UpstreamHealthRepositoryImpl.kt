package com.proxari.android.data.repository

import com.proxari.android.core.ConfigManager
import com.proxari.android.domain.model.AppConfig
import com.proxari.android.data.remote.api.UpstreamHealthApi
import com.proxari.android.runtime.health.UpstreamHealthState
import com.proxari.android.domain.repository.UpstreamHealthRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ResponseBody
import retrofit2.Response
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Translates a single [UpstreamHealthApi] GET into a compact [UpstreamHealthState] for the UI.
 *
 * Uses [ConfigEntity.healthCheckUrl] from [ConfigManager] on each probe.
 */
@Singleton
class UpstreamHealthRepositoryImpl @Inject constructor(
    private val upstreamHealthApi: UpstreamHealthApi,
    configManager: ConfigManager,
) : UpstreamHealthRepository {

    @Volatile
    private var appConfig: AppConfig = configManager.get()

    init {
        configManager.register { appConfig = it }
    }

    /**
     * Measures wall-clock latency, treats HTTP 2xx and 3xx as healthy, and always closes [ResponseBody].
     *
     * Network failures yield [UpstreamHealthState.Unhealthy] with a short diagnostic string.
     */
    override suspend fun getState(): UpstreamHealthState = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val response: Response<ResponseBody> = upstreamHealthApi.get(appConfig.healthCheckUrl)
            try {
                val latency = System.currentTimeMillis() - start
                val reachable = response.isSuccessful || response.code() in 300..399
                if (reachable) {
                    UpstreamHealthState.Healthy(latencyMs = latency)
                } else {
                    UpstreamHealthState.Unhealthy(reason = response.message())
                }
            } finally {
                response.body()?.close()
            }
        } catch (e: Exception) {
            val latency = System.currentTimeMillis() - start
            UpstreamHealthState.Unhealthy(
                reason = "[${e.javaClass.simpleName}] ${e.message ?: "check failed"} (${latency}ms)",
            )
        }
    }
}
