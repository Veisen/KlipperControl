package cz.klipper.klippercontrol.slicer.profiles

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OrcaProfileResolverTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun resolveProfile_threeLevelInheritance_mergesAndParsesSummary() = runBlocking {
        val mockResponses = mapOf(
            "https://mock/Voron.json" to """
                {
                  "name": "Voron",
                  "version": "02.02.00.01",
                  "description": "Voron profiles",
                  "machine_list": [
                    { "name": "Voron 2.4 300 0.4 nozzle", "sub_path": "machine/Voron 2.4 300 0.4 nozzle.json" }
                  ],
                  "process_list": [
                    { "name": "fdm_process_common", "sub_path": "process/fdm_process_common.json", "instantiation": "false" },
                    { "name": "fdm_process_voron_common", "sub_path": "process/fdm_process_voron_common.json", "instantiation": "false" },
                    { "name": "0.20mm Standard @Voron", "sub_path": "process/0.20mm Standard @Voron.json", "instantiation": "true" }
                  ],
                  "filament_list": []
                }
            """.trimIndent(),
            "https://mock/Voron/process/fdm_process_common.json" to """
                {
                  "name": "fdm_process_common",
                  "instantiation": "false",
                  "layer_height": "0.2",
                  "wall_loops": "2",
                  "top_shell_layers": "4",
                  "bottom_shell_layers": "3",
                  "sparse_infill_density": "15%",
                  "sparse_infill_pattern": "grid",
                  "enable_support": "0",
                  "support_type": "normal(auto)",
                  "travel_speed": "300"
                }
            """.trimIndent(),
            "https://mock/Voron/process/fdm_process_voron_common.json" to """
                {
                  "name": "fdm_process_voron_common",
                  "inherits": "fdm_process_common",
                  "instantiation": "false",
                  "outer_wall_speed": "180",
                  "inner_wall_speed": "250",
                  "travel_speed": "450",
                  "sparse_infill_pattern": "gyroid"
                }
            """.trimIndent(),
            "https://mock/Voron/process/0.20mm%20Standard%20%40Voron.json" to """
                {
                  "name": "0.20mm Standard @Voron",
                  "inherits": "fdm_process_voron_common",
                  "instantiation": "true",
                  "wall_loops": "3",
                  "enable_support": "1",
                  "support_type": "tree(auto)",
                  "brim_width": "5"
                }
            """.trimIndent()
        )

        val repo = OrcaGitHubProfileRepository(
            cacheDir = tempFolder.newFolder("cache1"),
            rawBaseUrl = "https://mock",
            httpFetcher = { url ->
                mockResponses[url] ?: error("Unexpected mock URL: $url")
            }
        )

        val bundle = repo.fetchVendorBundle("Voron").getOrThrow()
        assertEquals(3, bundle.processes.size)
        assertTrue(bundle.processes[0].isLikelyBaseTemplate)
        assertFalse(bundle.processes[2].isLikelyBaseTemplate)

        val resolved = repo.resolveProfile("Voron", bundle.processes[2]).getOrThrow()
        assertEquals(
            listOf("fdm_process_common", "fdm_process_voron_common", "0.20mm Standard @Voron"),
            resolved.inheritanceChain
        )
        assertTrue(resolved.instantiation)

        val summary = resolved.toProcessSummary()
        assertEquals(0.20f, summary.layerHeight ?: 0f, 0.001f)
        assertEquals(3, summary.wallLoops)
        assertEquals(4, summary.topShellLayers)
        assertEquals(3, summary.bottomShellLayers)
        assertEquals(0.15f, summary.sparseInfillDensity ?: 0f, 0.001f)
        assertEquals("gyroid", summary.sparseInfillPattern)
        assertEquals(180f, summary.printSpeed ?: 0f, 0.1f)
        assertEquals(450f, summary.travelSpeed ?: 0f, 0.1f)
        assertEquals(true, summary.enableSupport)
        assertEquals("tree", summary.supportType)
        assertEquals(5f, summary.brimWidth ?: 0f, 0.1f)
    }

    @Test
    fun resolveProfile_crossVendorFilamentAndMachineArea() = runBlocking {
        val mockResponses = mapOf(
            "https://mock/Custom.json" to """
                {
                  "name": "Custom",
                  "machine_list": [
                    { "name": "Voron 2.4 300", "sub_path": "machine/Voron 2.4 300.json" }
                  ],
                  "process_list": [],
                  "filament_list": [
                    { "name": "My Rapid PLA @Custom", "sub_path": "filament/My Rapid PLA.json" }
                  ]
                }
            """.trimIndent(),
            "https://mock/OrcaFilamentLibrary.json" to """
                {
                  "name": "OrcaFilamentLibrary",
                  "machine_list": [],
                  "process_list": [],
                  "filament_list": [
                    { "name": "fdm_filament_pla", "sub_path": "filament/fdm_filament_pla.json" }
                  ]
                }
            """.trimIndent(),
            "https://mock/OrcaFilamentLibrary/filament/fdm_filament_common.json" to """
                {
                  "name": "fdm_filament_common",
                  "instantiation": "false",
                  "fan_min_speed": ["35"],
                  "fan_max_speed": ["100"],
                  "slow_down_layer_time": ["6"]
                }
            """.trimIndent(),
            "https://mock/OrcaFilamentLibrary/filament/fdm_filament_pla.json" to """
                {
                  "name": "fdm_filament_pla",
                  "inherits": "fdm_filament_common",
                  "instantiation": "false",
                  "filament_type": ["PLA"],
                  "nozzle_temperature": ["220"],
                  "hot_plate_temp": ["55"],
                  "filament_flow_ratio": ["0.98"],
                  "filament_max_volumetric_speed": ["15"]
                }
            """.trimIndent(),
            "https://mock/Custom/filament/My%20Rapid%20PLA.json" to """
                {
                  "name": "My Rapid PLA @Custom",
                  "inherits": "fdm_filament_pla",
                  "instantiation": "true",
                  "nozzle_temperature": ["225"],
                  "filament_max_volumetric_speed": ["24"],
                  "enable_pressure_advance": ["1"],
                  "pressure_advance": ["0.032"]
                }
            """.trimIndent(),
            "https://mock/Custom/machine/Voron%202.4%20300.json" to """
                {
                  "name": "Voron 2.4 300",
                  "instantiation": "true",
                  "printable_area": ["0x0", "300x0", "300x300", "0x300"],
                  "printable_height": "275",
                  "nozzle_diameter": ["0.4"],
                  "retraction_length": ["0.8"],
                  "retraction_speed": ["40"]
                }
            """.trimIndent()
        )

        val repo = OrcaGitHubProfileRepository(
            cacheDir = tempFolder.newFolder("cache2"),
            rawBaseUrl = "https://mock",
            httpFetcher = { url -> mockResponses[url] ?: error("404: $url") }
        )

        val customBundle = repo.fetchVendorBundle("Custom").getOrThrow()
        val filamentResolved = repo.resolveProfile("Custom", customBundle.filaments.first()).getOrThrow()
        assertEquals(
            listOf("fdm_filament_common", "fdm_filament_pla", "My Rapid PLA @Custom"),
            filamentResolved.inheritanceChain
        )
        val fSummary = filamentResolved.toFilamentSummary()
        assertEquals("PLA", fSummary.filamentType)
        assertEquals(225, fSummary.nozzleTemp)
        assertEquals(55, fSummary.bedTemp)
        assertEquals(0.98f, fSummary.flowRatio ?: 0f, 0.001f)
        assertEquals(24f, fSummary.maxVolumetricSpeed ?: 0f, 0.01f)
        assertEquals(true, fSummary.enablePressureAdvance)
        assertEquals(0.032f, fSummary.pressureAdvance ?: 0f, 0.0001f)
        assertEquals(35, fSummary.fanMinSpeed)
        assertEquals(100, fSummary.fanMaxSpeed)

        // Machine bed parsing
        val machineResolved = repo.resolveProfile("Custom", customBundle.machines.first()).getOrThrow()
        val mSummary = machineResolved.toMachineSummary()
        assertEquals(300f, mSummary.bedWidth, 0.1f)
        assertEquals(300f, mSummary.bedDepth, 0.1f)
        assertEquals(275f, mSummary.maxPrintHeight, 0.1f)
        assertEquals(0.4f, mSummary.nozzleDiameter, 0.01f)

        // Persistence round-trip
        repo.saveResolvedProfile(filamentResolved).getOrThrow()
        val saved = repo.listSavedProfiles()
        assertEquals(1, saved.size)
        assertEquals("My Rapid PLA @Custom", saved.first().name)
        assertEquals(225, saved.first().toFilamentSummary().nozzleTemp)
        assertTrue(repo.deleteSavedProfile(filamentResolved))
        assertTrue(repo.listSavedProfiles().isEmpty())
    }

    @Test
    fun resolveProfile_circularInheritance_returnsFailure() = runBlocking {
        val mockResponses = mapOf(
            "https://mock/Custom.json" to """
                {
                  "name": "Custom",
                  "machine_list": [],
                  "process_list": [
                    { "name": "PresetA", "sub_path": "process/a.json" },
                    { "name": "PresetB", "sub_path": "process/b.json" }
                  ],
                  "filament_list": []
                }
            """.trimIndent(),
            "https://mock/Custom/process/a.json" to """{ "name": "PresetA", "inherits": "PresetB" }""",
            "https://mock/Custom/process/b.json" to """{ "name": "PresetB", "inherits": "PresetA" }"""
        )

        val repo = OrcaGitHubProfileRepository(
            cacheDir = tempFolder.newFolder("cache3"),
            rawBaseUrl = "https://mock",
            httpFetcher = { url -> mockResponses[url] ?: error("404: $url") }
        )

        val bundle = repo.fetchVendorBundle("Custom").getOrThrow()
        val result = repo.resolveProfile("Custom", bundle.processes.first())
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("Circular", ignoreCase = true) == true)
    }
}
