import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.zip.ZipFile
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction

plugins {
    alias(libs.plugins.android.library)
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
}

abstract class PrepareOrcaSlicerAssetsTask : DefaultTask() {
    @get:Input
    abstract val apkUrl: Property<String>

    @get:Input
    abstract val apkTag: Property<String>

    @get:Internal
    abstract val cacheApkFile: RegularFileProperty

    @get:OutputDirectory
    abstract val stagingJniDir: DirectoryProperty

    @get:OutputDirectory
    abstract val stagingAssetsDir: DirectoryProperty

    @TaskAction
    fun run() {
        val jniOut = stagingJniDir.get().asFile
        val assetsOut = stagingAssetsDir.get().asFile
        val stamp = File(jniOut.parentFile, ".orca-stamp")
        val tag = apkTag.get()

        val hasAllOutputs = stamp.exists() &&
            stamp.readText().trim() == tag &&
            File(jniOut, "arm64-v8a/liborcacore.so").exists() &&
            File(assetsOut, "resources.zip").exists() &&
            File(assetsOut, "python-dynload.zip").exists() &&
            File(assetsOut, "settings_layout.json").exists()
        if (hasAllOutputs) return

        val cacheApk = cacheApkFile.get().asFile
        cacheApk.parentFile.mkdirs()
        if (!cacheApk.exists() || cacheApk.length() < 100_000_000L) {
            logger.lifecycle("Downloading OrcaSlicer Android runtime payload ({}) from {}", tag, apkUrl.get())
            val tmp = File(cacheApk.parentFile, cacheApk.name + ".part")
            val client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.ALWAYS)
                .connectTimeout(Duration.ofSeconds(30))
                .build()
            val req = HttpRequest.newBuilder(URI.create(apkUrl.get()))
                .timeout(Duration.ofMinutes(10))
                .GET()
                .build()
            val resp = client.send(req, HttpResponse.BodyHandlers.ofFile(tmp.toPath()))
            if (resp.statusCode() !in 200..299) {
                tmp.delete()
                error("Failed to download OrcaSlicer APK: HTTP ${resp.statusCode()}")
            }
            if (cacheApk.exists()) cacheApk.delete()
            if (!tmp.renameTo(cacheApk)) {
                tmp.copyTo(cacheApk, overwrite = true)
                tmp.delete()
            }
        }

        jniOut.deleteRecursively()
        assetsOut.deleteRecursively()
        jniOut.mkdirs()
        assetsOut.mkdirs()

        val wantedAssets = setOf(
            "assets/resources.zip",
            "assets/python-dynload.zip",
            "assets/settings_layout.json"
        )

        ZipFile(cacheApk).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory) continue
                val name = entry.name
                val targetFile = when {
                    name.startsWith("lib/arm64-v8a/") &&
                        name.endsWith(".so") &&
                        name != "lib/arm64-v8a/libandroidx.graphics.path.so" -> {
                        File(jniOut, name.removePrefix("lib/"))
                    }
                    name in wantedAssets -> {
                        File(assetsOut, name.removePrefix("assets/"))
                    }
                    else -> null
                } ?: continue

                targetFile.parentFile.mkdirs()
                zip.getInputStream(entry).use { input ->
                    targetFile.outputStream().buffered().use { output ->
                        input.copyTo(output)
                    }
                }
            }
        }

        stamp.writeText(tag)
        logger.lifecycle("Staged OrcaSlicer native engine and assets ({})", tag)
    }
}

val orcaStagingDir = layout.buildDirectory.dir("orca-staging")
val orcaCacheApk = layout.buildDirectory.file("orca-cache/OrcaSlicer-arm64-v0.2.16-preview.apk")

val prepareOrcaSlicerAssets = tasks.register<PrepareOrcaSlicerAssetsTask>("prepareOrcaSlicerAssets") {
    apkTag.set("v0.2.16-preview")
    apkUrl.set("https://github.com/LucasCoraca/orcaslicer-android/releases/download/v0.2.16-preview/OrcaSlicer-android-arm64-preview.apk")
    cacheApkFile.set(orcaCacheApk)
    stagingJniDir.set(orcaStagingDir.map { it.dir("jni") })
    stagingAssetsDir.set(orcaStagingDir.map { it.dir("assets") })
}

android {
    namespace = "cz.klipper.klippercontrol.slicer"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        minSdk = 28
        consumerProguardFiles("consumer-rules.pro")
        buildConfigField("String", "ORCA_VERSION_NAME", "\"0.2.16\"")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

androidComponents {
    onVariants { variant ->
        variant.sources.jniLibs?.addGeneratedSourceDirectory(
            prepareOrcaSlicerAssets,
            PrepareOrcaSlicerAssetsTask::stagingJniDir
        )
        variant.sources.assets?.addGeneratedSourceDirectory(
            prepareOrcaSlicerAssets,
            PrepareOrcaSlicerAssetsTask::stagingAssetsDir
        )
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation(libs.androidx.core.ktx)
    implementation("com.caverock:androidsvg-aar:1.4")
    implementation("androidx.webkit:webkit:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    testImplementation(libs.junit)
}
