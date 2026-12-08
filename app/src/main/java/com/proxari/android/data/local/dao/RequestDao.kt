package com.proxari.android.data.local.dao

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.proxari.android.data.local.entity.RequestEntity
import kotlinx.coroutines.flow.Flow

/**
 * CRUD helpers for proxied HTTP / CONNECT rows ([RequestEntity]).
 */
@Dao
interface RequestDao {

    /**
     * @param log One completed (or failed) tunnel record keyed by [RequestEntity.id].
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: RequestEntity)

    /** Paging source ordered newest-first for the Requests tab. */
    @Query("SELECT * FROM requests ORDER BY timestamp DESC")
    fun pagingSource(): PagingSource<Int, RequestEntity>

    /**
     * Deletes all but the [keep] newest rows to cap SQLite growth.
     *
     * @param keep Retention count from [com.proxari.android.data.local.entity.ConfigEntity.requestLogKeepCount].
     */
    @Query("DELETE FROM requests WHERE id NOT IN (SELECT id FROM requests ORDER BY timestamp DESC LIMIT :keep)")
    suspend fun pruneOldRecords(keep: Int)

    /** Live count of stored rows (optional diagnostics). */
    @Query("SELECT COUNT(*) FROM requests")
    fun countAll(): Flow<Int>
}
