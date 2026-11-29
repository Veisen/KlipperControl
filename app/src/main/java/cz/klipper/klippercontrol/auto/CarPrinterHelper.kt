package cz.klipper.klippercontrol.auto

import android.content.Context
import cz.klipper.klippercontrol.PrinterCameraWidget
import cz.klipper.klippercontrol.PrinterProfile
import cz.klipper.klippercontrol.PrinterSession
import cz.klipper.klippercontrol.PrinterState
import cz.klipper.klippercontrol.PrinterStatusWidget
import cz.klipper.klippercontrol.loadMqttConfig
import cz.klipper.klippercontrol.loadProfiles
import cz.klipper.klippercontrol.saveProfiles
import cz.klipper.klippercontrol.wear.PhoneWearSyncManager
import java.util.Locale
import kotlin.math.roundToInt

object CarPrinterHelper {

    fun ensureSessionInitialized(context: Context): PrinterProfile {
        val prefs = context.getSharedPreferences("u1_prefs", Context.MODE_PRIVATE)
        val profiles = loadProfiles(context)
        val activeId = prefs.getString("active_profile_id", null)
        val active = profiles.firstOrNull { it.id == activeId } ?: profiles.first()
        val mqtt = loadMqttConfig(context)
        PrinterSession.applyProfile(active, mqtt)
        return active
    }

    fun switchProfile(context: Context, profileId: String): PrinterProfile? {
        val profiles = loadProfiles(context)
        val target = profiles.firstOrNull { it.id == profileId } ?: return null
        val mqtt = loadMqttConfig(context)
        saveProfiles(context, profiles, target.id)
        PrinterSession.applyProfile(target, mqtt)
        PrinterStatusWidget.requestAllUpdates(context)
        PrinterCameraWidget.requestAllUpdates(context)
        PhoneWearSyncManager.syncConfig(context)
        return target
    }

    fun cycleNextProfile(context: Context): PrinterProfile? {
        val profiles = loadProfiles(context)
        if (profiles.size <= 1) return profiles.firstOrNull()
        val prefs = context.getSharedPreferences("u1_prefs", Context.MODE_PRIVATE)
        val currentId = PrinterSession.currentProfileId.ifBlank {
            prefs.getString("active_profile_id", null).orEmpty()
        }
        val idx = profiles.indexOfFirst { it.id == currentId }
        val next = profiles[(idx + 1).coerceAtLeast(0) % profiles.size]
        return switchProfile(context, next.id)
    }

    fun formatDuration(seconds: Double): String {
        val total = seconds.roundToInt().coerceAtLeast(0)
        val h = total / 3600
        val m = (total % 3600) / 60
        return when {
            h > 0 -> "${h}h ${m}m"
            m > 0 -> "${m} min"
            else -> "${total}s"
        }
    }

    fun computeRemainingSeconds(st: PrinterState): Double? {
        if (st.printState != "printing" && st.printState != "paused") return null
        if (st.estimatedTimeSec > 0.0) {
            return (st.estimatedTimeSec - st.printDurationSec).coerceAtLeast(0.0)
        }
        if (st.progress > 0.02f && st.printDurationSec > 10.0) {
            val totalEst = st.printDurationSec / st.progress.toDouble()
            return (totalEst - st.printDurationSec).coerceAtLeast(0.0)
        }
        return null
    }

    fun localizedStateLabel(st: PrinterState): String {
        if (!st.connected) return "Odpojeno"
        return when (st.printState) {
            "printing" -> "Tiskne"
            "paused" -> "Pozastaveno"
            "complete" -> "Dokončeno"
            "cancelled" -> "Zrušeno"
            "error" -> "Chyba tisku"
            "standby" -> "Připraveno"
            else -> st.printState
        }
    }

    fun formatTempsSummary(st: PrinterState): String {
        val activeTool = st.toolheads.firstOrNull { it.objectName == st.activeExtruder }
            ?: st.toolheads.firstOrNull()
        val nozzlePart = if (st.toolheads.size > 1) {
            st.toolheads.joinToString(" ") { t ->
                String.format(Locale.US, "%s %.0f/%.0f°", t.label, t.temp, t.target)
            }
        } else if (activeTool != null) {
            String.format(Locale.US, "Tryska %.0f/%.0f°C", activeTool.temp, activeTool.target)
        } else {
            "Tryska —"
        }
        val bedPart = String.format(Locale.US, "Bed %.0f/%.0f°C", st.bedTemp, st.bedTarget)
        val chamber = st.sensors.firstOrNull()?.let { s ->
            String.format(Locale.US, " • %s %.0f°C", s.label, s.temp)
        }.orEmpty()
        return "$nozzlePart • $bedPart$chamber"
    }
}
