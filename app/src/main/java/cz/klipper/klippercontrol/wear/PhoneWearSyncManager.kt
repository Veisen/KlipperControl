package cz.klipper.klippercontrol.wear

import android.content.Context
import cz.klipper.klippercontrol.PrinterSession
import cz.klipper.klippercontrol.loadProfiles
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

object PhoneWearSyncManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var lastStatePushMs: Long = 0L
    @Volatile private var lastPrintState: String = ""
    @Volatile private var lastConnected: Boolean = false
    @Volatile private var lastProfileId: String = ""

    fun syncConfig(context: Context) {
        val appCtx = context.applicationContext
        scope.launch {
            try {
                val prefs = appCtx.getSharedPreferences("u1_prefs", Context.MODE_PRIVATE)
                val profiles = loadProfiles(appCtx)
                val activeId = prefs.getString("active_profile_id", null)
                    ?.takeIf { id -> profiles.any { it.id == id } }
                    ?: profiles.firstOrNull()?.id.orEmpty()
                val lang = prefs.getString("lang", "auto") ?: "auto"

                val profilesArr = JSONArray()
                profiles.forEach { p ->
                    profilesArr.put(JSONObject().apply {
                        put("id", p.id)
                        put("name", p.name)
                        put("host", p.host)
                        put("port", p.port)
                        put("remote_url", p.remoteUrl)
                        put("use_remote", p.connectionMode == cz.klipper.klippercontrol.PrinterConnectionMode.CF || p.useRemote)
                        put("connection_mode", p.connectionMode.wire)
                        put("remote_token", p.remoteToken)
                        put("snapmaker_sn", p.snapmakerSn)
                        put("power_mode", p.powerMode.name)
                    })
                }

                val req = PutDataMapRequest.create("/klipper/config").apply {
                    dataMap.putString("profiles_json", profilesArr.toString())
                    dataMap.putString("active_profile_id", activeId)
                    dataMap.putString("lang", lang)
                    dataMap.putLong("updated_at", System.currentTimeMillis())
                }.asPutDataRequest().setUrgent()

                Wearable.getDataClient(appCtx).putDataItem(req).await()
            } catch (_: Exception) {
                // Play Services Wearable nemusí být na zařízení bez hodinek dostupné
            }
        }
    }

    fun buildStateJson(context: Context): String {
        val st = PrinterSession.moonraker.state.value
        val power = PrinterSession.powerController.state.value
        val prefs = context.getSharedPreferences("u1_prefs", Context.MODE_PRIVATE)
        val profiles = loadProfiles(context)
        val activeId = PrinterSession.currentProfileId.ifBlank {
            prefs.getString("active_profile_id", null) ?: profiles.firstOrNull()?.id.orEmpty()
        }
        val activeProfile = profiles.firstOrNull { it.id == activeId } ?: profiles.firstOrNull()
        val profileName = PrinterSession.currentProfileName.ifBlank { activeProfile?.name ?: "Klipper" }

        return JSONObject().apply {
            put("profileId", activeId)
            put("profileName", profileName)
            put("useRemote", activeProfile?.useRemote ?: false)
            put("connectionMode", activeProfile?.connectionMode?.wire ?: "lan")
            put("connected", st.connected)
            put("statusText", st.statusText)
            put("printState", st.printState)
            put("filename", st.filename)
            put("printMessage", st.printMessage)
            put("progress", st.progress.toDouble())
            put("printDurationSec", st.printDurationSec)
            put("estimatedTimeSec", st.estimatedTimeSec)
            put("currentLayer", st.currentLayer)
            put("totalLayers", st.totalLayers)
            put("bedTemp", st.bedTemp)
            put("bedTarget", st.bedTarget)
            put("speedFactor", st.speedFactor)
            put("extrudeFactor", st.extrudeFactor)
            put("zOffset", st.zOffset)
            put("autoPowerOff", PrinterSession.autoPowerOff.value)
            put("powerConfigured", power.configured)
            put("powerOnline", power.online)
            put("powerOn", power.isOn)
            put("powerW", power.powerW)
            put("timestampMs", System.currentTimeMillis())

            put("tools", JSONArray().apply {
                st.toolheads.forEach { t ->
                    put(JSONObject().apply {
                        put("objectName", t.objectName)
                        put("label", t.label)
                        put("temp", t.temp)
                        put("target", t.target)
                        put("active", t.objectName == st.activeExtruder)
                    })
                }
            })

            put("sensors", JSONArray().apply {
                st.sensors.take(6).forEach { sensor ->
                    put(JSONObject().apply {
                        put("label", sensor.label)
                        put("temp", sensor.temp)
                    })
                }
            })

            put("lights", JSONArray().apply {
                st.lights.take(6).forEach { light ->
                    put(JSONObject().apply {
                        put("objectName", light.objectName)
                        put("label", light.label)
                        put("brightness", light.brightness.toDouble())
                        put("isOutputPin", light.isOutputPin)
                    })
                }
            })

            put("macros", JSONArray().apply {
                st.macros.take(12).forEach { put(it) }
            })
        }.toString()
    }

    fun pushStateToWatches(context: Context, force: Boolean = false) {
        val appCtx = context.applicationContext
        val st = PrinterSession.moonraker.state.value
        val now = System.currentTimeMillis()
        val importantChange = st.printState != lastPrintState ||
            st.connected != lastConnected ||
            PrinterSession.currentProfileId != lastProfileId

        if (!force && !importantChange && now - lastStatePushMs < 2000L) {
            return
        }
        lastStatePushMs = now
        lastPrintState = st.printState
        lastConnected = st.connected
        lastProfileId = PrinterSession.currentProfileId

        scope.launch {
            try {
                val json = buildStateJson(appCtx)
                val bytes = json.toByteArray(Charsets.UTF_8)

                val nodes = Wearable.getNodeClient(appCtx).connectedNodes.await()
                if (nodes.isNotEmpty()) {
                    val msgClient = Wearable.getMessageClient(appCtx)
                    nodes.forEach { node ->
                        try {
                            msgClient.sendMessage(node.id, "/klipper/state", bytes).await()
                        } catch (_: Exception) { }
                    }
                }

                val dataReq = PutDataMapRequest.create("/klipper/state").apply {
                    dataMap.putString("state_json", json)
                    dataMap.putLong("updated_at", System.currentTimeMillis())
                }.asPutDataRequest().setUrgent()
                Wearable.getDataClient(appCtx).putDataItem(dataReq).await()
            } catch (_: Exception) { }
        }
    }
}
