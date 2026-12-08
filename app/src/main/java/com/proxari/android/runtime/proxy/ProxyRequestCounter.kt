package com.proxari.android.runtime.proxy

import com.proxari.android.domain.model.AppConfig
import com.proxari.android.domain.model.RequestLog
import com.proxari.android.domain.model.SessionLog
import com.proxari.android.domain.model.SessionEventType
import com.proxari.android.runtime.ProxyRuntimeState
import com.proxari.android.runtime.rotation.IpRotationCoordinator
import com.proxari.android.domain.repository.LogRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.milliseconds

/**
 * In-memory accounting for proxied CONNECT/HTTP legs and session-control events, with hooks for automatic rotation.
 *
 * When [AppConfig.rotationAfterSessions] is positive and no logical sessions remain ([anyActiveRequests] is false),
 * a background tick may invoke [onRotation] after enough [SessionEventType.SESSION_END] events (and stale session
 * expirations) have accumulated since the last rotation. Counters are mirrored on [ProxyRuntimeState] for UI.
 *
 * @param parentScope Owns a [Dispatchers.Default] loop that runs [purgeStaleSessions] and [rotateIfNecessary].
 * @param runtimeState Process-wide session/connect counters.
 * @param appConfig Thresholds and cleanup cadence ([AppConfig.sessionCleanupIntervalMs], [AppConfig.sessionStaleAfterMs], etc.).
 * @param onRotation Typically forwards to [IpRotationCoordinator.rotateIp] or service glue; only called from the cleanup loop when idle.
 */
class ProxyRequestCounter(
    parentScope: CoroutineScope,
    private val runtimeState: ProxyRuntimeState,
    private var appConfig: AppConfig = AppConfig.DEFAULT,
    private val onRotation: suspend () -> Unit,
) {
    /** SESSION_END-equivalent events counted toward [ProxyRuntimeState.sessionCountSinceLastRotation] (thread-safe). */
    private val sessionCountSinceLastRotation = AtomicInteger(0)

    private val requests = ConcurrentHashMap<String, RequestLog>()
    private val sessions = ConcurrentHashMap<String, Long>()

    init {
        parentScope.launch(Dispatchers.Default) {
            while (isActive) {
                delay(appConfig.sessionCleanupIntervalMs.coerceAtLeast(1_000L).milliseconds)
                purgeStaleSessions()
                rotateIfNecessary()
            }
        }
    }

    /** `true` while at least one session id from SESSION_START is still tracked (no END yet, not purged). */
    fun anyActiveRequests(): Boolean {
        return sessions.isNotEmpty()
    }

    /** Updates thresholds and intervals from settings without reconstructing this counter. */
    fun refreshConfig(newConfig: AppConfig) {
        appConfig = newConfig
    }

    /**
     * Records a session-control callback (`/session/start` or `/session/end`) and updates active session count.
     *
     * SESSION_END increments session count since last rotation and may schedule rotation via [rotateIfNecessary].
     *
     * @param sessionId Remote session identifier from the URL query.
     * @param event START or END marker.
     * @param method HTTP method (expected GET for control plane).
     * @param host Full request target for logging.
     * @param ipAddress Public IP string at the time of the event.
     * @return Row ready for [LogRepository.insertSessionLog].
     */
    suspend fun onSessionEvent(
        sessionId: String,
        event: SessionEventType,
        method: String,
        host: String,
        ipAddress: String
    ): SessionLog {

        val currentTimestamp = System.currentTimeMillis()

        val session = SessionLog(
            localId = UUID.randomUUID().toString(),
            method = method,
            host = host,
            event = event,
            remoteId = sessionId,
            timestamp = currentTimestamp,
            ipAddress = ipAddress)

        if (event == SessionEventType.SESSION_START) {
            sessions[sessionId] = currentTimestamp
            runtimeState.setActiveSessionsCount(sessions.size)
        } else {
            sessions.remove(session.remoteId)
            runtimeState.setActiveSessionsCount(sessions.size)
            runtimeState.setSessionCountSinceLastRotation(sessionCountSinceLastRotation.incrementAndGet())
            rotateIfNecessary()
        }

        return session
    }

    /**
     * Registers an in-flight proxied request before the gate and upstream work run.
     *
     * @param localId Correlates with [onConnectCompleted] (often a UUID per connection).
     * @param method HTTP verb or CONNECT.
     * @param target Host/URL line from the client.
     * @return Mutable [RequestLog] stored until completion.
     */
    fun onConnectStarted(
        localId: String,
        method: String,
        target: String
    ): RequestLog {

        val request = RequestLog(
            id = localId, host = target, method = method, timestamp = System.currentTimeMillis())

        requests[localId] = request

        runtimeState.setActiveConnectsCount(requests.size)

        return request
    }

    /**
     * Finalizes a row started in [onConnectStarted] and updates failure statistics.
     *
     * @param localId Same key passed to [onConnectStarted].
     * @param success Whether the proxied exchange completed without a client-visible error path.
     * @param ipAddress Outbound IP string at completion.
     * @param errorMessage Optional failure detail when [success] is false.
     * @return Updated entity, or `null` if [localId] was unknown (duplicate complete or bug).
     */
    fun onConnectCompleted(
        localId: String,
        success: Boolean,
        ipAddress: String,
        errorMessage: String?,
    ): RequestLog? {

        val request = requests.remove(localId) ?: return null

        runtimeState.setActiveConnectsCount(requests.size)

        if (!success) {
            runtimeState.setFailedConnectsCount(runtimeState.failedConnectsCount.value + 1)
        }

        return request.copy(
            success = success,
            ipAddress = ipAddress,
            errorMessage = errorMessage,
            durationMs = System.currentTimeMillis() - request.timestamp)
    }

    /**
     * Clears all maps and resets [ProxyRuntimeState] counters — use on service shutdown or tests.
     *
     * Does not invoke [onRotation].
     */
    fun reset() {
        runtimeState.setActiveSessionsCount(0)
        runtimeState.setActiveConnectsCount(0)
        runtimeState.setFailedConnectsCount(0)
        runtimeState.setSessionCountSinceLastRotation(0)
        requests.clear()
        sessions.clear()
        sessionCountSinceLastRotation.set(0)
    }

    /**
     * Drops START markers older than [AppConfig.sessionStaleAfterMs] and bumps rotation counters like SESSION_END.
     */
    private fun purgeStaleSessions(now: Long = System.currentTimeMillis()) {

        val cutoff = now - appConfig.sessionStaleAfterMs.coerceAtLeast(1_000L)

        val staleIds = sessions
            .filterValues { it <= cutoff }
            .keys

        if (staleIds.isEmpty()) return

        staleIds.forEach { id ->
            if (sessions.remove(id) != null) {
                runtimeState.setActiveSessionsCount(sessions.size)
                runtimeState.setSessionCountSinceLastRotation(sessionCountSinceLastRotation.incrementAndGet())
            }
        }
    }

    private suspend fun rotateIfNecessary() {
        if (!anyActiveRequests() && sessionCountSinceLastRotation.get() >= appConfig.rotationAfterSessions) {
            onRotation.invoke()
        }
    }
}
