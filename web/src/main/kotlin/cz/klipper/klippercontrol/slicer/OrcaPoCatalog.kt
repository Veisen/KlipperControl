package cz.klipper.klippercontrol.slicer

import org.json.JSONArray
import org.json.JSONObject
import org.orcaport.mobile.engine.Native
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Pure JVM PO translation catalog for OrcaSlicer i18n (.po files under resources/i18n).
 * Allows translating engine schema, settings_layout.json, and slice messages dynamically
 * whenever the WebUI user switches language.
 */
object OrcaPoCatalog {
    private class Catalog(
        val forward: Map<String, String> = emptyMap(),
        val reverse: Map<String, String> = emptyMap()
    )

    @Volatile var ready = false
    @Volatile var resourcesDir: File? = null
    @Volatile var engineCatalogKey: String = "en"
    @Volatile var activeCatalogKey: String = "en"
        private set
    @Volatile private var activeCatalog: Catalog = Catalog()
    @Volatile private var engineCatalog: Catalog = Catalog()

    private val loadedCatalogs = ConcurrentHashMap<String, Catalog>()
    private val cache = ConcurrentHashMap<String, String>()

    fun resolveCatalogKey(langPref: String?): String {
        val raw = langPref?.trim().orEmpty().lowercase(Locale.ROOT)
        val locale = Locale.getDefault()
        val base = if (raw.isBlank() || raw == "auto") {
            locale.language.lowercase(Locale.ROOT)
        } else {
            raw
        }
        return when {
            base == "zh_tw" || base == "zh-tw" ||
                (base == "zh" && locale.country.uppercase(Locale.ROOT) in setOf("TW", "HK", "MO") && (raw.isBlank() || raw == "auto")) -> "zh_TW"
            base.startsWith("zh") -> "zh_CN"
            base == "pt_br" || base == "pt-br" || base == "pt" -> "pt_BR"
            base == "sk" -> "cs"
            else -> base.substringBefore('_').substringBefore('-').ifBlank { "en" }
        }
    }

    fun toOrcaLocale(langPref: String?): String {
        return when (val key = resolveCatalogKey(langPref)) {
            "cs" -> "cs_CZ"
            "en" -> "en_US"
            "de" -> "de_DE"
            "pl" -> "pl_PL"
            "es" -> "es_ES"
            "fr" -> "fr_FR"
            "zh_CN" -> "zh_CN"
            "zh_TW" -> "zh_TW"
            "pt_BR" -> "pt_BR"
            else -> key
        }
    }

    private fun loadCatalog(key: String): Catalog {
        if (key == "en") return Catalog()
        loadedCatalogs[key]?.let { return it }
        val dir = resourcesDir ?: return Catalog()
        val file = File(dir, "i18n/$key/OrcaSlicer_$key.po")
        if (!file.isFile) return Catalog()
        val parsed = runCatching { parsePoFile(file) }.getOrDefault(Catalog())
        if (parsed.forward.isNotEmpty()) {
            loadedCatalogs[key] = parsed
        }
        return parsed
    }

    fun initEngineLanguage(catalogKey: String, resDir: File) {
        resourcesDir = resDir
        engineCatalogKey = catalogKey
        engineCatalog = loadCatalog(catalogKey)
        ready = true
        setLanguage(activeCatalogKey, resDir, forceReload = true)
    }

    fun setLanguage(langPref: String?, resDir: File? = resourcesDir, forceReload: Boolean = false) {
        if (resDir != null) resourcesDir = resDir
        val targetKey = resolveCatalogKey(langPref)
        if (!forceReload && targetKey == activeCatalogKey && (targetKey == "en" || activeCatalog.forward.isNotEmpty())) {
            return
        }
        activeCatalogKey = targetKey
        activeCatalog = loadCatalog(targetKey)
        cache.clear()
    }

    fun get(s: String, ctx: String? = null): String {
        if (s.isEmpty()) return s
        val key = if (ctx == null) s else "$ctx\u0004$s"
        return cache.getOrPut(key) {
            if (activeCatalogKey == "en") {
                s
            } else {
                activeCatalog.forward[key]
                    ?: (if (ctx != null) activeCatalog.forward[s] else null)
                    ?: if (ready && activeCatalogKey == engineCatalogKey && Native.isAvailable) {
                        runCatching { Native.tr(s, ctx) }.getOrDefault(s)
                    } else {
                        s
                    }
            }
        }
    }

    fun translateEngineText(text: String): String {
        if (text.isBlank()) return text
        val key = engineCatalog.reverse[text]
        if (key != null) {
            if (activeCatalogKey == engineCatalogKey) return text
            val idx = key.indexOf('\u0004')
            val plain = if (idx >= 0) key.substring(idx + 1) else key
            if (activeCatalogKey == "en") return plain
            return activeCatalog.forward[key] ?: activeCatalog.forward[plain] ?: plain
        }
        return get(text)
    }

    fun translateSchema(rawSchema: JSONObject): JSONObject {
        val out = JSONObject()
        val keys = rawSchema.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val entry = rawSchema.optJSONObject(k)
            if (entry == null) {
                out.put(k, rawSchema.get(k))
                continue
            }
            val copy = JSONObject(entry.toString())
            for (field in listOf("label", "full_label", "category", "tooltip", "sidetext")) {
                val v = copy.optString(field, "")
                if (v.isNotEmpty()) copy.put(field, translateEngineText(v))
            }
            val enumLabels = copy.optJSONArray("enum_labels")
            if (enumLabels != null) {
                val trLabels = JSONArray()
                for (i in 0 until enumLabels.length()) {
                    trLabels.put(translateEngineText(enumLabels.optString(i)))
                }
                copy.put("enum_labels", trLabels)
            }
            out.put(k, copy)
        }
        return out
    }

    fun translateLayout(rawLayout: JSONObject): JSONObject {
        val out = JSONObject(rawLayout.toString())
        for (tabKey in listOf("print", "filament", "printer")) {
            val pages = out.optJSONArray(tabKey) ?: continue
            for (pi in 0 until pages.length()) {
                val page = pages.optJSONObject(pi) ?: continue
                val rawTitle = page.optString("title", "")
                if (rawTitle.isNotEmpty()) page.put("rawTitle", rawTitle)
                translateStringField(page, "title")
                val groups = page.optJSONArray("groups") ?: continue
                for (gi in 0 until groups.length()) {
                    val group = groups.optJSONObject(gi) ?: continue
                    translateStringField(group, "title")
                    val lines = group.optJSONArray("lines") ?: continue
                    for (li in 0 until lines.length()) {
                        val line = lines.optJSONObject(li) ?: continue
                        translateStringField(line, "label")
                        translateStringField(line, "tooltip")
                        translateStringField(line, "sidetext")
                        val opts = line.optJSONArray("options")
                        if (opts != null) {
                            for (oi in 0 until opts.length()) {
                                val opt = opts.optJSONObject(oi) ?: continue
                                translateStringField(opt, "label")
                                translateStringField(opt, "tooltip")
                                translateStringField(opt, "sidetext")
                            }
                        }
                    }
                }
            }
        }
        val customDefs = out.optJSONObject("custom_defs")
        if (customDefs != null) {
            val keys = customDefs.keys()
            while (keys.hasNext()) {
                val entry = customDefs.optJSONObject(keys.next()) ?: continue
                translateStringField(entry, "label")
                translateStringField(entry, "tooltip")
                translateStringField(entry, "sidetext")
            }
        }
        return out
    }

    fun translatePreferences(raw: JSONObject): JSONObject {
        val out = JSONObject(raw.toString())
        translateEngineField(out, "title")
        val tabs = out.optJSONArray("tabs") ?: return out
        for (ti in 0 until tabs.length()) {
            val tab = tabs.optJSONObject(ti) ?: continue
            translateEngineField(tab, "tab")
            val items = tab.optJSONArray("items") ?: continue
            for (ii in 0 until items.length()) {
                val it = items.optJSONObject(ii) ?: continue
                for (f in listOf("label", "tooltip", "secondary", "side", "button")) {
                    translateEngineField(it, f)
                }
                if (it.optString("kind") != "language") {
                    val opts = it.optJSONArray("options")
                    if (opts != null) {
                        for (oi in 0 until opts.length()) {
                            val optObj = opts.optJSONObject(oi)
                            if (optObj != null) {
                                translateEngineField(optObj, "label")
                            } else {
                                val s = opts.optString(oi, "")
                                if (s.isNotEmpty()) opts.put(oi, translateEngineText(s))
                            }
                        }
                    }
                }
            }
        }
        return out
    }

    fun translatePrinterHost(raw: JSONObject): JSONObject {
        val out = JSONObject(raw.toString())
        for (f in listOf("title", "name_label", "valid", "group", "ca_hint")) {
            translateEngineField(out, f)
        }
        val fields = out.optJSONArray("fields")
        if (fields != null) {
            for (i in 0 until fields.length()) {
                val fd = fields.optJSONObject(i) ?: continue
                translateEngineField(fd, "label")
                val opts = fd.optJSONArray("options")
                if (opts != null) {
                    for (oi in 0 until opts.length()) {
                        val s = opts.optString(oi, "")
                        if (s.isNotEmpty()) opts.put(oi, translateEngineText(s))
                    }
                }
            }
        }
        val buttons = out.optJSONObject("buttons")
        if (buttons != null) {
            val keys = buttons.keys()
            while (keys.hasNext()) {
                val b = buttons.optJSONObject(keys.next()) ?: continue
                translateEngineField(b, "label")
            }
        }
        return out
    }

    fun translateCalibration(raw: JSONObject): JSONObject {
        val out = JSONObject(raw.toString())
        for (f in listOf("title", "ok", "wiki_label")) translateEngineField(out, f)
        val fields = out.optJSONArray("fields") ?: return out
        for (i in 0 until fields.length()) {
            val fd = fields.optJSONObject(i) ?: continue
            translateEngineField(fd, "label")
            translateEngineField(fd, "unit")
            val opts = fd.optJSONArray("options")
            if (opts != null) {
                for (oi in 0 until opts.length()) {
                    val s = opts.optString(oi, "")
                    if (s.isNotEmpty()) opts.put(oi, translateEngineText(s))
                }
            }
        }
        return out
    }

    fun translateMenu(raw: JSONObject): JSONObject {
        val out = JSONObject(raw.toString())
        fun walk(arr: JSONArray?) {
            if (arr == null) return
            for (i in 0 until arr.length()) {
                val n = arr.optJSONObject(i) ?: continue
                translateEngineField(n, "label")
                walk(n.optJSONArray("children"))
            }
        }
        walk(out.optJSONArray("items"))
        return out
    }

    fun translateImexState(raw: JSONObject): JSONObject {
        val out = JSONObject(raw.toString())
        val str = out.optJSONObject("strings")
        if (str != null) {
            val ks = str.keys()
            while (ks.hasNext()) translateEngineField(str, ks.next())
        }
        val legend = out.optJSONArray("legend")
        if (legend != null) {
            for (i in 0 until legend.length()) {
                val l = legend.optJSONObject(i) ?: continue
                translateEngineField(l, "label")
                translateEngineField(l, "hint")
            }
        }
        return out
    }

    fun translateBedShapeStrings(raw: JSONObject): JSONObject {
        val out = JSONObject(raw.toString())
        val ks = out.keys()
        while (ks.hasNext()) translateEngineField(out, ks.next())
        return out
    }

    fun translateLayersState(raw: JSONObject): JSONObject {
        val out = JSONObject(raw.toString())
        val layers = out.optJSONObject("layers")
        val labels = layers?.optJSONObject("labels")
        if (labels != null) {
            val ks = labels.keys()
            while (ks.hasNext()) translateEngineField(labels, ks.next())
        }
        return out
    }

    fun translatePurgeMode(raw: JSONObject): JSONObject {
        val out = JSONObject(raw.toString())
        for (f in listOf("title", "confirm", "cancel")) translateEngineField(out, f)
        val opts = out.optJSONArray("options")
        if (opts != null) {
            for (i in 0 until opts.length()) {
                val o = opts.optJSONObject(i) ?: continue
                translateEngineField(o, "title")
                translateEngineField(o, "text")
            }
        }
        return out
    }

    private fun translateEngineField(obj: JSONObject, key: String) {
        val raw = obj.optString(key, "")
        if (raw.isNotEmpty()) {
            obj.put(key, translateEngineText(raw))
        }
    }

    private fun translateStringField(obj: JSONObject, key: String) {
        val raw = obj.optString(key, "")
        if (raw.isNotEmpty()) {
            obj.put(key, get(raw))
        }
    }

    private fun parsePoFile(file: File): Catalog {
        val forward = HashMap<String, String>(16384)
        val reverse = HashMap<String, String>(16384)

        var msgctxt: StringBuilder? = null
        var msgid: StringBuilder? = null
        var msgstr: StringBuilder? = null
        var section = 0

        fun flush() {
            val id = msgid?.toString()
            val str = msgstr?.toString()
            if (!id.isNullOrEmpty() && !str.isNullOrEmpty()) {
                val ctx = msgctxt?.toString()
                val key = if (ctx != null) "$ctx\u0004$id" else id
                forward[key] = str
                reverse.putIfAbsent(str, key)
            }
            msgctxt = null
            msgid = null
            msgstr = null
            section = 0
        }

        fun unescapeQuoted(line: String, startQuoteIdx: Int): String {
            val end = line.lastIndexOf('"')
            if (startQuoteIdx < 0 || end <= startQuoteIdx) return ""
            val sb = StringBuilder(end - startQuoteIdx)
            var i = startQuoteIdx + 1
            while (i < end) {
                val ch = line[i]
                if (ch == '\\' && i + 1 < end) {
                    when (val next = line[i + 1]) {
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        else -> sb.append(next)
                    }
                    i += 2
                } else {
                    sb.append(ch)
                    i++
                }
            }
            return sb.toString()
        }

        file.bufferedReader(Charsets.UTF_8).useLines { lines ->
            for (rawLine in lines) {
                val line = rawLine.trim()
                when {
                    line.isEmpty() || line.startsWith("#") -> if (section == 3) flush()
                    line.startsWith("msgctxt ") -> {
                        if (section == 3) flush()
                        msgctxt = StringBuilder(unescapeQuoted(line, line.indexOf('"')))
                        section = 1
                    }
                    line.startsWith("msgid ") -> {
                        if (section == 3) flush()
                        msgid = StringBuilder(unescapeQuoted(line, line.indexOf('"')))
                        section = 2
                    }
                    line.startsWith("msgstr ") || line.startsWith("msgstr[0]") -> {
                        msgstr = StringBuilder(unescapeQuoted(line, line.indexOf('"')))
                        section = 3
                    }
                    line.startsWith("msgstr[") -> section = 4
                    line.startsWith("\"") -> {
                        val part = unescapeQuoted(line, 0)
                        when (section) {
                            1 -> msgctxt?.append(part)
                            2 -> msgid?.append(part)
                            3 -> msgstr?.append(part)
                        }
                    }
                }
            }
        }
        flush()
        return Catalog(forward, reverse)
    }
}
