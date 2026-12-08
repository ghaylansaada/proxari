package com.proxari.android.runtime.health

import com.proxari.android.domain.repository.UpstreamHealthRepository
import kotlinx.coroutines.flow.StateFlow

/**
 * Result of probing the operator-configured upstream (latency, failure, or not yet evaluated).
 *
 * [UpstreamHealthRepository] produces these values; [UpstreamHealthMonitor] exposes them on a [StateFlow].
 */
sealed class UpstreamHealthState {

    /** No check completed yet, or state was reset (for example after network loss). */
    object Unknown : UpstreamHealthState()

    /** A probe is in flight; UI may show a spinner. */
    object Checking : UpstreamHealthState()

    /**
     * Endpoint responded within policy; [latencyMs] is the measured round-trip.
     *
     * @property latencyMs Measured latency in milliseconds.
     */
    data class Healthy(val latencyMs: Long) : UpstreamHealthState()

    /**
     * Endpoint failed or timed out.
     *
     * @property reason Human-readable explanation for logs and UI.
     */
    data class Unhealthy(val reason: String) : UpstreamHealthState()
}