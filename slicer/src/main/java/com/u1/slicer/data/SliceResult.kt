package com.u1.slicer.data

import java.util.Locale

/**
 * Mirrors sapil::SliceResult in C++ (libprusaslicer-jni.so).
 */
data class SliceResult(
    @JvmField val success: Boolean,
    @JvmField val cancelled: Boolean,
    @JvmField val errorMessage: String,
    @JvmField val gcodePath: String,
    @JvmField val totalLayers: Int,
    @JvmField val estimatedTimeSeconds: Float,
    @JvmField val estimatedFilamentMm: Float,
    @JvmField val estimatedFilamentGrams: Float
) {
    val estimatedTimeFormatted: String
        get() {
            val totalSec = estimatedTimeSeconds.toInt().coerceAtLeast(0)
            val hours = totalSec / 3600
            val mins = (totalSec % 3600) / 60
            val secs = totalSec % 60
            return when {
                hours > 0 -> "${hours}h ${mins}m"
                mins > 0 -> "${mins}m ${secs}s"
                else -> "${secs}s"
            }
        }

    val estimatedFilamentFormatted: String
        get() = String.format(Locale.US, "%.1f g (%.0f mm)", estimatedFilamentGrams, estimatedFilamentMm)
}
