package com.proxari.android.data.local.dao

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.proxari.android.data.local.entity.EventEntity
import com.proxari.android.domain.model.LogScope
import kotlinx.coroutines.flow.Flow

/**
 * Room DAO for structured [EventEntity] rows (service, tunnel, proxy, rotation, etc.).
 */
@Dao
interface EventDao {

    /**
     * @param event Row to append; [EventEntity.id] is auto-generated unless provided.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: EventEntity)

    /** All events, newest-first, for the unfiltered Events tab. */
    @Query("SELECT * FROM events ORDER BY timestamp DESC")
    fun pagingSource(): PagingSource<Int, EventEntity>

    /**
     * Filtered paging source for a single [LogScope] chip.
     *
     * @param scope Exact enum name persisted in the `scope` column.
     */
    @Query("SELECT * FROM events WHERE scope = :scope ORDER BY timestamp DESC")
    fun pagingSourceFiltered(scope: LogScope): PagingSource<Int, EventEntity>

    /**
     * Deletes all but the [keep] newest events (matches [com.proxari.android.data.local.entity.ConfigEntity.eventLogKeepCount]).
     */
    @Query("DELETE FROM events WHERE id NOT IN (SELECT id FROM events ORDER BY timestamp DESC LIMIT :keep)")
    suspend fun pruneOldEvents(keep: Int)

    /**
     * Total row count (lightweight maintenance or diagnostics).
     *
     * @return Number of rows in `events`.
     */
    @Query("SELECT COUNT(*) FROM events")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM events")
    fun countAllFlow(): Flow<Int>

    @Query("SELECT COUNT(*) FROM events WHERE scope = :scope")
    fun countByScopeFlow(scope: LogScope): Flow<Int>
}
