package cz.klipper.klippercontrol.web

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.eclipse.paho.client.mqttv3.IMqttActionListener
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.IMqttToken
import org.eclipse.paho.client.mqttv3.MqttAsyncClient
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

data class PowerState(
    val configured: Boolean = false,
    val online: Boolean = false,
    val isOn: Boolean = false,
    val powerW: Double = 0.0,
    val voltageV: Double = 0.0,
    val currentA: Double = 0.0,
    val totalKwh: Double = 0.0,
    val statusText: String = "Nenastaveno"
) {
    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("configured", configured)
        put("online", online)
        put("isOn", isOn)
        put("powerW", powerW)
        put("voltageV", voltageV)
        put("currentA", currentA)
        put("totalKwh", totalKwh)
        put("statusText", statusText)
    }
}

class ShellyClient {
    private var baseUrl: String = ""
    private var authToken: String = ""
    private var isGen1: Boolean = false

    private val httpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val req = chain.request()
            if (req.url.isHttps && authToken.isNotBlank()) {
                val value = if (authToken.startsWith("Bearer ", true) || authToken.startsWith("Basic ", true)) {
                    authToken
                } else {
                    "Bearer $authToken"
                }
                chain.proceed(req.newBuilder().header("Authorization", value).build())
            } else {
                chain.proceed(req)
            }
        }
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .build()

    private val _state = MutableStateFlow(PowerState())
    val state: StateFlow<PowerState> = _state.asStateFlow()

    private val scheduler = Executors.newSingleThreadScheduledExecutor()
    private var pollFuture: ScheduledFuture<*>? = null

    fun start(rawUrl: String, remoteToken: String = "") {
        stop()
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isBlank()) {
            _state.value = PowerState(configured = false)
            return
        }
        baseUrl = if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            trimmed
        } else {
            "http://$trimmed"
        }
        authToken = remoteToken.trim()
        isGen1 = false
        _state.value = PowerState(configured = true, statusText = "Připojuji Shelly...")

        val currentBase = baseUrl
        pollFuture = scheduler.scheduleWithFixedDelay({
            fetchStatus(currentBase)
        }, 0, 3, TimeUnit.SECONDS)
    }

    fun stop() {
        pollFuture?.cancel(false)
        pollFuture = null
        baseUrl = ""
        _state.value = PowerState(configured = false)
    }

    fun setPower(turnOn: Boolean) {
        val currentBase = baseUrl
        if (currentBase.isBlank()) return

        val req = if (isGen1) {
            val act = if (turnOn) "on" else "off"
            Request.Builder().url("$currentBase/relay/0?turn=$act").get().build()
        } else {
            val body = JSONObject().put("id", 0).put("on", turnOn).toString()
                .toRequestBody("application/json".toMediaType())
            Request.Builder().url("$currentBase/rpc/Switch.Set").post(body).build()
        }

        httpClient.newCall(req).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                _state.value = _state.value.copy(online = false, statusText = "Chyba: ${e.message}")
            }

            override fun onResponse(call: Call, response: Response) {
                response.use {
                    fetchStatus(currentBase)
                }
            }
        })
    }

    private fun fetchStatus(url: String) {
        if (url != baseUrl || url.isBlank()) return
        val endpoint = if (isGen1) "$url/status" else "$url/rpc/Switch.GetStatus?id=0"
        val req = Request.Builder().url(endpoint).get().build()

        httpClient.newCall(req).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (url == baseUrl) {
                    _state.value = _state.value.copy(online = false, statusText = "Shelly offline")
                }
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    if (url != baseUrl) return
                    if (!res.isSuccessful) {
                        if (!isGen1 && (res.code == 404 || res.code == 400)) {
                            isGen1 = true
                            fetchStatus(url)
                        } else {
                            _state.value = _state.value.copy(online = false, statusText = "HTTP ${res.code}")
                        }
                        return
                    }
                    try {
                        val json = JSONObject(res.body.string())
                        if (isGen1) {
                            val relays = json.optJSONArray("relays")
                            val meters = json.optJSONArray("meters")
                            val isOn = relays?.optJSONObject(0)?.optBoolean("ison", false) ?: false
                            val m = meters?.optJSONObject(0)
                            val watts = m?.optDouble("power", 0.0) ?: 0.0
                            val totalWh = (m?.optDouble("total", 0.0) ?: 0.0) / 60.0
                            _state.value = PowerState(
                                configured = true,
                                online = true,
                                isOn = isOn,
                                powerW = watts,
                                totalKwh = totalWh / 1000.0,
                                statusText = if (isOn) "Zapnuto" else "Vypnuto"
                            )
                        } else {
                            val isOn = json.optBoolean("output", false)
                            val watts = json.optDouble("apower", 0.0)
                            val volts = json.optDouble("voltage", 0.0)
                            val amps = json.optDouble("current", 0.0)
                            val totalWh = json.optJSONObject("aenergy")?.optDouble("total", 0.0) ?: 0.0
                            _state.value = PowerState(
                                configured = true,
                                online = true,
                                isOn = isOn,
                                powerW = watts,
                                voltageV = volts,
                                currentA = amps,
                                totalKwh = totalWh / 1000.0,
                                statusText = if (isOn) "Zapnuto" else "Vypnuto"
                            )
                        }
                    } catch (_: Exception) {
                        _state.value = _state.value.copy(online = false, statusText = "Chyba dat")
                    }
                }
            }
        })
    }
}

class MqttPowerClient {
    private val executor = Executors.newSingleThreadExecutor()
    private val _state = MutableStateFlow(PowerState())
    val state: StateFlow<PowerState> = _state.asStateFlow()

    private var client: MqttAsyncClient? = null
    private var currentPrefix: String = ""

    fun connect(cfg: MqttConfig, topicPrefix: String) {
        disconnect()
        val prefix = topicPrefix.trim().trim('/')
        if (cfg.host.isBlank() || prefix.isBlank()) {
            _state.value = PowerState(configured = false)
            return
        }
        currentPrefix = prefix
        _state.value = PowerState(configured = true, statusText = "Připojuji MQTT...")

        executor.execute {
            try {
                val port = cfg.port.toIntOrNull() ?: 1883
                val brokerUrl = "tcp://${cfg.host.trim()}:$port"
                val clientId = "KlipperWeb_${System.currentTimeMillis() % 100000}"
                val c = MqttAsyncClient(brokerUrl, clientId, MemoryPersistence())
                client = c

                c.setCallback(object : MqttCallbackExtended {
                    override fun connectComplete(reconnect: Boolean, serverURI: String?) {
                        _state.value = _state.value.copy(online = true, statusText = "MQTT připojeno")
                        runCatching {
                            c.subscribe("stat/$prefix/#", 0)
                            c.subscribe("tele/$prefix/#", 0)
                            c.publish("cmnd/$prefix/POWER", MqttMessage(ByteArray(0)))
                            c.publish("cmnd/$prefix/STATUS", MqttMessage("8".toByteArray()))
                        }
                    }

                    override fun connectionLost(cause: Throwable?) {
                        _state.value = _state.value.copy(online = false, statusText = "MQTT odpojeno")
                    }

                    override fun messageArrived(topic: String?, message: MqttMessage?) {
                        val payload = message?.toString() ?: return
                        parsePayload(payload)
                    }

                    override fun deliveryComplete(token: IMqttDeliveryToken?) {}
                })

                val opts = MqttConnectOptions().apply {
                    isAutomaticReconnect = true
                    isCleanSession = true
                    connectionTimeout = 5
                    if (cfg.user.isNotBlank()) {
                        userName = cfg.user.trim()
                        password = cfg.pass.toCharArray()
                    }
                }

                c.connect(opts, null, object : IMqttActionListener {
                    override fun onSuccess(asyncActionToken: IMqttToken?) {
                        _state.value = _state.value.copy(online = true, statusText = "MQTT připojeno")
                    }

                    override fun onFailure(asyncActionToken: IMqttToken?, exception: Throwable?) {
                        _state.value = _state.value.copy(
                            online = false,
                            statusText = "MQTT chyba: ${exception?.message ?: "?"}"
                        )
                    }
                })
            } catch (e: Exception) {
                _state.value = _state.value.copy(online = false, statusText = "MQTT chyba: ${e.message}")
            }
        }
    }

    fun setPower(turnOn: Boolean) {
        val c = client ?: return
        val prefix = currentPrefix
        if (prefix.isBlank() || !c.isConnected) return
        executor.execute {
            runCatching {
                val msg = MqttMessage((if (turnOn) "ON" else "OFF").toByteArray())
                c.publish("cmnd/$prefix/POWER", msg)
            }
        }
    }

    private fun parsePayload(payload: String) {
        val trimmed = payload.trim()
        if (trimmed.equals("ON", true) || trimmed.equals("OFF", true)) {
            val isOn = trimmed.equals("ON", true)
            _state.value = _state.value.copy(
                configured = true,
                online = true,
                isOn = isOn,
                statusText = if (isOn) "Zapnuto" else "Vypnuto"
            )
            return
        }
        if (trimmed.startsWith("{")) {
            runCatching {
                val json = JSONObject(trimmed)
                val powerStr = json.optString("POWER", json.optString("POWER1", ""))
                var isOn = _state.value.isOn
                if (powerStr.isNotBlank()) isOn = powerStr.equals("ON", true)

                val energy = json.optJSONObject("StatusSNS")?.optJSONObject("ENERGY")
                    ?: json.optJSONObject("ENERGY")
                val watts = energy?.optDouble("Power", _state.value.powerW) ?: _state.value.powerW
                val volts = energy?.optDouble("Voltage", _state.value.voltageV) ?: _state.value.voltageV
                val amps = energy?.optDouble("Current", _state.value.currentA) ?: _state.value.currentA
                val total = energy?.optDouble("Total", _state.value.totalKwh) ?: _state.value.totalKwh

                _state.value = PowerState(
                    configured = true,
                    online = true,
                    isOn = isOn,
                    powerW = watts,
                    voltageV = volts,
                    currentA = amps,
                    totalKwh = total,
                    statusText = if (isOn) "Zapnuto" else "Vypnuto"
                )
            }
        }
    }

    fun disconnect() {
        val old = client
        client = null
        currentPrefix = ""
        _state.value = PowerState(configured = false)
        if (old != null) {
            executor.execute {
                runCatching { if (old.isConnected) old.disconnectForcibly(500) }
                runCatching { old.close() }
            }
        }
    }
}

class PowerController {
    private val shelly = ShellyClient()
    private val mqtt = MqttPowerClient()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _state = MutableStateFlow(PowerState())
    val state: StateFlow<PowerState> = _state.asStateFlow()

    private var activeMode = PowerMode.NONE
    private var collectJob: Job? = null

    fun configure(profile: PrinterProfile, mqttCfg: MqttConfig) {
        stop()
        activeMode = profile.powerMode
        when (profile.powerMode) {
            PowerMode.SHELLY_HTTP -> {
                collectJob = scope.launch { shelly.state.collect { _state.value = it } }
                val shellyUrl = profile.effectiveShellyUrl()
                val token = if (shellyUrl.startsWith("https://", ignoreCase = true) &&
                    (profile.useRemote || profile.isSnapmakerCloud)
                ) profile.remoteToken else ""
                shelly.start(shellyUrl, token)
            }
            PowerMode.MQTT -> {
                collectJob = scope.launch { mqtt.state.collect { _state.value = it } }
                mqtt.connect(mqttCfg, profile.mqttPrefix)
            }
            PowerMode.NONE -> {
                _state.value = PowerState(configured = false)
            }
        }
    }

    fun setPower(turnOn: Boolean) {
        when (activeMode) {
            PowerMode.SHELLY_HTTP -> shelly.setPower(turnOn)
            PowerMode.MQTT -> mqtt.setPower(turnOn)
            PowerMode.NONE -> {}
        }
    }

    fun stop() {
        collectJob?.cancel()
        collectJob = null
        shelly.stop()
        mqtt.disconnect()
        activeMode = PowerMode.NONE
        _state.value = PowerState(configured = false)
    }
}
