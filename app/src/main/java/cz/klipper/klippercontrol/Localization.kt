package cz.klipper.klippercontrol

import androidx.compose.runtime.compositionLocalOf
import org.json.JSONObject
import java.io.File
import java.util.Locale

enum class AppLanguage(val code: String, val label: String) {
    AUTO("auto", "Auto (Systém)"),
    CS("cs", "Čeština"),
    EN("en", "English"),
    DE("de", "Deutsch"),
    PL("pl", "Polski"),
    ES("es", "Español"),
    FR("fr", "Français"),
    ZH("zh", "中文")
}

class AppStrings private constructor(private val values: Map<String, String>) {
    private fun str(key: String, default: String = ""): String = values[key] ?: default

    val thisMonthLabel: String get() = str("thisMonthLabel")
    val powerLimitWattsLabel: String get() = str("powerLimitWattsLabel")
    val powerLimitNotifTitle: String get() = str("powerLimitNotifTitle")
    val powerLimitNotifText: String get() = str("powerLimitNotifText")
    val autoOffDoneText: String get() = str("autoOffDoneText")
    val sortSizeDesc: String get() = str("sortSizeDesc")
    val sortSizeAsc: String get() = str("sortSizeAsc")
    val sortDateDesc: String get() = str("sortDateDesc")
    val filterAll: String get() = str("filterAll")
    val filterDownloaded: String get() = str("filterDownloaded")
    val selectAll: String get() = str("selectAll")
    val deselectAll: String get() = str("deselectAll")
    val moveAction: String get() = str("moveAction")
    val moveRenameTitle: String get() = str("moveRenameTitle")
    val moveMultipleTitle: String get() = str("moveMultipleTitle")
    val newPathLabel: String get() = str("newPathLabel")
    val targetFolderLabel: String get() = str("targetFolderLabel")
    val deletedCountPrefix: String get() = str("deletedCountPrefix")
    val movedCountPrefix: String get() = str("movedCountPrefix")
    val filesCountLabel: String get() = str("filesCountLabel")
    val shellyMqttCalcLabel: String get() = str("shellyMqttCalcLabel")
    val quickActionsTitle: String get() = str("quickActionsTitle")
    val pidTuningTitle: String get() = str("pidTuningTitle")
    val motorsOffAction: String get() = str("motorsOffAction")
    val bedLabel: String get() = str("bedLabel")
    val pidSaveHint: String get() = str("pidSaveHint")
    val autoSwitchLanCfTitle: String get() = str("autoSwitchLanCfTitle")
    val autoSwitchLanCfDesc: String get() = str("autoSwitchLanCfDesc")
    val uploadToPrinterTitle: String get() = str("uploadToPrinterTitle")
    val uploadOnly: String get() = str("uploadOnly")
    val cannotReadFile: String get() = str("cannotReadFile")
    val uploadedPrefix: String get() = str("uploadedPrefix")
    val tabTimelapse: String get() = str("tabTimelapse")
    val tabHistory: String get() = str("tabHistory")
    val timelapseSaved: String get() = str("timelapseSaved")
    val historyPrintsLabel: String get() = str("historyPrintsLabel")
    val printHistoryTitle: String get() = str("printHistoryTitle")
    val energyEstimateLabel: String get() = str("energyEstimateLabel")
    val downloadingTimelapse: String get() = str("downloadingTimelapse")
    val downloadingForSave: String get() = str("downloadingForSave")
    val playAction: String get() = str("playAction")
    val energyPriceTitle: String get() = str("energyPriceTitle")
    val pricePerKwhLabel: String get() = str("pricePerKwhLabel")
    val avgWattsEstimateLabel: String get() = str("avgWattsEstimateLabel")
    val currencyLabel: String get() = str("currencyLabel")
    val snapshotIntervalLabel: String get() = str("snapshotIntervalLabel")
    val remoteUrlHint: String get() = str("remoteUrlHint")
    val useRemoteLabel: String get() = str("useRemoteLabel")
    val remoteTokenHint: String get() = str("remoteTokenHint")
    val shellyRemoteUrlHint: String get() = str("shellyRemoteUrlHint")
    val snapshotLoading: String get() = str("snapshotLoading")
    val snapshotOk: String get() = str("snapshotOk")
    val snapshotError: String get() = str("snapshotError")
    val emptyResponse: String get() = str("emptyResponse")
    val invalidJpeg: String get() = str("invalidJpeg")
    val otherTempsTitle: String get() = str("otherTempsTitle")
    val lightsTitle: String get() = str("lightsTitle")
    val fansTitle: String get() = str("fansTitle")
    val filamentLabel: String get() = str("filamentLabel")
    val motionLimitsTitle: String get() = str("motionLimitsTitle")
    val maxVelocityLabel: String get() = str("maxVelocityLabel")
    val maxAccelLabel: String get() = str("maxAccelLabel")
    val minCruiseRatioLabel: String get() = str("minCruiseRatioLabel")
    val accelToDecelLabel: String get() = str("accelToDecelLabel")
    val scvLabel: String get() = str("scvLabel")
    val pressureAdvanceLabel: String get() = str("pressureAdvanceLabel")
    val paSmoothTimeLabel: String get() = str("paSmoothTimeLabel")
    val fwRetractionTitle: String get() = str("fwRetractionTitle")
    val retractLengthLabel: String get() = str("retractLengthLabel")
    val retractSpeedLabel: String get() = str("retractSpeedLabel")
    val unretractExtraLabel: String get() = str("unretractExtraLabel")
    val unretractSpeedLabel: String get() = str("unretractSpeedLabel")
    val fleetTitle: String get() = str("fleetTitle")
    val fleetButton: String get() = str("fleetButton")
    val backupSectionTitle: String get() = str("backupSectionTitle")
    val exportJson: String get() = str("exportJson")
    val importJson: String get() = str("importJson")
    val backupExportSuccess: String get() = str("backupExportSuccess")
    val backupImportSuccess: String get() = str("backupImportSuccess")
    val tabConsole: String get() = str("tabConsole")
    val consoleTitle: String get() = str("consoleTitle")
    val clearConsole: String get() = str("clearConsole")
    val noMacrosFound: String get() = str("noMacrosFound")
    val autoPowerOffTitle: String get() = str("autoPowerOffTitle")
    val autoPowerOffDesc: String get() = str("autoPowerOffDesc")
    val layerLabel: String get() = str("layerLabel")
    val etaLabel: String get() = str("etaLabel")
    val etaFinishAt: String get() = str("etaFinishAt")
    val zOffsetLabel: String get() = str("zOffsetLabel")
    val speedLabel: String get() = str("speedLabel")
    val flowLabel: String get() = str("flowLabel")
    val appSectionTitle: String get() = str("appSectionTitle")
    val bgServiceTitle: String get() = str("bgServiceTitle")
    val bgServiceDesc: String get() = str("bgServiceDesc")
    val stopAction: String get() = str("stopAction")
    val notifPrintComplete: String get() = str("notifPrintComplete")
    val notifPrintPaused: String get() = str("notifPrintPaused")
    val notifPrintError: String get() = str("notifPrintError")
    val notifProgressSuffix: String get() = str("notifProgressSuffix")
    val notifUnknownFile: String get() = str("notifUnknownFile")
    val addPrinter: String get() = str("addPrinter")
    val newPrinter: String get() = str("newPrinter")
    val printerName: String get() = str("printerName")
    val optionalSuffix: String get() = str("optionalSuffix")
    val powerLabel: String get() = str("powerLabel")
    val powerSectionTitle: String get() = str("powerSectionTitle")
    val powerNone: String get() = str("powerNone")
    val powerShelly: String get() = str("powerShelly")
    val powerMqtt: String get() = str("powerMqtt")
    val shellyIpHint: String get() = str("shellyIpHint")
    val mqttPrefixHint: String get() = str("mqttPrefixHint")
    val mqttBrokerTitle: String get() = str("mqttBrokerTitle")
    val mqttBrokerIp: String get() = str("mqttBrokerIp")
    val mqttPort: String get() = str("mqttPort")
    val mqttUser: String get() = str("mqttUser")
    val mqttPass: String get() = str("mqttPass")
    val saveMqtt: String get() = str("saveMqtt")
    val totalEnergyLabel: String get() = str("totalEnergyLabel")
    val turnOffAction: String get() = str("turnOffAction")
    val printingPowerWarningTitle: String get() = str("printingPowerWarningTitle")
    val printingPowerWarningText: String get() = str("printingPowerWarningText")
    val tabFiles: String get() = str("tabFiles")
    val tabSlicer: String get() = str("tabSlicer", "Slicer")
    val uploadGcode: String get() = str("uploadGcode")
    val uploadConfig: String get() = str("uploadConfig")
    val uploadAndPrint: String get() = str("uploadAndPrint")
    val searchFile: String get() = str("searchFile")
    val startPrintTitle: String get() = str("startPrintTitle")
    val printAction: String get() = str("printAction")
    val deleteFileTitle: String get() = str("deleteFileTitle")
    val deleteFileConfirm: String get() = str("deleteFileConfirm")
    val deleteAction: String get() = str("deleteAction")
    val saveAndRestart: String get() = str("saveAndRestart")
    val saved: String get() = str("saved")
    val uploading: String get() = str("uploading")
    val errorPrefix: String get() = str("errorPrefix")
    val tabPrinter: String get() = str("tabPrinter")
    val tabControl: String get() = str("tabControl")
    val tabHeads: String get() = str("tabHeads")
    val tabFw: String get() = str("tabFw")
    val tabSettings: String get() = str("tabSettings")
    val online: String get() = str("online")
    val offline: String get() = str("offline")
    val cameraInactive: String get() = str("cameraInactive")
    val stop: String get() = str("stop")
    val connectCamera: String get() = str("connectCamera")
    val tempChart: String get() = str("tempChart")
    val printHeadsHint: String get() = str("printHeadsHint")
    val cooldownAll: String get() = str("cooldownAll")
    val select: String get() = str("select")
    val bedHint: String get() = str("bedHint")
    val printLabel: String get() = str("printLabel")
    val currentObject: String get() = str("currentObject")
    val pause: String get() = str("pause")
    val resume: String get() = str("resume")
    val cancel: String get() = str("cancel")
    val excludeBtn: String get() = str("excludeBtn")
    val targetTemp: String get() = str("targetTemp")
    val set: String get() = str("set")
    val back: String get() = str("back")
    val close: String get() = str("close")
    val save: String get() = str("save")
    val axisMovement: String get() = str("axisMovement")
    val homed: String get() = str("homed")
    val none: String get() = str("none")
    val gcodeAndMacros: String get() = str("gcodeAndMacros")
    val gcodeCommand: String get() = str("gcodeCommand")
    val send: String get() = str("send")
    val filterMacros: String get() = str("filterMacros")
    val headsAndFilaments: String get() = str("headsAndFilaments")
    val active: String get() = str("active")
    val detachHead: String get() = str("detachHead")
    val takeHead: String get() = str("takeHead")
    val loadFilament: String get() = str("loadFilament")
    val unloadFilament: String get() = str("unloadFilament")
    val material: String get() = str("material")
    val color: String get() = str("color")
    val loadTempLabel: String get() = str("loadTempLabel")
    val excludeTitle: String get() = str("excludeTitle")
    val excludeNoObjects: String get() = str("excludeNoObjects")
    val statusActive: String get() = str("statusActive")
    val statusPrinting: String get() = str("statusPrinting")
    val statusSelected: String get() = str("statusSelected")
    val statusExcluded: String get() = str("statusExcluded")
    val frontLabel: String get() = str("frontLabel")
    val tapPartHint: String get() = str("tapPartHint")
    val confirmExcludeTitle: String get() = str("confirmExcludeTitle")
    val confirmExcludeMsg: String get() = str("confirmExcludeMsg")
    val excludeAction: String get() = str("excludeAction")
    val fwSettings: String get() = str("fwSettings")
    val remoteScreen: String get() = str("remoteScreen")
    val refresh: String get() = str("refresh")
    val connectionSettings: String get() = str("connectionSettings")
    val status: String get() = str("status")
    val printerIp: String get() = str("printerIp")
    val moonrakerPort: String get() = str("moonrakerPort")
    val webrtcUrl: String get() = str("webrtcUrl")
    val saveAndConnect: String get() = str("saveAndConnect")
    val saveAndReconnect: String get() = str("saveAndReconnect")
    val printerSystem: String get() = str("printerSystem")
    val restartKlipper: String get() = str("restartKlipper")
    val fwRestart: String get() = str("fwRestart")
    val rebootPrinter: String get() = str("rebootPrinter")
    val languageLabel: String get() = str("languageLabel")
    val dashboardLayoutTitle: String get() = str("dashboardLayoutTitle")
    val dashboardLayoutDesc: String get() = str("dashboardLayoutDesc")
    val resetDefault: String get() = str("resetDefault")
    val cardCamera: String get() = str("cardCamera")
    val cardPrintStatus: String get() = str("cardPrintStatus")
    val cardHeadsBed: String get() = str("cardHeadsBed")
    val cardPower: String get() = str("cardPower")
    val cardTempChart: String get() = str("cardTempChart")
    val cardTuning: String get() = str("cardTuning")
    val cardSensors: String get() = str("cardSensors")
    val cardQuickActions: String get() = str("cardQuickActions")
    val cardConsole: String get() = str("cardConsole")
    val jsonTemplateBtn: String get() = str("jsonTemplateBtn")
    val loadLangJsonBtn: String get() = str("loadLangJsonBtn")
    val exportLangTemplateDialogTitle: String get() = str("exportLangTemplateDialogTitle")
    val importLangJsonDialogTitle: String get() = str("importLangJsonDialogTitle")
    val exportBackupDialogTitle: String get() = str("exportBackupDialogTitle")
    val importBackupDialogTitle: String get() = str("importBackupDialogTitle")
    val trayOpenApp: String get() = str("trayOpenApp")
    val trayExitApp: String get() = str("trayExitApp")
    val androidAutoFullTitle: String get() = str("androidAutoFullTitle")
    val androidAutoFullDesc: String get() = str("androidAutoFullDesc")
    val crashReportTitle: String get() = str("crashReportTitle")
    val crashCopyAndClear: String get() = str("crashCopyAndClear")
    val crashClear: String get() = str("crashClear")
    val widgetRefreshing: String get() = str("widgetRefreshing")
    val widgetNoIp: String get() = str("widgetNoIp")
    val widgetNoSnapshot: String get() = str("widgetNoSnapshot")
    val widgetError: String get() = str("widgetError")
    val statePrinting: String get() = str("statePrinting")
    val statePaused: String get() = str("statePaused")
    val stateComplete: String get() = str("stateComplete")
    val stateError: String get() = str("stateError")
    val stateCancelled: String get() = str("stateCancelled")
    val stateReady: String get() = str("stateReady")
    val bgServiceChannelName: String get() = str("bgServiceChannelName")
    val bgPreparing: String get() = str("bgPreparing")
    val notifChannelName: String get() = str("notifChannelName")
    val notifChannelDesc: String get() = str("notifChannelDesc")
    val pluginsTitle: String get() = str("pluginsTitle")
    val pluginsDesc: String get() = str("pluginsDesc")
    val installPluginBtn: String get() = str("installPluginBtn")
    val samplePluginBtn: String get() = str("samplePluginBtn")
    val noPluginsInstalled: String get() = str("noPluginsInstalled")
    val pluginSaved: String get() = str("pluginSaved")
    val pluginDeleted: String get() = str("pluginDeleted")
    val pluginLoadError: String get() = str("pluginLoadError")

    val slicerModeQuick: String get() = str("slicerModeQuick", "Quick Slice")
    val slicerModeFull: String get() = str("slicerModeFull", "Full Orca")
    val slicerHeadsCountFmt: String get() = str("slicerHeadsCountFmt", "%d heads")
    val slicerSyncBtn: String get() = str("slicerSyncBtn", "Sync")
    val slicerSyncAceBtn: String get() = str("slicerSyncAceBtn", "Sync ACE")
    val slicerSyncHeadsBtn: String get() = str("slicerSyncHeadsBtn", "Sync Heads")
    val slicerSyncAceHeadsBtn: String get() = str("slicerSyncAceHeadsBtn", "ACE + Heads")
    val slicerSyncHeadsOnlyBtn: String get() = str("slicerSyncHeadsOnlyBtn", "Heads only")
    val slicerSyncDesc: String get() = str("slicerSyncDesc", "Sync with Klipper")
    val slicerGcodeReadError: String get() = str("slicerGcodeReadError", "Failed to read G-code")
    val slicerQuickStartupTitle: String get() = str("slicerQuickStartupTitle", "Orca Slicer (Quick Mode)")
    val slicerFullStartupTitle: String get() = str("slicerFullStartupTitle", "Orca Slicer")
    val slicerPrepareTab: String get() = str("slicerPrepareTab", "Prepare")
    val slicerPreviewTab: String get() = str("slicerPreviewTab", "Preview")
    val slicerAddModel: String get() = str("slicerAddModel", "Add model")
    val slicerArrange: String get() = str("slicerArrange", "Arrange")
    val slicerAutoOrient: String get() = str("slicerAutoOrient", "Auto-orient")
    val slicerClearPlate: String get() = str("slicerClearPlate", "Clear")
    val slicerCenterView: String get() = str("slicerCenterView", "Center")
    val slicerDropModelHint: String get() = str("slicerDropModelHint", "Load a 3D model (STL / 3MF / OBJ / STEP)")
    val slicerChooseModelBtn: String get() = str("slicerChooseModelBtn", "Select model")
    val slicerLayerProgressFmt: String get() = str("slicerLayerProgressFmt", "Layer %1\$d/%2\$d")
    val slicerFirstSetupTitle: String get() = str("slicerFirstSetupTitle", "Initial Slicer Setup")
    val slicerFirstSetupDesc: String get() = str("slicerFirstSetupDesc", "Orca Slicer is ready. Create a profile from your connected Klipper printer or open the classic setup wizard.")
    val slicerCreateFromKlipper: String get() = str("slicerCreateFromKlipper", "Create from Klipper")
    val slicerOpenWizard: String get() = str("slicerOpenWizard", "Orca Wizard")
    val slicerResultTitle: String get() = str("slicerResultTitle", "Slice Result")
    val slicerErrorTitle: String get() = str("slicerErrorTitle", "Slicing Error")
    val slicerPrinterTitle: String get() = str("slicerPrinterTitle", "Printer")
    val slicerSyncHostBtn: String get() = str("slicerSyncHostBtn", "Sync host")
    val slicerBedBtn: String get() = str("slicerBedBtn", "Bed")
    val slicerSelectPrinter: String get() = str("slicerSelectPrinter", "Select printer…")
    val slicerNozzleFmt: String get() = str("slicerNozzleFmt", "Nozzle %s mm")
    val slicerEditBtn: String get() = str("slicerEditBtn", "Edit")
    val slicerCreatePrinterFromKlipper: String get() = str("slicerCreatePrinterFromKlipper", "Create printer from Klipper")
    val slicerFilamentsTitleFmt: String get() = str("slicerFilamentsTitleFmt", "Filaments (%d)")
    val slicerSlotEmptyFmt: String get() = str("slicerSlotEmptyFmt", "#%d empty")
    val slicerFilamentSlotFmt: String get() = str("slicerFilamentSlotFmt", "Filament %d")
    val slicerQuickSettingsTitle: String get() = str("slicerQuickSettingsTitle", "Quick Print Settings")
    val slicerAllSettingsBtn: String get() = str("slicerAllSettingsBtn", "All settings")
    val slicerProcessProfileHint: String get() = str("slicerProcessProfileHint", "Process profile…")
    val slicerLayerHeight: String get() = str("slicerLayerHeight", "Layer height")
    val slicerInfillDensity: String get() = str("slicerInfillDensity", "Infill")
    val slicerWallLoops: String get() = str("slicerWallLoops", "Wall loops")
    val slicerSupports: String get() = str("slicerSupports", "Supports")
    val slicerEnabledLabel: String get() = str("slicerEnabledLabel", "On")
    val slicerDisabledLabel: String get() = str("slicerDisabledLabel", "Off")
    val slicerSupportType: String get() = str("slicerSupportType", "Support type")
    val slicerBrim: String get() = str("slicerBrim", "Brim")
    val slicerSlicingProgress: String get() = str("slicerSlicingProgress", "Slicing…")
    val slicerCancelBtn: String get() = str("slicerCancelBtn", "Cancel")
    val slicerPreviewBtn: String get() = str("slicerPreviewBtn", "Preview")
    val slicerResliceBtn: String get() = str("slicerResliceBtn", "Re-slice")
    val slicerSliceBtn: String get() = str("slicerSliceBtn", "Slice")
    val slicerUploadBtn: String get() = str("slicerUploadBtn", "Upload")
    val slicerPrintBtn: String get() = str("slicerPrintBtn", "Print")
    val slicerSliceAndPrintBtn: String get() = str("slicerSliceAndPrintBtn", "Slice & Print")
    val slicerExportGcodeBtn: String get() = str("slicerExportGcodeBtn", "Export G-code")
    val slicerPrintTimeLabel: String get() = str("slicerPrintTimeLabel", "Print time")
    val slicerFilamentLabel: String get() = str("slicerFilamentLabel", "Filament")
    val slicerPrintOnTargetFmt: String get() = str("slicerPrintOnTargetFmt", "Print (%s)")
    val slicerUploadToTargetFmt: String get() = str("slicerUploadToTargetFmt", "Upload (%s)")
    val slicerUploadGcodeToKlipper: String get() = str("slicerUploadGcodeToKlipper", "Upload G-code to Klipper")
    val slicerPrintOnKlipper: String get() = str("slicerPrintOnKlipper", "Print on Klipper")
    val slicerDeviceNoHost: String get() = str("slicerDeviceNoHost", "No print host configured in Orca.")
    val slicerSyncToOrcaBtn: String get() = str("slicerSyncToOrcaBtn", "Sync to Orca")
    val slicerSyncPrinterFmt: String get() = str("slicerSyncPrinterFmt", "Sync %s")
    val slicerOpenWebUiBtn: String get() = str("slicerOpenWebUiBtn", "Open WebUI")
    val slicerFillFromKlipperControl: String get() = str("slicerFillFromKlipperControl", "Fill from KlipperControl")
    val slicerCustomFromKlipper: String get() = str("slicerCustomFromKlipper", "Custom from Klipper")
    val slicerKlipperBedNozzleFmt: String get() = str("slicerKlipperBedNozzleFmt", "Klipper (%1\$s): %2\$d×%3\$d×%4\$d mm, nozzle %5\$s mm")
    val slicerEngineInitializing: String get() = str("slicerEngineInitializing", "Orca Slicer is still initializing…")
    val slicerUnpackingResources: String get() = str("slicerUnpackingResources", "Unpacking resources…")
    val slicerLoadingProfiles: String get() = str("slicerLoadingProfiles", "Loading printer & filament profiles…")
    val slicerLoadingModel: String get() = str("slicerLoadingModel", "Loading…")
    val slicerPrinterNotConnected: String get() = str("slicerPrinterNotConnected", "Klipper printer is not connected")
    val slicerExportingGcode: String get() = str("slicerExportingGcode", "Exporting G-code…")
    val slicerExportEmptyError: String get() = str("slicerExportEmptyError", "G-code export failed (empty file)")
    val slicerUploadingAndPrinting: String get() = str("slicerUploadingAndPrinting", "Uploading and starting print on Klipper…")
    val slicerUploadingToKlipper: String get() = str("slicerUploadingToKlipper", "Uploading to Klipper…")
    val slicerSentAndStartedFmt: String get() = str("slicerSentAndStartedFmt", "Sent & print started: %s")
    val slicerUploadedFmt: String get() = str("slicerUploadedFmt", "Uploaded to printer: %s")
    val slicerUploadErrorFmt: String get() = str("slicerUploadErrorFmt", "Upload error: %s")
    val slicerExportError: String get() = str("slicerExportError", "Export error")
    val slicerSyncErrorFmt: String get() = str("slicerSyncErrorFmt", "Sync error: %s")
    val slicerUnknownError: String get() = str("slicerUnknownError", "unknown error")
    val slicerSyncedWithFmt: String get() = str("slicerSyncedWithFmt", "Synced with %s")
    val slicerNoHostConfigured: String get() = str("slicerNoHostConfigured", "Printer host is not configured")
    val slicerHostCannotSave: String get() = str("slicerHostCannotSave", "Cannot save host for active profile")
    val slicerHostSavedFmt: String get() = str("slicerHostSavedFmt", "Host %s saved")
    val slicerHostSyncFailedFmt: String get() = str("slicerHostSyncFailedFmt", "Host sync failed: %s")
    val slicerNoAceOrFilaments: String get() = str("slicerNoAceOrFilaments", "No ACE slots or filaments detected in Klipper")
    val slicerAceActiveSyncedFmt: String get() = str("slicerAceActiveSyncedFmt", "Active ACE slot synced (%s)")
    val slicerAceSlotsSyncedFmt: String get() = str("slicerAceSlotsSyncedFmt", "Synced %d ACE slots")
    val slicerExtrudersSyncedFmt: String get() = str("slicerExtrudersSyncedFmt", "Synced %d extruder(s)")
    val slicerInvalidBedSize: String get() = str("slicerInvalidBedSize", "Invalid bed dimensions from Klipper")
    val slicerBedSizeAppliedFmt: String get() = str("slicerBedSizeAppliedFmt", "Bed size %s mm applied")
    val slicerBedSizeFailedFmt: String get() = str("slicerBedSizeFailedFmt", "Bed size update failed: %s")
    val multiacePreflightTitle: String get() = str("multiacePreflightTitle", "multiACE Preflight")
    val multiacePreflightDesc: String get() = str("multiacePreflightDesc", "Match & rewrite G-code slots via multiACE API before printing (head/multi mode)")
    val multiaceSelectLabel: String get() = str("multiaceSelectLabel", "Slot selection")
    val multiaceSelectAuto: String get() = str("multiaceSelectAuto", "Auto")
    val multiaceSelectOnMismatch: String get() = str("multiaceSelectOnMismatch", "On mismatch")
    val multiaceSelectManual: String get() = str("multiaceSelectManual", "Manual")
    val multiaceToleranceLabel: String get() = str("multiaceToleranceLabel", "Colour tolerance")
    val multiaceToleranceExact: String get() = str("multiaceToleranceExact", "Exact")
    val multiaceToleranceNear: String get() = str("multiaceToleranceNear", "Near (ΔE ≤ 25)")
    val multiaceToleranceMaterial: String get() = str("multiaceToleranceMaterial", "Material only")
    val preflightChecking: String get() = str("preflightChecking", "Checking multiACE preflight…")
    val preflightProcessing: String get() = str("preflightProcessing", "Preparing multiACE G-code…")
    val preflightApplyAndPrint: String get() = str("preflightApplyAndPrint", "Apply & Print")
    val preflightRequired: String get() = str("preflightRequired", "Required")
    val preflightSlot: String get() = str("preflightSlot", "Slot")
    val preflightLoaded: String get() = str("preflightLoaded", "Loaded")
    val preflightNoMatch: String get() = str("preflightNoMatch", "No match")
    val preflightPlanLoadout: String get() = str("preflightPlanLoadout", "Loadout")
    val preflightPlanOptimize: String get() = str("preflightPlanOptimize", "Optimize")
    val preflightPlanLayer: String get() = str("preflightPlanLayer", "Layer")
    val preflightPlanColor: String get() = str("preflightPlanColor", "Color")
    val connectionModeLabel: String get() = str("connectionModeLabel", "Connection mode")
    val connectionModeLan: String get() = str("connectionModeLan", "LAN (local network)")
    val connectionModeCf: String get() = str("connectionModeCf", "Cloudflare / Remote URL")
    val connectionModeSnapmaker: String get() = str("connectionModeSnapmaker", "Snapmaker Cloud (MQTT)")
    val connectionModeCycleTitle: String get() = str("connectionModeCycleTitle", "Switch connection mode")
    val autoLanCfSnapmakerNote: String get() = str("autoLanCfSnapmakerNote", "Applies only to LAN and Cloudflare; explicit Snapmaker Cloud mode is never overridden automatically.")
    val snapmakerCloudTitle: String get() = str("snapmakerCloudTitle", "Snapmaker Cloud (U1)")
    val snapmakerCloudDesc: String get() = str("snapmakerCloudDesc", "Remote control for Snapmaker U1 via Snapmaker Cloud and AWS IoT MQTT.")
    val snapmakerSignedIn: String get() = str("snapmakerSignedIn", "Signed in")
    val snapmakerSignedOut: String get() = str("snapmakerSignedOut", "Signed out")
    val snapmakerRegionLabel: String get() = str("snapmakerRegionLabel", "Region")
    val snapmakerRegionGlobal: String get() = str("snapmakerRegionGlobal", "Global (id.snapmaker.com)")
    val snapmakerRegionCn: String get() = str("snapmakerRegionCn", "China (api.snapmaker.cn)")
    val snapmakerAuthPassword: String get() = str("snapmakerAuthPassword", "Email + password")
    val snapmakerAuthCode: String get() = str("snapmakerAuthCode", "Email code (OTP / Google)")
    val snapmakerAuthToken: String get() = str("snapmakerAuthToken", "Web token")
    val snapmakerEmailLabel: String get() = str("snapmakerEmailLabel", "Email")
    val snapmakerPasswordLabel: String get() = str("snapmakerPasswordLabel", "Password")
    val snapmakerCodeLabel: String get() = str("snapmakerCodeLabel", "Verification code")
    val snapmakerSendCode: String get() = str("snapmakerSendCode", "Send code")
    val snapmakerCodeSent: String get() = str("snapmakerCodeSent", "Verification code sent to email")
    val snapmakerCodeHint: String get() = str("snapmakerCodeHint", "For Google-linked or passwordless accounts, request a verification code by email.")
    val snapmakerTokenHint: String get() = str("snapmakerTokenHint", "Open Snapmaker login in your browser, sign in, and paste the token or full URL.")
    val snapmakerOpenWebLogin: String get() = str("snapmakerOpenWebLogin", "Open Snapmaker login ↗")
    val snapmakerWebTokenLabel: String get() = str("snapmakerWebTokenLabel", "Web token / URL")
    val snapmakerLoginBtn: String get() = str("snapmakerLoginBtn", "Sign in")
    val snapmakerLogoutBtn: String get() = str("snapmakerLogoutBtn", "Sign out")
    val snapmakerRefreshDevices: String get() = str("snapmakerRefreshDevices", "Refresh printers")
    val snapmakerDevicesTitle: String get() = str("snapmakerDevicesTitle", "Account printers")
    val snapmakerNoDevices: String get() = str("snapmakerNoDevices", "No printers found in this account.")
    val snapmakerBindBtn: String get() = str("snapmakerBindBtn", "Bind to profile & switch")
    val snapmakerBoundToast: String get() = str("snapmakerBoundToast", "Profile switched to Snapmaker Cloud")
    val snapmakerSnLabel: String get() = str("snapmakerSnLabel", "Snapmaker SN")
    val snapmakerDeviceIdLabel: String get() = str("snapmakerDeviceIdLabel", "Device ID")
    val snapmakerDeviceNameLabel: String get() = str("snapmakerDeviceNameLabel", "Device name")
    val snapmakerNoCamHint: String get() = str("snapmakerNoCamHint", "Snapmaker Cloud streams encrypted snapshots over MQTT (requires active printer connection).")
    val camSettingsTitle: String get() = str("camSettingsTitle", "Camera Settings")
    val camStreamSettingsTitle: String get() = str("camStreamSettingsTitle", "Stream & Cloudflare")
    val camV4l2Title: String get() = str("camV4l2Title", "Hardware Camera Controls (V4L2)")
    val mjpegFpsLabel: String get() = str("mjpegFpsLabel", "MJPEG Framerate (FPS)")
    val mjpegFpsAuto: String get() = str("mjpegFpsAuto", "Auto")
    val cfCamModeLabel: String get() = str("cfCamModeLabel", "Cloudflare Camera Mode")
    val cfCamModeMjpeg: String get() = str("cfCamModeMjpeg", "MJPEG Stream")
    val cfCamModeSnapshot: String get() = str("cfCamModeSnapshot", "Snapshots")
    val camControlsLoading: String get() = str("camControlsLoading", "Loading camera controls...")
    val camControlsEmpty: String get() = str("camControlsEmpty", "Hardware camera controls (V4L2 /webcam/control) are not available on this firmware.")
    val camControlsReset: String get() = str("camControlsReset", "Reset defaults")
    val camControlsDriver: String get() = str("camControlsDriver", "Driver")
    val camControlsDefault: String get() = str("camControlsDefault", "Default")
    val camSnapmakerModeLabel: String get() = str("camSnapmakerModeLabel", "Snapmaker Cloud (MQTT snapshots)")
    val snapmakerLogsUnavailableHint: String get() = str("snapmakerLogsUnavailableHint", "klippy.log and moonraker.log require a LAN or Cloudflare connection.")
    val snapmakerOverrideUnavailableHint: String get() = str("snapmakerOverrideUnavailableHint", "Editing ACE slot overrides (MultiACE HTTP) requires a LAN or Cloudflare connection.")
    val profileEndpointRequiredExtended: String get() = str("profileEndpointRequiredExtended", "Enter LAN IP/Host, Remote URL, or Snapmaker SN.")
    val profileCfUrlRequired: String get() = str("profileCfUrlRequired", "Enter Remote URL for Cloudflare mode.")
    val profileSnapmakerSnRequired: String get() = str("profileSnapmakerSnRequired", "Enter Snapmaker SN for Snapmaker Cloud mode.")

    internal fun toRawMap(): LinkedHashMap<String, String> = LinkedHashMap(values)

    override fun equals(other: Any?): Boolean = other is AppStrings && values == other.values
    override fun hashCode(): Int = values.hashCode()

    class Builder {
        private val m = linkedMapOf<String, String>("tabSlicer" to "Slicer")
        private fun get(k: String): String = m[k] ?: ""
        private fun put(k: String, v: String) { m[k] = v }

        var thisMonthLabel: String get() = get("thisMonthLabel"); set(v) = put("thisMonthLabel", v)
        var powerLimitWattsLabel: String get() = get("powerLimitWattsLabel"); set(v) = put("powerLimitWattsLabel", v)
        var powerLimitNotifTitle: String get() = get("powerLimitNotifTitle"); set(v) = put("powerLimitNotifTitle", v)
        var powerLimitNotifText: String get() = get("powerLimitNotifText"); set(v) = put("powerLimitNotifText", v)
        var autoOffDoneText: String get() = get("autoOffDoneText"); set(v) = put("autoOffDoneText", v)
        var sortSizeDesc: String get() = get("sortSizeDesc"); set(v) = put("sortSizeDesc", v)
        var sortSizeAsc: String get() = get("sortSizeAsc"); set(v) = put("sortSizeAsc", v)
        var sortDateDesc: String get() = get("sortDateDesc"); set(v) = put("sortDateDesc", v)
        var filterAll: String get() = get("filterAll"); set(v) = put("filterAll", v)
        var filterDownloaded: String get() = get("filterDownloaded"); set(v) = put("filterDownloaded", v)
        var selectAll: String get() = get("selectAll"); set(v) = put("selectAll", v)
        var deselectAll: String get() = get("deselectAll"); set(v) = put("deselectAll", v)
        var moveAction: String get() = get("moveAction"); set(v) = put("moveAction", v)
        var moveRenameTitle: String get() = get("moveRenameTitle"); set(v) = put("moveRenameTitle", v)
        var moveMultipleTitle: String get() = get("moveMultipleTitle"); set(v) = put("moveMultipleTitle", v)
        var newPathLabel: String get() = get("newPathLabel"); set(v) = put("newPathLabel", v)
        var targetFolderLabel: String get() = get("targetFolderLabel"); set(v) = put("targetFolderLabel", v)
        var deletedCountPrefix: String get() = get("deletedCountPrefix"); set(v) = put("deletedCountPrefix", v)
        var movedCountPrefix: String get() = get("movedCountPrefix"); set(v) = put("movedCountPrefix", v)
        var filesCountLabel: String get() = get("filesCountLabel"); set(v) = put("filesCountLabel", v)
        var shellyMqttCalcLabel: String get() = get("shellyMqttCalcLabel"); set(v) = put("shellyMqttCalcLabel", v)
        var quickActionsTitle: String get() = get("quickActionsTitle"); set(v) = put("quickActionsTitle", v)
        var pidTuningTitle: String get() = get("pidTuningTitle"); set(v) = put("pidTuningTitle", v)
        var motorsOffAction: String get() = get("motorsOffAction"); set(v) = put("motorsOffAction", v)
        var bedLabel: String get() = get("bedLabel"); set(v) = put("bedLabel", v)
        var pidSaveHint: String get() = get("pidSaveHint"); set(v) = put("pidSaveHint", v)
        var autoSwitchLanCfTitle: String get() = get("autoSwitchLanCfTitle"); set(v) = put("autoSwitchLanCfTitle", v)
        var autoSwitchLanCfDesc: String get() = get("autoSwitchLanCfDesc"); set(v) = put("autoSwitchLanCfDesc", v)
        var uploadToPrinterTitle: String get() = get("uploadToPrinterTitle"); set(v) = put("uploadToPrinterTitle", v)
        var uploadOnly: String get() = get("uploadOnly"); set(v) = put("uploadOnly", v)
        var cannotReadFile: String get() = get("cannotReadFile"); set(v) = put("cannotReadFile", v)
        var uploadedPrefix: String get() = get("uploadedPrefix"); set(v) = put("uploadedPrefix", v)
        var tabTimelapse: String get() = get("tabTimelapse"); set(v) = put("tabTimelapse", v)
        var tabHistory: String get() = get("tabHistory"); set(v) = put("tabHistory", v)
        var timelapseSaved: String get() = get("timelapseSaved"); set(v) = put("timelapseSaved", v)
        var historyPrintsLabel: String get() = get("historyPrintsLabel"); set(v) = put("historyPrintsLabel", v)
        var printHistoryTitle: String get() = get("printHistoryTitle"); set(v) = put("printHistoryTitle", v)
        var energyEstimateLabel: String get() = get("energyEstimateLabel"); set(v) = put("energyEstimateLabel", v)
        var downloadingTimelapse: String get() = get("downloadingTimelapse"); set(v) = put("downloadingTimelapse", v)
        var downloadingForSave: String get() = get("downloadingForSave"); set(v) = put("downloadingForSave", v)
        var playAction: String get() = get("playAction"); set(v) = put("playAction", v)
        var energyPriceTitle: String get() = get("energyPriceTitle"); set(v) = put("energyPriceTitle", v)
        var pricePerKwhLabel: String get() = get("pricePerKwhLabel"); set(v) = put("pricePerKwhLabel", v)
        var avgWattsEstimateLabel: String get() = get("avgWattsEstimateLabel"); set(v) = put("avgWattsEstimateLabel", v)
        var currencyLabel: String get() = get("currencyLabel"); set(v) = put("currencyLabel", v)
        var snapshotIntervalLabel: String get() = get("snapshotIntervalLabel"); set(v) = put("snapshotIntervalLabel", v)
        var remoteUrlHint: String get() = get("remoteUrlHint"); set(v) = put("remoteUrlHint", v)
        var useRemoteLabel: String get() = get("useRemoteLabel"); set(v) = put("useRemoteLabel", v)
        var remoteTokenHint: String get() = get("remoteTokenHint"); set(v) = put("remoteTokenHint", v)
        var shellyRemoteUrlHint: String get() = get("shellyRemoteUrlHint"); set(v) = put("shellyRemoteUrlHint", v)
        var snapshotLoading: String get() = get("snapshotLoading"); set(v) = put("snapshotLoading", v)
        var snapshotOk: String get() = get("snapshotOk"); set(v) = put("snapshotOk", v)
        var snapshotError: String get() = get("snapshotError"); set(v) = put("snapshotError", v)
        var emptyResponse: String get() = get("emptyResponse"); set(v) = put("emptyResponse", v)
        var invalidJpeg: String get() = get("invalidJpeg"); set(v) = put("invalidJpeg", v)
        var otherTempsTitle: String get() = get("otherTempsTitle"); set(v) = put("otherTempsTitle", v)
        var lightsTitle: String get() = get("lightsTitle"); set(v) = put("lightsTitle", v)
        var fansTitle: String get() = get("fansTitle"); set(v) = put("fansTitle", v)
        var filamentLabel: String get() = get("filamentLabel"); set(v) = put("filamentLabel", v)
        var motionLimitsTitle: String get() = get("motionLimitsTitle"); set(v) = put("motionLimitsTitle", v)
        var maxVelocityLabel: String get() = get("maxVelocityLabel"); set(v) = put("maxVelocityLabel", v)
        var maxAccelLabel: String get() = get("maxAccelLabel"); set(v) = put("maxAccelLabel", v)
        var minCruiseRatioLabel: String get() = get("minCruiseRatioLabel"); set(v) = put("minCruiseRatioLabel", v)
        var accelToDecelLabel: String get() = get("accelToDecelLabel"); set(v) = put("accelToDecelLabel", v)
        var scvLabel: String get() = get("scvLabel"); set(v) = put("scvLabel", v)
        var pressureAdvanceLabel: String get() = get("pressureAdvanceLabel"); set(v) = put("pressureAdvanceLabel", v)
        var paSmoothTimeLabel: String get() = get("paSmoothTimeLabel"); set(v) = put("paSmoothTimeLabel", v)
        var fwRetractionTitle: String get() = get("fwRetractionTitle"); set(v) = put("fwRetractionTitle", v)
        var retractLengthLabel: String get() = get("retractLengthLabel"); set(v) = put("retractLengthLabel", v)
        var retractSpeedLabel: String get() = get("retractSpeedLabel"); set(v) = put("retractSpeedLabel", v)
        var unretractExtraLabel: String get() = get("unretractExtraLabel"); set(v) = put("unretractExtraLabel", v)
        var unretractSpeedLabel: String get() = get("unretractSpeedLabel"); set(v) = put("unretractSpeedLabel", v)
        var fleetTitle: String get() = get("fleetTitle"); set(v) = put("fleetTitle", v)
        var fleetButton: String get() = get("fleetButton"); set(v) = put("fleetButton", v)
        var backupSectionTitle: String get() = get("backupSectionTitle"); set(v) = put("backupSectionTitle", v)
        var exportJson: String get() = get("exportJson"); set(v) = put("exportJson", v)
        var importJson: String get() = get("importJson"); set(v) = put("importJson", v)
        var backupExportSuccess: String get() = get("backupExportSuccess"); set(v) = put("backupExportSuccess", v)
        var backupImportSuccess: String get() = get("backupImportSuccess"); set(v) = put("backupImportSuccess", v)
        var tabConsole: String get() = get("tabConsole"); set(v) = put("tabConsole", v)
        var consoleTitle: String get() = get("consoleTitle"); set(v) = put("consoleTitle", v)
        var clearConsole: String get() = get("clearConsole"); set(v) = put("clearConsole", v)
        var noMacrosFound: String get() = get("noMacrosFound"); set(v) = put("noMacrosFound", v)
        var autoPowerOffTitle: String get() = get("autoPowerOffTitle"); set(v) = put("autoPowerOffTitle", v)
        var autoPowerOffDesc: String get() = get("autoPowerOffDesc"); set(v) = put("autoPowerOffDesc", v)
        var layerLabel: String get() = get("layerLabel"); set(v) = put("layerLabel", v)
        var etaLabel: String get() = get("etaLabel"); set(v) = put("etaLabel", v)
        var etaFinishAt: String get() = get("etaFinishAt"); set(v) = put("etaFinishAt", v)
        var zOffsetLabel: String get() = get("zOffsetLabel"); set(v) = put("zOffsetLabel", v)
        var speedLabel: String get() = get("speedLabel"); set(v) = put("speedLabel", v)
        var flowLabel: String get() = get("flowLabel"); set(v) = put("flowLabel", v)
        var appSectionTitle: String get() = get("appSectionTitle"); set(v) = put("appSectionTitle", v)
        var bgServiceTitle: String get() = get("bgServiceTitle"); set(v) = put("bgServiceTitle", v)
        var bgServiceDesc: String get() = get("bgServiceDesc"); set(v) = put("bgServiceDesc", v)
        var stopAction: String get() = get("stopAction"); set(v) = put("stopAction", v)
        var notifPrintComplete: String get() = get("notifPrintComplete"); set(v) = put("notifPrintComplete", v)
        var notifPrintPaused: String get() = get("notifPrintPaused"); set(v) = put("notifPrintPaused", v)
        var notifPrintError: String get() = get("notifPrintError"); set(v) = put("notifPrintError", v)
        var notifProgressSuffix: String get() = get("notifProgressSuffix"); set(v) = put("notifProgressSuffix", v)
        var notifUnknownFile: String get() = get("notifUnknownFile"); set(v) = put("notifUnknownFile", v)
        var addPrinter: String get() = get("addPrinter"); set(v) = put("addPrinter", v)
        var newPrinter: String get() = get("newPrinter"); set(v) = put("newPrinter", v)
        var printerName: String get() = get("printerName"); set(v) = put("printerName", v)
        var optionalSuffix: String get() = get("optionalSuffix"); set(v) = put("optionalSuffix", v)
        var powerLabel: String get() = get("powerLabel"); set(v) = put("powerLabel", v)
        var powerSectionTitle: String get() = get("powerSectionTitle"); set(v) = put("powerSectionTitle", v)
        var powerNone: String get() = get("powerNone"); set(v) = put("powerNone", v)
        var powerShelly: String get() = get("powerShelly"); set(v) = put("powerShelly", v)
        var powerMqtt: String get() = get("powerMqtt"); set(v) = put("powerMqtt", v)
        var shellyIpHint: String get() = get("shellyIpHint"); set(v) = put("shellyIpHint", v)
        var mqttPrefixHint: String get() = get("mqttPrefixHint"); set(v) = put("mqttPrefixHint", v)
        var mqttBrokerTitle: String get() = get("mqttBrokerTitle"); set(v) = put("mqttBrokerTitle", v)
        var mqttBrokerIp: String get() = get("mqttBrokerIp"); set(v) = put("mqttBrokerIp", v)
        var mqttPort: String get() = get("mqttPort"); set(v) = put("mqttPort", v)
        var mqttUser: String get() = get("mqttUser"); set(v) = put("mqttUser", v)
        var mqttPass: String get() = get("mqttPass"); set(v) = put("mqttPass", v)
        var saveMqtt: String get() = get("saveMqtt"); set(v) = put("saveMqtt", v)
        var totalEnergyLabel: String get() = get("totalEnergyLabel"); set(v) = put("totalEnergyLabel", v)
        var turnOffAction: String get() = get("turnOffAction"); set(v) = put("turnOffAction", v)
        var printingPowerWarningTitle: String get() = get("printingPowerWarningTitle"); set(v) = put("printingPowerWarningTitle", v)
        var printingPowerWarningText: String get() = get("printingPowerWarningText"); set(v) = put("printingPowerWarningText", v)
        var tabFiles: String get() = get("tabFiles"); set(v) = put("tabFiles", v)
        var tabSlicer: String get() = get("tabSlicer"); set(v) = put("tabSlicer", v)
        var uploadGcode: String get() = get("uploadGcode"); set(v) = put("uploadGcode", v)
        var uploadConfig: String get() = get("uploadConfig"); set(v) = put("uploadConfig", v)
        var uploadAndPrint: String get() = get("uploadAndPrint"); set(v) = put("uploadAndPrint", v)
        var searchFile: String get() = get("searchFile"); set(v) = put("searchFile", v)
        var startPrintTitle: String get() = get("startPrintTitle"); set(v) = put("startPrintTitle", v)
        var printAction: String get() = get("printAction"); set(v) = put("printAction", v)
        var deleteFileTitle: String get() = get("deleteFileTitle"); set(v) = put("deleteFileTitle", v)
        var deleteFileConfirm: String get() = get("deleteFileConfirm"); set(v) = put("deleteFileConfirm", v)
        var deleteAction: String get() = get("deleteAction"); set(v) = put("deleteAction", v)
        var saveAndRestart: String get() = get("saveAndRestart"); set(v) = put("saveAndRestart", v)
        var saved: String get() = get("saved"); set(v) = put("saved", v)
        var uploading: String get() = get("uploading"); set(v) = put("uploading", v)
        var errorPrefix: String get() = get("errorPrefix"); set(v) = put("errorPrefix", v)
        var tabPrinter: String get() = get("tabPrinter"); set(v) = put("tabPrinter", v)
        var tabControl: String get() = get("tabControl"); set(v) = put("tabControl", v)
        var tabHeads: String get() = get("tabHeads"); set(v) = put("tabHeads", v)
        var tabFw: String get() = get("tabFw"); set(v) = put("tabFw", v)
        var tabSettings: String get() = get("tabSettings"); set(v) = put("tabSettings", v)
        var online: String get() = get("online"); set(v) = put("online", v)
        var offline: String get() = get("offline"); set(v) = put("offline", v)
        var cameraInactive: String get() = get("cameraInactive"); set(v) = put("cameraInactive", v)
        var stop: String get() = get("stop"); set(v) = put("stop", v)
        var connectCamera: String get() = get("connectCamera"); set(v) = put("connectCamera", v)
        var tempChart: String get() = get("tempChart"); set(v) = put("tempChart", v)
        var printHeadsHint: String get() = get("printHeadsHint"); set(v) = put("printHeadsHint", v)
        var cooldownAll: String get() = get("cooldownAll"); set(v) = put("cooldownAll", v)
        var select: String get() = get("select"); set(v) = put("select", v)
        var bedHint: String get() = get("bedHint"); set(v) = put("bedHint", v)
        var printLabel: String get() = get("printLabel"); set(v) = put("printLabel", v)
        var currentObject: String get() = get("currentObject"); set(v) = put("currentObject", v)
        var pause: String get() = get("pause"); set(v) = put("pause", v)
        var resume: String get() = get("resume"); set(v) = put("resume", v)
        var cancel: String get() = get("cancel"); set(v) = put("cancel", v)
        var excludeBtn: String get() = get("excludeBtn"); set(v) = put("excludeBtn", v)
        var targetTemp: String get() = get("targetTemp"); set(v) = put("targetTemp", v)
        var set: String get() = get("set"); set(v) = put("set", v)
        var back: String get() = get("back"); set(v) = put("back", v)
        var close: String get() = get("close"); set(v) = put("close", v)
        var save: String get() = get("save"); set(v) = put("save", v)
        var axisMovement: String get() = get("axisMovement"); set(v) = put("axisMovement", v)
        var homed: String get() = get("homed"); set(v) = put("homed", v)
        var none: String get() = get("none"); set(v) = put("none", v)
        var gcodeAndMacros: String get() = get("gcodeAndMacros"); set(v) = put("gcodeAndMacros", v)
        var gcodeCommand: String get() = get("gcodeCommand"); set(v) = put("gcodeCommand", v)
        var send: String get() = get("send"); set(v) = put("send", v)
        var filterMacros: String get() = get("filterMacros"); set(v) = put("filterMacros", v)
        var headsAndFilaments: String get() = get("headsAndFilaments"); set(v) = put("headsAndFilaments", v)
        var active: String get() = get("active"); set(v) = put("active", v)
        var detachHead: String get() = get("detachHead"); set(v) = put("detachHead", v)
        var takeHead: String get() = get("takeHead"); set(v) = put("takeHead", v)
        var loadFilament: String get() = get("loadFilament"); set(v) = put("loadFilament", v)
        var unloadFilament: String get() = get("unloadFilament"); set(v) = put("unloadFilament", v)
        var material: String get() = get("material"); set(v) = put("material", v)
        var color: String get() = get("color"); set(v) = put("color", v)
        var loadTempLabel: String get() = get("loadTempLabel"); set(v) = put("loadTempLabel", v)
        var excludeTitle: String get() = get("excludeTitle"); set(v) = put("excludeTitle", v)
        var excludeNoObjects: String get() = get("excludeNoObjects"); set(v) = put("excludeNoObjects", v)
        var statusActive: String get() = get("statusActive"); set(v) = put("statusActive", v)
        var statusPrinting: String get() = get("statusPrinting"); set(v) = put("statusPrinting", v)
        var statusSelected: String get() = get("statusSelected"); set(v) = put("statusSelected", v)
        var statusExcluded: String get() = get("statusExcluded"); set(v) = put("statusExcluded", v)
        var frontLabel: String get() = get("frontLabel"); set(v) = put("frontLabel", v)
        var tapPartHint: String get() = get("tapPartHint"); set(v) = put("tapPartHint", v)
        var confirmExcludeTitle: String get() = get("confirmExcludeTitle"); set(v) = put("confirmExcludeTitle", v)
        var confirmExcludeMsg: String get() = get("confirmExcludeMsg"); set(v) = put("confirmExcludeMsg", v)
        var excludeAction: String get() = get("excludeAction"); set(v) = put("excludeAction", v)
        var fwSettings: String get() = get("fwSettings"); set(v) = put("fwSettings", v)
        var remoteScreen: String get() = get("remoteScreen"); set(v) = put("remoteScreen", v)
        var refresh: String get() = get("refresh"); set(v) = put("refresh", v)
        var connectionSettings: String get() = get("connectionSettings"); set(v) = put("connectionSettings", v)
        var status: String get() = get("status"); set(v) = put("status", v)
        var printerIp: String get() = get("printerIp"); set(v) = put("printerIp", v)
        var moonrakerPort: String get() = get("moonrakerPort"); set(v) = put("moonrakerPort", v)
        var webrtcUrl: String get() = get("webrtcUrl"); set(v) = put("webrtcUrl", v)
        var saveAndConnect: String get() = get("saveAndConnect"); set(v) = put("saveAndConnect", v)
        var saveAndReconnect: String get() = get("saveAndReconnect"); set(v) = put("saveAndReconnect", v)
        var printerSystem: String get() = get("printerSystem"); set(v) = put("printerSystem", v)
        var restartKlipper: String get() = get("restartKlipper"); set(v) = put("restartKlipper", v)
        var fwRestart: String get() = get("fwRestart"); set(v) = put("fwRestart", v)
        var rebootPrinter: String get() = get("rebootPrinter"); set(v) = put("rebootPrinter", v)
        var languageLabel: String get() = get("languageLabel"); set(v) = put("languageLabel", v)
        var dashboardLayoutTitle: String get() = get("dashboardLayoutTitle"); set(v) = put("dashboardLayoutTitle", v)
        var dashboardLayoutDesc: String get() = get("dashboardLayoutDesc"); set(v) = put("dashboardLayoutDesc", v)
        var resetDefault: String get() = get("resetDefault"); set(v) = put("resetDefault", v)
        var cardCamera: String get() = get("cardCamera"); set(v) = put("cardCamera", v)
        var cardPrintStatus: String get() = get("cardPrintStatus"); set(v) = put("cardPrintStatus", v)
        var cardHeadsBed: String get() = get("cardHeadsBed"); set(v) = put("cardHeadsBed", v)
        var cardPower: String get() = get("cardPower"); set(v) = put("cardPower", v)
        var cardTempChart: String get() = get("cardTempChart"); set(v) = put("cardTempChart", v)
        var cardTuning: String get() = get("cardTuning"); set(v) = put("cardTuning", v)
        var cardSensors: String get() = get("cardSensors"); set(v) = put("cardSensors", v)
        var cardQuickActions: String get() = get("cardQuickActions"); set(v) = put("cardQuickActions", v)
        var cardConsole: String get() = get("cardConsole"); set(v) = put("cardConsole", v)
        var jsonTemplateBtn: String get() = get("jsonTemplateBtn"); set(v) = put("jsonTemplateBtn", v)
        var loadLangJsonBtn: String get() = get("loadLangJsonBtn"); set(v) = put("loadLangJsonBtn", v)
        var exportLangTemplateDialogTitle: String get() = get("exportLangTemplateDialogTitle"); set(v) = put("exportLangTemplateDialogTitle", v)
        var importLangJsonDialogTitle: String get() = get("importLangJsonDialogTitle"); set(v) = put("importLangJsonDialogTitle", v)
        var exportBackupDialogTitle: String get() = get("exportBackupDialogTitle"); set(v) = put("exportBackupDialogTitle", v)
        var importBackupDialogTitle: String get() = get("importBackupDialogTitle"); set(v) = put("importBackupDialogTitle", v)
        var trayOpenApp: String get() = get("trayOpenApp"); set(v) = put("trayOpenApp", v)
        var trayExitApp: String get() = get("trayExitApp"); set(v) = put("trayExitApp", v)
        var androidAutoFullTitle: String get() = get("androidAutoFullTitle"); set(v) = put("androidAutoFullTitle", v)
        var androidAutoFullDesc: String get() = get("androidAutoFullDesc"); set(v) = put("androidAutoFullDesc", v)
        var crashReportTitle: String get() = get("crashReportTitle"); set(v) = put("crashReportTitle", v)
        var crashCopyAndClear: String get() = get("crashCopyAndClear"); set(v) = put("crashCopyAndClear", v)
        var crashClear: String get() = get("crashClear"); set(v) = put("crashClear", v)
        var widgetRefreshing: String get() = get("widgetRefreshing"); set(v) = put("widgetRefreshing", v)
        var widgetNoIp: String get() = get("widgetNoIp"); set(v) = put("widgetNoIp", v)
        var widgetNoSnapshot: String get() = get("widgetNoSnapshot"); set(v) = put("widgetNoSnapshot", v)
        var widgetError: String get() = get("widgetError"); set(v) = put("widgetError", v)
        var statePrinting: String get() = get("statePrinting"); set(v) = put("statePrinting", v)
        var statePaused: String get() = get("statePaused"); set(v) = put("statePaused", v)
        var stateComplete: String get() = get("stateComplete"); set(v) = put("stateComplete", v)
        var stateError: String get() = get("stateError"); set(v) = put("stateError", v)
        var stateCancelled: String get() = get("stateCancelled"); set(v) = put("stateCancelled", v)
        var stateReady: String get() = get("stateReady"); set(v) = put("stateReady", v)
        var bgServiceChannelName: String get() = get("bgServiceChannelName"); set(v) = put("bgServiceChannelName", v)
        var bgPreparing: String get() = get("bgPreparing"); set(v) = put("bgPreparing", v)
        var notifChannelName: String get() = get("notifChannelName"); set(v) = put("notifChannelName", v)
        var notifChannelDesc: String get() = get("notifChannelDesc"); set(v) = put("notifChannelDesc", v)
        var pluginsTitle: String get() = get("pluginsTitle"); set(v) = put("pluginsTitle", v)
        var pluginsDesc: String get() = get("pluginsDesc"); set(v) = put("pluginsDesc", v)
        var installPluginBtn: String get() = get("installPluginBtn"); set(v) = put("installPluginBtn", v)
        var samplePluginBtn: String get() = get("samplePluginBtn"); set(v) = put("samplePluginBtn", v)
        var noPluginsInstalled: String get() = get("noPluginsInstalled"); set(v) = put("noPluginsInstalled", v)
        var pluginSaved: String get() = get("pluginSaved"); set(v) = put("pluginSaved", v)
        var pluginDeleted: String get() = get("pluginDeleted"); set(v) = put("pluginDeleted", v)
        var pluginLoadError: String get() = get("pluginLoadError"); set(v) = put("pluginLoadError", v)

        var slicerModeQuick: String get() = get("slicerModeQuick"); set(v) = put("slicerModeQuick", v)
        var slicerModeFull: String get() = get("slicerModeFull"); set(v) = put("slicerModeFull", v)
        var slicerHeadsCountFmt: String get() = get("slicerHeadsCountFmt"); set(v) = put("slicerHeadsCountFmt", v)
        var slicerSyncBtn: String get() = get("slicerSyncBtn"); set(v) = put("slicerSyncBtn", v)
        var slicerSyncAceBtn: String get() = get("slicerSyncAceBtn"); set(v) = put("slicerSyncAceBtn", v)
        var slicerSyncHeadsBtn: String get() = get("slicerSyncHeadsBtn"); set(v) = put("slicerSyncHeadsBtn", v)
        var slicerSyncAceHeadsBtn: String get() = get("slicerSyncAceHeadsBtn"); set(v) = put("slicerSyncAceHeadsBtn", v)
        var slicerSyncHeadsOnlyBtn: String get() = get("slicerSyncHeadsOnlyBtn"); set(v) = put("slicerSyncHeadsOnlyBtn", v)
        var slicerSyncDesc: String get() = get("slicerSyncDesc"); set(v) = put("slicerSyncDesc", v)
        var slicerGcodeReadError: String get() = get("slicerGcodeReadError"); set(v) = put("slicerGcodeReadError", v)
        var slicerQuickStartupTitle: String get() = get("slicerQuickStartupTitle"); set(v) = put("slicerQuickStartupTitle", v)
        var slicerFullStartupTitle: String get() = get("slicerFullStartupTitle"); set(v) = put("slicerFullStartupTitle", v)
        var slicerPrepareTab: String get() = get("slicerPrepareTab"); set(v) = put("slicerPrepareTab", v)
        var slicerPreviewTab: String get() = get("slicerPreviewTab"); set(v) = put("slicerPreviewTab", v)
        var slicerAddModel: String get() = get("slicerAddModel"); set(v) = put("slicerAddModel", v)
        var slicerArrange: String get() = get("slicerArrange"); set(v) = put("slicerArrange", v)
        var slicerAutoOrient: String get() = get("slicerAutoOrient"); set(v) = put("slicerAutoOrient", v)
        var slicerClearPlate: String get() = get("slicerClearPlate"); set(v) = put("slicerClearPlate", v)
        var slicerCenterView: String get() = get("slicerCenterView"); set(v) = put("slicerCenterView", v)
        var slicerDropModelHint: String get() = get("slicerDropModelHint"); set(v) = put("slicerDropModelHint", v)
        var slicerChooseModelBtn: String get() = get("slicerChooseModelBtn"); set(v) = put("slicerChooseModelBtn", v)
        var slicerLayerProgressFmt: String get() = get("slicerLayerProgressFmt"); set(v) = put("slicerLayerProgressFmt", v)
        var slicerFirstSetupTitle: String get() = get("slicerFirstSetupTitle"); set(v) = put("slicerFirstSetupTitle", v)
        var slicerFirstSetupDesc: String get() = get("slicerFirstSetupDesc"); set(v) = put("slicerFirstSetupDesc", v)
        var slicerCreateFromKlipper: String get() = get("slicerCreateFromKlipper"); set(v) = put("slicerCreateFromKlipper", v)
        var slicerOpenWizard: String get() = get("slicerOpenWizard"); set(v) = put("slicerOpenWizard", v)
        var slicerResultTitle: String get() = get("slicerResultTitle"); set(v) = put("slicerResultTitle", v)
        var slicerErrorTitle: String get() = get("slicerErrorTitle"); set(v) = put("slicerErrorTitle", v)
        var slicerPrinterTitle: String get() = get("slicerPrinterTitle"); set(v) = put("slicerPrinterTitle", v)
        var slicerSyncHostBtn: String get() = get("slicerSyncHostBtn"); set(v) = put("slicerSyncHostBtn", v)
        var slicerBedBtn: String get() = get("slicerBedBtn"); set(v) = put("slicerBedBtn", v)
        var slicerSelectPrinter: String get() = get("slicerSelectPrinter"); set(v) = put("slicerSelectPrinter", v)
        var slicerNozzleFmt: String get() = get("slicerNozzleFmt"); set(v) = put("slicerNozzleFmt", v)
        var slicerEditBtn: String get() = get("slicerEditBtn"); set(v) = put("slicerEditBtn", v)
        var slicerCreatePrinterFromKlipper: String get() = get("slicerCreatePrinterFromKlipper"); set(v) = put("slicerCreatePrinterFromKlipper", v)
        var slicerFilamentsTitleFmt: String get() = get("slicerFilamentsTitleFmt"); set(v) = put("slicerFilamentsTitleFmt", v)
        var slicerSlotEmptyFmt: String get() = get("slicerSlotEmptyFmt"); set(v) = put("slicerSlotEmptyFmt", v)
        var slicerFilamentSlotFmt: String get() = get("slicerFilamentSlotFmt"); set(v) = put("slicerFilamentSlotFmt", v)
        var slicerQuickSettingsTitle: String get() = get("slicerQuickSettingsTitle"); set(v) = put("slicerQuickSettingsTitle", v)
        var slicerAllSettingsBtn: String get() = get("slicerAllSettingsBtn"); set(v) = put("slicerAllSettingsBtn", v)
        var slicerProcessProfileHint: String get() = get("slicerProcessProfileHint"); set(v) = put("slicerProcessProfileHint", v)
        var slicerLayerHeight: String get() = get("slicerLayerHeight"); set(v) = put("slicerLayerHeight", v)
        var slicerInfillDensity: String get() = get("slicerInfillDensity"); set(v) = put("slicerInfillDensity", v)
        var slicerWallLoops: String get() = get("slicerWallLoops"); set(v) = put("slicerWallLoops", v)
        var slicerSupports: String get() = get("slicerSupports"); set(v) = put("slicerSupports", v)
        var slicerEnabledLabel: String get() = get("slicerEnabledLabel"); set(v) = put("slicerEnabledLabel", v)
        var slicerDisabledLabel: String get() = get("slicerDisabledLabel"); set(v) = put("slicerDisabledLabel", v)
        var slicerSupportType: String get() = get("slicerSupportType"); set(v) = put("slicerSupportType", v)
        var slicerBrim: String get() = get("slicerBrim"); set(v) = put("slicerBrim", v)
        var slicerSlicingProgress: String get() = get("slicerSlicingProgress"); set(v) = put("slicerSlicingProgress", v)
        var slicerCancelBtn: String get() = get("slicerCancelBtn"); set(v) = put("slicerCancelBtn", v)
        var slicerPreviewBtn: String get() = get("slicerPreviewBtn"); set(v) = put("slicerPreviewBtn", v)
        var slicerResliceBtn: String get() = get("slicerResliceBtn"); set(v) = put("slicerResliceBtn", v)
        var slicerSliceBtn: String get() = get("slicerSliceBtn"); set(v) = put("slicerSliceBtn", v)
        var slicerUploadBtn: String get() = get("slicerUploadBtn"); set(v) = put("slicerUploadBtn", v)
        var slicerPrintBtn: String get() = get("slicerPrintBtn"); set(v) = put("slicerPrintBtn", v)
        var slicerSliceAndPrintBtn: String get() = get("slicerSliceAndPrintBtn"); set(v) = put("slicerSliceAndPrintBtn", v)
        var slicerExportGcodeBtn: String get() = get("slicerExportGcodeBtn"); set(v) = put("slicerExportGcodeBtn", v)
        var slicerPrintTimeLabel: String get() = get("slicerPrintTimeLabel"); set(v) = put("slicerPrintTimeLabel", v)
        var slicerFilamentLabel: String get() = get("slicerFilamentLabel"); set(v) = put("slicerFilamentLabel", v)
        var slicerPrintOnTargetFmt: String get() = get("slicerPrintOnTargetFmt"); set(v) = put("slicerPrintOnTargetFmt", v)
        var slicerUploadToTargetFmt: String get() = get("slicerUploadToTargetFmt"); set(v) = put("slicerUploadToTargetFmt", v)
        var slicerUploadGcodeToKlipper: String get() = get("slicerUploadGcodeToKlipper"); set(v) = put("slicerUploadGcodeToKlipper", v)
        var slicerPrintOnKlipper: String get() = get("slicerPrintOnKlipper"); set(v) = put("slicerPrintOnKlipper", v)
        var slicerDeviceNoHost: String get() = get("slicerDeviceNoHost"); set(v) = put("slicerDeviceNoHost", v)
        var slicerSyncToOrcaBtn: String get() = get("slicerSyncToOrcaBtn"); set(v) = put("slicerSyncToOrcaBtn", v)
        var slicerSyncPrinterFmt: String get() = get("slicerSyncPrinterFmt"); set(v) = put("slicerSyncPrinterFmt", v)
        var slicerOpenWebUiBtn: String get() = get("slicerOpenWebUiBtn"); set(v) = put("slicerOpenWebUiBtn", v)
        var slicerFillFromKlipperControl: String get() = get("slicerFillFromKlipperControl"); set(v) = put("slicerFillFromKlipperControl", v)
        var slicerCustomFromKlipper: String get() = get("slicerCustomFromKlipper"); set(v) = put("slicerCustomFromKlipper", v)
        var slicerKlipperBedNozzleFmt: String get() = get("slicerKlipperBedNozzleFmt"); set(v) = put("slicerKlipperBedNozzleFmt", v)
        var slicerEngineInitializing: String get() = get("slicerEngineInitializing"); set(v) = put("slicerEngineInitializing", v)
        var slicerUnpackingResources: String get() = get("slicerUnpackingResources"); set(v) = put("slicerUnpackingResources", v)
        var slicerLoadingProfiles: String get() = get("slicerLoadingProfiles"); set(v) = put("slicerLoadingProfiles", v)
        var slicerLoadingModel: String get() = get("slicerLoadingModel"); set(v) = put("slicerLoadingModel", v)
        var slicerPrinterNotConnected: String get() = get("slicerPrinterNotConnected"); set(v) = put("slicerPrinterNotConnected", v)
        var slicerExportingGcode: String get() = get("slicerExportingGcode"); set(v) = put("slicerExportingGcode", v)
        var slicerExportEmptyError: String get() = get("slicerExportEmptyError"); set(v) = put("slicerExportEmptyError", v)
        var slicerUploadingAndPrinting: String get() = get("slicerUploadingAndPrinting"); set(v) = put("slicerUploadingAndPrinting", v)
        var slicerUploadingToKlipper: String get() = get("slicerUploadingToKlipper"); set(v) = put("slicerUploadingToKlipper", v)
        var slicerSentAndStartedFmt: String get() = get("slicerSentAndStartedFmt"); set(v) = put("slicerSentAndStartedFmt", v)
        var slicerUploadedFmt: String get() = get("slicerUploadedFmt"); set(v) = put("slicerUploadedFmt", v)
        var slicerUploadErrorFmt: String get() = get("slicerUploadErrorFmt"); set(v) = put("slicerUploadErrorFmt", v)
        var slicerExportError: String get() = get("slicerExportError"); set(v) = put("slicerExportError", v)
        var slicerSyncErrorFmt: String get() = get("slicerSyncErrorFmt"); set(v) = put("slicerSyncErrorFmt", v)
        var slicerUnknownError: String get() = get("slicerUnknownError"); set(v) = put("slicerUnknownError", v)
        var slicerSyncedWithFmt: String get() = get("slicerSyncedWithFmt"); set(v) = put("slicerSyncedWithFmt", v)
        var slicerNoHostConfigured: String get() = get("slicerNoHostConfigured"); set(v) = put("slicerNoHostConfigured", v)
        var slicerHostCannotSave: String get() = get("slicerHostCannotSave"); set(v) = put("slicerHostCannotSave", v)
        var slicerHostSavedFmt: String get() = get("slicerHostSavedFmt"); set(v) = put("slicerHostSavedFmt", v)
        var slicerHostSyncFailedFmt: String get() = get("slicerHostSyncFailedFmt"); set(v) = put("slicerHostSyncFailedFmt", v)
        var slicerNoAceOrFilaments: String get() = get("slicerNoAceOrFilaments"); set(v) = put("slicerNoAceOrFilaments", v)
        var slicerAceActiveSyncedFmt: String get() = get("slicerAceActiveSyncedFmt"); set(v) = put("slicerAceActiveSyncedFmt", v)
        var slicerAceSlotsSyncedFmt: String get() = get("slicerAceSlotsSyncedFmt"); set(v) = put("slicerAceSlotsSyncedFmt", v)
        var slicerExtrudersSyncedFmt: String get() = get("slicerExtrudersSyncedFmt"); set(v) = put("slicerExtrudersSyncedFmt", v)
        var slicerInvalidBedSize: String get() = get("slicerInvalidBedSize"); set(v) = put("slicerInvalidBedSize", v)
        var slicerBedSizeAppliedFmt: String get() = get("slicerBedSizeAppliedFmt"); set(v) = put("slicerBedSizeAppliedFmt", v)
        var slicerBedSizeFailedFmt: String get() = get("slicerBedSizeFailedFmt"); set(v) = put("slicerBedSizeFailedFmt", v)
        var multiacePreflightTitle: String get() = get("multiacePreflightTitle"); set(v) = put("multiacePreflightTitle", v)
        var multiacePreflightDesc: String get() = get("multiacePreflightDesc"); set(v) = put("multiacePreflightDesc", v)
        var multiaceSelectLabel: String get() = get("multiaceSelectLabel"); set(v) = put("multiaceSelectLabel", v)
        var multiaceSelectAuto: String get() = get("multiaceSelectAuto"); set(v) = put("multiaceSelectAuto", v)
        var multiaceSelectOnMismatch: String get() = get("multiaceSelectOnMismatch"); set(v) = put("multiaceSelectOnMismatch", v)
        var multiaceSelectManual: String get() = get("multiaceSelectManual"); set(v) = put("multiaceSelectManual", v)
        var multiaceToleranceLabel: String get() = get("multiaceToleranceLabel"); set(v) = put("multiaceToleranceLabel", v)
        var multiaceToleranceExact: String get() = get("multiaceToleranceExact"); set(v) = put("multiaceToleranceExact", v)
        var multiaceToleranceNear: String get() = get("multiaceToleranceNear"); set(v) = put("multiaceToleranceNear", v)
        var multiaceToleranceMaterial: String get() = get("multiaceToleranceMaterial"); set(v) = put("multiaceToleranceMaterial", v)
        var preflightChecking: String get() = get("preflightChecking"); set(v) = put("preflightChecking", v)
        var preflightProcessing: String get() = get("preflightProcessing"); set(v) = put("preflightProcessing", v)
        var preflightApplyAndPrint: String get() = get("preflightApplyAndPrint"); set(v) = put("preflightApplyAndPrint", v)
        var preflightRequired: String get() = get("preflightRequired"); set(v) = put("preflightRequired", v)
        var preflightSlot: String get() = get("preflightSlot"); set(v) = put("preflightSlot", v)
        var preflightLoaded: String get() = get("preflightLoaded"); set(v) = put("preflightLoaded", v)
        var preflightNoMatch: String get() = get("preflightNoMatch"); set(v) = put("preflightNoMatch", v)
        var preflightPlanLoadout: String get() = get("preflightPlanLoadout"); set(v) = put("preflightPlanLoadout", v)
        var preflightPlanOptimize: String get() = get("preflightPlanOptimize"); set(v) = put("preflightPlanOptimize", v)
        var preflightPlanLayer: String get() = get("preflightPlanLayer"); set(v) = put("preflightPlanLayer", v)
        var preflightPlanColor: String get() = get("preflightPlanColor"); set(v) = put("preflightPlanColor", v)
        var connectionModeLabel: String get() = get("connectionModeLabel"); set(v) = put("connectionModeLabel", v)
        var connectionModeLan: String get() = get("connectionModeLan"); set(v) = put("connectionModeLan", v)
        var connectionModeCf: String get() = get("connectionModeCf"); set(v) = put("connectionModeCf", v)
        var connectionModeSnapmaker: String get() = get("connectionModeSnapmaker"); set(v) = put("connectionModeSnapmaker", v)
        var connectionModeCycleTitle: String get() = get("connectionModeCycleTitle"); set(v) = put("connectionModeCycleTitle", v)
        var autoLanCfSnapmakerNote: String get() = get("autoLanCfSnapmakerNote"); set(v) = put("autoLanCfSnapmakerNote", v)
        var snapmakerCloudTitle: String get() = get("snapmakerCloudTitle"); set(v) = put("snapmakerCloudTitle", v)
        var snapmakerCloudDesc: String get() = get("snapmakerCloudDesc"); set(v) = put("snapmakerCloudDesc", v)
        var snapmakerSignedIn: String get() = get("snapmakerSignedIn"); set(v) = put("snapmakerSignedIn", v)
        var snapmakerSignedOut: String get() = get("snapmakerSignedOut"); set(v) = put("snapmakerSignedOut", v)
        var snapmakerRegionLabel: String get() = get("snapmakerRegionLabel"); set(v) = put("snapmakerRegionLabel", v)
        var snapmakerRegionGlobal: String get() = get("snapmakerRegionGlobal"); set(v) = put("snapmakerRegionGlobal", v)
        var snapmakerRegionCn: String get() = get("snapmakerRegionCn"); set(v) = put("snapmakerRegionCn", v)
        var snapmakerAuthPassword: String get() = get("snapmakerAuthPassword"); set(v) = put("snapmakerAuthPassword", v)
        var snapmakerAuthCode: String get() = get("snapmakerAuthCode"); set(v) = put("snapmakerAuthCode", v)
        var snapmakerAuthToken: String get() = get("snapmakerAuthToken"); set(v) = put("snapmakerAuthToken", v)
        var snapmakerEmailLabel: String get() = get("snapmakerEmailLabel"); set(v) = put("snapmakerEmailLabel", v)
        var snapmakerPasswordLabel: String get() = get("snapmakerPasswordLabel"); set(v) = put("snapmakerPasswordLabel", v)
        var snapmakerCodeLabel: String get() = get("snapmakerCodeLabel"); set(v) = put("snapmakerCodeLabel", v)
        var snapmakerSendCode: String get() = get("snapmakerSendCode"); set(v) = put("snapmakerSendCode", v)
        var snapmakerCodeSent: String get() = get("snapmakerCodeSent"); set(v) = put("snapmakerCodeSent", v)
        var snapmakerCodeHint: String get() = get("snapmakerCodeHint"); set(v) = put("snapmakerCodeHint", v)
        var snapmakerTokenHint: String get() = get("snapmakerTokenHint"); set(v) = put("snapmakerTokenHint", v)
        var snapmakerOpenWebLogin: String get() = get("snapmakerOpenWebLogin"); set(v) = put("snapmakerOpenWebLogin", v)
        var snapmakerWebTokenLabel: String get() = get("snapmakerWebTokenLabel"); set(v) = put("snapmakerWebTokenLabel", v)
        var snapmakerLoginBtn: String get() = get("snapmakerLoginBtn"); set(v) = put("snapmakerLoginBtn", v)
        var snapmakerLogoutBtn: String get() = get("snapmakerLogoutBtn"); set(v) = put("snapmakerLogoutBtn", v)
        var snapmakerRefreshDevices: String get() = get("snapmakerRefreshDevices"); set(v) = put("snapmakerRefreshDevices", v)
        var snapmakerDevicesTitle: String get() = get("snapmakerDevicesTitle"); set(v) = put("snapmakerDevicesTitle", v)
        var snapmakerNoDevices: String get() = get("snapmakerNoDevices"); set(v) = put("snapmakerNoDevices", v)
        var snapmakerBindBtn: String get() = get("snapmakerBindBtn"); set(v) = put("snapmakerBindBtn", v)
        var snapmakerBoundToast: String get() = get("snapmakerBoundToast"); set(v) = put("snapmakerBoundToast", v)
        var snapmakerSnLabel: String get() = get("snapmakerSnLabel"); set(v) = put("snapmakerSnLabel", v)
        var snapmakerDeviceIdLabel: String get() = get("snapmakerDeviceIdLabel"); set(v) = put("snapmakerDeviceIdLabel", v)
        var snapmakerDeviceNameLabel: String get() = get("snapmakerDeviceNameLabel"); set(v) = put("snapmakerDeviceNameLabel", v)
        var snapmakerNoCamHint: String get() = get("snapmakerNoCamHint"); set(v) = put("snapmakerNoCamHint", v)
        var camSettingsTitle: String get() = get("camSettingsTitle"); set(v) = put("camSettingsTitle", v)
        var camStreamSettingsTitle: String get() = get("camStreamSettingsTitle"); set(v) = put("camStreamSettingsTitle", v)
        var camV4l2Title: String get() = get("camV4l2Title"); set(v) = put("camV4l2Title", v)
        var mjpegFpsLabel: String get() = get("mjpegFpsLabel"); set(v) = put("mjpegFpsLabel", v)
        var mjpegFpsAuto: String get() = get("mjpegFpsAuto"); set(v) = put("mjpegFpsAuto", v)
        var cfCamModeLabel: String get() = get("cfCamModeLabel"); set(v) = put("cfCamModeLabel", v)
        var cfCamModeMjpeg: String get() = get("cfCamModeMjpeg"); set(v) = put("cfCamModeMjpeg", v)
        var cfCamModeSnapshot: String get() = get("cfCamModeSnapshot"); set(v) = put("cfCamModeSnapshot", v)
        var camControlsLoading: String get() = get("camControlsLoading"); set(v) = put("camControlsLoading", v)
        var camControlsEmpty: String get() = get("camControlsEmpty"); set(v) = put("camControlsEmpty", v)
        var camControlsReset: String get() = get("camControlsReset"); set(v) = put("camControlsReset", v)
        var camControlsDriver: String get() = get("camControlsDriver"); set(v) = put("camControlsDriver", v)
        var camControlsDefault: String get() = get("camControlsDefault"); set(v) = put("camControlsDefault", v)
        var camSnapmakerModeLabel: String get() = get("camSnapmakerModeLabel"); set(v) = put("camSnapmakerModeLabel", v)
        var snapmakerLogsUnavailableHint: String get() = get("snapmakerLogsUnavailableHint"); set(v) = put("snapmakerLogsUnavailableHint", v)
        var snapmakerOverrideUnavailableHint: String get() = get("snapmakerOverrideUnavailableHint"); set(v) = put("snapmakerOverrideUnavailableHint", v)
        var profileEndpointRequiredExtended: String get() = get("profileEndpointRequiredExtended"); set(v) = put("profileEndpointRequiredExtended", v)
        var profileCfUrlRequired: String get() = get("profileCfUrlRequired"); set(v) = put("profileCfUrlRequired", v)
        var profileSnapmakerSnRequired: String get() = get("profileSnapmakerSnRequired"); set(v) = put("profileSnapmakerSnRequired", v)

        fun build(): AppStrings = AppStrings(LinkedHashMap(m))
    }

    companion object {
        fun build(block: Builder.() -> Unit): AppStrings = Builder().apply(block).build()
        fun fromMap(map: Map<String, String>): AppStrings = AppStrings(LinkedHashMap(map))
    }
}

private val StringsCS = AppStrings.build {
    thisMonthLabel = "Tento měsíc"; powerLimitWattsLabel = "Limit příkonu pro upozornění (W, 0 = vypnuto)"; powerLimitNotifTitle = "Vysoký příkon!"; powerLimitNotifText = "Překročen limit"; autoOffDoneText = "Tiskárna vychladla a byla nečinná, napájení vypnuto."
    sortSizeDesc = "Největší"; sortSizeAsc = "Nejmenší"; sortDateDesc = "Nejnovější"
    filterAll = "Vše"; filterDownloaded = "V telefonu"
    selectAll = "Vybrat vše"; deselectAll = "Zrušit výběr"
    moveAction = "Přesunout"; moveRenameTitle = "Přesunout / přejmenovat"; moveMultipleTitle = "Přesunout soubory"
    newPathLabel = "Nová cesta / název"; targetFolderLabel = "Cílová složka (např. archiv)"
    deletedCountPrefix = "Smazáno"; movedCountPrefix = "Přesunuto"; filesCountLabel = "Počet souborů"
    shellyMqttCalcLabel = "Shelly / MQTT výpočet"
    quickActionsTitle = "Rychlé akce"; pidTuningTitle = "PID ladění"
    motorsOffAction = "Motory OFF"; bedLabel = "Podložka"
    pidSaveHint = "Po dokončení PID kalibrace nezapomeň kliknout na SAVE_CONFIG."
    autoSwitchLanCfTitle = "Auto LAN / CF"
    autoSwitchLanCfDesc = "Automaticky přepne podle dostupnosti lokální IP"
    uploadToPrinterTitle = "Nahrát na"
    uploadOnly = "Nahrát"
    cannotReadFile = "Nelze přečíst soubor"
    uploadedPrefix = "Nahráno"
    tabTimelapse = "Timelapse"
    tabHistory = "Historie"
    timelapseSaved = "Timelapse uložen"
    historyPrintsLabel = "Tisků"
    printHistoryTitle = "Historie tisků"
    energyEstimateLabel = "~Odhad"
    downloadingTimelapse = "Stahuji timelapse..."
    downloadingForSave = "Stahuji pro uložení..."
    playAction = "Přehrát"
    energyPriceTitle = "Cena elektřiny"
    pricePerKwhLabel = "Cena za 1 kWh"
    avgWattsEstimateLabel = "Odhad průměrného příkonu (W)"
    currencyLabel = "Měna"
    snapshotIntervalLabel = "Interval CF snapshotu"
    remoteUrlHint = "Cloudflare URL (např. https://u1.domena.cz)"
    useRemoteLabel = "Použít Cloudflare (Remote)"
    remoteTokenHint = "CF Token (volitelné)"
    shellyRemoteUrlHint = "Shelly Cloudflare URL (volitelné)"
    snapshotLoading = "Načítám snapshot..."
    snapshotOk = "CF Snapshot (OK)"
    snapshotError = "CF Snapshot chyba"
    emptyResponse = "Prázdná odpověď"
    invalidJpeg = "Neplatný JPEG"
    otherTempsTitle = "Další teploty"; lightsTitle = "Světla"; fansTitle = "Ventilátory"
    filamentLabel = "Filament"; motionLimitsTitle = "Limity pohybu & PA"
    maxVelocityLabel = "Max. rychlost"; maxAccelLabel = "Max. zrychlení"
    minCruiseRatioLabel = "Min. cruise ratio"; accelToDecelLabel = "Accel to Decel"
    scvLabel = "Rychlost v rozích (SCV)"; pressureAdvanceLabel = "Pressure Advance"
    paSmoothTimeLabel = "PA Smooth Time"; fwRetractionTitle = "Firmware Retraction"
    retractLengthLabel = "Délka retrakce"; retractSpeedLabel = "Rychlost retrakce"
    unretractExtraLabel = "Extra návrat"; unretractSpeedLabel = "Rychlost návratu"
    fleetTitle = "Přehled tiskáren"; fleetButton = "Flotila"
    backupSectionTitle = "Záloha nastavení (JSON)"; exportJson = "Exportovat"; importJson = "Importovat"
    backupExportSuccess = "Záloha uložena"; backupImportSuccess = "Záloha obnovena"
    tabConsole = "Konzole"; consoleTitle = "G-code konzole"; clearConsole = "Vyčistit"
    noMacrosFound = "Žádná makra nenalezena"
    autoPowerOffTitle = "Auto-OFF po tisku"; autoPowerOffDesc = "Vypne zásuvku po vychladnutí pod 50 °C"
    layerLabel = "Vrstva"; etaLabel = "Zbývá"; etaFinishAt = "hotovo v"; zOffsetLabel = "Z-offset"; speedLabel = "Rychlost"; flowLabel = "Flow"
    appSectionTitle = "Aplikace a jazyk"
    bgServiceTitle = "Běh na pozadí"; bgServiceDesc = "Udrží spojení a hlídá stav tisku"; stopAction = "Zastavit"
    notifPrintComplete = "Tisk dokončen"
    notifPrintPaused = "Tisk pozastaven"
    notifPrintError = "Chyba tisku"
    notifProgressSuffix = "dokončeno"
    notifUnknownFile = "Neznámý soubor"
    addPrinter = "Přidat"; newPrinter = "Nová tiskárna"; printerName = "Název tiskárny"
    optionalSuffix = "volitelné"; powerLabel = "Napájení"; powerSectionTitle = "Napájení a spotřeba"
    powerNone = "Žádné"; powerShelly = "Shelly"; powerMqtt = "MQTT"
    shellyIpHint = "Shelly IP (např. 192.168.1.50)"; mqttPrefixHint = "MQTT prefix (např. shellyplus1pm-xxx)"
    mqttBrokerTitle = "MQTT Broker"; mqttBrokerIp = "Broker IP"; mqttPort = "Port"
    mqttUser = "Uživatel"; mqttPass = "Heslo"; saveMqtt = "Uložit MQTT"
    totalEnergyLabel = "Celkem"; turnOffAction = "Vypnout"
    printingPowerWarningTitle = "Tiskárna právě tiskne!"
    printingPowerWarningText = "Opravdu chceš natvrdo vypnout napájení?"
    tabFiles = "Soubory"; tabSlicer = "Slicer"; uploadGcode = "Nahrát G-code"; uploadConfig = "Nahrát config"
    uploadAndPrint = "Nahrát & Tisk"; searchFile = "Hledat soubor"; startPrintTitle = "Spustit tisk?"
    printAction = "Tisknout"; deleteFileTitle = "Smazat soubor?"
    deleteFileConfirm = "Opravdu chceš trvale smazat tento soubor?"; deleteAction = "Smazat"
    saveAndRestart = "Uložit & Restart"; saved = "Uloženo"; uploading = "Nahrávám"; errorPrefix = "Chyba"
    tabPrinter = "Tiskárna"; tabControl = "Ovládání"; tabHeads = "Hlavy"; tabFw = "FW"; tabSettings = "Nastavení"
    online = "Online"; offline = "Offline"; cameraInactive = "Kamera neaktivní"; stop = "Stop"; connectCamera = "Připojit kameru"
    tempChart = "Graf teplot"; printHeadsHint = "Tiskové hlavy (klik = teplota)"; cooldownAll = "Vypnout topení"; select = "Vybrat"
    bedHint = "Podložka (klik = teplota)"; printLabel = "Tisk"; currentObject = "Aktuální objekt"
    pause = "Pauza"; resume = "Pokrač."; cancel = "Zrušit"; excludeBtn = "Vyřadit špatný objekt (Exclude)"
    targetTemp = "Cílová teplota (°C)"; set = "Nastavit"; back = "Zpět"; close = "Zavřít"; save = "Uložit"
    axisMovement = "Pohyb os"; homed = "Homed"; none = "nic"; gcodeAndMacros = "G-code & Makra"
    gcodeCommand = "G-code příkaz"; send = "Poslat"; filterMacros = "Filtrovat makra"
    headsAndFilaments = "Hlavy & Filamenty"; active = "Aktivní"; detachHead = "Detach hlavy"
    takeHead = "Vzít"; loadFilament = "Zasunout"; unloadFilament = "Vysunout"
    material = "Materiál"; color = "Barva"; loadTempLabel = "Teplota pro zavedení/vysunutí"
    excludeTitle = "Mapa podložky – Exclude"
    excludeNoObjects = "Tiskárna nehlásí žádné objekty.\nZkontroluj, že běží tisk a ve sliceru je zapnuté 'Label objects'."
    statusActive = "Aktivní"; statusPrinting = "Tiskne"; statusSelected = "Vybraný"; statusExcluded = "Vyřazený"
    frontLabel = "PŘEDEK"; tapPartHint = "Klepni na díl na mapě nebo v seznamu níže:"
    confirmExcludeTitle = "Potvrdit vyřazení"
    confirmExcludeMsg = "Opravdu chceš trvale vyřadit objekt z aktuálního tisku? Tuto akci nelze vrátit."
    excludeAction = "Vyřadit"
    fwSettings = "Nastavení FW"; remoteScreen = "Remote Screen"; refresh = "Obnovit"
    connectionSettings = "Nastavení připojení"; status = "Stav"; printerIp = "IP adresa Snapmaker U1"
    moonrakerPort = "Moonraker port (obvykle 7125)"; webrtcUrl = "WebRTC URL kamery"
    saveAndConnect = "Uložit a připojit"; saveAndReconnect = "Uložit a znovu připojit"
    printerSystem = "Systém tiskárny"; restartKlipper = "Restart Klipper"; fwRestart = "FW Restart"
    rebootPrinter = "Reboot tiskárny"; languageLabel = "Jazyk aplikace"
    dashboardLayoutTitle = "Rozložení karty Tiskárna"
    dashboardLayoutDesc = "Změňte pořadí karet nebo vypněte ty, které nechcete zobrazovat."
    resetDefault = "Výchozí"
    cardCamera = "Kamera"
    cardPrintStatus = "Průběh tisku"
    cardHeadsBed = "Hlavy a podložka"
    cardPower = "Napájení a Auto-OFF"
    cardTempChart = "Graf teplot"
    cardTuning = "Live Tuning a statistiky"
    cardSensors = "Další teploty a senzory"
    cardQuickActions = "Rychlé akce"
    cardConsole = "Konzole G-code"
    jsonTemplateBtn = "Šablona JSON"
    loadLangJsonBtn = "Nahrát jazyk (.json)"
    exportLangTemplateDialogTitle = "Exportovat šablonu jazyka (JSON)"
    importLangJsonDialogTitle = "Importovat jazykový soubor (.json)"
    exportBackupDialogTitle = "Exportovat zálohu JSON"
    importBackupDialogTitle = "Importovat zálohu JSON"
    trayOpenApp = "Otevřít KlipperControl"
    trayExitApp = "Ukončit"
    androidAutoFullTitle = "Android Auto: Plná aplikace"
    androidAutoFullDesc = "KlipperControl vykresluje na displeji auta kompletní rozhraní aplikace i za jízdy (vyžaduje Neznámé zdroje v AA a instalaci přes KingInstaller / adb -i com.android.vending)."
    crashReportTitle = "Poslední pád aplikace"
    crashCopyAndClear = "Kopírovat a smazat"
    crashClear = "Smazat"
    widgetRefreshing = "Obnovuji..."
    widgetNoIp = "Není nastavena IP"
    widgetNoSnapshot = "bez snímku"
    widgetError = "chyba"
    statePrinting = "Tiskne"
    statePaused = "Pozastaveno"
    stateComplete = "Hotovo"
    stateError = "Chyba"
    stateCancelled = "Zrušeno"
    stateReady = "Připraveno"
    bgServiceChannelName = "Klipper služba na pozadí"
    bgPreparing = "Připravuji..."
    notifChannelName = "Stav tisku"
    notifChannelDesc = "Upozornění na dokončení, pauzu nebo chybu tisku"
    pluginsTitle = "Pluginy (.json)"
    pluginsDesc = "Deklarativní JSON pluginy přidají na přehled karty s Moonraker telemetrií a G-code tlačítky."
    installPluginBtn = "Načíst plugin (.json)"
    samplePluginBtn = "Ukázkový plugin (.json)"
    noPluginsInstalled = "Zatím nejsou načteny žádné pluginy."
    pluginSaved = "Plugin uložen"
    pluginDeleted = "Plugin odstraněn"
    pluginLoadError = "Chyba pluginu"
    slicerModeQuick = "Rychlý režim"
    slicerModeFull = "Plný Orca"
    slicerHeadsCountFmt = "%d hlavy"
    slicerSyncBtn = "Synch."
    slicerSyncAceBtn = "Načíst ACE"
    slicerSyncHeadsBtn = "Načíst hlavy"
    slicerSyncAceHeadsBtn = "ACE + hlavy"
    slicerSyncHeadsOnlyBtn = "Jen hlavy"
    slicerSyncDesc = "Synchronizovat s Klipperem"
    slicerGcodeReadError = "Chyba čtení G-codu"
    slicerQuickStartupTitle = "Orca Slicer (Rychlý režim)"
    slicerFullStartupTitle = "Orca Slicer"
    slicerPrepareTab = "Příprava"
    slicerPreviewTab = "Náhled"
    slicerAddModel = "Přidat model"
    slicerArrange = "Rozmístit"
    slicerAutoOrient = "Auto-orientace"
    slicerClearPlate = "Vyčistit"
    slicerCenterView = "Vycentrovat"
    slicerDropModelHint = "Vložte 3D model (STL / 3MF / OBJ / STEP)"
    slicerChooseModelBtn = "Vybrat model"
    slicerLayerProgressFmt = "Vrstva %1\$d/%2\$d"
    slicerFirstSetupTitle = "První nastavení sliceru"
    slicerFirstSetupDesc = "Orca Slicer je připraven. Můžete rovnou vytvořit profil podle připojené tiskárny z KlipperControlu nebo otevřít klasického průvodce."
    slicerCreateFromKlipper = "Vytvořit z Klipperu"
    slicerOpenWizard = "Průvodce Orca"
    slicerResultTitle = "Výsledek slicování"
    slicerErrorTitle = "Chyba slicování"
    slicerPrinterTitle = "Tiskárna"
    slicerSyncHostBtn = "Načíst adresu"
    slicerBedBtn = "Podložka"
    slicerSelectPrinter = "Vybrat tiskárnu…"
    slicerNozzleFmt = "Tryska %s mm"
    slicerEditBtn = "Upravit"
    slicerCreatePrinterFromKlipper = "Vytvořit tiskárnu z Klipperu"
    slicerFilamentsTitleFmt = "Filamenty (%d)"
    slicerSlotEmptyFmt = "#%d prázdný"
    slicerFilamentSlotFmt = "Filament %d"
    slicerQuickSettingsTitle = "Rychlé parametry tisku"
    slicerAllSettingsBtn = "Všechna nastavení"
    slicerProcessProfileHint = "Profil procesu…"
    slicerLayerHeight = "Výška vrstvy"
    slicerInfillDensity = "Výplň"
    slicerWallLoops = "Počet stěn"
    slicerSupports = "Podpory"
    slicerEnabledLabel = "Zapnuto"
    slicerDisabledLabel = "Vypnuto"
    slicerSupportType = "Typ podpor"
    slicerBrim = "Límec"
    slicerSlicingProgress = "Slicuji…"
    slicerCancelBtn = "Zrušit"
    slicerPreviewBtn = "Náhled"
    slicerResliceBtn = "Přeslicovat"
    slicerSliceBtn = "Slicovat"
    slicerUploadBtn = "Nahrát"
    slicerPrintBtn = "Tisknout"
    slicerSliceAndPrintBtn = "Slicovat a tisknout"
    slicerExportGcodeBtn = "Exportovat G-code"
    slicerPrintTimeLabel = "Čas tisku"
    slicerFilamentLabel = "Filament"
    slicerPrintOnTargetFmt = "Tisk (%s)"
    slicerUploadToTargetFmt = "Nahrát (%s)"
    slicerUploadGcodeToKlipper = "Nahrát G-code do Klipperu"
    slicerPrintOnKlipper = "Tisknout na Klipperu"
    slicerDeviceNoHost = "Tiskárna v Orca nemá nastavenou adresu hostitele."
    slicerSyncToOrcaBtn = "Nahrát do Orca"
    slicerSyncPrinterFmt = "Synchronizovat %s"
    slicerOpenWebUiBtn = "Otevřít WebUI"
    slicerFillFromKlipperControl = "Vyplnit z KlipperControlu"
    slicerCustomFromKlipper = "Vlastní z Klipperu"
    slicerKlipperBedNozzleFmt = "Klipper (%1\$s): %2\$d×%3\$d×%4\$d mm, tryska %5\$s mm"
    slicerEngineInitializing = "Orca Slicer se ještě spouští…"
    slicerUnpackingResources = "Rozbaluji zdroje…"
    slicerLoadingProfiles = "Načítám profily tiskáren a filamentů…"
    slicerLoadingModel = "Načítám…"
    slicerPrinterNotConnected = "Tiskárna Klipper není připojená"
    slicerExportingGcode = "Exportuji G-code…"
    slicerExportEmptyError = "Export G-codu selhal (prázdný soubor)"
    slicerUploadingAndPrinting = "Nahrávám a spouštím tisk na Klipperu…"
    slicerUploadingToKlipper = "Nahrávám na Klipper…"
    slicerSentAndStartedFmt = "Odesláno a spuštěn tisk: %s"
    slicerUploadedFmt = "Nahráno do tiskárny: %s"
    slicerUploadErrorFmt = "Chyba odeslání: %s"
    slicerExportError = "Chyba exportu"
    slicerSyncErrorFmt = "Chyba synchronizace: %s"
    slicerUnknownError = "neznámá chyba"
    slicerSyncedWithFmt = "Synchronizováno s %s"
    slicerNoHostConfigured = "Adresa tiskárny není vyplněna"
    slicerHostCannotSave = "Nelze uložit adresu pro aktivní profil"
    slicerHostSavedFmt = "Adresa %s uložena"
    slicerHostSyncFailedFmt = "Synchronizace adresy selhala: %s"
    slicerNoAceOrFilaments = "V Klipperu nejsou detekované ACE sloty ani filamenty"
    slicerAceActiveSyncedFmt = "Aktivní ACE slot synchronizován (%s)"
    slicerAceSlotsSyncedFmt = "Synchronizováno %d ACE slotů"
    slicerExtrudersSyncedFmt = "Synchronizováno %d extruderů"
    slicerInvalidBedSize = "Neplatné rozměry podložky z Klipperu"
    slicerBedSizeAppliedFmt = "Rozměr podložky %s mm nastaven"
    slicerBedSizeFailedFmt = "Změna rozměru podložky selhala: %s"
    multiacePreflightTitle = "multiACE Preflight"
    multiacePreflightDesc = "Automatické párování a přemapování slotů přes multiACE API před tiskem (head/multi)"
    multiaceSelectLabel = "Výběr slotů"
    multiaceSelectAuto = "Auto"
    multiaceSelectOnMismatch = "Při neshodě"
    multiaceSelectManual = "Ručně"
    multiaceToleranceLabel = "Tolerance barev"
    multiaceToleranceExact = "Přesná"
    multiaceToleranceNear = "Blízká (ΔE ≤ 25)"
    multiaceToleranceMaterial = "Jen materiál"
    preflightChecking = "Kontroluji multiACE preflight…"
    preflightProcessing = "Připravuji multiACE G-code…"
    preflightApplyAndPrint = "Použít a tisknout"
    preflightRequired = "Požadováno"
    preflightSlot = "Slot"
    preflightLoaded = "Nataženo"
    preflightNoMatch = "Bez shody"
    preflightPlanLoadout = "Rozložení"
    preflightPlanOptimize = "Optimalizace"
    preflightPlanLayer = "Vrstvy"
    preflightPlanColor = "Barvy"
    connectionModeLabel = "Režim připojení"
    connectionModeLan = "LAN (lokální síť)"
    connectionModeCf = "Cloudflare / Remote URL"
    connectionModeSnapmaker = "Snapmaker Cloud (MQTT)"
    connectionModeCycleTitle = "Přepnout režim připojení"
    autoLanCfSnapmakerNote = "Platí pouze pro LAN a Cloudflare; explicitní režim Snapmaker Cloud se automaticky nepřepíná."
    snapmakerCloudTitle = "Snapmaker Cloud (U1)"
    snapmakerCloudDesc = "Vzdálené ovládání tiskárny Snapmaker U1 přes Snapmaker Cloud a AWS IoT MQTT (alternativa k LAN a Cloudflare)."
    snapmakerSignedIn = "Přihlášeno"
    snapmakerSignedOut = "Odhlášeno"
    snapmakerRegionLabel = "Region"
    snapmakerRegionGlobal = "Global (id.snapmaker.com)"
    snapmakerRegionCn = "China (api.snapmaker.cn)"
    snapmakerAuthPassword = "E-mail + heslo"
    snapmakerAuthCode = "E-mail kód (OTP / Google)"
    snapmakerAuthToken = "Web token"
    snapmakerEmailLabel = "E-mail"
    snapmakerPasswordLabel = "Heslo"
    snapmakerCodeLabel = "Ověřovací kód"
    snapmakerSendCode = "Odeslat kód"
    snapmakerCodeSent = "Ověřovací kód odeslán na e-mail"
    snapmakerCodeHint = "Pro účty přihlášené přes Google nebo bez hesla si nechte poslat ověřovací kód na e-mail."
    snapmakerTokenHint = "Otevřete přihlášení Snapmaker v prohlížeči, přihlaste se (včetně Google) a vložte token nebo celou URL."
    snapmakerOpenWebLogin = "Otevřít Snapmaker login ↗"
    snapmakerWebTokenLabel = "Web token / URL"
    snapmakerLoginBtn = "Přihlásit"
    snapmakerLogoutBtn = "Odhlásit"
    snapmakerRefreshDevices = "Obnovit tiskárny"
    snapmakerDevicesTitle = "Tiskárny v účtu"
    snapmakerNoDevices = "V účtu nebyly nalezeny žádné tiskárny."
    snapmakerBindBtn = "Přiřadit k profilu a přepnout"
    snapmakerBoundToast = "Profil přepnut na Snapmaker Cloud"
    snapmakerSnLabel = "Snapmaker SN"
    snapmakerDeviceIdLabel = "Device ID"
    snapmakerDeviceNameLabel = "Název zařízení"
    snapmakerNoCamHint = "Snapmaker Cloud přenáší šifrované snapshoty přes MQTT (vyžaduje aktivní připojení tiskárny)."
    camSettingsTitle = "Nastavení kamery"
    camStreamSettingsTitle = "Stream & Cloudflare"
    camV4l2Title = "Hardwarové ovládání kamery (V4L2)"
    mjpegFpsLabel = "MJPEG snímková frekvence (FPS)"
    mjpegFpsAuto = "Auto"
    cfCamModeLabel = "Režim kamery přes Cloudflare"
    cfCamModeMjpeg = "MJPEG stream"
    cfCamModeSnapshot = "Snapshoty"
    camControlsLoading = "Načítám ovládání kamery..."
    camControlsEmpty = "Hardwarové ovládání kamery (V4L2 /webcam/control) není na tomto firmwaru dostupné."
    camControlsReset = "Obnovit výchozí"
    camControlsDriver = "Ovladač"
    camControlsDefault = "Výchozí"
    camSnapmakerModeLabel = "Snapmaker Cloud (MQTT snapshoty)"
    snapmakerLogsUnavailableHint = "Logy klippy.log a moonraker.log vyžadují LAN nebo Cloudflare připojení."
    snapmakerOverrideUnavailableHint = "Úprava slotů ACE (MultiACE HTTP override) vyžaduje LAN nebo Cloudflare připojení."
    profileEndpointRequiredExtended = "Zadejte LAN IP/Host, Remote URL nebo Snapmaker SN."
    profileCfUrlRequired = "Pro režim Cloudflare zadejte Remote URL."
    profileSnapmakerSnRequired = "Pro režim Snapmaker Cloud zadejte Snapmaker SN (nebo tiskárnu přiřaďte v sekci Snapmaker Cloud)."
}

private val StringsEN = AppStrings.build {
    thisMonthLabel = "This month"; powerLimitWattsLabel = "Power alert limit (W, 0 = off)"; powerLimitNotifTitle = "High power draw!"; powerLimitNotifText = "Limit exceeded"; autoOffDoneText = "Printer cooled down and stayed idle, power turned off."
    sortSizeDesc = "Largest"; sortSizeAsc = "Smallest"; sortDateDesc = "Newest"
    filterAll = "All"; filterDownloaded = "On phone"
    selectAll = "Select all"; deselectAll = "Deselect"
    moveAction = "Move"; moveRenameTitle = "Move / rename"; moveMultipleTitle = "Move files"
    newPathLabel = "New path / name"; targetFolderLabel = "Target folder (e.g. archive)"
    deletedCountPrefix = "Deleted"; movedCountPrefix = "Moved"; filesCountLabel = "Files count"
    shellyMqttCalcLabel = "Shelly / MQTT calc"
    quickActionsTitle = "Quick actions"; pidTuningTitle = "PID tuning"
    motorsOffAction = "Motors OFF"; bedLabel = "Bed"
    pidSaveHint = "After PID calibration finishes, remember to tap SAVE_CONFIG."
    autoSwitchLanCfTitle = "Auto LAN / CF"
    autoSwitchLanCfDesc = "Automatically switches based on local IP reachability"
    uploadToPrinterTitle = "Upload to"
    uploadOnly = "Upload"
    cannotReadFile = "Cannot read file"
    uploadedPrefix = "Uploaded"
    tabTimelapse = "Timelapse"
    tabHistory = "History"
    timelapseSaved = "Timelapse saved"
    historyPrintsLabel = "Prints"
    printHistoryTitle = "Print history"
    energyEstimateLabel = "~Est."
    downloadingTimelapse = "Downloading timelapse..."
    downloadingForSave = "Downloading to save..."
    playAction = "Play"
    energyPriceTitle = "Electricity price"
    pricePerKwhLabel = "Price per 1 kWh"
    avgWattsEstimateLabel = "Estimated avg. power (W)"
    currencyLabel = "Currency"
    snapshotIntervalLabel = "CF snapshot interval"
    remoteUrlHint = "Cloudflare URL (e.g. https://u1.domain.com)"
    useRemoteLabel = "Use Cloudflare (Remote)"
    remoteTokenHint = "CF Token (optional)"
    shellyRemoteUrlHint = "Shelly Cloudflare URL (optional)"
    snapshotLoading = "Loading snapshot..."
    snapshotOk = "CF Snapshot (OK)"
    snapshotError = "CF Snapshot error"
    emptyResponse = "Empty response"
    invalidJpeg = "Invalid JPEG"
    otherTempsTitle = "Other temperatures"; lightsTitle = "Lights"; fansTitle = "Fans"
    filamentLabel = "Filament"; motionLimitsTitle = "Motion limits & PA"
    maxVelocityLabel = "Max Velocity"; maxAccelLabel = "Max Accel"
    minCruiseRatioLabel = "Min Cruise Ratio"; accelToDecelLabel = "Accel to Decel"
    scvLabel = "Square Corner Velocity"; pressureAdvanceLabel = "Pressure Advance"
    paSmoothTimeLabel = "PA Smooth Time"; fwRetractionTitle = "Firmware Retraction"
    retractLengthLabel = "Retract Length"; retractSpeedLabel = "Retract Speed"
    unretractExtraLabel = "Unretract Extra"; unretractSpeedLabel = "Unretract Speed"
    fleetTitle = "Printer fleet"; fleetButton = "Fleet"
    backupSectionTitle = "Settings backup (JSON)"; exportJson = "Export"; importJson = "Import"
    backupExportSuccess = "Backup saved"; backupImportSuccess = "Backup restored"
    tabConsole = "Console"; consoleTitle = "G-code console"; clearConsole = "Clear"
    noMacrosFound = "No macros found"
    autoPowerOffTitle = "Auto-OFF after print"; autoPowerOffDesc = "Turns off plug once cooled below 50 °C"
    layerLabel = "Layer"; etaLabel = "Remaining"; etaFinishAt = "ETA"; zOffsetLabel = "Z-offset"; speedLabel = "Speed"; flowLabel = "Flow"
    appSectionTitle = "App & language"
    bgServiceTitle = "Background service"; bgServiceDesc = "Keeps connection alive and monitors prints"; stopAction = "Stop"
    notifPrintComplete = "Print finished"
    notifPrintPaused = "Print paused"
    notifPrintError = "Print error"
    notifProgressSuffix = "done"
    notifUnknownFile = "Unknown file"
    addPrinter = "Add"; newPrinter = "New printer"; printerName = "Printer name"
    optionalSuffix = "optional"; powerLabel = "Power"; powerSectionTitle = "Power & energy"
    powerNone = "None"; powerShelly = "Shelly"; powerMqtt = "MQTT"
    shellyIpHint = "Shelly IP (e.g. 192.168.1.50)"; mqttPrefixHint = "MQTT prefix (e.g. shellyplus1pm-xxx)"
    mqttBrokerTitle = "MQTT Broker"; mqttBrokerIp = "Broker IP"; mqttPort = "Port"
    mqttUser = "Username"; mqttPass = "Password"; saveMqtt = "Save MQTT"
    totalEnergyLabel = "Total"; turnOffAction = "Turn off"
    printingPowerWarningTitle = "Printer is actively printing!"
    printingPowerWarningText = "Are you sure you want to cut power right now?"
    tabFiles = "Files"; tabSlicer = "Slicer"; uploadGcode = "Upload G-code"; uploadConfig = "Upload config"
    uploadAndPrint = "Upload & Print"; searchFile = "Search file"; startPrintTitle = "Start print?"
    printAction = "Print"; deleteFileTitle = "Delete file?"
    deleteFileConfirm = "Permanently delete this file?"; deleteAction = "Delete"
    saveAndRestart = "Save & Restart"; saved = "Saved"; uploading = "Uploading"; errorPrefix = "Error"
    tabPrinter = "Printer"; tabControl = "Control"; tabHeads = "Heads"; tabFw = "FW"; tabSettings = "Settings"
    online = "Online"; offline = "Offline"; cameraInactive = "Camera inactive"; stop = "Stop"; connectCamera = "Connect cam"
    tempChart = "Temperature chart"; printHeadsHint = "Toolheads (tap = temp)"; cooldownAll = "Cooldown"; select = "Select"
    bedHint = "Heated bed (tap = temp)"; printLabel = "Print"; currentObject = "Current object"
    pause = "Pause"; resume = "Resume"; cancel = "Cancel"; excludeBtn = "Exclude failed object"
    targetTemp = "Target temperature (°C)"; set = "Set"; back = "Back"; close = "Close"; save = "Save"
    axisMovement = "Axis movement"; homed = "Homed"; none = "none"; gcodeAndMacros = "G-code & Macros"
    gcodeCommand = "G-code command"; send = "Send"; filterMacros = "Filter macros"
    headsAndFilaments = "Heads & Filaments"; active = "Active"; detachHead = "Detach head"
    takeHead = "Pick"; loadFilament = "Load"; unloadFilament = "Unload"
    material = "Material"; color = "Color"; loadTempLabel = "Load/unload temperature"
    excludeTitle = "Bed map – Exclude"
    excludeNoObjects = "No objects reported.\nMake sure a print is running and 'Label objects' is enabled in your slicer."
    statusActive = "Active"; statusPrinting = "Printing"; statusSelected = "Selected"; statusExcluded = "Excluded"
    frontLabel = "FRONT"; tapPartHint = "Tap a part on the map or list below:"
    confirmExcludeTitle = "Confirm exclude"
    confirmExcludeMsg = "Permanently exclude this object from the current print? This cannot be undone."
    excludeAction = "Exclude"
    fwSettings = "FW Settings"; remoteScreen = "Remote Screen"; refresh = "Refresh"
    connectionSettings = "Connection settings"; status = "Status"; printerIp = "Snapmaker U1 IP address"
    moonrakerPort = "Moonraker port (default 7125)"; webrtcUrl = "WebRTC camera URL"
    saveAndConnect = "Save & connect"; saveAndReconnect = "Save & reconnect"
    printerSystem = "Printer system"; restartKlipper = "Restart Klipper"; fwRestart = "FW Restart"
    rebootPrinter = "Reboot printer"; languageLabel = "App language"
    dashboardLayoutTitle = "Printer dashboard layout"
    dashboardLayoutDesc = "Reorder cards or hide the ones you don't need."
    resetDefault = "Reset"
    cardCamera = "Camera"
    cardPrintStatus = "Print progress"
    cardHeadsBed = "Print heads & Bed"
    cardPower = "Power & Auto-OFF"
    cardTempChart = "Temperature chart"
    cardTuning = "Live Tuning & Stats"
    cardSensors = "Extra sensors"
    cardQuickActions = "Quick actions"
    cardConsole = "G-code Console"
    jsonTemplateBtn = "JSON Template"
    loadLangJsonBtn = "Load Lang (.json)"
    exportLangTemplateDialogTitle = "Export language template (JSON)"
    importLangJsonDialogTitle = "Import language file (.json)"
    exportBackupDialogTitle = "Export JSON backup"
    importBackupDialogTitle = "Import JSON backup"
    trayOpenApp = "Open KlipperControl"
    trayExitApp = "Exit"
    androidAutoFullTitle = "Android Auto: Full App"
    androidAutoFullDesc = "KlipperControl renders the full app UI on the car display (requires Unknown sources in AA and installation via KingInstaller / adb -i com.android.vending)."
    crashReportTitle = "Last app crash"
    crashCopyAndClear = "Copy & Clear"
    crashClear = "Clear"
    widgetRefreshing = "Refreshing..."
    widgetNoIp = "IP not configured"
    widgetNoSnapshot = "no snapshot"
    widgetError = "error"
    statePrinting = "Printing"
    statePaused = "Paused"
    stateComplete = "Complete"
    stateError = "Error"
    stateCancelled = "Cancelled"
    stateReady = "Ready"
    bgServiceChannelName = "Klipper background service"
    bgPreparing = "Preparing..."
    notifChannelName = "Print Status"
    notifChannelDesc = "Alerts for print completion, pause or errors"
    pluginsTitle = "Plugins (.json)"
    pluginsDesc = "Declarative JSON plugins add custom dashboard cards with Moonraker telemetry and G-code buttons."
    installPluginBtn = "Load plugin (.json)"
    samplePluginBtn = "Sample plugin (.json)"
    noPluginsInstalled = "No plugins loaded yet."
    pluginSaved = "Plugin saved"
    pluginDeleted = "Plugin deleted"
    pluginLoadError = "Plugin error"
    slicerModeQuick = "Quick Slice"
    slicerModeFull = "Full Orca"
    slicerHeadsCountFmt = "%d heads"
    slicerSyncBtn = "Sync"
    slicerSyncAceBtn = "Sync ACE"
    slicerSyncHeadsBtn = "Sync Heads"
    slicerSyncAceHeadsBtn = "ACE + Heads"
    slicerSyncHeadsOnlyBtn = "Heads only"
    slicerSyncDesc = "Sync with Klipper"
    slicerGcodeReadError = "Failed to read G-code"
    slicerQuickStartupTitle = "Orca Slicer (Quick Mode)"
    slicerFullStartupTitle = "Orca Slicer"
    slicerPrepareTab = "Prepare"
    slicerPreviewTab = "Preview"
    slicerAddModel = "Add model"
    slicerArrange = "Arrange"
    slicerAutoOrient = "Auto-orient"
    slicerClearPlate = "Clear"
    slicerCenterView = "Center"
    slicerDropModelHint = "Load a 3D model (STL / 3MF / OBJ / STEP)"
    slicerChooseModelBtn = "Select model"
    slicerLayerProgressFmt = "Layer %1\$d/%2\$d"
    slicerFirstSetupTitle = "Initial Slicer Setup"
    slicerFirstSetupDesc = "Orca Slicer is ready. Create a profile from your connected Klipper printer or open the classic setup wizard."
    slicerCreateFromKlipper = "Create from Klipper"
    slicerOpenWizard = "Orca Wizard"
    slicerResultTitle = "Slice Result"
    slicerErrorTitle = "Slicing Error"
    slicerPrinterTitle = "Printer"
    slicerSyncHostBtn = "Sync host"
    slicerBedBtn = "Bed"
    slicerSelectPrinter = "Select printer…"
    slicerNozzleFmt = "Nozzle %s mm"
    slicerEditBtn = "Edit"
    slicerCreatePrinterFromKlipper = "Create printer from Klipper"
    slicerFilamentsTitleFmt = "Filaments (%d)"
    slicerSlotEmptyFmt = "#%d empty"
    slicerFilamentSlotFmt = "Filament %d"
    slicerQuickSettingsTitle = "Quick Print Settings"
    slicerAllSettingsBtn = "All settings"
    slicerProcessProfileHint = "Process profile…"
    slicerLayerHeight = "Layer height"
    slicerInfillDensity = "Infill"
    slicerWallLoops = "Wall loops"
    slicerSupports = "Supports"
    slicerEnabledLabel = "On"
    slicerDisabledLabel = "Off"
    slicerSupportType = "Support type"
    slicerBrim = "Brim"
    slicerSlicingProgress = "Slicing…"
    slicerCancelBtn = "Cancel"
    slicerPreviewBtn = "Preview"
    slicerResliceBtn = "Re-slice"
    slicerSliceBtn = "Slice"
    slicerUploadBtn = "Upload"
    slicerPrintBtn = "Print"
    slicerSliceAndPrintBtn = "Slice & Print"
    slicerExportGcodeBtn = "Export G-code"
    slicerPrintTimeLabel = "Print time"
    slicerFilamentLabel = "Filament"
    slicerPrintOnTargetFmt = "Print (%s)"
    slicerUploadToTargetFmt = "Upload (%s)"
    slicerUploadGcodeToKlipper = "Upload G-code to Klipper"
    slicerPrintOnKlipper = "Print on Klipper"
    slicerDeviceNoHost = "No print host configured in Orca."
    slicerSyncToOrcaBtn = "Sync to Orca"
    slicerSyncPrinterFmt = "Sync %s"
    slicerOpenWebUiBtn = "Open WebUI"
    slicerFillFromKlipperControl = "Fill from KlipperControl"
    slicerCustomFromKlipper = "Custom from Klipper"
    slicerKlipperBedNozzleFmt = "Klipper (%1\$s): %2\$d×%3\$d×%4\$d mm, nozzle %5\$s mm"
    slicerEngineInitializing = "Orca Slicer is still initializing…"
    slicerUnpackingResources = "Unpacking resources…"
    slicerLoadingProfiles = "Loading printer & filament profiles…"
    slicerLoadingModel = "Loading…"
    slicerPrinterNotConnected = "Klipper printer is not connected"
    slicerExportingGcode = "Exporting G-code…"
    slicerExportEmptyError = "G-code export failed (empty file)"
    slicerUploadingAndPrinting = "Uploading and starting print on Klipper…"
    slicerUploadingToKlipper = "Uploading to Klipper…"
    slicerSentAndStartedFmt = "Sent & print started: %s"
    slicerUploadedFmt = "Uploaded to printer: %s"
    slicerUploadErrorFmt = "Upload error: %s"
    slicerExportError = "Export error"
    slicerSyncErrorFmt = "Sync error: %s"
    slicerUnknownError = "unknown error"
    slicerSyncedWithFmt = "Synced with %s"
    slicerNoHostConfigured = "Printer host is not configured"
    slicerHostCannotSave = "Cannot save host for active profile"
    slicerHostSavedFmt = "Host %s saved"
    slicerHostSyncFailedFmt = "Host sync failed: %s"
    slicerNoAceOrFilaments = "No ACE slots or filaments detected in Klipper"
    slicerAceActiveSyncedFmt = "Active ACE slot synced (%s)"
    slicerAceSlotsSyncedFmt = "Synced %d ACE slots"
    slicerExtrudersSyncedFmt = "Synced %d extruder(s)"
    slicerInvalidBedSize = "Invalid bed dimensions from Klipper"
    slicerBedSizeAppliedFmt = "Bed size %s mm applied"
    slicerBedSizeFailedFmt = "Bed size update failed: %s"
    multiacePreflightTitle = "multiACE Preflight"
    multiacePreflightDesc = "Match & rewrite G-code slots via multiACE API before printing (head/multi mode)"
    multiaceSelectLabel = "Slot selection"
    multiaceSelectAuto = "Auto"
    multiaceSelectOnMismatch = "On mismatch"
    multiaceSelectManual = "Manual"
    multiaceToleranceLabel = "Colour tolerance"
    multiaceToleranceExact = "Exact"
    multiaceToleranceNear = "Near (ΔE ≤ 25)"
    multiaceToleranceMaterial = "Material only"
    preflightChecking = "Checking multiACE preflight…"
    preflightProcessing = "Preparing multiACE G-code…"
    preflightApplyAndPrint = "Apply & Print"
    preflightRequired = "Required"
    preflightSlot = "Slot"
    preflightLoaded = "Loaded"
    preflightNoMatch = "No match"
    preflightPlanLoadout = "Loadout"
    preflightPlanOptimize = "Optimize"
    preflightPlanLayer = "Layer"
    preflightPlanColor = "Color"
    connectionModeLabel = "Connection mode"
    connectionModeLan = "LAN (local network)"
    connectionModeCf = "Cloudflare / Remote URL"
    connectionModeSnapmaker = "Snapmaker Cloud (MQTT)"
    connectionModeCycleTitle = "Switch connection mode"
    autoLanCfSnapmakerNote = "Applies only to LAN and Cloudflare; explicit Snapmaker Cloud mode is never overridden automatically."
    snapmakerCloudTitle = "Snapmaker Cloud (U1)"
    snapmakerCloudDesc = "Remote control for Snapmaker U1 via Snapmaker Cloud and AWS IoT MQTT (alternative to LAN and Cloudflare)."
    snapmakerSignedIn = "Signed in"
    snapmakerSignedOut = "Signed out"
    snapmakerRegionLabel = "Region"
    snapmakerRegionGlobal = "Global (id.snapmaker.com)"
    snapmakerRegionCn = "China (api.snapmaker.cn)"
    snapmakerAuthPassword = "Email + password"
    snapmakerAuthCode = "Email code (OTP / Google)"
    snapmakerAuthToken = "Web token"
    snapmakerEmailLabel = "Email"
    snapmakerPasswordLabel = "Password"
    snapmakerCodeLabel = "Verification code"
    snapmakerSendCode = "Send code"
    snapmakerCodeSent = "Verification code sent to email"
    snapmakerCodeHint = "For Google-linked or passwordless accounts, request a verification code by email."
    snapmakerTokenHint = "Open Snapmaker login in your browser, sign in (including Google), and paste the token or full URL."
    snapmakerOpenWebLogin = "Open Snapmaker login ↗"
    snapmakerWebTokenLabel = "Web token / URL"
    snapmakerLoginBtn = "Sign in"
    snapmakerLogoutBtn = "Sign out"
    snapmakerRefreshDevices = "Refresh printers"
    snapmakerDevicesTitle = "Account printers"
    snapmakerNoDevices = "No printers found in this account."
    snapmakerBindBtn = "Bind to profile & switch"
    snapmakerBoundToast = "Profile switched to Snapmaker Cloud"
    snapmakerSnLabel = "Snapmaker SN"
    snapmakerDeviceIdLabel = "Device ID"
    snapmakerDeviceNameLabel = "Device name"
    snapmakerNoCamHint = "Snapmaker Cloud streams encrypted snapshots over MQTT (requires active printer connection)."
    camSettingsTitle = "Camera Settings"
    camStreamSettingsTitle = "Stream & Cloudflare"
    camV4l2Title = "Hardware Camera Controls (V4L2)"
    mjpegFpsLabel = "MJPEG Framerate (FPS)"
    mjpegFpsAuto = "Auto"
    cfCamModeLabel = "Cloudflare Camera Mode"
    cfCamModeMjpeg = "MJPEG Stream"
    cfCamModeSnapshot = "Snapshots"
    camControlsLoading = "Loading camera controls..."
    camControlsEmpty = "Hardware camera controls (V4L2 /webcam/control) are not available on this firmware."
    camControlsReset = "Reset defaults"
    camControlsDriver = "Driver"
    camControlsDefault = "Default"
    camSnapmakerModeLabel = "Snapmaker Cloud (MQTT snapshots)"
    snapmakerLogsUnavailableHint = "klippy.log and moonraker.log require a LAN or Cloudflare connection."
    snapmakerOverrideUnavailableHint = "Editing ACE slot overrides (MultiACE HTTP) requires a LAN or Cloudflare connection."
    profileEndpointRequiredExtended = "Enter LAN IP/Host, Remote URL, or Snapmaker SN."
    profileCfUrlRequired = "Enter Remote URL for Cloudflare mode."
    profileSnapmakerSnRequired = "Enter Snapmaker SN for Snapmaker Cloud mode (or bind a printer in Snapmaker Cloud below)."
}

private val StringsDE = AppStrings.build {
    thisMonthLabel = "Dieser Monat"; powerLimitWattsLabel = "Leistungslimit-Warnung (W, 0 = aus)"; powerLimitNotifTitle = "Hoher Verbrauch!"; powerLimitNotifText = "Limit überschritten"; autoOffDoneText = "Drucker abgekühlt und inaktiv, Strom abgeschaltet."
    sortSizeDesc = "Größte"; sortSizeAsc = "Kleinste"; sortDateDesc = "Neueste"
    filterAll = "Alle"; filterDownloaded = "Auf Handy"
    selectAll = "Alle wählen"; deselectAll = "Auswahl aufheben"
    moveAction = "Verschieben"; moveRenameTitle = "Verschieben / umbenennen"; moveMultipleTitle = "Dateien verschieben"
    newPathLabel = "Neuer Pfad / Name"; targetFolderLabel = "Zielordner (z. B. archiv)"
    deletedCountPrefix = "Gelöscht"; movedCountPrefix = "Verschoben"; filesCountLabel = "Anzahl Dateien"
    shellyMqttCalcLabel = "Shelly / MQTT Berechnung"
    quickActionsTitle = "Schnellaktionen"; pidTuningTitle = "PID-Tuning"
    motorsOffAction = "Motoren AUS"; bedLabel = "Heizbett"
    pidSaveHint = "Nach Abschluss der PID-Kalibrierung SAVE_CONFIG nicht vergessen."
    autoSwitchLanCfTitle = "Auto LAN / CF"
    autoSwitchLanCfDesc = "Wechselt automatisch je nach lokaler IP-Erreichbarkeit"
    uploadToPrinterTitle = "Hochladen auf"
    uploadOnly = "Hochladen"
    cannotReadFile = "Datei kann nicht gelesen werden"
    uploadedPrefix = "Hochgeladen"
    tabTimelapse = "Timelapse"
    tabHistory = "Verlauf"
    timelapseSaved = "Timelapse gespeichert"
    historyPrintsLabel = "Drucke"
    printHistoryTitle = "Druckverlauf"
    energyEstimateLabel = "~Schätz."
    downloadingTimelapse = "Lade Timelapse..."
    downloadingForSave = "Lade zum Speichern..."
    playAction = "Abspielen"
    energyPriceTitle = "Strompreis"
    pricePerKwhLabel = "Preis pro 1 kWh"
    avgWattsEstimateLabel = "Geschätzte Durchschnittsleistung (W)"
    currencyLabel = "Währung"
    snapshotIntervalLabel = "CF-Snapshot-Intervall"
    remoteUrlHint = "Cloudflare-URL (z. B. https://u1.domain.de)"
    useRemoteLabel = "Cloudflare verwenden (Remote)"
    remoteTokenHint = "CF-Token (optional)"
    shellyRemoteUrlHint = "Shelly Cloudflare-URL (optional)"
    snapshotLoading = "Lade Snapshot..."
    snapshotOk = "CF Snapshot (OK)"
    snapshotError = "CF Snapshot Fehler"
    emptyResponse = "Leere Antwort"
    invalidJpeg = "Ungültiges JPEG"
    otherTempsTitle = "Weitere Temperaturen"; lightsTitle = "Lichter"; fansTitle = "Lüfter"
    filamentLabel = "Filament"; motionLimitsTitle = "Bewegungslimits & PA"
    maxVelocityLabel = "Max. Tempo"; maxAccelLabel = "Max. Beschl."
    minCruiseRatioLabel = "Min. Cruise Ratio"; accelToDecelLabel = "Accel to Decel"
    scvLabel = "Ecken-Tempo (SCV)"; pressureAdvanceLabel = "Pressure Advance"
    paSmoothTimeLabel = "PA Smooth Time"; fwRetractionTitle = "Firmware-Retraction"
    retractLengthLabel = "Einzugslänge"; retractSpeedLabel = "Einzugstempo"
    unretractExtraLabel = "Extra-Länge"; unretractSpeedLabel = "Rückzugstempo"
    fleetTitle = "Druckerübersicht"; fleetButton = "Flotte"
    backupSectionTitle = "Einstellungs-Backup (JSON)"; exportJson = "Export"; importJson = "Import"
    backupExportSuccess = "Backup gespeichert"; backupImportSuccess = "Backup wiederhergestellt"
    tabConsole = "Konsole"; consoleTitle = "G-Code Konsole"; clearConsole = "Leeren"
    noMacrosFound = "Keine Makros gefunden"
    autoPowerOffTitle = "Auto-AUS nach Druck"; autoPowerOffDesc = "Schaltet unter 50 °C ab"
    layerLabel = "Schicht"; etaLabel = "Verbleibend"; etaFinishAt = "fertig um"; zOffsetLabel = "Z-Offset"; speedLabel = "Tempo"; flowLabel = "Fluss"
    appSectionTitle = "App & Sprache"
    bgServiceTitle = "Hintergrunddienst"; bgServiceDesc = "Hält Verbindung aktiv und überwacht Drucke"; stopAction = "Stoppen"
    notifPrintComplete = "Druck beendet"
    notifPrintPaused = "Druck pausiert"
    notifPrintError = "Druckfehler"
    notifProgressSuffix = "fertig"
    notifUnknownFile = "Unbekannte Datei"
    addPrinter = "Hinzufügen"; newPrinter = "Neuer Drucker"; printerName = "Druckername"
    optionalSuffix = "optional"; powerLabel = "Strom"; powerSectionTitle = "Strom & Verbrauch"
    powerNone = "Keins"; powerShelly = "Shelly"; powerMqtt = "MQTT"
    shellyIpHint = "Shelly-IP (z. B. 192.168.1.50)"; mqttPrefixHint = "MQTT-Präfix (z. B. shellyplus1pm-xxx)"
    mqttBrokerTitle = "MQTT-Broker"; mqttBrokerIp = "Broker-IP"; mqttPort = "Port"
    mqttUser = "Benutzer"; mqttPass = "Passwort"; saveMqtt = "MQTT speichern"
    totalEnergyLabel = "Gesamt"; turnOffAction = "Ausschalten"
    printingPowerWarningTitle = "Drucker druckt gerade!"
    printingPowerWarningText = "Stromversorgung wirklich sofort trennen?"
    tabFiles = "Dateien"; tabSlicer = "Slicer"; uploadGcode = "G-Code laden"; uploadConfig = "Config laden"
    uploadAndPrint = "Laden & Drucken"; searchFile = "Datei suchen"; startPrintTitle = "Druck starten?"
    printAction = "Drucken"; deleteFileTitle = "Datei löschen?"
    deleteFileConfirm = "Diese Datei dauerhaft löschen?"; deleteAction = "Löschen"
    saveAndRestart = "Speichern & Neustart"; saved = "Gespeichert"; uploading = "Hochladen"; errorPrefix = "Fehler"
    tabPrinter = "Drucker"; tabControl = "Steuerung"; tabHeads = "Köpfe"; tabFw = "FW"; tabSettings = "Setup"
    online = "Online"; offline = "Offline"; cameraInactive = "Kamera inaktiv"; stop = "Stopp"; connectCamera = "Kamera verbinden"
    tempChart = "Temperaturverlauf"; printHeadsHint = "Druckköpfe (Tipp = Temp.)"; cooldownAll = "Abkühlen"; select = "Wählen"
    bedHint = "Heizbett (Tipp = Temp.)"; printLabel = "Druck"; currentObject = "Aktuelles Objekt"
    pause = "Pause"; resume = "Weiter"; cancel = "Abbruch"; excludeBtn = "Objekt ausschließen (Exclude)"
    targetTemp = "Zieltemperatur (°C)"; set = "Setzen"; back = "Zurück"; close = "Schließen"; save = "Speichern"
    axisMovement = "Achsenbewegung"; homed = "Homed"; none = "keine"; gcodeAndMacros = "G-Code & Makros"
    gcodeCommand = "G-Code Befehl"; send = "Senden"; filterMacros = "Makros filtern"
    headsAndFilaments = "Köpfe & Filamente"; active = "Aktiv"; detachHead = "Kopf ablegen"
    takeHead = "Nehmen"; loadFilament = "Laden"; unloadFilament = "Entladen"
    material = "Material"; color = "Farbe"; loadTempLabel = "Lade-/Entladetemperatur"
    excludeTitle = "Bettkarte – Ausschließen"
    excludeNoObjects = "Keine Objekte gemeldet.\nStelle sicher, dass 'Label objects' im Slicer aktiv ist."
    statusActive = "Aktiv"; statusPrinting = "Druckt"; statusSelected = "Gewählt"; statusExcluded = "Ausgeschl."
    frontLabel = "VORNE"; tapPartHint = "Tippe auf ein Teil auf der Karte oder Liste:"
    confirmExcludeTitle = "Ausschließen bestätigen"
    confirmExcludeMsg = "Dieses Objekt dauerhaft vom aktuellen Druck ausschließen? Nicht rückgängig machbar."
    excludeAction = "Ausschließen"
    fwSettings = "FW-Einstellungen"; remoteScreen = "Remote Screen"; refresh = "Neu laden"
    connectionSettings = "Verbindung"; status = "Status"; printerIp = "Snapmaker U1 IP-Adresse"
    moonrakerPort = "Moonraker Port (Standard 7125)"; webrtcUrl = "WebRTC Kamera-URL"
    saveAndConnect = "Speichern & verbinden"; saveAndReconnect = "Speichern & neu verbinden"
    printerSystem = "Druckersystem"; restartKlipper = "Klipper Neustart"; fwRestart = "FW Neustart"
    rebootPrinter = "Drucker neustarten"; languageLabel = "App-Sprache"
    dashboardLayoutTitle = "Drucker-Dashboard-Layout"
    dashboardLayoutDesc = "Karten neu anordnen oder unerwünschte ausblenden."
    resetDefault = "Standard"
    cardCamera = "Kamera"
    cardPrintStatus = "Druckfortschritt"
    cardHeadsBed = "Druckköpfe & Bett"
    cardPower = "Strom & Auto-OFF"
    cardTempChart = "Temperaturverlauf"
    cardTuning = "Live-Tuning & Statistik"
    cardSensors = "Weitere Sensoren"
    cardQuickActions = "Schnellaktionen"
    cardConsole = "G-Code-Konsole"
    jsonTemplateBtn = "JSON-Vorlage"
    loadLangJsonBtn = "Sprache laden (.json)"
    exportLangTemplateDialogTitle = "Sprachvorlage exportieren (JSON)"
    importLangJsonDialogTitle = "Sprachdatei importieren (.json)"
    exportBackupDialogTitle = "JSON-Backup exportieren"
    importBackupDialogTitle = "JSON-Backup importieren"
    trayOpenApp = "KlipperControl öffnen"
    trayExitApp = "Beenden"
    androidAutoFullTitle = "Android Auto: Voll-App"
    androidAutoFullDesc = "KlipperControl zeigt die vollständige App-Oberfläche auf dem Autodisplay an (erfordert Unbekannte Quellen in AA und Installation via KingInstaller / adb -i com.android.vending)."
    crashReportTitle = "Letzter App-Absturz"
    crashCopyAndClear = "Kopieren & Löschen"
    crashClear = "Löschen"
    widgetRefreshing = "Aktualisiere..."
    widgetNoIp = "IP nicht konfiguriert"
    widgetNoSnapshot = "kein Snapshot"
    widgetError = "Fehler"
    statePrinting = "Druckt"
    statePaused = "Pausiert"
    stateComplete = "Fertig"
    stateError = "Fehler"
    stateCancelled = "Abgebrochen"
    stateReady = "Bereit"
    bgServiceChannelName = "Klipper-Hintergrunddienst"
    bgPreparing = "Vorbereitung..."
    notifChannelName = "Druckstatus"
    notifChannelDesc = "Benachrichtigungen bei Druckende, Pause oder Fehlern"
    pluginsTitle = "Plugins (.json)"
    pluginsDesc = "Deklarative JSON-Plugins fügen dem Dashboard Karten mit Moonraker-Telemetrie und G-Code-Tasten hinzu."
    installPluginBtn = "Plugin laden (.json)"
    samplePluginBtn = "Beispiel-Plugin (.json)"
    noPluginsInstalled = "Noch keine Plugins geladen."
    pluginSaved = "Plugin gespeichert"
    pluginDeleted = "Plugin gelöscht"
    pluginLoadError = "Plugin-Fehler"
    slicerModeQuick = "Schnell-Slice"
    slicerModeFull = "Voll-Orca"
    slicerHeadsCountFmt = "%d Köpfe"
    slicerSyncBtn = "Sync"
    slicerSyncAceBtn = "Sync ACE"
    slicerSyncHeadsBtn = "Sync Köpfe"
    slicerSyncAceHeadsBtn = "ACE + Köpfe"
    slicerSyncHeadsOnlyBtn = "Nur Köpfe"
    slicerSyncDesc = "Mit Klipper synchronisieren"
    slicerGcodeReadError = "G-Code-Lesefehler"
    slicerQuickStartupTitle = "Orca Slicer (Schnellmodus)"
    slicerFullStartupTitle = "Orca Slicer"
    slicerPrepareTab = "Vorbereiten"
    slicerPreviewTab = "Vorschau"
    slicerAddModel = "Modell hinzufügen"
    slicerArrange = "Anordnen"
    slicerAutoOrient = "Auto-Ausrichtung"
    slicerClearPlate = "Leeren"
    slicerCenterView = "Zentrieren"
    slicerDropModelHint = "3D-Modell laden (STL / 3MF / OBJ / STEP)"
    slicerChooseModelBtn = "Modell wählen"
    slicerLayerProgressFmt = "Schicht %1\$d/%2\$d"
    slicerFirstSetupTitle = "Ersteinrichtung des Slicers"
    slicerFirstSetupDesc = "Orca Slicer ist bereit. Erstelle ein Profil aus deinem verbundenen Klipper-Drucker oder öffne den klassischen Assistenten."
    slicerCreateFromKlipper = "Aus Klipper erstellen"
    slicerOpenWizard = "Orca-Assistent"
    slicerResultTitle = "Slice-Ergebnis"
    slicerErrorTitle = "Slicing-Fehler"
    slicerPrinterTitle = "Drucker"
    slicerSyncHostBtn = "Host sync"
    slicerBedBtn = "Druckbett"
    slicerSelectPrinter = "Drucker wählen…"
    slicerNozzleFmt = "Düse %s mm"
    slicerEditBtn = "Bearbeiten"
    slicerCreatePrinterFromKlipper = "Drucker aus Klipper erstellen"
    slicerFilamentsTitleFmt = "Filamente (%d)"
    slicerSlotEmptyFmt = "#%d leer"
    slicerFilamentSlotFmt = "Filament %d"
    slicerQuickSettingsTitle = "Schnelle Druckeinstellungen"
    slicerAllSettingsBtn = "Alle Einstellungen"
    slicerProcessProfileHint = "Prozessprofil…"
    slicerLayerHeight = "Schichthöhe"
    slicerInfillDensity = "Füllung (Infill)"
    slicerWallLoops = "Wandlinien"
    slicerSupports = "Stützen"
    slicerEnabledLabel = "Ein"
    slicerDisabledLabel = "Aus"
    slicerSupportType = "Stützentyp"
    slicerBrim = "Brim"
    slicerSlicingProgress = "Slicing…"
    slicerCancelBtn = "Abbrechen"
    slicerPreviewBtn = "Vorschau"
    slicerResliceBtn = "Neu slicen"
    slicerSliceBtn = "Slicen"
    slicerUploadBtn = "Hochladen"
    slicerPrintBtn = "Drucken"
    slicerSliceAndPrintBtn = "Slicen & Drucken"
    slicerExportGcodeBtn = "G-Code exportieren"
    slicerPrintTimeLabel = "Druckzeit"
    slicerFilamentLabel = "Filament"
    slicerPrintOnTargetFmt = "Drucken (%s)"
    slicerUploadToTargetFmt = "Hochladen (%s)"
    slicerUploadGcodeToKlipper = "G-Code zu Klipper hochladen"
    slicerPrintOnKlipper = "Auf Klipper drucken"
    slicerDeviceNoHost = "Kein Druck-Host in Orca konfiguriert."
    slicerSyncToOrcaBtn = "Zu Orca sync"
    slicerSyncPrinterFmt = "%s sync"
    slicerOpenWebUiBtn = "WebUI öffnen"
    slicerFillFromKlipperControl = "Aus KlipperControl füllen"
    slicerCustomFromKlipper = "Benutzerdefiniert aus Klipper"
    slicerKlipperBedNozzleFmt = "Klipper (%1\$s): %2\$d×%3\$d×%4\$d mm, Düse %5\$s mm"
    slicerEngineInitializing = "Orca Slicer wird noch initialisiert…"
    slicerUnpackingResources = "Ressourcen werden entpackt…"
    slicerLoadingProfiles = "Drucker- & Filamentprofile werden geladen…"
    slicerLoadingModel = "Laden…"
    slicerPrinterNotConnected = "Klipper-Drucker ist nicht verbunden"
    slicerExportingGcode = "G-Code wird exportiert…"
    slicerExportEmptyError = "G-Code-Export fehlgeschlagen (leere Datei)"
    slicerUploadingAndPrinting = "Wird hochgeladen und Druck auf Klipper gestartet…"
    slicerUploadingToKlipper = "Wird zu Klipper hochgeladen…"
    slicerSentAndStartedFmt = "Gesendet & Druck gestartet: %s"
    slicerUploadedFmt = "Auf Drucker hochgeladen: %s"
    slicerUploadErrorFmt = "Upload-Fehler: %s"
    slicerExportError = "Exportfehler"
    slicerSyncErrorFmt = "Synchronisationsfehler: %s"
    slicerUnknownError = "unbekannter Fehler"
    slicerSyncedWithFmt = "Synchronisiert mit %s"
    slicerNoHostConfigured = "Drucker-Host nicht konfiguriert"
    slicerHostCannotSave = "Host kann für aktives Profil nicht gespeichert werden"
    slicerHostSavedFmt = "Host %s gespeichert"
    slicerHostSyncFailedFmt = "Host-Synchronisation fehlgeschlagen: %s"
    slicerNoAceOrFilaments = "Keine ACE-Slots oder Filamente in Klipper erkannt"
    slicerAceActiveSyncedFmt = "Aktiver ACE-Slot synchronisiert (%s)"
    slicerAceSlotsSyncedFmt = "%d ACE-Slots synchronisiert"
    slicerExtrudersSyncedFmt = "%d Extruder synchronisiert"
    slicerInvalidBedSize = "Ungültige Druckbettabmessungen von Klipper"
    slicerBedSizeAppliedFmt = "Druckbettgröße %s mm übernommen"
    slicerBedSizeFailedFmt = "Druckbettgröße konnte nicht aktualisiert werden: %s"
    multiacePreflightTitle = "multiACE Preflight"
    multiacePreflightDesc = "G-Code-Slots vor dem Druck über die multiACE-API abgleichen und umschreiben (head/multi)"
    multiaceSelectLabel = "Slot-Auswahl"
    multiaceSelectAuto = "Auto"
    multiaceSelectOnMismatch = "Bei Abweichung"
    multiaceSelectManual = "Manuell"
    multiaceToleranceLabel = "Farbtoleranz"
    multiaceToleranceExact = "Exakt"
    multiaceToleranceNear = "Ähnlich (ΔE ≤ 25)"
    multiaceToleranceMaterial = "Nur Material"
    preflightChecking = "multiACE Preflight wird geprüft…"
    preflightProcessing = "multiACE G-Code wird vorbereitet…"
    preflightApplyAndPrint = "Übernehmen & Drucken"
    preflightRequired = "Erforderlich"
    preflightSlot = "Slot"
    preflightLoaded = "Geladen"
    preflightNoMatch = "Kein Treffer"
    preflightPlanLoadout = "Ausstattung"
    preflightPlanOptimize = "Optimieren"
    preflightPlanLayer = "Schichten"
    preflightPlanColor = "Farben"
    connectionModeLabel = "Verbindungsmodus"
    connectionModeLan = "LAN (lokales Netzwerk)"
    connectionModeCf = "Cloudflare / Remote-URL"
    connectionModeSnapmaker = "Snapmaker Cloud (MQTT)"
    connectionModeCycleTitle = "Verbindungsmodus wechseln"
    autoLanCfSnapmakerNote = "Gilt nur für LAN und Cloudflare; Snapmaker Cloud wird nicht automatisch überschrieben."
    snapmakerCloudTitle = "Snapmaker Cloud (U1)"
    snapmakerCloudDesc = "Fernsteuerung für Snapmaker U1 über Snapmaker Cloud und AWS IoT MQTT."
    snapmakerSignedIn = "Angemeldet"
    snapmakerSignedOut = "Abgemeldet"
    snapmakerRegionLabel = "Region"
    snapmakerRegionGlobal = "Global (id.snapmaker.com)"
    snapmakerRegionCn = "China (api.snapmaker.cn)"
    snapmakerAuthPassword = "E-Mail + Passwort"
    snapmakerAuthCode = "E-Mail-Code (OTP / Google)"
    snapmakerAuthToken = "Web-Token"
    snapmakerEmailLabel = "E-Mail"
    snapmakerPasswordLabel = "Passwort"
    snapmakerCodeLabel = "Bestätigungscode"
    snapmakerSendCode = "Code senden"
    snapmakerCodeSent = "Bestätigungscode per E-Mail gesendet"
    snapmakerCodeHint = "Für Google- oder passwortlose Konten einen Code per E-Mail anfordern."
    snapmakerTokenHint = "Snapmaker-Login im Browser öffnen, anmelden und Token oder URL einfügen."
    snapmakerOpenWebLogin = "Snapmaker-Login öffnen ↗"
    snapmakerWebTokenLabel = "Web-Token / URL"
    snapmakerLoginBtn = "Anmelden"
    snapmakerLogoutBtn = "Abmelden"
    snapmakerRefreshDevices = "Drucker aktualisieren"
    snapmakerDevicesTitle = "Konto-Drucker"
    snapmakerNoDevices = "Keine Drucker im Konto gefunden."
    snapmakerBindBtn = "Mit Profil verknüpfen & wechseln"
    snapmakerBoundToast = "Profil auf Snapmaker Cloud umgestellt"
    snapmakerSnLabel = "Snapmaker SN"
    snapmakerDeviceIdLabel = "Device ID"
    snapmakerDeviceNameLabel = "Gerätename"
    snapmakerNoCamHint = "Snapmaker Cloud überträgt verschlüsselte Snapshots über MQTT (erfordert aktive Druckerverbindung)."
    camSettingsTitle = "Kamera-Einstellungen"
    camStreamSettingsTitle = "Stream & Cloudflare"
    camV4l2Title = "Hardware-Kamerasteuerung (V4L2)"
    mjpegFpsLabel = "MJPEG-Bildrate (FPS)"
    mjpegFpsAuto = "Auto"
    cfCamModeLabel = "Kameramodus über Cloudflare"
    cfCamModeMjpeg = "MJPEG-Stream"
    cfCamModeSnapshot = "Snapshots"
    camControlsLoading = "Kamerasteuerung wird geladen..."
    camControlsEmpty = "Hardware-Kamerasteuerung (V4L2 /webcam/control) wird von dieser Firmware nicht unterstützt."
    camControlsReset = "Standard wiederherstellen"
    camControlsDriver = "Treiber"
    camControlsDefault = "Standard"
    camSnapmakerModeLabel = "Snapmaker Cloud (MQTT-Snapshots)"
    snapmakerLogsUnavailableHint = "klippy.log und moonraker.log erfordern eine LAN- oder Cloudflare-Verbindung."
    snapmakerOverrideUnavailableHint = "ACE-Slot-Overrides (MultiACE HTTP) erfordern eine LAN- oder Cloudflare-Verbindung."
    profileEndpointRequiredExtended = "LAN IP/Host, Remote-URL oder Snapmaker SN eingeben."
    profileCfUrlRequired = "Für Cloudflare-Modus Remote-URL eingeben."
    profileSnapmakerSnRequired = "Für Snapmaker Cloud-Modus Snapmaker SN eingeben."
}

private val StringsPL = AppStrings.build {
    thisMonthLabel = "Ten miesiąc"; powerLimitWattsLabel = "Limit mocy dla alertu (W, 0 = wył.)"; powerLimitNotifTitle = "Wysoki pobór mocy!"; powerLimitNotifText = "Przekroczono limit"; autoOffDoneText = "Drukarka ostygła i była bezczynna, zasilanie wyłączone."
    sortSizeDesc = "Największe"; sortSizeAsc = "Najmniejsze"; sortDateDesc = "Najnowsze"
    filterAll = "Wszystkie"; filterDownloaded = "W telefonie"
    selectAll = "Zaznacz wszystko"; deselectAll = "Odznacz"
    moveAction = "Przenieś"; moveRenameTitle = "Przenieś / zmień nazwę"; moveMultipleTitle = "Przenieś pliki"
    newPathLabel = "Nowa ścieżka / nazwa"; targetFolderLabel = "Folder docelowy (np. archiwum)"
    deletedCountPrefix = "Usunięto"; movedCountPrefix = "Przeniesiono"; filesCountLabel = "Liczba plików"
    shellyMqttCalcLabel = "Obliczenia Shelly / MQTT"
    quickActionsTitle = "Szybkie akcje"; pidTuningTitle = "Strojenie PID"
    motorsOffAction = "Silniki OFF"; bedLabel = "Stół"
    pidSaveHint = "Po zakończeniu kalibracji PID pamiętaj kliknąć SAVE_CONFIG."
    autoSwitchLanCfTitle = "Auto LAN / CF"
    autoSwitchLanCfDesc = "Automatycznie przełącza wg dostępności lokalnego IP"
    uploadToPrinterTitle = "Wgraj do"
    uploadOnly = "Wgraj"
    cannotReadFile = "Nie można odczytać pliku"
    uploadedPrefix = "Wgrano"
    tabTimelapse = "Timelapse"
    tabHistory = "Historia"
    timelapseSaved = "Timelapse zapisany"
    historyPrintsLabel = "Wydruków"
    printHistoryTitle = "Historia wydruków"
    energyEstimateLabel = "~Szac."
    downloadingTimelapse = "Pobieranie timelapse..."
    downloadingForSave = "Pobieranie do zapisu..."
    playAction = "Odtwórz"
    energyPriceTitle = "Cena prądu"
    pricePerKwhLabel = "Cena za 1 kWh"
    avgWattsEstimateLabel = "Szacowana średnia moc (W)"
    currencyLabel = "Waluta"
    snapshotIntervalLabel = "Interwał CF snapshot"
    remoteUrlHint = "URL Cloudflare (np. https://u1.domena.pl)"
    useRemoteLabel = "Użyj Cloudflare (Zdalnie)"
    remoteTokenHint = "Token CF (opcjonalnie)"
    shellyRemoteUrlHint = "Shelly Cloudflare URL (opcjonalnie)"
    snapshotLoading = "Ładowanie podglądu..."
    snapshotOk = "CF Snapshot (OK)"
    snapshotError = "Błąd CF Snapshot"
    emptyResponse = "Pusta odpowiedź"
    invalidJpeg = "Nieprawidłowy JPEG"
    otherTempsTitle = "Inne temperatury"; lightsTitle = "Światła"; fansTitle = "Wentylatory"
    filamentLabel = "Filament"; motionLimitsTitle = "Limity ruchu i PA"
    maxVelocityLabel = "Maks. prędkość"; maxAccelLabel = "Maks. przysp."
    minCruiseRatioLabel = "Min. cruise ratio"; accelToDecelLabel = "Accel to Decel"
    scvLabel = "Prędkość narożników (SCV)"; pressureAdvanceLabel = "Pressure Advance"
    paSmoothTimeLabel = "PA Smooth Time"; fwRetractionTitle = "Retrakcja FW"
    retractLengthLabel = "Długość retrakcji"; retractSpeedLabel = "Prędkość retrakcji"
    unretractExtraLabel = "Dodatkowy powrót"; unretractSpeedLabel = "Prędkość powrotu"
    fleetTitle = "Przegląd drukarek"; fleetButton = "Flota"
    backupSectionTitle = "Kopia ustawień (JSON)"; exportJson = "Eksportuj"; importJson = "Importuj"
    backupExportSuccess = "Kopia zapisana"; backupImportSuccess = "Kopia przywrócona"
    tabConsole = "Konsola"; consoleTitle = "Konsola G-code"; clearConsole = "Wyczyść"
    noMacrosFound = "Nie znaleziono makr"
    autoPowerOffTitle = "Auto-OFF po druku"; autoPowerOffDesc = "Wyłącza gniazdko poniżej 50 °C"
    layerLabel = "Warstwa"; etaLabel = "Pozostało"; etaFinishAt = "koniec o"; zOffsetLabel = "Z-offset"; speedLabel = "Prędkość"; flowLabel = "Przepływ"
    appSectionTitle = "Aplikacja i język"
    bgServiceTitle = "Usługa w tle"; bgServiceDesc = "Utrzymuje połączenie i monitoruje wydruk"; stopAction = "Zatrzymaj"
    notifPrintComplete = "Wydruk zakończony"
    notifPrintPaused = "Wydruk wstrzymany"
    notifPrintError = "Błąd wydruku"
    notifProgressSuffix = "ukończono"
    notifUnknownFile = "Nieznany plik"
    addPrinter = "Dodaj"; newPrinter = "Nowa drukarka"; printerName = "Nazwa drukarki"
    optionalSuffix = "opcjonalnie"; powerLabel = "Zasilanie"; powerSectionTitle = "Zasilanie i zużycie"
    powerNone = "Brak"; powerShelly = "Shelly"; powerMqtt = "MQTT"
    shellyIpHint = "IP Shelly (np. 192.168.1.50)"; mqttPrefixHint = "Prefiks MQTT (np. shellyplus1pm-xxx)"
    mqttBrokerTitle = "Broker MQTT"; mqttBrokerIp = "IP brokera"; mqttPort = "Port"
    mqttUser = "Użytkownik"; mqttPass = "Hasło"; saveMqtt = "Zapisz MQTT"
    totalEnergyLabel = "Łącznie"; turnOffAction = "Wyłącz"
    printingPowerWarningTitle = "Drukarka właśnie drukuje!"
    printingPowerWarningText = "Na pewno odciąć zasilanie?"
    tabFiles = "Pliki"; tabSlicer = "Slicer"; uploadGcode = "Wgraj G-code"; uploadConfig = "Wgraj config"
    uploadAndPrint = "Wgraj i drukuj"; searchFile = "Szukaj pliku"; startPrintTitle = "Rozpocząć druk?"
    printAction = "Drukuj"; deleteFileTitle = "Usunąć plik?"
    deleteFileConfirm = "Czy na pewno trwale usunąć ten plik?"; deleteAction = "Usuń"
    saveAndRestart = "Zapisz i restart"; saved = "Zapisano"; uploading = "Wysyłanie"; errorPrefix = "Błąd"
    tabPrinter = "Drukarka"; tabControl = "Sterowanie"; tabHeads = "Głowice"; tabFw = "FW"; tabSettings = "Ustawienia"
    online = "Online"; offline = "Offline"; cameraInactive = "Kamera nieaktywna"; stop = "Stop"; connectCamera = "Połącz kamerę"
    tempChart = "Wykres temperatur"; printHeadsHint = "Głowice (klik = temp.)"; cooldownAll = "Wyłącz grzanie"; select = "Wybierz"
    bedHint = "Stół (klik = temp.)"; printLabel = "Druk"; currentObject = "Bieżący obiekt"
    pause = "Pauza"; resume = "Wznów"; cancel = "Anuluj"; excludeBtn = "Wyklucz obiekt (Exclude)"
    targetTemp = "Temperatura docelowa (°C)"; set = "Ustaw"; back = "Wstecz"; close = "Zamknij"; save = "Zapisz"
    axisMovement = "Ruch osi"; homed = "Homed"; none = "brak"; gcodeAndMacros = "G-code i Makra"
    gcodeCommand = "Komenda G-code"; send = "Wyślij"; filterMacros = "Filtruj makra"
    headsAndFilaments = "Głowice i Filamenty"; active = "Aktywna"; detachHead = "Odłóż głowicę"
    takeHead = "Weź"; loadFilament = "Załaduj"; unloadFilament = "Rozładuj"
    material = "Materiał"; color = "Kolor"; loadTempLabel = "Temp. ładowania/rozładowania"
    excludeTitle = "Mapa stołu – Wyklucz"
    excludeNoObjects = "Brak obiektów.\nUpewnij się, że w slicerze włączono 'Label objects'."
    statusActive = "Aktywny"; statusPrinting = "Drukuje"; statusSelected = "Wybrany"; statusExcluded = "Wykluczony"
    frontLabel = "PRZÓD"; tapPartHint = "Kliknij element na mapie lub liście poniżej:"
    confirmExcludeTitle = "Potwierdź wykluczenie"
    confirmExcludeMsg = "Czy na pewno trwale wykluczyć ten obiekt z bieżącego wydruku?"
    excludeAction = "Wyklucz"
    fwSettings = "Ustawienia FW"; remoteScreen = "Remote Screen"; refresh = "Odśwież"
    connectionSettings = "Połączenie"; status = "Status"; printerIp = "Adres IP Snapmaker U1"
    moonrakerPort = "Port Moonraker (domyślnie 7125)"; webrtcUrl = "URL kamery WebRTC"
    saveAndConnect = "Zapisz i połącz"; saveAndReconnect = "Zapisz i połącz ponownie"
    printerSystem = "System drukarki"; restartKlipper = "Restart Klipper"; fwRestart = "Restart FW"
    rebootPrinter = "Restart drukarki"; languageLabel = "Język aplikacji"
    dashboardLayoutTitle = "Układ ekranu Drukarka"
    dashboardLayoutDesc = "Zmień kolejność kart lub ukryj niepotrzebne."
    resetDefault = "Domyślne"
    cardCamera = "Kamera"
    cardPrintStatus = "Postęp druku"
    cardHeadsBed = "Głowice i stół"
    cardPower = "Zasilanie i Auto-OFF"
    cardTempChart = "Wykres temperatur"
    cardTuning = "Live Tuning i statystyki"
    cardSensors = "Dodatkowe czujniki"
    cardQuickActions = "Szybkie akcje"
    cardConsole = "Konsola G-code"
    jsonTemplateBtn = "Szablon JSON"
    loadLangJsonBtn = "Wczytaj język (.json)"
    exportLangTemplateDialogTitle = "Eksportuj szablon języka (JSON)"
    importLangJsonDialogTitle = "Importuj plik języka (.json)"
    exportBackupDialogTitle = "Eksportuj kopię JSON"
    importBackupDialogTitle = "Importuj kopię JSON"
    trayOpenApp = "Otwórz KlipperControl"
    trayExitApp = "Zakończ"
    androidAutoFullTitle = "Android Auto: Pełna aplikacja"
    androidAutoFullDesc = "KlipperControl wyświetla pełny interfejs aplikacji na ekranie auta (wymaga Nieznanych źródeł w AA i instalacji przez KingInstaller / adb -i com.android.vending)."
    crashReportTitle = "Ostatnia awaria aplikacji"
    crashCopyAndClear = "Kopiuj i wyczyść"
    crashClear = "Wyczyść"
    widgetRefreshing = "Odświeżanie..."
    widgetNoIp = "Brak skonfigurowanego IP"
    widgetNoSnapshot = "brak zdjęcia"
    widgetError = "błąd"
    statePrinting = "Drukuje"
    statePaused = "Wstrzymano"
    stateComplete = "Ukończono"
    stateError = "Błąd"
    stateCancelled = "Anulowano"
    stateReady = "Gotowy"
    bgServiceChannelName = "Usługa Klipper w tle"
    bgPreparing = "Przygotowanie..."
    notifChannelName = "Status druku"
    notifChannelDesc = "Powiadomienia o ukończeniu, pauzie lub błędach"
    pluginsTitle = "Wtyczki (.json)"
    pluginsDesc = "Deklaratywne wtyczki JSON dodają do panelu karty z telemetrią Moonraker i przyciskami G-code."
    installPluginBtn = "Wczytaj wtyczkę (.json)"
    samplePluginBtn = "Przykładowa wtyczka (.json)"
    noPluginsInstalled = "Nie wczytano jeszcze żadnych wtyczek."
    pluginSaved = "Wtyczka zapisana"
    pluginDeleted = "Wtyczka usunięta"
    pluginLoadError = "Błąd wtyczki"
    slicerModeQuick = "Szybki slice"
    slicerModeFull = "Pełna Orca"
    slicerHeadsCountFmt = "%d głowice"
    slicerSyncBtn = "Sync"
    slicerSyncAceBtn = "Sync ACE"
    slicerSyncHeadsBtn = "Sync Głowice"
    slicerSyncAceHeadsBtn = "ACE + Głowice"
    slicerSyncHeadsOnlyBtn = "Tylko głowice"
    slicerSyncDesc = "Synchronizuj z Klipperem"
    slicerGcodeReadError = "Błąd odczytu G-code"
    slicerQuickStartupTitle = "Orca Slicer (Tryb szybki)"
    slicerFullStartupTitle = "Orca Slicer"
    slicerPrepareTab = "Przygotuj"
    slicerPreviewTab = "Podgląd"
    slicerAddModel = "Dodaj model"
    slicerArrange = "Rozmieść"
    slicerAutoOrient = "Auto-orientacja"
    slicerClearPlate = "Wyczyść"
    slicerCenterView = "Wyśrodkuj"
    slicerDropModelHint = "Wczytaj model 3D (STL / 3MF / OBJ / STEP)"
    slicerChooseModelBtn = "Wybierz model"
    slicerLayerProgressFmt = "Warstwa %1\$d/%2\$d"
    slicerFirstSetupTitle = "Pierwsza konfiguracja slicera"
    slicerFirstSetupDesc = "Orca Slicer jest gotowy. Utwórz profil z podłączonej drukarki Klipper lub otwórz klasycznego kreatora."
    slicerCreateFromKlipper = "Utwórz z Klippera"
    slicerOpenWizard = "Kreator Orca"
    slicerResultTitle = "Wynik cięcia"
    slicerErrorTitle = "Błąd cięcia"
    slicerPrinterTitle = "Drukarka"
    slicerSyncHostBtn = "Sync adres"
    slicerBedBtn = "Stół"
    slicerSelectPrinter = "Wybierz drukarkę…"
    slicerNozzleFmt = "Dysza %s mm"
    slicerEditBtn = "Edytuj"
    slicerCreatePrinterFromKlipper = "Utwórz drukarkę z Klippera"
    slicerFilamentsTitleFmt = "Filamenty (%d)"
    slicerSlotEmptyFmt = "#%d pusty"
    slicerFilamentSlotFmt = "Filament %d"
    slicerQuickSettingsTitle = "Szybkie ustawienia druku"
    slicerAllSettingsBtn = "Wszystkie ustawienia"
    slicerProcessProfileHint = "Profil procesu…"
    slicerLayerHeight = "Wysokość warstwy"
    slicerInfillDensity = "Wypełnienie"
    slicerWallLoops = "Liczba ścian"
    slicerSupports = "Podpory"
    slicerEnabledLabel = "Włączone"
    slicerDisabledLabel = "Wyłączone"
    slicerSupportType = "Typ podpór"
    slicerBrim = "Brim"
    slicerSlicingProgress = "Cięcie…"
    slicerCancelBtn = "Anuluj"
    slicerPreviewBtn = "Podgląd"
    slicerResliceBtn = "Tnij ponownie"
    slicerSliceBtn = "Tnij"
    slicerUploadBtn = "Wgraj"
    slicerPrintBtn = "Drukuj"
    slicerSliceAndPrintBtn = "Tnij i drukuj"
    slicerExportGcodeBtn = "Eksportuj G-code"
    slicerPrintTimeLabel = "Czas druku"
    slicerFilamentLabel = "Filament"
    slicerPrintOnTargetFmt = "Drukuj (%s)"
    slicerUploadToTargetFmt = "Wgraj (%s)"
    slicerUploadGcodeToKlipper = "Wgraj G-code do Klippera"
    slicerPrintOnKlipper = "Drukuj na Klipperze"
    slicerDeviceNoHost = "Brak skonfigurowanego hosta w Orca."
    slicerSyncToOrcaBtn = "Sync do Orca"
    slicerSyncPrinterFmt = "Synchronizuj %s"
    slicerOpenWebUiBtn = "Otwórz WebUI"
    slicerFillFromKlipperControl = "Wypełnij z KlipperControl"
    slicerCustomFromKlipper = "Własna z Klippera"
    slicerKlipperBedNozzleFmt = "Klipper (%1\$s): %2\$d×%3\$d×%4\$d mm, dysza %5\$s mm"
    slicerEngineInitializing = "Orca Slicer nadal się uruchamia…"
    slicerUnpackingResources = "Rozpakowywanie zasobów…"
    slicerLoadingProfiles = "Ładowanie profili drukarek i filamentów…"
    slicerLoadingModel = "Wczytywanie…"
    slicerPrinterNotConnected = "Drukarka Klipper nie jest połączona"
    slicerExportingGcode = "Eksportowanie G-code…"
    slicerExportEmptyError = "Eksport G-code nie powiódł się (pusty plik)"
    slicerUploadingAndPrinting = "Wgrywanie i uruchamianie druku w Klipperze…"
    slicerUploadingToKlipper = "Wgrywanie do Klippera…"
    slicerSentAndStartedFmt = "Wysłano i uruchomiono druk: %s"
    slicerUploadedFmt = "Wgrano do drukarki: %s"
    slicerUploadErrorFmt = "Błąd wysyłania: %s"
    slicerExportError = "Błąd eksportu"
    slicerSyncErrorFmt = "Błąd synchronizacji: %s"
    slicerUnknownError = "nieznany błąd"
    slicerSyncedWithFmt = "Zsynchronizowano z %s"
    slicerNoHostConfigured = "Adres hosta drukarki nie jest ustawiony"
    slicerHostCannotSave = "Nie można zapisać hosta dla aktywnego profilu"
    slicerHostSavedFmt = "Zapisano host %s"
    slicerHostSyncFailedFmt = "Synchronizacja hosta nie powiodła się: %s"
    slicerNoAceOrFilaments = "Nie wykryto gniazd ACE ani filamentów w Klipperze"
    slicerAceActiveSyncedFmt = "Zsynchronizowano aktywny slot ACE (%s)"
    slicerAceSlotsSyncedFmt = "Zsynchronizowano %d gniazd ACE"
    slicerExtrudersSyncedFmt = "Zsynchronizowano %d ekstruder(ów)"
    slicerInvalidBedSize = "Nieprawidłowe wymiary stołu z Klippera"
    slicerBedSizeAppliedFmt = "Zastosowano rozmiar stołu %s mm"
    slicerBedSizeFailedFmt = "Aktualizacja rozmiaru stołu nie powiodła się: %s"
    multiacePreflightTitle = "multiACE Preflight"
    multiacePreflightDesc = "Dopasuj i przepisz sloty G-code przez API multiACE przed drukiem (head/multi)"
    multiaceSelectLabel = "Wybór slotów"
    multiaceSelectAuto = "Auto"
    multiaceSelectOnMismatch = "Przy niezgodności"
    multiaceSelectManual = "Ręcznie"
    multiaceToleranceLabel = "Tolerancja kolorów"
    multiaceToleranceExact = "Dokładna"
    multiaceToleranceNear = "Zbliżona (ΔE ≤ 25)"
    multiaceToleranceMaterial = "Tylko materiał"
    preflightChecking = "Sprawdzanie preflight multiACE…"
    preflightProcessing = "Przygotowanie G-code multiACE…"
    preflightApplyAndPrint = "Zastosuj i drukuj"
    preflightRequired = "Wymagane"
    preflightSlot = "Slot"
    preflightLoaded = "Załadowano"
    preflightNoMatch = "Brak dopasowania"
    preflightPlanLoadout = "Układ"
    preflightPlanOptimize = "Optymalizuj"
    preflightPlanLayer = "Warstwy"
    preflightPlanColor = "Kolory"
    connectionModeLabel = "Tryb połączenia"
    connectionModeLan = "LAN (sieć lokalna)"
    connectionModeCf = "Cloudflare / Remote URL"
    connectionModeSnapmaker = "Snapmaker Cloud (MQTT)"
    connectionModeCycleTitle = "Przełącz tryb połączenia"
    autoLanCfSnapmakerNote = "Dotyczy tylko LAN i Cloudflare; tryb Snapmaker Cloud nie jest automatycznie zmieniany."
    snapmakerCloudTitle = "Snapmaker Cloud (U1)"
    snapmakerCloudDesc = "Zdalne sterowanie drukarką Snapmaker U1 przez Snapmaker Cloud i AWS IoT MQTT."
    snapmakerSignedIn = "Zalogowano"
    snapmakerSignedOut = "Wylogowano"
    snapmakerRegionLabel = "Region"
    snapmakerRegionGlobal = "Global (id.snapmaker.com)"
    snapmakerRegionCn = "China (api.snapmaker.cn)"
    snapmakerAuthPassword = "E-mail + hasło"
    snapmakerAuthCode = "Kod e-mail (OTP / Google)"
    snapmakerAuthToken = "Token WWW"
    snapmakerEmailLabel = "E-mail"
    snapmakerPasswordLabel = "Hasło"
    snapmakerCodeLabel = "Kod weryfikacyjny"
    snapmakerSendCode = "Wyślij kod"
    snapmakerCodeSent = "Kod weryfikacyjny wysłano na e-mail"
    snapmakerCodeHint = "Dla kont Google lub bez hasła wyślij kod weryfikacyjny na e-mail."
    snapmakerTokenHint = "Otwórz logowanie Snapmaker w przeglądarce, zaloguj się i wklej token lub pełny URL."
    snapmakerOpenWebLogin = "Otwórz logowanie Snapmaker ↗"
    snapmakerWebTokenLabel = "Token WWW / URL"
    snapmakerLoginBtn = "Zaloguj"
    snapmakerLogoutBtn = "Wyloguj"
    snapmakerRefreshDevices = "Odśwież drukarki"
    snapmakerDevicesTitle = "Drukarki na koncie"
    snapmakerNoDevices = "Nie znaleziono drukarek na koncie."
    snapmakerBindBtn = "Przypisz do profilu i przełącz"
    snapmakerBoundToast = "Przełączono profil na Snapmaker Cloud"
    snapmakerSnLabel = "Snapmaker SN"
    snapmakerDeviceIdLabel = "Device ID"
    snapmakerDeviceNameLabel = "Nazwa urządzenia"
    snapmakerNoCamHint = "Snapmaker Cloud przesyła szyfrowane zrzuty przez MQTT (wymaga aktywnego połączenia z drukarką)."
    camSettingsTitle = "Ustawienia kamery"
    camStreamSettingsTitle = "Strumień & Cloudflare"
    camV4l2Title = "Sprzętowa kontrola kamery (V4L2)"
    mjpegFpsLabel = "Klatki MJPEG (FPS)"
    mjpegFpsAuto = "Auto"
    cfCamModeLabel = "Tryb kamery przez Cloudflare"
    cfCamModeMjpeg = "Strumień MJPEG"
    cfCamModeSnapshot = "Zrzuty (Snapshot)"
    camControlsLoading = "Ładowanie ustawień kamery..."
    camControlsEmpty = "Sprzętowa kontrola kamery (V4L2 /webcam/control) nie jest dostępna w tym firmware."
    camControlsReset = "Przywróć domyślne"
    camControlsDriver = "Sterownik"
    camControlsDefault = "Domyślnie"
    camSnapmakerModeLabel = "Snapmaker Cloud (zrzuty MQTT)"
    snapmakerLogsUnavailableHint = "Logi klippy.log i moonraker.log wymagają połączenia LAN lub Cloudflare."
    snapmakerOverrideUnavailableHint = "Edycja nadpisań slotów ACE (MultiACE HTTP) wymaga połączenia LAN lub Cloudflare."
    profileEndpointRequiredExtended = "Podaj LAN IP/Host, Remote URL lub Snapmaker SN."
    profileCfUrlRequired = "Dla trybu Cloudflare podaj Remote URL."
    profileSnapmakerSnRequired = "Dla trybu Snapmaker Cloud podaj Snapmaker SN."
}

private val StringsES = AppStrings.build {
    thisMonthLabel = "Este mes"; powerLimitWattsLabel = "Límite de alerta de potencia (W, 0 = desact.)"; powerLimitNotifTitle = "¡Alto consumo!"; powerLimitNotifText = "Límite superado"; autoOffDoneText = "Impresora enfriada e inactiva, energía desconectada."
    sortSizeDesc = "Más grandes"; sortSizeAsc = "Más pequeños"; sortDateDesc = "Más recientes"
    filterAll = "Todo"; filterDownloaded = "En el teléfono"
    selectAll = "Seleccionar todo"; deselectAll = "Deseleccionar"
    moveAction = "Mover"; moveRenameTitle = "Mover / renombrar"; moveMultipleTitle = "Mover archivos"
    newPathLabel = "Nueva ruta / nombre"; targetFolderLabel = "Carpeta destino (ej. archivo)"
    deletedCountPrefix = "Eliminados"; movedCountPrefix = "Movidos"; filesCountLabel = "Cantidad de archivos"
    shellyMqttCalcLabel = "Cálculo Shelly / MQTT"
    quickActionsTitle = "Acciones rápidas"; pidTuningTitle = "Ajuste PID"
    motorsOffAction = "Motores OFF"; bedLabel = "Cama"
    pidSaveHint = "Al finalizar la calibración PID, recuerda pulsar SAVE_CONFIG."
    autoSwitchLanCfTitle = "Auto LAN / CF"
    autoSwitchLanCfDesc = "Cambia automáticamente según disponibilidad de IP local"
    uploadToPrinterTitle = "Subir a"
    uploadOnly = "Subir"
    cannotReadFile = "No se puede leer el archivo"
    uploadedPrefix = "Subido"
    tabTimelapse = "Timelapse"
    tabHistory = "Historial"
    timelapseSaved = "Timelapse guardado"
    historyPrintsLabel = "Impresiones"
    printHistoryTitle = "Historial de impresiones"
    energyEstimateLabel = "~Est."
    downloadingTimelapse = "Descargando timelapse..."
    downloadingForSave = "Descargando para guardar..."
    playAction = "Reproducir"
    energyPriceTitle = "Precio de electricidad"
    pricePerKwhLabel = "Precio por 1 kWh"
    avgWattsEstimateLabel = "Potencia media estimada (W)"
    currencyLabel = "Moneda"
    snapshotIntervalLabel = "Intervalo de captura CF"
    remoteUrlHint = "URL de Cloudflare (ej. https://u1.dominio.com)"
    useRemoteLabel = "Usar Cloudflare (Remoto)"
    remoteTokenHint = "Token CF (opcional)"
    shellyRemoteUrlHint = "URL Cloudflare de Shelly (opcional)"
    snapshotLoading = "Cargando captura..."
    snapshotOk = "CF Snapshot (OK)"
    snapshotError = "Error de CF Snapshot"
    emptyResponse = "Respuesta vacía"
    invalidJpeg = "JPEG no válido"
    otherTempsTitle = "Otras temperaturas"; lightsTitle = "Luces"; fansTitle = "Ventiladores"
    filamentLabel = "Filamento"; motionLimitsTitle = "Límites y PA"
    maxVelocityLabel = "Vel. máx."; maxAccelLabel = "Acel. máx."
    minCruiseRatioLabel = "Ratio crucero"; accelToDecelLabel = "Accel to Decel"
    scvLabel = "Vel. esquinas (SCV)"; pressureAdvanceLabel = "Pressure Advance"
    paSmoothTimeLabel = "PA Smooth Time"; fwRetractionTitle = "Retracción FW"
    retractLengthLabel = "Long. retracción"; retractSpeedLabel = "Vel. retracción"
    unretractExtraLabel = "Extra retorno"; unretractSpeedLabel = "Vel. retorno"
    fleetTitle = "Flota de impresoras"; fleetButton = "Flota"
    backupSectionTitle = "Copia de ajustes (JSON)"; exportJson = "Exportar"; importJson = "Importar"
    backupExportSuccess = "Copia guardada"; backupImportSuccess = "Copia restaurada"
    tabConsole = "Consola"; consoleTitle = "Consola G-code"; clearConsole = "Limpiar"
    noMacrosFound = "No se encontraron macros"
    autoPowerOffTitle = "Auto-OFF al terminar"; autoPowerOffDesc = "Apaga el enchufe al bajar de 50 °C"
    layerLabel = "Capa"; etaLabel = "Restante"; etaFinishAt = "fin a las"; zOffsetLabel = "Z-offset"; speedLabel = "Velocidad"; flowLabel = "Flujo"
    appSectionTitle = "Aplicación e idioma"
    bgServiceTitle = "Servicio en segundo plano"; bgServiceDesc = "Mantiene la conexión y vigila la impresión"; stopAction = "Detener"
    notifPrintComplete = "Impresión finalizada"
    notifPrintPaused = "Impresión en pausa"
    notifPrintError = "Error de impresión"
    notifProgressSuffix = "completado"
    notifUnknownFile = "Archivo desconocido"
    addPrinter = "Añadir"; newPrinter = "Nueva impresora"; printerName = "Nombre de impresora"
    optionalSuffix = "opcional"; powerLabel = "Energía"; powerSectionTitle = "Energía y consumo"
    powerNone = "Ninguno"; powerShelly = "Shelly"; powerMqtt = "MQTT"
    shellyIpHint = "IP de Shelly (ej. 192.168.1.50)"; mqttPrefixHint = "Prefijo MQTT (ej. shellyplus1pm-xxx)"
    mqttBrokerTitle = "Broker MQTT"; mqttBrokerIp = "IP del broker"; mqttPort = "Puerto"
    mqttUser = "Usuario"; mqttPass = "Contraseña"; saveMqtt = "Guardar MQTT"
    totalEnergyLabel = "Total"; turnOffAction = "Apagar"
    printingPowerWarningTitle = "¡La impresora está imprimiendo!"
    printingPowerWarningText = "¿Seguro que quieres cortar la energía ahora?"
    tabFiles = "Archivos"; tabSlicer = "Slicer"; uploadGcode = "Subir G-code"; uploadConfig = "Subir config"
    uploadAndPrint = "Subir e imprimir"; searchFile = "Buscar archivo"; startPrintTitle = "¿Iniciar impresión?"
    printAction = "Imprimir"; deleteFileTitle = "¿Eliminar archivo?"
    deleteFileConfirm = "¿Eliminar permanentemente este archivo?"; deleteAction = "Eliminar"
    saveAndRestart = "Guardar y reiniciar"; saved = "Guardado"; uploading = "Subiendo"; errorPrefix = "Error"
    tabPrinter = "Impresora"; tabControl = "Control"; tabHeads = "Cabezales"; tabFw = "FW"; tabSettings = "Ajustes"
    online = "En línea"; offline = "Desconectado"; cameraInactive = "Cámara inactiva"; stop = "Parar"; connectCamera = "Conectar cámara"
    tempChart = "Gráfico de temperatura"; printHeadsHint = "Cabezales (tocar = temp.)"; cooldownAll = "Enfriar"; select = "Elegir"
    bedHint = "Cama (tocar = temp.)"; printLabel = "Impresión"; currentObject = "Objeto actual"
    pause = "Pausa"; resume = "Reanudar"; cancel = "Cancelar"; excludeBtn = "Excluir objeto fallido"
    targetTemp = "Temperatura objetivo (°C)"; set = "Aplicar"; back = "Atrás"; close = "Cerrar"; save = "Guardar"
    axisMovement = "Movimiento de ejes"; homed = "Homed"; none = "ninguno"; gcodeAndMacros = "G-code y Macros"
    gcodeCommand = "Comando G-code"; send = "Enviar"; filterMacros = "Filtrar macros"
    headsAndFilaments = "Cabezales y Filamentos"; active = "Activo"; detachHead = "Soltar cabezal"
    takeHead = "Tomar"; loadFilament = "Cargar"; unloadFilament = "Descargar"
    material = "Material"; color = "Color"; loadTempLabel = "Temp. de carga/descarga"
    excludeTitle = "Mapa de cama – Excluir"
    excludeNoObjects = "No hay objetos.\nAsegúrate de activar 'Label objects' en el laminador."
    statusActive = "Activo"; statusPrinting = "Imprimiendo"; statusSelected = "Elegido"; statusExcluded = "Excluido"
    frontLabel = "FRENTE"; tapPartHint = "Toca una pieza en el mapa o la lista:"
    confirmExcludeTitle = "Confirmar exclusión"
    confirmExcludeMsg = "¿Excluir permanentemente este objeto de la impresión actual?"
    excludeAction = "Excluir"
    fwSettings = "Ajustes FW"; remoteScreen = "Pantalla Remota"; refresh = "Recargar"
    connectionSettings = "Conexión"; status = "Estado"; printerIp = "IP de Snapmaker U1"
    moonrakerPort = "Puerto Moonraker (7125)"; webrtcUrl = "URL cámara WebRTC"
    saveAndConnect = "Guardar y conectar"; saveAndReconnect = "Guardar y reconectar"
    printerSystem = "Sistema"; restartKlipper = "Reiniciar Klipper"; fwRestart = "Reiniciar FW"
    rebootPrinter = "Reiniciar impresora"; languageLabel = "Idioma"
    dashboardLayoutTitle = "Diseño de pantalla Impresora"
    dashboardLayoutDesc = "Reordena las tarjetas u oculta las que no necesites."
    resetDefault = "Restablecer"
    cardCamera = "Cámara"
    cardPrintStatus = "Progreso de impresión"
    cardHeadsBed = "Cabezales y cama"
    cardPower = "Energía y Auto-OFF"
    cardTempChart = "Gráfico de temperaturas"
    cardTuning = "Ajuste en vivo y estadísticas"
    cardSensors = "Sensores adicionales"
    cardQuickActions = "Acciones rápidas"
    cardConsole = "Consola G-code"
    jsonTemplateBtn = "Plantilla JSON"
    loadLangJsonBtn = "Cargar idioma (.json)"
    exportLangTemplateDialogTitle = "Exportar plantilla de idioma (JSON)"
    importLangJsonDialogTitle = "Importar archivo de idioma (.json)"
    exportBackupDialogTitle = "Exportar respaldo JSON"
    importBackupDialogTitle = "Importar respaldo JSON"
    trayOpenApp = "Abrir KlipperControl"
    trayExitApp = "Salir"
    androidAutoFullTitle = "Android Auto: App completa"
    androidAutoFullDesc = "KlipperControl muestra la interfaz completa de la app en la pantalla del coche (requiere Fuentes desconocidas en AA e instalación vía KingInstaller / adb -i com.android.vending)."
    crashReportTitle = "Último cierre de la app"
    crashCopyAndClear = "Copiar y borrar"
    crashClear = "Borrar"
    widgetRefreshing = "Actualizando..."
    widgetNoIp = "IP no configurada"
    widgetNoSnapshot = "sin captura"
    widgetError = "error"
    statePrinting = "Imprimiendo"
    statePaused = "En pausa"
    stateComplete = "Completado"
    stateError = "Error"
    stateCancelled = "Cancelado"
    stateReady = "Listo"
    bgServiceChannelName = "Servicio en segundo plano Klipper"
    bgPreparing = "Preparando..."
    notifChannelName = "Estado de impresión"
    notifChannelDesc = "Alertas al completar, pausar o fallar"
    pluginsTitle = "Plugins (.json)"
    pluginsDesc = "Los plugins JSON declarativos añaden tarjetas al panel con telemetría de Moonraker y botones G-code."
    installPluginBtn = "Cargar plugin (.json)"
    samplePluginBtn = "Plugin de ejemplo (.json)"
    noPluginsInstalled = "Aún no hay plugins cargados."
    pluginSaved = "Plugin guardado"
    pluginDeleted = "Plugin eliminado"
    pluginLoadError = "Error del plugin"
    slicerModeQuick = "Corte rápido"
    slicerModeFull = "Orca completo"
    slicerHeadsCountFmt = "%d cabezales"
    slicerSyncBtn = "Sync"
    slicerSyncAceBtn = "Sync ACE"
    slicerSyncHeadsBtn = "Sync Cabezales"
    slicerSyncAceHeadsBtn = "ACE + Cabezales"
    slicerSyncHeadsOnlyBtn = "Solo cabezales"
    slicerSyncDesc = "Sincronizar con Klipper"
    slicerGcodeReadError = "Error al leer G-code"
    slicerQuickStartupTitle = "Orca Slicer (Modo rápido)"
    slicerFullStartupTitle = "Orca Slicer"
    slicerPrepareTab = "Preparar"
    slicerPreviewTab = "Vista previa"
    slicerAddModel = "Añadir modelo"
    slicerArrange = "Organizar"
    slicerAutoOrient = "Auto-orientar"
    slicerClearPlate = "Limpiar"
    slicerCenterView = "Centrar"
    slicerDropModelHint = "Cargar un modelo 3D (STL / 3MF / OBJ / STEP)"
    slicerChooseModelBtn = "Elegir modelo"
    slicerLayerProgressFmt = "Capa %1\$d/%2\$d"
    slicerFirstSetupTitle = "Configuración inicial del Slicer"
    slicerFirstSetupDesc = "Orca Slicer está listo. Crea un perfil desde tu impresora Klipper conectada o abre el asistente clásico."
    slicerCreateFromKlipper = "Crear desde Klipper"
    slicerOpenWizard = "Asistente Orca"
    slicerResultTitle = "Resultado del corte"
    slicerErrorTitle = "Error de corte"
    slicerPrinterTitle = "Impresora"
    slicerSyncHostBtn = "Sync host"
    slicerBedBtn = "Cama"
    slicerSelectPrinter = "Elegir impresora…"
    slicerNozzleFmt = "Boquilla %s mm"
    slicerEditBtn = "Editar"
    slicerCreatePrinterFromKlipper = "Crear impresora desde Klipper"
    slicerFilamentsTitleFmt = "Filamentos (%d)"
    slicerSlotEmptyFmt = "#%d vacío"
    slicerFilamentSlotFmt = "Filamento %d"
    slicerQuickSettingsTitle = "Ajustes rápidos de impresión"
    slicerAllSettingsBtn = "Todos los ajustes"
    slicerProcessProfileHint = "Perfil de proceso…"
    slicerLayerHeight = "Altura de capa"
    slicerInfillDensity = "Relleno"
    slicerWallLoops = "Perímetros"
    slicerSupports = "Soportes"
    slicerEnabledLabel = "Activado"
    slicerDisabledLabel = "Desactivado"
    slicerSupportType = "Tipo de soporte"
    slicerBrim = "Borde (Brim)"
    slicerSlicingProgress = "Cortando…"
    slicerCancelBtn = "Cancelar"
    slicerPreviewBtn = "Vista previa"
    slicerResliceBtn = "Recortar"
    slicerSliceBtn = "Cortar"
    slicerUploadBtn = "Subir"
    slicerPrintBtn = "Imprimir"
    slicerSliceAndPrintBtn = "Cortar e Imprimir"
    slicerExportGcodeBtn = "Exportar G-code"
    slicerPrintTimeLabel = "Tiempo"
    slicerFilamentLabel = "Filamento"
    slicerPrintOnTargetFmt = "Imprimir (%s)"
    slicerUploadToTargetFmt = "Subir (%s)"
    slicerUploadGcodeToKlipper = "Subir G-code a Klipper"
    slicerPrintOnKlipper = "Imprimir en Klipper"
    slicerDeviceNoHost = "No hay host configurado en Orca."
    slicerSyncToOrcaBtn = "Sync a Orca"
    slicerSyncPrinterFmt = "Sincronizar %s"
    slicerOpenWebUiBtn = "Abrir WebUI"
    slicerFillFromKlipperControl = "Rellenar desde KlipperControl"
    slicerCustomFromKlipper = "Personalizada desde Klipper"
    slicerKlipperBedNozzleFmt = "Klipper (%1\$s): %2\$d×%3\$d×%4\$d mm, boquilla %5\$s mm"
    slicerEngineInitializing = "Orca Slicer aún se está iniciando…"
    slicerUnpackingResources = "Desempaquetando recursos…"
    slicerLoadingProfiles = "Cargando perfiles de impresora y filamento…"
    slicerLoadingModel = "Cargando…"
    slicerPrinterNotConnected = "La impresora Klipper no está conectada"
    slicerExportingGcode = "Exportando G-code…"
    slicerExportEmptyError = "Error al exportar G-code (archivo vacío)"
    slicerUploadingAndPrinting = "Subiendo e iniciando impresión en Klipper…"
    slicerUploadingToKlipper = "Subiendo a Klipper…"
    slicerSentAndStartedFmt = "Enviado e impresión iniciada: %s"
    slicerUploadedFmt = "Subido a la impresora: %s"
    slicerUploadErrorFmt = "Error de subida: %s"
    slicerExportError = "Error de exportación"
    slicerSyncErrorFmt = "Error de sincronización: %s"
    slicerUnknownError = "error desconocido"
    slicerSyncedWithFmt = "Sincronizado con %s"
    slicerNoHostConfigured = "El host de la impresora no está configurado"
    slicerHostCannotSave = "No se puede guardar el host para el perfil activo"
    slicerHostSavedFmt = "Host %s guardado"
    slicerHostSyncFailedFmt = "Falló la sincronización del host: %s"
    slicerNoAceOrFilaments = "No se detectaron ranuras ACE ni filamentos en Klipper"
    slicerAceActiveSyncedFmt = "Ranura ACE activa sincronizada (%s)"
    slicerAceSlotsSyncedFmt = "%d ranuras ACE sincronizadas"
    slicerExtrudersSyncedFmt = "%d extrusor(es) sincronizados"
    slicerInvalidBedSize = "Dimensiones de cama inválidas desde Klipper"
    slicerBedSizeAppliedFmt = "Tamaño de cama %s mm aplicado"
    slicerBedSizeFailedFmt = "Error al actualizar el tamaño de cama: %s"
    multiacePreflightTitle = "multiACE Preflight"
    multiacePreflightDesc = "Emparejar y reescribir ranuras G-code vía API multiACE antes de imprimir (head/multi)"
    multiaceSelectLabel = "Selección de ranuras"
    multiaceSelectAuto = "Auto"
    multiaceSelectOnMismatch = "Al haber discrepancia"
    multiaceSelectManual = "Manual"
    multiaceToleranceLabel = "Tolerancia de color"
    multiaceToleranceExact = "Exacta"
    multiaceToleranceNear = "Cercana (ΔE ≤ 25)"
    multiaceToleranceMaterial = "Solo material"
    preflightChecking = "Comprobando preflight multiACE…"
    preflightProcessing = "Preparando G-code multiACE…"
    preflightApplyAndPrint = "Aplicar e imprimir"
    preflightRequired = "Requerido"
    preflightSlot = "Ranura"
    preflightLoaded = "Cargado"
    preflightNoMatch = "Sin coincidencia"
    preflightPlanLoadout = "Carga"
    preflightPlanOptimize = "Optimizar"
    preflightPlanLayer = "Capas"
    preflightPlanColor = "Color"
    connectionModeLabel = "Modo de conexión"
    connectionModeLan = "LAN (red local)"
    connectionModeCf = "Cloudflare / URL remota"
    connectionModeSnapmaker = "Snapmaker Cloud (MQTT)"
    connectionModeCycleTitle = "Cambiar modo de conexión"
    autoLanCfSnapmakerNote = "Solo aplica a LAN y Cloudflare; Snapmaker Cloud no se sobrescribe automáticamente."
    snapmakerCloudTitle = "Snapmaker Cloud (U1)"
    snapmakerCloudDesc = "Control remoto de Snapmaker U1 mediante Snapmaker Cloud y AWS IoT MQTT."
    snapmakerSignedIn = "Conectado"
    snapmakerSignedOut = "Desconectado"
    snapmakerRegionLabel = "Región"
    snapmakerRegionGlobal = "Global (id.snapmaker.com)"
    snapmakerRegionCn = "China (api.snapmaker.cn)"
    snapmakerAuthPassword = "Correo + contraseña"
    snapmakerAuthCode = "Código por correo (OTP / Google)"
    snapmakerAuthToken = "Token web"
    snapmakerEmailLabel = "Correo"
    snapmakerPasswordLabel = "Contraseña"
    snapmakerCodeLabel = "Código de verificación"
    snapmakerSendCode = "Enviar código"
    snapmakerCodeSent = "Código enviado al correo"
    snapmakerCodeHint = "Para cuentas con Google o sin contraseña, solicita un código por correo."
    snapmakerTokenHint = "Abre el inicio de sesión de Snapmaker en el navegador y pega el token o la URL."
    snapmakerOpenWebLogin = "Abrir login Snapmaker ↗"
    snapmakerWebTokenLabel = "Token web / URL"
    snapmakerLoginBtn = "Iniciar sesión"
    snapmakerLogoutBtn = "Cerrar sesión"
    snapmakerRefreshDevices = "Actualizar impresoras"
    snapmakerDevicesTitle = "Impresoras de la cuenta"
    snapmakerNoDevices = "No se encontraron impresoras en esta cuenta."
    snapmakerBindBtn = "Vincular al perfil y cambiar"
    snapmakerBoundToast = "Perfil cambiado a Snapmaker Cloud"
    snapmakerSnLabel = "Snapmaker SN"
    snapmakerDeviceIdLabel = "Device ID"
    snapmakerDeviceNameLabel = "Nombre del dispositivo"
    snapmakerNoCamHint = "Snapmaker Cloud transmite capturas cifradas vía MQTT (requiere conexión activa con la impresora)."
    camSettingsTitle = "Ajustes de cámara"
    camStreamSettingsTitle = "Stream & Cloudflare"
    camV4l2Title = "Controles de hardware de cámara (V4L2)"
    mjpegFpsLabel = "Frecuencia MJPEG (FPS)"
    mjpegFpsAuto = "Auto"
    cfCamModeLabel = "Modo de cámara en Cloudflare"
    cfCamModeMjpeg = "Stream MJPEG"
    cfCamModeSnapshot = "Capturas"
    camControlsLoading = "Cargando controles de cámara..."
    camControlsEmpty = "Los controles de hardware (V4L2 /webcam/control) no están disponibles en este firmware."
    camControlsReset = "Restablecer valores"
    camControlsDriver = "Controlador"
    camControlsDefault = "Por defecto"
    camSnapmakerModeLabel = "Snapmaker Cloud (capturas MQTT)"
    snapmakerLogsUnavailableHint = "Los registros klippy.log y moonraker.log requieren conexión LAN o Cloudflare."
    snapmakerOverrideUnavailableHint = "Editar overrides de ranuras ACE (MultiACE HTTP) requiere conexión LAN o Cloudflare."
    profileEndpointRequiredExtended = "Introduce IP/Host LAN, URL remota o Snapmaker SN."
    profileCfUrlRequired = "Introduce URL remota para modo Cloudflare."
    profileSnapmakerSnRequired = "Introduce Snapmaker SN para modo Snapmaker Cloud."
}

private val StringsFR = AppStrings.build {
    thisMonthLabel = "Ce mois-ci"; powerLimitWattsLabel = "Limite d'alerte puissance (W, 0 = désact.)"; powerLimitNotifTitle = "Forte consommation !"; powerLimitNotifText = "Limite dépassée"; autoOffDoneText = "Imprimante refroidie et inactive, alimentation coupée."
    sortSizeDesc = "Plus grands"; sortSizeAsc = "Plus petits"; sortDateDesc = "Plus récents"
    filterAll = "Tous"; filterDownloaded = "Sur téléphone"
    selectAll = "Tout sélectionner"; deselectAll = "Désélectionner"
    moveAction = "Déplacer"; moveRenameTitle = "Déplacer / renommer"; moveMultipleTitle = "Déplacer les fichiers"
    newPathLabel = "Nouveau chemin / nom"; targetFolderLabel = "Dossier cible (ex. archive)"
    deletedCountPrefix = "Supprimés"; movedCountPrefix = "Déplacés"; filesCountLabel = "Nombre de fichiers"
    shellyMqttCalcLabel = "Calcul Shelly / MQTT"
    quickActionsTitle = "Actions rapides"; pidTuningTitle = "Réglage PID"
    motorsOffAction = "Moteurs OFF"; bedLabel = "Plateau"
    pidSaveHint = "Une fois le calibrage PID terminé, n'oubliez pas d'appuyer sur SAVE_CONFIG."
    autoSwitchLanCfTitle = "Auto LAN / CF"
    autoSwitchLanCfDesc = "Bascule automatiquement selon la disponibilité de l'IP locale"
    uploadToPrinterTitle = "Envoyer vers"
    uploadOnly = "Envoyer"
    cannotReadFile = "Impossible de lire le fichier"
    uploadedPrefix = "Envoyé"
    tabTimelapse = "Timelapse"
    tabHistory = "Historique"
    timelapseSaved = "Timelapse enregistré"
    historyPrintsLabel = "Impressions"
    printHistoryTitle = "Historique d'impression"
    energyEstimateLabel = "~Est."
    downloadingTimelapse = "Téléchargement du timelapse..."
    downloadingForSave = "Téléchargement pour sauvegarde..."
    playAction = "Lire"
    energyPriceTitle = "Prix de l'électricité"
    pricePerKwhLabel = "Prix pour 1 kWh"
    avgWattsEstimateLabel = "Puissance moyenne estimée (W)"
    currencyLabel = "Devise"
    snapshotIntervalLabel = "Intervalle d'aperçu CF"
    remoteUrlHint = "URL Cloudflare (ex. https://u1.domaine.fr)"
    useRemoteLabel = "Utiliser Cloudflare (Distant)"
    remoteTokenHint = "Jeton CF (optionnel)"
    shellyRemoteUrlHint = "URL Cloudflare Shelly (optionnel)"
    snapshotLoading = "Chargement de l'aperçu..."
    snapshotOk = "CF Snapshot (OK)"
    snapshotError = "Erreur CF Snapshot"
    emptyResponse = "Réponse vide"
    invalidJpeg = "JPEG invalide"
    otherTempsTitle = "Autres températures"; lightsTitle = "Lumières"; fansTitle = "Ventilateurs"
    filamentLabel = "Filament"; motionLimitsTitle = "Limites & PA"
    maxVelocityLabel = "Vit. max"; maxAccelLabel = "Accél. max"
    minCruiseRatioLabel = "Ratio croisière"; accelToDecelLabel = "Accel to Decel"
    scvLabel = "Vit. angles (SCV)"; pressureAdvanceLabel = "Pressure Advance"
    paSmoothTimeLabel = "PA Smooth Time"; fwRetractionTitle = "Rétraction FW"
    retractLengthLabel = "Long. rétraction"; retractSpeedLabel = "Vit. rétraction"
    unretractExtraLabel = "Extra reprise"; unretractSpeedLabel = "Vit. reprise"
    fleetTitle = "Flotte d'imprimantes"; fleetButton = "Flotte"
    backupSectionTitle = "Sauvegarde (JSON)"; exportJson = "Exporter"; importJson = "Importer"
    backupExportSuccess = "Sauvegarde enregistrée"; backupImportSuccess = "Sauvegarde restaurée"
    tabConsole = "Console"; consoleTitle = "Console G-code"; clearConsole = "Effacer"
    noMacrosFound = "Aucune macro trouvée"
    autoPowerOffTitle = "Auto-OFF après impression"; autoPowerOffDesc = "Coupe la prise sous 50 °C"
    layerLabel = "Couche"; etaLabel = "Restant"; etaFinishAt = "fin à"; zOffsetLabel = "Z-offset"; speedLabel = "Vitesse"; flowLabel = "Débit"
    appSectionTitle = "Application & langue"
    bgServiceTitle = "Service en arrière-plan"; bgServiceDesc = "Maintient la connexion et suit l'impression"; stopAction = "Arrêter"
    notifPrintComplete = "Impression terminée"
    notifPrintPaused = "Impression en pause"
    notifPrintError = "Erreur d'impression"
    notifProgressSuffix = "terminé"
    notifUnknownFile = "Fichier inconnu"
    addPrinter = "Ajouter"; newPrinter = "Nouvelle imprimante"; printerName = "Nom de l'imprimante"
    optionalSuffix = "optionnel"; powerLabel = "Alimentation"; powerSectionTitle = "Alimentation & conso"
    powerNone = "Aucun"; powerShelly = "Shelly"; powerMqtt = "MQTT"
    shellyIpHint = "IP Shelly (ex. 192.168.1.50)"; mqttPrefixHint = "Préfixe MQTT (ex. shellyplus1pm-xxx)"
    mqttBrokerTitle = "Broker MQTT"; mqttBrokerIp = "IP du broker"; mqttPort = "Port"
    mqttUser = "Utilisateur"; mqttPass = "Mot de passe"; saveMqtt = "Enregistrer MQTT"
    totalEnergyLabel = "Total"; turnOffAction = "Éteindre"
    printingPowerWarningTitle = "L'imprimante est en cours d'impression !"
    printingPowerWarningText = "Voulez-vous vraiment couper l'alimentation ?"
    tabFiles = "Fichiers"; tabSlicer = "Slicer"; uploadGcode = "Envoyer G-code"; uploadConfig = "Envoyer config"
    uploadAndPrint = "Envoyer & Imprimer"; searchFile = "Chercher fichier"; startPrintTitle = "Lancer l'impression ?"
    printAction = "Imprimer"; deleteFileTitle = "Supprimer le fichier ?"
    deleteFileConfirm = "Supprimer définitivement ce fichier ?"; deleteAction = "Supprimer"
    saveAndRestart = "Sauver & Redémarrer"; saved = "Enregistré"; uploading = "Envoi"; errorPrefix = "Erreur"
    tabPrinter = "Imprimante"; tabControl = "Contrôle"; tabHeads = "Têtes"; tabFw = "FW"; tabSettings = "Réglages"
    online = "En ligne"; offline = "Hors ligne"; cameraInactive = "Caméra inactive"; stop = "Stop"; connectCamera = "Connecter cam"
    tempChart = "Graphique températures"; printHeadsHint = "Têtes (clic = temp.)"; cooldownAll = "Refroidir"; select = "Choisir"
    bedHint = "Plateau (clic = temp.)"; printLabel = "Impression"; currentObject = "Objet actuel"
    pause = "Pause"; resume = "Reprendre"; cancel = "Annuler"; excludeBtn = "Exclure un objet"
    targetTemp = "Température cible (°C)"; set = "Définir"; back = "Retour"; close = "Fermer"; save = "Enregistrer"
    axisMovement = "Déplacement axes"; homed = "Homed"; none = "aucun"; gcodeAndMacros = "G-code & Macros"
    gcodeCommand = "Commande G-code"; send = "Envoyer"; filterMacros = "Filtrer macros"
    headsAndFilaments = "Têtes & Filaments"; active = "Active"; detachHead = "Déposer tête"
    takeHead = "Prendre"; loadFilament = "Charger"; unloadFilament = "Décharger"
    material = "Matériau"; color = "Couleur"; loadTempLabel = "Temp. chargement/déchargement"
    excludeTitle = "Carte du plateau – Exclure"
    excludeNoObjects = "Aucun objet détecté.\nActivez 'Label objects' dans votre slicer."
    statusActive = "Actif"; statusPrinting = "En cours"; statusSelected = "Sélect."; statusExcluded = "Exclu"
    frontLabel = "AVANT"; tapPartHint = "Touchez une pièce sur la carte ou la liste :"
    confirmExcludeTitle = "Confirmer l'exclusion"
    confirmExcludeMsg = "Exclure définitivement cet objet de l'impression en cours ?"
    excludeAction = "Exclure"
    fwSettings = "Réglages FW"; remoteScreen = "Écran Distant"; refresh = "Actualiser"
    connectionSettings = "Connexion"; status = "Statut"; printerIp = "Adresse IP Snapmaker U1"
    moonrakerPort = "Port Moonraker (7125)"; webrtcUrl = "URL caméra WebRTC"
    saveAndConnect = "Enregistrer et connecter"; saveAndReconnect = "Enregistrer et reconnecter"
    printerSystem = "Système"; restartKlipper = "Redémarrer Klipper"; fwRestart = "Redémarrer FW"
    rebootPrinter = "Redémarrer imprimante"; languageLabel = "Langue"
    dashboardLayoutTitle = "Disposition écran Imprimante"
    dashboardLayoutDesc = "Réorganisez les cartes ou masquez celles inutiles."
    resetDefault = "Défaut"
    cardCamera = "Caméra"
    cardPrintStatus = "Progression"
    cardHeadsBed = "Têtes & plateau"
    cardPower = "Alimentation & Auto-OFF"
    cardTempChart = "Graphique températures"
    cardTuning = "Réglages live & stats"
    cardSensors = "Autres capteurs"
    cardQuickActions = "Actions rapides"
    cardConsole = "Console G-code"
    jsonTemplateBtn = "Modèle JSON"
    loadLangJsonBtn = "Charger langue (.json)"
    exportLangTemplateDialogTitle = "Exporter modèle de langue (JSON)"
    importLangJsonDialogTitle = "Importer fichier de langue (.json)"
    exportBackupDialogTitle = "Exporter sauvegarde JSON"
    importBackupDialogTitle = "Importer sauvegarde JSON"
    trayOpenApp = "Ouvrir KlipperControl"
    trayExitApp = "Quitter"
    androidAutoFullTitle = "Android Auto : App complète"
    androidAutoFullDesc = "KlipperControl affiche l'interface complète de l'app sur l'écran voiture (nécessite Sources inconnues dans AA et installation via KingInstaller / adb -i com.android.vending)."
    crashReportTitle = "Dernier plantage"
    crashCopyAndClear = "Copier et effacer"
    crashClear = "Effacer"
    widgetRefreshing = "Actualisation..."
    widgetNoIp = "IP non configurée"
    widgetNoSnapshot = "pas d'image"
    widgetError = "erreur"
    statePrinting = "Impression"
    statePaused = "En pause"
    stateComplete = "Terminé"
    stateError = "Erreur"
    stateCancelled = "Annulé"
    stateReady = "Prêt"
    bgServiceChannelName = "Service d'arrière-plan Klipper"
    bgPreparing = "Préparation..."
    notifChannelName = "État d'impression"
    notifChannelDesc = "Alertes de fin, pause ou erreur d'impression"
    pluginsTitle = "Plugins (.json)"
    pluginsDesc = "Les plugins JSON déclaratifs ajoutent des cartes au tableau de bord avec télémétrie Moonraker et boutons G-code."
    installPluginBtn = "Charger plugin (.json)"
    samplePluginBtn = "Plugin exemple (.json)"
    noPluginsInstalled = "Aucun plugin chargé pour le moment."
    pluginSaved = "Plugin enregistré"
    pluginDeleted = "Plugin supprimé"
    pluginLoadError = "Erreur du plugin"
    slicerModeQuick = "Slice rapide"
    slicerModeFull = "Orca complet"
    slicerHeadsCountFmt = "%d têtes"
    slicerSyncBtn = "Sync"
    slicerSyncAceBtn = "Sync ACE"
    slicerSyncHeadsBtn = "Sync Têtes"
    slicerSyncAceHeadsBtn = "ACE + Têtes"
    slicerSyncHeadsOnlyBtn = "Têtes seules"
    slicerSyncDesc = "Synchroniser avec Klipper"
    slicerGcodeReadError = "Erreur de lecture du G-code"
    slicerQuickStartupTitle = "Orca Slicer (Mode rapide)"
    slicerFullStartupTitle = "Orca Slicer"
    slicerPrepareTab = "Préparer"
    slicerPreviewTab = "Aperçu"
    slicerAddModel = "Ajouter un modèle"
    slicerArrange = "Disposer"
    slicerAutoOrient = "Auto-orienter"
    slicerClearPlate = "Vider"
    slicerCenterView = "Centrer"
    slicerDropModelHint = "Charger un modèle 3D (STL / 3MF / OBJ / STEP)"
    slicerChooseModelBtn = "Choisir un modèle"
    slicerLayerProgressFmt = "Couche %1\$d/%2\$d"
    slicerFirstSetupTitle = "Configuration initiale du slicer"
    slicerFirstSetupDesc = "Orca Slicer est prêt. Créez un profil depuis votre imprimante Klipper connectée ou ouvrez l'assistant classique."
    slicerCreateFromKlipper = "Créer depuis Klipper"
    slicerOpenWizard = "Assistant Orca"
    slicerResultTitle = "Résultat du découpage"
    slicerErrorTitle = "Erreur de découpage"
    slicerPrinterTitle = "Imprimante"
    slicerSyncHostBtn = "Sync hôte"
    slicerBedBtn = "Plateau"
    slicerSelectPrinter = "Choisir une imprimante…"
    slicerNozzleFmt = "Buse %s mm"
    slicerEditBtn = "Modifier"
    slicerCreatePrinterFromKlipper = "Créer imprimante depuis Klipper"
    slicerFilamentsTitleFmt = "Filaments (%d)"
    slicerSlotEmptyFmt = "#%d vide"
    slicerFilamentSlotFmt = "Filament %d"
    slicerQuickSettingsTitle = "Paramètres d'impression rapides"
    slicerAllSettingsBtn = "Tous les paramètres"
    slicerProcessProfileHint = "Profil de processus…"
    slicerLayerHeight = "Hauteur de couche"
    slicerInfillDensity = "Remplissage"
    slicerWallLoops = "Périmètres"
    slicerSupports = "Supports"
    slicerEnabledLabel = "Activé"
    slicerDisabledLabel = "Désactivé"
    slicerSupportType = "Type de support"
    slicerBrim = "Bordure (Brim)"
    slicerSlicingProgress = "Découpage…"
    slicerCancelBtn = "Annuler"
    slicerPreviewBtn = "Aperçu"
    slicerResliceBtn = "Redécouper"
    slicerSliceBtn = "Découper"
    slicerUploadBtn = "Envoyer"
    slicerPrintBtn = "Imprimer"
    slicerSliceAndPrintBtn = "Découper & Imprimer"
    slicerExportGcodeBtn = "Exporter G-code"
    slicerPrintTimeLabel = "Durée"
    slicerFilamentLabel = "Filament"
    slicerPrintOnTargetFmt = "Imprimer (%s)"
    slicerUploadToTargetFmt = "Envoyer (%s)"
    slicerUploadGcodeToKlipper = "Envoyer le G-code vers Klipper"
    slicerPrintOnKlipper = "Imprimer sur Klipper"
    slicerDeviceNoHost = "Aucun hôte configuré dans Orca."
    slicerSyncToOrcaBtn = "Sync vers Orca"
    slicerSyncPrinterFmt = "Synchroniser %s"
    slicerOpenWebUiBtn = "Ouvrir WebUI"
    slicerFillFromKlipperControl = "Remplir depuis KlipperControl"
    slicerCustomFromKlipper = "Personnalisée depuis Klipper"
    slicerKlipperBedNozzleFmt = "Klipper (%1\$s) : %2\$d×%3\$d×%4\$d mm, buse %5\$s mm"
    slicerEngineInitializing = "Orca Slicer est en cours d'initialisation…"
    slicerUnpackingResources = "Extraction des ressources…"
    slicerLoadingProfiles = "Chargement des profils d'imprimante et de filament…"
    slicerLoadingModel = "Chargement…"
    slicerPrinterNotConnected = "L'imprimante Klipper n'est pas connectée"
    slicerExportingGcode = "Exportation du G-code…"
    slicerExportEmptyError = "Échec de l'export G-code (fichier vide)"
    slicerUploadingAndPrinting = "Envoi et démarrage de l'impression sur Klipper…"
    slicerUploadingToKlipper = "Envoi vers Klipper…"
    slicerSentAndStartedFmt = "Envoyé et impression lancée : %s"
    slicerUploadedFmt = "Envoyé à l'imprimante : %s"
    slicerUploadErrorFmt = "Erreur d'envoi : %s"
    slicerExportError = "Erreur d'export"
    slicerSyncErrorFmt = "Erreur de synchronisation : %s"
    slicerUnknownError = "erreur inconnue"
    slicerSyncedWithFmt = "Synchronisé avec %s"
    slicerNoHostConfigured = "L'adresse de l'imprimante n'est pas configurée"
    slicerHostCannotSave = "Impossible d'enregistrer l'hôte pour le profil actif"
    slicerHostSavedFmt = "Hôte %s enregistré"
    slicerHostSyncFailedFmt = "Échec de la synchronisation de l'hôte : %s"
    slicerNoAceOrFilaments = "Aucun emplacement ACE ni filament détecté dans Klipper"
    slicerAceActiveSyncedFmt = "Emplacement ACE actif synchronisé (%s)"
    slicerAceSlotsSyncedFmt = "%d emplacements ACE synchronisés"
    slicerExtrudersSyncedFmt = "%d extrudeur(s) synchronisés"
    slicerInvalidBedSize = "Dimensions du plateau Klipper invalides"
    slicerBedSizeAppliedFmt = "Dimensions du plateau %s mm appliquées"
    slicerBedSizeFailedFmt = "Échec de mise à jour du plateau : %s"
    multiacePreflightTitle = "multiACE Preflight"
    multiacePreflightDesc = "Associer et réécrire les emplacements G-code via l'API multiACE avant l'impression (head/multi)"
    multiaceSelectLabel = "Sélection des emplacements"
    multiaceSelectAuto = "Auto"
    multiaceSelectOnMismatch = "En cas d'écart"
    multiaceSelectManual = "Manuel"
    multiaceToleranceLabel = "Tolérance de couleur"
    multiaceToleranceExact = "Exacte"
    multiaceToleranceNear = "Proche (ΔE ≤ 25)"
    multiaceToleranceMaterial = "Matériau seul"
    preflightChecking = "Vérification multiACE preflight…"
    preflightProcessing = "Préparation du G-code multiACE…"
    preflightApplyAndPrint = "Appliquer et imprimer"
    preflightRequired = "Requis"
    preflightSlot = "Emplacement"
    preflightLoaded = "Chargé"
    preflightNoMatch = "Aucune correspondance"
    preflightPlanLoadout = "Configuration"
    preflightPlanOptimize = "Optimiser"
    preflightPlanLayer = "Couches"
    preflightPlanColor = "Couleur"
    connectionModeLabel = "Mode de connexion"
    connectionModeLan = "LAN (réseau local)"
    connectionModeCf = "Cloudflare / URL distante"
    connectionModeSnapmaker = "Snapmaker Cloud (MQTT)"
    connectionModeCycleTitle = "Changer de mode de connexion"
    autoLanCfSnapmakerNote = "S'applique uniquement à LAN et Cloudflare ; Snapmaker Cloud n'est pas modifié automatiquement."
    snapmakerCloudTitle = "Snapmaker Cloud (U1)"
    snapmakerCloudDesc = "Contrôle à distance Snapmaker U1 via Snapmaker Cloud et AWS IoT MQTT."
    snapmakerSignedIn = "Connecté"
    snapmakerSignedOut = "Déconnecté"
    snapmakerRegionLabel = "Région"
    snapmakerRegionGlobal = "Global (id.snapmaker.com)"
    snapmakerRegionCn = "Chine (api.snapmaker.cn)"
    snapmakerAuthPassword = "E-mail + mot de passe"
    snapmakerAuthCode = "Code e-mail (OTP / Google)"
    snapmakerAuthToken = "Jeton web"
    snapmakerEmailLabel = "E-mail"
    snapmakerPasswordLabel = "Mot de passe"
    snapmakerCodeLabel = "Code de vérification"
    snapmakerSendCode = "Envoyer le code"
    snapmakerCodeSent = "Code de vérification envoyé par e-mail"
    snapmakerCodeHint = "Pour les comptes Google ou sans mot de passe, demandez un code par e-mail."
    snapmakerTokenHint = "Ouvrez la connexion Snapmaker dans le navigateur et collez le jeton ou l'URL."
    snapmakerOpenWebLogin = "Ouvrir la connexion Snapmaker ↗"
    snapmakerWebTokenLabel = "Jeton web / URL"
    snapmakerLoginBtn = "Se connecter"
    snapmakerLogoutBtn = "Se déconnecter"
    snapmakerRefreshDevices = "Actualiser les imprimantes"
    snapmakerDevicesTitle = "Imprimantes du compte"
    snapmakerNoDevices = "Aucune imprimante trouvée sur ce compte."
    snapmakerBindBtn = "Lier au profil et basculer"
    snapmakerBoundToast = "Profil basculé vers Snapmaker Cloud"
    snapmakerSnLabel = "Snapmaker SN"
    snapmakerDeviceIdLabel = "Device ID"
    snapmakerDeviceNameLabel = "Nom de l'appareil"
    snapmakerNoCamHint = "Snapmaker Cloud diffuse des instantanés chiffrés via MQTT (nécessite une connexion active à l'imprimante)."
    camSettingsTitle = "Paramètres de la caméra"
    camStreamSettingsTitle = "Flux & Cloudflare"
    camV4l2Title = "Contrôles matériels caméra (V4L2)"
    mjpegFpsLabel = "Images par seconde MJPEG (FPS)"
    mjpegFpsAuto = "Auto"
    cfCamModeLabel = "Mode caméra via Cloudflare"
    cfCamModeMjpeg = "Flux MJPEG"
    cfCamModeSnapshot = "Instantanés"
    camControlsLoading = "Chargement des contrôles caméra..."
    camControlsEmpty = "Les contrôles matériels (V4L2 /webcam/control) ne sont pas disponibles sur ce firmware."
    camControlsReset = "Réinitialiser"
    camControlsDriver = "Pilote"
    camControlsDefault = "Par défaut"
    camSnapmakerModeLabel = "Snapmaker Cloud (instantanés MQTT)"
    snapmakerLogsUnavailableHint = "Les journaux klippy.log et moonraker.log nécessitent une connexion LAN ou Cloudflare."
    snapmakerOverrideUnavailableHint = "La modification des emplacements ACE (MultiACE HTTP) nécessite une connexion LAN ou Cloudflare."
    profileEndpointRequiredExtended = "Saisissez une IP/hôte LAN, une URL distante ou un SN Snapmaker."
    profileCfUrlRequired = "Saisissez une URL distante pour le mode Cloudflare."
    profileSnapmakerSnRequired = "Saisissez le SN Snapmaker pour le mode Snapmaker Cloud."
}

private val StringsZH = AppStrings.build {
    thisMonthLabel = "本月"; powerLimitWattsLabel = "功率警报阈值 (W，0 = 关闭)"; powerLimitNotifTitle = "功率过高！"; powerLimitNotifText = "超出阈值"; autoOffDoneText = "打印机已冷却并处于空闲状态，已自动断电。"
    sortSizeDesc = "最大"; sortSizeAsc = "最小"; sortDateDesc = "最新"
    filterAll = "全部"; filterDownloaded = "已下载"
    selectAll = "全选"; deselectAll = "取消选择"
    moveAction = "移动"; moveRenameTitle = "移动 / 重命名"; moveMultipleTitle = "移动文件"
    newPathLabel = "新路径 / 名称"; targetFolderLabel = "目标文件夹（如 archive）"
    deletedCountPrefix = "已删除"; movedCountPrefix = "已移动"; filesCountLabel = "文件数量"
    shellyMqttCalcLabel = "Shelly / MQTT 计算"
    quickActionsTitle = "快捷操作"; pidTuningTitle = "PID 校准"
    motorsOffAction = "关闭电机"; bedLabel = "热床"
    pidSaveHint = "PID 校准完成后，请记得点击 SAVE_CONFIG 保存。"
    autoSwitchLanCfTitle = "自动切换 LAN / CF"
    autoSwitchLanCfDesc = "根据局域网 IP 可用性自动切换"
    uploadToPrinterTitle = "上传到"
    uploadOnly = "上传"
    cannotReadFile = "无法读取文件"
    uploadedPrefix = "已上传"
    tabTimelapse = "延时摄影"
    tabHistory = "历史记录"
    timelapseSaved = "延时摄影已保存"
    historyPrintsLabel = "打印次数"
    printHistoryTitle = "打印历史"
    energyEstimateLabel = "~估算"
    downloadingTimelapse = "正在下载延时摄影..."
    downloadingForSave = "正在下载以保存..."
    playAction = "播放"
    energyPriceTitle = "电价设置"
    pricePerKwhLabel = "每度电价 (1 kWh)"
    avgWattsEstimateLabel = "估算平均功率 (W)"
    currencyLabel = "货币"
    snapshotIntervalLabel = "CF 快照间隔"
    remoteUrlHint = "Cloudflare 地址（如 https://u1.domain.com）"
    useRemoteLabel = "使用 Cloudflare（远程）"
    remoteTokenHint = "CF 令牌（可选）"
    shellyRemoteUrlHint = "Shelly Cloudflare 地址（可选）"
    snapshotLoading = "正在加载快照..."
    snapshotOk = "CF 快照 (正常)"
    snapshotError = "CF 快照错误"
    emptyResponse = "空响应"
    invalidJpeg = "无效的 JPEG"
    otherTempsTitle = "其他温度"; lightsTitle = "灯光"; fansTitle = "风扇"
    filamentLabel = "耗材"; motionLimitsTitle = "运动限制与 PA"
    maxVelocityLabel = "最大速度"; maxAccelLabel = "最大加速度"
    minCruiseRatioLabel = "最小巡航比"; accelToDecelLabel = "加减速限制"
    scvLabel = "拐角速度 (SCV)"; pressureAdvanceLabel = "压力提前 (PA)"
    paSmoothTimeLabel = "PA 平滑时间"; fwRetractionTitle = "固件回抽"
    retractLengthLabel = "回抽长度"; retractSpeedLabel = "回抽速度"
    unretractExtraLabel = "额外挤出"; unretractSpeedLabel = "恢复速度"
    fleetTitle = "打印机总览"; fleetButton = "机群"
    backupSectionTitle = "设置备份 (JSON)"; exportJson = "导出"; importJson = "导入"
    backupExportSuccess = "备份已保存"; backupImportSuccess = "备份已恢复"
    tabConsole = "控制台"; consoleTitle = "G-code 控制台"; clearConsole = "清空"
    noMacrosFound = "未找到宏"
    autoPowerOffTitle = "打印后自动断电"; autoPowerOffDesc = "低于 50 °C 后自动关闭插座"
    layerLabel = "层数"; etaLabel = "剩余时间"; etaFinishAt = "预计"; zOffsetLabel = "Z 偏移"; speedLabel = "速度"; flowLabel = "流量"
    appSectionTitle = "应用与语言"
    bgServiceTitle = "后台服务"; bgServiceDesc = "保持连接并监控打印状态"; stopAction = "停止"
    notifPrintComplete = "打印完成"
    notifPrintPaused = "打印已暂停"
    notifPrintError = "打印错误"
    notifProgressSuffix = "已完成"
    notifUnknownFile = "未知文件"
    addPrinter = "添加"; newPrinter = "新打印机"; printerName = "打印机名称"
    optionalSuffix = "可选"; powerLabel = "电源"; powerSectionTitle = "电源与功耗"
    powerNone = "无"; powerShelly = "Shelly"; powerMqtt = "MQTT"
    shellyIpHint = "Shelly IP（如 192.168.1.50）"; mqttPrefixHint = "MQTT 前缀（如 shellyplus1pm-xxx）"
    mqttBrokerTitle = "MQTT 代理"; mqttBrokerIp = "代理 IP"; mqttPort = "端口"
    mqttUser = "用户名"; mqttPass = "密码"; saveMqtt = "保存 MQTT"
    totalEnergyLabel = "累计"; turnOffAction = "关闭"
    printingPowerWarningTitle = "打印机正在打印！"
    printingPowerWarningText = "确定要立即断开电源吗？"
    tabFiles = "文件"; tabSlicer = "切片"; uploadGcode = "上传 G-code"; uploadConfig = "上传配置"
    uploadAndPrint = "上传并打印"; searchFile = "搜索文件"; startPrintTitle = "开始打印？"
    printAction = "打印"; deleteFileTitle = "删除文件？"
    deleteFileConfirm = "确定要永久删除此文件吗？"; deleteAction = "删除"
    saveAndRestart = "保存并重启"; saved = "已保存"; uploading = "上传中"; errorPrefix = "错误"
    tabPrinter = "打印机"; tabControl = "控制"; tabHeads = "打印头"; tabFw = "固件"; tabSettings = "设置"
    online = "在线"; offline = "离线"; cameraInactive = "摄像头未启动"; stop = "停止"; connectCamera = "连接摄像头"
    tempChart = "温度曲线"; printHeadsHint = "打印头 (点击设温)"; cooldownAll = "关闭加热"; select = "切换"
    bedHint = "热床 (点击设温)"; printLabel = "打印"; currentObject = "当前模型"
    pause = "暂停"; resume = "继续"; cancel = "取消"; excludeBtn = "排除失败模型 (Exclude)"
    targetTemp = "目标温度 (°C)"; set = "设定"; back = "返回"; close = "关闭"; save = "保存"
    axisMovement = "轴移动"; homed = "已归零"; none = "无"; gcodeAndMacros = "G-code 与宏"
    gcodeCommand = "G-code 指令"; send = "发送"; filterMacros = "搜索宏"
    headsAndFilaments = "打印头与耗材"; active = "当前"; detachHead = "停靠打印头"
    takeHead = "拾取"; loadFilament = "进料"; unloadFilament = "退料"
    material = "耗材"; color = "颜色"; loadTempLabel = "进退料温度"
    excludeTitle = "热床地图 – 排除模型"
    excludeNoObjects = "未检测到模型对象。\n请确认切片软件已开启 'Label objects'。"
    statusActive = "正常"; statusPrinting = "打印中"; statusSelected = "已选"; statusExcluded = "已排除"
    frontLabel = "前方"; tapPartHint = "点击地图或下方列表中的模型："
    confirmExcludeTitle = "确认排除"
    confirmExcludeMsg = "确定要从当前打印中永久排除此模型吗？此操作无法撤销。"
    excludeAction = "排除"
    fwSettings = "固件设置"; remoteScreen = "远程屏幕"; refresh = "刷新"
    connectionSettings = "连接设置"; status = "状态"; printerIp = "Snapmaker U1 IP 地址"
    moonrakerPort = "Moonraker 端口 (默认 7125)"; webrtcUrl = "WebRTC 摄像头地址"
    saveAndConnect = "保存并连接"; saveAndReconnect = "保存并重连"
    printerSystem = "打印机系统"; restartKlipper = "重启 Klipper"; fwRestart = "重启固件"
    rebootPrinter = "重启设备"; languageLabel = "应用语言"
    dashboardLayoutTitle = "打印机主页布局"
    dashboardLayoutDesc = "调整卡片顺序或隐藏不需要的卡片。"
    resetDefault = "默认"
    cardCamera = "摄像头"
    cardPrintStatus = "打印进度"
    cardHeadsBed = "打印头与热床"
    cardPower = "电源与自动关机"
    cardTempChart = "温度曲线"
    cardTuning = "实时微调与统计"
    cardSensors = "其他传感器"
    cardQuickActions = "快捷操作"
    cardConsole = "G-code 控制台"
    jsonTemplateBtn = "JSON 模板"
    loadLangJsonBtn = "加载语言 (.json)"
    exportLangTemplateDialogTitle = "导出语言模板 (JSON)"
    importLangJsonDialogTitle = "导入语言文件 (.json)"
    exportBackupDialogTitle = "导出 JSON 备份"
    importBackupDialogTitle = "导入 JSON 备份"
    trayOpenApp = "打开 KlipperControl"
    trayExitApp = "退出"
    androidAutoFullTitle = "Android Auto：完整应用"
    androidAutoFullDesc = "KlipperControl 可在车载屏幕上渲染完整应用界面（需要在 AA 中启用未知来源并通过 KingInstaller / adb -i com.android.vending 安装）。"
    crashReportTitle = "上次应用崩溃"
    crashCopyAndClear = "复制并清除"
    crashClear = "清除"
    widgetRefreshing = "正在刷新..."
    widgetNoIp = "未配置 IP"
    widgetNoSnapshot = "无画面"
    widgetError = "错误"
    statePrinting = "打印中"
    statePaused = "已暂停"
    stateComplete = "已完成"
    stateError = "错误"
    stateCancelled = "已取消"
    stateReady = "就绪"
    bgServiceChannelName = "Klipper 后台服务"
    bgPreparing = "准备中..."
    notifChannelName = "打印状态"
    notifChannelDesc = "打印完成、暂停或出错提醒"
    pluginsTitle = "插件 (.json)"
    pluginsDesc = "声明式 JSON 插件可在主面板添加带 Moonraker 遥测与 G-code 按钮的自定义卡片。"
    installPluginBtn = "加载插件 (.json)"
    samplePluginBtn = "示例插件 (.json)"
    noPluginsInstalled = "尚未加载任何插件。"
    pluginSaved = "插件已保存"
    pluginDeleted = "插件已删除"
    pluginLoadError = "插件错误"
    slicerModeQuick = "快速切片"
    slicerModeFull = "完整 Orca"
    slicerHeadsCountFmt = "%d 挤出头"
    slicerSyncBtn = "同步"
    slicerSyncAceBtn = "同步 ACE"
    slicerSyncHeadsBtn = "同步挤出头"
    slicerSyncAceHeadsBtn = "ACE + 挤出头"
    slicerSyncHeadsOnlyBtn = "仅挤出头"
    slicerSyncDesc = "与 Klipper 同步"
    slicerGcodeReadError = "读取 G-code 失败"
    slicerQuickStartupTitle = "Orca Slicer（快速模式）"
    slicerFullStartupTitle = "Orca Slicer"
    slicerPrepareTab = "准备"
    slicerPreviewTab = "预览"
    slicerAddModel = "添加模型"
    slicerArrange = "自动排列"
    slicerAutoOrient = "自动朝向"
    slicerClearPlate = "清空"
    slicerCenterView = "居中"
    slicerDropModelHint = "加载 3D 模型 (STL / 3MF / OBJ / STEP)"
    slicerChooseModelBtn = "选择模型"
    slicerLayerProgressFmt = "层 %1\$d/%2\$d"
    slicerFirstSetupTitle = "切片软件初始设置"
    slicerFirstSetupDesc = "Orca Slicer 已就绪。您可以直接从已连接的 Klipper 打印机创建配置，或打开经典向导。"
    slicerCreateFromKlipper = "从 Klipper 创建"
    slicerOpenWizard = "Orca 向导"
    slicerResultTitle = "切片结果"
    slicerErrorTitle = "切片错误"
    slicerPrinterTitle = "打印机"
    slicerSyncHostBtn = "同步地址"
    slicerBedBtn = "热床"
    slicerSelectPrinter = "选择打印机…"
    slicerNozzleFmt = "喷嘴 %s mm"
    slicerEditBtn = "编辑"
    slicerCreatePrinterFromKlipper = "从 Klipper 创建打印机"
    slicerFilamentsTitleFmt = "耗材 (%d)"
    slicerSlotEmptyFmt = "#%d 空"
    slicerFilamentSlotFmt = "耗材 %d"
    slicerQuickSettingsTitle = "快速打印设置"
    slicerAllSettingsBtn = "所有设置"
    slicerProcessProfileHint = "工艺配置…"
    slicerLayerHeight = "层高"
    slicerInfillDensity = "填充密度"
    slicerWallLoops = "墙层数"
    slicerSupports = "支撑"
    slicerEnabledLabel = "开启"
    slicerDisabledLabel = "关闭"
    slicerSupportType = "支撑类型"
    slicerBrim = "裙边 (Brim)"
    slicerSlicingProgress = "正在切片…"
    slicerCancelBtn = "取消"
    slicerPreviewBtn = "预览"
    slicerResliceBtn = "重新切片"
    slicerSliceBtn = "切片"
    slicerUploadBtn = "上传"
    slicerPrintBtn = "打印"
    slicerSliceAndPrintBtn = "切片并打印"
    slicerExportGcodeBtn = "导出 G-code"
    slicerPrintTimeLabel = "打印时间"
    slicerFilamentLabel = "耗材"
    slicerPrintOnTargetFmt = "打印 (%s)"
    slicerUploadToTargetFmt = "上传 (%s)"
    slicerUploadGcodeToKlipper = "上传 G-code 到 Klipper"
    slicerPrintOnKlipper = "在 Klipper 上打印"
    slicerDeviceNoHost = "Orca 中未配置打印机主机地址。"
    slicerSyncToOrcaBtn = "同步到 Orca"
    slicerSyncPrinterFmt = "同步 %s"
    slicerOpenWebUiBtn = "打开 WebUI"
    slicerFillFromKlipperControl = "从 KlipperControl 填充"
    slicerCustomFromKlipper = "从 Klipper 自定义"
    slicerKlipperBedNozzleFmt = "Klipper (%1\$s): %2\$d×%3\$d×%4\$d mm，喷嘴 %5\$s mm"
    slicerEngineInitializing = "Orca Slicer 仍在初始化…"
    slicerUnpackingResources = "正在解压资源…"
    slicerLoadingProfiles = "正在加载打印机与耗材配置…"
    slicerLoadingModel = "加载中…"
    slicerPrinterNotConnected = "Klipper 打印机未连接"
    slicerExportingGcode = "正在导出 G-code…"
    slicerExportEmptyError = "G-code 导出失败（空文件）"
    slicerUploadingAndPrinting = "正在上传并在 Klipper 上开始打印…"
    slicerUploadingToKlipper = "正在上传到 Klipper…"
    slicerSentAndStartedFmt = "已发送并开始打印: %s"
    slicerUploadedFmt = "已上传到打印机: %s"
    slicerUploadErrorFmt = "上传错误: %s"
    slicerExportError = "导出错误"
    slicerSyncErrorFmt = "同步错误: %s"
    slicerUnknownError = "未知错误"
    slicerSyncedWithFmt = "已与 %s 同步"
    slicerNoHostConfigured = "未配置打印机主机地址"
    slicerHostCannotSave = "无法为当前配置保存主机地址"
    slicerHostSavedFmt = "已保存主机 %s"
    slicerHostSyncFailedFmt = "主机同步失败: %s"
    slicerNoAceOrFilaments = "未在 Klipper 中检测到 ACE 料槽或耗材"
    slicerAceActiveSyncedFmt = "已同步当前 ACE 料槽 (%s)"
    slicerAceSlotsSyncedFmt = "已同步 %d 个 ACE 料槽"
    slicerExtrudersSyncedFmt = "已同步 %d 个挤出头"
    slicerInvalidBedSize = "来自 Klipper 的热床尺寸无效"
    slicerBedSizeAppliedFmt = "已应用热床尺寸 %s mm"
    slicerBedSizeFailedFmt = "更新热床尺寸失败: %s"
    multiacePreflightTitle = "multiACE 预检"
    multiacePreflightDesc = "打印前通过 multiACE API 匹配并重写 G-code 料槽映射（head/multi 模式）"
    multiaceSelectLabel = "料槽选择"
    multiaceSelectAuto = "自动"
    multiaceSelectOnMismatch = "不匹配时"
    multiaceSelectManual = "手动"
    multiaceToleranceLabel = "颜色容差"
    multiaceToleranceExact = "精确"
    multiaceToleranceNear = "相近 (ΔE ≤ 25)"
    multiaceToleranceMaterial = "仅匹配材料"
    preflightChecking = "正在检查 multiACE 预检…"
    preflightProcessing = "正在生成 multiACE G-code…"
    preflightApplyAndPrint = "应用并打印"
    preflightRequired = "需要"
    preflightSlot = "料槽"
    preflightLoaded = "已加载"
    preflightNoMatch = "无匹配"
    preflightPlanLoadout = "装料"
    preflightPlanOptimize = "优化"
    preflightPlanLayer = "按层"
    preflightPlanColor = "按颜色"
    connectionModeLabel = "连接模式"
    connectionModeLan = "LAN（局域网）"
    connectionModeCf = "Cloudflare / 远程 URL"
    connectionModeSnapmaker = "Snapmaker Cloud (MQTT)"
    connectionModeCycleTitle = "切换连接模式"
    autoLanCfSnapmakerNote = "仅适用于 LAN 和 Cloudflare；手动选择的 Snapmaker Cloud 不会被自动覆盖。"
    snapmakerCloudTitle = "Snapmaker Cloud (U1)"
    snapmakerCloudDesc = "通过 Snapmaker Cloud 与 AWS IoT MQTT 远程控制 Snapmaker U1。"
    snapmakerSignedIn = "已登录"
    snapmakerSignedOut = "未登录"
    snapmakerRegionLabel = "区域"
    snapmakerRegionGlobal = "全球 (id.snapmaker.com)"
    snapmakerRegionCn = "中国 (api.snapmaker.cn)"
    snapmakerAuthPassword = "邮箱 + 密码"
    snapmakerAuthCode = "邮箱验证码 (OTP / Google)"
    snapmakerAuthToken = "网页令牌"
    snapmakerEmailLabel = "邮箱"
    snapmakerPasswordLabel = "密码"
    snapmakerCodeLabel = "验证码"
    snapmakerSendCode = "发送验证码"
    snapmakerCodeSent = "验证码已发送至邮箱"
    snapmakerCodeHint = "对于 Google 账号或无密码账号，请通过邮箱接收验证码。"
    snapmakerTokenHint = "在浏览器中打开 Snapmaker 登录页面并登录后，粘贴令牌或完整回调 URL。"
    snapmakerOpenWebLogin = "打开 Snapmaker 登录 ↗"
    snapmakerWebTokenLabel = "网页令牌 / URL"
    snapmakerLoginBtn = "登录"
    snapmakerLogoutBtn = "退出登录"
    snapmakerRefreshDevices = "刷新打印机"
    snapmakerDevicesTitle = "账号打印机"
    snapmakerNoDevices = "该账号下未找到打印机。"
    snapmakerBindBtn = "绑定到配置并切换"
    snapmakerBoundToast = "已将配置切换为 Snapmaker Cloud"
    snapmakerSnLabel = "Snapmaker SN"
    snapmakerDeviceIdLabel = "设备 ID"
    snapmakerDeviceNameLabel = "设备名称"
    snapmakerNoCamHint = "Snapmaker Cloud 通过 MQTT 传输加密快照（需要保持打印机在线连接）。"
    camSettingsTitle = "摄像头设置"
    camStreamSettingsTitle = "视频流与 Cloudflare"
    camV4l2Title = "硬件摄像头控制 (V4L2)"
    mjpegFpsLabel = "MJPEG 帧率 (FPS)"
    mjpegFpsAuto = "自动"
    cfCamModeLabel = "Cloudflare 摄像头模式"
    cfCamModeMjpeg = "MJPEG 视频流"
    cfCamModeSnapshot = "定时快照"
    camControlsLoading = "正在加载摄像头控制..."
    camControlsEmpty = "当前固件不支持硬件摄像头控制 (V4L2 /webcam/control)。"
    camControlsReset = "恢复默认"
    camControlsDriver = "驱动"
    camControlsDefault = "默认"
    camSnapmakerModeLabel = "Snapmaker Cloud (MQTT 快照)"
    snapmakerLogsUnavailableHint = "查看 klippy.log 和 moonraker.log 需要 LAN 或 Cloudflare 连接。"
    snapmakerOverrideUnavailableHint = "修改 ACE 槽位覆盖 (MultiACE HTTP) 需要 LAN 或 Cloudflare 连接。"
    profileEndpointRequiredExtended = "请输入 LAN IP/主机、远程 URL 或 Snapmaker SN。"
    profileCfUrlRequired = "Cloudflare 模式请输入远程 URL。"
    profileSnapmakerSnRequired = "Snapmaker Cloud 模式请输入 Snapmaker SN。"
}

data class CustomLanguagePack(
    val code: String,
    val name: String,
    val author: String = "",
    val fileName: String = "$code.json",
    val strings: Map<String, String> = emptyMap()
)

fun AppStrings.toJsonMap(extra: Map<String, String> = emptyMap()): LinkedHashMap<String, String> {
    val map = toRawMap()
    extra.forEach { (k, v) -> if (k !in map) map[k] = v }
    return map
}

fun applyStringOverrides(base: AppStrings, overrides: Map<String, String>): AppStrings {
    if (overrides.isEmpty()) return base
    val merged = base.toRawMap()
    overrides.forEach { (k, v) ->
        if (v.isNotEmpty()) merged[k] = v
    }
    return AppStrings.fromMap(merged)
}

object LanguagePackHelper {
    private fun sanitizeCode(raw: String): String =
        raw.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "").take(24)

    fun parsePack(rawJson: String, fileNameHint: String = ""): Result<CustomLanguagePack> = runCatching {
        val root = JSONObject(rawJson)
        val meta = root.optJSONObject("_meta")
        val stringsObj = root.optJSONObject("strings") ?: root

        val stem = fileNameHint.substringAfterLast('/').substringAfterLast('\\')
            .substringBeforeLast('.').trim()
        val rawCode = meta?.optString("code", "")?.takeIf { it.isNotBlank() }
            ?: root.optString("code", "").takeIf { it.isNotBlank() && root.has("strings") }
            ?: stem
        val code = sanitizeCode(rawCode).ifBlank { "custom" }
        require(code != "auto") { "Code cannot be 'auto'" }

        val name = (meta?.optString("name", "")?.takeIf { it.isNotBlank() }
            ?: root.optString("name", "").takeIf { it.isNotBlank() && root.has("strings") }
            ?: code.uppercase()).trim()
        val author = (meta?.optString("author", "") ?: "").trim()

        val map = linkedMapOf<String, String>()
        val keys = stringsObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (k == "_meta" || (stringsObj === root && (k == "code" || k == "name" || k == "author"))) continue
            val v = stringsObj.opt(k)
            if (v is String) map[k] = v
        }
        require(map.isNotEmpty()) { "Language file contains no strings" }

        CustomLanguagePack(
            code = code,
            name = name,
            author = author,
            fileName = "$code.json",
            strings = map
        )
    }

    fun listPacksFromDir(dir: File): List<CustomLanguagePack> {
        if (!dir.exists()) return emptyList()
        val files = dir.listFiles { f -> f.isFile && f.extension.equals("json", ignoreCase = true) }
            ?.sortedBy { it.name.lowercase() }
            ?: return emptyList()
        return files.mapNotNull { file ->
            runCatching { parsePack(file.readText(Charsets.UTF_8), file.nameWithoutExtension).getOrThrow() }.getOrNull()
        }
    }

    fun savePackToDir(dir: File, rawJson: String, fileNameHint: String = ""): Result<CustomLanguagePack> = runCatching {
        if (!dir.exists()) dir.mkdirs()
        val pack = parsePack(rawJson, fileNameHint).getOrThrow()
        val out = JSONObject().apply {
            put("_meta", JSONObject().apply {
                put("code", pack.code)
                put("name", pack.name)
                if (pack.author.isNotBlank()) put("author", pack.author)
            })
            put("strings", JSONObject().apply {
                pack.strings.forEach { (k, v) -> put(k, v) }
            })
        }
        File(dir, pack.fileName).writeText(out.toString(2), Charsets.UTF_8)
        pack
    }

    fun deletePackFromDir(dir: File, code: String): Boolean {
        val safe = sanitizeCode(code)
        if (safe.isBlank()) return false
        val target = File(dir, "$safe.json")
        return target.exists() && target.delete()
    }

    fun buildTemplateJson(
        baseCode: String,
        customPacks: List<CustomLanguagePack>,
        extraDefaults: Map<String, String> = emptyMap()
    ): String {
        val (resolvedStrings, resolvedExtra) = resolveStringsWithPacks(baseCode, customPacks)
        val mergedExtra = LinkedHashMap<String, String>().apply {
            putAll(extraDefaults)
            putAll(resolvedExtra)
        }
        val effectiveCode = baseCode.trim().lowercase().let { if (it == "auto" || it.isBlank()) "en" else it }
        val customPack = customPacks.firstOrNull { it.code.equals(effectiveCode, ignoreCase = true) }
        val metaCode = if (effectiveCode == "en") "custom" else effectiveCode
        val metaName = customPack?.name ?: if (effectiveCode == "en") "Custom Language" else effectiveCode.uppercase()
        val map = resolvedStrings.toJsonMap(mergedExtra)
        return JSONObject().apply {
            put("_meta", JSONObject().apply {
                put("code", metaCode)
                put("name", metaName)
                put("author", customPack?.author ?: "")
            })
            put("strings", JSONObject().apply {
                map.forEach { (k, v) -> put(k, v) }
            })
        }.toString(2)
    }
}

private fun builtInStringsForCode(code: String): AppStrings = when (code) {
    "cs", "sk" -> StringsCS
    "de" -> StringsDE
    "pl" -> StringsPL
    "es" -> StringsES
    "fr" -> StringsFR
    "zh" -> StringsZH
    else -> StringsEN
}

fun resolveStrings(lang: AppLanguage): AppStrings {
    val code = if (lang == AppLanguage.AUTO) Locale.getDefault().language.lowercase() else lang.code
    return builtInStringsForCode(code)
}

fun resolveStringsWithPacks(
    langCode: String,
    customPacks: List<CustomLanguagePack> = emptyList()
): Pair<AppStrings, Map<String, String>> {
    val effective = langCode.trim().lowercase().let {
        if (it.isBlank() || it == AppLanguage.AUTO.code) Locale.getDefault().language.lowercase() else it
    }
    val base = builtInStringsForCode(effective)
    val pack = customPacks.firstOrNull { it.code.equals(effective, ignoreCase = true) }
    return if (pack != null) {
        applyStringOverrides(base, pack.strings) to pack.strings
    } else {
        base to emptyMap()
    }
}

val LocalStrings = compositionLocalOf { StringsEN }
val LocalExtraStrings = compositionLocalOf<Map<String, String>> { emptyMap() }