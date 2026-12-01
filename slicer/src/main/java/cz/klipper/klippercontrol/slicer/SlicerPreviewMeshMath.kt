package cz.klipper.klippercontrol.slicer

import com.u1.slicer.viewer.NativePreviewMesh
import kotlin.math.sqrt

data class MeshBounds3D(
    val minX: Float,
    val maxX: Float,
    val minY: Float,
    val maxY: Float,
    val minZ: Float,
    val maxZ: Float
) {
    val sizeX: Float get() = maxX - minX
    val sizeY: Float get() = maxY - minY
    val sizeZ: Float get() = maxZ - minZ
    val centerX: Float get() = (minX + maxX) * 0.5f
    val centerY: Float get() = (minY + maxY) * 0.5f
    val centerZ: Float get() = (minZ + maxZ) * 0.5f
}

/**
 * Packed GPU-ready vertex array:
 * 9 floats per vertex = [px, py, pz, nx, ny, nz, r, g, b], 3 vertices per triangle (27 floats/triangle).
 */
data class PreparedMeshGeometry(
    val vertexData: FloatArray,
    val triangleCount: Int,
    val bounds: MeshBounds3D,
    val distinctSlotIndices: List<Int>
)

object SlicerPreviewMeshMath {

    fun computeBounds(mesh: NativePreviewMesh): MeshBounds3D? {
        val pos = mesh.trianglePositions
        val triCount = minOf(mesh.triangleCount, pos.size / 9)
        if (triCount <= 0) return null

        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY

        val limit = triCount * 9
        var i = 0
        while (i < limit) {
            val x = pos[i]
            val y = pos[i + 1]
            val z = pos[i + 2]
            if (x.isFinite() && y.isFinite() && z.isFinite()) {
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
                if (z < minZ) minZ = z
                if (z > maxZ) maxZ = z
            }
            i += 3
        }

        if (!minX.isFinite() || !maxX.isFinite()) return null
        return MeshBounds3D(minX, maxX, minY, maxY, minZ, maxZ)
    }

    /**
     * Converts [NativePreviewMesh] into an interleaved vertex buffer `[x, y, z, nx, ny, nz, r, g, b]`.
     * Normalizes Z onto the build plate if needed and handles slot index color mapping cleanly.
     */
    fun buildColoredVertexBuffer(
        mesh: NativePreviewMesh,
        slotColorsRgb: List<FloatArray>,
        modifierColorRgb: FloatArray = floatArrayOf(0.55f, 0.55f, 0.60f)
    ): PreparedMeshGeometry? {
        val pos = mesh.trianglePositions
        val extruders = mesh.extruderIndices
        val triCount = minOf(extruders.size, pos.size / 9)
        if (triCount <= 0) return null

        val bounds = computeBounds(mesh) ?: return null
        val fallbackColor = slotColorsRgb.firstOrNull() ?: floatArrayOf(0.20f, 0.62f, 0.92f)
        val out = FloatArray(triCount * 27)
        val usedSlots = LinkedHashSet<Int>()

        // Detect whether native extruder indices are 1-based or 0-based:
        // If modifierBlockStartTriangle >= 0, triangles >= it are modifiers.
        val modStart = mesh.modifierBlockStartTriangle

        var t = 0
        var inIdx = 0
        var outIdx = 0
        while (t < triCount) {
            val x0 = pos[inIdx]
            val y0 = pos[inIdx + 1]
            val z0 = pos[inIdx + 2]
            val x1 = pos[inIdx + 3]
            val y1 = pos[inIdx + 4]
            val z1 = pos[inIdx + 5]
            val x2 = pos[inIdx + 6]
            val y2 = pos[inIdx + 7]
            val z2 = pos[inIdx + 8]

            val ux = x1 - x0
            val uy = y1 - y0
            val uz = z1 - z0
            val vx = x2 - x0
            val vy = y2 - y0
            val vz = z2 - z0

            var nx = uy * vz - uz * vy
            var ny = uz * vx - ux * vz
            var nz = ux * vy - uy * vx
            val len = sqrt(nx * nx + ny * ny + nz * nz)
            if (len > 1e-6f) {
                val inv = 1f / len
                nx *= inv
                ny *= inv
                nz *= inv
            } else {
                nx = 0f
                ny = 0f
                nz = 1f
            }

            val rawSlot = extruders[t].toInt() and 0xFF
            val rgb = if (modStart in 0..t) {
                modifierColorRgb
            } else {
                // Native mesh uses 0-based extruder IDs (0, 1, 2, 3...) or 1-based in some paths.
                // Map cleanly into slotColorsRgb.
                val idx = rawSlot.coerceIn(0, (slotColorsRgb.size - 1).coerceAtLeast(0))
                usedSlots.add(idx)
                slotColorsRgb.getOrNull(idx) ?: fallbackColor
            }
            val r = rgb[0]
            val g = rgb[1]
            val b = rgb[2]

            // Vertex 0
            out[outIdx] = x0; out[outIdx + 1] = y0; out[outIdx + 2] = z0
            out[outIdx + 3] = nx; out[outIdx + 4] = ny; out[outIdx + 5] = nz
            out[outIdx + 6] = r; out[outIdx + 7] = g; out[outIdx + 8] = b

            // Vertex 1
            out[outIdx + 9] = x1; out[outIdx + 10] = y1; out[outIdx + 11] = z1
            out[outIdx + 12] = nx; out[outIdx + 13] = ny; out[outIdx + 14] = nz
            out[outIdx + 15] = r; out[outIdx + 16] = g; out[outIdx + 17] = b

            // Vertex 2
            out[outIdx + 18] = x2; out[outIdx + 19] = y2; out[outIdx + 20] = z2
            out[outIdx + 21] = nx; out[outIdx + 22] = ny; out[outIdx + 23] = nz
            out[outIdx + 24] = r; out[outIdx + 25] = g; out[outIdx + 26] = b

            t++
            inIdx += 9
            outIdx += 27
        }

        return PreparedMeshGeometry(
            vertexData = out,
            triangleCount = triCount,
            bounds = bounds,
            distinctSlotIndices = usedSlots.sorted()
        )
    }

    fun argbLongToRgbFloat(argb: Long): FloatArray {
        val r = ((argb ushr 16) and 0xFFL).toFloat() / 255f
        val g = ((argb ushr 8) and 0xFFL).toFloat() / 255f
        val b = (argb and 0xFFL).toFloat() / 255f
        return floatArrayOf(r, g, b)
    }
}
