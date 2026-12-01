package cz.klipper.klippercontrol

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import cz.klipper.klippercontrol.slicer.PreparedMeshGeometry
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.Locale
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

class OrbitCamera3D(
    var defaultTargetX: Float,
    var defaultTargetY: Float,
    var defaultTargetZ: Float,
    var defaultDistance: Float,
    var minDistance: Float = 35f,
    var maxDistance: Float = 1400f
) {
    @Volatile var yawDeg: Float = -55f
    @Volatile var pitchDeg: Float = 34f
    @Volatile var distance: Float = defaultDistance
    @Volatile var targetX: Float = defaultTargetX
    @Volatile var targetY: Float = defaultTargetY
    @Volatile var targetZ: Float = defaultTargetZ

    fun updateDefaults(
        targetX: Float,
        targetY: Float,
        targetZ: Float,
        distance: Float,
        maxDistance: Float
    ) {
        defaultTargetX = targetX
        defaultTargetY = targetY
        defaultTargetZ = targetZ
        defaultDistance = distance
        this.maxDistance = maxDistance
    }

    fun resetIso() {
        yawDeg = -55f
        pitchDeg = 34f
        distance = defaultDistance
        targetX = defaultTargetX
        targetY = defaultTargetY
        targetZ = defaultTargetZ
    }

    fun presetTop() {
        yawDeg = -90f
        pitchDeg = 88f
        distance = defaultDistance
        targetX = defaultTargetX
        targetY = defaultTargetY
        targetZ = 0f
    }

    fun presetFront() {
        yawDeg = -90f
        pitchDeg = 12f
        distance = defaultDistance * 0.95f
        targetX = defaultTargetX
        targetY = defaultTargetY
        targetZ = defaultTargetZ
    }

    fun orbitBy(dxPx: Float, dyPx: Float) {
        yawDeg = (yawDeg - dxPx * 0.35f) % 360f
        pitchDeg = (pitchDeg + dyPx * 0.32f).coerceIn(4f, 88.5f)
    }

    fun zoomBy(factor: Float) {
        if (factor > 0f && factor.isFinite()) {
            distance = (distance / factor).coerceIn(minDistance, maxDistance)
        }
    }

    fun panBy(dxPx: Float, dyPx: Float) {
        val yawRad = yawDeg * (PI / 180.0)
        // Camera looks along (-cos(yaw), -sin(yaw)) in XY plane; screen-right is (-sin(yaw), cos(yaw))
        val rightX = -sin(yawRad).toFloat()
        val rightY = cos(yawRad).toFloat()
        val fwdX = -cos(yawRad).toFloat()
        val fwdY = -sin(yawRad).toFloat()
        val scale = distance * 0.0014f
        targetX -= (rightX * dxPx - fwdX * dyPx) * scale
        targetY -= (rightY * dxPx - fwdY * dyPx) * scale
    }

    fun computeViewProjectionMatrix(width: Int, height: Int, outMvp: FloatArray) {
        val aspect = (width.toFloat() / max(1, height).toFloat()).coerceAtLeast(0.1f)
        val proj = FloatArray(16)
        val view = FloatArray(16)

        val yawRad = yawDeg * (PI / 180.0)
        val pitchRad = pitchDeg * (PI / 180.0)
        val cosP = cos(pitchRad).toFloat()
        val sinP = sin(pitchRad).toFloat()

        val eyeX = targetX + distance * cosP * cos(yawRad).toFloat()
        val eyeY = targetY + distance * cosP * sin(yawRad).toFloat()
        val eyeZ = targetZ + distance * sinP

        Matrix.setLookAtM(
            view, 0,
            eyeX, eyeY, eyeZ,
            targetX, targetY, targetZ,
            0f, 0f, 1f
        )
        Matrix.perspectiveM(proj, 0, 42f, aspect, 2f, max(2500f, distance * 6f))
        Matrix.multiplyMM(outMvp, 0, proj, 0, view, 0)
    }
}

private fun Modifier.orbitTouchControls(
    camera: OrbitCamera3D,
    onCameraMoved: () -> Unit
): Modifier = pointerInput(camera) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        do {
            val event = awaitPointerEvent()
            val pressedCount = event.changes.count { it.pressed }
            if (pressedCount >= 2) {
                val zoomChange = event.calculateZoom()
                val panChange = event.calculatePan()
                if (zoomChange != 1f) {
                    camera.zoomBy(zoomChange)
                }
                if (panChange.x != 0f || panChange.y != 0f) {
                    camera.panBy(panChange.x, panChange.y)
                }
                event.changes.forEach { if (it.positionChanged()) it.consume() }
                onCameraMoved()
            } else if (pressedCount == 1) {
                val change = event.changes.firstOrNull { it.pressed }
                if (change != null && change.positionChanged()) {
                    val delta = change.position - change.previousPosition
                    camera.orbitBy(delta.x, delta.y)
                    change.consume()
                    onCameraMoved()
                }
            }
        } while (event.changes.any { it.pressed })
    }
}

private object GlShaderUtils {
    fun compileProgram(vertexSrc: String, fragmentSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertexSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSrc)
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        return shader
    }

    fun toNativeFloatBuffer(data: FloatArray): FloatBuffer {
        val bb = ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder())
        val fb = bb.asFloatBuffer()
        fb.put(data)
        fb.position(0)
        return fb
    }
}

private const val MESH_VERT_SRC = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec3 aColor;
uniform mat4 uMvp;
out vec3 vNormal;
out vec3 vColor;
out vec3 vWorldPos;
void main() {
    gl_Position = uMvp * vec4(aPos, 1.0);
    vNormal = normalize(aNormal);
    vColor = aColor;
    vWorldPos = aPos;
}
"""

private const val MESH_FRAG_SRC = """#version 300 es
precision mediump float;
in vec3 vNormal;
in vec3 vColor;
in vec3 vWorldPos;
out vec4 fragColor;
void main() {
    vec3 n = normalize(vNormal);
    vec3 keyDir = normalize(vec3(0.45, -0.55, 0.72));
    vec3 fillDir = normalize(vec3(-0.65, 0.50, 0.38));
    float keyDiff = max(dot(n, keyDir), 0.0);
    float absBack = max(dot(-n, keyDir), 0.0) * 0.16;
    float fillDiff = max(dot(n, fillDir), 0.0) * 0.35;
    float hemi = 0.28 + 0.12 * n.z;
    vec3 viewDir = normalize(vec3(0.35, -0.60, 0.70));
    vec3 halfVec = normalize(keyDir + viewDir);
    float spec = pow(max(dot(n, halfVec), 0.0), 28.0) * 0.22;
    vec3 lit = vColor * (hemi + keyDiff * 0.72 + fillDiff + absBack) + vec3(spec);
    fragColor = vec4(clamp(lit, 0.0, 1.0), 1.0);
}
"""

private const val LINE_VERT_SRC = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec4 aColor;
uniform mat4 uMvp;
out vec4 vColor;
void main() {
    gl_Position = uMvp * vec4(aPos, 1.0);
    vColor = aColor;
}
"""

private const val LINE_FRAG_SRC = """#version 300 es
precision mediump float;
in vec4 vColor;
out vec4 fragColor;
void main() {
    fragColor = vColor;
}
"""

private class BedModelGlRenderer(
    private val camera: OrbitCamera3D
) : GLSurfaceView.Renderer {

    private var meshProg = 0
    private var meshMvpLoc = -1
    private var lineProg = 0
    private var lineMvpLoc = -1

    private var bedQuadVbo = 0
    private var bedLinesVbo = 0
    private var bedLineVertexCount = 0

    private var modelVbo = 0
    private var modelVertexCount = 0

    private var wipeVbo = 0
    private var wipeVertexCount = 0

    @Volatile private var pendingBedDirty = true
    @Volatile private var pendingModel: PreparedMeshGeometry? = null
    @Volatile private var pendingModelDirty = false
    @Volatile var wireframeMode: Boolean = false

    private var bedMinX = 0f
    private var bedMinY = 0f
    private var bedW = 270f
    private var bedD = 270f
    private var wipeEnabled = false
    private var wipeX = 200f
    private var wipeY = 200f
    private var wipeW = 50f

    private var viewW = 1
    private var viewH = 1
    private val mvp = FloatArray(16)

    fun updateBed(
        minX: Float,
        minY: Float,
        width: Float,
        depth: Float,
        wipeOn: Boolean,
        wX: Float,
        wY: Float,
        wW: Float
    ) {
        bedMinX = minX
        bedMinY = minY
        bedW = width
        bedD = depth
        wipeEnabled = wipeOn
        wipeX = wX
        wipeY = wY
        wipeW = wW
        pendingBedDirty = true
    }

    fun updateModel(geom: PreparedMeshGeometry?) {
        pendingModel = geom
        pendingModelDirty = true
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0.055f, 0.075f, 0.11f, 1.0f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        meshProg = GlShaderUtils.compileProgram(MESH_VERT_SRC, MESH_FRAG_SRC)
        meshMvpLoc = GLES30.glGetUniformLocation(meshProg, "uMvp")
        lineProg = GlShaderUtils.compileProgram(LINE_VERT_SRC, LINE_FRAG_SRC)
        lineMvpLoc = GLES30.glGetUniformLocation(lineProg, "uMvp")

        val ids = IntArray(4)
        GLES30.glGenBuffers(4, ids, 0)
        bedQuadVbo = ids[0]
        bedLinesVbo = ids[1]
        modelVbo = ids[2]
        wipeVbo = ids[3]
        pendingBedDirty = true
        pendingModelDirty = true
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewW = max(1, width)
        viewH = max(1, height)
        GLES30.glViewport(0, 0, viewW, viewH)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        if (pendingBedDirty) {
            rebuildBedBuffers()
            pendingBedDirty = false
        }
        if (pendingModelDirty) {
            rebuildModelBuffer()
            pendingModelDirty = false
        }

        camera.computeViewProjectionMatrix(viewW, viewH, mvp)

        // 1. Build plate background quad (6 vertices * 7 floats)
        GLES30.glUseProgram(lineProg)
        GLES30.glUniformMatrix4fv(lineMvpLoc, 1, false, mvp, 0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, bedQuadVbo)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 28, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 4, GLES30.GL_FLOAT, false, 28, 12)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)

        // 2. Grid & axes lines
        if (bedLineVertexCount > 0) {
            GLES30.glLineWidth(1.5f)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, bedLinesVbo)
            GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 28, 0)
            GLES30.glVertexAttribPointer(1, 4, GLES30.GL_FLOAT, false, 28, 12)
            GLES30.glDrawArrays(GLES30.GL_LINES, 0, bedLineVertexCount)
        }

        // 3. Wipe tower footprint
        if (wipeVertexCount > 0) {
            GLES30.glLineWidth(2.4f)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, wipeVbo)
            GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 28, 0)
            GLES30.glVertexAttribPointer(1, 4, GLES30.GL_FLOAT, false, 28, 12)
            GLES30.glDrawArrays(GLES30.GL_LINES, 0, wipeVertexCount)
        }
        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)

        // 4. 3D Model Mesh (VBO: 9 floats / vertex = 36 bytes stride)
        if (modelVertexCount > 0) {
            GLES30.glUseProgram(meshProg)
            GLES30.glUniformMatrix4fv(meshMvpLoc, 1, false, mvp, 0)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, modelVbo)
            GLES30.glEnableVertexAttribArray(0)
            GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 36, 0)
            GLES30.glEnableVertexAttribArray(1)
            GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 36, 12)
            GLES30.glEnableVertexAttribArray(2)
            GLES30.glVertexAttribPointer(2, 3, GLES30.GL_FLOAT, false, 36, 24)
            GLES30.glDrawArrays(
                if (wireframeMode) GLES30.GL_LINES else GLES30.GL_TRIANGLES,
                0,
                modelVertexCount
            )
            GLES30.glDisableVertexAttribArray(0)
            GLES30.glDisableVertexAttribArray(1)
            GLES30.glDisableVertexAttribArray(2)
        }
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    private fun rebuildBedBuffers() {
        val x0 = bedMinX
        val y0 = bedMinY
        val x1 = bedMinX + bedW
        val y1 = bedMinY + bedD
        val zQuad = -0.15f

        val quadData = floatArrayOf(
            x0, y0, zQuad, 0.10f, 0.13f, 0.18f, 1f,
            x1, y0, zQuad, 0.10f, 0.13f, 0.18f, 1f,
            x1, y1, zQuad, 0.12f, 0.15f, 0.21f, 1f,
            x0, y0, zQuad, 0.10f, 0.13f, 0.18f, 1f,
            x1, y1, zQuad, 0.12f, 0.15f, 0.21f, 1f,
            x0, y1, zQuad, 0.12f, 0.15f, 0.21f, 1f
        )
        val qBuf = GlShaderUtils.toNativeFloatBuffer(quadData)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, bedQuadVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, quadData.size * 4, qBuf, GLES30.GL_STATIC_DRAW)

        val lineFloats = ArrayList<Float>(4096)
        fun addLine(
            ax: Float, ay: Float, az: Float,
            bx: Float, by: Float, bz: Float,
            r: Float, g: Float, b: Float, a: Float
        ) {
            lineFloats.add(ax); lineFloats.add(ay); lineFloats.add(az)
            lineFloats.add(r); lineFloats.add(g); lineFloats.add(b); lineFloats.add(a)
            lineFloats.add(bx); lineFloats.add(by); lineFloats.add(bz)
            lineFloats.add(r); lineFloats.add(g); lineFloats.add(b); lineFloats.add(a)
        }

        // 10 mm minor + 50 mm major grid lines
        val step = 10f
        var gx = ceil(x0 / step) * step
        while (gx <= x1 + 0.01f) {
            val isMajor = kotlin.math.abs((gx / 50f) - kotlin.math.round(gx / 50f)) < 0.02f
            val c = if (isMajor) 0.28f else 0.17f
            val cg = if (isMajor) 0.36f else 0.22f
            val cb = if (isMajor) 0.48f else 0.30f
            addLine(gx, y0, 0f, gx, y1, 0f, c, cg, cb, 0.9f)
            gx += step
        }
        var gy = ceil(y0 / step) * step
        while (gy <= y1 + 0.01f) {
            val isMajor = kotlin.math.abs((gy / 50f) - kotlin.math.round(gy / 50f)) < 0.02f
            val c = if (isMajor) 0.28f else 0.17f
            val cg = if (isMajor) 0.36f else 0.22f
            val cb = if (isMajor) 0.48f else 0.30f
            addLine(x0, gy, 0f, x1, gy, 0f, c, cg, cb, 0.9f)
            gy += step
        }

        // Bright perimeter outline
        addLine(x0, y0, 0.05f, x1, y0, 0.05f, 0.35f, 0.56f, 0.85f, 1f)
        addLine(x1, y0, 0.05f, x1, y1, 0.05f, 0.35f, 0.56f, 0.85f, 1f)
        addLine(x1, y1, 0.05f, x0, y1, 0.05f, 0.35f, 0.56f, 0.85f, 1f)
        addLine(x0, y1, 0.05f, x0, y0, 0.05f, 0.35f, 0.56f, 0.85f, 1f)

        // Origin RGB axes (X=red, Y=green, Z=blue)
        val axisLen = 35f
        addLine(x0, y0, 0.2f, x0 + axisLen, y0, 0.2f, 0.95f, 0.28f, 0.28f, 1f)
        addLine(x0, y0, 0.2f, x0, y0 + axisLen, 0.2f, 0.28f, 0.90f, 0.42f, 1f)
        addLine(x0, y0, 0.2f, x0, y0, axisLen, 0.28f, 0.62f, 0.98f, 1f)

        val arr = lineFloats.toFloatArray()
        bedLineVertexCount = arr.size / 7
        val lBuf = GlShaderUtils.toNativeFloatBuffer(arr)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, bedLinesVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, arr.size * 4, lBuf, GLES30.GL_STATIC_DRAW)

        // Wipe tower preview box
        if (wipeEnabled) {
            val wx0 = wipeX
            val wy0 = wipeY
            val wx1 = wipeX + wipeW
            val wy1 = wipeY + 25f
            val wz = 12f
            val wList = ArrayList<Float>()
            fun wLine(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float) {
                wList.add(ax); wList.add(ay); wList.add(az)
                wList.add(0.98f); wList.add(0.75f); wList.add(0.18f); wList.add(0.9f)
                wList.add(bx); wList.add(by); wList.add(bz)
                wList.add(0.98f); wList.add(0.75f); wList.add(0.18f); wList.add(0.9f)
            }
            wLine(wx0, wy0, 0.1f, wx1, wy0, 0.1f); wLine(wx1, wy0, 0.1f, wx1, wy1, 0.1f)
            wLine(wx1, wy1, 0.1f, wx0, wy1, 0.1f); wLine(wx0, wy1, 0.1f, wx0, wy0, 0.1f)
            wLine(wx0, wy0, wz, wx1, wy0, wz); wLine(wx1, wy0, wz, wx1, wy1, wz)
            wLine(wx1, wy1, wz, wx0, wy1, wz); wLine(wx0, wy1, wz, wx0, wy0, wz)
            wLine(wx0, wy0, 0.1f, wx0, wy0, wz); wLine(wx1, wy0, 0.1f, wx1, wy0, wz)
            wLine(wx1, wy1, 0.1f, wx1, wy1, wz); wLine(wx0, wy1, 0.1f, wx0, wy1, wz)
            val wArr = wList.toFloatArray()
            wipeVertexCount = wArr.size / 7
            val wBuf = GlShaderUtils.toNativeFloatBuffer(wArr)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, wipeVbo)
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, wArr.size * 4, wBuf, GLES30.GL_STATIC_DRAW)
        } else {
            wipeVertexCount = 0
        }
    }

    private fun rebuildModelBuffer() {
        val geom = pendingModel
        if (geom == null || geom.triangleCount <= 0) {
            modelVertexCount = 0
            return
        }
        val data = geom.vertexData
        modelVertexCount = geom.triangleCount * 3
        val buf = GlShaderUtils.toNativeFloatBuffer(data)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, modelVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, data.size * 4, buf, GLES30.GL_STATIC_DRAW)
    }
}

@Composable
fun Slicer3DBedModelView(
    meshGeometry: PreparedMeshGeometry?,
    bedMinX: Float,
    bedMinY: Float,
    bedWidth: Float,
    bedDepth: Float,
    wipeTowerEnabled: Boolean,
    wipeTowerX: Float,
    wipeTowerY: Float,
    wipeTowerWidth: Float,
    isLoadingMesh: Boolean,
    modifier: Modifier = Modifier,
    onExpandFullscreen: (() -> Unit)? = null
) {
    val isCzech = LocalStrings.current.tabPrinter == "Tiskárna"
    val centerX = bedMinX + bedWidth * 0.5f
    val centerY = bedMinY + bedDepth * 0.5f
    val maxDim = max(bedWidth, bedDepth).coerceAtLeast(150f)

    val camera = remember {
        OrbitCamera3D(
            defaultTargetX = centerX,
            defaultTargetY = centerY,
            defaultTargetZ = (meshGeometry?.bounds?.centerZ ?: 18f).coerceIn(5f, 120f),
            defaultDistance = maxDim * 1.35f,
            minDistance = 30f,
            maxDistance = maxDim * 4.5f
        )
    }

    val renderer = remember { BedModelGlRenderer(camera) }
    var glViewRef by remember { mutableStateOf<GLSurfaceView?>(null) }
    var wireframe by remember { mutableStateOf(false) }

    LaunchedEffect(
        bedMinX, bedMinY, bedWidth, bedDepth,
        wipeTowerEnabled, wipeTowerX, wipeTowerY, wipeTowerWidth
    ) {
        camera.updateDefaults(
            targetX = centerX,
            targetY = centerY,
            targetZ = (meshGeometry?.bounds?.centerZ ?: 18f).coerceIn(5f, 120f),
            distance = maxDim * 1.35f,
            maxDistance = maxDim * 4.5f
        )
        renderer.updateBed(
            minX = bedMinX,
            minY = bedMinY,
            width = bedWidth,
            depth = bedDepth,
            wipeOn = wipeTowerEnabled,
            wX = wipeTowerX,
            wY = wipeTowerY,
            wW = wipeTowerWidth
        )
        glViewRef?.requestRender()
    }

    LaunchedEffect(meshGeometry) {
        renderer.updateModel(meshGeometry)
        meshGeometry?.bounds?.let { b ->
            camera.targetX = b.centerX.coerceIn(bedMinX, bedMinX + bedWidth)
            camera.targetY = b.centerY.coerceIn(bedMinY, bedMinY + bedDepth)
            camera.targetZ = b.centerZ.coerceIn(5f, 140f)
        }
        glViewRef?.requestRender()
    }

    LaunchedEffect(wireframe) {
        renderer.wireframeMode = wireframe
        glViewRef?.requestRender()
    }

    val outOfBounds = remember(meshGeometry, bedMinX, bedMinY, bedWidth, bedDepth) {
        val b = meshGeometry?.bounds ?: return@remember false
        b.minX < bedMinX - 0.5f ||
            b.maxX > bedMinX + bedWidth + 0.5f ||
            b.minY < bedMinY - 0.5f ||
            b.maxY > bedMinY + bedDepth + 0.5f
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0E131C))
            .clipToBounds()
            .orbitTouchControls(camera) { glViewRef?.requestRender() }
    ) {
        AndroidView(
            factory = { ctx ->
                GLSurfaceView(ctx).apply {
                    setEGLContextClientVersion(3)
                    setEGLConfigChooser(8, 8, 8, 8, 24, 0)
                    setRenderer(renderer)
                    renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
                    glViewRef = this
                }
            },
            update = { view ->
                glViewRef = view
                view.requestRender()
            },
            modifier = Modifier.fillMaxSize()
        )

        if (isLoadingMesh) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center).size(32.dp)
            )
        } else if (meshGeometry == null) {
            Text(
                text = if (isCzech) {
                    "Vyber 3D model nebo testovací kostku pro 3D náhled na podložce"
                } else {
                    "Choose a 3D model or test cube for live 3D bed preview"
                },
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF94A3B8),
                modifier = Modifier.align(Alignment.Center).padding(20.dp)
            )
        }

        // Top-left status badge
        meshGeometry?.let { geom ->
            Surface(
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                shape = RoundedCornerShape(8.dp),
                color = Color(0xB80B1018)
            ) {
                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                    Text(
                        text = String.format(
                            Locale.US,
                            "%.1f×%.1f×%.1f mm • %,d tri",
                            geom.bounds.sizeX,
                            geom.bounds.sizeY,
                            geom.bounds.sizeZ,
                            geom.triangleCount
                        ),
                        color = Color(0xFFE2E8F0),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (outOfBounds) {
                        Text(
                            text = if (isCzech) "⚠ Přesahuje rozměr podložky" else "⚠ Exceeds bed bounds",
                            color = Color(0xFFFBBF24),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Top-right Zoom & Expand buttons
        Row(
            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            FilledTonalIconButton(
                onClick = { camera.zoomBy(1.3f); glViewRef?.requestRender() },
                modifier = Modifier.size(30.dp)
            ) { Icon(Icons.Default.Add, contentDescription = "+", modifier = Modifier.size(16.dp)) }
            FilledTonalIconButton(
                onClick = { camera.zoomBy(1f / 1.3f); glViewRef?.requestRender() },
                modifier = Modifier.size(30.dp)
            ) { Text("−", fontWeight = FontWeight.Bold) }
            FilledTonalIconButton(
                onClick = { camera.resetIso(); glViewRef?.requestRender() },
                modifier = Modifier.size(30.dp)
            ) { Icon(Icons.Default.Refresh, contentDescription = "Reset", modifier = Modifier.size(16.dp)) }
            if (onExpandFullscreen != null) {
                FilledTonalIconButton(
                    onClick = onExpandFullscreen,
                    modifier = Modifier.size(30.dp)
                ) { Text("⛶", fontSize = 13.sp, fontWeight = FontWeight.Bold) }
            }
        }

        // Bottom camera presets & wireframe toggle
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color(0x990A0E16))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = { camera.resetIso(); glViewRef?.requestRender() },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.height(28.dp)
            ) { Text("Iso", fontSize = 11.sp, color = Color(0xFF93C5FD)) }
            TextButton(
                onClick = { camera.presetTop(); glViewRef?.requestRender() },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.height(28.dp)
            ) { Text(if (isCzech) "Shora" else "Top", fontSize = 11.sp, color = Color(0xFF93C5FD)) }
            TextButton(
                onClick = { camera.presetFront(); glViewRef?.requestRender() },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.height(28.dp)
            ) { Text(if (isCzech) "Zepředu" else "Front", fontSize = 11.sp, color = Color(0xFF93C5FD)) }
            Spacer(Modifier.weight(1f))
            TextButton(
                onClick = { wireframe = !wireframe },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.height(28.dp)
            ) {
                Text(
                    text = if (wireframe) (if (isCzech) "Plný" else "Solid") else (if (isCzech) "Síť" else "Wire"),
                    fontSize = 11.sp,
                    color = if (wireframe) Color(0xFFFDE047) else Color(0xFFCBD5E1)
                )
            }
        }
    }
}

private class Gcode3DGlRenderer(
    private val camera: OrbitCamera3D
) : GLSurfaceView.Renderer {

    private var lineProg = 0
    private var lineMvpLoc = -1
    private var bedVbo = 0
    private var bedVertexCount = 0
    private var pathVbo = 0
    private var pathVertexCount = 0
    private var nozzleVbo = 0
    private var nozzleVertexCount = 0

    @Volatile private var pendingBedDirty = true
    @Volatile private var pendingPathDirty = true
    @Volatile private var pendingNozzleDirty = true

    private var bedMinX = 0f
    private var bedMinY = 0f
    private var bedMaxX = 250f
    private var bedMaxY = 250f
    private var model: GcodeToolpathModel? = null
    private var maxLayerIdx = 0
    private var showTravel = false
    private var colorByHeight = false
    private var toolColors: List<Color> = emptyList()
    private var liveNozzle: Triple<Float, Float, Float>? = null

    private var viewW = 1
    private var viewH = 1
    private val mvp = FloatArray(16)

    fun updateBed(minX: Float, minY: Float, maxX: Float, maxY: Float) {
        bedMinX = minX
        bedMinY = minY
        bedMaxX = maxX
        bedMaxY = maxY
        pendingBedDirty = true
    }

    fun updateToolpath(
        gcode: GcodeToolpathModel,
        layerIdx: Int,
        travel: Boolean,
        heightColor: Boolean,
        colors: List<Color>
    ) {
        model = gcode
        maxLayerIdx = layerIdx
        showTravel = travel
        colorByHeight = heightColor
        toolColors = colors
        pendingPathDirty = true
    }

    fun updateLiveNozzle(pos: Triple<Float, Float, Float>?) {
        liveNozzle = pos
        pendingNozzleDirty = true
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0.04f, 0.055f, 0.09f, 1.0f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        lineProg = GlShaderUtils.compileProgram(LINE_VERT_SRC, LINE_FRAG_SRC)
        lineMvpLoc = GLES30.glGetUniformLocation(lineProg, "uMvp")

        val ids = IntArray(3)
        GLES30.glGenBuffers(3, ids, 0)
        bedVbo = ids[0]
        pathVbo = ids[1]
        nozzleVbo = ids[2]

        pendingBedDirty = true
        pendingPathDirty = true
        pendingNozzleDirty = true
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewW = max(1, width)
        viewH = max(1, height)
        GLES30.glViewport(0, 0, viewW, viewH)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        if (pendingBedDirty) {
            rebuildBed()
            pendingBedDirty = false
        }
        if (pendingPathDirty) {
            rebuildPath()
            pendingPathDirty = false
        }
        if (pendingNozzleDirty) {
            rebuildNozzle()
            pendingNozzleDirty = false
        }

        camera.computeViewProjectionMatrix(viewW, viewH, mvp)
        GLES30.glUseProgram(lineProg)
        GLES30.glUniformMatrix4fv(lineMvpLoc, 1, false, mvp, 0)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glEnableVertexAttribArray(1)

        if (bedVertexCount > 0) {
            GLES30.glLineWidth(1.3f)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, bedVbo)
            GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 28, 0)
            GLES30.glVertexAttribPointer(1, 4, GLES30.GL_FLOAT, false, 28, 12)
            GLES30.glDrawArrays(GLES30.GL_LINES, 0, bedVertexCount)
        }

        if (pathVertexCount > 0) {
            GLES30.glLineWidth(2.4f)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, pathVbo)
            GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 28, 0)
            GLES30.glVertexAttribPointer(1, 4, GLES30.GL_FLOAT, false, 28, 12)
            GLES30.glDrawArrays(GLES30.GL_LINES, 0, pathVertexCount)
        }

        if (nozzleVertexCount > 0) {
            GLES30.glLineWidth(3.0f)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, nozzleVbo)
            GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 28, 0)
            GLES30.glVertexAttribPointer(1, 4, GLES30.GL_FLOAT, false, 28, 12)
            GLES30.glDrawArrays(GLES30.GL_LINES, 0, nozzleVertexCount)
        }

        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    private fun rebuildBed() {
        val list = ArrayList<Float>(1024)
        fun addLine(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, r: Float, g: Float, b: Float, a: Float) {
            list.add(ax); list.add(ay); list.add(az); list.add(r); list.add(g); list.add(b); list.add(a)
            list.add(bx); list.add(by); list.add(bz); list.add(r); list.add(g); list.add(b); list.add(a)
        }

        val step = 50f
        var gx = ceil(bedMinX / step) * step
        while (gx <= bedMaxX + 0.01f) {
            addLine(gx, bedMinY, 0f, gx, bedMaxY, 0f, 0.16f, 0.22f, 0.30f, 0.85f)
            gx += step
        }
        var gy = ceil(bedMinY / step) * step
        while (gy <= bedMaxY + 0.01f) {
            addLine(bedMinX, gy, 0f, bedMaxX, gy, 0f, 0.16f, 0.22f, 0.30f, 0.85f)
            gy += step
        }

        addLine(bedMinX, bedMinY, 0.02f, bedMaxX, bedMinY, 0.02f, 0.35f, 0.55f, 0.82f, 1f)
        addLine(bedMaxX, bedMinY, 0.02f, bedMaxX, bedMaxY, 0.02f, 0.35f, 0.55f, 0.82f, 1f)
        addLine(bedMaxX, bedMaxY, 0.02f, bedMinX, bedMaxY, 0.02f, 0.35f, 0.55f, 0.82f, 1f)
        addLine(bedMinX, bedMaxY, 0.02f, bedMinX, bedMinY, 0.02f, 0.35f, 0.55f, 0.82f, 1f)

        addLine(bedMinX, bedMinY, 0.1f, bedMinX + 30f, bedMinY, 0.1f, 0.95f, 0.28f, 0.28f, 1f)
        addLine(bedMinX, bedMinY, 0.1f, bedMinX, bedMinY + 30f, 0.1f, 0.28f, 0.90f, 0.42f, 1f)
        addLine(bedMinX, bedMinY, 0.1f, bedMinX, bedMinY, 30f, 0.28f, 0.62f, 0.98f, 1f)

        val arr = list.toFloatArray()
        bedVertexCount = arr.size / 7
        val buf = GlShaderUtils.toNativeFloatBuffer(arr)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, bedVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, arr.size * 4, buf, GLES30.GL_STATIC_DRAW)
    }

    private fun rebuildPath() {
        val m = model
        if (m == null || m.layers.isEmpty()) {
            pathVertexCount = 0
            return
        }
        val safeMax = maxLayerIdx.coerceIn(0, m.layers.lastIndex)
        var totalSegEstimate = 0
        for (li in 0..safeMax) {
            totalSegEstimate += m.layers[li].segmentCount
        }
        // Keep GPU buffer smooth under ~160k segments by striding older layers on massive prints
        val maxRenderSegs = 160_000
        val globalStride = if (totalSegEstimate > maxRenderSegs) {
            max(1, totalSegEstimate / maxRenderSegs)
        } else 1

        val approxSegs = min(totalSegEstimate, maxRenderSegs + 4096)
        val out = FloatArray(approxSegs * 14)
        var outPos = 0

        val totalLayersFloat = max(1, m.layers.size - 1).toFloat()
        for (li in 0..safeMax) {
            val layer = m.layers[li]
            val arr = layer.packed
            val z = layer.z
            val isTop = li == safeMax
            val stride = if (isTop) 1 else globalStride
            val step = stride * 6

            val hFrac = (li.toFloat() / totalLayersFloat).coerceIn(0f, 1f)
            val dim = if (isTop) 1.0f else 0.78f

            var i = 0
            while (i + 5 < arr.size && outPos + 14 <= out.size) {
                val isTravel = arr[i + 5] >= 0.5f
                if (!isTravel || showTravel) {
                    val r: Float
                    val g: Float
                    val b: Float
                    val a: Float
                    if (isTravel) {
                        r = 0.35f; g = 0.55f; b = 0.72f; a = if (isTop) 0.45f else 0.18f
                    } else if (colorByHeight) {
                        // Cool blue -> cyan -> green -> amber -> coral by Z layer
                        r = (0.20f + 0.78f * hFrac) * dim
                        g = (0.55f + 0.38f * sin(hFrac * PI.toFloat())) * dim
                        b = (0.95f - 0.72f * hFrac) * dim
                        a = if (isTop) 1.0f else 0.92f
                    } else {
                        val tIdx = arr[i + 4].toInt().coerceIn(0, (toolColors.size - 1).coerceAtLeast(0))
                        val c = toolColors.getOrNull(tIdx) ?: Color(0xFF38BDF8)
                        r = c.red * dim
                        g = c.green * dim
                        b = c.blue * dim
                        a = if (isTop) 1.0f else 0.92f
                    }
                    out[outPos] = arr[i]; out[outPos + 1] = arr[i + 1]; out[outPos + 2] = z
                    out[outPos + 3] = r; out[outPos + 4] = g; out[outPos + 5] = b; out[outPos + 6] = a

                    out[outPos + 7] = arr[i + 2]; out[outPos + 8] = arr[i + 3]; out[outPos + 9] = z
                    out[outPos + 10] = r; out[outPos + 11] = g; out[outPos + 12] = b; out[outPos + 13] = a
                    outPos += 14
                }
                i += step
            }
        }

        pathVertexCount = outPos / 7
        val buf = GlShaderUtils.toNativeFloatBuffer(out.copyOf(outPos))
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, pathVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, outPos * 4, buf, GLES30.GL_STATIC_DRAW)
    }

    private fun rebuildNozzle() {
        val pos = liveNozzle
        if (pos == null) {
            nozzleVertexCount = 0
            return
        }
        val (nx, ny, nz) = pos
        val topZ = nz + 14f
        val r = 3.5f
        val arr = floatArrayOf(
            nx, ny, nz, 1f, 0.25f, 0.25f, 1f, nx - r, ny - r, topZ, 1f, 0.45f, 0.25f, 1f,
            nx, ny, nz, 1f, 0.25f, 0.25f, 1f, nx + r, ny - r, topZ, 1f, 0.45f, 0.25f, 1f,
            nx, ny, nz, 1f, 0.25f, 0.25f, 1f, nx + r, ny + r, topZ, 1f, 0.45f, 0.25f, 1f,
            nx, ny, nz, 1f, 0.25f, 0.25f, 1f, nx - r, ny + r, topZ, 1f, 0.45f, 0.25f, 1f
        )
        nozzleVertexCount = arr.size / 7
        val buf = GlShaderUtils.toNativeFloatBuffer(arr)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, nozzleVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, arr.size * 4, buf, GLES30.GL_STATIC_DRAW)
    }
}

@Composable
fun Gcode3DToolpathView(
    model: GcodeToolpathModel,
    maxLayerIdx: Int,
    showTravel: Boolean,
    colorByHeight: Boolean,
    toolColors: List<Color>,
    bedMinX: Float,
    bedMinY: Float,
    bedMaxX: Float,
    bedMaxY: Float,
    modifier: Modifier = Modifier,
    liveNozzlePos: Triple<Float, Float, Float>? = null
) {
    val isCzech = LocalStrings.current.tabPrinter == "Tiskárna"
    val centerX = (model.minX + model.maxX) * 0.5f
    val centerY = (model.minY + model.maxY) * 0.5f
    val maxZ = model.layers.lastOrNull()?.z ?: 20f
    val span = max(max(bedMaxX - bedMinX, bedMaxY - bedMinY), 140f)

    val camera = remember {
        OrbitCamera3D(
            defaultTargetX = if (centerX.isFinite()) centerX else (bedMinX + bedMaxX) * 0.5f,
            defaultTargetY = if (centerY.isFinite()) centerY else (bedMinY + bedMaxY) * 0.5f,
            defaultTargetZ = (maxZ * 0.35f).coerceIn(5f, 140f),
            defaultDistance = span * 1.25f,
            minDistance = 25f,
            maxDistance = span * 4.5f
        )
    }

    val renderer = remember { Gcode3DGlRenderer(camera) }
    var glViewRef by remember { mutableStateOf<GLSurfaceView?>(null) }

    LaunchedEffect(model.filename, bedMinX, bedMinY, bedMaxX, bedMaxY) {
        val tx = if (centerX.isFinite()) centerX else (bedMinX + bedMaxX) * 0.5f
        val ty = if (centerY.isFinite()) centerY else (bedMinY + bedMaxY) * 0.5f
        val tz = (maxZ * 0.35f).coerceIn(5f, 140f)
        camera.updateDefaults(tx, ty, tz, span * 1.25f, span * 4.5f)
        camera.resetIso()
        renderer.updateBed(bedMinX, bedMinY, bedMaxX, bedMaxY)
        glViewRef?.requestRender()
    }

    LaunchedEffect(model, maxLayerIdx, showTravel, colorByHeight, toolColors) {
        renderer.updateToolpath(model, maxLayerIdx, showTravel, colorByHeight, toolColors)
        glViewRef?.requestRender()
    }

    LaunchedEffect(liveNozzlePos) {
        renderer.updateLiveNozzle(liveNozzlePos)
        glViewRef?.requestRender()
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF0A0F18))
            .clipToBounds()
            .orbitTouchControls(camera) { glViewRef?.requestRender() }
    ) {
        AndroidView(
            factory = { ctx ->
                GLSurfaceView(ctx).apply {
                    setEGLContextClientVersion(3)
                    setEGLConfigChooser(8, 8, 8, 8, 24, 0)
                    setRenderer(renderer)
                    renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
                    glViewRef = this
                }
            },
            update = { view ->
                glViewRef = view
                view.requestRender()
            },
            modifier = Modifier.fillMaxSize()
        )

        Row(
            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            FilledTonalIconButton(
                onClick = { camera.zoomBy(1.3f); glViewRef?.requestRender() },
                modifier = Modifier.size(30.dp)
            ) { Icon(Icons.Default.Add, contentDescription = "+", modifier = Modifier.size(16.dp)) }
            FilledTonalIconButton(
                onClick = { camera.zoomBy(1f / 1.3f); glViewRef?.requestRender() },
                modifier = Modifier.size(30.dp)
            ) { Text("−", fontWeight = FontWeight.Bold) }
            FilledTonalIconButton(
                onClick = { camera.resetIso(); glViewRef?.requestRender() },
                modifier = Modifier.size(30.dp)
            ) { Icon(Icons.Default.Refresh, contentDescription = "Reset", modifier = Modifier.size(16.dp)) }
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color(0x990A0E16))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TextButton(
                onClick = { camera.resetIso(); glViewRef?.requestRender() },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.height(28.dp)
            ) { Text("Iso", fontSize = 11.sp, color = Color(0xFF93C5FD)) }
            TextButton(
                onClick = { camera.presetTop(); glViewRef?.requestRender() },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.height(28.dp)
            ) { Text(if (isCzech) "Shora" else "Top", fontSize = 11.sp, color = Color(0xFF93C5FD)) }
            TextButton(
                onClick = { camera.presetFront(); glViewRef?.requestRender() },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.height(28.dp)
            ) { Text(if (isCzech) "Zepředu" else "Front", fontSize = 11.sp, color = Color(0xFF93C5FD)) }
        }
    }
}
