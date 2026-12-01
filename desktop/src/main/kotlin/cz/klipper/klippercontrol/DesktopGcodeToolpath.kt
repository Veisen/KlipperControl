package cz.klipper.klippercontrol

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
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
import kotlin.math.sin
import kotlin.math.sqrt

class GcodeLayer(
    val index: Int,
    val z: Float,
    val packed: FloatArray
) {
    val segmentCount: Int get() = packed.size / 6
}

data class GcodeToolpathModel(
    val filename: String,
    val layers: List<GcodeLayer>,
    val minX: Float,
    val maxX: Float,
    val minY: Float,
    val maxY: Float,
    val totalSegments: Int,
    val truncated: Boolean
)

object GcodeToolpathParser {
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

    fun parse(
        filename: String,
        input: InputStream,
        maxBytes: Long = 45L * 1024 * 1024L,
        maxSegments: Int = 220_000
    ): GcodeToolpathModel {
        val reader = BufferedReader(InputStreamReader(input, Charsets.UTF_8), 64 * 1024)
        val layers = ArrayList<GcodeLayer>(256)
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
                layers.add(GcodeLayer(layers.size, curLayerZ, curBuf.toFloatArray()))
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
            layers.add(GcodeLayer(layers.size, curLayerZ, curBuf.toFloatArray()))
        }

        if (!minX.isFinite() || !maxX.isFinite() || !minY.isFinite() || !maxY.isFinite()) {
            minX = 0f; maxX = 220f; minY = 0f; maxY = 220f
        }

        return GcodeToolpathModel(
            filename = filename,
            layers = layers,
            minX = minX,
            maxX = maxX,
            minY = minY,
            maxY = maxY,
            totalSegments = totalSegs,
            truncated = truncated
        )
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

private data class DesktopGcodePreviewStrings(
    val title: String,
    val btnLabel: String,
    val layerLabel: String,
    val showTravel: String,
    val ghostLayers: String,
    val autoFollow: String,
    val resetView: String,
    val loading: String,
    val empty: String,
    val truncatedHint: String
)

private fun resolveDesktopGcodePreviewStrings(tabPrinter: String): DesktopGcodePreviewStrings {
    val lang = when (tabPrinter) {
        "Tiskárna" -> "cs"
        "Drucker" -> "de"
        "Drukarka" -> "pl"
        "Impresora" -> "es"
        "Imprimante" -> "fr"
        "打印机" -> "zh"
        else -> "en"
    }
    return when (lang) {
        "cs" -> DesktopGcodePreviewStrings(
            title = "Náhled dráhy (G-code)",
            btnLabel = "2D/3D",
            layerLabel = "Vrstva",
            showTravel = "Přejezdy",
            ghostLayers = "Všechny vrstvy",
            autoFollow = "Sledovat tisk",
            resetView = "Reset",
            loading = "Načítám a parsuji G-code...",
            empty = "Soubor neobsahuje žádné tiskové dráhy.",
            truncatedHint = "Velký soubor zkrácen pro rychlý náhled"
        )
        "de" -> DesktopGcodePreviewStrings(
            title = "Werkzeugweg-Vorschau",
            btnLabel = "2D/3D",
            layerLabel = "Schicht",
            showTravel = "Leerfahrten",
            ghostLayers = "Alle Schichten",
            autoFollow = "Live folgen",
            resetView = "Reset",
            loading = "G-Code wird geladen...",
            empty = "Keine Druckpfade gefunden.",
            truncatedHint = "Große Datei für schnelle Vorschau gekürzt"
        )
        "pl" -> DesktopGcodePreviewStrings(
            title = "Podgląd ścieżki (G-code)",
            btnLabel = "2D/3D",
            layerLabel = "Warstwa",
            showTravel = "Przejazdy",
            ghostLayers = "Wszystkie warstwy",
            autoFollow = "Śledź druk",
            resetView = "Reset",
            loading = "Ładowanie i analiza G-code...",
            empty = "Brak ścieżek druku w pliku.",
            truncatedHint = "Duży plik skrócony dla szybkości"
        )
        "es" -> DesktopGcodePreviewStrings(
            title = "Vista de trayectoria (G-code)",
            btnLabel = "2D/3D",
            layerLabel = "Capa",
            showTravel = "Desplazamientos",
            ghostLayers = "Todas las capas",
            autoFollow = "Seguir impresión",
            resetView = "Reiniciar",
            loading = "Cargando y analizando G-code...",
            empty = "No hay trayectorias de impresión.",
            truncatedHint = "Archivo grande truncado para vista rápida"
        )
        "fr" -> DesktopGcodePreviewStrings(
            title = "Aperçu du parcours (G-code)",
            btnLabel = "2D/3D",
            layerLabel = "Couche",
            showTravel = "Déplacements",
            ghostLayers = "Toutes couches",
            autoFollow = "Suivre l'impression",
            resetView = "Réinitialiser",
            loading = "Chargement et analyse du G-code...",
            empty = "Aucun parcours d'impression trouvé.",
            truncatedHint = "Fichier volumineux tronqué pour la fluidité"
        )
        "zh" -> DesktopGcodePreviewStrings(
            title = "刀路预览 (G-code)",
            btnLabel = "2D/3D",
            layerLabel = "层",
            showTravel = "空驶路径",
            ghostLayers = "所有层背景",
            autoFollow = "跟随打印",
            resetView = "重置",
            loading = "正在加载并解析 G-code...",
            empty = "文件中没有打印路径。",
            truncatedHint = "文件过大，已截断以保持流畅"
        )
        else -> DesktopGcodePreviewStrings(
            title = "G-Code Toolpath Preview",
            btnLabel = "2D/3D",
            layerLabel = "Layer",
            showTravel = "Travel",
            ghostLayers = "All layers",
            autoFollow = "Follow live",
            resetView = "Reset",
            loading = "Loading & parsing G-code...",
            empty = "No printable toolpaths found.",
            truncatedHint = "Large file truncated for fast preview"
        )
    }
}

private val DesktopToolColors = listOf(
    Color(0xFF38BDF8),
    Color(0xFFFB923C),
    Color(0xFF34D399),
    Color(0xFFC084FC),
    Color(0xFFFACC15),
    Color(0xFFF472B6)
)

@Composable
fun desktopGcodePreviewButtonLabel(): String {
    return resolveDesktopGcodePreviewStrings(LocalStrings.current.tabPrinter).btnLabel
}

private fun zGradientColor(ratio: Float): Color {
    val r = ratio.coerceIn(0f, 1f)
    return when {
        r < 0.33f -> {
            val k = r / 0.33f
            Color(
                red = (56f + k * 20f) / 255f,
                green = (189f + k * 40f) / 255f,
                blue = (248f - k * 80f) / 255f
            )
        }
        r < 0.66f -> {
            val k = (r - 0.33f) / 0.33f
            Color(
                red = (76f + k * 174f) / 255f,
                green = (229f - k * 35f) / 255f,
                blue = (168f - k * 140f) / 255f
            )
        }
        else -> {
            val k = (r - 0.66f) / 0.34f
            Color(
                red = (250f - k * 6f) / 255f,
                green = (194f - k * 100f) / 255f,
                blue = (28f + k * 154f) / 255f
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun DesktopGcodeToolpathPreviewDialog(
    filename: String,
    moonraker: MoonrakerClient,
    state: PrinterState,
    localGcodeFile: File? = null,
    initial3D: Boolean = false,
    customToolColors: List<Color> = emptyList(),
    onDismiss: () -> Unit
) {
    val s = LocalStrings.current
    val gs = remember(s.tabPrinter) { resolveDesktopGcodePreviewStrings(s.tabPrinter) }
    var is3DTitle by remember(filename, initial3D) { mutableStateOf(initial3D) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("${if (is3DTitle) "3D" else "2D"} ${gs.title}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        filename.substringAfterLast("/"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = s.close)
                }
            }
        },
        text = {
            DesktopGcodeToolpathViewport(
                filename = filename,
                moonraker = moonraker,
                state = state,
                localGcodeFile = localGcodeFile,
                initial3D = initial3D,
                customToolColors = customToolColors,
                onModeChanged = { is3DTitle = it },
                modifier = Modifier.widthIn(min = 560.dp, max = 820.dp)
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(s.close) }
        }
    )
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun DesktopGcodeToolpathViewport(
    filename: String,
    moonraker: MoonrakerClient,
    state: PrinterState,
    localGcodeFile: File? = null,
    initial3D: Boolean = false,
    customToolColors: List<Color> = emptyList(),
    canvasHeight: androidx.compose.ui.unit.Dp = 400.dp,
    onModeChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val s = LocalStrings.current
    val gs = remember(s.tabPrinter) { resolveDesktopGcodePreviewStrings(s.tabPrinter) }
    val palette = remember(customToolColors) {
        if (customToolColors.isNotEmpty()) customToolColors else DesktopToolColors
    }
    var model by remember(filename, localGcodeFile) { mutableStateOf<GcodeToolpathModel?>(null) }
    var isLoading by remember(filename, localGcodeFile) { mutableStateOf(true) }
    var errorMsg by remember(filename, localGcodeFile) { mutableStateOf<String?>(null) }

    val isPrintingSameFile = localGcodeFile == null && state.filename.isNotBlank() && (
        state.filename.equals(filename, ignoreCase = true) ||
            state.filename.substringAfterLast("/").equals(filename.substringAfterLast("/"), ignoreCase = true)
    ) && (state.printState == "printing" || state.printState == "paused")

    var is3D by remember(filename, initial3D) { mutableStateOf(initial3D) }
    var colorByZ by remember { mutableStateOf(false) }
    var autoFollow by remember(filename) { mutableStateOf(isPrintingSameFile) }
    var showTravel by remember { mutableStateOf(false) }
    var showGhost by remember(filename) { mutableStateOf(true) }
    var selectedLayerIdx by remember(filename) { mutableIntStateOf(0) }
    var zoom by remember(filename) { mutableFloatStateOf(1f) }
    var panOffset by remember(filename) { mutableStateOf(Offset.Zero) }
    var yaw3d by remember(filename) { mutableFloatStateOf(-0.65f) }
    var pitch3d by remember(filename) { mutableFloatStateOf(0.68f) }
    var zoom3d by remember(filename) { mutableFloatStateOf(1f) }

    LaunchedEffect(is3D) { onModeChanged(is3D) }

    LaunchedEffect(filename, localGcodeFile) {
        isLoading = true
        errorMsg = null
        model = null
        if (localGcodeFile != null) {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    localGcodeFile.inputStream().use { GcodeToolpathParser.parse(filename, it) }
                }
            }
            isLoading = false
            res.onSuccess { parsed ->
                model = parsed
                if (parsed.layers.isNotEmpty()) {
                    selectedLayerIdx = if (initial3D) parsed.layers.lastIndex else 0
                }
            }.onFailure { err ->
                errorMsg = err.message ?: s.errorPrefix
            }
        } else {
            moonraker.streamGcodeToolpath(filename) { parsed, err ->
                isLoading = false
                if (parsed != null) {
                    model = parsed
                    if (!isPrintingSameFile && parsed.layers.isNotEmpty()) {
                        selectedLayerIdx = if (initial3D) parsed.layers.lastIndex else 0
                    }
                } else {
                    errorMsg = err ?: s.errorPrefix
                }
            }
        }
    }

    LaunchedEffect(model, isPrintingSameFile, autoFollow, state.currentLayer, state.toolheadZ) {
        val m = model ?: return@LaunchedEffect
        if (!isPrintingSameFile || !autoFollow || m.layers.isEmpty()) return@LaunchedEffect
        val target = when {
            state.currentLayer > 0 -> (state.currentLayer - 1).coerceIn(0, m.layers.lastIndex)
            state.toolheadZ != null -> {
                val z = state.toolheadZ
                m.layers.indices.minByOrNull { abs(m.layers[it].z - z) } ?: 0
            }
            else -> selectedLayerIdx
        }
        selectedLayerIdx = target
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
                if (isLoading) {
                    Box(modifier = Modifier.fillMaxWidth().height(360.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator()
                            Text(gs.loading, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                } else if (errorMsg != null) {
                    Text("${s.errorPrefix}: $errorMsg", color = MaterialTheme.colorScheme.error)
                } else {
                    val m = model
                    if (m == null || m.layers.isEmpty()) {
                        Text(gs.empty, style = MaterialTheme.typography.bodyMedium)
                    } else {
                        val safeIdx = selectedLayerIdx.coerceIn(0, m.layers.lastIndex)
                        val curLayer = m.layers[safeIdx]
                        val bedMinX = min(state.bedMinX, m.minX)
                        val bedMaxX = max(state.bedMaxX, m.maxX)
                        val bedMinY = min(state.bedMinY, m.minY)
                        val bedMaxY = max(state.bedMaxY, m.maxY)
                        val worldW = max(50f, bedMaxX - bedMinX)
                        val worldH = max(50f, bedMaxY - bedMinY)

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(canvasHeight)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF0A0F18))
                                .clipToBounds()
                                .onPointerEvent(PointerEventType.Scroll) { ev ->
                                    val deltaY = ev.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                                    if (deltaY != 0f) {
                                        val factor = if (deltaY < 0f) 1.15f else 0.87f
                                        if (is3D) zoom3d = (zoom3d * factor).coerceIn(0.4f, 8f)
                                        else zoom = (zoom * factor).coerceIn(0.6f, 14f)
                                    }
                                }
                                .pointerInput(m, is3D) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        if (is3D) {
                                            yaw3d -= dragAmount.x * 0.008f
                                            pitch3d = (pitch3d + dragAmount.y * 0.008f).coerceIn(-0.2f, 1.5f)
                                        } else {
                                            panOffset = Offset(panOffset.x + dragAmount.x, panOffset.y + dragAmount.y)
                                        }
                                    }
                                }
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                if (is3D) {
                                    val maxZ = max(20f, m.layers.last().z)
                                    val midX = (state.bedMinX + state.bedMaxX) / 2f
                                    val midY = (state.bedMinY + state.bedMaxY) / 2f
                                    val midZ = min(maxZ * 0.4f, 80f)
                                    val span = max(max(state.bedMaxX - state.bedMinX, state.bedMaxY - state.bedMinY), max(maxZ, 80f))
                                    val effScale = (min(size.width, size.height) * 0.62f / span) * zoom3d

                                    val cy = cos(yaw3d)
                                    val sy_ = sin(yaw3d)
                                    val cp = cos(pitch3d)
                                    val sp = sin(pitch3d)
                                    val camDist = span * 2.8f

                                    fun proj(wx: Float, wy: Float, wz: Float): Offset {
                                        val dx = wx - midX
                                        val dy = wy - midY
                                        val dz = wz - midZ
                                        val x1 = dx * cy - dy * sy_
                                        val y1 = dx * sy_ + dy * cy
                                        val y2 = y1 * cp - dz * sp
                                        val z2 = y1 * sp + dz * cp
                                        val persp = camDist / max(20f, camDist + y2)
                                        return Offset(
                                            size.width / 2f + x1 * effScale * persp,
                                            size.height * 0.56f - z2 * effScale * persp
                                        )
                                    }

                                    // Bed surface & grid
                                    val b0 = proj(state.bedMinX, state.bedMinY, 0f)
                                    val b1 = proj(state.bedMaxX, state.bedMinY, 0f)
                                    val b2 = proj(state.bedMaxX, state.bedMaxY, 0f)
                                    val b3 = proj(state.bedMinX, state.bedMaxY, 0f)
                                    val bedPoly = Path().apply {
                                        moveTo(b0.x, b0.y); lineTo(b1.x, b1.y); lineTo(b2.x, b2.y); lineTo(b3.x, b3.y); close()
                                    }
                                    drawPath(bedPoly, color = Color(0xB8141E30))
                                    drawPath(bedPoly, color = Color(0xFF334155), style = Stroke(1.5f))

                                    val stepMm = 50f
                                    var gx = ceil(state.bedMinX / stepMm) * stepMm
                                    while (gx < state.bedMaxX) {
                                        drawLine(Color(0x66334155), proj(gx, state.bedMinY, 0f), proj(gx, state.bedMaxY, 0f), strokeWidth = 1f)
                                        gx += stepMm
                                    }
                                    var gy = ceil(state.bedMinY / stepMm) * stepMm
                                    while (gy < state.bedMaxY) {
                                        drawLine(Color(0x66334155), proj(state.bedMinX, gy, 0f), proj(state.bedMaxX, gy, 0f), strokeWidth = 1f)
                                        gy += stepMm
                                    }

                                    // Axes
                                    val orig = proj(state.bedMinX, state.bedMinY, 0f)
                                    drawLine(Color(0xFFEF4444), orig, proj(state.bedMinX + 35f, state.bedMinY, 0f), strokeWidth = 2f)
                                    drawLine(Color(0xFF22C55E), orig, proj(state.bedMinX, state.bedMinY + 35f, 0f), strokeWidth = 2f)
                                    drawLine(Color(0xFF3B82F6), orig, proj(state.bedMinX, state.bedMinY, 35f), strokeWidth = 2f)

                                    val startLi = if (showGhost) 0 else safeIdx
                                    var estBgSegs = 0
                                    for (li in startLi until safeIdx) estBgSegs += m.layers[li].segmentCount
                                    val segSkip = if (estBgSegs > 16_000) ((estBgSegs / 16_000) + 1) * 6 else 6

                                    for (li in startLi..safeIdx) {
                                        val lyr = m.layers[li]
                                        val arr = lyr.packed
                                        val lz = lyr.z
                                        val isCur = li == safeIdx
                                        val step = if (isCur) 6 else segSkip
                                        val zCol = if (colorByZ) zGradientColor(lz / maxZ) else null
                                        var i = 0
                                        while (i + 5 < arr.size) {
                                            if (arr[i + 5] < 0.5f) {
                                                val toolIdx = arr[i + 4].toInt().coerceIn(0, palette.lastIndex)
                                                val baseCol = zCol ?: palette[toolIdx]
                                                val col = if (isCur) baseCol else baseCol.copy(alpha = 0.72f)
                                                drawLine(
                                                    color = col,
                                                    start = proj(arr[i], arr[i + 1], lz),
                                                    end = proj(arr[i + 2], arr[i + 3], lz),
                                                    strokeWidth = if (isCur) 2.2f else 1.2f,
                                                    cap = StrokeCap.Round
                                                )
                                            }
                                            i += step
                                        }
                                    }

                                    if (showTravel) {
                                        val arr = curLayer.packed
                                        val lz = curLayer.z
                                        var i = 0
                                        while (i + 5 < arr.size) {
                                            if (arr[i + 5] >= 0.5f) {
                                                drawLine(
                                                    color = Color(0x5594A3B8),
                                                    start = proj(arr[i], arr[i + 1], lz),
                                                    end = proj(arr[i + 2], arr[i + 3], lz),
                                                    strokeWidth = 1f
                                                )
                                            }
                                            i += 6
                                        }
                                    }

                                    if (isPrintingSameFile && state.toolheadX != null && state.toolheadY != null) {
                                        val nz = state.toolheadZ ?: curLayer.z
                                        val nPt = proj(state.toolheadX, state.toolheadY, nz)
                                        drawCircle(Color(0xFFEF4444), radius = 7f, center = nPt, style = Stroke(2.2f))
                                        drawCircle(Color(0xFFFCA5A5), radius = 3f, center = nPt)
                                    }
                                } else {
                                    val padPx = 18f
                                    val baseScale = min(
                                        (size.width - padPx * 2f) / worldW,
                                        (size.height - padPx * 2f) / worldH
                                    )
                                    val effScale = baseScale * zoom
                                    val cx = size.width / 2f + panOffset.x
                                    val cy = size.height / 2f + panOffset.y
                                    val worldMidX = (bedMinX + bedMaxX) / 2f
                                    val worldMidY = (bedMinY + bedMaxY) / 2f

                                    fun sx(wx: Float): Float = cx + (wx - worldMidX) * effScale
                                    fun sy(wy: Float): Float = cy - (wy - worldMidY) * effScale

                                    val bedL = sx(state.bedMinX)
                                    val bedR = sx(state.bedMaxX)
                                    val bedT = sy(state.bedMaxY)
                                    val bedB = sy(state.bedMinY)
                                    drawRect(
                                        color = Color(0xFF1E293B),
                                        topLeft = Offset(bedL, bedT),
                                        size = Size(bedR - bedL, bedB - bedT),
                                        style = Stroke(width = 1.5f)
                                    )
                                    val stepMm = 50f
                                    var gx = kotlin.math.ceil(state.bedMinX / stepMm) * stepMm
                                    while (gx < state.bedMaxX) {
                                        val px = sx(gx)
                                        drawLine(Color(0xFF141C2B), Offset(px, bedT), Offset(px, bedB), strokeWidth = 1f)
                                        gx += stepMm
                                    }
                                    var gy = kotlin.math.ceil(state.bedMinY / stepMm) * stepMm
                                    while (gy < state.bedMaxY) {
                                        val py = sy(gy)
                                        drawLine(Color(0xFF141C2B), Offset(bedL, py), Offset(bedR, py), strokeWidth = 1f)
                                        gy += stepMm
                                    }

                                    val excludedSet = state.excludedObjectNames.toSet()
                                    state.excludeObjects.forEach { obj ->
                                        if (obj.polygon.size >= 3) {
                                            val poly = Path()
                                            obj.polygon.forEachIndexed { i, pt ->
                                                val px = sx(pt.first)
                                                val py = sy(pt.second)
                                                if (i == 0) poly.moveTo(px, py) else poly.lineTo(px, py)
                                            }
                                            poly.close()
                                            val isEx = obj.name in excludedSet
                                            val isCur = state.currentObject == obj.name
                                            val c = when {
                                                isEx -> Color(0x55F87171)
                                                isCur -> Color(0x4434D399)
                                                else -> Color(0x2860A5FA)
                                            }
                                            drawPath(poly, color = c)
                                        }
                                    }

                                    if (showGhost && safeIdx > 0) {
                                        val stepLayer = max(1, safeIdx / 25)
                                        var li = 0
                                        while (li < safeIdx) {
                                            val arr = m.layers[li].packed
                                            val segStep = max(1, (arr.size / 6) / 350) * 6
                                            var i = 0
                                            while (i + 5 < arr.size) {
                                                if (arr[i + 5] < 0.5f) {
                                                    drawLine(
                                                        color = Color(0x2A94A3B8),
                                                        start = Offset(sx(arr[i]), sy(arr[i + 1])),
                                                        end = Offset(sx(arr[i + 2]), sy(arr[i + 3])),
                                                        strokeWidth = 1.2f
                                                    )
                                                }
                                                i += segStep
                                            }
                                            li += stepLayer
                                        }
                                    }

                                    val arr = curLayer.packed
                                    val strokeW = (1.6f * zoom.coerceIn(1f, 3f)).coerceAtMost(4f)
                                    var i = 0
                                    while (i + 5 < arr.size) {
                                        val isTravel = arr[i + 5] >= 0.5f
                                        if (!isTravel || showTravel) {
                                            val toolIdx = arr[i + 4].toInt().coerceIn(0, palette.lastIndex)
                                            val color = if (isTravel) Color(0x4464748B) else palette[toolIdx]
                                            drawLine(
                                                color = color,
                                                start = Offset(sx(arr[i]), sy(arr[i + 1])),
                                                end = Offset(sx(arr[i + 2]), sy(arr[i + 3])),
                                                strokeWidth = if (isTravel) 1f else strokeW,
                                                cap = StrokeCap.Round
                                            )
                                        }
                                        i += 6
                                    }

                                    if (isPrintingSameFile && state.toolheadX != null && state.toolheadY != null) {
                                        val nx = sx(state.toolheadX)
                                        val ny = sy(state.toolheadY)
                                        drawCircle(Color(0xFFEF4444), radius = 6f, center = Offset(nx, ny), style = Stroke(2.2f))
                                        drawCircle(Color(0xFFFCA5A5), radius = 2.5f, center = Offset(nx, ny))
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                FilterChip(
                                    selected = !is3D,
                                    onClick = { is3D = false },
                                    label = { Text("2D") }
                                )
                                FilterChip(
                                    selected = is3D,
                                    onClick = {
                                        is3D = true
                                        if (selectedLayerIdx == 0 && m.layers.size > 1) selectedLayerIdx = m.layers.lastIndex
                                    },
                                    label = { Text("3D") }
                                )
                            }

                            Row(
                                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                FilledTonalIconButton(
                                    onClick = {
                                        if (is3D) zoom3d = (zoom3d * 1.3f).coerceAtMost(8f)
                                        else zoom = (zoom * 1.35f).coerceAtMost(14f)
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) { Icon(Icons.Default.Add, contentDescription = "+", modifier = Modifier.size(16.dp)) }
                                FilledTonalIconButton(
                                    onClick = {
                                        if (is3D) zoom3d = (zoom3d / 1.3f).coerceAtLeast(0.4f)
                                        else zoom = (zoom / 1.35f).coerceAtLeast(0.6f)
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) { Text("−", fontWeight = FontWeight.Bold) }
                                FilledTonalIconButton(
                                    onClick = {
                                        if (is3D) { yaw3d = -0.65f; pitch3d = 0.68f; zoom3d = 1f }
                                        else { zoom = 1f; panOffset = Offset.Zero }
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) { Icon(Icons.Default.Refresh, contentDescription = gs.resetView, modifier = Modifier.size(16.dp)) }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${gs.layerLabel} ${safeIdx + 1}/${m.layers.size} • Z ${String.format(Locale.US, "%.2f", curLayer.z)} mm",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            if (isPrintingSameFile && state.toolheadX != null && state.toolheadY != null) {
                                Text(
                                    String.format(Locale.US, "X:%.1f Y:%.1f", state.toolheadX, state.toolheadY),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        if (m.layers.size > 1) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        autoFollow = false
                                        selectedLayerIdx = (safeIdx - 1).coerceAtLeast(0)
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    modifier = Modifier.height(32.dp)
                                ) { Text("−") }
                                Slider(
                                    value = safeIdx.toFloat(),
                                    onValueChange = { v ->
                                        autoFollow = false
                                        selectedLayerIdx = v.toInt().coerceIn(0, m.layers.lastIndex)
                                    },
                                    valueRange = 0f..m.layers.lastIndex.toFloat(),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = {
                                        autoFollow = false
                                        selectedLayerIdx = (safeIdx + 1).coerceAtMost(m.layers.lastIndex)
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    modifier = Modifier.height(32.dp)
                                ) { Text("+") }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = showTravel,
                                onClick = { showTravel = !showTravel },
                                label = { Text(gs.showTravel) }
                            )
                            FilterChip(
                                selected = showGhost,
                                onClick = { showGhost = !showGhost },
                                label = { Text(gs.ghostLayers) }
                            )
                            if (is3D) {
                                FilterChip(
                                    selected = colorByZ,
                                    onClick = { colorByZ = !colorByZ },
                                    label = { Text(if (s.tabPrinter == "Tiskárna") "Barva dle Z" else "Color by Z") }
                                )
                            }
                            if (isPrintingSameFile) {
                                FilterChip(
                                    selected = autoFollow,
                                    onClick = { autoFollow = !autoFollow },
                                    label = { Text(gs.autoFollow) }
                                )
                            }
                        }

                        if (m.truncated) {
                            Text(gs.truncatedHint, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                        }
                    }
                }
            }
        }
