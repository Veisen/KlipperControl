package cz.klipper.klippercontrol.web

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.util.Base64

class WebOrcaSyncTest {

    private fun snapmakerState(mode: String = "head"): PrinterState = PrinterState(
        connected = true,
        multiAce = MultiAceOrchestrationState(
            detected = true,
            mode = mode,
            headFeederMap = mapOf(0 to true, 1 to false, 2 to true, 3 to true),
            headAceMap = mapOf(0 to 1, 1 to 0, 2 to 1, 3 to 3)
        ),
        aceUnitStates = listOf(
            AceUnitState(
                index = 0,
                slots = listOf(
                    AceSlotInfo(0, "ready", "PLA", "Basic", 0xFFFFFFFFL, "Generic"),
                    AceSlotInfo(1, "ready", "PETG", "Basic", 0xFF22A03CL, "Generic"),
                    AceSlotInfo(2, "ready", "PETG", "Basic", 0xFF000000L, "Generic"),
                    AceSlotInfo(3, "ready", "PETG", "Basic", 0xFFC8C8C8L, "Generic")
                )
            )
        ),
        toolheads = listOf(
            ToolheadState(0, "extruder", "T0", filamentLoaded = false, feeder = true, channelState = "wait_insert"),
            ToolheadState(1, "extruder1", "T1", filamentMaterial = "PLA", filamentColorHex = 0xFFFFFFFFL, filamentLoaded = true, feeder = false, channelState = "preload_finish"),
            ToolheadState(2, "extruder2", "T2", filamentMaterial = "PC", filamentColorHex = 0xFF000000L, filamentLoaded = true, feeder = true, channelState = "load_finish"),
            ToolheadState(3, "extruder3", "T3", filamentMaterial = "PLA", filamentColorHex = 0xFF14CC42L, filamentLoaded = true, feeder = true, channelState = "load_finish")
        )
    )

    @Test
    fun autoSync_combinesAceAndExternalFeederHeadsWithoutDuplicatingAceHead() {
        val (useAce, targets) = WebOrcaService.buildTargetFilaments(snapmakerState("head"), "auto")
        assertTrue(useAce)
        assertEquals(6, targets.size)
        assertEquals(listOf("PLA", "PETG", "PETG", "PETG", "PC", "PLA"), targets.map { it.material })
        assertEquals("#000000", targets[4].colorHex)
        assertEquals("#14CC42", targets[5].colorHex)
    }

    @Test
    fun autoSync_combinesAceAndExplicitFeederOrManualHeadsEvenInMultiMode() {
        val (useAce, targets) = WebOrcaService.buildTargetFilaments(snapmakerState("multi"), "auto")
        assertTrue(useAce)
        assertEquals(6, targets.size)
        assertEquals("PC", targets[4].material)
        assertEquals("PLA", targets[5].material)
    }

    @Test
    fun headsSource_mapsAllToolheadsInOrder() {
        val (useAce, targets) = WebOrcaService.buildTargetFilaments(snapmakerState("head"), "heads")
        assertFalse(useAce)
        assertEquals(4, targets.size)
        assertEquals("PC", targets[2].material)
        assertEquals("#14CC42", targets[3].colorHex)
    }

    @Test
    fun cloudHelpers_buildOauthUrlsAndSanitizeLoginCmd() {
        val rawCmd = JSONObject()
            .put("backend_url", "https://auth.orcaslicer.com")
            .put("apikey", "sb_publishable_test")
            .put(
                "pkce",
                JSONObject()
                    .put("code_challenge", "abcChallenge")
                    .put("code_challenge_method", "S256")
                    .put("redirect_uri", "http://localhost:41172/callback")
                    .put("state", "st123")
                    .put("code_verifier", "secret_verifier")
            )

        val urls = WebOrcaService.buildOauthUrls(rawCmd)
        val google = urls.getString("google")
        assertTrue(google.startsWith("https://auth.orcaslicer.com/auth/v1/authorize?provider=google"))
        assertTrue(google.contains("code_challenge=abcChallenge"))
        assertTrue(google.contains("orca_state%3Dst123"))

        val sanitized = WebOrcaService.sanitizeLoginCmd(rawCmd)!!
        assertFalse(sanitized.getJSONObject("pkce").has("code_verifier"))
        assertTrue(rawCmd.getJSONObject("pkce").has("code_verifier"))
    }

    @Test
    fun cloudHelpers_parseQueryParamsAndDecodeJwt() {
        val params = WebOrcaService.parseQueryParams("orca_state=s1%202&code=xyz-123")
        assertEquals("s1 2", params["orca_state"])
        assertEquals("xyz-123", params["code"])

        val header = Base64.getUrlEncoder().withoutPadding().encodeToString("""{"alg":"HS256"}""".toByteArray(StandardCharsets.UTF_8))
        val payload = Base64.getUrlEncoder().withoutPadding().encodeToString("""{"aal":"aal1","sub":"u1"}""".toByteArray(StandardCharsets.UTF_8))
        val decoded = WebOrcaService.decodeJwtPayload("$header.$payload.sig")!!
        assertEquals("aal1", decoded.getString("aal"))
        assertEquals("u1", decoded.getString("sub"))
    }
}
