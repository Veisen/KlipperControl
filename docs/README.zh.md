# KlipperControl

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](../LICENSE)
[![Release](https://img.shields.io/badge/Release-v1.3.5-emerald.svg)](https://github.com/Veisen/KlipperControl/releases/tag/v1.3.5)

🌐 **语言：** [Čeština](../README.md) | [English](README.en.md) | [Deutsch](README.de.md) | [Polski](README.pl.md) | [Español](README.es.md) | [Français](README.fr.md) | **中文**

用于控制和监控 **Klipper / Moonraker** 3D 打印机的跨平台客户端套件 — 完整支持多打印头打印机（例如带 `AFC_lane`、`filament_detect`、`lane_data` 和 RFID 的 **Snapmaker U1**）、通过 **Snapmaker Cloud (AWS IoT MQTT)** 与 **Cloudflare Tunnel** 的远程访问、内置 **OrcaSlicer** 切片引擎以及标准单挤出机打印机。

本仓库包含 **4 个客户端模块 + 共享切片模块**，共用同一套核心逻辑、主题与完整 JSON 配置备份格式：
- **Android (`:app`)** — Jetpack Compose、Material 3、完整功能的 **Android Auto** 车载应用（含实时 WebRTC 摄像头及 LAN / CF / SM Cloud 切换）、Coolwalk 媒体小组件、桌面小组件、内置 OrcaSlicer（`:slicer`、`:slicer-profiles`）以及后台监控服务。
- **Desktop (`:desktop`)** — 适用于 Windows、Linux 和 macOS 的原生桌面应用（Compose Desktop + WebRTC + JavaFX + 带连接状态指示的系统托盘图标 + Snapmaker Cloud）。
- **Wear OS (`:wear`)** — 智能手表应用（Wear Compose M3、Tile 磁贴、Glance 小组件，支持通过手机 DataLayer 含 SM Cloud 同步，或直接经由局域网 LAN / Cloudflare 通信）。
- **Web / PWA (`:web`)** — 基于 Kotlin + Ktor 的独立后端服务，带响应式网页界面、可安装 PWA、无头 OrcaSlicer、Snapmaker Cloud 支持以及内置摄像头和打印机扩展 Web UI 代理（非常适合 Docker / TrueNAS SCALE / Raspberry Pi）。

---

## 目录

1. [界面截图](#界面截图)
2. [核心功能](#核心功能)
3. [Android Auto（完整界面 + WebRTC + Coolwalk）](#android-auto)
4. [项目架构](#项目架构)
5. [Cloudflare Tunnel (CF) – 远程访问](#cloudflare-tunnel-cf--远程访问)
6. [使用 Docker 与 TrueNAS SCALE 部署 Web UI](#使用-docker-与-truenas-scale-部署-web-ui)
7. [Android 与 Android Auto 安装指南](#android-与-android-auto-安装指南)
8. [从源码编译构建](#从源码编译构建)
9. [通过 GitHub Actions 自动构建](#通过-github-actions-自动构建)
10. [开源许可证](#开源许可证)

---

## 界面截图

### Web / PWA – 打印机仪表盘
实时打印进度、进度条、预计完成时间（ETA）、温度曲线图、支持*冷却后自动关机（Auto-OFF）*的智能插座控制（Shelly/MQTT）、实时摄像头画面、Live Tuning 与快捷操作 — 支持自定义卡片排序和显示/隐藏。

![KlipperControl Web Dashboard](images/web-dashboard.png)

### 多打印头与耗材管理（Snapmaker U1 与单挤出机）
自动读取料槽中的材料、子类型、颜色、预设温度和 RFID（`print_task_config`、`AFC_lane`、`filament_detect`、`lane_data`），通过 `SET_MATERIAL` / `SET_COLOR` 宏回写修改，并支持进料/退料。单挤出机打印机将本地保存料槽预设。

![打印头与耗材](images/web-heads.png)

### 控制、风扇、灯光与 Live Tuning
归位（Homing）、X/Y/Z 轴点动、挤出/回抽、全部风扇总览（包含自动控制风扇 `heater_fan`、`controller_fan`、`temperature_fan`、`RPM` 转速读数与 `AUTO` 标签）、照明亮度控制以及打印中实时调参（`Z-offset`、速度、流量、体积流量 `mm³/s`、Pressure Advance、速度/加速度限制、Min Cruise Ratio 与 Firmware Retraction）。

![打印机控制](images/web-control.png)

### 文件管理、打印与能耗历史、移动端 PWA 与 Wear OS
| 文件管理 (`gcodes`, `config`, `timelapse`, `logs`) | 打印历史与电费统计 |
| :---: | :---: |
| ![文件管理](images/web-files.png) | ![历史与能耗](images/web-history.png) |

| 移动端 PWA | Wear OS 小组件 |
| :---: | :---: |
| ![移动端 PWA](images/web-mobile.png) | ![Wear OS 小组件](images/wear-widget.png) |

---

## 核心功能

- **可自定义仪表盘（`打印机` 标签页）** — 在*设置*中自由调整卡片顺序或单独开启/关闭任意卡片（摄像头、打印进度、打印头与热床、电源、温度曲线、Live Tuning、传感器、快捷操作、控制台）。在宽屏设备（横屏、平板、Desktop、Web、Android Auto）上会自动平衡分布为双列，并保存在 JSON 备份中。
- **多打印机管理与机群视图** — 一键切换打印机配置，并在*机群（Fleet）*视图中集中查看所有打印机的实时状态和智能插座状态。
- **低延迟摄像头与 V4L2 控制** — 支持 **WebRTC**（`camera-streamer`、`go2rtc` / WHEP）、可调帧率的 **MJPEG** 视频流（`/webcam/stream.mjpg?fps=...`）、**Cloudflare MJPEG 与快照**、加密 **Snapmaker Cloud 快照**（含 Android Auto 和小组件）、远程打印机屏幕（`/screen/`）以及 V4L2 摄像头参数调节（`/webcam/control`）。
- **Live Tuning 与遥测** — 实时速度（`mm/s` + `req`）、体积流量（`mm³/s`）、`Z` 高度、`Z-Offset` 微调、`速度`（M220）、`流量`（M221）、`最大速度 / 加速度 / Min Cruise Ratio / Accel to Decel / SCV`、`Pressure Advance` 以及 `Firmware Retraction`。
- **快捷操作与校准** — `Home (G28)`、`Bed Mesh`、`EDDYng Tap`（`PROBE_EDDY_NG_TAP`）、`PID 校准`、`分离打印头`、`关闭电机`、`SAVE_CONFIG`。
- **Exclude Object（排除打印对象）** — 交互式 2D 热床对象分布图，可在打印中途选择并排除失败的单个模型（针对 Android Auto 做了响应式布局优化）。
- **智能插座与电量计量** — 支持 **Shelly**（本地 HTTP 与远程 CF URL）和 **MQTT**（如 Tasmota / Zigbee2MQTT），支持热端冷却后自动断电（*Auto-OFF*）、月度 `kWh` 与电费统计以及功率超限提醒。
- **Snapmaker Cloud（通过 AWS IoT MQTT 的 `SM Cloud` 模式）** — 除 `LAN` 和 `CF` 外的第三种连接模式，覆盖所有平台（Android、Android Auto、Desktop、Web 及经由手机的 Wear OS）：支持 Snapmaker 账号登录（Global / CN）、设备发现与绑定、实时遥测、AES-256-CBC 加密摄像头快照、打印历史、G-code 上传/拉取、缩略图、Job Queue、Spoolman、DragonBreath 以及 Multi-ACE 宏；在 SM Cloud 模式下自动隐藏并安全禁用仅支持本地 HTTP 的功能（2D 路径预览、FW 标签页、日志下载等）。
- **DragonBreath / Panda Breath** — 通过 LAN、CF 和 Snapmaker Cloud 实时监测腔室温度、PTC 加热器、湿度、VOC、加热负载，并调节目标温度与过滤开关。
- **内置 OrcaSlicer 与 Multi-ACE Preflight** — 提供 *Quick* 与 *Full* 双切片模式、STL/3MF/OBJ 与 G-code 3D 预览、从 Klipper 同步配置文件/打印头参数，以及打印前自动耗材匹配检查。
- **LAN ↔ Cloudflare 自动切换** — 自动检测局域网可达性；在家时直连 WebRTC/WS，外出时无缝切换为 HTTPS Cloudflare Tunnel 并可选 MJPEG 流或快照模式（不会覆盖处于 `SM Cloud` 模式的配置文件）。
- **G-code 文件与缩略图** — 浏览 `gcodes`、`config`、`timelapse` 和 `logs`，查看模型缩略图、搜索、排序、批量删除/移动、在线编辑配置文件以及上传后直接打印。
- **控制台与宏命令** — 带命令历史记录的交互式 G-code 终端和快捷宏按钮。
- **Wear OS 与桌面小组件** — 专用手表应用、Tile 磁贴、Glance 小组件以及 Android 主屏幕小组件。
- **7 种语言（+ 自定义语言包）、插件、主题与完整备份** — `Čeština`、`English`、`Deutsch`、`Polski`、`Español`、`Français`、`中文`，支持导入自定义语言包和插件、切换主题，并在 Android、Desktop 和 Web 之间完整导出/导入 JSON（包含配置、连接模式、Snapmaker Cloud 会话、主题、切片模式、仪表盘卡片、耗材、能耗、Multi-ACE 选项、语言及插件）。

---

## Android Auto

Android 应用（`:app`）提供**两种 Android Auto 模式**，无论是在本地 **LAN** 还是远程 **Cloudflare Tunnel** 下均可正常使用：

### 1. 车载完整屏幕应用 (`KlipperCarAppService` + `CarFullAppScreen`)
通过 `CarAppService`（`NavigationTemplate` + `SurfaceCallback` + `VirtualDisplay`），KlipperControl 将完整的响应式 Compose 界面直接渲染到车载中控屏，突破标准模板的严格限制：
- **与手机端功能一致：**
  - **打印机：** 打印进度（紧凑卡片，含 `Pause / Resume / Cancel / Exclude / STOP`）、**实时 WebRTC / MJPEG / CF Snapshot 摄像头**、温度曲线、打印头与热床、电源与 Auto-OFF、Live Tuning、传感器、快捷操作。
  - **文件：** 浏览 `gcodes` / `config` / `timelapse` / `logs`、筛选、排序、查看缩略图并二次确认后开始打印。
  - **控制、控制台与宏、打印头与耗材、固件/屏幕、历史与能耗、设置。**
- **车载与 Coolwalk 专项优化：**
  - 根据车载屏幕宽度自适应布局（全屏模式下为均衡双列，Coolwalk 分屏模式下自动切换为紧凑布局）。
  - 专属侧边栏提供便捷的上下翻页（`上 / 下`）与`返回`按钮。
  - 响应式 2D **Exclude Object** 弹窗（宽屏下地图与对象列表并排显示，窄屏分屏下紧凑显示）。
  - 支持在车机上直接播放 WebRTC 实时视频，且手机锁屏后仍可稳定运行。

| Android Auto – 全屏模式 | Android Auto – Coolwalk 分屏模式 |
| :---: | :---: |
| ![Android Auto 全屏模式](images/aa-fullscreen.png) | ![Android Auto Coolwalk 分屏模式](images/aa-coolwalk.png) |

### 2. Coolwalk 媒体小组件 (`KlipperCarMediaService` / `CarMediaBridge`)
可在 Android 设置中开启的可选模式，将 **Android Auto Coolwalk** 媒体卡片变成实时打印进度小组件：
- **摄像头快照（每 5 秒刷新）：** 在卡片封面显示最新 JPEG 画面，并叠加 `%` 进度与温度徽章（关闭摄像头快照时显示圆形 `%` 进度表盘）。
- **媒体卡片控制按钮：** *刷新快照*、*暂停 / 继续* 以及 *下一台* 切换不同打印机。

---

## 项目架构

```mermaid
flowchart LR
    subgraph Clients["客户端应用"]
        APP["Android (:app)\n+ Android Auto + 小组件"]
        WEAR["Wear OS (:wear)\n+ Tile + 小组件"]
        DESK["Desktop (:desktop)\nWin / Linux / macOS"]
        WEB["Web / PWA (:web)\nKtor + Vanilla JS"]
    end

    subgraph Network["网络连接（LAN / CF / SM Cloud）"]
        LAN["家庭局域网 LAN\nHTTP / WS / WebRTC"]
        CF["Cloudflare Tunnel\nHTTPS / WSS / Snapshot"]
        SMC["Snapmaker Cloud\nAWS IoT MQTT RPC"]
    end

    subgraph Printer["打印机与外设"]
        MR["Moonraker :7125\n(Klipper API + 文件)"]
        CAM["摄像头\n(WebRTC / MJPEG / Snapshot)"]
        PWR["Shelly / MQTT\n(智能插座 + 计量)"]
    end

    APP & DESK & WEB --> LAN & CF & SMC
    WEAR -->|"蓝牙 / DataLayer"| APP
    WEAR -->|"直连"| LAN & CF
    LAN & CF --> MR & CAM & PWR
    SMC --> MR
```

### 目录结构

```text
KlipperControl/
├── app/                     # Android + Android Auto + 小组件 + 手机端 Wear 同步
├── desktop/                 # Compose Desktop (Windows, Linux, macOS)
├── slicer/                  # 内置 OrcaSlicer 引擎、3D 预览与 Klipper 同步
├── slicer-profiles/         # GitHub Orca 配置文件与 CLI 集成
├── wear/                    # Wear OS 手表端 (Tile, Glance Widget, App)
├── web/                     # Web / PWA 服务端 (Ktor) + 无头 Orca + Dockerfile
├── docs/                    # 多语言 README 与界面截图 (docs/images/)
└── .github/workflows/       # GitHub Actions (Web Docker, Desktop, Android & Wear)
```

---

## Cloudflare Tunnel (CF) – 远程访问

KlipperControl 支持通过 **Cloudflare Tunnel (`cloudflared`)** 在外网安全远程访问，无需在路由器上开放端口。

### 1. 创建隧道与 `cloudflared` Token
1. 在 **Cloudflare Zero Trust** 中打开 **Networks → Tunnels → Create a tunnel**，选择 **Cloudflared** 连接器。
2. 为隧道命名（例如 `klipper-home`），并复制生成的 **Tunnel Token**（或 Linux/Raspberry Pi/Docker 安装命令）：
   ```bash
   # Linux / Raspberry Pi（作为系统服务安装）
   sudo cloudflared service install <YOUR_CLOUDFLARED_TUNNEL_TOKEN>
   ```
   ```yaml
   # 或通过 Docker Compose 运行（例如在 TrueNAS SCALE / NAS 上）
   services:
     cloudflared:
       image: cloudflare/cloudflared:latest
       restart: unless-stopped
       network_mode: host
       command: tunnel --no-autoupdate run --token <YOUR_CLOUDFLARED_TUNNEL_TOKEN>
   ```
3. 在 **Public Hostnames** 中添加公网子域名并映射到局域网内的目标服务：

| 服务 | 公网 URL 示例 | 内网 LAN 目标 | 说明 |
| :--- | :--- | :--- | :--- |
| **Moonraker + 摄像头** | `https://u1.yourdomain.com` | `http://192.168.1.167:80` *(或 `:7125`)* | 若 nginx 将 `/` 指向界面，`/server`、`/printer`、`/websocket` 指向 Moonraker `:7125`，`/webcam/` 指向摄像头，则一个域名即可完成包括 CF 快照在内的所有访问。 |
| **Shelly 智能插座** *(可选)* | `https://shelly-u1.yourdomain.com` | `http://192.168.1.245:80` | 支持在外部网络远程开关电源与读取功耗。 |
| **KlipperControl Web** *(可选)* | `https://klipper.yourdomain.com` | `http://127.0.0.1:8080` | 随时随地通过浏览器访问 Web UI；可配合 **Cloudflare Access**（邮箱/OTP 登录）保护。 |

> **Cloudflare 摄像头提示：** 在无 TURN 服务器的情况下，公网 WebRTC 常因 NAT/防火墙受阻，而 MJPEG 流容易占满隧道带宽。切换至 **CF** 模式时，KlipperControl 会自动切为 **CF Snapshot**（通过 HTTPS 定时轮询 `/webcam/?action=snapshot`，间隔可在*设置*中调整，默认 `600 ms`）。

### 2. 创建并使用 `CF / Bearer Token`（保护公网接口）
切勿将 Moonraker 公网地址（`u1.yourdomain.com`）无鉴权直接暴露在互联网上。在 **CF** 模式下，KlipperControl 会在每次 HTTPS 与 WebSocket 请求中自动附带请求头 **`Authorization: Bearer <token>`**（若填写内容以 `Basic ` 开头，则按 **`Authorization: Basic <base64>`** 原样发送）。

#### 步骤 A：生成高强度随机 Token
```bash
# Linux / macOS / Git Bash
openssl rand -hex 32
```
```powershell
# Windows PowerShell
-join ((1..32) | ForEach-Object { '{0:x2}' -f (Get-Random -Maximum 256) })
```

#### 步骤 B：在 Cloudflare 或 Nginx 中校验 Token
- **方案一：Cloudflare WAF 自定义规则 *(无需修改打印机配置)***
  1. 在 Cloudflare 控制台选择你的域名，进入 **Security → WAF → Custom rules → Create rule**。
  2. 填写表达式（*Edit expression*）：
     ```text
     (http.host eq "u1.yourdomain.com" and not any(http.request.headers["authorization"][*] eq "Bearer YOUR_GENERATED_TOKEN"))
     ```
     *（如果同时暴露了 Shelly 域名，可追加 `or http.host eq "shelly-u1.yourdomain.com"`。）*
  3. 动作选择 **Block**。
  > **关于 Cloudflare Access 的注意事项：** 不要在 API 域名 `u1.yourdomain.com` 前开启交互式 *Cloudflare Access* 登录页（它会把 API/WebSocket 请求重定向到 HTML 登录页）。*Cloudflare Access* 适合用于浏览器访问的 **KlipperControl Web**（`klipper.yourdomain.com`），而打印机 API 推荐使用 **WAF Custom Rule** 的 `Bearer` Token 或下方的 Nginx 校验。

- **方案二：在打印机的 Nginx *(或局域网反向代理)* 中直接校验**
  ```nginx
  # 仅允许携带有效 Bearer Token 的请求访问
  if ($http_authorization != "Bearer YOUR_GENERATED_TOKEN") {
      return 401;
  }
  ```
  *（或者在 Nginx 中配置 `auth_basic`，并在 KlipperControl 中填入 `Basic <base64(用户名:密码)>`。）*

### 3. 打印机配置中的 CF 参数
在对应打印机的**设置**中填写：
1. **Host / IP** 与 **端口** — 局域网地址（例如 `192.168.1.167`，端口 `7125`）。
2. **Cloudflare / Remote URL** — 例如 `https://u1.yourdomain.com`。
3. **CF / Bearer Token** *(可选)* — 粘贴生成的 Token（无需填写 `Bearer ` 前缀，应用会自动补全；若使用 Basic Auth 请填写 `Basic <base64>`）。
4. **Shelly Cloudflare URL** *(可选)* — 智能插座的远程地址。
5. **自动切换 LAN / Cloudflare** — 每 15 秒探测本地 `Host:Port` 可达性，自动在 **`LAN`** 与 **`CF`** 之间切换（也可点击顶部栏状态徽章手动切换）。

---

## 使用 Docker 与 TrueNAS SCALE 部署 Web UI

Web 模块（`:web`）运行在基于 `eclipse-temurin:17-jre` 的独立容器中。

### 方式一：使用 GitHub Container Registry 预构建镜像（推荐）

[web/docker-compose.yml](../web/docker-compose.yml) 已针对 Docker Compose 和 TrueNAS SCALE（**Apps → Discover Apps → Custom App → Install via YAML**）做好配置：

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
      TZ: "Asia/Shanghai"
    volumes:
      - ./data:/data
```

- 启动后通过 `http://<服务器IP>:8080` 访问 Web UI。
- 在 TrueNAS SCALE 中，请将 `volumes` 左侧修改为您的数据集路径（如 `/mnt/tank/apps/klippercontrol/data:/data`）。
- 如果 GHCR 镜像为 **Private**，请使用拥有 `read:packages` 权限的 Classic PAT 登录：
  ```bash
  echo "YOUR_GITHUB_TOKEN" | sudo docker login ghcr.io -u <github-user> --password-stdin
  ```

### 方式二：本地构建 Docker 镜像

```bash
docker build -f web/Dockerfile -t klippercontrol-web:latest .
docker run -d --name klippercontrol-web --network host \
  -e KLIPPER_WEB_PORT=8080 \
  -e KLIPPER_DATA_DIR=/data \
  -v klippercontrol_data:/data \
  klippercontrol-web:latest
```

### 环境变量 (`:web`)

| 变量 | 默认值 | 说明 |
| :--- | :--- | :--- |
| `KLIPPER_WEB_PORT` | `8080` | 内置 Ktor 服务监听的 HTTP 端口（也可传入 `--port=8080`）。 |
| `KLIPPER_DATA_DIR` | 随系统而定（Docker 中为 `/data`） | 保存打印机配置、耗材槽位及能耗历史记录的目录。 |

---

## Android 与 Android Auto 安装指南

### 1. 标准 APK 安装
从 GitHub Releases 下载 `app-release.apk`（或按下方步骤自行编译），然后安装到手机。

### 2. 启用 Android Auto（非 Google Play 安装）
默认情况下，Android Auto 会隐藏非 Google Play 商店安装的应用。要在车机中显示 **KlipperControl**：
1. 在手机上打开 **设置 → Android Auto**。
2. 向下滚动找到 **版本（Version）**，连续点击 **10 次** 以启用开发者模式。
3. 打开右上角菜单 **⋮ → 开发者设置**，勾选 **未知来源（Unknown sources）**。
4. **通过 ADB 安装（推荐）：** 使用 ADB 并指定 Play 商店安装器标识安装，可自动绕过未知来源限制：
   ```bash
   adb install -r -i com.android.vending app/build/outputs/apk/release/app-release.apk
   ```

---

## 从源码编译构建

### 环境要求
- **JDK 17+**（Gradle daemon 工具链通过 [gradle/gradle-daemon-jvm.properties](../gradle/gradle-daemon-jvm.properties) 与 `foojay-resolver-convention` 自动配置）。
- 编译 Android (`:app`) 和 Wear OS (`:wear`) 需要：**Android SDK API 37**（`compileSdk = 37`，手机端 `minSdk = 28`，手表端 `minSdk = 30`）。
- 仅编译 Web (`:web`) 和 Desktop (`:desktop`) 只需 JDK，无需安装 Android SDK。

### 编译与运行命令

#### Web 服务端 (`:web`)
```bash
# 直接通过 Gradle 在 18080 端口运行
./gradlew :web:run --args="--port=18080"

# 构建独立分发包（web/build/install/web/bin/web 与 web/build/distributions/web.zip）
./gradlew :web:installDist :web:distZip
```

#### Desktop (`:desktop`)
```bash
# 开发模式运行
./gradlew :desktop:run

# 构建当前系统便携版（内含 JRE，支持 Windows / Linux / macOS）
./gradlew :desktop:createReleaseDistributable

# 构建原生安装包（需在对应目标系统运行）
./gradlew :desktop:packageReleaseMsi     # Windows (.msi)
./gradlew :desktop:packageReleaseExe     # Windows (.exe)
./gradlew :desktop:packageReleaseDeb     # Linux (.deb)
./gradlew :desktop:packageReleaseDmg     # macOS (.dmg)
```

#### Android (`:app`) 与 Wear OS (`:wear`)
```bash
# Debug APK
./gradlew :app:assembleDebug :wear:assembleDebug

# Release APK（使用 debug 密钥签名，可直接侧载安装）
./gradlew :app:assembleRelease :wear:assembleRelease
```
输出的 APK 位于 `app/build/outputs/apk/release/` 和 `wear/build/outputs/apk/release/`。

#### 一键编译全平台
```bash
./gradlew :app:assembleRelease :desktop:createReleaseDistributable :web:installDist :web:distZip
```
*（Windows 请将 `./gradlew` 替换为 `.\gradlew.bat`。Android Studio 中也已预置运行配置：**Desktop (Debug/Release/Build EXE)**、**Web Server (:8080)**、**Web (Build)** 与 **Build All (App + Desktop + Web)**。）*

---

## 通过 GitHub Actions 自动构建

[.github/workflows](../.github/workflows) 中已配置 3 个自动化工作流：

| Workflow | 文件 | 产出文件 | 触发条件 |
| :--- | :--- | :--- | :--- |
| **Web Docker Image (GHCR)** | [web-docker.yml](../.github/workflows/web-docker.yml) | 发布至 `ghcr.io` 的多架构 Docker 镜像（`linux/amd64`、`linux/arm64`） | 推送至 `main`/`master`（`web/**`）、标签 `v*`、手动触发 |
| **Desktop Release** | [desktop-release.yml](../.github/workflows/desktop-release.yml) | Windows `.zip`、Linux `.deb` + `.tar.gz`、macOS `.dmg` | 推送至 `main`/`master`（`desktop/**`）、标签 `v*`、手动触发 |
| **Android & Wear OS Release** | [android-wear-release.yml](../.github/workflows/android-wear-release.yml) | Android `.apk` + Wear OS `.apk` | 推送至 `main`/`master`（`app/**`、`wear/**`）、标签 `v*`、手动触发 |

### 发布跨平台新版本
```bash
git tag v1.3.5
git push origin v1.3.5
```
推送 `v*` 标签后会自动触发全部 3 个工作流，将带版本标签的 Docker 镜像推送至 `ghcr.io`，并在 GitHub 创建一个包含 **Android、Wear OS、Windows、Linux 和 macOS** 安装包的 **Release**。

---

## 开源许可证

本项目采用 **GNU General Public License v3.0 (GPL-3.0)** 开源许可证 — 详情请参阅 [LICENSE](../LICENSE) 文件。

> **免责声明：** 本软件按*"现状"*（AS IS）提供，不附带任何明示或暗示担保。使用本软件控制 3D 打印机加热部件及运动机构所产生的风险由用户自行承担。
