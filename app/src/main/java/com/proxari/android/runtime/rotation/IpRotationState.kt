package com.proxari.android.runtime.rotation

/**
 * UI-oriented state machine for mobile-data IP rotation driven by [IpRotationCoordinator].
 *
 * Observe [IpRotationCoordinator.ipRotationState] for live updates.
 */
sealed class IpRotationState {

    /** No rotation has completed yet, or the coordinator was just constructed. */
    object Idle : IpRotationState()

    /**
     * A rotation attempt is running; [status] is suitable for a progress line.
     *
     * @property attempt Current 1-based attempt index.
     * @property maxAttempts Total attempts planned for this rotation episode.
     * @property status Short description of the current step (for example “Disabling mobile data…”).
     */
    data class InProgress(val attempt: Int, val maxAttempts: Int, val status: String) : IpRotationState()

    /**
     * The last rotation finished; inspect [result] for success, no-change, or failure.
     *
     * @property result Terminal outcome shared by all concurrent [IpRotationCoordinator.rotateIp] callers.
     */
    data class Completed(val result: IpRotationResult) : IpRotationState()
}