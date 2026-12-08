package com.proxari.android.domain.model

/**
 * Privileged shell bridge (e.g. Shizuku user service) connection status.
 */
sealed class ShellBridgeState {
    data object Disconnected : ShellBridgeState()
    data object Connected : ShellBridgeState()
    data object PermissionRequired : ShellBridgeState()
    data object ProviderNotRunning : ShellBridgeState()
    data class Error(val message: String) : ShellBridgeState()
}
