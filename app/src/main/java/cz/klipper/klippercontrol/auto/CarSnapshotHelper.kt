package cz.klipper.klippercontrol.auto

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.graphics.scale
import cz.klipper.klippercontrol.PrinterProfile
import cz.klipper.klippercontrol.PrinterSession
import cz.klipper.klippercontrol.PrinterState
import cz.klipper.klippercontrol.WebcamInfo
import cz.klipper.klippercontrol.WebcamProtocol
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

object CarSnapshotHelper {

    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    data class SnapshotResult(
        val bitmap: Bitmap?,
        val cameraName: String,
        val cameraCount: Int,
        val error: String? = null
    )

    private fun isLanHost(host: String?, profileHost: String): Boolean {
        val h = host?.lowercase()?.trim().orEmpty()
        if (h.isBlank()) return true
        val cleanProfile = profileHost.removePrefix("http://").removePrefix("https://")
            .trim().trimEnd('/').substringBefore(":").lowercase()
        if (cleanProfile.isNotBlank() && h == cleanProfile) return true
        return h == "localhost" ||
            h == "127.0.0.1" ||
            h.endsWith(".local") ||
            h.startsWith("192.168.") ||
            h.startsWith("10.") ||
            Regex("^172\\.(1[6-9]|2\\d|3[0-1])\\.").containsMatchIn(h)
    }

    private fun resolveCandidateUrl(rawUrl: String, camOrigin: String, profile: PrinterProfile): String {
        var u = rawUrl.trim()
        if (u.isBlank()) return ""
        if (u.contains("action=stream")) {
            u = u.replace("action=stream", "action=snapshot")
        } else if (u.contains("/stream.mjpg", ignoreCase = true)) {
            u = u.substringBefore("?").replace("/stream.mjpg", "/snapshot.jpg", ignoreCase = true)
        }
        if (u.startsWith("/")) return "$camOrigin$u"
        if (profile.useRemote && u.startsWith("http", true)) {
            val uri = runCatching { URI(u) }.getOrNull()
            if (uri != null && isLanHost(uri.host, profile.host)) {
                val path = uri.rawPath?.takeIf { it.isNotBlank() } ?: "/webcam/snapshot.jpg"
                val query = uri.rawQuery?.let { "?$it" }.orEmpty()
                return "$camOrigin$path$query"
            }
        }
        return u
    }

    fun availableCameras(st: PrinterState, profile: PrinterProfile?): List<WebcamInfo> {
        if (profile?.isSnapmakerCloud == true) return emptyList()
        val list = st.webcams.filter { !it.isRemoteScreen }
        if (list.isNotEmpty()) return list
        val fallback = profile?.fallbackCamUrl?.trim().orEmpty()
        if (fallback.isNotBlank()) {
            return listOf(WebcamInfo(name = "Kamera", streamUrl = fallback, service = "", snapshotUrl = ""))
        }
        return emptyList()
    }

    private fun buildSnapshotUrl(cam: WebcamInfo?, profile: PrinterProfile?): String {
        if (profile == null || profile.isSnapmakerCloud) return ""
        val baseUrl = profile.effectiveEndpoint()
        if (baseUrl.isBlank()) return ""
        val cleanHost = profile.host.removePrefix("http://").removePrefix("https://").trim().trimEnd('/')
            .substringBefore(":")
        val camOrigin = if (profile.useRemote && profile.remoteUrl.isNotBlank()) {
            baseUrl
        } else {
            "http://$cleanHost"
        }

        if (cam != null) {
            val rawSnap = cam.snapshotUrl.trim()
            if (rawSnap.isNotBlank()) {
                return resolveCandidateUrl(rawSnap, camOrigin, profile)
            }
            val rawStream = cam.streamUrl.trim()
            if (rawStream.isNotBlank() &&
                cam.detectedProtocol in listOf(WebcamProtocol.MJPEG, WebcamProtocol.ADAPTIVE_MJPEG, WebcamProtocol.SNAPSHOT)
            ) {
                return resolveCandidateUrl(rawStream, camOrigin, profile)
            }
        }

        return if (profile.useRemote && profile.remoteUrl.isNotBlank()) {
            "$baseUrl/webcam/?action=snapshot"
        } else {
            "http://$cleanHost/webcam/?action=snapshot"
        }
    }

    suspend fun fetchSnapshot(
        context: Context,
        camIndex: Int = 0,
        maxWidth: Int = 640,
        maxHeight: Int = 360
    ): SnapshotResult = withContext(Dispatchers.IO) {
        val profile = CarPrinterHelper.activeProfile(context)
        if (profile?.isSnapmakerCloud == true) {
            val moonraker = PrinterSession.moonraker
            if (!moonraker.isSnapmakerCloudConnected || !moonraker.state.value.connected) {
                return@withContext SnapshotResult(null, "Snapmaker Cloud", 1, "Snapmaker Cloud offline / spojuji...")
            }
            val bytesRes = moonraker.fetchSnapmakerCloudSnapshotBytes()
            val bytes = bytesRes.getOrNull()
                ?: return@withContext SnapshotResult(
                    null,
                    "Snapmaker Cloud",
                    1,
                    bytesRes.exceptionOrNull()?.message ?: "Snapshot nedostupný"
                )
            val bmp = decodeScaled(bytes, maxWidth, maxHeight)
            return@withContext SnapshotResult(
                bmp,
                "Snapmaker Cloud",
                1,
                if (bmp == null) "Neplatný obrázek" else null
            )
        }
        val st = PrinterSession.moonraker.state.value
        val cams = availableCameras(st, profile)
        val safeIdx = if (cams.isEmpty()) 0 else camIndex.coerceIn(0, cams.lastIndex)
        val cam = cams.getOrNull(safeIdx)
        val camName = cam?.name?.ifBlank { "Kamera ${safeIdx + 1}" } ?: "Kamera"

        val url = buildSnapshotUrl(cam, profile)
        if (url.isBlank()) {
            return@withContext SnapshotResult(null, camName, cams.size, "Není nastavena adresa tiskárny")
        }

        val sep = if (url.contains("?")) "&" else "?"
        val finalUrl = "$url${sep}_t=${System.currentTimeMillis()}"
        val reqBuilder = Request.Builder().url(finalUrl).get()
        if (profile != null && profile.useRemote && profile.remoteToken.isNotBlank()) {
            val tok = profile.remoteToken.trim()
            val authVal = if (tok.startsWith("Bearer ", true) || tok.startsWith("Basic ", true)) tok else "Bearer $tok"
            reqBuilder.header("Authorization", authVal)
        }

        try {
            client.newCall(reqBuilder.build()).execute().use { res ->
                if (!res.isSuccessful) {
                    val altUrl = when {
                        (res.code == 404 || res.code == 502) && finalUrl.contains("/?action=snapshot", ignoreCase = true) ->
                            finalUrl.replace("/?action=snapshot", "/snapshot.jpg", ignoreCase = true)
                        (res.code == 404 || res.code == 502) && finalUrl.contains("/snapshot.jpg", ignoreCase = true) ->
                            finalUrl.replace("/snapshot.jpg", "/?action=snapshot", ignoreCase = true)
                        else -> ""
                    }
                    if (altUrl.isNotBlank()) {
                        val altReq = reqBuilder.url(altUrl).build()
                        client.newCall(altReq).execute().use { altRes ->
                            if (!altRes.isSuccessful) {
                                return@withContext SnapshotResult(null, camName, cams.size, "HTTP ${altRes.code}")
                            }
                            val bytes = altRes.body.bytes()
                            val bmp = decodeScaled(bytes, maxWidth, maxHeight)
                            return@withContext SnapshotResult(bmp, camName, cams.size, if (bmp == null) "Neplatný obraz" else null)
                        }
                    }
                    return@withContext SnapshotResult(null, camName, cams.size, "HTTP ${res.code}")
                }
                val bytes = res.body.bytes()
                val bmp = decodeScaled(bytes, maxWidth, maxHeight)
                SnapshotResult(bmp, camName, cams.size, if (bmp == null) "Prázdný nebo neplatný snapshot" else null)
            }
        } catch (e: Exception) {
            SnapshotResult(null, camName, cams.size, e.message ?: "Chyba sítě")
        }
    }

    private fun decodeScaled(bytes: ByteArray, maxWidth: Int, maxHeight: Int): Bitmap? {
        if (bytes.isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while ((bounds.outWidth / sample) > maxWidth * 2 || (bounds.outHeight / sample) > maxHeight * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        if (decoded.width <= maxWidth && decoded.height <= maxHeight) return decoded

        val ratio = max(decoded.width.toFloat() / maxWidth, decoded.height.toFloat() / maxHeight)
        val tw = (decoded.width / ratio).toInt().coerceAtLeast(1)
        val th = (decoded.height / ratio).toInt().coerceAtLeast(1)
        val scaled = decoded.scale(tw, th)
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }

    /**
     * Vytvoří čtvercový artwork (320x320) pro Android Auto Coolwalk ze snapshotu kamery
     * doplněný o přehledný odznak stavu tisku a teplot.
     */
    fun renderCoolwalkSnapshotArtwork(
        snapshot: Bitmap,
        pct: Int,
        st: PrinterState
    ): Bitmap {
        val size = 320
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)

        // Center-crop snapshot do čtverce
        val srcW = snapshot.width
        val srcH = snapshot.height
        val cropSide = min(srcW, srcH)
        val srcLeft = (srcW - cropSide) / 2
        val srcTop = (srcH - cropSide) / 2
        val srcRect = Rect(srcLeft, srcTop, srcLeft + cropSide, srcTop + cropSide)
        val dstRect = Rect(0, 0, size, size)
        c.drawBitmap(snapshot, srcRect, dstRect, Paint(Paint.FILTER_BITMAP_FLAG))

        // Spodní poloprůhledný proužek s % a teplotou
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(190, 11, 15, 23)
        }
        c.drawRoundRect(RectF(10f, size - 56f, size - 10f, size - 10f), 14f, 14f, barPaint)

        val activeTool = st.toolheads.firstOrNull { it.objectName == st.activeExtruder } ?: st.toolheads.firstOrNull()
        val label = when {
            st.printState == "printing" || st.printState == "paused" -> {
                val t = activeTool?.temp?.toInt() ?: 0
                val b = st.bedTemp.toInt()
                String.format(Locale.US, "%d%%  •  T %d°  B %d°", pct, t, b)
            }
            activeTool != null -> String.format(Locale.US, "T %.0f°  •  B %.0f°", activeTool.temp, st.bedTemp)
            else -> CarPrinterHelper.localizedStateLabel(st)
        }

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        c.drawText(label, size / 2f, size - 25f, textPaint)

        return out
    }
}
