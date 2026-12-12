package cl.negociospyme.core.rtc

import android.content.Context
import cl.negociospyme.core.detect.FrameProcessor
import org.json.JSONObject
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera1Enumerator
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraEnumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.MediaConstraints
import org.webrtc.PeerConnection
import org.webrtc.RtpTransceiver
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSink
import org.webrtc.VideoSource
import org.webrtc.VideoTrack

enum class VideoQuality(val w: Int, val h: Int, val fps: Int, val maxKbps: Int, val label: String) {
    LOW(640, 360, 15, 450, "Baja"),
    MEDIUM(960, 540, 20, 900, "Media"),
    HIGH(1280, 720, 25, 1800, "Alta");
}

/**
 * Lado cámara del bebé: captura video/audio una sola vez y lo comparte con
 * todos los monitores conectados (una PeerConnection por padre).
 */
class CameraStreamer(
    private val context: Context,
    onSamples: (ByteArray, Int, Int) -> Unit,
    onMotion: (Float) -> Unit,
    onBrightness: (Float) -> Unit,
) {
    private val bundle = RtcEnv.createFactory(context, onSamples)
    private val factory = bundle.factory
    private val enumerator: CameraEnumerator =
        if (Camera2Enumerator.isSupported(context)) Camera2Enumerator(context) else Camera1Enumerator(true)
    private var capturer: CameraVideoCapturer? = null
    private val helper = SurfaceTextureHelper.create("ProBabyCapture", RtcEnv.egl.eglBaseContext)
    private val videoSource: VideoSource = factory.createVideoSource(false)
    private val audioSource: AudioSource = factory.createAudioSource(MediaConstraints())
    val videoTrack: VideoTrack = factory.createVideoTrack("v0", videoSource)
    val audioTrack: AudioTrack = factory.createAudioTrack("a0", audioSource)
    val processor = FrameProcessor(onMotion, onBrightness)
    private val links = mutableMapOf<String, PeerLink>()

    var quality = VideoQuality.MEDIUM
        private set
    var frontCamera = false
        private set
    private var capturing = false

    init {
        videoSource.setVideoProcessor(processor)
        startCapture(back = true)
    }

    private fun pickCamera(front: Boolean): String? =
        enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) == front } ?: enumerator.deviceNames.firstOrNull()

    private fun startCapture(back: Boolean) {
        val name = pickCamera(front = !back) ?: return
        frontCamera = enumerator.isFrontFacing(name)
        val c = enumerator.createCapturer(name, null)
        c.initialize(helper, context, videoSource.capturerObserver)
        c.startCapture(quality.w, quality.h, quality.fps)
        capturer = c
        capturing = true
    }

    fun switchCamera(onDone: (Boolean) -> Unit = {}) {
        capturer?.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
            override fun onCameraSwitchDone(isFront: Boolean) { frontCamera = isFront; onDone(isFront) }
            override fun onCameraSwitchError(error: String?) {}
        })
    }

    fun setQuality(q: VideoQuality) {
        quality = q
        capturer?.changeCaptureFormat(q.w, q.h, q.fps)
        synchronized(links) { links.values.forEach { applyBitrate(it) } }
    }

    fun pauseVideo(paused: Boolean) {
        val c = capturer ?: return
        if (paused && capturing) { runCatching { c.stopCapture() }; capturing = false }
        if (!paused && !capturing) { c.startCapture(quality.w, quality.h, quality.fps); capturing = true }
    }

    private fun applyBitrate(link: PeerLink) {
        link.pc.senders.firstOrNull { it.track()?.kind() == "video" }?.let { sender ->
            val p = sender.parameters
            p.encodings.forEach { it.maxBitrateBps = quality.maxKbps * 1000 }
            sender.parameters = p
        }
    }

    fun addLocalPreview(sink: VideoSink) = videoTrack.addSink(sink)
    fun removeLocalPreview(sink: VideoSink) = videoTrack.removeSink(sink)

    /** Crea la conexión para un monitor y envía la oferta. */
    fun connectPeer(peerId: String, iceServers: List<PeerConnection.IceServer>, signal: (JSONObject) -> Unit, onState: (PeerConnection.PeerConnectionState) -> Unit) {
        removePeer(peerId)
        val link = PeerLink(factory, iceServers, signal, object : PeerLink.Listener {
            override fun onState(state: PeerConnection.PeerConnectionState) = onState(state)
        })
        link.pc.addTransceiver(videoTrack, RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.SEND_ONLY, listOf("probaby")))
        // Audio bidireccional: el padre puede hablarle al bebé.
        link.pc.addTransceiver(audioTrack, RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.SEND_RECV, listOf("probaby")))
        synchronized(links) { links[peerId] = link }
        applyBitrate(link)
        link.createOffer()
    }

    fun handleSignal(peerId: String, m: JSONObject) {
        synchronized(links) { links[peerId] }?.handle(m)
    }

    fun removePeer(peerId: String) {
        synchronized(links) { links.remove(peerId) }?.close()
    }

    val peerCount: Int get() = synchronized(links) { links.size }

    fun release() {
        synchronized(links) { links.values.forEach { it.close() }; links.clear() }
        runCatching { capturer?.stopCapture() }
        runCatching { capturer?.dispose() }
        runCatching { videoTrack.dispose() }
        runCatching { audioTrack.dispose() }
        runCatching { videoSource.dispose() }
        runCatching { audioSource.dispose() }
        runCatching { helper.dispose() }
        bundle.dispose()
    }
}
