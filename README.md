# KlipperControl

Multiplatformní klientská sada pro správu a sledování 3D tiskáren s firmwarem **Klipper / Moonraker** — s plnou podporou vícehlavých tiskáren (např. **Snapmaker U1** s `AFC_lane`, `filament_detect`, `lane_data` a RFID) i klasických jednohlavových tiskáren.

Součástí repozitáře jsou **4 nativní/webové moduly** sdílející stejnou logiku a design:
- **Android (`:app`)** — Jetpack Compose, Material 3, Android Auto, widgety na plochu, notifikace na pozadí, WebRTC kamera.
- **Desktop (`:desktop`)** — nativní aplikace pro Windows, Linux a macOS (Compose Desktop + WebRTC + JavaFX + tray notifikace).
- **Wear OS (`:wear`)** — aplikace pro chytré hodinky (Wear Compose M3, dlaždice / Tile, Glance widget, komunikace přes mobil i napřímo přes LAN / Cloudflare).
- **Web / PWA (`:web`)** — samostatný backend v Kotlinu + Ktor s responzivním webovým rozhraním, instalovatelnou PWA a vestavěným proxy pro kameru i rozšířené webové UI tiskárny (ideální pro Docker / TrueNAS SCALE / Raspberry Pi).

---

## Obsah

1. [Ukázky rozhraní](#ukázky-rozhraní)
2. [Hlavní funkce](#hlavní-funkce)
3. [Android Auto](#android-auto)
4. [Architektura projektu](#architektura-projektu)
5. [Cloudflare Tunnel (CF) – vzdálený přístup](#cloudflare-tunnel-cf--vzdálený-přístup)
6. [Nasazení Web UI v Dockeru a TrueNAS SCALE](#nasazení-web-ui-v-dockeru-a-truenas-scale)
7. [Kompilace ze zdrojových kódů](#kompilace-ze-zdrojových-kódů)
8. [Automatické buildy přes GitHub Actions](#automatické-buildy-přes-github-actions)

---

## Ukázky rozhraní

### Web / PWA – Přehled tiskárny (Dashboard)
Živý stav tisku, progress bar, odhad zbývajícího času, teplotní graf, ovládání chytré zásuvky (Shelly/MQTT) s funkcí *Auto-OFF po vychladnutí* a živý náhled kamery.

![KlipperControl Web Dashboard](docs/images/web-dashboard.png)

### Multi-toolhead hlavy a filamenty (Snapmaker U1 i jednohlavové tiskárny)
Automatické načítání materiálu, subtypu, barvy, preset teploty a RFID ze slotů (`print_task_config`, `AFC_lane`, `filament_detect`, `lane_data`), zápis změn zpět přes makra `SET_MATERIAL` / `SET_COLOR`, zavedení a vysunutí filamentu. U jednohlavových tiskáren se ukládá lokální konfigurace slotů.

![Hlavy a filamenty](docs/images/web-heads.png)

### Ovládání, ventilátory, osvětlení a Live Tuning
Homing, krokování os X/Y/Z, extruze/retrakce, přehled všech ventilátorů včetně automaticky řízených (`heater_fan`, `controller_fan`, `temperature_fan`, otáčky v `RPM`, štítek `AUTO`), ovládání světel a ladění tisku za běhu (`Z-offset`, rychlost, průtok, Pressure Advance, rychlost/akcelerace).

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

- **Více tiskáren & Flotila** — rychlé přepínání profilů tiskáren a přehledné okno *Flotila* se stavem všech tiskáren i jejich zásuvek na jednom místě.
- **Kamera s nízkou latencí** — podpora WebRTC (`camera-streamer` i `go2rtc` / WHEP), MJPEG streamu, periodických CF snapshotů i vzdálené obrazovky tiskárny (`/screen/`).
- **Chytrá zásuvka & Měření spotřeby** — integrace **Shelly** (lokální HTTP i vzdálená CF URL) a **MQTT** (např. Tasmota / Zigbee2MQTT), automatické vypnutí po vychladnutí hotendu (*Auto-OFF*), měsíční statistiky v kWh a ceně.
- **Auto přepínání LAN ↔ Cloudflare** — automatická detekce dostupnosti domácí LAN (každých 15 s); doma jede napřímo s WebRTC, mimo domov se přepne na HTTPS Cloudflare URL a snapshoty.
- **G-code soubory & náhledy** — procházení `gcodes`, `config`, `timelapse` a `logs`, miniatury modelů, vyhledávání, řazení, hromadné akce a nahrávání s okamžitým spuštěním tisku.
- **Konzole & Makra** — interaktivní G-code terminál s historií příkazů a rychlými tlačítky maker.
- **Android Auto (IoT + Coolwalk widget)** — plnohodnotné zobrazení průběhu tisku, teplot, ovládání světel, zásuvky, maker a nouzového zastavení na displeji auta + volitelný Coolwalk media widget.
- **Wear OS & Widgety** — samostatná aplikace pro hodinky, dlaždice (Tile), Glance widget i widgety na plochu Androidu.
- **8 jazyků & Záloha nastavení** — `Auto`, `Čeština`, `English`, `Deutsch`, `Polski`, `Español`, `Français`, `中文`; export a import celé konfigurace do JSON.

---

## Android Auto

Android aplikace (`:app`) obsahuje plnohodnotnou podporu **Android Auto** ve dvou režimech (funguje jak po LAN, tak na cestách přes **Cloudflare Tunnel**):

1. **Plná Android Auto aplikace (kategorie IoT — `KlipperCarAppService`)**
   - **Přehled (`CarDashboardScreen`):** název souboru, procenta tisku, odhad zbývajícího času, aktuální vrstva, teploty trysek i podložky, rychlost/průtok/Z-offset, stav chytré zásuvky, banner chyb Klipperu a přímé tlačítko **Kamera** + **Menu**.
   - **Kamera (`CarCameraScreen`):** živý JPEG snapshot z kamery tiskárny (LAN i Cloudflare) s automatickým obnovením každých 5 s, ručním tlačítkem **Obnovit** i přepínáním více kamer.
   - **Hlavy & Filamenty (`CarHeadsScreen`, `CarHeadDetailScreen`):** přehled všech hlav `T0–T3`, materiály, barvy, RFID, předehřev, volba hlavy, zavedení/vysunutí filamentu a nastavení materiálu.
   - **Ovládání, Teploty, Ventilátory & Světla (`CarControlsScreen`, `CarTempsScreen`, `CarFansLightsScreen`):** pozastavení/obnovení/zrušení tisku, předvolby teplot trysky i podložky, ovládání světel, chytré zásuvky + *Auto-OFF*, všechny ventilátory (`RPM` / `AUTO`), `Cooldown` a `M112` s potvrzením.
   - **Live Tuning & Exclude Object (`CarTuningScreen`, `CarExcludeObjectScreen`):** úprava `Z-offset` (`±0.01 / ±0.05 mm`), rychlosti (`50–150 %`), průtoku (`95–105 %`) a vynechání nepovedeného objektu za běhu tisku.
   - **Soubory (G-code) (`CarFilesScreen`):** procházení G-code souborů včetně miniatur modelů a spuštění tisku s potvrzovacím dialogem.
   - **Pohyb os, Makra, Konzole & Systém (`CarMotionScreen`, `CarMacrosScreen`, `CarConsoleScreen`):** `G28` Home, bezpečné krokování X/Y/Z, motory OFF, `Bed Mesh`, `Save Config`, stránkovaná Klipper makra, výpis konzole a restarty (`Firmware / Klipper / Host`).
   - **Flotila, LAN ↔ CF & Historie (`CarFleetScreen`, `CarPrinterListScreen`, `CarHistoryScreen`):** živý přehled všech tiskáren, přepínání profilů i režimu `LAN ↔ Cloudflare`, historie tisků a měsíční spotřeba energie (`kWh` / cena).

2. **Coolwalk Media Widget (`KlipperCarMediaService` / `CarMediaBridge`)**
   - Volitelná funkce v nastavení Android aplikace, která promění kartu přehrávače v rozhraní **Android Auto Coolwalk** na živý widget průběhu tisku:
     - **Snapshot z kamery (každých 5 s):** jako obal karty zobrazuje aktuální JPEG snapshot s odznakem `%` a teplot (nebo kruhový ukazatel `%`, pokud je snapshot vypnutý).
     - **Ovládání na kartě:** tlačítko *Obnovit snímek*, *Pause / Resume* a přepnutí tiskárny tlačítkem *Další*.

> **Instalace mimo Google Play (APK z GitHubu / vlastního buildu):**
> Pokud aplikaci instalujete ručně z `.apk`, otevřete v mobilu **Nastavení → Android Auto**, klepněte 10× na **Verzi** pro zapnutí vývojářského režimu a v menu (⋮ → *Nastavení pro vývojáře*) zaškrtněte **Neznámé zdroje**.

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

    subgraph Network["Připojení (Auto LAN ↔ CF)"]
        LAN["Domácí LAN\nHTTP / WS / WebRTC"]
        CF["Cloudflare Tunnel\nHTTPS / WSS / Snapshot"]
    end

    subgraph Printer["Tiskárna & Periferie"]
        MR["Moonraker :7125\n(Klipper API + Soubory)"]
        CAM["Kamera\n(WebRTC / MJPEG / Snapshot)"]
        PWR["Shelly / MQTT\n(Zásuvka + Spotřeba)"]
    end

    APP & DESK & WEB --> LAN & CF
    WEAR -->|"Bluetooth / DataLayer"| APP
    WEAR -->|"Napřímo"| LAN & CF
    LAN & CF --> MR & CAM & PWR
```

### Struktura adresářů

```text
KlipperControl/
├── app/                     # Android + Android Auto + Phone Wear sync
├── desktop/                 # Compose Desktop (Windows, Linux, macOS)
├── wear/                    # Wear OS hodinky (Tile, Glance Widget, App)
├── web/                     # Web / PWA server (Ktor) + Dockerfile + docker-compose.yml
├── docs/images/             # Obrázky pro README
└── .github/workflows/       # GitHub Actions (Web Docker, Desktop, Android & Wear)
```

---

## Cloudflare Tunnel (CF) – vzdálený přístup

KlipperControl podporuje bezpečný vzdálený přístup mimo domácí síť přes **Cloudflare Tunnel (`cloudflared`)** bez otevírání portů na routeru.

### 1. Nastavení tunelu (`cloudflared`)
Na serveru / Raspberry Pi / v TrueNAS vystavte v Cloudflare Zero Trust (*Networks → Tunnels*) veřejné hostname pro jednotlivé služby:

| Služba | Příklad veřejné URL | Interní cíl v LAN | Poznámka |
| :--- | :--- | :--- | :--- |
| **Moonraker + Web kamera** | `https://u1.mojedomeny.cz` | `http://192.168.1.167:80` *(nebo `:7125`)* | Pokud nginx na tiskárně směruje `/` na UI, `/server`, `/printer`, `/websocket` na Moonraker `:7125` a `/webcam/` na kameru, stačí jedna URL pro vše včetně CF snapshotů. |
| **Shelly zásuvka** *(volitelně)* | `https://shelly-u1.mojedomeny.cz` | `http://192.168.1.245:80` | Umožní zapnout/vypnout tiskárnu a číst spotřebu i mimo domov. |
| **KlipperControl Web** *(volitelně)* | `https://klipper.mojedomeny.cz` | `http://127.0.0.1:8080` | Pokud chcete mít Web UI ze serveru dostupné odkudkoli z prohlížeče; před tento endpoint lze dát i **Cloudflare Access** (přihlášení e-mailem/Googlem). |

> **Tip ke kameře přes Cloudflare:** WebRTC přes internet bez TURN serveru často neprojde přes NAT/firewall a MJPEG zatěžuje tunel. Proto při přepnutí profilu do režimu **CF** KlipperControl automaticky přejde na **CF Snapshot** (periodické stahování `/webcam/?action=snapshot` přes HTTPS). Interval v milisekundách si můžete upravit v *Nastavení* (výchozí `600 ms`).

### 2. Nastavení CF v profilu tiskárny
V záložce **Nastavení** u vybrané tiskárny vyplňte:
1. **Host / IP** a **Port** — lokální adresa tiskárny v LAN (např. `192.168.1.167`, port `7125`).
2. **Cloudflare / Remote URL** — např. `https://u1.mojedomeny.cz`.
3. **CF / Bearer Token** *(volitelné)* — pokud váš reverse proxy nebo Moonraker vyžaduje hlavičku `Authorization: Bearer <token>`.
4. **Shelly Cloudflare URL** *(volitelné)* — vzdálená adresa chytré zásuvky.
5. **Automatické přepínání LAN / Cloudflare** — zapnuto v globálním nastavení:
   - Každých 15 s se krátce ověří TCP spojení na lokální `Host:Port`.
   - Je-li tiskárna dosažitelná lokálně, přepínač v hlavičce ukazuje **`LAN`** (WebRTC + přímé HTTP/WS).
   - Mimo domácí síť se přepne na **`CF`** (HTTPS/WSS přes Cloudflare + CF Snapshot).
   - Přepnout mezi `LAN` a `CF` můžete kdykoli i ručně kliknutím na štítek v horní liště.

> **Doporučení pro Cloudflare Access:** Pokud si před samotné Web UI (`https://klipper.mojedomeny.cz`) nasadíte Cloudflare Access (přihlášení v prohlížeči), pak Web UI na TrueNAS komunikuje s tiskárnou lokálně po LAN a zvenku jste chráněni přihlášením Cloudflare Access bez nutnosti vystavovat samotný Moonraker port do internetu.

---

## Nasazení Web UI v Dockeru a TrueNAS SCALE

Webová aplikace (`:web`) běží v samostatném kontejneru postaveném na `eclipse-temurin:17-jre` (~480 MB).

### Varianta 1: Nasazení hotového image z GitHub Container Registry (doporučeno)

Soubor [web/docker-compose.yml](web/docker-compose.yml) je připravený pro Docker Compose i TrueNAS SCALE (**Apps → Discover Apps → Custom App → Install via YAML**):

```yaml
services:
  klippercontrol-web:
    image: ghcr.io/veisen/klippercontrol-web:latest
    restart: unless-stopped
    # Host síť zajistí přímý přístup na tiskárny v LAN (Moonraker, Shelly, MQTT, WebRTC)
    network_mode: host
    environment:
      KLIPPER_WEB_PORT: "8080"
      KLIPPER_DATA_DIR: "/data"
      TZ: "Europe/Prague"
    volumes:
      # Na TrueNAS SCALE uprav levou stranu na cestu ke svému datasetu:
      # - /mnt/tank/apps/klippercontrol/data:/data
      - klippercontrol_data:/data

volumes:
  klippercontrol_data:
```

- Po spuštění je rozhraní dostupné na `http://<IP-serveru>:8080`.
- Pokud je port `8080` obsazený jinou službou, změňte `KLIPPER_WEB_PORT` (např. `"8095"`).
- Pokud je balíček na GHCR **Private**, buď ho přepněte v *Package settings → Change visibility → Public* (zdrojový kód repozitáře může zůstat Private), nebo se na TrueNAS přihlaste v **System → Shell** pomocí **Classic PAT** s právem `read:packages`:
  ```bash
  echo "TVUJ_GITHUB_TOKEN" | sudo docker login ghcr.io -u Veisen --password-stdin
  ```

### Varianta 2: Lokální build Docker image

Z kořenového adresáře repozitáře:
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
| `KLIPPER_WEB_PORT` | `8080` | HTTP port vestavěného Ktor serveru (lze přepsat i argumentem `--port=8080` nebo proměnnou `PORT`). |
| `KLIPPER_DATA_DIR` | dle OS (`/data` v Dockeru) | Složka pro ukládání konfigurace tiskáren, slotů filamentů a historie spotřeby energie. |

---

## Kompilace ze zdrojových kódů

### Požadavky
- **JDK 17** (Gradle wrapper s `foojay-resolver-convention` si pro Gradle daemon automaticky dohledá toolchain dle [gradle/gradle-daemon-jvm.properties](gradle/gradle-daemon-jvm.properties)).
- Pro Android (`:app`) a Wear OS (`:wear`): **Android SDK** s **API 37** (`compileSdk = 37`).
- Pro Web a Desktop stačí samotné JDK bez Android SDK.

### Příkazy pro kompilaci a spuštění

#### Web server (`:web`)
```bash
# Spuštění přímo z Gradle na portu 18080
./gradlew :web:run --args="--port=18080"

# Sestavení samostatné distribuce (web/build/install/web/bin/web)
./gradlew :web:installDist
```

#### Desktop (`:desktop`)
```bash
# Spuštění v dev režimu
./gradlew :desktop:run

# Přenosná distribuce pro aktuální OS (Windows / Linux / macOS)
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
Výstupní soubory najdete v `app/build/outputs/apk/release/` a `wear/build/outputs/apk/release/`.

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
git tag v1.0.0
git push origin v1.0.0
```
Pushnutí tagu `v*` automaticky spustí všechna 3 workflow, nahraje otagovaný Docker image na `ghcr.io` a vytvoří na GitHubu **Release** se soubory pro **Android, Wear OS, Windows, Linux i macOS** ke stažení.
