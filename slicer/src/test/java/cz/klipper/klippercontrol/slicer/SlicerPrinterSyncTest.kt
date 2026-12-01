package cz.klipper.klippercontrol.slicer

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
}
