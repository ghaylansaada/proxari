package com.proxari.android.data.repository

import com.proxari.android.data.shizuku.ConnectionState
import com.proxari.android.data.shizuku.ShizukuProvider
import com.proxari.android.domain.model.ShellBridgeState
import com.proxari.android.domain.repository.ShellRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Shizuku-backed [ShellRepository]. Domain/runtime depend only on this interface.
 */
@Singleton
class ShellRepositoryImpl @Inject constructor(
    private val shizukuProvider: ShizukuProvider,
) : ShellRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override val bridgeState: StateFlow<ShellBridgeState> =
        shizukuProvider.connectionState
            .map { it.toDomain() }
            .stateIn(scope, SharingStarted.Eagerly, ShellBridgeState.Disconnected)

    override fun bind() = shizukuProvider.bind()

    override fun unbind() = shizukuProvider.unbind()

    override suspend fun setMobileDataEnabled(enabled: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            shizukuProvider.setMobileDataEnabled(enabled)
        }

    private fun ConnectionState.toDomain(): ShellBridgeState = when (this) {
        ConnectionState.Connected -> ShellBridgeState.Connected
        ConnectionState.Disconnected -> ShellBridgeState.Disconnected
        ConnectionState.PermissionRequired -> ShellBridgeState.PermissionRequired
        ConnectionState.ShizukuNotRunning -> ShellBridgeState.ProviderNotRunning
        is ConnectionState.Error -> ShellBridgeState.Error(message)
    }
}
