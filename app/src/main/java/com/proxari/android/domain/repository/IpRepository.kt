package com.proxari.android.domain.repository

import com.proxari.android.domain.model.PublicIpInfo
import kotlinx.coroutines.flow.Flow

/**
 * Abstraction for discovering the device's current public IP and retaining the last known value.
 *
 * The local row stores [PublicIpInfo.assignedAtEpochMs]; when a fetch returns the **same** address
 * as the stored row, the timestamp is **not** advanced so the UI reflects the last real change.
 */
interface IpRepository {

    /**
     * Resolves the public IP over the network, updates persistence, and returns the stored snapshot
     * (including the effective assignment time).
     */
    suspend fun fetchCurrentIp(): Result<PublicIpInfo>

    /**
     * One-shot read of the persisted row (no network).
     */
    suspend fun getCachedPublicIp(): PublicIpInfo

    /**
     * Reactive stream of the persisted public IP; emits [PublicIpInfo.Unknown] when the table is empty.
     */
    fun observePublicIp(): Flow<PublicIpInfo>
}