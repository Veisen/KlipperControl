package cz.klipper.klippercontrol.slicer.profiles

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

data class OrcaCliInstallState(
    val installing: Boolean = false,
    val stage: String = "",
    val progressPct: Int = 0,
    val error: String? = null,
    val status: OrcaCliStatus = OrcaCliStatus(available = false)
)

object OrcaCliInstaller {

    private const val LATEST_RELEASE_API =
        "https://api.github.com/repos/SoftFever/OrcaSlicer/releases/latest"
    private const val LATEST_RELEASE_WEB =
        "https://github.com/SoftFever/OrcaSlicer/releases/latest"

    fun cliRootDir(dataDir: File): File = File(dataDir, "orca-cli")

    fun findInstalledBinary(dataDir: File?): File? {
        if (dataDir == null) return null
        val root = cliRootDir(dataDir)
        if (!root.exists()) return null

        val os = System.getProperty("os.name").orEmpty().lowercase(Locale.US)
        if (os.contains("win")) {
            val direct = listOf(
                File(root, "orca-slicer.exe"),
                File(root, "OrcaSlicer.exe"),
                File(root, "app/orca-slicer.exe"),
                File(root, "app/OrcaSlicer.exe")
            ).firstOrNull { it.exists() && it.isFile }
            if (direct != null) return direct
            return File(root, "app").walkTopDown().maxDepth(4)
                .firstOrNull {
                    it.isFile && (it.name.equals("orca-slicer.exe", true) || it.name.equals("OrcaSlicer.exe", true))
                }
        }

        val wrapper = File(root, "orca-slicer")
        if (wrapper.exists() && wrapper.isFile) return wrapper

        val extractedCandidates = listOf(
            File(root, "app/squashfs-root/usr/bin/orca-slicer"),
            File(root, "app/squashfs-root/AppRun"),
            File(root, "squashfs-root/usr/bin/orca-slicer"),
            File(root, "squashfs-root/AppRun")
        )
        return extractedCandidates.firstOrNull { it.exists() && it.isFile }
    }

    fun installLatest(
        dataDir: File,
        client: OkHttpClient = defaultClient(),
        onProgress: (String, Int) -> Unit = { _, _ -> }
    ): Result<OrcaCliStatus> = runCatching {
        val os = System.getProperty("os.name").orEmpty().lowercase(Locale.US)
        val arch = System.getProperty("os.arch").orEmpty().lowercase(Locale.US)
        val isArm = arch.contains("aarch64") || arch.contains("arm64")
        val isWindows = os.contains("win")
        val isLinux = !isWindows && !os.contains("mac")

        if (!isWindows && !isLinux) {
            throw UnsupportedOperationException(
                "Automatická instalace OrcaSlicer CLI je podporována na Windows a Linuxu. Na macOS nainstalujte OrcaSlicer do /Applications/OrcaSlicer.app."
            )
        }

        onProgress("Vyhledávání nejnovější verze OrcaSlicer...", 5)
        val (tag, downloadUrl, assetName) = resolveLatestAssetUrl(client, isWindows, isArm)

        val root = cliRootDir(dataDir)
        val tmpDir = File(root, "tmp").apply { mkdirs() }
        val appDir = File(root, "app")
        val archiveFile = File(tmpDir, assetName)

        onProgress("Stahování $assetName ($tag)...", 12)
        downloadFileWithProgress(client, downloadUrl, archiveFile) { pct ->
            val mapped = 12 + (pct * 0.62).toInt().coerceIn(0, 62)
            onProgress("Stahování $assetName ($pct%)...", mapped)
        }

        if (appDir.exists()) {
            appDir.deleteRecursively()
        }
        appDir.mkdirs()

        if (isWindows) {
            onProgress("Rozbalování OrcaSlicer pro Windows...", 78)
            unzip(archiveFile, appDir)
            val exe = findInstalledBinary(dataDir)
                ?: throw IOException("Stažený archiv neobsahuje orca-slicer.exe / OrcaSlicer.exe")
            runCatching { archiveFile.delete() }
            onProgress("Ověřování OrcaSlicer CLI...", 92)
            val status = OrcaCliSlicer.inspectStatus(customPath = exe.absolutePath, extraDataDir = dataDir)
            if (!status.available) {
                throw IOException("OrcaSlicer byl rozbalen do ${exe.absolutePath}, ale nepodařilo se ho spustit.")
            }
            onProgress("OrcaSlicer CLI připraven ($tag)", 100)
            status
        } else {
            onProgress("Rozbalování AppImage (bez FUSE)...", 78)
            archiveFile.setExecutable(true, false)
            val extractProc = ProcessBuilder(archiveFile.absolutePath, "--appimage-extract")
                .directory(appDir)
                .redirectErrorStream(true)
                .start()
            val extractLog = extractProc.inputStream.bufferedReader().readText()
            val ok = extractProc.waitFor(180, TimeUnit.SECONDS)
            if (!ok) {
                extractProc.destroyForcibly()
                throw IOException("Rozbalení AppImage vypršelo")
            }
            if (extractProc.exitValue() != 0) {
                throw IOException("AppImage extract selhal (${extractProc.exitValue()}): ${extractLog.takeLast(300)}")
            }
            runCatching { archiveFile.delete() }

            val squashRoot = File(appDir, "squashfs-root")
            val targetBin = listOf(
                File(squashRoot, "AppRun"),
                File(squashRoot, "usr/bin/orca-slicer")
            ).firstOrNull { it.exists() && it.isFile }
                ?: throw IOException("Rozbalený AppImage neobsahuje AppRun ani usr/bin/orca-slicer")
            targetBin.setExecutable(true, false)

            val wrapper = File(root, "orca-slicer")
            wrapper.writeText(
                """#!/usr/bin/env sh
set -e
APP_DIR="${squashRoot.absolutePath}"
if [ -z "${'$'}DISPLAY" ] && command -v xvfb-run >/dev/null 2>&1; then
  exec xvfb-run -a -s "-screen 0 1280x1024x24" "${targetBin.absolutePath}" "${'$'}@"
fi
export QT_QPA_PLATFORM="${'$'}{QT_QPA_PLATFORM:-offscreen}"
exec "${targetBin.absolutePath}" "${'$'}@"
""".trimIndent() + "\n",
                Charsets.UTF_8
            )
            wrapper.setExecutable(true, false)

            onProgress("Ověřování OrcaSlicer CLI...", 92)
            val status = OrcaCliSlicer.inspectStatus(customPath = wrapper.absolutePath, extraDataDir = dataDir)
            if (!status.available) {
                throw IOException("OrcaSlicer byl rozbalen do ${wrapper.absolutePath}, ale nepodařilo se ověřit verzi.")
            }
            onProgress("OrcaSlicer CLI připraven ($tag)", 100)
            status
        }
    }

    private fun resolveLatestAssetUrl(
        client: OkHttpClient,
        isWindows: Boolean,
        isArm: Boolean
    ): Triple<String, String, String> {
        val apiResult = runCatching {
            val req = Request.Builder()
                .url(LATEST_RELEASE_API)
                .header("User-Agent", "KlipperControl-OrcaInstaller/1.0")
                .header("Accept", "application/vnd.github+json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("GitHub API HTTP ${resp.code}")
                val json = JSONObject(resp.body.string())
                val tag = json.optString("tag_name").ifBlank { "latest" }
                val assets = json.optJSONArray("assets") ?: throw IOException("No assets in release")
                val urls = (0 until assets.length()).mapNotNull { i ->
                    val a = assets.optJSONObject(i) ?: return@mapNotNull null
                    val name = a.optString("name")
                    val url = a.optString("browser_download_url")
                    if (name.isNotBlank() && url.isNotBlank()) name to url else null
                }
                pickMatchingAsset(tag, urls, isWindows, isArm)
            }
        }
        if (apiResult.isSuccess) return apiResult.getOrThrow()

        // Web redirect + expanded_assets fallback when GitHub API is rate-limited (403)
        val noRedirectClient = client.newBuilder().followRedirects(false).build()
        val tag = noRedirectClient.newCall(
            Request.Builder()
                .url(LATEST_RELEASE_WEB)
                .header("User-Agent", "KlipperControl-OrcaInstaller/1.0")
                .build()
        ).execute().use { resp ->
            val loc = resp.header("Location").orEmpty()
            loc.substringAfterLast("/tag/").substringBefore('?').ifBlank {
                throw IOException("Nepodařilo se zjistit tag posledního vydání OrcaSlicer")
            }
        }

        val expandedUrl = "https://github.com/SoftFever/OrcaSlicer/releases/expanded_assets/$tag"
        val html = client.newCall(
            Request.Builder()
                .url(expandedUrl)
                .header("User-Agent", "KlipperControl-OrcaInstaller/1.0")
                .build()
        ).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code} for $expandedUrl")
            resp.body?.string().orEmpty()
        }

        val hrefRegex = Regex("""href="(/SoftFever/OrcaSlicer/releases/download/[^"]+)"""")
        val pairs = hrefRegex.findAll(html).map { m ->
            val path = m.groupValues[1]
            val name = path.substringAfterLast('/')
            name to "https://github.com$path"
        }.toList()

        return pickMatchingAsset(tag, pairs, isWindows, isArm)
    }

    private fun pickMatchingAsset(
        tag: String,
        assets: List<Pair<String, String>>,
        isWindows: Boolean,
        isArm: Boolean
    ): Triple<String, String, String> {
        val picked = if (isWindows) {
            assets.firstOrNull { (name, _) ->
                val l = name.lowercase(Locale.US)
                l.endsWith(".zip") && (l.contains("win64") || l.contains("windows")) && !l.contains("arm")
            } ?: assets.firstOrNull { (name, _) ->
                val l = name.lowercase(Locale.US)
                l.endsWith(".zip") && l.contains("win")
            }
        } else {
            assets.firstOrNull { (name, _) ->
                val l = name.lowercase(Locale.US)
                val matchesArch = if (isArm) (l.contains("aarch64") || l.contains("arm64")) else (!l.contains("aarch64") && !l.contains("arm64"))
                l.endsWith(".appimage") && matchesArch
            } ?: assets.firstOrNull { (name, _) ->
                name.lowercase(Locale.US).endsWith(".appimage")
            }
        } ?: throw IOException(
            "V posledním vydání OrcaSlicer ($tag) nebyl nalezen kompatibilní balíček (${if (isWindows) "Windows portable .zip" else "Linux .AppImage"})."
        )

        return Triple(tag, picked.second, picked.first)
    }

    private fun downloadFileWithProgress(
        client: OkHttpClient,
        url: String,
        dest: File,
        onPercent: (Int) -> Unit
    ) {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "KlipperControl-OrcaInstaller/1.0")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Stažení selhalo: HTTP ${resp.code}")
            val body = resp.body
            val total = body.contentLength()
            var downloaded = 0L
            var lastPct = -1
            dest.parentFile?.mkdirs()
            body.byteStream().use { input ->
                FileOutputStream(dest).use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read < 0) break
                        output.write(buf, 0, read)
                        downloaded += read
                        if (total > 0) {
                            val pct = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                            if (pct != lastPct) {
                                lastPct = pct
                                onPercent(pct)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun unzip(zipFile: File, targetDir: File) {
        ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
            val canonicalTarget = targetDir.canonicalPath + File.separator
            while (true) {
                val entry = zis.nextEntry ?: break
                val outFile = File(targetDir, entry.name)
                if (!outFile.canonicalPath.startsWith(canonicalTarget)) {
                    throw SecurityException("Zip Slip blocked: ${entry.name}")
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { out ->
                        zis.copyTo(out)
                    }
                }
                zis.closeEntry()
            }
        }
    }

    private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
}
