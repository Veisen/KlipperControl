package cz.klipper.klippercontrol.web

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class WebMultiAcePreflightTest {

    @Test
    fun deltaE_computesExactZeroForIdenticalAndLargeForContrast() {
        assertEquals(0.0, WebMultiAcePreflight.deltaE("#FF0000", "#FF0000"), 1e-6)
        assertEquals(0.0, WebMultiAcePreflight.deltaE("#112233", "#112233"), 1e-6)
        val bw = WebMultiAcePreflight.deltaE("#000000", "#FFFFFF")
        assertTrue("Expected B/W deltaE > 90, got $bw", bw > 90.0)
        val closeBlue = WebMultiAcePreflight.deltaE("#1E88E5", "#2196F3")
        assertTrue("Expected close blue deltaE <= 25, got $closeBlue", closeBlue <= 25.0)
    }

    @Test
    fun colourOk_respectsToleranceModes() {
        assertTrue(WebMultiAcePreflight.colourOk("#1E88E5", "#1E88E5", "exact").first)
        assertFalse(WebMultiAcePreflight.colourOk("#1E88E5", "#2196F3", "exact").first)
        assertTrue(WebMultiAcePreflight.colourOk("#1E88E5", "#2196F3", "near").first)
        assertFalse(WebMultiAcePreflight.colourOk("#FF0000", "#00FF00", "near").first)
        assertTrue(WebMultiAcePreflight.colourOk("#FF0000", "#00FF00", "material").first)
    }

    @Test
    fun preparedName_and_refuseStagedReprint() {
        val out = WebMultiAcePreflight.preparedName("benchy.gcode")
        assertTrue(Regex("^benchy-u1ma-[a-f0-9]{16}\\.gcode$").matches(out))

        assertThrows(PreflightException::class.java) {
            WebMultiAcePreflight.refuseStagedReprint(out)
        }
        assertThrows(PreflightException::class.java) {
            WebMultiAcePreflight.refuseStagedReprint("/gcodes/sub/$out")
        }
        WebMultiAcePreflight.refuseStagedReprint("benchy.gcode")
    }

    @Test
    fun resetMapScript_containsResetAndGcodeScript() {
        val script = WebMultiAcePreflight.resetMapScript()
        assertTrue(script.contains("SET_PRINT_EXTRUDER_MAP CONFIG_EXTRUDER=0 MAP_EXTRUDER=0"))
        assertTrue(script.contains("SET_PRINT_EXTRUDER_MAP CONFIG_EXTRUDER=3 MAP_EXTRUDER=3"))
    }

    private fun sampleHeadLiveJson(): JSONObject = JSONObject().apply {
        put("head_ctx", JSONObject().apply {
            put("mode", "head")
            put("max_copies", 1)
            put("connected_aces", JSONArray().put(0))
            put("head_nozzles", JSONObject().apply {
                put("0", 0.4); put("1", 0.4); put("2", 0.4); put("3", 0.4)
            })
            put("head_ace", JSONObject().apply {
                put("0", 0); put("1", 0)
            })
            put("head_nozzle_types", JSONObject().apply {
                put("0", "standard"); put("1", "standard"); put("2", "standard"); put("3", "standard")
            })
            put("head_source", JSONObject().apply {
                put("1", JSONObject().apply { put("ace_index", 0); put("slot", 2) })
            })
            put("feeders", JSONArray().apply {
                put(JSONObject().apply { put("head", 2); put("material", "PC") })
            })
        })
        put("live_slots", JSONArray().apply {
            put(JSONObject().apply { put("ace", 0); put("slot", 0); put("material", "PLA"); put("color", "#FFFFFF"); put("name", "White PLA") })
            put(JSONObject().apply { put("ace", 0); put("slot", 2); put("material", "PETG"); put("color", "#1E88E5"); put("name", "Blue PETG") })
        })
    }

    private fun sampleHeadReport(t0Mat: String = "PLA", t0Hex: String = "#FFFFFF", t1Mat: String = "PC", t1Hex: String = "#111111"): JSONObject = JSONObject().apply {
        put("head_mode", true)
        put("topology", "head")
        put("filename", "test_part.gcode")
        put("token", "0123456789abcdef0123456789abcdef")
        put("nozzles", JSONObject().apply { put("0", 0.4); put("1", 0.4) })
        put("slicer_colors", JSONArray().apply {
            put(JSONObject().apply { put("t", 0); put("material", t0Mat); put("hex", t0Hex); put("name", t0Mat) })
            put(JSONObject().apply { put("t", 1); put("material", t1Mat); put("hex", t1Hex); put("name", t1Mat) })
        })
        put("targets", JSONArray().apply {
            put(JSONObject().apply {
                put("id", "slot-0-0"); put("kind", "ace"); put("ace", 0); put("slot", 0); put("head", 0)
                put("material", "PLA"); put("color", "#FFFFFF"); put("name", "White PLA")
            })
            put(JSONObject().apply {
                put("id", "slot-0-2"); put("kind", "ace"); put("ace", 0); put("slot", 2); put("head", 1)
                put("material", "PETG"); put("color", "#1E88E5"); put("name", "Blue PETG")
            })
            put(JSONObject().apply {
                put("id", "feeder-2"); put("kind", "pin"); put("head", 2)
                put("material", "PC"); put("color", "#111111"); put("name", "Black PC")
            })
        })
        put("plans", JSONObject().apply {
            put("loadout", JSONObject().apply {
                put("feasible", true)
                put("mapping", JSONArray().apply {
                    put(JSONObject().apply { put("t", 0); put("target_id", "slot-0-0"); put("tier", "exact") })
                    put(JSONObject().apply { put("t", 1); put("target_id", "feeder-2"); put("tier", "exact") })
                })
            })
        })
    }

    @Test
    fun planHead_matchesAceAndFeeder_and_rejectsMismatch() {
        val live = WebMultiAcePreflight.parseLiveSnapshot(sampleHeadLiveJson())
        val report = sampleHeadReport()
        val (assignment, plan) = WebMultiAcePreflight.planHead(report, live, tolerance = "exact")
        assertEquals("loadout", plan)
        assertEquals("slot-0-0", assignment["0"])
        assertEquals("feeder-2", assignment["1"])

        val badReport = sampleHeadReport(t0Mat = "ABS", t0Hex = "#FFFFFF")
        assertThrows(PreflightMismatchException::class.java) {
            WebMultiAcePreflight.planHead(badReport, live, tolerance = "exact")
        }
    }

    @Test
    fun planMulti_matchesAndHonorsTolerance() {
        val liveJson = JSONObject().apply {
            put("head_ctx", JSONObject().apply {
                put("mode", "multi")
                put("connected_aces", JSONArray().put(0))
            })
            put("live_slots", JSONArray().apply {
                put(JSONObject().apply { put("ace", 0); put("slot", 0); put("material", "PLA"); put("color", "#1E88E5") })
            })
        }
        val live = WebMultiAcePreflight.parseLiveSnapshot(liveJson)
        val report = JSONObject().apply {
            put("token", "0123456789abcdef0123456789abcdef")
            put("slicer_colors", JSONArray().apply {
                put(JSONObject().apply { put("t", 0); put("material", "PLA"); put("hex", "#2196F3") })
            })
        }
        assertThrows(PreflightMismatchException::class.java) {
            WebMultiAcePreflight.planMulti(report, live, tolerance = "exact")
        }
        val (remap, plan) = WebMultiAcePreflight.planMulti(report, live, tolerance = "near")
        assertEquals("slicer", plan)
        assertEquals(0, remap["0"])
    }

    @Test
    fun buildPickerModel_exposesPlansDefaultsAndLoadedStars() {
        val live = WebMultiAcePreflight.parseLiveSnapshot(sampleHeadLiveJson())
        val picker = WebMultiAcePreflight.buildPickerModel(sampleHeadReport(), live, reason = "manual mode")
        assertEquals("head", picker.mode)
        assertEquals(2, picker.filaments.size)
        assertEquals(3, picker.targets.size)
        assertTrue(picker.targets.first { it.id == "slot-0-2" }.loaded)
        assertTrue(picker.targets.first { it.id == "feeder-2" }.loaded)
        assertFalse(picker.targets.first { it.id == "slot-0-0" }.loaded)
        assertEquals("slot-0-0", picker.defaults["0"])
        assertEquals("feeder-2", picker.defaults["1"])
    }

    @Test
    fun webConfig_roundTripsPreflightFields() {
        val cfg = WebConfig(
            multiacePreflight = true,
            multiaceSelect = "on_mismatch",
            multiaceTolerance = "near"
        )
        val json = WebConfigStore.toJson(cfg)
        val parsed = WebConfigStore.parseJson(json, applyExternalStores = false).getOrThrow()
        assertTrue(parsed.multiacePreflight)
        assertEquals("on_mismatch", parsed.multiaceSelect)
        assertEquals("near", parsed.multiaceTolerance)
    }
}
