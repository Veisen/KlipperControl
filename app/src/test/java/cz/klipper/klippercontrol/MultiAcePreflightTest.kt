package cz.klipper.klippercontrol

import org.junit.Assert.*
import org.junit.Test

class MultiAcePreflightTest {

    @Test
    fun enabled_checksFlagAndMode() {
        assertFalse(MultiAcePreflight.enabled(false, "head"))
        assertTrue(MultiAcePreflight.enabled(true, "head"))
        assertTrue(MultiAcePreflight.enabled(true, "multi"))
        assertFalse(MultiAcePreflight.enabled(true, ""))
        assertFalse(MultiAcePreflight.enabled(true, "off"))
    }

    @Test
    fun deltaE_and_colourOk_workAsExpected() {
        assertEquals(0.0, MultiAcePreflight.deltaE("#FF0000", "#FF0000"), 1e-6)
        assertTrue(MultiAcePreflight.colourOk("#1E88E5", "#2196F3", "near").first)
        assertFalse(MultiAcePreflight.colourOk("#1E88E5", "#2196F3", "exact").first)
        assertTrue(MultiAcePreflight.colourOk("#FF0000", "#00FF00", "material").first)
    }

    @Test
    fun preparedName_and_refuseStagedReprint_workAsExpected() {
        val out = MultiAcePreflight.preparedName("part.gcode")
        assertTrue(Regex("^part-u1ma-[a-f0-9]{16}\\.gcode$").matches(out))
        assertThrows(PreflightException::class.java) {
            MultiAcePreflight.refuseStagedReprint(out)
        }
        MultiAcePreflight.refuseStagedReprint("part.gcode")
        assertTrue(MultiAcePreflight.resetMapScript().contains("SET_PRINT_EXTRUDER_MAP CONFIG_EXTRUDER=0 MAP_EXTRUDER=0"))
    }
}
