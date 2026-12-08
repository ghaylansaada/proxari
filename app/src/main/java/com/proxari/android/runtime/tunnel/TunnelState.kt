package com.proxari.android.runtime.tunnel

import com.proxari.android.runtime.connectivity.CellularConnectivityMonitor
import com.proxari.android.runtime.proxy.ProxyRequestGate

/**
 * High-level SSH reverse-tunnel lifecycle as driven by [SshReverseTunnelManager].
 *
 * UI and [ProxyRequestGate] observe the companion [SshReverseTunnelManager.tunnelState] flow of this type.
 */
sealed class TunnelState {

    /** No session; idle or fully torn down after [SshReverseTunnelManager.stop]. */
    object Disconnected : TunnelState()

    /**
     * Outbound SSH dial or port-forward setup in progress.
     *
     * @property host VPS hostname or IP from configuration.
     * @property port SSH port on the VPS.
     * @property attempt Monotonic attempt counter for this connect episode (UI hint).
     */
    data class Connecting(
        val host: String,
        val port: Int,
        val attempt: Int = 1
    ) : TunnelState()

    /**
     * Session up and remote port forward active.
     *
     * @property remoteHost VPS identity for display.
     * @property remotePort Public listener port on the VPS forwarding to the phone.
     */
    data class Connected(
        val remoteHost: String,
        val remotePort: Int
    ) : TunnelState()

    /**
     * Last attempt failed; backing off before retry.
     *
     * @property attempt Retry index.
     * @property delayMs Sleep before the next try.
     * @property error Short failure summary for logs/UI.
     */
    data class Retrying(
        val attempt: Int,
        val delayMs: Long,
        val error: String
    ) : TunnelState()

    /** Connectivity lost; tunnel work is paused until [CellularConnectivityMonitor] shows data again. */
    object WaitingForNetwork : TunnelState()

    /** Non-recoverable configuration or handshake error (legacy path; most failures use [Retrying]). */
    data class Error(val message: String) : TunnelState()
}