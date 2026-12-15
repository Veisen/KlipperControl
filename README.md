# KlipperControl

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Release](https://img.shields.io/badge/Release-v1.3.5-emerald.svg)](https://github.com/Veisen/KlipperControl/releases/tag/v1.3.5)

🌐 **Jazyk / Language:** **Čeština** | [English](docs/README.en.md) | [Deutsch](docs/README.de.md) | [Polski](docs/README.pl.md) | [Español](docs/README.es.md) | [Français](docs/README.fr.md) | [中文](docs/README.zh.md)

Multiplatformní klientská sada pro správu a sledování 3D tiskáren s firmwarem **Klipper / Moonraker** — s plnou podporou vícehlavých tiskáren (např. **Snapmaker U1** s `AFC_lane`, `filament_detect`, `lane_data` a RFID), vzdáleným připojením přes **Snapmaker Cloud (AWS IoT MQTT)** i **Cloudflare Tunnel**, vestavěným **OrcaSlicerem** a podporou klasických jednohlavových tiskáren.

Součástí repozitáře jsou **4 klientské moduly + sdílené moduly sliceru** se společnou logikou, motivy i kompletním JSON formátem zálohy konfigurace:
- **Android (`:app`)** — Jetpack Compose, Material 3, plnohodnotná aplikace pro **Android Auto** (včetně WebRTC kamery a přepínání LAN / CF / SM Cloud), Coolwalk media widget, widgety na plochu, vestavěný OrcaSlicer (`:slicer`, `:slicer-profiles`) a služba na pozadí.
- **Desktop (`:desktop`)** — nativní aplikace pro Windows, Linux a macOS (Compose Desktop + WebRTC + JavaFX + tray ikona se stavem připojení + Snapmaker Cloud).
- **Wear OS (`:wear`)** — aplikace pro chytré hodinky (Wear Compose M3, dlaždice / Tile, Glance widget, komunikace přes mobil vč. SM Cloud i napřímo přes LAN / Cloudflare).
- **Web / PWA (`:web`)** — samostatný backend v Kotlinu + Ktor s responzivním webovým rozhraním, instalovatelnou PWA, headless OrcaSlicerem, podporou Snapmaker Cloud a vestavěným proxy pro kameru i rozšířené webové UI tiskárny (ideální pro Docker / TrueNAS SCALE / Raspberry Pi).

---

## Obsah

1. [Ukázky rozhraní](#ukázky-rozhraní)
2. [Hlavní funkce](#hlavní-funkce)
3. [Android Auto (Plné UI + WebRTC + Coolwalk)](#android-auto)
4. [Architektura projektu](#architektura-projektu)
5. [Cloudflare Tunnel (CF) – vzdálený přístup](#cloudflare-tunnel-cf--vzdálený-přístup)
6. [Nasazení Web UI v Dockeru a TrueNAS SCALE](#nasazení-web-ui-v-dockeru-a-truenas-scale)
7. [Instalace na Android a Android Auto](#instalace-na-android-a-android-auto)
8. [Kompilace ze zdrojových kódů](#kompilace-ze-zdrojových-kódů)
9. [Automatické buildy přes GitHub Actions](#automatické-buildy-přes-github-actions)
10. [Licence](#licence)

---

## Ukázky rozhraní

### Web / PWA – Přehled tiskárny (Dashboard)
Živý stav tisku, progress bar, ETA s přesným časem dokončení, teplotní graf, ovládání chytré zásuvky (Shelly/MQTT) s funkcí *Auto-OFF po vychladnutí*, živý náhled kamery, Live Tuning a Rychlé akce — s volitelným pořadím a viditelností karet.

![KlipperControl Web Dashboard](docs/images/web-dashboard.png)

### Multi-toolhead hlavy a filamenty (Snapmaker U1 i jednohlavové tiskárny)
Automatické načítání materiálu, subtypu, barvy, preset teploty a RFID ze slotů (`print_task_config`, `AFC_lane`, `filament_detect`, `lane_data`), zápis změn zpět přes makra `SET_MATERIAL` / `SET_COLOR`, zavedení a vysunutí filamentu. U jednohlavových tiskáren se ukládá lokální konfigurace slotů.

![Hlavy a filamenty](docs/images/web-heads.png)

### Ovládání, ventilátory, osvětlení a Live Tuning
Homing, krokování os X/Y/Z, extruze/retrakce, přehled všech ventilátorů včetně automaticky řízených (`heater_fan`, `controller_fan`, `temperature_fan`, otáčky v `RPM`, štítek `AUTO`), ovládání světel a ladění tisku za běhu (`Z-offset`, rychlost, průtok, objemový průtok v `mm³/s`, Pressure Advance, Velocity/Accel limity, Min Cruise Ratio a Firmware Retraction).

![Ovládání tiskárny](docs/images/web-control.png)

### Správce souborů, Historie tisku a spotřeby, Mobilní PWA & Wear OS
| Správce souborů (`gcodes`, `config`, `timelapse`, `logs`) | Historie tisků a nákladů na elektřinu |
| :---: | :---: |
| ![Soubory](docs/images/web-files.png) | ![Historie a spotřeba](docs/images/web-history.png) |

| Mobilní PWA | Wear OS Widget |
| :---: | :---: |
| ![Mobilní PWA](docs/images/web-mobile.png) | ![Wear OS Widget](docs/images/wear-widget.png) |

---

## Hlavní funkce

- **Přizpůsobitelný Dashboard (`Tiskárna`)** — v *Nastavení* si můžete změnit pořadí karet nebo libovolné karty vypnout (Kamera, Průběh tisku, Hlavy & Podložka, Napájení, Graf teplot, Live Tuning, Senzory, Rychlé akce, Konzole). Rozložení se automaticky vyvažuje do 2 sloupců na širokých displejích (Landscape, Tablet, Desktop, Web, Android Auto) a ukládá se do JSON zálohy.
- **Více tiskáren & Flotila** — rychlé přepínání profilů tiskáren a přehledné okno *Flotila* se stavem všech tiskáren i jejich zásuvek na jednom místě.
- **Kamera s nízkou latencí & V4L2 ovládání** — podpora **WebRTC** (`camera-streamer`, `go2rtc` / WHEP), **MJPEG** streamu s nastavitelným FPS (`/webcam/stream.mjpg?fps=...`), **Cloudflare MJPEG i snapshotů**, šifrovaných **Snapmaker Cloud snapshotů** (vč. Android Auto a widgetů), vzdálené obrazovky (`/screen/`) a nastavení V4L2 parametrů kamery (`/webcam/control`).
- **Live Tuning & Telemetrie** — aktuální rychlost (`mm/s` + `req`), objemový průtok (`mm³/s`), výška `Z`, `Z-Offset` babystepping, `Speed` (M220), `Flow` (M221), `Max Velocity / Accel / Min Cruise Ratio / Accel to Decel / SCV`, `Pressure Advance` a `Firmware Retraction`.
- **Rychlé akce a kalibrace** — `Home (G28)`, `Bed Mesh`, `EDDYng Tap` (`PROBE_EDDY_NG_TAP`), `PID ladění`, `Odložit hlavu`, `Motory OFF`, `SAVE_CONFIG`.
- **Exclude Object (Vyřazení objektů)** — interaktivní 2D mapa tiskové podložky s výběrem nepovedeného objektu a vyřazením za běhu tisku (responzivní rozložení i na Android Auto).
- **Chytrá zásuvka & Měření spotřeby** — integrace **Shelly** (lokální HTTP i vzdálená CF URL) a **MQTT** (např. Tasmota / Zigbee2MQTT), automatické vypnutí po vychladnutí hotendu (*Auto-OFF*), měsíční statistiky v `kWh` a ceně + upozornění na překročení příkonu.
- **Snapmaker Cloud (`SM Cloud` přes AWS IoT MQTT)** — třetí režim připojení vedle `LAN` a `CF` na všech platformách (Android, Android Auto, Desktop, Web, Wear OS přes telefon): přihlášení k účtu Snapmaker (Global / CN), vyhledání a spárování tiskárny, živá telemetrie, živé AES-256-CBC šifrované snapshoty kamery, historie tisku, nahrávání/stahování G-code, miniatury, Job Queue, Spoolman, DragonBreath i Multi-ACE makra; funkce vyžadující přímé HTTP (2D náhled drah, FW záložka, stahování logů) jsou v SM Cloud režimu automaticky skryty a bezpečně chráněny.
- **DragonBreath / Panda Breath** — živé sledování teploty komory, PTC topení, vlhkosti, VOC, výkonu topení a ovládání cílové teploty i filtru přes LAN, CF i Snapmaker Cloud.
- **Vestavěný OrcaSlicer & Multi-ACE Preflight** — režimy *Quick* a *Full* sliceru, 3D náhled STL/3MF/OBJ a G-code drah, synchronizace profilů a nástrojů z Klipperu a automatická kontrola shody filamentů před tiskem (Multi-ACE preflight).
- **Auto přepínání LAN ↔ Cloudflare** — automatická detekce dostupnosti domácí LAN; doma jede napřímo s WebRTC, mimo domov se přepne na HTTPS Cloudflare URL s volitelným MJPEG streamem nebo snapshoty (aktivní `SM Cloud` režim není automatikou přepisován).
- **G-code soubory & náhledy** — procházení `gcodes`, `config`, `timelapse` a `logs`, miniatury modelů, vyhledávání, řazení, hromadné mazání/přesun, editor konfigurací a nahrávání s okamžitým spuštěním tisku.
- **Konzole & Makra** — interaktivní G-code terminál s historií příkazů a rychlými tlačítky maker.
- **Wear OS & Widgety** — samostatná aplikace pro hodinky, dlaždice (Tile), Glance widget i widgety na plochu Androidu.
- **7 jazyků (+ vlastní balíčky), Pluginy, Motivy & Kompletní záloha** — `Čeština`, `English`, `Deutsch`, `Polski`, `Español`, `Français`, `中文`, import vlastních jazykových balíčků a pluginů, výběr motivů a kompletní export/import zálohy nastavení do JSON (vč. profilů, režimu připojení, Snapmaker Cloud relace, motivu, režimu sliceru, karet dashboardu, filamentů, energie, Multi-ACE voleb, jazyků a pluginů).

---

## Android Auto

Android aplikace (`:app`) nabízí **dva režimy pro Android Auto**, které fungují jak lokálně po **LAN**, tak na cestách přes **Cloudflare Tunnel**:

### 1. Plná aplikace na displeji auta (`KlipperCarAppService` + `CarFullAppScreen`)
KlipperControl využívá vlastní `CarAppService` (`NavigationTemplate` + `SurfaceCallback` + `VirtualDisplay`), díky čemuž vykresluje na obrazovce auta plnohodnotné responzivní rozhraní v Compose — bez přísných limitů běžných šablon:
- **Stejné funkce jako v mobilní aplikaci:**
  - **Tiskárna:** Průběh tisku (kompaktní karta s `Pause / Resume / Cancel / Exclude / STOP`), **živá WebRTC / MJPEG / CF Snapshot kamera**, Graf teplot, Hlavy & Podložka, Napájení & Auto-OFF, Live Tuning, Senzory, Rychlé akce.
  - **Soubory:** procházení `gcodes` / `config` / `timelapse` / `logs`, filtrování, řazení, miniatury a spuštění tisku s potvrzením.
  - **Ovládání, Konzole & Makra, Hlavy & Filamenty, FW / Displej, Historie & Spotřeba, Nastavení.**
- **Optimalizace pro displej auta & Coolwalk:**
  - Přizpůsobuje se šířce okna (široký celoobrazovkový režim se 2 vyváženými sloupci vs. úzký Coolwalk split-screen).
  - Postranní tlačítka pro pohodlné scrollování (`Nahoru / Dolů`) a `Zpět` bez nutnosti složitých gest.
  - Responzivní 2D dialog **Exclude Object** (dvousloupcová mapa + seznam objektů vedle sebe na širokém displeji, kompaktní náhled na úzkém).
  - Podpora WebRTC videa kamery přímo v autě i bezpečný běh při zamčeném displeji telefonu.

| Android Auto – Celoobrazovkový režim | Android Auto – Coolwalk Split-screen |
| :---: | :---: |
| ![Android Auto Celoobrazovkový režim](docs/images/aa-fullscreen.png) | ![Android Auto Coolwalk Split-screen](docs/images/aa-coolwalk.png) |

### 2. Coolwalk Media Widget (`KlipperCarMediaService` / `CarMediaBridge`)
Volitelná funkce v nastavení Android aplikace, která promění kartu přehrávače v rozhraní **Android Auto Coolwalk** na živý widget průběhu tisku:
- **Snapshot z kamery (každých 5 s):** jako obal karty zobrazuje aktuální JPEG snímek s odznakem `%` a teplot (nebo kruhový ukazatel `%`, pokud je snapshot vypnutý).
- **Ovládání na kartě:** tlačítka *Obnovit snímek*, *Pause / Resume* a přepnutí tiskárny tlačítkem *Další*.

---

## Architektura projektu

```mermaid
flowchart LR
    subgraph Clients["Klientské aplikace"]
        APP["Android (:app)\n+ Android Auto + Widgety"]
        WEAR["Wear OS (:wear)\n+ Tile + Widget"]
        DESK["Desktop (:desktop)\nWin / Linux / macOS"]
        WEB["Web / PWA (:web)\nKtor + Vanilla JS"]
    end

    subgraph Network["Připojení (LAN / CF / SM Cloud)"]
        LAN["Domácí LAN\nHTTP / WS / WebRTC"]
        CF["Cloudflare Tunnel\nHTTPS / WSS / Snapshot"]
        SMC["Snapmaker Cloud\nAWS IoT MQTT RPC"]
    end

    subgraph Printer["Tiskárna & Periferie"]
        MR["Moonraker :7125\n(Klipper API + Soubory)"]
        CAM["Kamera\n(WebRTC / MJPEG / Snapshot)"]
        PWR["Shelly / MQTT\n(Zásuvka + Spotřeba)"]
    end

    APP & DESK & WEB --> LAN & CF & SMC
    WEAR -->|"Bluetooth / DataLayer"| APP
    WEAR -->|"Napřímo"| LAN & CF
    LAN & CF --> MR & CAM & PWR
    SMC --> MR
```

### Struktura adresářů

```text
KlipperControl/
├── app/                     # Android + Android Auto + Widgety + Phone Wear sync
├── desktop/                 # Compose Desktop (Windows, Linux, macOS)
├── slicer/                  # Vestavěný OrcaSlicer engine, 3D náhled a Klipper sync
├── slicer-profiles/         # GitHub Orca profily a CLI integrace
├── wear/                    # Wear OS hodinky (Tile, Glance Widget, App)
├── web/                     # Web / PWA server (Ktor) + headless Orca + Dockerfile
├── docs/                    # Překlady README a obrázky (docs/images/)
└── .github/workflows/       # GitHub Actions (Web Docker, Desktop, Android & Wear)
```

---

## Cloudflare Tunnel (CF) – vzdálený přístup

KlipperControl podporuje bezpečný vzdálený přístup mimo domácí síť přes **Cloudflare Tunnel (`cloudflared`)** bez otevírání portů na routeru.

### 1. Vytvoření tunelu a `cloudflared` tokenu
1. V **Cloudflare Zero Trust** otevřete **Networks → Tunnels → Create a tunnel** a vyberte konektor **Cloudflared**.
2. Pojmenujte tunel (např. `klipper-home`) a zkopírujte zobrazený **Tunnel Token** (nebo rovnou instalační příkaz pro Linux/Raspberry Pi/Docker):
   ```bash
   # Linux / Raspberry Pi (instalace jako systémová služba)
   sudo cloudflared service install <TVUJ_CLOUDFLARED_TUNNEL_TOKEN>
   ```
   ```yaml
   # Nebo v Docker Compose (např. na TrueNAS SCALE / NAS)
   services:
     cloudflared:
       image: cloudflare/cloudflared:latest
       restart: unless-stopped
       network_mode: host
       command: tunnel --no-autoupdate run --token <TVUJ_CLOUDFLARED_TUNNEL_TOKEN>
   ```
3. V záložce **Public Hostnames** přidejte veřejné subdomény a nasměrujte je na lokální služby v LAN:

| Služba | Příklad veřejné URL | Interní cíl v LAN | Poznámka |
| :--- | :--- | :--- | :--- |
| **Moonraker + Web kamera** | `https://u1.mojedomeny.cz` | `http://192.168.1.167:80` *(nebo `:7125`)* | Pokud nginx na tiskárně směruje `/` na UI, `/server`, `/printer`, `/websocket` na Moonraker `:7125` a `/webcam/` na kameru, stačí jedna URL pro vše včetně CF snapshotů. |
| **Shelly zásuvka** *(volitelně)* | `https://shelly-u1.mojedomeny.cz` | `http://192.168.1.245:80` | Umožní zapnout/vypnout tiskárnu a číst spotřebu i mimo domov. |
| **KlipperControl Web** *(volitelně)* | `https://klipper.mojedomeny.cz` | `http://127.0.0.1:8080` | Web UI přístupné odkudkoli v prohlížeči; lze chránit pomocí **Cloudflare Access** (e-mail/OTP přihlášení). |

> **Tip ke kameře přes Cloudflare:** WebRTC přes internet bez TURN serveru často neprojde přes NAT/firewall a MJPEG zatěžuje tunel. Proto při přepnutí profilu do režimu **CF** KlipperControl automaticky přejde na **CF Snapshot** (periodické stahování `/webcam/?action=snapshot` přes HTTPS; interval je nastavitelný v *Nastavení*, výchozí `600 ms`).

### 2. Vytvoření a použití `CF / Bearer Token` (zabezpečení veřejné URL)
Veřejnou URL Moonrakeru (`u1.mojedomeny.cz`) nenechávejte otevřenou světu bez ověření. KlipperControl při každém HTTPS / WebSocket požadavku v režimu **CF** posílá hlavičku **`Authorization: Bearer <token>`** (nebo **`Authorization: Basic <base64>`**, pokud token v aplikaci začíná slovem `Basic `).

#### Krok A: Vygenerování silného náhodného tokenu
```bash
# Linux / macOS / Git Bash
openssl rand -hex 32
```
```powershell
# Windows PowerShell
-join ((1..32) | ForEach-Object { '{0:x2}' -f (Get-Random -Maximum 256) })
```

#### Krok B: Ověření tokenu na Cloudflare nebo v Nginxu
- **Varianta 1: Cloudflare WAF Custom Rule *(bez úprav v tiskárně)***
  1. V Cloudflare Dashboardu pro svou doménu otevřete **Security → WAF → Custom rules → Create rule**.
  2. Nastavte výraz (*Edit expression*):
     ```text
     (http.host eq "u1.mojedomeny.cz" and not any(http.request.headers["authorization"][*] eq "Bearer TVUJ_VYGENEROVANY_TOKEN"))
     ```
     *(Pokud používáte i vzdálenou Shelly zásuvku, přidejte obdobně `or http.host eq "shelly-u1.mojedomeny.cz"`.)*
  3. Jako akci zvolte **Block**.
  > **Pozor na Cloudflare Access u API:** Před API doménu `u1.mojedomeny.cz` nedávejte interaktivní přihlašovací obrazovku *Cloudflare Access* (přesměruje API/WebSocket požadavky na HTML login stránku). *Cloudflare Access* používejte pro webové rozhraní **KlipperControl Web** (`klipper.mojedomeny.cz`), zatímco pro API tiskárny použijte **WAF Custom Rule** s `Bearer` tokenem nebo Nginx níže.

- **Varianta 2: Ověření přímo v Nginxu na tiskárně *(nebo LAN proxy)***
  ```nginx
  # Povolí přístup jen s platným Bearer tokenem (při přístupu přes CF tunel)
  if ($http_authorization != "Bearer TVUJ_VYGENEROVANY_TOKEN") {
      return 401;
  }
  ```
  *(Alternativně lze použít klasické `auth_basic` a do pole v KlipperControl vložit `Basic <base64(uzivatel:heslo)>`.)*

### 3. Nastavení CF v profilu tiskárny
V záložce **Nastavení** u vybrané tiskárny vyplňte:
1. **Host / IP** a **Port** — lokální adresa tiskárny v LAN (např. `192.168.1.167`, port `7125`).
2. **Cloudflare / Remote URL** — např. `https://u1.mojedomeny.cz`.
3. **CF / Bearer Token** *(volitelně)* — vložte vygenerovaný token (bez prefixu `Bearer `, aplikace ho doplní automaticky; pro Basic Auth vložte `Basic <base64>`).
4. **Shelly Cloudflare URL** *(volitelně)* — vzdálená adresa chytré zásuvky.
5. **Automatické přepínání LAN / Cloudflare** — každých 15 s ověří dostupnost lokální `Host:Port` a podle toho automaticky přepne mezi **`LAN`** a **`CF`** (přepnout lze i ručně kliknutím na štítek v horní liště).

---

## Nasazení Web UI v Dockeru a TrueNAS SCALE

Webová aplikace (`:web`) běží v samostatném kontejneru postaveném na `eclipse-temurin:17-jre`.

### Varianta 1: Hotový image z GitHub Container Registry (doporučeno)

Soubor [web/docker-compose.yml](web/docker-compose.yml) je připravený pro Docker Compose i TrueNAS SCALE (**Apps → Discover Apps → Custom App → Install via YAML**):

```yaml
services:
  klippercontrol-web:
    image: ghcr.io/<github-uzivatel>/klippercontrol-web:latest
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

- Po spuštění je rozhraní dostupné na `http://<IP-serveru>:8080`.
- Na TrueNAS SCALE upravte levou stranu `volumes` na cestu ke svému datasetu (např. `/mnt/tank/apps/klippercontrol/data:/data`).
- Pokud je image na GHCR soukromý (*Private*), přihlaste se pomocí Classic PAT s právem `read:packages`:
  ```bash
  echo "TVUJ_GITHUB_TOKEN" | sudo docker login ghcr.io -u <github-uzivatel> --password-stdin
  ```

### Varianta 2: Lokální build Docker image

```bash
docker build -f web/Dockerfile -t klippercontrol-web:latest .
docker run -d --name klippercontrol-web --network host \
  -e KLIPPER_WEB_PORT=8080 \
  -e KLIPPER_DATA_DIR=/data \
  -v klippercontrol_data:/data \
  klippercontrol-web:latest
```

### Proměnné prostředí (`:web`)

| Proměnná | Výchozí hodnota | Popis |
| :--- | :--- | :--- |
| `KLIPPER_WEB_PORT` | `8080` | HTTP port vestavěného Ktor serveru (lze předat i `--port=8080`). |
| `KLIPPER_DATA_DIR` | dle OS (`/data` v Dockeru) | Složka pro ukládání konfigurace tiskáren, slotů filamentů a historie spotřeby energie. |

---

## Instalace na Android a Android Auto

### 1. Běžná instalace APK
Stáhněte si `app-release.apk` z GitHub Releases (nebo ho zkompilujte níže) a nainstalujte do telefonu.

### 2. Povolení pro Android Auto (mimo Google Play)
Android Auto standardně skrývá aplikace, které nebyly nainstalovány z Obchodu Play. Aby se **KlipperControl** v autě zobrazil:
1. V telefonu otevřete **Nastavení → Android Auto** (nebo v aplikaci Android Auto).
2. Sjeďte dolů na položku **Verze** a klepněte na ni **10×** pro aktivaci vývojářského režimu.
3. V pravém horním menu **⋮ → Nastavení pro vývojáře** zaškrtněte **Neznámé zdroje** (*Unknown sources*).
4. **Instalace přes ADB (doporučeno):** při instalaci z počítače předejte jako instalátora Obchod Play, pak není třeba řešit omezení původu balíčku:
   ```bash
   adb install -r -i com.android.vending app/build/outputs/apk/release/app-release.apk
   ```

---

## Kompilace ze zdrojových kódů

### Požadavky
- **JDK 17+** (Gradle daemon toolchain se automaticky dohledá dle [gradle/gradle-daemon-jvm.properties](gradle/gradle-daemon-jvm.properties) přes `foojay-resolver-convention`).
- Pro Android (`:app`) a Wear OS (`:wear`): **Android SDK** s **API 37** (`compileSdk = 37`, `minSdk = 28` pro telefon / `minSdk = 30` pro Wear OS).
- Pro Web (`:web`) a Desktop (`:desktop`) stačí samotné JDK bez Android SDK.

### Příkazy pro kompilaci a spuštění

#### Web server (`:web`)
```bash
# Spuštění přímo z Gradle na portu 18080
./gradlew :web:run --args="--port=18080"

# Sestavení distribuce (web/build/install/web/bin/web a web/build/distributions/web.zip)
./gradlew :web:installDist :web:distZip
```

#### Desktop (`:desktop`)
```bash
# Spuštění v dev režimu
./gradlew :desktop:run

# Přenosná distribuce s vlastním JRE pro aktuální OS (Windows / Linux / macOS)
./gradlew :desktop:createReleaseDistributable

# Nativní instalátory (spouštějte na cílovém OS)
./gradlew :desktop:packageReleaseMsi     # Windows (.msi)
./gradlew :desktop:packageReleaseExe     # Windows (.exe)
./gradlew :desktop:packageReleaseDeb     # Linux (.deb)
./gradlew :desktop:packageReleaseDmg     # macOS (.dmg)
```

#### Android (`:app`) a Wear OS (`:wear`)
```bash
# Debug APK
./gradlew :app:assembleDebug :wear:assembleDebug

# Release APK (podepsané debug klíčem pro přímou instalaci)
./gradlew :app:assembleRelease :wear:assembleRelease
```
Výstupní APK soubory jsou v `app/build/outputs/apk/release/` a `wear/build/outputs/apk/release/`.

#### Vše najednou (App + Desktop + Web)
```bash
./gradlew :app:assembleRelease :desktop:createReleaseDistributable :web:installDist :web:distZip
```
*(Na Windows použijte `.\gradlew.bat` místo `./gradlew`. V Android Studiu jsou připravené i Run konfigurace **Desktop (Debug/Release/Build EXE)**, **Web Server (:8080)**, **Web (Build)** a **Build All (App + Desktop + Web)**.)*

---

## Automatické buildy přes GitHub Actions

V adresáři [.github/workflows](.github/workflows) jsou připravené 3 workflow soubory:

| Workflow | Soubor | Co vytváří | Kdy se spouští |
| :--- | :--- | :--- | :--- |
| **Web Docker Image (GHCR)** | [web-docker.yml](.github/workflows/web-docker.yml) | Multi-arch Docker image (`linux/amd64`, `linux/arm64`) na `ghcr.io` | Push do `main`/`master` (`web/**`), tag `v*`, ručně |
| **Desktop Release** | [desktop-release.yml](.github/workflows/desktop-release.yml) | Windows `.zip`, Linux `.deb` + `.tar.gz`, macOS `.dmg` | Push do `main`/`master` (`desktop/**`), tag `v*`, ručně |
| **Android & Wear OS Release** | [android-wear-release.yml](.github/workflows/android-wear-release.yml) | Android `.apk` + Wear OS `.apk` | Push do `main`/`master` (`app/**`, `wear/**`), tag `v*`, ručně |

### Vydání nové verze (GitHub Release pro všechny platformy najednou)
```bash
git tag v1.3.5
git push origin v1.3.5
```
Pushnutí tagu `v*` automaticky spustí všechna 3 workflow, nahraje otagovaný Docker image na `ghcr.io` a vytvoří na GitHubu **Release** se soubory pro **Android, Wear OS, Windows, Linux i macOS** ke stažení.

---

## Licence

Tento projekt je licencován pod **GNU General Public License v3.0 (GPL-3.0)** — podrobnosti najdete v souboru [LICENSE](LICENSE).

> **Bez záruky:** Software je poskytován *"tak jak je"* (AS IS), bez jakýchkoli záruk. Použití k ovládání 3D tiskárny a jejích topných či pohybových prvků je vždy na vlastní odpovědnost uživatele.
