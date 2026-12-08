package com.proxari.android.data.repository

import com.proxari.android.core.ConfigManager
import com.proxari.android.data.local.db.AppDatabase
import com.proxari.android.domain.model.AppConfig
import com.proxari.android.data.local.entity.IpEntity
import com.proxari.android.data.remote.api.PublicIpApi
import com.proxari.android.domain.model.PublicIpInfo
import com.proxari.android.domain.repository.IpRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persists the latest observed public IP by delegating network I/O to [PublicIpApi].
 *
 * The request URL is the default ipify JSON endpoint from [PublicIpApi.fetchIp] (full URL configurability can be added to [ConfigEntity] later).
 */
@Singleton
class IpRepositoryImpl @Inject constructor(
    private val appDatabase: AppDatabase,
    private val publicIpApi: PublicIpApi,
    configManager: ConfigManager,
) : IpRepository {

    @Volatile
    private var appConfig: AppConfig = configManager.get()

    init {
        configManager.register { appConfig = it }
    }

    override fun observePublicIp(): Flow<PublicIpInfo> =
        appDatabase.ipDao.select()
            .map { row -> row?.toPublicIp() ?: PublicIpInfo.Unknown }
            .distinctUntilChanged()

    override suspend fun getCachedPublicIp(): PublicIpInfo = withContext(Dispatchers.IO) {
        appDatabase.ipDao.getRow()?.toPublicIp() ?: PublicIpInfo.Unknown
    }

    /**
     * Fetches from ipify, then stores [IpEntity]. If the address equals the previous row, the previous
     * [IpEntity.timestamp] is kept so “refetch same IP” does not look like a new assignment.
     */
    override suspend fun fetchCurrentIp(): Result<PublicIpInfo> = withContext(Dispatchers.IO) {
        try {
            val dto = publicIpApi.fetchIp()
            val newIp = dto.ip
            val previous = appDatabase.ipDao.getRow()
            val ts = when {
                previous == null -> System.currentTimeMillis()
                previous.ip == newIp -> previous.timestamp
                else -> System.currentTimeMillis()
            }
            val entity = IpEntity(ip = newIp, timestamp = ts)
            appDatabase.ipDao.insert(entity)
            Result.success(PublicIpInfo(address = newIp, assignedAtEpochMs = ts))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun IpEntity.toPublicIp() = PublicIpInfo(address = ip, assignedAtEpochMs = timestamp)
}
