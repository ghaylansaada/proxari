package com.proxari.android.platform.service

import android.app.Service
import kotlinx.coroutines.flow.StateFlow

/**
 * High-level lifecycle of [ProxyForegroundService] as exposed to the UI via [ProxyForegroundService.proxyServiceState].
 *
 * This is intentionally coarse: tunnel health, upstream probes, and IP details live on their own flows in the domain layer.
 */
sealed class ProxyServiceState {

    /** Service is not running or has fully stopped after [Service.stopSelf]. */
    object Stopped : ProxyServiceState()

    /** Foreground service is active: local proxy, tunnel, health loop, and rotation scheduler are started. */
    object Running : ProxyServiceState()

    /**
     * Reserved for future failure surfaces; not emitted by the current service implementation.
     *
     * @property message Operator-facing explanation if used later.
     */
    data class Error(val message: String) : ProxyServiceState()
}
