package cz.klipper.klippercontrol.slicer

import org.junit.Assert.*
import org.junit.Test

class OrcaKlipperSyncTest {

    private fun snapmakerMixedSnapshot(): KlipperPrinterSnapshot = KlipperPrinterSnapshot(
        profileId = "u1",
        name = "Snapmaker U1",
        moonrakerUrl = "http://192.168.1.167:7125",
        multiAceMode = "head",
        activeExtruderIndex = 1,
        activeAceGlobalSlot = 2,
        aceSlots = listOf(
            KlipperAceSlotSnapshot(0, 0, 0, "ACE 0", "ready", "PLA", "", "", "#FFFFFF", 210),
            KlipperAceSlotSnapshot(0, 1, 1, "ACE 0", "ready", "PETG", "", "", "#FF5722", 240),
            KlipperAceSlotSnapshot(0, 2, 2, "ACE 0", "loaded", "PLA", "", "", "#1E88E5", 210),
            KlipperAceSlotSnapshot(0, 3, 3, "ACE 0", "empty", "", "", "", null, null)
        ),
        toolheads = listOf(
            KlipperToolheadSnapshot(
                index = 0,
                label = "T0",
                material = "",
                subType = "",
                vendor = "",
                colorHex = null,
                temp = null,
                loaded = false,
                aceIndex = null,
                aceSlot = null,
                feeder = false,
                manual = false,
                channelState = "wait_insert"
            ),
            KlipperToolheadSnapshot(
                index = 1,
                label = "T1",
                material = "PLA",
                subType = "",
                vendor = "",
                colorHex = "#1E88E5",
                temp = 210,
                loaded = true,
                aceIndex = 0,
                aceSlot = 2,
                feeder = false,
                manual = false,
                channelState = "load_finish"
            ),
            KlipperToolheadSnapshot(
                index = 2,
                label = "T2",
                material = "PC",
                subType = "",
                vendor = "",
                colorHex = "#222222",
                temp = 270,
                loaded = true,
                aceIndex = null,
                aceSlot = null,
                feeder = true,
                manual = false,
                channelState = "load_finish"
            ),
            KlipperToolheadSnapshot(
                index = 3,
                label = "T3",
                material = "PLA",
                subType = "",
                vendor = "",
                colorHex = "#4CAF50",
                temp = 210,
                loaded = true,
                aceIndex = null,
                aceSlot = null,
                feeder = true,
                manual = false,
                channelState = "load_finish"
            )
        )
    )

    @Test
    fun autoSync_combinesAceSlotsAndExternalFeederHeads() {
        val targets = OrcaKlipperSync.buildTargetFilamentList(snapmakerMixedSnapshot(), FilamentSyncSource.AUTO)
        // 4 ACE slots + T2 (PC) + T3 (PLA); T0 is wait_insert & unloaded; T1 is backed by ACE0 slot 2
        assertEquals(6, targets.size)
        assertEquals("ACE 0 #1", targets[0].label)
        assertEquals("ACE 0 #3", targets[2].label)
        assertEquals("T2", targets[4].label)
        assertEquals("PC", targets[4].material)
        assertEquals("T3", targets[5].label)
        assertEquals("PLA", targets[5].material)
    }

    @Test
    fun hasFeederMap_excludesNonFeederAceHeadEvenWhenAceIndexIsNull() {
        val base = snapmakerMixedSnapshot().copy(
            hasFeederMap = true,
            toolheads = listOf(
                KlipperToolheadSnapshot(0, "T0", "", "", "", null, null, loaded = false, feeder = true, channelState = "wait_insert"),
                KlipperToolheadSnapshot(1, "T1", "PLA", "", "", "#FFFFFF", 210, loaded = true, aceIndex = null, aceSlot = null, feeder = false, manual = false, channelState = "preload_finish"),
                KlipperToolheadSnapshot(2, "T2", "PC", "", "", "#000000", 275, loaded = true, aceIndex = null, aceSlot = null, feeder = true, manual = false, channelState = "load_finish"),
                KlipperToolheadSnapshot(3, "T3", "PLA", "", "", "#14CC42", 210, loaded = true, aceIndex = null, aceSlot = null, feeder = true, manual = false, channelState = "load_finish")
            )
        )
        val targets = OrcaKlipperSync.buildTargetFilamentList(base, FilamentSyncSource.AUTO)
        assertEquals(6, targets.size)
        assertEquals(listOf("ACE 0 #1", "ACE 0 #2", "ACE 0 #3", "ACE 0 #4", "T2", "T3"), targets.map { it.label })
        assertEquals("PC", targets[4].material)
        assertEquals("PLA", targets[5].material)
    }

    @Test
    fun multiMode_ignoresNonFeederHeadsAndIncludesExplicitFeederOrManualHeads() {
        val base = snapmakerMixedSnapshot().copy(
            multiAceMode = "multi",
            toolheads = listOf(
                KlipperToolheadSnapshot(
                    index = 0,
                    label = "T0",
                    material = "PLA",
                    subType = "",
                    vendor = "",
                    colorHex = "#FFFFFF",
                    temp = 210,
                    loaded = true
                )
            )
        )
        val targets = OrcaKlipperSync.buildTargetFilamentList(base, FilamentSyncSource.AUTO)
        assertEquals(4, targets.size)

        val withManualOrFeeder = base.copy(
            hasFeederMap = true,
            toolheads = listOf(
                KlipperToolheadSnapshot(0, "T0", "PLA", "", "", "#FFFFFF", 210, loaded = true, feeder = false, manual = false),
                KlipperToolheadSnapshot(2, "T2", "PC", "", "", "#111111", 275, loaded = true, feeder = true, manual = false),
                KlipperToolheadSnapshot(3, "T3", "TPU", "", "", "#FF00AA", 220, loaded = true, feeder = false, manual = true)
            )
        )
        val combined = OrcaKlipperSync.buildTargetFilamentList(withManualOrFeeder, FilamentSyncSource.AUTO)
        assertEquals(6, combined.size)
        assertEquals(listOf("ACE 0 #1", "ACE 0 #2", "ACE 0 #3", "ACE 0 #4", "T2", "T3"), combined.map { it.label })
    }

    @Test
    fun headsSource_mapsToolheadsInOrder() {
        val targets = OrcaKlipperSync.buildTargetFilamentList(snapmakerMixedSnapshot(), FilamentSyncSource.HEADS)
        assertEquals(4, targets.size)
        assertEquals(listOf("T0", "T1", "T2", "T3"), targets.map { it.label })
        assertEquals("PC", targets[2].material)
    }

    @Test
    fun filamentSignature_changesOnWiringOrChannelStateChange() {
        val s1 = snapmakerMixedSnapshot()
        val s2 = s1.copy(
            toolheads = s1.toolheads.map {
                if (it.index == 2) it.copy(channelState = "unload_doing") else it
            }
        )
        assertNotEquals(OrcaKlipperSync.buildFilamentSignature(s1), OrcaKlipperSync.buildFilamentSignature(s2))
    }
}
