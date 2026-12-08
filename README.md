# Proxari

Proxari turns an Android phone into a remotely reachable **HTTP/HTTPS proxy** that egresses over **mobile data**. External clients connect to a port on **your VPS**; an **SSH reverse tunnel** forwards that traffic to a local proxy on the device. Optional **IP rotation** (via [Shizuku](https://shizuku.rikka.app/)) cycles cellular so the carrier can assign a new public address.

Aimed at operators who already manage SSH, firewalls, and HTTP proxies.

---

## Why

Phones sit behind carrier NAT and usually have no inbound public IP. You still want:

- Traffic that **looks like it came from the phone’s cellular path**
- A stable entry point on a **VPS you control**
- Optional **new public IPs** without rebuilding your client stack

Proxari solves that by combining a local proxy, an outbound SSH reverse tunnel, and privileged data-toggle orchestration.

---

## What it does

| Capability | Description |
|------------|-------------|
| **Local HTTP proxy** | Accepts HTTP and HTTPS `CONNECT` on the device |
| **SSH reverse tunnel** | Publishes that proxy on a VPS port |
| **Cellular gate** | Proxied work waits for validated cellular, idle rotation, and (usually) a live tunnel |
| **Upstream health** | Periodic GET to a URL you configure; dashboard shows reachability + latency |
| **IP rotation** | Toggles mobile data through Shizuku, then verifies a new public IP via ipify |
| **Session-aware rotation** | After *N* completed logical sessions (when idle), rotate automatically |
| **Logging** | Requests, sessions, and diagnostic events (Room, retention-capped) |
| **Boot start** | Foreground service can restart after reboot |

---

## How it works

```text
[Clients] ──► VPS:remotePort ── SSH reverse tunnel ──► Phone:localProxy ──► Internet (cellular)
```

1. **Foreground service** starts `LocalHttpProxyServer` on the configured local host/port.
2. **SSH client** (JSch) opens a reverse forward: VPS `vpsTunnelRemotePort` → phone `tunnelLocalProxyPort`.
3. Clients use `http://YOUR_VPS:vpsTunnelRemotePort` as an HTTP proxy; the tunnel carries bytes to the phone; outbound sockets use the phone’s stack.
4. **`ProxyRequestGate`** admits work only when:
   - Android reports **validated cellular**,
   - IP rotation is **not in progress**,
   - and the tunnel is **connected** (when required for that path).
5. **Health monitor** probes `healthCheckUrl` on an interval (path you care about—not “is Wi‑Fi up?”).
6. **Rotation** (manual, scheduled, or after *N* sessions) uses Shizuku to run privileged shell (`svc data` / airplane-mode), waits for offline → online, then compares public IPs.

```text
presentation  →  domain  ←  data / runtime / platform
```

- **presentation** — Compose UI (Home, Logs, Config) + ViewModels  
- **domain** — models, repository contracts, `ProxyController`  
- **data** — Room, Retrofit, Shizuku bridge  
- **runtime** — proxy, tunnel, rotation, health, connectivity  
- **platform** — foreground service, boot receiver  

---

## Requirements

| Need | Detail |
|------|--------|
| **Android** | API 28+ (`minSdk 28`) |
| **Mobile data** | Gate is built around **validated cellular**, not Wi‑Fi-only |
| **[Shizuku](https://shizuku.rikka.app/)** | Required for IP rotation (privileged user service) |
| **VPS with SSH** | Key auth, TCP forwarding, open SSH + public proxy ports |
| **Build machine** | Android Studio / JDK + Android SDK |

---

## Quick start

### 1. VPS (one-time)

Enable forwarding in `sshd_config` (then restart SSH):

```text
GatewayPorts yes
AllowTcpForwarding yes
```

Open firewall ports (example):

```bash
sudo ufw allow 2223/tcp   # SSH — use your real port
sudo ufw allow 9999/tcp   # public proxy — match app Config
sudo ufw reload
```

Install the phone’s **public** key in `authorized_keys`. Keep the **private** key for the app (PEM / OpenSSH).

### 2. Device

1. **Install and start Shizuku** — see [Set up Shizuku](#set-up-shizuku) below.
2. Install Proxari.
3. **Connect Proxari to Shizuku** — see [Connect Proxari to Shizuku](#connect-proxari-to-shizuku).
4. Open **Config** → set at least:
   - VPS host / SSH port / user  
   - Private key PEM  
   - Remote tunnel port + local proxy port  
   - Health-check URL (optional but recommended)  
5. Tap **Save & Apply**.
6. Ensure **mobile data** is on → **Home → Start**.

### 3. Use the proxy

Point clients at the VPS:

```bash
curl -x http://YOUR_VPS_IP:9999 https://api.ipify.org?format=json
```

**Home** shows service, tunnel, network, upstream, public IP, Shizuku, and counters.  
**Logs** shows requests / sessions / events.  
**Stop** tears down the service (notification Stop also works).

The service may **auto-start after boot**. Stop it from the app or notification if you do not want that.

---

## Set up Shizuku

Proxari uses [Shizuku](https://shizuku.rikka.app/) for **IP rotation** (privileged shell: toggle mobile data / airplane mode). The proxy and SSH tunnel can run without it; rotation cannot.

Official guide: [Shizuku user manual — Start Shizuku](https://shizuku.rikka.app/guide/setup/).

### Install

1. Install **Shizuku** from [GitHub releases](https://github.com/RikkaApps/Shizuku/releases), [Google Play](https://play.google.com/store/apps/details?id=moe.shizuku.privileged.api), or your preferred store.
2. Open Shizuku once and leave it installed. You must **start** it (steps below) before Proxari can bind.

> **GrapheneOS:** System settings → Security → **Secure app spawning** may need to be disabled for Shizuku to work.

### Start Shizuku (pick one method)

#### A. Rooted device

Open Shizuku → **Start** (root). No computer required. Prefer allowing Shizuku to run in the background / on boot if you want rotation after reboot.

#### B. Wireless debugging (Android 11+, no root, no USB after pairing)

Due to system limits, you typically must **start Shizuku again after each reboot**.

1. Enable **Developer options** (tap Build number repeatedly in About phone).
2. Enable **USB debugging** and **Wireless debugging**.
3. In Shizuku, start **pairing** (wireless debugging).
4. In system **Wireless debugging** → **Pair device with pairing code**.
5. Enter the pairing code into Shizuku’s notification / UI.
6. In Shizuku, tap **Start**. If it fails, toggle Wireless debugging off/on and retry.

**OEM tips**

- Allow Shizuku **background** / unrestricted battery (pairing often needs local network while the app is not focused).
- **Xiaomi / MIUI / POCO:** use Android-style notification shade if pairing fails; enable **USB debugging (Security settings)** if adb permissions are limited.
- **OPPO / OnePlus (ColorOS):** disable **Permission monitoring** in Developer options if needed.
- Keep Developer options and USB debugging **enabled**; do not let “security scan” tools turn them off.

#### C. USB + computer (`adb`) — Android 10 and below, or when wireless fails

Required after each reboot on non-root devices.

1. Install [SDK Platform Tools](https://developer.android.com/tools/releases/platform-tools) on a PC.
2. Enable **Developer options** → **USB debugging**; connect the phone; accept the RSA prompt (`Always allow`).
3. Confirm the device:

   ```bash
   adb devices
   # expect: <serial>    device
   ```

4. Start Shizuku (v11.2.0+):

   ```bash
   adb shell sh /sdcard/Android/data/moe.shizuku.privileged.api/start.sh
   ```

5. Confirm Shizuku shows **running** in its own UI.

On Linux/macOS or from the Platform Tools folder, use `./adb` instead of `adb` if needed.

### Keep Shizuku alive

- Allow **background activity** / disable battery optimization for Shizuku.
- Prefer USB mode **Charge only** / **No data transfer** once debugging is authorized (reduces random adb drops).
- Android 11+: enable **Disable adb authorization timeout** in Developer options when using adb-based start.
- After reboot on non-root: start Shizuku again (wireless or `adb`), then open Proxari / Start service so the bridge rebinds.

---

## Connect Proxari to Shizuku

Once Shizuku shows as **running**:

1. Install and open **Proxari**.
2. On **Home**, watch the **Shizuku** status row:
   - **Connected** — user service bound; rotation can use privileged shell.
   - **Permission required** — Proxari needs your approval (see next step).
   - **Shizuku not running** — start Shizuku first (section above).
   - **Disconnected** / error — service not bound yet; Start Proxari or fix Shizuku.
3. When permission is needed, Proxari may prompt automatically, or tap **Grant permission** on Home. Approve Proxari in the Shizuku permission dialog.
4. Tap **Home → Start**. Starting the proxy service **binds** Proxari’s Shizuku user service (`ShizukuUserService`) used for `svc data` / airplane-mode commands.
5. Confirm **Shizuku: Connected** on Home before relying on **Rotate** or scheduled/session rotation.

**What Proxari does with Shizuku**

- Asks for Shizuku runtime permission (`Shizuku.requestPermission`).
- Binds a **user service** that runs shell commands with elevated privileges Shizuku provides.
- Rotation path (simplified): data/Wi‑Fi off + airplane on → wait offline → reverse → wait online → fetch public IP (ipify) → compare.

Without a connected Shizuku bridge, **Start** still brings up the local proxy and SSH tunnel; **IP rotation** will fail until Shizuku is running and permitted.

---

## Using the app day to day

| Tab | Role |
|-----|------|
| **Home** | Start / stop / rotate; live status |
| **Logs** | Paged history (requests, sessions, events) |
| **Config** | All tunables + field help icons; Save & Apply |

### IP rotation triggers

| Trigger | Behavior |
|---------|----------|
| **Manual** | Home → rotate |
| **Scheduled** | Every `rotationIntervalMinutes` |
| **After N sessions** | When completed sessions since last rotation ≥ `rotationAfterSessions` **and** no logical session is active |

Active logical sessions **defer** rotation. On a **successful** IP change, in-memory counters reset. The tunnel is stopped around the rotation cycle, then restarted.

### Session API (for “after N sessions”)

Sessions are **not** inferred from traffic volume. Clients must hit the proxy with paths that start with `/session/`:

| Call | Meaning |
|------|---------|
| `GET /session/start?id=<id>` | Session start |
| `GET /session/end?id=<id>` | Session end (counts toward rotation) |

Many tools send an absolute-form request line through `-x`, which **won’t** match `/session/`. With curl 7.55+:

```bash
curl -x http://YOUR_VPS:9999 --request-target '/session/start?id=job-1' \
  -s -o /dev/null -w "%{http_code}\n" http://placeholder.invalid/

curl -x http://YOUR_VPS:9999 --request-target '/session/end?id=job-1' \
  -s -o /dev/null -w "%{http_code}\n" http://placeholder.invalid/
```

Sessions without `/session/end` may be purged after `sessionStaleAfterMs`; purge also advances the sessions-since-rotation counter.

---

## Build & install

```bash
git clone <your-repo-url>
cd android   # this repository root
./gradlew assembleDebug
./gradlew installDebug
```

Or open the project in **Android Studio** and Run.

Stack: Kotlin, Jetpack Compose, Hilt, Room, OkHttp, Retrofit, JSch, Shizuku, foreground service type `dataSync`.

```bash
./gradlew :app:testDebugUnitTest
```

---

## Config overview

Persisted in Room; edited on the **Config** tab. Important groups:

| Area | Examples |
|------|----------|
| **SSH / VPS** | Host, port, user, private key |
| **Tunnel & proxy** | Remote VPS listen port, local bind host/port |
| **SSH stability** | Connect timeout, reconnect backoff, keepalive |
| **Upstream health** | Probe URL, interval (minutes) |
| **Rotation triggers** | Interval minutes; rotate after *N* sessions |
| **Rotation timing** | Retries, hold-down, stabilize delays |
| **Proxy / HTTP** | Connect/read/write timeouts, gate timeout |
| **Logs** | Request / event retention counts |

Replace any sample defaults (host, key, health URL) before real use. Do **not** commit production private keys.

> **Note:** Older “shell agent” host/port fields may still appear in Config for compatibility. **Rotation today goes through Shizuku**, not the ADB/netcat loop.

---

## Permissions

Declared in the manifest:

- `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`
- `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`
- `POST_NOTIFICATIONS`
- `RECEIVE_BOOT_COMPLETED` — auto-starts the proxy service after reboot  
- Shizuku provider / queries for the Shizuku package  

---

## Limitations & ops notes

- **CGNAT:** toggling data does not guarantee a new public IP every time; retries and hold-down help but carriers win.
- **Shizuku:** rotation needs Shizuku running + granted permission; without it, proxy/tunnel still work, rotation does not.
- **Room:** destructive migration fallback is enabled — schema bumps can wipe local DB (config/logs/IP cache).
- **Public proxy:** lock down the VPS (keys, firewall allowlists, updates). An open HTTP proxy will be abused.
- Use only where you have permission to proxy and rotate traffic.

---

## Troubleshooting

| Symptom | Check |
|---------|--------|
| Clients get **503** / gate blocked | Validated cellular; tunnel connected; not mid-rotation; `requestGateTimeoutMs` |
| **Upstream** unhealthy | URL, DNS, TLS, firewall from the device path |
| Tunnel down | VPS reachability; key/user/port; `GatewayPorts`; sshd logs |
| **Shizuku not running** | Start Shizuku (root / wireless debugging / `adb`); confirm in Shizuku app |
| **Permission required** | Home → **Grant permission**; approve Proxari for Shizuku |
| Shizuku stuck **Disconnected** | Shizuku running + permission granted → **Start** Proxari to bind the user service |
| Rotation fails | Shizuku **Connected** on Home; carrier CGNAT; hold/stabilize timings |
| Sessions counter stuck | Clients must send `/session/end` (or wait for stale purge) |
| Service back after reboot | Expected — stop from Home or the notification; re-start Shizuku on non-root |

Use in-app **Logs** and Logcat (`com.proxari.android`) for detail.

---

## Repository layout

| Path | Role |
|------|------|
| `app/src/main/java/.../presentation/` | Compose UI + ViewModels |
| `.../domain/` | Models, repository interfaces, controller |
| `.../data/` | Room, network, Shizuku, repository impls |
| `.../runtime/` | Proxy, tunnel, rotation, health, connectivity |
| `.../platform/` | Foreground service, boot receiver |
| `.../di/` | Hilt modules |

---

## License and Attribution

This project is licensed under the **Apache License 2.0** — see the [LICENSE](LICENSE) file
for the full terms.

### Original Author

* **Author & Lead Architect:** [Ghaylan Saada](https://github.com/ghaylansaada)
* **Official Repository:** [github.com/ghaylansaada/proxari](https://github.com/ghaylansaada/proxari)

### Apache 2.0 Requirements

Redistribution and use are governed by Apache License 2.0. In particular, redistributions
and derivative works must preserve the required copyright and license notices, including the
[`NOTICE`](NOTICE) file where applicable (`Copyright 2026 Ghaylan Saada`), and must include
prominent notices on files you modify stating that changes were made. See [LICENSE](LICENSE)
for the complete conditions.

### Trademark

Apache 2.0 does **not** grant trademark rights. The name **Proxari**, project logos, and the
author’s name may not be used to promote or endorse derivative products without prior written
permission.