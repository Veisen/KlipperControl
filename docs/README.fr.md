# KlipperControl

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](../LICENSE)
[![Release](https://img.shields.io/badge/Release-v1.3.5-emerald.svg)](https://github.com/Veisen/KlipperControl/releases/tag/v1.3.5)

🌐 **Langue :** [Čeština](../README.md) | [English](README.en.md) | [Deutsch](README.de.md) | [Polski](README.pl.md) | [Español](README.es.md) | **Français** | [中文](README.zh.md)

Suite client multiplateforme pour contrôler et surveiller les imprimantes 3D sous **Klipper / Moonraker** — avec prise en charge complète des imprimantes multi-têtes (telles que la **Snapmaker U1** avec `AFC_lane`, `filament_detect`, `lane_data` et RFID), l'accès à distance via **Snapmaker Cloud (AWS IoT MQTT)** et **Cloudflare Tunnel**, **OrcaSlicer** intégré ainsi que des imprimantes mono-extrudeur classiques.

Le dépôt comprend **4 modules clients + modules partagés de slicer** partageant la même architecture, les thèmes et le format JSON complet de sauvegarde :
- **Android (`:app`)** — Jetpack Compose, Material 3, application complète pour **Android Auto** (avec caméra WebRTC et bascule LAN / CF / SM Cloud), widget média Coolwalk, widgets d'écran d'accueil, OrcaSlicer intégré (`:slicer`, `:slicer-profiles`) et service en arrière-plan.
- **Desktop (`:desktop`)** — application native pour Windows, Linux et macOS (Compose Desktop + WebRTC + JavaFX + icône dans la barre système avec état de connexion + Snapmaker Cloud).
- **Wear OS (`:wear`)** — application pour montre connectée (Wear Compose M3, Tile, widget Glance, communication via le téléphone y compris SM Cloud ou directement en LAN / Cloudflare).
- **Web / PWA (`:web`)** — serveur autonome Kotlin + Ktor avec interface web réactive, PWA installable, OrcaSlicer headless, support Snapmaker Cloud et proxy intégré pour la caméra et l'interface web étendue de l'imprimante (idéal pour Docker / TrueNAS SCALE / Raspberry Pi).

---

## Sommaire

1. [Captures d'écran](#captures-décran)
2. [Fonctionnalités principales](#fonctionnalités-principales)
3. [Android Auto (UI complète + WebRTC + Coolwalk)](#android-auto)
4. [Architecture du projet](#architecture-du-projet)
5. [Cloudflare Tunnel (CF) – Accès à distance](#cloudflare-tunnel-cf--accès-à-distance)
6. [Déploiement Web UI avec Docker et TrueNAS SCALE](#déploiement-web-ui-avec-docker-et-truenas-scale)
7. [Installation sur Android et Android Auto](#installation-sur-android-et-android-auto)
8. [Compilation depuis les sources](#compilation-depuis-les-sources)
9. [Builds automatisés via GitHub Actions](#builds-automatisés-via-github-actions)
10. [Licence](#licence)

---

## Captures d'écran

### Web / PWA – Tableau de bord de l'imprimante
Progression d'impression en direct, barre d'avancement, ETA avec heure de fin exacte, graphique des températures, prise connectée (Shelly/MQTT) avec *Auto-OFF après refroidissement*, flux caméra en direct, Live Tuning et Actions rapides — avec ordre et visibilité des cartes personnalisables.

![KlipperControl Web Dashboard](images/web-dashboard.png)

### Têtes multi-toolhead et filaments (Snapmaker U1 & mono-extrudeur)
Lecture automatique du matériau, sous-type, couleur, température prédéfinie et RFID depuis les emplacements (`print_task_config`, `AFC_lane`, `filament_detect`, `lane_data`), écriture des modifications via les macros `SET_MATERIAL` / `SET_COLOR`, et chargement/déchargement du filament. Pour les imprimantes mono-extrudeur, les réglages des bobines sont stockés localement.

![Têtes et filaments](images/web-heads.png)

### Contrôle, ventilateurs, éclairage et Live Tuning
Homing, déplacement X/Y/Z, extrusion/rétraction, vue de tous les ventilateurs y compris automatiques (`heater_fan`, `controller_fan`, `temperature_fan`, vitesse en `RPM`, badge `AUTO`), réglage de la luminosité et ajustement en direct (`Z-offset`, vitesse, débit, débit volumique en `mm³/s`, Pressure Advance, limites Velocity/Accel, Min Cruise Ratio et Firmware Retraction).

![Contrôle de l'imprimante](images/web-control.png)

### Gestionnaire de fichiers, Historique et consommation, PWA mobile & Wear OS
| Gestionnaire de fichiers (`gcodes`, `config`, `timelapse`, `logs`) | Historique des impressions et coût électrique |
| :---: | :---: |
| ![Fichiers](images/web-files.png) | ![Historique et énergie](images/web-history.png) |

| PWA mobile | Widget Wear OS |
| :---: | :---: |
| ![PWA mobile](images/web-mobile.png) | ![Widget Wear OS](images/wear-widget.png) |

---

## Fonctionnalités principales

- **Tableau de bord personnalisable (`Imprimante`)** — réorganisez les cartes ou masquez/affichez chacune d'elles dans les *Paramètres* (Caméra, Progression, Têtes & Plateau, Alimentation, Graphique des températures, Live Tuning, Capteurs, Actions rapides, Console). S'équilibre automatiquement sur 2 colonnes sur grands écrans (Paysage, Tablette, Desktop, Web, Android Auto) et est inclus dans la sauvegarde JSON.
- **Multi-imprimantes & Flotte** — bascule rapide de profil et vue *Flotte* affichant l'état en direct de toutes les imprimantes et de leurs prises connectées.
- **Caméra à faible latence & contrôles V4L2** — prise en charge de **WebRTC** (`camera-streamer`, `go2rtc` / WHEP), flux **MJPEG** à FPS réglable (`/webcam/stream.mjpg?fps=...`), **Cloudflare MJPEG & snapshots**, **snapshots chiffrés Snapmaker Cloud** (y compris Android Auto et widgets), écran distant (`/screen/`) et réglages V4L2 de caméra (`/webcam/control`).
- **Live Tuning & Télémétrie** — vitesse en direct (`mm/s` + `req`), débit volumique (`mm³/s`), hauteur `Z`, ajustement `Z-Offset`, `Vitesse` (M220), `Débit` (M221), `Max Velocity / Accel / Min Cruise Ratio / Accel to Decel / SCV`, `Pressure Advance` et `Firmware Retraction`.
- **Actions rapides & Calibration** — `Home (G28)`, `Bed Mesh`, `EDDYng Tap` (`PROBE_EDDY_NG_TAP`), `Calibrage PID`, `Détacher la tête`, `Moteurs OFF`, `SAVE_CONFIG`.
- **Exclude Object (Exclusion d'objets)** — carte 2D interactive du plateau pour inspecter et exclure un objet raté en cours d'impression (avec mise en page adaptée sur Android Auto).
- **Prise connectée & Mesure d'énergie** — intégration **Shelly** (HTTP local et URL CF distante) et **MQTT** (ex. Tasmota / Zigbee2MQTT), extinction automatique après refroidissement de la buse (*Auto-OFF*), statistiques mensuelles en `kWh` et coût + alertes de dépassement de puissance.
- **Snapmaker Cloud (`SM Cloud` via AWS IoT MQTT)** — troisième mode de connexion aux côtés de `LAN` et `CF` sur toutes les plateformes (Android, Android Auto, Desktop, Web et Wear OS via le téléphone) : connexion au compte Snapmaker (Global / CN), découverte et association d'imprimantes, télémétrie en direct, snapshots caméra chiffrés AES-256-CBC, historique d'impression, envoi/récupération G-code, miniatures, Job Queue, Spoolman, DragonBreath et macros Multi-ACE ; les fonctions purement HTTP (aperçu 2D, onglet FW, téléchargement des logs) sont automatiquement masquées et protégées en mode SM Cloud.
- **DragonBreath / Panda Breath** — suivi en direct de la température de chambre, chauffage PTC, humidité, VOC, puissance de chauffe et contrôle de la consigne/filtre via LAN, CF et Snapmaker Cloud.
- **OrcaSlicer intégré & Multi-ACE Preflight** — modes *Quick* et *Full*, aperçu 3D STL/3MF/OBJ et des trajectoires G-code, synchronisation des profils/têtes Klipper et vérification automatique des filaments avant impression.
- **Bascule auto LAN ↔ Cloudflare** — détecte automatiquement l'accessibilité du réseau local ; utilise WebRTC/WS en direct à la maison et bascule de manière transparente vers Cloudflare Tunnel HTTPS avec MJPEG ou Snapshots au choix à l'extérieur (les profils `SM Cloud` actifs ne sont jamais écrasés).
- **Fichiers G-code & miniatures** — navigation dans `gcodes`, `config`, `timelapse` et `logs`, aperçus des modèles, recherche, tri, suppression/déplacement par lots, éditeur de configuration et envoi avec impression directe.
- **Console & Macros** — terminal G-code interactif avec historique des commandes et boutons de macros rapides.
- **Wear OS & Widgets** — application dédiée pour montre, Tile, widget Glance et widgets d'écran d'accueil Android.
- **7 langues (+ packs perso), Plugins, Thèmes & Sauvegarde complète** — `Čeština`, `English`, `Deutsch`, `Polski`, `Español`, `Français`, `中文`, import de packs de langue et plugins personnalisés, choix de thèmes et export/import JSON complet entre Android, Desktop et Web (profils, mode de connexion, session Snapmaker Cloud, thème, mode slicer, cartes du tableau de bord, filaments, énergie, options Multi-ACE, langues et plugins).

---

## Android Auto

L'application Android (`:app`) propose **deux modes pour Android Auto**, fonctionnant aussi bien en **LAN** local qu'à distance via **Cloudflare Tunnel** :

### 1. Application complète sur l'écran de la voiture (`KlipperCarAppService` + `CarFullAppScreen`)
À l'aide de `CarAppService` (`NavigationTemplate` + `SurfaceCallback` + `VirtualDisplay`), KlipperControl affiche l'interface Compose complète et réactive directement sur l'écran du véhicule, sans les limites strictes des modèles standards :
- **Mêmes fonctionnalités que sur téléphone :**
  - **Imprimante :** Progression (carte compacte avec `Pause / Resume / Cancel / Exclude / STOP`), **caméra WebRTC / MJPEG / CF Snapshot en direct**, Graphique des températures, Têtes & Plateau, Alimentation & Auto-OFF, Live Tuning, Capteurs, Actions rapides.
  - **Fichiers :** parcourir `gcodes` / `config` / `timelapse` / `logs`, filtrer, trier, voir les miniatures et lancer une impression avec confirmation.
  - **Contrôle, Console & Macros, Têtes & Filaments, FW / Écran, Historique & Énergie, Paramètres.**
- **Optimisations voiture & Coolwalk :**
  - S'adapte dynamiquement à la largeur de l'écran (2 colonnes équilibrées en plein écran vs affichage compact en écran partagé Coolwalk).
  - Barre latérale dédiée avec boutons de défilement (`Haut / Bas`) et `Retour`.
  - Boîte de dialogue 2D réactive **Exclude Object** (carte + liste côte à côte sur grand écran, aperçu compact en écran partagé).
  - Flux vidéo WebRTC en direct dans la voiture et fonctionnement fiable même lorsque l'écran du téléphone est verrouillé.

| Android Auto – Mode plein écran | Android Auto – Écran partagé Coolwalk |
| :---: | :---: |
| ![Android Auto Mode plein écran](images/aa-fullscreen.png) | ![Android Auto Écran partagé Coolwalk](images/aa-coolwalk.png) |

### 2. Widget média Coolwalk (`KlipperCarMediaService` / `CarMediaBridge`)
Mode optionnel dans les paramètres Android qui transforme la carte média **Android Auto Coolwalk** en widget d'avancement d'impression en direct :
- **Snapshot caméra (toutes les 5 s) :** affiche la dernière capture JPEG avec badge `%` et températures (ou une jauge circulaire `%` si les captures sont désactivées).
- **Contrôles sur la carte :** *Actualiser l'image*, *Pause / Reprendre* et *Suivant* pour changer d'imprimante.

---

## Architecture du projet

```mermaid
flowchart LR
    subgraph Clients["Applications clientes"]
        APP["Android (:app)\n+ Android Auto + Widgets"]
        WEAR["Wear OS (:wear)\n+ Tile + Widget"]
        DESK["Desktop (:desktop)\nWin / Linux / macOS"]
        WEB["Web / PWA (:web)\nKtor + Vanilla JS"]
    end

    subgraph Network["Connectivité (LAN / CF / SM Cloud)"]
        LAN["LAN local\nHTTP / WS / WebRTC"]
        CF["Cloudflare Tunnel\nHTTPS / WSS / Snapshot"]
        SMC["Snapmaker Cloud\nAWS IoT MQTT RPC"]
    end

    subgraph Printer["Imprimante & Périphériques"]
        MR["Moonraker :7125\n(API Klipper + Fichiers)"]
        CAM["Caméra\n(WebRTC / MJPEG / Snapshot)"]
        PWR["Shelly / MQTT\n(Prise + Consommation)"]
    end

    APP & DESK & WEB --> LAN & CF & SMC
    WEAR -->|"Bluetooth / DataLayer"| APP
    WEAR -->|"Direct"| LAN & CF
    LAN & CF --> MR & CAM & PWR
    SMC --> MR
```

### Structure des répertoires

```text
KlipperControl/
├── app/                     # Android + Android Auto + Widgets + synchro Wear
├── desktop/                 # Compose Desktop (Windows, Linux, macOS)
├── slicer/                  # Moteur OrcaSlicer intégré, aperçu 3D & synchro Klipper
├── slicer-profiles/         # Profils Orca GitHub & intégration CLI
├── wear/                    # Wear OS (Tile, Glance Widget, App)
├── web/                     # Serveur Web / PWA (Ktor) + headless Orca + Dockerfile
├── docs/                    # Traductions README et captures (docs/images/)
└── .github/workflows/       # GitHub Actions (Web Docker, Desktop, Android & Wear)
```

---

## Cloudflare Tunnel (CF) – Accès à distance

KlipperControl prend en charge l'accès à distance sécurisé hors du réseau local via **Cloudflare Tunnel (`cloudflared`)** sans ouvrir de ports sur le routeur.

### 1. Création du tunnel et du jeton `cloudflared`
1. Dans **Cloudflare Zero Trust**, ouvrez **Networks → Tunnels → Create a tunnel** et sélectionnez **Cloudflared**.
2. Nommez le tunnel (ex. `klipper-home`) et copiez le **Tunnel Token** généré (ou la commande d'installation Linux/Raspberry Pi/Docker) :
   ```bash
   # Linux / Raspberry Pi (installer en tant que service système)
   sudo cloudflared service install <VOTRE_JETON_TUNNEL_CLOUDFLARED>
   ```
   ```yaml
   # Ou via Docker Compose (ex. sur TrueNAS SCALE / NAS)
   services:
     cloudflared:
       image: cloudflare/cloudflared:latest
       restart: unless-stopped
       network_mode: host
       command: tunnel --no-autoupdate run --token <VOTRE_JETON_TUNNEL_CLOUDFLARED>
   ```
3. Sous **Public Hostnames**, associez vos sous-domaines publics aux adresses locales LAN :

| Service | Exemple d'URL publique | Cible interne LAN | Notes |
| :--- | :--- | :--- | :--- |
| **Moonraker + Caméra** | `https://u1.mondomaine.fr` | `http://192.168.1.167:80` *(ou `:7125`)* | Si nginx redirige `/` vers l'UI, `/server`, `/printer`, `/websocket` vers Moonraker `:7125` et `/webcam/` vers la caméra, une seule URL suffit pour tout, y compris les snapshots CF. |
| **Prise Shelly** *(optionnel)* | `https://shelly-u1.mondomaine.fr` | `http://192.168.1.245:80` | Permet d'allumer/éteindre l'imprimante et de lire la consommation à distance. |
| **KlipperControl Web** *(optionnel)* | `https://klipper.mondomaine.fr` | `http://127.0.0.1:8080` | Expose la Web UI dans un navigateur ; peut être protégée par **Cloudflare Access** (email/OTP). |

> **Astuce caméra via Cloudflare :** WebRTC sur internet échoue souvent derrière un NAT/pare-feu sans serveur TURN et le MJPEG sature les tunnels. En mode **CF**, KlipperControl bascule automatiquement vers **CF Snapshot** (téléchargement périodique de `/webcam/?action=snapshot` en HTTPS ; intervalle réglable dans *Paramètres*, `600 ms` par défaut).

### 2. Créer et utiliser `CF / Bearer Token` (sécuriser l'URL publique)
Ne laissez pas l'URL publique Moonraker (`u1.mondomaine.fr`) accessible sans authentification. En mode **CF**, KlipperControl ajoute l'en-tête **`Authorization: Bearer <token>`** à chaque requête HTTPS et WebSocket (ou **`Authorization: Basic <base64>`** si la valeur commence par `Basic `).

#### Étape A : Générer un jeton aléatoire robuste
```bash
# Linux / macOS / Git Bash
openssl rand -hex 32
```
```powershell
# Windows PowerShell
-join ((1..32) | ForEach-Object { '{0:x2}' -f (Get-Random -Maximum 256) })
```

#### Étape B : Vérifier le jeton sur Cloudflare ou dans Nginx
- **Option 1 : Règle personnalisée Cloudflare WAF *(sans modifier l'imprimante)***
  1. Dans le tableau de bord Cloudflare de votre domaine, ouvrez **Security → WAF → Custom rules → Create rule**.
  2. Saisissez l'expression (*Edit expression*) :
     ```text
     (http.host eq "u1.mondomaine.fr" and not any(http.request.headers["authorization"][*] eq "Bearer VOTRE_JETON_GENERE"))
     ```
     *(Si vous exposez aussi une prise Shelly, ajoutez `or http.host eq "shelly-u1.mondomaine.fr"`.)*
  3. Choisissez l'action **Block**.
  > **Remarque sur Cloudflare Access pour l'API :** Ne placez pas d'écran de connexion interactif *Cloudflare Access* devant `u1.mondomaine.fr` (il redirige les appels API/WebSocket vers une page HTML de connexion). Réservez *Cloudflare Access* à l'interface web **KlipperControl Web** (`klipper.mondomaine.fr`) et protégez l'API imprimante via une **WAF Custom Rule** (`Bearer`) ou Nginx ci-dessous.

- **Option 2 : Vérifier directement dans Nginx sur l'imprimante *(ou proxy LAN)***
  ```nginx
  # Autorise uniquement les requêtes contenant le bon jeton Bearer
  if ($http_authorization != "Bearer VOTRE_JETON_GENERE") {
      return 401;
  }
  ```
  *(Sinon, utilisez `auth_basic` dans Nginx et saisissez `Basic <base64(utilisateur:motdepasse)>` dans KlipperControl.)*

### 3. Paramètres CF du profil d'imprimante
Dans les **Paramètres** de votre imprimante, renseignez :
1. **Host / IP** & **Port** — adresse locale LAN (ex. `192.168.1.167`, port `7125`).
2. **Cloudflare / Remote URL** — ex. `https://u1.mondomaine.fr`.
3. **CF / Bearer Token** *(optionnel)* — collez le jeton généré (sans `Bearer `, il est ajouté automatiquement ; pour Basic Auth saisissez `Basic <base64>`).
4. **Shelly Cloudflare URL** *(optionnel)* — URL distante de la prise connectée.
5. **Bascule auto LAN / Cloudflare** — vérifie la joignabilité de `Host:Port` toutes les 15 s et bascule automatiquement entre **`LAN`** et **`CF`** (bascule manuelle possible depuis la barre supérieure).

---

## Déploiement Web UI avec Docker et TrueNAS SCALE

Le module web (`:web`) tourne dans un conteneur autonome basé sur `eclipse-temurin:17-jre`.

### Option 1 : Image précompilée depuis GitHub Container Registry (Recommandé)

[web/docker-compose.yml](../web/docker-compose.yml) est prêt pour Docker Compose et TrueNAS SCALE (**Apps → Discover Apps → Custom App → Install via YAML**) :

```yaml
services:
  klippercontrol-web:
    image: ghcr.io/<utilisateur-github>/klippercontrol-web:latest
    container_name: klippercontrol-web
    restart: unless-stopped
    network_mode: host
    environment:
      KLIPPER_WEB_PORT: "8080"
      KLIPPER_DATA_DIR: "/data"
      TZ: "Europe/Paris"
    volumes:
      - ./data:/data
```

- Accédez à la Web UI sur `http://<IP-du-serveur>:8080`.
- Sur TrueNAS SCALE, mappez le côté gauche de `volumes` vers le chemin de votre dataset (ex. `/mnt/tank/apps/klippercontrol/data:/data`).
- Si le paquet GHCR est **Private**, connectez-vous avec un Classic PAT ayant le droit `read:packages` :
  ```bash
  echo "VOTRE_TOKEN_GITHUB" | sudo docker login ghcr.io -u <utilisateur-github> --password-stdin
  ```

### Option 2 : Build local de l'image Docker

```bash
docker build -f web/Dockerfile -t klippercontrol-web:latest .
docker run -d --name klippercontrol-web --network host \
  -e KLIPPER_WEB_PORT=8080 \
  -e KLIPPER_DATA_DIR=/data \
  -v klippercontrol_data:/data \
  klippercontrol-web:latest
```

### Variables d'environnement (`:web`)

| Variable | Défaut | Description |
| :--- | :--- | :--- |
| `KLIPPER_WEB_PORT` | `8080` | Port HTTP du serveur Ktor intégré (accepte aussi `--port=8080`). |
| `KLIPPER_DATA_DIR` | selon l'OS (`/data` sous Docker) | Répertoire de stockage des profils d'imprimantes, bobines et historique électrique. |

---

## Installation sur Android et Android Auto

### 1. Installation standard de l'APK
Téléchargez `app-release.apk` depuis GitHub Releases (ou compilez-le ci-dessous) et installez-le sur votre téléphone.

### 2. Activer Android Auto (hors Google Play)
Par défaut, Android Auto masque les applications non installées depuis le Google Play Store. Pour afficher **KlipperControl** dans Android Auto :
1. Sur votre téléphone, ouvrez **Paramètres → Android Auto**.
2. Faites défiler jusqu'à **Version** et appuyez dessus **10 fois** pour activer le mode développeur.
3. Ouvrez le menu en haut à droite **⋮ → Paramètres du développeur** et cochez **Sources inconnues** (*Unknown sources*).
4. **Installation via ADB (recommandé) :** installer avec ADB en déclarant Google Play comme installateur contourne automatiquement la restriction des sources inconnues :
   ```bash
   adb install -r -i com.android.vending app/build/outputs/apk/release/app-release.apk
   ```

---

## Compilation depuis les sources

### Prérequis
- **JDK 17+** (la toolchain Gradle est configurée automatiquement via [gradle/gradle-daemon-jvm.properties](../gradle/gradle-daemon-jvm.properties) et `foojay-resolver-convention`).
- Pour Android (`:app`) et Wear OS (`:wear`) : **Android SDK API 37** (`compileSdk = 37`, `minSdk = 28` pour téléphone / `minSdk = 30` pour Wear OS).
- Pour Web (`:web`) et Desktop (`:desktop`) : JDK uniquement (aucun Android SDK requis).

### Commandes de compilation et d'exécution

#### Serveur Web (`:web`)
```bash
# Lancer directement via Gradle sur le port 18080
./gradlew :web:run --args="--port=18080"

# Construire la distribution autonome (web/build/install/web/bin/web et web/build/distributions/web.zip)
./gradlew :web:installDist :web:distZip
```

#### Desktop (`:desktop`)
```bash
# Lancer en mode développement
./gradlew :desktop:run

# Bundle portable avec JRE intégré (Windows / Linux / macOS)
./gradlew :desktop:createReleaseDistributable

# Installateurs natifs (à exécuter sur l'OS cible)
./gradlew :desktop:packageReleaseMsi     # Windows (.msi)
./gradlew :desktop:packageReleaseExe     # Windows (.exe)
./gradlew :desktop:packageReleaseDeb     # Linux (.deb)
./gradlew :desktop:packageReleaseDmg     # macOS (.dmg)
```

#### Android (`:app`) & Wear OS (`:wear`)
```bash
# APK Debug
./gradlew :app:assembleDebug :wear:assembleDebug

# APK Release (signés avec la clé debug pour installation directe)
./gradlew :app:assembleRelease :wear:assembleRelease
```
Les APK générés se trouvent dans `app/build/outputs/apk/release/` et `wear/build/outputs/apk/release/`.

#### Tout compiler en une commande
```bash
./gradlew :app:assembleRelease :desktop:createReleaseDistributable :web:installDist :web:distZip
```
*(Sous Windows, utilisez `.\gradlew.bat` au lieu de `./gradlew`. Des configurations d'exécution Android Studio sont également fournies : **Desktop (Debug/Release/Build EXE)**, **Web Server (:8080)**, **Web (Build)** et **Build All (App + Desktop + Web)**.)*

---

## Builds automatisés via GitHub Actions

Trois workflows sont configurés dans [.github/workflows](../.github/workflows) :

| Workflow | Fichier | Artefacts | Déclencheur |
| :--- | :--- | :--- | :--- |
| **Web Docker Image (GHCR)** | [web-docker.yml](../.github/workflows/web-docker.yml) | Image Docker multi-arch (`linux/amd64`, `linux/arm64`) sur `ghcr.io` | Push sur `main`/`master` (`web/**`), tag `v*`, manuel |
| **Desktop Release** | [desktop-release.yml](../.github/workflows/desktop-release.yml) | Windows `.zip`, Linux `.deb` + `.tar.gz`, macOS `.dmg` | Push sur `main`/`master` (`desktop/**`), tag `v*`, manuel |
| **Android & Wear OS Release** | [android-wear-release.yml](../.github/workflows/android-wear-release.yml) | Android `.apk` + Wear OS `.apk` | Push sur `main`/`master` (`app/**`, `wear/**`), tag `v*`, manuel |

### Publier une release multiplateforme
```bash
git tag v1.3.5
git push origin v1.3.5
```
La création d'un tag `v*` déclenche automatiquement les 3 workflows, publie l'image Docker taguée sur `ghcr.io` et crée une **Release** GitHub contenant les binaires prêts à télécharger pour **Android, Wear OS, Windows, Linux et macOS**.

---

## Licence

Ce projet est distribué sous licence **GNU General Public License v3.0 (GPL-3.0)** — voir le fichier [LICENSE](../LICENSE) pour plus de détails.

> **Avertissement :** Ce logiciel est fourni *"tel quel"* (AS IS), sans aucune garantie. Le pilotage des éléments chauffants et mécaniques d'une imprimante 3D s'effectue sous votre propre responsabilité.
