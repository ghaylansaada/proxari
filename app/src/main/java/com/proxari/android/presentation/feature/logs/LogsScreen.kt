package com.proxari.android.presentation.feature.logs

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.PagingData
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.proxari.android.domain.model.AppEvent
import com.proxari.android.domain.model.RequestLog
import com.proxari.android.domain.model.EventType
import com.proxari.android.domain.model.LogScope
import com.proxari.android.domain.model.SessionSummary
import com.proxari.android.presentation.theme.Amber400
import com.proxari.android.presentation.theme.Blue400
import com.proxari.android.presentation.theme.Green400
import com.proxari.android.presentation.theme.Grey800
import com.proxari.android.presentation.theme.Red400
import com.proxari.android.presentation.theme.SunRiseStyle
import com.proxari.android.presentation.theme.Teal400
import kotlinx.coroutines.flow.flowOf
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val timeFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault())
private val dateTimeFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss").withZone(ZoneId.systemDefault())

/** Human-readable duration between session START and END timestamps. */
private fun formatSessionDurationMs(startTs: Long?, endTs: Long?): String {
    if (startTs == null || endTs == null) return "—"
    val d = endTs - startTs
    return if (d < 1000) "${d}ms" else "${d / 1000}s ${d % 1000}ms"
}

/** UI label and accent [Color] for a session row (pending vs completed). */
private fun sessionStateLabelAndColor(s: SessionSummary): Pair<String, Color> =
    when {
        s.endTs == null -> "Pending" to Amber400
        else -> "Completed" to Green400
    }

/**
 * Logs tab: wires three [LazyPagingItems] streams into [LogsScreenContent].
 *
 * @param vm Provides tab state, scope filter, and paging flows.
 * @param modifier Outer [Modifier].
 */
@Composable
fun LogsScreen(vm: LogsViewModel, modifier: Modifier = Modifier) {
    val tab by vm.tab.collectAsState()
    val scope         by vm.scopeFilter.collectAsState()
    val requestTotal  by vm.requestLogTotal.collectAsState()
    val sessionTotal  by vm.sessionLogTotal.collectAsState()
    val eventTotal    by vm.eventLogTotal.collectAsState()
    val requests      = vm.requests.collectAsLazyPagingItems()
    val sessions      = vm.sessions.collectAsLazyPagingItems()
    val events        = vm.events.collectAsLazyPagingItems()

    LogsScreenContent(
        modifier         = modifier,
        tab              = tab,
        scopeFilter      = scope,
        requestTotal     = requestTotal,
        sessionTotal     = sessionTotal,
        eventTotal       = eventTotal,
        requests         = requests,
        sessions         = sessions,
        events           = events,
        onTabSelected    = vm::selectTab,
        onScopeSelected  = vm::setScopeFilter)
}

/**
 * Chips for [LogTab] and optional [LogScope] filtering, plus the active [LazyColumn].
 */
@Composable
private fun LogsScreenContent(
    modifier: Modifier = Modifier,
    tab: LogTab,
    scopeFilter: LogScope?,
    requestTotal: Int,
    sessionTotal: Int,
    eventTotal: Int,
    requests: LazyPagingItems<RequestLog>,
    sessions: LazyPagingItems<SessionSummary>,
    events: LazyPagingItems<AppEvent>,
    onTabSelected: (LogTab) -> Unit,
    onScopeSelected: (LogScope?) -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 12.dp),
    ) {
        // Tab selector (Requests / Sessions / App logs)
        Row(
            modifier = Modifier.padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = tab == LogTab.REQUESTS,
                onClick  = { onTabSelected(LogTab.REQUESTS) },
                colors   = SunRiseStyle.filterChipColors(),
                label    = {
                    Text(
                        if (tab == LogTab.REQUESTS) "Requests ($requestTotal)"
                        else "Requests",
                    )
                },
            )
            FilterChip(
                selected = tab == LogTab.SESSIONS,
                onClick  = { onTabSelected(LogTab.SESSIONS) },
                colors   = SunRiseStyle.filterChipColors(),
                label    = {
                    Text(
                        if (tab == LogTab.SESSIONS) "Sessions ($sessionTotal)"
                        else "Sessions",
                    )
                },
            )
            FilterChip(
                selected = tab == LogTab.EVENTS,
                onClick  = { onTabSelected(LogTab.EVENTS) },
                colors   = SunRiseStyle.filterChipColors(),
                label    = {
                    Text(
                        if (tab == LogTab.EVENTS) "App Logs ($eventTotal)"
                        else "App Logs",
                    )
                },
            )
        }

        // Scope filter chips (only shown when Events tab is active)
        if (tab == LogTab.EVENTS) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = scopeFilter == null,
                    onClick  = { onScopeSelected(null) },
                    colors   = SunRiseStyle.filterChipColors(),
                    label    = { Text("All", fontSize = 12.sp) },
                )
                LogScope.entries.forEach { scope ->
                    FilterChip(
                        selected = scopeFilter == scope,
                        onClick  = { onScopeSelected(scope) },
                        colors   = SunRiseStyle.filterChipColors(),
                        label    = { Text(scope.label, fontSize = 12.sp) },
                    )
                }
            }
        }

        // Content
        when (tab) {
            LogTab.REQUESTS -> LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(requests.itemCount, key = requests.itemKey { it.id }) { i ->
                    requests[i]?.let { RequestItem(it) }
                }
            }
            LogTab.SESSIONS -> LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(sessions.itemCount, key = sessions.itemKey { it.sessionId }) { i ->
                    sessions[i]?.let { SessionItem(it) }
                }
            }
            LogTab.EVENTS -> LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(events.itemCount, key = events.itemKey { it.id }) { i ->
                    events[i]?.let { EventItem(it) }
                }
            }
        }
    }
}

/** Single proxied request row with method, timing, and optional error text. */
@Composable
private fun RequestItem(log: RequestLog) {
    val color = if (log.success) Green400 else Red400
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight(),
        colors = SunRiseStyle.cardElevatedColors(),
        shape  = MaterialTheme.shapes.medium,
    ) {
        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.Top) {
            Box(modifier = Modifier.width(3.dp).height(48.dp).background(color, RoundedCornerShape(2.dp)))
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(log.method, fontWeight = FontWeight.Bold, color = color, fontSize = 12.sp)
                    Text(
                        timeFmt.format(Instant.ofEpochMilli(log.timestamp)),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(log.host, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                Text(
                    "IP: ${log.ipAddress}  •  ${log.durationMs}ms",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!log.errorMessage.isNullOrBlank()) {
                    Text(
                        log.errorMessage,
                        fontSize = 11.sp,
                        color = Red400,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 14.sp,
                    )
                }
            }
        }
    }
}

/** Session aggregate with timestamps, duration, and endpoint errors if any. */
@Composable
private fun SessionItem(s: SessionSummary) {
    val (stateLabel, stateColor) = sessionStateLabelAndColor(s)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight(),
        colors = SunRiseStyle.cardElevatedColors(),
        shape  = MaterialTheme.shapes.medium,
    ) {
        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.Top) {
            Box(modifier = Modifier.width(3.dp).height(56.dp).background(stateColor, RoundedCornerShape(2.dp)))
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(stateLabel, fontWeight = FontWeight.Bold, color = stateColor, fontSize = 12.sp)
                Text(s.sessionId, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                Text(
                    "IP: ${s.ipAddress}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val start = s.startTs
                val end = s.endTs
                Text(
                    buildString {
                        append("Start: ")
                        append(if (start != null) dateTimeFmt.format(Instant.ofEpochMilli(start)) else "—")
                        append("  •  End: ")
                        append(if (end != null) dateTimeFmt.format(Instant.ofEpochMilli(end)) else "—")
                    },
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "Duration: ${formatSessionDurationMs(start, end)}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val errStart = s.errorStart?.takeIf { it.isNotBlank() }
                val errEnd = s.errorEnd?.takeIf { it.isNotBlank() }
                if (errStart != null || errEnd != null) {
                    if (errStart != null) {
                        Text(
                            "Start: $errStart",
                            fontSize = 11.sp,
                            color = Red400,
                            fontFamily = FontFamily.Monospace,
                            lineHeight = 14.sp,
                        )
                    }
                    if (errEnd != null) {
                        Text(
                            "End: $errEnd",
                            fontSize = 11.sp,
                            color = Red400,
                            fontFamily = FontFamily.Monospace,
                            lineHeight = 14.sp,
                        )
                    }
                }
            }
        }
    }
}

/** Diagnostic event with severity color, [LogScope] badge, and monospace message. */
@Composable
private fun EventItem(event: AppEvent) {
    val (color, badge) = when (event.type) {
        EventType.SUCCESS -> Green400 to "OK"
        EventType.ERROR   -> Red400   to "ERR"
        EventType.WARNING -> Amber400 to "WARN"
        EventType.INFO    -> Teal400  to "INFO"
        EventType.DEBUG   -> Grey800  to "DBG"
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight(),
        colors = SunRiseStyle.cardElevatedColors(),
        shape  = MaterialTheme.shapes.medium,
    ) {
        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.Top) {
            Box(modifier = Modifier.width(3.dp).height(40.dp).background(color, RoundedCornerShape(2.dp)))
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(badge, fontWeight = FontWeight.Bold, color = color, fontSize = 11.sp)
                        Text(
                            event.scope.label,
                            fontSize = 10.sp,
                            color = Blue400,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Text(
                        dateTimeFmt.format(Instant.ofEpochMilli(event.timestamp)),
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    event.message,
                    fontSize   = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    lineHeight = 16.sp)
            }
        }
    }
}

/** Static preview of the Events layout with sample [AppEvent] rows. */
@Preview(showBackground = true)
@Composable
private fun LogsScreenPreview() {
    val requests = flowOf(PagingData.from(listOf<RequestLog>())).collectAsLazyPagingItems()
    val sessions = flowOf(PagingData.from(listOf<SessionSummary>())).collectAsLazyPagingItems()

    val events = flowOf(PagingData.from(listOf(
        AppEvent(1, System.currentTimeMillis(), EventType.INFO, LogScope.SERVICE, "Service started"),
        AppEvent(2, System.currentTimeMillis(), EventType.ERROR, LogScope.TUNNEL, "Connection failed"),
        AppEvent(3, System.currentTimeMillis(), EventType.SUCCESS, LogScope.IP_ROTATION, "IP rotated to 1.2.3.4"),
    ))).collectAsLazyPagingItems()

    MaterialTheme {
        LogsScreenContent(
            tab             = LogTab.EVENTS,
            scopeFilter     = null,
            requestTotal    = 0,
            sessionTotal    = 0,
            eventTotal      = 3,
            requests        = requests,
            sessions        = sessions,
            events          = events,
            onTabSelected   = {},
            onScopeSelected = {})
    }
}
