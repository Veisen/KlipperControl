package cz.klipper.klippercontrol

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.webrtc.SurfaceViewRenderer
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.util.Locale
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.layout.onSizeChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import org.orcaport.mobile.ui.Tr

enum class PrinterConnectionMode(val wire: String) {
    LAN("lan"),
    CF("cf"),
    SNAPMAKER_CLOUD("snapmaker");

    companion object {
        fun fromWire(raw: String?, fallbackUseRemote: Boolean = false): PrinterConnectionMode {
            val clean = raw?.trim()?.lowercase(Locale.ROOT).orEmpty()
            return when (clean) {
                "lan" -> LAN
                "cf", "remote", "cloudflare" -> CF
                "snapmaker", "snapmaker_cloud", "cloud" -> SNAPMAKER_CLOUD
                else -> if (fallbackUseRemote) CF else LAN
            }
        }
    }
}

data class PrinterProfile(
    val id: String,
    val name: String,
    val host: String,
    val port: String = "7125",
    val remoteUrl: String = "",
    val useRemote: Boolean = false,
    val connectionMode: PrinterConnectionMode = if (useRemote) PrinterConnectionMode.CF else PrinterConnectionMode.LAN,
    val remoteToken: String = "",
    val snapmakerSn: String = "",
    val snapmakerDeviceId: String = "",
    val snapmakerDeviceName: String = "",
    val fallbackCamUrl: String = "",
    val fallbackCamMode: WebRtcMode = WebRtcMode.CAMERA_STREAMER,
    val powerMode: PowerMode = PowerMode.NONE,
    val shellyHost: String = "",
    val shellyRemoteUrl: String = "",
    val mqttPrefix: String = "",
    val dryerHost: String = "",
    val dryerRemoteUrl: String = ""
) {
    val isSnapmakerCloud: Boolean
        get() = connectionMode == PrinterConnectionMode.SNAPMAKER_CLOUD

    fun withConnectionMode(mode: PrinterConnectionMode): PrinterProfile = copy(
        useRemote = (mode == PrinterConnectionMode.CF),
        connectionMode = mode
    )

    fun availableModes(): List<PrinterConnectionMode> = buildList {
        if (host.isNotBlank() || connectionMode == PrinterConnectionMode.LAN) add(PrinterConnectionMode.LAN)
        if (remoteUrl.isNotBlank() || connectionMode == PrinterConnectionMode.CF) add(PrinterConnectionMode.CF)
        if (snapmakerSn.isNotBlank() || connectionMode == PrinterConnectionMode.SNAPMAKER_CLOUD) add(PrinterConnectionMode.SNAPMAKER_CLOUD)
    }.distinct()

    fun effectiveEndpoint(): String {
        if (isSnapmakerCloud) return ""
        if ((connectionMode == PrinterConnectionMode.CF || useRemote) && remoteUrl.isNotBlank()) {
            val trimmed = remoteUrl.trim().trimEnd('/')
            return if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
                trimmed
            } else {
                "https://$trimmed"
            }
        }
        val cleanHost = host.removePrefix("http://").removePrefix("https://").trim().trimEnd('/')
        if (cleanHost.isBlank()) return ""
        if (cleanHost.contains(":")) return "http://$cleanHost"
        val cleanPort = port.trim().ifBlank { "7125" }
        return "http://$cleanHost:$cleanPort"
    }

    fun effectiveShellyUrl(): String {
        if ((useRemote || isSnapmakerCloud) && shellyRemoteUrl.isNotBlank()) {
            val trimmed = shellyRemoteUrl.trim().trimEnd('/')
            return if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
                trimmed
            } else {
                "https://$trimmed"
            }
        }
        val clean = shellyHost.trim().trimEnd('/')
        if (clean.isBlank()) return ""
        return if (clean.startsWith("http://", true) || clean.startsWith("https://", true)) {
            clean
        } else {
            "http://$clean"
        }
    }

    fun effectiveDryerUrl(): String {
        if ((useRemote || isSnapmakerCloud) && dryerRemoteUrl.isNotBlank()) {
            val trimmed = dryerRemoteUrl.trim().trimEnd('/')
            return if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
                trimmed
            } else {
                "https://$trimmed"
            }
        }
        val clean = dryerHost.trim().trimEnd('/')
        if (clean.isBlank()) return ""
        return if (clean.startsWith("http://", true) || clean.startsWith("https://", true)) {
            clean
        } else {
            "http://$clean"
        }
    }
}

internal fun loadProfiles(context: Context): List<PrinterProfile> {
    val prefs = context.getSharedPreferences("u1_prefs", Context.MODE_PRIVATE)
    if (prefs.contains("profiles_json")) {
        val raw = prefs.getString("profiles_json", null)
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<PrinterProfile>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val legacyUseRemote = o.optBoolean("use_remote", false)
                val connMode = PrinterConnectionMode.fromWire(o.optString("connection_mode", ""), legacyUseRemote)
                list.add(
                    PrinterProfile(
                        id = o.optString("id", "p_$i"),
                        name = o.optString("name", "Klipper"),
                        host = o.optString("host", ""),
                        port = o.optString("port", "7125"),
                        fallbackCamUrl = o.optString("cam_url", ""),
                        fallbackCamMode = WebRtcMode.entries.firstOrNull { it.name == o.optString("cam_mode") } ?: WebRtcMode.CAMERA_STREAMER,
                        powerMode = PowerMode.entries.firstOrNull { it.name == o.optString("power_mode") } ?: PowerMode.NONE,
                        shellyHost = o.optString("shelly_host", ""),
                        mqttPrefix = o.optString("mqtt_prefix", ""),
                        remoteUrl = o.optString("remote_url", ""),
                        useRemote = (connMode == PrinterConnectionMode.CF),
                        connectionMode = connMode,
                        remoteToken = o.optString("remote_token", ""),
                        snapmakerSn = o.optString("snapmaker_sn", ""),
                        snapmakerDeviceId = o.optString("snapmaker_device_id", ""),
                        snapmakerDeviceName = o.optString("snapmaker_device_name", ""),
                        shellyRemoteUrl = o.optString("shelly_remote_url", ""),
                        dryerHost = o.optString("dryer_host", ""),
                        dryerRemoteUrl = o.optString("dryer_remote_url", "")
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }
    if (prefs.contains("host")) {
        val oldHost = prefs.getString("host", "").orEmpty().trim()
        if (oldHost.isNotBlank()) {
            val oldPort = prefs.getString("port", "7125") ?: "7125"
            val oldCam = prefs.getString("cam_url", "") ?: ""
            val oldMode = WebRtcMode.entries.firstOrNull { it.name == prefs.getString("cam_mode", "CAMERA_STREAMER") } ?: WebRtcMode.CAMERA_STREAMER
            return listOf(
                PrinterProfile(
                    id = "default",
                    name = "Klipper",
                    host = oldHost,
                    port = oldPort,
                    fallbackCamUrl = oldCam,
                    fallbackCamMode = oldMode
                )
            )
        }
    }
    return emptyList()
}

internal fun saveProfiles(context: Context, profiles: List<PrinterProfile>, activeId: String) {
    val arr = JSONArray()
    profiles.forEach { p ->
        arr.put(JSONObject().apply {
            put("id", p.id)
            put("name", p.name)
            put("host", p.host)
            put("port", p.port)
            put("cam_url", p.fallbackCamUrl)
            put("cam_mode", p.fallbackCamMode.name)
            put("power_mode", p.powerMode.name)
            put("shelly_host", p.shellyHost)
            put("mqtt_prefix", p.mqttPrefix)
            put("remote_url", p.remoteUrl)
            put("use_remote", p.connectionMode == PrinterConnectionMode.CF || p.useRemote)
            put("connection_mode", p.connectionMode.wire)
            put("remote_token", p.remoteToken)
            put("snapmaker_sn", p.snapmakerSn)
            put("snapmaker_device_id", p.snapmakerDeviceId)
            put("snapmaker_device_name", p.snapmakerDeviceName)
            put("shelly_remote_url", p.shellyRemoteUrl)
            put("dryer_host", p.dryerHost)
            put("dryer_remote_url", p.dryerRemoteUrl)
        })
    }
    context.getSharedPreferences("u1_prefs", Context.MODE_PRIVATE).edit {
        putString("profiles_json", arr.toString())
        putString("active_profile_id", activeId)
    }
    cz.klipper.klippercontrol.wear.PhoneWearSyncManager.syncConfig(context)
}

internal fun loadMqttConfig(context: Context): MqttConfig {
    val prefs = context.getSharedPreferences("u1_prefs", Context.MODE_PRIVATE)
    return MqttConfig(
        host = prefs.getString("mqtt_host", "") ?: "",
        port = prefs.getString("mqtt_port", "1883") ?: "1883",
        user = prefs.getString("mqtt_user", "") ?: "",
        pass = prefs.getString("mqtt_pass", "") ?: ""
    )
}

internal fun saveMqttConfig(context: Context, cfg: MqttConfig) {
    context.getSharedPreferences("u1_prefs", Context.MODE_PRIVATE).edit {
        putString("mqtt_host", cfg.host.trim())
        putString("mqtt_port", cfg.port.trim().ifBlank { "1883" })
        putString("mqtt_user", cfg.user.trim())
        putString("mqtt_pass", cfg.pass)
    }
}

private fun isLanReachable(host: String, port: String, timeoutMs: Int = 3000): Boolean {
    val trimmed = host.removePrefix("http://").removePrefix("https://").trim().trimEnd('/')
    if (trimmed.isBlank()) return false
    val cleanHost = trimmed.substringBefore(":")
    val inlinePort = trimmed.substringAfter(":", "").substringBefore("/").toIntOrNull()
    val portNum = inlinePort ?: port.trim().toIntOrNull() ?: 7125
    return try {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(cleanHost, portNum), timeoutMs)
            true
        }
    } catch (_: Exception) {
        false
    }
}

enum class AppThemePreset(
    val id: String,
    val labelCs: String,
    val labelEn: String,
    val accentColor: Color
) {
    DARK("dark", "Tmavý (Oceán)", "Dark (Ocean)", Color(0xFF38BDF8)),
    MIDNIGHT("midnight", "Půlnoc (Fialová)", "Midnight (Violet)", Color(0xFFA78BFA)),
    SLATE("slate", "Břidlice (Teal)", "Slate (Teal)", Color(0xFF2DD4BF)),
    AMBER("amber", "Jantar (Průmyslový)", "Amber (Industrial)", Color(0xFFF59E0B)),
    EMERALD("emerald", "Smaragd (Matrix)", "Emerald (Matrix)", Color(0xFF34D399)),
    DAYLIGHT("daylight", "Světlý (Den)", "Daylight (Light)", Color(0xFF2563EB));

    companion object {
        fun fromId(id: String?): AppThemePreset =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: DARK
    }
}

fun appThemeColorScheme(themeId: String): ColorScheme = when (AppThemePreset.fromId(themeId)) {
    AppThemePreset.DARK -> darkColorScheme(
        primary = Color(0xFF38BDF8),
        onPrimary = Color(0xFF04131E),
        primaryContainer = Color(0xFF0C4A6E),
        onPrimaryContainer = Color(0xFFE0F2FE),
        secondary = Color(0xFF34D399),
        background = Color(0xFF0B0F17),
        surface = Color(0xFF121824),
        surfaceVariant = Color(0xFF1E2636),
        onBackground = Color(0xFFE5ECF6),
        onSurface = Color(0xFFE5ECF6)
    )
    AppThemePreset.MIDNIGHT -> darkColorScheme(
        primary = Color(0xFFA78BFA),
        onPrimary = Color(0xFF140B29),
        primaryContainer = Color(0xFF3B1F7A),
        onPrimaryContainer = Color(0xFFEDE9FE),
        secondary = Color(0xFF38BDF8),
        background = Color(0xFF0C0A18),
        surface = Color(0xFF151226),
        surfaceVariant = Color(0xFF221D3A),
        onBackground = Color(0xFFECE9FA),
        onSurface = Color(0xFFECE9FA)
    )
    AppThemePreset.SLATE -> darkColorScheme(
        primary = Color(0xFF2DD4BF),
        onPrimary = Color(0xFF04201C),
        primaryContainer = Color(0xFF115E59),
        onPrimaryContainer = Color(0xFFCCFBF1),
        secondary = Color(0xFF60A5FA),
        background = Color(0xFF0A1116),
        surface = Color(0xFF111C24),
        surfaceVariant = Color(0xFF1D2C38),
        onBackground = Color(0xFFE4EFF5),
        onSurface = Color(0xFFE4EFF5)
    )
    AppThemePreset.AMBER -> darkColorScheme(
        primary = Color(0xFFF59E0B),
        onPrimary = Color(0xFF1F1202),
        primaryContainer = Color(0xFF78350F),
        onPrimaryContainer = Color(0xFFFEF3C7),
        secondary = Color(0xFFFB923C),
        background = Color(0xFF110E0A),
        surface = Color(0xFF1B1610),
        surfaceVariant = Color(0xFF292118),
        onBackground = Color(0xFFF5EFE6),
        onSurface = Color(0xFFF5EFE6)
    )
    AppThemePreset.EMERALD -> darkColorScheme(
        primary = Color(0xFF34D399),
        onPrimary = Color(0xFF032116),
        primaryContainer = Color(0xFF065F46),
        onPrimaryContainer = Color(0xFFD1FAE5),
        secondary = Color(0xFF22D3EE),
        background = Color(0xFF08120F),
        surface = Color(0xFF0F1E19),
        surfaceVariant = Color(0xFF182E26),
        onBackground = Color(0xFFE4F4EE),
        onSurface = Color(0xFFE4F4EE)
    )
    AppThemePreset.DAYLIGHT -> lightColorScheme(
        primary = Color(0xFF2563EB),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFDBEAFE),
        onPrimaryContainer = Color(0xFF1E3A8A),
        secondary = Color(0xFF059669),
        background = Color(0xFFF1F5F9),
        surface = Color(0xFFFFFFFF),
        surfaceVariant = Color(0xFFE2E8F0),
        onBackground = Color(0xFF0F172A),
        onSurface = Color(0xFF0F172A)
    )
}

class MainActivity : ComponentActivity() {
    private val sharedUriState = mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLogger.install(applicationContext)
        NotificationHelper.createChannel(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
        }
        handleIncomingIntent(intent)

        setContent {
            val prefs = remember { getSharedPreferences("u1_prefs", MODE_PRIVATE) }
            var rootThemeId by remember {
                mutableStateOf(prefs.getString("app_theme", "dark") ?: "dark")
            }
            DisposableEffect(prefs) {
                val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { sp, key ->
                    if (key == "app_theme") {
                        rootThemeId = sp.getString("app_theme", "dark") ?: "dark"
                    }
                }
                prefs.registerOnSharedPreferenceChangeListener(listener)
                onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
            }
            MaterialTheme(colorScheme = appThemeColorScheme(rootThemeId)) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    U1ControlApp(
                        sharedUri = sharedUriState.value,
                        onClearSharedUri = { sharedUriState.value = null }
                    )
                }
                CrashReportDialog()
            }
        }
    }

    override fun onStop() {
        super.onStop()
        cz.klipper.klippercontrol.slicer.OrcaEmbeddedHost.activeStateOrNull()?.let { app ->
            if (app.ready) app.call("project.backup_now")
        }
    }

    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
        return cz.klipper.klippercontrol.slicer.OrcaEmbeddedHost.handleKeyEvent(
            event = event,
            isAcceptingText = imm.isAcceptingText
        ) {
            super.dispatchKeyEvent(event)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val uri: Uri? = when (intent?.action) {
            Intent.ACTION_SEND -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
            }
            Intent.ACTION_VIEW -> intent.data
            else -> null
        }
        if (uri != null) {
            sharedUriState.value = uri
        }
    }
}

@Composable
fun U1ControlApp(
    sharedUri: Uri? = null,
    onClearSharedUri: () -> Unit = {},
    externalTabRequest: Int? = null,
    onExternalTabHandled: () -> Unit = {},
    carContentPadding: PaddingValues = PaddingValues(0.dp)
) {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val isCarSurface = LocalIsCarSurface.current
    val isWide = isCarSurface || config.screenWidthDp >= 600 || config.orientation == Configuration.ORIENTATION_LANDSCAPE

    val prefs = remember { context.getSharedPreferences("u1_prefs", Context.MODE_PRIVATE) }
    val moonraker = PrinterSession.moonraker
    val powerController = PrinterSession.powerController
    val dryerController = PrinterSession.dryerController
    val state by moonraker.state.collectAsState()
    val autoPowerOff by PrinterSession.autoPowerOff.collectAsState()

    var mqttConfig by remember { mutableStateOf(loadMqttConfig(context)) }
    val powerState by powerController.state.collectAsState()

    var runInBackground by remember {
        mutableStateOf(prefs.getBoolean("run_in_background", false))
    }

    var snapshotIntervalMs by remember {
        mutableLongStateOf(prefs.getLong("snapshot_interval_ms", 600L))
    }
    var mjpegFps by remember {
        mutableIntStateOf(prefs.getInt("mjpeg_fps", 0).coerceIn(0, 60))
    }
    var cfCamMode by remember {
        mutableStateOf(
            (prefs.getString("cf_cam_mode", "mjpeg") ?: "mjpeg")
                .let { if (it.equals("snapshot", true)) "snapshot" else "mjpeg" }
        )
    }

    var autoSwitchLanCf by remember {
        mutableStateOf(prefs.getBoolean("auto_switch_lan_cf", true))
    }
    var multiacePreflight by remember {
        mutableStateOf(prefs.getBoolean("multiace_preflight", false))
    }
    var multiaceSelect by remember {
        mutableStateOf(prefs.getString("multiace_select", "auto") ?: "auto")
    }
    var multiaceTolerance by remember {
        mutableStateOf(prefs.getString("multiace_tolerance", "exact") ?: "exact")
    }
    var networkChangeTick by remember { mutableIntStateOf(0) }

    var profiles by remember { mutableStateOf(loadProfiles(context)) }
    var activeProfileId by remember {
        mutableStateOf(prefs.getString("active_profile_id", null) ?: profiles.firstOrNull()?.id.orEmpty())
    }
    val activeProfile = profiles.firstOrNull { it.id == activeProfileId } ?: profiles.firstOrNull()
    val klipperHasDryer = state.genericHeaters.any { it.isDryer }
    LaunchedEffect(
        activeProfile?.id,
        activeProfile?.dryerHost,
        activeProfile?.dryerRemoteUrl,
        activeProfile?.connectionMode,
        activeProfile?.remoteToken,
        klipperHasDryer
    ) {
        dryerController.configure(activeProfile, klipperHasDryer)
    }

    var selectedLangCode by remember {
        mutableStateOf(prefs.getString("lang", AppLanguage.AUTO.code) ?: AppLanguage.AUTO.code)
    }
    var themeId by remember {
        mutableStateOf(prefs.getString("app_theme", AppThemePreset.DARK.id) ?: AppThemePreset.DARK.id)
    }
    var customLanguagePacks by remember { mutableStateOf(AppLanguageStore.listPacks(context)) }
    var plugins by remember { mutableStateOf(AppPluginStore.listPlugins(context)) }

    var dashboardCards by remember {
        mutableStateOf(SettingsBackup.loadDashboardCards(context))
    }
    var manualCfOverrideProfiles by remember { mutableStateOf(emptySet<String>()) }

    var selectedTab by rememberSaveable {
        mutableIntStateOf(if (profiles.isEmpty() && externalTabRequest == null) 4 else 0)
    }
    LaunchedEffect(externalTabRequest) {
        if (externalTabRequest != null) {
            selectedTab = externalTabRequest
            onExternalTabHandled()
        }
    }
    val guiCam = remember(state.webcams) {
        state.webcams.firstOrNull {
            it.isRemoteScreen && (it.streamUrl.contains("/screen", true) || it.name.equals("gui", true))
        } ?: state.webcams.firstOrNull { it.isRemoteScreen }
    }

    DisposableEffect(Unit) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                mainHandler.post { networkChangeTick++ }
            }
            override fun onLost(network: Network) {
                mainHandler.post { networkChangeTick++ }
            }
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    mainHandler.post { networkChangeTick++ }
                }
            }
        }
        try {
            cm.registerDefaultNetworkCallback(callback)
        } catch (_: Exception) { }
        onDispose {
            try {
                cm.unregisterNetworkCallback(callback)
            } catch (_: Exception) { }
        }
    }

    LaunchedEffect(activeProfile?.id, state.printState, state.filename, powerState.totalKwh, powerState.online) {
        val pid = activeProfile?.id ?: return@LaunchedEffect
        PrintEnergyTracker.onPrintStateUpdate(
            context = context,
            profileId = pid,
            printState = state.printState,
            filename = state.filename,
            powerState = powerState
        )
    }

    LaunchedEffect(activeProfile?.id, activeProfile?.connectionMode, autoSwitchLanCf, networkChangeTick) {
        if (autoSwitchLanCf &&
            activeProfile != null &&
            !activeProfile.isSnapmakerCloud &&
            !(activeProfile.connectionMode == PrinterConnectionMode.CF && activeProfile.id in manualCfOverrideProfiles) &&
            activeProfile.remoteUrl.isNotBlank() &&
            activeProfile.host.isNotBlank()
        ) {
            // Chvíli počkej, než Android dokončí přepnutí routovací tabulky na Wi-Fi
            kotlinx.coroutines.delay(800)
            var lanOk = withContext(Dispatchers.IO) {
                isLanReachable(activeProfile.host, activeProfile.port)
            }
            // Při selhání (nabíhající Wi-Fi nebo krátká špička latence) zkus ještě jednou před případným přepnutím
            if (!lanOk) {
                kotlinx.coroutines.delay(1200)
                lanOk = withContext(Dispatchers.IO) {
                    isLanReachable(activeProfile.host, activeProfile.port)
                }
            }
            val desiredMode = if (lanOk) PrinterConnectionMode.LAN else PrinterConnectionMode.CF
            if (activeProfile.connectionMode != desiredMode || activeProfile.useRemote != !lanOk) {
                val updated = activeProfile.withConnectionMode(desiredMode)
                profiles = profiles.map { if (it.id == updated.id) updated else it }
                saveProfiles(context, profiles, activeProfileId)
                PrinterSession.applyProfile(updated, mqttConfig, context)
                PrinterStatusWidget.requestAllUpdates(context)
                PrinterCameraWidget.requestAllUpdates(context)
            }
        }
    }

    LaunchedEffect(activeProfile, mqttConfig) {
        PrinterSession.applyProfile(activeProfile, mqttConfig, context)
        cz.klipper.klippercontrol.wear.PhoneWearSyncManager.syncConfig(context)
    }

    LaunchedEffect(Unit) {
        cz.klipper.klippercontrol.auto.CarMediaBridge.syncFromPrefs(context)
        cz.klipper.klippercontrol.wear.PhoneWearSyncManager.syncConfig(context)
    }

    LaunchedEffect(state.connected, state.printState, state.progress, state.bedTemp, activeProfile?.id) {
        cz.klipper.klippercontrol.wear.PhoneWearSyncManager.pushStateToWatches(context)
    }

    LaunchedEffect(runInBackground) {
        if (runInBackground) {
            PrinterBackgroundService.start(context)
        } else {
            PrinterBackgroundService.stop(context)
        }
    }

    val isSnapmakerCloud = activeProfile?.isSnapmakerCloud == true

    LaunchedEffect(state.hasExtendedFw, isSnapmakerCloud) {
        if ((!state.hasExtendedFw || isSnapmakerCloud) && selectedTab == 3) {
            selectedTab = 0
        }
    }

    var lastPrintState by remember { mutableStateOf(state.printState) }
    LaunchedEffect(state.printState, state.printMessage) {
        if (!runInBackground && state.printState != lastPrintState) {
            val strings = resolveStringsWithPacks(selectedLangCode, customLanguagePacks).first
            val file = state.filename.ifBlank { strings.notifUnknownFile }
            val pct = "${(state.progress * 100).toInt()}% ${strings.notifProgressSuffix}"
            val reason = state.printMessage.takeIf { it.isNotBlank() }?.let { " — $it" } ?: ""
            val pName = activeProfile?.name?.ifBlank { "Klipper" } ?: "Klipper"

            when (state.printState) {
                "complete" -> NotificationHelper.sendPrintAlert(
                    context,
                    "$pName: ${strings.notifPrintComplete}",
                    "$file ($pct)"
                )
                "paused" -> NotificationHelper.sendPrintAlert(
                    context,
                    "$pName: ${strings.notifPrintPaused}",
                    "$file ($pct)"
                )
                "error" -> NotificationHelper.sendPrintAlert(
                    context,
                    "$pName: ${strings.notifPrintError}",
                    "$file ($pct)$reason"
                )
            }
            lastPrintState = state.printState
        }
    }

    val currentRunInBackground by rememberUpdatedState(runInBackground)
    DisposableEffect(isCarSurface) {
        onDispose {
            if (!currentRunInBackground && !isCarSurface && !PrinterSession.isCarActive) {
                moonraker.disconnect()
                powerController.stop()
                dryerController.stop()
            }
        }
    }

    val configuration = LocalConfiguration.current
    val (resolvedStrings, extraStrings) = remember(selectedLangCode, customLanguagePacks, configuration) {
        resolveStringsWithPacks(selectedLangCode, customLanguagePacks)
    }
    LaunchedEffect(selectedLangCode, configuration) {
        Tr.setLanguage(selectedLangCode)
    }

    MaterialTheme(colorScheme = appThemeColorScheme(themeId)) {
    Surface(modifier = Modifier.fillMaxSize()) {
    CompositionLocalProvider(
        LocalStrings provides resolvedStrings,
        LocalExtraStrings provides extraStrings
    ) {
        val s = LocalStrings.current

        val navItems = buildList {
            add(Triple(0, Icons.Default.Home, s.tabPrinter))
            add(Triple(5, Icons.AutoMirrored.Filled.List, s.tabFiles))
            add(Triple(7, Icons.Default.Edit, s.tabSlicer))
            add(Triple(1, Icons.Default.Build, s.tabControl))
            add(Triple(6, Icons.Default.PlayArrow, s.tabConsole))
            add(Triple(2, Icons.Default.Menu, s.tabHeads))
            if (state.hasExtendedFw && !isSnapmakerCloud) {
                add(Triple(3, Icons.Default.Info, s.tabFw))
            }
            add(Triple(4, Icons.Default.Settings, s.tabSettings))
        }

        val content: @Composable () -> Unit = {
            when (selectedTab) {
                0 -> PrinterTab(
                    state = state,
                    moonraker = moonraker,
                    powerState = powerState,
                    powerController = powerController,
                    autoPowerOff = autoPowerOff,
                    snapshotIntervalMs = snapshotIntervalMs,
                    onSnapshotIntervalChange = { ms ->
                        snapshotIntervalMs = ms
                        prefs.edit { putLong("snapshot_interval_ms", ms) }
                    },
                    mjpegFps = mjpegFps,
                    onMjpegFpsChange = { fps ->
                        val clamped = fps.coerceIn(0, 60)
                        mjpegFps = clamped
                        prefs.edit { putInt("mjpeg_fps", clamped) }
                    },
                    cfCamMode = cfCamMode,
                    onCfCamModeChange = { mode ->
                        val norm = if (mode.equals("snapshot", true)) "snapshot" else "mjpeg"
                        cfCamMode = norm
                        prefs.edit { putString("cf_cam_mode", norm) }
                    },
                    profiles = profiles,
                    activeProfile = activeProfile,
                    isWide = isWide,
                    dashboardCards = dashboardCards,
                    plugins = plugins,
                    onToggleAutoPowerOff = { enabled ->
                        PrinterSession.setAutoPowerOff(enabled)
                        if (enabled && !runInBackground) {
                            runInBackground = true
                            prefs.edit { putBoolean("run_in_background", true) }
                        }
                    },
                    onSelectProfile = { p ->
                        activeProfileId = p.id
                        saveProfiles(context, profiles, p.id)
                        PrinterStatusWidget.requestAllUpdates(context)
                        PrinterCameraWidget.requestAllUpdates(context)
                    },
                    onSelectConnectionMode = { nextMode ->
                        if (activeProfile != null && nextMode != activeProfile.connectionMode) {
                            manualCfOverrideProfiles = if (nextMode == PrinterConnectionMode.CF) {
                                manualCfOverrideProfiles + activeProfile.id
                            } else {
                                manualCfOverrideProfiles - activeProfile.id
                            }
                            val updated = activeProfile.withConnectionMode(nextMode)
                            profiles = profiles.map { if (it.id == updated.id) updated else it }
                            saveProfiles(context, profiles, activeProfileId)
                            PrinterSession.applyProfile(updated, mqttConfig, context)
                            PrinterStatusWidget.requestAllUpdates(context)
                            PrinterCameraWidget.requestAllUpdates(context)
                        }
                    },
                    onOpenSettings = { selectedTab = 4 }
                )
                1 -> VisualControlTab(state, moonraker, isWide)
                2 -> FilamentHeadsTab(state, moonraker, isWide, isSnapmakerCloud = isSnapmakerCloud)
                3 -> ExtendedFwTab(
                    activeProfile = activeProfile,
                    guiCam = guiCam
                )
                4 -> SettingsTab(
                    profiles = profiles,
                    activeProfile = activeProfile,
                    mqttConfig = mqttConfig,
                    selectedLangCode = selectedLangCode,
                    themeId = themeId,
                    onThemeChange = { nextTheme ->
                        themeId = nextTheme
                        prefs.edit { putString("app_theme", nextTheme) }
                    },
                    customLanguagePacks = customLanguagePacks,
                    plugins = plugins,
                    onReloadPlugins = { plugins = AppPluginStore.listPlugins(context) },
                    runInBackground = runInBackground,
                    autoSwitchLanCf = autoSwitchLanCf,
                    onToggleAutoSwitchLanCf = { enabled ->
                        autoSwitchLanCf = enabled
                        prefs.edit { putBoolean("auto_switch_lan_cf", enabled) }
                    },
                    multiacePreflight = multiacePreflight,
                    onToggleMultiacePreflight = { enabled ->
                        multiacePreflight = enabled
                        prefs.edit { putBoolean("multiace_preflight", enabled) }
                    },
                    multiaceSelect = multiaceSelect,
                    onMultiaceSelectChange = { value ->
                        multiaceSelect = value
                        prefs.edit { putString("multiace_select", value) }
                    },
                    multiaceTolerance = multiaceTolerance,
                    onMultiaceToleranceChange = { value ->
                        multiaceTolerance = value
                        prefs.edit { putString("multiace_tolerance", value) }
                    },
                    dashboardCards = dashboardCards,
                    onDashboardCardsChange = { nextCards ->
                        val normalized = normalizeDashboardCards(nextCards)
                        dashboardCards = normalized
                        SettingsBackup.saveDashboardCards(context, normalized)
                    },
                    connected = state.connected,
                    statusText = state.statusText,
                    moonraker = moonraker,
                    isWide = isWide,
                    onLanguageCodeChange = { newCode ->
                        selectedLangCode = newCode
                        prefs.edit { putString("lang", newCode) }
                        cz.klipper.klippercontrol.wear.PhoneWearSyncManager.syncConfig(context)
                    },
                    onReloadLanguagePacks = {
                        customLanguagePacks = AppLanguageStore.listPacks(context)
                    },
                    snapshotIntervalMs = snapshotIntervalMs,
                    onSnapshotIntervalChange = { ms ->
                        snapshotIntervalMs = ms
                        prefs.edit { putLong("snapshot_interval_ms", ms) }
                    },
                    mjpegFps = mjpegFps,
                    onMjpegFpsChange = { fps ->
                        val clamped = fps.coerceIn(0, 60)
                        mjpegFps = clamped
                        prefs.edit { putInt("mjpeg_fps", clamped) }
                    },
                    cfCamMode = cfCamMode,
                    onCfCamModeChange = { mode ->
                        val norm = if (mode.equals("snapshot", true)) "snapshot" else "mjpeg"
                        cfCamMode = norm
                        prefs.edit { putString("cf_cam_mode", norm) }
                    },
                    onToggleBackground = { enabled ->
                        runInBackground = enabled
                        prefs.edit { putBoolean("run_in_background", enabled) }
                    },
                    onSelectProfile = { p ->
                        activeProfileId = p.id
                        saveProfiles(context, profiles, p.id)
                        PrinterStatusWidget.requestAllUpdates(context)
                        PrinterCameraWidget.requestAllUpdates(context)
                    },
                    onSaveProfile = { updated ->
                        val exists = profiles.any { it.id == updated.id }
                        profiles = if (exists) {
                            profiles.map { if (it.id == updated.id) updated else it }
                        } else {
                            profiles + updated
                        }
                        activeProfileId = updated.id
                        saveProfiles(context, profiles, updated.id)
                        PrinterSession.applyProfile(updated, mqttConfig, context)
                        PrinterStatusWidget.requestAllUpdates(context)
                        PrinterCameraWidget.requestAllUpdates(context)
                    },
                    onDeleteProfile = { idToDelete ->
                        profiles = profiles.filterNot { it.id == idToDelete }
                        activeProfileId = if (activeProfileId == idToDelete) {
                            profiles.firstOrNull()?.id.orEmpty()
                        } else {
                            activeProfileId.takeIf { id -> profiles.any { it.id == id } }
                                ?: profiles.firstOrNull()?.id.orEmpty()
                        }
                        saveProfiles(context, profiles, activeProfileId)
                        val nextActive = profiles.firstOrNull { it.id == activeProfileId } ?: profiles.firstOrNull()
                        PrinterSession.applyProfile(nextActive, mqttConfig, context)
                        PrinterStatusWidget.requestAllUpdates(context)
                        PrinterCameraWidget.requestAllUpdates(context)
                    },
                    onSaveMqttConfig = { cfg ->
                        mqttConfig = cfg
                        saveMqttConfig(context, cfg)
                    },
                    onImportBackup = { backup ->
                        profiles = backup.profiles
                        activeProfileId = backup.activeProfileId
                        mqttConfig = backup.mqttConfig
                        backup.languageCode.let { selectedLangCode = it }
                        backup.themeId?.let { importedTheme ->
                            themeId = importedTheme
                            prefs.edit { putString("app_theme", importedTheme) }
                        }
                        backup.runInBackground?.let { runInBackground = it }
                        backup.snapshotIntervalMs?.let { snapshotIntervalMs = it }
                        backup.mjpegFps?.let { mjpegFps = it.coerceIn(0, 60) }
                        backup.cfCamMode?.let {
                            cfCamMode = if (it.equals("snapshot", true)) "snapshot" else "mjpeg"
                        }
                        backup.autoSwitchLanCf?.let { autoSwitchLanCf = it }
                        backup.multiacePreflight?.let { multiacePreflight = it }
                        backup.multiaceSelect?.let { multiaceSelect = it }
                        backup.multiaceTolerance?.let { multiaceTolerance = it }
                        backup.dashboardCards?.let { importedCards ->
                            val normalized = normalizeDashboardCards(importedCards)
                            dashboardCards = normalized
                            SettingsBackup.saveDashboardCards(context, normalized)
                        }

                        saveProfiles(context, backup.profiles, backup.activeProfileId)
                        saveMqttConfig(context, backup.mqttConfig)
                        prefs.edit {
                            putString("lang", backup.languageCode)
                            backup.runInBackground?.let { putBoolean("run_in_background", it) }
                            backup.snapshotIntervalMs?.let { putLong("snapshot_interval_ms", it) }
                            backup.mjpegFps?.let { putInt("mjpeg_fps", it.coerceIn(0, 60)) }
                            backup.cfCamMode?.let {
                                putString("cf_cam_mode", if (it.equals("snapshot", true)) "snapshot" else "mjpeg")
                            }
                            backup.autoSwitchLanCf?.let { putBoolean("auto_switch_lan_cf", it) }
                            backup.multiacePreflight?.let { putBoolean("multiace_preflight", it) }
                            backup.multiaceSelect?.let { putString("multiace_select", it) }
                            backup.multiaceTolerance?.let { putString("multiace_tolerance", it) }
                        }

                        backup.energySettings?.let { PrintEnergyTracker.saveSettings(context, it) }
                        backup.energyRecords?.let { PrintEnergyTracker.replaceRecords(context, it) }
                        backup.aaCoolwalkMediaWidget?.let {
                            cz.klipper.klippercontrol.auto.CarMediaBridge.setEnabled(context, it)
                        }

                        customLanguagePacks = AppLanguageStore.listPacks(context)
                        plugins = AppPluginStore.listPlugins(context)
                        val newActive = backup.profiles.firstOrNull { it.id == backup.activeProfileId }
                            ?: backup.profiles.firstOrNull()
                        PrinterSession.applyProfile(newActive, backup.mqttConfig, context)
                        SettingsBackup.restoreFilaments(context, backup.filaments)
                        PrinterStatusWidget.requestAllUpdates(context)
                        PrinterCameraWidget.requestAllUpdates(context)
                        cz.klipper.klippercontrol.wear.PhoneWearSyncManager.syncConfig(context)
                    }
                )
                5 -> key(activeProfile?.id ?: "empty") {
                    FilesTab(
                        moonraker = moonraker,
                        profileId = activeProfile?.id.orEmpty(),
                        isSnapmakerCloud = isSnapmakerCloud,
                        onPrintStarted = { selectedTab = 0 },
                        onOpenSlicerTab = { selectedTab = 7 }
                    )
                }
                6 -> MacrosConsoleTab(
                    state = state,
                    moonraker = moonraker,
                    isWide = isWide
                )
                7 -> SlicerTab(
                    moonraker = moonraker,
                    printerState = state,
                    activeProfile = activeProfile,
                    multiacePreflight = multiacePreflight,
                    multiaceSelect = multiaceSelect,
                    multiaceTolerance = multiaceTolerance,
                    onPickPrinterModel = { selectedTab = 5 },
                    onPrintStarted = { selectedTab = 0 }
                )
            }
        }

        Scaffold(
            bottomBar = {
                if (!isWide) {
                    val labelFontSize = if (navItems.size > 6) 9.sp else 10.sp
                    Surface(
                        tonalElevation = 3.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .height(62.dp)
                                .padding(horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            navItems.forEach { (idx, icon, label) ->
                                val selected = selectedTab == idx
                                val contentColor = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clickable { selectedTab = idx }
                                        .padding(vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(
                                                if (selected) MaterialTheme.colorScheme.secondaryContainer
                                                else Color.Transparent
                                            )
                                            .padding(horizontal = 10.dp, vertical = 3.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = label,
                                            tint = if (selected) {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            } else {
                                                contentColor
                                            },
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = label,
                                        color = contentColor,
                                        fontSize = labelFontSize,
                                        lineHeight = 11.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        ) { padding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        when {
                            isCarSurface -> Modifier.padding(carContentPadding)
                            isWide -> Modifier.safeDrawingPadding()
                            else -> Modifier.padding(padding)
                        }
                    )
            ) {
                if (isWide) {
                    if (isCarSurface) {
                        Surface(
                            tonalElevation = 2.dp,
                            modifier = Modifier.width(64.dp).fillMaxHeight()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(vertical = 4.dp, horizontal = 3.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                navItems.forEach { (idx, icon, label) ->
                                    val selected = selectedTab == idx
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(
                                                if (selected) MaterialTheme.colorScheme.secondaryContainer
                                                else Color.Transparent
                                            )
                                            .clickable { selectedTab = idx }
                                            .padding(vertical = 6.dp, horizontal = 2.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = label,
                                            tint = if (selected) {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = label,
                                            fontSize = 9.sp,
                                            lineHeight = 10.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        NavigationRail {
                            Column(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState()),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                navItems.forEach { (idx, icon, label) ->
                                    NavigationRailItem(
                                        selected = selectedTab == idx,
                                        onClick = { selectedTab = idx },
                                        icon = { Icon(icon, contentDescription = null) },
                                        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                    )
                                }
                            }
                        }
                    }
                }
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    key("main_tab_host") {
                        content()
                    }
                }
            }
        }
        sharedUri?.let { uri ->
            val fileName = remember(uri) { getFileNameFromUri(context, uri) ?: "shared.gcode" }
            val ext = remember(fileName) { fileName.substringAfterLast('.', "").lowercase() }
            val canOpenInSlicer = !isCarSurface && ext in setOf("stl", "3mf", "obj", "step", "stp", "amf", "svg", "zip")
            var uploading by remember(uri) { mutableStateOf(false) }

            fun doUpload(startPrint: Boolean) {
                uploading = true
                val bytes = try {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                } catch (_: Exception) { null }
                if (bytes == null) {
                    uploading = false
                    Toast.makeText(context, s.cannotReadFile, Toast.LENGTH_LONG).show()
                    return
                }
                moonraker.uploadFileBytes("gcodes", fileName, bytes, startPrint) { ok, err ->
                    uploading = false
                    if (ok) {
                        Toast.makeText(context, "${s.uploadedPrefix}: $fileName", Toast.LENGTH_SHORT).show()
                        if (startPrint) selectedTab = 0
                        onClearSharedUri()
                    } else {
                        Toast.makeText(context, "${s.errorPrefix}: $err", Toast.LENGTH_LONG).show()
                    }
                }
            }

            AppAlertDialog(
                onDismissRequest = { if (!uploading) onClearSharedUri() },
                title = { Text("${s.uploadToPrinterTitle} ${activeProfile?.name ?: "Klipper"}") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(fileName, fontWeight = FontWeight.Bold)
                        if (canOpenInSlicer) {
                            FilledTonalButton(
                                enabled = !uploading,
                                onClick = {
                                    cz.klipper.klippercontrol.slicer.OrcaEmbeddedHost.openUri(context, uri)
                                    selectedTab = 7
                                    onClearSharedUri()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Otevřít v Orca Sliceru")
                            }
                        }
                        if (uploading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                },
                confirmButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(enabled = !uploading, onClick = { doUpload(false) }) {
                            Text(s.uploadOnly)
                        }
                        Button(enabled = !uploading, onClick = { doUpload(true) }) {
                            Text(s.printAction)
                        }
                    }
                },
                dismissButton = {
                    TextButton(enabled = !uploading, onClick = onClearSharedUri) { Text(s.cancel) }
                }
            )
        }
    }
    }
    }
}

@Composable
private fun ConnectionModeSwitcher(
    modes: List<PrinterConnectionMode>,
    currentMode: PrinterConnectionMode,
    onSelectMode: (PrinterConnectionMode) -> Unit,
    isCarSurface: Boolean = false,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    fun modeLabel(mode: PrinterConnectionMode): String = when (mode) {
        PrinterConnectionMode.LAN -> "LAN"
        PrinterConnectionMode.CF -> "CF"
        PrinterConnectionMode.SNAPMAKER_CLOUD -> "SM Cloud"
    }
    Box(modifier = modifier) {
        FilterChip(
            selected = currentMode != PrinterConnectionMode.LAN,
            onClick = { if (modes.size > 1) expanded = true },
            label = {
                Text(
                    text = modeLabel(currentMode),
                    maxLines = 1,
                    softWrap = false
                )
            },
            trailingIcon = if (modes.size > 1) {
                {
                    Icon(
                        Icons.Default.ArrowDropDown,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            } else null,
            modifier = if (isCarSurface) Modifier.height(34.dp) else Modifier
        )
        if (!isCarSurface) {
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                modes.forEach { mode ->
                    val selected = mode == currentMode
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = modeLabel(mode),
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        trailingIcon = if (selected) {
                            { Icon(Icons.Default.Check, contentDescription = null) }
                        } else null,
                        onClick = {
                            expanded = false
                            if (!selected) onSelectMode(mode)
                        }
                    )
                }
            }
        } else if (expanded) {
            AppAlertDialog(
                onDismissRequest = { expanded = false },
                title = { Text("Connection") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        modes.forEach { mode ->
                            val selected = mode == currentMode
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        expanded = false
                                        if (!selected) onSelectMode(mode)
                                    },
                                border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = modeLabel(mode),
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                    )
                                    if (selected) {
                                        Icon(Icons.Default.Check, contentDescription = null)
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { expanded = false }) { Text("OK") }
                }
            )
        }
    }
}

@Composable
fun PrinterTab(
    state: PrinterState,
    moonraker: MoonrakerClient,
    powerState: PowerState,
    powerController: PowerController,
    autoPowerOff: Boolean,
    profiles: List<PrinterProfile>,
    snapshotIntervalMs: Long,
    onSnapshotIntervalChange: (Long) -> Unit = {},
    mjpegFps: Int = 0,
    onMjpegFpsChange: (Int) -> Unit = {},
    cfCamMode: String = "mjpeg",
    onCfCamModeChange: (String) -> Unit = {},
    activeProfile: PrinterProfile?,
    isWide: Boolean,
    dashboardCards: List<DashboardCardConfig> = defaultDashboardCards(),
    plugins: List<PrinterPlugin> = emptyList(),
    onToggleAutoPowerOff: (Boolean) -> Unit,
    onSelectProfile: (PrinterProfile) -> Unit,
    onSelectConnectionMode: (PrinterConnectionMode) -> Unit,
    onOpenSettings: () -> Unit = {}
) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val filamentSlots = remember(state.toolheads) { loadFilamentSlots(context) }
    val isSnapmakerCloud = activeProfile?.isSnapmakerCloud == true

    val fallbackCamUrl = activeProfile?.fallbackCamUrl.orEmpty()
    val fallbackCamMode = activeProfile?.fallbackCamMode ?: WebRtcMode.CAMERA_STREAMER
    val effectiveCams = remember(isSnapmakerCloud, state.webcams, fallbackCamUrl, fallbackCamMode) {
        if (isSnapmakerCloud) {
            emptyList()
        } else if (state.webcams.isNotEmpty()) {
            state.webcams
        } else if (fallbackCamUrl.isNotBlank()) {
            val svc = when (fallbackCamMode) {
                WebRtcMode.WHEP, WebRtcMode.GO2RTC_WS -> "webrtc-go2rtc"
                WebRtcMode.JANUS -> "webrtc-janus"
                WebRtcMode.UV4L -> "webrtc-uv4l"
                else -> "webrtc-camerastreamer"
            }
            listOf(
                WebcamInfo(
                    name = "Camera",
                    streamUrl = fallbackCamUrl.trim(),
                    service = svc,
                    snapshotUrl = ""
                )
            )
        } else {
            emptyList()
        }
    }

    var selectedCamIndex by rememberSaveable(activeProfile?.id) { mutableStateOf<Int?>(null) }
    var selectedCamMode by rememberSaveable(activeProfile?.id, activeProfile?.useRemote) { mutableStateOf<AndroidCamMode?>(null) }
    var autoFallbackMode by remember(activeProfile?.id, selectedCamIndex, activeProfile?.useRemote) { mutableStateOf<AndroidCamMode?>(null) }
    var camRunning by rememberSaveable(activeProfile?.id) { mutableStateOf(true) }
    var showCamSettingsDialog by remember { mutableStateOf(false) }
    var webReloadTrigger by remember { mutableIntStateOf(0) }

    val defaultCamIndex = remember(effectiveCams) {
        val realIdx = effectiveCams.indexOfFirst { !it.isRemoteScreen }
        if (realIdx >= 0) realIdx else 0
    }
    val safeCamIndex = (selectedCamIndex ?: defaultCamIndex)
        .coerceIn(0, (effectiveCams.size - 1).coerceAtLeast(0))
    val detectedCam = effectiveCams.getOrNull(safeCamIndex)

    LaunchedEffect(detectedCam?.streamUrl, detectedCam?.snapshotUrl, detectedCam?.service) {
        autoFallbackMode = null
    }

    val isCarSurface = LocalIsCarSurface.current
    val useRemote = activeProfile?.useRemote == true
    val activeToken = if (useRemote) activeProfile?.remoteToken.orEmpty() else ""

    LaunchedEffect(cfCamMode, useRemote) {
        if (useRemote) {
            selectedCamMode = null
            autoFallbackMode = null
        }
    }

    val profileCamBase = remember(
        activeProfile?.id,
        activeProfile?.useRemote,
        activeProfile?.host,
        activeProfile?.port,
        activeProfile?.remoteUrl
    ) {
        if (activeProfile == null) "" else if (activeProfile.useRemote && activeProfile.remoteUrl.isNotBlank()) {
            activeProfile.effectiveEndpoint().trimEnd('/')
        } else {
            val cleanHost = activeProfile.host.removePrefix("http://").removePrefix("https://").trim().trimEnd('/').substringBefore(":")
            val portNum = activeProfile.port.trim().toIntOrNull()
            if (cleanHost.isBlank()) ""
            else if (portNum != null && portNum !in 7125..7135 && portNum != 80) "http://$cleanHost:$portNum"
            else "http://$cleanHost"
        }
    }

    val (effectiveMjpegUrl, effectiveAltMjpegUrl) = remember(detectedCam, profileCamBase, mjpegFps) {
        derivePrimaryAndAltMjpegUrls(detectedCam, profileCamBase, mjpegFps)
    }
    val (effectiveSnapshotUrl, effectiveAltSnapshotUrl) = remember(detectedCam, profileCamBase) {
        derivePrimaryAndAltSnapshotUrls(detectedCam, profileCamBase)
    }
    val controlUrl = remember(detectedCam, profileCamBase) {
        deriveV4l2ControlUrl(detectedCam, profileCamBase)
    }

    val defaultCamMode = remember(detectedCam, useRemote, isCarSurface, cfCamMode, effectiveMjpegUrl) {
        when {
            detectedCam?.isRemoteScreen == true -> AndroidCamMode.REMOTE_SCREEN
            isCarSurface -> AndroidCamMode.SNAPSHOT
            useRemote -> {
                val wantsSnapshot = cfCamMode.equals("snapshot", ignoreCase = true)
                val proto = detectedCam?.detectedProtocol
                if (!wantsSnapshot &&
                    effectiveMjpegUrl.isNotBlank() &&
                    proto != WebcamProtocol.HLS &&
                    proto != WebcamProtocol.RTSP &&
                    proto != WebcamProtocol.VIDEO_STREAM
                ) {
                    AndroidCamMode.MJPEG
                } else {
                    AndroidCamMode.SNAPSHOT
                }
            }
            detectedCam?.detectedProtocol == WebcamProtocol.HLS -> AndroidCamMode.HLS
            detectedCam?.detectedProtocol == WebcamProtocol.RTSP -> AndroidCamMode.RTSP
            detectedCam?.detectedProtocol == WebcamProtocol.VIDEO_STREAM -> AndroidCamMode.VIDEO
            detectedCam?.isWebRtc == true -> AndroidCamMode.WEBRTC
            detectedCam?.detectedProtocol == WebcamProtocol.SNAPSHOT ||
                detectedCam?.detectedProtocol == WebcamProtocol.ADAPTIVE_MJPEG -> AndroidCamMode.SNAPSHOT
            else -> AndroidCamMode.MJPEG
        }
    }
    val activeCamMode = remember(selectedCamMode, autoFallbackMode, defaultCamMode, detectedCam) {
        val chosen = selectedCamMode ?: autoFallbackMode ?: defaultCamMode
        when {
            chosen == AndroidCamMode.WEBRTC && detectedCam?.isWebRtc != true -> defaultCamMode
            chosen == AndroidCamMode.REMOTE_SCREEN && detectedCam?.isRemoteScreen != true -> defaultCamMode
            chosen == AndroidCamMode.HLS && detectedCam?.detectedProtocol != WebcamProtocol.HLS -> defaultCamMode
            chosen == AndroidCamMode.RTSP && detectedCam?.detectedProtocol != WebcamProtocol.RTSP -> defaultCamMode
            chosen == AndroidCamMode.VIDEO && detectedCam?.detectedProtocol != WebcamProtocol.VIDEO_STREAM -> defaultCamMode
            else -> chosen
        }
    }

    val effectiveCamUrl = detectedCam?.streamUrl?.ifBlank { fallbackCamUrl } ?: fallbackCamUrl
    val effectiveIsWebRtc = detectedCam?.isWebRtc ?: true
    val effectiveWebRtcMode = detectedCam?.webrtcMode ?: fallbackCamMode
    val remoteScreenUrl = remember(detectedCam, activeProfile?.id, useRemote, activeProfile?.host, activeProfile?.remoteUrl) {
        if (detectedCam?.isRemoteScreen == true) resolveAndroidRemoteScreenUrl(detectedCam, activeProfile) else ""
    }

    var cameraStatus by remember { mutableStateOf(s.cameraInactive) }
    var webrtcClient by remember { mutableStateOf<WebRtcClient?>(null) }

    var tempDialogTarget by remember { mutableStateOf<Triple<String, Int, (Int) -> Unit>?>(null) }
    var showExcludeDialog by remember { mutableStateOf(false) }
    var showGcodePreviewDialog by remember { mutableStateOf(false) }
    var showFullscreenCam by rememberSaveable { mutableStateOf(false) }
    var showProfileMenu by remember { mutableStateOf(false) }
    var showPowerOffConfirm by remember { mutableStateOf(false) }
    var showFleetDialog by remember { mutableStateOf(false) }
    var showKlipperErrorDialog by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(isSnapmakerCloud, activeProfile?.id) {
        onDispose {
            if (isSnapmakerCloud) {
                moonraker.stopSnapmakerCameraMonitor()
            }
        }
    }
    DisposableEffect(activeProfile?.id, effectiveCamUrl, effectiveIsWebRtc, effectiveWebRtcMode, activeCamMode) {
        onDispose {
            webrtcClient?.release()
            webrtcClient = null
        }
    }
    DisposableEffect(lifecycleOwner, webrtcClient, activeCamMode, effectiveCamUrl, effectiveWebRtcMode, activeToken, camRunning) {
        val observer = LifecycleEventObserver { _, event ->
            val client = webrtcClient ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_STOP -> client.stop()
                Lifecycle.Event.ON_START -> {
                    if (camRunning && activeCamMode == AndroidCamMode.WEBRTC && !showFullscreenCam && effectiveCamUrl.isNotBlank()) {
                        client.start(effectiveCamUrl, effectiveWebRtcMode, activeToken)
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val effectiveSnapIntervalMs = remember(detectedCam, snapshotIntervalMs, useRemote) {
        if (!useRemote && detectedCam?.detectedProtocol == WebcamProtocol.ADAPTIVE_MJPEG) {
            (1000L / detectedCam.targetFps.coerceIn(1, 30)).coerceIn(150L, 1000L)
        } else {
            snapshotIntervalMs
        }
    }

    val camFlipH = detectedCam?.flipHorizontal == true
    val camFlipV = detectedCam?.flipVertical == true
    val camRotation = detectedCam?.rotation ?: 0

    val hasCameraContent = when (activeCamMode) {
        AndroidCamMode.REMOTE_SCREEN -> remoteScreenUrl.isNotBlank()
        AndroidCamMode.SNAPSHOT -> effectiveSnapshotUrl.isNotBlank()
        AndroidCamMode.WEBRTC, AndroidCamMode.HLS, AndroidCamMode.RTSP, AndroidCamMode.VIDEO -> effectiveCamUrl.isNotBlank()
        AndroidCamMode.MJPEG -> effectiveMjpegUrl.isNotBlank()
    }

    val availableCamModes = remember(detectedCam, effectiveMjpegUrl, effectiveSnapshotUrl, effectiveCamUrl) {
        buildList {
            if (detectedCam?.isRemoteScreen == true) {
                add(AndroidCamMode.REMOTE_SCREEN)
            } else {
                if (detectedCam?.isWebRtc == true) add(AndroidCamMode.WEBRTC)
                if (detectedCam?.detectedProtocol == WebcamProtocol.HLS && effectiveCamUrl.isNotBlank()) add(AndroidCamMode.HLS)
                if (detectedCam?.detectedProtocol == WebcamProtocol.RTSP && effectiveCamUrl.isNotBlank()) add(AndroidCamMode.RTSP)
                if (detectedCam?.detectedProtocol == WebcamProtocol.VIDEO_STREAM && effectiveCamUrl.isNotBlank()) add(AndroidCamMode.VIDEO)
                if (effectiveMjpegUrl.isNotBlank()) add(AndroidCamMode.MJPEG)
                if (effectiveSnapshotUrl.isNotBlank()) add(AndroidCamMode.SNAPSHOT)
            }
        }
    }

    val triggerCamAutoFallback: (String) -> Unit = { _ ->
        if (selectedCamMode == null) {
            when {
                activeCamMode != AndroidCamMode.MJPEG && activeCamMode != AndroidCamMode.SNAPSHOT &&
                    detectedCam?.detectedProtocol != WebcamProtocol.RTSP &&
                    detectedCam?.detectedProtocol != WebcamProtocol.HLS &&
                    effectiveMjpegUrl.isNotBlank() && effectiveMjpegUrl != effectiveCamUrl -> {
                    autoFallbackMode = AndroidCamMode.MJPEG
                }
                activeCamMode != AndroidCamMode.SNAPSHOT && effectiveSnapshotUrl.isNotBlank() -> {
                    autoFallbackMode = AndroidCamMode.SNAPSHOT
                }
            }
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    val cameraCard = remember(
        isSnapmakerCloud,
        activeProfile?.id,
        state.connected,
        state.statusText,
        camRunning,
        showFullscreenCam,
        mjpegFps,
        cfCamMode,
        controlUrl,
        effectiveCams,
        safeCamIndex,
        activeCamMode,
        effectiveCamUrl,
        effectiveSnapshotUrl,
        effectiveAltSnapshotUrl,
        effectiveMjpegUrl,
        effectiveAltMjpegUrl,
        remoteScreenUrl,
        effectiveIsWebRtc,
        effectiveWebRtcMode,
        useRemote,
        activeToken,
        effectiveSnapIntervalMs,
        webReloadTrigger,
        camFlipH,
        camFlipV,
        camRotation,
        availableCamModes
    ) {
        movableContentOf {
            if (isSnapmakerCloud || hasCameraContent || effectiveCams.isNotEmpty()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(if (isCarSurface) 6.dp else 10.dp),
                        verticalArrangement = Arrangement.spacedBy(if (isCarSurface) 5.dp else 8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (isCarSurface) Modifier.heightIn(max = 185.dp) else Modifier)
                                .aspectRatio(16f / 9f)
                                .background(Color.Black),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSnapmakerCloud) {
                                if (camRunning && state.connected && !showFullscreenCam) {
                                    SnapshotCameraView(
                                        snapshotUrl = "snapmaker://cloud/${activeProfile?.id.orEmpty()}",
                                        remoteToken = "",
                                        intervalMs = snapshotIntervalMs,
                                        customFetcher = { moonraker.fetchSnapmakerCloudSnapshotBytes() },
                                        modifier = Modifier.fillMaxSize(),
                                        onStatus = { cameraStatus = it }
                                    )
                                } else {
                                    Text(
                                        text = when {
                                            showFullscreenCam -> "Snapmaker Cloud"
                                            !state.connected -> state.statusText.ifBlank { s.offline }
                                            else -> s.cameraInactive
                                        },
                                        color = Color.LightGray,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(16.dp)
                                    )
                                }
                            } else if (!camRunning) {
                                Text(
                                    text = s.cameraInactive,
                                    color = Color.LightGray,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            } else if (showFullscreenCam) {
                                Text(
                                    text = detectedCam?.name?.takeIf { it.isNotBlank() } ?: "Camera",
                                    color = Color.LightGray,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            } else {
                            when (activeCamMode) {
                                AndroidCamMode.REMOTE_SCREEN -> {
                                    if (!showFullscreenCam && remoteScreenUrl.isNotBlank()) {
                                        RemoteScreenWebView(
                                            url = remoteScreenUrl,
                                            remoteToken = activeToken,
                                            reloadTrigger = webReloadTrigger,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Text(
                                            text = s.remoteScreen,
                                            color = Color.LightGray,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                                AndroidCamMode.SNAPSHOT -> {
                                    SnapshotCameraView(
                                        snapshotUrl = effectiveSnapshotUrl,
                                        alternateUrl = effectiveAltSnapshotUrl,
                                        remoteToken = activeToken,
                                        intervalMs = effectiveSnapIntervalMs,
                                        flipHorizontal = camFlipH,
                                        flipVertical = camFlipV,
                                        rotation = camRotation,
                                        modifier = Modifier.fillMaxSize(),
                                        onStatus = { cameraStatus = it }
                                    )
                                }
                                AndroidCamMode.WEBRTC -> {
                                    AndroidView(
                                        factory = { ctx ->
                                            SurfaceViewRenderer(ctx).also { renderer ->
                                                renderer.setMirror(camFlipH)
                                                webrtcClient?.release()
                                                val client = WebRtcClient(
                                                    context = ctx,
                                                    renderer = renderer,
                                                    onStatus = { status -> cameraStatus = status },
                                                    onFatalError = triggerCamAutoFallback
                                                )
                                                webrtcClient = client
                                                client.start(effectiveCamUrl, effectiveWebRtcMode, activeToken)
                                            }
                                        },
                                        update = { renderer ->
                                            renderer.setMirror(camFlipH)
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                AndroidCamMode.HLS -> {
                                    Media3StreamView(
                                        url = effectiveCamUrl,
                                        protocol = WebcamProtocol.HLS,
                                        remoteToken = activeToken,
                                        flipHorizontal = camFlipH,
                                        flipVertical = camFlipV,
                                        rotation = camRotation,
                                        modifier = Modifier.fillMaxSize(),
                                        onStatus = { cameraStatus = it },
                                        onFatalError = triggerCamAutoFallback
                                    )
                                }
                                AndroidCamMode.RTSP -> {
                                    Media3StreamView(
                                        url = effectiveCamUrl,
                                        protocol = WebcamProtocol.RTSP,
                                        remoteToken = activeToken,
                                        flipHorizontal = camFlipH,
                                        flipVertical = camFlipV,
                                        rotation = camRotation,
                                        modifier = Modifier.fillMaxSize(),
                                        onStatus = { cameraStatus = it },
                                        onFatalError = triggerCamAutoFallback
                                    )
                                }
                                AndroidCamMode.VIDEO -> {
                                    Media3StreamView(
                                        url = effectiveCamUrl,
                                        protocol = WebcamProtocol.VIDEO_STREAM,
                                        remoteToken = activeToken,
                                        flipHorizontal = camFlipH,
                                        flipVertical = camFlipV,
                                        rotation = camRotation,
                                        modifier = Modifier.fillMaxSize(),
                                        onStatus = { cameraStatus = it },
                                        onFatalError = triggerCamAutoFallback
                                    )
                                }
                                AndroidCamMode.MJPEG -> {
                                    MjpegStreamView(
                                        url = effectiveMjpegUrl,
                                        alternateUrl = effectiveAltMjpegUrl,
                                        remoteToken = activeToken,
                                        flipHorizontal = camFlipH,
                                        flipVertical = camFlipV,
                                        rotation = camRotation,
                                        modifier = Modifier.fillMaxSize(),
                                        onStatus = { cameraStatus = it },
                                        onFatalError = triggerCamAutoFallback
                                    )
                                }
                            }
                            }
                        }

                        if (isSnapmakerCloud) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (!camRunning) {
                                        "Snapmaker Cloud • ${s.cameraInactive}"
                                    } else if (!state.connected) {
                                        "Snapmaker Cloud • ${state.statusText}"
                                    } else {
                                        "Snapmaker Cloud • $cameraStatus"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(end = 6.dp)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (camRunning) {
                                        OutlinedButton(onClick = {
                                            camRunning = false
                                            cameraStatus = s.stop
                                            moonraker.stopSnapmakerCameraMonitor()
                                        }) { Text(s.stop) }
                                    } else {
                                        Button(onClick = { camRunning = true }) { Text(s.connectCamera) }
                                    }
                                    if (!isCarSurface) {
                                        IconButton(
                                            onClick = { showCamSettingsDialog = true },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(Icons.Default.Settings, contentDescription = s.camSettingsTitle)
                                        }
                                    }
                                    OutlinedButton(
                                        enabled = state.connected,
                                        onClick = { showFullscreenCam = true }
                                    ) { Text("⛶") }
                                }
                            }
                        } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val label = when {
                                !camRunning -> s.cameraInactive
                                activeCamMode == AndroidCamMode.REMOTE_SCREEN -> "${detectedCam?.name ?: "GUI"} (${s.remoteScreen})"
                                activeCamMode == AndroidCamMode.MJPEG -> {
                                    val fpsBadge = if (mjpegFps > 0) " (${mjpegFps} fps)" else ""
                                    "$cameraStatus • ${detectedCam?.name?.ifBlank { "Cam" } ?: "Cam"}$fpsBadge"
                                }
                                else -> cameraStatus
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 6.dp)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (activeCamMode == AndroidCamMode.REMOTE_SCREEN && camRunning) {
                                    IconButton(
                                        onClick = { webReloadTrigger++ },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = s.refresh)
                                    }
                                }
                                if (activeCamMode == AndroidCamMode.WEBRTC) {
                                    if (camRunning) {
                                        OutlinedButton(onClick = {
                                            camRunning = false
                                            webrtcClient?.stop()
                                            cameraStatus = s.stop
                                        }) {
                                            Text(s.stop)
                                        }
                                    } else {
                                        Button(onClick = {
                                            camRunning = true
                                            webrtcClient?.start(effectiveCamUrl, effectiveWebRtcMode, activeToken)
                                        }) {
                                            Text(s.connectCamera)
                                        }
                                    }
                                } else {
                                    if (camRunning) {
                                        OutlinedButton(onClick = {
                                            camRunning = false
                                            cameraStatus = s.stop
                                        }) {
                                            Text(s.stop)
                                        }
                                    } else {
                                        Button(onClick = { camRunning = true }) {
                                            Text(s.connectCamera)
                                        }
                                    }
                                }
                                if (!isCarSurface) {
                                    IconButton(
                                        onClick = { showCamSettingsDialog = true },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(Icons.Default.Settings, contentDescription = s.camSettingsTitle)
                                    }
                                }
                                OutlinedButton(onClick = {
                                    webrtcClient?.stop()
                                    showFullscreenCam = true
                                }) {
                                    Text("⛶")
                                }
                            }
                        }

                        if (effectiveCams.size > 1 || availableCamModes.size > 1) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (effectiveCams.size > 1) {
                                    effectiveCams.forEachIndexed { idx, cam ->
                                        val isMultiAceWeb = cam.streamUrl.contains("/multiace", true) || cam.name.contains("multiace", true)
                                        val chipLabel = if (cam.isRemoteScreen && !isMultiAceWeb) "${cam.name} (GUI)" else cam.name
                                        FilterChip(
                                            selected = idx == safeCamIndex,
                                            onClick = {
                                                selectedCamIndex = idx
                                                selectedCamMode = null
                                                autoFallbackMode = null
                                            },
                                            label = { Text(chipLabel, maxLines = 1) }
                                        )
                                    }
                                }
                                availableCamModes.forEach { m ->
                                    val mLabel = when (m) {
                                        AndroidCamMode.REMOTE_SCREEN -> s.remoteScreen
                                        AndroidCamMode.WEBRTC -> "WebRTC"
                                        AndroidCamMode.HLS -> "HLS"
                                        AndroidCamMode.RTSP -> "RTSP"
                                        AndroidCamMode.VIDEO -> "Video"
                                        AndroidCamMode.MJPEG -> "MJPEG"
                                        AndroidCamMode.SNAPSHOT -> "Snapshot"
                                    }
                                    FilterChip(
                                        selected = activeCamMode == m,
                                        onClick = {
                                            selectedCamMode = m
                                            autoFallbackMode = null
                                            camRunning = true
                                        },
                                        label = { Text(mLabel, maxLines = 1) }
                                    )
                                }
                            }
                        }
                        }
                    }
                }
            }
        }
    }

    val profileMenuOverlay: @Composable () -> Unit = {
        if (!isCarSurface) {
            DropdownMenu(expanded = showProfileMenu, onDismissRequest = { showProfileMenu = false }) {
                profiles.forEach { p ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(
                                    p.name,
                                    fontWeight = if (p.id == activeProfile?.id) FontWeight.Bold else FontWeight.Normal
                                )
                                Text(
                                    if (p.isSnapmakerCloud) {
                                        "Snapmaker Cloud • ${p.snapmakerDeviceName.ifBlank { p.snapmakerSn }}"
                                    } else {
                                        "${p.host}:${p.port}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.Gray
                                )
                            }
                        },
                        trailingIcon = {
                            if (p.id == activeProfile?.id) {
                                Icon(Icons.Default.Check, contentDescription = null)
                            }
                        },
                        onClick = {
                            showProfileMenu = false
                            onSelectProfile(p)
                        }
                    )
                }
            }
        } else if (showProfileMenu) {
            AppAlertDialog(
                onDismissRequest = { showProfileMenu = false },
                title = { Text(s.fleetButton) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        profiles.forEach { p ->
                            val selected = p.id == activeProfile?.id
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showProfileMenu = false
                                        onSelectProfile(p)
                                    },
                                border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            p.name,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                        )
                                        Text(
                                            if (p.isSnapmakerCloud) {
                                                "Snapmaker Cloud • ${p.snapmakerDeviceName.ifBlank { p.snapmakerSn }}"
                                            } else {
                                                "${p.host}:${p.port}"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.Gray
                                        )
                                    }
                                    if (selected) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showProfileMenu = false }) { Text(s.close) }
                }
            )
        }
    }

    val klippyErrorBanner: @Composable () -> Unit = {
        val kState = state.klippyState.lowercase()
        if (state.connected && kState.isNotBlank() && kState != "ready") {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showKlipperErrorDialog = true },
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Klipper: ${state.klippyState.uppercase()}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        if (state.klippyMessage.isNotBlank()) {
                            Text(
                                text = state.klippyMessage.lineSequence().firstOrNull().orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    TextButton(onClick = { moonraker.firmwareRestart() }) {
                        Text(s.fwRestart, color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
            }
        }
    }

    val headerRow: @Composable () -> Unit = {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (activeProfile != null) {
                    Box(modifier = Modifier.weight(1f, fill = false)) {
                        FilledTonalButton(
                            onClick = { showProfileMenu = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                activeProfile.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                        }
                        profileMenuOverlay()
                    }
                    val modes = activeProfile.availableModes()
                    if (modes.isNotEmpty() && (modes.size > 1 || activeProfile.isSnapmakerCloud)) {
                        ConnectionModeSwitcher(
                            modes = modes,
                            currentMode = activeProfile.connectionMode,
                            onSelectMode = onSelectConnectionMode,
                            isCarSurface = isCarSurface
                        )
                    }
                    AssistChip(
                        onClick = { showFleetDialog = true },
                        label = { Text("${s.fleetButton} (${profiles.size})", maxLines = 1, softWrap = false) }
                    )
                } else {
                    FilledTonalButton(
                        onClick = onOpenSettings,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(s.addPrinter, maxLines = 1, softWrap = false)
                    }
                }
                AssistChip(
                    onClick = {},
                    label = { Text(if (state.connected) s.online else s.offline, maxLines = 1, softWrap = false) }
                )
            }
            klippyErrorBanner()
        }
    }

    val powerCard: @Composable () -> Unit = {
        if (powerState.configured) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = if (powerState.online) "${s.powerLabel}: ${String.format(Locale.US, "%.1f W", powerState.powerW)}" else powerState.statusText,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            if (powerState.online) {
                                val details = buildString {
                                    if (powerState.voltageV > 0) append(String.format(Locale.US, "%.0f V • %.2f A • ", powerState.voltageV, powerState.currentA))
                                    append("${s.totalEnergyLabel} ${String.format(Locale.US, "%.2f kWh", powerState.totalKwh)}")
                                }
                                Text(details, style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                            }
                        }
                        Switch(
                            checked = powerState.isOn,
                            enabled = powerState.online,
                            onCheckedChange = { turnOn ->
                                if (!turnOn && state.printState == "printing") showPowerOffConfirm = true
                                else powerController.setPower(turnOn)
                            }
                        )
                    }

                    if (powerState.online && powerState.isOn) {
                        HorizontalDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(s.autoPowerOffTitle, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Text(s.autoPowerOffDesc, style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                            }
                            Switch(
                                checked = autoPowerOff,
                                onCheckedChange = onToggleAutoPowerOff
                            )
                        }
                    }
                }
            }
        }
    }

    val printStatusCard: @Composable () -> Unit = {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${s.printLabel}: ${state.printState} (${(state.progress * 100).toInt()}%)")
                if (state.filename.isNotEmpty()) {
                    Text(state.filename, style = MaterialTheme.typography.bodySmall)
                }
                if (!state.currentObject.isNullOrBlank()) {
                    Text(
                        "${s.currentObject}: ${state.currentObject}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                LinearProgressIndicator(
                    progress = { state.progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { moonraker.pausePrint() }, modifier = Modifier.weight(1f)) { Text(s.pause) }
                    Button(onClick = { moonraker.resumePrint() }, modifier = Modifier.weight(1f)) { Text(s.resume) }
                    OutlinedButton(onClick = { moonraker.cancelPrint() }, modifier = Modifier.weight(1f)) { Text(s.cancel) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { showExcludeDialog = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        val countText = if (state.excludeObjects.isNotEmpty()) " (${state.excludeObjects.size})" else ""
                        Text("${s.excludeBtn}$countText", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (state.filename.isNotBlank() && !isSnapmakerCloud) {
                        OutlinedButton(
                            onClick = { showGcodePreviewDialog = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(gcodePreviewButtonLabel(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Button(
                    onClick = { moonraker.emergencyStop() },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("EMERGENCY STOP")
                }
            }
        }
    }

    val quickActionsCard: @Composable () -> Unit = {
        val isPrinting = state.printState == "printing"
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    s.quickActionsTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        enabled = !isPrinting,
                        onClick = { moonraker.home() },
                        modifier = Modifier.weight(1f)
                    ) { Text("Home (G28)", maxLines = 1) }

                    OutlinedButton(
                        enabled = !isPrinting,
                        onClick = { moonraker.motorsOff() },
                        modifier = Modifier.weight(1f)
                    ) { Text(s.motorsOffAction, maxLines = 1) }
                }
                if (state.toolheads.size > 1) {
                    OutlinedButton(
                        enabled = !isPrinting,
                        onClick = { moonraker.detachToolhead() },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(s.detachHead, maxLines = 1) }
                }
            }
        }
    }

    val headsAndBedCards: @Composable () -> Unit = {
        val isMultiTool = state.toolheads.size > 1
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(s.printHeadsHint, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                TextButton(
                    onClick = { moonraker.cooldownAll() },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(s.cooldownAll, maxLines = 1)
                }
            }

            if (!isCarSurface) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        Triple("PLA", 210, 60),
                        Triple("PETG", 240, 80),
                        Triple("ABS", 260, 100),
                        Triple("TPU", 225, 50)
                    ).forEach { (mat, noz, bed) ->
                        OutlinedButton(
                            enabled = state.connected,
                            onClick = { moonraker.preheat(noz, bed) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text("$mat ${noz}/${bed}°", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                    }
                }
            }

            state.toolheads.chunked(if (isMultiTool) 2 else 1).forEach { rowTools ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowTools.forEach { tool ->
                        val isActive = state.activeExtruder == tool.objectName
                        val localSlot = filamentSlots.getOrElse(tool.index) {
                            FilamentSlotInfo(colorHex = FilamentPalette[tool.index % FilamentPalette.size])
                        }
                        val slotInfo = resolveFilamentSlot(tool, localSlot)
                        Card(
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    tempDialogTarget = Triple(
                                        tool.label,
                                        tool.target.toInt()
                                    ) { newTemp -> moonraker.setToolheadTemp(tool.objectName, newTemp) }
                                },
                            border = if (isActive && isMultiTool) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
                        ) {
                            Column(
                                modifier = Modifier.padding(if (isCarSurface) 8.dp else 10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(Color(slotInfo.colorHex))
                                        )
                                        Text(
                                            text = if (isActive && isMultiTool) "${tool.label} ★ ${slotInfo.material}" else "${tool.label} ${slotInfo.material}",
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = if (isActive && isMultiTool) MaterialTheme.colorScheme.primary else Color.Unspecified
                                        )
                                    }
                                    if (isMultiTool) {
                                        OutlinedButton(
                                            onClick = { moonraker.selectToolhead(tool.index) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                            modifier = Modifier.height(26.dp)
                                        ) {
                                            Text(s.select, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                        }
                                    }
                                }
                                Text(
                                    String.format(Locale.US, "%.1f °C / %.0f °C", tool.temp, tool.target),
                                    style = if (isCarSurface) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    if (isMultiTool && rowTools.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        tempDialogTarget = Triple(s.bedHint, state.bedTarget.toInt()) { newTemp ->
                            moonraker.setBedTemp(newTemp)
                        }
                    }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(if (isCarSurface) 10.dp else 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s.bedHint, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        String.format(Locale.US, "%.1f °C / %.0f °C", state.bedTemp, state.bedTarget),
                        style = if (isCarSurface) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }

            val pb = state.pandaBreath
            val primaryBreathHeater = state.genericHeaters.firstOrNull {
                it.isBreath || (pb.heaterObjectName.isNotBlank() && it.objectName == pb.heaterObjectName)
            }
            if (pb.detected) {
                val cTemp = pb.chamberTemp ?: primaryBreathHeater?.temp
                val cTarget = if (pb.targetTemp > 0.0 || primaryBreathHeater == null) pb.targetTemp else primaryBreathHeater.target
                val title = pb.backend.ifBlank { "Panda Breath" }
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            tempDialogTarget = Triple(title, cTarget.toInt()) { newTemp ->
                                moonraker.setChamberTarget(pb.heaterName, newTemp)
                            }
                        },
                    border = if (pb.fault || !pb.connected) BorderStroke(1.dp, MaterialTheme.colorScheme.error) else null
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(if (isCarSurface) 10.dp else 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val sub = listOfNotNull(
                                pb.ptcTemp?.let { String.format(Locale.US, "PTC %.0f°", it) },
                                pb.fanPercent?.let { "Fan $it%" },
                                pb.humidity?.let { String.format(Locale.US, "RH %.0f%%", it) }
                            ).joinToString(" • ")
                            if (sub.isNotBlank() && !isCarSurface) {
                                Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                        Text(
                            String.format(Locale.US, "%s / %.0f °C", cTemp?.let { String.format(Locale.US, "%.1f °C", it) } ?: "—", cTarget),
                            style = if (isCarSurface) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (pb.fault) MaterialTheme.colorScheme.error else Color.Unspecified,
                            maxLines = 1
                        )
                    }
                }
            }
            val directDryerState by PrinterSession.dryerController.directState.collectAsState()
            val unifiedDryer = remember(state, directDryerState) { buildUnifiedDryerState(state, directDryerState) }
            var showDryerDialog by remember { mutableStateOf(false) }
            if (unifiedDryer.configured && unifiedDryer.zones.isNotEmpty()) {
                DryerDashboardCard(
                    dryer = unifiedDryer,
                    isCarSurface = isCarSurface,
                    onClick = { showDryerDialog = true }
                )
                if (showDryerDialog) {
                    SpacePiDryerDialog(
                        dryer = unifiedDryer,
                        printerState = state,
                        moonraker = moonraker,
                        dryerController = PrinterSession.dryerController,
                        onDismiss = { showDryerDialog = false }
                    )
                }
            }
            state.genericHeaters
                .filter { gh -> !gh.isDryer && (!pb.detected || (gh.objectName != pb.heaterObjectName && !gh.isBreath)) }
                .forEach { gh ->
                    val hasDryerAlert = gh.fault != 0 || gh.online == false ||
                        (gh.faultStr.isNotBlank() && !gh.faultStr.equals("NONE", ignoreCase = true))
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                tempDialogTarget = Triple(gh.label, gh.target.toInt()) { newTemp ->
                                    moonraker.setChamberTarget(gh.heaterName, newTemp)
                                }
                            },
                        border = if (hasDryerAlert) BorderStroke(1.dp, MaterialTheme.colorScheme.error) else null
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(if (isCarSurface) 10.dp else 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(gh.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val sub = buildList {
                                    gh.humidity?.let { add(String.format(Locale.US, "RH %.1f%%", it)) }
                                    if (gh.online == false) add(s.offline)
                                    else if (gh.standby == true) add("STANDBY")
                                    else if (gh.phase.isNotBlank() && !isCarSurface) add(gh.phase)
                                    if (gh.remainingSec > 0) {
                                        val h = gh.remainingSec / 3600
                                        val m = (gh.remainingSec % 3600) / 60
                                        add(if (h > 0) "${h}h ${m}m" else "${m}m")
                                    }
                                    if (gh.fanOn == true && !isCarSurface) add("Fan")
                                    if (!isCarSurface) {
                                        gh.ntcTemp?.let { add(String.format(Locale.US, "NTC %.1f°", it)) }
                                    }
                                    if (gh.fault != 0 || (gh.faultStr.isNotBlank() && !gh.faultStr.equals("NONE", ignoreCase = true))) {
                                        add(gh.faultStr.ifBlank { "FAULT" })
                                    }
                                }.joinToString(" • ")
                                if (sub.isNotBlank()) {
                                    Text(
                                        sub,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (hasDryerAlert) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Text(
                                String.format(Locale.US, "%.1f °C / %.0f °C", gh.temp, gh.target),
                                style = if (isCarSurface) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (hasDryerAlert) MaterialTheme.colorScheme.error else Color.Unspecified,
                                maxLines = 1
                            )
                        }
                    }
                }
        }
    }

    val compactCarPrintCard: @Composable () -> Unit = {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = state.printState,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Text(
                        text = "${(state.progress * 100).toInt()}%",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (state.filename.isNotEmpty()) {
                    Text(
                        text = state.filename.substringAfterLast("/"),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!state.currentObject.isNullOrBlank()) {
                    Text(
                        text = "${s.currentObject}: ${state.currentObject}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                LinearProgressIndicator(
                    progress = { state.progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    FilledTonalButton(
                        onClick = { moonraker.pausePrint() },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                        modifier = Modifier.weight(1f).height(34.dp)
                    ) { Text(s.pause, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                    Button(
                        onClick = { moonraker.resumePrint() },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                        modifier = Modifier.weight(1f).height(34.dp)
                    ) { Text(s.resume, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                    OutlinedButton(
                        onClick = { moonraker.cancelPrint() },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                        modifier = Modifier.weight(1f).height(34.dp)
                    ) { Text(s.cancel, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { showExcludeDialog = true },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                        modifier = Modifier.weight(1f).height(34.dp)
                    ) {
                        val countText = if (state.excludeObjects.isNotEmpty()) " (${state.excludeObjects.size})" else ""
                        Text("${s.excludeBtn}$countText", style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (state.filename.isNotBlank() && !isSnapmakerCloud) {
                        OutlinedButton(
                            onClick = { showGcodePreviewDialog = true },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                            modifier = Modifier.height(34.dp)
                        ) { Text("2D", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                    }
                    Button(
                        onClick = { moonraker.emergencyStop() },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                        modifier = Modifier.weight(0.7f).height(34.dp)
                    ) { Text("STOP", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                }
            }
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    val carHeaderBar: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (activeProfile != null) {
                    Box {
                        FilledTonalButton(
                            onClick = { showProfileMenu = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (state.connected) Color(0xFF34D399) else Color(0xFFEF4444))
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                activeProfile.name,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        profileMenuOverlay()
                    }
                    val modes = activeProfile.availableModes()
                    if (modes.isNotEmpty() && (modes.size > 1 || activeProfile.isSnapmakerCloud)) {
                        ConnectionModeSwitcher(
                            modes = modes,
                            currentMode = activeProfile.connectionMode,
                            onSelectMode = onSelectConnectionMode,
                            isCarSurface = isCarSurface
                        )
                    }
                    AssistChip(
                        onClick = { showFleetDialog = true },
                        label = { Text("${s.fleetButton} (${profiles.size})", maxLines = 1, softWrap = false) },
                        modifier = Modifier.height(34.dp)
                    )
                } else {
                    FilledTonalButton(
                        onClick = onOpenSettings,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(s.addPrinter, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                    }
                }
                if (powerState.configured) {
                    FilterChip(
                        selected = powerState.isOn,
                        enabled = powerState.online,
                        onClick = {
                            val turnOn = !powerState.isOn
                            if (!turnOn && state.printState == "printing") showPowerOffConfirm = true
                            else powerController.setPower(turnOn)
                        },
                        label = {
                            Text(
                                text = if (powerState.online) String.format(Locale.US, "%.0f W", powerState.powerW) else "OFF",
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        modifier = Modifier.height(34.dp)
                    )
                }
            }
            klippyErrorBanner()
        }
    }

    @Composable
    fun renderDashboardCard(cardId: String, compactPrint: Boolean) {
        when (cardId) {
            DashboardCardIds.CAMERA -> cameraCard()
            DashboardCardIds.PRINT_STATUS -> if (compactPrint) compactCarPrintCard() else printStatusCard()
            DashboardCardIds.HEADS_BED -> headsAndBedCards()
            DashboardCardIds.POWER -> powerCard()
            DashboardCardIds.TEMP_CHART -> TemperatureChartCard(state)
            DashboardCardIds.TUNING -> PrintStatsAndTuningCard(state, moonraker)
            DashboardCardIds.SENSORS -> SensorsAndFansSection(state, moonraker)
            DashboardCardIds.QUICK_ACTIONS -> quickActionsCard()
        }
    }

    val visibleCardIds = remember(isSnapmakerCloud, dashboardCards, hasCameraContent, effectiveCams.size, powerState.configured, state.sensors.size) {
        normalizeDashboardCards(dashboardCards)
            .filter { it.enabled }
            .map { it.id }
            .filter { id ->
                when (id) {
                    DashboardCardIds.CAMERA -> isSnapmakerCloud || hasCameraContent || effectiveCams.isNotEmpty()
                    DashboardCardIds.POWER -> powerState.configured
                    DashboardCardIds.SENSORS -> state.sensors.isNotEmpty()
                    DashboardCardIds.CONSOLE -> false
                    else -> true
                }
            }
    }

    val (leftCards, rightCards) = remember(visibleCardIds, isCarSurface, state.toolheads.size, state.sensors.size) {
        splitDashboardCardsIntoColumns(visibleCardIds) { id ->
            estimateDashboardCardHeight(
                cardId = id,
                compactPrint = isCarSurface,
                toolheadCount = state.toolheads.size,
                sensorCount = state.sensors.size
            )
        }
    }

    if (isWide) {
        if (isCarSurface) {
            val density = androidx.compose.ui.platform.LocalDensity.current
            var contentWidth by remember { mutableStateOf(600.dp) }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { size ->
                        contentWidth = with(density) { size.width.toDp() }
                    }
                    .verticalScroll(rememberScrollState())
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                carHeaderBar()

                if (contentWidth >= 500.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            leftCards.forEach { cardId ->
                                key(cardId) { renderDashboardCard(cardId, compactPrint = true) }
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rightCards.forEach { cardId ->
                                key(cardId) { renderDashboardCard(cardId, compactPrint = true) }
                            }
                        }
                    }
                } else if (contentWidth >= 330.dp) {
                    if (visibleCardIds.size >= 2) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                key(visibleCardIds[0]) { renderDashboardCard(visibleCardIds[0], compactPrint = true) }
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                key(visibleCardIds[1]) { renderDashboardCard(visibleCardIds[1], compactPrint = true) }
                            }
                        }
                        visibleCardIds.drop(2).forEach { cardId ->
                            key(cardId) { renderDashboardCard(cardId, compactPrint = true) }
                        }
                    } else {
                        visibleCardIds.forEach { cardId ->
                            key(cardId) { renderDashboardCard(cardId, compactPrint = true) }
                        }
                    }
                } else {
                    visibleCardIds.forEach { cardId ->
                        key(cardId) { renderDashboardCard(cardId, compactPrint = true) }
                    }
                }
                PluginDashboardCards(
                    plugins = plugins,
                    connected = state.connected,
                    moonraker = moonraker
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                headerRow()
                ThrottleWarningBanner(state)
                AnnouncementsBanner(state, moonraker)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        leftCards.forEach { cardId ->
                            key(cardId) { renderDashboardCard(cardId, compactPrint = false) }
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rightCards.forEach { cardId ->
                            key(cardId) { renderDashboardCard(cardId, compactPrint = false) }
                        }
                    }
                }
                PluginDashboardCards(
                    plugins = plugins,
                    connected = state.connected,
                    moonraker = moonraker
                )
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            headerRow()
            ThrottleWarningBanner(state)
            AnnouncementsBanner(state, moonraker)
            visibleCardIds.forEach { cardId ->
                key(cardId) { renderDashboardCard(cardId, compactPrint = false) }
            }
            PluginDashboardCards(
                plugins = plugins,
                connected = state.connected,
                moonraker = moonraker
            )
        }
    }

    tempDialogTarget?.let { (title, currentTarget, onConfirm) ->
        var input by remember(title) { mutableStateOf(currentTarget.toString()) }
        AppAlertDialog(
            onDismissRequest = { tempDialogTarget = null },
            title = { Text(title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it.filter { c -> c.isDigit() } },
                        label = { Text(s.targetTemp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0, 60, 210, 240).forEach { preset ->
                            AssistChip(onClick = { input = preset.toString() }, label = { Text("$preset°") })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onConfirm(input.toIntOrNull() ?: 0)
                    tempDialogTarget = null
                }) { Text(s.set) }
            },
            dismissButton = {
                TextButton(onClick = { tempDialogTarget = null }) { Text(s.cancel) }
            }
        )
    }

    if (showExcludeDialog) {
        ExcludeObjectDialog(state = state, moonraker = moonraker, onDismiss = { showExcludeDialog = false })
    }

    if (showGcodePreviewDialog && state.filename.isNotBlank()) {
        GcodeToolpathPreviewDialog(
            filename = state.filename,
            moonraker = moonraker,
            state = state,
            onDismiss = { showGcodePreviewDialog = false }
        )
    }

    if (showFleetDialog) {
        FleetDashboardDialog(
            profiles = profiles,
            activeProfileId = activeProfile?.id.orEmpty(),
            isWide = isWide,
            activeState = state,
            onSelectProfile = onSelectProfile,
            onDismiss = { showFleetDialog = false }
        )
    }

    if (showCamSettingsDialog) {
        AndroidCameraSettingsDialog(
            isSnapmakerCloud = isSnapmakerCloud,
            isRemoteScreen = detectedCam?.isRemoteScreen == true,
            controlUrl = controlUrl,
            remoteToken = activeToken,
            mjpegFps = mjpegFps,
            cfCamMode = cfCamMode,
            snapshotIntervalMs = snapshotIntervalMs,
            onMjpegFpsChange = onMjpegFpsChange,
            onCfCamModeChange = onCfCamModeChange,
            onSnapshotIntervalChange = onSnapshotIntervalChange,
            onDismiss = { showCamSettingsDialog = false }
        )
    }

    if (showFullscreenCam && (isSnapmakerCloud || hasCameraContent)) {
        if (isSnapmakerCloud) {
            FullscreenSnapshotDialog(
                snapshotUrl = "snapmaker://cloud/${activeProfile?.id.orEmpty()}",
                remoteToken = "",
                intervalMs = snapshotIntervalMs,
                customFetcher = { moonraker.fetchSnapmakerCloudSnapshotBytes() },
                onDismiss = { showFullscreenCam = false }
            )
        } else when (activeCamMode) {
            AndroidCamMode.REMOTE_SCREEN -> {
                FullscreenRemoteScreenDialog(
                    url = remoteScreenUrl,
                    title = "${detectedCam?.name ?: "GUI"} (${s.remoteScreen})",
                    remoteToken = activeToken,
                    onDismiss = { showFullscreenCam = false }
                )
            }
            AndroidCamMode.SNAPSHOT -> {
                FullscreenSnapshotDialog(
                    snapshotUrl = effectiveSnapshotUrl,
                    alternateUrl = effectiveAltSnapshotUrl,
                    remoteToken = activeToken,
                    intervalMs = effectiveSnapIntervalMs,
                    flipHorizontal = camFlipH,
                    flipVertical = camFlipV,
                    rotation = camRotation,
                    onDismiss = { showFullscreenCam = false }
                )
            }
            else -> {
                val fsUrl = if (activeCamMode == AndroidCamMode.MJPEG) effectiveMjpegUrl else effectiveCamUrl
                val fsAlt = if (activeCamMode == AndroidCamMode.MJPEG) effectiveAltMjpegUrl else ""
                FullscreenCameraDialog(
                    cameraUrl = fsUrl,
                    alternateUrl = fsAlt,
                    webrtcMode = effectiveWebRtcMode,
                    camMode = activeCamMode,
                    remoteToken = activeToken,
                    flipHorizontal = camFlipH,
                    flipVertical = camFlipV,
                    rotation = camRotation,
                    onDismiss = {
                        showFullscreenCam = false
                    }
                )
            }
        }
    }

    if (showPowerOffConfirm) {
        AppAlertDialog(
            onDismissRequest = { showPowerOffConfirm = false },
            title = { Text(s.printingPowerWarningTitle) },
            text = { Text(s.printingPowerWarningText) },
            confirmButton = {
                Button(
                    onClick = { powerController.setPower(false); showPowerOffConfirm = false },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text(s.turnOffAction) }
            },
            dismissButton = { TextButton(onClick = { showPowerOffConfirm = false }) { Text(s.cancel) } }
        )
    }
    if (showKlipperErrorDialog) {
        AppAlertDialog(
            onDismissRequest = { showKlipperErrorDialog = false },
            title = { Text("Klipper: ${state.klippyState.uppercase()}") },
            text = {
                Text(
                    text = state.klippyMessage.ifBlank { state.printMessage.ifBlank { s.offline } },
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = {
                        moonraker.restartKlipper()
                        showKlipperErrorDialog = false
                    }) { Text(s.restartKlipper) }
                    Button(onClick = {
                        moonraker.firmwareRestart()
                        showKlipperErrorDialog = false
                    }) { Text(s.fwRestart) }
                }
            },
            dismissButton = {
                TextButton(onClick = { showKlipperErrorDialog = false }) { Text(s.close) }
            }
        )
    }
}

@Composable
fun ExtendedFwTab(
    activeProfile: PrinterProfile?,
    guiCam: WebcamInfo?
) {
    val s = LocalStrings.current
    val context = LocalContext.current
    var page by rememberSaveable { mutableStateOf("firmware-config") }
    var reloadTrigger by remember { mutableIntStateOf(0) }
    var showFullscreenScreen by rememberSaveable { mutableStateOf(false) }

    val targetUrl = remember(
        activeProfile?.id,
        activeProfile?.host,
        activeProfile?.port,
        activeProfile?.useRemote,
        activeProfile?.remoteUrl,
        page,
        guiCam
    ) {
        if (page == "screen" && guiCam != null) {
            resolveAndroidRemoteScreenUrl(guiCam, activeProfile)
        } else {
            resolveAndroidExtendedFwUrl(activeProfile, page)
        }
    }
    val activeToken = if (activeProfile?.useRemote == true) activeProfile.remoteToken else ""

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = page == "firmware-config",
                onClick = { page = "firmware-config" },
                label = { Text(s.fwSettings) }
            )
            FilterChip(
                selected = page == "screen",
                onClick = { page = "screen" },
                label = { Text(s.remoteScreen) }
            )
            Spacer(modifier = Modifier.weight(1f))
            if (targetUrl.isNotBlank()) {
                AssistChip(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)))
                        }
                    },
                    label = { Text(if (s.tabPrinter == "Tiskárna") "Prohlížeč" else "Browser") }
                )
            }
            if (page == "firmware-config") {
                AssistChip(
                    onClick = { reloadTrigger++ },
                    label = { Text(s.refresh) },
                    leadingIcon = {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                )
            }
        }

        if (page == "screen") {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .background(Color.Black),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!showFullscreenScreen && targetUrl.isNotBlank()) {
                                RemoteScreenWebView(
                                    url = targetUrl,
                                    remoteToken = activeToken,
                                    reloadTrigger = reloadTrigger,
                                    wideViewport = false,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = s.remoteScreen,
                                    color = Color.LightGray,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${guiCam?.name ?: "GUI"} (${s.remoteScreen})",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 6.dp)
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { reloadTrigger++ },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = s.refresh)
                                }
                                OutlinedButton(
                                    enabled = targetUrl.isNotBlank(),
                                    onClick = { showFullscreenScreen = true }
                                ) {
                                    Text("⛶")
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color.Black)
            ) {
                RemoteScreenWebView(
                    url = targetUrl,
                    remoteToken = activeToken,
                    reloadTrigger = reloadTrigger,
                    wideViewport = true,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

    if (showFullscreenScreen && targetUrl.isNotBlank()) {
        FullscreenRemoteScreenDialog(
            url = targetUrl,
            title = "${guiCam?.name ?: "GUI"} (${s.remoteScreen})",
            remoteToken = activeToken,
            onDismiss = { showFullscreenScreen = false }
        )
    }
}

private fun androidDashboardCardLabel(id: String, s: AppStrings): String = when (id) {
    DashboardCardIds.CAMERA -> s.cardCamera
    DashboardCardIds.PRINT_STATUS -> s.cardPrintStatus
    DashboardCardIds.HEADS_BED -> s.cardHeadsBed
    DashboardCardIds.POWER -> s.cardPower
    DashboardCardIds.TEMP_CHART -> s.cardTempChart
    DashboardCardIds.TUNING -> s.cardTuning
    DashboardCardIds.SENSORS -> s.cardSensors
    DashboardCardIds.QUICK_ACTIONS -> s.cardQuickActions
    DashboardCardIds.CONSOLE -> s.cardConsole
    else -> id
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsTab(
    profiles: List<PrinterProfile>,
    activeProfile: PrinterProfile?,
    mqttConfig: MqttConfig,
    selectedLangCode: String,
    themeId: String,
    onThemeChange: (String) -> Unit,
    customLanguagePacks: List<CustomLanguagePack>,
    plugins: List<PrinterPlugin>,
    onReloadPlugins: () -> Unit,
    runInBackground: Boolean,
    autoSwitchLanCf: Boolean,
    onToggleAutoSwitchLanCf: (Boolean) -> Unit,
    multiacePreflight: Boolean,
    onToggleMultiacePreflight: (Boolean) -> Unit,
    multiaceSelect: String,
    onMultiaceSelectChange: (String) -> Unit,
    multiaceTolerance: String,
    onMultiaceToleranceChange: (String) -> Unit,
    dashboardCards: List<DashboardCardConfig>,
    onDashboardCardsChange: (List<DashboardCardConfig>) -> Unit,
    snapshotIntervalMs: Long,
    onSnapshotIntervalChange: (Long) -> Unit,
    mjpegFps: Int,
    onMjpegFpsChange: (Int) -> Unit,
    cfCamMode: String,
    onCfCamModeChange: (String) -> Unit,
    connected: Boolean,
    statusText: String,
    moonraker: MoonrakerClient,
    isWide: Boolean,
    onLanguageCodeChange: (String) -> Unit,
    onReloadLanguagePacks: () -> Unit,
    onToggleBackground: (Boolean) -> Unit,
    onSelectProfile: (PrinterProfile) -> Unit,
    onSaveProfile: (PrinterProfile) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onSaveMqttConfig: (MqttConfig) -> Unit,
    onImportBackup: (AppBackupData) -> Unit
) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var editingProfile by remember { mutableStateOf<PrinterProfile?>(null) }
    val selectedLang = AppLanguage.entries.firstOrNull { it.code == selectedLangCode } ?: AppLanguage.AUTO
    val snapmakerAccount = remember(context) { SnapmakerCloudStore.account(context) }
    var snapmakerSessionVersion by remember { mutableIntStateOf(0) }
    val snapmakerSession = remember(snapmakerSessionVersion) { snapmakerAccount.currentSession() }

    var energySettings by remember(selectedLangCode) {
        mutableStateOf(PrintEnergyTracker.loadSettings(context))
    }
    var showEnergyDialog by remember { mutableStateOf(false) }
    var showSystemUpdatesDialog by remember { mutableStateOf(false) }
    val printerToolsStrings = rememberPrinterToolsStrings()

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            try {
                val json = SettingsBackup.exportToJson(
                    context = context,
                    profiles = profiles,
                    activeProfileId = activeProfile?.id.orEmpty(),
                    mqttConfig = mqttConfig,
                    language = selectedLang,
                    runInBackground = runInBackground,
                    snapshotIntervalMs = snapshotIntervalMs,
                    autoSwitchLanCf = autoSwitchLanCf,
                    dashboardCards = dashboardCards,
                    languageCode = selectedLangCode,
                    themeId = themeId,
                    multiacePreflight = multiacePreflight,
                    multiaceSelect = multiaceSelect,
                    multiaceTolerance = multiaceTolerance,
                    mjpegFps = mjpegFps,
                    cfCamMode = cfCamMode
                )
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(context, s.backupExportSuccess, Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "${s.errorPrefix}: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val exportLangTemplateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            try {
                val json = LanguagePackHelper.buildTemplateJson(
                    baseCode = "en",
                    customPacks = customLanguagePacks,
                    extraDefaults = printerToolsDefaultStringsMap(isCzech = false)
                )
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(context, s.backupExportSuccess, Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "${s.errorPrefix}: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val importLangPackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: throw IllegalStateException(s.emptyResponse)
                AppLanguageStore.savePack(context, text, uri.lastPathSegment ?: "custom")
                    .onSuccess { pack ->
                        onReloadLanguagePacks()
                        onLanguageCodeChange(pack.code)
                        Toast.makeText(context, "${pack.name} (${pack.fileName})", Toast.LENGTH_SHORT).show()
                    }
                    .onFailure { err ->
                        Toast.makeText(context, "${s.errorPrefix}: ${err.message}", Toast.LENGTH_LONG).show()
                    }
            } catch (e: Exception) {
                Toast.makeText(context, "${s.errorPrefix}: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: throw IllegalStateException(s.emptyResponse)
                SettingsBackup.importFromJson(text, context)
                    .onSuccess { backup ->
                        onImportBackup(backup)
                        energySettings = PrintEnergyTracker.loadSettings(context)
                        snapmakerSessionVersion++
                        Toast.makeText(context, s.backupImportSuccess, Toast.LENGTH_SHORT).show()
                    }
                    .onFailure { err ->
                        Toast.makeText(context, "${s.errorPrefix}: ${err.message}", Toast.LENGTH_LONG).show()
                    }
            } catch (e: Exception) {
                Toast.makeText(context, "${s.errorPrefix}: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val exportSamplePluginLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(PluginJsonHelper.samplePluginJson().toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(context, s.backupExportSuccess, Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "${s.errorPrefix}: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val importPluginLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: throw IllegalStateException(s.emptyResponse)
                AppPluginStore.savePlugin(context, text, uri.lastPathSegment ?: "plugin")
                    .onSuccess { plugin ->
                        onReloadPlugins()
                        Toast.makeText(context, "${s.pluginSaved}: ${plugin.name}", Toast.LENGTH_SHORT).show()
                    }
                    .onFailure { err ->
                        Toast.makeText(context, "${s.pluginLoadError}: ${err.message}", Toast.LENGTH_LONG).show()
                    }
            } catch (e: Exception) {
                Toast.makeText(context, "${s.pluginLoadError}: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val printersCard: @Composable () -> Unit = {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        s.connectionSettings,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    FilledTonalButton(onClick = {
                        editingProfile = PrinterProfile(
                            id = "p_${System.currentTimeMillis()}",
                            name = "",
                            host = "",
                            port = "7125"
                        )
                    }) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(s.addPrinter)
                    }
                }

                Text(
                    "${s.status}: $statusText",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    profiles.forEach { p ->
                        val isActive = p.id == activeProfile?.id
                        val subtitleText = when {
                            p.isSnapmakerCloud -> "Snapmaker Cloud • ${p.snapmakerDeviceName.ifBlank { p.snapmakerSn }}"
                            p.useRemote && p.remoteUrl.isNotBlank() -> "CF • ${p.remoteUrl}"
                            else -> "LAN • ${p.host}:${p.port}"
                        }
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectProfile(p) },
                            colors = CardDefaults.cardColors(
                                containerColor = if (isActive) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                }
                            ),
                            border = if (isActive) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = p.name,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isActive) MaterialTheme.colorScheme.primary else Color.Unspecified
                                        )
                                        if (isActive && connected) {
                                            Icon(
                                                Icons.Default.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = subtitleText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Row {
                                    IconButton(onClick = { editingProfile = p }) {
                                        Icon(Icons.Default.Edit, contentDescription = null)
                                    }
                                    IconButton(onClick = { onDeleteProfile(p.id) }) {
                                        Icon(Icons.Default.Delete, contentDescription = null)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val snapmakerCloudCard: @Composable () -> Unit = {
        var region by remember(snapmakerSession?.region) {
            mutableStateOf(snapmakerSession?.region ?: "global")
        }
        var authMode by remember { mutableStateOf("password") }
        var smEmail by remember(snapmakerSession?.email) { mutableStateOf(snapmakerSession?.email.orEmpty()) }
        var smPassword by remember { mutableStateOf("") }
        var smCode by remember { mutableStateOf("") }
        var smWebToken by remember { mutableStateOf("") }
        var smDevices by remember { mutableStateOf<List<SnapmakerDevice>>(emptyList()) }
        var smBusy by remember { mutableStateOf(false) }
        var smMsg by remember { mutableStateOf<String?>(null) }

        LaunchedEffect(snapmakerSession?.accessToken) {
            if (snapmakerSession != null) {
                runCatching {
                    withContext(Dispatchers.IO) { snapmakerAccount.devices() }
                }.onSuccess { smDevices = it }
            } else {
                smDevices = emptyList()
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        s.snapmakerCloudTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    AssistChip(
                        onClick = {},
                        label = {
                            Text(
                                if (snapmakerSession != null) "${s.snapmakerSignedIn}: ${snapmakerSession.email}"
                                else s.snapmakerSignedOut,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = if (snapmakerSession != null) Color(0xFF34D399) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )
                }

                Text(
                    s.snapmakerCloudDesc,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(s.snapmakerRegionLabel, style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    FilterChip(
                        selected = region == "global",
                        onClick = { region = "global" },
                        label = { Text(s.snapmakerRegionGlobal, maxLines = 1) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = region == "cn",
                        onClick = { region = "cn" },
                        label = { Text(s.snapmakerRegionCn, maxLines = 1) },
                        modifier = Modifier.weight(1f)
                    )
                }

                if (snapmakerSession == null) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterChip(
                            selected = authMode == "password",
                            onClick = { authMode = "password" },
                            label = { Text(s.snapmakerAuthPassword) }
                        )
                        FilterChip(
                            selected = authMode == "code",
                            onClick = { authMode = "code" },
                            label = { Text(s.snapmakerAuthCode) }
                        )
                        FilterChip(
                            selected = authMode == "token",
                            onClick = { authMode = "token" },
                            label = { Text(s.snapmakerAuthToken) }
                        )
                    }

                    when (authMode) {
                        "password" -> {
                            OutlinedTextField(
                                value = smEmail,
                                onValueChange = { smEmail = it },
                                label = { Text(s.snapmakerEmailLabel) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = smPassword,
                                onValueChange = { smPassword = it },
                                label = { Text(s.snapmakerPasswordLabel) },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        "code" -> {
                            Text(s.snapmakerCodeHint, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedTextField(
                                value = smEmail,
                                onValueChange = { smEmail = it },
                                label = { Text(s.snapmakerEmailLabel) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = smCode,
                                    onValueChange = { smCode = it },
                                    label = { Text(s.snapmakerCodeLabel) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    enabled = !smBusy,
                                    onClick = {
                                        smBusy = true
                                        smMsg = null
                                        scope.launch {
                                            val res = withContext(Dispatchers.IO) {
                                                runCatching { snapmakerAccount.sendVerificationCode(smEmail, region) }
                                            }
                                            smBusy = false
                                            smMsg = res.fold(
                                                onSuccess = { s.snapmakerCodeSent },
                                                onFailure = { "${s.errorPrefix}: ${it.message}" }
                                            )
                                        }
                                    }
                                ) { Text(s.snapmakerSendCode) }
                            }
                        }
                        else -> {
                            Text(s.snapmakerTokenHint, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedButton(
                                onClick = {
                                    val url = SnapmakerCloudAccount.REGIONS[region]?.webLoginUrl
                                        ?: "https://id.snapmaker.com?from=orca"
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    }.onFailure { smMsg = url }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(s.snapmakerOpenWebLogin) }
                            OutlinedTextField(
                                value = smWebToken,
                                onValueChange = { smWebToken = it },
                                label = { Text(s.snapmakerWebTokenLabel) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    Button(
                        enabled = !smBusy,
                        onClick = {
                            smBusy = true
                            smMsg = null
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    runCatching {
                                        when (authMode) {
                                            "password" -> snapmakerAccount.signInPassword(smEmail, smPassword, region)
                                            "code" -> snapmakerAccount.signInCode(smEmail, smCode, region)
                                            else -> snapmakerAccount.signInWebToken(smWebToken, region)
                                        }
                                        snapmakerAccount.devices()
                                    }
                                }
                                smBusy = false
                                res.onSuccess { devs ->
                                    smPassword = ""
                                    smCode = ""
                                    smWebToken = ""
                                    smDevices = devs
                                    snapmakerSessionVersion++
                                    smMsg = "${s.snapmakerSignedIn}: ${snapmakerAccount.currentSession()?.email.orEmpty()}"
                                }.onFailure { err ->
                                    smMsg = "${s.errorPrefix}: ${err.message}"
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(s.snapmakerLoginBtn) }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            enabled = !smBusy,
                            onClick = {
                                smBusy = true
                                smMsg = null
                                scope.launch {
                                    val res = withContext(Dispatchers.IO) { runCatching { snapmakerAccount.devices() } }
                                    smBusy = false
                                    res.onSuccess { devs ->
                                        smDevices = devs
                                        if (devs.isEmpty()) smMsg = s.snapmakerNoDevices
                                    }.onFailure { err ->
                                        smMsg = "${s.errorPrefix}: ${err.message}"
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text(s.snapmakerRefreshDevices) }

                        OutlinedButton(
                            enabled = !smBusy,
                            onClick = {
                                snapmakerAccount.signOut()
                                smDevices = emptyList()
                                snapmakerSessionVersion++
                                smMsg = s.snapmakerSignedOut
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text(s.snapmakerLogoutBtn) }
                    }

                    Text(s.snapmakerDevicesTitle, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    if (smDevices.isEmpty()) {
                        Text(s.snapmakerNoDevices, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            smDevices.forEach { dev ->
                                val isBound = activeProfile?.snapmakerSn.equals(dev.sn, ignoreCase = true)
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                    ),
                                    border = if (isBound && activeProfile?.isSnapmakerCloud == true) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                "${dev.name} ${if (dev.online) "• ${s.online}" else "• ${s.offline}"}",
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                "${dev.sn}${if (dev.model.isNotBlank()) " • ${dev.model}" else ""}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Button(
                                            onClick = {
                                                val target = activeProfile
                                                if (target != null) {
                                                    val updated = target.copy(
                                                        snapmakerSn = dev.sn,
                                                        snapmakerDeviceId = dev.id,
                                                        snapmakerDeviceName = dev.name
                                                    ).withConnectionMode(PrinterConnectionMode.SNAPMAKER_CLOUD)
                                                    onSaveProfile(updated)
                                                } else {
                                                    val created = PrinterProfile(
                                                        id = "p_${System.currentTimeMillis()}",
                                                        name = dev.name.ifBlank { "Snapmaker U1" },
                                                        host = "",
                                                        port = "7125",
                                                        connectionMode = PrinterConnectionMode.SNAPMAKER_CLOUD,
                                                        snapmakerSn = dev.sn,
                                                        snapmakerDeviceId = dev.id,
                                                        snapmakerDeviceName = dev.name
                                                    )
                                                    onSaveProfile(created)
                                                }
                                                smMsg = "${s.snapmakerBoundToast}: ${dev.name}"
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) { Text(s.snapmakerBindBtn, style = MaterialTheme.typography.labelSmall) }
                                    }
                                }
                            }
                        }
                    }
                }

                if (smBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                smMsg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
            }
        }
    }

    val mqttCard: @Composable () -> Unit = {
        var mHost by remember(mqttConfig) { mutableStateOf(mqttConfig.host) }
        var mPort by remember(mqttConfig) { mutableStateOf(mqttConfig.port) }
        var mUser by remember(mqttConfig) { mutableStateOf(mqttConfig.user) }
        var mPass by remember(mqttConfig) { mutableStateOf(mqttConfig.pass) }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    s.mqttBrokerTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = mHost,
                        onValueChange = { mHost = it },
                        label = { Text(s.mqttBrokerIp) },
                        singleLine = true,
                        modifier = Modifier.weight(2f)
                    )
                    OutlinedTextField(
                        value = mPort,
                        onValueChange = { mPort = it },
                        label = { Text(s.mqttPort) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = mUser,
                        onValueChange = { mUser = it },
                        label = { Text(s.mqttUser) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = mPass,
                        onValueChange = { mPass = it },
                        label = { Text(s.mqttPass) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Button(
                    onClick = { onSaveMqttConfig(MqttConfig(mHost, mPort, mUser, mPass)) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(s.saveMqtt)
                }
            }
        }
    }

    val printerSystemCard: @Composable () -> Unit = {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    s.printerSystem,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { moonraker.restartKlipper() }, modifier = Modifier.weight(1f)) {
                        Text(s.restartKlipper)
                    }
                    OutlinedButton(onClick = { moonraker.firmwareRestart() }, modifier = Modifier.weight(1f)) {
                        Text(s.fwRestart)
                    }
                }

                FilledTonalButton(
                    onClick = { showSystemUpdatesDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(printerToolsStrings.systemAndUpdatesBtn)
                }

                Button(
                    onClick = { moonraker.rebootHost() },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(s.rebootPrinter)
                }
            }
        }
    }

    val appAndLanguageCard: @Composable () -> Unit = {
        val autoWatts = remember(activeProfile?.id, energySettings) {
            PrintEnergyTracker.calculateAutoAvgWatts(
                activeProfile?.id.orEmpty(),
                PrintEnergyTracker.loadRecords(context)
            )
        }
        val shownWatts = autoWatts ?: energySettings.estimatedAvgWatts
        val wattsSuffix = if (autoWatts != null) " W (Shelly / MQTT)" else " W"

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    s.appSectionTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(s.bgServiceTitle, fontWeight = FontWeight.Bold)
                        Text(
                            s.bgServiceDesc,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = runInBackground,
                        onCheckedChange = onToggleBackground
                    )
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(s.autoSwitchLanCfTitle, fontWeight = FontWeight.Bold)
                        Text(
                            s.autoSwitchLanCfDesc,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            s.autoLanCfSnapmakerNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = autoSwitchLanCf,
                        onCheckedChange = onToggleAutoSwitchLanCf
                    )
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(s.multiacePreflightTitle, fontWeight = FontWeight.Bold)
                        Text(
                            s.multiacePreflightDesc,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = multiacePreflight,
                        onCheckedChange = onToggleMultiacePreflight
                    )
                }

                if (multiacePreflight) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            s.multiaceSelectLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            listOf(
                                "auto" to s.multiaceSelectAuto,
                                "on_mismatch" to s.multiaceSelectOnMismatch,
                                "manual" to s.multiaceSelectManual
                            ).forEach { (key, label) ->
                                FilterChip(
                                    selected = multiaceSelect == key,
                                    onClick = { onMultiaceSelectChange(key) },
                                    label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Text(
                            s.multiaceToleranceLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            listOf(
                                "exact" to s.multiaceToleranceExact,
                                "near" to s.multiaceToleranceNear,
                                "material" to s.multiaceToleranceMaterial
                            ).forEach { (key, label) ->
                                FilterChip(
                                    selected = multiaceTolerance == key,
                                    onClick = { onMultiaceToleranceChange(key) },
                                    label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                HorizontalDivider()

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(s.androidAutoFullTitle, fontWeight = FontWeight.Bold)
                    Text(
                        s.androidAutoFullDesc,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                HorizontalDivider()

                Text(
                    s.snapshotIntervalLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    listOf(500L to "0.5 s", 1000L to "1 s", 2000L to "2 s", 5000L to "5 s").forEach { (ms, label) ->
                        FilterChip(
                            selected = snapshotIntervalMs == ms,
                            onClick = { onSnapshotIntervalChange(ms) },
                            label = { Text(label, maxLines = 1) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Text(
                    s.mjpegFpsLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    MjpegFpsPresets.forEach { fps ->
                        FilterChip(
                            selected = mjpegFps == fps,
                            onClick = { onMjpegFpsChange(fps) },
                            label = { Text(if (fps == 0) s.mjpegFpsAuto else "$fps") }
                        )
                    }
                }

                Text(
                    s.cfCamModeLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FilterChip(
                        selected = cfCamMode != "snapshot",
                        onClick = { onCfCamModeChange("mjpeg") },
                        label = { Text(s.cfCamModeMjpeg, maxLines = 1) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = cfCamMode == "snapshot",
                        onClick = { onCfCamModeChange("snapshot") },
                        label = { Text(s.cfCamModeSnapshot, maxLines = 1) },
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(s.energyPriceTitle, fontWeight = FontWeight.Bold)
                        Text(
                            String.format(
                                Locale.US,
                                "%.2f %s/kWh • %.0f%s",
                                energySettings.pricePerKwh,
                                energySettings.currency,
                                shownWatts,
                                wattsSuffix
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(onClick = { showEnergyDialog = true }) {
                        Text(s.set)
                    }
                }

                HorizontalDivider()

                val isCsUi = s.tabPrinter == "Tiskárna"
                Text(
                    text = if (isCsUi) "Vzhled aplikace" else "App Theme",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                AppThemePreset.entries.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        row.forEach { preset ->
                            FilterChip(
                                selected = themeId.equals(preset.id, ignoreCase = true),
                                onClick = { onThemeChange(preset.id) },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(preset.accentColor)
                                    )
                                },
                                label = { Text(if (isCsUi) preset.labelCs else preset.labelEn, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(2 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                    }
                }

                HorizontalDivider()

                Text(
                    s.languageLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )

                AppLanguage.entries.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        row.forEach { lang ->
                            val hasOverride = customLanguagePacks.any { it.code.equals(lang.code, ignoreCase = true) }
                            val label = if (hasOverride) "${lang.label} (+JSON)" else lang.label
                            FilterChip(
                                selected = selectedLangCode.equals(lang.code, ignoreCase = true),
                                onClick = { onLanguageCodeChange(lang.code) },
                                label = { Text(label, maxLines = 1) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(3 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                    }
                }

                val builtInLangCodes = remember { AppLanguage.entries.map { it.code.lowercase() }.toSet() }
                val extraLangPacks = customLanguagePacks.filter { it.code.lowercase() !in builtInLangCodes }
                if (extraLangPacks.isNotEmpty()) {
                    extraLangPacks.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            row.forEach { pack ->
                                FilterChip(
                                    selected = selectedLangCode.equals(pack.code, ignoreCase = true),
                                    onClick = { onLanguageCodeChange(pack.code) },
                                    label = { Text("${pack.name} (${pack.code}.json)", maxLines = 1) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            repeat(2 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { exportLangTemplateLauncher.launch("klippercontrol-lang-en.json") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(s.jsonTemplateBtn)
                    }
                    OutlinedButton(
                        onClick = { importLangPackLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(s.loadLangJsonBtn)
                    }
                }

                if (customLanguagePacks.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        customLanguagePacks.forEach { pack ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${pack.name} (${pack.fileName}) • ${pack.strings.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TextButton(onClick = {
                                    AppLanguageStore.deletePack(context, pack.code)
                                    onReloadLanguagePacks()
                                    if (selectedLangCode.equals(pack.code, ignoreCase = true)) {
                                        onLanguageCodeChange(AppLanguage.AUTO.code)
                                    }
                                }) {
                                    Text(s.deleteAction, color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()

                Text(
                    s.backupSectionTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = { exportLauncher.launch("klipper_control_backup.json") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(s.exportJson)
                    }
                    Button(
                        onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(s.importJson)
                    }
                }
            }
        }
    }

    val dashboardLayoutCard: @Composable () -> Unit = {
        val allCards = remember(dashboardCards) { normalizeDashboardCards(dashboardCards) }
        val androidIndices = remember(allCards) {
            allCards.indices.filter { allCards[it].id != DashboardCardIds.CONSOLE }
        }
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        s.dashboardLayoutTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { onDashboardCardsChange(defaultDashboardCards()) }) {
                        Text(s.resetDefault)
                    }
                }
                Text(
                    s.dashboardLayoutDesc,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    androidIndices.forEachIndexed { visiblePos, fullIdx ->
                        val card = allCards[fullIdx]
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            )
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                IconButton(
                                    enabled = visiblePos > 0,
                                    onClick = {
                                        val mutable = allCards.toMutableList()
                                        val prevIdx = androidIndices[visiblePos - 1]
                                        val tmp = mutable[prevIdx]
                                        mutable[prevIdx] = mutable[fullIdx]
                                        mutable[fullIdx] = tmp
                                        onDashboardCardsChange(mutable)
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = null)
                                }
                                IconButton(
                                    enabled = visiblePos < androidIndices.lastIndex,
                                    onClick = {
                                        val mutable = allCards.toMutableList()
                                        val nextIdx = androidIndices[visiblePos + 1]
                                        val tmp = mutable[nextIdx]
                                        mutable[nextIdx] = mutable[fullIdx]
                                        mutable[fullIdx] = tmp
                                        onDashboardCardsChange(mutable)
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = null)
                                }
                                Text(
                                    text = androidDashboardCardLabel(card.id, s),
                                    modifier = Modifier.weight(1f),
                                    fontWeight = if (card.enabled) FontWeight.Medium else FontWeight.Normal,
                                    color = if (card.enabled) Color.Unspecified else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Switch(
                                    checked = card.enabled,
                                    onCheckedChange = { enabled ->
                                        val updated = allCards.map { if (it.id == card.id) it.copy(enabled = enabled) else it }
                                        onDashboardCardsChange(updated)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val pluginsCard: @Composable () -> Unit = {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    s.pluginsTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    s.pluginsDesc,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = { exportSamplePluginLauncher.launch("klippercontrol-sample-plugin.json") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(s.samplePluginBtn, maxLines = 1)
                    }
                    Button(
                        onClick = { importPluginLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(s.installPluginBtn, maxLines = 1)
                    }
                }
                if (plugins.isEmpty()) {
                    Text(
                        s.noPluginsInstalled,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        plugins.forEach { plugin ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "${plugin.name} v${plugin.version}",
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            plugin.description.ifBlank { "${plugin.id}.json" },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = plugin.enabled,
                                        onCheckedChange = { enabled ->
                                            AppPluginStore.setPluginEnabled(context, plugin.id, enabled)
                                            onReloadPlugins()
                                        }
                                    )
                                    TextButton(onClick = {
                                        AppPluginStore.deletePlugin(context, plugin.id)
                                        onReloadPlugins()
                                        Toast.makeText(context, s.pluginDeleted, Toast.LENGTH_SHORT).show()
                                    }) {
                                        Text(s.deleteAction, color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (isWide) {
        if (LocalIsCarSurface.current) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        printersCard()
                        snapmakerCloudCard()
                        mqttCard()
                        dashboardLayoutCard()
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        printerSystemCard()
                        appAndLanguageCard()
                        pluginsCard()
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxSize().padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    printersCard()
                    snapmakerCloudCard()
                    mqttCard()
                    dashboardLayoutCard()
                }
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    printerSystemCard()
                    appAndLanguageCard()
                    pluginsCard()
                }
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            printersCard()
            snapmakerCloudCard()
            mqttCard()
            dashboardLayoutCard()
            printerSystemCard()
            appAndLanguageCard()
            pluginsCard()
        }
    }

    if (showSystemUpdatesDialog) {
        SystemHealthAndUpdatesDialog(
            moonraker = moonraker,
            isSnapmakerCloud = activeProfile?.isSnapmakerCloud == true,
            onDismiss = { showSystemUpdatesDialog = false }
        )
    }

    editingProfile?.let { prof ->
        var editName by remember(prof.id) { mutableStateOf(prof.name) }
        var editHost by remember(prof.id) { mutableStateOf(prof.host) }
        var editPort by remember(prof.id) { mutableStateOf(prof.port) }
        var editCam by remember(prof.id) { mutableStateOf(prof.fallbackCamUrl) }
        var editMode by remember(prof.id) { mutableStateOf(prof.fallbackCamMode) }
        var editPowerMode by remember(prof.id) { mutableStateOf(prof.powerMode) }
        var editShelly by remember(prof.id) { mutableStateOf(prof.shellyHost) }
        var editMqttPrefix by remember(prof.id) { mutableStateOf(prof.mqttPrefix) }
        var editRemoteUrl by remember(prof.id) { mutableStateOf(prof.remoteUrl) }
        var editConnMode by remember(prof.id) { mutableStateOf(prof.connectionMode) }
        var editRemoteToken by remember(prof.id) { mutableStateOf(prof.remoteToken) }
        var editShellyRemoteUrl by remember(prof.id) { mutableStateOf(prof.shellyRemoteUrl) }
        var editSnapmakerSn by remember(prof.id) { mutableStateOf(prof.snapmakerSn) }
        var editSnapmakerDeviceId by remember(prof.id) { mutableStateOf(prof.snapmakerDeviceId) }
        var editSnapmakerDeviceName by remember(prof.id) { mutableStateOf(prof.snapmakerDeviceName) }
        var editDryerHost by remember(prof.id) { mutableStateOf(prof.dryerHost) }
        var editDryerRemoteUrl by remember(prof.id) { mutableStateOf(prof.dryerRemoteUrl) }
        var dialogError by remember(prof.id) { mutableStateOf<String?>(null) }

        AppAlertDialog(
            onDismissRequest = { editingProfile = null },
            title = { Text(prof.name.ifBlank { s.newPrinter }) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        label = { Text(s.printerName) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(s.connectionModeLabel, style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = editConnMode == PrinterConnectionMode.LAN,
                            onClick = { editConnMode = PrinterConnectionMode.LAN },
                            label = { Text(s.connectionModeLan) }
                        )
                        FilterChip(
                            selected = editConnMode == PrinterConnectionMode.CF,
                            onClick = { editConnMode = PrinterConnectionMode.CF },
                            label = { Text(s.connectionModeCf) }
                        )
                        FilterChip(
                            selected = editConnMode == PrinterConnectionMode.SNAPMAKER_CLOUD,
                            onClick = { editConnMode = PrinterConnectionMode.SNAPMAKER_CLOUD },
                            label = { Text(s.connectionModeSnapmaker) }
                        )
                    }
                    OutlinedTextField(
                        value = editHost,
                        onValueChange = { editHost = it },
                        label = { Text(s.printerIp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editPort,
                        onValueChange = { editPort = it },
                        label = { Text(s.moonrakerPort) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editRemoteUrl,
                        onValueChange = { editRemoteUrl = it },
                        label = { Text(s.remoteUrlHint) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editRemoteToken,
                        onValueChange = { editRemoteToken = it },
                        label = { Text(s.remoteTokenHint) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editSnapmakerSn,
                        onValueChange = { editSnapmakerSn = it },
                        label = { Text(s.snapmakerSnLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editSnapmakerDeviceId,
                        onValueChange = { editSnapmakerDeviceId = it },
                        label = { Text(s.snapmakerDeviceIdLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editSnapmakerDeviceName,
                        onValueChange = { editSnapmakerDeviceName = it },
                        label = { Text(s.snapmakerDeviceNameLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editCam,
                        onValueChange = { editCam = it },
                        label = { Text("${s.webrtcUrl} (${s.optionalSuffix})") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = editMode == WebRtcMode.CAMERA_STREAMER,
                            onClick = { editMode = WebRtcMode.CAMERA_STREAMER },
                            label = { Text("Crowsnest") }
                        )
                        FilterChip(
                            selected = editMode == WebRtcMode.WHEP,
                            onClick = { editMode = WebRtcMode.WHEP },
                            label = { Text("WHEP / go2rtc") }
                        )
                        FilterChip(
                            selected = editMode == WebRtcMode.GO2RTC_WS,
                            onClick = { editMode = WebRtcMode.GO2RTC_WS },
                            label = { Text("go2rtc WS") }
                        )
                        FilterChip(
                            selected = editMode == WebRtcMode.JANUS,
                            onClick = { editMode = WebRtcMode.JANUS },
                            label = { Text("Janus") }
                        )
                        FilterChip(
                            selected = editMode == WebRtcMode.UV4L,
                            onClick = { editMode = WebRtcMode.UV4L },
                            label = { Text("UV4L") }
                        )
                    }

                    HorizontalDivider()
                    Text(s.powerSectionTitle, style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = editPowerMode == PowerMode.NONE,
                            onClick = { editPowerMode = PowerMode.NONE },
                            label = { Text(s.powerNone) }
                        )
                        FilterChip(
                            selected = editPowerMode == PowerMode.SHELLY_HTTP,
                            onClick = { editPowerMode = PowerMode.SHELLY_HTTP },
                            label = { Text(s.powerShelly) }
                        )
                        FilterChip(
                            selected = editPowerMode == PowerMode.MQTT,
                            onClick = { editPowerMode = PowerMode.MQTT },
                            label = { Text(s.powerMqtt) }
                        )
                    }

                    if (editPowerMode == PowerMode.SHELLY_HTTP) {
                        OutlinedTextField(
                            value = editShelly,
                            onValueChange = { editShelly = it },
                            label = { Text(s.shellyIpHint) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = editShellyRemoteUrl,
                            onValueChange = { editShellyRemoteUrl = it },
                            label = { Text(s.shellyRemoteUrlHint) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else if (editPowerMode == PowerMode.MQTT) {
                        OutlinedTextField(
                            value = editMqttPrefix,
                            onValueChange = { editMqttPrefix = it },
                            label = { Text(s.mqttPrefixHint) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    HorizontalDivider()
                    Text("Space Pi X4L Dryer (HTTP)", style = MaterialTheme.typography.labelLarge)
                    Text(
                        "Použije se jen pokud sušička není nakonfigurovaná v Klipperu.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = editDryerHost,
                        onValueChange = { editDryerHost = it },
                        label = { Text("Dryer IP / URL (např. 192.168.1.26)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editDryerRemoteUrl,
                        onValueChange = { editDryerRemoteUrl = it },
                        label = { Text("Dryer Remote URL (volitelné)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    dialogError?.let { err ->
                        Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val cleanHost = editHost.trim()
                    val cleanRemote = editRemoteUrl.trim()
                    val cleanSn = editSnapmakerSn.trim()
                    if (editConnMode == PrinterConnectionMode.SNAPMAKER_CLOUD && cleanSn.isBlank()) {
                        dialogError = s.profileSnapmakerSnRequired
                        return@Button
                    }
                    if (cleanHost.isBlank() && cleanRemote.isBlank() && cleanSn.isBlank()) {
                        dialogError = s.profileEndpointRequiredExtended
                        return@Button
                    }
                    val resolvedMode = when {
                        editConnMode == PrinterConnectionMode.CF && cleanRemote.isBlank() -> PrinterConnectionMode.LAN
                        editConnMode == PrinterConnectionMode.SNAPMAKER_CLOUD && cleanSn.isBlank() -> PrinterConnectionMode.LAN
                        else -> editConnMode
                    }
                    onSaveProfile(
                        PrinterProfile(
                            id = prof.id,
                            name = editName.trim().ifBlank { cleanHost.ifBlank { editSnapmakerDeviceName.trim().ifBlank { cleanSn.ifBlank { "Klipper" } } } },
                            host = cleanHost,
                            port = editPort.trim().ifBlank { "7125" },
                            fallbackCamUrl = editCam.trim(),
                            fallbackCamMode = editMode,
                            powerMode = editPowerMode,
                            shellyHost = editShelly.trim(),
                            mqttPrefix = editMqttPrefix.trim(),
                            remoteUrl = cleanRemote,
                            useRemote = (resolvedMode == PrinterConnectionMode.CF),
                            connectionMode = resolvedMode,
                            remoteToken = editRemoteToken.trim(),
                            shellyRemoteUrl = editShellyRemoteUrl.trim(),
                            snapmakerSn = cleanSn,
                            snapmakerDeviceId = editSnapmakerDeviceId.trim(),
                            snapmakerDeviceName = editSnapmakerDeviceName.trim(),
                            dryerHost = editDryerHost.trim(),
                            dryerRemoteUrl = editDryerRemoteUrl.trim()
                        )
                    )
                    editingProfile = null
                }) {
                    Text(s.save)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingProfile = null }) {
                    Text(s.cancel)
                }
            }
        )
    }
    if (showEnergyDialog) {
        val autoWatts = remember(activeProfile?.id) {
            PrintEnergyTracker.calculateAutoAvgWatts(
                activeProfile?.id.orEmpty(),
                PrintEnergyTracker.loadRecords(context)
            )
        }
        var priceInput by remember { mutableStateOf(energySettings.pricePerKwh.toString()) }
        var wattsInput by remember { mutableStateOf(energySettings.estimatedAvgWatts.toInt().toString()) }
        var maxWattsInput by remember { mutableStateOf(energySettings.maxWattsAlert.toInt().toString()) }
        var currencyInput by remember { mutableStateOf(energySettings.currency) }

        AppAlertDialog(
            onDismissRequest = { showEnergyDialog = false },
            title = { Text(s.energyPriceTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = priceInput,
                        onValueChange = { priceInput = it },
                        label = { Text(s.pricePerKwhLabel) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    if (autoWatts != null) {
                        Text(
                            text = String.format(Locale.US, "${s.shellyMqttCalcLabel}: %.0f W", autoWatts),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        OutlinedTextField(
                            value = wattsInput,
                            onValueChange = { wattsInput = it.filter { c -> c.isDigit() } },
                            label = { Text(s.avgWattsEstimateLabel) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true
                        )
                    }
                    OutlinedTextField(
                        value = maxWattsInput,
                        onValueChange = { maxWattsInput = it.filter { c -> c.isDigit() } },
                        label = { Text(s.powerLimitWattsLabel) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = currencyInput,
                        onValueChange = { currencyInput = it },
                        label = { Text(s.currencyLabel) },
                        singleLine = true
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("Kč", "€", "$", "zł", "£", "¥", "CHF").forEach { cur ->
                            FilterChip(
                                selected = currencyInput == cur,
                                onClick = { currencyInput = cur },
                                label = { Text(cur) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val newSettings = EnergySettings(
                        pricePerKwh = priceInput.replace(",", ".").toDoubleOrNull() ?: 6.0,
                        estimatedAvgWatts = wattsInput.toDoubleOrNull() ?: 150.0,
                        currency = currencyInput.trim().ifBlank { "Kč" },
                        maxWattsAlert = maxWattsInput.toDoubleOrNull() ?: 0.0
                    )
                    PrintEnergyTracker.saveSettings(context, newSettings)
                    energySettings = newSettings
                    showEnergyDialog = false
                }) { Text(s.save) }
            },
            dismissButton = {
                TextButton(onClick = { showEnergyDialog = false }) { Text(s.cancel) }
            }
        )
    }
}

private val sharedSnapshotOkHttpClient: okhttp3.OkHttpClient by lazy {
    okhttp3.OkHttpClient.Builder()
        .connectTimeout(5, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(5, java.util.concurrent.TimeUnit.SECONDS)
        .build()
}

private fun decodeScaledBitmap(bytes: ByteArray, maxWidth: Int = 960): android.graphics.Bitmap? {
    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    if (bounds.outWidth > maxWidth) {
        while ((bounds.outWidth / sample) > maxWidth) {
            sample *= 2
        }
    }
    val opts = android.graphics.BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
    }
    return android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
}

@Composable
fun SnapshotCameraView(
    snapshotUrl: String,
    alternateUrl: String = "",
    remoteToken: String = "",
    intervalMs: Long = 600L,
    flipHorizontal: Boolean = false,
    flipVertical: Boolean = false,
    rotation: Int = 0,
    customFetcher: (suspend () -> Result<ByteArray>)? = null,
    modifier: Modifier = Modifier,
    onStatus: (String) -> Unit
) {
    val s = LocalStrings.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var bitmap by remember(snapshotUrl, alternateUrl) { mutableStateOf<android.graphics.Bitmap?>(null) }

    LaunchedEffect(snapshotUrl, alternateUrl, remoteToken, intervalMs, lifecycleOwner, customFetcher) {
        val cleanToken = remoteToken.trim()
        val authValue = if (cleanToken.isNotBlank()) {
            if (cleanToken.startsWith("Bearer ", true) || cleanToken.startsWith("Basic ", true)) {
                cleanToken
            } else {
                "Bearer $cleanToken"
            }
        } else {
            ""
        }
        var useAlt = false

        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                try {
                    val bmp = if (customFetcher != null) {
                        val bytes = customFetcher().getOrThrow()
                        withContext(Dispatchers.IO) {
                            decodeScaledBitmap(bytes) ?: throw Exception(s.invalidJpeg)
                        }
                    } else {
                        withContext(Dispatchers.IO) {
                            val activeUrl = if (useAlt && alternateUrl.isNotBlank()) alternateUrl else snapshotUrl
                            val sep = if (activeUrl.contains("?")) "&" else "?"
                            val reqBuilder = okhttp3.Request.Builder()
                                .url("$activeUrl${sep}_t=${System.currentTimeMillis()}")
                                .header("Cache-Control", "no-cache")
                            if (activeUrl.startsWith("https://", true) && authValue.isNotBlank()) {
                                reqBuilder.header("Authorization", authValue)
                            }
                            sharedSnapshotOkHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                                if (!resp.isSuccessful) {
                                    if ((resp.code == 404 || resp.code == 502) && !useAlt && alternateUrl.isNotBlank()) {
                                        useAlt = true
                                        val altSep = if (alternateUrl.contains("?")) "&" else "?"
                                        val altReqBuilder = okhttp3.Request.Builder()
                                            .url("$alternateUrl${altSep}_t=${System.currentTimeMillis()}")
                                            .header("Cache-Control", "no-cache")
                                        if (alternateUrl.startsWith("https://", true) && authValue.isNotBlank()) {
                                            altReqBuilder.header("Authorization", authValue)
                                        }
                                        sharedSnapshotOkHttpClient.newCall(altReqBuilder.build()).execute().use { altResp ->
                                            if (!altResp.isSuccessful) throw Exception("HTTP ${altResp.code}")
                                            val altBytes = altResp.body.bytes()
                                            decodeScaledBitmap(altBytes) ?: throw Exception(s.invalidJpeg)
                                        }
                                    } else {
                                        throw Exception("HTTP ${resp.code}")
                                    }
                                } else {
                                    val bytes = resp.body.bytes()
                                    decodeScaledBitmap(bytes) ?: throw Exception(s.invalidJpeg)
                                }
                            }
                        }
                    }
                    bitmap = bmp
                    onStatus(s.snapshotOk)
                } catch (e: Exception) {
                    onStatus("${s.snapshotError}: ${e.message}")
                }
                kotlinx.coroutines.delay(intervalMs)
            }
        }
    }

    Box(
        modifier = modifier.background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        val currentBmp = bitmap
        if (currentBmp != null) {
            androidx.compose.foundation.Image(
                bitmap = currentBmp.asImageBitmap(),
                contentDescription = "Kamera",
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .cameraTransform(flipHorizontal, flipVertical, rotation)
            )
        } else {
            Text(
                s.snapshotLoading,
                color = Color.Gray,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
fun FullscreenSnapshotDialog(
    snapshotUrl: String,
    alternateUrl: String = "",
    remoteToken: String,
    intervalMs: Long,
    flipHorizontal: Boolean = false,
    flipVertical: Boolean = false,
    rotation: Int = 0,
    customFetcher: (suspend () -> Result<ByteArray>)? = null,
    onDismiss: () -> Unit
) {
    var statusText by remember { mutableStateOf("") }
    val s = LocalStrings.current
    val context = LocalContext.current

    DisposableEffect(Unit) {
        val activity = context as? Activity
        val originalOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            activity?.requestedOrientation = originalOrientation
        }
    }

    AppDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogWindowProvider = LocalView.current.parent as? DialogWindowProvider
        SideEffect {
            dialogWindowProvider?.window?.setLayout(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .systemBarsPadding()
        ) {
            SnapshotCameraView(
                snapshotUrl = snapshotUrl,
                alternateUrl = alternateUrl,
                remoteToken = remoteToken,
                intervalMs = intervalMs,
                flipHorizontal = flipHorizontal,
                flipVertical = flipVertical,
                rotation = rotation,
                customFetcher = customFetcher,
                modifier = Modifier.fillMaxSize(),
                onStatus = { statusText = it }
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = statusText,
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = s.close,
                        tint = Color.White
                    )
                }
            }
        }
    }
}

enum class AndroidCamMode { WEBRTC, HLS, RTSP, VIDEO, MJPEG, SNAPSHOT, REMOTE_SCREEN }

private fun resolveAndroidExtendedFwUrl(profile: PrinterProfile?, page: String): String {
    if (profile == null) return ""
    return if (profile.useRemote && profile.remoteUrl.isNotBlank()) {
        val trimmed = profile.remoteUrl.trim().trimEnd('/')
        val base = if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            trimmed
        } else {
            "https://$trimmed"
        }
        "$base/$page/"
    } else {
        val clean = profile.host
            .removePrefix("http://")
            .removePrefix("https://")
            .trim()
            .trimEnd('/')
            .substringBefore("/")
        if (clean.isBlank()) {
            ""
        } else {
            val hostPort = if (clean.endsWith(":7125") || clean.endsWith(":7126")) {
                clean.substringBefore(":")
            } else {
                clean
            }
            "http://$hostPort/$page/"
        }
    }
}

private fun isLanOrProfileHost(host: String?, profileHost: String): Boolean {
    val h = host?.lowercase()?.trim().orEmpty()
    if (h.isBlank()) return true
    val cleanProfileHost = profileHost
        .removePrefix("http://")
        .removePrefix("https://")
        .trim()
        .trimEnd('/')
        .substringBefore(":")
        .lowercase()
    if (cleanProfileHost.isNotBlank() && h == cleanProfileHost) return true
    return h == "localhost" ||
        h == "127.0.0.1" ||
        h.endsWith(".local") ||
        h.startsWith("192.168.") ||
        h.startsWith("10.") ||
        Regex("^172\\.(1[6-9]|2\\d|3[0-1])\\.").containsMatchIn(h)
}

private fun resolveAndroidRemoteScreenUrl(cam: WebcamInfo?, profile: PrinterProfile?): String {
    if (profile == null) return ""
    val rawUrl = cam?.streamUrl?.trim().orEmpty()
    val lower = rawUrl.lowercase()
    val isAlreadyWebPage = (rawUrl.startsWith("http", true) || rawUrl.startsWith("/")) &&
        !lower.contains("webrtc") &&
        !lower.contains("action=stream") &&
        !lower.contains("action=snapshot") &&
        (rawUrl.startsWith("/") || lower.contains("/screen") || lower.contains("/gui") || lower.contains("/multiace") || cam?.service?.contains("web", true) == true || cam?.service?.contains("iframe", true) == true)

    if (profile.useRemote && profile.remoteUrl.isNotBlank()) {
        val trimmedRemote = profile.remoteUrl.trim().trimEnd('/')
        val remoteBase = if (trimmedRemote.startsWith("http://", true) || trimmedRemote.startsWith("https://", true)) {
            trimmedRemote
        } else {
            "https://$trimmedRemote"
        }
        if (rawUrl.startsWith("/")) return "$remoteBase$rawUrl"
        if (isAlreadyWebPage) {
            val uri = runCatching { URI(rawUrl) }.getOrNull()
            if (uri != null && !isLanOrProfileHost(uri.host, profile.host)) {
                return rawUrl
            }
            val path = uri?.rawPath?.takeIf { it.isNotBlank() } ?: "/screen/"
            val query = uri?.rawQuery?.let { "?$it" }.orEmpty()
            return "$remoteBase$path$query"
        }
        return resolveAndroidExtendedFwUrl(profile, "screen")
    }

    if (isAlreadyWebPage && rawUrl.startsWith("http", true)) return rawUrl
    val fwScreenUrl = resolveAndroidExtendedFwUrl(profile, "screen")
    if (rawUrl.startsWith("/") && fwScreenUrl.isNotBlank()) {
        val origin = extractWebOrigin(fwScreenUrl)
        if (origin.isNotBlank()) return "$origin$rawUrl"
    }
    if (fwScreenUrl.isNotBlank()) return fwScreenUrl
    return rawUrl
}

private fun extractWebOrigin(url: String): String {
    return runCatching {
        val u = URI(url)
        val scheme = u.scheme ?: return@runCatching ""
        val host = u.host?.takeIf { it.isNotBlank() } ?: return@runCatching ""
        val authority = u.rawAuthority?.takeIf { it.isNotBlank() } ?: host
        "$scheme://$authority"
    }.getOrDefault("")
}

private class WebViewHolder(
    var view: WebView? = null,
    var lastLoadedUrl: String = "",
    var lastReloadTrigger: Int = 0
)

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun RemoteScreenWebView(
    url: String,
    remoteToken: String = "",
    reloadTrigger: Int = 0,
    wideViewport: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val s = LocalStrings.current
    val authHeader = remember(remoteToken) { formatWebAuthHeader(remoteToken) }
    val targetOrigin = remember(url) { extractWebOrigin(url) }
    val proxy = remember(targetOrigin, authHeader) {
        if (targetOrigin.startsWith("http", true) && authHeader.isNotBlank()) {
            runCatching { LocalWebAuthProxy(url, authHeader) }.getOrNull()
        } else {
            null
        }
    }

    DisposableEffect(proxy) {
        onDispose {
            proxy?.close()
        }
    }

    val effectiveUrl = remember(url, proxy) {
        proxy?.rewriteTargetUrl(url) ?: url
    }

    val holder = remember { WebViewHolder() }
    var isLoading by remember(effectiveUrl) { mutableStateOf(effectiveUrl.isNotBlank()) }
    var loadError by remember(effectiveUrl) { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            holder.view?.stopLoading()
            holder.view?.destroy()
            holder.view = null
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    isFocusable = true
                    isFocusableInTouchMode = true
                    setBackgroundColor(android.graphics.Color.BLACK)

                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.useWideViewPort = wideViewport
                    settings.loadWithOverviewMode = wideViewport
                    settings.setSupportZoom(wideViewport)
                    settings.builtInZoomControls = wideViewport
                    settings.displayZoomControls = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    settings.mediaPlaybackRequiresUserGesture = false

                    setOnTouchListener { v, event ->
                        when (event.actionMasked) {
                            MotionEvent.ACTION_DOWN -> {
                                v.parent?.requestDisallowInterceptTouchEvent(true)
                                if (!v.hasFocus()) v.requestFocus()
                            }
                            MotionEvent.ACTION_MOVE -> {
                                v.parent?.requestDisallowInterceptTouchEvent(true)
                            }
                        }
                        false
                    }

                    webChromeClient = WebChromeClient()
                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                            isLoading = true
                            loadError = null
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            isLoading = false
                        }

                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: WebResourceError?
                        ) {
                            if (request?.isForMainFrame == true) {
                                isLoading = false
                                loadError = error?.description?.toString()?.ifBlank { null } ?: "Load error"
                            }
                        }
                    }
                    holder.lastLoadedUrl = effectiveUrl
                    holder.lastReloadTrigger = reloadTrigger
                    holder.view = this
                    if (effectiveUrl.isNotBlank()) loadUrl(effectiveUrl)
                }
            },
            update = { webView ->
                holder.view = webView
                if (effectiveUrl.isNotBlank() && holder.lastLoadedUrl != effectiveUrl) {
                    holder.lastLoadedUrl = effectiveUrl
                    isLoading = true
                    loadError = null
                    webView.loadUrl(effectiveUrl)
                }
                if (reloadTrigger != holder.lastReloadTrigger) {
                    holder.lastReloadTrigger = reloadTrigger
                    isLoading = true
                    loadError = null
                    webView.reload()
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (isLoading) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter)
            )
        }

        if (loadError != null) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(20.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "${s.errorPrefix}: $loadError",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            loadError = null
                            isLoading = true
                            holder.view?.reload()
                        }) { Text(s.refresh) }
                        if (url.isNotBlank()) {
                            OutlinedButton(onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                }
                            }) { Text(if (s.tabPrinter == "Tiskárna") "Prohlížeč" else "Browser") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FullscreenRemoteScreenDialog(
    url: String,
    title: String,
    remoteToken: String = "",
    onDismiss: () -> Unit
) {
    val s = LocalStrings.current
    val context = LocalContext.current
    var reloadTrigger by remember { mutableIntStateOf(0) }

    DisposableEffect(Unit) {
        val activity = context as? Activity
        val originalOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            activity?.requestedOrientation = originalOrientation
        }
    }

    AppDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogWindowProvider = LocalView.current.parent as? DialogWindowProvider
        SideEffect {
            dialogWindowProvider?.window?.setLayout(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .systemBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF141414))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { reloadTrigger++ }) {
                        Icon(Icons.Default.Refresh, contentDescription = s.refresh, tint = Color.White)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = s.close, tint = Color.White)
                    }
                }
            }
            RemoteScreenWebView(
                url = url,
                remoteToken = remoteToken,
                reloadTrigger = reloadTrigger,
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        }
    }
}