package cz.klipper.klippercontrol

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import cz.klipper.klippercontrol.auto.CarMediaBridge
import cz.klipper.klippercontrol.auto.CarPrinterHelper
import cz.klipper.klippercontrol.wear.PhoneWearSyncManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import java.util.Locale

object PrinterSession {
    val moonraker = MoonrakerClient()
    val powerController = PowerController()
    val dryerController = DryerController()

    private val _autoPowerOff = MutableStateFlow(false)
    val autoPowerOff: StateFlow<Boolean> = _autoPowerOff.asStateFlow()

    @Volatile
    var isCarActive: Boolean = false
        private set

    fun setCarActive(active: Boolean) {
        isCarActive = active
    }

    @Volatile
    var currentProfileId: String = ""
        private set

    @Volatile
    var currentProfileName: String = "Klipper"
        private set

    @Volatile
    var currentHostPort: String = ""
        private set

    fun setAutoPowerOff(enabled: Boolean) {
        _autoPowerOff.value = enabled
    }

    @Volatile
    var currentToken: String = ""
        private set

    @Volatile
    var currentSnapmakerKey: String = ""
        private set

    @Volatile
    private var appContext: Context? = null

    fun applyProfile(profile: PrinterProfile?, mqttConfig: MqttConfig, context: Context? = null) {
        if (context != null) appContext = context.applicationContext
        if (profile == null) {
            currentProfileId = ""
            currentProfileName = "Klipper"
            currentHostPort = ""
            currentToken = ""
            currentSnapmakerKey = ""
            _autoPowerOff.value = false
            moonraker.setRemoteToken("")
            moonraker.reset()
            powerController.stop()
            dryerController.stop()
            return
        }

        val profileChanged = profile.id != currentProfileId
        currentProfileId = profile.id
        currentProfileName = profile.name.ifBlank { "Klipper" }

        if (profileChanged) {
            _autoPowerOff.value = false
        }

        if (profile.isSnapmakerCloud) {
            val ctx = appContext
            val account = ctx?.let { SnapmakerCloudStore.account(it) }
            val sn = profile.snapmakerSn.trim()
            val devId = profile.snapmakerDeviceId.trim()
            val smKey = "sm:${sn}:${devId}:${account?.currentSession()?.accessToken.orEmpty()}"
            val smChanged = smKey != currentSnapmakerKey
            currentHostPort = ""
            currentToken = ""
            moonraker.setRemoteToken("")
            if (account == null || sn.isBlank()) {
                currentSnapmakerKey = ""
                moonraker.reset()
            } else if (profileChanged || smChanged || !moonraker.state.value.connected) {
                currentSnapmakerKey = smKey
                moonraker.connectSnapmakerCloud(account, sn, devId, profile.snapmakerDeviceName)
            }
        } else {
            currentSnapmakerKey = ""
            val hostPort = profile.effectiveEndpoint()
            val token = if (profile.useRemote) profile.remoteToken.trim() else ""
            val hostChanged = hostPort != currentHostPort
            val tokenChanged = token != currentToken

            moonraker.setRemoteToken(token)

            if (hostPort.isNotBlank() && (profileChanged || hostChanged || tokenChanged || !moonraker.state.value.connected)) {
                currentHostPort = hostPort
                currentToken = token
                moonraker.connect(hostPort)
            } else if (hostPort.isBlank()) {
                currentHostPort = ""
                currentToken = ""
                moonraker.reset()
            }
        }

        powerController.configure(profile, mqttConfig)
    }
}

class PrinterBackgroundService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var monitorJob: Job? = null
    private var lastNotifiedState: String = ""
    private var lastStatusWidgetUpdateMs: Long = 0L
    private var lastCamWidgetUpdateMs: Long = 0L
    private var cooledSinceMs: Long = 0L
    private var lastPowerAlertMs: Long = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    private fun currentStrings(): AppStrings {
        val langCode = getSharedPreferences("u1_prefs", MODE_PRIVATE).getString("lang", AppLanguage.AUTO.code) ?: AppLanguage.AUTO.code
        return resolveStringsWithPacks(langCode, AppLanguageStore.listPacks(this)).first
    }

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        startForeground(SERVICE_NOTIF_ID, buildNotification(currentStrings().bgPreparing))
        CarPrinterHelper.ensureSessionInitialized(this)
        CarMediaBridge.syncFromPrefs(this)
        PhoneWearSyncManager.syncConfig(this)

        lastNotifiedState = PrinterSession.moonraker.state.value.printState
        monitorJob = serviceScope.launch {
            PrinterSession.moonraker.state.collectLatest { st ->
                PhoneWearSyncManager.pushStateToWatches(this@PrinterBackgroundService)
                val s = currentStrings()
                val pct = (st.progress * 100).toInt().coerceIn(0, 100)
                val autoOffTag = if (PrinterSession.autoPowerOff.value) " • Auto-OFF" else ""
                val activeTool = st.toolheads.firstOrNull { it.objectName == st.activeExtruder }
                    ?: st.toolheads.firstOrNull()
                val tempsTag = if (activeTool != null) {
                    String.format(
                        Locale.US,
                        "T: %.0f°/%.0f° • Bed: %.0f°/%.0f°",
                        activeTool.temp,
                        activeTool.target,
                        st.bedTemp,
                        st.bedTarget
                    )
                } else {
                    ""
                }

                val statusLine = when {
                    !st.connected -> st.statusText.ifBlank { s.offline }
                    st.printState == "printing" -> "${st.filename.substringAfterLast("/")} ($pct%) • $tempsTag$autoOffTag"
                    tempsTag.isNotBlank() -> "${st.printState} • $tempsTag$autoOffTag"
                    else -> "${st.printState}$autoOffTag"
                }
                updateForegroundNotification(
                    text = statusLine,
                    progressPct = if (st.printState == "printing") pct else -1
                )

                val now = System.currentTimeMillis()
                val statusInterval = if (st.printState == "printing") 30_000L else 120_000L
                val stateChanged = st.printState != lastNotifiedState

                if (stateChanged || now - lastStatusWidgetUpdateMs >= statusInterval) {
                    lastStatusWidgetUpdateMs = now
                    PrinterStatusWidget.requestAllUpdates(this@PrinterBackgroundService)
                }

                val pm = getSystemService(POWER_SERVICE) as PowerManager
                if (pm.isInteractive && now - lastCamWidgetUpdateMs >= 60_000L) {
                    lastCamWidgetUpdateMs = now
                    PrinterCameraWidget.requestAllUpdates(this@PrinterBackgroundService)
                }

                if (stateChanged) {
                    val file = st.filename.ifBlank { "—" }
                    when (st.printState) {
                        "complete" -> NotificationHelper.sendPrintAlert(
                            this@PrinterBackgroundService,
                            "${PrinterSession.currentProfileName}: ${s.notifPrintComplete}",
                            "$file ($pct%)"
                        )
                        "paused" -> NotificationHelper.sendPrintAlert(
                            this@PrinterBackgroundService,
                            "${PrinterSession.currentProfileName}: ${s.notifPrintPaused}",
                            "$file ($pct%)"
                        )
                        "error" -> {
                            val msg = st.printMessage.takeIf { it.isNotBlank() }?.let { " — $it" } ?: ""
                            NotificationHelper.sendPrintAlert(
                                this@PrinterBackgroundService,
                                "${PrinterSession.currentProfileName}: ${s.notifPrintError}",
                                "$file ($pct%)$msg"
                            )
                        }
                    }
                    lastNotifiedState = st.printState
                }

                val power = PrinterSession.powerController.state.value
                val energyCfg = PrintEnergyTracker.loadSettings(this@PrinterBackgroundService)

                // Upozornění na překročení limitu příkonu (max 1x za 5 minut)
                if (energyCfg.maxWattsAlert > 0.0 && power.online && power.powerW > energyCfg.maxWattsAlert) {
                    if (now - lastPowerAlertMs >= 5 * 60_000L) {
                        lastPowerAlertMs = now
                        val langCode = getSharedPreferences("u1_prefs", MODE_PRIVATE).getString("lang", "auto") ?: "auto"
                        val lang = AppLanguage.entries.firstOrNull { it.code == langCode } ?: AppLanguage.AUTO
                        val s = resolveStrings(lang)
                        NotificationHelper.sendPrintAlert(
                            this@PrinterBackgroundService,
                            "${PrinterSession.currentProfileName}: ${s.powerLimitNotifTitle}",
                            String.format(
                                Locale.US,
                                "%.0f W (%s %.0f W)",
                                power.powerW,
                                s.powerLimitNotifText,
                                energyCfg.maxWattsAlert
                            )
                        )
                    }
                }

                // Chytřejší Auto-OFF: po dokončení/zrušení, vychladnutí všech hlav i podložky pod 50 °C a 3 min nečinnosti
                val canAutoOffState = st.printState in listOf("complete", "cancelled", "standby")
                val allCooled = st.toolheads.all { it.temp < 50.0 && it.target <= 0.0 } &&
                        st.bedTemp < 50.0 && st.bedTarget <= 0.0
                val isIdle = st.liveVelocity < 0.5 && st.liveExtruderVelocity < 0.1

                if (PrinterSession.autoPowerOff.value && st.connected && canAutoOffState && allCooled && isIdle) {
                    if (cooledSinceMs == 0L) {
                        cooledSinceMs = now
                    } else if (now - cooledSinceMs >= 3 * 60_000L && power.configured && power.online && power.isOn) {
                        cooledSinceMs = 0L
                        PrinterSession.setAutoPowerOff(false)
                        PrinterSession.powerController.setPower(false)
                        val langCode = getSharedPreferences("u1_prefs", MODE_PRIVATE).getString("lang", "auto") ?: "auto"
                        val lang = AppLanguage.entries.firstOrNull { it.code == langCode } ?: AppLanguage.AUTO
                        val s = resolveStrings(lang)
                        NotificationHelper.sendPrintAlert(
                            this@PrinterBackgroundService,
                            "${PrinterSession.currentProfileName}: Auto-OFF",
                            s.autoOffDoneText
                        )
                    }
                } else {
                    cooledSinceMs = 0L
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun ensureChannel() {
        val mgr = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val ch = NotificationChannel(
            SERVICE_CHANNEL_ID,
            currentStrings().bgServiceChannelName,
            NotificationManager.IMPORTANCE_LOW
        )
        mgr.createNotificationChannel(ch)
    }

    private fun updateForegroundNotification(text: String, progressPct: Int = -1) {
        val mgr = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        mgr.notify(SERVICE_NOTIF_ID, buildNotification(text, progressPct))
    }

    private fun buildNotification(text: String, progressPct: Int = -1): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, PrinterBackgroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            11,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, SERVICE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle(PrinterSession.currentProfileName)
            .setContentText(text)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setContentIntent(openAppIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, currentStrings().stopAction, stopPendingIntent)

        if (progressPct in 0..100) {
            builder.setProgress(100, progressPct, false)
        }

        return builder.build()
    }

    companion object {
        const val ACTION_STOP = "cz.klipper.klippercontrol.ACTION_BG_STOP"
        private const val SERVICE_CHANNEL_ID = "klipper_bg_service"
        private const val SERVICE_NOTIF_ID = 7701

        fun start(context: Context) {
            val intent = Intent(context, PrinterBackgroundService::class.java)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, PrinterBackgroundService::class.java))
        }
    }
}