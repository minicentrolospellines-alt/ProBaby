package cl.negociospyme.core.detect

import org.webrtc.JavaI420Buffer
import org.webrtc.VideoFrame
import org.webrtc.VideoProcessor
import org.webrtc.VideoSink
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.pow

/**
 * Procesa cada cuadro de la cámara antes de codificarlo:
 *  - Modo nocturno: aclara la imagen (curva gamma sobre la luminancia).
 *  - Detección de movimiento: compara una miniatura de luminancia 2 veces por segundo.
 *  - Mide el brillo medio para sugerir el modo nocturno.
 */
class FrameProcessor(private val onMotion: (score: Float) -> Unit, private val onBrightness: (Float) -> Unit) : VideoProcessor {
    @Volatile private var sink: VideoSink? = null
    @Volatile var nightMode = false
    @Volatile var motionEnabled = true
    /** 1 = baja, 2 = media, 3 = alta */
    @Volatile var motionSensitivity = 2

    private val lut = ByteArray(256) { i ->
        val v = 255.0 * (i / 255.0).pow(0.45)
        (v * 1.08).coerceIn(0.0, 255.0).toInt().toByte()
    }
    private var lastSampleNs = 0L
    private var prevThumb: IntArray? = null
    private var row = ByteArray(0)
    private var hits = 0
    private var lastMotionMs = 0L

    override fun setSink(sink: VideoSink?) { this.sink = sink }
    override fun onCapturerStarted(success: Boolean) {}
    override fun onCapturerStopped() {}

    override fun onFrameCaptured(frame: VideoFrame) {
        val s = sink ?: return
        val now = frame.timestampNs
        val sample = motionEnabled && now - lastSampleNs > 500_000_000L
        if (!nightMode && !sample) { s.onFrame(frame); return }

        val i420 = frame.buffer.toI420() ?: run { s.onFrame(frame); return }
        try {
            if (sample) {
                lastSampleNs = now
                analyze(i420)
            }
            if (nightMode) {
                val out = brighten(i420)
                val f = VideoFrame(out, frame.rotation, frame.timestampNs)
                s.onFrame(f)
                f.release()
            } else {
                s.onFrame(frame)
            }
        } finally {
            i420.release()
        }
    }

    private fun brighten(src: VideoFrame.I420Buffer): VideoFrame.I420Buffer {
        val w = src.width; val h = src.height
        val dst = JavaI420Buffer.allocate(w, h)
        if (row.size < w) row = ByteArray(w)
        val sy = src.dataY; val dy = dst.dataY
        for (y in 0 until h) {
            sy.position(y * src.strideY); sy.get(row, 0, w)
            for (x in 0 until w) row[x] = lut[row[x].toInt() and 0xff]
            dy.position(y * dst.strideY); dy.put(row, 0, w)
        }
        val cw = (w + 1) / 2; val ch = (h + 1) / 2
        copyPlane(src.dataU, src.strideU, dst.dataU, dst.strideU, cw, ch)
        copyPlane(src.dataV, src.strideV, dst.dataV, dst.strideV, cw, ch)
        return dst
    }

    private fun copyPlane(s: ByteBuffer, ss: Int, d: ByteBuffer, ds: Int, w: Int, h: Int) {
        if (row.size < w) row = ByteArray(w)
        for (y in 0 until h) {
            s.position(y * ss); s.get(row, 0, w)
            d.position(y * ds); d.put(row, 0, w)
        }
    }

    private fun analyze(b: VideoFrame.I420Buffer) {
        val gw = 32; val gh = 24
        val thumb = IntArray(gw * gh)
        val y = b.dataY
        var sum = 0L
        for (gy in 0 until gh) {
            val py = (gy * b.height / gh) + b.height / (gh * 2)
            for (gx in 0 until gw) {
                val px = (gx * b.width / gw) + b.width / (gw * 2)
                val v = y.get(py * b.strideY + px).toInt() and 0xff
                thumb[gy * gw + gx] = v
                sum += v
            }
        }
        val mean = sum.toFloat() / thumb.size
        onBrightness(mean / 255f)
        val prev = prevThumb
        prevThumb = thumb
        if (prev == null) return
        // Umbral relativo al brillo: con poca luz el ruido del sensor es mayor.
        val pixelThr = if (mean < 50) 22 else 16
        var changed = 0
        var globalShift = 0
        for (i in thumb.indices) {
            val d = thumb[i] - prev[i]
            globalShift += d
            if (abs(d) > pixelThr) changed++
        }
        // Cambio global de luz (encender una lámpara) no es movimiento.
        if (abs(globalShift / thumb.size) > 25) { hits = 0; return }
        val score = changed.toFloat() / thumb.size
        val limit = when (motionSensitivity) { 1 -> 0.12f; 3 -> 0.03f; else -> 0.06f }
        if (score > limit) hits++ else hits = 0
        val nowMs = System.currentTimeMillis()
        if (hits >= 2 && nowMs - lastMotionMs > 20_000) {
            lastMotionMs = nowMs
            hits = 0
            onMotion(score)
        }
    }
}
