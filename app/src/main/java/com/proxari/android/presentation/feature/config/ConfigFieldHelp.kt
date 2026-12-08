package com.proxari.android.presentation.feature.config

import androidx.compose.material3.OutlinedTextField

/**
 * Help shown when the user taps the info icon on a single field.
 *
 * @property title Short label, usually matches the adjacent [OutlinedTextField] label.
 * @property description Longer guidance shown when the user opens the info dialog from the settings form.
 */
data class FieldHelp(
    val title: String,
    val description: String,
)

/**
 * Predefined [FieldHelp] instances for each [ConfigItem.Field] on the settings screen (VPS, proxy, rotation, retention, …).
 */
internal object FieldHelps {

    val vpsHost = FieldHelp(
        title = "Server address",
        description = "The internet hostname or IP address of your VPS — the machine you SSH into. The phone must be able to reach this address (mobile data or Wi‑Fi). Example: proxy.example.com or 203.0.113.10.",
    )

    val vpsSshPort = FieldHelp(
        title = "SSH port",
        description = "The TCP port where SSH listens on your server. Often 22; many people use a custom port instead. This must match the port in your VPS firewall and sshd config.",
    )

    val vpsUser = FieldHelp(
        title = "SSH username",
        description = "The Linux user the app logs in as over SSH (same as ssh user@server). That account must exist on the VPS and be allowed to use port forwarding.",
    )

    val vpsPrivateKeyPem = FieldHelp(
        title = "SSH private key",
        description = "Paste the private half of your SSH key pair (OpenSSH format), including the BEGIN and END lines. The app uses it to log in — it is stored in app settings on this device. Never share this key or commit it to public repos. If someone gets it, they can log into your server as this user.",
    )

    val vpsTunnelPort = FieldHelp(
        title = "Public proxy port (on server)",
        description = "The port on your VPS that outside clients use as the HTTP proxy (e.g. in curl -x http://YOUR_SERVER:THIS_PORT). SSH forwards this port on the server to the proxy running on the phone. Open this port in your VPS firewall. Your sshd must allow remote forwarding (e.g. GatewayPorts yes).",
    )

    val localBindHost = FieldHelp(
        title = "Proxy listen address (phone)",
        description = "Which network interface on the phone the built-in HTTP proxy binds to. 127.0.0.1 = only apps on the phone can connect (normal for tunnel-only use). 0.0.0.0 = listen on all interfaces (only if you know you need LAN access; less private).",
    )

    val localBindPort = FieldHelp(
        title = "Proxy listen port (phone)",
        description = "The TCP port on the phone where the HTTP proxy listens. The SSH tunnel maps the server’s public proxy port to this port. Default is often 8888; change only if that port is already in use.",
    )

    val localSocketBacklog = FieldHelp(
        title = "Listen queue size",
        description = "How many incoming connections can wait in the OS queue before the app accepts them. Higher = more tolerance for bursts of connections. Typical users can leave the default.",
    )

    val sshConnectTimeoutSec = FieldHelp(
        title = "SSH connect timeout (sec)",
        description = "Maximum time to wait when opening the SSH connection (network + handshake) before giving up. Increase on slow networks; decrease if you want faster failure feedback.",
    )

    val sshAppKeepAliveSec = FieldHelp(
        title = "Tunnel keep-alive (sec)",
        description = "How often the app sends lightweight traffic on an idle SSH session so routers and carriers are less likely to drop the tunnel. If the tunnel dies when nothing happens for a long time, try lowering this value slightly.",
    )

    val sshReconnectBaseSec = FieldHelp(
        title = "Reconnect: first wait (sec)",
        description = "After the SSH tunnel drops, how long to wait before the first reconnect attempt. Longer waits reduce load on flaky networks; shorter waits recover faster.",
    )

    val sshReconnectMaxSec = FieldHelp(
        title = "Reconnect: max wait (sec)",
        description = "Upper cap for delay between SSH reconnect attempts. Backoff grows from the “first wait” up to this limit so the app does not wait forever between tries.",
    )

    val sshServerAliveIntervalSec = FieldHelp(
        title = "SSH ServerAlive interval (sec)",
        description = "How often the SSH protocol sends “still here?” packets to the server. Helps the server detect dead clients. Separate from the app’s tunnel keep-alive above; both can help on unstable links.",
    )

    val sshServerAliveCountMax = FieldHelp(
        title = "SSH ServerAlive max misses",
        description = "How many ServerAlive checks can fail in a row before SSH considers the session dead and closes it. Lower = fail faster; higher = more tolerant of brief packet loss.",
    )

    val healthUrl = FieldHelp(
        title = "Upstream probe URL",
        description = "HTTP(S) endpoint on the same path proxied traffic uses — typically your target server or a lightweight URL there. The app issues periodic GETs to confirm that upstream is reachable through the tunnel (not a generic “internet” test). Prefer a small, fast response.",
    )

    val healthIntervalMin = FieldHelp(
        title = "Upstream probe interval (minutes)",
        description = "How often to run the probe above. Shorter intervals surface upstream problems sooner; longer intervals reduce traffic and battery use.",
    )

    val rotationIntervalMin = FieldHelp(
        title = "Scheduled rotation interval (minutes)",
        description = "Wall-clock interval for attempting a new public IP on mobile data (requires USB shell agent on non-root devices, or root). Complements the session-based threshold below. Increase if you rarely need timed rotation.",
    )

    val rotationAfterSessions = FieldHelp(
        title = "Rotate after N completed sessions",
        description = "After this many logical sessions have ended since the last rotation, the app may trigger another rotation once no sessions are active. Sessions are defined by your session control API (/start and /end), not by raw proxy request counts. Requires the same rotation support as the schedule (shell agent or root).",
    )

    val sessionCleanupIntervalSec = FieldHelp(
        title = "Session cleanup interval (sec)",
        description = "How often the app looks for stuck logical sessions (started but never finished) to remove from counters. Affects dashboard and session stats, not your VPS.",
    )

    val sessionStaleAfterSec = FieldHelp(
        title = "Treat session as stale after (sec)",
        description = "If a session has been open longer than this, the next cleanup run drops it as abandoned. Should usually be longer than the cleanup interval so short glitches are not mistaken for stale sessions.",
    )

    val retryBaseSec = FieldHelp(
        title = "Retry: first wait (sec)",
        description = "When a proxied request to a website fails transiently, wait this long before the first retry. Works with multiplier and max delay below.",
    )

    val retryMultiplier = FieldHelp(
        title = "Retry: backoff multiplier",
        description = "Each failed attempt multiplies the wait by this number (e.g. 2.0 doubles the pause each time). Spreads out retries so you do not hammer a struggling server.",
    )

    val retryMaxDelaySec = FieldHelp(
        title = "Retry: max wait (sec)",
        description = "Longest pause between retries for one request. Stops exponential backoff from growing without limit.",
    )

    val retryMaxAttempts = FieldHelp(
        title = "Retry: max tries",
        description = "Total attempts for a single proxied request (first try + retries). After this, the error is surfaced to the client.",
    )

    val requestGateWaitSec = FieldHelp(
        title = "Tunnel ready timeout (sec)",
        description = "When a client connects to your proxy but the SSH tunnel is not ready yet, the app waits up to this many seconds. If the tunnel still is not ready after that, the client receives HTTP 503 (service unavailable). Increase this if clients often fail immediately after you tap Start.",
    )

    val carrierMaxRetries = FieldHelp(
        title = "Rotation: max carrier attempts",
        description = "One rotation can try toggling mobile data several times until ipify shows a different IP. This is how many full attempts to make before reporting failure. Higher = more patient on stubborn carriers.",
    )

    val carrierBaseDelaySec = FieldHelp(
        title = "Rotation: base delay (sec)",
        description = "Starting delay used when spacing out steps during data off/on cycles. Used with multiplier and max delay to avoid hammering the radio.",
    )

    val carrierDelayMultiplier = FieldHelp(
        title = "Rotation: delay multiplier",
        description = "Scales waits between rotation steps when the IP does not change. Larger = longer pauses between tries.",
    )

    val carrierMaxDelaySec = FieldHelp(
        title = "Rotation: max single wait (sec)",
        description = "Longest one-off wait during a rotation attempt (backoff cap).",
    )

    val carrierAwaitConnectivitySec = FieldHelp(
        title = "Rotation: wait for offline/online (sec)",
        description = "After turning mobile data off or on, how long to wait for Android to report disconnected or connected before treating the step as failed. Too low = false failures; too high = slow rotations.",
    )

    val carrierMinHoldSec = FieldHelp(
        title = "Rotation: min data-off time (sec)",
        description = "Minimum time to keep mobile data off so the carrier can release the old address. Many networks (CGNAT) need several seconds; too short and the new IP may match the old one.",
    )

    val carrierPostUpStabilizeSec = FieldHelp(
        title = "Rotation: settle after data on (sec)",
        description = "After data is back on, extra pause before asking ipify for the IP so routing/DNS are stable. Reduces false “same IP” reads right after reconnect.",
    )

    val outboundConnectSec = FieldHelp(
        title = "To website: connect timeout (sec)",
        description = "When the proxy opens a TCP connection to the target site or API, how long to wait for the connection to succeed. Increase for very slow destinations.",
    )

    val outboundReadSec = FieldHelp(
        title = "To website: read timeout (sec)",
        description = "After connecting to the destination, how long to wait for response data. Increase for slow APIs or large downloads.",
    )

    val outboundWriteSec = FieldHelp(
        title = "To website: write timeout (sec)",
        description = "How long to allow when uploading the request body to the destination (POST or PUT bodies).",
    )

    val outboundClientSocketSec = FieldHelp(
        title = "From client: idle timeout (sec)",
        description = "Timeout for traffic between the user’s app (browser, curl, etc.) and this proxy, including HTTPS CONNECT tunnels. Closes idle client connections so they do not hold resources forever.",
    )

    val outboundConnectRemoteSec = FieldHelp(
        title = "HTTPS CONNECT: open tunnel (sec)",
        description = "For HTTPS, the proxy opens a raw tunnel to the target host:port. This is how long that step may take before failing.",
    )

    val shellHost = FieldHelp(
        title = "Shell agent address",
        description = "Where the ADB shell helper listens on the phone — almost always 127.0.0.1 (localhost). The helper is started with adb on your PC; Proxari talks to it to run privileged commands (for example toggling mobile data) for IP rotation.",
    )

    val shellPort = FieldHelp(
        title = "Shell agent port",
        description = "TCP port for the helper (must match the `nc -l -p PORT` command you run via adb). Default is often 5555. If you change it, update both the phone command and this field.",
    )

    val shellConnectSec = FieldHelp(
        title = "Shell: connect timeout (sec)",
        description = "How long to wait when connecting to the shell agent. If rotation says the agent is missing, confirm adb + nc loop is running — timeouts here usually mean nothing is listening.",
    )

    val shellReadSec = FieldHelp(
        title = "Shell: read timeout (sec)",
        description = "How long to wait for output after sending a command to the shell agent.",
    )

    val shellMaxAttempts = FieldHelp(
        title = "Shell: max connect attempts",
        description = "Reserved for retry logic when opening the shell agent connection. Most users can leave the default.",
    )

    val shellRetryDelaySec = FieldHelp(
        title = "Shell: retry delay (sec)",
        description = "Pause between shell connection retries when that logic is used. Most users can leave the default.",
    )

    val logsRequestKeep = FieldHelp(
        title = "Max stored proxy requests",
        description = "How many recent proxy request rows to keep in the Logs tab. Older rows are deleted to save space. Raise if you need a longer history; lower to use less storage.",
    )

    val logsEventKeep = FieldHelp(
        title = "Max stored app events",
        description = "How many diagnostic events (tunnel, rotation, network, etc.) to retain for the Logs tab. Older events are pruned.",
    )
}
