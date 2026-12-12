package cl.negociospyme.core.rtc

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.PeerConnectionFactory
import org.webrtc.audio.JavaAudioDeviceModule

/** Entorno WebRTC compartido del proceso. */
object RtcEnv {
    @Volatile private var initialized = false
    val egl: EglBase by lazy { EglBase.create() }

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
                    .createInitializationOptions()
            )
            initialized = true
        }
    }

    class FactoryBundle(val factory: PeerConnectionFactory, private val adm: JavaAudioDeviceModule) {
        fun dispose() {
            runCatching { factory.dispose() }
            runCatching { adm.release() }
        }
    }

    /**
     * @param onSamples PCM 16-bit capturado por el micrófono (solo la cámara lo usa).
     */
    fun createFactory(context: Context, onSamples: ((ByteArray, Int, Int) -> Unit)? = null): FactoryBundle {
        init(context)
        val b = JavaAudioDeviceModule.builder(context.applicationContext)
            .setUseHardwareAcousticEchoCanceler(true)
            .setUseHardwareNoiseSuppressor(false)
        if (onSamples != null) {
            b.setSamplesReadyCallback { s -> onSamples(s.data, s.sampleRate, s.channelCount) }
        }
        val adm = b.createAudioDeviceModule()
        val enc = DefaultVideoEncoderFactory(egl.eglBaseContext, true, true)
        val dec = DefaultVideoDecoderFactory(egl.eglBaseContext)
        val factory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(adm)
            .setVideoEncoderFactory(enc)
            .setVideoDecoderFactory(dec)
            .createPeerConnectionFactory()
        return FactoryBundle(factory, adm)
    }

    /** Envía el audio de la llamada al altavoz (y no al auricular). */
    @Suppress("DEPRECATION")
    fun routeToSpeaker(context: Context, enable: Boolean) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (enable) {
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            if (Build.VERSION.SDK_INT >= 31) {
                am.availableCommunicationDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                    ?.let { am.setCommunicationDevice(it) }
            } else {
                am.isSpeakerphoneOn = true
            }
        } else {
            if (Build.VERSION.SDK_INT >= 31) am.clearCommunicationDevice() else am.isSpeakerphoneOn = false
            am.mode = AudioManager.MODE_NORMAL
        }
    }
}
