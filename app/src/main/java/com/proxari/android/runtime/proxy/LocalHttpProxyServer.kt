package com.proxari.android.runtime.proxy

import com.proxari.android.domain.model.EventType
import com.proxari.android.domain.model.LogScope
import com.proxari.android.runtime.rotation.IpRotationCoordinator
import com.proxari.android.domain.model.AppConfig
import com.proxari.android.domain.repository.LogRepository
import com.proxari.android.domain.repository.UpstreamHealthRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.TimeUnit

/**
 * Local HTTP/HTTPS proxy listener on the device; inbound connections arrive via the SSH reverse tunnel.
 *
 * A single [acceptLoop] on [Dispatchers.IO] accepts [Socket] instances and launches a [ProxyConnectionHandler] per
 * client. [stop] cancels the supervisor [Job], closes the [ServerSocket], and evicts the shared [OkHttpClient] pool.
 *
 * @param parentScope Supplies the parent [Job] for [SupervisorJob]; usually the foreground service scope.
 * @param appConfig Bind address, backlog, timeouts, and local proxy port.
 * @param proxyRequestGate Preconditions applied inside each handler before upstream I/O.
 * @param ipRotationCoordinator Provides outbound IP via [IpRotationCoordinator.getCachedIp] for handler logging.
 * @param proxyRequestCounter Session and CONNECT accounting shared with the UI.
 * @param logRepository Persists proxy-level [EventType] lines from this class.
 * @param upstreamHealthRepository Forwarded to handlers for retry policy.
 */
class LocalHttpProxyServer(
    parentScope: CoroutineScope,
    private var appConfig: AppConfig = AppConfig.DEFAULT,
    private val proxyRequestGate: ProxyRequestGate,
    private val ipRotationCoordinator: IpRotationCoordinator,
    private val proxyRequestCounter: ProxyRequestCounter,
    private val logRepository: LogRepository,
    private val upstreamHealthRepository: UpstreamHealthRepository
) {
    /**
     * Dedicated supervisor job for accept loop and client handlers.
     * Ensures isolated failure propagation and deterministic cancellation.
     */
    private val job = SupervisorJob(parentScope.coroutineContext[Job])
    
    /**
     * Coroutine scope for the server:
     * - all network and handler coroutines inherit this scope
     * - tied to [job] for lifecycle control
     * - runs on [Dispatchers.IO] for blocking IO safety
     */
    private val scope = CoroutineScope(parentScope.coroutineContext + job + Dispatchers.IO)
    
    /**
     * TCP server socket.
     * Non-null only while server is running.
     * Closing it unblocks [acceptLoop] and triggers clean shutdown.
     */
    @Volatile
    private var serverSocket: ServerSocket? = null
    
    /**
     * Shared OkHttpClient for all outbound requests.
     * Eager initialization allows safe cancellation on shutdown.
     * Configured for:
     * - timeouts from [AppConfig]
     * - disabled redirects
     * - retry-on-failure disabled
     */
    @Volatile
    private var httpClient: OkHttpClient = buildOkHttpClient(appConfig)
    
    
    fun refreshConfig(newConfig: AppConfig) {
        appConfig = newConfig
        httpClient = buildOkHttpClient(appConfig)
    }
    
    /**
     * Bind to the configured address/port and start accepting connections.
     * Idempotent: calling [start] on a running server is a no-op.
     *
     * @throws IOException if the bind fails.
     */
    suspend fun start() = withContext(Dispatchers.IO) {
        if (serverSocket != null) return@withContext
        
        httpClient = buildOkHttpClient(appConfig)
        val bindAddress = InetAddress.getByName(appConfig.tunnelLocalProxyHost)
        
        serverSocket = ServerSocket(
            appConfig.tunnelLocalProxyPort,
            appConfig.proxyBindBacklog.coerceAtLeast(1),
            bindAddress
        ).apply {
            reuseAddress = true
        }
        
        logEvent(type = EventType.INFO, message = "Proxy started on $bindAddress:${appConfig.tunnelLocalProxyPort}")
        
        scope.launch { acceptLoop(httpClient) }
    }
    
    /**
     * Stop the server and cancel all active HTTP requests.
     * Idempotent: calling [stop] on a stopped server is a no-op.
     *
     * Shutdown is **immediate**:
     * - active client requests are cancelled
     * - accept loop exits via socket closure
     * - OkHttp connections are evicted
     */
    suspend fun stop() = withContext(Dispatchers.IO) {
        serverSocket ?: return@withContext
        
        // 1. Close socket → unblocks accept()
        serverSocket?.close()
        serverSocket = null
        
        // 2. Cancel the scope — terminates accept loop + all handler coroutines.
        job.cancelAndJoin()
        
        // 3. Cancel all pending/active OkHttp calls.
        httpClient.dispatcher.cancelAll()
        httpClient.connectionPool.evictAll()
        
        logEvent(type = EventType.INFO, message = "Proxy stopped")
    }
    
    /**
     * Core accept loop.
     * Runs in a single coroutine on [Dispatchers.IO].
     * For each accepted connection:
     * 1. Checks concurrency limits.
     * 2. Launches a child coroutine to handle the client.
     * Loop exits when server is stopped and socket is closed.
     */
    private suspend fun acceptLoop(httpClient: OkHttpClient) = withContext(Dispatchers.IO) {
        
        while (scope.isActive) {
            try {
                val client = serverSocket!!.accept()
                scope.launch { handleClient(client, httpClient) }
            } catch (e: Exception) {
                if (scope.isActive) {
                    logEvent(type = EventType.ERROR, message = "Accept failed: ${e.message}")
                }
            }
        }
    }
    
    /**
     * Handles a single client connection using [ProxyConnectionHandler].
     * Each client runs in its own coroutine.
     * Exceptions are isolated; client socket is always closed.
     */
    private suspend fun handleClient(client: Socket, httpClient : OkHttpClient) {
        ProxyConnectionHandler(
            appConfig = appConfig,
            httpClient = httpClient,
            proxyRequestGate = proxyRequestGate,
            proxyRequestCounter = proxyRequestCounter,
            currentIpProvider = { ipRotationCoordinator.getCachedIp() },
            logRepository = logRepository,
            upstreamHealthRepository = upstreamHealthRepository,
        ).handle(client)
    }
    
    /**
     * Logs a server-level event asynchronously.
     * Non-blocking: does not affect accept loop performance.
     */
    private suspend fun logEvent(type: EventType, message: String) {
        logRepository.insertAppEvent(scope = LogScope.PROXY, event = type, message = message)
    }
    
    private fun buildOkHttpClient(config: AppConfig) = OkHttpClient.Builder()
        .connectTimeout(config.proxyConnectTimeoutSec.toLong(), TimeUnit.SECONDS)
        .readTimeout(config.proxyReadTimeoutSec.toLong(), TimeUnit.SECONDS)
        .writeTimeout(config.proxyWriteTimeoutSec.toLong(), TimeUnit.SECONDS)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .followRedirects(false)
        .build()
}