package com.proxari.android.presentation.feature.logs

import com.proxari.android.domain.repository.LogRepository

/**
 * Which paged log stream [LogsViewModel] exposes to [LogsScreen] for the active sub-tab.
 */
enum class LogTab {
    /** Proxied HTTP/CONNECT rows from [LogRepository.requestLogs]. */
    REQUESTS,

    /** Aggregated session timelines from [LogRepository.sessionLogs]. */
    SESSIONS,

    /** App diagnostic events from [LogRepository.eventLogs] or [LogRepository.eventLogsFiltered]. */
    EVENTS,
}
