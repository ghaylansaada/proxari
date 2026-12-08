package com.proxari.android.domain.repository

import androidx.paging.PagingData
import com.proxari.android.domain.model.AppEvent
import com.proxari.android.domain.model.EventType
import com.proxari.android.domain.model.LogScope
import com.proxari.android.domain.model.RequestLog
import com.proxari.android.domain.model.SessionLog
import com.proxari.android.domain.model.SessionSummary
import kotlinx.coroutines.flow.Flow

/**
 * Append-only persistence for proxy traffic, sessions, and diagnostic events.
 */
interface LogRepository {

    fun observeRequestLogs(): Flow<PagingData<RequestLog>>

    fun observeSessionLogs(): Flow<PagingData<SessionSummary>>

    fun observeEventLogs(scope: LogScope? = null): Flow<PagingData<AppEvent>>

    fun observeRequestLogTotal(): Flow<Int>

    fun observeSessionLogTotal(): Flow<Int>

    fun observeEventLogTotal(scope: LogScope?): Flow<Int>

    suspend fun insertRequestLog(entry: RequestLog)

    suspend fun insertSessionLog(entry: SessionLog)

    suspend fun insertAppEvent(scope: LogScope, event: EventType, message: String)
}
