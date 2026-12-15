package cz.klipper.klippercontrol

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.PowerManager
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.scale
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.max

private object WidgetHttp {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()
    val io: ExecutorService = Executors.newCachedThreadPool()
}

private data class ActivePrinterTarget(
    val id: String,
    val name: String,
    val host: String,
    val port: String,
    val remoteUrl: String,
    val useRemote: Boolean,
    val connectionMode: PrinterConnectionMode,
    val remoteToken: String,
    val snapmakerSn: String,
    val fallbackCamUrl: String
) {
    fun isSnapmakerCloud(): Boolean = connectionMode == PrinterConnectionMode.SNAPMAKER_CLOUD

    fun effectiveBaseUrl(): String {
        if (isSnapmakerCloud()) return ""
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
        return "http://$cleanHost:${port.ifBlank { "7125" }}"
    }

    fun cleanLanHost(): String =
        host.removePrefix("http://").removePrefix("https://").trim().trimEnd('/')

    fun isRemoteActive(): Boolean = !isSnapmakerCloud() && (connectionMode == PrinterConnectionMode.CF || useRemote) && remoteUrl.isNotBlank()

    fun modeTag(): String = when {
        isSnapmakerCloud() -> "SM"
        isRemoteActive() -> "CF"
        else -> "LAN"
    }
}

private fun Request.Builder.withRemoteAuth(target: ActivePrinterTarget): Request.Builder {
    val cleanToken = if (target.isRemoteActive()) target.remoteToken.trim() else ""
    if (cleanToken.isNotBlank()) {
        val value = if (cleanToken.startsWith("Bearer ", true) || cleanToken.startsWith("Basic ", true)) {
            cleanToken
        } else {
            "Bearer $cleanToken"
        }
        header("Authorization", value)
    }
    return this
}

private fun readActivePrinter(context: Context): ActivePrinterTarget {
    val prefs = context.getSharedPreferences("u1_prefs", Context.MODE_PRIVATE)
    val activeId = prefs.getString("active_profile_id", null)
    val raw = prefs.getString("profiles_json", null)

    if (!raw.isNullOrBlank()) {
        try {
            val arr = JSONArray(raw)
            var fallback: ActivePrinterTarget? = null
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val legacyUseRemote = o.optBoolean("use_remote", false)
                val connMode = PrinterConnectionMode.fromWire(o.optString("connection_mode", ""), legacyUseRemote)
                val t = ActivePrinterTarget(
                    id = o.optString("id", "p_$i"),
                    name = o.optString("name", "Klipper"),
                    host = o.optString("host", ""),
                    port = o.optString("port", "7125").ifBlank { "7125" },
                    remoteUrl = o.optString("remote_url", ""),
                    useRemote = (connMode == PrinterConnectionMode.CF),
                    connectionMode = connMode,
                    remoteToken = o.optString("remote_token", ""),
                    snapmakerSn = o.optString("snapmaker_sn", ""),
                    fallbackCamUrl = o.optString("cam_url", "")
                )
                if (fallback == null) fallback = t
                if (o.optString("id", "") == activeId) return t
            }
            if (fallback != null) return fallback
        } catch (_: Exception) { }
    }

    return ActivePrinterTarget(
        id = "",
        name = "Klipper",
        host = prefs.getString("host", "") ?: "",
        port = (prefs.getString("port", "7125") ?: "7125").ifBlank { "7125" },
        remoteUrl = "",
        useRemote = false,
        connectionMode = PrinterConnectionMode.LAN,
        remoteToken = "",
        snapmakerSn = "",
        fallbackCamUrl = prefs.getString("cam_url", "") ?: ""
    )
}

private fun isScreenInteractive(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    return pm?.isInteractive ?: true
}

private fun formatEtaShort(seconds: Long): String {
    if (seconds <= 0L) return ""
    val totalMin = (seconds / 60L).coerceAtLeast(1L)
    val h = totalMin / 60L
    val m = totalMin % 60L
    return if (h > 0L) "~${h}h ${m}m" else "~${m}m"
}

private fun decodeScaledBitmap(bytes: ByteArray, maxWidth: Int = 800, maxHeight: Int = 450): Bitmap? {
    if (bytes.isEmpty()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sampleSize = 1
    while ((bounds.outWidth / sampleSize) > maxWidth * 2 || (bounds.outHeight / sampleSize) > maxHeight * 2) {
        sampleSize *= 2
    }
    val opts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.RGB_565
    }
    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
    if (decoded.width <= maxWidth && decoded.height <= maxHeight) return decoded

    val ratio = max(decoded.width.toFloat() / maxWidth, decoded.height.toFloat() / maxHeight)
    val targetW = (decoded.width / ratio).toInt().coerceAtLeast(1)
    val targetH = (decoded.height / ratio).toInt().coerceAtLeast(1)
    val scaled = decoded.scale(targetW, targetH)
    if (scaled !== decoded) decoded.recycle()
    return scaled
}

private fun isWidgetLanHost(host: String?, profileHost: String): Boolean {
    val h = host?.lowercase()?.trim().orEmpty()
    if (h.isBlank()) return true
    val cleanProfile = profileHost.removePrefix("http://").removePrefix("https://").trim().trimEnd('/').substringBefore(":").lowercase()
    if (cleanProfile.isNotBlank() && h == cleanProfile) return true
    return h == "localhost" ||
        h == "127.0.0.1" ||
        h.endsWith(".local") ||
        h.startsWith("192.168.") ||
        h.startsWith("10.") ||
        Regex("^172\\.(1[6-9]|2\\d|3[0-1])\\.").containsMatchIn(h)
}

class PrinterStatusWidget : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        scheduleAutoRefresh(context, 60_000L)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        cancelAutoRefresh(context)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        scheduleAutoRefresh(context, 60_000L)
        WidgetHttp.io.execute {
            appWidgetIds.forEach { id -> updateStatusWidgetBlocking(context, appWidgetManager, id, showLoading = false) }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action == ACTION_REFRESH_STATUS ||
            action == ACTION_AUTO_REFRESH_STATUS ||
            action == AppWidgetManager.ACTION_APPWIDGET_UPDATE
        ) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS)
                ?.takeIf { it.isNotEmpty() }
                ?: mgr.getAppWidgetIds(ComponentName(context, PrinterStatusWidget::class.java))
            if (ids.isEmpty()) {
                cancelAutoRefresh(context)
                return
            }

            if (action == ACTION_AUTO_REFRESH_STATUS && !isScreenInteractive(context)) {
                scheduleAutoRefresh(context, 120_000L)
                return
            }

            val isManual = action == ACTION_REFRESH_STATUS
            val pendingResult = goAsync()
            WidgetHttp.io.execute {
                var nextIntervalMs = 120_000L
                try {
                    ids.forEach { id ->
                        val isPrinting = updateStatusWidgetBlocking(context, mgr, id, showLoading = isManual)
                        if (isPrinting) nextIntervalMs = 60_000L
                    }
                } finally {
                    scheduleAutoRefresh(context, nextIntervalMs)
                    pendingResult.finish()
                }
            }
        } else {
            super.onReceive(context, intent)
        }
    }

    companion object {
        const val ACTION_REFRESH_STATUS = "cz.klipper.klippercontrol.ACTION_REFRESH_STATUS"
        private const val ACTION_AUTO_REFRESH_STATUS = "cz.klipper.klippercontrol.ACTION_AUTO_REFRESH_STATUS"
        private const val AUTO_ALARM_REQ_CODE = 7101

        fun requestAllUpdates(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, PrinterStatusWidget::class.java))
            if (ids.isNotEmpty()) {
                WidgetHttp.io.execute {
                    ids.forEach { id -> updateStatusWidgetBlocking(context, mgr, id, showLoading = false) }
                }
            }
        }

        private fun autoRefreshPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, PrinterStatusWidget::class.java).apply {
                action = ACTION_AUTO_REFRESH_STATUS
            }
            return PendingIntent.getBroadcast(
                context,
                AUTO_ALARM_REQ_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun scheduleAutoRefresh(context: Context, delayMs: Long) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pi = autoRefreshPendingIntent(context)
            am.set(
                AlarmManager.ELAPSED_REALTIME,
                SystemClock.elapsedRealtime() + delayMs,
                pi
            )
        }

        private fun cancelAutoRefresh(context: Context) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            am.cancel(autoRefreshPendingIntent(context))
        }

        private fun bindBaseClicks(context: Context, views: RemoteViews, widgetId: Int) {
            val openAppIntent = PendingIntent.getActivity(
                context,
                widgetId,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_status_root, openAppIntent)

            val refreshIntent = Intent(context, PrinterStatusWidget::class.java).apply {
                action = ACTION_REFRESH_STATUS
            }
            val refreshPi = PendingIntent.getBroadcast(
                context,
                widgetId + 1000,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_refresh_status, refreshPi)
        }

        private fun resolveWidgetStrings(context: Context): AppStrings {
            val prefs = context.getSharedPreferences("u1_prefs", Context.MODE_PRIVATE)
            val langCode = prefs.getString("lang", AppLanguage.AUTO.code) ?: AppLanguage.AUTO.code
            return resolveStringsWithPacks(langCode, AppLanguageStore.listPacks(context)).first
        }

        private fun updateStatusWidgetBlocking(
            context: Context,
            mgr: AppWidgetManager,
            widgetId: Int,
            showLoading: Boolean
        ): Boolean {
            val s = resolveWidgetStrings(context)
            val target = readActivePrinter(context)
            val views = RemoteViews(context.packageName, R.layout.widget_printer_status)
            bindBaseClicks(context, views, widgetId)

            val nowTime = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            val printerTitle = target.name.ifBlank { "Klipper" }
            views.setTextViewText(R.id.tv_printer_name, "$printerTitle • ${target.modeTag()}")

            if (showLoading) {
                val partial = RemoteViews(context.packageName, R.layout.widget_printer_status)
                bindBaseClicks(context, partial, widgetId)
                partial.setTextViewText(R.id.tv_printer_name, "$printerTitle • ${target.modeTag()}")
                partial.setTextViewText(R.id.tv_updated_at, s.widgetRefreshing)
                mgr.partiallyUpdateAppWidget(widgetId, partial)
            }

            val baseUrl = target.effectiveBaseUrl()
            if (target.isSnapmakerCloud()) {
                val st = PrinterSession.moonraker.state.value
                val matchesActive = target.id.isNotBlank() && PrinterSession.currentProfileId == target.id
                if (matchesActive && st.connected) {
                    val progFraction = st.progress.toDouble().coerceIn(0.0, 1.0)
                    val pct = (progFraction * 100.0).toInt().coerceIn(0, 100)
                    val etaText = if ((st.printState == "printing" || st.printState == "paused") && progFraction > 0.02 && st.printDurationSec > 10.0) {
                        val remSec = ((st.printDurationSec * (1.0 - progFraction)) / progFraction).toLong()
                        formatEtaShort(remSec)
                    } else {
                        ""
                    }
                    val toolsText = st.toolheads.mapIndexed { idx, t ->
                        val star = if (st.toolheads.size > 1 && t.objectName == st.activeExtruder) "★" else ""
                        String.format(Locale.US, "T%d%s: %.0f°/%.0f°", idx, star, t.temp, t.target)
                    }.ifEmpty { listOf("T0: —") }.joinToString("  •  ")
                    val (statusLabel, statusColor) = when (st.printState) {
                        "printing" -> s.statePrinting to 0xFF60A5FA.toInt()
                        "paused" -> s.statePaused to 0xFFFBBF24.toInt()
                        "complete" -> s.stateComplete to 0xFF34D399.toInt()
                        "error" -> (if (st.printMessage.isNotBlank()) "${s.stateError}: ${st.printMessage}" else s.stateError) to 0xFFF87171.toInt()
                        "cancelled" -> s.stateCancelled to 0xFF94A3B8.toInt()
                        else -> s.stateReady to 0xFFCBD5E1.toInt()
                    }
                    views.setTextViewText(R.id.tv_conn_badge, "SM CLOUD")
                    views.setTextColor(R.id.tv_conn_badge, 0xFF34D399.toInt())
                    views.setTextViewText(R.id.tv_print_state, statusLabel)
                    views.setTextColor(R.id.tv_print_state, statusColor)
                    views.setTextViewText(R.id.tv_eta, etaText)
                    views.setViewVisibility(R.id.tv_eta, if (etaText.isNotBlank()) View.VISIBLE else View.GONE)
                    views.setTextViewText(R.id.tv_progress_pct, "$pct%")
                    views.setProgressBar(R.id.pb_print_progress, 100, pct, false)
                    views.setTextViewText(R.id.tv_filename, st.filename.substringAfterLast("/").ifBlank { "—" })
                    views.setTextViewText(R.id.tv_temps, toolsText)
                    views.setTextViewText(
                        R.id.tv_bed_temp,
                        String.format(Locale.US, "Bed: %.0f°/%.0f°", st.bedTemp, st.bedTarget)
                    )
                    views.setTextViewText(R.id.tv_updated_at, nowTime)
                    mgr.updateAppWidget(widgetId, views)
                    return st.printState == "printing" || st.printState == "paused"
                }
                views.setTextViewText(R.id.tv_conn_badge, "SM CLOUD")
                views.setTextColor(R.id.tv_conn_badge, 0xFFFBBF24.toInt())
                views.setTextViewText(R.id.tv_print_state, if (matchesActive) st.statusText.ifBlank { s.offline } else "Snapmaker Cloud")
                views.setTextViewText(R.id.tv_eta, "")
                views.setViewVisibility(R.id.tv_eta, View.GONE)
                views.setTextViewText(R.id.tv_updated_at, nowTime)
                mgr.updateAppWidget(widgetId, views)
                return false
            }
            if (baseUrl.isBlank()) {
                views.setTextViewText(R.id.tv_conn_badge, "OFFLINE")
                views.setTextColor(R.id.tv_conn_badge, 0xFFF87171.toInt())
                views.setTextViewText(R.id.tv_print_state, s.widgetNoIp)
                views.setTextViewText(R.id.tv_eta, "")
                views.setTextViewText(R.id.tv_updated_at, nowTime)
                mgr.updateAppWidget(widgetId, views)
                return false
            }

            return try {
                val extruders = mutableListOf<String>()
                val listReq = Request.Builder()
                    .url("$baseUrl/printer/objects/list")
                    .withRemoteAuth(target)
                    .get()
                    .build()

                WidgetHttp.client.newCall(listReq).execute().use { listRes ->
                    if (listRes.isSuccessful) {
                        val objs = JSONObject(listRes.body.string())
                            .optJSONObject("result")
                            ?.optJSONArray("objects")
                        if (objs != null) {
                            for (i in 0 until objs.length()) {
                                val name = objs.optString(i, "")
                                if (name == "extruder" || name.matches(Regex("^extruder\\d+$"))) {
                                    extruders.add(name)
                                }
                            }
                        }
                    }
                }
                extruders.sortBy {
                    if (it == "extruder") 0 else it.removePrefix("extruder").toIntOrNull() ?: 99
                }
                if (extruders.isEmpty()) extruders.add("extruder")

                val queryParams = buildList {
                    add("toolhead")
                    add("heater_bed")
                    add("print_stats")
                    add("display_status")
                    add("virtual_sdcard")
                    addAll(extruders)
                }.joinToString("&") { URLEncoder.encode(it, "UTF-8") }

                val queryReq = Request.Builder()
                    .url("$baseUrl/printer/objects/query?$queryParams")
                    .withRemoteAuth(target)
                    .get()
                    .build()

                WidgetHttp.client.newCall(queryReq).execute().use { res ->
                    if (!res.isSuccessful) {
                        val partial = RemoteViews(context.packageName, R.layout.widget_printer_status)
                        bindBaseClicks(context, partial, widgetId)
                        partial.setTextViewText(R.id.tv_printer_name, "$printerTitle • ${target.modeTag()}")
                        partial.setTextViewText(R.id.tv_conn_badge, "HTTP ${res.code}")
                        partial.setTextColor(R.id.tv_conn_badge, 0xFFFBBF24.toInt())
                        partial.setTextViewText(R.id.tv_updated_at, nowTime)
                        mgr.partiallyUpdateAppWidget(widgetId, partial)
                        return false
                    }

                    val status = JSONObject(res.body.string())
                        .optJSONObject("result")
                        ?.optJSONObject("status")

                    val activeExt = status?.optJSONObject("toolhead")?.optString("extruder", "extruder") ?: "extruder"
                    val bed = status?.optJSONObject("heater_bed")
                    val ps = status?.optJSONObject("print_stats")
                    val ds = status?.optJSONObject("display_status")
                    val vsd = status?.optJSONObject("virtual_sdcard")

                    val stateStr = ps?.optString("state", "standby") ?: "standby"
                    val errMsg = ps?.optString("message", "") ?: ""
                    val filename = (ps?.optString("filename", "") ?: "").substringAfterLast("/")
                    val dsProg = ds?.optDouble("progress", 0.0) ?: 0.0
                    val vsdProg = vsd?.optDouble("progress", 0.0) ?: 0.0
                    val progFraction = (if (dsProg > 0.0) dsProg else vsdProg).coerceIn(0.0, 1.0)
                    val pct = (progFraction * 100.0).toInt().coerceIn(0, 100)
                    val printDuration = ps?.optDouble("print_duration", 0.0) ?: 0.0

                    val etaText = if ((stateStr == "printing" || stateStr == "paused") && progFraction > 0.02 && printDuration > 10.0) {
                        val remSec = ((printDuration * (1.0 - progFraction)) / progFraction).toLong()
                        formatEtaShort(remSec)
                    } else {
                        ""
                    }

                    val toolsText = extruders.mapIndexed { idx, objName ->
                        val tObj = status?.optJSONObject(objName)
                        val cur = tObj?.optDouble("temperature", 0.0) ?: 0.0
                        val tgt = tObj?.optDouble("target", 0.0) ?: 0.0
                        val star = if (extruders.size > 1 && objName == activeExt) "★" else ""
                        String.format(Locale.US, "T%d%s: %.0f°/%.0f°", idx, star, cur, tgt)
                    }.joinToString("  •  ")

                    val bCur = bed?.optDouble("temperature", 0.0) ?: 0.0
                    val bTgt = bed?.optDouble("target", 0.0) ?: 0.0

                    val (statusLabel, statusColor) = when (stateStr) {
                        "printing" -> s.statePrinting to 0xFF60A5FA.toInt()
                        "paused" -> s.statePaused to 0xFFFBBF24.toInt()
                        "complete" -> s.stateComplete to 0xFF34D399.toInt()
                        "error" -> (if (errMsg.isNotBlank()) "${s.stateError}: $errMsg" else s.stateError) to 0xFFF87171.toInt()
                        "cancelled" -> s.stateCancelled to 0xFF94A3B8.toInt()
                        else -> s.stateReady to 0xFFCBD5E1.toInt()
                    }

                    views.setTextViewText(R.id.tv_conn_badge, "ONLINE")
                    views.setTextColor(R.id.tv_conn_badge, 0xFF34D399.toInt())
                    views.setTextViewText(R.id.tv_print_state, statusLabel)
                    views.setTextColor(R.id.tv_print_state, statusColor)
                    views.setTextViewText(R.id.tv_eta, etaText)
                    views.setViewVisibility(R.id.tv_eta, if (etaText.isNotBlank()) View.VISIBLE else View.GONE)
                    views.setTextViewText(R.id.tv_progress_pct, "$pct%")
                    views.setProgressBar(R.id.pb_print_progress, 100, pct, false)
                    views.setTextViewText(R.id.tv_filename, filename.ifBlank { "—" })
                    views.setTextViewText(R.id.tv_temps, toolsText)
                    views.setTextViewText(
                        R.id.tv_bed_temp,
                        String.format(Locale.US, "Bed: %.0f°/%.0f°", bCur, bTgt)
                    )
                    views.setTextViewText(R.id.tv_updated_at, nowTime)
                    mgr.updateAppWidget(widgetId, views)
                    stateStr == "printing" || stateStr == "paused"
                }
            } catch (_: Exception) {
                val partial = RemoteViews(context.packageName, R.layout.widget_printer_status)
                bindBaseClicks(context, partial, widgetId)
                partial.setTextViewText(R.id.tv_printer_name, "$printerTitle • ${target.modeTag()}")
                partial.setTextViewText(R.id.tv_conn_badge, "OFFLINE")
                partial.setTextColor(R.id.tv_conn_badge, 0xFFF87171.toInt())
                partial.setTextViewText(R.id.tv_updated_at, nowTime)
                mgr.partiallyUpdateAppWidget(widgetId, partial)
                false
            }
        }
    }
}

class PrinterCameraWidget : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        scheduleAutoRefresh(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        cancelAutoRefresh(context)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        scheduleAutoRefresh(context)
        WidgetHttp.io.execute {
            appWidgetIds.forEach { id -> updateCameraWidgetBlocking(context, appWidgetManager, id, showLoading = false) }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action == ACTION_REFRESH_CAM ||
            action == ACTION_AUTO_REFRESH_CAM ||
            action == AppWidgetManager.ACTION_APPWIDGET_UPDATE
        ) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS)
                ?.takeIf { it.isNotEmpty() }
                ?: mgr.getAppWidgetIds(ComponentName(context, PrinterCameraWidget::class.java))
            if (ids.isEmpty()) {
                cancelAutoRefresh(context)
                return
            }

            if (action == ACTION_AUTO_REFRESH_CAM && !isScreenInteractive(context)) {
                scheduleAutoRefresh(context)
                return
            }

            val isManual = action == ACTION_REFRESH_CAM
            val pendingResult = goAsync()
            WidgetHttp.io.execute {
                try {
                    ids.forEach { id -> updateCameraWidgetBlocking(context, mgr, id, showLoading = isManual) }
                } finally {
                    scheduleAutoRefresh(context)
                    pendingResult.finish()
                }
            }
        } else {
            super.onReceive(context, intent)
        }
    }

    companion object {
        const val ACTION_REFRESH_CAM = "cz.klipper.klippercontrol.ACTION_REFRESH_CAM"
        private const val ACTION_AUTO_REFRESH_CAM = "cz.klipper.klippercontrol.ACTION_AUTO_REFRESH_CAM"
        private const val AUTO_ALARM_REQ_CODE = 7102
        private const val AUTO_REFRESH_INTERVAL_MS = 60_000L

        fun requestAllUpdates(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, PrinterCameraWidget::class.java))
            if (ids.isNotEmpty()) {
                WidgetHttp.io.execute {
                    ids.forEach { id -> updateCameraWidgetBlocking(context, mgr, id, showLoading = false) }
                }
            }
        }

        private fun autoRefreshPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, PrinterCameraWidget::class.java).apply {
                action = ACTION_AUTO_REFRESH_CAM
            }
            return PendingIntent.getBroadcast(
                context,
                AUTO_ALARM_REQ_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun scheduleAutoRefresh(context: Context) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            am.set(
                AlarmManager.ELAPSED_REALTIME,
                SystemClock.elapsedRealtime() + AUTO_REFRESH_INTERVAL_MS,
                autoRefreshPendingIntent(context)
            )
        }

        private fun cancelAutoRefresh(context: Context) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            am.cancel(autoRefreshPendingIntent(context))
        }

        private fun bindBaseClicks(context: Context, views: RemoteViews, widgetId: Int) {
            val openAppIntent = PendingIntent.getActivity(
                context,
                widgetId + 2000,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_camera_root, openAppIntent)
            views.setOnClickPendingIntent(R.id.iv_cam_snapshot, openAppIntent)

            val refreshIntent = Intent(context, PrinterCameraWidget::class.java).apply {
                action = ACTION_REFRESH_CAM
            }
            val refreshPi = PendingIntent.getBroadcast(
                context,
                widgetId + 3000,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_refresh_cam, refreshPi)
        }

        private fun resolveSnapshotCandidate(
            rawUrl: String,
            camOrigin: String,
            target: ActivePrinterTarget
        ): String {
            var u = rawUrl.trim()
            if (u.isBlank()) return ""
            if (u.contains("action=stream")) {
                u = u.replace("action=stream", "action=snapshot")
            } else if (u.contains("/stream.mjpg", ignoreCase = true)) {
                u = u.substringBefore("?").replace("/stream.mjpg", "/snapshot.jpg", ignoreCase = true)
            }
            if (u.startsWith("/")) return "$camOrigin$u"
            if (target.isRemoteActive() && u.startsWith("http", true)) {
                val uri = runCatching { URI(u) }.getOrNull()
                if (uri != null && isWidgetLanHost(uri.host, target.host)) {
                    val path = uri.rawPath?.takeIf { it.isNotBlank() } ?: "/webcam/snapshot.jpg"
                    val query = uri.rawQuery?.let { "?$it" }.orEmpty()
                    return "$camOrigin$path$query"
                }
            }
            return u
        }

        private fun resolveWidgetStrings(context: Context): AppStrings {
            val prefs = context.getSharedPreferences("u1_prefs", Context.MODE_PRIVATE)
            val langCode = prefs.getString("lang", AppLanguage.AUTO.code) ?: AppLanguage.AUTO.code
            return resolveStringsWithPacks(langCode, AppLanguageStore.listPacks(context)).first
        }

        private fun updateCameraWidgetBlocking(
            context: Context,
            mgr: AppWidgetManager,
            widgetId: Int,
            showLoading: Boolean
        ) {
            val s = resolveWidgetStrings(context)
            val target = readActivePrinter(context)
            val printerTitle = target.name.ifBlank { "Klipper" }
            val baseUrl = target.effectiveBaseUrl()

            if (target.isSnapmakerCloud()) {
                val timeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
                val moonraker = PrinterSession.moonraker
                if (moonraker.isSnapmakerCloudConnected && moonraker.state.value.connected) {
                    val res = moonraker.fetchSnapmakerCloudSnapshotBytesBlocking()
                    val bmp = res.getOrNull()?.let { decodeScaledBitmap(it) }
                    if (bmp != null) {
                        val views = RemoteViews(context.packageName, R.layout.widget_printer_camera)
                        bindBaseClicks(context, views, widgetId)
                        views.setImageViewBitmap(R.id.iv_cam_snapshot, bmp)
                        views.setTextViewText(R.id.tv_cam_meta, "$printerTitle • SM • $timeStr")
                        mgr.updateAppWidget(widgetId, views)
                        return
                    }
                }
                val partial = RemoteViews(context.packageName, R.layout.widget_printer_camera)
                bindBaseClicks(context, partial, widgetId)
                partial.setTextViewText(R.id.tv_cam_meta, "$printerTitle • SM • ${s.snapmakerNoCamHint}")
                mgr.partiallyUpdateAppWidget(widgetId, partial)
                return
            }

            if (showLoading) {
                val partial = RemoteViews(context.packageName, R.layout.widget_printer_camera)
                bindBaseClicks(context, partial, widgetId)
                partial.setTextViewText(R.id.tv_cam_meta, "$printerTitle • ${target.modeTag()} • ${s.widgetRefreshing.lowercase()}")
                mgr.partiallyUpdateAppWidget(widgetId, partial)
            }

            if (baseUrl.isBlank()) {
                val partial = RemoteViews(context.packageName, R.layout.widget_printer_camera)
                bindBaseClicks(context, partial, widgetId)
                partial.setTextViewText(R.id.tv_cam_meta, "$printerTitle • ${target.modeTag()} • ${s.offline.lowercase()}")
                mgr.partiallyUpdateAppWidget(widgetId, partial)
                return
            }

            val cleanHost = target.cleanLanHost()
            val camOrigin = if (target.isRemoteActive()) baseUrl else "http://$cleanHost"

            var snapUrl: String? = null
            var camName = printerTitle
            try {
                val camReq = Request.Builder()
                    .url("$baseUrl/server/webcams/list")
                    .withRemoteAuth(target)
                    .get()
                    .build()

                WidgetHttp.client.newCall(camReq).execute().use { res ->
                    if (res.isSuccessful) {
                        val arr = JSONObject(res.body.string())
                            .optJSONObject("result")
                            ?.optJSONArray("webcams")
                        if (arr != null && arr.length() > 0) {
                            for (i in 0 until arr.length()) {
                                val c = arr.optJSONObject(i) ?: continue
                                val name = c.optString("name", "")
                                val service = c.optString("service", "")
                                val rawSnap = c.optString("snapshot_url", "")
                                val rawStream = c.optString("stream_url", "")
                                val info = WebcamInfo(name, rawStream, service, rawSnap)
                                if (info.isRemoteScreen) continue

                                val chosen = when {
                                    rawSnap.isNotBlank() -> rawSnap
                                    info.detectedProtocol in listOf(WebcamProtocol.MJPEG, WebcamProtocol.ADAPTIVE_MJPEG, WebcamProtocol.SNAPSHOT) -> rawStream
                                    else -> ""
                                }
                                if (chosen.isNotBlank()) {
                                    snapUrl = resolveSnapshotCandidate(chosen, camOrigin, target)
                                    if (name.isNotBlank()) camName = "$printerTitle ($name)"
                                    break
                                }
                            }
                        }
                    }
                }
            } catch (_: Exception) { }

            if (snapUrl.isNullOrBlank() && !target.isRemoteActive() && target.fallbackCamUrl.isNotBlank()) {
                snapUrl = resolveSnapshotCandidate(target.fallbackCamUrl, camOrigin, target)
            }
            if (snapUrl.isNullOrBlank()) {
                snapUrl = if (target.isRemoteActive()) {
                    "$baseUrl/webcam/snapshot.jpg"
                } else {
                    "http://$cleanHost/webcam/?action=snapshot"
                }
            }

            val timeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            try {
                val sep = if (snapUrl.contains("?")) "&" else "?"
                val cacheBustUrl = "$snapUrl${sep}_t=${System.currentTimeMillis()}"
                val imgReq = Request.Builder()
                    .url(cacheBustUrl)
                    .withRemoteAuth(target)
                    .get()
                    .build()

                WidgetHttp.client.newCall(imgReq).execute().use { imgRes ->
                    var bytes: ByteArray? = if (imgRes.isSuccessful) imgRes.body.bytes() else null
                    if (bytes == null && (imgRes.code == 404 || imgRes.code == 502)) {
                        val altUrl = when {
                            cacheBustUrl.contains("/?action=snapshot", ignoreCase = true) ->
                                cacheBustUrl.replace("/?action=snapshot", "/snapshot.jpg", ignoreCase = true)
                            cacheBustUrl.contains("/snapshot.jpg", ignoreCase = true) ->
                                cacheBustUrl.replace("/snapshot.jpg", "/?action=snapshot", ignoreCase = true)
                            else -> ""
                        }
                        if (altUrl.isNotBlank()) {
                            val altReq = Request.Builder().url(altUrl).withRemoteAuth(target).get().build()
                            WidgetHttp.client.newCall(altReq).execute().use { altRes ->
                                if (altRes.isSuccessful) bytes = altRes.body.bytes()
                            }
                        }
                    }
                    val bmp = bytes?.let { decodeScaledBitmap(it) }
                    if (bmp != null) {
                        val views = RemoteViews(context.packageName, R.layout.widget_printer_camera)
                        bindBaseClicks(context, views, widgetId)
                        views.setImageViewBitmap(R.id.iv_cam_snapshot, bmp)
                        views.setTextViewText(R.id.tv_cam_meta, "$camName • ${target.modeTag()} • $timeStr")
                        mgr.updateAppWidget(widgetId, views)
                    } else {
                        val partial = RemoteViews(context.packageName, R.layout.widget_printer_camera)
                        bindBaseClicks(context, partial, widgetId)
                        partial.setTextViewText(R.id.tv_cam_meta, "$camName • ${target.modeTag()} • ${s.widgetNoSnapshot} ($timeStr)")
                        mgr.partiallyUpdateAppWidget(widgetId, partial)
                    }
                }
            } catch (_: Exception) {
                val partial = RemoteViews(context.packageName, R.layout.widget_printer_camera)
                bindBaseClicks(context, partial, widgetId)
                partial.setTextViewText(R.id.tv_cam_meta, "$camName • ${target.modeTag()} • ${s.widgetError} ($timeStr)")
                mgr.partiallyUpdateAppWidget(widgetId, partial)
            }
        }
    }
}
