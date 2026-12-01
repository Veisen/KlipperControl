package cz.klipper.klippercontrol.slicer.profiles

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class OrcaCliSlicerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun calibrationCubeStl_parsesBinaryAndAsciiCleanly() {
        val dir = tempFolder.newFolder("stl")
        val cube = SimpleStlParser.writeCalibrationCubeStl(dir, 20f)
        val mesh = SimpleStlParser.parseFile(cube)
        assertNotNull(mesh)
        mesh!!
        assertEquals(12, mesh.triangleCount)
        assertEquals(20f, mesh.sizeX, 0.01f)
        assertEquals(20f, mesh.sizeY, 0.01f)
        assertEquals(20f, mesh.sizeZ, 0.01f)
        assertEquals(0f, mesh.minZ, 0.001f)

        val ascii = """
            solid tri
              facet normal 0 0 1
                outer loop
                  vertex 0 0 5
                  vertex 10 0 5
                  vertex 0 15 5
                endloop
              endfacet
            endsolid tri
        """.trimIndent().toByteArray()
        val asciiMesh = SimpleStlParser.parseBytes(ascii)
        assertNotNull(asciiMesh)
        assertEquals(1, asciiMesh!!.triangleCount)
        assertEquals(10f, asciiMesh.sizeX, 0.01f)
        assertEquals(15f, asciiMesh.sizeY, 0.01f)
    }

    @Test
    fun resolveSlots_multiAceAndPostProcess_behavesCorrectly() {
        val snapshot = OrcaHardwareSnapshot(
            printerName = "KlipperACE",
            bedMinX = 0f,
            bedMinY = 0f,
            bedMaxX = 250f,
            bedMaxY = 250f,
            hasMultiAce = true,
            hasChangeToolMacro = true,
            toolheads = listOf(
                OrcaSyncedToolhead(0, "extruder", "T0", 25.0, 0.0, 0.042, "PETG", null, null, null, 240, true)
            ),
            aceUnits = listOf(
                OrcaSyncedAceUnit(
                    index = 0,
                    label = "ACE 1",
                    connected = true,
                    slots = listOf(
                        OrcaSyncedAceSlot(0, 0, "ready", "PLA", "", 0xFF1E88E5L, "Prusament", 215),
                        OrcaSyncedAceSlot(0, 1, "ready", "PETG", "", 0xFFE53935L, "Prusament", 240)
                    )
                )
            )
        )
        assertEquals(OrcaFeedMode.MULTI_ACE, snapshot.feedMode)
        val slots = OrcaPrinterSync.resolveSlots(snapshot)
        assertEquals(2, slots.size)
        assertEquals("ACE_CHANGE_TOOL TOOL=0", slots[0].toolCommand)
        assertEquals("PETG", slots[1].material)

        val rawGcode = """
            G28
            T0
            M104 S215 T0
            G1 X10 Y10 E1.0
            M104 S115 T0
            T1
            M104 S240 T1
            M104 S0
        """.trimIndent()
        val post = OrcaPrinterSync.postProcessKlipperGcode(
            rawGcode = rawGcode,
            feedMode = OrcaFeedMode.MULTI_ACE,
            slots = slots,
            useAceChangeToolMacro = true
        )
        assertTrue(post.contains("ACE_CHANGE_TOOL TOOL=0"))
        assertTrue(post.contains("ACE_CHANGE_TOOL TOOL=1"))
        assertTrue(post.contains("stripped single-nozzle standby cool-down: M104 S115 T0"))
        assertTrue(post.contains("M104 S240"))
        assertTrue(post.contains("M104 S0"))
    }

    @Test
    fun exportCliConfigs_writesValidJsonFiles() {
        val cfgDir = tempFolder.newFolder("cfg")
        val snapshot = OrcaHardwareSnapshot(
            printerName = "Voron",
            bedMinX = 0f,
            bedMinY = 0f,
            bedMaxX = 300f,
            bedMaxY = 300f,
            maxPrintHeight = 280f
        )
        val slots = listOf(
            OrcaFilamentSlot(0, "T0", "T0", "PETG", "", 0xFF00AAFFL, 242, 80, 0.96f, 0.035f, 16f, true),
            OrcaFilamentSlot(1, "T1", "T1", "PLA", "", 0xFFFF5500L, 215, 60, 0.98f, 0.040f, 21f, true)
        )
        val settings = OrcaJobSettings(
            layerHeight = 0.16f,
            fillDensity = 0.20f,
            supportEnabled = true,
            supportType = "tree",
            brimWidth = 5f
        )
        val exported = OrcaCliSlicer.exportCliConfigs(
            configDir = cfgDir,
            snapshot = snapshot,
            slots = slots,
            settings = settings,
            multiExtruderActive = true
        )
        assertTrue(exported.machineJsonFile.exists())
        assertTrue(exported.processJsonFile.exists())
        assertEquals(2, exported.filamentJsonFiles.size)

        val mJson = JSONObject(exported.machineJsonFile.readText())
        assertEquals("klipper", mJson.getString("gcode_flavor"))
        assertEquals(2, mJson.getJSONArray("nozzle_diameter").length())

        val pJson = JSONObject(exported.processJsonFile.readText())
        assertEquals("0.16", pJson.getString("layer_height"))
        assertEquals("20%", pJson.getString("sparse_infill_density"))
        assertEquals("tree(auto)", pJson.getString("support_type"))

        val f0Json = JSONObject(exported.filamentJsonFiles[0].readText())
        assertEquals("PETG", f0Json.getJSONArray("filament_type").getString(0))
        assertEquals("80", f0Json.getJSONArray("hot_plate_temp").getString(0))
    }

    @Test
    fun parseGcodeMetadata_extractsStats() {
        val dir = tempFolder.newFolder("gc")
        val gcode = File(dir, "test.gcode")
        gcode.writeText(
            """
            ; generated by OrcaSlicer
            ; total layers count = 100
            ; total_layer_number: 100
            ; filament used [mm] = 1234.5, 500.0
            ; filament used [g] = 3.7, 1.5
            ; estimated printing time (normal mode) = 24m 15s
            G28
            """.trimIndent()
        )
        val meta = OrcaCliSlicer.parseGcodeMetadata(gcode)
        assertEquals(100, meta.totalLayers)
        assertEquals("24m 15s", meta.estimatedTimeText)
        assertEquals(5.2, meta.filamentGrams, 0.01)
        assertEquals(1734.5, meta.filamentMm, 0.1)
    }

    @Test
    fun objAnd3mfParsers_extractValidCenteredMesh() {
        val objText = """
            v 0 0 2
            v 10 0 2
            v 10 20 2
            v 0 20 2
            f 1 2 3 4
        """.trimIndent().toByteArray()
        val objMesh = SimpleStlParser.parseAnyModelBytes("quad.obj", objText)
        assertNotNull(objMesh)
        assertEquals(2, objMesh!!.triangleCount)
        assertEquals(10f, objMesh.sizeX, 0.01f)
        assertEquals(20f, objMesh.sizeY, 0.01f)
        assertEquals(0f, objMesh.minZ, 0.001f)

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("3D/3dmodel.model"))
            zos.write(
                """
                <model xmlns="http://schemas.microsoft.com/3dmanufacturing/core/2015/02">
                  <resources>
                    <object id="1" type="model">
                      <mesh>
                        <vertices>
                          <vertex x="0" y="0" z="5"/>
                          <vertex x="12" y="0" z="5"/>
                          <vertex x="0" y="8" z="15"/>
                        </vertices>
                        <triangles>
                          <triangle v1="0" v2="1" v3="2"/>
                        </triangles>
                      </mesh>
                    </object>
                  </resources>
                </model>
                """.trimIndent().toByteArray()
            )
            zos.closeEntry()
        }
        val mfMesh = SimpleStlParser.parseAnyModelBytes("part.3mf", baos.toByteArray())
        assertNotNull(mfMesh)
        assertEquals(1, mfMesh!!.triangleCount)
        assertEquals(12f, mfMesh.sizeX, 0.01f)
        assertEquals(8f, mfMesh.sizeY, 0.01f)
        assertEquals(10f, mfMesh.sizeZ, 0.01f)
    }

    @Test
    fun presetStore_persistsPresetsAndLastByPrinter() {
        val storeFile = File(tempFolder.newFolder("presets"), "slicer_presets.json")
        val store = OrcaPresetStore(storeFile)
        val settings = OrcaJobSettings(
            layerHeight = 0.16f,
            wallGenerator = "arachne",
            seamPosition = "random",
            ironingType = "top",
            zHop = 0.6f,
            printSpeed = 240f
        )
        store.upsertPreset(OrcaSlicerPreset(id = "p1", name = "Fast PETG", printerKey = "voron", settings = settings))
        store.saveLastForPrinter("voron", settings)

        val loaded = store.load()
        assertEquals(1, loaded.presets.size)
        assertEquals("Fast PETG", loaded.presets[0].name)
        assertEquals("arachne", loaded.presets[0].settings.wallGenerator)
        assertEquals("top", loaded.lastByPrinter["voron"]?.ironingType)
        assertEquals(0.6f, loaded.lastByPrinter["voron"]?.zHop ?: 0f, 0.001f)
    }

    @Test
    fun realOrcaSlicerCli_slicesCalibrationCube_whenInstalled() {
        val bin = OrcaCliSlicer.detectOrcaSlicerBinary() ?: return
        val work = tempFolder.newFolder("orca_real")
        val cube = SimpleStlParser.writeCalibrationCubeStl(work, 20f)
        val snapshot = OrcaHardwareSnapshot(
            printerName = "TestKlipper",
            bedMinX = 0f,
            bedMinY = 0f,
            bedMaxX = 250f,
            bedMaxY = 250f,
            maxPrintHeight = 250f
        )
        val slots = OrcaPrinterSync.resolveSlots(snapshot)
        val res = OrcaCliSlicer.sliceModel(
            binary = bin,
            request = OrcaCliSliceRequest(
                modelFile = cube,
                outputDir = File(work, "slice_out"),
                snapshot = snapshot,
                slots = slots,
                settings = OrcaJobSettings(
                    wallGenerator = "arachne",
                    seamPosition = "random",
                    ironingType = "top",
                    zHop = 0.6f,
                    labelObjects = true
                ),
                copies = 2,
                mirrorX = true,
                multiExtruderActive = false
            )
        )
        assertTrue("Expected real OrcaSlicer CLI slice to succeed: ${res.error}", res.success)
        assertNotNull(res.gcodeFile)
        assertTrue((res.gcodeFile?.length() ?: 0L) > 1000L)
        assertTrue("Expected 100 layers, got ${res.totalLayers}", res.totalLayers >= 95)
        assertTrue("Expected >0g filament, got ${res.filamentGrams}", res.filamentGrams > 0.0)
    }
}
