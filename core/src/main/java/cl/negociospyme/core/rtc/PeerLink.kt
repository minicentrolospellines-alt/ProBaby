package cl.negociospyme.core.rtc

import org.json.JSONObject
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription

/**
 * Una conexión WebRTC con señalización por el canal seguro.
 * Mensajes: {"t":"sdp","k":"offer|answer","sdp":...} y {"t":"ice",...}.
 */
class PeerLink(
    factory: PeerConnectionFactory,
    iceServers: List<PeerConnection.IceServer>,
    private val signal: (JSONObject) -> Unit,
    private val listener: Listener,
) {
    interface Listener {
        fun onState(state: PeerConnection.PeerConnectionState) {}
        fun onTrack(transceiver: RtpTransceiver) {}
        /** Se llama antes de crear la respuesta para ajustar transceivers. */
        fun beforeAnswer(pc: PeerConnection) {}
    }

    private val pendingIce = mutableListOf<IceCandidate>()
    private var remoteSet = false
    @Volatile var closed = false
        private set

    val pc: PeerConnection

    init {
        val cfg = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            tcpCandidatePolicy = PeerConnection.TcpCandidatePolicy.DISABLED
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
        }
        pc = factory.createPeerConnection(cfg, object : PeerConnection.Observer {
            override fun onSignalingChange(s: PeerConnection.SignalingState) {}
            override fun onIceConnectionChange(s: PeerConnection.IceConnectionState) {}
            override fun onIceConnectionReceivingChange(b: Boolean) {}
            override fun onIceGatheringChange(s: PeerConnection.IceGatheringState) {}
            override fun onIceCandidate(c: IceCandidate) {
                send(JSONObject().put("t", "ice").put("mid", c.sdpMid).put("idx", c.sdpMLineIndex).put("c", c.sdp))
            }
            override fun onIceCandidatesRemoved(c: Array<out IceCandidate>) {}
            override fun onAddStream(s: MediaStream) {}
            override fun onRemoveStream(s: MediaStream) {}
            override fun onDataChannel(d: DataChannel) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(r: RtpReceiver, s: Array<out MediaStream>) {}
            override fun onTrack(t: RtpTransceiver) { listener.onTrack(t) }
            override fun onConnectionChange(s: PeerConnection.PeerConnectionState) { listener.onState(s) }
        }) ?: throw IllegalStateException("No se pudo crear PeerConnection")
    }

    private fun send(m: JSONObject) {
        if (!closed) runCatching { signal(m) }
    }

    fun isStable() = !closed && pc.signalingState() == PeerConnection.SignalingState.STABLE

    fun createOffer() {
        if (closed) return
        pc.createOffer(object : SdpAdapter() {
            override fun onCreateSuccess(d: SessionDescription) {
                pc.setLocalDescription(SdpAdapter(), d)
                send(JSONObject().put("t", "sdp").put("k", "offer").put("sdp", d.description))
            }
        }, MediaConstraints())
    }

    /** Procesa un mensaje de señalización ("sdp" o "ice"). */
    fun handle(m: JSONObject) {
        if (closed) return
        when (m.optString("t")) {
            "sdp" -> {
                val isOffer = m.getString("k") == "offer"
                val type = if (isOffer) SessionDescription.Type.OFFER else SessionDescription.Type.ANSWER
                pc.setRemoteDescription(object : SdpAdapter() {
                    override fun onSetSuccess() {
                        remoteSet = true
                        synchronized(pendingIce) { pendingIce.forEach { pc.addIceCandidate(it) }; pendingIce.clear() }
                        if (isOffer) answer()
                    }
                }, SessionDescription(type, m.getString("sdp")))
            }
            "ice" -> {
                val c = IceCandidate(m.getString("mid"), m.getInt("idx"), m.getString("c"))
                if (remoteSet) pc.addIceCandidate(c) else synchronized(pendingIce) { pendingIce.add(c) }
            }
        }
    }

    private fun answer() {
        listener.beforeAnswer(pc)
        pc.createAnswer(object : SdpAdapter() {
            override fun onCreateSuccess(d: SessionDescription) {
                pc.setLocalDescription(SdpAdapter(), d)
                send(JSONObject().put("t", "sdp").put("k", "answer").put("sdp", d.description))
            }
        }, MediaConstraints())
    }

    fun close() {
        if (closed) return
        closed = true
        runCatching { pc.dispose() }
    }

    open class SdpAdapter : SdpObserver {
        override fun onCreateSuccess(d: SessionDescription) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(e: String?) {}
        override fun onSetFailure(e: String?) {}
    }
}
