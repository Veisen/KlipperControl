package cz.klipper.klippercontrol

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

data class EnergySettings(
    val pricePerKwh: Double = 6.0,
    val estimatedAvgWatts: Double = 150.0,
    val currency: String = "Kč",
    val maxWattsAlert: Double = 0.0
)

data class MeasuredPrintEnergy(
    val profileId: String,
    val filename: String,
    val endTimeSec: Long,
    val kwh: Double,
    val durationSec: Long = 0L
)

object PrintEnergyTracker {
    private const val PREFS = "u1_prefs"
    private const val KEY_PRICE = "energy_price_kwh"
    private const val KEY_AVG_W = "energy_avg_watts"
    private const val KEY_CURRENCY = "energy_currency"
    private const val KEY_RECORDS = "energy_measured_records"
    private const val KEY_MAX_W_ALERT = "energy_max_watts_alert"

    fun loadSettings(context: Context): EnergySettings {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val savedLang = p.getString("lang", "auto") ?: "auto"
        val effectiveLang = if (savedLang == "auto") {
            java.util.Locale.getDefault().language.lowercase()
        } else {
            savedLang.lowercase()
        }
        val (defCurrency, defPrice) = when (effectiveLang) {
            "cs" -> "Kč" to 6.0f
            "pl" -> "zł" to 1.10f
            "de", "fr", "es", "sk" -> "€" to 0.30f
            "zh" -> "¥" to 0.60f
            else -> "$" to 0.16f
        }
        return EnergySettings(
            pricePerKwh = p.getFloat(KEY_PRICE, defPrice).toDouble(),
            estimatedAvgWatts = p.getFloat(KEY_AVG_W, 150.0f).toDouble(),
            currency = p.getString(KEY_CURRENCY, defCurrency) ?: defCurrency,
            maxWattsAlert = p.getFloat(KEY_MAX_W_ALERT, 0f).toDouble()
        )
    }

    fun saveSettings(context: Context, settings: EnergySettings) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putFloat(KEY_PRICE, settings.pricePerKwh.toFloat().coerceAtLeast(0f))
            putFloat(KEY_AVG_W, settings.estimatedAvgWatts.toFloat().coerceAtLeast(1f))
            putString(KEY_CURRENCY, settings.currency.trim().ifBlank { "Kč" })
            putFloat(KEY_MAX_W_ALERT, settings.maxWattsAlert.toFloat().coerceAtLeast(0f))
        }
    }

    fun onPrintStateUpdate(
        context: Context,
        profileId: String,
        printState: String,
        filename: String,
        powerState: PowerState
    ) {
        if (profileId.isBlank() || !powerState.online || powerState.totalKwh <= 0.0) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val activeKey = "energy_active_$profileId"
        val activeRaw = prefs.getString(activeKey, null)

        if (printState == "printing" && filename.isNotBlank()) {
            val currentActive = activeRaw?.let { runCatching { JSONObject(it) }.getOrNull() }
            if (currentActive == null || currentActive.optString("filename") != filename) {
                val obj = JSONObject().apply {
                    put("filename", filename)
                    put("startKwh", powerState.totalKwh)
                    put("startTimeSec", System.currentTimeMillis() / 1000L)
                }
                prefs.edit { putString(activeKey, obj.toString()) }
            }
        } else if (printState in listOf("complete", "cancelled", "error") && activeRaw != null) {
            val currentActive = runCatching { JSONObject(activeRaw) }.getOrNull()
            prefs.edit { remove(activeKey) }
            if (currentActive != null) {
                val startKwh = currentActive.optDouble("startKwh", -1.0)
                val startTimeSec = currentActive.optLong("startTimeSec", 0L)
                val trackedFile = currentActive.optString("filename", filename)
                val nowSec = System.currentTimeMillis() / 1000L
                val durationSec = if (startTimeSec > 0L) (nowSec - startTimeSec).coerceAtLeast(0L) else 0L

                if (startKwh >= 0.0 && trackedFile.isNotBlank()) {
                    val deltaKwh = (powerState.totalKwh - startKwh).coerceAtLeast(0.0)
                    if (deltaKwh > 0.0001) {
                        saveRecord(
                            context,
                            MeasuredPrintEnergy(
                                profileId = profileId,
                                filename = trackedFile,
                                endTimeSec = nowSec,
                                kwh = deltaKwh,
                                durationSec = durationSec
                            )
                        )
                    }
                }
            }
        }
    }

    fun loadRecords(context: Context): List<MeasuredPrintEnergy> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_RECORDS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        MeasuredPrintEnergy(
                            profileId = o.optString("profileId", ""),
                            filename = o.optString("filename", ""),
                            endTimeSec = o.optLong("endTimeSec", 0L),
                            kwh = o.optDouble("kwh", 0.0),
                            durationSec = o.optLong("durationSec", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveRecord(context: Context, record: MeasuredPrintEnergy) {
        replaceRecords(context, (loadRecords(context) + record).takeLast(200))
    }

    fun replaceRecords(context: Context, records: List<MeasuredPrintEnergy>) {
        val limited = records.takeLast(200)
        val arr = JSONArray()
        limited.forEach { r ->
            arr.put(JSONObject().apply {
                put("profileId", r.profileId)
                put("filename", r.filename)
                put("endTimeSec", r.endTimeSec)
                put("kwh", r.kwh)
                put("durationSec", r.durationSec)
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString(KEY_RECORDS, arr.toString())
        }
    }

    /** Spočítá průměrný příkon (W) z reálných měření Shelly pro danou tiskárnu. */
    fun calculateAutoAvgWatts(
        profileId: String,
        records: List<MeasuredPrintEnergy>
    ): Double? {
        val valid = records.filter { rec ->
            (profileId.isBlank() || rec.profileId == profileId) &&
                    rec.durationSec >= 120L &&
                    rec.kwh > 0.001
        }
        if (valid.isEmpty()) return null
        val totalKwh = valid.sumOf { it.kwh }
        val totalHours = valid.sumOf { it.durationSec } / 3600.0
        if (totalHours <= 0.0) return null
        return (totalKwh * 1000.0) / totalHours
    }

    /** Vrací (spotřeba v kWh, true = změřeno ze Shelly / false = odhad z času a W). */
    fun resolveEnergyKwh(
        profileId: String,
        job: PrintHistoryItem,
        records: List<MeasuredPrintEnergy>,
        settings: EnergySettings
    ): Pair<Double, Boolean> {
        val matched = records.firstOrNull { rec ->
            (profileId.isBlank() || rec.profileId == profileId) &&
                    rec.filename == job.filename &&
                    job.endTimeSec > 0 &&
                    abs(rec.endTimeSec - job.endTimeSec) <= 900
        }
        if (matched != null) return matched.kwh to true
        val effectiveWatts = calculateAutoAvgWatts(profileId, records) ?: settings.estimatedAvgWatts
        val estKwh = (job.printDurationSec / 3600.0) * (effectiveWatts / 1000.0)
        return estKwh to false
    }
    fun calculateCurrentMonthKwh(
        profileId: String,
        jobs: List<PrintHistoryItem>,
        records: List<MeasuredPrintEnergy>,
        settings: EnergySettings
    ): Double {
        val cal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.DAY_OF_MONTH, 1)
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val monthStartSec = cal.timeInMillis / 1000L
        return jobs
            .filter { it.startTimeSec >= monthStartSec }
            .sumOf { job -> resolveEnergyKwh(profileId, job, records, settings).first }
    }
}