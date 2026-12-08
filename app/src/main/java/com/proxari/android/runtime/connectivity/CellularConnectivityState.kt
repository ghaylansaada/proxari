package com.proxari.android.runtime.connectivity

/**
 * Validated cellular internet reachability as distilled by [CellularConnectivityMonitor].
 *
 * Observers typically use [CellularConnectivityMonitor.stateFlow] or the companion
 * [CellularConnectivityMonitor.cellularConnectivityState].
 */
sealed class CellularConnectivityState {

    /** Network callback reports validated cellular internet. */
    object Connected : CellularConnectivityState()

    /** No suitable cellular network or validation lost. */
    object Disconnected : CellularConnectivityState()

    /**
     * Transitional or initial state before callbacks arrive.
     *
     * @property message Optional hint for UI (for example “Checking…”).
     */
    data class Unknown(val message: String = "Checking...") : CellularConnectivityState()
}