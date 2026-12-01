package cz.klipper.klippercontrol.slicer

import com.u1.slicer.viewer.NativePreviewMesh
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class SlicerPreviewMeshMathTest {

    @Test
    fun buildColoredVertexBuffer_computesNormalsBoundsAndColors() {
        // Two triangles: triangle 0 on Z=0 plane (+Z normal), triangle 1 vertical (+Y/-Y)
        val positions = floatArrayOf(
            // Tri 0 (slot 0)
            0f, 0f, 0f,
            10f, 0f, 0f,
            0f, 10f, 0f,
            // Tri 1 (slot 1)
            10f, 0f, 0f,
            10f, 0f, 20f,
            20f, 0f, 0f
        )
        val extruders = byteArrayOf(0, 1)
        val mesh = NativePreviewMesh(positions, extruders)

        val slotColors = listOf(
            floatArrayOf(1f, 0f, 0f),
            floatArrayOf(0f, 1f, 0f)
        )

        val prepared = SlicerPreviewMeshMath.buildColoredVertexBuffer(mesh, slotColors)
        assertNotNull(prepared)
        prepared!!

        assertEquals(2, prepared.triangleCount)
        assertEquals(54, prepared.vertexData.size)
        assertEquals(0f, prepared.bounds.minX, 0.001f)
        assertEquals(20f, prepared.bounds.maxX, 0.001f)
        assertEquals(0f, prepared.bounds.minZ, 0.001f)
        assertEquals(20f, prepared.bounds.maxZ, 0.001f)
        assertEquals(listOf(0, 1), prepared.distinctSlotIndices)

        // Vertex 0 normal of tri 0 should be (0, 0, 1) and color (1, 0, 0)
        assertEquals(0f, prepared.vertexData[3], 0.001f)
        assertEquals(0f, prepared.vertexData[4], 0.001f)
        assertEquals(1f, prepared.vertexData[5], 0.001f)
        assertEquals(1f, prepared.vertexData[6], 0.001f)
        assertEquals(0f, prepared.vertexData[7], 0.001f)
        assertEquals(0f, prepared.vertexData[8], 0.001f)

        // Vertex 0 of tri 1 (offset 27) should have color (0, 1, 0)
        assertEquals(0f, prepared.vertexData[27 + 6], 0.001f)
        assertEquals(1f, prepared.vertexData[27 + 7], 0.001f)
        assertEquals(0f, prepared.vertexData[27 + 8], 0.001f)
    }

    @Test
    fun buildColoredVertexBuffer_handlesDegenerateTriangleSafely() {
        val positions = floatArrayOf(
            5f, 5f, 5f,
            5f, 5f, 5f,
            5f, 5f, 5f
        )
        val mesh = NativePreviewMesh(positions, byteArrayOf(0))
        val prepared = SlicerPreviewMeshMath.buildColoredVertexBuffer(mesh, listOf(floatArrayOf(0.5f, 0.5f, 0.5f)))
        assertNotNull(prepared)
        prepared!!
        // Fallback normal (0, 0, 1), no NaN
        assertEquals(0f, prepared.vertexData[3], 0.001f)
        assertEquals(0f, prepared.vertexData[4], 0.001f)
        assertEquals(1f, prepared.vertexData[5], 0.001f)
    }
}
