package cz.klipper.klippercontrol

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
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
