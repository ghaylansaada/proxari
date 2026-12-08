package com.proxari.android.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import com.proxari.android.data.local.dao.AppConfigDao
import com.proxari.android.data.local.dao.EventDao
import com.proxari.android.data.local.dao.IpDao
import com.proxari.android.data.local.dao.RequestDao
import com.proxari.android.data.local.dao.SessionDao
import com.proxari.android.data.local.entity.ConfigEntity
import com.proxari.android.data.local.entity.EventEntity
import com.proxari.android.data.local.entity.IpEntity
import com.proxari.android.data.local.entity.RequestEntity
import com.proxari.android.data.local.entity.SessionEntity

/**
 * Single-process Room store for proxy diagnostics: tunnel requests, session control, events, settings, last IP.
 *
 * Constructed by the application DI graph (`AppModule`); do not create subclasses directly.
 *
 * **Entities:** [IpEntity], [RequestEntity], [SessionEntity], [EventEntity], [ConfigEntity].
 */
@Database(
    entities = [
        IpEntity::class,
        RequestEntity::class,
        SessionEntity::class,
        EventEntity::class,
        ConfigEntity::class,
    ],
    version = 1,
    exportSchema = false,
    autoMigrations = [],
)
abstract class AppDatabase : RoomDatabase() {
    /** CRUD + paging for proxied connection rows. */
    abstract val requestLogDao: RequestDao

    /** Session START/END rows and aggregated paging queries. */
    abstract val sessionLogDao: SessionDao

    /** Structured service/proxy/tunnel events with scope filters. */
    abstract val appEventDao: EventDao

    /** Singleton settings row. */
    abstract val appConfigDao: AppConfigDao

    /** Last fetched public IP snapshots. */
    abstract val ipDao: IpDao
}
