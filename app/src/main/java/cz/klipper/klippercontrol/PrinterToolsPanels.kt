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
    val updatingPrefix: String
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
        systemAndUpdatesBtn = "Systém hostitele, služby & aktualizace",
        systemAndUpdatesTitle = "Systém, služby & Update Manager",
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
        updatingPrefix = "Aktualizuji"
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
        systemAndUpdatesBtn = "Host-System, Dienste & Updates",
        systemAndUpdatesTitle = "System, Dienste & Update Manager",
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
        updatingPrefix = "Aktualisiere"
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
        systemAndUpdatesBtn = "System hosta, usługi i aktualizacje",
        systemAndUpdatesTitle = "System, usługi i Update Manager",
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
        updatingPrefix = "Aktualizuję"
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
        systemAndUpdatesBtn = "Sistema host, servicios y actualizaciones",
        systemAndUpdatesTitle = "Sistema, servicios y Update Manager",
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
        updatingPrefix = "Actualizando"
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
        systemAndUpdatesBtn = "Système hôte, services & mises à jour",
        systemAndUpdatesTitle = "Système, services & Update Manager",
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
        updatingPrefix = "Mise à jour"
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
        systemAndUpdatesBtn = "主机系统、服务与更新",
        systemAndUpdatesTitle = "系统、服务与 Update Manager",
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
        updatingPrefix = "正在更新"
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
        systemAndUpdatesBtn = "Host System, Services & Updates",
        systemAndUpdatesTitle = "System, Services & Update Manager",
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
        updatingPrefix = "Updating"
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
        "updatingPrefix" to d.updatingPrefix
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
            updatingPrefix = g("updatingPrefix", base.updatingPrefix)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SystemHealthAndUpdatesDialog(
    moonraker: MoonrakerClient,
    onDismiss: () -> Unit
) {
    val f = rememberPrinterToolsStrings()
    val s = LocalStrings.current
    var stats by remember { mutableStateOf<SystemStatsInfo?>(null) }
    var updates by remember { mutableStateOf<List<UpdateRepoInfo>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var actionMsg by remember { mutableStateOf<String?>(null) }

    fun reloadAll() {
        loading = true
        moonraker.fetchSystemStats { st ->
            stats = st
            loading = false
        }
        moonraker.fetchUpdateStatus { list, _ ->
            updates = list
        }
    }

    LaunchedEffect(Unit) { reloadAll() }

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
                modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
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
                    if (st.osDistro.isNotBlank()) {
                        Text(st.osDistro, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val cpuRatio = (st.cpuPercent / 100.0).toFloat().coerceIn(0f, 1f)
                    Text(String.format(Locale.US, "CPU: %.1f%% %s", st.cpuPercent, st.hostTempC?.let { String.format(Locale.US, "(%.1f °C)", it) }.orEmpty()), style = MaterialTheme.typography.bodySmall)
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

                    if (st.throttledFlags.isNotEmpty()) {
                        Text(
                            "⚠ ${st.throttledFlags.joinToString(", ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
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
