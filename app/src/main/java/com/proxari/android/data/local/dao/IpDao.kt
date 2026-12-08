package com.proxari.android.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.proxari.android.data.local.entity.IpEntity
import kotlinx.coroutines.flow.Flow

/**
 * Persists the most recent public IP observations ([IpEntity]).
 */
@Dao
interface IpDao {

    /**
     * Inserts or replaces the single logical row (fixed [IpEntity.id] =0 in practice).
     *
     * @param ip Address string plus capture timestamp.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(ip: IpEntity)

    /**
     * Observes the singleton cache row ([IpEntity.id] `0`).
     */
    @Query("SELECT * FROM ips WHERE id = 0 LIMIT 1")
    fun select(): Flow<IpEntity?>

    /**
     * Reads the singleton row without observing.
     */
    @Query("SELECT * FROM ips WHERE id = 0 LIMIT 1")
    suspend fun getRow(): IpEntity?
}
