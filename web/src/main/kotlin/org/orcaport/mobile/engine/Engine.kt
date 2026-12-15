package org.orcaport.mobile.engine

import cz.klipper.klippercontrol.slicer.OrcaPoCatalog
import cz.klipper.klippercontrol.web.WebDataPaths
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.concurrent.Executors
import java.util.zip.ZipInputStream

class EngineException(msg: String) : Exception(msg)

/**
 * In-process OrcaSlicer native engine (liborcacore.so) for KlipperControl Web.
 * - One dedicated engine thread (`orca-engine`) executes Native.init / Native.call.
 * - One dedicated GL thread (`orca-gl`) owns the Mesa EGL/GLESv3 context & JPEG readback.
 */
class Engine(
    onAsksChanged: (() -> Unit)? = null
) {
    val host = Host(onAsksChanged)
    private val engineThread = Executors.newSingleThreadExecutor {
        Thread(it, "orca-engine").apply { priority = Thread.NORM_PRIORITY }
    }
    private val glThread = Executors.newSingleThreadExecutor {
        Thread(it, "orca-gl").apply { priority = Thread.NORM_PRIORITY }
    }
    val dispatcher: CoroutineDispatcher = engineThread.asCoroutineDispatcher()
    val glDispatcher: CoroutineDispatcher = glThread.asCoroutineDispatcher()

    @Volatile var ready = false; private set
    @Volatile private var glInitialized = false
    @Volatile private var glWidth = 0
    @Volatile private var glHeight = 0

    val baseDir: File = File(WebDataPaths.dataDir(), "slicer").apply { mkdirs() }
    val resourcesDir: File = File(baseDir, "resources")
    val dataDir: File = File(baseDir, "OrcaSlicer").apply { mkdirs() }
    val cacheDir: File = File(baseDir, "cache").apply { mkdirs() }
    val exportsDir: File = File(baseDir, "exports").apply { mkdirs() }

    suspend fun start(
        languagePref: String,
        progress: (String) -> Unit
    ): JSONObject = withContext(dispatcher) {
        if (!Native.isAvailable) {
            throw EngineException(Native.loadError ?: "liborcacore.so is not available")
        }
        val assetsDir = Native.findAssetsDir()
            ?: throw EngineException("Orca assets directory (resources.zip) not found")
        val resourcesZip = File(assetsDir, "resources.zip")
        if (!resourcesZip.isFile) {
            throw EngineException("Missing ${resourcesZip.absolutePath}")
        }

        val stamp = File(baseDir, "resources.stamp")
        val want = "${resourcesZip.length()}:${resourcesZip.lastModified()}"
        if (!stamp.exists() || stamp.readText().trim() != want || !resourcesDir.exists()) {
            progress("Unpacking OrcaSlicer resources...")
            resourcesDir.deleteRecursively()
            resourcesDir.mkdirs()
            resourcesZip.inputStream().use { unzip(it, resourcesDir) }
            stamp.writeText(want)
        }

        progress("Loading printer & filament profiles...")
        val explicitLang = languagePref.trim().lowercase().let { it.isNotEmpty() && it != "auto" }
        val effectivePref = if (explicitLang) languagePref else (readSavedOrcaLanguage() ?: languagePref)
        val catalogKey = OrcaPoCatalog.resolveCatalogKey(effectivePref)
        val orcaLocale = OrcaPoCatalog.toOrcaLocale(effectivePref)
        if (explicitLang) {
            syncOrcaConfigLanguage(catalogKey, orcaLocale)
        }

        val initResult = unwrap(
            Native.init(host, resourcesDir.absolutePath, dataDir.absolutePath, catalogKey)
        ) as JSONObject
        val engineKey = OrcaPoCatalog.resolveCatalogKey(initResult.optString("language", catalogKey))
        OrcaPoCatalog.initEngineLanguage(engineKey, resourcesDir)
        OrcaPoCatalog.setLanguage(effectivePref, resourcesDir, forceReload = true)
        ready = true
        initResult
    }

    fun readSavedOrcaLanguage(): String? {
        val confFile = File(dataDir, "OrcaSlicer.conf")
        if (!confFile.isFile) return null
        return runCatching {
            val root = JSONObject(confFile.readText())
            root.optJSONObject("app")?.optString("language", "")?.trim()?.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    private fun syncOrcaConfigLanguage(targetKey: String, orcaLocale: String) {
        val confFile = File(dataDir, "OrcaSlicer.conf")
        if (!confFile.isFile) return
        runCatching {
            val root = JSONObject(confFile.readText())
            val appObj = root.optJSONObject("app") ?: return
            val existing = appObj.optString("language", "")
            val existingKey = OrcaPoCatalog.resolveCatalogKey(existing)
            if (existing.isNotEmpty() && existingKey != targetKey) {
                appObj.put("language", orcaLocale)
                confFile.writeText(root.toString(4))
            }
        }
    }

    private fun unzip(input: InputStream, dest: File) {
        val destCanon = dest.canonicalPath
        ZipInputStream(input.buffered(1 shl 16)).use { zip ->
            val buf = ByteArray(1 shl 16)
            while (true) {
                val e = zip.nextEntry ?: break
                val f = File(dest, e.name)
                if (!f.canonicalPath.startsWith(destCanon)) continue
                if (e.isDirectory) {
                    f.mkdirs()
                    continue
                }
                f.parentFile?.mkdirs()
                f.outputStream().use { o ->
                    while (true) {
                        val n = zip.read(buf)
                        if (n <= 0) break
                        o.write(buf, 0, n)
                    }
                }
            }
        }
    }

    private fun unwrap(result: String): Any? {
        val j = JSONObject(result)
        if (j.has("error")) throw EngineException(j.getString("error"))
        return j.opt("ok")
    }

    suspend fun call(cmd: String, args: JSONObject = JSONObject()): Any? = withContext(dispatcher) {
        if (!Native.isAvailable) throw EngineException(Native.loadError ?: "liborcacore.so unavailable")
        unwrap(Native.call(cmd, args.toString()))
    }

    suspend fun pure(cmd: String, args: JSONObject = JSONObject()): Any? = withContext(Dispatchers.Default) {
        if (!Native.isAvailable) throw EngineException(Native.loadError ?: "liborcacore.so unavailable")
        unwrap(Native.pure(cmd, args.toString()))
    }

    suspend fun obj(cmd: String, args: JSONObject = JSONObject()): JSONObject = call(cmd, args) as JSONObject
    suspend fun arr(cmd: String, args: JSONObject = JSONObject()): JSONArray = call(cmd, args) as JSONArray

    suspend fun <T> withGl(width: Int = 960, height: Int = 600, block: () -> T): T = withContext(glDispatcher) {
        ensureGlLocked(width, height)
        block()
    }

    suspend fun renderJpegFrame(
        width: Int = 960,
        height: Int = 600,
        quality: Int = 82,
        maxDraws: Int = 2,
        beforeDraw: (() -> Unit)? = null,
        afterDraw: (() -> Unit)? = null
    ): ByteArray? = withContext(glDispatcher) {
        if (!ready || !Native.isAvailable) return@withContext null
        val w = width.coerceIn(160, 1920)
        val h = height.coerceIn(120, 1280)
        if (!ensureGlLocked(w, h)) return@withContext null
        beforeDraw?.invoke()
        val drawLimit = maxDraws.coerceIn(1, 3)
        var draws = 0
        while (draws < drawLimit) {
            val animating = Native.glDraw()
            draws++
            if (!animating) break
        }
        afterDraw?.invoke()
        Native.glOffscreenReadJpeg(quality.coerceIn(35, 95))
    }

    private fun ensureGlLocked(w: Int, h: Int): Boolean {
        if (!Native.isAvailable || !ready) return false
        if (!glInitialized) {
            if (!Native.glOffscreenInit(w, h)) return false
            glInitialized = true
            glWidth = w
            glHeight = h
            runCatching {
                Native.vpUiScale(1.0f)
                Native.vpZoomTo("plate")
            }
            return true
        }
        if (w != glWidth || h != glHeight) {
            if (Native.glOffscreenResize(w, h)) {
                glWidth = w
                glHeight = h
            }
        }
        return true
    }

    fun shutdown() {
        runCatching {
            if (glInitialized && Native.isAvailable) {
                glThread.submit {
                    runCatching { Native.glOffscreenShutdown() }
                }.get()
            }
        }
        engineThread.shutdownNow()
        glThread.shutdownNow()
    }
}

fun jobj(vararg pairs: Pair<String, Any?>): JSONObject = JSONObject().apply {
    for ((k, v) in pairs) put(k, v ?: JSONObject.NULL)
}
