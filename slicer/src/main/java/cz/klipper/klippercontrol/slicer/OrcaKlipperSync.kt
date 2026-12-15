package cz.klipper.klippercontrol.slicer

import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import org.orcaport.mobile.AppState
import org.orcaport.mobile.engine.jobj
import java.util.Locale
import kotlin.math.roundToInt

enum class FilamentSyncSource {
    AUTO,
    ACE,
    HEADS
}

data class KlipperSyncReport(
    val hostSynced: Boolean = false,
    val filamentsSynced: Int = 0,
    val message: String = ""
)

internal data class TargetFilamentSlot(
    val label: String,
    val material: String,
    val subType: String,
    val brand: String,
    val colorHex: String?
)

object OrcaKlipperSync {

    fun syncAllAsync(
        state: AppState,
        snapshot: KlipperPrinterSnapshot,
        includeHost: Boolean = true,
        includeFilaments: Boolean = true,
        showToast: Boolean = true,
        filamentSource: FilamentSyncSource = FilamentSyncSource.AUTO
    ) {
        if (!state.ready || OrcaKlipperBridge.syncBusy) return
        state.scope.launch {
            OrcaKlipperBridge.syncBusy = true
            val str = OrcaKlipperBridge.strings
            try {
                val report = syncAllSuspend(state, snapshot, includeHost, includeFilaments, filamentSource)
                OrcaKlipperBridge.lastSyncSummary = report.message
                if (showToast && report.message.isNotBlank()) {
                    state.toast = report.message
                }
            } catch (e: Exception) {
                val err = str.syncErrorFmt.replace("%s", e.message ?: str.unknownError)
                OrcaKlipperBridge.lastSyncSummary = err
                if (showToast) state.toast = err
            } finally {
                OrcaKlipperBridge.syncBusy = false
            }
        }
    }

    suspend fun syncAllSuspend(
        state: AppState,
        snapshot: KlipperPrinterSnapshot,
        includeHost: Boolean = true,
        includeFilaments: Boolean = true,
        filamentSource: FilamentSyncSource = FilamentSyncSource.AUTO
    ): KlipperSyncReport {
        val str = OrcaKlipperBridge.strings
        var hostOk = false
        var hostNote = ""
        if (includeHost && snapshot.moonrakerUrl.isNotBlank()) {
            val res = syncPrinterHostSuspend(state, snapshot)
            hostOk = res.first
            hostNote = res.second
        }
        var syncedCount = 0
        var filNote = ""
        if (includeFilaments) {
            val res = syncFilamentsSuspend(state, snapshot, autoEnableSemm = true, filamentSource = filamentSource)
            syncedCount = res.first
            filNote = res.second
        }
        val parts = buildList {
            if (hostNote.isNotBlank()) add(hostNote)
            if (filNote.isNotBlank()) add(filNote)
        }
        return KlipperSyncReport(
            hostSynced = hostOk,
            filamentsSynced = syncedCount,
            message = parts.joinToString(" • ").ifBlank { str.syncedWithFmt.replace("%s", snapshot.name) }
        )
    }

    suspend fun syncPrinterHostSuspend(
        state: AppState,
        snapshot: KlipperPrinterSnapshot
    ): Pair<Boolean, String> {
        val str = OrcaKlipperBridge.strings
        if (snapshot.moonrakerUrl.isBlank()) {
            return false to str.noHostConfigured
        }
        var dialogOpen = false
        try {
            var dialog = state.engine.obj("printhost.dialog")
            dialogOpen = true

            dialog = applySnapshotToHostDialog(state, dialog, snapshot)
            val buttons = dialog.optJSONObject("buttons") ?: JSONObject()
            val okEnabled = buttons.optJSONObject("ok")?.optBoolean("enabled", true) ?: true
            val validMsg = dialog.optString("valid").trim()

            if (!okEnabled) {
                runCatching { state.engine.call("printhost.close") }
                dialogOpen = false
                return false to (validMsg.ifBlank { str.hostCannotSave })
            }

            val updatedPresets = state.engine.obj("printhost.ok")
            dialogOpen = false
            state.presets = updatedPresets
            runCatching {
                state.device = state.engine.obj("device.state")
            }
            OrcaKlipperBridge.lastSyncedHostKey = snapshot.hostSyncKey
            state.redraw()
            return true to str.hostSavedFmt.replace("%s", snapshot.name)
        } catch (e: Exception) {
            if (dialogOpen) {
                runCatching { state.engine.call("printhost.close") }
            }
            return false to str.hostSyncFailedFmt.replace("%s", e.message ?: str.unknownError)
        }
    }

    /**
     * Použije se jak pro automatický sync, tak pro tlačítko "Vyplnit z KlipperControlu" v otevřeném PrinterHostDialogu.
     */
    suspend fun fillOpenPrinterHostDialog(
        state: AppState,
        currentDialog: JSONObject,
        snapshot: KlipperPrinterSnapshot
    ): JSONObject {
        return applySnapshotToHostDialog(state, currentDialog, snapshot)
    }

    private suspend fun applySnapshotToHostDialog(
        state: AppState,
        initialDialog: JSONObject,
        snapshot: KlipperPrinterSnapshot
    ): JSONObject {
        var d = initialDialog

        // 1. Vybrat host_type = Moonraker (fallback OctoPrint)
        val fields0 = d.optJSONArray("fields") ?: JSONArray()
        val hostTypeField = (0 until fields0.length())
            .map { fields0.getJSONObject(it) }
            .firstOrNull { it.optString("key") == "host_type" }
        if (hostTypeField != null) {
            val opts = hostTypeField.optJSONArray("options") ?: JSONArray()
            val optionStrings = List(opts.length()) { opts.optString(it) }
            val targetIdx = optionStrings.indexOfFirst { it.contains("moonraker", ignoreCase = true) }
                .takeIf { it >= 0 }
                ?: optionStrings.indexOfFirst { it.contains("klipper", ignoreCase = true) }.takeIf { it >= 0 }
                ?: optionStrings.indexOfFirst { it.contains("octoprint", ignoreCase = true) }
            if (targetIdx >= 0 && hostTypeField.optInt("value", -1) != targetIdx) {
                d = state.engine.obj("printhost.set", jobj("key" to "host_type", "value" to targetIdx))
            }
        }

        // 2. Název Physical Printer (pokud je prázdný nebo výchozí nebo se liší)
        val safeName = snapshot.name.trim()
            .replace(Regex("""[<>:"/\\|?*]"""), "_")
            .ifBlank { "Klipper" }
        val currentName = d.optString("name").trim()
        if (currentName.isBlank() || currentName == "Klipper" || currentName != safeName) {
            d = state.engine.obj("printhost.set", jobj("key" to "name", "value" to safeName))
        }

        // 3. Nastavit URL hostu, port, webUI a API klíč
        suspend fun setFieldIfShown(key: String, value: String) {
            val arr = d.optJSONArray("fields") ?: return
            val f = (0 until arr.length()).map { arr.getJSONObject(it) }
                .firstOrNull { it.optString("key") == key } ?: return
            if (!f.optBoolean("shown", true) || !f.optBoolean("enabled", true)) return
            if (f.optString("value") == value) return
            d = state.engine.obj("printhost.set", jobj("key" to key, "value" to value))
        }

        val hostValue = snapshot.moonrakerUrl.trim()
        setFieldIfShown("print_host", hostValue)
        setFieldIfShown("printhost_port", "")
        val webUrl = snapshot.webUiUrl.ifBlank { hostValue }.trim()
        setFieldIfShown("print_host_webui", webUrl)
        if (snapshot.apiKey.isNotBlank()) {
            setFieldIfShown("printhost_apikey", snapshot.apiKey.trim())
        }
        return d
    }

    suspend fun syncFilamentsSuspend(
        state: AppState,
        snapshot: KlipperPrinterSnapshot,
        autoEnableSemm: Boolean = true,
        filamentSource: FilamentSyncSource = FilamentSyncSource.AUTO
    ): Pair<Int, String> {
        val str = OrcaKlipperBridge.strings
        val rawTargets = buildTargetFilamentList(snapshot, filamentSource)
        if (rawTargets.isEmpty()) {
            return 0 to str.noAceOrFilaments
        }

        var presets = state.engine.obj("presets.state")
        var area = presets.optJSONObject("filament_area") ?: JSONObject()
        var semm = area.optBoolean("semm", false)
        var currentCount = (presets.optJSONArray("filaments")?.length() ?: 1).coerceAtLeast(1)

        // Pokud máme víc slotů (např. ACE / Multi-ACE + hlavy) než má aktuálně tiskárna bez SEMM, zkusíme zapnout SEMM
        if (rawTargets.size > currentCount && !semm && autoEnableSemm) {
            runCatching {
                val cfg = state.engine.obj("config.get", jobj("type" to "printer"))
                val values = cfg.optJSONObject("values") ?: JSONObject()
                if (values.has("single_extruder_multi_material")) {
                    state.engine.obj(
                        "config.set",
                        jobj("type" to "printer", "key" to "single_extruder_multi_material", "value" to "1")
                    )
                    presets = state.engine.obj("presets.state")
                    area = presets.optJSONObject("filament_area") ?: JSONObject()
                    semm = area.optBoolean("semm", false)
                    currentCount = (presets.optJSONArray("filaments")?.length() ?: 1).coerceAtLeast(1)
                }
            }
        }

        val hasAceData = snapshot.aceSlots.any { hasRealAceData(it) }
        val useAce = when (filamentSource) {
            FilamentSyncSource.ACE -> snapshot.aceSlots.isNotEmpty()
            FilamentSyncSource.HEADS -> false
            FilamentSyncSource.AUTO -> hasAceData
        }
        val aceSlotCount = if (useAce) snapshot.aceSlots.size else 0
        val effectiveTargets: List<TargetFilamentSlot> = if (semm || currentCount > 1) {
            val wantedCount = rawTargets.size.coerceIn(1, 16)
            var guard = 0
            while (currentCount < wantedCount && semm && !area.optBoolean("at_limit", false) && guard++ < 16) {
                val r = state.engine.obj("filaments.add")
                r.optJSONObject("presets")?.let { presets = it }
                r.optJSONObject("project")?.let { state.project = it }
                area = presets.optJSONObject("filament_area") ?: JSONObject()
                val nextCount = presets.optJSONArray("filaments")?.length() ?: currentCount
                if (nextCount <= currentCount) break
                currentCount = nextCount
            }
            while (currentCount > wantedCount && semm && currentCount > 1 && guard++ < 32) {
                val r = state.engine.obj("filaments.delete")
                r.optJSONObject("presets")?.let { presets = it }
                r.optJSONObject("project")?.let { state.project = it }
                area = presets.optJSONObject("filament_area") ?: JSONObject()
                val nextCount = presets.optJSONArray("filaments")?.length() ?: currentCount
                if (nextCount >= currentCount) break
                currentCount = nextCount
            }
            rawTargets.take(currentCount)
        } else {
            // Single-filament tiskárna: vybereme aktivní ACE slot (jen pokud používáme ACE) nebo aktivní hlavu
            val activeSlot = if (useAce) {
                snapshot.activeAceGlobalSlot?.let { idx ->
                    snapshot.aceSlots.firstOrNull { it.globalIndex == idx && hasRealAceData(it) }
                } ?: snapshot.aceSlots.firstOrNull { hasRealAceData(it) }
            } else null
            val single = activeSlot?.let {
                TargetFilamentSlot(
                    label = "${it.unitLabel} #${it.slotIndex + 1}",
                    material = it.material.ifBlank { "PLA" },
                    subType = it.subType,
                    brand = it.brand,
                    colorHex = it.colorHex
                )
            } ?: run {
                val activeHead = snapshot.toolheads.firstOrNull { it.index == snapshot.activeExtruderIndex }
                    ?: snapshot.toolheads.firstOrNull { it.material.isNotBlank() || it.loaded }
                if (activeHead != null) {
                    TargetFilamentSlot(
                        label = activeHead.label,
                        material = activeHead.material.ifBlank { "PLA" },
                        subType = activeHead.subType,
                        brand = activeHead.vendor,
                        colorHex = activeHead.colorHex
                    )
                } else {
                    rawTargets.first()
                }
            }
            listOf(single)
        }

        // Načíst dostupné filament presety (kompatibilní + záložní seznam všech presetů, aby např. PETG/TPU nechyběly u vendor profilů)
        val compatArr = runCatching {
            state.engine.call("presets.list", jobj("type" to "filament", "all" to false)) as? JSONArray
        }.getOrNull() ?: JSONArray()
        val allArr = runCatching {
            state.engine.call("presets.list", jobj("type" to "filament", "all" to true)) as? JSONArray
        }.getOrNull() ?: JSONArray()
        val mergedByName = LinkedHashMap<String, JSONObject>()
        for (i in 0 until allArr.length()) {
            val it = allArr.optJSONObject(i) ?: continue
            val n = it.optString("name")
            if (n.isNotBlank()) mergedByName[n] = it
        }
        for (i in 0 until compatArr.length()) {
            val it = compatArr.optJSONObject(i) ?: continue
            val n = it.optString("name")
            if (n.isNotBlank()) mergedByName[n] = it
        }
        val presetItems = mergedByName.values.toList()

        var applied = 0
        for ((slotIdx, target) in effectiveTargets.withIndex()) {
            val bestName = findBestFilamentPreset(presetItems, target.material, target.subType, target.brand)
            if (bestName != null) {
                runCatching {
                    presets = state.engine.obj(
                        "presets.select",
                        jobj("type" to "filament", "name" to bestName, "slot" to slotIdx)
                    )
                }
            }
            val hex = target.colorHex
            if (!hex.isNullOrBlank()) {
                runCatching {
                    presets = state.engine.obj(
                        "presets.filament_color",
                        jobj("slot" to slotIdx, "color" to hex)
                    )
                }
            }
            applied++
        }

        state.presets = state.engine.obj("presets.state")
        OrcaKlipperBridge.lastAutoFilamentKey = buildFilamentSignature(snapshot)
        OrcaKlipperBridge.lastAutoSyncedHadAce = useAce && hasAceData
        OrcaKlipperBridge.lastAutoSyncedHadExternalHeads = useAce && externalHeadsForSnapshot(snapshot).isNotEmpty()
        state.redraw()

        val msg = if (useAce && effectiveTargets.size == 1 && snapshot.aceSlots.size > 1) {
            str.aceActiveSyncedFmt.replace("%s", effectiveTargets.first().material)
        } else if (useAce) {
            val extraCount = (applied - aceSlotCount).coerceAtLeast(0)
            if (extraCount > 0) {
                "${str.aceSlotsSyncedFmt.replace("%d", (applied - extraCount).toString())} + ${str.extrudersSyncedFmt.replace("%d", extraCount.toString())}"
            } else {
                str.aceSlotsSyncedFmt.replace("%d", applied.toString())
            }
        } else {
            str.extrudersSyncedFmt.replace("%d", applied.toString())
        }
        return applied to msg
    }

    suspend fun applyKlipperBedSizeToPrinter(
        state: AppState,
        snapshot: KlipperPrinterSnapshot
    ): Pair<Boolean, String> {
        val str = OrcaKlipperBridge.strings
        return try {
            val minX = snapshot.bedMinX.roundToInt()
            val minY = snapshot.bedMinY.roundToInt()
            val maxX = snapshot.bedMaxX.roundToInt()
            val maxY = snapshot.bedMaxY.roundToInt()
            val maxZ = snapshot.bedMaxZ.roundToInt().coerceIn(50, 2000)
            if (maxX - minX < 50 || maxY - minY < 50) {
                return false to str.invalidBedSize
            }
            val area = JSONArray()
                .put("${minX}x${minY}")
                .put("${maxX}x${minY}")
                .put("${maxX}x${maxY}")
                .put("${minX}x${maxY}")
            state.engine.obj("config.set", jobj("type" to "printer", "key" to "printable_area", "value" to area))
            state.engine.obj("config.set", jobj("type" to "printer", "key" to "printable_height", "value" to maxZ.toString()))
            val nozzleStr = String.format(Locale.US, "%.2f", snapshot.nozzleDiameter).trimEnd('0').trimEnd('.')
            runCatching {
                state.engine.obj("config.set", jobj("type" to "printer", "key" to "nozzle_diameter", "index" to 0, "value" to nozzleStr))
            }
            state.presets = state.engine.obj("presets.state")
            state.project = state.engine.obj("project.state")
            state.redraw()
            val dims = "${maxX - minX}×${maxY - minY}×${maxZ}"
            true to str.bedSizeAppliedFmt.replace("%s", dims)
        } catch (e: Exception) {
            false to str.bedSizeFailedFmt.replace("%s", e.message ?: str.unknownError)
        }
    }

    fun buildFilamentSignature(snapshot: KlipperPrinterSnapshot): String {
        val acePart = snapshot.aceSlots.joinToString(";") {
            "${it.globalIndex}:${it.status}:${it.material}:${it.colorHex.orEmpty()}"
        }
        val thPart = snapshot.toolheads.joinToString(";") {
            "${it.index}:${it.material}:${it.colorHex.orEmpty()}:${it.loaded}:${it.aceIndex ?: ""}:${it.aceSlot ?: ""}:${it.feeder}:${it.manual}:${it.channelState}"
        }
        return "${snapshot.profileId}|${snapshot.multiAceMode}|${snapshot.activeAceGlobalSlot}|$acePart|$thPart"
    }

    fun hasRealAceData(slot: KlipperAceSlotSnapshot): Boolean {
        if (slot.material.isNotBlank() || slot.subType.isNotBlank() || slot.brand.isNotBlank()) return true
        val hex = slot.colorHex?.trim().orEmpty()
        if (hex.isNotEmpty() &&
            !hex.equals("#000000", ignoreCase = true) &&
            !hex.equals("#00000000", ignoreCase = true)
        ) {
            return true
        }
        return slot.status.equals("loaded", ignoreCase = true)
    }

    fun externalHeadsForSnapshot(snapshot: KlipperPrinterSnapshot): List<KlipperToolheadSnapshot> {
        val hasFeederMeta = snapshot.hasFeederMap || snapshot.toolheads.any { it.feeder }
        return snapshot.toolheads
            .sortedBy { it.index }
            .filter { th ->
                val isLoadedOrMat = th.loaded || th.material.isNotBlank()
                if (!isLoadedOrMat || th.aceIndex != null) return@filter false
                if (th.manual) return@filter true
                if (hasFeederMeta) {
                    th.feeder
                } else {
                    th.aceSlot == null && !snapshot.multiAceMode.equals("multi", ignoreCase = true)
                }
            }
    }

    internal fun buildTargetFilamentList(
        snapshot: KlipperPrinterSnapshot,
        filamentSource: FilamentSyncSource = FilamentSyncSource.AUTO
    ): List<TargetFilamentSlot> {
        val useAce = when (filamentSource) {
            FilamentSyncSource.ACE -> snapshot.aceSlots.isNotEmpty()
            FilamentSyncSource.HEADS -> false
            FilamentSyncSource.AUTO -> snapshot.aceSlots.any { hasRealAceData(it) }
        }
        if (useAce) {
            val aceTargets = snapshot.aceSlots.map { s ->
                val isEmpty = !hasRealAceData(s) || (s.status.equals("empty", ignoreCase = true) && s.material.isBlank())
                TargetFilamentSlot(
                    label = "${s.unitLabel} #${s.slotIndex + 1}",
                    material = if (isEmpty) "PLA" else s.material.ifBlank { "PLA" },
                    subType = s.subType,
                    brand = s.brand,
                    colorHex = if (isEmpty) "#7A8288" else (s.colorHex ?: "#009688")
                )
            }
            val externalHeads = if (filamentSource == FilamentSyncSource.AUTO) {
                externalHeadsForSnapshot(snapshot).map { t ->
                    TargetFilamentSlot(
                        label = t.label,
                        material = t.material.ifBlank { "PLA" },
                        subType = t.subType,
                        brand = t.vendor,
                        colorHex = t.colorHex ?: "#009688"
                    )
                }
            } else {
                emptyList()
            }
            return aceTargets + externalHeads
        }
        val sortedHeads = snapshot.toolheads.sortedBy { it.index }
        val sourceHeads = if (sortedHeads.size > 1) {
            // Multi-toolhead printer (např. Snapmaker U1 T0..T3): zachovat 1:1 mapování indexů hlav
            sortedHeads
        } else {
            val headsWithData = sortedHeads.filter {
                it.material.isNotBlank() || !it.colorHex.isNullOrBlank() || it.loaded
            }
            headsWithData.ifEmpty { sortedHeads.take(1) }
        }
        return sourceHeads.map { t ->
            TargetFilamentSlot(
                label = t.label,
                material = t.material.ifBlank { "PLA" },
                subType = t.subType,
                brand = t.vendor,
                colorHex = t.colorHex
            )
        }
    }

    private fun normalizeMaterial(raw: String): String {
        val u = raw.trim().uppercase(Locale.ROOT)
        return when {
            u.isBlank() -> "PLA"
            u.contains("PETG") -> "PETG"
            u.contains("PLA") -> "PLA"
            u.contains("ASA") -> "ASA"
            u.contains("ABS") -> "ABS"
            u.contains("TPU") || u.contains("TPE") || u.contains("FLEX") -> "TPU"
            u.contains("NYLON") || u == "PA" || u.startsWith("PA6") || u.startsWith("PA12") || u.contains("PA-") -> "PA"
            u.contains("PC") -> "PC"
            u.contains("PVA") -> "PVA"
            u.contains("HIPS") -> "HIPS"
            u.contains("PP") -> "PP"
            else -> u
        }
    }

    private fun findBestFilamentPreset(
        items: List<JSONObject>,
        rawMaterial: String,
        subType: String,
        brand: String
    ): String? {
        if (items.isEmpty()) return null
        val baseMat = normalizeMaterial(rawMaterial)
        val rawUpper = rawMaterial.trim().uppercase(Locale.ROOT)
        val subUpper = subType.trim().uppercase(Locale.ROOT)
        val brandUpper = brand.trim().uppercase(Locale.ROOT)
        val wordMatRegex = Regex("""\b${Regex.escape(baseMat)}\b""")

        var bestName: String? = null
        var bestScore = Int.MIN_VALUE

        for (item in items) {
            val name = item.optString("name")
            if (name.isBlank()) continue
            val label = item.optString("label", name)
            val upper = "$name $label".uppercase(Locale.ROOT)
            val presetType = item.optString("filament_type").trim()
            val presetVendor = item.optString("filament_vendor").trim()
            val compatible = item.optBoolean("compatible", true)

            var score = 0
            if (compatible) score += 500
            if (item.optBoolean("user")) score += 40
            if (item.optBoolean("project")) score += 50

            if (presetType.isNotBlank()) {
                val normType = normalizeMaterial(presetType)
                if (normType == baseMat) {
                    score += 1500
                    if (rawUpper.isNotBlank() && presetType.equals(rawUpper, ignoreCase = true)) {
                        score += 100
                    }
                } else {
                    score -= 1200
                }
            }

            if (wordMatRegex.containsMatchIn(upper)) score += 400
            if (rawUpper.isNotBlank() && rawUpper != baseMat && Regex("""\b${Regex.escape(rawUpper)}\b""").containsMatchIn(upper)) {
                score += 120
            }
            if (subUpper.isNotBlank() && upper.contains(subUpper)) score += 90

            if (brandUpper.isNotBlank() && (presetVendor.equals(brandUpper, ignoreCase = true) || upper.contains(brandUpper))) {
                score += 200
            } else if (presetVendor.equals("Generic", ignoreCase = true) || upper.contains("GENERIC")) {
                score += 130
            }

            if (name.contains(" template @", ignoreCase = true)) score -= 120

            // Preferovat standardní předvolby před speciálními variantami (CF/GF/Silk/Matte) pokud subType není zadán
            if (subUpper.isBlank()) {
                if (Regex("""\b(CF|GF)\b""").containsMatchIn(upper) || upper.contains("-CF") || upper.contains("-GF")) score -= 45
                if (upper.contains("SILK") || upper.contains("MARBLE") || upper.contains("GLOW")) score -= 20
            }

            if (score > bestScore) {
                bestScore = score
                bestName = name
            }
        }
        return bestName
    }
}
