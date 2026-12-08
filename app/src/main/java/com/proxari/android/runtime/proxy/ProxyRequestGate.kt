package com.proxari.android.runtime.proxy

import com.proxari.android.runtime.connectivity.CellularConnectivityState
import com.proxari.android.runtime.rotation.IpRotationState
import com.proxari.android.runtime.tunnel.TunnelState
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds

/**
 * Serializes proxy work until **validated cellular**, **idle rotation**, and (optionally) **SSH tunnel**
 * preconditions are satisfied.
 *
 * [awaitOpen] suspends with polling where no dedicated await exists (rotation and tunnel). Callers
 * treat a `false` result as “service unavailable” (HTTP 503).
 */
class ProxyRequestGate(
    private val cellularConnectivity: CellularConnectivitySource,
    private val ipRotation: IpRotationStateSource,
    private val tunnel: TunnelStateSource,
) {

    /**
     * Suspends until all required conditions hold, or until [timeoutMs] passes.
     *
     * @param requireTunnel When `true`, [TunnelState.Connected] must be reached; when `false`, tunnel is ignored.
     * @param timeoutMs Upper bound in milliseconds; `0` waits without a cap.
     * @return `true` if every required condition became true; `false` if the deadline lapsed first.
     */
    suspend fun awaitOpen(requireTunnel: Boolean, timeoutMs: Long): Boolean {
        return if (timeoutMs > 0) {
            withTimeoutOrNull(timeoutMs.milliseconds) {
                waitForConditions(requireTunnel)
            } != null
        } else {
            waitForConditions(requireTunnel)
            true
        }
    }

    /**
     * Non-blocking snapshot of whether [awaitOpen] would proceed immediately.
     */
    fun isOpen(requireTunnel: Boolean): Boolean {
        val connectivityOk = cellularConnectivity.state is CellularConnectivityState.Connected
        val notRotating = ipRotation.state !is IpRotationState.InProgress
        val tunnelOk = !requireTunnel || tunnel.state.value is TunnelState.Connected
        return connectivityOk && notRotating && tunnelOk
    }

    private suspend fun waitForConditions(requireTunnel: Boolean) {
        while (true) {
            if (cellularConnectivity.state !is CellularConnectivityState.Connected) {
                cellularConnectivity.awaitConnected(timeoutMs = 0)
            }

            if (ipRotation.state is IpRotationState.InProgress) {
                delay(timeMillis = 500)
                continue
            }

            if (requireTunnel && tunnel.state.value !is TunnelState.Connected) {
                delay(500)
                continue
            }

            break
        }
    }
}
