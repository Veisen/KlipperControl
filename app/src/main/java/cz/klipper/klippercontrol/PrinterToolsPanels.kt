package cz.klipper.klippercontrol

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

internal data class PrinterToolsStrings(
    val bedMeshTitle: String,
    val bedMeshActive: String,
    val bedMeshEmpty: String,
    val bedMeshRange: String,
    val bedMeshCalibrate: String,
    val bedMeshClear: String,
    val bedMeshSaveAs: String,
    val bedMeshProfileName: String,
    val calibrationTitle: String,
    val probeWizardBtn: String,
    val probeWizardTitle: String,
    val probeWizardHint: String,
    val screwsTiltBtn: String,
    val inputShaperTitle: String,
    val shaperCalibrateBtn: String,
    val moonrakerPowerTitle: String,
    val lockedPrinting: String,
    val spoolmanTitle: String,
    val spoolmanNone: String,
    val spoolmanPick: String,
    val spoolmanClear: String,
    val announcementsTitle: String,
    val dismissLabel: String,
    val systemAndUpdatesBtn: String,
    val systemAndUpdatesTitle: String,
    val hostHealthTitle: String,
    val servicesTitle: String,
    val updatesTitle: String,
    val updateAllBtn: String,
    val updateBtn: String,
    val upToDate: String,
    val updateAvailable: String,
    val jobQueueTitle: String,
    val jobQueueEmpty: String,
    val addToQueue: String,
    val startQueue: String,
    val pauseQueue: String,
    val clearQueue: String,
    val hiddenMacros: String,
    val macroParamsTitle: String,
    val runMacro: String,
    val consoleHideTemps: String,
    val consoleHistory: String,
    val hideBackups: String,
    val newFolder: String,
    val folderNameLabel: String,
    val searchInFile: String,
    val metadataTime: String,
    val metadataLayer: String,
    val metadataFilament: String,
    val metadataTemps: String,
    val freeLabel: String,
    val fullUpdateStarted: String,
    val updatingPrefix: String,
    val unitDiagnosticsTitle: String,
    val mcuUnitsTitle: String,
    val mcuLoadLabel: String,
    val mcuFreqLabel: String,
    val mcuLatencyLabel: String,
    val mcuTaskAvgLabel: String,
    val mcuBusErrorsLabel: String,
    val mcuNoBusErrors: String,
    val hostLoadLabel: String,
    val hostCoresLabel: String,
    val throttleOkLabel: String,
    val throttleAlertTitle: String,
    val throttleAlertDesc: String,
    val logsTitle: String,
    val logEmpty: String,
    val timelapseTitle: String,
    val timelapseEnabled: String,
    val timelapseParkHead: String,
    val timelapseAutoRender: String,
    val timelapseRenderBtn: String,
    val timelapseSaved: String,
    val timelapseRenderStarted: String,
    val chamberHeatersTitle: String,
    val pandaBreathTitle: String,
    val chamberTempLabel: String,
    val ptcTempLabel: String,
    val filterTempLabel: String,
    val fanReasonLabel: String,
    val humidityLabel: String,
    val vocLabel: String,
    val heatingLabel: String,
    val idleLabel: String,
    val faultLabel: String,
    val inhibitedLabel: String,
    val resetFaultBtn: String,
    val waitTempBtn: String,
    val dryingLabel: String,
    val heaterPowerLabel: String,
    val filterFanBtn: String,
    val multiAceTitle: String,
    val aceDryerTitle: String,
    val aceDryerStart: String,
    val aceDryerStop: String,
    val aceDryerTemp: String,
    val aceDryerDuration: String,
    val aceDryerRemaining: String,
    val aceFeedBtn: String,
    val aceRetractBtn: String,
    val aceStopBtn: String,
    val aceParkBtn: String,
    val aceFeedAssistBtn: String,
    val aceFeedAssistStopBtn: String,
    val aceEmptySlot: String,
    val aceReadySlot: String,
    val aceLoadedSlot: String,
    val aceActiveHeadLabel: String,
    val aceSwapInProgress: String,
    val aceSourceLabel: String,
    val feederSourceLabel: String,
    val manualSourceLabel: String,
    val unloadDoingHint: String,
    val channelStateLoadFinish: String,
    val channelStatePreloadFinish: String,
    val channelStateWaitInsert: String,
    val channelStateUnloadDoing: String,
    val aceAutoDryTitle: String,
    val aceAutoDryEnable: String,
    val aceAutoDryRhStart: String,
    val aceAutoDryRhEnd: String,
    val aceAutoDryTemp: String,
    val aceAutoDryAddTime: String,
    val aceAutoDryApply: String,
    val aceAutoDryRunning: String,
    val aceSettingsTitle: String,
    val aceModeLabel: String,
    val aceModeNormal: String,
    val aceModeSingle: String,
    val aceModeHead: String,
    val aceModeMulti: String,
    val aceModeRebootHint: String,
    val aceModeLoadedWarn: String,
    val aceHeadWiringTitle: String,
    val aceManualHead: String,
    val aceTogglesTitle: String,
    val aceToggleAirprint: String,
    val aceToggleQuadReplenish: String,
    val aceToggleQuadFirst: String,
    val aceTogglePaSync: String,
    val aceTogglePickupCleaning: String,
    val aceToggleRememberFilament: String,
    val aceToggleConfirmCommands: String,
    val acePurgeTitle: String,
    val acePurgeMatrix: String,
    val acePurgeScale: String,
    val acePurgeFloor: String,
    val acePurgeCap: String,
    val acePurgeApply: String,
    val acePurgeDefaults: String,
    val acePreflightCopiesTitle: String,
    val acePreflightMaxCopies: String,
    val acePreflightStrict: String,
    val aceEditSlotTitle: String,
    val aceSlotOverrideHint: String,
    val aceClearOverride: String,
    val aceEjectLock: String,
    val aceBrandLabel: String,
    val aceSubTypeLabel: String,
    val aceCustomMaterialLabel: String,
    val aceHexColorLabel: String
)

private fun detectPrinterToolsLang(tabPrinter: String): String = when (tabPrinter) {
    "Tiskárna" -> "cs"
    "Drucker" -> "de"
    "Drukarka" -> "pl"
    "Impresora" -> "es"
    "Imprimante" -> "fr"
    "打印机" -> "zh"
    else -> "en"
}

internal fun printerToolsDefaultStrings(isCzech: Boolean): PrinterToolsStrings =
    printerToolsDefaultStringsForLang(if (isCzech) "cs" else "en")

internal fun printerToolsDefaultStringsForLang(langCode: String): PrinterToolsStrings = when (langCode) {
    "cs" -> PrinterToolsStrings(
        bedMeshTitle = "Bed Mesh (Mapa podložky)",
        bedMeshActive = "Aktivní",
        bedMeshEmpty = "Žádný aktivní mesh – spusť kalibraci nebo načti uložený profil.",
        bedMeshRange = "Rozsah",
        bedMeshCalibrate = "Kalibrovat",
        bedMeshClear = "Vyčistit",
        bedMeshSaveAs = "Uložit profil",
        bedMeshProfileName = "Název profilu",
        calibrationTitle = "Kalibrace & Input Shaper",
        probeWizardBtn = "Paper Test (PROBE_CALIBRATE)",
        probeWizardTitle = "Kalibrace Z (Paper Test)",
        probeWizardHint = "1. Spusť PROBE_CALIBRATE.\n2. Dolaď výšku trysky pomocí TESTZ.\n3. Potvrď ACCEPT a ulož SAVE_CONFIG.",
        screwsTiltBtn = "Šrouby podložky (SCREWS_TILT)",
        inputShaperTitle = "Input Shaper",
        shaperCalibrateBtn = "Kalibrovat Shaper",
        moonrakerPowerTitle = "Moonraker napájení",
        lockedPrinting = "Zamčeno při tisku",
        spoolmanTitle = "Spoolman (Aktivní cívka)",
        spoolmanNone = "Nevybrána žádná cívka",
        spoolmanPick = "Vybrat cívku",
        spoolmanClear = "Odebrat",
        announcementsTitle = "Oznámení Moonrakeru",
        dismissLabel = "Skrýt",
        systemAndUpdatesBtn = "Diagnostika jednotek, služby & aktualizace",
        systemAndUpdatesTitle = "Diagnostika jednotek, služby & Update Manager",
        hostHealthTitle = "Stav hostitele",
        servicesTitle = "Služby",
        updatesTitle = "Aktualizace (Update Manager)",
        updateAllBtn = "Aktualizovat vše",
        updateBtn = "Aktualizovat",
        upToDate = "Aktuální",
        updateAvailable = "Dostupná aktualizace",
        jobQueueTitle = "Tisková fronta",
        jobQueueEmpty = "Fronta je prázdná",
        addToQueue = "Do fronty",
        startQueue = "Spustit frontu",
        pauseQueue = "Pozastavit",
        clearQueue = "Vyčistit",
        hiddenMacros = "Zobrazit _makra",
        macroParamsTitle = "Parametry makra",
        runMacro = "Spustit makro",
        consoleHideTemps = "Skrýt stav/teploty",
        consoleHistory = "Historie",
        hideBackups = "Skrýt zálohy",
        newFolder = "Nová složka",
        folderNameLabel = "Název složky",
        searchInFile = "Hledat v souboru...",
        metadataTime = "Odhad času",
        metadataLayer = "Výška vrstvy",
        metadataFilament = "Filament",
        metadataTemps = "Teploty",
        freeLabel = "volné",
        fullUpdateStarted = "Spuštěna aktualizace všeho",
        updatingPrefix = "Aktualizuji",
        unitDiagnosticsTitle = "Diagnostika jednotek",
        mcuUnitsTitle = "Klipper MCU jednotky",
        mcuLoadLabel = "Zátěž MCU",
        mcuFreqLabel = "Takt",
        mcuLatencyLabel = "Odezva (SRTT)",
        mcuTaskAvgLabel = "Prům. úloha",
        mcuBusErrorsLabel = "Chyby sběrnice",
        mcuNoBusErrors = "Sběrnice bez chyb",
        hostLoadLabel = "Zátěž (1m)",
        hostCoresLabel = "jader",
        throttleOkLabel = "Napájení a chlazení OK",
        throttleAlertTitle = "Varování napájení / přehřátí (Throttle)",
        throttleAlertDesc = "Hostitel hlásí omezení výkonu nebo podpětí. Zkontroluj zdroj a chlazení.",
        logsTitle = "Logy Klipper / Moonraker",
        logEmpty = "Log je prázdný nebo nedostupný.",
        timelapseTitle = "Timelapse (moonraker-timelapse)",
        timelapseEnabled = "Nahrávat timelapse",
        timelapseParkHead = "Parkovat hlavu",
        timelapseAutoRender = "Auto-render po tisku",
        timelapseRenderBtn = "Vykreslit video",
        timelapseSaved = "Timelapse uložen",
        timelapseRenderStarted = "Spuštěn render timelapse",
        chamberHeatersTitle = "Komorové ohřívače",
        pandaBreathTitle = "Panda Breath / DragonBreath",
        chamberTempLabel = "Komora",
        ptcTempLabel = "PTC topení",
        filterTempLabel = "Filtr",
        fanReasonLabel = "Důvod ventilátoru",
        humidityLabel = "Vlhkost",
        vocLabel = "VOC",
        heatingLabel = "Topí",
        idleLabel = "Pohotovost",
        faultLabel = "Porucha",
        inhibitedLabel = "Blokováno",
        resetFaultBtn = "Resetovat chybu",
        waitTempBtn = "Čekat (M191)",
        dryingLabel = "Sušení",
        heaterPowerLabel = "Výkon",
        filterFanBtn = "Filtrace (HEPA)",
        multiAceTitle = "Multi-ACE / Anycubic ACE Pro",
        aceDryerTitle = "Sušička filamentu",
        aceDryerStart = "Spustit sušení",
        aceDryerStop = "Zastavit sušení",
        aceDryerTemp = "Teplota (°C)",
        aceDryerDuration = "Čas (min)",
        aceDryerRemaining = "Zbývá",
        aceFeedBtn = "Podat",
        aceRetractBtn = "Zatáh.",
        aceStopBtn = "Stop",
        aceParkBtn = "Do hlavy",
        aceFeedAssistBtn = "Assist",
        aceFeedAssistStopBtn = "Assist ✓",
        aceEmptySlot = "Prázdný",
        aceReadySlot = "Připraven",
        aceLoadedSlot = "V hlavě",
        aceActiveHeadLabel = "Aktivní v hlavě",
        aceSwapInProgress = "Probíhá výměna",
        aceSourceLabel = "ACE #{unit} #{slot}",
        feederSourceLabel = "Feeder",
        manualSourceLabel = "Ručně",
        unloadDoingHint = "Vysuňte filament ručně z tiskové hlavy!",
        channelStateLoadFinish = "Zavedeno",
        channelStatePreloadFinish = "Přednabito",
        channelStateWaitInsert = "Čeká na vložení",
        channelStateUnloadDoing = "Vysouvání — vytáhněte ručně",
        aceAutoDryTitle = "Auto-sušení (RH)",
        aceAutoDryEnable = "Automatické sušení",
        aceAutoDryRhStart = "Start RH%",
        aceAutoDryRhEnd = "Cíl RH%",
        aceAutoDryTemp = "Teplota",
        aceAutoDryAddTime = "Navíc (m)",
        aceAutoDryApply = "Uložit",
        aceAutoDryRunning = "Auto-sušení aktivní",
        aceSettingsTitle = "Nastavení multiACE",
        aceModeLabel = "Režim provozu",
        aceModeNormal = "Normal (bez ACE)",
        aceModeSingle = "Single (sdílený)",
        aceModeHead = "Head (1 cívka / hlava)",
        aceModeMulti = "Multi (více barev)",
        aceModeRebootHint = "Přepnutí do/z režimu Normal vyžaduje restart tiskárny. Ostatní režimy se mění za běhu.",
        aceModeLoadedWarn = "V hlavě je zavedený filament! Opravdu přepnout režim?",
        aceHeadWiringTitle = "Zapojení hlav (T0–T3)",
        aceManualHead = "Ručně",
        aceTogglesTitle = "Funkce a chování",
        aceToggleAirprint = "Detekce Airprint (došlý filament)",
        aceToggleQuadReplenish = "Auto-doplnění cívky (Quad Replenish)",
        aceToggleQuadFirst = "Upřednostnit 1. slot při doplnění",
        aceTogglePaSync = "Synchronizace Pressure Advance",
        aceTogglePickupCleaning = "Čištění trysky po nabrání hlavy",
        aceToggleRememberFilament = "Pamatovat filament po restartu",
        aceToggleConfirmCommands = "Potvrzování příkazů",
        acePurgeTitle = "Čištění při výměně (Purge)",
        acePurgeMatrix = "Purge matice (podle barev)",
        acePurgeScale = "Měřítko (%)",
        acePurgeFloor = "Min (mm)",
        acePurgeCap = "Max (mm)",
        acePurgeApply = "Uložit Purge",
        acePurgeDefaults = "Výchozí",
        acePreflightCopiesTitle = "Preflight kopie",
        acePreflightMaxCopies = "Max. kopií",
        acePreflightStrict = "Striktní kontrola",
        aceEditSlotTitle = "Upravit slot ACE",
        aceSlotOverrideHint = "Nastaví materiál, značku, podtyp a barvu přes multiACE API.",
        aceClearOverride = "Zrušit přepis",
        aceEjectLock = "Zámek vysunutí (Eject Lock)",
        aceBrandLabel = "Výrobce / značka",
        aceSubTypeLabel = "Podtyp (Basic, Matte...)",
        aceCustomMaterialLabel = "Vlastní materiál",
        aceHexColorLabel = "Hex barva"
    )
    "de" -> PrinterToolsStrings(
        bedMeshTitle = "Bed Mesh",
        bedMeshActive = "Aktiv",
        bedMeshEmpty = "Kein aktives Mesh – Kalibrierung starten oder gespeichertes Profil laden.",
        bedMeshRange = "Bereich",
        bedMeshCalibrate = "Kalibrieren",
        bedMeshClear = "Leeren",
        bedMeshSaveAs = "Profil speichern",
        bedMeshProfileName = "Profilname",
        calibrationTitle = "Kalibrierung & Input Shaper",
        probeWizardBtn = "Papiertest (PROBE_CALIBRATE)",
        probeWizardTitle = "Z-Kalibrierung (Papiertest)",
        probeWizardHint = "1. PROBE_CALIBRATE starten.\n2. Düsenhöhe mit TESTZ feinjustieren.\n3. Mit ACCEPT bestätigen und SAVE_CONFIG speichern.",
        screwsTiltBtn = "Bettschrauben (SCREWS_TILT)",
        inputShaperTitle = "Input Shaper",
        shaperCalibrateBtn = "Shaper kalibrieren",
        moonrakerPowerTitle = "Moonraker Stromgeräte",
        lockedPrinting = "Während Druck gesperrt",
        spoolmanTitle = "Spoolman (Aktive Spule)",
        spoolmanNone = "Keine Spule ausgewählt",
        spoolmanPick = "Spule wählen",
        spoolmanClear = "Entfernen",
        announcementsTitle = "Moonraker-Ankündigungen",
        dismissLabel = "Ausblenden",
        systemAndUpdatesBtn = "Einheiten-Diagnose, Dienste & Updates",
        systemAndUpdatesTitle = "Einheiten-Diagnose, Dienste & Update Manager",
        hostHealthTitle = "Host-Status",
        servicesTitle = "Dienste",
        updatesTitle = "Updates (Update Manager)",
        updateAllBtn = "Alle aktualisieren",
        updateBtn = "Aktualisieren",
        upToDate = "Aktuell",
        updateAvailable = "Update verfügbar",
        jobQueueTitle = "Druckwarteschlange",
        jobQueueEmpty = "Warteschlange ist leer",
        addToQueue = "In Warteschlange",
        startQueue = "Warteschlange starten",
        pauseQueue = "Pausieren",
        clearQueue = "Leeren",
        hiddenMacros = "_Makros anzeigen",
        macroParamsTitle = "Makro-Parameter",
        runMacro = "Makro ausführen",
        consoleHideTemps = "Status/Temp ausblenden",
        consoleHistory = "Verlauf",
        hideBackups = "Backups ausblenden",
        newFolder = "Neuer Ordner",
        folderNameLabel = "Ordnername",
        searchInFile = "In Datei suchen...",
        metadataTime = "Gesch. Zeit",
        metadataLayer = "Schichthöhe",
        metadataFilament = "Filament",
        metadataTemps = "Temperaturen",
        freeLabel = "frei",
        fullUpdateStarted = "Voll-Update gestartet",
        updatingPrefix = "Aktualisiere",
        unitDiagnosticsTitle = "Einheiten-Diagnose",
        mcuUnitsTitle = "Klipper-MCU-Einheiten",
        mcuLoadLabel = "MCU-Last",
        mcuFreqLabel = "Takt",
        mcuLatencyLabel = "Latenz (SRTT)",
        mcuTaskAvgLabel = "Task-Ø",
        mcuBusErrorsLabel = "Bus-Fehler",
        mcuNoBusErrors = "Keine Bus-Fehler",
        hostLoadLabel = "Last (1m)",
        hostCoresLabel = "Kerne",
        throttleOkLabel = "Strom & Kühlung OK",
        throttleAlertTitle = "Netzteil- / Drosselungswarnung (Throttle)",
        throttleAlertDesc = "Host meldet Drosselung oder Unterspannung. Netzteil und Kühlung prüfen.",
        logsTitle = "Klipper / Moonraker Logs",
        logEmpty = "Log ist leer oder nicht verfügbar.",
        timelapseTitle = "Timelapse (moonraker-timelapse)",
        timelapseEnabled = "Timelapse aufnehmen",
        timelapseParkHead = "Druckkopf parken",
        timelapseAutoRender = "Auto-Render nach Druck",
        timelapseRenderBtn = "Video rendern",
        timelapseSaved = "Timelapse gespeichert",
        timelapseRenderStarted = "Timelapse-Rendering gestartet",
        chamberHeatersTitle = "Kammerheizungen",
        pandaBreathTitle = "Panda Breath / DragonBreath",
        chamberTempLabel = "Kammer",
        ptcTempLabel = "PTC-Heizer",
        filterTempLabel = "Filter",
        fanReasonLabel = "Lüftergrund",
        humidityLabel = "Feuchtigkeit",
        vocLabel = "VOC",
        heatingLabel = "Heizt",
        idleLabel = "Bereit",
        faultLabel = "Störung",
        inhibitedLabel = "Gesperrt",
        resetFaultBtn = "Fehler zurücksetzen",
        waitTempBtn = "Warten (M191)",
        dryingLabel = "Trocknung",
        heaterPowerLabel = "Leistung",
        filterFanBtn = "Filtration (HEPA)",
        multiAceTitle = "Multi-ACE / Anycubic ACE Pro",
        aceDryerTitle = "Filament-Trockner",
        aceDryerStart = "Trocknung starten",
        aceDryerStop = "Trocknung stoppen",
        aceDryerTemp = "Temp (°C)",
        aceDryerDuration = "Dauer (Min)",
        aceDryerRemaining = "Verbleibend",
        aceFeedBtn = "Zuführen",
        aceRetractBtn = "Zurück",
        aceStopBtn = "Stopp",
        aceParkBtn = "Zum Kopf",
        aceFeedAssistBtn = "Assist",
        aceFeedAssistStopBtn = "Assist ✓",
        aceEmptySlot = "Leer",
        aceReadySlot = "Bereit",
        aceLoadedSlot = "Geladen",
        aceActiveHeadLabel = "Aktiv im Kopf",
        aceSwapInProgress = "Wechsel läuft",
        aceSourceLabel = "ACE #{unit} #{slot}",
        feederSourceLabel = "Feeder",
        manualSourceLabel = "Manuell",
        unloadDoingHint = "Filament manuell aus dem Druckkopf ziehen!",
        channelStateLoadFinish = "Geladen",
        channelStatePreloadFinish = "Vorgeladen",
        channelStateWaitInsert = "Warten auf Einzug",
        channelStateUnloadDoing = "Entladen — manuell ziehen",
        aceAutoDryTitle = "Auto-Trocknung (RH)",
        aceAutoDryEnable = "Auto-Trocknung aktiv",
        aceAutoDryRhStart = "Start RH%",
        aceAutoDryRhEnd = "Ziel RH%",
        aceAutoDryTemp = "Temp °C",
        aceAutoDryAddTime = "Zusatz (m)",
        aceAutoDryApply = "Speichern",
        aceAutoDryRunning = "Auto-Trocknung aktiv",
        aceSettingsTitle = "multiACE-Einstellungen",
        aceModeLabel = "Betriebsmodus",
        aceModeNormal = "Normal (ACE aus)",
        aceModeSingle = "Single (geteilt)",
        aceModeHead = "Head (1 Spule / Kopf)",
        aceModeMulti = "Multi (Mehrfarben)",
        aceModeRebootHint = "Wechsel zu/von Normal erfordert einen Neustart des Druckers.",
        aceModeLoadedWarn = "Filament ist im Druckkopf geladen! Modus trotzdem wechseln?",
        aceHeadWiringTitle = "Kopf-Zuordnung (T0–T3)",
        aceManualHead = "Manuell",
        aceTogglesTitle = "Optionen & Verhalten",
        aceToggleAirprint = "Airprint-Erkennung",
        aceToggleQuadReplenish = "Auto-Nachschub (Quad Replenish)",
        aceToggleQuadFirst = "Ersten Slot beim Nachschub bevorzugen",
        aceTogglePaSync = "Pressure-Advance-Sync",
        aceTogglePickupCleaning = "Düsenreinigung nach Werkzeugaufnahme",
        aceToggleRememberFilament = "Filament nach Neustart merken",
        aceToggleConfirmCommands = "Befehlsbestätigung",
        acePurgeTitle = "Spül-Einstellungen (Purge)",
        acePurgeMatrix = "Purge-Matrix (nach Farbe)",
        acePurgeScale = "Skalierung (%)",
        acePurgeFloor = "Min (mm)",
        acePurgeCap = "Max (mm)",
        acePurgeApply = "Purge speichern",
        acePurgeDefaults = "Standard",
        acePreflightCopiesTitle = "Preflight-Kopien",
        acePreflightMaxCopies = "Max. Kopien",
        acePreflightStrict = "Strikte Prüfung",
        aceEditSlotTitle = "ACE-Slot bearbeiten",
        aceSlotOverrideHint = "Setzt Material, Marke, Subtyp und Farbe über multiACE API.",
        aceClearOverride = "Override löschen",
        aceEjectLock = "Auswurfsperre (Eject Lock)",
        aceBrandLabel = "Hersteller / Marke",
        aceSubTypeLabel = "Subtyp (Basic, Matte...)",
        aceCustomMaterialLabel = "Eigenes Material",
        aceHexColorLabel = "Hex-Farbe"
    )
    "pl" -> PrinterToolsStrings(
        bedMeshTitle = "Bed Mesh (Mapa stołu)",
        bedMeshActive = "Aktywny",
        bedMeshEmpty = "Brak aktywnej siatki – uruchom kalibrację lub wczytaj profil.",
        bedMeshRange = "Zakres",
        bedMeshCalibrate = "Kalibruj",
        bedMeshClear = "Wyczyść",
        bedMeshSaveAs = "Zapisz profil",
        bedMeshProfileName = "Nazwa profilu",
        calibrationTitle = "Kalibracja & Input Shaper",
        probeWizardBtn = "Test kartki (PROBE_CALIBRATE)",
        probeWizardTitle = "Kalibracja Z (Test kartki)",
        probeWizardHint = "1. Uruchom PROBE_CALIBRATE.\n2. Dopasuj wysokość dyszy przez TESTZ.\n3. Zatwierdź ACCEPT i zapisz SAVE_CONFIG.",
        screwsTiltBtn = "Śruby stołu (SCREWS_TILT)",
        inputShaperTitle = "Input Shaper",
        shaperCalibrateBtn = "Kalibruj Shaper",
        moonrakerPowerTitle = "Zasilanie Moonraker",
        lockedPrinting = "Zablokowane podczas druku",
        spoolmanTitle = "Spoolman (Aktywna szpula)",
        spoolmanNone = "Nie wybrano szpuli",
        spoolmanPick = "Wybierz szpulę",
        spoolmanClear = "Usuń",
        announcementsTitle = "Ogłoszenia Moonraker",
        dismissLabel = "Ukryj",
        systemAndUpdatesBtn = "Diagnostyka jednostek, usługi i aktualizacje",
        systemAndUpdatesTitle = "Diagnostyka jednostek, usługi i Update Manager",
        hostHealthTitle = "Stan hosta",
        servicesTitle = "Usługi",
        updatesTitle = "Aktualizacje (Update Manager)",
        updateAllBtn = "Aktualizuj wszystko",
        updateBtn = "Aktualizuj",
        upToDate = "Aktualne",
        updateAvailable = "Dostępna aktualizacja",
        jobQueueTitle = "Kolejka druku",
        jobQueueEmpty = "Kolejka jest pusta",
        addToQueue = "Do kolejki",
        startQueue = "Start kolejki",
        pauseQueue = "Pauza",
        clearQueue = "Wyczyść",
        hiddenMacros = "Pokaż _makra",
        macroParamsTitle = "Parametry makra",
        runMacro = "Uruchom makro",
        consoleHideTemps = "Ukryj status/temp",
        consoleHistory = "Historia",
        hideBackups = "Ukryj kopie",
        newFolder = "Nowy folder",
        folderNameLabel = "Nazwa folderu",
        searchInFile = "Szukaj w pliku...",
        metadataTime = "Szac. czas",
        metadataLayer = "Wysokość warstwy",
        metadataFilament = "Filament",
        metadataTemps = "Temperatury",
        freeLabel = "wolne",
        fullUpdateStarted = "Rozpoczęto pełną aktualizację",
        updatingPrefix = "Aktualizuję",
        unitDiagnosticsTitle = "Diagnostyka jednostek",
        mcuUnitsTitle = "Jednostki MCU Klippera",
        mcuLoadLabel = "Obciążenie MCU",
        mcuFreqLabel = "Taktowanie",
        mcuLatencyLabel = "Opóźnienie (SRTT)",
        mcuTaskAvgLabel = "Śr. zadanie",
        mcuBusErrorsLabel = "Błędy magistrali",
        mcuNoBusErrors = "Brak błędów magistrali",
        hostLoadLabel = "Obciążenie (1m)",
        hostCoresLabel = "rdzeni",
        throttleOkLabel = "Zasilanie i chłodzenie OK",
        throttleAlertTitle = "Ostrzeżenie zasilania / throttlingu",
        throttleAlertDesc = "Host zgłasza ograniczenie mocy lub spadek napięcia. Sprawdź zasilacz i chłodzenie.",
        logsTitle = "Logi Klipper / Moonraker",
        logEmpty = "Log jest pusty lub niedostępny.",
        timelapseTitle = "Timelapse (moonraker-timelapse)",
        timelapseEnabled = "Nagrywaj timelapse",
        timelapseParkHead = "Parkuj głowicę",
        timelapseAutoRender = "Auto-render po druku",
        timelapseRenderBtn = "Renderuj wideo",
        timelapseSaved = "Zapisano timelapse",
        timelapseRenderStarted = "Rozpoczęto renderowanie timelapse",
        chamberHeatersTitle = "Grzałki komory",
        pandaBreathTitle = "Panda Breath / DragonBreath",
        chamberTempLabel = "Komora",
        ptcTempLabel = "Grzałka PTC",
        filterTempLabel = "Filtr",
        fanReasonLabel = "Powód wentylatora",
        humidityLabel = "Wilgotność",
        vocLabel = "VOC",
        heatingLabel = "Grzanie",
        idleLabel = "Bezczynny",
        faultLabel = "Awaria",
        inhibitedLabel = "Zablokowane",
        resetFaultBtn = "Resetuj błąd",
        waitTempBtn = "Czekaj (M191)",
        dryingLabel = "Suszenie",
        heaterPowerLabel = "Moc",
        filterFanBtn = "Filtracja (HEPA)",
        multiAceTitle = "Multi-ACE / Anycubic ACE Pro",
        aceDryerTitle = "Suszarka filamentu",
        aceDryerStart = "Start suszenia",
        aceDryerStop = "Zatrzymaj suszenie",
        aceDryerTemp = "Temp (°C)",
        aceDryerDuration = "Czas (min)",
        aceDryerRemaining = "Pozostało",
        aceFeedBtn = "Podaj",
        aceRetractBtn = "Wycofaj",
        aceStopBtn = "Stop",
        aceParkBtn = "Do głowicy",
        aceFeedAssistBtn = "Asysta",
        aceFeedAssistStopBtn = "Asysta ✓",
        aceEmptySlot = "Pusty",
        aceReadySlot = "Gotowy",
        aceLoadedSlot = "Załadowany",
        aceActiveHeadLabel = "Aktywny w głowicy",
        aceSwapInProgress = "Trwa zmiana",
        aceSourceLabel = "ACE #{unit} #{slot}",
        feederSourceLabel = "Feeder",
        manualSourceLabel = "Ręcznie",
        unloadDoingHint = "Wyciągnij filament ręcznie z głowicy!",
        channelStateLoadFinish = "Załadowany",
        channelStatePreloadFinish = "Wstępnie załadowany",
        channelStateWaitInsert = "Oczekuje na filament",
        channelStateUnloadDoing = "Rozładowanie — wyciągnij ręcznie",
        aceAutoDryTitle = "Auto-suszenie (RH)",
        aceAutoDryEnable = "Włącz auto-suszenie",
        aceAutoDryRhStart = "Start RH%",
        aceAutoDryRhEnd = "Stop RH%",
        aceAutoDryTemp = "Temp °C",
        aceAutoDryAddTime = "Dod. (m)",
        aceAutoDryApply = "Zapisz",
        aceAutoDryRunning = "Auto-suszenie aktywne",
        aceSettingsTitle = "Ustawienia multiACE",
        aceModeLabel = "Tryb pracy",
        aceModeNormal = "Normal (bez ACE)",
        aceModeSingle = "Single (wspólny)",
        aceModeHead = "Head (1 szpula / głowica)",
        aceModeMulti = "Multi (wielokolorowy)",
        aceModeRebootHint = "Przełączenie do/z Normal wymaga restartu drukarki.",
        aceModeLoadedWarn = "Filament jest załadowany w głowicy! Mimo to zmienić tryb?",
        aceHeadWiringTitle = "Przypisanie głowic (T0–T3)",
        aceManualHead = "Ręcznie",
        aceTogglesTitle = "Funkcje i zachowanie",
        aceToggleAirprint = "Wykrywanie Airprint",
        aceToggleQuadReplenish = "Auto-uzupełnianie (Quad Replenish)",
        aceToggleQuadFirst = "Preferuj 1. slot przy uzupełnianiu",
        aceTogglePaSync = "Synchronizacja Pressure Advance",
        aceTogglePickupCleaning = "Czyszczenie po pobraniu głowicy",
        aceToggleRememberFilament = "Zapamiętaj filament po restarcie",
        aceToggleConfirmCommands = "Potwierdzanie poleceń",
        acePurgeTitle = "Czyszczenie przy zmianie (Purge)",
        acePurgeMatrix = "Macierz Purge (wg koloru)",
        acePurgeScale = "Skala (%)",
        acePurgeFloor = "Min (mm)",
        acePurgeCap = "Maks (mm)",
        acePurgeApply = "Zapisz Purge",
        acePurgeDefaults = "Domyślne",
        acePreflightCopiesTitle = "Kopie Preflight",
        acePreflightMaxCopies = "Maks. kopii",
        acePreflightStrict = "Ścisłe dopasowanie",
        aceEditSlotTitle = "Edytuj slot ACE",
        aceSlotOverrideHint = "Ustawia materiał, markę, podtyp i kolor przez multiACE API.",
        aceClearOverride = "Usuń nadpisanie",
        aceEjectLock = "Blokada wysunięcia (Eject Lock)",
        aceBrandLabel = "Producent / marka",
        aceSubTypeLabel = "Podtyp (Basic, Matte...)",
        aceCustomMaterialLabel = "Własny materiał",
        aceHexColorLabel = "Kolor Hex"
    )
    "es" -> PrinterToolsStrings(
        bedMeshTitle = "Bed Mesh (Malla de cama)",
        bedMeshActive = "Activo",
        bedMeshEmpty = "Sin malla activa – inicia la calibración o carga un perfil.",
        bedMeshRange = "Rango",
        bedMeshCalibrate = "Calibrar",
        bedMeshClear = "Limpiar",
        bedMeshSaveAs = "Guardar perfil",
        bedMeshProfileName = "Nombre del perfil",
        calibrationTitle = "Calibración & Input Shaper",
        probeWizardBtn = "Prueba de papel (PROBE_CALIBRATE)",
        probeWizardTitle = "Calibración Z (Prueba de papel)",
        probeWizardHint = "1. Inicia PROBE_CALIBRATE.\n2. Ajusta la boquilla con TESTZ.\n3. Confirma ACCEPT y guarda SAVE_CONFIG.",
        screwsTiltBtn = "Tornillos cama (SCREWS_TILT)",
        inputShaperTitle = "Input Shaper",
        shaperCalibrateBtn = "Calibrar Shaper",
        moonrakerPowerTitle = "Energía Moonraker",
        lockedPrinting = "Bloqueado al imprimir",
        spoolmanTitle = "Spoolman (Bobina activa)",
        spoolmanNone = "Ninguna bobina seleccionada",
        spoolmanPick = "Elegir bobina",
        spoolmanClear = "Quitar",
        announcementsTitle = "Anuncios de Moonraker",
        dismissLabel = "Ocultar",
        systemAndUpdatesBtn = "Diagnóstico de unidades, servicios y actualizaciones",
        systemAndUpdatesTitle = "Diagnóstico de unidades, servicios y Update Manager",
        hostHealthTitle = "Estado del host",
        servicesTitle = "Servicios",
        updatesTitle = "Actualizaciones (Update Manager)",
        updateAllBtn = "Actualizar todo",
        updateBtn = "Actualizar",
        upToDate = "Actualizado",
        updateAvailable = "Actualización disponible",
        jobQueueTitle = "Cola de impresión",
        jobQueueEmpty = "Cola vacía",
        addToQueue = "A la cola",
        startQueue = "Iniciar cola",
        pauseQueue = "Pausar",
        clearQueue = "Vaciar",
        hiddenMacros = "Mostrar _macros",
        macroParamsTitle = "Parámetros de macro",
        runMacro = "Ejecutar macro",
        consoleHideTemps = "Ocultar estado/temp",
        consoleHistory = "Historial",
        hideBackups = "Ocultar copias",
        newFolder = "Nueva carpeta",
        folderNameLabel = "Nombre de carpeta",
        searchInFile = "Buscar en archivo...",
        metadataTime = "Tiempo est.",
        metadataLayer = "Altura de capa",
        metadataFilament = "Filamento",
        metadataTemps = "Temperaturas",
        freeLabel = "libre",
        fullUpdateStarted = "Actualización completa iniciada",
        updatingPrefix = "Actualizando",
        unitDiagnosticsTitle = "Diagnóstico de unidades",
        mcuUnitsTitle = "Unidades MCU de Klipper",
        mcuLoadLabel = "Carga MCU",
        mcuFreqLabel = "Frecuencia",
        mcuLatencyLabel = "Latencia (SRTT)",
        mcuTaskAvgLabel = "Tarea prom.",
        mcuBusErrorsLabel = "Errores de bus",
        mcuNoBusErrors = "Sin errores de bus",
        hostLoadLabel = "Carga (1m)",
        hostCoresLabel = "núcleos",
        throttleOkLabel = "Energía y temperatura OK",
        throttleAlertTitle = "Alerta de energía / throttling",
        throttleAlertDesc = "El host informa limitación térmica o bajo voltaje. Revisa fuente y refrigeración.",
        logsTitle = "Logs de Klipper / Moonraker",
        logEmpty = "El registro está vacío o no disponible.",
        timelapseTitle = "Timelapse (moonraker-timelapse)",
        timelapseEnabled = "Grabar timelapse",
        timelapseParkHead = "Aparcar cabezal",
        timelapseAutoRender = "Auto-render tras imprimir",
        timelapseRenderBtn = "Renderizar vídeo",
        timelapseSaved = "Timelapse guardado",
        timelapseRenderStarted = "Render de timelapse iniciado",
        chamberHeatersTitle = "Calentadores de cámara",
        pandaBreathTitle = "Panda Breath / DragonBreath",
        chamberTempLabel = "Cámara",
        ptcTempLabel = "Calentador PTC",
        filterTempLabel = "Filtro",
        fanReasonLabel = "Motivo del ventilador",
        humidityLabel = "Humedad",
        vocLabel = "VOC",
        heatingLabel = "Calentando",
        idleLabel = "Inactivo",
        faultLabel = "Fallo",
        inhibitedLabel = "Inhibido",
        resetFaultBtn = "Restablecer fallo",
        waitTempBtn = "Esperar (M191)",
        dryingLabel = "Secado",
        heaterPowerLabel = "Potencia",
        filterFanBtn = "Filtración (HEPA)",
        multiAceTitle = "Multi-ACE / Anycubic ACE Pro",
        aceDryerTitle = "Secador de filamento",
        aceDryerStart = "Iniciar secado",
        aceDryerStop = "Detener secado",
        aceDryerTemp = "Temp (°C)",
        aceDryerDuration = "Duración (min)",
        aceDryerRemaining = "Restante",
        aceFeedBtn = "Alimentar",
        aceRetractBtn = "Retraer",
        aceStopBtn = "Detener",
        aceParkBtn = "Cargar",
        aceFeedAssistBtn = "Asistir",
        aceFeedAssistStopBtn = "Asistir ✓",
        aceEmptySlot = "Vacío",
        aceReadySlot = "Listo",
        aceLoadedSlot = "Cargado",
        aceActiveHeadLabel = "Activo en cabezal",
        aceSwapInProgress = "Cambio en curso",
        aceSourceLabel = "ACE #{unit} #{slot}",
        feederSourceLabel = "Feeder",
        manualSourceLabel = "Manual",
        unloadDoingHint = "¡Retira el filamento manualmente del cabezal!",
        channelStateLoadFinish = "Cargado",
        channelStatePreloadFinish = "Precargado",
        channelStateWaitInsert = "Esperando filamento",
        channelStateUnloadDoing = "Descargando — tirar manualmente",
        aceAutoDryTitle = "Auto-secado (RH)",
        aceAutoDryEnable = "Activar auto-secado",
        aceAutoDryRhStart = "Inicio RH%",
        aceAutoDryRhEnd = "Fin RH%",
        aceAutoDryTemp = "Temp °C",
        aceAutoDryAddTime = "Extra (m)",
        aceAutoDryApply = "Aplicar",
        aceAutoDryRunning = "Auto-secado activo",
        aceSettingsTitle = "Ajustes de multiACE",
        aceModeLabel = "Modo de trabajo",
        aceModeNormal = "Normal (ACE desactivado)",
        aceModeSingle = "Single (compartido)",
        aceModeHead = "Head (1 bobina / cabezal)",
        aceModeMulti = "Multi (multicolor)",
        aceModeRebootHint = "Cambiar desde/hacia Normal requiere reiniciar la impresora.",
        aceModeLoadedWarn = "¡Hay filamento cargado en un cabezal! ¿Cambiar de modo igualmente?",
        aceHeadWiringTitle = "Asignación de cabezales (T0–T3)",
        aceManualHead = "Manual",
        aceTogglesTitle = "Comportamiento y opciones",
        aceToggleAirprint = "Detección Airprint",
        aceToggleQuadReplenish = "Auto-reposición (Quad Replenish)",
        aceToggleQuadFirst = "Preferir 1.ª ranura al reponer",
        aceTogglePaSync = "Sincronizar Pressure Advance",
        aceTogglePickupCleaning = "Limpieza al recoger cabezal",
        aceToggleRememberFilament = "Recordar filamento tras reinicio",
        aceToggleConfirmCommands = "Confirmar comandos",
        acePurgeTitle = "Ajustes de purga (Purge)",
        acePurgeMatrix = "Matriz de purga (según color)",
        acePurgeScale = "Escala (%)",
        acePurgeFloor = "Mín (mm)",
        acePurgeCap = "Máx (mm)",
        acePurgeApply = "Guardar Purge",
        acePurgeDefaults = "Por defecto",
        acePreflightCopiesTitle = "Copias Preflight",
        acePreflightMaxCopies = "Máx. copias",
        acePreflightStrict = "Coincidencia estricta",
        aceEditSlotTitle = "Editar ranura ACE",
        aceSlotOverrideHint = "Configura material, marca, subtipo y color mediante multiACE API.",
        aceClearOverride = "Borrar override",
        aceEjectLock = "Bloqueo de expulsión (Eject Lock)",
        aceBrandLabel = "Marca / fabricante",
        aceSubTypeLabel = "Subtipo (Basic, Matte...)",
        aceCustomMaterialLabel = "Material personalizado",
        aceHexColorLabel = "Color Hex"
    )
    "fr" -> PrinterToolsStrings(
        bedMeshTitle = "Bed Mesh (Maillage plateau)",
        bedMeshActive = "Actif",
        bedMeshEmpty = "Aucun maillage actif – lancez la calibration ou chargez un profil.",
        bedMeshRange = "Écart",
        bedMeshCalibrate = "Calibrer",
        bedMeshClear = "Effacer",
        bedMeshSaveAs = "Enregistrer profil",
        bedMeshProfileName = "Nom du profil",
        calibrationTitle = "Calibration & Input Shaper",
        probeWizardBtn = "Test papier (PROBE_CALIBRATE)",
        probeWizardTitle = "Calibration Z (Test papier)",
        probeWizardHint = "1. Lancez PROBE_CALIBRATE.\n2. Ajustez la buse avec TESTZ.\n3. Validez ACCEPT puis SAVE_CONFIG.",
        screwsTiltBtn = "Vis du plateau (SCREWS_TILT)",
        inputShaperTitle = "Input Shaper",
        shaperCalibrateBtn = "Calibrer Shaper",
        moonrakerPowerTitle = "Alimentation Moonraker",
        lockedPrinting = "Verrouillé pendant l'impression",
        spoolmanTitle = "Spoolman (Bobine active)",
        spoolmanNone = "Aucune bobine sélectionnée",
        spoolmanPick = "Choisir bobine",
        spoolmanClear = "Retirer",
        announcementsTitle = "Annonces Moonraker",
        dismissLabel = "Masquer",
        systemAndUpdatesBtn = "Diagnostic des unités, services & mises à jour",
        systemAndUpdatesTitle = "Diagnostic des unités, services & Update Manager",
        hostHealthTitle = "État de l'hôte",
        servicesTitle = "Services",
        updatesTitle = "Mises à jour (Update Manager)",
        updateAllBtn = "Tout mettre à jour",
        updateBtn = "Mettre à jour",
        upToDate = "À jour",
        updateAvailable = "Mise à jour disponible",
        jobQueueTitle = "File d'impression",
        jobQueueEmpty = "La file est vide",
        addToQueue = "À la file",
        startQueue = "Démarrer file",
        pauseQueue = "Pause",
        clearQueue = "Vider",
        hiddenMacros = "Afficher _macros",
        macroParamsTitle = "Paramètres macro",
        runMacro = "Lancer macro",
        consoleHideTemps = "Masquer état/temp",
        consoleHistory = "Historique",
        hideBackups = "Masquer sauvegardes",
        newFolder = "Nouveau dossier",
        folderNameLabel = "Nom du dossier",
        searchInFile = "Chercher dans le fichier...",
        metadataTime = "Temps est.",
        metadataLayer = "Hauteur couche",
        metadataFilament = "Filament",
        metadataTemps = "Températures",
        freeLabel = "libre",
        fullUpdateStarted = "Mise à jour complète lancée",
        updatingPrefix = "Mise à jour",
        unitDiagnosticsTitle = "Diagnostic des unités",
        mcuUnitsTitle = "Unités MCU Klipper",
        mcuLoadLabel = "Charge MCU",
        mcuFreqLabel = "Fréquence",
        mcuLatencyLabel = "Latence (SRTT)",
        mcuTaskAvgLabel = "Tâche moy.",
        mcuBusErrorsLabel = "Erreurs bus",
        mcuNoBusErrors = "Aucune erreur de bus",
        hostLoadLabel = "Charge (1m)",
        hostCoresLabel = "cœurs",
        throttleOkLabel = "Alimentation & refroidissement OK",
        throttleAlertTitle = "Alerte alimentation / throttling",
        throttleAlertDesc = "L'hôte signale une sous-tension ou limitation thermique. Vérifiez l'alimentation.",
        logsTitle = "Journaux Klipper / Moonraker",
        logEmpty = "Journal vide ou indisponible.",
        timelapseTitle = "Timelapse (moonraker-timelapse)",
        timelapseEnabled = "Enregistrer timelapse",
        timelapseParkHead = "Parquer la tête",
        timelapseAutoRender = "Auto-rendu après impression",
        timelapseRenderBtn = "Rendre la vidéo",
        timelapseSaved = "Timelapse enregistré",
        timelapseRenderStarted = "Rendu timelapse lancé",
        chamberHeatersTitle = "Chauffages de chambre",
        pandaBreathTitle = "Panda Breath / DragonBreath",
        chamberTempLabel = "Chambre",
        ptcTempLabel = "Chauffage PTC",
        filterTempLabel = "Filtre",
        fanReasonLabel = "Raison ventilateur",
        humidityLabel = "Humidité",
        vocLabel = "COV",
        heatingLabel = "Chauffe",
        idleLabel = "Veille",
        faultLabel = "Défaut",
        inhibitedLabel = "Inhibé",
        resetFaultBtn = "Réinitialiser défaut",
        waitTempBtn = "Attendre (M191)",
        dryingLabel = "Séchage",
        heaterPowerLabel = "Puissance",
        filterFanBtn = "Filtration (HEPA)",
        multiAceTitle = "Multi-ACE / Anycubic ACE Pro",
        aceDryerTitle = "Sécheur de filament",
        aceDryerStart = "Démarrer séchage",
        aceDryerStop = "Arrêter séchage",
        aceDryerTemp = "Temp (°C)",
        aceDryerDuration = "Durée (min)",
        aceDryerRemaining = "Restant",
        aceFeedBtn = "Alimenter",
        aceRetractBtn = "Rétracter",
        aceStopBtn = "Stop",
        aceParkBtn = "Charger",
        aceFeedAssistBtn = "Assist.",
        aceFeedAssistStopBtn = "Assist. ✓",
        aceEmptySlot = "Vide",
        aceReadySlot = "Prêt",
        aceLoadedSlot = "Chargé",
        aceActiveHeadLabel = "Actif dans tête",
        aceSwapInProgress = "Changement en cours",
        aceSourceLabel = "ACE #{unit} #{slot}",
        feederSourceLabel = "Feeder",
        manualSourceLabel = "Manuel",
        unloadDoingHint = "Retirez le filament manuellement de la tête !",
        channelStateLoadFinish = "Chargé",
        channelStatePreloadFinish = "Préchargé",
        channelStateWaitInsert = "En attente d'insertion",
        channelStateUnloadDoing = "Déchargement — tirer manuellement",
        aceAutoDryTitle = "Séchage auto (RH)",
        aceAutoDryEnable = "Activer séchage auto",
        aceAutoDryRhStart = "Début RH%",
        aceAutoDryRhEnd = "Fin RH%",
        aceAutoDryTemp = "Temp °C",
        aceAutoDryAddTime = "Ajout (m)",
        aceAutoDryApply = "Appliquer",
        aceAutoDryRunning = "Séchage auto actif",
        aceSettingsTitle = "Paramètres multiACE",
        aceModeLabel = "Mode de fonctionnement",
        aceModeNormal = "Normal (ACE désactivé)",
        aceModeSingle = "Single (partagé)",
        aceModeHead = "Head (1 bobine / tête)",
        aceModeMulti = "Multi (multicolore)",
        aceModeRebootHint = "Passer vers/depuis Normal nécessite un redémarrage de l'imprimante.",
        aceModeLoadedWarn = "Un filament est chargé dans une tête ! Changer de mode quand même ?",
        aceHeadWiringTitle = "Affectation des têtes (T0–T3)",
        aceManualHead = "Manuel",
        aceTogglesTitle = "Options et comportement",
        aceToggleAirprint = "Détection Airprint",
        aceToggleQuadReplenish = "Réapprovisionnement auto (Quad Replenish)",
        aceToggleQuadFirst = "Préférer le 1er slot au réapprovisionnement",
        aceTogglePaSync = "Sync Pressure Advance",
        aceTogglePickupCleaning = "Nettoyage à la prise de tête",
        aceToggleRememberFilament = "Mémoriser le filament",
        aceToggleConfirmCommands = "Confirmer les commandes",
        acePurgeTitle = "Paramètres de purge",
        acePurgeMatrix = "Matrice de purge (couleur)",
        acePurgeScale = "Échelle (%)",
        acePurgeFloor = "Min (mm)",
        acePurgeCap = "Max (mm)",
        acePurgeApply = "Enregistrer Purge",
        acePurgeDefaults = "Par défaut",
        acePreflightCopiesTitle = "Copies Preflight",
        acePreflightMaxCopies = "Copies max",
        acePreflightStrict = "Correspondance stricte",
        aceEditSlotTitle = "Modifier le slot ACE",
        aceSlotOverrideHint = "Définit matériau, marque, sous-type et couleur via l'API multiACE.",
        aceClearOverride = "Effacer override",
        aceEjectLock = "Verrou d'éjection (Eject Lock)",
        aceBrandLabel = "Marque / fabricant",
        aceSubTypeLabel = "Sous-type (Basic, Matte...)",
        aceCustomMaterialLabel = "Matériau personnalisé",
        aceHexColorLabel = "Couleur Hex"
    )
    "zh" -> PrinterToolsStrings(
        bedMeshTitle = "热床网格 (Bed Mesh)",
        bedMeshActive = "已激活",
        bedMeshEmpty = "暂无激活网格 – 请运行校准或加载已保存的配置。",
        bedMeshRange = "极差",
        bedMeshCalibrate = "校准",
        bedMeshClear = "清除",
        bedMeshSaveAs = "保存配置",
        bedMeshProfileName = "配置名称",
        calibrationTitle = "校准与共振补偿",
        probeWizardBtn = "纸张测试 (PROBE_CALIBRATE)",
        probeWizardTitle = "Z 轴校准 (纸张测试)",
        probeWizardHint = "1. 启动 PROBE_CALIBRATE。\n2. 使用 TESTZ 微调喷嘴高度。\n3. 确认 ACCEPT 并执行 SAVE_CONFIG。",
        screwsTiltBtn = "调平螺丝 (SCREWS_TILT)",
        inputShaperTitle = "共振补偿 (Input Shaper)",
        shaperCalibrateBtn = "校准 Shaper",
        moonrakerPowerTitle = "Moonraker 电源设备",
        lockedPrinting = "打印期间已锁定",
        spoolmanTitle = "Spoolman (当前料盘)",
        spoolmanNone = "未选择料盘",
        spoolmanPick = "选择料盘",
        spoolmanClear = "取消",
        announcementsTitle = "Moonraker 公告",
        dismissLabel = "隐藏",
        systemAndUpdatesBtn = "设备诊断、服务与更新",
        systemAndUpdatesTitle = "设备诊断、服务与 Update Manager",
        hostHealthTitle = "主机状态",
        servicesTitle = "服务",
        updatesTitle = "更新 (Update Manager)",
        updateAllBtn = "全部更新",
        updateBtn = "更新",
        upToDate = "已是最新",
        updateAvailable = "有可用更新",
        jobQueueTitle = "打印队列",
        jobQueueEmpty = "队列为空",
        addToQueue = "加入队列",
        startQueue = "开始队列",
        pauseQueue = "暂停",
        clearQueue = "清空",
        hiddenMacros = "显示 _宏",
        macroParamsTitle = "宏参数",
        runMacro = "运行宏",
        consoleHideTemps = "隐藏状态/温度",
        consoleHistory = "历史",
        hideBackups = "隐藏备份",
        newFolder = "新建文件夹",
        folderNameLabel = "文件夹名称",
        searchInFile = "在文件中搜索...",
        metadataTime = "预计耗时",
        metadataLayer = "层高",
        metadataFilament = "耗材",
        metadataTemps = "温度",
        freeLabel = "可用",
        fullUpdateStarted = "已开始全部更新",
        updatingPrefix = "正在更新",
        unitDiagnosticsTitle = "设备诊断",
        mcuUnitsTitle = "Klipper MCU 单元",
        mcuLoadLabel = "MCU 负载",
        mcuFreqLabel = "频率",
        mcuLatencyLabel = "延迟 (SRTT)",
        mcuTaskAvgLabel = "平均任务",
        mcuBusErrorsLabel = "总线错误",
        mcuNoBusErrors = "总线无错误",
        hostLoadLabel = "负载 (1m)",
        hostCoresLabel = "核",
        throttleOkLabel = "供电与散热正常",
        throttleAlertTitle = "供电 / 降频警告 (Throttle)",
        throttleAlertDesc = "主机报告降频或欠压。请检查电源适配器与散热。",
        logsTitle = "Klipper / Moonraker 日志",
        logEmpty = "日志为空或不可用。",
        timelapseTitle = "延时摄影 (moonraker-timelapse)",
        timelapseEnabled = "录制延时摄影",
        timelapseParkHead = "停靠打印头",
        timelapseAutoRender = "打印后自动渲染",
        timelapseRenderBtn = "渲染视频",
        timelapseSaved = "延时摄影设置已保存",
        timelapseRenderStarted = "已开始渲染延时摄影",
        chamberHeatersTitle = "腔体加热器",
        pandaBreathTitle = "Panda Breath / DragonBreath",
        chamberTempLabel = "腔体",
        ptcTempLabel = "PTC 加热",
        filterTempLabel = "过滤",
        fanReasonLabel = "风扇原因",
        humidityLabel = "湿度",
        vocLabel = "VOC",
        heatingLabel = "加热中",
        idleLabel = "待机",
        faultLabel = "故障",
        inhibitedLabel = "已禁止",
        resetFaultBtn = "重置故障",
        waitTempBtn = "等待 (M191)",
        dryingLabel = "烘干",
        heaterPowerLabel = "功率",
        filterFanBtn = "空气过滤 (HEPA)",
        multiAceTitle = "Multi-ACE / 纵维立方 ACE Pro",
        aceDryerTitle = "耗材烘干机",
        aceDryerStart = "开始烘干",
        aceDryerStop = "停止烘干",
        aceDryerTemp = "温度 (°C)",
        aceDryerDuration = "时长 (分钟)",
        aceDryerRemaining = "剩余",
        aceFeedBtn = "进料",
        aceRetractBtn = "退料",
        aceStopBtn = "停止",
        aceParkBtn = "送至喷头",
        aceFeedAssistBtn = "辅助",
        aceFeedAssistStopBtn = "辅助 ✓",
        aceEmptySlot = "空",
        aceReadySlot = "就绪",
        aceLoadedSlot = "已加载",
        aceActiveHeadLabel = "当前喷头",
        aceSwapInProgress = "换料进行中",
        aceSourceLabel = "ACE #{unit} #{slot}",
        feederSourceLabel = "送料器",
        manualSourceLabel = "手动",
        unloadDoingHint = "请手动将耗材从打印头中拔出！",
        channelStateLoadFinish = "已加载",
        channelStatePreloadFinish = "已预载",
        channelStateWaitInsert = "等待插入",
        channelStateUnloadDoing = "退料中 — 请手动拔出",
        aceAutoDryTitle = "自动烘干 (RH)",
        aceAutoDryEnable = "启用自动烘干",
        aceAutoDryRhStart = "启动湿度%",
        aceAutoDryRhEnd = "停止湿度%",
        aceAutoDryTemp = "温度 °C",
        aceAutoDryAddTime = "延时(分)",
        aceAutoDryApply = "应用",
        aceAutoDryRunning = "自动烘干运行中",
        aceSettingsTitle = "multiACE 设置",
        aceModeLabel = "运行模式",
        aceModeNormal = "Normal（关闭 ACE）",
        aceModeSingle = "Single（共享通道）",
        aceModeHead = "Head（每喷头1卷）",
        aceModeMulti = "Multi（多色切换）",
        aceModeRebootHint = "切入或切出 Normal 模式需要重启打印机；其余模式可实时切换。",
        aceModeLoadedWarn = "当前喷头内已加载耗材，仍要切换模式吗？",
        aceHeadWiringTitle = "喷头连接 (T0–T3)",
        aceManualHead = "手动",
        aceTogglesTitle = "功能与行为",
        aceToggleAirprint = "空打检测 (Airprint)",
        aceToggleQuadReplenish = "自动续料 (Quad Replenish)",
        aceToggleQuadFirst = "续料优先使用第1槽位",
        aceTogglePaSync = "同步 Pressure Advance",
        aceTogglePickupCleaning = "取头后清理喷嘴",
        aceToggleRememberFilament = "重启后记住耗材",
        aceToggleConfirmCommands = "指令确认",
        acePurgeTitle = "换色冲刷设置 (Purge)",
        acePurgeMatrix = "冲刷矩阵（按色差）",
        acePurgeScale = "比例 (%)",
        acePurgeFloor = "下限 (mm)",
        acePurgeCap = "上限 (mm)",
        acePurgeApply = "保存冲刷",
        acePurgeDefaults = "恢复默认",
        acePreflightCopiesTitle = "预检复制限制",
        acePreflightMaxCopies = "最大复制数",
        acePreflightStrict = "严格匹配",
        aceEditSlotTitle = "编辑 ACE 槽位",
        aceSlotOverrideHint = "通过 multiACE 接口覆盖材质、品牌、子类型和颜色。",
        aceClearOverride = "清除覆盖",
        aceEjectLock = "退料锁定 (Eject Lock)",
        aceBrandLabel = "品牌 / 厂商",
        aceSubTypeLabel = "子类型 (Basic, Matte...)",
        aceCustomMaterialLabel = "自定义材质",
        aceHexColorLabel = "十六进制颜色"
    )
    else -> PrinterToolsStrings(
        bedMeshTitle = "Bed Mesh",
        bedMeshActive = "Active",
        bedMeshEmpty = "No active mesh – run calibration or load a saved profile.",
        bedMeshRange = "Variance",
        bedMeshCalibrate = "Calibrate",
        bedMeshClear = "Clear",
        bedMeshSaveAs = "Save profile",
        bedMeshProfileName = "Profile name",
        calibrationTitle = "Calibration & Input Shaper",
        probeWizardBtn = "Paper Test (PROBE_CALIBRATE)",
        probeWizardTitle = "Z Calibration (Paper Test)",
        probeWizardHint = "1. Start PROBE_CALIBRATE.\n2. Fine-tune nozzle height using TESTZ.\n3. Confirm ACCEPT and SAVE_CONFIG.",
        screwsTiltBtn = "Bed Screws (SCREWS_TILT)",
        inputShaperTitle = "Input Shaper",
        shaperCalibrateBtn = "Calibrate Shaper",
        moonrakerPowerTitle = "Moonraker Power Devices",
        lockedPrinting = "Locked while printing",
        spoolmanTitle = "Spoolman (Active Spool)",
        spoolmanNone = "No spool selected",
        spoolmanPick = "Select spool",
        spoolmanClear = "Unset",
        announcementsTitle = "Moonraker Announcements",
        dismissLabel = "Dismiss",
        systemAndUpdatesBtn = "Unit Diagnostics, Services & Updates",
        systemAndUpdatesTitle = "Unit Diagnostics, Services & Update Manager",
        hostHealthTitle = "Host Health",
        servicesTitle = "Services",
        updatesTitle = "Updates (Update Manager)",
        updateAllBtn = "Update All",
        updateBtn = "Update",
        upToDate = "Up to date",
        updateAvailable = "Update available",
        jobQueueTitle = "Job Queue",
        jobQueueEmpty = "Queue is empty",
        addToQueue = "Add to Queue",
        startQueue = "Start Queue",
        pauseQueue = "Pause",
        clearQueue = "Clear",
        hiddenMacros = "Show _macros",
        macroParamsTitle = "Macro Parameters",
        runMacro = "Run Macro",
        consoleHideTemps = "Hide status/temps",
        consoleHistory = "History",
        hideBackups = "Hide backups",
        newFolder = "New folder",
        folderNameLabel = "Folder name",
        searchInFile = "Search in file...",
        metadataTime = "Est. time",
        metadataLayer = "Layer height",
        metadataFilament = "Filament",
        metadataTemps = "Temps",
        freeLabel = "free",
        fullUpdateStarted = "Full update started",
        updatingPrefix = "Updating",
        unitDiagnosticsTitle = "Unit Diagnostics",
        mcuUnitsTitle = "Klipper MCU Units",
        mcuLoadLabel = "MCU Load",
        mcuFreqLabel = "Clock",
        mcuLatencyLabel = "Latency (SRTT)",
        mcuTaskAvgLabel = "Task avg",
        mcuBusErrorsLabel = "Bus errors",
        mcuNoBusErrors = "No bus errors",
        hostLoadLabel = "Load (1m)",
        hostCoresLabel = "cores",
        throttleOkLabel = "Power & thermal OK",
        throttleAlertTitle = "Power / Thermal Throttle Warning",
        throttleAlertDesc = "Host reports throttling or under-voltage. Check PSU and cooling.",
        logsTitle = "Klipper / Moonraker Logs",
        logEmpty = "Log is empty or unavailable.",
        timelapseTitle = "Timelapse (moonraker-timelapse)",
        timelapseEnabled = "Record timelapse",
        timelapseParkHead = "Park toolhead",
        timelapseAutoRender = "Auto-render after print",
        timelapseRenderBtn = "Render video",
        timelapseSaved = "Timelapse settings saved",
        timelapseRenderStarted = "Timelapse render started",
        chamberHeatersTitle = "Chamber Heaters",
        pandaBreathTitle = "Panda Breath / DragonBreath",
        chamberTempLabel = "Chamber",
        ptcTempLabel = "PTC Heater",
        filterTempLabel = "Filter",
        fanReasonLabel = "Fan reason",
        humidityLabel = "Humidity",
        vocLabel = "VOC",
        heatingLabel = "Heating",
        idleLabel = "Idle",
        faultLabel = "Fault",
        inhibitedLabel = "Inhibited",
        resetFaultBtn = "Reset Fault",
        waitTempBtn = "Wait (M191)",
        dryingLabel = "Drying",
        heaterPowerLabel = "Power",
        filterFanBtn = "Filtration (HEPA)",
        multiAceTitle = "Multi-ACE / Anycubic ACE Pro",
        aceDryerTitle = "Filament Dryer",
        aceDryerStart = "Start drying",
        aceDryerStop = "Stop drying",
        aceDryerTemp = "Temp (°C)",
        aceDryerDuration = "Duration (min)",
        aceDryerRemaining = "Remaining",
        aceFeedBtn = "Feed",
        aceRetractBtn = "Retract",
        aceStopBtn = "Stop",
        aceParkBtn = "Park",
        aceFeedAssistBtn = "Assist",
        aceFeedAssistStopBtn = "Assist ✓",
        aceEmptySlot = "Empty",
        aceReadySlot = "Ready",
        aceLoadedSlot = "Loaded",
        aceActiveHeadLabel = "Active in head",
        aceSwapInProgress = "Swap in progress",
        aceSourceLabel = "ACE #{unit} #{slot}",
        feederSourceLabel = "Feeder",
        manualSourceLabel = "Manual",
        unloadDoingHint = "Pull the filament out of the toolhead manually!",
        channelStateLoadFinish = "Loaded",
        channelStatePreloadFinish = "Preloaded",
        channelStateWaitInsert = "Wait insert",
        channelStateUnloadDoing = "Unloading — pull manually",
        aceAutoDryTitle = "Auto-Dry (RH)",
        aceAutoDryEnable = "Enable auto-dry",
        aceAutoDryRhStart = "Start RH%",
        aceAutoDryRhEnd = "Stop RH%",
        aceAutoDryTemp = "Temp °C",
        aceAutoDryAddTime = "Add (m)",
        aceAutoDryApply = "Apply",
        aceAutoDryRunning = "Auto-dry active",
        aceSettingsTitle = "multiACE Settings",
        aceModeLabel = "Run mode",
        aceModeNormal = "Normal (ACE off)",
        aceModeSingle = "Single (shared)",
        aceModeHead = "Head (1 spool / head)",
        aceModeMulti = "Multi (multicolor)",
        aceModeRebootHint = "Switching to/from Normal requires a printer reboot. Head/Multi/Single switch live.",
        aceModeLoadedWarn = "Filament is currently loaded in a toolhead! Switch mode anyway?",
        aceHeadWiringTitle = "Head wiring (T0–T3)",
        aceManualHead = "Manual",
        aceTogglesTitle = "Behavior & options",
        aceToggleAirprint = "Airprint detection",
        aceToggleQuadReplenish = "Auto replenish (Quad Replenish)",
        aceToggleQuadFirst = "Prefer first slot on replenish",
        aceTogglePaSync = "Pressure Advance sync",
        aceTogglePickupCleaning = "Pickup cleaning",
        aceToggleRememberFilament = "Remember head filament",
        aceToggleConfirmCommands = "Confirm commands",
        acePurgeTitle = "Purge settings",
        acePurgeMatrix = "Purge matrix (color delta)",
        acePurgeScale = "Scale (%)",
        acePurgeFloor = "Floor (mm)",
        acePurgeCap = "Cap (mm)",
        acePurgeApply = "Save Purge",
        acePurgeDefaults = "Defaults",
        acePreflightCopiesTitle = "Preflight copies",
        acePreflightMaxCopies = "Max copies",
        acePreflightStrict = "Strict matching",
        aceEditSlotTitle = "Edit ACE slot",
        aceSlotOverrideHint = "Sets material, brand, subtype, and color via multiACE slot-override API.",
        aceClearOverride = "Clear override",
        aceEjectLock = "Eject Lock",
        aceBrandLabel = "Brand / vendor",
        aceSubTypeLabel = "Subtype (Basic, Matte...)",
        aceCustomMaterialLabel = "Custom material",
        aceHexColorLabel = "Hex color"
    )
}

internal fun printerToolsDefaultStringsMap(isCzech: Boolean): Map<String, String> {
    val d = printerToolsDefaultStrings(isCzech)
    return linkedMapOf(
        "bedMeshTitle" to d.bedMeshTitle,
        "bedMeshActive" to d.bedMeshActive,
        "bedMeshEmpty" to d.bedMeshEmpty,
        "bedMeshRange" to d.bedMeshRange,
        "bedMeshCalibrate" to d.bedMeshCalibrate,
        "bedMeshClear" to d.bedMeshClear,
        "bedMeshSaveAs" to d.bedMeshSaveAs,
        "bedMeshProfileName" to d.bedMeshProfileName,
        "calibrationTitle" to d.calibrationTitle,
        "probeWizardBtn" to d.probeWizardBtn,
        "probeWizardTitle" to d.probeWizardTitle,
        "probeWizardHint" to d.probeWizardHint,
        "screwsTiltBtn" to d.screwsTiltBtn,
        "inputShaperTitle" to d.inputShaperTitle,
        "shaperCalibrateBtn" to d.shaperCalibrateBtn,
        "moonrakerPowerTitle" to d.moonrakerPowerTitle,
        "lockedPrinting" to d.lockedPrinting,
        "spoolmanTitle" to d.spoolmanTitle,
        "spoolmanNone" to d.spoolmanNone,
        "spoolmanPick" to d.spoolmanPick,
        "spoolmanClear" to d.spoolmanClear,
        "announcementsTitle" to d.announcementsTitle,
        "dismissLabel" to d.dismissLabel,
        "systemAndUpdatesBtn" to d.systemAndUpdatesBtn,
        "systemAndUpdatesTitle" to d.systemAndUpdatesTitle,
        "hostHealthTitle" to d.hostHealthTitle,
        "servicesTitle" to d.servicesTitle,
        "updatesTitle" to d.updatesTitle,
        "updateAllBtn" to d.updateAllBtn,
        "updateBtn" to d.updateBtn,
        "upToDate" to d.upToDate,
        "updateAvailable" to d.updateAvailable,
        "jobQueueTitle" to d.jobQueueTitle,
        "jobQueueEmpty" to d.jobQueueEmpty,
        "addToQueue" to d.addToQueue,
        "startQueue" to d.startQueue,
        "pauseQueue" to d.pauseQueue,
        "clearQueue" to d.clearQueue,
        "hiddenMacros" to d.hiddenMacros,
        "macroParamsTitle" to d.macroParamsTitle,
        "runMacro" to d.runMacro,
        "consoleHideTemps" to d.consoleHideTemps,
        "consoleHistory" to d.consoleHistory,
        "hideBackups" to d.hideBackups,
        "newFolder" to d.newFolder,
        "folderNameLabel" to d.folderNameLabel,
        "searchInFile" to d.searchInFile,
        "metadataTime" to d.metadataTime,
        "metadataLayer" to d.metadataLayer,
        "metadataFilament" to d.metadataFilament,
        "metadataTemps" to d.metadataTemps,
        "freeLabel" to d.freeLabel,
        "fullUpdateStarted" to d.fullUpdateStarted,
        "updatingPrefix" to d.updatingPrefix,
        "unitDiagnosticsTitle" to d.unitDiagnosticsTitle,
        "mcuUnitsTitle" to d.mcuUnitsTitle,
        "mcuLoadLabel" to d.mcuLoadLabel,
        "mcuFreqLabel" to d.mcuFreqLabel,
        "mcuLatencyLabel" to d.mcuLatencyLabel,
        "mcuTaskAvgLabel" to d.mcuTaskAvgLabel,
        "mcuBusErrorsLabel" to d.mcuBusErrorsLabel,
        "mcuNoBusErrors" to d.mcuNoBusErrors,
        "hostLoadLabel" to d.hostLoadLabel,
        "hostCoresLabel" to d.hostCoresLabel,
        "throttleOkLabel" to d.throttleOkLabel,
        "throttleAlertTitle" to d.throttleAlertTitle,
        "throttleAlertDesc" to d.throttleAlertDesc,
        "logsTitle" to d.logsTitle,
        "logEmpty" to d.logEmpty,
        "timelapseTitle" to d.timelapseTitle,
        "timelapseEnabled" to d.timelapseEnabled,
        "timelapseParkHead" to d.timelapseParkHead,
        "timelapseAutoRender" to d.timelapseAutoRender,
        "timelapseRenderBtn" to d.timelapseRenderBtn,
        "timelapseSaved" to d.timelapseSaved,
        "timelapseRenderStarted" to d.timelapseRenderStarted,
        "chamberHeatersTitle" to d.chamberHeatersTitle,
        "pandaBreathTitle" to d.pandaBreathTitle,
        "chamberTempLabel" to d.chamberTempLabel,
        "ptcTempLabel" to d.ptcTempLabel,
        "filterTempLabel" to d.filterTempLabel,
        "fanReasonLabel" to d.fanReasonLabel,
        "humidityLabel" to d.humidityLabel,
        "vocLabel" to d.vocLabel,
        "heatingLabel" to d.heatingLabel,
        "idleLabel" to d.idleLabel,
        "faultLabel" to d.faultLabel,
        "inhibitedLabel" to d.inhibitedLabel,
        "resetFaultBtn" to d.resetFaultBtn,
        "waitTempBtn" to d.waitTempBtn,
        "dryingLabel" to d.dryingLabel,
        "heaterPowerLabel" to d.heaterPowerLabel,
        "filterFanBtn" to d.filterFanBtn,
        "multiAceTitle" to d.multiAceTitle,
        "aceDryerTitle" to d.aceDryerTitle,
        "aceDryerStart" to d.aceDryerStart,
        "aceDryerStop" to d.aceDryerStop,
        "aceDryerTemp" to d.aceDryerTemp,
        "aceDryerDuration" to d.aceDryerDuration,
        "aceDryerRemaining" to d.aceDryerRemaining,
        "aceFeedBtn" to d.aceFeedBtn,
        "aceRetractBtn" to d.aceRetractBtn,
        "aceStopBtn" to d.aceStopBtn,
        "aceParkBtn" to d.aceParkBtn,
        "aceFeedAssistBtn" to d.aceFeedAssistBtn,
        "aceFeedAssistStopBtn" to d.aceFeedAssistStopBtn,
        "aceEmptySlot" to d.aceEmptySlot,
        "aceReadySlot" to d.aceReadySlot,
        "aceLoadedSlot" to d.aceLoadedSlot,
        "aceActiveHeadLabel" to d.aceActiveHeadLabel,
        "aceSwapInProgress" to d.aceSwapInProgress,
        "aceSourceLabel" to d.aceSourceLabel,
        "feederSourceLabel" to d.feederSourceLabel,
        "manualSourceLabel" to d.manualSourceLabel,
        "unloadDoingHint" to d.unloadDoingHint,
        "channelStateLoadFinish" to d.channelStateLoadFinish,
        "channelStatePreloadFinish" to d.channelStatePreloadFinish,
        "channelStateWaitInsert" to d.channelStateWaitInsert,
        "channelStateUnloadDoing" to d.channelStateUnloadDoing,
        "aceAutoDryTitle" to d.aceAutoDryTitle,
        "aceAutoDryEnable" to d.aceAutoDryEnable,
        "aceAutoDryRhStart" to d.aceAutoDryRhStart,
        "aceAutoDryRhEnd" to d.aceAutoDryRhEnd,
        "aceAutoDryTemp" to d.aceAutoDryTemp,
        "aceAutoDryAddTime" to d.aceAutoDryAddTime,
        "aceAutoDryApply" to d.aceAutoDryApply,
        "aceAutoDryRunning" to d.aceAutoDryRunning,
        "aceSettingsTitle" to d.aceSettingsTitle,
        "aceModeLabel" to d.aceModeLabel,
        "aceModeNormal" to d.aceModeNormal,
        "aceModeSingle" to d.aceModeSingle,
        "aceModeHead" to d.aceModeHead,
        "aceModeMulti" to d.aceModeMulti,
        "aceModeRebootHint" to d.aceModeRebootHint,
        "aceModeLoadedWarn" to d.aceModeLoadedWarn,
        "aceHeadWiringTitle" to d.aceHeadWiringTitle,
        "aceManualHead" to d.aceManualHead,
        "aceTogglesTitle" to d.aceTogglesTitle,
        "aceToggleAirprint" to d.aceToggleAirprint,
        "aceToggleQuadReplenish" to d.aceToggleQuadReplenish,
        "aceToggleQuadFirst" to d.aceToggleQuadFirst,
        "aceTogglePaSync" to d.aceTogglePaSync,
        "aceTogglePickupCleaning" to d.aceTogglePickupCleaning,
        "aceToggleRememberFilament" to d.aceToggleRememberFilament,
        "aceToggleConfirmCommands" to d.aceToggleConfirmCommands,
        "acePurgeTitle" to d.acePurgeTitle,
        "acePurgeMatrix" to d.acePurgeMatrix,
        "acePurgeScale" to d.acePurgeScale,
        "acePurgeFloor" to d.acePurgeFloor,
        "acePurgeCap" to d.acePurgeCap,
        "acePurgeApply" to d.acePurgeApply,
        "acePurgeDefaults" to d.acePurgeDefaults,
        "acePreflightCopiesTitle" to d.acePreflightCopiesTitle,
        "acePreflightMaxCopies" to d.acePreflightMaxCopies,
        "acePreflightStrict" to d.acePreflightStrict,
        "aceEditSlotTitle" to d.aceEditSlotTitle,
        "aceSlotOverrideHint" to d.aceSlotOverrideHint,
        "aceClearOverride" to d.aceClearOverride,
        "aceEjectLock" to d.aceEjectLock,
        "aceBrandLabel" to d.aceBrandLabel,
        "aceSubTypeLabel" to d.aceSubTypeLabel,
        "aceCustomMaterialLabel" to d.aceCustomMaterialLabel,
        "aceHexColorLabel" to d.aceHexColorLabel
    )
}

@Composable
internal fun rememberPrinterToolsStrings(): PrinterToolsStrings {
    val s = LocalStrings.current
    val extra = LocalExtraStrings.current
    return remember(s.tabPrinter, extra) {
        val base = printerToolsDefaultStringsForLang(detectPrinterToolsLang(s.tabPrinter))
        if (extra.isEmpty()) return@remember base
        fun g(k: String, fb: String): String = extra[k]?.takeIf { it.isNotEmpty() } ?: fb
        PrinterToolsStrings(
            bedMeshTitle = g("bedMeshTitle", base.bedMeshTitle),
            bedMeshActive = g("bedMeshActive", base.bedMeshActive),
            bedMeshEmpty = g("bedMeshEmpty", base.bedMeshEmpty),
            bedMeshRange = g("bedMeshRange", base.bedMeshRange),
            bedMeshCalibrate = g("bedMeshCalibrate", base.bedMeshCalibrate),
            bedMeshClear = g("bedMeshClear", base.bedMeshClear),
            bedMeshSaveAs = g("bedMeshSaveAs", base.bedMeshSaveAs),
            bedMeshProfileName = g("bedMeshProfileName", base.bedMeshProfileName),
            calibrationTitle = g("calibrationTitle", base.calibrationTitle),
            probeWizardBtn = g("probeWizardBtn", base.probeWizardBtn),
            probeWizardTitle = g("probeWizardTitle", base.probeWizardTitle),
            probeWizardHint = g("probeWizardHint", base.probeWizardHint),
            screwsTiltBtn = g("screwsTiltBtn", base.screwsTiltBtn),
            inputShaperTitle = g("inputShaperTitle", base.inputShaperTitle),
            shaperCalibrateBtn = g("shaperCalibrateBtn", base.shaperCalibrateBtn),
            moonrakerPowerTitle = g("moonrakerPowerTitle", base.moonrakerPowerTitle),
            lockedPrinting = g("lockedPrinting", base.lockedPrinting),
            spoolmanTitle = g("spoolmanTitle", base.spoolmanTitle),
            spoolmanNone = g("spoolmanNone", base.spoolmanNone),
            spoolmanPick = g("spoolmanPick", base.spoolmanPick),
            spoolmanClear = g("spoolmanClear", base.spoolmanClear),
            announcementsTitle = g("announcementsTitle", base.announcementsTitle),
            dismissLabel = g("dismissLabel", base.dismissLabel),
            systemAndUpdatesBtn = g("systemAndUpdatesBtn", base.systemAndUpdatesBtn),
            systemAndUpdatesTitle = g("systemAndUpdatesTitle", base.systemAndUpdatesTitle),
            hostHealthTitle = g("hostHealthTitle", base.hostHealthTitle),
            servicesTitle = g("servicesTitle", base.servicesTitle),
            updatesTitle = g("updatesTitle", base.updatesTitle),
            updateAllBtn = g("updateAllBtn", base.updateAllBtn),
            updateBtn = g("updateBtn", base.updateBtn),
            upToDate = g("upToDate", base.upToDate),
            updateAvailable = g("updateAvailable", base.updateAvailable),
            jobQueueTitle = g("jobQueueTitle", base.jobQueueTitle),
            jobQueueEmpty = g("jobQueueEmpty", base.jobQueueEmpty),
            addToQueue = g("addToQueue", base.addToQueue),
            startQueue = g("startQueue", base.startQueue),
            pauseQueue = g("pauseQueue", base.pauseQueue),
            clearQueue = g("clearQueue", base.clearQueue),
            hiddenMacros = g("hiddenMacros", base.hiddenMacros),
            macroParamsTitle = g("macroParamsTitle", base.macroParamsTitle),
            runMacro = g("runMacro", base.runMacro),
            consoleHideTemps = g("consoleHideTemps", base.consoleHideTemps),
            consoleHistory = g("consoleHistory", base.consoleHistory),
            hideBackups = g("hideBackups", base.hideBackups),
            newFolder = g("newFolder", base.newFolder),
            folderNameLabel = g("folderNameLabel", base.folderNameLabel),
            searchInFile = g("searchInFile", base.searchInFile),
            metadataTime = g("metadataTime", base.metadataTime),
            metadataLayer = g("metadataLayer", base.metadataLayer),
            metadataFilament = g("metadataFilament", base.metadataFilament),
            metadataTemps = g("metadataTemps", base.metadataTemps),
            freeLabel = g("freeLabel", base.freeLabel),
            fullUpdateStarted = g("fullUpdateStarted", base.fullUpdateStarted),
            updatingPrefix = g("updatingPrefix", base.updatingPrefix),
            unitDiagnosticsTitle = g("unitDiagnosticsTitle", base.unitDiagnosticsTitle),
            mcuUnitsTitle = g("mcuUnitsTitle", base.mcuUnitsTitle),
            mcuLoadLabel = g("mcuLoadLabel", base.mcuLoadLabel),
            mcuFreqLabel = g("mcuFreqLabel", base.mcuFreqLabel),
            mcuLatencyLabel = g("mcuLatencyLabel", base.mcuLatencyLabel),
            mcuTaskAvgLabel = g("mcuTaskAvgLabel", base.mcuTaskAvgLabel),
            mcuBusErrorsLabel = g("mcuBusErrorsLabel", base.mcuBusErrorsLabel),
            mcuNoBusErrors = g("mcuNoBusErrors", base.mcuNoBusErrors),
            hostLoadLabel = g("hostLoadLabel", base.hostLoadLabel),
            hostCoresLabel = g("hostCoresLabel", base.hostCoresLabel),
            throttleOkLabel = g("throttleOkLabel", base.throttleOkLabel),
            throttleAlertTitle = g("throttleAlertTitle", base.throttleAlertTitle),
            throttleAlertDesc = g("throttleAlertDesc", base.throttleAlertDesc),
            logsTitle = g("logsTitle", base.logsTitle),
            logEmpty = g("logEmpty", base.logEmpty),
            timelapseTitle = g("timelapseTitle", base.timelapseTitle),
            timelapseEnabled = g("timelapseEnabled", base.timelapseEnabled),
            timelapseParkHead = g("timelapseParkHead", base.timelapseParkHead),
            timelapseAutoRender = g("timelapseAutoRender", base.timelapseAutoRender),
            timelapseRenderBtn = g("timelapseRenderBtn", base.timelapseRenderBtn),
            timelapseSaved = g("timelapseSaved", base.timelapseSaved),
            timelapseRenderStarted = g("timelapseRenderStarted", base.timelapseRenderStarted),
            chamberHeatersTitle = g("chamberHeatersTitle", base.chamberHeatersTitle),
            pandaBreathTitle = g("pandaBreathTitle", base.pandaBreathTitle),
            chamberTempLabel = g("chamberTempLabel", base.chamberTempLabel),
            ptcTempLabel = g("ptcTempLabel", base.ptcTempLabel),
            filterTempLabel = g("filterTempLabel", base.filterTempLabel),
            fanReasonLabel = g("fanReasonLabel", base.fanReasonLabel),
            humidityLabel = g("humidityLabel", base.humidityLabel),
            vocLabel = g("vocLabel", base.vocLabel),
            heatingLabel = g("heatingLabel", base.heatingLabel),
            idleLabel = g("idleLabel", base.idleLabel),
            faultLabel = g("faultLabel", base.faultLabel),
            inhibitedLabel = g("inhibitedLabel", base.inhibitedLabel),
            resetFaultBtn = g("resetFaultBtn", base.resetFaultBtn),
            waitTempBtn = g("waitTempBtn", base.waitTempBtn),
            dryingLabel = g("dryingLabel", base.dryingLabel),
            heaterPowerLabel = g("heaterPowerLabel", base.heaterPowerLabel),
            filterFanBtn = g("filterFanBtn", base.filterFanBtn),
            multiAceTitle = g("multiAceTitle", base.multiAceTitle),
            aceDryerTitle = g("aceDryerTitle", base.aceDryerTitle),
            aceDryerStart = g("aceDryerStart", base.aceDryerStart),
            aceDryerStop = g("aceDryerStop", base.aceDryerStop),
            aceDryerTemp = g("aceDryerTemp", base.aceDryerTemp),
            aceDryerDuration = g("aceDryerDuration", base.aceDryerDuration),
            aceDryerRemaining = g("aceDryerRemaining", base.aceDryerRemaining),
            aceFeedBtn = g("aceFeedBtn", base.aceFeedBtn),
            aceRetractBtn = g("aceRetractBtn", base.aceRetractBtn),
            aceStopBtn = g("aceStopBtn", base.aceStopBtn),
            aceParkBtn = g("aceParkBtn", base.aceParkBtn),
            aceFeedAssistBtn = g("aceFeedAssistBtn", base.aceFeedAssistBtn),
            aceFeedAssistStopBtn = g("aceFeedAssistStopBtn", base.aceFeedAssistStopBtn),
            aceEmptySlot = g("aceEmptySlot", base.aceEmptySlot),
            aceReadySlot = g("aceReadySlot", base.aceReadySlot),
            aceLoadedSlot = g("aceLoadedSlot", base.aceLoadedSlot),
            aceActiveHeadLabel = g("aceActiveHeadLabel", base.aceActiveHeadLabel),
            aceSwapInProgress = g("aceSwapInProgress", base.aceSwapInProgress),
            aceSourceLabel = g("aceSourceLabel", base.aceSourceLabel),
            feederSourceLabel = g("feederSourceLabel", base.feederSourceLabel),
            manualSourceLabel = g("manualSourceLabel", base.manualSourceLabel),
            unloadDoingHint = g("unloadDoingHint", base.unloadDoingHint),
            channelStateLoadFinish = g("channelStateLoadFinish", base.channelStateLoadFinish),
            channelStatePreloadFinish = g("channelStatePreloadFinish", base.channelStatePreloadFinish),
            channelStateWaitInsert = g("channelStateWaitInsert", base.channelStateWaitInsert),
            channelStateUnloadDoing = g("channelStateUnloadDoing", base.channelStateUnloadDoing),
            aceAutoDryTitle = g("aceAutoDryTitle", base.aceAutoDryTitle),
            aceAutoDryEnable = g("aceAutoDryEnable", base.aceAutoDryEnable),
            aceAutoDryRhStart = g("aceAutoDryRhStart", base.aceAutoDryRhStart),
            aceAutoDryRhEnd = g("aceAutoDryRhEnd", base.aceAutoDryRhEnd),
            aceAutoDryTemp = g("aceAutoDryTemp", base.aceAutoDryTemp),
            aceAutoDryAddTime = g("aceAutoDryAddTime", base.aceAutoDryAddTime),
            aceAutoDryApply = g("aceAutoDryApply", base.aceAutoDryApply),
            aceAutoDryRunning = g("aceAutoDryRunning", base.aceAutoDryRunning),
            aceSettingsTitle = g("aceSettingsTitle", base.aceSettingsTitle),
            aceModeLabel = g("aceModeLabel", base.aceModeLabel),
            aceModeNormal = g("aceModeNormal", base.aceModeNormal),
            aceModeSingle = g("aceModeSingle", base.aceModeSingle),
            aceModeHead = g("aceModeHead", base.aceModeHead),
            aceModeMulti = g("aceModeMulti", base.aceModeMulti),
            aceModeRebootHint = g("aceModeRebootHint", base.aceModeRebootHint),
            aceModeLoadedWarn = g("aceModeLoadedWarn", base.aceModeLoadedWarn),
            aceHeadWiringTitle = g("aceHeadWiringTitle", base.aceHeadWiringTitle),
            aceManualHead = g("aceManualHead", base.aceManualHead),
            aceTogglesTitle = g("aceTogglesTitle", base.aceTogglesTitle),
            aceToggleAirprint = g("aceToggleAirprint", base.aceToggleAirprint),
            aceToggleQuadReplenish = g("aceToggleQuadReplenish", base.aceToggleQuadReplenish),
            aceToggleQuadFirst = g("aceToggleQuadFirst", base.aceToggleQuadFirst),
            aceTogglePaSync = g("aceTogglePaSync", base.aceTogglePaSync),
            aceTogglePickupCleaning = g("aceTogglePickupCleaning", base.aceTogglePickupCleaning),
            aceToggleRememberFilament = g("aceToggleRememberFilament", base.aceToggleRememberFilament),
            aceToggleConfirmCommands = g("aceToggleConfirmCommands", base.aceToggleConfirmCommands),
            acePurgeTitle = g("acePurgeTitle", base.acePurgeTitle),
            acePurgeMatrix = g("acePurgeMatrix", base.acePurgeMatrix),
            acePurgeScale = g("acePurgeScale", base.acePurgeScale),
            acePurgeFloor = g("acePurgeFloor", base.acePurgeFloor),
            acePurgeCap = g("acePurgeCap", base.acePurgeCap),
            acePurgeApply = g("acePurgeApply", base.acePurgeApply),
            acePurgeDefaults = g("acePurgeDefaults", base.acePurgeDefaults),
            acePreflightCopiesTitle = g("acePreflightCopiesTitle", base.acePreflightCopiesTitle),
            acePreflightMaxCopies = g("acePreflightMaxCopies", base.acePreflightMaxCopies),
            acePreflightStrict = g("acePreflightStrict", base.acePreflightStrict),
            aceEditSlotTitle = g("aceEditSlotTitle", base.aceEditSlotTitle),
            aceSlotOverrideHint = g("aceSlotOverrideHint", base.aceSlotOverrideHint),
            aceClearOverride = g("aceClearOverride", base.aceClearOverride),
            aceEjectLock = g("aceEjectLock", base.aceEjectLock),
            aceBrandLabel = g("aceBrandLabel", base.aceBrandLabel),
            aceSubTypeLabel = g("aceSubTypeLabel", base.aceSubTypeLabel),
            aceCustomMaterialLabel = g("aceCustomMaterialLabel", base.aceCustomMaterialLabel),
            aceHexColorLabel = g("aceHexColorLabel", base.aceHexColorLabel)
        )
    }
}

private fun meshColorForRatio(t: Float): Color {
    val c = t.coerceIn(0f, 1f)
    return when {
        c < 0.25f -> {
            val k = c / 0.25f
            Color(red = 0.15f * (1 - k), green = 0.35f + 0.5f * k, blue = 0.95f)
        }
        c < 0.5f -> {
            val k = (c - 0.25f) / 0.25f
            Color(red = 0.1f + 0.1f * k, green = 0.85f, blue = 0.95f * (1 - k) + 0.25f * k)
        }
        c < 0.75f -> {
            val k = (c - 0.5f) / 0.25f
            Color(red = 0.2f + 0.75f * k, green = 0.85f - 0.05f * k, blue = 0.2f * (1 - k))
        }
        else -> {
            val k = (c - 0.75f) / 0.25f
            Color(red = 0.95f, green = 0.8f * (1 - k) + 0.18f * k, blue = 0.15f)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BedMeshCard(state: PrinterState, moonraker: MoonrakerClient) {
    if (!state.hasBedMesh && state.bedMesh.probedMatrix.isEmpty() && state.bedMesh.profiles.isEmpty()) return
    val f = rememberPrinterToolsStrings()
    val s = LocalStrings.current
    val mesh = state.bedMesh
    var showSaveDialog by remember { mutableStateOf(false) }
    var saveProfileName by remember { mutableStateOf("default") }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(f.bedMeshTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (mesh.activeProfile.isNotBlank()) {
                        Text(
                            "${f.bedMeshActive}: ${mesh.activeProfile}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (mesh.probedMatrix.isNotEmpty()) {
                    Text(
                        String.format(Locale.US, "Δ %.3f mm", mesh.variance),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            if (mesh.probedMatrix.isNotEmpty()) {
                val rows = mesh.probedMatrix.size
                val cols = mesh.probedMatrix.firstOrNull()?.size ?: 0
                val minZ = mesh.minZ
                val maxZ = mesh.maxZ
                val span = (maxZ - minZ).takeIf { it > 0.0001f } ?: 0.001f

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF101318))
                        .padding(6.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        if (rows > 0 && cols > 0) {
                            val cellW = size.width / cols.toFloat()
                            val cellH = size.height / rows.toFloat()
                            for (r in 0 until rows) {
                                // Klipper matrix row 0 is front-left (min Y), draw bottom-to-top so back is top
                                val drawRow = rows - 1 - r
                                val rowVals = mesh.probedMatrix[r]
                                for (c in 0 until minOf(cols, rowVals.size)) {
                                    val z = rowVals[c]
                                    val t = ((z - minZ) / span).coerceIn(0f, 1f)
                                    val color = meshColorForRatio(t)
                                    drawRect(
                                        color = color,
                                        topLeft = Offset(c * cellW, drawRow * cellH),
                                        size = Size(cellW + 0.5f, cellH + 0.5f)
                                    )
                                    drawRect(
                                        color = Color.Black.copy(alpha = 0.25f),
                                        topLeft = Offset(c * cellW, drawRow * cellH),
                                        size = Size(cellW, cellH),
                                        style = Stroke(width = 1f)
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        String.format(Locale.US, "Min: %+.3f mm", minZ),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF60A5FA)
                    )
                    Text(
                        "${cols}×${rows} (${mesh.meshMinX.toInt()}..${mesh.meshMaxX.toInt()} × ${mesh.meshMinY.toInt()}..${mesh.meshMaxY.toInt()})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        String.format(Locale.US, "Max: %+.3f mm", maxZ),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFF87171)
                    )
                }
            } else {
                Text(
                    f.bedMeshEmpty,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (mesh.profiles.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    mesh.profiles.forEach { prof ->
                        val isActive = prof == mesh.activeProfile
                        InputChip(
                            selected = isActive,
                            onClick = { moonraker.loadBedMeshProfile(prof) },
                            label = { Text(prof, maxLines = 1) },
                            trailingIcon = {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = s.deleteAction,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { moonraker.removeBedMeshProfile(prof) }
                                )
                            }
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = { moonraker.bedMeshCalibrate() },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(f.bedMeshCalibrate, style = MaterialTheme.typography.labelMedium)
                }
                if (mesh.probedMatrix.isNotEmpty()) {
                    FilledTonalButton(
                        onClick = {
                            saveProfileName = mesh.activeProfile.ifBlank { "default" }
                            showSaveDialog = true
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(f.bedMeshSaveAs, style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = { moonraker.clearBedMesh() },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(f.bedMeshClear, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        AppAlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text(f.bedMeshSaveAs) },
            text = {
                OutlinedTextField(
                    value = saveProfileName,
                    onValueChange = { saveProfileName = it },
                    label = { Text(f.bedMeshProfileName) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val name = saveProfileName.trim().ifBlank { "default" }
                    moonraker.saveBedMeshProfile(name)
                    showSaveDialog = false
                }) { Text(s.save) }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text(s.cancel) }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalibrationAndShaperCard(state: PrinterState, moonraker: MoonrakerClient) {
    val f = rememberPrinterToolsStrings()
    val s = LocalStrings.current
    val isPrinting = state.printState == "printing"
    var showProbeWizard by remember { mutableStateOf(false) }
    var showPidDialog by remember { mutableStateOf(false) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(f.calibrationTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    enabled = !isPrinting,
                    onClick = { moonraker.bedMeshCalibrate() }
                ) {
                    Text("Bed Mesh", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    enabled = !isPrinting,
                    onClick = { moonraker.sendGcode("PROBE_EDDY_NG_TAP") }
                ) {
                    Text("EDDYng Tap", style = MaterialTheme.typography.labelMedium)
                }
                if (state.hasProbe) {
                    FilledTonalButton(
                        enabled = !isPrinting,
                        onClick = { showProbeWizard = true }
                    ) {
                        Text(f.probeWizardBtn, style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (state.hasZTilt) {
                    OutlinedButton(
                        enabled = !isPrinting,
                        onClick = { moonraker.zTiltAdjust() }
                    ) {
                        Text("Z_TILT_ADJUST", style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (state.hasQuadGantryLevel) {
                    OutlinedButton(
                        enabled = !isPrinting,
                        onClick = { moonraker.quadGantryLevel() }
                    ) {
                        Text("QUAD_GANTRY_LEVEL", style = MaterialTheme.typography.labelMedium)
                    }
                }
                OutlinedButton(
                    enabled = !isPrinting,
                    onClick = { moonraker.screwsTiltCalculate() }
                ) {
                    Text(f.screwsTiltBtn, style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    enabled = !isPrinting,
                    onClick = { showPidDialog = true }
                ) {
                    Text(s.pidTuningTitle, style = MaterialTheme.typography.labelMedium)
                }
                FilledTonalButton(
                    enabled = !isPrinting,
                    onClick = { moonraker.saveConfig() }
                ) {
                    Text("SAVE_CONFIG", style = MaterialTheme.typography.labelMedium)
                }
            }

            if (state.hasInputShaper) {
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(f.inputShaperTitle, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        Text(
                            String.format(
                                Locale.US,
                                "X: %s @ %.1f Hz   •   Y: %s @ %.1f Hz",
                                state.shaperTypeX.uppercase().ifBlank { "—" },
                                state.shaperFreqX,
                                state.shaperTypeY.uppercase().ifBlank { "—" },
                                state.shaperFreqY
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        enabled = !isPrinting,
                        onClick = { moonraker.shaperCalibrate() },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(f.shaperCalibrateBtn, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }

    if (showPidDialog) {
        val heaterOptions = buildList {
            state.toolheads.forEach { add(it.objectName to "${it.label} (${it.objectName})") }
            add("heater_bed" to "${s.bedLabel} (heater_bed)")
        }
        var selectedHeater by remember { mutableStateOf(heaterOptions.first().first) }
        var targetInput by remember(selectedHeater) {
            mutableStateOf(if (selectedHeater == "heater_bed") "60" else "210")
        }

        AppAlertDialog(
            onDismissRequest = { showPidDialog = false },
            title = { Text(s.pidTuningTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        heaterOptions.forEach { (obj, label) ->
                            FilterChip(
                                selected = selectedHeater == obj,
                                onClick = { selectedHeater = obj },
                                label = { Text(label) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = targetInput,
                        onValueChange = { targetInput = it.filter { c -> c.isDigit() } },
                        label = { Text(s.targetTemp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        s.pidSaveHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val temp = targetInput.toIntOrNull() ?: 210
                    moonraker.pidCalibrate(selectedHeater, temp)
                    showPidDialog = false
                }) { Text(s.send) }
            },
            dismissButton = {
                TextButton(onClick = { showPidDialog = false }) { Text(s.cancel) }
            }
        )
    }

    if (showProbeWizard) {
        AppAlertDialog(
            onDismissRequest = { showProbeWizard = false },
            title = { Text(f.probeWizardTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(f.probeWizardHint, style = MaterialTheme.typography.bodySmall)
                    Button(
                        onClick = { moonraker.probeCalibrate() },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("PROBE_CALIBRATE") }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf(-0.5, -0.1, -0.05, -0.01).forEach { step ->
                            OutlinedButton(
                                onClick = { moonraker.testZ(step) },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                                modifier = Modifier.weight(1f)
                            ) { Text(String.format(Locale.US, "%.2f", step), fontSize = 11.sp) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf(0.01, 0.05, 0.1, 0.5).forEach { step ->
                            OutlinedButton(
                                onClick = { moonraker.testZ(step) },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                                modifier = Modifier.weight(1f)
                            ) { Text(String.format(Locale.US, "+%.2f", step), fontSize = 11.sp) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                moonraker.probeAbort()
                                showProbeWizard = false
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("ABORT") }
                        Button(
                            onClick = {
                                moonraker.probeAccept()
                                showProbeWizard = false
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("ACCEPT") }
                    }
                    FilledTonalButton(
                        onClick = {
                            moonraker.saveConfig()
                            showProbeWizard = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("SAVE_CONFIG") }
                }
            },
            confirmButton = {
                TextButton(onClick = { showProbeWizard = false }) { Text(s.close) }
            }
        )
    }
}

@Composable
fun MoonrakerPowerDevicesCard(state: PrinterState, moonraker: MoonrakerClient) {
    if (state.moonrakerPowerDevices.isEmpty()) return
    val f = rememberPrinterToolsStrings()
    val isPrinting = state.printState == "printing" || state.printState == "paused"

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(f.moonrakerPowerTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            state.moonrakerPowerDevices.forEach { dev ->
                val locked = dev.lockedWhilePrinting && isPrinting
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(dev.device, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        val sub = listOfNotNull(
                            dev.type.takeIf { it.isNotBlank() },
                            if (locked) f.lockedPrinting else null
                        ).joinToString(" • ")
                        if (sub.isNotBlank()) {
                            Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Switch(
                        checked = dev.isOn,
                        enabled = !locked,
                        onCheckedChange = { on ->
                            moonraker.setDevicePower(dev.device, if (on) "on" else "off")
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun SpoolmanCard(state: PrinterState, moonraker: MoonrakerClient) {
    if (!state.spoolmanConnected) return
    val f = rememberPrinterToolsStrings()
    val s = LocalStrings.current
    var showPicker by remember { mutableStateOf(false) }
    val active = state.spoolmanSpools.firstOrNull { it.id == state.spoolmanActiveId }

    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                val dotColor = parseSpoolColor(active?.colorHex)
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(dotColor ?: MaterialTheme.colorScheme.surfaceVariant)
                )
                Column {
                    Text(f.spoolmanTitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    if (active != null) {
                        Text(
                            "${active.vendor} ${active.name} (${active.material})".trim(),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            String.format(Locale.US, "#%d • %.0f / %.0f g", active.id, active.remainingWeightG, active.initialWeightG),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(f.spoolmanNone, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            FilledTonalButton(
                onClick = {
                    moonraker.fetchSpoolman()
                    showPicker = true
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
            ) { Text(f.spoolmanPick, style = MaterialTheme.typography.labelMedium) }
        }
    }

    if (showPicker) {
        AppAlertDialog(
            onDismissRequest = { showPicker = false },
            title = { Text(f.spoolmanTitle) },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (state.spoolmanSpools.isEmpty()) {
                        Text(f.spoolmanNone, style = MaterialTheme.typography.bodySmall)
                    } else {
                        state.spoolmanSpools.forEach { sp ->
                            val selected = sp.id == state.spoolmanActiveId
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                tonalElevation = if (selected) 4.dp else 1.dp,
                                border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                                modifier = Modifier.fillMaxWidth().clickable {
                                    moonraker.setActiveSpool(sp.id)
                                    showPicker = false
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(parseSpoolColor(sp.colorHex) ?: Color.Gray)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${sp.vendor} ${sp.name}".trim(), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            String.format(Locale.US, "#%d • %s • %.0f g", sp.id, sp.material, sp.remainingWeightG),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (selected) Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (state.spoolmanActiveId != null) {
                    TextButton(onClick = {
                        moonraker.setActiveSpool(null)
                        showPicker = false
                    }) { Text(f.spoolmanClear) }
                }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text(s.close) }
            }
        )
    }
}

private fun parseSpoolColor(hex: String?): Color? {
    if (hex.isNullOrBlank()) return null
    val clean = hex.trim().removePrefix("#")
    if (clean.length < 6) return null
    val rgb = clean.take(6).toLongOrNull(16) ?: return null
    return Color(0xFF000000L or rgb)
}

@Composable
fun AnnouncementsBanner(state: PrinterState, moonraker: MoonrakerClient) {
    if (state.announcements.isEmpty()) return
    val f = rememberPrinterToolsStrings()

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        state.announcements.take(3).forEach { ann ->
            val isHigh = ann.priority.equals("high", true) || ann.priority.equals("critical", true)
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (isHigh) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "${f.announcementsTitle}: ${ann.title}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        if (ann.description.isNotBlank()) {
                            Text(ann.description, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    TextButton(onClick = { moonraker.dismissAnnouncement(ann.entryId) }) {
                        Text(f.dismissLabel)
                    }
                }
            }
        }
    }
}

@Composable
fun ThrottleWarningBanner(state: PrinterState) {
    if (!state.connected || (state.throttledFlags.isEmpty() && state.throttledBits == 0)) return
    val f = rememberPrinterToolsStrings()
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                "⚠ ${f.throttleAlertTitle} (0x${state.throttledBits.toString(16)})",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            if (state.throttledFlags.isNotEmpty()) {
                Text(
                    state.throttledFlags.joinToString(", "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            Text(
                f.throttleAlertDesc,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SystemHealthAndUpdatesDialog(
    moonraker: MoonrakerClient,
    isSnapmakerCloud: Boolean = false,
    onDismiss: () -> Unit
) {
    val f = rememberPrinterToolsStrings()
    val s = LocalStrings.current
    var stats by remember { mutableStateOf<SystemStatsInfo?>(null) }
    var updates by remember { mutableStateOf<List<UpdateRepoInfo>>(emptyList()) }
    var timelapse by remember { mutableStateOf<TimelapseSettingsInfo?>(null) }
    var loading by remember { mutableStateOf(true) }
    var actionMsg by remember { mutableStateOf<String?>(null) }
    var activeLogName by remember { mutableStateOf<String?>(null) }
    var logText by remember { mutableStateOf("") }
    var logLoading by remember { mutableStateOf(false) }

    fun reloadAll() {
        loading = true
        moonraker.fetchSystemStats { st ->
            stats = st
            loading = false
        }
        moonraker.fetchUpdateStatus { list, _ ->
            updates = list
        }
        moonraker.fetchTimelapseSettings { tl ->
            timelapse = tl
        }
    }

    fun openLog(name: String) {
        activeLogName = name
        logLoading = true
        logText = ""
        moonraker.fetchLogTail(name) { txt, err ->
            logText = txt ?: err?.let { "${s.errorPrefix}: $it" }.orEmpty()
            logLoading = false
        }
    }

    LaunchedEffect(Unit) {
        reloadAll()
        while (true) {
            kotlinx.coroutines.delay(2000L)
            moonraker.fetchSystemStats { st ->
                if (st != null) {
                    stats = st
                    loading = false
                }
            }
        }
    }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(f.systemAndUpdatesTitle, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = { reloadAll() }) {
                    Icon(Icons.Default.Refresh, contentDescription = s.refresh)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (loading && stats == null) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                actionMsg?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }

                stats?.let { st ->
                    Text(f.hostHealthTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    val hostSub = listOfNotNull(
                        st.osDistro.takeIf { it.isNotBlank() },
                        st.cpuModel.takeIf { it.isNotBlank() },
                        st.cpuCount.takeIf { it > 0 }?.let { "$it ${f.hostCoresLabel}" }
                    ).joinToString(" • ")
                    if (hostSub.isNotBlank()) {
                        Text(hostSub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val cpuRatio = (st.cpuPercent / 100.0).toFloat().coerceIn(0f, 1f)
                    val loadSuffix = st.hostLoad1m?.let { String.format(Locale.US, " • %s %.2f", f.hostLoadLabel, it) }.orEmpty()
                    Text(
                        String.format(Locale.US, "CPU: %.1f%% %s%s", st.cpuPercent, st.hostTempC?.let { String.format(Locale.US, "(%.1f °C)", it) }.orEmpty(), loadSuffix),
                        style = MaterialTheme.typography.bodySmall
                    )
                    LinearProgressIndicator(progress = { cpuRatio }, modifier = Modifier.fillMaxWidth())

                    if (st.memTotalMb > 0) {
                        val memRatio = (st.memUsedMb / st.memTotalMb).toFloat().coerceIn(0f, 1f)
                        Text(String.format(Locale.US, "RAM: %.0f / %.0f MB", st.memUsedMb, st.memTotalMb), style = MaterialTheme.typography.bodySmall)
                        LinearProgressIndicator(progress = { memRatio }, modifier = Modifier.fillMaxWidth())
                    }

                    if (st.diskTotalGb > 0) {
                        val usedGb = (st.diskTotalGb - st.diskFreeGb).coerceAtLeast(0.0)
                        val diskRatio = (usedGb / st.diskTotalGb).toFloat().coerceIn(0f, 1f)
                        Text(String.format(Locale.US, "Disk: %.1f / %.1f GB (%s %.1f GB)", usedGb, st.diskTotalGb, f.freeLabel, st.diskFreeGb), style = MaterialTheme.typography.bodySmall)
                        LinearProgressIndicator(progress = { diskRatio }, modifier = Modifier.fillMaxWidth())
                    }

                    val hasThrottle = st.throttledBits != 0 || st.throttledFlags.isNotEmpty()
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (hasThrottle) MaterialTheme.colorScheme.errorContainer else Color(0x1810B981),
                        border = BorderStroke(1.dp, if (hasThrottle) MaterialTheme.colorScheme.error else Color(0xFF10B981)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                if (hasThrottle) "⚠ ${f.throttleAlertTitle} (0x${st.throttledBits.toString(16)})"
                                else "✓ ${f.throttleOkLabel} (0x0)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (hasThrottle) MaterialTheme.colorScheme.onErrorContainer else Color(0xFF10B981)
                            )
                            if (st.throttledFlags.isNotEmpty()) {
                                Text(st.throttledFlags.joinToString(", "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onErrorContainer)
                            }
                        }
                    }

                    if (st.mcus.isNotEmpty()) {
                        HorizontalDivider()
                        Text(f.mcuUnitsTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        st.mcus.forEach { mcu ->
                            val highRetransmit = mcu.bytesRetransmit > 1024L &&
                                (mcu.bytesWrite <= 0L || (mcu.bytesRetransmit.toDouble() / mcu.bytesWrite.toDouble()) > 0.005)
                            val hasBusErrors = mcu.bytesInvalid > 0L || mcu.stalledBytes > 0L || highRetransmit
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                tonalElevation = 2.dp,
                                border = if (hasBusErrors) BorderStroke(1.dp, MaterialTheme.colorScheme.error) else null,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(mcu.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                        val chipText = listOfNotNull(
                                            mcu.chip.takeIf { it.isNotBlank() },
                                            mcu.freqMhz.takeIf { it > 0.0 }?.let { String.format(Locale.US, "%.0f MHz", it) }
                                        ).joinToString(" • ")
                                        if (chipText.isNotBlank()) {
                                            Text(chipText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                    if (mcu.version.isNotBlank()) {
                                        Text(mcu.version, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    val loadRatio = (mcu.loadPercent / 100.0).toFloat().coerceIn(0f, 1f)
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(String.format(Locale.US, "%s: %.1f%%", f.mcuLoadLabel, mcu.loadPercent), style = MaterialTheme.typography.labelSmall)
                                        Text(String.format(Locale.US, "%s: %.0f µs • SRTT: %.2f ms", f.mcuTaskAvgLabel, mcu.taskAvgUs, mcu.srttMs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    LinearProgressIndicator(
                                        progress = { loadRatio },
                                        color = if (mcu.loadPercent >= 75.0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    val retxSuffix = if (mcu.bytesRetransmit > 0L) " (retx=${mcu.bytesRetransmit} B)" else ""
                                    Text(
                                        if (hasBusErrors) "⚠ ${f.mcuBusErrorsLabel}: retx=${mcu.bytesRetransmit}, inv=${mcu.bytesInvalid}, stall=${mcu.stalledBytes}"
                                        else "✓ ${f.mcuNoBusErrors}$retxSuffix",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (hasBusErrors) MaterialTheme.colorScheme.error else Color(0xFF10B981)
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider()
                    Text(f.logsTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    if (isSnapmakerCloud) {
                        Text(
                            s.snapmakerLogsUnavailableHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(onClick = { openLog("klippy.log") }, modifier = Modifier.weight(1f)) {
                                Text("klippy.log", style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(onClick = { openLog("moonraker.log") }, modifier = Modifier.weight(1f)) {
                                Text("moonraker.log", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    if (st.services.isNotEmpty()) {
                        HorizontalDivider()
                        Text(f.servicesTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            st.services.forEach { svc ->
                                OutlinedButton(
                                    onClick = {
                                        moonraker.controlService(svc, "restart") { ok, err ->
                                            actionMsg = if (ok) "Restart: $svc OK" else "${s.errorPrefix}: $err"
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(svc, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }

                timelapse?.let { tl ->
                    HorizontalDivider()
                    Text(f.timelapseTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(f.timelapseEnabled, style = MaterialTheme.typography.bodySmall)
                        Switch(checked = tl.enabled, onCheckedChange = { timelapse = tl.copy(enabled = it) })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(f.timelapseParkHead, style = MaterialTheme.typography.bodySmall)
                        Switch(checked = tl.parkhead, onCheckedChange = { timelapse = tl.copy(parkhead = it) })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(f.timelapseAutoRender, style = MaterialTheme.typography.bodySmall)
                        Switch(checked = tl.autorender, onCheckedChange = { timelapse = tl.copy(autorender = it) })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        listOf("layermacro", "hyperlapse").forEach { mode ->
                            FilterChip(
                                selected = tl.mode == mode,
                                onClick = { timelapse = tl.copy(mode = mode) },
                                label = { Text(mode, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                        listOf(24, 30, 60).forEach { fps ->
                            FilterChip(
                                selected = tl.outputFramerate == fps,
                                onClick = { timelapse = tl.copy(outputFramerate = fps) },
                                label = { Text("${fps}fps", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                moonraker.updateTimelapseSettings(tl) { ok, err ->
                                    actionMsg = if (ok) f.timelapseSaved else "${s.errorPrefix}: $err"
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text(s.save, style = MaterialTheme.typography.labelSmall) }
                        FilledTonalButton(
                            onClick = {
                                moonraker.renderTimelapse { ok, err ->
                                    actionMsg = if (ok) f.timelapseRenderStarted else "${s.errorPrefix}: $err"
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text(f.timelapseRenderBtn, style = MaterialTheme.typography.labelSmall) }
                    }
                }

                if (updates.isNotEmpty()) {
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(f.updatesTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        if (updates.any { it.hasUpdate }) {
                            Button(
                                onClick = {
                                    moonraker.upgradeUpdateTarget("all") { ok, err ->
                                        actionMsg = if (ok) f.fullUpdateStarted else "${s.errorPrefix}: $err"
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) { Text(f.updateAllBtn, style = MaterialTheme.typography.labelSmall) }
                        }
                    }
                    updates.forEach { u ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(u.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(
                                    if (u.hasUpdate) "${u.currentVersion} → ${u.remoteVersion}" else "${u.currentVersion} (${f.upToDate})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (u.hasUpdate) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (u.hasUpdate) {
                                FilledTonalButton(
                                    onClick = {
                                        moonraker.upgradeUpdateTarget(u.name) { ok, err ->
                                            actionMsg = if (ok) "${f.updatingPrefix} ${u.name}..." else "${s.errorPrefix}: $err"
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) { Text(f.updateBtn, style = MaterialTheme.typography.labelSmall) }
                            } else {
                                Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(s.close) }
        }
    )

    activeLogName?.let { logFile ->
        AppAlertDialog(
            onDismissRequest = { activeLogName = null },
            title = {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(logFile, style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = { openLog(logFile) }) {
                        Icon(Icons.Default.Refresh, contentDescription = s.refresh)
                    }
                }
            },
            text = {
                Column(modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    if (logLoading) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    } else if (logText.isBlank()) {
                        Text(f.logEmpty, style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text(
                            logText,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { activeLogName = null }) { Text(s.close) }
            }
        )
    }
}

@Composable
fun JobQueueCard(state: PrinterState, moonraker: MoonrakerClient) {
    if (state.jobQueue.isEmpty()) return
    val f = rememberPrinterToolsStrings()

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${f.jobQueueTitle} (${state.jobQueue.size}) • ${state.jobQueueState}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (state.jobQueueState != "playing") {
                        TextButton(
                            onClick = { moonraker.startJobQueue() },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                        ) { Text(f.startQueue, style = MaterialTheme.typography.labelSmall) }
                    } else {
                        TextButton(
                            onClick = { moonraker.pauseJobQueue() },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                        ) { Text(f.pauseQueue, style = MaterialTheme.typography.labelSmall) }
                    }
                    TextButton(
                        onClick = { moonraker.clearJobQueue() },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                    ) { Text(f.clearQueue, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error) }
                }
            }
            state.jobQueue.forEach { item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        item.filename.substringAfterLast("/"),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { moonraker.removeJobQueue(listOf(item.jobId)) },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun MacroParamsDialog(
    macro: MacroInfo,
    onDismiss: () -> Unit,
    onExecute: (String) -> Unit
) {
    val f = rememberPrinterToolsStrings()
    val s = LocalStrings.current
    val values = remember(macro.name) {
        mutableStateMapOf<String, String>().apply {
            macro.params.forEach { p -> put(p.name, p.defaultValue) }
        }
    }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${macro.name} — ${f.macroParamsTitle}", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                macro.params.forEach { p ->
                    OutlinedTextField(
                        value = values[p.name].orEmpty(),
                        onValueChange = { values[p.name] = it },
                        label = { Text(p.name) },
                        placeholder = { if (p.defaultValue.isNotBlank()) Text(p.defaultValue) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val args = macro.params.mapNotNull { p ->
                    val v = values[p.name]?.trim().orEmpty()
                    if (v.isBlank()) null
                    else if (v.contains(" ")) "${p.name}=\"$v\"" else "${p.name}=$v"
                }
                val cmd = if (args.isEmpty()) macro.name else "${macro.name} ${args.joinToString(" ")}"
                onExecute(cmd)
            }) { Text(f.runMacro) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(s.cancel) }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PandaBreathAndChamberCard(state: PrinterState, moonraker: MoonrakerClient) {
    val pb = state.pandaBreath
    if (!pb.detected && state.genericHeaters.isEmpty()) return
    val f = rememberPrinterToolsStrings()
    val s = LocalStrings.current

    val primaryBreathHeater = state.genericHeaters.firstOrNull {
        it.isBreath || (pb.heaterObjectName.isNotBlank() && it.objectName == pb.heaterObjectName)
    }
    val extraHeaters = state.genericHeaters.filter { gh ->
        !gh.isDryer && (!pb.detected || (gh.objectName != pb.heaterObjectName && !gh.isBreath))
    }

    if (pb.detected) {
        val chamberTemp = pb.chamberTemp ?: primaryBreathHeater?.temp
        val targetTemp = if (pb.targetTemp > 0.0 || primaryBreathHeater == null) pb.targetTemp else primaryBreathHeater.target
        val powerPct = pb.heaterDemand ?: primaryBreathHeater?.power?.times(100.0)
        val sensorWarn = listOf(pb.chamberStatus, pb.ptcStatus)
            .filter { it.isNotBlank() && !it.equals("ok", true) && !it.equals("uninit", true) }
            .distinct()
            .joinToString(", ")
        val hasAlert = pb.fault || pb.inhibited || pb.protocolError.isNotBlank() || !pb.connected || sensorWarn.isNotBlank()
        var customTemp by remember(targetTemp) { mutableStateOf(targetTemp.toInt().toString()) }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            pb.backend.ifBlank { f.pandaBreathTitle },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        val meta = listOfNotNull(
                            pb.mode.takeIf { it.isNotBlank() },
                            pb.source.takeIf { it.isNotBlank() },
                            pb.firmwareVersion.takeIf { it.isNotBlank() }?.let { "v$it" }
                        ).joinToString(" • ")
                        if (meta.isNotBlank()) {
                            Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    val statusText = when {
                        !pb.connected -> s.offline
                        pb.fault -> f.faultLabel
                        pb.inhibited -> f.inhibitedLabel
                        pb.heating || targetTemp > 0.5 -> f.heatingLabel
                        else -> f.idleLabel
                    }
                    val statusColor = when {
                        !pb.connected || pb.fault -> MaterialTheme.colorScheme.error
                        pb.inhibited -> Color(0xFFF59E0B)
                        pb.heating || targetTemp > 0.5 -> Color(0xFFEF4444)
                        else -> Color(0xFF10B981)
                    }
                    Surface(
                        color = statusColor.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            statusText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                if (hasAlert) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                if (pb.faultReason.isNotBlank()) {
                                    Text(pb.faultReason, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onErrorContainer, fontWeight = FontWeight.Bold)
                                }
                                if (pb.protocolError.isNotBlank()) {
                                    Text(pb.protocolError, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onErrorContainer)
                                }
                                if (sensorWarn.isNotBlank()) {
                                    Text(sensorWarn, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onErrorContainer)
                                }
                                if (pb.faultReason.isBlank() && pb.protocolError.isBlank() && sensorWarn.isBlank()) {
                                    Text(
                                        if (!pb.connected) s.offline else if (pb.inhibited) f.inhibitedLabel else f.faultLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                            if (pb.hasResetCommand || pb.fault) {
                                FilledTonalButton(
                                    onClick = { moonraker.resetPandaBreath() },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(f.resetFaultBtn, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(tonalElevation = 2.dp, shape = RoundedCornerShape(8.dp)) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                            Text(f.chamberTempLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                String.format(Locale.US, "%s / %.0f °C", chamberTemp?.let { String.format(Locale.US, "%.1f °C", it) } ?: "—", targetTemp),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    pb.ptcTemp?.let { ptc ->
                        Surface(tonalElevation = 2.dp, shape = RoundedCornerShape(8.dp)) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Text(f.ptcTempLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(String.format(Locale.US, "%.1f °C", ptc), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    pb.filterTemp?.let { flt ->
                        Surface(tonalElevation = 2.dp, shape = RoundedCornerShape(8.dp)) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Text(f.filterTempLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(String.format(Locale.US, "%.1f °C", flt), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    powerPct?.let { pwr ->
                        Surface(tonalElevation = 2.dp, shape = RoundedCornerShape(8.dp)) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Text(f.heaterPowerLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(String.format(Locale.US, "%.0f %%", pwr.coerceIn(0.0, 100.0)), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    pb.fanPercent?.let { fan ->
                        Surface(tonalElevation = 2.dp, shape = RoundedCornerShape(8.dp)) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Text(s.fansTitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    if (pb.fanReason.isNotBlank()) "$fan% (${pb.fanReason})" else "$fan%",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    pb.humidity?.let { rh ->
                        Surface(tonalElevation = 2.dp, shape = RoundedCornerShape(8.dp)) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Text(f.humidityLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(String.format(Locale.US, "%.0f %%", rh), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    pb.vocIndex?.let { voc ->
                        Surface(tonalElevation = 2.dp, shape = RoundedCornerShape(8.dp)) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Text(f.vocLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(String.format(Locale.US, "%.0f", voc), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    if (pb.dryingRunning) {
                        Surface(tonalElevation = 2.dp, shape = RoundedCornerShape(8.dp)) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Text(f.dryingLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("${pb.dryingRemainMin} min", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0, 40, 50, 60, 70).forEach { preset ->
                        FilterChip(
                            selected = targetTemp.toInt() == preset,
                            onClick = {
                                customTemp = preset.toString()
                                moonraker.setChamberTarget(pb.heaterName, preset)
                            },
                            label = { Text(if (preset == 0) "0° Off" else "$preset°C") }
                        )
                    }
                    if (pb.filterPinObjectName.isNotBlank()) {
                        FilterChip(
                            selected = pb.filterFanOn,
                            onClick = { moonraker.setBreathFilter(!pb.filterFanOn) },
                            label = { Text(f.filterFanBtn) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = customTemp,
                        onValueChange = { customTemp = it.filter { c -> c.isDigit() } },
                        label = { Text(s.targetTemp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = {
                        val t = customTemp.toIntOrNull() ?: 0
                        moonraker.setChamberTarget(pb.heaterName, t)
                    }) { Text(s.set) }
                    if (pb.hasM191 || pb.heaterName.isNotBlank()) {
                        OutlinedButton(onClick = {
                            val t = customTemp.toIntOrNull() ?: 0
                            moonraker.waitChamberTemp(pb.heaterName, t)
                        }) { Text(f.waitTempBtn, style = MaterialTheme.typography.labelSmall) }
                    }
                }

                val breathMacros = state.macroInfos.filter { m ->
                    !m.isHidden &&
                        (m.name.contains("DRAGONBREATH", true) || m.name.contains("PANDA_BREATH", true)) &&
                        !m.name.equals("DRAGONBREATH_RESET", true) &&
                        !m.name.equals("PANDA_BREATH_RESET", true) &&
                        m.params.isEmpty()
                }
                if (breathMacros.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        breathMacros.forEach { m ->
                            AssistChip(onClick = { moonraker.sendGcode(m.name) }, label = { Text(m.name, style = MaterialTheme.typography.labelSmall) })
                        }
                    }
                }
            }
        }
    }

    if (extraHeaters.isNotEmpty()) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(f.chamberHeatersTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                extraHeaters.forEach { gh ->
                    var customTemp by remember(gh.objectName, gh.target) { mutableStateOf(gh.target.toInt().toString()) }
                    val hasDryerAlert = gh.fault != 0 || gh.online == false ||
                        (gh.faultStr.isNotBlank() && !gh.faultStr.equals("NONE", ignoreCase = true))
                    Surface(
                        tonalElevation = 2.dp,
                        shape = RoundedCornerShape(8.dp),
                        border = if (hasDryerAlert) BorderStroke(1.dp, MaterialTheme.colorScheme.error) else null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(gh.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    String.format(Locale.US, "%.1f °C / %.0f °C (%.0f%%)", gh.temp, gh.target, (gh.power * 100.0).coerceIn(0.0, 100.0)),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (gh.target > 0.5) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (gh.isDryer || gh.humidity != null || gh.phase.isNotBlank() || gh.remainingSec > 0) {
                                val metaBits = buildList {
                                    gh.humidity?.let { add(String.format(Locale.US, "%s %.1f%%", f.humidityLabel, it)) }
                                    if (gh.online == false) add(s.offline)
                                    else if (gh.standby == true) add("STANDBY")
                                    else if (gh.phase.isNotBlank()) add(gh.phase)
                                    if (gh.remainingSec > 0) add("${f.aceDryerRemaining} ${formatAceRemainSec(gh.remainingSec)}")
                                    if (gh.fanOn == true) add("Fan ON")
                                    gh.ntcTemp?.let { add(String.format(Locale.US, "NTC %.1f°C", it)) }
                                    if (gh.fault != 0 || (gh.faultStr.isNotBlank() && !gh.faultStr.equals("NONE", ignoreCase = true))) {
                                        add(gh.faultStr.ifBlank { "FAULT ${gh.fault}" })
                                    }
                                }
                                if (metaBits.isNotEmpty()) {
                                    Text(
                                        text = metaBits.joinToString(" • "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (hasDryerAlert) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                listOf(0, 40, 50, 60, 70).forEach { preset ->
                                    FilterChip(
                                        selected = gh.target.toInt() == preset,
                                        onClick = {
                                            customTemp = preset.toString()
                                            moonraker.setChamberTarget(gh.heaterName, preset)
                                        },
                                        label = { Text(if (preset == 0) "0° Off" else "$preset°C") }
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = customTemp,
                                    onValueChange = { customTemp = it.filter { c -> c.isDigit() } },
                                    label = { Text(s.targetTemp) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(onClick = {
                                    val t = customTemp.toIntOrNull() ?: 0
                                    moonraker.setChamberTarget(gh.heaterName, t)
                                }) { Text(s.set) }
                                OutlinedButton(onClick = {
                                    val t = customTemp.toIntOrNull() ?: 0
                                    moonraker.waitChamberTemp(gh.heaterName, t)
                                }) { Text(f.waitTempBtn, style = MaterialTheme.typography.labelSmall) }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatAceRemainSec(sec: Int): String {
    if (sec <= 0) return "0:00"
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%02d:%02d", m, s)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MultiAceCard(
    state: PrinterState,
    moonraker: MoonrakerClient,
    isWide: Boolean = false,
    isSnapmakerCloud: Boolean = false
) {
    val units = state.aceUnitStates
    val ma = state.multiAce
    if (units.isEmpty() && state.aceUnits.isEmpty() && !ma.detected) return
    val f = rememberPrinterToolsStrings()
    var showSettingsDialog by remember { mutableStateOf(false) }
    var editingSlot by remember { mutableStateOf<Pair<Int, AceSlotInfo>?>(null) }

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(f.multiAceTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (ma.currentIndex != null) {
                            val cur = ma.currentIndex
                            val unitNum = cur / 4 + 1
                            val slotNum = cur % 4 + 1
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    "${f.aceActiveHeadLabel}: T$cur (ACE #$unitNum #$slotNum)",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = { moonraker.refreshAceState() },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = "Refresh ACE",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { showSettingsDialog = true },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                Icons.Default.Settings,
                                contentDescription = f.aceSettingsTitle,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (ma.mode.isNotBlank() || ma.headSource.isNotBlank() || ma.swapInProgress || ma.lastSwapResult.isNotBlank()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (ma.mode.isNotBlank()) {
                            AssistChip(onClick = {}, label = { Text("Mode: ${ma.mode}", style = MaterialTheme.typography.labelSmall) })
                        }
                        if (ma.headSource.isNotBlank()) {
                            val manualPart = if (!ma.headSource.contains("→")) ma.headManual?.let { " (#$it)" } ?: "" else ""
                            AssistChip(onClick = {}, label = { Text("Head: ${ma.headSource}$manualPart", style = MaterialTheme.typography.labelSmall) })
                        }
                        if (ma.swapInProgress) {
                            Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = RoundedCornerShape(8.dp)) {
                                Text(
                                    buildString {
                                        append(f.aceSwapInProgress)
                                        if (ma.swapPhase.isNotBlank()) append(": ${ma.swapPhase}")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        } else if (ma.lastSwapResult.isNotBlank()) {
                            AssistChip(onClick = {}, label = { Text(ma.lastSwapResult, style = MaterialTheme.typography.labelSmall) })
                        }
                    }
                }

                if (ma.hasChangeToolMacro) {
                    val maxTools = (units.size.coerceAtLeast(1) * 4).coerceAtMost(16)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (tIdx in 0 until maxTools) {
                            FilterChip(
                                selected = ma.currentIndex == tIdx,
                                onClick = { moonraker.aceChangeTool(tIdx) },
                                label = { Text("T$tIdx", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                if (units.isEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.aceUnits.forEach { u ->
                            AssistChip(onClick = {}, label = { Text(u, style = MaterialTheme.typography.labelSmall) })
                        }
                    }
                    if (ma.hasDryerMacro) {
                        var dryerTempText by remember { mutableStateOf("50") }
                        var dryerDurText by remember { mutableStateOf("240") }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = dryerTempText,
                                onValueChange = { dryerTempText = it.filter { c -> c.isDigit() } },
                                label = { Text(f.aceDryerTemp, style = MaterialTheme.typography.labelSmall) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = dryerDurText,
                                onValueChange = { dryerDurText = it.filter { c -> c.isDigit() } },
                                label = { Text(f.aceDryerDuration, style = MaterialTheme.typography.labelSmall) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(onClick = {
                                moonraker.aceStartDryer(0, dryerTempText.toIntOrNull() ?: 50, dryerDurText.toIntOrNull() ?: 240)
                            }) { Text(f.aceDryerStart, style = MaterialTheme.typography.labelSmall) }
                            OutlinedButton(onClick = { moonraker.aceStopDryer(0) }) {
                                Text(f.aceDryerStop, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }

        units.forEach { unit ->
            val slots = unit.slots.ifEmpty { List(4) { AceSlotInfo(index = it) } }
            val actionLow = unit.action.trim().lowercase()
            val actionBusy = actionLow.isNotBlank() && actionLow !in setOf("idle", "stop", "none", "ready")
            val dryerRunning = unit.dryerRemainSec > 0 ||
                (unit.dryerStatus.isNotBlank() && unit.dryerStatus.lowercase() !in setOf("stop", "stopped", "off", "idle", "none"))

            var dryerTempText by remember(unit.index, unit.dryerTargetTemp) {
                mutableStateOf((if (unit.dryerTargetTemp > 0) unit.dryerTargetTemp else 50).toString())
            }
            var dryerDurText by remember(unit.index, unit.dryerDurationMin) {
                mutableStateOf((if (unit.dryerDurationMin > 0) unit.dryerDurationMin else 240).toString())
            }
            var dryerExpanded by remember(unit.index) {
                mutableStateOf(dryerRunning || unit.autoDryRunning)
            }
            LaunchedEffect(dryerRunning, unit.autoDryRunning) {
                if (dryerRunning || unit.autoDryRunning) dryerExpanded = true
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FlowRow(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(unit.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            if (unit.protocol.isNotBlank()) {
                                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(6.dp)) {
                                    Text(unit.protocol, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            }
                            if (unit.status.isNotBlank()) {
                                Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(6.dp)) {
                                    Text(unit.status, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            }
                            if (actionBusy) {
                                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(6.dp)) {
                                    Text(unit.action, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            }
                            if (unit.enableRfid) {
                                Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = RoundedCornerShape(6.dp)) {
                                    Text("RFID", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            unit.temp?.let { t ->
                                Text(String.format(Locale.US, "%.1f°C", t), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            }
                            if (unit.hasHumidity) {
                                unit.humidity?.let { h ->
                                    Text(String.format(Locale.US, "%.0f%% RH", h), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            if (actionBusy) {
                                Button(
                                    onClick = { moonraker.aceStop(unit.index, 0) },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) { Text(f.aceStopBtn, style = MaterialTheme.typography.labelSmall) }
                            }
                        }
                    }

                    slots.chunked(if (isWide) 2 else 1).forEach { rowSlots ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            rowSlots.forEach { slot ->
                                val globalSlotIdx = unit.index * 4 + slot.index
                                val isLoaded = slot.status.equals("loaded", true) || ma.currentIndex == globalSlotIdx
                                val isReady = slot.status.equals("ready", true)
                                val isAssistActive = ma.activeFeedAssistSlot == globalSlotIdx
                                val isLocked = "${unit.index}:${slot.index}" in ma.ejectLockSlots
                                val statusLabel = when {
                                    isLoaded -> f.aceLoadedSlot
                                    isReady -> f.aceReadySlot
                                    slot.status.isBlank() || slot.status.equals("empty", true) -> f.aceEmptySlot
                                    else -> slot.status
                                }
                                val dotColor = slot.colorHex?.let { Color(0xFF000000L or (it and 0xFFFFFFL)) } ?: Color(0xFF64748B)
                                val details = listOf(slot.subType, slot.brand, slot.source).filter { it.isNotBlank() }.joinToString(" • ")
                                val subLine = buildString {
                                    append("ACE #${unit.index + 1} #${slot.index + 1}")
                                    if (details.isNotBlank()) append(" • $details")
                                }
                                val showPark = ma.hasParkMacro || ma.hasChangeToolMacro || unit.slots.isNotEmpty()

                                Surface(
                                    tonalElevation = if (isLoaded) 4.dp else 1.dp,
                                    border = if (isLoaded) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { editingSlot = unit.index to slot }
                                                    .padding(4.dp),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .clip(CircleShape)
                                                        .background(dotColor)
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        "${if (isLocked) "🔒 " else ""}#${slot.index + 1} • ${slot.material.ifBlank { f.aceEmptySlot }}",
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        subLine,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = Color.Gray,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Surface(
                                                    color = when {
                                                        isLoaded -> MaterialTheme.colorScheme.primaryContainer
                                                        isReady -> MaterialTheme.colorScheme.secondaryContainer
                                                        else -> MaterialTheme.colorScheme.surfaceVariant
                                                    },
                                                    shape = RoundedCornerShape(6.dp)
                                                ) {
                                                    Text(
                                                        statusLabel,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { editingSlot = unit.index to slot },
                                                    modifier = Modifier.size(32.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Default.Edit,
                                                        contentDescription = f.aceEditSlotTitle,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = { moonraker.aceFeed(unit.index, slot.index) },
                                                modifier = Modifier.weight(1f),
                                                contentPadding = PaddingValues(horizontal = 4.dp)
                                            ) { Text(f.aceFeedBtn, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                            OutlinedButton(
                                                onClick = { moonraker.aceRetract(unit.index, slot.index) },
                                                modifier = Modifier.weight(1f),
                                                contentPadding = PaddingValues(horizontal = 4.dp)
                                            ) { Text(f.aceRetractBtn, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                            if (showPark) {
                                                OutlinedButton(
                                                    onClick = { moonraker.aceParkToToolhead(unit.index, slot.index) },
                                                    modifier = Modifier.weight(1f),
                                                    contentPadding = PaddingValues(horizontal = 4.dp)
                                                ) { Text(f.aceParkBtn, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                            }
                                            if (isAssistActive) {
                                                Button(
                                                    onClick = { moonraker.aceSetFeedAssist(unit.index, slot.index, false) },
                                                    modifier = Modifier.weight(1f),
                                                    contentPadding = PaddingValues(horizontal = 4.dp)
                                                ) { Text(f.aceFeedAssistStopBtn, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                            } else {
                                                OutlinedButton(
                                                    onClick = { moonraker.aceSetFeedAssist(unit.index, slot.index, true) },
                                                    modifier = Modifier.weight(1f),
                                                    contentPadding = PaddingValues(horizontal = 4.dp)
                                                ) { Text(f.aceFeedAssistBtn, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                            }
                                        }
                                    }
                                }
                            }
                            if (isWide && rowSlots.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }

                    if (unit.hasDryer) {
                        val dryerSummary = when {
                            dryerRunning -> "${f.dryingLabel}: ${unit.dryerTargetTemp}°C • ${f.aceDryerRemaining} ${formatAceRemainSec(unit.dryerRemainSec)}"
                            unit.autoDryRunning -> f.aceAutoDryRunning
                            unit.autoDryEnabled -> "Auto-RH ${unit.autoDryRhStart}%→${unit.autoDryRhEnd}%"
                            unit.dryerStatus.isNotBlank() -> unit.dryerStatus
                            else -> ""
                        }
                        Surface(
                            tonalElevation = 1.dp,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { dryerExpanded = !dryerExpanded }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(f.aceDryerTitle, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                        if (dryerSummary.isNotBlank()) {
                                            Surface(
                                                color = if (dryerRunning || unit.autoDryRunning) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    dryerSummary,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (dryerRunning || unit.autoDryRunning) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        if (dryerExpanded) "▾" else "▸",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (dryerExpanded) {
                                    Column(
                                        modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            listOf(
                                                Triple("PLA 45°C / 240m", 45, 240),
                                                Triple("PETG 55°C / 240m", 55, 240),
                                                Triple("ABS 65°C / 360m", 65, 360)
                                            ).forEach { (label, t, d) ->
                                                AssistChip(
                                                    onClick = {
                                                        dryerTempText = t.toString()
                                                        dryerDurText = d.toString()
                                                        moonraker.aceStartDryer(unit.index, t, d)
                                                    },
                                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                                                )
                                            }
                                        }

                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            OutlinedTextField(
                                                value = dryerTempText,
                                                onValueChange = { dryerTempText = it.filter { c -> c.isDigit() } },
                                                label = { Text(f.aceDryerTemp, style = MaterialTheme.typography.labelSmall) },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                singleLine = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                            OutlinedTextField(
                                                value = dryerDurText,
                                                onValueChange = { dryerDurText = it.filter { c -> c.isDigit() } },
                                                label = { Text(f.aceDryerDuration, style = MaterialTheme.typography.labelSmall) },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                singleLine = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Button(
                                                onClick = {
                                                    val t = dryerTempText.toIntOrNull() ?: 50
                                                    val d = dryerDurText.toIntOrNull() ?: 240
                                                    moonraker.aceStartDryer(unit.index, t, d)
                                                },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                            ) { Text(f.aceDryerStart, style = MaterialTheme.typography.labelSmall) }
                                            OutlinedButton(
                                                onClick = { moonraker.aceStopDryer(unit.index) },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                            ) { Text(f.aceDryerStop, style = MaterialTheme.typography.labelSmall) }
                                        }

                                        if (unit.hasHumidity || unit.autoDryEnabled || ma.detected) {
                                            var autoDryEn by remember(unit.index, unit.autoDryEnabled) { mutableStateOf(unit.autoDryEnabled) }
                                            var rhStartTxt by remember(unit.index, unit.autoDryRhStart) { mutableStateOf(unit.autoDryRhStart.toString()) }
                                            var rhEndTxt by remember(unit.index, unit.autoDryRhEnd) { mutableStateOf(unit.autoDryRhEnd.toString()) }
                                            var adTempTxt by remember(unit.index, unit.autoDryTemp) { mutableStateOf(unit.autoDryTemp.toString()) }
                                            var adAddTxt by remember(unit.index, unit.autoDryAddTime) { mutableStateOf(unit.autoDryAddTime.toString()) }

                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Switch(
                                                        checked = autoDryEn,
                                                        onCheckedChange = { checked ->
                                                            autoDryEn = checked
                                                            moonraker.aceSetAutoDry(
                                                                unitIdx = unit.index,
                                                                enable = checked,
                                                                rhStart = rhStartTxt.toIntOrNull() ?: unit.autoDryRhStart,
                                                                rhEnd = rhEndTxt.toIntOrNull() ?: unit.autoDryRhEnd,
                                                                temp = adTempTxt.toIntOrNull() ?: unit.autoDryTemp,
                                                                addTime = adAddTxt.toIntOrNull() ?: unit.autoDryAddTime
                                                            )
                                                        }
                                                    )
                                                    Text(f.aceAutoDryTitle, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                                }
                                                if (unit.autoDryRunning) {
                                                    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = RoundedCornerShape(6.dp)) {
                                                        Text(
                                                            f.aceAutoDryRunning,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                OutlinedTextField(
                                                    value = rhStartTxt,
                                                    onValueChange = { rhStartTxt = it.filter { c -> c.isDigit() } },
                                                    label = { Text(f.aceAutoDryRhStart, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                    singleLine = true,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                OutlinedTextField(
                                                    value = rhEndTxt,
                                                    onValueChange = { rhEndTxt = it.filter { c -> c.isDigit() } },
                                                    label = { Text(f.aceAutoDryRhEnd, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                    singleLine = true,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                OutlinedTextField(
                                                    value = adTempTxt,
                                                    onValueChange = { adTempTxt = it.filter { c -> c.isDigit() } },
                                                    label = { Text(f.aceAutoDryTemp, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                    singleLine = true,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                OutlinedTextField(
                                                    value = adAddTxt,
                                                    onValueChange = { adAddTxt = it.filter { c -> c.isDigit() } },
                                                    label = { Text(f.aceAutoDryAddTime, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                    singleLine = true,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                                OutlinedButton(
                                                    onClick = {
                                                        moonraker.aceSetAutoDry(
                                                            unitIdx = unit.index,
                                                            enable = autoDryEn,
                                                            rhStart = rhStartTxt.toIntOrNull() ?: unit.autoDryRhStart,
                                                            rhEnd = rhEndTxt.toIntOrNull() ?: unit.autoDryRhEnd,
                                                            temp = adTempTxt.toIntOrNull() ?: unit.autoDryTemp,
                                                            addTime = adAddTxt.toIntOrNull() ?: unit.autoDryAddTime
                                                        )
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                                ) { Text(f.aceAutoDryApply, style = MaterialTheme.typography.labelSmall) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingSlot?.let { (unitIdx, slot) ->
        AceSlotEditDialog(
            unitIdx = unitIdx,
            slot = slot,
            ma = ma,
            f = f,
            moonraker = moonraker,
            isSnapmakerCloud = isSnapmakerCloud,
            onDismiss = { editingSlot = null }
        )
    }

    if (showSettingsDialog) {
        MultiAceSettingsDialog(
            state = state,
            f = f,
            moonraker = moonraker,
            onDismiss = { showSettingsDialog = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AceSlotEditDialog(
    unitIdx: Int,
    slot: AceSlotInfo,
    ma: MultiAceOrchestrationState,
    f: PrinterToolsStrings,
    moonraker: MoonrakerClient,
    isSnapmakerCloud: Boolean = false,
    onDismiss: () -> Unit
) {
    val s = LocalStrings.current
    var material by remember(unitIdx, slot.index, slot.material) { mutableStateOf(slot.material.ifBlank { "PLA" }) }
    var brand by remember(unitIdx, slot.index, slot.brand) { mutableStateOf(slot.brand) }
    var subType by remember(unitIdx, slot.index, slot.subType) { mutableStateOf(slot.subType) }
    val initColor = slot.colorHex?.let { 0xFF000000L or (it and 0xFFFFFFL) } ?: FilamentPalette[slot.index % FilamentPalette.size]
    var selectedColor by remember(unitIdx, slot.index, initColor) { mutableLongStateOf(initColor) }
    var hexText by remember(unitIdx, slot.index, initColor) {
        mutableStateOf(String.format(Locale.US, "#%06X", initColor and 0xFFFFFFL))
    }
    var isLocked by remember(unitIdx, slot.index, ma.ejectLockSlots) {
        mutableStateOf("${unitIdx}:${slot.index}" in ma.ejectLockSlots)
    }

    val materialsList = remember(ma.availableMaterials, material) {
        buildList {
            val seen = HashSet<String>()
            (MaterialPresets.map { it.first } + ma.availableMaterials + listOf(material)).forEach { m ->
                val clean = m.trim()
                if (clean.isNotEmpty() && seen.add(clean.uppercase(Locale.US))) add(clean)
            }
        }
    }
    val paletteWithCurrent = remember(selectedColor) {
        if (FilamentPalette.any { (it and 0xFFFFFFL) == (selectedColor and 0xFFFFFFL) }) {
            FilamentPalette
        } else {
            listOf(selectedColor) + FilamentPalette
        }
    }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${f.aceEditSlotTitle} • ACE #${unitIdx + 1} #${slot.index + 1}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(f.aceSlotOverrideHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (isSnapmakerCloud) {
                    Text(
                        s.snapmakerOverrideUnavailableHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    materialsList.forEach { mat ->
                        FilterChip(
                            selected = material.equals(mat, ignoreCase = true),
                            enabled = !isSnapmakerCloud,
                            onClick = { material = mat },
                            label = { Text(mat, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                OutlinedTextField(
                    value = material,
                    onValueChange = { material = it },
                    enabled = !isSnapmakerCloud,
                    label = { Text(f.aceCustomMaterialLabel, style = MaterialTheme.typography.labelSmall) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = brand,
                        onValueChange = { brand = it },
                        enabled = !isSnapmakerCloud,
                        label = { Text(f.aceBrandLabel, style = MaterialTheme.typography.labelSmall) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = subType,
                        onValueChange = { subType = it },
                        enabled = !isSnapmakerCloud,
                        label = { Text(f.aceSubTypeLabel, style = MaterialTheme.typography.labelSmall) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(s.color, style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    paletteWithCurrent.forEach { hex ->
                        val isSel = (selectedColor and 0xFFFFFFL) == (hex and 0xFFFFFFL)
                        val r = (hex shr 16) and 0xFF
                        val g = (hex shr 8) and 0xFF
                        val b = hex and 0xFF
                        val isLight = (r * 299 + g * 587 + b * 114) / 1000 > 160
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .clickable(enabled = !isSnapmakerCloud) {
                                    selectedColor = hex
                                    hexText = String.format(Locale.US, "#%06X", hex and 0xFFFFFFL)
                                }
                        ) {
                            if (isSel) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = null,
                                    tint = if (isLight) Color.Black else Color.White,
                                    modifier = Modifier.align(Alignment.Center).size(18.dp)
                                )
                            }
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color(selectedColor))
                    )
                    OutlinedTextField(
                        value = hexText,
                        onValueChange = { raw ->
                            hexText = raw.take(7)
                            val clean = raw.trim().removePrefix("#")
                            if (clean.length == 6) {
                                clean.toLongOrNull(16)?.let { selectedColor = 0xFF000000L or it }
                            }
                        },
                        enabled = !isSnapmakerCloud,
                        label = { Text(f.aceHexColorLabel, style = MaterialTheme.typography.labelSmall) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🔒 ${f.aceEjectLock}", style = MaterialTheme.typography.bodySmall)
                    Switch(
                        checked = isLocked,
                        onCheckedChange = { locked ->
                            isLocked = locked
                            moonraker.multiAceSetEjectLock(unitIdx, slot.index, locked)
                        }
                    )
                }

                OutlinedButton(
                    enabled = !isSnapmakerCloud,
                    onClick = {
                        moonraker.aceClearSlotOverride(unitIdx, slot.index)
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(f.aceClearOverride)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSnapmakerCloud,
                onClick = {
                    val parsedColor = hexText.trim().removePrefix("#")
                        .takeIf { it.length == 6 }
                        ?.toLongOrNull(16)
                        ?.let { 0xFF000000L or it }
                        ?: selectedColor
                    moonraker.aceSetSlotOverride(
                        unitIdx = unitIdx,
                        slotIdx = slot.index,
                        material = material.trim().ifBlank { "PLA" },
                        colorHex = parsedColor,
                        brand = brand.trim().ifBlank { "Generic" },
                        subType = subType.trim().ifBlank { "Basic" }
                    )
                    onDismiss()
                }
            ) { Text(s.save) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(s.cancel) }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MultiAceSettingsDialog(
    state: PrinterState,
    f: PrinterToolsStrings,
    moonraker: MoonrakerClient,
    onDismiss: () -> Unit
) {
    val s = LocalStrings.current
    val ma = state.multiAce
    val unitCount = if (state.aceUnitStates.isNotEmpty()) state.aceUnitStates.size else state.aceUnits.size.coerceAtLeast(1)
    val toolheads = state.toolheads.ifEmpty { List(4) { ToolheadState(index = it, objectName = "extruder${if (it == 0) "" else it}", label = "T$it") } }

    var pendingMode by remember { mutableStateOf<String?>(null) }
    var purgeMatrix by remember(ma.purgeMatrix) { mutableStateOf(ma.purgeMatrix) }
    var purgeScaleText by remember(ma.purgeScale) { mutableStateOf(ma.purgeScale.toString()) }
    var purgeFloorText by remember(ma.purgeFloor) { mutableStateOf(ma.purgeFloor.toString()) }
    var purgeCapText by remember(ma.purgeCap) { mutableStateOf(ma.purgeCap.toString()) }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("⚙ ${f.aceSettingsTitle}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(f.aceModeLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "normal" to f.aceModeNormal,
                        "single" to f.aceModeSingle,
                        "head" to f.aceModeHead,
                        "multi" to f.aceModeMulti
                    ).forEach { (mKey, mLabel) ->
                        FilterChip(
                            selected = ma.mode.equals(mKey, ignoreCase = true),
                            onClick = {
                                if (state.toolheads.any { it.filamentLoaded == true }) {
                                    pendingMode = mKey
                                } else {
                                    moonraker.multiAceSetMode(mKey)
                                }
                            },
                            label = { Text(mLabel, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Text(f.aceModeRebootHint, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                HorizontalDivider()
                Text(f.aceHeadWiringTitle, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                toolheads.forEach { th ->
                    val hIdx = th.index
                    val isManual = hIdx in ma.headManualList || th.manual
                    val isFeeder = !isManual && (ma.headFeederMap[hIdx] == true || th.feeder)
                    val mappedAce = if (!isManual && !isFeeder) (ma.headAceMap[hIdx] ?: th.aceIndex ?: -1) else -1
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(th.label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, modifier = Modifier.width(34.dp))
                        FlowRow(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            for (u in 0 until unitCount) {
                                FilterChip(
                                    selected = mappedAce == u,
                                    onClick = { moonraker.multiAceSetHeadAce(hIdx, u) },
                                    label = { Text("ACE #${u + 1}", style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                            FilterChip(
                                selected = isFeeder,
                                onClick = { moonraker.multiAceSetHeadFeeder(hIdx, !isFeeder) },
                                label = { Text(f.feederSourceLabel, style = MaterialTheme.typography.labelSmall) }
                            )
                            FilterChip(
                                selected = isManual,
                                onClick = { moonraker.multiAceSetHeadManual(hIdx, !isManual) },
                                label = { Text(f.aceManualHead, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                HorizontalDivider()
                Text(f.aceTogglesTitle, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                listOf(
                    Triple("airprint_detection", ma.airprintDetection, f.aceToggleAirprint),
                    Triple("quad_replenish", ma.quadReplenish, f.aceToggleQuadReplenish),
                    Triple("quad_first", ma.quadFirst, f.aceToggleQuadFirst),
                    Triple("pa_sync", ma.paSync, f.aceTogglePaSync),
                    Triple("pickup_cleaning", ma.pickupCleaning, f.aceTogglePickupCleaning),
                    Triple("remember_filament", ma.rememberFilament, f.aceToggleRememberFilament),
                    Triple("confirm_commands", ma.confirmCommands, f.aceToggleConfirmCommands)
                ).forEach { (key, checked, label) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Switch(
                            checked = checked,
                            onCheckedChange = { en -> moonraker.multiAceSetToggle(key, en) }
                        )
                    }
                }

                HorizontalDivider()
                Text(f.acePurgeTitle, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(f.acePurgeMatrix, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Switch(
                        checked = purgeMatrix,
                        onCheckedChange = { en ->
                            purgeMatrix = en
                            moonraker.multiAceSetToggle("purge_matrix", en)
                        }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = purgeScaleText,
                        onValueChange = { purgeScaleText = it.filter { c -> c.isDigit() } },
                        label = { Text(f.acePurgeScale, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = purgeFloorText,
                        onValueChange = { purgeFloorText = it.filter { c -> c.isDigit() } },
                        label = { Text(f.acePurgeFloor, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = purgeCapText,
                        onValueChange = { purgeCapText = it.filter { c -> c.isDigit() } },
                        label = { Text(f.acePurgeCap, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            moonraker.multiAceSetPurge(
                                scale = purgeScaleText.toIntOrNull(),
                                floor = purgeFloorText.toIntOrNull(),
                                cap = purgeCapText.toIntOrNull(),
                                matrix = purgeMatrix
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text(f.acePurgeApply, style = MaterialTheme.typography.labelSmall) }
                    OutlinedButton(
                        onClick = { moonraker.multiAceSetPurge(defaults = true) },
                        modifier = Modifier.weight(1f)
                    ) { Text(f.acePurgeDefaults, style = MaterialTheme.typography.labelSmall) }
                }

                HorizontalDivider()
                Text(f.acePreflightCopiesTitle, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(f.acePreflightMaxCopies, style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        (1..4).forEach { n ->
                            FilterChip(
                                selected = ma.preflightMaxCopies == n,
                                onClick = { moonraker.multiAceSetPreflightCopies(n, ma.preflightCopiesStrict) },
                                label = { Text("$n", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(f.acePreflightStrict, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Switch(
                        checked = ma.preflightCopiesStrict,
                        onCheckedChange = { en -> moonraker.multiAceSetPreflightCopies(ma.preflightMaxCopies, en) }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(s.close) }
        }
    )

    pendingMode?.let { targetMode ->
        AppAlertDialog(
            onDismissRequest = { pendingMode = null },
            title = { Text(f.aceModeLabel) },
            text = { Text(f.aceModeLoadedWarn) },
            confirmButton = {
                Button(onClick = {
                    moonraker.multiAceSetMode(targetMode)
                    pendingMode = null
                }) { Text(s.save) }
            },
            dismissButton = {
                TextButton(onClick = { pendingMode = null }) { Text(s.cancel) }
            }
        )
    }
}



