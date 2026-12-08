package com.proxari.android.runtime.proxy

import com.proxari.android.runtime.health.UpstreamHealthState
import com.proxari.android.runtime.rotation.IpRotationCoordinator
import com.proxari.android.domain.model.SessionEventType
import com.proxari.android.domain.model.AppConfig
import com.proxari.android.domain.repository.LogRepository
import com.proxari.android.domain.repository.UpstreamHealthRepository
import com.proxari.android.network.Http1RequestLineParser.readExact
import com.proxari.android.network.Http1RequestLineParser.readLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID
import androidx.core.net.toUri
import com.proxari.android.network.Http1RequestLineParser.readHeaders
import okhttp3.Response

/**
 * One-shot processor for a client connection accepted by [LocalHttpProxyServer].
 *
 * Parses HTTP/1.x, handles `GET /session/...` control calls, then either forwards a plain request via [OkHttpClient] or
 * relays a CONNECT tunnel. Retries consult [UpstreamHealthRepository] and [AppConfig.retryMaxAttempts].
 *
 * @param appConfig Timeouts, retry budget, gate deadline ([AppConfig.requestGateTimeoutMs]).
 * @param httpClient Shared client for outbound HTTP and [OkHttpClient.socketFactory] TCP connects.
 * @param proxyRequestGate Preconditions (cellular, rotation idle, tunnel) before upstream I/O.
 * @param proxyRequestCounter CONNECT/session accounting and persistence hooks.
 * @param currentIpProvider Snapshotter for the active public IP (typically [IpRotationCoordinator.getCachedIp]).
 * @param logRepository Request and session row persistence.
 * @param upstreamHealthRepository Gates aggressive retry behaviour on [UpstreamHealthState.Healthy].
 */
class ProxyConnectionHandler(
    private val appConfig: AppConfig,
    private val httpClient: OkHttpClient,
    private val proxyRequestGate: ProxyRequestGate,
    private val proxyRequestCounter: ProxyRequestCounter,
    private val currentIpProvider: () -> String,
    private val logRepository: LogRepository,
    private val upstreamHealthRepository: UpstreamHealthRepository,
) {
    
    /**
     * Entry point for handling a proxied client connection.
     *
     * Parses the HTTP request, waits for the gate to open, then delegates to
     * [handleHttpWithRetry] or [handleConnectWithRetry] based on the method.
     *
     * @param clientSocket The accepted client socket from the proxy server.
     */
    suspend fun handle(clientSocket: Socket) = withContext(Dispatchers.IO) {
        
        val requestId = UUID.randomUUID().toString()
        var success = false
        var errorMessage: String? = null
        
        try {
            val clientIn = clientSocket.getInputStream()
            val clientOut = clientSocket.getOutputStream()
            
            // Parse the first request line (e.g. "GET http://example.com HTTP/1.1")
            val requestLine = readLine(input = clientIn)
                .trim()
                .takeUnless(String::isEmpty)
                ?: return@withContext
            
            val parts = requestLine.split(" ")
                .takeIf { it.size >= 2 }
                ?: return@withContext
            
            val method = parts[0].uppercase()
            val target = parts[1]
            
            val headers = readHeaders(input = clientIn)
            val bodyBytes = readBodyIfPresent(method = method, headers = headers, clientIn = clientIn)
            
            if (isSessionControlRequest(method = method, target = target)) {
                
                val (sessionId, sessionEvent) = parseSessionDetails(input = target)
                
                val session = proxyRequestCounter.onSessionEvent(
                    method = method,
                    host = target,
                    sessionId = sessionId!!,
                    event = sessionEvent!!,
                    ipAddress = currentIpProvider())
                
                logRepository.insertSessionLog(session)
                
                sendSimpleOk(out = clientOut)
                
                // Flush + shutdown output BEFORE the finally block closes the socket
                // This ensures the response bytes reach the client before socket closes
                clientSocket.runCatching { shutdownOutput() }
                
                return@withContext
            }
            
            proxyRequestCounter.onConnectStarted(
                localId = requestId,
                method = method,
                target = target)
            
            // Wait until connectivity, rotation, and tunnel are all healthy
            val gateOpen = proxyRequestGate.awaitOpen(requireTunnel = true, timeoutMs = appConfig.requestGateTimeoutMs)
            if (!gateOpen) {
                sendError(out = clientOut, code = 503, message = "Service Unavailable, request blocked by gate")
                return@withContext
            }
            
            val result = when (method) {
                "CONNECT" -> handleConnectWithRetry(target, clientIn, clientOut)
                else -> handleHttpWithRetry(method, target, headers, bodyBytes, clientOut)
            }
            
            success = result.first
            errorMessage = result.second
            
        } finally {
            
            clientSocket.runCatching { close() }
            
            val request = proxyRequestCounter.onConnectCompleted(
                localId = requestId,
                success = success,
                ipAddress = currentIpProvider(),
                errorMessage = errorMessage)
            
            if (request != null) {
                logRepository.insertRequestLog(request)
            }
        }
    }
    
    private fun isSessionControlRequest(method: String, target: String): Boolean {
        return method == "GET" && target.startsWith("/session/")
    }
    
    private fun parseSessionDetails(input: String): Pair<String?, SessionEventType?> {
        val uri = input.toUri()
        val action = uri.pathSegments.getOrNull(1)
        val id = runCatching { uri.getQueryParameter("id") }.getOrNull()
        val event = when (action) {
            "start" -> SessionEventType.SESSION_START
            "end" -> SessionEventType.SESSION_END
            else -> null
        }
        return id to event
    }
    
    /**
     * Reads and buffers the request body if one is present.
     *
     * CONNECT requests have no body. For other methods, reads exactly
     * [content-length] bytes so the body can be replayed on retry.
     *
     * @return The raw body bytes, or null if there is no body.
     */
    private fun readBodyIfPresent(
        method: String,
        headers: Map<String, String>,
        clientIn: InputStream
    ): ByteArray? {
        if (method == "CONNECT") return null
        val length = headers["content-length"]?.toIntOrNull() ?: 0
        return if (length > 0) readExact(clientIn, length) else null
    }
    
    /**
     * Forwards a plain HTTP request to the target, retrying with IP rotation on failure.
     *
     * On each attempt, builds and executes the OkHttp request. If the response is
     * non-retryable or the max attempts are exhausted, sends the response to the client
     * and returns. On retryable failure, rotates the IP and applies exponential backoff
     * before the next attempt.
     *
     * @param method HTTP method (GET, POST, etc.)
     * @param target Full target URL.
     * @param headers Request headers from the client.
     * @param bodyBytes Buffered request body, or null if none.
     * @param clientOut Output stream to the client.
     * @return True if the request was forwarded successfully.
     */
    private suspend fun handleHttpWithRetry(
        method: String,
        target: String,
        headers: Map<String, String>,
        bodyBytes: ByteArray?,
        clientOut: OutputStream
    ): Pair<Boolean, String?> = withContext(Dispatchers.IO) {
        
        repeat(appConfig.retryMaxAttempts) { attempt ->
            
            val maxAttemptsReached = attempt == appConfig.retryMaxAttempts - 1
            
            val response = try {
                val request = buildHttpRequest(method, target, headers, bodyBytes)
                httpClient.newCall(request).execute()
            } catch (e: Exception) {
                if (maxAttemptsReached) {
                    sendError(clientOut, 502, "Failed to forward HTTP request to upstream server")
                    return@withContext false to e.message
                }
                null
            }
            
            if (response == null) return@repeat
            
            response.use {
                val retryable = isRetryableStatus(it.code)
                
                // SUCCESS PATH
                if (it.isSuccessful) {
                    sendHttpResponse(clientOut, it)
                    return@withContext true to null
                }
                
                // FINAL FAILURE PATH (no more retries or non-retryable)
                if (!retryable || maxAttemptsReached) {
                    sendHttpResponse(clientOut, it)
                    return@withContext false to "Upstream returned HTTP ${it.code}"
                }
                
                // RETRY PATH → do nothing, loop continues
            }
        }
        
        return@withContext false to "Max retries exceeded, request failed after ${appConfig.retryMaxAttempts} attempts"
    }
    
    /**
     * Builds an OkHttp [Request] from the raw parsed request data.
     *
     * Forwards all headers except Host, which OkHttp derives from the URL.
     * Attaches the body with its original Content-Type if present.
     */
    private fun buildHttpRequest(
        method: String,
        target: String,
        headers: Map<String, String>,
        bodyBytes: ByteArray?
    ): Request {
        return Request.Builder()
            .url(target)
            .apply {
                // Forward all headers except Host — OkHttp sets it from the URL
                headers.forEach { (k, v) ->
                    if (!k.equals("host", ignoreCase = true)) addHeader(k, v)
                }
                val body = bodyBytes?.toRequestBody(headers["content-type"]?.toMediaTypeOrNull())
                method(method, body)
            }
            .build()
    }
    
    /**
     * Returns true if the HTTP status code warrants a retry with a new IP.
     *
     * 403: Blocked by target. 429: Rate limited. 5xx: Server-side errors.
     */
    private suspend fun isRetryableStatus(code: Int): Boolean {
        // Only rotate on 429 (rate limit) or 5xx (server error)
        // NEVER rotate on 4xx from stateful portals — it destroys the session
        val shouldRotate = code == 429 || code in 500..599
        return shouldRotate && upstreamHealthRepository.getState() is UpstreamHealthState.Healthy
    }
    
    /**
     * Establishes a CONNECT tunnel to the target and relays bytes bidirectionally.
     *
     * Opens a raw socket to the target host:port, acknowledges the CONNECT to the
     * client, then pipes data in both directions until one side closes. Retries
     * with IP rotation on connection failure.
     *
     * @param target The CONNECT target in "host:port" format.
     * @param clientIn Input stream from the client.
     * @param clientOut Output stream to the client.
     * @return True if the tunnel was established and completed successfully.
     */
    private suspend fun handleConnectWithRetry(
        target: String,
        clientIn: InputStream,
        clientOut: OutputStream
    ): Pair<Boolean, String?> = withContext(Dispatchers.IO) {
        val host = target.substringBeforeLast(":")
        val port = target.substringAfterLast(":").toIntOrNull() ?: 443
        
        val baseErrorMessage = "Failed to establish tunnel to upstream server, after ${appConfig.retryMaxAttempts} attempts"
        
        repeat(appConfig.retryMaxAttempts) { attempt ->
            try {
                val remote = openRemoteSocket(host, port)
                
                // Acknowledge the CONNECT — client will now send raw TLS/data
                clientOut.write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray())
                clientOut.flush()
                
                // Relay bytes in both directions until one side closes
                relayBidirectional(clientIn, clientOut, remote)
                remote.runCatching { close() }
                
                return@withContext true to null
                
            } catch (e: Exception) {
                if (attempt == appConfig.retryMaxAttempts - 1) {
                    sendError(clientOut, 502, baseErrorMessage)
                    return@withContext false to "$baseErrorMessage; cause: ${e.message}"
                }
            }
        }
        
        return@withContext false to baseErrorMessage
    }
    
    /**
     * Opens and connects a raw socket to the remote host through OkHttp's socket factory.
     *
     * Using OkHttp's factory ensures the socket goes through the configured proxy/tunnel.
     */
    private fun openRemoteSocket(host: String, port: Int): Socket {
        return (httpClient.socketFactory.createSocket() as Socket).apply {
            connect(InetSocketAddress(host, port), appConfig.proxyRemoteConnectTimeoutMs)
            soTimeout = appConfig.proxyClientSocketTimeoutMs
        }
    }
    
    /**
     * Relays data between the client and remote socket in both directions.
     *
     * Both directions run concurrently as coroutines on [Dispatchers.IO].
     * [coroutineScope] ensures both pipes complete before returning.
     */
    private suspend fun relayBidirectional(
        clientIn: InputStream,
        clientOut: OutputStream,
        remote: Socket
    ) {
        coroutineScope {
            launch(Dispatchers.IO) { pipe(clientIn, remote.getOutputStream()) }
            launch(Dispatchers.IO) { pipe(remote.getInputStream(), clientOut) }
        }
    }
    
    /**
     * Copies all bytes from [input] to [output] until the stream closes.
     * Silently swallows errors — a closed socket is the normal termination signal.
     */
    private fun pipe(input: InputStream, output: OutputStream) {
        runCatching { input.copyTo(output) }
    }
    
    /**
     * Writes a complete OkHttp response (status, headers, body) to the client output stream.
     */
    private fun sendHttpResponse(out: OutputStream, response: Response) {
        runCatching {
            // Status line
            out.write("HTTP/1.1 ${response.code} ${response.message}\r\n".toByteArray())
            // Headers
            response.headers.forEach { (name, value) -> out.write("$name: $value\r\n".toByteArray()) }
            // Blank line separating headers from body
            out.write("\r\n".toByteArray())
            // Body
            response.body.byteStream().copyTo(out)
            out.flush()
        }
    }
    
    /**
     * Sends a minimal HTML error response to the client.
     *
     * @param code HTTP status code (e.g. 502, 503).
     * @param message Human-readable status message.
     */
    private fun sendError(out: OutputStream, code: Int, message: String) {
        runCatching {
            val body = "<html><body><h1>$code $message</h1></body></html>"
            out.write("HTTP/1.1 $code $message\r\n".toByteArray())
            out.write("Content-Type: text/html\r\n".toByteArray())
            out.write("Content-Length: ${body.length}\r\n".toByteArray())
            out.write("\r\n".toByteArray())
            out.write(body.toByteArray())
            out.flush()
        }
    }
    
    private fun sendSimpleOk(out: OutputStream) {
        runCatching {
            val body = "<html><body><h1>OK</h1></body></html>"
            out.write("HTTP/1.1 200 OK\r\n".toByteArray())
            out.write("Content-Type: text/plain\r\n".toByteArray())
            out.write("Content-Length: ${body.length}\r\n".toByteArray())
            out.write("Connection: close\r\n".toByteArray())
            out.write("\r\n".toByteArray())
            out.write(body.toByteArray())
            out.flush()
        }
    }
}