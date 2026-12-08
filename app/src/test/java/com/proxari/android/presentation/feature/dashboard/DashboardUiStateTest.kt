package com.proxari.android.presentation.feature.dashboard

import com.proxari.android.domain.model.PublicIpInfo
import com.proxari.android.domain.model.ShellBridgeState
import com.proxari.android.platform.service.ProxyServiceState
import com.proxari.android.runtime.connectivity.CellularConnectivityState
import com.proxari.android.runtime.health.UpstreamHealthState
import com.proxari.android.runtime.rotation.IpRotationState
import com.proxari.android.runtime.tunnel.TunnelState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardUiStateTest {

    @Test
    fun `aggregates operational snapshot when all healthy`() {
        val state = aggregateDashboardScreenState(
            proxyServiceState = ProxyServiceState.Running,
            cellularConnectivityState = CellularConnectivityState.Connected,
            tunnelState = TunnelState.Connected(remoteHost = "vps", remotePort = 9999),
            upstreamHealthState = UpstreamHealthState.Healthy(latencyMs = 42),
            publicIp = PublicIpInfo(address = "1.2.3.4", assignedAtEpochMs = 1L),
            ipRotationState = IpRotationState.Idle,
            activeSessionsCount = 2,
            activeConnectsCount = 1,
            failedConnectsCount = 0,
            sessionEndsSinceRotation = 3,
            shellBridgeState = ShellBridgeState.Connected,
        )

        assertTrue(state.serviceRunning)
        assertTrue(state.tunnelConnected)
        assertTrue(state.networkAvailable)
        assertEquals(true, state.serverHealthy)
        assertEquals(42L, state.healthLatencyMs)
        assertTrue(state.shizukuReady)
        assertFalse(state.needsShizukuPermission)
        assertEquals("All systems operational", state.statusMessage)
        assertNull(state.lastError)
        assertEquals(2, state.activeSessionsCount)
    }

    @Test
    fun `permission required surfaces shell error and flag`() {
        val state = aggregateDashboardScreenState(
            proxyServiceState = ProxyServiceState.Stopped,
            cellularConnectivityState = CellularConnectivityState.Connected,
            tunnelState = TunnelState.Disconnected,
            upstreamHealthState = UpstreamHealthState.Unknown,
            publicIp = PublicIpInfo.Unknown,
            ipRotationState = IpRotationState.Idle,
            activeSessionsCount = 0,
            activeConnectsCount = 0,
            failedConnectsCount = 0,
            sessionEndsSinceRotation = 0,
            shellBridgeState = ShellBridgeState.PermissionRequired,
        )

        assertTrue(state.needsShizukuPermission)
        assertFalse(state.shizukuReady)
        assertEquals(com.proxari.android.domain.model.ProxyErrorCategory.SHELL, state.lastError?.category)
    }
}
