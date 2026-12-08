package com.proxari.android.presentation.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.proxari.android.domain.ProxyController
import com.proxari.android.domain.model.PublicIpInfo
import com.proxari.android.domain.model.ShellBridgeState
import com.proxari.android.domain.repository.IpRepository
import com.proxari.android.domain.repository.ShellRepository
import com.proxari.android.platform.service.ProxyServiceState
import com.proxari.android.runtime.ProxyRuntimeState
import com.proxari.android.runtime.connectivity.CellularConnectivityState
import com.proxari.android.runtime.health.UpstreamHealthState
import com.proxari.android.runtime.rotation.IpRotationState
import com.proxari.android.runtime.tunnel.TunnelState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val proxyController: ProxyController,
    private val shellRepository: ShellRepository,
    runtimeState: ProxyRuntimeState,
    ipRepository: IpRepository,
) : ViewModel() {

    val screenState: StateFlow<DashboardUiState> = combine(
        combine(
            runtimeState.serviceState,
            runtimeState.cellularState,
            runtimeState.tunnelState,
            runtimeState.upstreamHealthState,
            ipRepository.observePublicIp(),
        ) { svc, net, tun, health, publicIp ->
            MainFlowsA(svc, net, tun, health, publicIp)
        },
        combine(
            runtimeState.ipRotationState,
            runtimeState.activeSessionsCount,
            runtimeState.activeConnectsCount,
            runtimeState.failedConnectsCount,
            runtimeState.sessionCountSinceLastRotation,
        ) { rot, sessions, connects, failed, endsSinceRot ->
            MainFlowsB(rot, sessions, connects, failed, endsSinceRot)
        },
        shellRepository.bridgeState,
    ) { a, b, shellBridgeState ->
        aggregateDashboardScreenState(
            proxyServiceState = a.proxyServiceState,
            cellularConnectivityState = a.cellularConnectivityState,
            tunnelState = a.tunnelState,
            upstreamHealthState = a.upstreamHealthState,
            publicIp = a.publicIp,
            ipRotationState = b.ipRotationState,
            activeSessionsCount = b.activeSessionsCount,
            activeConnectsCount = b.activeConnectsCount,
            failedConnectsCount = b.failedConnectsCount,
            sessionEndsSinceRotation = b.sessionEndsSinceRotation,
            shellBridgeState = shellBridgeState,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = aggregateDashboardScreenState(
            proxyServiceState = ProxyServiceState.Stopped,
            cellularConnectivityState = CellularConnectivityState.Unknown(),
            tunnelState = TunnelState.Disconnected,
            upstreamHealthState = UpstreamHealthState.Unknown,
            publicIp = PublicIpInfo.Unknown,
            ipRotationState = IpRotationState.Idle,
            activeSessionsCount = 0,
            activeConnectsCount = 0,
            failedConnectsCount = 0,
            sessionEndsSinceRotation = 0,
            shellBridgeState = ShellBridgeState.Disconnected,
        ),
    )

    fun startService() = proxyController.start()
    fun stopService() = proxyController.stop()
    fun rotateIp() = proxyController.rotateIp()

    private data class MainFlowsA(
        val proxyServiceState: ProxyServiceState,
        val cellularConnectivityState: CellularConnectivityState,
        val tunnelState: TunnelState,
        val upstreamHealthState: UpstreamHealthState,
        val publicIp: PublicIpInfo,
    )

    private data class MainFlowsB(
        val ipRotationState: IpRotationState,
        val activeSessionsCount: Int,
        val activeConnectsCount: Int,
        val failedConnectsCount: Int,
        val sessionEndsSinceRotation: Int,
    )
}
