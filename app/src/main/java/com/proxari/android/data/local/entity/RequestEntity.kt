package com.proxari.android.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.proxari.android.domain.repository.IpRepository

/**
 * One proxied HTTP or HTTPS tunnel transaction (not session START/END control plane — see [SessionEntity]).
 *
 * @property id Stable string id assigned by the proxy layer.
 * @property timestamp When the client connection was accepted.
 * @property method HTTP verb or `CONNECT` for TLS tunnels.
 * @property host Destination host name.
 * @property ipAddress Observed public IP on the device when the row was written (often from [IpRepository] data).
 * @property success Whether the upstream leg completed successfully.
 * @property durationMs Wall time the tunnel stayed open.
 * @property errorMessage Optional failure detail for unsuccessful rows.
 */
@Entity(tableName = "requests")
data class RequestEntity(
    @PrimaryKey
    val id: String,
    val timestamp: Long,
    val method: String = "",
    val host: String = "",
    val ipAddress: String = "",
    val success: Boolean = false,
    val durationMs: Long = 0,
    val errorMessage: String? = null,
)
