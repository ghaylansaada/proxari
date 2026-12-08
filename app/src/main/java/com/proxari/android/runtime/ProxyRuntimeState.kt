package com.proxari.android.runtime

import com.proxari.android.platform.service.ProxyServiceState
import com.proxari.android.runtime.connectivity.CellularConnectivityState
import com.proxari.android.runtime.health.UpstreamHealthState
import com.proxari.android.runtime.rotation.IpRotationState
import com.proxari.android.runtime.tunnel.TunnelState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Process-wide observable status for the proxy runtime. Runtime components write;
 * presentation reads via injection (no companion globals).
 */
@Singleton
class ProxyRuntimeState @Inject constructor() {

    private val _serviceState = MutableStateFlow<ProxyServiceState>(ProxyServiceState.Stopped)
    val serviceState: StateFlow<ProxyServiceState> = _serviceState.asStateFlow()

    private val _cellularState =
        MutableStateFlow<CellularConnectivityState>(CellularConnectivityState.Unknown())
    val cellularState: StateFlow<CellularConnectivityState> = _cellularState.asStateFlow()

    private val _tunnelState = MutableStateFlow<TunnelState>(TunnelState.Disconnected)
    val tunnelState: StateFlow<TunnelState> = _tunnelState.asStateFlow()

    private val _upstreamHealthState =
        MutableStateFlow<UpstreamHealthState>(UpstreamHealthState.Unknown)
    val upstreamHealthState: StateFlow<UpstreamHealthState> = _upstreamHealthState.asStateFlow()

    private val _ipRotationState = MutableStateFlow<IpRotationState>(IpRotationState.Idle)
    val ipRotationState: StateFlow<IpRotationState> = _ipRotationState.asStateFlow()

    private val _activeSessionsCount = MutableStateFlow(0)
    val activeSessionsCount: StateFlow<Int> = _activeSessionsCount.asStateFlow()

    private val _activeConnectsCount = MutableStateFlow(0)
    val activeConnectsCount: StateFlow<Int> = _activeConnectsCount.asStateFlow()

    private val _failedConnectsCount = MutableStateFlow(0)
    val failedConnectsCount: StateFlow<Int> = _failedConnectsCount.asStateFlow()

    private val _sessionCountSinceLastRotation = MutableStateFlow(0)
    val sessionCountSinceLastRotation: StateFlow<Int> = _sessionCountSinceLastRotation.asStateFlow()

    fun setServiceState(state: ProxyServiceState) {
        _serviceState.value = state
    }

    fun setCellularState(state: CellularConnectivityState) {
        _cellularState.value = state
    }

    fun setTunnelState(state: TunnelState) {
        _tunnelState.value = state
    }

    fun setUpstreamHealthState(state: UpstreamHealthState) {
        _upstreamHealthState.value = state
    }

    fun setIpRotationState(state: IpRotationState) {
        _ipRotationState.value = state
    }

    fun setActiveSessionsCount(count: Int) {
        _activeSessionsCount.value = count
    }

    fun setActiveConnectsCount(count: Int) {
        _activeConnectsCount.value = count
    }

    fun setFailedConnectsCount(count: Int) {
        _failedConnectsCount.value = count
    }

    fun setSessionCountSinceLastRotation(count: Int) {
        _sessionCountSinceLastRotation.value = count
    }
}
