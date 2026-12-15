package org.orcaport.mobile.engine

import java.io.File
import java.util.Locale

/**
 * JNI entry points of liborcacore.so (mobile/core/src/Jni.cpp + HeadlessGl.cpp).
 * Gracefully detects availability so Windows/dev runs without liborcacore.so still boot.
 */
object Native {
    val isAvailable: Boolean
    val loadError: String?

    init {
        val osName = System.getProperty("os.name").orEmpty().lowercase(Locale.ROOT)
        if (!osName.contains("linux")) {
            isAvailable = false
            loadError = "Native liborcacore.so is built for Linux server environments (current OS: $osName)."
        } else {
            val arch = currentLinuxArch()
            val candidates = buildList {
                System.getenv("KLIPPER_ORCACORE_LIB")?.trim()?.takeIf { it.isNotEmpty() }?.let { add(File(it)) }
                System.getenv("KLIPPER_ORCACORE_DIR")?.trim()?.takeIf { it.isNotEmpty() }?.let {
                    add(File(it, "linux-$arch/liborcacore.so"))
                    add(File(it, "liborcacore.so"))
                }
                add(File("/app/native/linux-$arch/liborcacore.so"))
                add(File("/app/native/liborcacore.so"))
                add(File("web/native/linux-$arch/liborcacore.so"))
                add(File("native/linux-$arch/liborcacore.so"))
            }
            val found = candidates.firstOrNull { it.isFile }
            var loaded = false
            var err: String? = null
            if (found != null) {
                try {
                    System.load(found.absolutePath)
                    loaded = true
                } catch (t: Throwable) {
                    err = "Failed to load ${found.absolutePath}: ${t.message ?: t.javaClass.simpleName}"
                }
            } else {
                try {
                    System.loadLibrary("orcacore")
                    loaded = true
                } catch (t: Throwable) {
                    err = "liborcacore.so not found for linux-$arch (checked ${candidates.joinToString { it.path }}): ${t.message}"
                }
            }
            isAvailable = loaded
            loadError = err
        }
    }

    fun currentLinuxArch(): String {
        val raw = System.getProperty("os.arch").orEmpty().lowercase(Locale.ROOT)
        return when (raw) {
            "amd64", "x86_64" -> "x86_64"
            "aarch64", "arm64" -> "aarch64"
            else -> raw.ifBlank { "x86_64" }
        }
    }

    fun findAssetsDir(): File? {
        val candidates = buildList {
            System.getenv("KLIPPER_ORCACORE_ASSETS")?.trim()?.takeIf { it.isNotEmpty() }?.let { add(File(it)) }
            System.getenv("KLIPPER_ORCACORE_DIR")?.trim()?.takeIf { it.isNotEmpty() }?.let {
                add(File(it, "assets"))
                add(File(it))
            }
            add(File("/app/native/assets"))
            add(File("web/native/assets"))
            add(File("native/assets"))
        }
        return candidates.firstOrNull { File(it, "resources.zip").isFile }
    }

    @JvmStatic external fun init(host: Host, resources: String, data: String, language: String): String
    @JvmStatic external fun call(cmd: String, args: String): String
    @JvmStatic external fun tr(s: String, ctx: String?): String
    @JvmStatic external fun pure(cmd: String, args: String): String

    // Android/shared viewport entry points (Viewport.cpp)
    @JvmStatic external fun glCreated()
    @JvmStatic external fun glResize(width: Int, height: Int)
    @JvmStatic external fun glDraw(): Boolean

    // Linux headless Mesa EGL/GLESv3 offscreen entry points (HeadlessGl.cpp)
    @JvmStatic external fun glOffscreenInit(width: Int, height: Int): Boolean
    @JvmStatic external fun glOffscreenResize(width: Int, height: Int): Boolean
    @JvmStatic external fun glOffscreenReadJpeg(quality: Int): ByteArray?
    @JvmStatic external fun glOffscreenShutdown()

    @JvmStatic external fun vpOrbit(dx: Double, dy: Double)
    @JvmStatic external fun vpPan(dx: Double, dy: Double)
    @JvmStatic external fun vpZoom(factor: Double, x: Double, y: Double)
    @JvmStatic external fun vpPick(x: Double, y: Double): String
    @JvmStatic external fun vpDragStart(x: Double, y: Double): Boolean
    @JvmStatic external fun vpDragMove(x: Double, y: Double)
    @JvmStatic external fun vpDragEnd(): String
    @JvmStatic external fun vpLayersPress(x: Double, y: Double): Boolean
    @JvmStatic external fun vpLayersMove(x: Double, y: Double)
    @JvmStatic external fun vpLayersRelease()
    @JvmStatic external fun vpView(name: String)
    @JvmStatic external fun vpZoomTo(what: String)
    @JvmStatic external fun vpPreview(on: Boolean, plate: Int)
    @JvmStatic external fun previewSet(args: String)
    @JvmStatic external fun vpOverlay(): String
    @JvmStatic external fun vpUiScale(scale: Float)
    @JvmStatic external fun vpShift(down: Boolean)
    @JvmStatic external fun vpSingleSided(on: Boolean)
    @JvmStatic external fun vpComTap(x: Double, y: Double): Boolean
    @JvmStatic external fun vpNavTouch(x: Float, y: Float, action: Int): Boolean
    @JvmStatic external fun vpPaintTap(x: Double, y: Double): Boolean
}
