package com.proxari.android.domain.repository

import com.proxari.android.domain.model.ShellBridgeState
import kotlinx.coroutines.flow.StateFlow

/**
 * Privileged device commands (e.g. mobile-data toggle) via a pluggable backend.
 */
interface ShellRepository {

    /** Live bridge status for UI and rotation guards. */
    val bridgeState: StateFlow<ShellBridgeState>

    /** Bind / connect the privileged backend when possible. */
    fun bind()

    /** Tear down the privileged backend connection. */
    fun unbind()

    /**
     * Turns mobile data on or off as seen by the Android connectivity stack.
     */
    suspend fun setMobileDataEnabled(enabled: Boolean): Result<Unit>
}
