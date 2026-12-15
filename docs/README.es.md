# KlipperControl

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](../LICENSE)
[![Release](https://img.shields.io/badge/Release-v1.3.5-emerald.svg)](https://github.com/Veisen/KlipperControl/releases/tag/v1.3.5)

🌐 **Idioma:** [Čeština](../README.md) | [English](README.en.md) | [Deutsch](README.de.md) | [Polski](README.pl.md) | **Español** | [Français](README.fr.md) | [中文](README.zh.md)

Suite de clientes multiplataforma para controlar y monitorizar impresoras 3D con **Klipper / Moonraker** — con soporte completo para impresoras multi-cabezal (como **Snapmaker U1** con `AFC_lane`, `filament_detect`, `lane_data` y RFID), acceso remoto mediante **Snapmaker Cloud (AWS IoT MQTT)** y **Cloudflare Tunnel**, **OrcaSlicer** integrado e impresoras estándar de un solo extrusor.

El repositorio incluye **4 módulos cliente + módulos compartidos de slicer** con la misma arquitectura, temas y formato completo de copia de seguridad JSON:
- **Android (`:app`)** — Jetpack Compose, Material 3, aplicación completa para **Android Auto** (con cámara WebRTC y cambio LAN / CF / SM Cloud), widget multimedia Coolwalk, widgets de pantalla de inicio, OrcaSlicer integrado (`:slicer`, `:slicer-profiles`) y servicio en segundo plano.
- **Desktop (`:desktop`)** — aplicación nativa para Windows, Linux y macOS (Compose Desktop + WebRTC + JavaFX + icono en la bandeja del sistema con estado de conexión + Snapmaker Cloud).
- **Wear OS (`:wear`)** — aplicación para relojes inteligentes (Wear Compose M3, Tile, widget Glance, comunicación a través del móvil incl. SM Cloud o directamente por LAN / Cloudflare).
- **Web / PWA (`:web`)** — servidor independiente en Kotlin + Ktor con interfaz web adaptable, PWA instalable, OrcaSlicer headless, soporte para Snapmaker Cloud y proxy integrado para cámara e interfaz web ampliada de la impresora (ideal para Docker / TrueNAS SCALE / Raspberry Pi).

---

## Índice

1. [Capturas de pantalla](#capturas-de-pantalla)
2. [Funciones principales](#funciones-principales)
3. [Android Auto (UI completa + WebRTC + Coolwalk)](#android-auto)
4. [Arquitectura del proyecto](#arquitectura-del-proyecto)
5. [Cloudflare Tunnel (CF) – Acceso remoto](#cloudflare-tunnel-cf--acceso-remoto)
6. [Despliegue de Web UI con Docker y TrueNAS SCALE](#despliegue-de-web-ui-con-docker-y-truenas-scale)
7. [Instalación en Android y Android Auto](#instalación-en-android-y-android-auto)
8. [Compilación desde el código fuente](#compilación-desde-el-código-fuente)
9. [Compilaciones automáticas con GitHub Actions](#compilaciones-automáticas-con-github-actions)
10. [Licencia](#licencia)

---

## Capturas de pantalla

### Web / PWA – Panel de la impresora (Dashboard)
Progreso de impresión en vivo, barra de progreso, ETA con hora de finalización, gráfico de temperaturas, control de enchufe inteligente (Shelly/MQTT) con *Auto-OFF tras enfriamiento*, cámara en directo, Live Tuning y Acciones rápidas — con orden y visibilidad personalizables de las tarjetas.

![KlipperControl Web Dashboard](images/web-dashboard.png)

### Cabezales multi-toolhead y filamentos (Snapmaker U1 y extrusor único)
Lectura automática de material, subtipo, color, temperatura preestablecida y RFID desde los slots (`print_task_config`, `AFC_lane`, `filament_detect`, `lane_data`), escritura de cambios mediante macros `SET_MATERIAL` / `SET_COLOR`, y carga/descarga de filamento. En impresoras de un solo extrusor los ajustes de los slots se guardan localmente.

![Cabezales y filamentos](images/web-heads.png)

### Control, ventiladores, iluminación y Live Tuning
Homing, movimiento por pasos X/Y/Z, extrusión/retracción, vista de todos los ventiladores incluidos los automáticos (`heater_fan`, `controller_fan`, `temperature_fan`, lectura en `RPM`, etiqueta `AUTO`), control de brillo de luces y ajuste en tiempo real (`Z-offset`, velocidad, flujo, flujo volumétrico en `mm³/s`, Pressure Advance, límites de Velocity/Accel, Min Cruise Ratio y Firmware Retraction).

![Control de la impresora](images/web-control.png)

### Gestor de archivos, historial de impresiones y consumo, PWA móvil y Wear OS
| Gestor de archivos (`gcodes`, `config`, `timelapse`, `logs`) | Historial de impresiones y coste eléctrico |
| :---: | :---: |
| ![Archivos](images/web-files.png) | ![Historial y consumo](images/web-history.png) |

| PWA móvil | Widget Wear OS |
| :---: | :---: |
| ![PWA móvil](images/web-mobile.png) | ![Widget Wear OS](images/wear-widget.png) |

---

## Funciones principales

- **Dashboard personalizable (`Impresora`)** — en *Ajustes* puedes reordenar las tarjetas o activar/desactivar cada una (Cámara, Progreso de impresión, Cabezales y cama, Energía, Gráfico de temperaturas, Live Tuning, Sensores, Acciones rápidas, Consola). Se equilibra automáticamente en 2 columnas en pantallas anchas (Horizontal, Tablet, Desktop, Web, Android Auto) y se guarda en la copia JSON.
- **Múltiples impresoras y Flota** — cambio rápido de perfil y vista *Flota* con el estado en vivo de todas las impresoras y sus enchufes inteligentes en un solo lugar.
- **Cámara de baja latencia y control V4L2** — soporte para **WebRTC** (`camera-streamer`, `go2rtc` / WHEP), flujos **MJPEG** con FPS configurable (`/webcam/stream.mjpg?fps=...`), **Cloudflare MJPEG y snapshots**, **snapshots cifrados de Snapmaker Cloud** (incl. Android Auto y widgets), pantalla remota de la impresora (`/screen/`) y ajustes V4L2 de cámara (`/webcam/control`).
- **Live Tuning y Telemetría** — velocidad en tiempo real (`mm/s` + `req`), flujo volumétrico (`mm³/s`), altura `Z`, ajuste fino `Z-Offset`, `Velocidad` (M220), `Flujo` (M221), `Max Velocity / Accel / Min Cruise Ratio / Accel to Decel / SCV`, `Pressure Advance` y `Firmware Retraction`.
- **Acciones rápidas y calibración** — `Home (G28)`, `Bed Mesh`, `EDDYng Tap` (`PROBE_EDDY_NG_TAP`), `Calibración PID`, `Desacoplar cabezal`, `Motores OFF`, `SAVE_CONFIG`.
- **Exclude Object (Excluir objetos)** — mapa 2D interactivo de la cama para seleccionar y excluir objetos fallidos durante la impresión (con diseño adaptable en Android Auto).
- **Enchufe inteligente y medición eléctrica** — integración con **Shelly** (HTTP local y URL remota CF) y **MQTT** (ej. Tasmota / Zigbee2MQTT), apagado automático tras enfriarse el hotend (*Auto-OFF*), estadísticas mensuales en `kWh` y coste + alertas de límite de potencia.
- **Snapmaker Cloud (`SM Cloud` vía AWS IoT MQTT)** — tercer modo de conexión junto a `LAN` y `CF` en todas las plataformas (Android, Android Auto, Desktop, Web y Wear OS a través del teléfono): inicio de sesión en Snapmaker (Global / CN), detección y vinculación de impresoras, telemetría en vivo, snapshots de cámara cifrados con AES-256-CBC, historial de impresiones, subida/descarga de G-code, miniaturas, Job Queue, Spoolman, DragonBreath y macros Multi-ACE; las funciones exclusivamente HTTP (vista previa 2D, pestaña FW, descarga de logs) se ocultan y protegen automáticamente en modo SM Cloud.
- **DragonBreath / Panda Breath** — monitorización en vivo de temperatura de cámara, calentador PTC, humedad, VOC, demanda de potencia y control de temperatura objetivo y filtro vía LAN, CF y Snapmaker Cloud.
- **OrcaSlicer integrado y Multi-ACE Preflight** — modos *Quick* y *Full*, vista previa 3D de STL/3MF/OBJ y trayectorias G-code, sincronización de perfiles y cabezales desde Klipper y comprobación automática de filamentos antes de imprimir.
- **Cambio automático LAN ↔ Cloudflare** — detecta automáticamente si la red LAN local está accesible; en casa usa WebRTC/WS directo y fuera de casa cambia sin cortes a Cloudflare Tunnel HTTPS con MJPEG o Snapshots configurables (los perfiles activos en `SM Cloud` nunca se sobrescriben).
- **Archivos G-code y miniaturas** — exploración de `gcodes`, `config`, `timelapse` y `logs`, miniaturas de modelos, búsqueda, ordenación, borrado/movimiento por lotes, editor de configuración y subida con impresión directa.
- **Consola y Macros** — terminal G-code interactivo con historial de comandos y botones rápidos de macros.
- **Wear OS y Widgets** — aplicación dedicada para reloj, Tile, widget Glance y widgets para la pantalla de inicio de Android.
- **7 idiomas (+ paquetes propios), Plugins, Temas y Copia completa** — `Čeština`, `English`, `Deutsch`, `Polski`, `Español`, `Français`, `中文`, paquetes de idioma y plugins personalizados, temas seleccionables y exportación/importación JSON completa entre Android, Desktop y Web (incluidos perfiles, modo de conexión, sesión Snapmaker Cloud, tema, modo slicer, tarjetas del dashboard, filamentos, energía, opciones Multi-ACE, idiomas y plugins).

---

## Android Auto

La aplicación Android (`:app`) ofrece **dos modos para Android Auto**, compatibles tanto en red **LAN** local como de forma remota mediante **Cloudflare Tunnel**:

### 1. Aplicación completa en la pantalla del coche (`KlipperCarAppService` + `CarFullAppScreen`)
Mediante `CarAppService` (`NavigationTemplate` + `SurfaceCallback` + `VirtualDisplay`), KlipperControl renderiza la interfaz adaptable completa de Compose directamente en la pantalla del vehículo, sin las estrictas limitaciones de las plantillas estándar:
- **Mismas funciones que en el teléfono:**
  - **Impresora:** Progreso de impresión (tarjeta compacta con `Pause / Resume / Cancel / Exclude / STOP`), **cámara en vivo WebRTC / MJPEG / CF Snapshot**, Gráfico de temperaturas, Cabezales y cama, Energía y Auto-OFF, Live Tuning, Sensores, Acciones rápidas.
  - **Archivos:** explorar `gcodes` / `config` / `timelapse` / `logs`, filtrar, ordenar, ver miniaturas e iniciar impresiones con confirmación.
  - **Control, Consola y Macros, Cabezales y Filamentos, FW / Pantalla, Historial y Consumo, Ajustes.**
- **Optimizado para la pantalla del coche y Coolwalk:**
  - Se adapta dinámicamente al ancho de pantalla (2 columnas equilibradas a pantalla completa vs. vista compacta en pantalla dividida Coolwalk).
  - Barra lateral dedicada con botones para desplazarse fácilmente (`Arriba / Abajo`) y `Atrás`.
  - Diálogo 2D adaptable **Exclude Object** (mapa + lista de objetos lado a lado en pantallas anchas, vista compacta en pantalla dividida).
  - Reproducción de cámara WebRTC directamente en el coche y funcionamiento fiable incluso con la pantalla del teléfono bloqueada.

| Android Auto – Pantalla completa | Android Auto – Pantalla dividida Coolwalk |
| :---: | :---: |
| ![Android Auto Pantalla completa](images/aa-fullscreen.png) | ![Android Auto Pantalla dividida Coolwalk](images/aa-coolwalk.png) |

### 2. Widget multimedia Coolwalk (`KlipperCarMediaService` / `CarMediaBridge`)
Modo opcional en los ajustes de Android que convierte la tarjeta multimedia de **Android Auto Coolwalk** en un widget de progreso de impresión en vivo:
- **Snapshot de cámara (cada 5 s):** muestra la última imagen JPEG con insignia de `%` y temperaturas (o un indicador circular de `%` si los snapshots están desactivados).
- **Controles en la tarjeta:** *Actualizar snapshot*, *Pause / Resume* y *Siguiente* para alternar entre impresoras.

---

## Arquitectura del proyecto

```mermaid
flowchart LR
    subgraph Clients["Aplicaciones cliente"]
        APP["Android (:app)\n+ Android Auto + Widgets"]
        WEAR["Wear OS (:wear)\n+ Tile + Widget"]
        DESK["Desktop (:desktop)\nWin / Linux / macOS"]
        WEB["Web / PWA (:web)\nKtor + Vanilla JS"]
    end

    subgraph Network["Conectividad (LAN / CF / SM Cloud)"]
        LAN["LAN local\nHTTP / WS / WebRTC"]
        CF["Cloudflare Tunnel\nHTTPS / WSS / Snapshot"]
        SMC["Snapmaker Cloud\nAWS IoT MQTT RPC"]
    end

    subgraph Printer["Impresora y periféricos"]
        MR["Moonraker :7125\n(API Klipper + Archivos)"]
        CAM["Cámara\n(WebRTC / MJPEG / Snapshot)"]
        PWR["Shelly / MQTT\n(Enchufe + Consumo)"]
    end

    APP & DESK & WEB --> LAN & CF & SMC
    WEAR -->|"Bluetooth / DataLayer"| APP
    WEAR -->|"Directo"| LAN & CF
    LAN & CF --> MR & CAM & PWR
    SMC --> MR
```

### Estructura de directorios

```text
KlipperControl/
├── app/                     # Android + Android Auto + Widgets + sincronización Wear
├── desktop/                 # Compose Desktop (Windows, Linux, macOS)
├── slicer/                  # Motor OrcaSlicer integrado, vista 3D y Klipper sync
├── slicer-profiles/         # Perfiles Orca de GitHub e integración CLI
├── wear/                    # Wear OS (Tile, Glance Widget, App)
├── web/                     # Servidor Web / PWA (Ktor) + headless Orca + Dockerfile
├── docs/                    # Traducciones de README y capturas (docs/images/)
└── .github/workflows/       # GitHub Actions (Web Docker, Desktop, Android y Wear)
```

---

## Cloudflare Tunnel (CF) – Acceso remoto

KlipperControl permite acceso remoto seguro fuera de la red local mediante **Cloudflare Tunnel (`cloudflared`)** sin abrir puertos en el router.

### 1. Crear el túnel y el token de `cloudflared`
1. En **Cloudflare Zero Trust**, abre **Networks → Tunnels → Create a tunnel** y elige el conector **Cloudflared**.
2. Nombra el túnel (ej. `klipper-home`) y copia el **Tunnel Token** generado (o el comando de instalación para Linux/Raspberry Pi/Docker):
   ```bash
   # Linux / Raspberry Pi (instalar como servicio del sistema)
   sudo cloudflared service install <TU_TOKEN_DEL_TUNEL_CLOUDFLARED>
   ```
   ```yaml
   # O mediante Docker Compose (ej. en TrueNAS SCALE / NAS)
   services:
     cloudflared:
       image: cloudflare/cloudflared:latest
       restart: unless-stopped
       network_mode: host
       command: tunnel --no-autoupdate run --token <TU_TOKEN_DEL_TUNEL_CLOUDFLARED>
   ```
3. En **Public Hostnames**, asigna tus subdominios públicos a los destinos locales en LAN:

| Servicio | Ejemplo de URL pública | Destino interno en LAN | Notas |
| :--- | :--- | :--- | :--- |
| **Moonraker + Cámara** | `https://u1.tudominio.com` | `http://192.168.1.167:80` *(o `:7125`)* | Si nginx enruta `/` a la UI, `/server`, `/printer`, `/websocket` a Moonraker `:7125` y `/webcam/` a la cámara, una sola URL sirve para todo incluidos los snapshots CF. |
| **Enchufe Shelly** *(opcional)* | `https://shelly-u1.tudominio.com` | `http://192.168.1.245:80` | Permite encender/apagar la impresora y consultar el consumo de forma remota. |
| **KlipperControl Web** *(opcional)* | `https://klipper.tudominio.com` | `http://127.0.0.1:8080` | Expone la Web UI en navegador desde cualquier lugar; se puede proteger con **Cloudflare Access** (email/OTP). |

> **Consejo para cámara por Cloudflare:** WebRTC a través de internet suele fallar tras NAT/cortafuegos sin servidor TURN y MJPEG satura el túnel. En modo **CF**, KlipperControl cambia automáticamente a **CF Snapshot** (descarga periódica de `/webcam/?action=snapshot` por HTTPS; intervalo configurable en *Ajustes*, por defecto `600 ms`).

### 2. Crear y usar `CF / Bearer Token` (proteger la URL pública)
No dejes la URL pública de Moonraker (`u1.tudominio.com`) abierta sin autenticación. En modo **CF**, KlipperControl envía en cada petición HTTPS y WebSocket la cabecera **`Authorization: Bearer <token>`** (o **`Authorization: Basic <base64>`** si el valor empieza por `Basic `).

#### Paso A: Generar un token aleatorio seguro
```bash
# Linux / macOS / Git Bash
openssl rand -hex 32
```
```powershell
# Windows PowerShell
-join ((1..32) | ForEach-Object { '{0:x2}' -f (Get-Random -Maximum 256) })
```

#### Paso B: Validar el token en Cloudflare o en Nginx
- **Opción 1: Regla personalizada en Cloudflare WAF *(sin tocar la impresora)***
  1. En el panel de Cloudflare para tu dominio ve a **Security → WAF → Custom rules → Create rule**.
  2. Introduce la expresión (*Edit expression*):
     ```text
     (http.host eq "u1.tudominio.com" and not any(http.request.headers["authorization"][*] eq "Bearer TU_TOKEN_GENERADO"))
     ```
     *(Si también expones Shelly, añade `or http.host eq "shelly-u1.tudominio.com"`.)*
  3. Selecciona la acción **Block**.
  > **Nota sobre Cloudflare Access en APIs:** No pongas una pantalla interactiva de *Cloudflare Access* delante de `u1.tudominio.com` (redirige las peticiones API/WebSocket a una página HTML de inicio de sesión). Usa *Cloudflare Access* para la interfaz web **KlipperControl Web** (`klipper.tudominio.com`) y protege el host de la API con **WAF Custom Rule** (`Bearer`) o Nginx abajo.

- **Opción 2: Validar directamente en Nginx de la impresora *(o proxy LAN)***
  ```nginx
  # Permite acceso solo con un token Bearer válido
  if ($http_authorization != "Bearer TU_TOKEN_GENERADO") {
      return 401;
  }
  ```
  *(Opcionalmente usa `auth_basic` en Nginx e introduce `Basic <base64(usuario:contraseña)>` en KlipperControl.)*

### 3. Ajustes CF en el perfil de impresora
En **Ajustes** para tu impresora, configura:
1. **Host / IP** y **Puerto** — dirección local en LAN (ej. `192.168.1.167`, puerto `7125`).
2. **Cloudflare / Remote URL** — ej. `https://u1.tudominio.com`.
3. **CF / Bearer Token** *(opcional)* — pega el token generado (sin `Bearer `, se añade automáticamente; para Basic Auth usa `Basic <base64>`).
4. **Shelly Cloudflare URL** *(opcional)* — URL remota del enchufe inteligente.
5. **Cambio automático LAN / Cloudflare** — comprueba la disponibilidad de `Host:Puerto` cada 15 s y alterna automáticamente entre **`LAN`** y **`CF`** (también se puede cambiar manualmente en la barra superior).

---

## Despliegue de Web UI con Docker y TrueNAS SCALE

El módulo web (`:web`) se ejecuta en un contenedor independiente basado en `eclipse-temurin:17-jre`.

### Opción 1: Imagen precompilada desde GitHub Container Registry (Recomendado)

[web/docker-compose.yml](../web/docker-compose.yml) está listo para Docker Compose y TrueNAS SCALE (**Apps → Discover Apps → Custom App → Install via YAML**):

```yaml
services:
  klippercontrol-web:
    image: ghcr.io/<usuario-github>/klippercontrol-web:latest
    container_name: klippercontrol-web
    restart: unless-stopped
    network_mode: host
    environment:
      KLIPPER_WEB_PORT: "8080"
      KLIPPER_DATA_DIR: "/data"
      TZ: "Europe/Madrid"
    volumes:
      - ./data:/data
```

- Accede a la Web UI en `http://<IP-del-servidor>:8080`.
- En TrueNAS SCALE, asigna el lado izquierdo de `volumes` a la ruta de tu dataset (ej. `/mnt/tank/apps/klippercontrol/data:/data`).
- Si el paquete GHCR es **Private**, inicia sesión con un Classic PAT con permiso `read:packages`:
  ```bash
  echo "TU_GITHUB_TOKEN" | sudo docker login ghcr.io -u <usuario-github> --password-stdin
  ```

### Opción 2: Compilación local de la imagen Docker

```bash
docker build -f web/Dockerfile -t klippercontrol-web:latest .
docker run -d --name klippercontrol-web --network host \
  -e KLIPPER_WEB_PORT=8080 \
  -e KLIPPER_DATA_DIR=/data \
  -v klippercontrol_data:/data \
  klippercontrol-web:latest
```

### Variables de entorno (`:web`)

| Variable | Por defecto | Descripción |
| :--- | :--- | :--- |
| `KLIPPER_WEB_PORT` | `8080` | Puerto HTTP del servidor Ktor integrado (también se puede pasar `--port=8080`). |
| `KLIPPER_DATA_DIR` | según SO (`/data` en Docker) | Carpeta donde se guardan perfiles de impresoras, slots de filamento e historial eléctrico. |

---

## Instalación en Android y Android Auto

### 1. Instalación estándar del APK
Descarga `app-release.apk` desde GitHub Releases (o compílalo más abajo) e instálalo en tu teléfono.

### 2. Habilitar Android Auto (fuera de Google Play)
Por defecto, Android Auto oculta las aplicaciones que no provienen de Google Play Store. Para mostrar **KlipperControl** en Android Auto:
1. En el teléfono, abre **Ajustes → Android Auto**.
2. Desplázate hasta **Versión** y púlsala **10 veces** para activar el modo de desarrollador.
3. Abre el menú superior derecho **⋮ → Ajustes de desarrollador** y marca **Orígenes desconocidos** (*Unknown sources*).
4. **Instalación por ADB (recomendado):** instalar mediante ADB especificando Google Play como instalador evita automáticamente las restricciones de orígenes desconocidos:
   ```bash
   adb install -r -i com.android.vending app/build/outputs/apk/release/app-release.apk
   ```

---

## Compilación desde el código fuente

### Requisitos previos
- **JDK 17+** (la toolchain de Gradle se resuelve automáticamente mediante [gradle/gradle-daemon-jvm.properties](../gradle/gradle-daemon-jvm.properties) y `foojay-resolver-convention`).
- Para Android (`:app`) y Wear OS (`:wear`): **Android SDK API 37** (`compileSdk = 37`, `minSdk = 28` en móvil / `minSdk = 30` en Wear OS).
- Para Web (`:web`) y Desktop (`:desktop`): solo se necesita JDK (no requiere Android SDK).

### Comandos de compilación y ejecución

#### Servidor Web (`:web`)
```bash
# Ejecutar directamente con Gradle en el puerto 18080
./gradlew :web:run --args="--port=18080"

# Crear distribución independiente (web/build/install/web/bin/web y web/build/distributions/web.zip)
./gradlew :web:installDist :web:distZip
```

#### Desktop (`:desktop`)
```bash
# Ejecutar en modo desarrollo
./gradlew :desktop:run

# Paquete portable con JRE incluido (Windows / Linux / macOS)
./gradlew :desktop:createReleaseDistributable

# Instaladores nativos (ejecutar en el sistema operativo destino)
./gradlew :desktop:packageReleaseMsi     # Windows (.msi)
./gradlew :desktop:packageReleaseExe     # Windows (.exe)
./gradlew :desktop:packageReleaseDeb     # Linux (.deb)
./gradlew :desktop:packageReleaseDmg     # macOS (.dmg)
```

#### Android (`:app`) y Wear OS (`:wear`)
```bash
# APKs de depuración
./gradlew :app:assembleDebug :wear:assembleDebug

# APKs de lanzamiento (firmados con clave debug para sideload directo)
./gradlew :app:assembleRelease :wear:assembleRelease
```
Los APKs generados quedan en `app/build/outputs/apk/release/` y `wear/build/outputs/apk/release/`.

#### Compilar todas las plataformas a la vez
```bash
./gradlew :app:assembleRelease :desktop:createReleaseDistributable :web:installDist :web:distZip
```
*(En Windows usa `.\gradlew.bat` en lugar de `./gradlew`. También hay configuraciones de ejecución listas en Android Studio: **Desktop (Debug/Release/Build EXE)**, **Web Server (:8080)**, **Web (Build)** y **Build All (App + Desktop + Web)**.)*

---

## Compilaciones automáticas con GitHub Actions

En [.github/workflows](../.github/workflows) hay 3 flujos de trabajo configurados:

| Workflow | Archivo | Artefactos | Disparador |
| :--- | :--- | :--- | :--- |
| **Web Docker Image (GHCR)** | [web-docker.yml](../.github/workflows/web-docker.yml) | Imagen Docker multi-arq (`linux/amd64`, `linux/arm64`) en `ghcr.io` | Push a `main`/`master` (`web/**`), tag `v*`, manual |
| **Desktop Release** | [desktop-release.yml](../.github/workflows/desktop-release.yml) | Windows `.zip`, Linux `.deb` + `.tar.gz`, macOS `.dmg` | Push a `main`/`master` (`desktop/**`), tag `v*`, manual |
| **Android & Wear OS Release** | [android-wear-release.yml](../.github/workflows/android-wear-release.yml) | Android `.apk` + Wear OS `.apk` | Push a `main`/`master` (`app/**`, `wear/**`), tag `v*`, manual |

### Publicar una nueva versión multiplataforma
```bash
git tag v1.3.5
git push origin v1.3.5
```
Al subir un tag `v*`, se ejecutan automáticamente los 3 flujos de trabajo, se publica la imagen Docker etiquetada en `ghcr.io` y se crea una **Release** en GitHub con los binarios listos para descargar para **Android, Wear OS, Windows, Linux y macOS**.

---

## Licencia

Este proyecto está bajo la licencia **GNU General Public License v3.0 (GPL-3.0)** — consulta el archivo [LICENSE](../LICENSE) para más detalles.

> **Aviso:** Este software se proporciona *"tal cual"* (AS IS), sin garantía de ningún tipo. El control de calentadores y piezas móviles de una impresora 3D se realiza bajo tu propia responsabilidad.
