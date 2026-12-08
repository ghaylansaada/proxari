package com.proxari.android.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.proxari.android.domain.model.SessionEventType

/**
 * One session lifecycle marker ([SessionEventType.SESSION_START] or [SessionEventType.SESSION_END]).
 *
 * Rows sharing the same [remoteId] belong to one logical browser/session; the UI aggregates them via [com.proxari.android.data.local.dao.SessionDao.pagingSessions].
 *
 * @property localId Unique row id generated client-side.
 * @property remoteId Correlates START/END pairs from the HTTP session layer.
 * @property event Which side of the handshake this row represents.
 * @property timestamp Event time (epoch millis).
 * @property method Optional method string mirrored from the session for display.
 * @property host Optional host for display when only one side carries it.
 * @property ipAddress Optional IP snapshot at event time.
 */
@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey
    val localId: String,
    val remoteId: String,
    val event: SessionEventType,
    val timestamp: Long,
    val method: String = "",
    val host: String = "",
    val ipAddress: String = "",
)
