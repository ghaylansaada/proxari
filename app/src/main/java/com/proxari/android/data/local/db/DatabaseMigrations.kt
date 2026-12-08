package com.proxari.android.data.local.db

import androidx.room.DeleteTable
import androidx.room.migration.AutoMigrationSpec

/**
 * Holds [AutoMigrationSpec] implementations referenced from future `Database.autoMigrations` entries.
 *
 * Currently unused with [AppDatabase] `version = 1`; kept as a placeholder for schema upgrades.
 */
object DatabaseMigrations {

    /**
     * Example auto-migration hook that drops a retired table named `test`.
     *
     * Wire this into [AppDatabase] only when a matching version bump introduces that migration path.
     */
    @DeleteTable(tableName = "test")
    class From1To2 : AutoMigrationSpec
}
