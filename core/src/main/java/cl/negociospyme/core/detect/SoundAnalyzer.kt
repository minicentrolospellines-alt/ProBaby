package cl.negociospyme.core.detect

import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Analiza el audio del micrófono de la cámara:
 *  - Nivel de sonido ambiental (0..1) para el medidor.
 *  - Detección de posible llanto: sonido fuerte respecto del ruido de fondo, con tono
 *    sostenido en el rango típico del llanto (≈250–800 Hz) durante ~1,5 s.
 * Es una heurística, no un diagnóstico; puede haber falsos positivos y negativos.
 */
class SoundAnalyzer(
    private val onLevel: (Float) -> Unit,
    private val onCry: () -> Unit,
) {
    /** 1 = baja, 2 = media, 3 = alta */
    @Volatile var sensitivity = 2
    /** Cuando suena una canción de cuna en la cámara se exige más intensidad. */
    @Volatile var playbackActive = false

    private val targetRate = 16000
    private val win = 800 // 50 ms a 16 kHz
    private val buf = FloatArray(win)
    private var fill = 0
    private var decim = 1
    private var effRate = 16000
    private var decimCount = 0
    private var decimAcc = 0f
    private var floorDb = -55.0
    private val history = BooleanArray(40) // 2 s
    private var histPos = 0
    private var lastCryMs = 0L
    private var lastLevelMs = 0L
    private var peakLevel = 0f

    fun feed(pcm: ByteArray, sampleRate: Int, channels: Int) {
        decim = max(1, sampleRate / targetRate)
        effRate = sampleRate / decim
        val frameBytes = 2 * channels
        var i = 0
        while (i + 1 < pcm.size) {
            val s = ((pcm[i + 1].toInt() shl 8) or (pcm[i].toInt() and 0xff)).toShort() / 32768f
            decimAcc += s
            decimCount++
            if (decimCount >= decim) {
                buf[fill++] = decimAcc / decimCount
                decimAcc = 0f; decimCount = 0
                if (fill == win) { processWindow(); fill = 0 }
            }
            i += frameBytes
        }
    }

    private fun processWindow() {
        var sum = 0.0
        var mean = 0f
        for (v in buf) mean += v
        mean /= win
        for (k in buf.indices) { buf[k] -= mean; sum += buf[k] * buf[k] }
        val rms = sqrt(sum / win)
        val db = 20 * log10(rms + 1e-9)

        // Seguimiento del ruido de fondo: baja rápido, sube lento.
        floorDb = if (db < floorDb) floorDb + (db - floorDb) * 0.3 else floorDb + 0.03
        floorDb = floorDb.coerceIn(-80.0, -15.0)

        val level = ((db + 60) / 55).toFloat().coerceIn(0f, 1f)
        peakLevel = max(peakLevel, level)
        val now = System.currentTimeMillis()
        if (now - lastLevelMs >= 250) { onLevel(peakLevel); peakLevel = 0f; lastLevelMs = now }

        val margin = when (sensitivity) { 1 -> 24.0; 3 -> 12.0; else -> 17.0 } + if (playbackActive) 8.0 else 0.0
        val loud = db > floorDb + margin && db > -45
        val voiced = loud && pitched()
        history[histPos] = voiced
        histPos = (histPos + 1) % history.size
        val count = history.count { it }
        val needed = when (sensitivity) { 1 -> 26; 3 -> 16; else -> 21 }
        if (count >= needed && now - lastCryMs > 30_000) {
            lastCryMs = now
            history.fill(false)
            onCry()
        }
    }

    /** Autocorrelación normalizada: ¿hay un tono fundamental entre ~250 y 800 Hz? */
    private fun pitched(): Boolean {
        val minLag = effRate / 800
        val maxLag = minOf(effRate / 250, win / 2)
        var energy = 0.0
        for (v in buf) energy += v * v
        if (energy <= 0) return false
        var best = 0.0
        for (lag in minLag..maxLag) {
            var acc = 0.0
            for (n in 0 until win - lag) acc += buf[n] * buf[n + lag]
            if (acc > best) best = acc
        }
        return best / energy > 0.45
    }
}
