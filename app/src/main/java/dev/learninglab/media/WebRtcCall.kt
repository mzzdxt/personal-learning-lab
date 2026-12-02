package dev.learninglab.media

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import org.json.JSONObject
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera1Enumerator
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.IceCandidateErrorEvent
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RTCStatsReport
import org.webrtc.RendererCommon
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack

internal class WebRtcCall(
    private val context: Context,
    private val localView: SurfaceViewRenderer,
    private val remoteView: SurfaceViewRenderer,
    endpoint: String,
    private val relayOnly: Boolean,
    private val status: (String) -> Unit,
    private val stats: (String) -> Unit,
    private val ended: (String) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private val signaling = SignalClient(
        endpoint,
        onJoined = ::onJoined,
        onSignal = { signal ->
            runCatching { receive(signal) }.onFailure { fail("无法处理信令消息。") }
        },
        onFailure = { fail("信令连接失败：$it") },
    )
    private var closed = false
    private var egl: EglBase? = null
    private var factory: PeerConnectionFactory? = null
    private var peer: PeerConnection? = null
    private var capturer: CameraVideoCapturer? = null
    private var helper: SurfaceTextureHelper? = null
    private var videoSource: VideoSource? = null
    private var audioSource: AudioSource? = null
    private var localVideo: VideoTrack? = null
    private var localAudio: AudioTrack? = null
    private var remoteVideo: VideoTrack? = null
    private var previousAudioMode: Int? = null
    private var reportedPath: String? = null
    private val qualityTracker = RtcQualityTracker()
    private var offerer = false
    private var offerStarted = false
    private var hasRemoteDescription = false
    private val remoteCandidates = mutableListOf<IceCandidate>()
    private val audioManager = checkNotNull(context.getSystemService(AudioManager::class.java))
    private val statsTick = object : Runnable {
        override fun run() {
            peer?.getStats { report -> onMain { reportMedia(report) } }
            if (!closed) main.postDelayed(this, 2_000L)
        }
    }

    fun start(room: String) {
        signaling.join(room, relayOnly)
    }

    private fun onJoined(joined: JSONObject) {
        try {
            val role = joined.getString("role")
            offerer = role == "offerer"
            val turn = if (relayOnly) joined.getJSONObject("turn") else null
            val iceServers = if (turn != null) {
                listOf(PeerConnection.IceServer.builder(turn.getString("url"))
                    .setUsername(turn.getString("username"))
                    .setPassword(turn.getString("password"))
                    .createIceServer())
            } else {
                emptyList()
            }
            initializeFactory(context)
            val eglBase = EglBase.create().also { egl = it }
            val eglContext = eglBase.eglBaseContext
            localView.init(eglContext, rendererEvents("local"))
            localView.setMirror(true)
            remoteView.init(eglContext, rendererEvents("remote"))
            val rtcFactory = PeerConnectionFactory.builder()
                .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglContext, true, true))
                .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglContext))
                .createPeerConnectionFactory().also { factory = it }
            val config = PeerConnection.RTCConfiguration(iceServers).apply {
                if (relayOnly) iceTransportsType = PeerConnection.IceTransportsType.RELAY
                sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            }
            val connection = checkNotNull(rtcFactory.createPeerConnection(config, observer()))
                .also { peer = it }
            previousAudioMode = audioManager.mode
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            openCamera(rtcFactory, eglContext, connection)
            val microphone = rtcFactory.createAudioSource(MediaConstraints()).also { audioSource = it }
            val audio = rtcFactory.createAudioTrack("microphone", microphone).also { localAudio = it }
            checkNotNull(connection.addTrack(audio, listOf("local")))
            Log.i(TAG, "joined role=$role")
            status(if (offerer) "等待另一端加入…" else "已入房，等待 Offer…")
        } catch (error: Exception) {
            fail(error.message ?: "无法启动相机或 WebRTC。")
        }
    }

    fun close() {
        if (closed) return
        closed = true
        main.removeCallbacksAndMessages(null)
        signaling.close()
        remoteVideo?.removeSink(remoteView)
        localVideo?.removeSink(localView)
        capturer?.let { camera ->
            runCatching { camera.stopCapture() }
            camera.dispose()
        }
        peer?.close()
        peer?.dispose()
        localVideo?.dispose()
        localAudio?.dispose()
        videoSource?.dispose()
        audioSource?.dispose()
        helper?.dispose()
        localView.release()
        remoteView.release()
        factory?.dispose()
        egl?.release()
        previousAudioMode?.let { audioManager.mode = it }
    }

    private fun openCamera(
        rtcFactory: PeerConnectionFactory,
        eglContext: EglBase.Context,
        connection: PeerConnection,
    ) {
        val cameras = if (Camera2Enumerator.isSupported(context)) Camera2Enumerator(context) else Camera1Enumerator(true)
        val names = cameras.deviceNames
        val name = names.firstOrNull(cameras::isFrontFacing) ?: names.firstOrNull() ?: error("没有可用相机。")
        val events = object : CameraVideoCapturer.CameraEventsHandler {
            override fun onCameraError(error: String) = onMain { fail("相机错误：$error") }
            override fun onCameraDisconnected() = onMain { fail("相机连接已中断。") }
            override fun onCameraFreezed(error: String) = onMain { fail("相机未能持续提供画面。") }
            override fun onCameraOpening(name: String) = Unit
            override fun onFirstFrameAvailable() = Unit
            override fun onCameraClosed() = Unit
        }
        val camera = checkNotNull(cameras.createCapturer(name, events)).also { capturer = it }
        val texture = checkNotNull(SurfaceTextureHelper.create("MediaLabCapture", eglContext)).also { helper = it }
        val source = rtcFactory.createVideoSource(false).also { videoSource = it }
        camera.initialize(texture, context, source.capturerObserver)
        val track = rtcFactory.createVideoTrack("camera", source).also { localVideo = it }
        track.addSink(localView)
        checkNotNull(connection.addTrack(track, listOf("local")))
        camera.startCapture(320, 240, 15)
    }

    private fun receive(signal: JSONObject) {
        when (signal.getString("type")) {
            "ready" -> if (offerer && !offerStarted) {
                offerStarted = true
                peer?.createOffer(description(create = ::setLocal), MediaConstraints())
            }
            "offer" -> setRemote(SessionDescription.Type.OFFER, signal.getString("sdp"))
            "answer" -> setRemote(SessionDescription.Type.ANSWER, signal.getString("sdp"))
            "ice" -> {
                val mid = if (signal.isNull("mid")) null else signal.getString("mid")
                val candidate = IceCandidate(mid, signal.getInt("index"), signal.getString("candidate"))
                if (hasRemoteDescription) addCandidate(candidate) else remoteCandidates.add(candidate)
            }
            "hangup" -> {
                Log.i(TAG, "peer_left")
                ended("对端已挂断。")
            }
        }
    }

    private fun setLocal(sdp: SessionDescription) {
        peer?.setLocalDescription(description(set = {
            signaling.send(JSONObject().put("type", sdp.type.canonicalForm()).put("sdp", sdp.description))
            Log.i(TAG, "sent_${sdp.type.canonicalForm()}")
        }), sdp)
    }

    private fun setRemote(type: SessionDescription.Type, sdp: String) {
        peer?.setRemoteDescription(description(set = {
            hasRemoteDescription = true
            remoteCandidates.forEach(::addCandidate)
            remoteCandidates.clear()
            Log.i(TAG, "received_${type.canonicalForm()}")
            if (type == SessionDescription.Type.OFFER) {
                peer?.createAnswer(description(create = ::setLocal), MediaConstraints())
            }
        }), SessionDescription(type, sdp))
    }

    private fun logCandidate(side: String, candidate: IceCandidate) {
        val type = CANDIDATE_TYPE.find(candidate.sdp)?.groupValues?.get(1) ?: "unknown"
        Log.i(TAG, "candidate side=$side type=$type")
    }

    private fun addCandidate(candidate: IceCandidate) {
        logCandidate("remote", candidate)
        if (peer?.addIceCandidate(candidate) == false) {
            Log.w(TAG, "candidate_rejected")
        }
    }

    private fun observer() = object : PeerConnection.Observer {
        override fun onConnectionChange(state: PeerConnection.PeerConnectionState) {
            onMain {
                Log.i(TAG, "connection=${state.name}")
                when (state) {
                    PeerConnection.PeerConnectionState.CONNECTED -> {
                        status("通话已连接。")
                        main.removeCallbacks(statsTick)
                        main.post(statsTick)
                    }
                    PeerConnection.PeerConnectionState.CONNECTING -> status("正在建立媒体连接…")
                    PeerConnection.PeerConnectionState.DISCONNECTED -> status("媒体连接暂时中断。")
                    PeerConnection.PeerConnectionState.FAILED -> fail("媒体连接失败。")
                    else -> Unit
                }
            }
        }

        override fun onTrack(transceiver: RtpTransceiver) {
            val track = transceiver.receiver.track()
            onMain {
                Log.i(TAG, "remote_track=${track?.kind()}")
                if (track is VideoTrack) {
                    remoteVideo?.removeSink(remoteView)
                    remoteVideo = track
                    track.addSink(remoteView)
                }
            }
        }

        override fun onIceCandidate(candidate: IceCandidate) {
            onMain {
                logCandidate("local", candidate)
                signaling.send(JSONObject()
                    .put("type", "ice")
                    .put("mid", candidate.sdpMid ?: JSONObject.NULL)
                    .put("index", candidate.sdpMLineIndex)
                    .put("candidate", candidate.sdp))
            }
        }

        override fun onIceCandidateError(event: IceCandidateErrorEvent) {
            onMain { Log.w(TAG, "ice_candidate_error code=${event.errorCode}") }
        }

        override fun onSignalingChange(state: PeerConnection.SignalingState) = Unit
        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) = Unit
        override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) = Unit
        override fun onIceCandidatesRemoved(candidates: Array<IceCandidate>) = Unit
        override fun onAddStream(stream: MediaStream) = Unit
        override fun onRemoveStream(stream: MediaStream) = Unit
        override fun onDataChannel(channel: DataChannel) = Unit
        override fun onRenegotiationNeeded() = Unit
    }

    private fun description(
        create: (SessionDescription) -> Unit = {},
        set: () -> Unit = {},
    ) = object : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription) = onMain { create(sdp) }
        override fun onSetSuccess() = onMain(set)
        override fun onCreateFailure(error: String) = onMain { fail("生成 SDP 失败：$error") }
        override fun onSetFailure(error: String) = onMain { fail("应用 SDP 失败：$error") }
    }

    private fun rendererEvents(side: String) = object : RendererCommon.RendererEvents {
        override fun onFirstFrameRendered() {
            Log.i(TAG, "render_first_frame side=$side")
        }
        override fun onFrameResolutionChanged(width: Int, height: Int, rotation: Int) = Unit
    }

    private fun reportMedia(report: RTCStatsReport) {
        fun bytes(type: String, kind: String, key: String) = report.statsMap.values
            .filter { it.type == type && (it.members["kind"] ?: it.members["mediaType"]) == kind }
            .sumOf { (it.members[key] as? Number)?.toLong() ?: 0L }
        val inAudio = bytes("inbound-rtp", "audio", "bytesReceived")
        val inVideo = bytes("inbound-rtp", "video", "bytesReceived")
        val outAudio = bytes("outbound-rtp", "audio", "bytesSent")
        val outVideo = bytes("outbound-rtp", "video", "bytesSent")
        Log.i(TAG, "media in_audio=$inAudio out_audio=$outAudio in_video=$inVideo out_video=$outVideo")
        val selected = report.selectedIcePath()
        val route = selected?.description
        if (selected != null && route != reportedPath) {
            reportedPath = route
            Log.i(TAG, "ice_selected local=${selected.localType} remote=${selected.remoteType} protocol=${selected.protocol}")
        }
        val quality = qualityTracker.sample(report, selected)
        Log.i(TAG, quality.logLine())
        stats("接收 · 音频 $inAudio B / 视频 $inVideo B\n发送 · 音频 $outAudio B / 视频 $outVideo B" +
            "\nICE · ${route ?: "正在确认候选对"}\n${quality.label()}")
    }

    private fun onMain(action: () -> Unit) {
        main.post { if (!closed) action() }
    }

    private fun fail(reason: String) {
        Log.w(TAG, reason)
        ended(reason)
    }

    private companion object {
        const val TAG = "MediaLabCall"
        val CANDIDATE_TYPE = Regex(" typ ([a-z]+)(?: |$)")
        var initialized = false

        fun initializeFactory(context: Context) {
            if (initialized) return
            PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions())
            initialized = true
        }
    }
}
