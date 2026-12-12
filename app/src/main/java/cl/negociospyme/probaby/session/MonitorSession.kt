package cl.negociospyme.probaby.session

import cl.negociospyme.probaby.tr
import cl.negociospyme.probaby.trf
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import cl.negociospyme.core.rtc.MonitorReceiver
import cl.negociospyme.core.rtc.RtcEnv
import cl.negociospyme.core.rtc.VideoQuality
import cl.negociospyme.core.sound.SoundId
import cl.negociospyme.core.transport.MsgChannel
import cl.negociospyme.core.transport.SecureChannel
import cl.negociospyme.probaby.ProBabyApp
import cl.negociospyme.probaby.data.EventType
import cl.negociospyme.probaby.data.PairedCamera
import cl.negociospyme.probaby.service.Alerts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.webrtc.PeerConnection
import org.webrtc.VideoFrame
import org.webrtc.VideoSink
import org.webrtc.VideoTrack
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

enum class Link { IDLE, CONNECTING, CONNECTED, STREAMING, RECONNECTING, REVOKED }

data class FamilyMember(val id: String, val name: String, val online: Boolean, val addedAt: Long)

data class MonitorUi(
    val running: Boolean = false,
    val link: Link = Link.IDLE,
    val cameraName: String = "",
    val battery: Int = -1,
    val charging: Boolean = false,
    val level: Float = 0f,
    val listening: Boolean = true,
    val talking: Boolean = false,
    val quality: VideoQuality = VideoQuality.MEDIUM,
    val frontCamera: Boolean = false,
    val nightMode: String = "auto",
    val nightOn: Boolean = false,
    val sound: SoundId? = null,
    val soundEndsAt: Long = 0,
    val volume: Float = 0.6f,
    val parentsOnline: Int = 0,
    val lowPower: Boolean = false,
    val lostSince: Long = 0,
    val family: List<FamilyMember> = emptyList(),
    val banner: String? = null,
    /** Conectado por internet (fuera de la WiFi de la cámara). */
    val remote: Boolean = false,
)

/** Motor del teléfono de mamá/papá. Vive mientras corre [MonitorService]. */
object MonitorSession {
    private val _ui = MutableStateFlow(MonitorUi())
    val ui: StateFlow<MonitorUi> = _ui
    private val _video = MutableStateFlow<VideoTrack?>(null)
    val video: StateFlow<VideoTrack?> = _video

    private var scope: CoroutineScope? = null
    @Volatile private var channel: MsgChannel? = null
    @Volatile private var iceServers: List<PeerConnection.IceServer> = emptyList()
    @Volatile private var receiver: MonitorReceiver? = null
    private lateinit var appCtx: Context
    private val io = Executors.newSingleThreadExecutor()
    private var everConnected = false
    private var alerted = false
    private var lowBattAlerted = false

    private val app get() = ProBabyApp.instance
    private val prefs get() = app.prefs

    fun activeCamera(): PairedCamera? {
        val cams = prefs.cameras()
        return cams.firstOrNull { it.id == prefs.activeCameraId } ?: cams.firstOrNull()
    }

    fun start(context: Context) {
        if (_ui.value.running) return
        appCtx = context.applicationContext
        val sc = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = sc
        everConnected = false; alerted = false
        _ui.update { MonitorUi(running = true, link = Link.CONNECTING, cameraName = activeCamera()?.name ?: "") }
        RtcEnv.routeToSpeaker(appCtx, true)
        sc.launch {
            // Firebase (si está configurado) para la conexión remota y servidores STUN/TURN.
            runCatching { Remote.signIn(appCtx); iceServers = Remote.iceServers(appCtx) }
            runLoop()
        }
        sc.launch { watchdog() }
        sc.launch {
            while (isActive) { delay(4000); channel?.let { ch -> io.execute { runCatching { ch.send(JSONObject().put("t", "ping")) } } } }
        }
    }

    fun stop() {
        scope?.cancel(); scope = null
        channel?.let { ch -> runCatching { ch.send(JSONObject().put("t", "bye")) }; ch.close() }
        channel = null
        closeReceiver()
        if (::appCtx.isInitialized) { RtcEnv.routeToSpeaker(appCtx, false); Alerts.cancelConnection(appCtx) }
        _ui.update { MonitorUi() }
    }

    fun restart(context: Context) { stop(); start(context) }

    private suspend fun runLoop() {
        var backoff = 1000L
        while (scope?.isActive == true) {
            val cam = activeCamera() ?: break
            _ui.update { it.copy(cameraName = cam.name, link = if (everConnected) Link.RECONNECTING else Link.CONNECTING) }
            val ch = openChannel(cam)
            if (ch == null) {
                if (_ui.value.link == Link.REVOKED) break
                delay(backoff); backoff = (backoff * 2).coerceAtMost(5000); continue
            }
            backoff = 1000
            channel = ch
            _ui.update { it.copy(remote = ch.isRemote) }
            onConnected()
            cl.negociospyme.probaby.billing.Plans.ownPremiumUntil().takeIf { it > 0 }?.let { u ->
                io.execute { runCatching { ch.send(JSONObject().put("t", "plan").put("until", u)) } }
            }
            if (!ch.isRemote) Remote.uid()?.let { uid -> io.execute { runCatching { ch.send(JSONObject().put("t", "uid").put("uid", uid)) } } }
            session(ch)
            channel = null
            closeReceiver()
            if (_ui.value.link == Link.REVOKED) break
            if (_ui.value.lostSince == 0L) _ui.update { it.copy(lostSince = System.currentTimeMillis()) }
            _ui.update { it.copy(link = Link.RECONNECTING, talking = false, level = 0f) }
            delay(500)
        }
    }

    private suspend fun openChannel(cam: PairedCamera): MsgChannel? = openLan(cam) ?: openRemote(cam)

    /** Fuera de casa: buzón cifrado en Firebase. */
    private fun openRemote(cam: PairedCamera): MsgChannel? {
        if (_ui.value.link == Link.REVOKED || !Remote.available(appCtx) || Remote.uid() == null) return null
        return runCatching {
            Remote.inbox(cam.id, prefs.deviceId, toCamera = false).removeValue()
            val ch = RemoteChannel(cam.id, prefs.deviceId, cam.token, asCamera = false, peerId = cam.id, peerName = cam.name)
            ch.listen()
            ch.send(JSONObject().put("t", "hello"))
            if (ch.waitFirst(10)) ch else { ch.close(); null }
        }.getOrNull()
    }

    private suspend fun openLan(cam: PairedCamera): MsgChannel? {
        var sock = if (cam.host.isNotBlank()) Pairing.connectSocket(cam.host, cam.port, 2500) else null
        if (sock == null) {
            val f = Pairing.findOnLan(appCtx, cam.id, 3000) ?: return null
            prefs.updateCameraAddress(cam.id, f.host, f.port)
            sock = Pairing.connectSocket(f.host, f.port, 2500) ?: return null
        }
        return try {
            SecureChannel.connect(sock, prefs.deviceId, prefs.deviceName, SecureChannel.MODE_AUTH, SecureChannel.tokenBytes(cam.token), cam.id)
        } catch (e: SecureChannel.AuthException) {
            runCatching { sock.close() }
            if (e.message == "revoked") onRevoked(cam)
            null
        } catch (e: Exception) {
            runCatching { sock.close() }
            null
        }
    }

    private fun onConnected() {
        val wasLost = _ui.value.lostSince != 0L
        _ui.update { it.copy(link = Link.CONNECTED, lostSince = 0) }
        if (everConnected && wasLost) {
            app.events.add(EventType.RECONNECTED)
            Alerts.cancelConnection(appCtx)
            if (alerted) Alerts.event(appCtx, tr("Conexión recuperada"), trf("Vuelves a ver y escuchar a %s", babyName()))
        }
        everConnected = true
        alerted = false
    }

    private fun babyName() = prefs.babyName.ifBlank { tr("tu bebé") }

    private fun session(ch: MsgChannel) {
        startStream(ch)
        try {
            while (!ch.closed) {
                val m = ch.receive()
                when (m.optString("t")) {
                    "sdp", "ice" -> receiver?.handleSignal(m)
                    "state" -> applyState(m)
                    "bat" -> onBattery(m.optInt("p", -1), m.optBoolean("c"))
                    "lvl" -> _ui.update { it.copy(level = m.optDouble("v", 0.0).toFloat()) }
                    "ev" -> onCameraEvent(m)
                    "family" -> {
                        val arr = m.getJSONArray("list")
                        _ui.update { u -> u.copy(family = (0 until arr.length()).map { i ->
                            val o = arr.getJSONObject(i)
                            FamilyMember(o.getString("id"), o.optString("name"), o.optBoolean("online"), o.optLong("added"))
                        }) }
                    }
                    "revoked" -> { activeCamera()?.let { onRevoked(it) }; break }
                    "busy" -> { _ui.update { it.copy(banner = "La cámara ya tiene el máximo de padres conectados.") }; break }
                }
            }
        } catch (_: Exception) {
        } finally {
            ch.close()
        }
    }

    private fun startStream(ch: MsgChannel) {
        closeReceiver()
        val rx = MonitorReceiver(appCtx, iceServers,
            signal = { m -> io.execute { runCatching { ch.send(m) } } },
            onVideo = { t -> _video.value = t },
            onState = { s ->
                when (s) {
                    PeerConnection.PeerConnectionState.CONNECTED -> _ui.update { it.copy(link = Link.STREAMING) }
                    PeerConnection.PeerConnectionState.FAILED -> scope?.launch {
                        // El video falló pero el canal sigue: se reinicia solo la transmisión.
                        delay(1000)
                        if (channel === ch && !ch.closed) startStream(ch)
                    }
                    else -> {}
                }
            })
        rx.setListening(_ui.value.listening)
        receiver = rx
        io.execute { runCatching { ch.send(JSONObject().put("t", "start")) } }
    }

    private fun closeReceiver() {
        _video.value = null
        receiver?.close()
        receiver = null
    }

    private fun applyState(m: JSONObject) {
        _ui.update {
            it.copy(
                quality = runCatching { VideoQuality.valueOf(m.optString("quality")) }.getOrDefault(it.quality),
                frontCamera = m.optBoolean("front"),
                nightMode = m.optString("night", "auto"),
                nightOn = m.optBoolean("nightOn"),
                sound = if (m.isNull("sound")) null else runCatching { SoundId.valueOf(m.getString("sound")) }.getOrNull(),
                soundEndsAt = m.optLong("soundEnd"),
                volume = m.optDouble("vol", 0.6).toFloat(),
                parentsOnline = m.optInt("parents"),
                lowPower = m.optBoolean("lowPower"),
            )
        }
        cl.negociospyme.probaby.billing.Plans.onFamilyPremium(m.optLong("familyUntil"))
        val baby = m.optString("baby")
        if (baby.isNotBlank() && prefs.babyName.isBlank()) prefs.babyName = baby
    }

    private fun onBattery(p: Int, charging: Boolean) {
        _ui.update { it.copy(battery = p, charging = charging) }
        if (p < 0) return
        val limit = prefs.lowBatteryAt
        if (!charging && p <= limit && !lowBattAlerted) {
            lowBattAlerted = true
            app.events.add(EventType.LOW_BATTERY, "$p%")
            Alerts.connection(appCtx, tr("Batería baja en la cámara"), trf("Queda %s%%. Conecta el cargador del teléfono del bebé.", p))
        }
        if (charging || p > limit + 5) lowBattAlerted = false
    }

    private fun onCameraEvent(m: JSONObject) {
        val ts = m.optLong("ts", System.currentTimeMillis())
        when (m.optString("k")) {
            "cry" -> {
                app.events.add(EventType.CRY, ts = ts)
                Alerts.event(appCtx, tr("Posible llanto"), trf("%s podría estar llorando", babyName().replaceFirstChar { it.uppercase() }))
                _ui.update { it.copy(banner = "Posible llanto detectado") }
            }
            "motion" -> {
                app.events.add(EventType.MOTION, ts = ts)
                if (prefs.motionAlerts) Alerts.event(appCtx, tr("Movimiento"), trf("Se detectó movimiento cerca de %s", babyName()))
                _ui.update { it.copy(banner = "Movimiento detectado") }
            }
        }
    }

    private fun onRevoked(cam: PairedCamera) {
        prefs.removeCamera(cam.id)
        if (prefs.activeCameraId == cam.id) prefs.activeCameraId = prefs.cameras().firstOrNull()?.id
        _ui.update { it.copy(link = Link.REVOKED) }
    }

    /** Alerta inmediata si la cámara no responde. */
    private suspend fun watchdog() {
        while (scope?.isActive == true) {
            delay(1000)
            val u = _ui.value
            if (everConnected && !alerted && u.lostSince != 0L && System.currentTimeMillis() - u.lostSince > 6000 && u.link != Link.REVOKED) {
                alerted = true
                app.events.add(EventType.DISCONNECTED)
                Alerts.connection(appCtx, tr("¡Se perdió la conexión con la cámara!"),
                    trf("Revisa el teléfono de %s. ProBaby está intentando reconectar.", babyName()))
            }
        }
    }

    // ---------------- Acciones del padre ----------------

    private fun cmd(c: String, extra: JSONObject.() -> Unit = {}) {
        val ch = channel ?: return
        val m = JSONObject().put("t", "cmd").put("c", c).apply(extra)
        io.execute { runCatching { ch.send(m) } }
    }

    fun setListening(on: Boolean) {
        receiver?.setListening(on)
        _ui.update { it.copy(listening = on) }
    }

    fun setTalking(on: Boolean): Boolean {
        val rx = receiver ?: return false
        val ok = rx.setTalking(on)
        if (ok) _ui.update { it.copy(talking = on) }
        return ok
    }

    fun switchCamera() = cmd("switch")
    fun setQuality(q: VideoQuality) { cmd("quality") { put("v", q.name) }; _ui.update { it.copy(quality = q) } }
    fun setNight(mode: String) { cmd("night") { put("v", mode) }; _ui.update { it.copy(nightMode = mode) } }
    fun playSound(id: SoundId, minutes: Int) = cmd("play") { put("id", id.name); put("min", minutes) }
    fun stopSound() = cmd("stop")
    fun setVolume(v: Float) { cmd("vol") { put("v", v.toDouble()) }; _ui.update { it.copy(volume = v) } }
    fun pushSensitivity() = cmd("cfg") { put("cry", prefs.crySensitivity); put("motion", prefs.motionSensitivity) }
    fun requestFamily() = cmd("family")
    fun revoke(parentId: String) { cmd("revoke") { put("id", parentId) }; scope?.launch { delay(600); requestFamily() } }
    fun dismissBanner() = _ui.update { it.copy(banner = null) }

    /** Guarda en la galería del teléfono del padre una foto del video actual. */
    fun takePhoto(onDone: (Boolean) -> Unit) {
        val track = _video.value ?: return onDone(false)
        val fired = AtomicBoolean(false)
        val sink = object : VideoSink {
            override fun onFrame(frame: VideoFrame) {
                if (!fired.compareAndSet(false, true)) return
                val i420 = frame.buffer.toI420()
                val rotation = frame.rotation
                val sinkRef = this
                io.execute {
                    runCatching { track.removeSink(sinkRef) }
                    val ok = runCatching {
                        val bmp = i420ToBitmap(i420!!, rotation)
                        saveToGallery(bmp)
                    }.isSuccess
                    i420?.release()
                    if (ok) app.events.add(EventType.PHOTO)
                    onDone(ok)
                }
            }
        }
        track.addSink(sink)
    }

    private fun i420ToBitmap(b: VideoFrame.I420Buffer, rotation: Int): Bitmap {
        val w = b.width; val h = b.height
        val nv21 = ByteArray(w * h * 3 / 2)
        val y = b.dataY; val u = b.dataU; val v = b.dataV
        for (r in 0 until h) { y.position(r * b.strideY); y.get(nv21, r * w, w) }
        var o = w * h
        val cw = w / 2; val ch = h / 2
        for (r in 0 until ch) for (c in 0 until cw) {
            nv21[o++] = v.get(r * b.strideV + c)
            nv21[o++] = u.get(r * b.strideU + c)
        }
        val out = ByteArrayOutputStream()
        YuvImage(nv21, ImageFormat.NV21, w, h, null).compressToJpeg(Rect(0, 0, w, h), 92, out)
        val bmp = BitmapFactory.decodeByteArray(out.toByteArray(), 0, out.size())
        if (rotation == 0) return bmp
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rotation.toFloat()) }, true)
    }

    @Suppress("DEPRECATION")
    private fun saveToGallery(bmp: Bitmap) {
        val name = "ProBaby_" + System.currentTimeMillis() + ".jpg"
        val resolver = appCtx.contentResolver
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/ProBaby")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("insert")
            resolver.openOutputStream(uri)!!.use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            values.clear(); values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } else {
            MediaStore.Images.Media.insertImage(resolver, bmp, name, "ProBaby") ?: error("insert")
        }
    }
}
