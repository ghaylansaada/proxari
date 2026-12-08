package com.proxari.android.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * All tunable settings for the app. Durations are stored in milliseconds or seconds as noted;
 * the settings UI may show seconds while the data layer keeps milliseconds where needed.
 */
@Entity(tableName = "app_config")
data class ConfigEntity(
    
    @PrimaryKey
    val id: Int = 0,
    
    // ── VPS / SSH target ────────────────────────────────────────────────────
    
    /**
     * Where the phone opens the SSH connection (hostname or IP). Needed so traffic can reach
     * your server on the public internet.
     */
    val vpsSshHost: String = "",
    
    /**
     * Port your SSH daemon listens on (often 22). Must match the server’s real SSH port.
     */
    val vpsSshPort: Int = 22,
    
    /**
     * Account name used to log in over SSH. Must match a user allowed to authenticate on the VPS.
     */
    val vpsSshUser: String = "",
    
    /**
     * Optional password backup. The tunnel uses [vpsSshPrivateKeyPem] for public-key auth; password
     * is only relevant if you switch to password-based SSH auth.
     */
    val vpsSshPassword: String = "",
    
    /**
     * PEM-encoded private key (e.g. Ed25519 OpenSSH format), pasted by the user. Used for SSH
     * authentication to the VPS; must be non-empty for the tunnel to connect.
     */
    val vpsSshPrivateKeyPem: String = "",
    
    /**
     * Public port on the VPS where clients connect; it is forwarded through SSH to the proxy
     * on the phone. The VPS must allow remote port forwarding (e.g. `GatewayPorts` in `sshd`).
     */
    val vpsTunnelRemotePort: Int = 9999,
    
    // ── Local proxy ─────────────────────────────────────────────────────────
    
    /**
     * Address the on-device HTTP proxy binds to. Use loopback to listen only on this device,
     * or `0.0.0.0` if something else on the LAN must reach it.
     */
    val tunnelLocalProxyHost: String = "127.0.0.1",
    
    /**
     * Port the on-device proxy listens on. This is where the SSH tunnel forwards traffic.
     */
    val tunnelLocalProxyPort: Int = 8888,
    
    // ── Tunnel timing ────────────────────────────────────────────────────────
    
    /**
     * How often to send an application-level keepalive on an open SSH session so idle tunnels
     * are less likely to be dropped by NAT or middleboxes.
     */
    val tunnelKeepAliveIntervalMs: Long = 30_000L,
    
    /**
     * Starting delay before retrying an SSH connection after a failure. Grows with backoff up to
     * [tunnelMaxReconnectDelayMs] so we do not hammer the server.
     */
    val tunnelReconnectBaseDelayMs: Long = 5_000L,
    
    /**
     * Longest wait between reconnect attempts, so backoff cannot grow without bound.
     */
    val tunnelMaxReconnectDelayMs: Long = 60_000L,
    
    /**
     * Maximum time to wait for the SSH handshake (TCP + crypto) before treating connect as failed.
     */
    val tunnelSshConnectTimeoutMs: Int = 30_000,
    
    /**
     * Interval (seconds) for SSH-level keepalive packets (`ServerAliveInterval`). Helps detect
     * a dead server link before the app-level keepalive runs.
     */
    val tunnelSshServerAliveIntervalSec: Long = 60,
    
    /**
     * How many unanswered SSH keepalives are allowed before the session is considered dead
     * (`ServerAliveCountMax`).
     */
    val tunnelSshServerAliveCountMax: Int = 3,
    
    // ── Upstream health probe ────────────────────────────────────────────────
    
    /**
     * HTTP(S) URL on the path traffic is forwarded through (your upstream / target server).
     * Periodic GETs verify that path is reachable; results drive dashboard upstream health, not “general internet.”
     */
    val healthCheckUrl: String = "",
    
    /**
     * How often to run the upstream probe, in minutes. Lower values react faster; higher values save battery.
     */
    val healthCheckIntervalMinutes: Int = 5,
    
    // ── Scheduled IP rotation ────────────────────────────────────────────────
    
    /**
     * How often to run a scheduled public-IP rotation in the background, in minutes—independent
     * of logical session completions.
     */
    val rotationIntervalMinutes: Int = 60,
    
    /**
     * After this many completed logical sessions (matching session /end control callbacks) since
     * the last rotation, trigger an automatic rotation when idle so the carrier IP can change
     * without waiting for the wall-clock schedule. Column name kept for database compatibility.
     */
    @ColumnInfo(name = "rotationAfterRequests")
    val rotationAfterSessions: Int = 3,
    
    /**
     * How often the app scans for HTTP sessions that never sent SESSION_END (e.g. dropped clients)
     * and drops them from the active-session count. Also drives deferred rotation checks.
     */
    val sessionCleanupIntervalMs: Long = 60_000L,
    
    /**
     * If a session’s START timestamp is older than this, it is treated as stale and removed
     * on the next cleanup pass (same effect as a logical timeout).
     */
    val sessionStaleAfterMs: Long = 300_000L,
    
    // ── Retrying failed outbound requests ─────────────────────────────────────
    
    /**
     * First pause (milliseconds) before retrying a failed proxied request, before backoff grows.
     */
    val retryBaseDelayMs: Long = 3_000L,
    
    /**
     * Factor by which the retry delay multiplies each attempt (exponential backoff).
     */
    val retryDelayMultiplier: Double = 2.0,
    
    /**
     * Upper limit (milliseconds) on how long we wait between retries, so delays do not explode.
     */
    val retryMaxDelayMs: Long = 30_000L,
    
    /**
     * Maximum number of tries (first attempt plus retries) for a single proxied transaction.
     */
    val retryMaxAttempts: Int = 3,
    
    val requestGateTimeoutMs: Long = 30_000L,
    
    // ── Carrier IP rotation (mobile data toggling) ───────────────────────────
    
    /**
     * How many times to try toggling radios / waiting for a new IP before giving up this cycle.
     */
    val ipRotationMaxRetries: Int = 3,
    
    /**
     * Base delay (milliseconds) used when spacing out steps while the radio is cycled; combined
     * with the multiplier and cap below.
     */
    val ipRotationBaseDelayMs: Long = 3_000L,
    
    /**
     * Multiplier applied each attempt so waits can grow when the carrier is slow to change IP.
     */
    val ipRotationDelayMultiplier: Double = 2.0,
    
    /**
     * Longest single wait (milliseconds) during that backoff, so one attempt cannot stall forever.
     */
    val ipRotationMaxDelayMs: Long = 60_000L,
    
    /**
     * How long to wait for the OS to report “offline” or “online” while turning data on/off,
     * so we do not continue before the network state matches what we expect.
     */
    val ipRotationAwaitConnectivityTimeoutMs: Long = 30_000L,
    
    /**
     * Minimum time to keep mobile data off after we see offline—carriers often need a few seconds
     * to release the old NAT binding before a new IP appears.
     */
    val ipRotationMinHoldDownMs: Long = 3_000L,
    
    /**
     * Extra pause after data is back “up” before reading the new IP, so we do not read a stale
     * value while the interface is still settling.
     */
    val ipRotationPostUpStabilizeMs: Long = 5_000L,
    
    // ── Local proxy server & outbound HTTP ───────────────────────────────────
    
    /**
     * Max seconds to wait when opening a TCP connection from the proxy to the destination server.
     */
    val proxyConnectTimeoutSec: Int = 15,
    
    /**
     * Max seconds to wait for response data from the destination after the request is sent.
     */
    val proxyReadTimeoutSec: Int = 30,
    
    /**
     * Max seconds to wait when sending the request body to the destination.
     */
    val proxyWriteTimeoutSec: Int = 30,
    
    /**
     * Read timeout (milliseconds) on sockets talking to the user’s client (browser) and on raw
     * CONNECT tunnels, so idle peers do not block threads indefinitely.
     */
    val proxyClientSocketTimeoutMs: Int = 30_000,
    
    /**
     * Max milliseconds to wait when opening the TCP connection for an HTTPS CONNECT tunnel to
     * the target host:port.
     */
    val proxyRemoteConnectTimeoutMs: Int = 15_000,
    
    /**
     * OS listen backlog for the local proxy server—how many pending TCP handshakes can queue
     * while the app accepts connections.
     */
    val proxyBindBacklog: Int = 50,
    
    // ── Shell agent (ADB TCP bridge) ─────────────────────────────────────────
    
    /**
     * Host where a small local TCP service accepts shell commands (often loopback for ADB tooling).
     */
    val shellAgentHost: String = "127.0.0.1",
    
    /**
     * Port for that shell agent.
     */
    val shellAgentPort: Int = 5555,
    
    /**
     * Max milliseconds to wait when connecting to the shell agent.
     */
    val shellConnectTimeoutMs: Int = 5_000,
    
    /**
     * Max milliseconds to wait for output after a command is sent to the agent.
     */
    val shellReadTimeoutMs: Int = 5_000,
    
    /**
     * How many connection attempts to allow when talking to the shell agent. (Stored for future
     * retry logic; not applied yet.)
     */
    val shellMaxAttempts: Int = 3,
    
    /**
     * Pause between shell connection attempts in milliseconds. (Stored for future retry logic.)
     */
    val shellRetryDelayMs: Long = 2500L,
    
    // ── Log retention ────────────────────────────────────────────────────────
    
    /**
     * Maximum number of request history rows to keep; older rows are pruned to bound database size.
     */
    val requestLogKeepCount: Int = 500,
    
    /**
     * Maximum number of app/event log rows to keep in cache.
     */
    val eventLogKeepCount: Int = 500,
) {
    companion object {
        /** Baseline settings used until Room returns the first persisted row. */
        val DEFAULT: ConfigEntity = ConfigEntity()
    }
}