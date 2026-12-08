package com.proxari.android.domain.repository

import com.proxari.android.domain.model.AppConfig
import kotlinx.coroutines.flow.Flow

/**
 * Persists user-tunable settings and exposes them as a reactive [Flow].
 */
interface ConfigRepository {

    /** Stream of the current [AppConfig]; emits again when persistence updates. */
    val config: Flow<AppConfig>

    /**
     * Writes a full configuration snapshot, replacing the previous stored values.
     */
    suspend fun save(config: AppConfig)
}
