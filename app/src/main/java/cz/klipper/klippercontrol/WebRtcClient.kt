package cz.klipper.klippercontrol

import android.content.Context
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.webrtc.*
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

enum class WebRtcMode {
    CAMERA_STREAMER, // Crowsnest camera-streamer (/webcam/webrtc)
    WHEP             // go2rtc, MediaMTX (standardní WHEP POST application/sdp)
}

class WebRtcClient(
    context: Context,
    private val renderer: SurfaceViewRenderer,
    private val onStatus: (String) -> Unit
) {
    companion object {
        private val webrtcInitialized = AtomicBoolean(false)

        private fun ensureWebRtcInitialized(appContext: Context) {
            if (webrtcInitialized.compareAndSet(false, true)) {
                PeerConnectionFactory.initialize(
                    PeerConnectionFactory.InitializationOptions.builder(appContext)
                        .createInitializationOptions()
                )
            }
        }
    }

    private val eglBase: EglBase = EglBase.create()
    private val factory: PeerConnectionFactory
    private var peerConnection: PeerConnection? = null
    private var activeVideoTrack: VideoTrack? = null
    private val httpClient = OkHttpClient.Builder()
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

    init {
        ensureWebRtcInitialized(context.applicationContext)
        factory = PeerConnectionFactory.builder()
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglBase.eglBaseContext))
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true))
            .createPeerConnectionFactory()

        renderer.init(eglBase.eglBaseContext, null)
        renderer.setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FIT)
        renderer.setEnableHardwareScaler(true)
    }

    private fun postSerial(task: () -> Unit) {
        if (!scheduler.isShutdown) {
            runCatching { scheduler.execute(task) }
        }
    }

    fun start(url: String, mode: WebRtcMode) {
        if (released) return
        manuallyStopped = false
        lastUrl = url
        lastMode = mode
        val token = sessionCounter.incrementAndGet()
        postSerial {
            if (!released && !manuallyStopped && token == sessionCounter.get()) {
                connectInternal(url, mode, token)
            }
        }
    }

    private fun connectInternal(url: String, mode: WebRtcMode, token: Int) {
        if (released || manuallyStopped || token != sessionCounter.get()) return

        cancelReconnect()
        closePeerConnection()
        onStatus("WebRTC: připojuji...")

        val config = PeerConnection.RTCConfiguration(emptyList()).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }

        val pc = runCatching {
            factory.createPeerConnection(config, object : PeerConnection.Observer {
                override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                    if (released || manuallyStopped || token != sessionCounter.get()) return
                    val stateName = state?.name ?: "UNKNOWN"
                    onStatus("WebRTC: $stateName")

                    when (state) {
                        PeerConnection.IceConnectionState.CONNECTED,
                        PeerConnection.IceConnectionState.COMPLETED -> cancelReconnect()

                        PeerConnection.IceConnectionState.FAILED,
                        PeerConnection.IceConnectionState.DISCONNECTED,
                        PeerConnection.IceConnectionState.CLOSED -> {
                            scheduleReconnect(token, "WebRTC: $stateName (obnovuji...)")
                        }
                        else -> Unit
                    }
                }

                override fun onTrack(transceiver: RtpTransceiver?) {
                    if (released || token != sessionCounter.get()) return
                    val track = transceiver?.receiver?.track()
                    if (track is VideoTrack) {
                        postSerial {
                            if (!released && token == sessionCounter.get()) {
                                runCatching { activeVideoTrack?.removeSink(renderer) }
                                activeVideoTrack = track
                                runCatching { track.addSink(renderer) }
                            }
                        }
                    }
                }

                override fun onSignalingChange(p0: PeerConnection.SignalingState?) {}
                override fun onIceConnectionReceivingChange(p0: Boolean) {}
                override fun onIceGatheringChange(p0: PeerConnection.IceGatheringState?) {}
                override fun onIceCandidate(p0: IceCandidate?) {}
                override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) {}
                override fun onAddStream(p0: MediaStream?) {}
                override fun onRemoveStream(p0: MediaStream?) {}
                override fun onDataChannel(p0: DataChannel?) {}
                override fun onRenegotiationNeeded() {}
                override fun onAddTrack(p0: RtpReceiver?, p1: Array<out MediaStream>?) {}
            })
        }.getOrNull() ?: run {
            scheduleReconnect(token, "WebRTC: chyba PeerConnection (obnovuji...)")
            return
        }
        peerConnection = pc

        when (mode) {
            WebRtcMode.CAMERA_STREAMER -> startCameraStreamer(pc, url, token)
            WebRtcMode.WHEP -> startWhep(pc, url, token)
        }
    }

    private fun startCameraStreamer(pc: PeerConnection, url: String, token: Int) {
        postSerial {
            if (released || manuallyStopped || token != sessionCounter.get()) return@postSerial
            try {
                val reqBody = JSONObject().put("type", "request").toString()
                    .toRequestBody("application/json".toMediaType())
                val req = Request.Builder().url(url).post(reqBody).build()
                val respStr = httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw Exception("HTTP ${resp.code}")
                    resp.body?.string() ?: throw Exception("Prázdná odpověď")
                }

                if (released || manuallyStopped || token != sessionCounter.get()) return@postSerial

                val offerJson = JSONObject(respStr)
                if (!offerJson.has("sdp")) {
                    scheduleReconnect(token, "Bez SDP ($url): ${respStr.take(160)}")
                    return@postSerial
                }
                val sessionId = offerJson.opt("id")
                val offerSdp = SessionDescription(
                    SessionDescription.Type.OFFER,
                    offerJson.getString("sdp")
                )

                pc.setRemoteDescription(object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                        if (released || manuallyStopped || token != sessionCounter.get()) return
                        pc.createAnswer(object : SimpleSdpObserver() {
                            override fun onCreateSuccess(sdp: SessionDescription) {
                                if (released || manuallyStopped || token != sessionCounter.get()) return
                                pc.setLocalDescription(object : SimpleSdpObserver() {
                                    override fun onSetSuccess() {
                                        postSerial {
                                            if (released || manuallyStopped || token != sessionCounter.get()) return@postSerial
                                            try {
                                                val ansJson = JSONObject().apply {
                                                    put("type", "answer")
                                                    put("id", sessionId)
                                                    put("sdp", sdp.description)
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

                                    override fun onSetFailure(error: String?) {
                                        scheduleReconnect(token, "WebRTC SDP chyba: $error")
                                    }
                                }, sdp)
                            }

                            override fun onCreateFailure(error: String?) {
                                scheduleReconnect(token, "WebRTC Answer chyba: $error")
                            }
                        }, MediaConstraints())
                    }

                    override fun onSetFailure(error: String?) {
                        scheduleReconnect(token, "WebRTC Offer chyba: $error")
                    }
                }, offerSdp)
            } catch (e: Exception) {
                scheduleReconnect(token, "WebRTC chyba: ${e.message}")
            }
        }
    }

    private fun startWhep(pc: PeerConnection, url: String, token: Int) {
        pc.addTransceiver(
            MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO,
            RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY)
        )
        pc.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(sdp: SessionDescription) {
                if (released || manuallyStopped || token != sessionCounter.get()) return
                pc.setLocalDescription(object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                        postSerial {
                            if (released || manuallyStopped || token != sessionCounter.get()) return@postSerial
                            try {
                                val req = Request.Builder()
                                    .url(url)
                                    .post(sdp.description.toRequestBody("application/sdp".toMediaType()))
                                    .build()
                                val answerSdp = httpClient.newCall(req).execute().use { resp ->
                                    if (!resp.isSuccessful) throw Exception("HTTP ${resp.code}")
                                    resp.body?.string() ?: throw Exception("Prázdný SDP answer")
                                }
                                if (released || manuallyStopped || token != sessionCounter.get()) return@postSerial
                                pc.setRemoteDescription(
                                    object : SimpleSdpObserver() {
                                        override fun onSetFailure(error: String?) {
                                            scheduleReconnect(token, "WHEP SDP chyba: $error")
                                        }
                                    },
                                    SessionDescription(SessionDescription.Type.ANSWER, answerSdp)
                                )
                            } catch (e: Exception) {
                                scheduleReconnect(token, "WHEP chyba: ${e.message}")
                            }
                        }
                    }

                    override fun onSetFailure(error: String?) {
                        scheduleReconnect(token, "WHEP SDP chyba: $error")
                    }
                }, sdp)
            }

            override fun onCreateFailure(error: String?) {
                scheduleReconnect(token, "WHEP Offer chyba: $error")
            }
        }, MediaConstraints())
    }

    @Synchronized
    private fun scheduleReconnect(token: Int, reason: String) {
        if (released || manuallyStopped || token != sessionCounter.get() || scheduler.isShutdown) return
        onStatus(reason)
        if (reconnectFuture?.isDone == false) return

        reconnectFuture = runCatching {
            scheduler.schedule({
                if (!released && !manuallyStopped && token == sessionCounter.get()) {
                    val u = lastUrl
                    val m = lastMode
                    if (!u.isNullOrBlank() && m != null) {
                        connectInternal(u, m, token)
                    }
                }
            }, 3, TimeUnit.SECONDS)
        }.getOrNull()
    }

    @Synchronized
    private fun cancelReconnect() {
        reconnectFuture?.cancel(false)
        reconnectFuture = null
    }

    private fun closePeerConnection() {
        runCatching { activeVideoTrack?.removeSink(renderer) }
        activeVideoTrack = null
        val pc = peerConnection
        peerConnection = null
        if (pc != null) {
            runCatching { pc.close() }
            runCatching { pc.dispose() }
        }
    }

    fun stop() {
        manuallyStopped = true
        sessionCounter.incrementAndGet()
        cancelReconnect()
        postSerial {
            closePeerConnection()
        }
    }

    fun release() {
        if (released) return
        released = true
        manuallyStopped = true
        sessionCounter.incrementAndGet()
        cancelReconnect()
        postSerial {
            closePeerConnection()
            runCatching { renderer.release() }
            runCatching { factory.dispose() }
            runCatching { eglBase.release() }
            scheduler.shutdown()
        }
    }
}

open class SimpleSdpObserver : SdpObserver {
    override fun onCreateSuccess(sdp: SessionDescription) {}
    override fun onSetSuccess() {}
    override fun onCreateFailure(error: String?) {}
    override fun onSetFailure(error: String?) {}
}
