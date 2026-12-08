package com.proxari.android.domain.repository

import com.proxari.android.runtime.health.UpstreamHealthMonitor
import com.proxari.android.runtime.health.UpstreamHealthState

/**
 * Probes a configured upstream endpoint and maps the outcome to [UpstreamHealthState].
 *
 * Used by [UpstreamHealthMonitor] and by proxy retry logic to avoid rotating IP when the upstream
 * itself is unhealthy.
 */
interface UpstreamHealthRepository {

    /**
     * Performs (or returns a cached outcome of) the health check.
     *
     * @return [UpstreamHealthState] describing latency, failure reason, or in-flight state.
     */
    suspend fun getState(): UpstreamHealthState
}