package cz.klipper.klippercontrol

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import dev.onvoid.webrtc.*
import dev.onvoid.webrtc.media.FourCC
import dev.onvoid.webrtc.media.video.CustomVideoSource
import dev.onvoid.webrtc.media.video.VideoBufferConverter
import dev.onvoid.webrtc.media.video.VideoFrame
import dev.onvoid.webrtc.media.video.VideoTrack
import dev.onvoid.webrtc.media.video.VideoTrackSink
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image as SkiaImage
import org.jetbrains.skia.ImageInfo
import org.json.JSONObject
import java.net.URI
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class DesktopWebRtcClient(
    private val onFrame: (ImageBitmap) -> Unit,
    private val onStatus: (String) -> Unit,
    private val onFatalError: ((String) -> Unit)? = null
) {
    private val factory = PeerConnectionFactory()
    private var peerConnection: RTCPeerConnection? = null
    private var videoTrack: VideoTrack? = null
    private var signalingSocket: WebSocket? = null

    @Volatile private var authToken: String = ""
    @Volatile private var janusSessionUrl: String? = null
    @Volatile private var janusHandleUrl: String? = null

    private val httpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val req = chain.request()
            val token = authToken
            if (req.url.isHttps && token.isNotBlank() && req.header("Authorization") == null) {
                val value = if (token.startsWith("Bearer ", true) || token.startsWith("Basic ", true)) {
                    token
                } else {
                    "Bearer $token"
                }
                chain.proceed(req.newBuilder().header("Authorization", value).build())
            } else {
                chain.proceed(req)
            }
        }
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(6, TimeUnit.SECONDS)
        .build()

    private val scheduler = Executors.newSingleThreadScheduledExecutor()
    private val sessionCounter = AtomicInteger(0)
    private val consecutiveFailures = AtomicInteger(0)

    @Volatile private var released = false
    @Volatile private var manuallyStopped = false
    @Volatile private var lastUrl: String? = null
    @Volatile private var lastMode: WebRtcMode? = null
    @Volatile private var activeMode: WebRtcMode? = null
    private var reconnectFuture: ScheduledFuture<*>? = null

    private var rgbaBuffer = ByteArray(0)

    private val videoSink = VideoTrackSink { frame: VideoFrame ->
        if (released || manuallyStopped) return@VideoTrackSink
        try {
            val i420 = frame.buffer.toI420()
            try {
                val w = i420.width
                val h = i420.height
                val needed = w * h * 4
                if (rgbaBuffer.size != needed) {
                    rgbaBuffer = ByteArray(needed)
                }
                VideoBufferConverter.convertFromI420(i420, rgbaBuffer, FourCC.ABGR)
                val info = ImageInfo(w, h, ColorType.RGBA_8888, ColorAlphaType.OPAQUE)
                val bmp = SkiaImage.makeRaster(info, rgbaBuffer, w * 4).toComposeImageBitmap()
                onFrame(bmp)
            } finally {
                i420.release()
            }
        } catch (_: Exception) {
        }
    }

    fun start(url: String, mode: WebRtcMode, remoteToken: String = "") {
        if (released) return
        manuallyStopped = false
        authToken = remoteToken.trim()
        lastUrl = url
        lastMode = mode
        consecutiveFailures.set(0)
        connectInternal(url, mode)
    }

    private fun buildWsRequest(wsUrl: String): Request {
        val b = Request.Builder().url(wsUrl)
        val token = authToken
        if (wsUrl.startsWith("wss://", true) && token.isNotBlank()) {
            val value = if (token.startsWith("Bearer ", true) || token.startsWith("Basic ", true)) {
                token
            } else {
                "Bearer $token"
            }
            b.header("Authorization", value)
        }
        return b.build()
    }

    private fun normalizeWhepUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return trimmed
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return trimmed
        val path = uri.rawPath.orEmpty()
        val query = uri.rawQuery?.let { "?$it" }.orEmpty()
        val scheme = uri.scheme ?: "http"
        val authority = uri.rawAuthority ?: return trimmed
        if (path.endsWith("/webrtc.html", true) || path.endsWith("/stream.html", true)) {
            val prefix = path.substringBeforeLast("/")
            return "$scheme://$authority$prefix/api/webrtc$query"
        }
        if (uri.port == 8889 && !path.trimEnd('/').endsWith("/whep", true)) {
            val cleanPath = path.trimEnd('/')
            return "$scheme://$authority$cleanPath/whep$query"
        }
        return trimmed
    }

    private fun deriveGo2RtcWsUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val scheme = when (uri.scheme?.lowercase()) {
            "https", "wss" -> "wss"
            "http", "ws" -> "ws"
            else -> return null
        }
        val authority = uri.rawAuthority ?: return null
        val path = uri.rawPath.orEmpty()
        val query = uri.rawQuery?.let { "?$it" }.orEmpty()
        val newPath = when {
            path.endsWith("/api/ws", true) -> path
            path.endsWith("/api/webrtc", true) -> path.replace("/api/webrtc", "/api/ws", ignoreCase = true)
            path.endsWith("/webrtc.html", true) -> path.replace("/webrtc.html", "/api/ws", ignoreCase = true)
            path.endsWith("/stream.html", true) -> path.replace("/stream.html", "/api/ws", ignoreCase = true)
            else -> "${path.trimEnd('/')}/api/ws"
        }
        return "$scheme://$authority$newPath$query"
    }

    private fun deriveUv4lWsUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        return when {
            trimmed.startsWith("https://", true) -> "wss://" + trimmed.substring(8)
            trimmed.startsWith("http://", true) -> "ws://" + trimmed.substring(7)
            trimmed.startsWith("ws://", true) || trimmed.startsWith("wss://", true) -> trimmed
            else -> "ws://$trimmed"
        }
    }

    private fun connectInternal(url: String, mode: WebRtcMode) {
        if (released || manuallyStopped) return

        cancelReconnect()
        val token = sessionCounter.incrementAndGet()
        closePeerConnection()
        activeMode = mode
        onStatus("WebRTC: připojuji...")

        val config = RTCConfiguration().apply {
            iceServers.add(RTCIceServer().apply {
                urls.add("stun:stun.l.google.com:19302")
            })
        }
        val pc = factory.createPeerConnection(config, object : PeerConnectionObserver {
            override fun onIceConnectionChange(state: RTCIceConnectionState?) {
                if (released || manuallyStopped || token != sessionCounter.get()) return
                val stateName = state?.name ?: "UNKNOWN"
                onStatus("WebRTC: $stateName")

                when (state) {
                    RTCIceConnectionState.CONNECTED,
                    RTCIceConnectionState.COMPLETED -> {
                        consecutiveFailures.set(0)
                        cancelReconnect()
                    }

                    RTCIceConnectionState.FAILED,
                    RTCIceConnectionState.DISCONNECTED,
                    RTCIceConnectionState.CLOSED -> {
                        scheduleReconnect(token, "WebRTC: $stateName (obnovuji...)")
                    }
                    else -> Unit
                }
            }

            override fun onTrack(transceiver: RTCRtpTransceiver?) {
                if (released || token != sessionCounter.get()) return
                val track = transceiver?.receiver?.track
                if (track is VideoTrack) {
                    videoTrack = track
                    track.addSink(videoSink)
                }
            }

            override fun onIceCandidate(candidate: RTCIceCandidate?) {
                if (candidate == null || released || manuallyStopped || token != sessionCounter.get()) return
                when (activeMode) {
                    WebRtcMode.GO2RTC_WS -> {
                        val msg = JSONObject()
                            .put("type", "webrtc/candidate")
                            .put("value", candidate.sdp)
                            .toString()
                        signalingSocket?.send(msg)
                    }
                    WebRtcMode.UV4L -> {
                        val candJson = JSONObject()
                            .put("sdpMid", candidate.sdpMid ?: "0")
                            .put("sdpMLineIndex", candidate.sdpMLineIndex)
                            .put("candidate", candidate.sdp)
                        val msg = JSONObject()
                            .put("what", "addIceCandidate")
                            .put("data", candJson.toString())
                            .toString()
                        signalingSocket?.send(msg)
                    }
                    WebRtcMode.JANUS -> {
                        val hUrl = janusHandleUrl ?: return
                        scheduler.execute {
                            runCatching {
                                val candObj = JSONObject()
                                    .put("sdpMid", candidate.sdpMid ?: "0")
                                    .put("sdpMLineIndex", candidate.sdpMLineIndex)
                                    .put("candidate", candidate.sdp)
                                val body = JSONObject()
                                    .put("janus", "trickle")
                                    .put("transaction", UUID.randomUUID().toString().take(12))
                                    .put("candidate", candObj)
                                    .toString()
                                    .toRequestBody("application/json".toMediaType())
                                httpClient.newCall(Request.Builder().url(hUrl).post(body).build()).execute().close()
                            }
                        }
                    }
                    else -> Unit
                }
            }
        })

        peerConnection = pc

        when (mode) {
            WebRtcMode.CAMERA_STREAMER -> startCameraStreamer(pc, url, token)
            WebRtcMode.WHEP -> startWhep(pc, url, token)
            WebRtcMode.GO2RTC_WS -> startGo2RtcWs(pc, url, token)
            WebRtcMode.JANUS -> startJanus(pc, url, token)
            WebRtcMode.UV4L -> startUv4l(pc, url, token)
        }
    }

    private fun startCameraStreamer(pc: RTCPeerConnection, url: String, token: Int) {
        scheduler.execute {
            if (released || manuallyStopped || token != sessionCounter.get()) return@execute
            try {
                val reqBody = JSONObject().put("type", "request").toString()
                    .toRequestBody("application/json".toMediaType())
                val req = Request.Builder().url(url).post(reqBody).build()
                val respStr = httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw Exception("HTTP ${resp.code}")
                    resp.body?.string() ?: throw Exception("Prázdná odpověď")
                }

                if (released || manuallyStopped || token != sessionCounter.get()) return@execute

                val offerJson = JSONObject(respStr)
                if (!offerJson.has("sdp")) {
                    scheduleReconnect(token, "Bez SDP ($url): ${respStr.take(120)}")
                    return@execute
                }
                val sessionId = offerJson.opt("id")
                val offerSdp = RTCSessionDescription(RTCSdpType.OFFER, offerJson.getString("sdp"))

                pc.setRemoteDescription(offerSdp, object : SetSessionDescriptionObserver {
                    override fun onSuccess() {
                        if (released || manuallyStopped || token != sessionCounter.get()) return
                        pc.createAnswer(RTCAnswerOptions(), object : CreateSessionDescriptionObserver {
                            override fun onSuccess(sdp: RTCSessionDescription) {
                                if (released || manuallyStopped || token != sessionCounter.get()) return
                                pc.setLocalDescription(sdp, object : SetSessionDescriptionObserver {
                                    override fun onSuccess() {
                                        scheduler.execute {
                                            if (released || manuallyStopped || token != sessionCounter.get()) return@execute
                                            try {
                                                val ansJson = JSONObject().apply {
                                                    put("type", "answer")
                                                    put("id", sessionId)
                                                    put("sdp", sdp.sdp)
                                                }
                                                val ansReq = Request.Builder()
                                                    .url(url)
                                                    .post(ansJson.toString().toRequestBody("application/json".toMediaType()))
                                                    .build()
                                                httpClient.newCall(ansReq).execute().use { resp ->
                                                    if (!resp.isSuccessful) throw Exception("HTTP ${resp.code}")
                                                }
                                            } catch (e: Exception) {
                                                scheduleReconnect(token, "WebRTC Answer chyba: ${e.message}")
                                            }
                                        }
                                    }

                                    override fun onFailure(error: String?) {
                                        scheduleReconnect(token, "WebRTC SDP chyba: $error")
                                    }
                                })
                            }

                            override fun onFailure(error: String?) {
                                scheduleReconnect(token, "WebRTC Answer chyba: $error")
                            }
                        })
                    }

                    override fun onFailure(error: String?) {
                        scheduleReconnect(token, "WebRTC Offer chyba: $error")
                    }
                })
            } catch (e: Exception) {
                scheduleReconnect(token, "WebRTC chyba: ${e.message}")
            }
        }
    }

    private fun startWhep(pc: RTCPeerConnection, rawUrl: String, token: Int) {
        val url = normalizeWhepUrl(rawUrl)
        val init = RTCRtpTransceiverInit().apply {
            direction = RTCRtpTransceiverDirection.RECV_ONLY
        }
        val dummyTrack = factory.createVideoTrack("video", CustomVideoSource())
        pc.addTransceiver(dummyTrack, init)

        pc.createOffer(RTCOfferOptions(), object : CreateSessionDescriptionObserver {
            override fun onSuccess(sdp: RTCSessionDescription) {
                if (released || manuallyStopped || token != sessionCounter.get()) return
                pc.setLocalDescription(sdp, object : SetSessionDescriptionObserver {
                    override fun onSuccess() {
                        scheduler.execute {
                            if (released || manuallyStopped || token != sessionCounter.get()) return@execute
                            try {
                                val req = Request.Builder()
                                    .url(url)
                                    .post(sdp.sdp.toRequestBody("application/sdp".toMediaType()))
                                    .build()
                                val answerSdp = httpClient.newCall(req).execute().use { resp ->
                                    if (!resp.isSuccessful) throw Exception("HTTP ${resp.code}")
                                    resp.body?.string() ?: throw Exception("Prázdný SDP answer")
                                }
                                if (released || manuallyStopped || token != sessionCounter.get()) return@execute
                                pc.setRemoteDescription(
                                    RTCSessionDescription(RTCSdpType.ANSWER, answerSdp),
                                    object : SetSessionDescriptionObserver {
                                        override fun onSuccess() {}
                                        override fun onFailure(error: String?) {
                                            scheduleReconnect(token, "WHEP SDP chyba: $error")
                                        }
                                    }
                                )
                            } catch (e: Exception) {
                                val looksGo2Rtc = rawUrl.contains("go2rtc", true) ||
                                    rawUrl.contains(":1984") ||
                                    rawUrl.contains("src=", true)
                                val wsFallback = if (looksGo2Rtc) deriveGo2RtcWsUrl(rawUrl) else null
                                if (wsFallback != null && !released && !manuallyStopped && token == sessionCounter.get()) {
                                    connectInternal(wsFallback, WebRtcMode.GO2RTC_WS)
                                } else {
                                    scheduleReconnect(token, "WHEP chyba: ${e.message}")
                                }
                            }
                        }
                    }

                    override fun onFailure(error: String?) {
                        scheduleReconnect(token, "WHEP SDP chyba: $error")
                    }
                })
            }

            override fun onFailure(error: String?) {
                scheduleReconnect(token, "WHEP Offer chyba: $error")
            }
        })
    }

    private fun startGo2RtcWs(pc: RTCPeerConnection, rawUrl: String, token: Int) {
        val wsUrl = deriveGo2RtcWsUrl(rawUrl)
        if (wsUrl.isNullOrBlank()) {
            scheduleReconnect(token, "go2rtc WS neplatná URL")
            return
        }
        val ws = httpClient.newWebSocket(buildWsRequest(wsUrl), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (released || manuallyStopped || token != sessionCounter.get()) {
                    webSocket.close(1000, null)
                    return
                }
                val init = RTCRtpTransceiverInit().apply {
                    direction = RTCRtpTransceiverDirection.RECV_ONLY
                }
                val dummyTrack = factory.createVideoTrack("video", CustomVideoSource())
                pc.addTransceiver(dummyTrack, init)

                pc.createOffer(RTCOfferOptions(), object : CreateSessionDescriptionObserver {
                    override fun onSuccess(sdp: RTCSessionDescription) {
                        if (released || manuallyStopped || token != sessionCounter.get()) return
                        pc.setLocalDescription(sdp, object : SetSessionDescriptionObserver {
                            override fun onSuccess() {
                                val offerMsg = JSONObject()
                                    .put("type", "webrtc/offer")
                                    .put("value", sdp.sdp)
                                    .toString()
                                webSocket.send(offerMsg)
                            }

                            override fun onFailure(error: String?) {
                                scheduleReconnect(token, "go2rtc SDP chyba: $error")
                            }
                        })
                    }

                    override fun onFailure(error: String?) {
                        scheduleReconnect(token, "go2rtc Offer chyba: $error")
                    }
                })
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (released || manuallyStopped || token != sessionCounter.get()) return
                val msg = runCatching { JSONObject(text) }.getOrNull() ?: return
                when (msg.optString("type")) {
                    "webrtc/answer" -> {
                        val sdp = msg.optString("value")
                        if (sdp.isNotBlank()) {
                            pc.setRemoteDescription(
                                RTCSessionDescription(RTCSdpType.ANSWER, sdp),
                                object : SetSessionDescriptionObserver {
                                    override fun onSuccess() {}
                                    override fun onFailure(error: String?) {}
                                }
                            )
                        }
                    }
                    "webrtc/candidate" -> {
                        val cand = msg.optString("value")
                        if (cand.isNotBlank()) {
                            pc.addIceCandidate(RTCIceCandidate("0", 0, cand))
                        }
                    }
                    "error" -> {
                        scheduleReconnect(token, "go2rtc: ${msg.optString("value", "error")}")
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                scheduleReconnect(token, "go2rtc WS chyba: ${t.message}")
            }
        })
        signalingSocket = ws
    }

    private fun startJanus(pc: RTCPeerConnection, rawUrl: String, token: Int) {
        scheduler.execute {
            if (released || manuallyStopped || token != sessionCounter.get()) return@execute
            try {
                val uri = runCatching { URI(rawUrl) }.getOrNull()
                val baseUrl = if (uri != null) {
                    val port = if (uri.port > 0) ":${uri.port}" else ""
                    "${uri.scheme}://${uri.host}$port${uri.rawPath?.trimEnd('/') ?: "/janus"}"
                } else {
                    rawUrl.substringBefore("?").trimEnd('/')
                }
                val streamId = uri?.rawQuery
                    ?.split("&")
                    ?.firstOrNull { it.startsWith("id=") }
                    ?.substringAfter("=")
                    ?.toLongOrNull() ?: 1L

                fun postJson(u: String, obj: JSONObject): JSONObject {
                    val req = Request.Builder()
                        .url(u)
                        .post(obj.toString().toRequestBody("application/json".toMediaType()))
                        .build()
                    return httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) throw Exception("Janus HTTP ${resp.code}")
                        JSONObject(resp.body?.string() ?: "{}")
                    }
                }

                val createRes = postJson(
                    baseUrl,
                    JSONObject().put("janus", "create").put("transaction", UUID.randomUUID().toString().take(12))
                )
                val sessionId = createRes.optJSONObject("data")?.optLong("id")
                    ?: throw Exception("Janus bez sessionId")
                val sUrl = "$baseUrl/$sessionId"
                janusSessionUrl = sUrl

                val attachRes = postJson(
                    sUrl,
                    JSONObject()
                        .put("janus", "attach")
                        .put("plugin", "janus.plugin.streaming")
                        .put("transaction", UUID.randomUUID().toString().take(12))
                )
                val handleId = attachRes.optJSONObject("data")?.optLong("id")
                    ?: throw Exception("Janus bez handleId")
                val hUrl = "$sUrl/$handleId"
                janusHandleUrl = hUrl

                val watchRes = postJson(
                    hUrl,
                    JSONObject()
                        .put("janus", "message")
                        .put("transaction", UUID.randomUUID().toString().take(12))
                        .put("body", JSONObject().put("request", "watch").put("id", streamId))
                )

                var jsep = watchRes.optJSONObject("jsep")
                var attempts = 0
                while (jsep == null && attempts < 5 && !released && !manuallyStopped && token == sessionCounter.get()) {
                    attempts++
                    val pollReq = Request.Builder().url("$sUrl?maxev=1&_t=${System.currentTimeMillis()}").get().build()
                    val pollJson = httpClient.newCall(pollReq).execute().use { resp ->
                        if (resp.isSuccessful) JSONObject(resp.body?.string() ?: "{}") else JSONObject()
                    }
                    jsep = pollJson.optJSONObject("jsep")
                }

                val offerSdpStr = jsep?.optString("sdp").orEmpty()
                if (offerSdpStr.isBlank()) throw Exception("Janus nevrátil SDP offer")

                pc.setRemoteDescription(RTCSessionDescription(RTCSdpType.OFFER, offerSdpStr), object : SetSessionDescriptionObserver {
                    override fun onSuccess() {
                        if (released || manuallyStopped || token != sessionCounter.get()) return
                        pc.createAnswer(RTCAnswerOptions(), object : CreateSessionDescriptionObserver {
                            override fun onSuccess(sdp: RTCSessionDescription) {
                                if (released || manuallyStopped || token != sessionCounter.get()) return
                                pc.setLocalDescription(sdp, object : SetSessionDescriptionObserver {
                                    override fun onSuccess() {
                                        scheduler.execute {
                                            runCatching {
                                                postJson(
                                                    hUrl,
                                                    JSONObject()
                                                        .put("janus", "message")
                                                        .put("transaction", UUID.randomUUID().toString().take(12))
                                                        .put("body", JSONObject().put("request", "start"))
                                                        .put("jsep", JSONObject().put("type", "answer").put("sdp", sdp.sdp))
                                                )
                                            }.onFailure { err ->
                                                scheduleReconnect(token, "Janus start chyba: ${err.message}")
                                            }
                                        }
                                    }

                                    override fun onFailure(error: String?) {
                                        scheduleReconnect(token, "Janus SDP chyba: $error")
                                    }
                                })
                            }

                            override fun onFailure(error: String?) {
                                scheduleReconnect(token, "Janus Answer chyba: $error")
                            }
                        })
                    }

                    override fun onFailure(error: String?) {
                        scheduleReconnect(token, "Janus Offer chyba: $error")
                    }
                })
            } catch (e: Exception) {
                scheduleReconnect(token, "Janus chyba: ${e.message}")
            }
        }
    }

    private fun startUv4l(pc: RTCPeerConnection, rawUrl: String, token: Int) {
        val wsUrl = deriveUv4lWsUrl(rawUrl)
        val ws = httpClient.newWebSocket(buildWsRequest(wsUrl), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (released || manuallyStopped || token != sessionCounter.get()) {
                    webSocket.close(1000, null)
                    return
                }
                val callMsg = JSONObject()
                    .put("what", "call")
                    .put("options", JSONObject().put("force_hw_vcodec", true).put("vformat", 60))
                    .toString()
                webSocket.send(callMsg)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (released || manuallyStopped || token != sessionCounter.get()) return
                val msg = runCatching { JSONObject(text) }.getOrNull() ?: return
                when (msg.optString("what")) {
                    "offer" -> {
                        val dataStr = msg.optString("data")
                        val offerObj = runCatching { JSONObject(dataStr) }.getOrNull()
                        val sdpStr = offerObj?.optString("sdp") ?: dataStr
                        if (sdpStr.isBlank()) return
                        pc.setRemoteDescription(RTCSessionDescription(RTCSdpType.OFFER, sdpStr), object : SetSessionDescriptionObserver {
                            override fun onSuccess() {
                                pc.createAnswer(RTCAnswerOptions(), object : CreateSessionDescriptionObserver {
                                    override fun onSuccess(sdp: RTCSessionDescription) {
                                        pc.setLocalDescription(sdp, object : SetSessionDescriptionObserver {
                                            override fun onSuccess() {
                                                val ansData = JSONObject()
                                                    .put("type", "answer")
                                                    .put("sdp", sdp.sdp)
                                                    .toString()
                                                webSocket.send(
                                                    JSONObject().put("what", "answer").put("data", ansData).toString()
                                                )
                                            }

                                            override fun onFailure(error: String?) {}
                                        })
                                    }

                                    override fun onFailure(error: String?) {}
                                })
                            }

                            override fun onFailure(error: String?) {}
                        })
                    }
                    "iceCandidate" -> {
                        val candObj = runCatching { JSONObject(msg.optString("data")) }.getOrNull() ?: return
                        val cand = candObj.optString("candidate")
                        if (cand.isNotBlank()) {
                            pc.addIceCandidate(
                                RTCIceCandidate(
                                    candObj.optString("sdpMid", "0"),
                                    candObj.optInt("sdpMLineIndex", 0),
                                    cand
                                )
                            )
                        }
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                scheduleReconnect(token, "UV4L WS chyba: ${t.message}")
            }
        })
        signalingSocket = ws
    }

    @Synchronized
    private fun scheduleReconnect(token: Int, reason: String) {
        if (released || manuallyStopped || token != sessionCounter.get()) return
        onStatus(reason)
        val fails = consecutiveFailures.incrementAndGet()
        if (fails >= 2) {
            onFatalError?.invoke(reason)
        }
        if (reconnectFuture?.isDone == false) return

        reconnectFuture = scheduler.schedule({
            if (!released && !manuallyStopped && token == sessionCounter.get()) {
                val u = lastUrl
                val m = lastMode
                if (!u.isNullOrBlank() && m != null) {
                    connectInternal(u, m)
                }
            }
        }, 3, TimeUnit.SECONDS)
    }

    @Synchronized
    private fun cancelReconnect() {
        reconnectFuture?.cancel(false)
        reconnectFuture = null
    }

    private fun closePeerConnection() {
        runCatching { signalingSocket?.close(1000, null) }
        signalingSocket = null
        janusSessionUrl = null
        janusHandleUrl = null
        runCatching { videoTrack?.removeSink(videoSink) }
        videoTrack = null
        runCatching { peerConnection?.close() }
        peerConnection = null
    }

    fun stop() {
        manuallyStopped = true
        sessionCounter.incrementAndGet()
        cancelReconnect()
        closePeerConnection()
    }

    fun release() {
        released = true
        stop()
        runCatching { factory.dispose() }
        scheduler.shutdownNow()
    }
}
