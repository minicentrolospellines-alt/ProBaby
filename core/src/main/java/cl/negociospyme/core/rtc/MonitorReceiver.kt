package cl.negociospyme.core.rtc

import android.content.Context
import org.json.JSONObject
import org.webrtc.AudioTrack
import org.webrtc.MediaConstraints
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.RtpTransceiver
import org.webrtc.VideoTrack

/**
 * Lado monitor (mamá/papá): recibe video y audio. El micrófono solo se activa
 * mientras el padre presiona "Hablar" (renegociación), para no dejarlo abierto.
 */
class MonitorReceiver(
    context: Context,
    iceServers: List<PeerConnection.IceServer>,
    signal: (JSONObject) -> Unit,
    private val onVideo: (VideoTrack) -> Unit,
    onState: (PeerConnection.PeerConnectionState) -> Unit,
) {
    private val bundle = RtcEnv.createFactory(context)
    private val factory = bundle.factory
    private var remoteAudio: AudioTrack? = null
    private var micTrack: AudioTrack? = null
    private val micSource by lazy { factory.createAudioSource(MediaConstraints()) }
    @Volatile private var talking = false
    @Volatile private var listening = true

    private val link = PeerLink(factory, iceServers, signal, object : PeerLink.Listener {
        override fun onState(state: PeerConnection.PeerConnectionState) = onState(state)
        override fun onTrack(transceiver: RtpTransceiver) {
            when (val t = transceiver.receiver.track()) {
                is VideoTrack -> onVideo(t)
                is AudioTrack -> { remoteAudio = t; t.setEnabled(listening) }
            }
        }
        override fun beforeAnswer(pc: PeerConnection) = applyAudioDirection(pc)
    })

    private fun audioTransceiver(pc: PeerConnection) =
        pc.transceivers.firstOrNull { it.mediaType == MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO }

    private fun applyAudioDirection(pc: PeerConnection) {
        val tr = audioTransceiver(pc) ?: return
        if (talking) {
            val mic = micTrack ?: factory.createAudioTrack("mic", micSource).also { micTrack = it }
            mic.setEnabled(true)
            tr.sender.setTrack(mic, false)
            tr.direction = RtpTransceiver.RtpTransceiverDirection.SEND_RECV
        } else {
            tr.sender.setTrack(null, false)
            tr.direction = RtpTransceiver.RtpTransceiverDirection.RECV_ONLY
        }
    }

    fun handleSignal(m: JSONObject) = link.handle(m)

    fun setListening(on: Boolean) {
        listening = on
        remoteAudio?.setEnabled(on)
    }

    /** Devuelve false si la conexión está ocupada renegociando (reintentar). */
    fun setTalking(on: Boolean): Boolean {
        if (on == talking) return true
        if (!link.isStable()) return false
        talking = on
        applyAudioDirection(link.pc)
        link.createOffer()
        return true
    }

    val isTalking get() = talking

    fun close() {
        link.close()
        runCatching { micTrack?.dispose() }
        bundle.dispose()
    }
}
