package cz.klipper.klippercontrol.slicer.profiles

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class OrcaGitHubProfileRepository(
    private val cacheDir: File,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build(),
    private val cacheTtlMillis: Long = 24L * 60L * 60L * 1000L,
    private val rawBaseUrl: String = DEFAULT_RAW_BASE_URL,
    private val contentsApiUrl: String = DEFAULT_CONTENTS_API_URL,
    private val httpFetcher: (suspend (String) -> String)? = null
) {

    private val bundleMemoryCache = ConcurrentHashMap<String, OrcaVendorBundle>()
    private val rawJsonMemoryCache = ConcurrentHashMap<String, JSONObject>()

    private val bundlesDir: File get() = File(cacheDir, "bundles")
    private val rawDir: File get() = File(cacheDir, "raw")
    private val savedDir: File get() = File(cacheDir, "saved")

    suspend fun fetchVendors(forceRefresh: Boolean = false): List<String> = withContext(Dispatchers.IO) {
        val vendorsCacheFile = File(cacheDir, "vendors.json")
        if (!forceRefresh && isFresh(vendorsCacheFile)) {
            runCatching { parseVendorListJson(vendorsCacheFile.readText()) }
                .getOrNull()
                ?.takeIf { it.isNotEmpty() }
                ?.let { return@withContext it }
        }

        val fetched = runCatching {
            val body = downloadText(contentsApiUrl)
            val parsed = parseGitHubContentsVendors(body)
            if (parsed.isNotEmpty()) {
                cacheDir.mkdirs()
                vendorsCacheFile.writeText(JSONArray(parsed).toString())
            }
            parsed
        }.getOrNull()

        if (!fetched.isNullOrEmpty()) {
            return@withContext fetched
        }

        if (vendorsCacheFile.exists()) {
            runCatching { parseVendorListJson(vendorsCacheFile.readText()) }
                .getOrNull()
                ?.takeIf { it.isNotEmpty() }
                ?.let { return@withContext it }
        }

        CURATED_VENDORS
    }

    suspend fun fetchVendorBundle(
        vendor: String,
        forceRefresh: Boolean = false
    ): Result<OrcaVendorBundle> = withContext(Dispatchers.IO) {
        val cleanVendor = vendor.trim()
        if (cleanVendor.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Vendor name is empty"))
        }

        if (!forceRefresh) {
            bundleMemoryCache[cleanVendor]?.let { return@withContext Result.success(it) }
        }

        val cacheFile = File(bundlesDir, "${sanitizeFileName(cleanVendor)}.json")
        if (!forceRefresh && isFresh(cacheFile)) {
            runCatching { parseVendorBundleJson(cleanVendor, cacheFile.readText()) }
                .onSuccess { bundle ->
                    bundleMemoryCache[cleanVendor] = bundle
                    return@withContext Result.success(bundle)
                }
        }

        val url = "${rawBaseUrl.trimEnd('/')}/${encodeSegment(cleanVendor)}.json"
        val fetched = runCatching {
            val raw = downloadText(url)
            val bundle = parseVendorBundleJson(cleanVendor, raw)
            bundlesDir.mkdirs()
            cacheFile.writeText(raw)
            bundleMemoryCache[cleanVendor] = bundle
            bundle
        }

        if (fetched.isSuccess) {
            return@withContext fetched
        }

        if (cacheFile.exists()) {
            runCatching { parseVendorBundleJson(cleanVendor, cacheFile.readText()) }
                .onSuccess { bundle ->
                    bundleMemoryCache[cleanVendor] = bundle
                    return@withContext Result.success(bundle)
                }
        }

        fetched
    }

    suspend fun fetchFilamentLibrary(forceRefresh: Boolean = false): Result<OrcaVendorBundle> =
        fetchVendorBundle(FILAMENT_LIBRARY_VENDOR, forceRefresh)

    suspend fun fetchFilamentsWithFallback(
        vendor: String,
        forceRefresh: Boolean = false
    ): List<OrcaProfileEntry> {
        val primary = fetchVendorBundle(vendor, forceRefresh).getOrNull()?.filaments.orEmpty()
        if (primary.any { !it.isLikelyBaseTemplate }) return primary
        val lib = fetchFilamentLibrary(forceRefresh).getOrNull()?.filaments.orEmpty()
        return (primary + lib).distinctBy { "${it.vendor}::${it.subPath}" }
    }

    suspend fun resolveProfile(
        vendor: String,
        entry: OrcaProfileEntry,
        forceRefresh: Boolean = false
    ): Result<ResolvedOrcaProfile> = withContext(Dispatchers.IO) {
        runCatching {
            val visited = LinkedHashSet<String>()
            resolveRecursive(
                vendor = vendor.ifBlank { entry.vendor },
                entry = entry,
                forceRefresh = forceRefresh,
                visited = visited,
                depth = 0
            )
        }
    }

    suspend fun resolveProfileByName(
        vendor: String,
        profileName: String,
        type: OrcaProfileType,
        forceRefresh: Boolean = false
    ): Result<ResolvedOrcaProfile> = withContext(Dispatchers.IO) {
        runCatching {
            val bundle = fetchVendorBundle(vendor, forceRefresh).getOrThrow()
            val entry = bundle.findEntry(profileName, type)
                ?: throw NoSuchElementException("Profile '$profileName' not found in $vendor")
            resolveProfile(vendor, entry, forceRefresh).getOrThrow()
        }
    }

    fun saveResolvedProfile(profile: ResolvedOrcaProfile): Result<File> = runCatching {
        savedDir.mkdirs()
        val key = "${profile.type.subDir}_${profile.vendor}_${profile.name}"
        val file = File(savedDir, "${sanitizeFileName(key)}.json")
        file.writeText(profile.toJsonString())
        file
    }

    fun listSavedProfiles(): List<ResolvedOrcaProfile> {
        if (!savedDir.exists()) return emptyList()
        return savedDir.listFiles()
            ?.filter { it.isFile && it.extension.equals("json", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?.mapNotNull { file ->
                runCatching { ResolvedOrcaProfile.fromJsonString(file.readText()) }.getOrNull()
            }
            .orEmpty()
    }

    fun deleteSavedProfile(profile: ResolvedOrcaProfile): Boolean {
        val key = "${profile.type.subDir}_${profile.vendor}_${profile.name}"
        val file = File(savedDir, "${sanitizeFileName(key)}.json")
        return file.exists() && file.delete()
    }

    private suspend fun resolveRecursive(
        vendor: String,
        entry: OrcaProfileEntry,
        forceRefresh: Boolean,
        visited: MutableSet<String>,
        depth: Int
    ): ResolvedOrcaProfile {
        if (depth >= MAX_INHERIT_DEPTH) {
            throw IllegalStateException("Max inheritance depth ($MAX_INHERIT_DEPTH) exceeded for ${entry.name}")
        }
        val visitKey = "${vendor.lowercase(Locale.US)}::${entry.subPath.lowercase(Locale.US)}"
        if (!visited.add(visitKey)) {
            throw IllegalStateException("Circular profile inheritance detected at ${entry.name}")
        }

        val json = fetchPresetJson(vendor, entry.subPath, forceRefresh)
        val childProps = jsonObjectToPropertyMap(json)
        val currentName = json.optString("name").ifBlank { entry.name }
        val rawInst = json.opt("instantiation")?.toString()?.trim()?.lowercase(Locale.US)
        val childInstantiation = when (rawInst) {
            "true", "1" -> true
            "false", "0" -> false
            else -> null
        }

        val parentNames = parseInheritsNames(json.opt("inherits"))
        if (parentNames.isEmpty()) {
            childProps.remove("inherits")
            return ResolvedOrcaProfile(
                name = currentName,
                type = entry.type,
                vendor = vendor,
                instantiation = childInstantiation ?: true,
                inheritanceChain = listOf(currentName),
                properties = childProps
            )
        }

        val merged = LinkedHashMap<String, Any?>()
        val combinedChain = ArrayList<String>()
        var parentInstantiation: Boolean? = null
        var anyParentResolved = false

        for (pName in parentNames) {
            val parentResolved = runCatching {
                resolveParentProfile(
                    currentVendor = vendor,
                    parentName = pName,
                    type = entry.type,
                    forceRefresh = forceRefresh,
                    visited = visited,
                    depth = depth + 1
                )
            }
            if (parentResolved.isSuccess) {
                val pr = parentResolved.getOrThrow()
                merged.putAll(pr.properties)
                combinedChain.addAll(pr.inheritanceChain)
                parentInstantiation = pr.instantiation
                anyParentResolved = true
            } else if (parentNames.size == 1) {
                throw parentResolved.exceptionOrNull()!!
            }
        }

        if (!anyParentResolved) {
            throw NoSuchElementException("Parent profile '${parentNames.joinToString()}' not found")
        }

        for ((k, v) in childProps) {
            if (k != "inherits") {
                merged[k] = v
            }
        }

        return ResolvedOrcaProfile(
            name = currentName,
            type = entry.type,
            vendor = vendor,
            instantiation = childInstantiation ?: parentInstantiation ?: true,
            inheritanceChain = combinedChain + currentName,
            properties = merged
        )
    }

    private fun parseInheritsNames(raw: Any?): List<String> {
        return when (raw) {
            null, JSONObject.NULL -> emptyList()
            is JSONArray -> (0 until raw.length())
                .mapNotNull { raw.optString(it)?.trim()?.takeIf(String::isNotEmpty) }
            else -> raw.toString()
                .split(';')
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
        }
    }

    private suspend fun resolveParentProfile(
        currentVendor: String,
        parentName: String,
        type: OrcaProfileType,
        forceRefresh: Boolean,
        visited: MutableSet<String>,
        depth: Int
    ): ResolvedOrcaProfile {
        val candidates = buildCandidateVendors(currentVendor, parentName, type)

        // 1. Try lookup in vendor manifest bundles
        for (candVendor in candidates) {
            val bundle = fetchVendorBundle(candVendor, forceRefresh).getOrNull() ?: continue
            val match = bundle.findEntry(parentName, type)
            if (match != null) {
                return resolveRecursive(
                    vendor = candVendor,
                    entry = match,
                    forceRefresh = forceRefresh,
                    visited = visited,
                    depth = depth
                )
            }
        }

        // 2. Fallback: base presets (e.g. fdm_process_common, fdm_filament_common, base/)
        // sometimes live directly under `<vendor>/<type>/<name>.json` or `<vendor>/<type>/base/<name>.json`.
        val fallbackSubPaths = listOf(
            "${type.subDir}/$parentName.json",
            "${type.subDir}/base/$parentName.json",
            "${type.subDir}/common/$parentName.json",
            "$parentName.json"
        )
        for (candVendor in candidates) {
            for (subPath in fallbackSubPaths) {
                val probe = runCatching {
                    fetchPresetJson(candVendor, subPath, forceRefresh)
                }
                if (probe.isSuccess) {
                    return resolveRecursive(
                        vendor = candVendor,
                        entry = OrcaProfileEntry(
                            name = parentName,
                            subPath = subPath,
                            type = type,
                            vendor = candVendor,
                            instantiation = false
                        ),
                        forceRefresh = forceRefresh,
                        visited = visited,
                        depth = depth
                    )
                }
            }
        }

        throw NoSuchElementException("Parent profile '$parentName' not found (searched: ${candidates.joinToString()})")
    }

    private fun buildCandidateVendors(
        currentVendor: String,
        parentName: String,
        type: OrcaProfileType
    ): List<String> {
        val list = LinkedHashSet<String>()
        if (currentVendor.isNotBlank()) list.add(currentVendor)

        // Infer vendor hint from "@<Vendor>" suffix (e.g. "Generic PLA @BBL base" -> "BBL")
        val atIdx = parentName.lastIndexOf('@')
        if (atIdx >= 0 && atIdx + 1 < parentName.length) {
            val suffix = parentName.substring(atIdx + 1).trim()
            val firstToken = suffix.split(' ').firstOrNull().orEmpty()
            TAG_VENDOR_ALIASES[firstToken.lowercase(Locale.US)]?.let { list.add(it) }
            if (firstToken.isNotBlank()) list.add(firstToken)
        }

        if (type == OrcaProfileType.FILAMENT || parentName.contains("filament", ignoreCase = true)) {
            list.add(FILAMENT_LIBRARY_VENDOR)
        }
        list.add(CUSTOM_VENDOR)
        list.add(FILAMENT_LIBRARY_VENDOR)
        list.add("BBL")
        list.add("Voron")
        list.add("Prusa")
        list.add("Creality")
        list.add("Snapmaker")
        return list.toList()
    }

    private suspend fun fetchPresetJson(
        vendor: String,
        subPath: String,
        forceRefresh: Boolean
    ): JSONObject {
        val normalizedSub = subPath.trimStart('/')
        val memKey = "$vendor/$normalizedSub"
        if (!forceRefresh) {
            rawJsonMemoryCache[memKey]?.let { return it }
        }

        val cacheFile = File(File(rawDir, sanitizeFileName(vendor)), normalizedSub)
        if (!forceRefresh && isFresh(cacheFile)) {
            runCatching { JSONObject(cacheFile.readText()) }
                .onSuccess { obj ->
                    rawJsonMemoryCache[memKey] = obj
                    return obj
                }
        }

        val encodedPath = normalizedSub.split('/')
            .filter { it.isNotEmpty() }
            .joinToString("/") { encodeSegment(it) }
        val url = "${rawBaseUrl.trimEnd('/')}/${encodeSegment(vendor)}/$encodedPath"

        val fetched = runCatching {
            val raw = downloadText(url)
            val obj = JSONObject(raw)
            cacheFile.parentFile?.mkdirs()
            cacheFile.writeText(raw)
            rawJsonMemoryCache[memKey] = obj
            obj
        }

        if (fetched.isSuccess) {
            return fetched.getOrThrow()
        }

        if (cacheFile.exists()) {
            runCatching { JSONObject(cacheFile.readText()) }
                .onSuccess { obj ->
                    rawJsonMemoryCache[memKey] = obj
                    return obj
                }
        }

        throw fetched.exceptionOrNull() ?: IOException("Failed to fetch $url")
    }

    private suspend fun downloadText(url: String): String {
        httpFetcher?.let { return it(url) }
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "KlipperControl-OrcaProfileClient/1.0")
            .header("Accept", "application/json, text/plain, */*")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code} for $url")
            }
            return response.body?.string() ?: throw IOException("Empty response for $url")
        }
    }

    private fun isFresh(file: File): Boolean {
        if (!file.exists() || !file.isFile) return false
        return (System.currentTimeMillis() - file.lastModified()) <= cacheTtlMillis
    }

    private fun parseVendorListJson(raw: String): List<String> {
        val arr = JSONArray(raw)
        return (0 until arr.length())
            .mapNotNull { arr.optString(it).trim().takeIf(String::isNotEmpty) }
    }

    private fun parseGitHubContentsVendors(raw: String): List<String> {
        val arr = JSONArray(raw)
        val dirNames = HashSet<String>()
        val jsonVendors = LinkedHashSet<String>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val name = item.optString("name").trim()
            val type = item.optString("type").trim()
            if (type == "dir" && name.isNotEmpty()) {
                dirNames.add(name)
            } else if (type == "file" && name.endsWith(".json", ignoreCase = true)) {
                jsonVendors.add(name.removeSuffix(".json"))
            }
        }
        val valid = jsonVendors.filter { it in dirNames }
        return (if (valid.isNotEmpty()) valid else jsonVendors.toList()).sorted()
    }

    private fun parseVendorBundleJson(vendor: String, raw: String): OrcaVendorBundle {
        val root = JSONObject(raw)
        val machines = parseEntryArray(root.optJSONArray("machine_list"), OrcaProfileType.MACHINE, vendor)
            .ifEmpty { parseEntryArray(root.optJSONArray("machine_model_list"), OrcaProfileType.MACHINE, vendor) }
        val processes = parseEntryArray(root.optJSONArray("process_list"), OrcaProfileType.PROCESS, vendor)
        val filaments = parseEntryArray(root.optJSONArray("filament_list"), OrcaProfileType.FILAMENT, vendor)
        return OrcaVendorBundle(
            vendor = root.optString("name").ifBlank { vendor },
            version = root.optString("version"),
            description = root.optString("description"),
            machines = machines,
            processes = processes,
            filaments = filaments
        )
    }

    private fun parseEntryArray(
        arr: JSONArray?,
        type: OrcaProfileType,
        vendor: String
    ): List<OrcaProfileEntry> {
        if (arr == null) return emptyList()
        val list = ArrayList<OrcaProfileEntry>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val name = obj.optString("name").trim()
            val subPath = obj.optString("sub_path").trim()
            if (name.isEmpty() || subPath.isEmpty()) continue
            val instRaw = obj.opt("instantiation")?.toString()?.trim()?.lowercase(Locale.US)
            val inst = when (instRaw) {
                "true", "1" -> true
                "false", "0" -> false
                else -> null
            }
            list.add(
                OrcaProfileEntry(
                    name = name,
                    subPath = subPath,
                    type = type,
                    vendor = vendor,
                    instantiation = inst
                )
            )
        }
        return list
    }

    private fun jsonObjectToPropertyMap(obj: JSONObject): LinkedHashMap<String, Any?> {
        val map = LinkedHashMap<String, Any?>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.opt(k)
            map[k] = when (v) {
                null, JSONObject.NULL -> null
                is JSONArray -> (0 until v.length()).map { idx -> v.opt(idx)?.toString() ?: "" }
                else -> v
            }
        }
        return map
    }

    private fun encodeSegment(segment: String): String {
        return URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
    }

    private fun sanitizeFileName(name: String): String {
        return name.replace(Regex("""[^A-Za-z0-9._-]"""), "_")
    }

    companion object {
        const val DEFAULT_RAW_BASE_URL =
            "https://raw.githubusercontent.com/SoftFever/OrcaSlicer/main/resources/profiles"
        const val DEFAULT_CONTENTS_API_URL =
            "https://api.github.com/repos/SoftFever/OrcaSlicer/contents/resources/profiles"
        const val FILAMENT_LIBRARY_VENDOR = "OrcaFilamentLibrary"
        const val CUSTOM_VENDOR = "Custom"
        private const val MAX_INHERIT_DEPTH = 16

        val CURATED_VENDORS: List<String> = listOf(
            "Voron",
            "Custom",
            "Anycubic",
            "BBL",
            "Snapmaker",
            "Prusa",
            "Creality",
            "Qidi",
            "Elegoo",
            "Sovol",
            "RatRig",
            "BIQU",
            "Artillery",
            "Flashforge",
            "Anker",
            "Flsun",
            "Geeetech",
            "Kingroon",
            "Longer",
            "LulzBot",
            "Makerbot",
            "Modix",
            "Peopoly",
            "Phrozen",
            "Raise3D",
            "Rostock",
            "SainSmart",
            "Tronxy",
            "TwoTrees",
            "UltiMaker",
            "Voxelab",
            "Wanhao",
            "Zonestar",
            "OrcaFilamentLibrary"
        )

        private val TAG_VENDOR_ALIASES: Map<String, String> = mapOf(
            "bbl" to "BBL",
            "bambu" to "BBL",
            "voron" to "Voron",
            "prusa" to "Prusa",
            "anycubic" to "Anycubic",
            "creality" to "Creality",
            "snapmaker" to "Snapmaker",
            "qidi" to "Qidi",
            "elegoo" to "Elegoo",
            "sovol" to "Sovol",
            "ratrig" to "RatRig",
            "biqu" to "BIQU",
            "artillery" to "Artillery",
            "flashforge" to "Flashforge",
            "flsun" to "Flsun",
            "anker" to "Anker",
            "custom" to "Custom",
            "myklipper" to "Custom"
        )
    }
}
