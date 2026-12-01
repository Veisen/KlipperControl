package com.u1.slicer

import android.util.Log
import com.u1.slicer.data.ModelInfo
import com.u1.slicer.data.SliceConfig
import com.u1.slicer.data.SliceResult
import com.u1.slicer.viewer.NativePreviewMesh
import kotlinx.coroutines.sync.Mutex
import java.nio.ByteBuffer

/**
 * JNI bridge to libprusaslicer-jni.so (Snapmaker Orca 2.2.4 / SAPIL).
 * Package and method signatures must stay exact for native symbol resolution.
 */
class NativeLibrary {
    companion object {
        private const val TAG = "OrcaNativeLibrary"

        val previewMutex = Mutex()

        val loadError: String?
        val isLoaded: Boolean

        init {
            var err: String? = null
            val ok = try {
                System.loadLibrary("prusaslicer-jni")
                Log.i(TAG, "Native Orca library loaded successfully")
                true
            } catch (e: UnsatisfiedLinkError) {
                err = e.message ?: "UnsatisfiedLinkError"
                Log.w(TAG, "Native library not available: $err")
                false
            } catch (t: Throwable) {
                err = t.message ?: t::class.java.simpleName
                Log.w(TAG, "Failed to load native library: $err")
                false
            }
            isLoaded = ok
            loadError = err
        }
    }

    // ---- Core ----
    external fun getCoreVersion(): String
    external fun configureDiagnostics(path: String)
    external fun getDiagnosticsState(): String

    // ---- Model ----
    external fun loadModel(path: String): Boolean
    external fun loadModelForPlate(path: String, plateIdx: Int): Boolean
    external fun clearModel()
    external fun cancelPreviewMesh()
    external fun cancelSlice()
    external fun getModelInfo(): ModelInfo?
    external fun getPreparePreviewMesh(maxTriangles: Int = 0): NativePreviewMesh?
    external fun buildPrepareRenderScene(maxTriangles: Int = 0): Long
    external fun nativeGetPrepareRenderSceneBatchCount(handle: Long): Int
    external fun nativeIsPrepareRenderSceneComplete(handle: Long): Boolean
    external fun nativeGetPrepareRenderSceneTriangleCount(handle: Long, batchIndex: Int): Int
    external fun nativeGetPrepareRenderSceneGeometryBuffer(handle: Long, batchIndex: Int): ByteBuffer?
    external fun nativeGetPrepareRenderSceneMaterialBuffer(handle: Long, batchIndex: Int): ByteBuffer?
    external fun nativeGetPrepareRenderSceneBoundingBox(handle: Long, batchIndex: Int): FloatArray?
    external fun nativeReleasePrepareRenderScene(handle: Long): Boolean

    // ---- Slicing ----
    external fun slice(config: SliceConfig): SliceResult?

    // ---- Profile ----
    external fun loadProfile(path: String): Boolean

    // ---- G-code ----
    external fun getGcodePreview(maxLines: Int = 100): String

    // ---- Multi-object / plate ----
    external fun addModel(path: String): Boolean
    external fun addModelForPlate(path: String, plateIdx: Int): Boolean
    external fun getObjectBoundingBoxes(): FloatArray
    external fun setObjectPositions(positions: FloatArray): Boolean
    external fun nativeGetObjectWorldAABBMins(): FloatArray
    external fun setModelInstances(positions: FloatArray): Boolean
    external fun setModelScale(x: Float, y: Float, z: Float): Boolean
    external fun setModelRotation(x: Float, y: Float, z: Float): Boolean
    external fun getInstanceOffsets(): FloatArray
    external fun getInstanceWorldZMins(): FloatArray

    // ---- Inspection & per-object/volume ----
    external fun nativeDumpBambuModel(path: String): String?
    external fun nativeGetObjectCount(): Int
    external fun nativeGetVolumeCount(objectIndex: Int): Int
    external fun nativeGetObjectModelId(objectIndex: Int): Long
    external fun nativeGetVolumeScalars(objectIndex: Int, volumeIndex: Int): IntArray?
    external fun nativeGetPaintStateCounts(objectIndex: Int, volumeIndex: Int, kind: Int): IntArray?
    external fun nativeGetProjectConfig(): String?
    external fun nativeGetPlateCount(): Int
    external fun nativeGetPlateData(plateIndex: Int): String?
    external fun nativeGetObjectExtruderMap(): String?
    external fun nativeGetAllVolumeExtruders(): String?
    external fun nativeGetPreviewVolumeTriangleCounts(): IntArray?
    external fun nativeGetPreviewBatchTriangleCounts(): IntArray?
    external fun nativeGetPreviewModifierBlockStart(): Int

    // ---- Split / Auto-Orient / Per-object pose ----
    external fun nativeIsObjectSplittable(objIdx: Int): Boolean
    external fun nativeIsVolumeSplittable(objIdx: Int, volIdx: Int): Boolean
    external fun nativeSplitObject(objIdx: Int): IntArray?
    external fun nativeSplitVolume(objIdx: Int, volIdx: Int): Int
    external fun nativeDuplicateObject(objIdx: Int): Int
    external fun nativeAutoOrientObject(objIdx: Int): DoubleArray?
    external fun nativeAutoOrientAll(): Int
    external fun nativeSetObjectRotation(objIdx: Int, x: Float, y: Float, z: Float): Boolean
    external fun nativeGetObjectRotation(objIdx: Int): FloatArray
    external fun nativeSetObjectScale(objIdx: Int, sx: Float, sy: Float, sz: Float): Boolean
    external fun nativeGetObjectScale(objIdx: Int): FloatArray
    external fun nativeGetObjectName(objIdx: Int): String?
    external fun nativeGetVolumeName(objIdx: Int, volIdx: Int): String?
    external fun nativeGetVolumeExtruder(objIdx: Int, volIdx: Int): Int
    external fun nativeSetVolumeExtruder(objIdx: Int, volIdx: Int, slot: Int): Boolean

    // ---- Progress Callback (invoked by C++ JNI) ----
    @Suppress("unused")
    fun onSliceProgress(percentage: Int, stage: String) {
        progressListener?.invoke(percentage, stage)
    }

    var progressListener: ((Int, String) -> Unit)? = null
}
