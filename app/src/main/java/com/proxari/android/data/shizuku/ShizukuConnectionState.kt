package com.proxari.android.data.shizuku

sealed class ConnectionState {
	object Disconnected : ConnectionState()
	object Connected : ConnectionState()
	object PermissionRequired : ConnectionState()
	object ShizukuNotRunning : ConnectionState()
	data class Error(val message: String) : ConnectionState()
}