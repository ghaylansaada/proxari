package com.proxari.android.data.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.proxari.android.IUserService
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import rikka.shizuku.Shizuku
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ShizukuProvider @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private var userService: IUserService? = null

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            userService = IUserService.Stub.asInterface(binder)
            _connectionState.value = ConnectionState.Connected
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            userService = null
            _connectionState.value = ConnectionState.Disconnected
        }
    }

    private val args = Shizuku.UserServiceArgs(
        ComponentName(context.packageName, ShizukuUserService::class.java.name)
    ).processNameSuffix("privileged").debuggable(true)

    fun bind() {
        if (!Shizuku.pingBinder()) {
            _connectionState.value = ConnectionState.ShizukuNotRunning
            return
        }

        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            _connectionState.value = ConnectionState.PermissionRequired
            return
        }

        if (_connectionState.value is ConnectionState.Connected) return

        try {
            Shizuku.bindUserService(args, connection)
        } catch (e: Exception) {
            _connectionState.value = ConnectionState.Error(e.message ?: "Unknown error")
        }
    }

    fun unbind() {
        if (_connectionState.value is ConnectionState.Connected) {
            Shizuku.unbindUserService(args, connection, true)
            _connectionState.value = ConnectionState.Disconnected
        }
    }

    fun setMobileDataEnabled(enabled: Boolean): Result<Unit> {
        val command = if (enabled) {
            "cmd connectivity airplane-mode disable && svc data enable"
        } else {
            "svc data disable && svc wifi disable && cmd connectivity airplane-mode enable"
        }

        return try {
            val service = userService
                ?: return Result.failure(IllegalStateException("Shizuku user service not bound"))
            service.runShellCommand(command)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
