package com.proxari.android.platform.service

import android.app.Service
import android.content.Context
import android.content.Intent
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.proxari.android.domain.model.EventType
import com.proxari.android.domain.model.LogScope
import com.proxari.android.domain.repository.ConfigRepository
import com.proxari.android.domain.repository.IpRepository
import com.proxari.android.domain.repository.LogRepository
import com.proxari.android.domain.repository.ShellRepository
import com.proxari.android.domain.repository.UpstreamHealthRepository
import com.proxari.android.runtime.ProxyRuntimeState
import com.proxari.android.runtime.connectivity.CellularConnectivityMonitor
import com.proxari.android.runtime.connectivity.CellularConnectivityState
import com.proxari.android.runtime.health.UpstreamHealthMonitor
import com.proxari.android.runtime.proxy.LocalHttpProxyServer
import com.proxari.android.runtime.proxy.ProxyRequestCounter
import com.proxari.android.runtime.proxy.ProxyRequestGate
import com.proxari.android.runtime.rotation.IpRotationCoordinator
import com.proxari.android.runtime.rotation.IpRotationResult
import com.proxari.android.runtime.rotation.IpRotationScheduler
import com.proxari.android.runtime.tunnel.SshReverseTunnelManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Foreground [LifecycleService] that wires runtime components into a single runnable unit.
 */
@AndroidEntryPoint
class ProxyForegroundService : LifecycleService() {
    @Inject lateinit var ipRepository: IpRepository
    @Inject lateinit var shellRepository: ShellRepository
    @Inject lateinit var configRepository: ConfigRepository
    @Inject lateinit var logRepository: LogRepository
    @Inject lateinit var upstreamHealthRepository: UpstreamHealthRepository
    @Inject lateinit var runtimeState: ProxyRuntimeState

    private lateinit var cellularConnectivityMonitor: CellularConnectivityMonitor
    private lateinit var proxyRequestCounter: ProxyRequestCounter
    private lateinit var ipRotationCoordinator: IpRotationCoordinator
    private lateinit var proxyRequestGate: ProxyRequestGate
    private lateinit var upstreamHealthMonitor: UpstreamHealthMonitor
    private lateinit var tunnelManager: SshReverseTunnelManager
    private lateinit var ipRotationScheduler: IpRotationScheduler
    private lateinit var localHttpProxyServer: LocalHttpProxyServer

    private var notificationFactory: ProxyForegroundNotificationFactory? = null

    override fun onCreate() {
        super.onCreate()

        notificationFactory = ProxyForegroundNotificationFactory(this)

        cellularConnectivityMonitor = CellularConnectivityMonitor(
            context = this,
            parentScope = lifecycleScope,
            runtimeState = runtimeState,
            onStateChange = {
                when (it) {
                    is CellularConnectivityState.Connected -> onNetworkAvailable()
                    is CellularConnectivityState.Disconnected -> onNetworkUnavailable()
                    else -> return@CellularConnectivityMonitor
                }
            },
        )
        cellularConnectivityMonitor.startObserving()

        proxyRequestCounter = ProxyRequestCounter(
            parentScope = lifecycleScope,
            runtimeState = runtimeState,
            onRotation = { performRotation() },
        )

        ipRotationCoordinator = IpRotationCoordinator(
            ipRepository = ipRepository,
            shellRepository = shellRepository,
            cellularConnectivityMonitor = cellularConnectivityMonitor,
            logRepository = logRepository,
            runtimeState = runtimeState,
        )
        lifecycleScope.launch {
            ipRotationCoordinator.hydrateFromRepository()
        }

        tunnelManager = SshReverseTunnelManager(
            parentScope = lifecycleScope,
            cellularConnectivityMonitor = cellularConnectivityMonitor,
            logRepository = logRepository,
            runtimeState = runtimeState,
        )

        proxyRequestGate = ProxyRequestGate(
            cellularConnectivity = cellularConnectivityMonitor,
            ipRotation = ipRotationCoordinator,
            tunnel = tunnelManager,
        )

        upstreamHealthMonitor = UpstreamHealthMonitor(
            parentScope = lifecycleScope,
            upstreamHealthRepository = upstreamHealthRepository,
            runtimeState = runtimeState,
        )

        ipRotationScheduler = IpRotationScheduler(
            parentScope = lifecycleScope,
            onRotate = { performRotation() },
        )

        localHttpProxyServer = LocalHttpProxyServer(
            parentScope = lifecycleScope,
            proxyRequestGate = proxyRequestGate,
            proxyRequestCounter = proxyRequestCounter,
            ipRotationCoordinator = ipRotationCoordinator,
            logRepository = logRepository,
            upstreamHealthRepository = upstreamHealthRepository,
        )

        lifecycleScope.launch {
            configRepository.config.collect { newConfig ->
                ipRotationCoordinator.refreshConfig(newConfig)
                proxyRequestCounter.refreshConfig(newConfig)
                ipRotationScheduler.refreshConfig(newConfig)
                upstreamHealthMonitor.refreshConfig(newConfig)
                localHttpProxyServer.refreshConfig(newConfig)
                tunnelManager.refreshConfig(newConfig)
            }
        }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        super.onStartCommand(intent, flags, startId)

        when (intent?.action) {
            ACTION_START -> {
                lifecycleScope.launch { startProxy() }
                return START_STICKY
            }
            ACTION_STOP -> {
                lifecycleScope.launch { stopProxy() }
                return START_NOT_STICKY
            }
            ACTION_ROTATE_IP -> {
                lifecycleScope.launch { performRotation() }
                return START_STICKY
            }
        }

        return START_STICKY
    }

    private suspend fun onNetworkAvailable() {
        persistEvent(scope = LogScope.NETWORK, type = EventType.SUCCESS, message = "Cellular network available")
        ipRotationCoordinator.fetchCurrentIp()
        upstreamHealthMonitor.runCheck()
    }

    private suspend fun onNetworkUnavailable() {
        persistEvent(scope = LogScope.NETWORK, type = EventType.WARNING, message = "Cellular network unavailable")
        upstreamHealthMonitor.resetStateOnNetworkLost()
    }

    private suspend fun startProxy() {
        if (runtimeState.serviceState.value is ProxyServiceState.Running) return

        startForeground(
            notificationFactory!!.notificationId,
            notificationFactory!!.buildInitial("Proxy service running"),
        )

        localHttpProxyServer.start()
        tunnelManager.start()
        upstreamHealthMonitor.start()
        ipRotationScheduler.start()
        shellRepository.bind()

        runtimeState.setServiceState(ProxyServiceState.Running)

        persistEvent(scope = LogScope.SERVICE, type = EventType.SUCCESS, message = "Proxy service started")

        if (cellularConnectivityMonitor.isConnected) {
            onNetworkAvailable()
        }
    }

    private suspend fun stopProxy() {
        localHttpProxyServer.stop()
        tunnelManager.stop()
        upstreamHealthMonitor.stop()
        ipRotationScheduler.stop()
        proxyRequestCounter.reset()
        cellularConnectivityMonitor.stopObserving()
        shellRepository.unbind()
        runtimeState.setServiceState(ProxyServiceState.Stopped)

        persistEvent(scope = LogScope.SERVICE, type = EventType.INFO, message = "Proxy service stopped")

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private suspend fun performRotation() {
        if (proxyRequestCounter.anyActiveRequests()) {
            ipRotationScheduler.refresh()
            return
        }

        tunnelManager.stop()
        val rotationResult = ipRotationCoordinator.rotateIp()
        tunnelManager.start()

        when (rotationResult) {
            is IpRotationResult.Success -> {
                proxyRequestCounter.reset()
                ipRotationScheduler.restart()
                persistEvent(
                    scope = LogScope.IP_ROTATION,
                    type = EventType.SUCCESS,
                    message = "IP changed: ${rotationResult.oldIp} → ${rotationResult.newIp}",
                )
            }
            is IpRotationResult.NoChange -> persistEvent(
                scope = LogScope.IP_ROTATION,
                type = EventType.WARNING,
                message = "IP unchanged after ${rotationResult.attempts} attempts: ${rotationResult.ip}",
            )
            is IpRotationResult.Failure -> persistEvent(
                scope = LogScope.IP_ROTATION,
                type = EventType.ERROR,
                message = "IP rotation failed: ${rotationResult.reason}",
            )
        }
    }

    private suspend fun persistEvent(
        scope: LogScope,
        type: EventType,
        message: String,
    ) {
        logRepository.insertAppEvent(scope = scope, event = type, message = message)
    }

    companion object {
        const val ACTION_START = "com.proxari.android.START"
        const val ACTION_STOP = "com.proxari.android.STOP"
        const val ACTION_ROTATE_IP = "com.proxari.android.ROTATE_IP"

        fun start(context: Context) {
            startService(context, ACTION_START)
        }

        fun stop(context: Context) {
            startService(context, ACTION_STOP)
        }

        fun rotateIp(context: Context) {
            startService(context, ACTION_ROTATE_IP)
        }

        private fun startService(context: Context, action: String) {
            Intent(context, ProxyForegroundService::class.java)
                .setAction(action)
                .apply { context.startService(this) }
        }
    }
}
