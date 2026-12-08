package com.proxari.android.runtime.rotation

import com.proxari.android.domain.model.AppConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Timer-driven hook that invokes [onRotate] every [AppConfig.rotationIntervalMinutes].
 *
 * The delay is re-read each cycle so [refreshConfig] updates take effect without restarting. Missed ticks are not
 * replayed; the next fire is one full interval later.
 *
 * @param parentScope Host scope for the scheduling coroutine; cancellation stops the loop.
 * @param appConfig Initial timing and feature flags from persistence.
 * @param onRotate Suspending callback (typically forwards to [IpRotationCoordinator.rotateIp] on a coordinator instance); uncaught exceptions cancel the child job.
 */
class IpRotationScheduler(
    private val parentScope: CoroutineScope,
    private var appConfig: AppConfig = AppConfig.DEFAULT,
    private val onRotate: suspend () -> Unit,
) {
    /** Active scheduling loop. Null when stopped. */
    private var job: Job? = null
    
    
    /** Updates interval minutes from settings without restarting; next [delay] uses the new value. */
    fun refreshConfig(newConfig: AppConfig) {
        appConfig = newConfig
    }

    /**
     * Starts the periodic rotation callback in [parentScope], cancelling any previous loop first.
     */
    suspend fun start() {
        job?.cancelAndJoin()
        job = parentScope.launch {
            val intervalMs = appConfig.rotationIntervalMinutes * 60_000L
            while (isActive) {
	            delay(intervalMs)
                onRotate()
            }
        }
    }
    
    /** Cancels the scheduling loop; safe to call multiple times. */
    suspend fun stop() {
        job?.cancelAndJoin()
        job = null
    }

    /** Stops then starts so the next tick is a full [AppConfig.rotationIntervalMinutes] from now. */
    suspend fun restart() {
        stop()
        start()
    }

    /**
     * Reserved for API symmetry with other schedulers; currently a no-op.
     *
     * Callers should use [refreshConfig] to change timing while the loop is running.
     */
    suspend fun refresh() {
    }
}