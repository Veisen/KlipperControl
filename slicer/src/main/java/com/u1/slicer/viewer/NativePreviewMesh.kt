package com.u1.slicer.viewer

/**
 * Triangle payload exported from the native Orca-loaded model.
 * Constructor signature ([F[B)V must stay intact for JNI.
 */
data class NativePreviewMesh(
    @JvmField val trianglePositions: FloatArray,
    @JvmField val extruderIndices: ByteArray,
) {
    @JvmField
    var batchRanges: List<IntRange>? = null

    @JvmField
    var modifierBlockStartTriangle: Int = -1

    val triangleCount: Int
        get() = extruderIndices.size
}
