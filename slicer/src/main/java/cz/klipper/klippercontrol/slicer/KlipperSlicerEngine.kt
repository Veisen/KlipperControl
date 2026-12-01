package cz.klipper.klippercontrol.slicer

import android.util.Log
import com.u1.slicer.NativeLibrary
import com.u1.slicer.data.ModelInfo
import com.u1.slicer.data.SliceConfig
import com.u1.slicer.data.SliceResult
import com.u1.slicer.viewer.NativePreviewMesh
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class SlicerObjectSummary(
    val objectIndex: Int,
    val name: String,
    val volumeCount: Int,
    val assignedSlot: Int // 1-based Orca convention
)

data class SlicerLoadedModel(
    val workFile: File,
    val modelInfo: ModelInfo,
    val objects: List<SlicerObjectSummary>,
    val plateCount: Int
)

object KlipperSlicerEngine {

    private val native: NativeLibrary? by lazy {
        if (NativeLibrary.isLoaded) NativeLibrary() else null
    }

    val isAvailable: Boolean
        get() = NativeLibrary.isLoaded && native != null

    val loadError: String?
        get() = NativeLibrary.loadError

    fun getCoreVersion(): String {
        val lib = native ?: return "Nativní slicer nedostupný (${loadError ?: "neznámá chyba"})"
        return try {
            lib.getCoreVersion()
        } catch (t: Throwable) {
            "Chyba jádra: ${t.message}"
        }
    }

    suspend fun loadModel(
        sourceFile: File,
        workDir: File,
        plateIndex: Int = -1
    ): Result<SlicerLoadedModel> = withContext(Dispatchers.IO) {
        val lib = native ?: return@withContext Result.failure(
            IllegalStateException("Nativní Orca engine není načten (${loadError ?: "unsupported ABI"})")
        )
        NativeLibrary.previewMutex.withLock {
            try {
                workDir.mkdirs()
                val ext = sourceFile.extension.lowercase().ifBlank { "stl" }
                val workFile = File(workDir, "active_model.$ext")
                if (sourceFile.absolutePath != workFile.absolutePath) {
                    sourceFile.copyTo(workFile, overwrite = true)
                }

                lib.clearModel()
                val loaded = if (plateIndex >= 0 && ext == "3mf") {
                    lib.loadModelForPlate(workFile.absolutePath, plateIndex)
                } else {
                    lib.loadModel(workFile.absolutePath)
                }
                if (!loaded) {
                    return@withContext Result.failure(
                        IllegalStateException("Nepodařilo se načíst model ${sourceFile.name}")
                    )
                }

                val info = lib.getModelInfo()
                    ?: return@withContext Result.failure(
                        IllegalStateException("Model byl načten, ale nepodařilo se přečíst metadata.")
                    )

                val objCount = lib.nativeGetObjectCount().coerceAtLeast(0)
                val objects = (0 until objCount).map { idx ->
                    val volCount = lib.nativeGetVolumeCount(idx).coerceAtLeast(1)
                    val objName = lib.nativeGetObjectName(idx).orEmpty().ifBlank { "Objekt ${idx + 1}" }
                    val slot = lib.nativeGetVolumeExtruder(idx, 0).coerceAtLeast(1)
                    SlicerObjectSummary(
                        objectIndex = idx,
                        name = objName,
                        volumeCount = volCount,
                        assignedSlot = slot
                    )
                }
                val plates = lib.nativeGetPlateCount().coerceAtLeast(1)

                Result.success(
                    SlicerLoadedModel(
                        workFile = workFile,
                        modelInfo = info,
                        objects = objects,
                        plateCount = plates
                    )
                )
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }
    }

    suspend fun setObjectSlot(objectIndex: Int, oneBasedSlot: Int): Boolean = withContext(Dispatchers.IO) {
        val lib = native ?: return@withContext false
        NativeLibrary.previewMutex.withLock {
            val volCount = lib.nativeGetVolumeCount(objectIndex).coerceAtLeast(0)
            var ok = true
            for (v in 0 until volCount) {
                ok = ok && lib.nativeSetVolumeExtruder(objectIndex, v, oneBasedSlot.coerceAtLeast(1))
            }
            ok
        }
    }

    suspend fun centerOnBed(
        modelInfo: ModelInfo,
        bedMinX: Float,
        bedMinY: Float,
        bedWidth: Float,
        bedDepth: Float
    ): Boolean = withContext(Dispatchers.IO) {
        val lib = native ?: return@withContext false
        NativeLibrary.previewMutex.withLock {
            val count = lib.nativeGetObjectCount().coerceAtLeast(1)
            val cx = (bedMinX + (bedWidth - modelInfo.sizeX) / 2f).coerceAtLeast(bedMinX + 1f)
            val cy = (bedMinY + (bedDepth - modelInfo.sizeY) / 2f).coerceAtLeast(bedMinY + 1f)
            if (count <= 1) {
                lib.setModelInstances(floatArrayOf(cx, cy))
            } else {
                val boxes = lib.getObjectBoundingBoxes()
                val positions = FloatArray(count * 2)
                var cursorX = bedMinX + 15f
                var cursorY = bedMinY + 15f
                var rowMaxY = 0f
                for (i in 0 until count) {
                    val sx = boxes.getOrNull(i * 3) ?: 40f
                    val sy = boxes.getOrNull(i * 3 + 1) ?: 40f
                    if (cursorX + sx > bedMinX + bedWidth - 10f) {
                        cursorX = bedMinX + 15f
                        cursorY += rowMaxY + 10f
                        rowMaxY = 0f
                    }
                    positions[i * 2] = cursorX
                    positions[i * 2 + 1] = cursorY
                    cursorX += sx + 10f
                    if (sy > rowMaxY) rowMaxY = sy
                }
                lib.setObjectPositions(positions)
            }
        }
    }

    suspend fun setModelScale(sx: Float, sy: Float, sz: Float): Boolean = withContext(Dispatchers.IO) {
        val lib = native ?: return@withContext false
        NativeLibrary.previewMutex.withLock {
            lib.setModelScale(sx, sy, sz)
        }
    }

    suspend fun setModelRotation(rxDeg: Float, ryDeg: Float, rzDeg: Float): Boolean = withContext(Dispatchers.IO) {
        val lib = native ?: return@withContext false
        NativeLibrary.previewMutex.withLock {
            lib.setModelRotation(rxDeg, ryDeg, rzDeg)
        }
    }

    suspend fun autoOrientAll(): Int = withContext(Dispatchers.IO) {
        val lib = native ?: return@withContext 0
        NativeLibrary.previewMutex.withLock {
            lib.nativeAutoOrientAll()
        }
    }

    suspend fun duplicateObject(currentModel: SlicerLoadedModel, objectIndex: Int = 0): Result<SlicerLoadedModel> = withContext(Dispatchers.IO) {
        val lib = native ?: return@withContext Result.failure(IllegalStateException("Nativní Orca engine není načten"))
        NativeLibrary.previewMutex.withLock {
            try {
                val resIdx = lib.nativeDuplicateObject(objectIndex)
                if (resIdx < 0) {
                    return@withLock Result.failure(IllegalStateException("Objekt se nepodařilo duplikovat"))
                }
                val info = lib.getModelInfo() ?: currentModel.modelInfo
                Result.success(
                    currentModel.copy(
                        modelInfo = info,
                        objects = readObjects(lib),
                        plateCount = lib.nativeGetPlateCount().coerceAtLeast(1)
                    )
                )
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }
    }

    suspend fun splitObject(currentModel: SlicerLoadedModel, objectIndex: Int = 0): Result<SlicerLoadedModel> = withContext(Dispatchers.IO) {
        val lib = native ?: return@withContext Result.failure(IllegalStateException("Nativní Orca engine není načten"))
        NativeLibrary.previewMutex.withLock {
            try {
                val created = lib.nativeSplitObject(objectIndex)
                if (created == null || created.isEmpty()) {
                    return@withLock Result.failure(IllegalStateException("Model nelze rozdělit na samostatné objekty"))
                }
                val info = lib.getModelInfo() ?: currentModel.modelInfo
                Result.success(
                    currentModel.copy(
                        modelInfo = info,
                        objects = readObjects(lib),
                        plateCount = lib.nativeGetPlateCount().coerceAtLeast(1)
                    )
                )
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }
    }

    private fun readObjects(lib: NativeLibrary): List<SlicerObjectSummary> {
        val objCount = lib.nativeGetObjectCount().coerceAtLeast(0)
        return (0 until objCount).map { idx ->
            val volCount = lib.nativeGetVolumeCount(idx).coerceAtLeast(1)
            val objName = lib.nativeGetObjectName(idx).orEmpty().ifBlank { "Objekt ${idx + 1}" }
            val slot = lib.nativeGetVolumeExtruder(idx, 0).coerceAtLeast(1)
            SlicerObjectSummary(
                objectIndex = idx,
                name = objName,
                volumeCount = volCount,
                assignedSlot = slot
            )
        }
    }

    suspend fun getModelInfo(): ModelInfo? = withContext(Dispatchers.IO) {
        val lib = native ?: return@withContext null
        NativeLibrary.previewMutex.withLock {
            try {
                lib.getModelInfo()
            } catch (_: Throwable) {
                null
            }
        }
    }

    suspend fun getPreviewMesh(maxTriangles: Int = 120_000): NativePreviewMesh? = withContext(Dispatchers.IO) {
        val lib = native ?: return@withContext null
        NativeLibrary.previewMutex.withLock {
            try {
                val mesh = lib.getPreparePreviewMesh(maxTriangles)
                if (mesh != null) {
                    val sampleExtruders = mesh.extruderIndices.take(16).map { it.toInt() and 0xFF }.distinct()
                    val firstTri = mesh.trianglePositions.take(9).joinToString(",") { String.format(Locale.US, "%.2f", it) }
                    Log.d(
                        "KlipperSlicerEngine",
                        "PreviewMesh tris=${mesh.triangleCount}, modStart=${mesh.modifierBlockStartTriangle}, extruders=$sampleExtruders, firstTri=[$firstTri]"
                    )
                }
                mesh
            } catch (t: Throwable) {
                Log.w("KlipperSlicerEngine", "getPreparePreviewMesh failed: ${t.message}")
                null
            }
        }
    }

    suspend fun slice(
        config: SliceConfig,
        feedMode: SlicerFeedMode,
        slots: List<SlicerFilamentSlot>,
        useAceChangeToolMacro: Boolean,
        onProgress: (Int, String) -> Unit
    ): Result<SliceResult> = withContext(Dispatchers.IO) {
        val lib = native ?: return@withContext Result.failure(
            IllegalStateException("Nativní Orca engine není načten")
        )
        NativeLibrary.previewMutex.withLock {
            try {
                lib.progressListener = { pct, stage ->
                    onProgress(pct, stage)
                }
                val result = lib.slice(config)
                    ?: return@withContext Result.failure(IllegalStateException("Slicer vrátil prázdný výsledek"))

                if (result.success && result.gcodePath.isNotBlank()) {
                    val outFile = File(result.gcodePath)
                    if (outFile.exists()) {
                        val raw = outFile.readText()
                        val processed = SlicerPrinterSync.postProcessKlipperGcode(
                            rawGcode = raw,
                            feedMode = feedMode,
                            slots = slots,
                            useAceChangeToolMacro = useAceChangeToolMacro
                        )
                        outFile.writeText(processed)
                    }
                }
                Result.success(result)
            } catch (t: Throwable) {
                Result.failure(t)
            } finally {
                lib.progressListener = null
            }
        }
    }

    fun cancelSlice() {
        try {
            native?.cancelSlice()
        } catch (_: Throwable) {
        }
    }

    fun getGcodePreview(maxLines: Int = 120): String {
        return try {
            native?.getGcodePreview(maxLines).orEmpty()
        } catch (_: Throwable) {
            ""
        }
    }
}
