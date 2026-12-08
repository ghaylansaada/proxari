package com.proxari.android.runtime.proxy

import com.proxari.android.runtime.connectivity.CellularConnectivityState
import com.proxari.android.runtime.rotation.IpRotationState
import com.proxari.android.runtime.tunnel.TunnelState
import kotlinx.coroutines.flow.StateFlow

/** Connectivity snapshot + await used by [ProxyRequestGate]. */
interface CellularConnectivitySource {
    val state: CellularConnectivityState
    suspend fun awaitConnected(timeoutMs: Long): Boolean
}

/** Rotation progress snapshot used by [ProxyRequestGate]. */
interface IpRotationStateSource {
    val state: IpRotationState
}

/** Tunnel lifecycle snapshot used by [ProxyRequestGate]. */
interface TunnelStateSource {
    val state: StateFlow<TunnelState>
}
