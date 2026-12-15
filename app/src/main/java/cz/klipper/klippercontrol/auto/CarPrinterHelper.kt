package cz.klipper.klippercontrol.auto

import android.content.Context
import androidx.car.app.CarContext
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.ItemList
import androidx.car.app.model.Row
import androidx.core.content.edit
import cz.klipper.klippercontrol.FilamentPalette
import cz.klipper.klippercontrol.FilamentSlotInfo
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

    fun activeProfile(context: Context): PrinterProfile? {
        val prefs = context.getSharedPreferences("u1_prefs", Context.MODE_PRIVATE)
        val profiles = loadProfiles(context)
        val activeId = PrinterSession.currentProfileId.ifBlank {
            prefs.getString("active_profile_id", null).orEmpty()
        }
        return profiles.firstOrNull { it.id == activeId } ?: profiles.firstOrNull()
    }

    fun ensureSessionInitialized(context: Context): PrinterProfile? {
        val active = activeProfile(context)
        val mqtt = loadMqttConfig(context)
        PrinterSession.applyProfile(active, mqtt, context)
        return active
    }

    fun switchProfile(context: Context, profileId: String): PrinterProfile? {
        val profiles = loadProfiles(context)
        val target = profiles.firstOrNull { it.id == profileId } ?: return null
        val mqtt = loadMqttConfig(context)
        saveProfiles(context, profiles, target.id)
        PrinterSession.applyProfile(target, mqtt, context)
        PrinterStatusWidget.requestAllUpdates(context)
        PrinterCameraWidget.requestAllUpdates(context)
        PhoneWearSyncManager.syncConfig(context)
        return target
    }

    fun toggleRemoteMode(context: Context, profileId: String): PrinterProfile? {
        val profiles = loadProfiles(context)
        val current = profiles.firstOrNull { it.id == profileId } ?: return null
        val modes = current.availableModes()
        if (modes.size <= 1) return current
        val idx = modes.indexOf(current.connectionMode).let { if (it < 0) 0 else it }
        val nextMode = modes[(idx + 1) % modes.size]
        val updated = current.withConnectionMode(nextMode)
        val nextList = profiles.map { if (it.id == updated.id) updated else it }
        val mqtt = loadMqttConfig(context)
        saveProfiles(context, nextList, updated.id)
        PrinterSession.applyProfile(updated, mqtt, context)
        PrinterStatusWidget.requestAllUpdates(context)
        PrinterCameraWidget.requestAllUpdates(context)
        PhoneWearSyncManager.syncConfig(context)
        return updated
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

    fun loadLocalFilamentSlots(context: Context): List<FilamentSlotInfo> {
        val prefs = context.getSharedPreferences("u1_filaments", Context.MODE_PRIVATE)
        return List(4) { i ->
            FilamentSlotInfo(
                material = prefs.getString("mat_$i", "PLA") ?: "PLA",
                colorHex = prefs.getLong("col_$i", FilamentPalette[i % FilamentPalette.size]),
                temp = prefs.getInt("tmp_$i", 210)
            )
        }
    }

    fun saveLocalFilamentSlot(context: Context, index: Int, info: FilamentSlotInfo) {
        val idx = index.coerceIn(0, 3)
        context.getSharedPreferences("u1_filaments", Context.MODE_PRIVATE).edit {
            putString("mat_$idx", info.material)
            putLong("col_$idx", info.colorHex)
            putInt("tmp_$idx", info.temp)
        }
    }

    fun getListContentLimit(carContext: CarContext): Int {
        return runCatching {
            val cm = carContext.getCarService(ConstraintManager::class.java)
            cm.getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST).coerceIn(4, 50)
        }.getOrDefault(6)
    }

    /**
     * Bezpečné stránkování položek pro Car App Host (respektuje limit 6 položek za jízdy).
     */
    fun buildPagedList(
        carContext: CarContext,
        rows: List<Row>,
        page: Int,
        emptyMessage: String,
        onChangePage: (Int) -> Unit
    ): ItemList {
        val builder = ItemList.Builder()
        if (rows.isEmpty()) {
            builder.setNoItemsMessage(emptyMessage)
            return builder.build()
        }

        val maxItems = getListContentLimit(carContext)
        if (rows.size <= maxItems) {
            rows.forEach { builder.addItem(it) }
            return builder.build()
        }

        // Rezervujeme místo pro ovládací řádky stránkování
        val safePage = page.coerceAtLeast(0)

        // Přepočet podle pozice
        var offset = 0
        var p = 0
        while (p < safePage) {
            val hadPrev = p > 0
            val cap = (maxItems - (if (hadPrev) 2 else 1)).coerceAtLeast(1)
            if (offset + cap >= rows.size) break
            offset += cap
            p++
        }

        val hasPrev = offset > 0
        val avail = (maxItems - if (hasPrev) 1 else 0).coerceAtLeast(1)
        val remaining = rows.size - offset
        val hasNext = remaining > avail
        val takeCount = if (hasNext) (avail - 1).coerceAtLeast(1) else remaining

        if (hasPrev) {
            builder.addItem(
                Row.Builder()
                    .setTitle("← Předchozí")
                    .setOnClickListener { onChangePage((p - 1).coerceAtLeast(0)) }
                    .build()
            )
        }

        rows.subList(offset, (offset + takeCount).coerceAtMost(rows.size)).forEach {
            builder.addItem(it)
        }

        if (hasNext) {
            val nextStart = offset + takeCount + 1
            builder.addItem(
                Row.Builder()
                    .setTitle("Další → ($nextStart–${rows.size})")
                    .setOnClickListener { onChangePage(p + 1) }
                    .build()
            )
        }

        return builder.build()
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
