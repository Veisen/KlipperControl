package cz.klipper.klippercontrol.web

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

object WebGcodeToolpathParser {
    private class FloatGrowList(initialCap: Int = 512) {
        private var buf = FloatArray(initialCap)
        var size: Int = 0
            private set

        fun addSegment(x1: Float, y1: Float, x2: Float, y2: Float, tool: Float, travel: Float) {
            if (size + 6 > buf.size) {
                buf = buf.copyOf(max(buf.size * 2, size + 64))
            }
            buf[size] = x1
            buf[size + 1] = y1
            buf[size + 2] = x2
            buf[size + 3] = y2
            buf[size + 4] = tool
            buf[size + 5] = travel
            size += 6
        }

        fun toFloatArray(): FloatArray = buf.copyOf(size)
    }

    private fun r1(v: Float): Double = (v * 10f).roundToInt() / 10.0

    fun parseToJson(
        filename: String,
        input: InputStream,
        maxBytes: Long = 35L * 1024 * 1024L,
        maxSegments: Int = 140_000
    ): JSONObject {
        val reader = BufferedReader(InputStreamReader(input, Charsets.UTF_8), 64 * 1024)
        val layers = ArrayList<Pair<Float, FloatArray>>(256)
        var curBuf = FloatGrowList(1024)
        var curLayerZ = 0f
        var pendingLayerSplit = false
        var hasExtrusionInCurrentLayer = false

        var curX = 0f
        var curY = 0f
        var curZ = 0f
        var curE = 0f
        var curTool = 0
        var relativeXYZ = false
        var relativeE = false

        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY

        var totalSegs = 0
        var bytesRead = 0L
        var truncated = false

        fun flushLayerIfNonEmpty(nextZ: Float) {
            if (curBuf.size > 0) {
                layers.add(curLayerZ to curBuf.toFloatArray())
                curBuf = FloatGrowList(1024)
            }
            curLayerZ = nextZ
            hasExtrusionInCurrentLayer = false
            pendingLayerSplit = false
        }

        fun recordSeg(x1: Float, y1: Float, x2: Float, y2: Float, isTravel: Boolean) {
            if (totalSegs >= maxSegments) {
                truncated = true
                return
            }
            if (abs(x2 - x1) < 0.001f && abs(y2 - y1) < 0.001f) return
            curBuf.addSegment(x1, y1, x2, y2, curTool.toFloat(), if (isTravel) 1f else 0f)
            totalSegs++
            if (!isTravel) {
                hasExtrusionInCurrentLayer = true
                if (x1 < minX) minX = x1
                if (x2 < minX) minX = x2
                if (x1 > maxX) maxX = x1
                if (x2 > maxX) maxX = x2
                if (y1 < minY) minY = y1
                if (y2 < minY) minY = y2
                if (y1 > maxY) maxY = y1
                if (y2 > maxY) maxY = y2
            }
        }

        while (true) {
            val rawLine = reader.readLine() ?: break
            bytesRead += rawLine.length + 1
            if (bytesRead > maxBytes || totalSegs >= maxSegments) {
                truncated = true
                break
            }

            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue

            val semiIdx = trimmed.indexOf(';')
            if (semiIdx >= 0) {
                val comment = trimmed.substring(semiIdx + 1).trim()
                if (comment.startsWith("LAYER_CHANGE", ignoreCase = true) ||
                    comment.startsWith("LAYER:", ignoreCase = true) ||
                    comment.startsWith("layer ", ignoreCase = true)
                ) {
                    if (hasExtrusionInCurrentLayer || curBuf.size > 0) {
                        pendingLayerSplit = true
                    }
                } else if (comment.startsWith("Z:", ignoreCase = true)) {
                    comment.substring(2).trim().toFloatOrNull()?.let { zHint ->
                        if (pendingLayerSplit) {
                            flushLayerIfNonEmpty(zHint)
                        } else if (abs(zHint - curLayerZ) > 0.015f && hasExtrusionInCurrentLayer) {
                            flushLayerIfNonEmpty(zHint)
                        }
                    }
                }
            }

            val cmdPart = (if (semiIdx >= 0) trimmed.substring(0, semiIdx) else trimmed).trim()
            if (cmdPart.isEmpty()) continue

            val upper = cmdPart.uppercase(Locale.US)
            val firstSpace = upper.indexOf(' ')
            val head = if (firstSpace > 0) upper.substring(0, firstSpace) else upper

            when {
                head == "G0" || head == "G1" -> {
                    val xVal = parseAxisParam(upper, 'X')
                    val yVal = parseAxisParam(upper, 'Y')
                    val zVal = parseAxisParam(upper, 'Z')
                    val eVal = parseAxisParam(upper, 'E')

                    val nx = if (xVal != null) (if (relativeXYZ) curX + xVal else xVal) else curX
                    val ny = if (yVal != null) (if (relativeXYZ) curY + yVal else yVal) else curY
                    val nz = if (zVal != null) (if (relativeXYZ) curZ + zVal else zVal) else curZ
                    val deltaE = if (eVal != null) (if (relativeE) eVal else (eVal - curE)) else 0f
                    val ne = if (eVal != null) (if (relativeE) curE + eVal else eVal) else curE

                    val isExtrude = deltaE > 0.0001f
                    if (isExtrude && (pendingLayerSplit || (abs(nz - curLayerZ) > 0.015f && hasExtrusionInCurrentLayer))) {
                        flushLayerIfNonEmpty(nz)
                    } else if (pendingLayerSplit && zVal != null && abs(nz - curLayerZ) > 0.001f) {
                        flushLayerIfNonEmpty(nz)
                    }

                    if (xVal != null || yVal != null) {
                        recordSeg(curX, curY, nx, ny, !isExtrude)
                    }
                    curX = nx; curY = ny; curZ = nz; curE = ne
                }

                head == "G2" || head == "G3" -> {
                    val cw = head == "G2"
                    val xVal = parseAxisParam(upper, 'X')
                    val yVal = parseAxisParam(upper, 'Y')
                    val zVal = parseAxisParam(upper, 'Z')
                    val eVal = parseAxisParam(upper, 'E')
                    val iVal = parseAxisParam(upper, 'I') ?: 0f
                    val jVal = parseAxisParam(upper, 'J') ?: 0f

                    val nx = if (xVal != null) (if (relativeXYZ) curX + xVal else xVal) else curX
                    val ny = if (yVal != null) (if (relativeXYZ) curY + yVal else yVal) else curY
                    val nz = if (zVal != null) (if (relativeXYZ) curZ + zVal else zVal) else curZ
                    val deltaE = if (eVal != null) (if (relativeE) eVal else (eVal - curE)) else 0f
                    val ne = if (eVal != null) (if (relativeE) curE + eVal else eVal) else curE
                    val isExtrude = deltaE > 0.0001f

                    if (isExtrude && (pendingLayerSplit || (abs(nz - curLayerZ) > 0.015f && hasExtrusionInCurrentLayer))) {
                        flushLayerIfNonEmpty(nz)
                    }

                    val cx = curX + iVal
                    val cy = curY + jVal
                    val r = sqrt(iVal * iVal + jVal * jVal)
                    if (r > 0.001f) {
                        val startA = atan2(curY - cy, curX - cx)
                        val endA = atan2(ny - cy, nx - cx)
                        var sweep = endA - startA
                        if (cw) {
                            if (sweep >= 0f) sweep -= (2.0 * PI).toFloat()
                        } else {
                            if (sweep <= 0f) sweep += (2.0 * PI).toFloat()
                        }
                        if (abs(sweep) < 0.0001f && abs(nx - curX) < 0.01f && abs(ny - curY) < 0.01f) {
                            sweep = if (cw) -(2.0 * PI).toFloat() else (2.0 * PI).toFloat()
                        }
                        val steps = max(4, min(20, ceil(abs(sweep) * r / 1.5f).toInt()))
                        var px = curX
                        var py = curY
                        for (sIdx in 1..steps) {
                            val t = sIdx.toFloat() / steps.toFloat()
                            val a = startA + sweep * t
                            val sx = if (sIdx == steps) nx else cx + r * cos(a)
                            val sy = if (sIdx == steps) ny else cy + r * sin(a)
                            recordSeg(px, py, sx, sy, !isExtrude)
                            px = sx; py = sy
                        }
                    } else {
                        recordSeg(curX, curY, nx, ny, !isExtrude)
                    }
                    curX = nx; curY = ny; curZ = nz; curE = ne
                }

                head == "G90" -> relativeXYZ = false
                head == "G91" -> relativeXYZ = true
                head == "M82" -> relativeE = false
                head == "M83" -> relativeE = true
                head == "G92" -> {
                    parseAxisParam(upper, 'X')?.let { curX = it }
                    parseAxisParam(upper, 'Y')?.let { curY = it }
                    parseAxisParam(upper, 'Z')?.let { curZ = it }
                    parseAxisParam(upper, 'E')?.let { curE = it }
                }
                head.length in 2..3 && head[0] == 'T' && head[1].isDigit() -> {
                    curTool = head.substring(1).toIntOrNull()?.coerceIn(0, 9) ?: 0
                }
            }
        }

        if (curBuf.size > 0) {
            layers.add(curLayerZ to curBuf.toFloatArray())
        }

        if (!minX.isFinite() || !maxX.isFinite() || !minY.isFinite() || !maxY.isFinite()) {
            minX = 0f; maxX = 220f; minY = 0f; maxY = 220f
        }

        val layersArr = JSONArray()
        layers.forEachIndexed { idx, (z, arr) ->
            val segsArr = JSONArray()
            var i = 0
            while (i + 5 < arr.size) {
                segsArr.put(r1(arr[i]))
                segsArr.put(r1(arr[i + 1]))
                segsArr.put(r1(arr[i + 2]))
                segsArr.put(r1(arr[i + 3]))
                segsArr.put(arr[i + 4].toInt())
                segsArr.put(arr[i + 5].toInt())
                i += 6
            }
            layersArr.put(JSONObject().apply {
                put("index", idx)
                put("z", (z * 100f).roundToInt() / 100.0)
                put("segs", segsArr)
            })
        }

        return JSONObject().apply {
            put("filename", filename)
            put("minX", r1(minX))
            put("maxX", r1(maxX))
            put("minY", r1(minY))
            put("maxY", r1(maxY))
            put("totalSegments", totalSegs)
            put("truncated", truncated)
            put("layers", layersArr)
        }
    }

    private fun parseAxisParam(line: String, axis: Char): Float? {
        var idx = 0
        val len = line.length
        while (idx < len) {
            val ch = line[idx]
            if (ch == axis && (idx == 0 || line[idx - 1] == ' ' || line[idx - 1] == '\t')) {
                var end = idx + 1
                while (end < len) {
                    val c = line[end]
                    if ((c in '0'..'9') || c == '.' || c == '-' || c == '+') end++ else break
                }
                if (end > idx + 1) return line.substring(idx + 1, end).toFloatOrNull()
            }
            idx++
        }
        return null
    }
}
