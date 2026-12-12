package cl.negociospyme.probaby.session

import cl.negociospyme.probaby.tr
import cl.negociospyme.probaby.trf
import android.content.Context
import android.net.Uri
import cl.negociospyme.core.detect.SoundAnalyzer
import cl.negociospyme.core.rtc.CameraStreamer
import cl.negociospyme.core.rtc.RtcEnv
import cl.negociospyme.core.rtc.VideoQuality
import cl.negociospyme.core.sound.SoundId
import cl.negociospyme.core.sound.SoundSynth
import cl.negociospyme.core.transport.LanAdvertiser
import cl.negociospyme.core.transport.MsgChannel
import cl.negociospyme.core.transport.NetUtil
import cl.negociospyme.core.transport.SecureChannel
import cl.negociospyme.core.util.Battery
import cl.negociospyme.probaby.ProBabyApp
import cl.negociospyme.probaby.data.AuthorizedParent
import cl.negociospyme.probaby.data.EventType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import org.webrtc.PeerConnection
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

data class OnlineParent(val id: String, val name: String, val streaming: Boolean)

data class CameraUi(
    val running: Boolean = false,
    val error: String? = null,
    val parents: List<OnlineParent> = emptyList(),
    val pairingOpen: Boolean = false,
    val pairingCode: String = "",
    val pairingQr: String = "",
    val pairingExpiresAt: Long = 0,
    val ip: String? = null,
    val port: Int = 0,
    val battery: Int = -1,
    val charging: Boolean = false,
    val level: Float = 0f,
    val nightActive: Boolean = false,
    val nightMode: String = "auto",
    val sound: SoundId? = null,
    val soundEndsAt: Long = 0,
    val quality: VideoQuality = VideoQuality.MEDIUM,
    val lowPower: Boolean = false,
    val justPaired: String? = null,
)

/** Motor del teléfono que queda junto al bebé. Vive mientras corre [CameraService]. */
object CameraSession {
    const val PORT = 47800
    private const val MAX_PARENTS = 4
    private const val PAIRING_WINDOW_MS = 5 * 60_000L

    private val _ui = MutableStateFlow(CameraUi())
    val ui: StateFlow<CameraUi> = _ui

    var streamer: CameraStreamer? = null
        private set
    private var scope: CoroutineScope? = null
    private var server: ServerSocket? = null
    private var advertiser: LanAdvertiser? = null
    private val synth = SoundSynth()
    /** Hilo único de envío: los callbacks de audio/video nunca se bloquean por la red. */
    private val io = Executors.newSingleThreadExecutor()
    private val clients = ConcurrentHashMap<String, MsgChannel>()
    private val lastLvl = ConcurrentHashMap<String, Long>()
    private var remote: CameraRemote? = null
    @Volatile private var iceServers: List<PeerConnection.IceServer> = emptyList()
    private val streaming = ConcurrentHashMap.newKeySet<String>()
    private lateinit var appCtx: Context
    private var pairFailures = 0
    private var pairJob: Job? = null
    @Volatile private var darkFrames = 0
    @Volatile private var brightFrames = 0

    private val app get() = ProBabyApp.instance
    private val prefs get() = app.prefs

    private val analyzer = SoundAnalyzer(
        onLevel = { v -> _ui.update { it.copy(level = v) }; broadcast(JSONObject().put("t", "lvl").put("v", v.toDouble())) },
        onCry = {
            io.execute { app.events.add(EventType.CRY) }
            broadcast(JSONObject().put("t", "ev").put("k", "cry").put("ts", System.currentTimeMillis()))
        },
    )

    val cameraName: String get() = prefs.babyName.ifBlank { tr("Bebé") }

    private val _remoteOn = MutableStateFlow(false)
    /** true cuando la cámara también acepta conexiones por internet. */
    val remoteOn: StateFlow<Boolean> = _remoteOn

    private suspend fun startRemote() {
        if (!Remote.available(appCtx)) return
        val uid = Remote.signIn(appCtx) ?: return
        Remote.claimRoom(prefs.deviceId, uid)
        iceServers = Remote.iceServers(appCtx)
        val r = CameraRemote(prefs.deviceId) { ch -> scope?.launch { serveParent(ch) } }
        r.refresh(prefs.parents())
        remote = r
        _remoteOn.value = true
    }

    fun start(context: Context) {
        if (_ui.value.running) return
        appCtx = context.applicationContext
        val sc = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = sc
        analyzer.sensitivity = prefs.crySensitivity
        try {
            RtcEnv.routeToSpeaker(appCtx, true)
            val s = CameraStreamer(appCtx,
                onSamples = { b, r, c -> analyzer.feed(b, r, c) },
                onMotion = { score ->
                    io.execute { app.events.add(EventType.MOTION) }
                    broadcast(JSONObject().put("t", "ev").put("k", "motion").put("v", score.toDouble()).put("ts", System.currentTimeMillis()))
                },
                onBrightness = { b -> autoNight(b) },
            )
            s.processor.motionSensitivity = prefs.motionSensitivity
            runCatching { s.setQuality(VideoQuality.valueOf(prefs.quality)) }
            streamer = s
        } catch (e: Exception) {
            _ui.update { it.copy(error = trf("No se pudo abrir la cámara: %s", e.message ?: "")) }
            stop()
            return
        }
        synth.onStopped = { _ui.update { it.copy(sound = null, soundEndsAt = 0) }; analyzer.playbackActive = false; pushState() }

        val ss = runCatching { ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(PORT)) } }
            .getOrElse { ServerSocket(0) }
        server = ss
        advertiser = LanAdvertiser(appCtx).also { it.start(ss.localPort, prefs.deviceId, trf("Cámara de %s", cameraName)) }
        _ui.update { it.copy(running = true, error = null, port = ss.localPort, ip = NetUtil.localIpv4(), quality = streamer?.quality ?: VideoQuality.MEDIUM) }

        sc.launch { acceptLoop(ss) }
        sc.launch { runCatching { startRemote() } }
        sc.launch {
            var tick = 0
            while (isActive) {
                broadcast(JSONObject().put("t", "ping"))
                if (tick % 5 == 0) sendBattery()
                if (tick % 15 == 0) _ui.update { it.copy(ip = NetUtil.localIpv4()) }
                tick++
                delay(4000)
            }
        }
        if (prefs.parents().isEmpty()) openPairing()
    }

    fun stop() {
        closePairing()
        synth.stop()
        remote?.stop(); remote = null; _remoteOn.value = false
        clients.values.forEach { it.close() }
        clients.clear(); streaming.clear()
        runCatching { server?.close() }; server = null
        advertiser?.stop(); advertiser = null
        streamer?.release(); streamer = null
        scope?.cancel(); scope = null
        if (::appCtx.isInitialized) RtcEnv.routeToSpeaker(appCtx, false)
        _ui.update { CameraUi(error = it.error) }
    }

    // ---------------- Vinculación ----------------

    private fun newCode(): String = (SecureRandom().nextInt(900_000) + 100_000).toString()
    private fun newSecret(): String = SecureChannel.randomToken().replace('+', '-').replace('/', '_').trimEnd('=')

    fun openPairing() {
        val ip = NetUtil.localIpv4() ?: ""
        val port = server?.localPort ?: PORT
        val secret = newSecret()
        val qr = Uri.Builder().scheme("probaby").authority("pair")
            .appendQueryParameter("v", "1")
            .appendQueryParameter("id", prefs.deviceId)
            .appendQueryParameter("n", trf("Cámara de %s", cameraName))
            .appendQueryParameter("h", ip)
            .appendQueryParameter("p", port.toString())
            .appendQueryParameter("s", secret)
            .build().toString()
        pairFailures = 0
        val expires = System.currentTimeMillis() + PAIRING_WINDOW_MS
        _ui.update { it.copy(pairingOpen = true, pairingCode = newCode(), pairingQr = qr, pairingExpiresAt = expires, ip = ip, justPaired = null) }
        pairSecret = secret
        pairJob?.cancel()
        pairJob = scope?.launch { delay(PAIRING_WINDOW_MS); closePairing() }
    }

    @Volatile private var pairSecret: String? = null

    fun closePairing() {
        pairJob?.cancel(); pairJob = null
        pairSecret = null
        _ui.update { it.copy(pairingOpen = false, pairingCode = "", pairingQr = "") }
    }

    fun dismissPaired() = _ui.update { it.copy(justPaired = null) }

    private fun keyFor(peerId: String, mode: String): ByteArray? {
        val u = _ui.value
        return when (mode) {
            SecureChannel.MODE_AUTH -> prefs.parents().firstOrNull { it.id == peerId }?.let { SecureChannel.tokenBytes(it.token) }
            SecureChannel.MODE_PAIR_QR -> if (u.pairingOpen) pairSecret?.let { SecureChannel.pairingKey(it, prefs.deviceId) } else null
            SecureChannel.MODE_PAIR_CODE -> if (u.pairingOpen && u.pairingCode.isNotEmpty()) SecureChannel.pairingKey(u.pairingCode, prefs.deviceId) else null
            else -> null
        }
    }

    private fun acceptLoop(ss: ServerSocket) {
        while (!ss.isClosed) {
            val sock = runCatching { ss.accept() }.getOrNull() ?: break
            scope?.launch {
                val ch = try {
                    SecureChannel.accept(sock, prefs.deviceId, trf("Cámara de %s", cameraName), ::keyFor)
                } catch (e: Exception) {
                    if (e.message?.startsWith("bad_client_proof:pair") == true) onPairFailure()
                    runCatching { sock.close() }
                    return@launch
                }
                if (ch.mode == SecureChannel.MODE_AUTH) serveParent(ch) else completePairing(ch)
            }
        }
    }

    private fun onPairFailure() {
        pairFailures++
        if (pairFailures >= 5) {
            // Demasiados intentos: se cambia el código.
            pairFailures = 0
            _ui.update { if (it.pairingOpen) it.copy(pairingCode = newCode()) else it }
        }
    }

    private fun completePairing(ch: SecureChannel) {
        try {
            if (prefs.parents().size >= 8) throw IllegalStateException("full")
            val token = SecureChannel.randomToken()
            val name = ch.peerName.ifBlank { "Padre" }.take(30)
            prefs.saveParent(AuthorizedParent(ch.peerId, name, token, System.currentTimeMillis(), 0))
            ch.send(JSONObject().put("t", "paired").put("token", token).put("cid", prefs.deviceId)
                .put("name", trf("Cámara de %s", cameraName)).put("baby", cameraName))
            // Espera la confirmación (trae el id de Firebase del padre para la conexión remota).
            val ok = runCatching { ch.receive() }.getOrNull()
            val uid = ok?.optString("uid").orEmpty()
            if (uid.isNotBlank()) registerUid(ch.peerId, uid)
            remote?.refresh(prefs.parents())
            closePairing()
            _ui.update { it.copy(justPaired = name) }
        } catch (_: Exception) {
        } finally {
            ch.close()
        }
    }

    // ---------------- Sesión con un padre ----------------

    private fun registerUid(parentId: String, uid: String) {
        prefs.setParentUid(parentId, uid)
        if (remote != null) scope?.launch { Remote.addMember(prefs.deviceId, uid) }
    }

    private fun serveParent(ch: MsgChannel) {
        val id = ch.peerId
        if (clients.size >= MAX_PARENTS && !clients.containsKey(id)) {
            runCatching { ch.send(JSONObject().put("t", "busy")) }
            ch.close(); return
        }
        clients.remove(id)?.close()
        clients[id] = ch
        prefs.touchParent(id)
        refreshParents()
        runCatching {
            sendState(ch)
            sendBattery(ch)
            while (!ch.closed) {
                val m = ch.receive()
                when (m.optString("t")) {
                    "start" -> startStream(id, ch)
                    "sdp", "ice" -> streamer?.handleSignal(id, m)
                    "cmd" -> command(id, m)
                    "uid" -> m.optString("uid").takeIf { it.isNotBlank() }?.let { registerUid(id, it) }
                    "plan" -> m.optLong("until").let { u -> if (u > prefs.familyUntil) { prefs.familyUntil = u; pushState() } }
                    "bye" -> break
                }
            }
        }
        if (clients[id] === ch) clients.remove(id)
        streaming.remove(id)
        streamer?.removePeer(id)
        ch.close()
        refreshParents()
    }

    private fun startStream(id: String, ch: MsgChannel) {
        val s = streamer ?: return
        s.connectPeer(id, iceServers, { m -> runCatching { ch.send(m) } }) { state ->
            if (state == PeerConnection.PeerConnectionState.CONNECTED) streaming.add(id) else if (
                state == PeerConnection.PeerConnectionState.FAILED || state == PeerConnection.PeerConnectionState.CLOSED) streaming.remove(id)
            refreshParents()
        }
    }

    private fun command(fromId: String, m: JSONObject) {
        val s = streamer
        when (m.optString("c")) {
            "switch" -> s?.switchCamera { pushState() }
            "quality" -> runCatching { VideoQuality.valueOf(m.getString("v")) }.getOrNull()?.let { q ->
                s?.setQuality(q); prefs.quality = q.name; _ui.update { it.copy(quality = q) }
            }
            "night" -> setNightMode(m.optString("v", "auto"))
            "play" -> runCatching { SoundId.valueOf(m.getString("id")) }.getOrNull()?.let { playSound(it, m.optInt("min", 30)) }
            "stop" -> synth.stop()
            "vol" -> synth.volume = m.optDouble("v", 0.6).toFloat().coerceIn(0.05f, 1f)
            "cfg" -> {
                val cry = m.optInt("cry", prefs.crySensitivity).coerceIn(1, 3)
                val mot = m.optInt("motion", prefs.motionSensitivity).coerceIn(1, 3)
                prefs.crySensitivity = cry; prefs.motionSensitivity = mot
                analyzer.sensitivity = cry
                s?.processor?.motionSensitivity = mot
            }
            "family" -> clients[fromId]?.let { sendFamily(it) }
            "revoke" -> revoke(m.optString("id"))
        }
        pushState()
    }

    fun playSound(id: SoundId, minutes: Int) {
        synth.play(id, minutes)
        analyzer.playbackActive = true
        _ui.update { it.copy(sound = id, soundEndsAt = synth.stopAtMs) }
        app.events.add(EventType.SOUND, id.title)
        pushState()
    }

    fun stopSound() = synth.stop()

    fun revoke(parentId: String) {
        val uid = prefs.parents().firstOrNull { it.id == parentId }?.uid.orEmpty()
        if (uid.isNotBlank() && remote != null) scope?.launch { Remote.removeMember(prefs.deviceId, uid) }
        prefs.removeParent(parentId)
        remote?.refresh(prefs.parents())
        clients.remove(parentId)?.let { runCatching { it.send(JSONObject().put("t", "revoked")) }; it.close() }
        streamer?.removePeer(parentId)
        refreshParents()
    }

    fun setNightMode(mode: String) {
        _ui.update { it.copy(nightMode = mode) }
        val on = when (mode) { "on" -> true; "off" -> false; else -> _ui.value.nightActive }
        streamer?.processor?.nightMode = on
        _ui.update { it.copy(nightActive = on) }
    }

    private fun autoNight(brightness: Float) {
        if (_ui.value.nightMode != "auto") return
        if (brightness < 0.14f) { darkFrames++; brightFrames = 0 } else if (brightness > 0.30f) { brightFrames++; darkFrames = 0 }
        val active = _ui.value.nightActive
        if (!active && darkFrames > 6) { streamer?.processor?.nightMode = true; _ui.update { it.copy(nightActive = true) }; pushState() }
        if (active && brightFrames > 6) { streamer?.processor?.nightMode = false; _ui.update { it.copy(nightActive = false) }; pushState() }
    }

    fun setLowPower(on: Boolean) {
        _ui.update { it.copy(lowPower = on) }
        if (on) streamer?.setQuality(VideoQuality.LOW)
        else runCatching { streamer?.setQuality(VideoQuality.valueOf(prefs.quality)) }
        _ui.update { it.copy(quality = streamer?.quality ?: it.quality) }
        pushState()
    }

    // ---------------- Envío ----------------

    private fun stateJson(): JSONObject {
        val u = _ui.value
        return JSONObject().put("t", "state")
            .put("baby", cameraName)
            .put("quality", u.quality.name)
            .put("front", streamer?.frontCamera ?: false)
            .put("night", u.nightMode).put("nightOn", u.nightActive)
            .put("sound", u.sound?.name ?: JSONObject.NULL)
            .put("soundEnd", u.soundEndsAt)
            .put("vol", synth.volume.toDouble())
            .put("parents", clients.size)
            .put("lowPower", u.lowPower)
            .put("familyUntil", prefs.familyUntil)
    }

    private fun sendState(ch: MsgChannel) = runCatching { ch.send(stateJson()) }
    private fun pushState() = broadcast(stateJson())

    private fun sendBattery(ch: MsgChannel? = null) {
        if (!::appCtx.isInitialized) return
        val b = Battery.read(appCtx)
        _ui.update { it.copy(battery = b.percent, charging = b.charging) }
        val m = JSONObject().put("t", "bat").put("p", b.percent).put("c", b.charging)
        if (ch != null) runCatching { ch.send(m) } else broadcast(m)
    }

    private fun sendFamily(ch: MsgChannel) {
        val arr = JSONArray()
        prefs.parents().forEach { p ->
            arr.put(JSONObject().put("id", p.id).put("name", p.name).put("added", p.addedAt).put("online", clients.containsKey(p.id)))
        }
        runCatching { ch.send(JSONObject().put("t", "family").put("list", arr)) }
    }

    private fun broadcast(m: JSONObject) {
        if (clients.isEmpty()) return
        val isLvl = m.optString("t") == "lvl"
        io.execute {
            val now = System.currentTimeMillis()
            clients.values.forEach { ch ->
                // Por internet el nivel de sonido se envía cada 2 s para ahorrar datos.
                if (isLvl && ch.isRemote) {
                    if (now - (lastLvl[ch.peerId] ?: 0L) < 2000) return@forEach
                    lastLvl[ch.peerId] = now
                }
                runCatching { ch.send(m) }.onFailure { ch.close() }
            }
        }
    }

    private fun refreshParents() {
        val names = prefs.parents().associateBy { it.id }
        _ui.update { u -> u.copy(parents = clients.keys.map { OnlineParent(it, names[it]?.name ?: "Padre", streaming.contains(it)) }) }
        if (_ui.value.running) pushState()
    }
}
