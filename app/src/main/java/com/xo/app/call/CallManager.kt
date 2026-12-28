package com.xo.app.call

import android.content.Context
import android.media.AudioManager
import com.xo.app.data.FirebaseRestClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import kotlin.coroutines.resume

class CallManager(
    context: Context,
    private val onError: (String) -> Unit,
    private val onStateChanged: (active: Boolean, connected: Boolean) -> Unit
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var signalingJob: Job? = null

    private val seenCandidateKeys = mutableSetOf<String>()
    private var remoteDescSet = false
    private var isCaller = false

    @Volatile
    var isCallActive: Boolean = false
        private set

    @Volatile
    var isMuted: Boolean = false
        private set

    @Volatile
    var isSpeakerOn: Boolean = false
        private set

    companion object {
        @Volatile
        private var factoryInitialized = false

        private fun ensureInitialized(context: Context) {
            if (factoryInitialized) return
            synchronized(this) {
                if (factoryInitialized) return
                PeerConnectionFactory.initialize(
                    PeerConnectionFactory.InitializationOptions.builder(context)
                        .setEnableInternalTracer(false)
                        .createInitializationOptions()
                )
                factoryInitialized = true
            }
        }
    }

    private fun getOrCreateFactory(): PeerConnectionFactory {
        factory?.let { return it }
        ensureInitialized(appContext)
        val created = PeerConnectionFactory.builder().createPeerConnectionFactory()
        factory = created
        return created
    }

    private fun setupAudioManager(speaker: Boolean) {
        audioManager?.mode = AudioManager.MODE_IN_COMMUNICATION
        audioManager?.isSpeakerphoneOn = speaker
    }

    private fun buildPeerConnection(roomId: String, callerRole: Boolean): PeerConnection? {
        val f = getOrCreateFactory()
        val iceServers = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer()
        )
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }
        val pc = f.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate?) {
                candidate ?: return
                val candJson = JSONObject().apply {
                    put("sdpMid", candidate.sdpMid ?: "")
                    put("sdpMLineIndex", candidate.sdpMLineIndex)
                    put("candidate", candidate.sdp)
                }
                scope.launch {
                    FirebaseRestClient.pushRtcCandidate(roomId, callerRole, candJson)
                }
            }

            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                if (state == PeerConnection.IceConnectionState.CONNECTED ||
                    state == PeerConnection.IceConnectionState.COMPLETED
                ) {
                    onStateChanged(true, true)
                } else if (state == PeerConnection.IceConnectionState.FAILED ||
                    state == PeerConnection.IceConnectionState.CLOSED
                ) {
                    onStateChanged(isCallActive, false)
                }
            }

            override fun onSignalingChange(p0: PeerConnection.SignalingState?) {}
            override fun onIceConnectionReceivingChange(p0: Boolean) {}
            override fun onIceGatheringChange(p0: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) {}
            override fun onAddStream(p0: MediaStream?) {}
            override fun onRemoveStream(p0: MediaStream?) {}
            override fun onDataChannel(p0: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {}
        }) ?: return null

        val source = f.createAudioSource(MediaConstraints())
        val track = f.createAudioTrack("ARDAMSa0", source).apply {
            setEnabled(!isMuted)
        }
        audioSource = source
        localAudioTrack = track
        pc.addTrack(track, listOf("ARDAMS"))
        return pc
    }

    fun startOutgoingCall(roomId: String, fromUid: String, fromName: String) {
        scope.launch {
            try {
                cleanupInternal()
                isCaller = true
                isCallActive = true
                remoteDescSet = false
                seenCandidateKeys.clear()
                setupAudioManager(isSpeakerOn)
                onStateChanged(true, false)

                val pc = buildPeerConnection(roomId, true)
                if (pc == null) {
                    onError("WebRTC PeerConnection init failed")
                    endCall(roomId, clearFirebase = true)
                    return@launch
                }
                peerConnection = pc

                val offer = createOfferSuspend(pc)
                if (offer == null) {
                    onError("Failed to create WebRTC offer")
                    endCall(roomId, clearFirebase = true)
                    return@launch
                }
                if (!setLocalDescriptionSuspend(pc, offer)) {
                    onError("Failed to set local SDP offer")
                    endCall(roomId, clearFirebase = true)
                    return@launch
                }

                val offerJson = JSONObject().apply {
                    put("type", offer.type.canonicalForm())
                    put("sdp", offer.description)
                }
                if (!FirebaseRestClient.putRtcOffer(roomId, offerJson)) {
                    onError(FirebaseRestClient.lastError ?: "Failed to upload WebRTC offer")
                    endCall(roomId, clearFirebase = true)
                    return@launch
                }
                if (!FirebaseRestClient.startCallSignal(fromUid, fromName, roomId)) {
                    onError(FirebaseRestClient.lastError ?: "Failed to start call signal")
                    endCall(roomId, clearFirebase = true)
                    return@launch
                }

                startSignalingPolling(roomId, waitForAnswer = true)
            } catch (e: Exception) {
                onError(e.localizedMessage ?: e.javaClass.simpleName)
                endCall(roomId, clearFirebase = true)
            }
        }
    }

    fun acceptIncomingCall(roomId: String) {
        scope.launch {
            try {
                cleanupInternal()
                isCaller = false
                isCallActive = true
                remoteDescSet = false
                seenCandidateKeys.clear()
                setupAudioManager(isSpeakerOn)
                onStateChanged(true, false)

                val offerJson = FirebaseRestClient.getRtcOffer(roomId)
                if (offerJson == null) {
                    onError(FirebaseRestClient.lastError ?: "No WebRTC offer found")
                    endCall(roomId, clearFirebase = true)
                    return@launch
                }

                val pc = buildPeerConnection(roomId, false)
                if (pc == null) {
                    onError("WebRTC PeerConnection init failed")
                    endCall(roomId, clearFirebase = true)
                    return@launch
                }
                peerConnection = pc

                val offerSdp = SessionDescription(
                    SessionDescription.Type.fromCanonicalForm(offerJson.optString("type", "offer")),
                    offerJson.optString("sdp", "")
                )
                if (!setRemoteDescriptionSuspend(pc, offerSdp)) {
                    onError("Failed to set remote SDP offer")
                    endCall(roomId, clearFirebase = true)
                    return@launch
                }
                remoteDescSet = true

                val answer = createAnswerSuspend(pc)
                if (answer == null || !setLocalDescriptionSuspend(pc, answer)) {
                    onError("Failed to create/set WebRTC answer")
                    endCall(roomId, clearFirebase = true)
                    return@launch
                }

                val answerJson = JSONObject().apply {
                    put("type", answer.type.canonicalForm())
                    put("sdp", answer.description)
                }
                if (!FirebaseRestClient.putRtcAnswer(roomId, answerJson)) {
                    onError(FirebaseRestClient.lastError ?: "Failed to upload WebRTC answer")
                    endCall(roomId, clearFirebase = true)
                    return@launch
                }
                FirebaseRestClient.updateCallStatus(roomId, "active")

                startSignalingPolling(roomId, waitForAnswer = false)
            } catch (e: Exception) {
                onError(e.localizedMessage ?: e.javaClass.simpleName)
                endCall(roomId, clearFirebase = true)
            }
        }
    }

    private fun startSignalingPolling(roomId: String, waitForAnswer: Boolean) {
        signalingJob?.cancel()
        signalingJob = scope.launch {
            while (isActive && isCallActive) {
                val pc = peerConnection ?: break
                if (waitForAnswer && !remoteDescSet) {
                    val ansJson = FirebaseRestClient.getRtcAnswer(roomId)
                    if (ansJson != null && ansJson.optString("sdp").isNotEmpty()) {
                        val ansSdp = SessionDescription(
                            SessionDescription.Type.fromCanonicalForm(ansJson.optString("type", "answer")),
                            ansJson.optString("sdp", "")
                        )
                        if (setRemoteDescriptionSuspend(pc, ansSdp)) {
                            remoteDescSet = true
                        }
                    }
                }
                if (remoteDescSet) {
                    val remoteCands = FirebaseRestClient.fetchRtcCandidates(roomId, fromCaller = !isCaller)
                    remoteCands.forEach { (key, obj) ->
                        if (seenCandidateKeys.add(key)) {
                            val sdpMid = obj.optString("sdpMid", "")
                            val sdpMLineIndex = obj.optInt("sdpMLineIndex", 0)
                            val candidate = obj.optString("candidate", "")
                            if (candidate.isNotEmpty()) {
                                pc.addIceCandidate(IceCandidate(sdpMid, sdpMLineIndex, candidate))
                            }
                        }
                    }
                }
                delay(1_200L)
            }
        }
    }

    fun setMuted(muted: Boolean) {
        isMuted = muted
        localAudioTrack?.setEnabled(!muted)
    }

    fun setSpeaker(enabled: Boolean) {
        isSpeakerOn = enabled
        audioManager?.isSpeakerphoneOn = enabled
    }

    fun endCall(roomId: String, clearFirebase: Boolean = true) {
        scope.launch {
            cleanupInternal()
            if (clearFirebase) {
                FirebaseRestClient.endCallSignal(roomId)
            }
            onStateChanged(false, false)
        }
    }

    fun dispose() {
        scope.launch {
            cleanupInternal()
            try {
                factory?.dispose()
            } catch (_: Exception) {
            }
            factory = null
        }
    }

    private fun cleanupInternal() {
        signalingJob?.cancel()
        signalingJob = null
        isCallActive = false
        remoteDescSet = false
        isMuted = false
        isSpeakerOn = false
        try {
            localAudioTrack?.setEnabled(false)
            localAudioTrack?.dispose()
        } catch (_: Exception) {
        }
        localAudioTrack = null
        try {
            audioSource?.dispose()
        } catch (_: Exception) {
        }
        audioSource = null
        try {
            peerConnection?.close()
            peerConnection?.dispose()
        } catch (_: Exception) {
        }
        peerConnection = null
        try {
            audioManager?.isSpeakerphoneOn = false
            audioManager?.mode = AudioManager.MODE_NORMAL
        } catch (_: Exception) {
        }
    }

    private suspend fun createOfferSuspend(pc: PeerConnection): SessionDescription? =
        suspendCancellableCoroutine { cont ->
            pc.createOffer(object : SdpObserver {
                override fun onCreateSuccess(sdp: SessionDescription?) {
                    if (cont.isActive) cont.resume(sdp)
                }
                override fun onCreateFailure(err: String?) {
                    if (cont.isActive) cont.resume(null)
                }
                override fun onSetSuccess() {}
                override fun onSetFailure(p0: String?) {}
            }, MediaConstraints())
        }

    private suspend fun createAnswerSuspend(pc: PeerConnection): SessionDescription? =
        suspendCancellableCoroutine { cont ->
            pc.createAnswer(object : SdpObserver {
                override fun onCreateSuccess(sdp: SessionDescription?) {
                    if (cont.isActive) cont.resume(sdp)
                }
                override fun onCreateFailure(err: String?) {
                    if (cont.isActive) cont.resume(null)
                }
                override fun onSetSuccess() {}
                override fun onSetFailure(p0: String?) {}
            }, MediaConstraints())
        }

    private suspend fun setLocalDescriptionSuspend(pc: PeerConnection, sdp: SessionDescription): Boolean =
        suspendCancellableCoroutine { cont ->
            pc.setLocalDescription(object : SdpObserver {
                override fun onSetSuccess() {
                    if (cont.isActive) cont.resume(true)
                }
                override fun onSetFailure(err: String?) {
                    if (cont.isActive) cont.resume(false)
                }
                override fun onCreateSuccess(p0: SessionDescription?) {}
                override fun onCreateFailure(p0: String?) {}
            }, sdp)
        }

    private suspend fun setRemoteDescriptionSuspend(pc: PeerConnection, sdp: SessionDescription): Boolean =
        suspendCancellableCoroutine { cont ->
            pc.setRemoteDescription(object : SdpObserver {
                override fun onSetSuccess() {
                    if (cont.isActive) cont.resume(true)
                }
                override fun onSetFailure(err: String?) {
                    if (cont.isActive) cont.resume(false)
                }
                override fun onCreateSuccess(p0: SessionDescription?) {}
                override fun onCreateFailure(p0: String?) {}
            }, sdp)
        }
}
