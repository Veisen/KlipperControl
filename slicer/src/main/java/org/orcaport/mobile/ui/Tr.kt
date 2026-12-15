package org.orcaport.mobile.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.orcaport.mobile.engine.Native
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * _L() / _L_CONTEXT() for the app's own UI strings: Orca's msgids looked up in the gettext catalog of the active
 * language (dynamically loaded from resourcesDir/i18n so language switches apply immediately across Compose UI,
 * and aligned with Native.tr for the startup engine language).
 */
object Tr {
    private class Catalog(
        val forward: Map<String, String> = emptyMap(),
        val reverse: Map<String, String> = emptyMap()
    )

    @Volatile var ready = false
    @Volatile var resourcesDir: File? = null
    @Volatile var engineCatalogKey: String = "en"

    /** the language the app runs in (the web pages' BBL-Language) */
    var language by mutableStateOf("en")
    /** Compose state version bumped whenever the active catalog or ready state changes */
    var version by mutableIntStateOf(0)
        private set

    @Volatile private var activeCatalogKey: String = "en"
    @Volatile private var activeCatalog: Catalog = Catalog()
    @Volatile private var engineCatalog: Catalog = Catalog()

    private val loadedCatalogs = ConcurrentHashMap<String, Catalog>()
    private val cache = ConcurrentHashMap<String, String>()

    fun resolveCatalogKey(langPref: String?): String {
        val raw = langPref?.trim().orEmpty().lowercase()
        val locale = Locale.getDefault()
        val base = if (raw.isBlank() || raw == "auto") {
            locale.language.lowercase()
        } else {
            raw
        }
        return when {
            base == "zh_tw" || base == "zh-tw" || (base == "zh" && locale.country.uppercase() in setOf("TW", "HK", "MO") && (raw.isBlank() || raw == "auto")) -> "zh_TW"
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
        language = targetKey.substringBefore('_').lowercase()
        cache.clear()
        version++
    }

    fun reset() {
        cache.clear()
        version++
    }

    fun get(s: String, ctx: String? = null): String {
        if (version < 0 || s.isEmpty()) return s
        val key = if (ctx == null) s else "$ctx\u0004$s"
        return cache.getOrPut(key) {
            if (activeCatalogKey == "en") {
                s
            } else {
                activeCatalog.forward[key]
                    ?: (if (ctx != null) activeCatalog.forward[s] else null)
                    ?: if (ready && activeCatalogKey == engineCatalogKey) {
                        runCatching { Native.tr(s, ctx) }.getOrDefault(s)
                    } else {
                        s
                    }
            }
        }
    }

    /**
     * Translates a string returned by the C++ engine (e.g. schema labels/enum_labels/tooltips)
     * into the currently active UI language when it differs from the engine's startup language.
     */
    fun translateEngineText(text: String): String {
        if (version < 0 || text.isBlank()) return text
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

    private fun parsePoFile(file: File): Catalog {
        val forward = HashMap<String, String>(16384)
        val reverse = HashMap<String, String>(16384)

        var msgctxt: StringBuilder? = null
        var msgid: StringBuilder? = null
        var msgstr: StringBuilder? = null
        var section = 0 // 1 = msgctxt, 2 = msgid, 3 = msgstr

        fun flush() {
            val id = msgid?.toString()
            val str = msgstr?.toString()
            if (!id.isNullOrEmpty() && !str.isNullOrEmpty()) {
                val ctx = msgctxt?.toString()
                val key = if (ctx != null) "$ctx\u0004$id" else id
                forward[key] = str
                if (ctx == null) {
                    reverse.putIfAbsent(str, key)
                } else {
                    reverse.putIfAbsent(str, key)
                }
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
                    line.isEmpty() || line.startsWith("#") -> {
                        if (section == 3) flush()
                    }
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
                    line.startsWith("msgstr ") -> {
                        msgstr = StringBuilder(unescapeQuoted(line, line.indexOf('"')))
                        section = 3
                    }
                    line.startsWith("msgstr[0]") -> {
                        msgstr = StringBuilder(unescapeQuoted(line, line.indexOf('"')))
                        section = 3
                    }
                    line.startsWith("msgstr[") -> {
                        // Ignore additional plural forms for flat UI key lookup
                        section = 4
                    }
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

fun tr(s: String) = Tr.get(s)
fun trc(s: String, ctx: String) = Tr.get(s, ctx)
