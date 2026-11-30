package cz.klipper.klippercontrol

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

data class PluginQuerySpec(
    val key: String,
    val label: String,
    val endpoint: String,
    val jsonPath: String,
    val unit: String = "",
    val decimals: Int = 1
)

data class PluginActionSpec(
    val label: String,
    val gcode: String,
    val style: String = "tonal"
)

data class PrinterPlugin(
    val id: String,
    val name: String,
    val version: String = "1.0.0",
    val author: String = "",
    val description: String = "",
    val enabled: Boolean = true,
    val fileName: String = "$id.json",
    val queries: List<PluginQuerySpec> = emptyList(),
    val actions: List<PluginActionSpec> = emptyList()
)

object PluginJsonHelper {
    fun sanitizeId(raw: String): String =
        raw.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "-").trim('-').take(48)

    fun parsePlugin(rawJson: String, fileNameHint: String = ""): Result<PrinterPlugin> = runCatching {
        val root = JSONObject(rawJson)
        val stem = fileNameHint.substringAfterLast('/').substringAfterLast('\\')
            .substringBeforeLast('.').trim()
        val id = sanitizeId(root.optString("id", "").ifBlank { stem }).ifBlank { "plugin-${System.currentTimeMillis()}" }
        val name = root.optString("name", id).trim().ifBlank { id }
        val version = root.optString("version", "1.0.0").trim().ifBlank { "1.0.0" }
        val author = root.optString("author", "").trim()
        val description = root.optString("description", "").trim()
        val enabled = root.optBoolean("enabled", true)

        val queries = buildList {
            val arr = root.optJSONArray("queries")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val endpoint = o.optString("endpoint", "").trim()
                    val jsonPath = o.optString("jsonPath", "").trim()
                    val label = o.optString("label", o.optString("key", "Value")).trim()
                    val key = o.optString("key", "q_$i").trim().ifBlank { "q_$i" }
                    if (endpoint.startsWith("/") && jsonPath.isNotBlank()) {
                        add(
                            PluginQuerySpec(
                                key = key,
                                label = label,
                                endpoint = endpoint,
                                jsonPath = jsonPath,
                                unit = o.optString("unit", "").trim(),
                                decimals = o.optInt("decimals", 1).coerceIn(0, 4)
                            )
                        )
                    }
                }
            }
        }

        val actions = buildList {
            val arr = root.optJSONArray("actions")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val label = o.optString("label", "").trim()
                    val gcode = o.optString("gcode", "").trim()
                    val style = o.optString("style", "tonal").trim().lowercase()
                    if (label.isNotBlank() && gcode.isNotBlank()) {
                        add(PluginActionSpec(label = label, gcode = gcode, style = style))
                    }
                }
            }
        }

        require(queries.isNotEmpty() || actions.isNotEmpty()) {
            "Plugin must contain at least one query or action"
        }

        PrinterPlugin(
            id = id,
            name = name,
            version = version,
            author = author,
            description = description,
            enabled = enabled,
            fileName = "$id.json",
            queries = queries,
            actions = actions
        )
    }

    fun toJsonObject(plugin: PrinterPlugin): JSONObject = JSONObject().apply {
        put("id", plugin.id)
        put("name", plugin.name)
        put("version", plugin.version)
        if (plugin.author.isNotBlank()) put("author", plugin.author)
        if (plugin.description.isNotBlank()) put("description", plugin.description)
        put("enabled", plugin.enabled)
        put("queries", JSONArray().apply {
            plugin.queries.forEach { q ->
                put(JSONObject().apply {
                    put("key", q.key)
                    put("label", q.label)
                    put("endpoint", q.endpoint)
                    put("jsonPath", q.jsonPath)
                    if (q.unit.isNotBlank()) put("unit", q.unit)
                    put("decimals", q.decimals)
                })
            }
        })
        put("actions", JSONArray().apply {
            plugin.actions.forEach { a ->
                put(JSONObject().apply {
                    put("label", a.label)
                    put("gcode", a.gcode)
                    put("style", a.style)
                })
            }
        })
    }

    fun extractJsonPath(root: JSONObject, path: String, unit: String, decimals: Int): String {
        val parts = path.split('.').filter { it.isNotEmpty() }
        var cur: Any? = root
        for (seg in parts) {
            cur = when (cur) {
                is JSONObject -> if (cur.has(seg)) cur.opt(seg) else null
                is JSONArray -> {
                    val idx = seg.toIntOrNull()
                    if (idx != null && idx in 0 until cur.length()) cur.opt(idx) else null
                }
                else -> null
            }
            if (cur == null || cur == JSONObject.NULL) return "—"
        }
        val formatted = when (cur) {
            is Double, is Float -> String.format(Locale.US, "%.${decimals}f", (cur as Number).toDouble())
            is Number -> cur.toString()
            is Boolean -> if (cur) "ON" else "OFF"
            else -> cur.toString()
        }
        return if (unit.isNotBlank()) "$formatted $unit" else formatted
    }

    fun samplePluginJson(): String {
        val sample = PrinterPlugin(
            id = "custom-telemetry",
            name = "Custom Telemetry & Shortcuts",
            version = "1.0.0",
            author = "KlipperControl",
            description = "Example declarative JSON plugin querying Moonraker and running G-code buttons.",
            enabled = true,
            queries = listOf(
                PluginQuerySpec(
                    key = "klippy_state",
                    label = "Klippy State",
                    endpoint = "/server/info",
                    jsonPath = "result.klippy_state"
                ),
                PluginQuerySpec(
                    key = "sys_load",
                    label = "Host Load",
                    endpoint = "/printer/objects/query?system_stats",
                    jsonPath = "result.status.system_stats.sysload",
                    decimals = 2
                )
            ),
            actions = listOf(
                PluginActionSpec(label = "Position (M114)", gcode = "M114", style = "tonal"),
                PluginActionSpec(label = "FW Info (M115)", gcode = "M115", style = "outlined")
            )
        )
        return toJsonObject(sample).toString(2)
    }
}

object AppPluginStore {
    fun pluginsDir(context: Context): File {
        val dir = File(context.filesDir, "plugins")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun listPlugins(context: Context): List<PrinterPlugin> {
        val dir = pluginsDir(context)
        val files = dir.listFiles { f -> f.isFile && f.extension.equals("json", ignoreCase = true) }
            ?.sortedBy { it.name.lowercase() }
            ?: return emptyList()
        return files.mapNotNull { f ->
            runCatching {
                PluginJsonHelper.parsePlugin(f.readText(Charsets.UTF_8), f.nameWithoutExtension).getOrThrow()
            }.getOrNull()
        }
    }

    fun savePlugin(context: Context, rawJson: String, fileNameHint: String = ""): Result<PrinterPlugin> = runCatching {
        val plugin = PluginJsonHelper.parsePlugin(rawJson, fileNameHint).getOrThrow()
        File(pluginsDir(context), plugin.fileName).writeText(
            PluginJsonHelper.toJsonObject(plugin).toString(2),
            Charsets.UTF_8
        )
        plugin
    }

    fun setPluginEnabled(context: Context, id: String, enabled: Boolean): Boolean {
        val safe = PluginJsonHelper.sanitizeId(id)
        if (safe.isBlank()) return false
        val file = File(pluginsDir(context), "$safe.json")
        if (!file.exists()) return false
        return runCatching {
            val obj = JSONObject(file.readText(Charsets.UTF_8))
            obj.put("enabled", enabled)
            file.writeText(obj.toString(2), Charsets.UTF_8)
            true
        }.getOrDefault(false)
    }

    fun deletePlugin(context: Context, id: String): Boolean {
        val safe = PluginJsonHelper.sanitizeId(id)
        if (safe.isBlank()) return false
        val file = File(pluginsDir(context), "$safe.json")
        return file.exists() && file.delete()
    }
}

@Composable
fun PluginDashboardCards(
    plugins: List<PrinterPlugin>,
    connected: Boolean,
    moonraker: MoonrakerClient,
    modifier: Modifier = Modifier
) {
    val enabledPlugins = remember(plugins) { plugins.filter { it.enabled } }
    if (enabledPlugins.isEmpty()) return

    val values = remember { mutableStateMapOf<String, String>() }
    val pollKey = remember(enabledPlugins) {
        enabledPlugins.joinToString("|") { p -> "${p.id}:${p.queries.joinToString(",") { it.endpoint }}" }
    }

    LaunchedEffect(pollKey, connected) {
        if (!connected) return@LaunchedEffect
        while (isActive) {
            enabledPlugins.forEach { plugin ->
                plugin.queries.forEach { q ->
                    moonraker.rawMoonrakerGet(q.endpoint) { obj, err ->
                        val k = "${plugin.id}:${q.key}"
                        values[k] = if (obj != null) {
                            PluginJsonHelper.extractJsonPath(obj, q.jsonPath, q.unit, q.decimals)
                        } else {
                            err ?: "—"
                        }
                    }
                }
            }
            delay(5000L)
        }
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        enabledPlugins.forEach { plugin ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = plugin.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "v${plugin.version}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (plugin.description.isNotBlank()) {
                        Text(
                            text = plugin.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (plugin.queries.isNotEmpty()) {
                        plugin.queries.chunked(2).forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                row.forEach { q ->
                                    val valStr = if (connected) (values["${plugin.id}:${q.key}"] ?: "…") else "—"
                                    Card(
                                        modifier = Modifier.weight(1f),
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                        )
                                    ) {
                                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                            Text(
                                                text = q.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = valStr,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }

                    if (plugin.actions.isNotEmpty()) {
                        plugin.actions.chunked(2).forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                row.forEach { act ->
                                    val onClick = { moonraker.sendGcode(act.gcode) }
                                    when (act.style) {
                                        "primary" -> Button(
                                            onClick = onClick,
                                            enabled = connected,
                                            modifier = Modifier.weight(1f)
                                        ) { Text(act.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                        "outlined" -> OutlinedButton(
                                            onClick = onClick,
                                            enabled = connected,
                                            modifier = Modifier.weight(1f)
                                        ) { Text(act.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                        else -> FilledTonalButton(
                                            onClick = onClick,
                                            enabled = connected,
                                            modifier = Modifier.weight(1f)
                                        ) { Text(act.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                    }
                                }
                                if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}
