package com.proxari.android.data.repository

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import com.proxari.android.core.ConfigManager
import com.proxari.android.data.local.db.AppDatabase
import com.proxari.android.data.local.entity.EventEntity
import com.proxari.android.data.mapper.toDomain
import com.proxari.android.data.mapper.toEntity
import com.proxari.android.domain.model.AppConfig
import com.proxari.android.domain.model.AppEvent
import com.proxari.android.domain.model.EventType
import com.proxari.android.domain.model.LogScope
import com.proxari.android.domain.model.RequestLog
import com.proxari.android.domain.model.SessionLog
import com.proxari.android.domain.model.SessionSummary
import com.proxari.android.domain.repository.LogRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

private const val PAGE_SIZE = 20

@Singleton
class LogRepositoryImpl @Inject constructor(
    private val database: AppDatabase,
    configManager: ConfigManager,
) : LogRepository {

    @Volatile
    private var appConfig: AppConfig = configManager.get()

    init {
        configManager.register { newConfig ->
            appConfig = newConfig
        }
    }

    override fun observeRequestLogs(): Flow<PagingData<RequestLog>> =
        Pager(
            config = PagingConfig(pageSize = PAGE_SIZE, enablePlaceholders = false),
            pagingSourceFactory = { database.requestLogDao.pagingSource() },
        ).flow.map { pagingData -> pagingData.map { it.toDomain() } }

    override fun observeSessionLogs(): Flow<PagingData<SessionSummary>> =
        Pager(
            config = PagingConfig(pageSize = PAGE_SIZE, enablePlaceholders = false),
            pagingSourceFactory = { database.sessionLogDao.pagingSessions() },
        ).flow

    override fun observeEventLogs(scope: LogScope?): Flow<PagingData<AppEvent>> =
        Pager(
            config = PagingConfig(pageSize = PAGE_SIZE, enablePlaceholders = false),
            pagingSourceFactory = {
                if (scope == null) database.appEventDao.pagingSource()
                else database.appEventDao.pagingSourceFiltered(scope)
            },
        ).flow.map { pagingData -> pagingData.map { it.toDomain() } }

    override fun observeRequestLogTotal(): Flow<Int> =
        database.requestLogDao.countAll()

    override fun observeSessionLogTotal(): Flow<Int> =
        database.sessionLogDao.countDistinctSessions()

    override fun observeEventLogTotal(scope: LogScope?): Flow<Int> =
        if (scope == null) database.appEventDao.countAllFlow()
        else database.appEventDao.countByScopeFlow(scope)

    override suspend fun insertRequestLog(entry: RequestLog) = withContext(Dispatchers.IO) {
        database.requestLogDao.insert(log = entry.toEntity())
        database.requestLogDao.pruneOldRecords(keep = appConfig.requestLogKeepCount)
    }

    override suspend fun insertSessionLog(entry: SessionLog) = withContext(Dispatchers.IO) {
        database.sessionLogDao.insert(log = entry.toEntity())
        database.sessionLogDao.pruneOldRecords(keep = appConfig.requestLogKeepCount)
    }

    override suspend fun insertAppEvent(
        scope: LogScope,
        event: EventType,
        message: String,
    ) = withContext(Dispatchers.IO) {
        val row = EventEntity(scope = scope, type = event, message = message)
        database.appEventDao.insert(event = row)
        database.appEventDao.pruneOldEvents(keep = appConfig.eventLogKeepCount)
    }
}
