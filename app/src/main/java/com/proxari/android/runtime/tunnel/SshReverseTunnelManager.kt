package com.proxari.android.runtime.tunnel

import com.jcraft.jsch.JSch
import com.jcraft.jsch.JSchException
import com.jcraft.jsch.Session
import com.proxari.android.runtime.ProxyRuntimeState
import com.proxari.android.runtime.connectivity.CellularConnectivityMonitor
import com.proxari.android.domain.model.EventType
import com.proxari.android.domain.model.LogScope
import com.proxari.android.domain.model.AppConfig
import com.proxari.android.runtime.connectivity.CellularConnectivityState
import com.proxari.android.runtime.proxy.TunnelStateSource
import com.proxari.android.domain.repository.LogRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import org.bouncycastle.jce.provider.BouncyCastleProvider
import java.security.Security
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.min

/**
 * Establishes and maintains a persistent SSH reverse tunnel from the phone to a VPS,
 * allowing external clients to reach the phone's local proxy through the VPS's public IP.
 *
 * ## Why a reverse tunnel?
 * The phone sits behind carrier NAT with no reachable public IP. The phone initiates
 * an outbound SSH connection to the VPS and requests a public-facing port. Traffic
 * arriving on that port is forwarded back through the tunnel to the local proxy:
 * ```
 * Client → VPS:[tunnelRemotePort] ──SSH──► Phone:[localProxyPort] → Internet
 * ```
 *
 * ## Lifecycle
 * - [start] — subscribes to [CellularConnectivityMonitor] and launches the connect loop
 *   when the network is available.
 * - [stop] — cancels everything, disconnects the session, resets state.
 * - Network lost mid-session → connect loop is cancelled, state becomes [TunnelState.WaitingForNetwork].
 * - Network restored → fresh connect loop starts, attempt counter resets.
 *
 * ## Reconnect / backoff
 * On failure the loop retries with exponential backoff:
 * `delay = min(baseDelay << min(attempt, 4), maxDelay)`
 * — capped at [AppConfig.tunnelMaxReconnectDelayMs].
 *
 * ## Authentication
 * Private key PEM from [AppConfig.vpsSshPrivateKeyPem] (user-editable in Settings). BouncyCastle is
 * registered once at construction time to support Ed25519 and curve25519-sha256,
 * which Android's default crypto stack lacks.
 *
 * ## Thread safety
 * - [session] is `@Volatile` — written on IO, read from cancellation path.
 * - [reconnectAttempt] is `AtomicInteger` — incremented without a lock.
 * - Tunnel status is written via [ProxyRuntimeState.setTunnelState] — thread-safe by design.
 * - [connectJob] mutations are guarded by [jobMutex].
 *
 * @param appConfig SSH endpoints, keys, timeouts, and local bind addresses; update via [refreshConfig].
 * @param parentScope Coroutine scope for all internal coroutines (typically the service lifecycle).
 *   Cancelling it is equivalent to calling [stop].
 * @param runtimeState Process-wide tunnel status.
 * @param cellularConnectivityMonitor Drives when connect and retry loops may run.
 * @param logRepository Persists tunnel and connectivity events for the logs screen.
 */
class SshReverseTunnelManager(
	private var appConfig: AppConfig = AppConfig.DEFAULT,
	private val parentScope: CoroutineScope,
	private val runtimeState: ProxyRuntimeState,
	private val cellularConnectivityMonitor: CellularConnectivityMonitor,
	private val logRepository : LogRepository,
) : TunnelStateSource {

	/** Read-only view of [ProxyRuntimeState.tunnelState] for this instance. */
	override val state: StateFlow<TunnelState> get() = runtimeState.tunnelState
	
	/**
	 * Active SSH session.
	 * Always either null or a fully connected, forwarding session — never partially
	 * initialised. Written on the IO dispatcher; read from the cancellation path.
	 */
	@Volatile private var session: Session? = null
	
	/**
	 * Number of consecutive failed connection attempts.
	 * Reset on success or network loss.
	 */
	private val reconnectAttempt = AtomicInteger(0)
	
	/**
	 * Coroutine that runs the connect / retry loop.
	 */
	private var connectJob: Job? = null
	
	/**
	 * Coroutine that observes [CellularConnectivityMonitor] state changes.
	 */
    private var connectivityObserverJob: Job? = null
	
	/**
	 * Guards mutations to [connectJob] and [session] so that [startConnectJob] and
	 * [cancelConnectJob] cannot race when called concurrently (e.g. connectivity
	 * observer fires while [stop] is in progress).
	 */
	private val jobMutex = Mutex()
	
	
	init {
		// Register once at construction time; Security.insertProviderAt acquires a
		// JVM-global lock, so calling it per-connection is wasteful.
		ensureBouncyCastle()
	}
	
	/** Applies a new [AppConfig] (SSH host, ports, keepalives) without recreating this manager. */
	fun refreshConfig(newConfig: AppConfig) {
		appConfig = newConfig
	}
	
	/**
	 * Start observing network state and launch the connect loop if the network
	 * is already available. Safe to call while running — replaces the existing
	 * observer and restarts the connect loop.
	 *
	 * All coroutines are launched on [parentScope]; cancelling it is equivalent to
	 * calling [stop].
	 */
    suspend fun start() {
	    connectivityObserverJob?.cancelAndJoin()
        connectivityObserverJob = parentScope.launch {
            cellularConnectivityMonitor.stateFlow.collect { state ->
                when (state) {
                    is CellularConnectivityState.Connected -> onNetworkAvailable()
                    is CellularConnectivityState.Disconnected -> onNetworkLost()
                    is CellularConnectivityState.Unknown -> { /* Initial state, do nothing */ }
                }
            }
        }
    }
	
	/**
	 * Stop the tunnel, cancel all coroutines, disconnect the SSH session, and
	 * reset state to [TunnelState.Disconnected].
	 */
	suspend fun stop() {
		connectivityObserverJob?.cancelAndJoin()
		connectivityObserverJob = null
		cancelConnectJob()
		runtimeState.setTunnelState(TunnelState.Disconnected)
		logEvent(scope = LogScope.TUNNEL, type = EventType.INFO, message = "Tunnel stopped")
	}
	
	/**
	 * Cancel any running connect loop and launch a fresh one on [Dispatchers.IO].
	 *
	 * Each iteration snapshots [appConfig] at the top of the loop so a mid-flight
	 * config change does not produce inconsistent state within a single attempt.
	 * Guarded by [jobMutex] to prevent races with [cancelConnectJob].
	 */
	private suspend fun startConnectJob() {
		jobMutex.withLock {
			reconnectAttempt.set(0)
			connectJob?.cancelAndJoin()
			connectJob = parentScope.launch(Dispatchers.IO) {
				while (isActive) {
					runtimeState.setTunnelState(TunnelState.Connecting(host = appConfig.vpsSshHost, port = appConfig.vpsSshPort))
					
					try {
						connect()
						reconnectAttempt.set(0)
						runtimeState.setTunnelState(TunnelState.Connected(remoteHost = appConfig.vpsSshHost, remotePort = appConfig.vpsTunnelRemotePort))
						
						// Keepalive loop, exists when:
						// (a) the session drops (isConnected == false),
						// (b) sendKeepAliveMsg times out (black-hole network), or
						// (c) the coroutine is cancelled (stop / network loss).
						while (isActive && session?.isConnected == true) {
							try {
								withTimeout(appConfig.tunnelKeepAliveIntervalMs) { session?.sendKeepAliveMsg() }
							} catch (_: TimeoutCancellationException) {
								// keepalive timed out, session might be dead → trigger reconnect
								break
							} catch (_: Exception) {
								break
							}
							delay(appConfig.tunnelKeepAliveIntervalMs)
						}
					} catch (e: CancellationException) {
						throw e
					} catch (e: Exception) {
						clearSession()
						val attempt = reconnectAttempt.incrementAndGet()
						val backoff = min(attempt, 4)
						val delayMs = min(appConfig.tunnelReconnectBaseDelayMs shl backoff, appConfig.tunnelMaxReconnectDelayMs)
						val error = "[${e.javaClass.simpleName}] ${e.message}"
						runtimeState.setTunnelState(TunnelState.Retrying(attempt = attempt, delayMs = delayMs, error = error))
						logEvent(
							scope = LogScope.TUNNEL,
							type = EventType.ERROR,
							message = "Reconnect attempt $attempt after ${delayMs}ms: $error")
						delay(timeMillis = delayMs)
					}
				}
			}
		}
	}
	
	/**
	 * Cancel the active connect loop, disconnect the SSH session, and reset
	 * [reconnectAttempt]. Guarded by [jobMutex] to prevent races with
	 * [startConnectJob].
	 */
	private suspend fun cancelConnectJob() {
		jobMutex.withLock {
			reconnectAttempt.set(0)
			connectJob?.cancelAndJoin()
			connectJob = null
			clearSession()
		}
	}
	
	/**
	 * Open a new SSH session and activate the reverse port forward.
	 *
	 * Uses Ed25519 key auth (`publickey` only — no password fallback).
	 * [session] is assigned only after both [Session.connect] and
	 * [Session.setPortForwardingR] succeed, so it is never partially initialised.
	 *
	 * @throws JSchException on auth failure, connect timeout, or port-forwarding rejection
	 *   (for example port in use or `GatewayPorts` disabled on the server).
	 */
	private suspend fun connect() {
		clearSession()
		
		val jsch = buildJsch()
		session = jsch.getSession(appConfig.vpsSshUser, appConfig.vpsSshHost, appConfig.vpsSshPort).apply {
			setConfig("StrictHostKeyChecking", "no")
			setConfig("TCPKeepAlive", "yes")
			setConfig("PreferredAuthentications", "publickey")
			setConfig("compression.s2c", "none")
			setConfig("compression.c2s", "none")
			setConfig("ServerAliveInterval", appConfig.tunnelSshServerAliveIntervalSec.toString())
			setConfig("ServerAliveCountMax", appConfig.tunnelSshServerAliveCountMax.toString())
			connect(appConfig.tunnelSshConnectTimeoutMs)
			setPortForwardingR(appConfig.vpsTunnelRemotePort, appConfig.tunnelLocalProxyHost, appConfig.tunnelLocalProxyPort)
		}
		
		logEvent(
			scope = LogScope.TUNNEL,
			type = EventType.SUCCESS,
			message = "Reverse tunnel active: VPS:${appConfig.vpsTunnelRemotePort} → phone:${appConfig.tunnelLocalProxyPort}")
	}
	
	/**
	 * Reacts to a network-available event by starting a fresh connect loop.
	 */
	private suspend fun onNetworkAvailable() {
		logEvent(
			scope = LogScope.NETWORK,
			type = EventType.INFO,
			message = "Network available — starting tunnel")
		startConnectJob()
	}
	
	/**
	 * Reacts to network loss by cancelling the connect loop and waiting for reconnection.
	 */
	private suspend fun onNetworkLost() {
		cancelConnectJob()
		runtimeState.setTunnelState(TunnelState.WaitingForNetwork)
		logEvent(
			scope = LogScope.NETWORK,
			type = EventType.WARNING,
			message = "Network lost — tunnel paused")
	}
	
	/**
	 * Remove the reverse port forward and disconnect the session.
	 * Swallows exceptions from [Session.delPortForwardingR] since the session
	 * may already be dead when this is called.
	 */
	private fun clearSession() {
		try {
			session?.delPortForwardingR(appConfig.vpsTunnelRemotePort)
		} catch (_: Exception) {}
		session?.disconnect()
		session = null
	}
	
	/**
	 * Create a [JSch] instance and load the private key from [AppConfig.vpsSshPrivateKeyPem].
	 */
	private fun buildJsch(): JSch {
		val pem = appConfig.vpsSshPrivateKeyPem.trim()
		if (pem.isEmpty()) {
			throw IllegalStateException("SSH private key is empty — open Settings and paste your PEM private key.")
		}
		val jsch = JSch()
		val keyBytes = pem.toByteArray(Charsets.UTF_8)
		jsch.addIdentity(appConfig.vpsSshUser, keyBytes, null, null)
		return jsch
	}
	
	/**
	 * Register BouncyCastle as the top-priority JCE provider if not already present.
	 * Required for Ed25519 key support and curve25519-sha256 key exchange, both absent
	 * from Android's default crypto stack. Called once in `init` — not per connection —
	 * because [Security.insertProviderAt] acquires a JVM-global lock.
	 */
	private fun ensureBouncyCastle() {
		if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
			Security.insertProviderAt(BouncyCastleProvider(), 1)
		}
	}
	
	private suspend fun logEvent(
		scope: LogScope,
		type: EventType,
		message: String
	) {
		logRepository.insertAppEvent(scope = scope, event = type, message = message)
	}
}
