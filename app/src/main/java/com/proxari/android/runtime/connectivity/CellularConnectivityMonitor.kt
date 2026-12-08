package com.proxari.android.runtime.connectivity

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.proxari.android.runtime.ProxyRuntimeState
import com.proxari.android.runtime.proxy.CellularConnectivitySource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Tracks **validated cellular** internet using [ConnectivityManager] and exposes it as a [StateFlow].
 *
 * [startObserving] registers a [NetworkRequest] for cellular + [NetworkCapabilities.NET_CAPABILITY_VALIDATED].
 * Domain code suspends on [awaitConnected] / [awaitDisconnected] while [IpRotationCoordinator] and
 * [ProxyRequestGate] read [state] or [stateFlow].
 *
 * @param context Used only to obtain [ConnectivityManager]; prefer application context.
 * @param parentScope Launches [onStateChange] on each transition (fire-and-forget from callbacks).
 * @param runtimeState Process-wide cellular connectivity snapshot.
 * @param onStateChange Optional side effect (for example service-level reactions) when cellular state changes.
 */
class CellularConnectivityMonitor(
    private val context: Context,
    private val parentScope: CoroutineScope,
    private val runtimeState: ProxyRuntimeState,
    private val onStateChange: suspend (CellularConnectivityState) -> Unit,
) : CellularConnectivitySource {
    private val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    @Volatile
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    
    /** `true` when the current snapshot is [CellularConnectivityState.Connected]. */
    val isConnected: Boolean get() = runtimeState.cellularState.value is CellularConnectivityState.Connected

    /** Same backing store as [ProxyRuntimeState.cellularState]; convenience for per-instance injection. */
    val stateFlow: StateFlow<CellularConnectivityState> get() = runtimeState.cellularState

    /** Synchronous read of the latest [CellularConnectivityState] (non-reactive). */
    override val state: CellularConnectivityState get() = runtimeState.cellularState.value
    
    
    /**
     * Registers a [ConnectivityManager.NetworkCallback] for validated cellular networks.
     *
     * Idempotent: if already observing, returns immediately.
     */
    fun startObserving() {
        if (networkCallback != null) return
        
        // Build network request - we only care about networks with internet capability
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            .build()
        
        // Create callback for network events
        networkCallback = object : ConnectivityManager.NetworkCallback() {
            
            /**
             * Called when a network becomes available.
             * This means the device now has an internet connection.
             */
            override fun onAvailable(network: Network) {
                updateStateIfNeeded(isConnected = isConnected(network))
            }
            
            /**
             * Called when a network is lost.
             * This means the device no longer has internet (airplane mode, out of range, etc.)
             */
            override fun onLost(network: Network) {
                updateStateIfNeeded(isConnected = false)
            }
            
            /**
             * Called when network capabilities change.
             * We use this to detect if internet capability is gained/lost.
             */
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                updateStateIfNeeded(isConnected = isConnected(network))
            }
        }
        
        connectivityManager.registerNetworkCallback(request, networkCallback!!)
        
        // Check and set initial state immediately
        updateStateIfNeeded(isConnected = isConnected(connectivityManager.activeNetwork))
    }
    
    /**
     * Unregisters the callback installed by [startObserving].
     *
     * Waiting coroutines may complete with `false` if they relied on cancellation/timeouts.
     */
    fun stopObserving() {
        connectivityManager.unregisterNetworkCallback(networkCallback ?: return)
        networkCallback = null
    }
    
    /**
     * Suspends until [CellularConnectivityState.Connected] becomes true or [timeoutMs] elapses.
     *
     * @param timeoutMs Maximum wait in milliseconds; `0` means wait indefinitely.
     * @return `true` if the predicate matched; `false` on timeout or cancellation.
     */
    override suspend fun awaitConnected(timeoutMs: Long): Boolean {
        return awaitState(timeoutMs) { it is CellularConnectivityState.Connected }
    }

    /**
     * Suspends until [CellularConnectivityState.Disconnected] or timeout — used after `svc data disable`
     * to confirm the stack dropped validated internet.
     *
     * @param timeoutMs Same semantics as [awaitConnected].
     * @return `true` if disconnected in time; `false` otherwise.
     */
    suspend fun awaitDisconnected(timeoutMs: Long): Boolean {
        return awaitState(timeoutMs) { it is CellularConnectivityState.Disconnected }
    }

    /**
     * Waits for [predicate] on [ProxyRuntimeState.cellularState], optionally bounded by [timeoutMs].
     *
     * @return `false` on timeout, cancellation, or transient collector errors.
     */
    private suspend fun awaitState(
        timeoutMs : Long,
        predicate: (CellularConnectivityState) -> Boolean
    ): Boolean {
        if (predicate(runtimeState.cellularState.value)) return true
        
        return try {
            if (timeoutMs > 0) {
                // withTimeoutOrNull returns the result of the block as soon as it finishes,
                // or null if the time runs out first.
                withTimeoutOrNull(timeoutMs) {
                    runtimeState.cellularState.first(predicate)
                } != null
            } else {
                // Wait indefinitely until the condition is met
                runtimeState.cellularState.first(predicate)
                true
            }
        } catch (_: Exception) {
            // Handles cases like the coroutine being cancelled by the caller
            false
        }
    }
    
    /** `true` when [network] is cellular and passes [NetworkCapabilities.NET_CAPABILITY_VALIDATED]. */
    private fun isConnected(network: Network?): Boolean {
        network ?: return false
        val caps = connectivityManager.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                && caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
    }
    
    /** Updates [ProxyRuntimeState.cellularState] on real transitions and notifies [onStateChange]. */
    private fun updateStateIfNeeded(isConnected: Boolean) {
        val current = runtimeState.cellularState.value
        
        val next = when {
            isConnected && current !is CellularConnectivityState.Connected -> CellularConnectivityState.Connected
            !isConnected && current !is CellularConnectivityState.Disconnected -> CellularConnectivityState.Disconnected
            else -> return
        }
        runtimeState.setCellularState(next)
        
        parentScope.launch { onStateChange.invoke(runtimeState.cellularState.value) }
    }
}
