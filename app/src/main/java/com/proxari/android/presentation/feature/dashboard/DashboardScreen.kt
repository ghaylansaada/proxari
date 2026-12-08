package com.proxari.android.presentation.feature.dashboard

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.proxari.android.presentation.theme.SunRiseStyle
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val ipAssignedAtFormatter: DateTimeFormatter =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .withZone(ZoneId.systemDefault())

private fun formatIpAssignedAt(epochMs: Long): String =
    ipAssignedAtFormatter.format(Instant.ofEpochMilli(epochMs))

@Composable
fun MainScreen(
    vm: DashboardViewModel,
    modifier: Modifier = Modifier,
    onRequestShizukuPermission: () -> Unit = {},
) {
    val aggregatedState by vm.screenState.collectAsStateWithLifecycle()
    var hasPromptedShizukuPermission by remember { mutableStateOf(false) }

    LaunchedEffect(aggregatedState.needsShizukuPermission) {
        if (!aggregatedState.needsShizukuPermission) {
            hasPromptedShizukuPermission = false
            return@LaunchedEffect
        }
        if (!hasPromptedShizukuPermission) {
            hasPromptedShizukuPermission = true
            onRequestShizukuPermission()
        }
    }

    DashboardScreenContent(
        modifier = modifier,
        state = aggregatedState,
        onStart = vm::startService,
        onStop = vm::stopService,
        onRotate = vm::rotateIp,
        onRequestShizukuPermission = onRequestShizukuPermission,
    )
}

@Composable
private fun DashboardScreenContent(
    modifier: Modifier = Modifier,
    state: DashboardUiState,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRotate: () -> Unit,
    onRequestShizukuPermission: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(scheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        StatusCard(
            state = state,
            onStart = onStart,
            onStop = onStop,
            onRequestShizukuPermission = onRequestShizukuPermission,
        )
        IpCard(state = state, onRotate = onRotate)
        StatsCard(state = state)

        val isError = state.lastError != null
        val statusLine = when {
            state.lastError != null -> state.lastError.message
            state.statusMessage.isNotBlank() -> state.statusMessage
            state.serviceRunning -> "All systems operational"
            else -> "Proxy is stopped — tap Start when you're ready."
        }
        StatusMessageCard(message = statusLine, isError = isError)
    }
}

@Composable
private fun StatusCard(
    state: DashboardUiState,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRequestShizukuPermission: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = SunRiseStyle.cardElevatedColors(),
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(13.dp),
            ) {
                StatusRow("Service", ok = state.serviceRunning, text = if (state.serviceRunning) "Running" else "Stopped")
                StatusRow("Tunnel", ok = state.tunnelConnected, text = if (state.tunnelConnected) "Connected" else "Disconnected")
                StatusRow("Network", ok = state.networkAvailable, text = if (state.networkAvailable) "Online" else "No internet")
                StatusRow(
                    label = "Upstream",
                    ok = state.serverHealthy == true,
                    text = when (state.serverHealthy) {
                        true -> "OK (${state.healthLatencyMs} ms)"
                        false -> "Unreachable"
                        null -> "Checking…"
                    },
                    dimWhenFalse = state.serverHealthy == null,
                )
                StatusRow(
                    label = "Shizuku",
                    ok = state.shizukuReady,
                    text = state.shizukuStatusText,
                )
                if (state.needsShizukuPermission) {
                    Row(
                        modifier = Modifier.padding(start = 23.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = onRequestShizukuPermission,
                            shape = MaterialTheme.shapes.small,
                        ) {
                            Text(
                                text = "Grant permission",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }

            if (state.serviceRunning) {
                Button(
                    onClick = onStop,
                    colors = SunRiseStyle.dangerButtonColors(),
                    modifier = Modifier.height(44.dp),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Text("Stop", style = MaterialTheme.typography.labelLarge)
                }
            } else {
                Button(
                    onClick = onStart,
                    colors = SunRiseStyle.primaryButtonColors(),
                    modifier = Modifier.height(44.dp),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Text("Start", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun StatusRow(
    label: String,
    ok: Boolean,
    text: String,
    dimWhenFalse: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(11.dp)
                .clip(CircleShape)
                .background(
                    when {
                        ok -> SunRiseStyle.statusOk()
                        dimWhenFalse -> scheme.outline
                        else -> SunRiseStyle.statusBad()
                    },
                ),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            lineHeight = 22.sp,
            modifier = Modifier.width(76.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            lineHeight = 22.sp,
            color = when {
                ok -> scheme.onSurface
                dimWhenFalse -> scheme.onSurfaceVariant
                else -> SunRiseStyle.statusBad()
            },
        )
    }
}

@Composable
private fun IpCard(state: DashboardUiState, onRotate: () -> Unit) {
    val info = state.publicIp
    val scheme = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = SunRiseStyle.cardElevatedColors(),
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 18.dp, vertical = 16.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = if (state.isRotatingIp) "Rotating…" else info.address,
                    style = MaterialTheme.typography.titleLarge,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    lineHeight = 28.sp,
                )
                if (!state.isRotatingIp) {
                    val caption = if (info.address != "Unknown" && info.assignedAtEpochMs != null) {
                        formatIpAssignedAt(info.assignedAtEpochMs)
                    } else {
                        "—"
                    }
                    Text(
                        text = caption,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        lineHeight = 18.sp,
                    )
                }
            }

            if (state.serviceRunning) {
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    if (state.isRotatingIp) {
                        val infiniteTransition = rememberInfiniteTransition(label = "rotation")
                        val angle by infiniteTransition.animateFloat(
                            initialValue = 0f,
                            targetValue = 360f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(1000, easing = LinearEasing),
                                repeatMode = RepeatMode.Restart,
                            ),
                            label = "rotation",
                        )
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Rotating",
                            modifier = Modifier
                                .size(24.dp)
                                .rotate(angle),
                            tint = scheme.primary,
                        )
                    } else {
                        IconButton(
                            onClick = onRotate,
                            modifier = Modifier.size(48.dp),
                            colors = SunRiseStyle.iconButtonAccentColors(),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Rotate IP",
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsCard(state: DashboardUiState) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = SunRiseStyle.cardElevatedColors(),
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatItem(
                    title = "Active sessions",
                    value = state.activeSessionsCount.toString(),
                    valueColor = SunRiseStyle.statSessions(),
                    modifier = Modifier.weight(1f),
                )
                StatItem(
                    title = "Active requests",
                    value = state.activeConnectsCount.toString(),
                    valueColor = SunRiseStyle.statConnect(),
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatItem(
                    title = "Completed sessions",
                    value = state.sessionEndsSinceRotation.toString(),
                    valueColor = SunRiseStyle.statRotation(),
                    modifier = Modifier.weight(1f),
                )
                StatItem(
                    title = "Failed requests",
                    value = state.failedConnectsCount.toString(),
                    valueColor = SunRiseStyle.statFailed(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun StatItem(
    title: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier.padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            lineHeight = 22.sp,
            color = valueColor,
        )
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            lineHeight = 13.sp,
            textAlign = TextAlign.Center,
            color = scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StatusMessageCard(
    message: String,
    isError: Boolean,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = SunRiseStyle.cardMessageColors(isError),
        shape = MaterialTheme.shapes.medium,
    ) {
        Text(
            text = message,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            style = MaterialTheme.typography.bodyMedium,
            lineHeight = 22.sp,
            color = if (isError) {
                MaterialTheme.colorScheme.onErrorContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        )
    }
}
