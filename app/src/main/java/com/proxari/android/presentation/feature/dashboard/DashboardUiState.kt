package com.proxari.android.presentation.feature.dashboard

import com.proxari.android.domain.model.ProxyErrorCategory
import com.proxari.android.domain.model.ProxyErrorInfo
import com.proxari.android.domain.model.PublicIpInfo
import com.proxari.android.domain.model.ShellBridgeState
import com.proxari.android.platform.service.ProxyServiceState
import com.proxari.android.runtime.connectivity.CellularConnectivityState
import com.proxari.android.runtime.health.UpstreamHealthState
import com.proxari.android.runtime.rotation.IpRotationResult
import com.proxari.android.runtime.rotation.IpRotationState
import com.proxari.android.runtime.tunnel.TunnelState

data class DashboardUiState(
    val serviceRunning: Boolean = false,
    val tunnelConnected: Boolean = false,
    val networkAvailable: Boolean = false,
    val serverHealthy: Boolean? = null,
    val healthLatencyMs: Long? = null,
    val publicIp: PublicIpInfo = PublicIpInfo.Unknown,
    val isRotatingIp: Boolean = false,
    val activeSessionsCount: Int = 0,
    val activeConnectsCount: Int = 0,
    val failedConnectsCount: Int = 0,
    val sessionEndsSinceRotation: Int = 0,
    val statusMessage: String = "",
    val lastError: ProxyErrorInfo? = null,
    val currentRequestInfo: String? = null,
    val shizukuReady: Boolean = false,
    val shizukuStatusText: String = "—",
    val needsShizukuPermission: Boolean = false,
)

internal fun aggregateDashboardScreenState(
    proxyServiceState: ProxyServiceState,
    cellularConnectivityState: CellularConnectivityState,
    tunnelState: TunnelState,
    upstreamHealthState: UpstreamHealthState,
    publicIp: PublicIpInfo,
    ipRotationState: IpRotationState,
    activeSessionsCount: Int,
    activeConnectsCount: Int,
    failedConnectsCount: Int,
    sessionEndsSinceRotation: Int,
    shellBridgeState: ShellBridgeState,
): DashboardUiState {
    val (shizukuReady, shizukuText, needsShizukuPermission) = mapShellBridgeFields(shellBridgeState)
    return DashboardUiState(
        serviceRunning = proxyServiceState is ProxyServiceState.Running,
        tunnelConnected = tunnelState is TunnelState.Connected,
        networkAvailable = cellularConnectivityState is CellularConnectivityState.Connected,
        serverHealthy = when (upstreamHealthState) {
            is UpstreamHealthState.Healthy -> true
            is UpstreamHealthState.Unhealthy -> false
            else -> null
        },
        healthLatencyMs = (upstreamHealthState as? UpstreamHealthState.Healthy)?.latencyMs ?: 0L,
        publicIp = publicIp,
        isRotatingIp = ipRotationState is IpRotationState.InProgress,
        activeSessionsCount = activeSessionsCount,
        activeConnectsCount = activeConnectsCount,
        failedConnectsCount = failedConnectsCount,
        sessionEndsSinceRotation = sessionEndsSinceRotation,
        statusMessage = buildStatusMessage(
            proxyServiceState,
            cellularConnectivityState,
            tunnelState,
            upstreamHealthState,
            ipRotationState,
            shellBridgeState,
        ),
        lastError = extractError(
            proxyServiceState,
            cellularConnectivityState,
            tunnelState,
            upstreamHealthState,
            ipRotationState,
            shellBridgeState,
        ),
        shizukuReady = shizukuReady,
        shizukuStatusText = shizukuText,
        needsShizukuPermission = needsShizukuPermission,
    )
}

private fun mapShellBridgeFields(state: ShellBridgeState): Triple<Boolean, String, Boolean> =
    when (state) {
        ShellBridgeState.Connected -> Triple(true, "Connected", false)
        ShellBridgeState.Disconnected -> Triple(false, "Disconnected", false)
        ShellBridgeState.PermissionRequired -> Triple(false, "Permission required", true)
        ShellBridgeState.ProviderNotRunning -> Triple(false, "Shizuku not running", false)
        is ShellBridgeState.Error -> Triple(false, state.message, false)
    }

private fun buildStatusMessage(
    proxyServiceState: ProxyServiceState,
    cellularConnectivityState: CellularConnectivityState,
    tunnelState: TunnelState,
    upstreamHealthState: UpstreamHealthState,
    ipRotationState: IpRotationState,
    shellBridgeState: ShellBridgeState,
): String {
    return when {
        ipRotationState is IpRotationState.InProgress ->
            "Rotating IP..."
        ipRotationState is IpRotationState.Completed &&
            ipRotationState.result is IpRotationResult.Failure ->
            "IP rotation failed: ${ipRotationState.result.reason}"
        shellBridgeState is ShellBridgeState.PermissionRequired ->
            "Shizuku permission required — tap Grant permission"
        shellBridgeState is ShellBridgeState.ProviderNotRunning ->
            "Shizuku is not running — start it to enable mobile data control"
        cellularConnectivityState is CellularConnectivityState.Disconnected ->
            "No internet connection"
        tunnelState is TunnelState.Connecting ->
            "Connecting to VPS..."
        tunnelState is TunnelState.Retrying ->
            "Tunnel reconnecting (attempt ${tunnelState.attempt})…\n${tunnelState.error}"
        tunnelState is TunnelState.WaitingForNetwork ->
            "Waiting for network…"
        tunnelState is TunnelState.Error ->
            "Tunnel error: ${tunnelState.message}"
        upstreamHealthState is UpstreamHealthState.Unhealthy ->
            "Upstream unreachable: ${upstreamHealthState.reason}"
        proxyServiceState is ProxyServiceState.Running &&
            cellularConnectivityState is CellularConnectivityState.Connected &&
            tunnelState is TunnelState.Connected &&
            upstreamHealthState is UpstreamHealthState.Healthy ->
            "All systems operational"
        else -> ""
    }
}

private fun extractError(
    proxyServiceState: ProxyServiceState,
    cellularConnectivityState: CellularConnectivityState,
    tunnelState: TunnelState,
    upstreamHealthState: UpstreamHealthState,
    ipRotationState: IpRotationState,
    shellBridgeState: ShellBridgeState,
): ProxyErrorInfo? {
    return when {
        ipRotationState is IpRotationState.Completed &&
            ipRotationState.result is IpRotationResult.Failure ->
            ProxyErrorInfo(
                message = "IP rotation failed: ${ipRotationState.result.reason}",
                category = ProxyErrorCategory.IP_ROTATION,
            )
        cellularConnectivityState is CellularConnectivityState.Disconnected ->
            ProxyErrorInfo(
                message = "No internet connection",
                category = ProxyErrorCategory.NETWORK,
            )
        tunnelState is TunnelState.Error ->
            ProxyErrorInfo(
                message = tunnelState.message,
                category = ProxyErrorCategory.TUNNEL,
            )
        upstreamHealthState is UpstreamHealthState.Unhealthy ->
            ProxyErrorInfo(
                message = "Upstream unreachable: ${upstreamHealthState.reason}",
                category = ProxyErrorCategory.SERVER_HEALTH,
            )
        shellBridgeState is ShellBridgeState.PermissionRequired ->
            ProxyErrorInfo(
                message = "Shizuku permission required for mobile data control",
                category = ProxyErrorCategory.SHELL,
            )
        shellBridgeState is ShellBridgeState.ProviderNotRunning ->
            ProxyErrorInfo(
                message = "Shizuku is not running",
                category = ProxyErrorCategory.SHELL,
            )
        shellBridgeState is ShellBridgeState.Error ->
            ProxyErrorInfo(
                message = shellBridgeState.message,
                category = ProxyErrorCategory.SHELL,
            )
        proxyServiceState is ProxyServiceState.Error ->
            ProxyErrorInfo(
                message = proxyServiceState.message,
                category = ProxyErrorCategory.GENERAL,
            )
        else -> null
    }
}
