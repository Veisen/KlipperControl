package cz.klipper.klippercontrol

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.*
import org.eclipse.paho.client.mqttv3.*
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import org.json.JSONObject
import java.io.IOException
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

enum class PowerMode { NONE, SHELLY_HTTP, MQTT }

data class MqttConfig(
    val host: String = "",
    val port: String = "1883",
    val user: String = "",
    val pass: String = ""
)

data class PowerState(
    val configured: Boolean = false,
    val online: Boolean = false,
    val isOn: Boolean = false,
    val powerW: Double = 0.0,
    val voltageV: Double = 0.0,
    val currentA: Double = 0.0,
    val totalKwh: Double = 0.0,
    val statusText: String = ""
)

class ShellyClient {
    @Volatile private var baseUrl: String = ""
    @Volatile private var authToken: String = ""
    @Volatile private var isGen1: Boolean = false

    private val httpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val req = chain.request()
            val token = authToken
            if (baseUrl.startsWith("https://", true) && token.isNotBlank()) {
                val value = if (token.startsWith("Bearer ", true) || token.startsWith("Basic ", true)) {
                    token
                } else {
                    "Bearer $token"
                }
                chain.proceed(req.newBuilder().header("Authorization", value).build())
            } else {
                chain.proceed(req)
            }
        }
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .build()

    private val _state = MutableStateFlow(PowerState())
    val state: StateFlow<PowerState> = _state.asStateFlow()

    private val scheduler = Executors.newSingleThreadScheduledExecutor()
    private var pollFuture: ScheduledFuture<*>? = null

    fun start(endpointUrl: String, remoteToken: String = "") {
        stop()
        val trimmed = endpointUrl.trim().trimEnd('/')
        val normalized = when {
            trimmed.isBlank() -> ""
            trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true) -> trimmed
            else -> "http://$trimmed"
        }
        baseUrl = normalized
        authToken = remoteToken.trim()
        isGen1 = false

        if (normalized.isBlank()) {
            _state.value = PowerState(configured = false)
            return
        }

        _state.value = PowerState(configured = true, statusText = "Shelly...")
        pollFuture = scheduler.scheduleWithFixedDelay({
            fetchStatus(normalized)
        }, 0, 3, TimeUnit.SECONDS)
    }

    fun stop() {
        pollFuture?.cancel(false)
        pollFuture = null
    }

    fun setPower(on: Boolean) {
        val base = baseUrl
        if (base.isBlank()) return

        val url = if (isGen1) {
            "$base/relay/0?turn=${if (on) "on" else "off"}"
        } else {
            "$base/rpc/Switch.Set?id=0&on=$on"
        }

        val req = Request.Builder().url(url).get().build()
        httpClient.newCall(req).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                _state.update { it.copy(statusText = "Chyba") }
            }

            override fun onResponse(call: Call, response: Response) {
                response.close()
                fetchStatus(base)
            }
        })
    }

    private fun fetchStatus(base: String) {
        if (base != baseUrl) return
        val url = if (isGen1) "$base/status" else "$base/rpc/Switch.GetStatus?id=0"

        val req = Request.Builder().url(url).get().build()
        httpClient.newCall(req).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (base != baseUrl) return
                _state.update { it.copy(online = false, statusText = "Shelly offline") }
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    if (base != baseUrl) return
                    if (res.code == 404 && !isGen1) {
                        isGen1 = true
                        fetchStatus(base)
                        return
                    }
                    if (!res.isSuccessful) {
                        _state.update { it.copy(online = false, statusText = "HTTP ${res.code}") }
                        return
                    }

                    try {
                        val json = JSONObject(res.body?.string().orEmpty())
                        if (isGen1) {
                            val relayOn = json.optJSONArray("relays")?.optJSONObject(0)?.optBoolean("ison", false) ?: false
                            val meter = json.optJSONArray("meters")?.optJSONObject(0)
                            val power = meter?.optDouble("power", 0.0) ?: 0.0
                            val totalWh = (meter?.optDouble("total", 0.0) ?: 0.0) / 60.0
                            _state.update {
                                it.copy(
                                    configured = true, online = true, isOn = relayOn,
                                    powerW = power, voltageV = 0.0, currentA = 0.0,
                                    totalKwh = totalWh / 1000.0, statusText = "Shelly Gen1"
                                )
                            }
                        } else {
                            val isOn = json.optBoolean("output", false)
                            val power = json.optDouble("apower", 0.0)
                            val voltage = json.optDouble("voltage", 0.0)
                            val current = json.optDouble("current", 0.0)
                            val totalWh = json.optJSONObject("aenergy")?.optDouble("total", 0.0) ?: 0.0
                            _state.update {
                                it.copy(
                                    configured = true, online = true, isOn = isOn,
                                    powerW = power, voltageV = voltage, currentA = current,
                                    totalKwh = totalWh / 1000.0, statusText = "Shelly OK"
                                )
                            }
                        }
                    } catch (_: Exception) { }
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
    @Volatile private var currentPrefix: String = ""

    fun connect(config: MqttConfig, topicPrefix: String) {
        disconnect()
        val cleanHost = config.host.trim()
        val cleanPrefix = topicPrefix.trim().trimEnd('/')
        currentPrefix = cleanPrefix

        if (cleanHost.isBlank() || cleanPrefix.isBlank()) {
            _state.value = PowerState(configured = false)
            return
        }

        val port = config.port.trim().ifBlank { "1883" }
        val brokerUri = "tcp://$cleanHost:$port"
        _state.value = PowerState(configured = true, statusText = "MQTT...")

        executor.execute {
            try {
                val clientId = "KlipperControl_${UUID.randomUUID().toString().take(8)}"
                val mqtt = MqttAsyncClient(brokerUri, clientId, MemoryPersistence())
                client = mqtt

                mqtt.setCallback(object : MqttCallbackExtended {
                    override fun connectComplete(reconnect: Boolean, serverURI: String?) {
                        _state.update { it.copy(online = true, statusText = "MQTT OK") }
                        try { mqtt.subscribe("$cleanPrefix/status/switch:0", 0) } catch (_: Exception) { }
                    }

                    override fun connectionLost(cause: Throwable?) {
                        _state.update { it.copy(online = false, statusText = "MQTT offline") }
                    }

                    override fun messageArrived(topic: String?, message: MqttMessage?) {
                        val payload = message?.toString()?.trim() ?: return
                        parsePayload(payload)
                    }

                    override fun deliveryComplete(token: IMqttDeliveryToken?) {}
                })

                val opts = MqttConnectOptions().apply {
                    isAutomaticReconnect = true
                    isCleanSession = true
                    connectionTimeout = 5
                    keepAliveInterval = 20
                    if (config.user.isNotBlank()) {
                        userName = config.user.trim()
                        password = config.pass.toCharArray()
                    }
                }

                mqtt.connect(opts, null, object : IMqttActionListener {
                    override fun onSuccess(asyncActionToken: IMqttToken?) {
                        _state.update { it.copy(online = true, statusText = "MQTT OK") }
                        try { mqtt.subscribe("$cleanPrefix/status/switch:0", 0) } catch (_: Exception) { }
                    }

                    override fun onFailure(asyncActionToken: IMqttToken?, exception: Throwable?) {
                        _state.update {
                            it.copy(online = false, statusText = "MQTT: ${exception?.message ?: "chyba"}")
                        }
                    }
                })
            } catch (e: Exception) {
                _state.update { it.copy(online = false, statusText = "MQTT: ${e.message}") }
            }
        }
    }

    fun setPower(on: Boolean) {
        val prefix = currentPrefix
        val mqtt = client ?: return
        if (prefix.isBlank() || !mqtt.isConnected) return

        executor.execute {
            try {
                val payload = if (on) "on" else "off"
                mqtt.publish("$prefix/command/switch:0", MqttMessage(payload.toByteArray()))
            } catch (_: Exception) { }
        }
    }

    private fun parsePayload(payload: String) {
        try {
            val json = JSONObject(payload)
            val isOn = json.optBoolean("output", _state.value.isOn)
            val power = json.optDouble("apower", _state.value.powerW)
            val voltage = json.optDouble("voltage", _state.value.voltageV)
            val current = json.optDouble("current", _state.value.currentA)
            val totalWh = json.optJSONObject("aenergy")?.optDouble("total", -1.0) ?: -1.0

            _state.update {
                it.copy(
                    configured = true, online = true, isOn = isOn,
                    powerW = power, voltageV = voltage, currentA = current,
                    totalKwh = if (totalWh >= 0) totalWh / 1000.0 else it.totalKwh,
                    statusText = "MQTT OK"
                )
            }
        } catch (_: Exception) {
            if (payload.equals("on", true) || payload == "1") _state.update { it.copy(online = true, isOn = true) }
            else if (payload.equals("off", true) || payload == "0") _state.update { it.copy(online = true, isOn = false) }
        }
    }

    fun disconnect() {
        val old = client
        client = null
        currentPrefix = ""
        if (old != null) {
            executor.execute {
                try {
                    if (old.isConnected) old.disconnectForcibly(500)
                    old.close()
                } catch (_: Exception) { }
            }
        }
    }
}

class PowerController {
    private val shelly = ShellyClient()
    private val mqtt = MqttPowerClient()
    private val scope = CoroutineScope(Dispatchers.Default)

    private val _state = MutableStateFlow(PowerState())
    val state: StateFlow<PowerState> = _state.asStateFlow()

    private var activeMode: PowerMode = PowerMode.NONE
    private var collectJob: Job? = null

    fun configure(profile: PrinterProfile, mqttConfig: MqttConfig) {
        stop()
        activeMode = profile.powerMode
        when (profile.powerMode) {
            PowerMode.NONE -> _state.value = PowerState(configured = false)
            PowerMode.SHELLY_HTTP -> {
                val token = if (profile.useRemote || profile.isSnapmakerCloud) profile.remoteToken else ""
                shelly.start(profile.effectiveShellyUrl(), token)
                collectJob = scope.launch { shelly.state.collect { _state.value = it } }
            }
            PowerMode.MQTT -> {
                mqtt.connect(mqttConfig, profile.mqttPrefix)
                collectJob = scope.launch { mqtt.state.collect { _state.value = it } }
            }
        }
    }

    fun setPower(on: Boolean) {
        when (activeMode) {
            PowerMode.SHELLY_HTTP -> shelly.setPower(on)
            PowerMode.MQTT -> mqtt.setPower(on)
            PowerMode.NONE -> Unit
        }
    }

    fun stop() {
        collectJob?.cancel()
        collectJob = null
        shelly.stop()
        mqtt.disconnect()
    }
}