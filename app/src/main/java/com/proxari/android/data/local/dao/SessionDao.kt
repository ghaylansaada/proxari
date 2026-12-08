package com.proxari.android.data.local.dao

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.proxari.android.data.local.entity.SessionEntity
import com.proxari.android.data.model.SessionSummary
import kotlinx.coroutines.flow.Flow

/**
 * Stores session control rows ([SessionEntity]) and exposes aggregated [SessionSummary] for paging.
 */
@Dao
interface SessionDao {

    /**
     * @param log A START or END marker sharing [SessionEntity.remoteId] with its logical peer.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: SessionEntity)

    /**
     * Groups raw session rows into one [SessionSummary] per [SessionEntity.remoteId], newest activity first.
     */
    @Query(
        """
        SELECT
            remoteId AS sessionId,
            MIN(CASE WHEN event = 'SESSION_START' THEN timestamp END) AS startTs,
            MAX(CASE WHEN event = 'SESSION_END' THEN timestamp END) AS endTs,
            COALESCE(
                NULLIF(MAX(CASE WHEN event = 'SESSION_END' THEN host END), ''),
                MAX(CASE WHEN event = 'SESSION_START' THEN host END),
                ''
            ) AS host,
            COALESCE(
                NULLIF(MAX(CASE WHEN event = 'SESSION_END' THEN ipAddress END), ''),
                MAX(CASE WHEN event = 'SESSION_START' THEN ipAddress END),
                ''
            ) AS ipAddress,
            NULL AS endSuccess,
            NULL AS errorStart,
            NULL AS errorEnd
        FROM sessions
        GROUP BY sessionId
        ORDER BY COALESCE(
            MAX(CASE WHEN event = 'SESSION_END' THEN timestamp END),
            MAX(CASE WHEN event = 'SESSION_START' THEN timestamp END)
        ) DESC
        """,
    )
    fun pagingSessions(): PagingSource<Int, SessionSummary>

    /**
     * Retains only the [keep] newest session rows (same budget convention as [RequestDao.pruneOldRecords]).
     */
    @Query("DELETE FROM sessions WHERE localId NOT IN (SELECT localId FROM sessions ORDER BY timestamp DESC LIMIT :keep)")
    suspend fun pruneOldRecords(keep: Int)

    /** Distinct logical sessions (matches rows returned by [pagingSessions]). */
    @Query("SELECT COUNT(DISTINCT remoteId) FROM sessions")
    fun countDistinctSessions(): Flow<Int>
}
