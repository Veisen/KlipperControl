# KlipperControl

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](../LICENSE)
[![Release](https://img.shields.io/badge/Release-v1.3.5-emerald.svg)](https://github.com/Veisen/KlipperControl/releases/tag/v1.3.5)

🌐 **Język:** [Čeština](../README.md) | [English](README.en.md) | [Deutsch](README.de.md) | **Polski** | [Español](README.es.md) | [Français](README.fr.md) | [中文](README.zh.md)

Wieloplatformowy zestaw aplikacji klienckich do zarządzania i monitorowania drukarek 3D z firmwarem **Klipper / Moonraker** — z pełnym wsparciem dla drukarek wielogłowicowych (np. **Snapmaker U1** z `AFC_lane`, `filament_detect`, `lane_data` i RFID), zdalnym dostępem przez **Snapmaker Cloud (AWS IoT MQTT)** i **Cloudflare Tunnel**, wbudowanym **OrcaSlicerem** oraz klasycznych drukarek jednogłowicowych.

Repozytorium zawiera **4 moduły klienckie + współdzielone moduły slicera** dzielące logikę, motywy i pełny format kopii zapasowej JSON:
- **Android (`:app`)** — Jetpack Compose, Material 3, pełnoprawna aplikacja **Android Auto** (z kamerą WebRTC i przełączaniem LAN / CF / SM Cloud), widżet Coolwalk, widżety ekranu głównego, wbudowany OrcaSlicer (`:slicer`, `:slicer-profiles`) i usługa w tle.
- **Desktop (`:desktop`)** — natywna aplikacja dla Windows, Linux i macOS (Compose Desktop + WebRTC + JavaFX + ikona w zasobniku ze statusem połączenia + Snapmaker Cloud).
- **Wear OS (`:wear`)** — aplikacja na zegarek (Wear Compose M3, kafelki Tile, widżet Glance, komunikacja przez telefon w tym SM Cloud oraz bezpośrednio przez LAN / Cloudflare).
- **Web / PWA (`:web`)** — niezależny backend w Kotlinie + Ktor z responsywnym interfejsem webowym, instalowalną PWA, headless OrcaSlicerem, obsługą Snapmaker Cloud oraz wbudowanym proxy dla kamery i rozszerzonego web UI drukarki (idealne dla Docker / TrueNAS SCALE / Raspberry Pi).

---

## Spis treści

1. [Zrzuty ekranu](#zrzuty-ekranu)
2. [Główne funkcje](#główne-funkcje)
3. [Android Auto (Pełne UI + WebRTC + Coolwalk)](#android-auto)
4. [Architektura projektu](#architektura-projektu)
5. [Cloudflare Tunnel (CF) – zdalny dostęp](#cloudflare-tunnel-cf--zdalny-dostęp)
6. [Wdrożenie Web UI w Docker i TrueNAS SCALE](#wdrożenie-web-ui-w-docker-i-truenas-scale)
7. [Instalacja na Android i Android Auto](#instalacja-na-android-i-android-auto)
8. [Kompilacja ze źródeł](#kompilacja-ze-źródeł)
9. [Automatyczne buildy w GitHub Actions](#automatyczne-buildy-w-github-actions)
10. [Licencja](#licencja)

---

## Zrzuty ekranu

### Web / PWA – Ekran drukarki (Dashboard)
Podgląd druku na żywo, pasek postępu, ETA z godziną zakończenia, wykres temperatur, sterowanie inteligentnym gniazdkiem (Shelly/MQTT) z funkcją *Auto-OFF po ostygnięciu*, podgląd kamery, Live Tuning oraz Szybkie akcje — z możliwością zmiany kolejności i ukrywania kart.

![KlipperControl Web Dashboard](images/web-dashboard.png)

### Głowice wielonarzędziowe i filamenty (Snapmaker U1 i drukarki jednogłowicowe)
Automatyczny odczyt materiału, podtypu, koloru, temperatury i RFID ze slotów (`print_task_config`, `AFC_lane`, `filament_detect`, `lane_data`), zapis zmian przez makra `SET_MATERIAL` / `SET_COLOR`, ładowanie i rozładowywanie filamentu.

![Głowice i filamenty](images/web-heads.png)

### Sterowanie, wentylatory, oświetlenie i Live Tuning
Bazowanie (homing), ruch osi X/Y/Z, ekstruzja/retrakcja, podgląd wszystkich wentylatorów w tym automatycznych (`heater_fan`, `controller_fan`, `temperature_fan`, obroty `RPM`, znacznik `AUTO`), oświetlenie oraz strojenie podczas druku (`Z-offset`, prędkość, przepływ, przepływ objętościowy `mm³/s`, Pressure Advance, limity prędkości/przyspieszenia, Min Cruise Ratio i Firmware Retraction).

![Sterowanie drukarką](images/web-control.png)

### Menedżer plików, Historia druku i zużycia energii, Mobilna PWA i Wear OS
| Menedżer plików (`gcodes`, `config`, `timelapse`, `logs`) | Historia wydruków i koszty energii |
| :---: | :---: |
| ![Pliki](images/web-files.png) | ![Historia i energia](images/web-history.png) |

| Mobilna PWA | Wear OS Widget |
| :---: | :---: |
| ![Mobilna PWA](images/web-mobile.png) | ![Wear OS Widget](images/wear-widget.png) |

---

## Główne funkcje

- **Konfigurowalny Dashboard (`Drukarka`)** — w *Ustawieniach* możesz zmieniać kolejność kart i ukrywać niepotrzebne (Kamera, Postęp druku, Głowice i stół, Zasilanie, Wykres temperatur, Live Tuning, Czujniki, Szybkie akcje, Konsola). Układ automatycznie równoważy 2 kolumny na szerokich ekranach (Landscape, Tablet, Desktop, Web, Android Auto) i zapisuje się w kopii JSON.
- **Wiele drukarek i Flota** — szybkie przełączanie profili i okno *Flota* ze stanem wszystkich drukarek oraz gniazdek w jednym miejscu.
- **Kamera o niskim opóźnieniu i sterowanie V4L2** — obsługa **WebRTC** (`camera-streamer`, `go2rtc` / WHEP), **MJPEG** z regulowanym FPS (`/webcam/stream.mjpg?fps=...`), **Cloudflare MJPEG i snapshoty**, szyfrowane **snapshoty Snapmaker Cloud** (w tym Android Auto i widżety), zdalny ekran (`/screen/`) oraz ustawienia V4L2 kamery (`/webcam/control`).
- **Live Tuning i telemetria** — aktualna prędkość (`mm/s` + `req`), przepływ objętościowy (`mm³/s`), wysokość `Z`, `Z-Offset` babystepping, `Speed` (M220), `Flow` (M221), `Max Velocity / Accel / Min Cruise Ratio / Accel to Decel / SCV`, `Pressure Advance` i `Firmware Retraction`.
- **Szybkie akcje i kalibracja** — `Home (G28)`, `Bed Mesh`, `EDDYng Tap` (`PROBE_EDDY_NG_TAP`), `Strojenie PID`, `Odłóż głowicę`, `Wyłącz silniki`, `SAVE_CONFIG`.
- **Exclude Object (Wykluczanie obiektów)** — interaktywna mapa 2D stołu pozwalająca pominąć uszkodzony obiekt w trakcie druku (responsywna również w Android Auto).
- **Inteligentne gniazdko i pomiar energii** — integracja **Shelly** (lokalne HTTP i zdalne CF URL) oraz **MQTT** (np. Tasmota / Zigbee2MQTT), *Auto-OFF* po ostygnięciu, statystyki `kWh` i kosztów oraz alerty przekroczenia mocy.
- **Snapmaker Cloud (`SM Cloud` przez AWS IoT MQTT)** — trzeci tryb połączenia obok `LAN` i `CF` na wszystkich platformach (Android, Android Auto, Desktop, Web, Wear OS przez telefon): logowanie do konta Snapmaker (Global / CN), wykrywanie i parowanie drukarki, telemetria na żywo, szyfrowane AES-256-CBC snapshoty kamery, historia druku, wysyłanie/pobieranie G-code, miniatury, Job Queue, Spoolman, DragonBreath i makra Multi-ACE; funkcje czysto HTTP (podgląd 2D ścieżek, zakładka FW, pobieranie logów) są automatycznie ukrywane i bezpiecznie blokowane.
- **DragonBreath / Panda Breath** — podgląd na żywo temperatury komory, grzałki PTC, wilgotności, VOC, mocy grzania oraz sterowanie temperaturą docelową i filtrem przez LAN, CF i Snapmaker Cloud.
- **Wbudowany OrcaSlicer i Multi-ACE Preflight** — tryby *Quick* i *Full*, podgląd 3D STL/3MF/OBJ i ścieżek G-code, synchronizacja profili/głowic z Klippera oraz automatyczna kontrola dopasowania filamentów przed drukiem.
- **Automatyczne przełączanie LAN ↔ Cloudflare** — co 15 s sprawdza dostępność lokalnej sieci; w domu łączy się bezpośrednio z WebRTC, poza domem przełącza się na HTTPS Cloudflare z wyborem MJPEG lub snapshotów (aktywny tryb `SM Cloud` nie jest nadpisywany).
- **Pliki G-code i miniatury** — przeglądanie `gcodes`, `config`, `timelapse` i `logs`, podgląd miniatur, wyszukiwanie, sortowanie, akcje masowe, edycja plików konfiguracyjnych oraz wgrywanie z natychmiastowym startem druku.
- **Konsola i Makra** — terminal G-code z historią poleceń i szybkimi przyciskami makr.
- **Wear OS i Widżety** — dedykowana aplikacja na zegarek, Tile, Glance widget i widżety ekranu Androida.
- **7 języków (+ własne pakiety), Wtyczki, Motywy i Pełna kopia zapasowa** — `Čeština`, `English`, `Deutsch`, `Polski`, `Español`, `Français`, `中文`, własne pakiety językowe i wtyczki, wybór motywów oraz pełny eksport/import JSON między Androidem, Desktopem i Webem (w tym profile, tryb połączenia, sesja Snapmaker Cloud, motyw, tryb slicera, karty dashboardu, filamenty, energia, ustawienia Multi-ACE, języki i wtyczki).

---

## Android Auto

Aplikacja Android (`:app`) oferuje **dwa tryby działania w Android Auto**, działające zarówno w sieci **LAN**, jak i zdalnie przez **Cloudflare Tunnel**:

### 1. Pełna aplikacja na ekranie samochodu (`KlipperCarAppService` + `CarFullAppScreen`)
Dzięki `CarAppService` (`NavigationTemplate` + `SurfaceCallback` + `VirtualDisplay`) KlipperControl wyświetla na ekranie auta pełny, responsywny interfejs Compose bez ograniczeń standardowych szablonów:
- **Pełna funkcjonalność jak w telefonie:**
  - **Drukarka:** Postęp druku (`Pause / Resume / Cancel / Exclude / STOP`), **kamera na żywo (WebRTC / MJPEG / CF Snapshot)**, Wykres temperatur, Głowice i stół, Zasilanie i Auto-OFF, Live Tuning, Czujniki, Szybkie akcje.
  - **Pliki:** `gcodes` / `config` / `timelapse` / `logs`, filtry, sortowanie, miniatury i uruchamianie druku z potwierdzeniem.
  - **Sterowanie, Konsola i Makra, Głowice i Filamenty, FW / Ekran, Historia i Energia, Ustawienia.**
- **Optymalizacja dla ekranu auta i Coolwalk:**
  - Dostosowuje układ do szerokości ekranu (2 zrównoważone kolumny na pełnym ekranie vs. widok kompaktowy w podzielonym ekranie Coolwalk).
  - Boczny pasek z wygodnymi przyciskami przewijania (`Góra / Dół`) oraz `Wstecz`.
  - Responsywne okno **Exclude Object** z mapą 2D stołu i listą obiektów obok siebie.
  - Obsługa wideo WebRTC na żywo w samochodzie oraz stabilna praca nawet po zablokowaniu ekranu telefonu.

| Android Auto – Tryb pełnoekranowy | Android Auto – Coolwalk Split-screen |
| :---: | :---: |
| ![Android Auto Tryb pełnoekranowy](images/aa-fullscreen.png) | ![Android Auto Coolwalk Split-screen](images/aa-coolwalk.png) |

### 2. Widżet multimedialny Coolwalk (`KlipperCarMediaService` / `CarMediaBridge`)
Opcjonalna funkcja w ustawieniach Androida zamieniająca kartę odtwarzacza w **Android Auto Coolwalk** w widżet postępu druku:
- **Snapshot z kamery (co 5 s):** okładka karty z aktualnym obrazem, plakietką `%` i temperatur (lub kołowym wskaźnikiem `%`).
- **Sterowanie na karcie:** *Odśwież obraz*, *Pause / Resume* oraz zmiana drukarki przyciskiem *Dalej*.

---

## Architektura projektu

```mermaid
flowchart LR
    subgraph Clients["Aplikacje klienckie"]
        APP["Android (:app)\n+ Android Auto + Widżety"]
        WEAR["Wear OS (:wear)\n+ Tile + Widget"]
        DESK["Desktop (:desktop)\nWin / Linux / macOS"]
        WEB["Web / PWA (:web)\nKtor + Vanilla JS"]
    end

    subgraph Network["Połączenie (LAN / CF / SM Cloud)"]
        LAN["Sieć lokalna LAN\nHTTP / WS / WebRTC"]
        CF["Cloudflare Tunnel\nHTTPS / WSS / Snapshot"]
        SMC["Snapmaker Cloud\nAWS IoT MQTT RPC"]
    end

    subgraph Printer["Drukarka i peryferia"]
        MR["Moonraker :7125\n(Klipper API + Pliki)"]
        CAM["Kamera\n(WebRTC / MJPEG / Snapshot)"]
        PWR["Shelly / MQTT\n(Gniazdko + Pomiar)"]
    end

    APP & DESK & WEB --> LAN & CF & SMC
    WEAR -->|"Bluetooth / DataLayer"| APP
    WEAR -->|"Bezpośrednio"| LAN & CF
    LAN & CF --> MR & CAM & PWR
    SMC --> MR
```

### Struktura katalogów

```text
KlipperControl/
├── app/                     # Android + Android Auto + Widżety + Phone Wear sync
├── desktop/                 # Compose Desktop (Windows, Linux, macOS)
├── slicer/                  # Wbudowany silnik OrcaSlicer, podgląd 3D i Klipper sync
├── slicer-profiles/         # Profile Orca z GitHub i integracja CLI
├── wear/                    # Wear OS (Tile, Glance Widget, App)
├── web/                     # Serwer Web / PWA (Ktor) + headless Orca + Dockerfile
├── docs/                    # Tłumaczenia README i zrzuty ekranu (docs/images/)
└── .github/workflows/       # GitHub Actions (Web Docker, Desktop, Android & Wear)
```

---

## Cloudflare Tunnel (CF) – zdalny dostęp

KlipperControl umożliwia bezpieczny dostęp spoza domu przez **Cloudflare Tunnel (`cloudflared`)** bez przekierowywania portów na routerze.

### 1. Utworzenie tunelu i tokenu `cloudflared`
1. W **Cloudflare Zero Trust** przejdź do **Networks → Tunnels → Create a tunnel** i wybierz **Cloudflared**.
2. Nadaj nazwę (np. `klipper-home`) i skopiuj wygenerowany **Tunnel Token** (lub polecenie instalacji na Linux/Raspberry Pi/Docker):
   ```bash
   # Linux / Raspberry Pi (instalacja jako usługa systemowa)
   sudo cloudflared service install <TWOJ_TOKEN_TUNELU_CLOUDFLARED>
   ```
   ```yaml
   # Lub w Docker Compose (np. na TrueNAS SCALE / NAS)
   services:
     cloudflared:
       image: cloudflare/cloudflared:latest
       restart: unless-stopped
       network_mode: host
       command: tunnel --no-autoupdate run --token <TWOJ_TOKEN_TUNELU_CLOUDFLARED>
   ```
3. W zakładce **Public Hostnames** przypisz publiczne subdomeny do lokalnych usług w sieci LAN:

| Usługa | Przykładowy URL | Cel wewnętrzny w LAN | Uwagi |
| :--- | :--- | :--- | :--- |
| **Moonraker + Kamera** | `https://u1.twojadomena.pl` | `http://192.168.1.167:80` *(lub `:7125`)* | Jeśli nginx kieruje `/` na UI, `/server`, `/printer`, `/websocket` na Moonraker `:7125` oraz `/webcam/` na kamerę, wystarczy jeden adres URL wraz ze snapshotami CF. |
| **Gniazdko Shelly** *(opcjonalnie)* | `https://shelly-u1.twojadomena.pl` | `http://192.168.1.245:80` | Zdalne włączanie/wyłączanie i odczyt mocy poza domem. |
| **KlipperControl Web** *(opcjonalnie)* | `https://klipper.twojadomena.pl` | `http://127.0.0.1:8080` | Zdalny dostęp do Web UI w przeglądarce; można zabezpieczyć przez **Cloudflare Access** (logowanie e-mail/OTP). |

> **Wskazówka dotycząca kamery przez Cloudflare:** WebRTC w internecie bez serwera TURN często nie przechodzi przez NAT/firewall, a MJPEG obciąża tunel. Dlatego w trybie **CF** KlipperControl automatycznie używa **CF Snapshot** (`/webcam/?action=snapshot` po HTTPS, interwał domyślny `600 ms`).

### 2. Tworzenie i użycie `CF / Bearer Token` (zabezpieczenie publicznego URL)
Nie zostawiaj publicznego adresu Moonrakera (`u1.twojadomena.pl`) bez uwierzytelniania. W trybie **CF** KlipperControl wysyła przy każdym żądaniu HTTPS i WebSocket nagłówek **`Authorization: Bearer <token>`** (lub **`Authorization: Basic <base64>`**, jeśli wpisana wartość zaczyna się od `Basic `).

#### Krok A: Wygenerowanie silnego losowego tokenu
```bash
# Linux / macOS / Git Bash
openssl rand -hex 32
```
```powershell
# Windows PowerShell
-join ((1..32) | ForEach-Object { '{0:x2}' -f (Get-Random -Maximum 256) })
```

#### Krok B: Weryfikacja tokenu w Cloudflare lub Nginx
- **Wariant 1: Cloudflare WAF Custom Rule *(bez zmian na drukarce)***
  1. W panelu Cloudflare dla swojej domeny otwórz **Security → WAF → Custom rules → Create rule**.
  2. Wprowadź regułę (*Edit expression*):
     ```text
     (http.host eq "u1.twojadomena.pl" and not any(http.request.headers["authorization"][*] eq "Bearer TWOJ_WYGENEROWANY_TOKEN"))
     ```
     *(Jeśli udostępniasz też Shelly, dodaj analogicznie `or http.host eq "shelly-u1.twojadomena.pl"`.)*
  3. Jako akcję ustaw **Block**.
  > **Uwaga o Cloudflare Access przy API:** Nie umieszczaj interaktywnego logowania *Cloudflare Access* przed domeną API `u1.twojadomena.pl` (przekieruje żądania API/WebSocket na stronę logowania HTML). *Cloudflare Access* świetnie sprawdza się dla interfejsu przeglądarkowego **KlipperControl Web** (`klipper.twojadomena.pl`), natomiast API drukarki zabezpiecz przez **WAF Custom Rule** z tokenem `Bearer` lub w Nginx poniżej.

- **Wariant 2: Weryfikacja bezpośrednio w Nginx na drukarce *(lub proxy LAN)***
  ```nginx
  # Zezwala na dostęp tylko z poprawnym tokenem Bearer
  if ($http_authorization != "Bearer TWOJ_WYGENEROWANY_TOKEN") {
      return 401;
  }
  ```
  *(Alternatywnie użyj klasycznego `auth_basic` w Nginx, a w aplikacji wpisz `Basic <base64(użytkownik:hasło)>`.)*

### 3. Konfiguracja CF w profilu drukarki
W zakładce **Ustawienia** dla wybranej drukarki wpisz:
1. **Host / IP** i **Port** — adres LAN drukarki (np. `192.168.1.167`, port `7125`).
2. **Cloudflare / Remote URL** — np. `https://u1.twojadomena.pl`.
3. **CF / Bearer Token** *(opcjonalnie)* — wklej wygenerowany token (bez prefiksu `Bearer `, aplikacja doda go sama; dla Basic Auth wpisz `Basic <base64>`).
4. **Shelly Cloudflare URL** *(opcjonalnie)* — zdalny adres gniazdka.
5. **Automatyczne przełączanie LAN / Cloudflare** — co 15 s sprawdza dostępność `Host:Port` i przełącza między **`LAN`** a **`CF`** (można też przełączać ręcznie w górnym pasku).

---

## Wdrożenie Web UI w Docker i TrueNAS SCALE

Aplikacja webowa (`:web`) działa w kontenerze opartym na `eclipse-temurin:17-jre`.

### Wariant 1: Gotowy obraz z GitHub Container Registry (zalecane)

Plik [web/docker-compose.yml](../web/docker-compose.yml) jest gotowy dla Docker Compose oraz TrueNAS SCALE (**Apps → Discover Apps → Custom App → Install via YAML**):

```yaml
services:
  klippercontrol-web:
    image: ghcr.io/<uzytkownik-github>/klippercontrol-web:latest
    container_name: klippercontrol-web
    restart: unless-stopped
    network_mode: host
    environment:
      KLIPPER_WEB_PORT: "8080"
      KLIPPER_DATA_DIR: "/data"
      TZ: "Europe/Warsaw"
    volumes:
      - ./data:/data
```

- Interfejs dostępny pod adresem `http://<IP-serwera>:8080`.
- Na TrueNAS SCALE zmień lewą stronę `volumes` na ścieżkę do datasetu (np. `/mnt/tank/apps/klippercontrol/data:/data`).
- Jeśli obraz na GHCR jest prywatny (*Private*), zaloguj się tokenem Classic PAT (`read:packages`):
  ```bash
  echo "TWOJ_TOKEN_GITHUB" | sudo docker login ghcr.io -u <uzytkownik-github> --password-stdin
  ```

### Wariant 2: Lokalny build obrazu Docker

```bash
docker build -f web/Dockerfile -t klippercontrol-web:latest .
docker run -d --name klippercontrol-web --network host \
  -e KLIPPER_WEB_PORT=8080 \
  -e KLIPPER_DATA_DIR=/data \
  -v klippercontrol_data:/data \
  klippercontrol-web:latest
```

### Zmienne środowiskowe (`:web`)

| Zmienna | Domyślnie | Opis |
| :--- | :--- | :--- |
| `KLIPPER_WEB_PORT` | `8080` | Port HTTP serwera Ktor (można też podać `--port=8080`). |
| `KLIPPER_DATA_DIR` | zależnie od OS (`/data` w Dockerze) | Katalog na konfigurację drukarek, sloty filamentów i historię energii. |

---

## Instalacja na Android i Android Auto

### 1. Standardowa instalacja APK
Pobierz `app-release.apk` z GitHub Releases (lub skompiluj poniżej) i zainstaluj na telefonie.

### 2. Odblokowanie w Android Auto (poza Google Play)
Android Auto domyślnie ukrywa aplikacje spoza Sklepu Play. Aby **KlipperControl** pojawił się w aucie:
1. Otwórz w telefonie **Ustawienia → Android Auto**.
2. Stuknij **10×** w pozycję **Wersja**, aby włączyć tryb deweloperski.
3. W menu **⋮ → Ustawienia deweloperskie** zaznacz **Nieznane źródła**.
4. **Instalacja przez ADB (zalecana):** instalacja z flagą instalatora Sklepu Play omija blokadę nieznanych źródeł:
   ```bash
   adb install -r -i com.android.vending app/build/outputs/apk/release/app-release.apk
   ```

---

## Kompilacja ze źródeł

### Wymagania
- **JDK 17+** (toolchain Gradle jest dobierany automatycznie wg [gradle/gradle-daemon-jvm.properties](../gradle/gradle-daemon-jvm.properties)).
- Dla Android (`:app`) i Wear OS (`:wear`): **Android SDK API 37** (`compileSdk = 37`, `minSdk = 28` telefon / `minSdk = 30` Wear OS).
- Dla Web (`:web`) i Desktop (`:desktop`): samo JDK (bez Android SDK).

### Polecenia budowania i uruchamiania

#### Serwer Web (`:web`)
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

#### Android (`:app`) i Wear OS (`:wear`)
```bash
./gradlew :app:assembleDebug :wear:assembleDebug
./gradlew :app:assembleRelease :wear:assembleRelease
```
Gotowe pliki APK znajdziesz w `app/build/outputs/apk/release/` oraz `wear/build/outputs/apk/release/`.

#### Budowanie wszystkich platform naraz
```bash
./gradlew :app:assembleRelease :desktop:createReleaseDistributable :web:installDist :web:distZip
```
*(W systemie Windows użyj `.\gradlew.bat`. W Android Studio dostępne są także gotowe konfiguracje **Desktop**, **Web Server**, **Web (Build)** oraz **Build All (App + Desktop + Web)**.)*

---

## Automatyczne buildy w GitHub Actions

W katalogu [.github/workflows](../.github/workflows) znajdują się 3 pliki workflow:

| Workflow | Plik | Wynik | Wyzwalacz |
| :--- | :--- | :--- | :--- |
| **Web Docker Image (GHCR)** | [web-docker.yml](../.github/workflows/web-docker.yml) | Obraz Docker multi-arch (`linux/amd64`, `linux/arm64`) na `ghcr.io` | Push do `main`/`master` (`web/**`), tag `v*`, ręcznie |
| **Desktop Release** | [desktop-release.yml](../.github/workflows/desktop-release.yml) | Windows `.zip`, Linux `.deb` + `.tar.gz`, macOS `.dmg` | Push do `main`/`master` (`desktop/**`), tag `v*`, ręcznie |
| **Android & Wear OS Release** | [android-wear-release.yml](../.github/workflows/android-wear-release.yml) | Android `.apk` + Wear OS `.apk` | Push do `main`/`master` (`app/**`, `wear/**`), tag `v*`, ręcznie |

### Publikacja nowej wersji na wszystkie platformy naraz
```bash
git tag v1.3.5
git push origin v1.3.5
```
Wysłanie tagu `v*` uruchamia wszystkie 3 workflow, publikuje obraz Docker na `ghcr.io` i tworzy GitHub **Release** z paczkami dla **Android, Wear OS, Windows, Linux i macOS**.

---

## Licencja

Ten projekt jest udostępniany na licencji **GNU General Public License v3.0 (GPL-3.0)** — szczegóły w pliku [LICENSE](../LICENSE).

> **Wyłączenie odpowiedzialności:** Oprogramowanie jest dostarczane *"tak jak jest"* (AS IS), bez jakichkolwiek gwarancji. Sterowanie grzałkami i mechaniką drukarki 3D odbywa się na własne ryzyko użytkownika.
