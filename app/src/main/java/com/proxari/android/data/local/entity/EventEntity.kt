package com.proxari.android.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.proxari.android.domain.model.EventType
import com.proxari.android.domain.model.LogScope

/**
 * Structured diagnostic emitted by the foreground service / coordinators and shown in the Events log.
 *
 * @property id Auto-increment primary key.
 * @property timestamp When the event was recorded.
 * @property type Severity/category for styling.
 * @property scope Subsystem filter ([LogScope]).
 * @property message Human-readable detail safe to show operators.
 */
@Entity(tableName = "events")
data class EventEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val type: EventType,
    val scope: LogScope,
    val message: String,
)
