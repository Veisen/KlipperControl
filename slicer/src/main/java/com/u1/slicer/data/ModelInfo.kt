package com.u1.slicer.data

import java.util.Locale

/**
 * Mirrors sapil::ModelInfo in C++ (libprusaslicer-jni.so).
 */
data class ModelInfo(
    @JvmField val filename: String,
    @JvmField val format: String,
    @JvmField val sizeX: Float,
    @JvmField val sizeY: Float,
    @JvmField val sizeZ: Float,
    @JvmField val triangleCount: Int,
    @JvmField val volumeCount: Int,
    @JvmField val isManifold: Boolean
) {
    val dimensionString: String
        get() = String.format(Locale.US, "%.1f × %.1f × %.1f mm", sizeX, sizeY, sizeZ)
}
