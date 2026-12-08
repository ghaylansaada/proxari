package com.proxari.android.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.proxari.android.data.local.entity.ConfigEntity
import kotlinx.coroutines.flow.Flow

/**
 * Access to the lone `app_config` row ([ConfigEntity]).
 */
@Dao
interface AppConfigDao {

    /**
     * Replaces the entire configuration row (primary key [ConfigEntity.id]).
     *
     * @param config Snapshot produced by the settings UI / [com.proxari.android.domain.repository.ConfigRepository.save].
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(config: ConfigEntity)

    /**
     * Reactive stream of the stored settings, or `null` before the first insert.
     */
    @Query("SELECT * FROM app_config LIMIT 1")
    fun select(): Flow<ConfigEntity?>
}
