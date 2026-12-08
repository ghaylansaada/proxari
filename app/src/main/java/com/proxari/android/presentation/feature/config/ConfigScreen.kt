package com.proxari.android.presentation.feature.config

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.proxari.android.domain.model.AppConfig
import com.proxari.android.presentation.theme.SunRiseStyle
import kotlinx.coroutines.delay

/**
 * Settings tab: shows a lazily built form from [buildConfigItems] and defers heavy layout briefly after navigation.
 *
 * @param vm Owns the editable [AppConfig] [ConfigViewModel.draft].
 * @param modifier Outer [Modifier] from the activity scaffold.
 */
@Composable
fun ConfigScreen(vm: ConfigViewModel, modifier: Modifier = Modifier) {
    val config by vm.draft.collectAsState()

    var isTransitionFinished by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(500)
        isTransitionFinished = true
    }

    ConfigScreenContent(
        modifier = modifier,
        config = config,
        isReady = isTransitionFinished,
        onUpdate = vm::update,
        onReset = vm::reset,
        onSave = vm::save,
    )
}

/**
 * Scrollable form sections, optional [FieldHelpDialog], and reset/save actions.
 *
 * @param config Current draft values.
 * @param isReady When false, shows a loading line until transition animation settles.
 * @param onUpdate Full config replacement after a field edit.
 * @param onReset Reload draft from persistence.
 * @param onSave Persist draft.
 */
@Composable
private fun ConfigScreenContent(
	modifier: Modifier = Modifier,
	config: AppConfig,
	isReady: Boolean,
	onUpdate: (AppConfig) -> Unit,
	onReset: () -> Unit,
	onSave: () -> Unit,
) {
    var activeHelp by remember { mutableStateOf<FieldHelp?>(null) }

    // Rebuild items whenever `config` changes so field values stay in sync with the ViewModel draft.
    // Do NOT wrap in `remember { }` without `config` as a key — that freezes initial values and
    // breaks TextField editing (cursor moves but text snaps back).
    val allItems = buildConfigItems(config, onUpdate)

    val formScroll = rememberScrollState()
    
    FieldHelpDialog(help = activeHelp, onDismiss = { activeHelp = null })
    
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(formScroll)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (!isReady) {
            Text("Loading configuration...")
            return@Column
        }

        allItems.forEachIndexed { index, item ->
            key(index) {
                when (item) {
                    is ConfigItem.Header -> SectionHeader(title = item.title, isFirst = item.isFirst)
                    is ConfigItem.Field -> ConfigField(
                        help = item.help,
                        value = item.value,
                        keyboardType = item.keyboardType,
                        singleLine = item.singleLine,
                        minLines = item.minLines,
                        onHelpClick = { activeHelp = it },
                        onValueChange = item.onValueChange,
                    )
                }
            }
        }
        
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onReset,
                modifier = Modifier.weight(1f),
                colors = SunRiseStyle.outlinedButtonColors(),
            ) { Text("Reset") }
            Button(
                onClick = onSave,
                modifier = Modifier.weight(1f),
                colors = SunRiseStyle.primaryButtonColors(),
            ) { Text("Save & Apply") }
        }
    }
}

/**
 * Materializes the full settings schema as alternating [ConfigItem.Header] and [ConfigItem.Field] rows.
 *
 * Rebuilt on every [config] change so numeric coercions and text stay aligned with the ViewModel.
 */
private fun buildConfigItems(
	config: AppConfig,
	onUpdate: (AppConfig) -> Unit,
) : List<ConfigItem> {

    return buildList {

        // ── 1. SSH target (public proxy port is under Tunnel & proxy ports) ─────────────────────
        ConfigItem.Header(title = "VPS — SSH access", isFirst = true).apply { add(this@apply) }

        ConfigItem.Field(help = FieldHelps.vpsHost, value = config.vpsSshHost) {
            onUpdate(config.copy(vpsSshHost = it))
        }.apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.vpsSshPort,
            value = config.vpsSshPort.toString(),
            keyboardType = KeyboardType.Number,
        ) {
            onUpdate(config.copy(vpsSshPort = it.toIntOrNull() ?: config.vpsSshPort))
        }.apply { add(this@apply) }

        ConfigItem.Field(help = FieldHelps.vpsUser, value = config.vpsSshUser) {
            onUpdate(config.copy(vpsSshUser = it))
        }.apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.vpsPrivateKeyPem,
            value = config.vpsSshPrivateKeyPem,
            singleLine = false,
            minLines = 4,
        ) {
            onUpdate(config.copy(vpsSshPrivateKeyPem = it))
        }.apply { add(this@apply) }

        // ── 2. Where clients connect + where the phone listens (one story) ─────────────────────
        ConfigItem.Header(title = "Tunnel & proxy ports").apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.vpsTunnelPort,
            value = config.vpsTunnelRemotePort.toString(),
            keyboardType = KeyboardType.Number,
        ) {
            onUpdate(config.copy(vpsTunnelRemotePort = it.toIntOrNull() ?: config.vpsTunnelRemotePort))
        }.apply { add(this@apply) }

        ConfigItem.Field(help = FieldHelps.localBindHost, value = config.tunnelLocalProxyHost) {
            onUpdate(config.copy(tunnelLocalProxyHost = it))
        }.apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.localBindPort,
            value = config.tunnelLocalProxyPort.toString(),
            keyboardType = KeyboardType.Number,
        ) {
            onUpdate(config.copy(tunnelLocalProxyPort = it.toIntOrNull() ?: config.tunnelLocalProxyPort))
        }.apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.localSocketBacklog,
            value = config.proxyBindBacklog.toString(),
            keyboardType = KeyboardType.Number,
        ) {
            onUpdate(config.copy(proxyBindBacklog = it.toIntOrNull() ?: config.proxyBindBacklog))
        }.apply { add(this@apply) }

        // ── 3. Keep SSH session alive / reconnect ───────────────────────────────────────────────
        ConfigItem.Header(title = "SSH tunnel stability").apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.sshConnectTimeoutSec,
            value = secString(config.tunnelSshConnectTimeoutMs),
            keyboardType = KeyboardType.Number,
        ) {
            val sec = it.toIntOrNull()?.coerceAtLeast(1) ?: (config.tunnelSshConnectTimeoutMs / 1000)
            onUpdate(config.copy(tunnelSshConnectTimeoutMs = sec * 1000))
        }.apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.sshAppKeepAliveSec,
            value = secString(config.tunnelKeepAliveIntervalMs),
            keyboardType = KeyboardType.Number,
        ) {
            val sec = it.toLongOrNull()?.coerceAtLeast(1L) ?: (config.tunnelKeepAliveIntervalMs / 1000)
            onUpdate(config.copy(tunnelKeepAliveIntervalMs = sec * 1000))
        }.apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.sshReconnectBaseSec,
            value = secString(config.tunnelReconnectBaseDelayMs),
            keyboardType = KeyboardType.Number,
        ) {
            val sec = it.toLongOrNull()?.coerceAtLeast(1L) ?: (config.tunnelReconnectBaseDelayMs / 1000)
            onUpdate(config.copy(tunnelReconnectBaseDelayMs = sec * 1000))
        }.apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.sshReconnectMaxSec,
            value = secString(config.tunnelMaxReconnectDelayMs),
            keyboardType = KeyboardType.Number,
        ) {
            val sec = it.toLongOrNull()?.coerceAtLeast(1L) ?: (config.tunnelMaxReconnectDelayMs / 1000)
            onUpdate(config.copy(tunnelMaxReconnectDelayMs = sec * 1000))
        }.apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.sshServerAliveIntervalSec,
            value = config.tunnelSshServerAliveIntervalSec.toString(),
            keyboardType = KeyboardType.Number,
        ) {
            val v = it.toLongOrNull()?.coerceAtLeast(1L) ?: config.tunnelSshServerAliveIntervalSec
            onUpdate(config.copy(tunnelSshServerAliveIntervalSec = v))
        }.apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.sshServerAliveCountMax,
            value = config.tunnelSshServerAliveCountMax.toString(),
            keyboardType = KeyboardType.Number,
        ) {
            onUpdate(config.copy(tunnelSshServerAliveCountMax = it.toIntOrNull()?.coerceAtLeast(1) ?: config.tunnelSshServerAliveCountMax))
        }.apply { add(this@apply) }

        // ── 4. Upstream path the proxy forwards to ───────────────────────────────────────────
        ConfigItem.Header(title = "Upstream health").apply { add(this@apply) }

        ConfigItem.Field(help = FieldHelps.healthUrl, value = config.healthCheckUrl) {
            onUpdate(config.copy(healthCheckUrl = it))
        }.apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.healthIntervalMin,
            value = config.healthCheckIntervalMinutes.toString(),
            keyboardType = KeyboardType.Number,
        ) {
            onUpdate(config.copy(healthCheckIntervalMinutes = it.toIntOrNull() ?: config.healthCheckIntervalMinutes))
        }.apply { add(this@apply) }

        // ── 5. When to attempt IP rotation (schedule + session threshold) ──────────────────────
        ConfigItem.Header(title = "Public IP rotation — triggers").apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.rotationIntervalMin,
            value = config.rotationIntervalMinutes.toString(),
            keyboardType = KeyboardType.Number,
        ) {
            onUpdate(config.copy(rotationIntervalMinutes = it.toIntOrNull()?.coerceAtLeast(1) ?: config.rotationIntervalMinutes))
        }.apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.rotationAfterSessions,
            value = config.rotationAfterSessions.toString(),
            keyboardType = KeyboardType.Number,
        ) {
            onUpdate(config.copy(rotationAfterSessions = it.toIntOrNull()?.coerceAtLeast(1) ?: config.rotationAfterSessions))
        }.apply { add(this@apply) }

        // ── 6. How rotation is performed (carrier timing + shell agent) ───────────────────────
        ConfigItem.Header(title = "Public IP rotation — carrier & shell agent").apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.carrierMaxRetries,
            value = config.ipRotationMaxRetries.toString(),
            keyboardType = KeyboardType.Number,
        ) {
            onUpdate(config.copy(ipRotationMaxRetries = it.toIntOrNull()?.coerceAtLeast(1) ?: config.ipRotationMaxRetries))
        }.apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.carrierBaseDelaySec,
            value = secString(config.ipRotationBaseDelayMs),
            keyboardType = KeyboardType.Number,
        ) {
            val sec = it.toLongOrNull()?.coerceAtLeast(1L) ?: (config.ipRotationBaseDelayMs / 1000)
            onUpdate(config.copy(ipRotationBaseDelayMs = sec * 1000))
        }.apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.carrierDelayMultiplier,
            value = config.ipRotationDelayMultiplier.toString(),
            keyboardType = KeyboardType.Decimal,
        ) {
            onUpdate(config.copy(ipRotationDelayMultiplier = it.toDoubleOrNull()?.coerceAtLeast(1.0) ?: config.ipRotationDelayMultiplier))
        }.apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.carrierMaxDelaySec,
            value = secString(config.ipRotationMaxDelayMs),
            keyboardType = KeyboardType.Number,
        ) {
            val sec = it.toLongOrNull()?.coerceAtLeast(1L) ?: (config.ipRotationMaxDelayMs / 1000)
            onUpdate(config.copy(ipRotationMaxDelayMs = sec * 1000))
        }.apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.carrierAwaitConnectivitySec,
            value = secString(config.ipRotationAwaitConnectivityTimeoutMs),
            keyboardType = KeyboardType.Number,
        ) {
            val sec = it.toLongOrNull()?.coerceAtLeast(3L) ?: (config.ipRotationAwaitConnectivityTimeoutMs / 1000)
            onUpdate(config.copy(ipRotationAwaitConnectivityTimeoutMs = sec * 1000))
        }.apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.carrierMinHoldSec,
            value = secString(config.ipRotationMinHoldDownMs),
            keyboardType = KeyboardType.Number,
        ) {
            val sec = it.toLongOrNull()?.coerceAtLeast(1L) ?: (config.ipRotationMinHoldDownMs / 1000)
            onUpdate(config.copy(ipRotationMinHoldDownMs = sec * 1000))
        }.apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.carrierPostUpStabilizeSec,
            value = secString(config.ipRotationPostUpStabilizeMs),
            keyboardType = KeyboardType.Number,
        ) {
            val sec = it.toLongOrNull()?.coerceAtLeast(0L) ?: (config.ipRotationPostUpStabilizeMs / 1000)
            onUpdate(config.copy(ipRotationPostUpStabilizeMs = sec * 1000))
        }.apply { add(this@apply) }

        ConfigItem.Field(help = FieldHelps.shellHost, value = config.shellAgentHost) {
            onUpdate(config.copy(shellAgentHost = it))
        }.apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.shellPort,
            value = config.shellAgentPort.toString(),
            keyboardType = KeyboardType.Number,
        ) {
            onUpdate(config.copy(shellAgentPort = it.toIntOrNull() ?: config.shellAgentPort))
        }.apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.shellConnectSec,
            value = secString(config.shellConnectTimeoutMs),
            keyboardType = KeyboardType.Number,
        ) {
            val sec = it.toIntOrNull()?.coerceAtLeast(1) ?: (config.shellConnectTimeoutMs / 1000)
            onUpdate(config.copy(shellConnectTimeoutMs = sec * 1000))
        }.apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.shellReadSec,
            value = secString(config.shellReadTimeoutMs),
            keyboardType = KeyboardType.Number,
        ) {
            val sec = it.toIntOrNull()?.coerceAtLeast(1) ?: (config.shellReadTimeoutMs / 1000)
            onUpdate(config.copy(shellReadTimeoutMs = sec * 1000))
        }.apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.shellMaxAttempts,
            value = config.shellMaxAttempts.toString(),
            keyboardType = KeyboardType.Number,
        ) {
            onUpdate(config.copy(shellMaxAttempts = it.toIntOrNull()?.coerceAtLeast(1) ?: config.shellMaxAttempts))
        }.apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.shellRetryDelaySec,
            value = secString(config.shellRetryDelayMs),
            keyboardType = KeyboardType.Number,
        ) {
            val sec = it.toLongOrNull()?.coerceAtLeast(0L) ?: (config.shellRetryDelayMs / 1000)
            onUpdate(config.copy(shellRetryDelayMs = sec * 1000))
        }.apply { add(this@apply) }

        // ── 7. Traffic through the proxy (client + origin timeouts) + gate ───────────────────
        ConfigItem.Header(title = "Proxy traffic — waits & timeouts").apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.requestGateWaitSec,
            value = secString(config.requestGateTimeoutMs),
            keyboardType = KeyboardType.Number,
        ) {
            val sec = it.toLongOrNull()?.coerceAtLeast(1L) ?: (config.requestGateTimeoutMs / 1000)
            onUpdate(config.copy(requestGateTimeoutMs = sec * 1000))
        }.apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.outboundConnectSec,
            value = config.proxyConnectTimeoutSec.toString(),
            keyboardType = KeyboardType.Number,
        ) {
            onUpdate(config.copy(proxyConnectTimeoutSec = it.toIntOrNull() ?: config.proxyConnectTimeoutSec))
        }.apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.outboundReadSec,
            value = config.proxyReadTimeoutSec.toString(),
            keyboardType = KeyboardType.Number,
        ) {
            onUpdate(config.copy(proxyReadTimeoutSec = it.toIntOrNull() ?: config.proxyReadTimeoutSec))
        }.apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.outboundWriteSec,
            value = config.proxyWriteTimeoutSec.toString(),
            keyboardType = KeyboardType.Number,
        ) {
            onUpdate(config.copy(proxyWriteTimeoutSec = it.toIntOrNull() ?: config.proxyWriteTimeoutSec))
        }.apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.outboundClientSocketSec,
            value = secString(config.proxyClientSocketTimeoutMs),
            keyboardType = KeyboardType.Number,
        ) {
            val sec = it.toIntOrNull()?.coerceAtLeast(1) ?: (config.proxyClientSocketTimeoutMs / 1000)
            onUpdate(config.copy(proxyClientSocketTimeoutMs = sec * 1000))
        }.apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.outboundConnectRemoteSec,
            value = secString(config.proxyRemoteConnectTimeoutMs),
            keyboardType = KeyboardType.Number,
        ) {
            val sec = it.toIntOrNull()?.coerceAtLeast(1) ?: (config.proxyRemoteConnectTimeoutMs / 1000)
            onUpdate(config.copy(proxyRemoteConnectTimeoutMs = sec * 1000))
        }.apply { add(this@apply) }

        // ── 8. Retries when a site fails ──────────────────────────────────────────────────────
        ConfigItem.Header(title = "Proxy traffic — retries to websites").apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.retryBaseSec,
            value = secString(config.retryBaseDelayMs),
            keyboardType = KeyboardType.Number,
        ) {
            val sec = it.toLongOrNull()?.coerceAtLeast(1L) ?: (config.retryBaseDelayMs / 1000)
            onUpdate(config.copy(retryBaseDelayMs = sec * 1000))
        }.apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.retryMultiplier,
            value = config.retryDelayMultiplier.toString(),
            keyboardType = KeyboardType.Decimal,
        ) {
            onUpdate(config.copy(retryDelayMultiplier = it.toDoubleOrNull()?.coerceAtLeast(1.0) ?: config.retryDelayMultiplier))
        }.apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.retryMaxDelaySec,
            value = secString(config.retryMaxDelayMs),
            keyboardType = KeyboardType.Number,
        ) {
            val sec = it.toLongOrNull()?.coerceAtLeast(1L) ?: (config.retryMaxDelayMs / 1000)
            onUpdate(config.copy(retryMaxDelayMs = sec * 1000))
        }.apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.retryMaxAttempts,
            value = config.retryMaxAttempts.toString(),
            keyboardType = KeyboardType.Number,
        ) {
            onUpdate(config.copy(retryMaxAttempts = it.toIntOrNull()?.coerceAtLeast(1) ?: config.retryMaxAttempts))
        }.apply { add(this@apply) }

        // ── 9. Session bookkeeping + log caps ─────────────────────────────────────────────────
        ConfigItem.Header(title = "Sessions & logs on this device").apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.sessionCleanupIntervalSec,
            value = secString(config.sessionCleanupIntervalMs),
            keyboardType = KeyboardType.Number,
        ) {
            val sec = it.toLongOrNull()?.coerceAtLeast(1L) ?: (config.sessionCleanupIntervalMs / 1000)
            onUpdate(config.copy(sessionCleanupIntervalMs = sec * 1000))
        }.apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.sessionStaleAfterSec,
            value = secString(config.sessionStaleAfterMs),
            keyboardType = KeyboardType.Number,
        ) {
            val sec = it.toLongOrNull()?.coerceAtLeast(1L) ?: (config.sessionStaleAfterMs / 1000)
            onUpdate(config.copy(sessionStaleAfterMs = sec * 1000))
        }.apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.logsRequestKeep,
            value = config.requestLogKeepCount.toString(),
            keyboardType = KeyboardType.Number,
        ) {
            onUpdate(config.copy(requestLogKeepCount = it.toIntOrNull()?.coerceAtLeast(10) ?: config.requestLogKeepCount))
        }.apply { add(this@apply) }

        ConfigItem.Field(
            help = FieldHelps.logsEventKeep,
            value = config.eventLogKeepCount.toString(),
            keyboardType = KeyboardType.Number,
        ) {
            onUpdate(config.copy(eventLogKeepCount = it.toIntOrNull()?.coerceAtLeast(10) ?: config.eventLogKeepCount))
        }.apply { add(this@apply) }
    }
}

/** Section title styled with [MaterialTheme.typography.titleMedium]. */
@Composable
private fun SectionHeader(title: String, isFirst: Boolean = false) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = if (isFirst) 0.dp else 20.dp, bottom = 4.dp),
    )
}

/** Scrollable [AlertDialog] showing [FieldHelp.description] for the active field. */
@Composable
private fun FieldHelpDialog(help: FieldHelp?, onDismiss: () -> Unit) {
    val scrollState = rememberScrollState()
    LaunchedEffect(help) {
        if (help != null) scrollState.scrollTo(0)
    }
    
    help ?: return
    
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = help.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState),
            ) {
                Text(
                    text = help.description,
                    fontSize = 14.sp,
                    lineHeight = 22.sp,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, colors = SunRiseStyle.textButtonColors()) { Text("OK") }
        },
    )
}

/** Converts a millisecond duration to whole seconds for numeric fields edited as seconds. */
private fun secString(ms: Long): String = (ms / 1000).toString()

/** [secString] for [Int] millisecond sources. */
private fun secString(ms: Int): String = (ms / 1000).toString()

/**
 * Single [OutlinedTextField] with trailing help icon; keeps local text state in sync with [value] via [LaunchedEffect].
 */
@Composable
private fun ConfigField(
    help: FieldHelp,
    value: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    minLines: Int = 1,
    onHelpClick: (FieldHelp) -> Unit,
    onValueChange: (String) -> Unit,
) {
    // Local text updates on the same frame as key events; ViewModel + full list rebuild can lag.
    // Sync from parent when draft changes externally (load, Reset, Save reload).
    var text by remember(help) { mutableStateOf(value) }
    LaunchedEffect(value) { text = value }

    OutlinedTextField(
        value = text,
        onValueChange = { new ->
            text = new
            onValueChange(new)
        },
        label = { Text(help.title, fontSize = 12.sp) },
        singleLine = singleLine,
        minLines = minLines,
        modifier = Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        trailingIcon = {
            IconButton(
                onClick = { onHelpClick(help) },
                modifier = Modifier.size(40.dp),
                colors = SunRiseStyle.iconButtonAccentColors(),
            ) {
                Icon(
                    imageVector = Icons.Filled.Info,
                    contentDescription = "Help: ${help.title}",
                    modifier = Modifier.size(22.dp),
                )
            }
        },
    )
}