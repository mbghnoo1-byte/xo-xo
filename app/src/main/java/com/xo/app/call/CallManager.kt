package com.xo.app.call

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import androidx.core.content.ContextCompat
import com.xo.app.data.FirebaseRestClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
import java.util.UUID
import kotlin.coroutines.resume

enum class CallState {
    IDLE,
    RINGING,
    CONNECTING,
    CONNECTED
}

data class TurnServerConfig(
    val urls: List<String>,
    val username: String,
    val credential: String
)

class CallManager(
    context: Context,
    private val isArabic: Boolean = true,
    private val isStealthAdmin: Boolean = false,
    private val onError: (String) -> Unit,
    private val onStateChanged: (state: CallState, callId: String?) -> Unit
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val webrtcMutex = Mutex()

    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var signalingJob: Job? = null
    private var connectTimeoutJob: Job? = null

    private val seenCandidateKeys = mutableSetOf<String>()
    private val pendingIceCandidates = mutableListOf<IceCandidate>()
    private var remoteDescSet = false
    private var isCaller = false

    // Configurable TURN servers for 4G/5G Symmetric NAT traversal
    @Volatile
    var turnServers: List<TurnServerConfig> = DEFAULT_TURN_SERVERS

    @Volatile
    var callState: CallState = CallState.IDLE
        private set

    @Volatile
    var currentCallId: String? = null
        private set

    val isCallActive: Boolean
        get() = callState != CallState.IDLE

    @Volatile
    var isMuted: Boolean = false
        private set

    @Volatile
    var isSpeakerOn: Boolean = false
        private set

    companion object {
        private const val CONNECT_TIMEOUT_MS = 25_000L

        // Clean TURN configuration structure (replace/populate credentials for production relay)
        val DEFAULT_TURN_SERVERS: List<TurnServerConfig> = listOf(
            // Example structure:
            // TurnServerConfig(
            //     urls = listOf("turn:turn.example.com:3478?transport=udp", "turn:turn.example.com:3478?transport=tcp"),
            //     username = "xo_turn_user",
            //     credential = "xo_turn_pass"
            // )
        )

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

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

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

    private fun buildIceServers(): List<PeerConnection.IceServer> {
        val servers = mutableListOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer()
        )
        turnServers.forEach { turn ->
            if (turn.urls.isNotEmpty() && turn.username.isNotBlank()) {
                servers.add(
                    PeerConnection.IceServer.builder(turn.urls)
                        .setUsername(turn.username)
                        .setCredential(turn.credential)
                        .createIceServer()
                )
            }
        }
        return servers
    }

    private fun buildPeerConnection(roomId: String, callId: String, callerRole: Boolean): PeerConnection? {
        val f = getOrCreateFactory()
        val rtcConfig = PeerConnection.RTCConfiguration(buildIceServers()).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            iceTransportsType = PeerConnection.IceTransportsType.ALL
        }
        val pc = f.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate?) {
                candidate ?: return
                if (currentCallId != callId || callState == CallState.IDLE) return
                val candJson = JSONObject().apply {
                    put("callId", callId)
                    put("sdpMid", candidate.sdpMid ?: "")
                    put("sdpMLineIndex", candidate.sdpMLineIndex)
                    put("candidate", candidate.sdp)
                }
                scope.launch {
                    if (currentCallId == callId && !isStealthAdmin) {
                        FirebaseRestClient.pushRtcCandidate(roomId, callerRole, candJson)
                    }
                }
            }

            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                if (currentCallId != callId || callState == CallState.IDLE) return
                if (state == PeerConnection.IceConnectionState.CONNECTED ||
                    state == PeerConnection.IceConnectionState.COMPLETED
                ) {
                    connectTimeoutJob?.cancel()
                    connectTimeoutJob = null
                    callState = CallState.CONNECTED
                    onStateChanged(CallState.CONNECTED, callId)
                } else if (state == PeerConnection.IceConnectionState.FAILED ||
                    state == PeerConnection.IceConnectionState.CLOSED
                ) {
                    if (callState == CallState.CONNECTED) {
                        onError(if (isArabic) "انقطع الاتصال الصوتي" else "Voice connection lost")
                        endCallImmediate(roomId, callId, writeEndedToFirebase = true)
                    }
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

    private fun startConnectTimeout(roomId: String, callId: String) {
        connectTimeoutJob?.cancel()
        connectTimeoutJob = scope.launch {
            delay(CONNECT_TIMEOUT_MS)
            if (isActive && currentCallId == callId && callState != CallState.CONNECTED && callState != CallState.IDLE) {
                onError(if (isArabic) "لم يتم الرد أو تعذّر الاتصال" else "No answer or connection failed")
                endCallImmediate(roomId, callId, writeEndedToFirebase = true)
            }
        }
    }

    private fun flushPendingIceCandidates(pc: PeerConnection) {
        if (pendingIceCandidates.isEmpty()) return
        val copy = pendingIceCandidates.toList()
        pendingIceCandidates.clear()
        copy.forEach { cand ->
            try {
                pc.addIceCandidate(cand)
            } catch (_: Exception) {
            }
        }
    }

    fun startOutgoingCall(roomId: String, fromUid: String, fromName: String) {
        if (isStealthAdmin) return
        if (!hasMicPermission()) {
            onError(if (isArabic) "يرجى منح صلاحية المايكروفون أولاً" else "Please grant microphone permission first")
            return
        }
        val newCallId = UUID.randomUUID().toString()
        currentCallId = newCallId
        callState = CallState.CONNECTING
        onStateChanged(CallState.CONNECTING, newCallId)

        scope.launch {
            webrtcMutex.withLock {
                if (currentCallId != newCallId || callState == CallState.IDLE) return@withLock
                try {
                    cleanupInternalLocked()
                    isCaller = true
                    remoteDescSet = false
                    seenCandidateKeys.clear()
                    pendingIceCandidates.clear()
                    setupAudioManager(isSpeakerOn)

                    val pc = buildPeerConnection(roomId, newCallId, true)
                    if (pc == null) {
                        onError("WebRTC PeerConnection init failed")
                        endCallImmediate(roomId, newCallId, writeEndedToFirebase = false)
                        return@withLock
                    }
                    peerConnection = pc

                    val offer = createOfferSuspend(pc)
                    if (offer == null || !setLocalDescriptionSuspend(pc, offer)) {
                        onError("Failed to create/set WebRTC offer")
                        endCallImmediate(roomId, newCallId, writeEndedToFirebase = false)
                        return@withLock
                    }

                    if (currentCallId != newCallId || callState == CallState.IDLE) return@withLock

                    val offerJson = JSONObject().apply {
                        put("type", offer.type.canonicalForm())
                        put("sdp", offer.description)
                    }
                    if (!FirebaseRestClient.putRtcCallStart(roomId, newCallId, fromUid, fromName, offerJson)) {
                        onError(FirebaseRestClient.lastError ?: "Failed to start call signal")
                        endCallImmediate(roomId, newCallId, writeEndedToFirebase = false)
                        return@withLock
                    }

                    startConnectTimeout(roomId, newCallId)
                    startSignalingPolling(roomId, newCallId, waitForAnswer = true)
                } catch (e: Exception) {
                    onError(e.localizedMessage ?: e.javaClass.simpleName)
                    endCallImmediate(roomId, newCallId, writeEndedToFirebase = true)
                }
            }
        }
    }

    fun acceptIncomingCall(roomId: String, incomingCallId: String) {
        if (isStealthAdmin) return
        if (!hasMicPermission()) {
            onError(if (isArabic) "يرجى منح صلاحية المايكروفون أولاً" else "Please grant microphone permission first")
            return
        }
        val activeId = incomingCallId.ifBlank { UUID.randomUUID().toString() }
        currentCallId = activeId
        callState = CallState.CONNECTING
        onStateChanged(CallState.CONNECTING, activeId)

        scope.launch {
            webrtcMutex.withLock {
                if (currentCallId != activeId || callState == CallState.IDLE) return@withLock
                try {
                    cleanupInternalLocked()
                    isCaller = false
                    remoteDescSet = false
                    seenCandidateKeys.clear()
                    pendingIceCandidates.clear()
                    setupAudioManager(isSpeakerOn)

                    val rtc = FirebaseRestClient.fetchRtcState(roomId)
                    val rtcStatus = rtc?.optString("status", "") ?: ""
                    val rtcCallId = rtc?.optString("callId", "") ?: ""
                    if (rtc == null || rtcStatus == "ended" || (rtcCallId.isNotBlank() && rtcCallId != activeId)) {
                        onError(if (isArabic) "انتهت المكالمة" else "Call already ended")
                        endCallImmediate(roomId, activeId, writeEndedToFirebase = false)
                        return@withLock
                    }
                    val offerJson = rtc.optJSONObject("offer") ?: FirebaseRestClient.getRtcOffer(roomId)
                    if (offerJson == null) {
                        onError(FirebaseRestClient.lastError ?: "No WebRTC offer found")
                        endCallImmediate(roomId, activeId, writeEndedToFirebase = true)
                        return@withLock
                    }

                    val pc = buildPeerConnection(roomId, activeId, false)
                    if (pc == null) {
                        onError("WebRTC PeerConnection init failed")
                        endCallImmediate(roomId, activeId, writeEndedToFirebase = true)
                        return@withLock
                    }
                    peerConnection = pc

                    val offerSdp = SessionDescription(
                        SessionDescription.Type.fromCanonicalForm(offerJson.optString("type", "offer")),
                        offerJson.optString("sdp", "")
                    )
                    if (!setRemoteDescriptionSuspend(pc, offerSdp)) {
                        onError("Failed to set remote SDP offer")
                        endCallImmediate(roomId, activeId, writeEndedToFirebase = true)
                        return@withLock
                    }
                    remoteDescSet = true
                    flushPendingIceCandidates(pc)

                    val answer = createAnswerSuspend(pc)
                    if (answer == null || !setLocalDescriptionSuspend(pc, answer)) {
                        onError("Failed to create/set WebRTC answer")
                        endCallImmediate(roomId, activeId, writeEndedToFirebase = true)
                        return@withLock
                    }

                    if (currentCallId != activeId || callState == CallState.IDLE) return@withLock

                    val answerJson = JSONObject().apply {
                        put("type", answer.type.canonicalForm())
                        put("sdp", answer.description)
                    }
                    if (!FirebaseRestClient.patchRtcAccepted(roomId, activeId, answerJson)) {
                        onError(FirebaseRestClient.lastError ?: "Failed to upload WebRTC answer")
                        endCallImmediate(roomId, activeId, writeEndedToFirebase = true)
                        return@withLock
                    }

                    startConnectTimeout(roomId, activeId)
                    startSignalingPolling(roomId, activeId, waitForAnswer = false)
                } catch (e: Exception) {
                    onError(e.localizedMessage ?: e.javaClass.simpleName)
                    endCallImmediate(roomId, activeId, writeEndedToFirebase = true)
                }
            }
        }
    }

    private fun startSignalingPolling(roomId: String, callId: String, waitForAnswer: Boolean) {
        signalingJob?.cancel()
        signalingJob = scope.launch {
            while (isActive && currentCallId == callId && callState != CallState.IDLE) {
                val pc = peerConnection ?: break

                val rtc = FirebaseRestClient.fetchRtcState(roomId)
                if (rtc != null) {
                    val status = rtc.optString("status", "")
                    val rtcCallId = rtc.optString("callId", "")
                    if (status == "ended" && (rtcCallId.isBlank() || rtcCallId == callId)) {
                        endCallImmediate(roomId, callId, writeEndedToFirebase = false)
                        break
                    }
                    if (waitForAnswer && !remoteDescSet) {
                        val ansJson = rtc.optJSONObject("answer") ?: FirebaseRestClient.getRtcAnswer(roomId)
                        if (ansJson != null && ansJson.optString("sdp").isNotEmpty()) {
                            val ansSdp = SessionDescription(
                                SessionDescription.Type.fromCanonicalForm(ansJson.optString("type", "answer")),
                                ansJson.optString("sdp", "")
                            )
                            if (setRemoteDescriptionSuspend(pc, ansSdp)) {
                                remoteDescSet = true
                                flushPendingIceCandidates(pc)
                            }
                        }
                    }
                }

                val remoteCands = FirebaseRestClient.fetchRtcCandidates(roomId, fromCaller = !isCaller)
                remoteCands.forEach { (key, obj) ->
                    val candCallId = obj.optString("callId", "")
                    if (candCallId.isNotBlank() && candCallId != callId) return@forEach
                    if (seenCandidateKeys.add(key)) {
                        val sdpMid = obj.optString("sdpMid", "")
                        val sdpMLineIndex = obj.optInt("sdpMLineIndex", 0)
                        val candidate = obj.optString("candidate", "")
                        if (candidate.isNotEmpty()) {
                            val ice = IceCandidate(sdpMid, sdpMLineIndex, candidate)
                            if (remoteDescSet) {
                                try {
                                    pc.addIceCandidate(ice)
                                } catch (_: Exception) {
                                }
                            } else {
                                pendingIceCandidates.add(ice)
                            }
                        }
                    }
                }
                delay(1_100L)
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

    /**
     * Immediately resets UI callState to IDLE on caller thread (0ms),
     * then performs Mutex-protected WebRTC cleanup and Firebase status = "ended" on IO.
     */
    fun endCallImmediate(
        roomId: String,
        expectedCallId: String? = null,
        writeEndedToFirebase: Boolean = true
    ) {
        val targetId = expectedCallId ?: currentCallId
        // 0ms immediate state reset
        if (expectedCallId == null || currentCallId == null || currentCallId == expectedCallId) {
            callState = CallState.IDLE
            currentCallId = null
            onStateChanged(CallState.IDLE, targetId)
        }
        scope.launch {
            webrtcMutex.withLock {
                if (expectedCallId != null && currentCallId != null && currentCallId != expectedCallId) {
                    return@withLock
                }
                cleanupInternalLocked()
                if (writeEndedToFirebase && !isStealthAdmin) {
                    FirebaseRestClient.patchRtcEnded(roomId, targetId)
                }
            }
        }
    }

    fun dispose() {
        callState = CallState.IDLE
        currentCallId = null
        scope.launch {
            webrtcMutex.withLock {
                cleanupInternalLocked()
                try {
                    factory?.dispose()
                } catch (_: Exception) {
                }
                factory = null
            }
        }
    }

    private fun cleanupInternalLocked() {
        signalingJob?.cancel()
        signalingJob = null
        connectTimeoutJob?.cancel()
        connectTimeoutJob = null
        remoteDescSet = false
        isMuted = false
        isSpeakerOn = false
        pendingIceCandidates.clear()
        seenCandidateKeys.clear()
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
