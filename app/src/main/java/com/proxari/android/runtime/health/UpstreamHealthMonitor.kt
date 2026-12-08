package com.proxari.android.runtime.health

import com.proxari.android.domain.model.AppConfig
import com.proxari.android.domain.repository.UpstreamHealthRepository
import com.proxari.android.runtime.ProxyRuntimeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Runs periodic upstream probes by delegating to [UpstreamHealthRepository.getState].
 *
 * Observe [ProxyRuntimeState.upstreamHealthState] for UI binding. Call [resetStateOnNetworkLost] when validated
 * cellular drops so stale “healthy” readings are cleared.
 *
 * @param parentScope Host scope for the periodic [Job]; cancellation stops the loop.
 * @param runtimeState Process-wide upstream health snapshot.
 * @param appConfig Read each cycle so interval and endpoint track [refreshConfig] without restart.
 * @param upstreamHealthRepository Performs the network probe and returns [UpstreamHealthState].
 */
class UpstreamHealthMonitor(
    private val parentScope: CoroutineScope,
    private val runtimeState: ProxyRuntimeState,
    private var appConfig: AppConfig = AppConfig.DEFAULT,
    private val upstreamHealthRepository: UpstreamHealthRepository
) {
    /**
     * Active check loop. Null when stopped.
     */
    private var job: Job? = null
    
    
    /**
     * Replaces scheduling parameters from settings without restarting the loop.
     *
     * @param newConfig Next [AppConfig] snapshot (interval, URL, etc.).
     */
    fun refreshConfig(newConfig: AppConfig) {
        appConfig = newConfig
    }

    /**
     * Starts the periodic probe loop in the [parentScope] supplied at construction, cancelling any
     * previous loop first.
     */
    suspend fun start() {
        job?.cancelAndJoin()
        job = parentScope.launch {
            while (isActive) {
                runCheck()
                delay(appConfig.healthCheckIntervalMinutes * 60_000L)
            }
        }
    }
    
    /**
     * Cancels the check loop and resets upstream health to [UpstreamHealthState.Unknown].
     */
    suspend fun stop() {
        job?.cancelAndJoin()
        job = null
        runtimeState.setUpstreamHealthState(UpstreamHealthState.Unknown)
    }
    
    /**
     * Resets upstream health to [UpstreamHealthState.Unknown] on connectivity loss.
     */
    fun resetStateOnNetworkLost() {
        runtimeState.setUpstreamHealthState(UpstreamHealthState.Unknown)
    }
    
    /**
     * Emits [UpstreamHealthState.Checking], probes the server, then emits the result.
     */
    suspend fun runCheck() {
        runtimeState.setUpstreamHealthState(UpstreamHealthState.Checking)
        runtimeState.setUpstreamHealthState(upstreamHealthRepository.getState())
    }
}
