package cz.klipper.klippercontrol

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import dev.onvoid.webrtc.*
import dev.onvoid.webrtc.media.MediaType
import dev.onvoid.webrtc.media.FourCC
import dev.onvoid.webrtc.media.video.VideoBufferConverter
import dev.onvoid.webrtc.media.video.VideoFrame
import dev.onvoid.webrtc.media.video.VideoTrack
import dev.onvoid.webrtc.media.video.VideoTrackSink
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image as SkiaImage
import org.jetbrains.skia.ImageInfo
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import dev.onvoid.webrtc.media.video.CustomVideoSource

class DesktopWebRtcClient(
    private val onFrame: (ImageBitmap) -> Unit,
    private val onStatus: (String) -> Unit
) {
    private val factory = PeerConnectionFactory()
    private var peerConnection: RTCPeerConnection? = null
    private var videoTrack: VideoTrack? = null

    @Volatile private var authToken: String = ""

    private val httpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val req = chain.request()
            val token = authToken
            if (req.url.isHttps && token.isNotBlank()) {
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
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.SECONDS)
        .build()

    private val scheduler = Executors.newSingleThreadScheduledExecutor()
    private val sessionCounter = AtomicInteger(0)

    @Volatile private var released = false
    @Volatile private var manuallyStopped = false
    @Volatile private var lastUrl: String? = null
    @Volatile private var lastMode: WebRtcMode? = null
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
        connectInternal(url, mode)
    }

    private fun connectInternal(url: String, mode: WebRtcMode) {
        if (released || manuallyStopped) return

        cancelReconnect()
        val token = sessionCounter.incrementAndGet()
        closePeerConnection()
        onStatus("WebRTC: připojuji...")

        val config = RTCConfiguration()
        val pc = factory.createPeerConnection(config, object : PeerConnectionObserver {
            override fun onIceConnectionChange(state: RTCIceConnectionState?) {
                if (released || manuallyStopped || token != sessionCounter.get()) return
                val stateName = state?.name ?: "UNKNOWN"
                onStatus("WebRTC: $stateName")

                when (state) {
                    RTCIceConnectionState.CONNECTED,
                    RTCIceConnectionState.COMPLETED -> cancelReconnect()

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

            override fun onIceCandidate(candidate: RTCIceCandidate?) {}
        })

        peerConnection = pc

        when (mode) {
            WebRtcMode.CAMERA_STREAMER -> startCameraStreamer(pc, url, token)
            WebRtcMode.WHEP -> startWhep(pc, url, token)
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

    private fun startWhep(pc: RTCPeerConnection, url: String, token: Int) {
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
                                scheduleReconnect(token, "WHEP chyba: ${e.message}")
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

    @Synchronized
    private fun scheduleReconnect(token: Int, reason: String) {
        if (released || manuallyStopped || token != sessionCounter.get()) return
        onStatus(reason)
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