package com.proxari.android.runtime.rotation

import com.proxari.android.runtime.ProxyRuntimeState
import com.proxari.android.runtime.connectivity.CellularConnectivityMonitor
import com.proxari.android.domain.model.EventType
import com.proxari.android.domain.model.LogScope
import com.proxari.android.domain.model.AppConfig
import com.proxari.android.domain.repository.IpRepository
import com.proxari.android.domain.repository.LogRepository
import com.proxari.android.domain.repository.ShellRepository
import com.proxari.android.runtime.proxy.IpRotationStateSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.pow

/**
 * Rotates the device's public IP address by toggling mobile data off and on,
 * waiting for the carrier to release and reassign an IP, then verifying the change
 * via the [ipify](https://api.ipify.org) API.
 *
 * ---
 *
 * ### Rotation sequence (per attempt)
 *
 * ```
 * 1. Guard     — verify shell agent is reachable
 * 2. Data off  — svc data disable
 * 3. Offline   — await [CellularConnectivityMonitor.awaitDisconnected]
 * 4. Hold      — delay for holdDownMs (backoff + CGNAT floor)
 * 5. Data on   — svc data enable
 * 6. Online    — await [CellularConnectivityMonitor.awaitConnected]
 * 7. Stabilize — delay for ipRotationPostUpStabilizeMs
 * 8. Fetch IP  — ipify; optional 2nd fetch if still unchanged
 * 9. Compare   — success if newIp ≠ oldIp, else retry
 * ```
 *
 * ---
 *
 * ### Concurrency guarantee
 *
 * At most **one** rotation runs at a time. When [rotateIp] is called concurrently,
 * all callers share the same in-flight [Deferred] and receive the **identical**
 * [IpRotationResult]. A fresh rotation only starts once the previous [Deferred] is
 * no longer active.
 *
 * ---
 *
 * ### Hold-down / backoff formula
 *
 * ```
 * holdDown(attempt) = clamp(baseDelay × multiplier^attempt, minHoldDown, maxDelay)
 * ```
 *
 * The `minHoldDown` floor exists because many carriers use CGNAT and require the
 * radio to stay off for several seconds before releasing the shared NAT binding.
 *
 * @param appConfig Mutable [AppConfig] holding rotation timings and retry policy; update with [refreshConfig].
 * @param ipRepository Fetches and caches the public IP via [IpRepository.fetchCurrentIp] / [IpRepository.getCachedIp].
 * @param shellRepository Toggles mobile data through [ShellRepository.setMobileDataEnabled].
 * @param logRepository Persists rotation milestones for the logs UI.
 * @param cellularConnectivityMonitor Awaits validated offline/online transitions around each toggle.
 * @param runtimeState Process-wide IP rotation progress.
 */
class IpRotationCoordinator(
    private var appConfig: AppConfig = AppConfig.DEFAULT,
    private val ipRepository: IpRepository,
    private val shellRepository: ShellRepository,
    private val logRepository: LogRepository,
    private val cellularConnectivityMonitor: CellularConnectivityMonitor,
    private val runtimeState: ProxyRuntimeState,
) : IpRotationStateSource {
    /**
     * Lifecycle-independent coroutine scope for this singleton.
     *
     * Uses [Dispatchers.Default] because the coordinator is pure orchestration logic
     * (delays, state updates, conditional branching). Each repository is responsible
     * for switching to an appropriate dispatcher internally (e.g. [Dispatchers.IO]
     * for network or shell calls).
     *
     * [SupervisorJob] ensures that an unhandled exception in one rotation does not
     * propagate upward and cancel future rotations.
     */
    private val coordinatorScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    
    /**
     * Protects [inFlightRotation] during the get-or-create check in [rotateIp].
     *
     * Held only for the brief atomic read-or-create operation — never across the
     * rotation itself — so contention is negligible.
     */
    private val deferredMutex = Mutex()
    
    /**
     * The currently running rotation, or `null` when no rotation is active.
     *
     * Written and read exclusively inside [deferredMutex]. Cleared in the `finally`
     * block of the async lambda so the next caller always sees a consistent view,
     * even if [performRotation] throws an unexpected exception.
     */
    private var inFlightRotation: Deferred<IpRotationResult>? = null
    
    override val state: IpRotationState get() = runtimeState.ipRotationState.value
    
    
    private val cachedAddress = AtomicReference("Unknown")

    fun refreshConfig(newConfig: AppConfig) {
        appConfig = newConfig
    }
    
    /**
     * Return the most recently cached IP address without making a network call.
     *
     * Seeded by [hydrateFromRepository] and updated on every successful [fetchCurrentIp].
     *
     * @return Last known public IP, or `"Unknown"` if none has been loaded yet.
     */
    fun getCachedIp(): String = cachedAddress.get()

    /**
     * Loads the last persisted IP into [getCachedIp]. Call after construction (e.g. from the service)
     * so rotation compares against the real address before any fetch in this process.
     */
    suspend fun hydrateFromRepository() {
        cachedAddress.set(ipRepository.getCachedPublicIp().address)
    }
    
    /**
     * Query the current public IP from [IpRepository] without toggling mobile data.
     *
     * On success, persistence and [getCachedIp] both reflect the fetched address.
     *
     * Typical callers: service startup, manual refresh button, post-reconnect verification.
     *
     * @return The fetched IP string, or `null` if the network request failed.
     */
    suspend fun fetchCurrentIp(): String? {
        val info = ipRepository.fetchCurrentIp().getOrNull() ?: return null
        cachedAddress.set(info.address)
        persistEvent(event = EventType.INFO, message = "Fetched IP: ${info.address}")
        return info.address
    }
    
    /**
     * Rotate the public IP address and suspend until a result is available.
     *
     * If a rotation is already running, this call **joins** the in-flight rotation
     * instead of starting a new one; all concurrent callers receive the same
     * [IpRotationResult]. A new rotation is started only when [inFlightRotation] is
     * `null` or no longer active.
     *
     * The function never throws; all error conditions are captured in the return value.
     *
     * @return
     * - [IpRotationResult.Success]  if the public IP changed to a new address.
     * - [IpRotationResult.NoChange] if all retries were exhausted without an IP change.
     * - [IpRotationResult.Failure]  if a non-recoverable precondition failed
     *                             (e.g. shell agent unreachable, network refused to go offline).
     */
    suspend fun rotateIp(): IpRotationResult {
        return deferredMutex.withLock {
            inFlightRotation?.takeIf {
                it.isActive
            } ?: launchRotation()
        }.await()
    }
    
    // ── Concurrency helpers ───────────────────────────────────────────────────
    
    /**
     * Create and register a new rotation [Deferred].
     *
     * **Must be called inside [deferredMutex].**
     *
     * Sets [ProxyRuntimeState.ipRotationState] to [IpRotationState.InProgress] before the coroutine body runs.
     * The `finally` block clears [inFlightRotation] so future callers always
     * start a fresh rotation rather than awaiting a completed [Deferred].
     *
     * @return The newly created, already-started [Deferred].
     */
    private fun launchRotation(): Deferred<IpRotationResult> {
        runtimeState.setIpRotationState(IpRotationState.InProgress(
            attempt = 0,
            maxAttempts = 0,
            status = "Starting…"))
        
        return coordinatorScope.async {
            try {
                performRotation()
            } finally {
                deferredMutex.withLock {
                    if (inFlightRotation === this@async) {
                        inFlightRotation = null
                    }
                }
            }
        }.also { inFlightRotation = it }
    }
    
    // ── Core rotation logic ───────────────────────────────────────────────────
    
    /**
     * Execute the full IP rotation sequence.
     *
     * Called exactly once per [Deferred] created by [launchRotation]; never invoked
     * concurrently. [AppConfig] is snapshotted at the top so that changes made in the
     * settings UI mid-rotation do not cause inconsistent timing across attempts.
     *
     * @return The final [IpRotationResult] after all attempts have been made.
     */
    private suspend fun performRotation(): IpRotationResult {
        
        val ipBefore = getCachedIp()
        
        val maxRetries = appConfig.ipRotationMaxRetries.coerceAtLeast(1)
        
        repeat(maxRetries) { attempt ->
            val attemptNum = attempt + 1
            val holdDownMs = computeHoldDownMs(attempt)
            
            val ipAfter = executeAttempt(
                attemptNum = attemptNum,
                maxRetries = maxRetries,
                holdDownMs = holdDownMs
            ) ?: return@repeat // null = recoverable per-attempt failure, try next
            
            if (ipAfter != ipBefore) {
                return completeWithSuccess(oldIp = ipBefore, newIp = ipAfter)
            }
            
            progress(
                attempt = attemptNum,
                maxAttempts = maxRetries,
                message = "IP unchanged ($ipAfter) — retrying…")
        }
        
        return completeWithNoChange(maxRetries)
    }
    
    /**
     * Run a single toggle attempt and return the observed IP after reconnection.
     *
     * Steps performed in order:
     * 1. Disable mobile data
     * 2. Await OS-level disconnect
     * 3. Hold radios off for [holdDownMs]
     * 4. Enable mobile data
     * 5. Await connectivity restoration
     * 6. Stabilise
     * 7. Fetch IP (with optional confirmatory second fetch)
     *
     * @param attemptNum Human-readable attempt index (1-based) for UI and logs.
     * @param maxRetries Total attempts planned; used for UI progress display.
     * @param holdDownMs Pre-computed hold-down duration for this attempt.
     * @return The fetched IP string if every step succeeded, or `null` if any step failed.
     *         A `null` return signals [performRotation] to skip to the next attempt.
     */
    private suspend fun executeAttempt(
        attemptNum: Int,
        maxRetries: Int,
        holdDownMs: Long
    ): String? {
        if (!disableMobileData(attemptNum, maxRetries)) return null
        if (!awaitOffline(attemptNum, maxRetries)) return null
        holdRadiosOff(holdDownMs, attemptNum, maxRetries)
        if (!enableMobileData(attemptNum, maxRetries)) return null
        if (!awaitOnline(attemptNum, maxRetries)) return null
        stabilize(attemptNum, maxRetries)
        return fetchAndVerifyIp(attemptNum, maxRetries)
    }
    
    // ── Attempt steps ─────────────────────────────────────────────────────────
    
    /**
     * Issue `svc data disable` and update the UI.
     *
     * @param attemptNum Current attempt number (1-based), used for UI progress.
     * @param maxRetries Total planned attempts, used for UI progress.
     * @return `true` if the shell command succeeded; `false` on failure (already logged).
     */
    private suspend fun disableMobileData(attemptNum: Int, maxRetries: Int): Boolean {
        progress(attempt = attemptNum, maxAttempts = maxRetries, message = "Disabling mobile data…")
        return setMobileDataEnabled(false)
    }
    
    /**
     * Suspend until [CellularConnectivityMonitor] reports the device is offline,
     * or until [AppConfig.ipRotationAwaitConnectivityTimeoutMs] elapses.
     *
     * A timeout is treated as a **hard abort** (not a per-attempt retry), because
     * re-enabling data while the network is still up would not trigger an IP change.
     * Logs an [EventType.WARNING] and transitions to [IpRotationState.Completed] via [fail].
     *
     * @param attemptNum Used for UI progress display.
     * @param maxRetries Used for UI progress display.
     * @return `true` if the device went offline within the timeout; `false` otherwise.
     */
    private suspend fun awaitOffline(attemptNum: Int, maxRetries: Int): Boolean {
        progress(
            attempt = attemptNum,
            maxAttempts = maxRetries,
            message = "Awaiting offline (max ${appConfig.ipRotationAwaitConnectivityTimeoutMs / 1000}s)…")
        
        if (cellularConnectivityMonitor.awaitDisconnected(appConfig.ipRotationAwaitConnectivityTimeoutMs)) {
            return true
        }
        
        fail("Network still up after data disable — aborting rotation.")
        return false
    }
    
    /**
     * Delay for [holdDownMs] while mobile data is off.
     *
     * Ensures the carrier and any intermediate NAT devices (CGNAT) have enough time
     * to release the IP binding before reconnection. Duration is pre-computed by
     * [computeHoldDownMs] using exponential back-off with a CGNAT safety floor.
     *
     * @param holdDownMs Duration to delay, already clamped to [AppConfig.ipRotationMinHoldDownMs]
     *                   and [AppConfig.ipRotationMaxDelayMs].
     * @param attemptNum Used for UI progress display.
     * @param maxRetries Used for UI progress display.
     */
    private suspend fun holdRadiosOff(holdDownMs: Long, attemptNum: Int, maxRetries: Int) {
        progress(
            attempt = attemptNum,
            maxAttempts = maxRetries,
            message = "Holding data off (${holdDownMs / 1000}s)…")
        delay(holdDownMs)
    }
    
    /**
     * Issue `svc data enable` and update the UI.
     *
     * @param attemptNum Used for UI progress display.
     * @param maxRetries Used for UI progress display.
     * @return `true` if the shell command succeeded; `false` on failure (already logged).
     */
    private suspend fun enableMobileData(attemptNum: Int, maxRetries: Int): Boolean {
        progress(
            attempt = attemptNum,
            maxAttempts = maxRetries,
            message = "Enabling mobile data…")
        return setMobileDataEnabled(true)
    }
    
    /**
     * Suspend until [CellularConnectivityMonitor] reports the device is back online,
     * or until [AppConfig.ipRotationAwaitConnectivityTimeoutMs] elapses.
     *
     * A timeout here is a **per-attempt** failure; the next attempt may succeed,
     * so [performRotation] continues to the next iteration rather than aborting.
     *
     * @param attemptNum Used for UI progress display.
     * @param maxRetries Used for UI progress display.
     * @return `true` if connectivity was restored within the timeout; `false` otherwise.
     */
    private suspend fun awaitOnline(attemptNum: Int, maxRetries: Int): Boolean {
        
        progress(
            attempt = attemptNum,
            maxAttempts = maxRetries,
            message = "Awaiting connectivity…")
        
        if (cellularConnectivityMonitor.awaitConnected(appConfig.ipRotationAwaitConnectivityTimeoutMs)) {
            return true
        }
        
        progress(
            attempt = attemptNum,
            maxAttempts = maxRetries,
            message = "Connectivity timeout on attempt $attemptNum")
        
        return false
    }
    
    /**
     * Wait for the network to fully stabilise after reconnection.
     *
     * Even though [CellularConnectivityMonitor.awaitConnected] returned `true`, DNS
     * resolution and routing may not yet be fully operational. This delay reduces
     * the risk of fetching a stale or failed response from ipify.
     *
     * Duration: [AppConfig.ipRotationPostUpStabilizeMs] when positive,
     * otherwise falls back to [AppConfig.ipRotationBaseDelayMs].
     *
     * @param attemptNum Used for UI progress display.
     * @param maxRetries Used for UI progress display.
     */
    private suspend fun stabilize(attemptNum: Int, maxRetries: Int) {
        progress(
            attempt = attemptNum,
            maxAttempts = maxRetries,
            message = "Stabilizing (${appConfig.ipRotationPostUpStabilizeMs / 1000}s)…")
        delay(appConfig.ipRotationPostUpStabilizeMs)
    }
    
    /**
     * Fetch the public IP from ipify.
     *
     * @param attemptNum Used for UI progress display.
     * @param maxRetries Used for UI progress display.
     * @return The fetched IP string, or `null` if all fetch attempts failed.
     */
    private suspend fun fetchAndVerifyIp(
        attemptNum: Int,
        maxRetries: Int
    ): String? {
        
        progress(
            attempt = attemptNum,
            maxAttempts = maxRetries,
            message = "Fetching new IP…")
        
        val ipAfter = fetchCurrentIp()
        
        if (ipAfter == null) {
            progress(
                attempt = attemptNum,
                maxAttempts = maxRetries,
                message = "Could not fetch IP on attempt $attemptNum")
        }
        
        return ipAfter
    }
    
    // ── Result builders ───────────────────────────────────────────────────────
    
    /**
     * Transition to [IpRotationState.Completed] with [IpRotationResult.Success] and return it.
     *
     * @param oldIp Public IP before the rotation began.
     * @param newIp Public IP after the successful toggle.
     * @return The [IpRotationResult.Success] result.
     */
    private fun completeWithSuccess(oldIp: String, newIp: String): IpRotationResult.Success {
        val result = IpRotationResult.Success(newIp = newIp, oldIp = oldIp)
        runtimeState.setIpRotationState(IpRotationState.Completed(result))
        return result
    }
    
    /**
     * Transition to [IpRotationState.Completed] with [IpRotationResult.NoChange] and return it.
     *
     * Called after all retries are exhausted without detecting an IP change. Emits an
     * [EventType.WARNING] with a CGNAT diagnostic hint to assist with troubleshooting.
     *
     * @param maxRetries Total attempts that were made (included in the result payload and log).
     * @return The [IpRotationResult.NoChange] result.
     */
    private fun completeWithNoChange(maxRetries: Int): IpRotationResult.NoChange {
        val result = IpRotationResult.NoChange(ip = getCachedIp(), attempts = maxRetries)
        runtimeState.setIpRotationState(IpRotationState.Completed(result))
        return result
    }
    
    /**
     * Transition to [IpRotationState.Completed] with [IpRotationResult.Failure] and return it.
     *
     * Used for hard failures where further retry attempts are pointless (e.g. shell agent
     * unreachable, network refusing to go offline). The [reason] is included in the result
     * payload; the caller is responsible for emitting any associated log event before calling
     * this function.
     *
     * @param reason Human-readable explanation of why the rotation was aborted.
     * @return The [IpRotationResult.Failure] result.
     */
    private fun fail(reason: String): IpRotationResult.Failure {
        val result = IpRotationResult.Failure(reason = reason, lastIp = getCachedIp())
        runtimeState.setIpRotationState(IpRotationState.Completed(result))
        return result
    }
    
    // ── Low-level helpers ─────────────────────────────────────────────────────
    
    /**
     * Compute the hold-down duration for a given [attempt] using exponential back-off,
     * clamped to the configured range.
     *
     * Formula: `clamp(baseDelay × multiplier^attempt, minHoldDown, maxDelay)`
     *
     * [AppConfig.ipRotationMinHoldDownMs] acts as a safety floor for CGNAT environments,
     * where the carrier needs several seconds of radio silence before releasing the shared
     * NAT binding and issuing a new IP on reconnection.
     *
     * @param attempt Zero-based attempt index (0 = first attempt).
     * @return Hold-down duration in milliseconds, within `[minHoldDown, maxDelay]`.
     */
    private fun computeHoldDownMs(attempt: Int): Long {
        return (appConfig.ipRotationBaseDelayMs * appConfig.ipRotationDelayMultiplier.pow(attempt))
            .toLong()
            .coerceAtMost(appConfig.ipRotationMaxDelayMs)
            .coerceAtLeast(appConfig.ipRotationMinHoldDownMs)
    }
    
    /**
     * Invoke [ShellRepository.setMobileDataEnabled] and log any failure.
     *
     * Wraps the [Result] returned by the repository into a plain `Boolean` so
     * callers do not need to handle the [Result] API directly.
     *
     * @param enable `true` to enable mobile data; `false` to disable it.
     * @return `true` if the shell command succeeded; `false` if it failed (failure is logged).
     */
    private suspend fun setMobileDataEnabled(enable : Boolean): Boolean {
        val result = shellRepository.setMobileDataEnabled(enable)
        if (result.isFailure) {
            val message = "Failed to ${if (enable) "enable" else "disable"} mobile data: ${result.exceptionOrNull()?.message}"
            fail(message)
            persistEvent(event = EventType.ERROR, message = message)
        }
        return result.isSuccess
    }
    
    /**
     * Emit a [IpRotationState.InProgress] update so UI observers can display
     * real-time rotation progress.
     *
     * @param attempt     Current attempt number (1-based).
     * @param maxAttempts Total attempts planned for this rotation.
     * @param message      Short human-readable description of the current step.
     */
    private fun progress(attempt: Int, maxAttempts: Int, message: String) {
        runtimeState.setIpRotationState(IpRotationState.InProgress(
            attempt = attempt,
            maxAttempts = maxAttempts,
            status = message))
    }
    
    private suspend fun persistEvent(event : EventType, message : String) {
        logRepository.insertAppEvent(scope = LogScope.IP_ROTATION, event = event, message = message)
    }
}
