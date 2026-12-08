package com.proxari.android.data.repository

import com.proxari.android.data.local.db.AppDatabase
import com.proxari.android.data.local.entity.ConfigEntity
import com.proxari.android.data.mapper.toDomain
import com.proxari.android.data.mapper.toEntity
import com.proxari.android.domain.model.AppConfig
import com.proxari.android.domain.repository.ConfigRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Room-backed implementation of [ConfigRepository].
 */
@Singleton
class ConfigRepositoryImpl @Inject constructor(
    private val database: AppDatabase,
) : ConfigRepository {

    override val config: Flow<AppConfig> =
        database.appConfigDao.select().map { (it ?: ConfigEntity.DEFAULT).toDomain() }

    override suspend fun save(config: AppConfig) {
        database.appConfigDao.insert(config.toEntity())
    }
}
