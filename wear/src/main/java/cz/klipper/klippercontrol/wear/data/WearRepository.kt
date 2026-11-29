package cz.klipper.klippercontrol.wear.data

import android.content.Context
import androidx.core.content.edit
import androidx.wear.tiles.TileService
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import cz.klipper.klippercontrol.wear.tile.KlipperTileService
import cz.klipper.klippercontrol.wear.widget.KlipperWearWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject

object WearRepository {
    private const val PREFS = "klipper_wear_prefs"
    private const val KEY_PROFILES = "profiles_json"
    private const val KEY_ACTIVE_ID = "active_profile_id"
    private const val KEY_LAST_PHONE_STATE = "last_phone_state_json"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val directClient by lazy { WearMoonrakerClient() }

    private val _profiles = MutableStateFlow<List<WearPrinterProfile>>(emptyList())
    val profiles: StateFlow<List<WearPrinterProfile>> = _profiles.asStateFlow()

    private val _activeProfileId = MutableStateFlow("")
    val activeProfileId: StateFlow<String> = _activeProfileId.asStateFlow()

    private val _phoneSnapshot = MutableStateFlow<WearPrinterSnapshot?>(null)
    private val _snapshot = MutableStateFlow(WearPrinterSnapshot())
    val snapshot: StateFlow<WearPrinterSnapshot> = _snapshot.asStateFlow()

    @Volatile private var initialized = false
    @Volatile private var lastWidgetUpdateMs = 0L
    @Volatile private var lastWidgetPrintState = ""
    @Volatile private var lastWidgetPct = -1

    fun readSnapshotForWidget(context: Context): WearPrinterSnapshot {
        if (initialized) return _snapshot.value
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val phoneSnap = WearJsonParser.parsePhoneSnapshot(prefs.getString(KEY_LAST_PHONE_STATE, null))
        if (phoneSnap != null) return phoneSnap
        val profiles = WearJsonParser.parseProfiles(prefs.getString(KEY_PROFILES, null))
        val activeId = prefs.getString(KEY_ACTIVE_ID, "") ?: ""
        val active = profiles.firstOrNull { it.id == activeId } ?: profiles.firstOrNull()
        return if (active != null) {
            WearPrinterSnapshot(profileId = active.id, profileName = active.name)
        } else {
            WearPrinterSnapshot(profileName = "KlipperControl")
        }
    }

    suspend fun fetchSnapshotForTile(context: Context, forceNetwork: Boolean = false): WearPrinterSnapshot {
        val appCtx = context.applicationContext
        init(appCtx)

        val current = _snapshot.value
        val ageMs = System.currentTimeMillis() - current.timestampMs
        if (!forceNetwork && current.connected && ageMs < 8_000L) {
            return current
        }

        val activeProfile = _profiles.value.firstOrNull { it.id == _activeProfileId.value }
            ?: _profiles.value.firstOrNull()

        if (activeProfile != null) {
            val directOneShot = withContext(Dispatchers.IO) {
                directClient.fetchOneShotSnapshot(activeProfile)
            }
            if (directOneShot != null) {
                return directOneShot
            }
        }

        // Záloha přes telefon (Bluetooth Data Layer)
        requestSyncFromPhone(appCtx)
        return if (current.connected || current.profileId.isNotBlank()) current else readSnapshotForWidget(appCtx)
    }

    fun init(context: Context) {
        val appCtx = context.applicationContext
        if (initialized) return
        initialized = true

        val prefs = appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val savedProfiles = WearJsonParser.parseProfiles(prefs.getString(KEY_PROFILES, null))
        val savedActiveId = prefs.getString(KEY_ACTIVE_ID, "") ?: ""
        val savedPhoneSnap = WearJsonParser.parsePhoneSnapshot(prefs.getString(KEY_LAST_PHONE_STATE, null))

        _profiles.value = savedProfiles
        _activeProfileId.value = savedActiveId.ifBlank { savedProfiles.firstOrNull()?.id.orEmpty() }
        _phoneSnapshot.value = savedPhoneSnap

        scope.launch {
            combine(
                directClient.snapshot,
                _phoneSnapshot,
                _profiles,
                _activeProfileId
            ) { direct, phone, profileList, activeId ->
                val activeProfile = profileList.firstOrNull { it.id == activeId } ?: profileList.firstOrNull()
                val phoneFresh = phone != null &&
                    (System.currentTimeMillis() - phone.timestampMs) < 5 * 60_000L

                val merged = when {
                    direct.connected -> direct.copy(
                        // Pokud má telefon připojenou chytrou zásuvku, doplníme její hodnoty
                        powerConfigured = phone?.powerConfigured ?: false,
                        powerOnline = phone?.powerOnline ?: false,
                        powerOn = phone?.powerOn ?: false,
                        powerW = phone?.powerW ?: 0.0,
                        autoPowerOff = phone?.autoPowerOff ?: false
                    )
                    phone != null && (phone.connected || phoneFresh) -> phone
                    activeProfile != null -> WearPrinterSnapshot(
                        profileId = activeProfile.id,
                        profileName = activeProfile.name,
                        connected = false,
                        statusText = direct.statusText.ifBlank { "Odpojeno" },
                        transportMode = WearTransportMode.OFFLINE
                    )
                    else -> WearPrinterSnapshot(
                        profileName = "KlipperControl",
                        connected = false,
                        statusText = "Synchronizuj profily z mobilu",
                        transportMode = WearTransportMode.OFFLINE
                    )
                }
                merged
            }.collect { merged ->
                _snapshot.value = merged
                maybeRefreshWidget(appCtx, merged)
            }
        }

        // Načti cache DataItems z Play Services a připoj se k aktivní tiskárně
        loadCachedDataItems(appCtx)
        connectActiveDirect()
        requestSyncFromPhone(appCtx)
    }

    private fun maybeRefreshWidget(context: Context, snap: WearPrinterSnapshot) {
        val now = System.currentTimeMillis()
        val pct = snap.progressPercent()
        val changed = snap.printState != lastWidgetPrintState || kotlin.math.abs(pct - lastWidgetPct) >= 2
        if (changed || now - lastWidgetUpdateMs >= 30_000L) {
            lastWidgetUpdateMs = now
            lastWidgetPrintState = snap.printState
            lastWidgetPct = pct
            scope.launch {
                try {
                    KlipperWearWidget().triggerUpdateAll(context)
                } catch (_: Exception) { }
                try {
                    TileService.getUpdater(context).requestUpdate(KlipperTileService::class.java)
                } catch (_: Exception) { }
            }
        }
    }

    fun updateConfigFromPhone(
        context: Context,
        profilesJson: String?,
        activeId: String?
    ) {
        val appCtx = context.applicationContext
        val parsed = WearJsonParser.parseProfiles(profilesJson)
        if (parsed.isEmpty()) return
        val resolvedActive = activeId?.takeIf { id -> parsed.any { it.id == id } } ?: parsed.first().id

        appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString(KEY_PROFILES, profilesJson)
            putString(KEY_ACTIVE_ID, resolvedActive)
        }
        _profiles.value = parsed
        _activeProfileId.value = resolvedActive
        connectActiveDirect()
    }

    fun updatePhoneSnapshot(context: Context, stateJson: String?) {
        val appCtx = context.applicationContext
        val parsed = WearJsonParser.parsePhoneSnapshot(stateJson) ?: return
        appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString(KEY_LAST_PHONE_STATE, stateJson)
        }
        _phoneSnapshot.value = parsed
    }

    fun connectActiveDirect() {
        val list = _profiles.value
        val activeId = _activeProfileId.value
        val profile = list.firstOrNull { it.id == activeId } ?: list.firstOrNull()
        if (profile == null) {
            directClient.disconnect()
            return
        }
        directClient.connect(profile)
    }

    fun selectProfile(context: Context, profileId: String) {
        val appCtx = context.applicationContext
        _activeProfileId.value = profileId
        appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString(KEY_ACTIVE_ID, profileId)
        }
        connectActiveDirect()
        sendMessageToPhone(appCtx, "/klipper/select_profile", profileId.toByteArray(Charsets.UTF_8))
    }

    fun requestSyncFromPhone(context: Context) {
        val appCtx = context.applicationContext
        loadCachedDataItems(appCtx)
        sendMessageToPhone(appCtx, "/klipper/request_sync", ByteArray(0))
        sendMessageToPhone(appCtx, "/klipper/request_state", ByteArray(0))
    }

    fun sendCommand(context: Context, action: String, extras: Map<String, Any> = emptyMap()) {
        val direct = directClient.snapshot.value
        val handledDirectly = if (direct.connected) {
            when (action) {
                "pause" -> { directClient.pausePrint(); true }
                "resume" -> { directClient.resumePrint(); true }
                "cancel" -> { directClient.cancelPrint(); true }
                "emergency_stop" -> { directClient.emergencyStop(); true }
                "home" -> { directClient.home(); true }
                "cooldown" -> { directClient.cooldownAll(); true }
                "set_speed" -> {
                    val pct = (extras["percent"] as? Number)?.toInt() ?: 100
                    directClient.setSpeedFactor(pct)
                    true
                }
                "toggle_light" -> {
                    val objName = extras["objectName"] as? String ?: ""
                    val light = direct.lights.firstOrNull { it.objectName == objName }
                    if (light != null) directClient.toggleLight(light)
                    true
                }
                "run_macro" -> {
                    val macro = extras["macro"] as? String ?: ""
                    if (macro.isNotBlank()) directClient.sendGcode(macro)
                    true
                }
                else -> false // set_power, toggle_auto_off jdou přes telefon
            }
        } else {
            false
        }

        if (!handledDirectly) {
            val payload = JSONObject().apply {
                put("action", action)
                extras.forEach { (k, v) -> put(k, v) }
            }.toString()
            sendMessageToPhone(context.applicationContext, "/klipper/command", payload.toByteArray(Charsets.UTF_8))
        }
    }

    private fun loadCachedDataItems(context: Context) {
        scope.launch {
            try {
                val items = Wearable.getDataClient(context).dataItems.await()
                items.use { buf ->
                    for (item in buf) {
                        when (item.uri.path) {
                            "/klipper/config" -> {
                                val dm = DataMapItem.fromDataItem(item).dataMap
                                updateConfigFromPhone(
                                    context,
                                    dm.getString("profiles_json"),
                                    dm.getString("active_profile_id")
                                )
                            }
                            "/klipper/state" -> {
                                val dm = DataMapItem.fromDataItem(item).dataMap
                                updatePhoneSnapshot(context, dm.getString("state_json"))
                            }
                        }
                    }
                }
            } catch (_: Exception) { }
        }
    }

    private fun sendMessageToPhone(context: Context, path: String, data: ByteArray) {
        scope.launch {
            try {
                val nodes = Wearable.getNodeClient(context).connectedNodes.await()
                val msgClient = Wearable.getMessageClient(context)
                nodes.forEach { node ->
                    try {
                        msgClient.sendMessage(node.id, path, data).await()
                    } catch (_: Exception) { }
                }
            } catch (_: Exception) { }
        }
    }
}
