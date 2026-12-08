package com.proxari.android.domain.model

/**
 * Severity / tone for diagnostic events.
 */
enum class EventType {
    INFO,
    SUCCESS,
    WARNING,
    ERROR,
    DEBUG,
}

/**
 * Namespace for diagnostic events, driving filter chips in the Events log.
 */
enum class LogScope(val label: String) {
    SERVICE("Service"),
    TUNNEL("Tunnel"),
    PROXY("Proxy"),
    IP_ROTATION("IP Rotation"),
    HEALTH_CHECK("Health"),
    NETWORK("Network"),
    CONFIG("Config"),
}

/**
 * Distinguishes session control messages (START vs END).
 */
enum class SessionEventType {
    SESSION_START,
    SESSION_END,
}

/**
 * One proxied HTTP or HTTPS tunnel transaction.
 */
data class RequestLog(
    val id: String,
    val timestamp: Long,
    val method: String = "",
    val host: String = "",
    val ipAddress: String = "",
    val success: Boolean = false,
    val durationMs: Long = 0,
    val errorMessage: String? = null,
)

/**
 * One session lifecycle marker.
 */
data class SessionLog(
    val localId: String,
    val remoteId: String,
    val event: SessionEventType,
    val timestamp: Long,
    val method: String = "",
    val host: String = "",
    val ipAddress: String = "",
)

/**
 * Structured diagnostic emitted by runtime components.
 */
data class AppEvent(
    val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val type: EventType,
    val scope: LogScope,
    val message: String,
)

/**
 * Denormalized session row for the Sessions UI.
 */
data class SessionSummary(
    val sessionId: String,
    val startTs: Long?,
    val endTs: Long?,
    val host: String,
    val ipAddress: String,
    val endSuccess: Boolean?,
    val errorStart: String?,
    val errorEnd: String?,
)
