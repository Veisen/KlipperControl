# KlipperControl

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](../LICENSE)
[![Release](https://img.shields.io/badge/Release-v1.3.5-emerald.svg)](https://github.com/Veisen/KlipperControl/releases/tag/v1.3.5)

🌐 **Language:** [Čeština](../README.md) | **English** | [Deutsch](README.de.md) | [Polski](README.pl.md) | [Español](README.es.md) | [Français](README.fr.md) | [中文](README.zh.md)

Cross-platform client suite for controlling and monitoring **Klipper / Moonraker** 3D printers — with full support for multi-toolhead printers (such as **Snapmaker U1** with `AFC_lane`, `filament_detect`, `lane_data`, and RFID), remote access via **Snapmaker Cloud (AWS IoT MQTT)** and **Cloudflare Tunnel**, built-in **OrcaSlicer**, and standard single-extruder printers.

The repository includes **4 client modules + shared slicer modules** sharing the same architecture, theming, and complete JSON configuration backup format:
- **Android (`:app`)** — Jetpack Compose, Material 3, full-featured **Android Auto** app (with live WebRTC camera and LAN / CF / SM Cloud switching), Coolwalk media widget, home screen widgets, built-in OrcaSlicer (`:slicer`, `:slicer-profiles`), and background monitoring service.
- **Desktop (`:desktop`)** — native application for Windows, Linux, and macOS (Compose Desktop + WebRTC + JavaFX + system tray icon with connection indicator + Snapmaker Cloud).
- **Wear OS (`:wear`)** — smartwatch app (Wear Compose M3, Tile, Glance widget, communicating via phone DataLayer incl. SM Cloud or directly over LAN / Cloudflare).
- **Web / PWA (`:web`)** — standalone Kotlin + Ktor backend with a responsive web interface, installable PWA, headless OrcaSlicer, Snapmaker Cloud support, and built-in proxy for cameras and extended printer web UI (ideal for Docker / TrueNAS SCALE / Raspberry Pi).

---

## Table of Contents

1. [Screenshots](#screenshots)
2. [Key Features](#key-features)
3. [Android Auto (Full UI + WebRTC + Coolwalk)](#android-auto)
4. [Project Architecture](#project-architecture)
5. [Cloudflare Tunnel (CF) – Remote Access](#cloudflare-tunnel-cf--remote-access)
6. [Deploying Web UI with Docker & TrueNAS SCALE](#deploying-web-ui-with-docker--truenas-scale)
7. [Installing on Android & Android Auto](#installing-on-android--android-auto)
8. [Building from Source](#building-from-source)
9. [Automated Builds via GitHub Actions](#automated-builds-via-github-actions)
10. [License](#license)

---

## Screenshots

### Web / PWA – Printer Dashboard
Live print progress, progress bar, ETA with finish time, temperature chart, smart plug control (Shelly/MQTT) with *Auto-OFF after cooldown*, live camera feed, Live Tuning, and Quick Actions — with customizable card ordering and visibility.

![KlipperControl Web Dashboard](images/web-dashboard.png)

### Multi-toolhead Print Heads & Filaments (Snapmaker U1 & Single-Extruder)
Automatic reading of material, subtype, color, preset temperature, and RFID from slots (`print_task_config`, `AFC_lane`, `filament_detect`, `lane_data`), writing changes back via `SET_MATERIAL` / `SET_COLOR` macros, plus loading/unloading filament. Single-extruder printers store local slot presets.

![Heads and Filaments](images/web-heads.png)

### Control, Fans, Lights & Live Tuning
Homing, X/Y/Z jogging, extrude/retract, overview of all fans including automatic ones (`heater_fan`, `controller_fan`, `temperature_fan`, `RPM` readout, `AUTO` badge), light brightness control, and live print tuning (`Z-offset`, speed, flow, volumetric flow in `mm³/s`, Pressure Advance, Velocity/Accel limits, Min Cruise Ratio, and Firmware Retraction).

![Printer Control](images/web-control.png)

### File Manager, Print & Energy History, Mobile PWA & Wear OS
| File Manager (`gcodes`, `config`, `timelapse`, `logs`) | Print History & Electricity Cost |
| :---: | :---: |
| ![Files](images/web-files.png) | ![History and Energy](images/web-history.png) |

| Mobile PWA | Wear OS Widget |
| :---: | :---: |
| ![Mobile PWA](images/web-mobile.png) | ![Wear OS Widget](images/wear-widget.png) |

---

## Key Features

- **Customizable Dashboard (`Printer` tab)** — reorder cards or toggle individual cards on/off in Settings (Camera, Print Progress, Heads & Bed, Power, Temperature Chart, Live Tuning, Sensors, Quick Actions, Console). Automatically balances into 2 columns on wide screens (Landscape, Tablet, Desktop, Web, Android Auto) and persists in JSON backup.
- **Multi-Printer & Fleet View** — instant profile switching and a *Fleet* overview showing live status and smart plug state of all printers at once.
- **Low-Latency Camera & V4L2 Controls** — supports **WebRTC** (`camera-streamer`, `go2rtc` / WHEP), **MJPEG** streams with configurable FPS (`/webcam/stream.mjpg?fps=...`), **Cloudflare MJPEG & Snapshots**, encrypted **Snapmaker Cloud Snapshots** (incl. Android Auto and widgets), remote printer display (`/screen/`), and V4L2 camera settings (`/webcam/control`).
- **Live Tuning & Telemetry** — live velocity (`mm/s` + `req`), volumetric flow (`mm³/s`), `Z` height, `Z-Offset` babystepping, `Speed` (M220), `Flow` (M221), `Max Velocity / Accel / Min Cruise Ratio / Accel to Decel / SCV`, `Pressure Advance`, and `Firmware Retraction`.
- **Quick Actions & Calibration** — `Home (G28)`, `Bed Mesh`, `EDDYng Tap` (`PROBE_EDDY_NG_TAP`), `PID Tune`, `Detach Head`, `Motors OFF`, `SAVE_CONFIG`.
- **Exclude Object** — interactive 2D bed map to inspect and exclude failed objects mid-print (with responsive layout for Android Auto).
- **Smart Plug & Power Metering** — **Shelly** (local HTTP & remote CF URL) and **MQTT** (e.g., Tasmota / Zigbee2MQTT), automatic shutoff after hotend cooldown (*Auto-OFF*), monthly `kWh` & cost statistics, and power limit alerts.
- **Snapmaker Cloud (`SM Cloud` via AWS IoT MQTT)** — third connection mode alongside `LAN` and `CF` across all platforms (Android, Android Auto, Desktop, Web, and Wear OS via phone): Snapmaker account login (Global / CN), device discovery and binding, live telemetry, AES-256-CBC encrypted camera snapshots, print history, G-code upload/pull, thumbnails, Job Queue, Spoolman, DragonBreath, and Multi-ACE macros; HTTP-only features (2D toolpath preview, FW tab, log downloads) are automatically hidden and safely guarded in SM Cloud mode.
- **DragonBreath / Panda Breath** — live monitoring of chamber temperature, PTC heater, humidity, VOC, heater demand, and target temperature/filter control over LAN, CF, and Snapmaker Cloud.
- **Built-in OrcaSlicer & Multi-ACE Preflight** — *Quick* and *Full* slicer modes, 3D STL/3MF/OBJ & G-code toolpath preview, Klipper profile/toolhead sync, and automatic pre-print filament matching (Multi-ACE preflight).
- **Auto LAN ↔ Cloudflare Switching** — detects local LAN reachability automatically; uses direct WebRTC/WS at home and seamlessly falls back to HTTPS Cloudflare Tunnel with configurable MJPEG or Snapshots away from home (active `SM Cloud` profiles are never overwritten).
- **G-code Files & Thumbnails** — browse `gcodes`, `config`, `timelapse`, and `logs`, view model thumbnails, search, sort, batch delete/move, edit config files, and upload & print directly.
- **Console & Macros** — interactive G-code terminal with command history and quick macro buttons.
- **Wear OS & Home Widgets** — dedicated watch app, Tile, Glance widget, and Android home screen widgets.
- **7 Languages (+ Custom Packs), Plugins, Themes & Full Backup** — `Čeština`, `English`, `Deutsch`, `Polski`, `Español`, `Français`, `中文`, custom language packs and plugins, selectable UI themes, and complete JSON export/import across Android, Desktop, and Web (including profiles, connection mode, Snapmaker Cloud session, theme, slicer mode, dashboard cards, filaments, energy, Multi-ACE options, languages, and plugins).

---

## Android Auto

The Android app (`:app`) provides **two Android Auto modes**, working both on local **LAN** and remotely via **Cloudflare Tunnel**:

### 1. Full Car Screen App (`KlipperCarAppService` + `CarFullAppScreen`)
Using `CarAppService` (`NavigationTemplate` + `SurfaceCallback` + `VirtualDisplay`), KlipperControl renders the full responsive Compose UI directly onto the car's infotainment display without strict template restrictions:
- **Feature parity with the phone app:**
  - **Printer:** Print progress (compact card with `Pause / Resume / Cancel / Exclude / STOP`), **live WebRTC / MJPEG / CF Snapshot camera**, Temperature Chart, Heads & Bed, Power & Auto-OFF, Live Tuning, Sensors, Quick Actions.
  - **Files:** browse `gcodes` / `config` / `timelapse` / `logs`, filter, sort, preview thumbnails, and start prints with confirmation.
  - **Control, Console & Macros, Heads & Filaments, FW / Screen, History & Energy, Settings.**
- **Car & Coolwalk optimizations:**
  - Adapts dynamically to the car display width (2 balanced columns in fullscreen vs. compact layout in Coolwalk split-screen).
  - Dedicated sidebar buttons for easy scrolling (`Up / Down`) and `Back`.
  - Responsive 2D **Exclude Object** dialog (side-by-side map + object list on wide screens, compact preview on narrow split-screen).
  - Supports live WebRTC camera playback in the car and continues running reliably even when the phone screen is locked.

| Android Auto – Fullscreen Mode | Android Auto – Coolwalk Split-screen |
| :---: | :---: |
| ![Android Auto Fullscreen Mode](images/aa-fullscreen.png) | ![Android Auto Coolwalk Split-screen](images/aa-coolwalk.png) |

### 2. Coolwalk Media Widget (`KlipperCarMediaService` / `CarMediaBridge`)
Optional mode in Android Settings that turns the **Android Auto Coolwalk** media card into a live print progress widget:
- **Camera Snapshot (every 5 s):** displays the latest camera snapshot with a `%` progress and temperature badge (or a circular `%` gauge when camera snapshots are disabled).
- **Media Card Controls:** *Refresh snapshot*, *Pause / Resume*, and *Next* to switch between printers.

---

## Project Architecture

```mermaid
flowchart LR
    subgraph Clients["Client Apps"]
        APP["Android (:app)\n+ Android Auto + Widgets"]
        WEAR["Wear OS (:wear)\n+ Tile + Widget"]
        DESK["Desktop (:desktop)\nWin / Linux / macOS"]
        WEB["Web / PWA (:web)\nKtor + Vanilla JS"]
    end

    subgraph Network["Connectivity (LAN / CF / SM Cloud)"]
        LAN["Home LAN\nHTTP / WS / WebRTC"]
        CF["Cloudflare Tunnel\nHTTPS / WSS / Snapshot"]
        SMC["Snapmaker Cloud\nAWS IoT MQTT RPC"]
    end

    subgraph Printer["Printer & Peripherals"]
        MR["Moonraker :7125\n(Klipper API + Files)"]
        CAM["Camera\n(WebRTC / MJPEG / Snapshot)"]
        PWR["Shelly / MQTT\n(Smart Plug + Metering)"]
    end

    APP & DESK & WEB --> LAN & CF & SMC
    WEAR -->|"Bluetooth / DataLayer"| APP
    WEAR -->|"Direct"| LAN & CF
    LAN & CF --> MR & CAM & PWR
    SMC --> MR
```

### Directory Structure

```text
KlipperControl/
├── app/                     # Android + Android Auto + Widgets + Phone Wear sync
├── desktop/                 # Compose Desktop (Windows, Linux, macOS)
├── slicer/                  # Embedded OrcaSlicer engine, 3D preview & Klipper sync
├── slicer-profiles/         # GitHub Orca profiles & CLI integration
├── wear/                    # Wear OS app (Tile, Glance Widget, App)
├── web/                     # Web / PWA server (Ktor) + headless Orca + Dockerfile
├── docs/                    # Translated READMEs and screenshots (docs/images/)
└── .github/workflows/       # GitHub Actions (Web Docker, Desktop, Android & Wear)
```

---

## Cloudflare Tunnel (CF) – Remote Access

KlipperControl supports secure remote access outside your home network via **Cloudflare Tunnel (`cloudflared`)** without opening router ports.

### 1. Creating the Tunnel & `cloudflared` Token
1. In **Cloudflare Zero Trust**, go to **Networks → Tunnels → Create a tunnel** and select the **Cloudflared** connector.
2. Name the tunnel (e.g., `klipper-home`) and copy the generated **Tunnel Token** (or install command for Linux/Raspberry Pi/Docker):
   ```bash
   # Linux / Raspberry Pi (install as a system service)
   sudo cloudflared service install <YOUR_CLOUDFLARED_TUNNEL_TOKEN>
   ```
   ```yaml
   # Or in Docker Compose (e.g., on TrueNAS SCALE / NAS)
   services:
     cloudflared:
       image: cloudflare/cloudflared:latest
       restart: unless-stopped
       network_mode: host
       command: tunnel --no-autoupdate run --token <YOUR_CLOUDFLARED_TUNNEL_TOKEN>
   ```
3. Under **Public Hostnames**, map your public subdomains to local LAN targets:

| Service | Example Public URL | Internal LAN Target | Notes |
| :--- | :--- | :--- | :--- |
| **Moonraker + Webcam** | `https://u1.yourdomain.com` | `http://192.168.1.167:80` *(or `:7125`)* | If nginx routes `/` to UI, `/server`, `/printer`, `/websocket` to Moonraker `:7125`, and `/webcam/` to the camera, one URL handles everything including CF snapshots. |
| **Shelly Smart Plug** *(optional)* | `https://shelly-u1.yourdomain.com` | `http://192.168.1.245:80` | Allows toggling power and reading energy usage remotely. |
| **KlipperControl Web** *(optional)* | `https://klipper.yourdomain.com` | `http://127.0.0.1:8080` | Exposes the server Web UI in a browser; can be protected with **Cloudflare Access** (email/OTP login). |

> **Camera over Cloudflare tip:** WebRTC over the internet often fails behind NAT/firewalls without a TURN server, and MJPEG can saturate tunnels. In **CF** mode, KlipperControl automatically switches to **CF Snapshot** (periodic HTTPS `/webcam/?action=snapshot` polling; configurable in *Settings*, default `600 ms`).

### 2. Creating & Using a `CF / Bearer Token` (Securing the Public URL)
Never expose your Moonraker public URL (`u1.yourdomain.com`) without authentication. In **CF** mode, KlipperControl attaches **`Authorization: Bearer <token>`** to every HTTPS and WebSocket request (or **`Authorization: Basic <base64>`** if the entered value starts with `Basic `).

#### Step A: Generate a Strong Random Token
```bash
# Linux / macOS / Git Bash
openssl rand -hex 32
```
```powershell
# Windows PowerShell
-join ((1..32) | ForEach-Object { '{0:x2}' -f (Get-Random -Maximum 256) })
```

#### Step B: Enforce the Token on Cloudflare or in Nginx
- **Option 1: Cloudflare WAF Custom Rule *(no printer config changes needed)***
  1. In the Cloudflare Dashboard for your domain, go to **Security → WAF → Custom rules → Create rule**.
  2. Set the expression (*Edit expression*):
     ```text
     (http.host eq "u1.yourdomain.com" and not any(http.request.headers["authorization"][*] eq "Bearer YOUR_GENERATED_TOKEN"))
     ```
     *(If you also expose a remote Shelly URL, add `or http.host eq "shelly-u1.yourdomain.com"` accordingly.)*
  3. Set the action to **Block**.
  > **Note on Cloudflare Access for APIs:** Do not place an interactive *Cloudflare Access* login page in front of `u1.yourdomain.com` (it redirects API/WebSocket calls to an HTML login page). Use *Cloudflare Access* for the browser-based **KlipperControl Web** UI (`klipper.yourdomain.com`), and protect the printer API hostname with a **WAF Custom Rule** (`Bearer` token) or Nginx below.

- **Option 2: Validate Directly in Nginx on the Printer *(or LAN proxy)***
  ```nginx
  # Allow access only with a valid Bearer token (when routed via CF tunnel)
  if ($http_authorization != "Bearer YOUR_GENERATED_TOKEN") {
      return 401;
  }
  ```
  *(Alternatively, use standard `auth_basic` in Nginx and enter `Basic <base64(user:pass)>` in KlipperControl.)*

### 3. Printer Profile CF Settings
In **Settings** for your printer profile, configure:
1. **Host / IP** & **Port** — local LAN address (e.g., `192.168.1.167`, port `7125`).
2. **Cloudflare / Remote URL** — e.g., `https://u1.yourdomain.com`.
3. **CF / Bearer Token** *(optional)* — paste your generated token (without `Bearer `, KlipperControl adds it automatically; for Basic Auth enter `Basic <base64>`).
4. **Shelly Cloudflare URL** *(optional)* — remote smart plug URL.
5. **Auto-switch LAN / Cloudflare** — probes local `Host:Port` every 15 s and automatically switches between **`LAN`** and **`CF`** (manual toggle is also available in the top bar).

---

## Deploying Web UI with Docker & TrueNAS SCALE

The web module (`:web`) runs in a standalone container built on `eclipse-temurin:17-jre`.

### Option 1: Prebuilt Image from GitHub Container Registry (Recommended)

[web/docker-compose.yml](../web/docker-compose.yml) is ready for Docker Compose and TrueNAS SCALE (**Apps → Discover Apps → Custom App → Install via YAML**):

```yaml
services:
  klippercontrol-web:
    image: ghcr.io/<github-user>/klippercontrol-web:latest
    container_name: klippercontrol-web
    restart: unless-stopped
    network_mode: host
    environment:
      KLIPPER_WEB_PORT: "8080"
      KLIPPER_DATA_DIR: "/data"
      TZ: "Europe/Prague"
    volumes:
      - ./data:/data
```

- Access the Web UI at `http://<server-IP>:8080`.
- On TrueNAS SCALE, map the left side of `volumes` to your dataset path (e.g., `/mnt/tank/apps/klippercontrol/data:/data`).
- If your GHCR package is **Private**, log in with a Classic PAT having `read:packages`:
  ```bash
  echo "YOUR_GITHUB_TOKEN" | sudo docker login ghcr.io -u <github-user> --password-stdin
  ```

### Option 2: Local Docker Image Build

```bash
docker build -f web/Dockerfile -t klippercontrol-web:latest .
docker run -d --name klippercontrol-web --network host \
  -e KLIPPER_WEB_PORT=8080 \
  -e KLIPPER_DATA_DIR=/data \
  -v klippercontrol_data:/data \
  klippercontrol-web:latest
```

### Environment Variables (`:web`)

| Variable | Default | Description |
| :--- | :--- | :--- |
| `KLIPPER_WEB_PORT` | `8080` | HTTP port for the embedded Ktor server (can also pass `--port=8080`). |
| `KLIPPER_DATA_DIR` | OS-dependent (`/data` in Docker) | Directory storing printer profiles, filament slots, and energy history. |

---

## Installing on Android & Android Auto

### 1. Standard APK Installation
Download `app-release.apk` from GitHub Releases (or build it from source below) and install it on your phone.

### 2. Enabling Android Auto (Outside Google Play)
By default, Android Auto hides apps not installed from the Google Play Store. To show **KlipperControl** in Android Auto:
1. On your phone, open **Settings → Android Auto**.
2. Scroll to **Version** and tap it **10 times** to enable Developer Mode.
3. Open the top-right menu **⋮ → Developer settings** and enable **Unknown sources**.
4. **ADB install (recommended):** installing via ADB with the Play Store installer flag avoids unknown-source restrictions automatically:
   ```bash
   adb install -r -i com.android.vending app/build/outputs/apk/release/app-release.apk
   ```

---

## Building from Source

### Prerequisites
- **JDK 17+** (Gradle daemon toolchain is configured automatically via [gradle/gradle-daemon-jvm.properties](../gradle/gradle-daemon-jvm.properties) and `foojay-resolver-convention`).
- For Android (`:app`) and Wear OS (`:wear`): **Android SDK API 37** (`compileSdk = 37`, `minSdk = 28` for phone / `minSdk = 30` for Wear OS).
- For Web (`:web`) and Desktop (`:desktop`): JDK only (no Android SDK required).

### Build & Run Commands

#### Web Server (`:web`)
```bash
# Run directly via Gradle on port 18080
./gradlew :web:run --args="--port=18080"

# Build standalone distribution (web/build/install/web/bin/web and web/build/distributions/web.zip)
./gradlew :web:installDist :web:distZip
```

#### Desktop (`:desktop`)
```bash
# Run in dev mode
./gradlew :desktop:run

# Portable distributable bundle with bundled JRE (Windows / Linux / macOS)
./gradlew :desktop:createReleaseDistributable

# Native installers (run on the target OS)
./gradlew :desktop:packageReleaseMsi     # Windows (.msi)
./gradlew :desktop:packageReleaseExe     # Windows (.exe)
./gradlew :desktop:packageReleaseDeb     # Linux (.deb)
./gradlew :desktop:packageReleaseDmg     # macOS (.dmg)
```

#### Android (`:app`) & Wear OS (`:wear`)
```bash
# Debug APKs
./gradlew :app:assembleDebug :wear:assembleDebug

# Release APKs (signed with debug key for direct sideloading)
./gradlew :app:assembleRelease :wear:assembleRelease
```
Output APKs are placed in `app/build/outputs/apk/release/` and `wear/build/outputs/apk/release/`.

#### Build All Platforms Together
```bash
./gradlew :app:assembleRelease :desktop:createReleaseDistributable :web:installDist :web:distZip
```
*(On Windows, use `.\gradlew.bat` instead of `./gradlew`. Preconfigured Android Studio Run configurations are also included: **Desktop (Debug/Release/Build EXE)**, **Web Server (:8080)**, **Web (Build)**, and **Build All (App + Desktop + Web)**.)*

---

## Automated Builds via GitHub Actions

Three workflows are configured in [.github/workflows](../.github/workflows):

| Workflow | File | Artifacts | Trigger |
| :--- | :--- | :--- | :--- |
| **Web Docker Image (GHCR)** | [web-docker.yml](../.github/workflows/web-docker.yml) | Multi-arch Docker image (`linux/amd64`, `linux/arm64`) on `ghcr.io` | Push to `main`/`master` (`web/**`), tag `v*`, manual |
| **Desktop Release** | [desktop-release.yml](../.github/workflows/desktop-release.yml) | Windows `.zip`, Linux `.deb` + `.tar.gz`, macOS `.dmg` | Push to `main`/`master` (`desktop/**`), tag `v*`, manual |
| **Android & Wear OS Release** | [android-wear-release.yml](../.github/workflows/android-wear-release.yml) | Android `.apk` + Wear OS `.apk` | Push to `main`/`master` (`app/**`, `wear/**`), tag `v*`, manual |

### Creating a Multi-Platform Release
```bash
git tag v1.3.5
git push origin v1.3.5
```
Pushing a `v*` tag triggers all 3 workflows, publishes the tagged Docker image to `ghcr.io`, and creates a GitHub **Release** containing ready-to-download binaries for **Android, Wear OS, Windows, Linux, and macOS**.

---

## License

This project is licensed under the **GNU General Public License v3.0 (GPL-3.0)** — see the [LICENSE](../LICENSE) file for details.

> **Disclaimer:** This software is provided *"as is"*, without warranty of any kind. Controlling 3D printer heaters and motion hardware is at your own risk.
