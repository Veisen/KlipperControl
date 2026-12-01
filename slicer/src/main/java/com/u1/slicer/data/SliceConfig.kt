package com.u1.slicer.data

/**
 * Mirrors sapil::SliceConfig in C++ (libprusaslicer-jni.so).
 * Field names, types, and order must remain compatible with JNI GetFieldID lookups.
 */
data class SliceConfig(
    // Print settings
    @JvmField var layerHeight: Float = 0.2f,
    @JvmField var firstLayerHeight: Float = 0.25f,
    @JvmField var perimeters: Int = 2,
    @JvmField var topSolidLayers: Int = 5,
    @JvmField var bottomSolidLayers: Int = 4,
    @JvmField var fillDensity: Float = 0.15f,
    @JvmField var fillPattern: String = "gyroid",

    // Speed (mm/s)
    @JvmField var printSpeed: Float = 200f,
    @JvmField var travelSpeed: Float = 500f,
    @JvmField var firstLayerSpeed: Float = 50f,

    // Temperature
    @JvmField var nozzleTemp: Int = 210,
    @JvmField var bedTemp: Int = 60,

    // Retraction
    @JvmField var retractLength: Float = 0.8f,
    @JvmField var retractSpeed: Float = 45f,

    // Support
    @JvmField var supportEnabled: Boolean = false,
    @JvmField var supportType: String = "normal",
    @JvmField var supportAngle: Float = 45f,
    @JvmField var supportFilament: Int = 0,
    @JvmField var supportInterfaceFilament: Int = 0,

    // Skirt/Brim
    @JvmField var skirtLoops: Int = 0,
    @JvmField var skirtDistance: Float = 6f,
    @JvmField var brimWidth: Float = 0f,

    // Printer bed
    @JvmField var bedSizeX: Float = 270f,
    @JvmField var bedSizeY: Float = 270f,
    @JvmField var maxPrintHeight: Float = 270f,

    // Nozzle
    @JvmField var nozzleDiameter: Float = 0.4f,

    // Filament
    @JvmField var filamentDiameter: Float = 1.75f,
    @JvmField var filamentType: String = "PLA",
    @JvmField var filamentTypes: Array<String> = arrayOf(),

    // Multi-extruder / Multi-slot
    @JvmField var extruderCount: Int = 1,
    @JvmField var extruderTemps: IntArray = intArrayOf(),
    @JvmField var extruderRetractLength: FloatArray = floatArrayOf(),
    @JvmField var extruderRetractSpeed: FloatArray = floatArrayOf(),

    // Wipe tower
    @JvmField var wipeTowerEnabled: Boolean = false,
    @JvmField var wipeTowerX: Float = 170f,
    @JvmField var wipeTowerY: Float = 140f,
    @JvmField var wipeTowerWidth: Float = 60f,

    // Machine G-code templates
    @JvmField var machineStartGcode: String = "",
    @JvmField var machineEndGcode: String = "",
    @JvmField var machineChangeFilamentGcode: String = "",

    // Native machine policy
    @JvmField var machineTarget: String = "SNAPMAKER_U1",
    @JvmField var bambuExplicitOverrides: String = "",

    // Per-extruder filament tuning
    @JvmField var filamentFlowRatios: FloatArray = floatArrayOf(),
    @JvmField var filamentMaxVolumetricSpeeds: FloatArray = floatArrayOf(),
    @JvmField var filamentFanMinSpeeds: IntArray = intArrayOf(),
    @JvmField var filamentFanMaxSpeeds: IntArray = intArrayOf(),
    @JvmField var filamentOverhangFanSpeeds: IntArray = intArrayOf(),
    @JvmField var filamentAdditionalCoolingFanSpeeds: IntArray = intArrayOf(),
    @JvmField var filamentSlowDownLayerTimes: FloatArray = floatArrayOf(),
    @JvmField var filamentSlowDownMinSpeeds: FloatArray = floatArrayOf(),
    @JvmField var filamentCloseFanFirstLayers: IntArray = intArrayOf(),
    @JvmField var filamentFullFanSpeedLayers: IntArray = intArrayOf(),
    @JvmField var filamentEnablePressureAdvance: IntArray = intArrayOf(),
    @JvmField var filamentPressureAdvances: FloatArray = floatArrayOf(),
    @JvmField var filamentMinimalPurgeOnWipeTower: FloatArray = floatArrayOf(),
    @JvmField var filamentNozzleTempInitialLayers: IntArray = intArrayOf(),
    @JvmField var filamentBedTempInitialLayers: IntArray = intArrayOf(),
    @JvmField var filamentCosts: FloatArray = floatArrayOf(),

    @JvmField var mixedFilamentDefinitions: String = "",
)
