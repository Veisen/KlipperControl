package cz.klipper.klippercontrol.slicer

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

object SlicerTestGeometry {

    /**
     * Generates a clean watertight 20x20x20 mm binary STL cube (12 triangles)
     * in [targetDir] so slicing can be tested offline anytime without external files.
     */
    fun writeCalibrationCubeStl(targetDir: File, sizeMm: Float = 20f): File {
        targetDir.mkdirs()
        val file = File(targetDir, "calibration_cube_${sizeMm.toInt()}mm.stl")
        val s = sizeMm
        val triangles = listOf(
            // Bottom (z = 0, normal 0,0,-1)
            Tri(0f, 0f, -1f, 0f, 0f, 0f, s, s, 0f, s, 0f, 0f),
            Tri(0f, 0f, -1f, 0f, 0f, 0f, 0f, s, 0f, s, s, 0f),
            // Top (z = s, normal 0,0,1)
            Tri(0f, 0f, 1f, 0f, 0f, s, s, 0f, s, s, s, s),
            Tri(0f, 0f, 1f, 0f, 0f, s, s, s, s, 0f, s, s),
            // Front (y = 0, normal 0,-1,0)
            Tri(0f, -1f, 0f, 0f, 0f, 0f, s, 0f, 0f, s, 0f, s),
            Tri(0f, -1f, 0f, 0f, 0f, 0f, s, 0f, s, 0f, 0f, s),
            // Back (y = s, normal 0,1,0)
            Tri(0f, 1f, 0f, 0f, s, 0f, s, s, s, s, s, 0f),
            Tri(0f, 1f, 0f, 0f, s, 0f, 0f, s, s, s, s, s),
            // Left (x = 0, normal -1,0,0)
            Tri(-1f, 0f, 0f, 0f, 0f, 0f, 0f, s, s, 0f, s, 0f),
            Tri(-1f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, s, 0f, s, s),
            // Right (x = s, normal 1,0,0)
            Tri(1f, 0f, 0f, s, 0f, 0f, s, s, 0f, s, s, s),
            Tri(1f, 0f, 0f, s, 0f, 0f, s, s, s, s, 0f, s)
        )

        val buf = ByteBuffer.allocate(84 + triangles.size * 50).order(ByteOrder.LITTLE_ENDIAN)
        val header = "KlipperControl Calibration Cube".toByteArray(Charsets.US_ASCII)
        val header80 = ByteArray(80)
        System.arraycopy(header, 0, header80, 0, minOf(header.size, 80))
        buf.put(header80)
        buf.putInt(triangles.size)
        for (t in triangles) {
            buf.putFloat(t.nx); buf.putFloat(t.ny); buf.putFloat(t.nz)
            buf.putFloat(t.x1); buf.putFloat(t.y1); buf.putFloat(t.z1)
            buf.putFloat(t.x2); buf.putFloat(t.y2); buf.putFloat(t.z2)
            buf.putFloat(t.x3); buf.putFloat(t.y3); buf.putFloat(t.z3)
            buf.putShort(0)
        }
        file.writeBytes(buf.array())
        return file
    }

    private data class Tri(
        val nx: Float, val ny: Float, val nz: Float,
        val x1: Float, val y1: Float, val z1: Float,
        val x2: Float, val y2: Float, val z2: Float,
        val x3: Float, val y3: Float, val z3: Float
    )
}
