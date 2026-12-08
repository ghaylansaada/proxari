package com.proxari.android.runtime.rotation

/**
 * Outcome of a full rotation episode (possibly multiple carrier toggles) from [IpRotationCoordinator.rotateIp].
 */
sealed class IpRotationResult {

    /**
     * Public IP changed after reconnect.
     *
     * @property newIp Address observed after rotation.
     * @property oldIp Address before this episode started.
     */
    data class Success(val newIp: String, val oldIp: String) : IpRotationResult()

    /**
     * All configured retries exhausted without observing a different address (common on sticky CGNAT).
     *
     * @property ip Last seen public IP.
     * @property attempts Number of tries that ran.
     */
    data class NoChange(val ip: String, val attempts: Int) : IpRotationResult()

    /**
     * Hard failure: further retries would not help (shell errors, connectivity never dropped, etc.).
     *
     * @property reason Operator-facing explanation.
     * @property lastIp Cached IP at failure time, if any.
     */
    data class Failure(val reason: String, val lastIp: String?) : IpRotationResult()
}