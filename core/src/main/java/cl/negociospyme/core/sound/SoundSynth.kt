package cl.negociospyme.core.sound

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Sonidos relajantes generados en el teléfono (sin archivos, sin derechos de autor):
 * ruidos, lluvia, olas, latido y canciones de cuna de dominio público tocadas como cajita musical.
 */
enum class SoundId(val title: String, val isMusic: Boolean = false) {
    WHITE("Ruido blanco"),
    PINK("Ruido rosa"),
    BROWN("Ruido suave"),
    RAIN("Lluvia"),
    WAVES("Olas del mar"),
    HEART("Latido"),
    BRAHMS("Canción de cuna (Brahms)", true),
    TWINKLE("Estrellita, ¿dónde estás?", true),
    MUSICBOX("Cajita musical", true);
}

class SoundSynth {
    private val rate = 22050
    @Volatile private var thread: Thread? = null
    @Volatile private var running = false
    @Volatile var volume = 0.6f
    @Volatile var current: SoundId? = null
        private set
    /** Momento (ms) en que se detiene solo; 0 = sin límite. */
    @Volatile var stopAtMs = 0L

    var onStopped: (() -> Unit)? = null

    fun play(id: SoundId, minutes: Int) {
        stop()
        current = id
        stopAtMs = if (minutes > 0) System.currentTimeMillis() + minutes * 60_000L else 0L
        running = true
        thread = Thread({ loop(id) }, "ProBabySound").apply { start() }
    }

    fun stop() {
        running = false
        thread?.join(500)
        thread = null
        if (current != null) { current = null; onStopped?.invoke() }
    }

    private fun loop(id: SoundId) {
        val minBuf = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(maxOf(minBuf, rate))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        val gen: Generator = when (id) {
            SoundId.WHITE -> Noise(0)
            SoundId.PINK -> Noise(1)
            SoundId.BROWN -> Noise(2)
            SoundId.RAIN -> Rain()
            SoundId.WAVES -> Waves()
            SoundId.HEART -> Heart()
            SoundId.BRAHMS -> MusicBox(BRAHMS)
            SoundId.TWINKLE -> MusicBox(TWINKLE)
            SoundId.MUSICBOX -> MusicBox(BOX)
        }
        val chunk = ShortArray(rate / 10)
        var fadeIn = 0f
        try {
            track.play()
            while (running) {
                val remaining = if (stopAtMs > 0) stopAtMs - System.currentTimeMillis() else Long.MAX_VALUE
                if (remaining <= 0) break
                val fadeOut = if (remaining < 15_000) remaining / 15_000f else 1f
                for (i in chunk.indices) {
                    fadeIn = minOf(1f, fadeIn + 1f / (rate * 2))
                    val v = gen.next() * volume * fadeIn * fadeOut
                    chunk[i] = (v.coerceIn(-1f, 1f) * 32000).toInt().toShort()
                }
                track.write(chunk, 0, chunk.size)
            }
        } finally {
            runCatching { track.stop() }
            track.release()
            if (running) { running = false; current = null; onStopped?.invoke() }
        }
    }

    private interface Generator { fun next(): Float }

    private inner class Noise(private val color: Int) : Generator {
        private val r = Random(1)
        private var b0 = 0f; private var b1 = 0f; private var b2 = 0f; private var last = 0f
        override fun next(): Float {
            val w = r.nextFloat() * 2 - 1
            return when (color) {
                0 -> w * 0.35f
                1 -> {
                    b0 = 0.99765f * b0 + w * 0.0990460f
                    b1 = 0.96300f * b1 + w * 0.2965164f
                    b2 = 0.57000f * b2 + w * 1.0526913f
                    (b0 + b1 + b2 + w * 0.1848f) * 0.11f
                }
                else -> { last = (last + 0.02f * w) / 1.02f; last * 3.2f }
            }
        }
    }

    private inner class Rain : Generator {
        private val pink = Noise(1)
        private val r = Random(2)
        private var drop = 0f
        private var lp = 0f
        override fun next(): Float {
            if (r.nextFloat() < 0.0009f) drop = 0.25f + r.nextFloat() * 0.35f
            drop *= 0.992f
            val n = pink.next()
            lp += 0.35f * (n - lp)
            return lp * 0.9f + (r.nextFloat() * 2 - 1) * drop * 0.5f
        }
    }

    private inner class Waves : Generator {
        private val brown = Noise(2)
        private var t = 0.0
        override fun next(): Float {
            t += 1.0 / rate
            val swell = 0.35 + 0.65 * (0.5 + 0.5 * sin(2 * PI * t / 9.0)).pow(2.0)
            return (brown.next() * swell).toFloat()
        }
    }

    private inner class Heart : Generator {
        private var n = 0
        private val period = (rate * 60 / 66)
        override fun next(): Float {
            val p = n % period
            n++
            fun thump(start: Int, amp: Float): Float {
                val k = p - start
                if (k < 0 || k > rate / 6) return 0f
                val tt = k.toFloat() / rate
                return (sin(2 * PI * 55 * tt) * exp(-tt * 22.0)).toFloat() * amp
            }
            return thump(0, 0.9f) + thump(rate / 4, 0.6f)
        }
    }

    /** Notas: (semitonos desde La4, duración en pulsos). -100 = silencio. */
    private inner class MusicBox(private val song: List<Pair<Int, Float>>) : Generator {
        private val beat = rate * 60 / 66
        private val voices = ArrayList<FloatArray>() // [freq, phase, age]
        private var idx = 0
        private var untilNext = 0
        private val echo = FloatArray(rate * 3 / 10)
        private var echoPos = 0
        override fun next(): Float {
            if (untilNext <= 0) {
                val (semi, beats) = song[idx]
                if (semi > -100) {
                    val f = 440f * 2f.pow(semi / 12f)
                    voices.add(floatArrayOf(f, 0f, 0f))
                    if (voices.size > 6) voices.removeAt(0)
                }
                untilNext = (beats * beat).toInt()
                idx++
                if (idx >= song.size) { idx = 0; untilNext += beat * 3 }
            }
            untilNext--
            var s = 0f
            val it = voices.iterator()
            while (it.hasNext()) {
                val v = it.next()
                val age = v[2] / rate
                val env = exp(-age * 2.6f)
                if (env < 0.001f) { it.remove(); continue }
                v[1] += (2 * PI * v[0] / rate).toFloat()
                if (v[1] > 2 * PI) v[1] -= (2 * PI).toFloat()
                s += (sin(v[1]) + 0.25f * sin(2 * v[1]) + 0.08f * sin(3 * v[1])) * env * 0.28f
                v[2] += 1f
            }
            val out = s + echo[echoPos] * 0.35f
            echo[echoPos] = out
            echoPos = (echoPos + 1) % echo.size
            return out
        }
    }

    companion object {
        // Semitonos relativos a La4 (A4 = 0): C5=3, B4=2, A4=0, G4=-2, F4=-4, E4=-5, D4=-7, C4=-9
        private const val C4 = -9; private const val D4 = -7; private const val E4 = -5; private const val F4 = -4
        private const val G4 = -2; private const val A4 = 0; private const val B4 = 2; private const val C5 = 3
        private const val D5 = 5; private const val E5 = 7; private const val G5 = 10

        // Johannes Brahms, Wiegenlied Op. 49 n.º 4 (1868) — dominio público.
        val BRAHMS = listOf(
            E4 to 0.5f, E4 to 0.5f, G4 to 2f, E4 to 0.5f, E4 to 0.5f, G4 to 2f,
            E4 to 0.5f, G4 to 0.5f, C5 to 1f, B4 to 1.5f, A4 to 0.5f, A4 to 1f, G4 to 1f,
            D4 to 0.5f, E4 to 0.5f, F4 to 1f, D4 to 1f, D4 to 0.5f, E4 to 0.5f, F4 to 2f,
            D4 to 0.5f, F4 to 0.5f, B4 to 0.5f, A4 to 0.5f, G4 to 1f, B4 to 1f, C5 to 3f,
        )

        // Melodía tradicional francesa (s. XVIII) — dominio público.
        val TWINKLE = listOf(
            C4 to 1f, C4 to 1f, G4 to 1f, G4 to 1f, A4 to 1f, A4 to 1f, G4 to 2f,
            F4 to 1f, F4 to 1f, E4 to 1f, E4 to 1f, D4 to 1f, D4 to 1f, C4 to 2f,
            G4 to 1f, G4 to 1f, F4 to 1f, F4 to 1f, E4 to 1f, E4 to 1f, D4 to 2f,
            G4 to 1f, G4 to 1f, F4 to 1f, F4 to 1f, E4 to 1f, E4 to 1f, D4 to 2f,
            C4 to 1f, C4 to 1f, G4 to 1f, G4 to 1f, A4 to 1f, A4 to 1f, G4 to 2f,
            F4 to 1f, F4 to 1f, E4 to 1f, E4 to 1f, D4 to 1f, D4 to 1f, C4 to 2f,
        )

        // Melodía original de ProBaby.
        val BOX = listOf(
            C5 to 0.5f, G4 to 0.5f, E4 to 0.5f, G4 to 0.5f, D5 to 1f, B4 to 1f,
            C5 to 0.5f, A4 to 0.5f, F4 to 0.5f, A4 to 0.5f, G4 to 2f,
            E5 to 0.5f, D5 to 0.5f, C5 to 0.5f, B4 to 0.5f, A4 to 1f, D5 to 1f,
            G5 to 0.5f, E5 to 0.5f, D5 to 0.5f, B4 to 0.5f, C5 to 2f,
        )
    }
}
