# KlipperControl

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](../LICENSE)
[![Release](https://img.shields.io/badge/Release-v1.3.5-emerald.svg)](https://github.com/Veisen/KlipperControl/releases/tag/v1.3.5)

🌐 **Sprache:** [Čeština](../README.md) | [English](README.en.md) | **Deutsch** | [Polski](README.pl.md) | [Español](README.es.md) | [Français](README.fr.md) | [中文](README.zh.md)

Plattformübergreifende Client-Suite zur Steuerung und Überwachung von 3D-Druckern mit **Klipper / Moonraker** — mit voller Unterstützung für Mehrfach-Druckköpfe (z. B. **Snapmaker U1** mit `AFC_lane`, `filament_detect`, `lane_data` und RFID), Fernzugriff über **Snapmaker Cloud (AWS IoT MQTT)** und **Cloudflare Tunnel**, integriertem **OrcaSlicer** sowie klassischen Ein-Extruder-Druckern.

Das Repository umfasst **4 Client-Module + gemeinsame Slicer-Module**, die dieselbe Logik, Themes und dasselbe vollständige JSON-Konfigurationsformat teilen:
- **Android (`:app`)** — Jetpack Compose, Material 3, vollwertige **Android Auto**-App (inkl. WebRTC-Kamera und LAN / CF / SM Cloud-Wechsel), Coolwalk-Media-Widget, Startbildschirm-Widgets, integrierter OrcaSlicer (`:slicer`, `:slicer-profiles`) und Hintergrunddienst.
- **Desktop (`:desktop`)** — native App für Windows, Linux und macOS (Compose Desktop + WebRTC + JavaFX + Tray-Icon mit Verbindungsstatus + Snapmaker Cloud).
- **Wear OS (`:wear`)** — Smartwatch-App (Wear Compose M3, Kachel / Tile, Glance-Widget, Verbindung über Smartphone inkl. SM Cloud oder direkt per LAN / Cloudflare).
- **Web / PWA (`:web`)** — eigenständiges Kotlin + Ktor-Backend mit responsiver Weboberfläche, installierbarer PWA, Headless-OrcaSlicer, Snapmaker-Cloud-Unterstützung und integriertem Proxy für Kamera und erweitertes Drucker-Web-UI (ideal für Docker / TrueNAS SCALE / Raspberry Pi).

---

## Inhalt

1. [Oberflächenvorschau](#oberflächenvorschau)
2. [Hauptfunktionen](#hauptfunktionen)
3. [Android Auto (Vollbild-UI + WebRTC + Coolwalk)](#android-auto)
4. [Projektarchitektur](#projektarchitektur)
5. [Cloudflare Tunnel (CF) – Fernzugriff](#cloudflare-tunnel-cf--fernzugriff)
6. [Web-UI in Docker & TrueNAS SCALE bereitstellen](#web-ui-in-docker--truenas-scale-bereitstellen)
7. [Installation auf Android & Android Auto](#installation-auf-android--android-auto)
8. [Aus dem Quellcode kompilieren](#aus-dem-quellcode-kompilieren)
9. [Automatische Builds über GitHub Actions](#automatische-builds-über-github-actions)
10. [Lizenz](#lizenz)

---

## Oberflächenvorschau

### Web / PWA – Drucker-Dashboard
Live-Druckstatus, Fortschrittsbalken, ETA mit Endzeit, Temperaturdiagramm, Steuerung smarter Steckdosen (Shelly/MQTT) mit *Auto-OFF nach Abkühlung*, Live-Kamerabild, Live-Tuning und Schnellaktionen — mit anpassbarer Kartenreihenfolge und Sichtbarkeit.

![KlipperControl Web Dashboard](images/web-dashboard.png)

### Multi-Toolhead-Köpfe & Filamente (Snapmaker U1 & Ein-Extruder)
Automatisches Auslesen von Material, Subtyp, Farbe, Preset-Temperatur und RFID aus den Slots (`print_task_config`, `AFC_lane`, `filament_detect`, `lane_data`), Zurückschreiben per `SET_MATERIAL` / `SET_COLOR`, Filament laden und entladen. Bei Ein-Extruder-Druckern werden lokale Slot-Presets gespeichert.

![Druckköpfe und Filamente](images/web-heads.png)

### Steuerung, Lüfter, Beleuchtung & Live-Tuning
Homing, Achsen-Jogging (X/Y/Z), Extrude/Retract, Übersicht aller Lüfter inkl. geregelter Lüfter (`heater_fan`, `controller_fan`, `temperature_fan`, `RPM`, `AUTO`-Kennzeichnung), Lichtsteuerung und Live-Tuning (`Z-Offset`, Geschwindigkeit, Fluss, Volumenfluss in `mm³/s`, Pressure Advance, Velocity/Accel-Limits, Min Cruise Ratio, Firmware Retraction).

![Druckersteuerung](images/web-control.png)

### Dateimanager, Druck- & Energiehistorie, Mobile PWA & Wear OS
| Dateimanager (`gcodes`, `config`, `timelapse`, `logs`) | Druckhistorie & Stromkosten |
| :---: | :---: |
| ![Dateien](images/web-files.png) | ![Historie und Verbrauch](images/web-history.png) |

| Mobile PWA | Wear OS Widget |
| :---: | :---: |
| ![Mobile PWA](images/web-mobile.png) | ![Wear OS Widget](images/wear-widget.png) |

---

## Hauptfunktionen

- **Anpassbares Dashboard (`Drucker`)** — Kartenreihenfolge ändern oder einzelne Karten in den Einstellungen ein-/ausblenden (Kamera, Druckfortschritt, Druckköpfe & Bett, Strom, Temperaturverlauf, Live-Tuning, Sensoren, Schnellaktionen, Konsole). Automatische 2-Spalten-Balancierung auf breiten Bildschirmen (Landscape, Tablet, Desktop, Web, Android Auto) inkl. JSON-Backup.
- **Mehrere Drucker & Flotte** — schneller Profilwechsel und zentrale *Flotten*-Übersicht mit Live-Status aller Drucker und Steckdosen.
- **Kamera mit niedriger Latenz & V4L2-Steuerung** — **WebRTC** (`camera-streamer`, `go2rtc` / WHEP), **MJPEG** mit einstellbarer FPS (`/webcam/stream.mjpg?fps=...`), **Cloudflare MJPEG & Snapshots**, verschlüsselte **Snapmaker Cloud Snapshots** (inkl. Android Auto und Widgets), Remote-Druckerdisplay (`/screen/`) sowie V4L2-Kameraeinstellungen (`/webcam/control`).
- **Live-Tuning & Telemetrie** — Live-Geschwindigkeit (`mm/s` + `req`), Volumenfluss (`mm³/s`), `Z`-Höhe, `Z-Offset`-Babystepping, `Speed` (M220), `Flow` (M221), `Max Velocity / Accel / Min Cruise Ratio / Accel to Decel / SCV`, `Pressure Advance` und `Firmware Retraction`.
- **Schnellaktionen & Kalibrierung** — `Home (G28)`, `Bed Mesh`, `EDDYng Tap` (`PROBE_EDDY_NG_TAP`), `PID-Tuning`, `Kopf ablegen`, `Motoren aus`, `SAVE_CONFIG`.
- **Exclude Object (Objekte ausschließen)** — interaktive 2D-Druckbettkarte zum Ausschließen fehlgeschlagener Objekte während des Drucks (responsiv auch für Android Auto).
- **Smarte Steckdose & Verbrauchsmessung** — **Shelly** (lokales HTTP & CF-URL) und **MQTT** (z. B. Tasmota / Zigbee2MQTT), automatisches Abschalten nach Abkühlung (*Auto-OFF*), monatliche `kWh`- und Kostenstatistik sowie Leistungsalarme.
- **Snapmaker Cloud (`SM Cloud` über AWS IoT MQTT)** — dritter Verbindungsmodus neben `LAN` und `CF` auf allen Plattformen (Android, Android Auto, Desktop, Web sowie Wear OS über Smartphone): Snapmaker-Konto-Login (Global / CN), Geräteerkennung und -kopplung, Live-Telemetrie, AES-256-CBC-verschlüsselte Kamera-Snapshots, Druckhistorie, G-Code-Upload/-Download, Vorschaubilder, Job Queue, Spoolman, DragonBreath und Multi-ACE-Makros; reine HTTP-Funktionen (2D-Toolpath-Vorschau, FW-Tab, Log-Downloads) werden im SM-Cloud-Modus automatisch ausgeblendet und sicher geschützt.
- **DragonBreath / Panda Breath** — Live-Überwachung von Kammertemperatur, PTC-Heizung, Luftfeuchtigkeit, VOC, Heizleistung sowie Steuerung von Zieltemperatur und Filter über LAN, CF und Snapmaker Cloud.
- **Integrierter OrcaSlicer & Multi-ACE Preflight** — *Quick*- und *Full*-Slicer-Modi, 3D-STL/3MF/OBJ- und G-Code-Vorschau, Klipper-Profil-/Toolhead-Sync und automatische Filamentprüfung vor dem Druck.
- **Auto-Umschaltung LAN ↔ Cloudflare** — erkennt die lokale LAN-Erreichbarkeit automatisch und wechselt nahtlos zwischen direktem WebRTC/WS und HTTPS Cloudflare mit wählbarem MJPEG oder Snapshots (ein aktiver `SM Cloud`-Modus wird niemals überschrieben).
- **G-Code-Dateien & Vorschauen** — `gcodes`, `config`, `timelapse` und `logs` durchsuchen, Thumbnails anzeigen, suchen, sortieren, stapelweise löschen/verschieben, Konfigurationen bearbeiten und direkt hochladen & drucken.
- **Konsole & Makros** — interaktives G-Code-Terminal mit Befehlshistorie und Makro-Schnellbuttons.
- **Wear OS & Widgets** — eigenständige Watch-App, Tile, Glance-Widget sowie Android-Startbildschirm-Widgets.
- **7 Sprachen (+ eigene Pakete), Plugins, Themes & Voll-Backup** — `Čeština`, `English`, `Deutsch`, `Polski`, `Español`, `Français`, `中文`, benutzerdefinierte Sprachpakete und Plugins, wählbare Themes und vollständiger JSON-Export/-Import zwischen Android, Desktop und Web (inkl. Profile, Verbindungsmodus, Snapmaker-Cloud-Sitzung, Theme, Slicer-Modus, Dashboard-Karten, Filamente, Energie, Multi-ACE-Optionen, Sprachen und Plugins).

---

## Android Auto

Die Android-App (`:app`) bietet **zwei Modi für Android Auto**, die sowohl im **LAN** als auch unterwegs über **Cloudflare Tunnel** funktionieren:

### 1. Vollständige Auto-App (`KlipperCarAppService` + `CarFullAppScreen`)
Über `CarAppService` (`NavigationTemplate` + `SurfaceCallback` + `VirtualDisplay`) rendert KlipperControl die komplette Compose-Oberfläche direkt auf dem Fahrzeugdisplay — ohne die Einschränkungen einfacher Standard-Templates:
- **Voller Funktionsumfang wie auf dem Smartphone:**
  - **Drucker:** Druckfortschritt (kompakte Karte mit `Pause / Resume / Cancel / Exclude / STOP`), **Live-Kamera (WebRTC / MJPEG / CF Snapshot)**, Temperaturverlauf, Druckköpfe & Bett, Strom & Auto-OFF, Live-Tuning, Sensoren, Schnellaktionen.
  - **Dateien:** `gcodes` / `config` / `timelapse` / `logs`, Filter, Sortierung, Vorschaubilder und Druckstart mit Bestätigung.
  - **Steuerung, Konsole & Makros, Druckköpfe & Filamente, FW / Display, Verlauf & Energie, Einstellungen.**
- **Optimiert für Auto-Displays & Coolwalk:**
  - Passt sich dynamisch an die Fensterbreite an (2 balancierte Spalten im Vollbild vs. kompakte Darstellung im Coolwalk-Splitscreen).
  - Seitliche Scroll-Buttons (`Hoch / Runter`) und `Zurück` für sichere Bedienung.
  - Responsiver 2D-Dialog **Exclude Object** (2-spaltig auf breiten Displays, kompakte Ansicht im Splitscreen).
  - Unterstützt WebRTC-Livevideo im Fahrzeug und läuft auch bei gesperrtem Smartphone-Bildschirm stabil weiter.

| Android Auto – Vollbildmodus | Android Auto – Coolwalk Splitscreen |
| :---: | :---: |
| ![Android Auto Vollbildmodus](images/aa-fullscreen.png) | ![Android Auto Coolwalk Splitscreen](images/aa-coolwalk.png) |

### 2. Coolwalk Media Widget (`KlipperCarMediaService` / `CarMediaBridge`)
Optionale Funktion in den Android-Einstellungen, die die Medienkarte in **Android Auto Coolwalk** in ein Live-Druckwidget verwandelt:
- **Kamera-Snapshot (alle 5 s):** aktuelles Kamerabild als Cover mit `%`- und Temperatur-Badge (oder runde `%`-Anzeige ohne Kamera).
- **Steuerung direkt auf der Karte:** *Bild aktualisieren*, *Pause / Resume* und Druckerwechsel über *Weiter*.

---

## Projektarchitektur

```mermaid
flowchart LR
    subgraph Clients["Client-Apps"]
        APP["Android (:app)\n+ Android Auto + Widgets"]
        WEAR["Wear OS (:wear)\n+ Tile + Widget"]
        DESK["Desktop (:desktop)\nWin / Linux / macOS"]
        WEB["Web / PWA (:web)\nKtor + Vanilla JS"]
    end

    subgraph Network["Verbindung (LAN / CF / SM Cloud)"]
        LAN["Lokales LAN\nHTTP / WS / WebRTC"]
        CF["Cloudflare Tunnel\nHTTPS / WSS / Snapshot"]
        SMC["Snapmaker Cloud\nAWS IoT MQTT RPC"]
    end

    subgraph Printer["Drucker & Peripherie"]
        MR["Moonraker :7125\n(Klipper API + Dateien)"]
        CAM["Kamera\n(WebRTC / MJPEG / Snapshot)"]
        PWR["Shelly / MQTT\n(Steckdose + Verbrauch)"]
    end

    APP & DESK & WEB --> LAN & CF & SMC
    WEAR -->|"Bluetooth / DataLayer"| APP
    WEAR -->|"Direkt"| LAN & CF
    LAN & CF --> MR & CAM & PWR
    SMC --> MR
```

### Verzeichnisstruktur

```text
KlipperControl/
├── app/                     # Android + Android Auto + Widgets + Phone Wear Sync
├── desktop/                 # Compose Desktop (Windows, Linux, macOS)
├── slicer/                  # Integrierte OrcaSlicer-Engine, 3D-Vorschau & Klipper-Sync
├── slicer-profiles/         # GitHub-Orca-Profile & CLI-Integration
├── wear/                    # Wear OS App (Tile, Glance Widget, App)
├── web/                     # Web / PWA Server (Ktor) + Headless Orca + Dockerfile
├── docs/                    # Übersetzte READMEs und Bilder (docs/images/)
└── .github/workflows/       # GitHub Actions (Web Docker, Desktop, Android & Wear)
```

---

## Cloudflare Tunnel (CF) – Fernzugriff

KlipperControl unterstützt sicheren Fernzugriff außerhalb des Heimnetzes über **Cloudflare Tunnel (`cloudflared`)** ohne offene Router-Ports.

### 1. Tunnel & `cloudflared`-Token erstellen
1. Öffne in **Cloudflare Zero Trust** den Bereich **Networks → Tunnels → Create a tunnel** und wähle den Connector **Cloudflared**.
2. Vergib einen Namen (z. B. `klipper-home`) und kopiere den angezeigten **Tunnel-Token** (bzw. den Installationsbefehl für Linux/Raspberry Pi/Docker):
   ```bash
   # Linux / Raspberry Pi (als Systemdienst installieren)
   sudo cloudflared service install <DEIN_CLOUDFLARED_TUNNEL_TOKEN>
   ```
   ```yaml
   # Oder per Docker Compose (z. B. auf TrueNAS SCALE / NAS)
   services:
     cloudflared:
       image: cloudflare/cloudflared:latest
       restart: unless-stopped
       network_mode: host
       command: tunnel --no-autoupdate run --token <DEIN_CLOUDFLARED_TUNNEL_TOKEN>
   ```
3. Lege unter **Public Hostnames** die Subdomains auf die internen LAN-Ziele fest:

| Dienst | Beispiel-URL | Internes LAN-Ziel | Hinweis |
| :--- | :--- | :--- | :--- |
| **Moonraker + Webcam** | `https://u1.deinedomain.de` | `http://192.168.1.167:80` *(oder `:7125`)* | Leitet nginx `/` an das UI, `/server`, `/printer`, `/websocket` an Moonraker `:7125` und `/webcam/` an die Kamera weiter, genügt eine einzige URL inkl. CF-Snapshots. |
| **Shelly-Steckdose** *(optional)* | `https://shelly-u1.deinedomain.de` | `http://192.168.1.245:80` | Ermöglicht Ein-/Ausschalten und Verbrauchsmessung von unterwegs. |
| **KlipperControl Web** *(optional)* | `https://klipper.deinedomain.de` | `http://127.0.0.1:8080` | Macht das Server-Web-UI im Browser erreichbar; mit **Cloudflare Access** (E-Mail/OTP) schützbar. |

> **Hinweis zur Kamera über Cloudflare:** WebRTC scheitert im Internet häufig an NAT/Firewall ohne TURN-Server und MJPEG belastet den Tunnel. Im **CF**-Modus nutzt KlipperControl daher automatisch **CF Snapshot** (`/webcam/?action=snapshot` per HTTPS; Intervall in den *Einstellungen* anpassbar, Standard `600 ms`).

### 2. `CF / Bearer Token` erstellen & verwenden (Schutz der öffentlichen URL)
Gib deine öffentliche Moonraker-URL (`u1.deinedomain.de`) niemals ungeschützt frei. Im **CF**-Modus sendet KlipperControl bei jedem HTTPS- und WebSocket-Aufruf den Header **`Authorization: Bearer <token>`** (oder **`Authorization: Basic <base64>`**, wenn der eingetragene Wert mit `Basic ` beginnt).

#### Schritt A: Starken Zufalls-Token erzeugen
```bash
# Linux / macOS / Git Bash
openssl rand -hex 32
```
```powershell
# Windows PowerShell
-join ((1..32) | ForEach-Object { '{0:x2}' -f (Get-Random -Maximum 256) })
```

#### Schritt B: Token bei Cloudflare oder in Nginx prüfen
- **Option 1: Cloudflare WAF Custom Rule *(ohne Änderung am Drucker)***
  1. Öffne im Cloudflare-Dashboard deiner Domain **Security → WAF → Custom rules → Create rule**.
  2. Trage folgenden Ausdruck ein (*Edit expression*):
     ```text
     (http.host eq "u1.deinedomain.de" and not any(http.request.headers["authorization"][*] eq "Bearer DEIN_ERZEUGTER_TOKEN"))
     ```
     *(Falls du auch eine Shelly-URL freigibst, ergänze entsprechend `or http.host eq "shelly-u1.deinedomain.de"`.)*
  3. Wähle als Aktion **Block**.
  > **Hinweis zu Cloudflare Access bei APIs:** Schalte vor `u1.deinedomain.de` keine interaktive *Cloudflare Access*-Loginseite (sie leitet API-/WebSocket-Anfragen auf ein HTML-Login um). Nutze *Cloudflare Access* für das Browser-Interface **KlipperControl Web** (`klipper.deinedomain.de`) und schütze die Drucker-API über die **WAF Custom Rule** mit `Bearer`-Token oder Nginx unten.

- **Option 2: Direkt in Nginx auf dem Drucker *(oder LAN-Proxy)* prüfen**
  ```nginx
  # Zugriff nur mit gültigem Bearer-Token erlauben
  if ($http_authorization != "Bearer DEIN_ERZEUGTER_TOKEN") {
      return 401;
  }
  ```
  *(Alternativ klassisches `auth_basic` in Nginx nutzen und in KlipperControl `Basic <base64(user:pass)>` eintragen.)*

### 3. CF im Druckerprofil einrichten
In den **Einstellungen** des Druckers konfigurieren:
1. **Host / IP** & **Port** — lokale LAN-Adresse (z. B. `192.168.1.167`, Port `7125`).
2. **Cloudflare / Remote URL** — z. B. `https://u1.deinedomain.de`.
3. **CF / Bearer Token** *(optional)* — erzeugten Token einfügen (ohne `Bearer `, wird automatisch vorangestellt; für Basic Auth `Basic <base64>` eingeben).
4. **Shelly Cloudflare URL** *(optional)* — Remote-URL der Steckdose.
5. **Automatisches Umschalten LAN / Cloudflare** — prüft alle 15 s die lokale Erreichbarkeit und wechselt automatisch zwischen **`LAN`** und **`CF`** (auch manuell in der oberen Leiste umschaltbar).

---

## Web-UI in Docker & TrueNAS SCALE bereitstellen

Das Web-Modul (`:web`) läuft in einem eigenständigen Container auf Basis von `eclipse-temurin:17-jre`.

### Option 1: Fertiges Image aus der GitHub Container Registry (empfohlen)

[web/docker-compose.yml](../web/docker-compose.yml) ist für Docker Compose und TrueNAS SCALE (**Apps → Discover Apps → Custom App → Install via YAML**) vorbereitet:

```yaml
services:
  klippercontrol-web:
    image: ghcr.io/<github-benutzer>/klippercontrol-web:latest
    container_name: klippercontrol-web
    restart: unless-stopped
    network_mode: host
    environment:
      KLIPPER_WEB_PORT: "8080"
      KLIPPER_DATA_DIR: "/data"
      TZ: "Europe/Berlin"
    volumes:
      - ./data:/data
```

- Weboberfläche unter `http://<Server-IP>:8080`.
- Bei TrueNAS SCALE links den Pfad zum eigenen Dataset eintragen (z. B. `/mnt/tank/apps/klippercontrol/data:/data`).
- Bei einem privaten GHCR-Paket per Classic PAT (`read:packages`) anmelden:
  ```bash
  echo "DEIN_GITHUB_TOKEN" | sudo docker login ghcr.io -u <github-benutzer> --password-stdin
  ```

### Option 2: Lokaler Docker-Build

```bash
docker build -f web/Dockerfile -t klippercontrol-web:latest .
docker run -d --name klippercontrol-web --network host \
  -e KLIPPER_WEB_PORT=8080 \
  -e KLIPPER_DATA_DIR=/data \
  -v klippercontrol_data:/data \
  klippercontrol-web:latest
```

### Umgebungsvariablen (`:web`)

| Variable | Standard | Beschreibung |
| :--- | :--- | :--- |
| `KLIPPER_WEB_PORT` | `8080` | HTTP-Port des integrierten Ktor-Servers (auch via `--port=8080`). |
| `KLIPPER_DATA_DIR` | je nach OS (`/data` in Docker) | Speicherort für Druckerprofile, Filament-Slots und Energiehistorie. |

---

## Installation auf Android & Android Auto

### 1. Standard-APK-Installation
`app-release.apk` aus den GitHub Releases herunterladen (oder unten selbst bauen) und auf dem Smartphone installieren.

### 2. Android Auto für Sideloading freischalten
Standardmäßig blendet Android Auto Apps aus, die nicht über den Google Play Store installiert wurden. So erscheint **KlipperControl** im Auto:
1. Auf dem Smartphone **Einstellungen → Android Auto** öffnen.
2. Auf **Version** tippen (**10×**), um den Entwicklermodus zu aktivieren.
3. Über **⋮ → Entwicklereinstellungen** die Option **Unbekannte Quellen** aktivieren.
4. **Installation via ADB (empfohlen):** Mit dem Play-Store-Installer-Flag entfallen Sideload-Einschränkungen direkt:
   ```bash
   adb install -r -i com.android.vending app/build/outputs/apk/release/app-release.apk
   ```

---

## Aus dem Quellcode kompilieren

### Voraussetzungen
- **JDK 17+** (die Gradle-Daemon-Toolchain wird über [gradle/gradle-daemon-jvm.properties](../gradle/gradle-daemon-jvm.properties) automatisch geladen).
- Für Android (`:app`) und Wear OS (`:wear`): **Android SDK API 37** (`compileSdk = 37`, `minSdk = 28` Smartphone / `minSdk = 30` Wear OS).
- Für Web (`:web`) und Desktop (`:desktop`): nur JDK (kein Android SDK nötig).

### Build- & Startbefehle

#### Web-Server (`:web`)
```bash
./gradlew :web:run --args="--port=18080"
./gradlew :web:installDist :web:distZip
```

#### Desktop (`:desktop`)
```bash
./gradlew :desktop:run
./gradlew :desktop:createReleaseDistributable
./gradlew :desktop:packageReleaseMsi     # Windows (.msi)
./gradlew :desktop:packageReleaseExe     # Windows (.exe)
./gradlew :desktop:packageReleaseDeb     # Linux (.deb)
./gradlew :desktop:packageReleaseDmg     # macOS (.dmg)
```

#### Android (`:app`) & Wear OS (`:wear`)
```bash
./gradlew :app:assembleDebug :wear:assembleDebug
./gradlew :app:assembleRelease :wear:assembleRelease
```
Die erzeugten APKs liegen unter `app/build/outputs/apk/release/` und `wear/build/outputs/apk/release/`.

#### Alle Plattformen zusammen bauen
```bash
./gradlew :app:assembleRelease :desktop:createReleaseDistributable :web:installDist :web:distZip
```
*(Unter Windows `.\gradlew.bat` verwenden. In Android Studio stehen zudem Run-Konfigurationen für **Desktop**, **Web Server**, **Web (Build)** und **Build All (App + Desktop + Web)** bereit.)*

---

## Automatische Builds über GitHub Actions

In [.github/workflows](../.github/workflows) liegen 3 Workflows:

| Workflow | Datei | Artefakte | Auslöser |
| :--- | :--- | :--- | :--- |
| **Web Docker Image (GHCR)** | [web-docker.yml](../.github/workflows/web-docker.yml) | Multi-Arch Docker Image (`linux/amd64`, `linux/arm64`) auf `ghcr.io` | Push in `main`/`master` (`web/**`), Tag `v*`, manuell |
| **Desktop Release** | [desktop-release.yml](../.github/workflows/desktop-release.yml) | Windows `.zip`, Linux `.deb` + `.tar.gz`, macOS `.dmg` | Push in `main`/`master` (`desktop/**`), Tag `v*`, manuell |
| **Android & Wear OS Release** | [android-wear-release.yml](../.github/workflows/android-wear-release.yml) | Android `.apk` + Wear OS `.apk` | Push in `main`/`master` (`app/**`, `wear/**`), Tag `v*`, manuell |

### Neues Multi-Plattform-Release veröffentlichen
```bash
git tag v1.3.5
git push origin v1.3.5
```
Ein `v*`-Tag startet alle 3 Workflows, veröffentlicht das Docker-Image auf `ghcr.io` und erstellt ein GitHub-**Release** mit Paketen für **Android, Wear OS, Windows, Linux und macOS**.

---

## Lizenz

Dieses Projekt steht unter der **GNU General Public License v3.0 (GPL-3.0)** — Details finden sich in der Datei [LICENSE](../LICENSE).

> **Haftungsausschluss:** Diese Software wird *"wie besehen"* (AS IS) ohne jegliche Gewährleistung bereitgestellt. Die Steuerung von Heiz- und Bewegungselementen eines 3D-Druckers erfolgt auf eigene Verantwortung.
