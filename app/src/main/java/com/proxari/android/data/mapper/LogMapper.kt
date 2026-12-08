package com.proxari.android.data.mapper

import com.proxari.android.data.local.entity.EventEntity
import com.proxari.android.data.local.entity.RequestEntity
import com.proxari.android.data.local.entity.SessionEntity
import com.proxari.android.domain.model.AppEvent
import com.proxari.android.domain.model.RequestLog
import com.proxari.android.domain.model.SessionLog

fun RequestEntity.toDomain(): RequestLog = RequestLog(
    id = id,
    timestamp = timestamp,
    method = method,
    host = host,
    ipAddress = ipAddress,
    success = success,
    durationMs = durationMs,
    errorMessage = errorMessage,
)

fun RequestLog.toEntity(): RequestEntity = RequestEntity(
    id = id,
    timestamp = timestamp,
    method = method,
    host = host,
    ipAddress = ipAddress,
    success = success,
    durationMs = durationMs,
    errorMessage = errorMessage,
)

fun SessionEntity.toDomain(): SessionLog = SessionLog(
    localId = localId,
    remoteId = remoteId,
    event = event,
    timestamp = timestamp,
    method = method,
    host = host,
    ipAddress = ipAddress,
)

fun SessionLog.toEntity(): SessionEntity = SessionEntity(
    localId = localId,
    remoteId = remoteId,
    event = event,
    timestamp = timestamp,
    method = method,
    host = host,
    ipAddress = ipAddress,
)

fun EventEntity.toDomain(): AppEvent = AppEvent(
    id = id,
    timestamp = timestamp,
    type = type,
    scope = scope,
    message = message,
)

fun AppEvent.toEntity(): EventEntity = EventEntity(
    id = id,
    timestamp = timestamp,
    type = type,
    scope = scope,
    message = message,
)
