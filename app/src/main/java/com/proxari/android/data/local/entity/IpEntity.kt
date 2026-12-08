package com.proxari.android.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.proxari.android.data.remote.api.PublicIpApi

/**
 * Single-row friendly cache of the last public IP returned by [PublicIpApi].
 *
 * @property id Stable primary key (typically `0`) so REPLACE inserts overwrite the same row.
 * @property ip IPv4/IPv6 string.
 * @property timestamp When this value was stored (epoch millis).
 */
@Entity(tableName = "ips")
data class IpEntity(
    @PrimaryKey
    val id: Long = 0,
    val ip: String,
    val timestamp: Long = System.currentTimeMillis(),
)
