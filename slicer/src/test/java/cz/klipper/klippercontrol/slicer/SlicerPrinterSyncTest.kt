package cz.klipper.klippercontrol.slicer

import cz.klipper.klippercontrol.slicer.profiles.OrcaProfileType
import cz.klipper.klippercontrol.slicer.profiles.ResolvedOrcaProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SlicerPrinterSyncTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun resolveSlots_multiAce_mapsAllSlotsAndMaterials() {
        val snapshot = SlicerHardwareSnapshot(
            printerName = "Klipper ACE",
            bedMaxX = 250f,
            bedMaxY = 250f,
            toolheads = listOf(
                SyncedToolhead(0, "extruder", "T0", 210.0, 210.0, 0.045, "PLA", null, null, null, 215, true)
            ),
            aceUnits = listOf(
                SyncedAceUnit(
                    index = 0,
                    label = "ACE #1",
                    connected = true,
                    slots = listOf(
                        SyncedAceSlot(0, 0, "ready", "PLA", "Basic", 0xFF0000L, "Anycubic", 215),
                        SyncedAceSlot(0, 1, "ready", "PETG", "HF", 0x00FF00L, "Prusament", 245),
                        SyncedAceSlot(0, 2, "empty", "", "", null, "", null)
                    )
                )
            ),
            hasMultiAce = true,
            hasChangeToolMacro = true
        )

        assertEquals(SlicerFeedMode.MULTI_ACE, snapshot.feedMode)
        val slots = SlicerPrinterSync.resolveSlots(snapshot)
        assertEquals(3, slots.size)
        assertEquals("PLA", slots[0].material)
        assertEquals(215, slots[0].nozzleTemp)
        assertEquals("ACE_CHANGE_TOOL TOOL=0", slots[0].toolCommand)
        assertTrue(slots[0].loaded)
        assertEquals("PETG", slots[1].material)
        assertEquals(245, slots[1].nozzleTemp)
        assertFalse(slots[2].loaded)
    }

    @Test
    fun resolveSlots_multiToolhead_mapsPhysicalHeads() {
        val snapshot = SlicerHardwareSnapshot(
            printerName = "Toolchanger",
            bedMaxX = 300f,
            bedMaxY = 300f,
            toolheads = listOf(
                SyncedToolhead(0, "extruder", "T0", 210.0, 0.0, 0.03, "PLA", null, null, 0xFF112233L, 210, true),
                SyncedToolhead(1, "extruder1", "T1", 240.0, 0.0, 0.05, "PETG", null, null, 0xFF445566L, 240, true)
            ),
            hasMultiAce = false
        )

        assertEquals(SlicerFeedMode.MULTI_TOOLHEAD, snapshot.feedMode)
        val slots = SlicerPrinterSync.resolveSlots(snapshot)
        assertEquals(2, slots.size)
        assertEquals("T0", slots[0].toolCommand)
        assertEquals("T1", slots[1].toolCommand)
        assertEquals(0.05f, slots[1].pressureAdvance, 0.0001f)
    }

    @Test
    fun postProcessKlipperGcode_multiAce_stripsStandbyCooldownAndRewritesToolchange() {
        val slots = listOf(
            SlicerFilamentSlot(0, "ACE 1", "ACE_CHANGE_TOOL TOOL=0", "PLA", "", 0xFFFFFF, 215, 60, 0.98f, 0.04f, 21f, true),
            SlicerFilamentSlot(1, "ACE 2", "ACE_CHANGE_TOOL TOOL=1", "PLA", "", 0xFF0000, 215, 60, 0.98f, 0.04f, 21f, true)
        )
        val raw = """
            M104 S215 T0
            G1 X10 Y10 E1.0
            M104 S115 T0
            T1 ; swap filament
            M104 S215 T1
            M104 S0
        """.trimIndent()

        val processed = SlicerPrinterSync.postProcessKlipperGcode(
            rawGcode = raw,
            feedMode = SlicerFeedMode.MULTI_ACE,
            slots = slots,
            useAceChangeToolMacro = true
        )

        assertTrue(processed.contains("M104 S215"))
        assertFalse(processed.contains("M104 S215 T0"))
        assertTrue(processed.contains("; stripped single-nozzle standby cool-down: M104 S115 T0"))
        assertTrue(processed.contains("ACE_CHANGE_TOOL TOOL=1 ; swap filament"))
        assertTrue(processed.contains("M104 S0"))
    }

    @Test
    fun writeCalibrationCubeStl_writesValidBinaryStl() {
        val file = SlicerTestGeometry.writeCalibrationCubeStl(tempFolder.root, 20f)
        assertTrue(file.exists())
        assertEquals(84L + 12L * 50L, file.length())
    }

    @Test
    fun applyOrcaProfiles_preservesKlipperToolheadsAndPassesCoolingToSliceConfig() {
        val snapshot = SlicerHardwareSnapshot(
            printerName = "Snapmaker U1",
            bedMaxX = 271f,
            bedMaxY = 335f,
            toolheads = listOf(
                SyncedToolhead(0, "extruder", "T0", 210.0, 0.0, 0.04, "PLA", null, null, 0xFF0000L, 215, true),
                SyncedToolhead(1, "extruder1", "T1", 240.0, 0.0, 0.05, "PETG", null, null, 0x00FF00L, 240, true)
            ),
            hasMultiAce = false
        )
        val baseSlots = SlicerPrinterSync.resolveSlots(snapshot)

        val processProfile = ResolvedOrcaProfile(
            name = "0.16mm Optimal @Voron",
            type = OrcaProfileType.PROCESS,
            vendor = "Voron",
            instantiation = true,
            inheritanceChain = listOf("fdm_process_common", "0.16mm Optimal @Voron"),
            properties = mapOf(
                "layer_height" to "0.16",
                "wall_loops" to "3",
                "sparse_infill_density" to "25%",
                "outer_wall_speed" to "220",
                "enable_support" to "1",
                "support_type" to "tree(auto)"
            )
        )
        val filamentProfile = ResolvedOrcaProfile(
            name = "Prusament PETG @BBL",
            type = OrcaProfileType.FILAMENT,
            vendor = "OrcaFilamentLibrary",
            instantiation = true,
            inheritanceChain = listOf("fdm_filament_petg", "Prusament PETG @BBL"),
            properties = mapOf(
                "filament_type" to listOf("PETG"),
                "nozzle_temperature" to listOf("250"),
                "hot_plate_temp" to listOf("80"),
                "filament_flow_ratio" to listOf("0.95"),
                "filament_max_volumetric_speed" to listOf("16"),
                "fan_min_speed" to listOf("20"),
                "fan_max_speed" to listOf("50"),
                "overhang_fan_speed" to listOf("85"),
                "slow_down_layer_time" to listOf("8"),
                "filament_cost" to listOf("29.5")
            )
        )
        val machineProfile = ResolvedOrcaProfile(
            name = "Voron 2.4 300 0.4 nozzle",
            type = OrcaProfileType.MACHINE,
            vendor = "Voron",
            instantiation = true,
            inheritanceChain = listOf("Voron 2.4 300 0.4 nozzle"),
            properties = mapOf(
                "printable_area" to listOf("0x0", "300x0", "300x300", "0x300"),
                "printable_height" to "275",
                "nozzle_diameter" to listOf("0.4"),
                "machine_start_gcode" to "MARLIN_ONLY_START"
            )
        )

        var settings = SlicerPrinterSync.applyProcessProfile(SlicerJobSettings(), processProfile)
        assertEquals(0.16f, settings.layerHeight, 0.001f)
        assertEquals(3, settings.perimeters)
        assertEquals(0.25f, settings.fillDensity, 0.001f)
        assertEquals(220f, settings.printSpeed, 0.1f)
        assertTrue(settings.supportEnabled)
        assertEquals("tree", settings.supportType)
        assertEquals("0.16mm Optimal @Voron", settings.processProfileName)

        val updatedSlot1 = SlicerPrinterSync.applyFilamentProfile(baseSlots[1], filamentProfile)
        assertEquals(250, updatedSlot1.nozzleTemp)
        assertEquals(80, updatedSlot1.bedTemp)
        assertEquals(20, updatedSlot1.fanMinSpeed)
        assertEquals(50, updatedSlot1.fanMaxSpeed)
        assertEquals(85, updatedSlot1.overhangFanSpeed)

        val (updatedSnapshot, updatedSettings) = SlicerPrinterSync.applyMachineProfile(
            snapshot = snapshot,
            settings = settings,
            resolved = machineProfile,
            applyBedDimensions = true,
            applyGcodeTemplates = false
        )
        // Multi-toolhead hardware stays synced and Klipper start macro isn't overwritten by Marlin/Orca start G-code
        assertEquals(2, updatedSnapshot.toolheads.size)
        assertEquals(300f, updatedSnapshot.bedWidth, 0.1f)
        assertEquals("", updatedSettings.startGcodeTemplate)

        val cfg = SlicerPrinterSync.buildSliceConfig(
            snapshot = updatedSnapshot,
            slots = listOf(baseSlots[0], updatedSlot1),
            settings = updatedSettings,
            multiExtruderActive = true
        )
        assertEquals(2, cfg.extruderCount)
        assertEquals(20, cfg.filamentFanMinSpeeds[1])
        assertEquals(50, cfg.filamentFanMaxSpeeds[1])
        assertEquals(85, cfg.filamentOverhangFanSpeeds[1])
        assertEquals(29.5f, cfg.filamentCosts[1], 0.01f)
    }

    @Test
    fun jobSettingsConversion_andCustomChangeGcode_roundTripCleanly() {
        val custom = SlicerJobSettings(
            layerHeight = 0.16f,
            lineWidth = 0.45f,
            outerWallLineWidth = 0.40f,
            wallGenerator = "arachne",
            seamPosition = "back",
            ironingType = "top",
            elephantFootComp = 0.2f,
            wallSequence = "outer wall/inner wall",
            outerWallSpeedRatio = 0.65f,
            zHop = 0.6f,
            supportOnBuildPlateOnly = true,
            supportInterfaceTopLayers = 3,
            brimType = "outer_only",
            flushMultiplier = 1.25f,
            labelObjects = false,
            changeFilamentGcode = "MY_SWAP TOOL=[next_extruder]"
        )
        val orca = SlicerPrinterSync.toOrcaJobSettings(custom)
        val back = SlicerPrinterSync.fromOrcaJobSettings(orca)
        assertEquals(custom, back)

        val snap = SlicerHardwareSnapshot(printerName = "Test", hasChangeToolMacro = true)
        val slots = SlicerPrinterSync.resolveSlots(snap)
        val cfg = SlicerPrinterSync.buildSliceConfig(snap, slots, custom, multiExtruderActive = false)
        assertEquals("MY_SWAP TOOL=[next_extruder]", cfg.machineChangeFilamentGcode)
    }
}
