package cl.negociospyme.probaby.session

import android.content.Context
import android.util.Base64
import cl.negociospyme.core.transport.MsgChannel
import cl.negociospyme.core.transport.SecureChannel
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.webrtc.PeerConnection
import java.io.IOException
import java.security.SecureRandom
import java.util.concurrent.LinkedBlockingDeque
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Conexión remota (datos móviles / otra red) usando Firebase solo como buzón de señalización.
 *
 * - Cada teléfono inicia sesión anónima en Firebase.
 * - La cámara es dueña de la sala `rooms/{idCámara}` y autoriza el uid de cada padre vinculado.
 * - Todos los mensajes van cifrados de extremo a extremo con una clave derivada del token
 *   de vinculación (AES-256-GCM): Firebase no puede leerlos.
 * - El video y el audio NO pasan por Firebase: van por WebRTC (directo o vía TURN).
 */
object Remote {
    fun available(ctx: Context): Boolean = runCatching { FirebaseApp.getApps(ctx).isNotEmpty() }.getOrDefault(false)

    private fun db(): DatabaseReference = FirebaseDatabase.getInstance().reference

    suspend fun signIn(ctx: Context): String? {
        if (!available(ctx)) return null
        val auth = FirebaseAuth.getInstance()
        auth.currentUser?.let { return it.uid }
        return withTimeoutOrNull(10_000) { runCatching { auth.signInAnonymously().await().user?.uid }.getOrNull() }
    }

    fun uid(): String? = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull()

    fun room(cameraId: String): DatabaseReference = db().child("rooms").child(cameraId)

    /** La cámara reclama su sala (solo funciona si está libre o ya es suya). */
    suspend fun claimRoom(cameraId: String, uid: String) {
        runCatching { room(cameraId).child("owner").setValue(uid).await() }
    }

    suspend fun addMember(cameraId: String, uid: String) {
        runCatching { room(cameraId).child("members").child(uid).setValue(true).await() }
    }

    suspend fun removeMember(cameraId: String, uid: String) {
        runCatching { room(cameraId).child("members").child(uid).removeValue().await() }
    }

    @Volatile private var cachedIce: List<PeerConnection.IceServer>? = null

    /** STUN público + TURN propio si está configurado en `config/ice` de Firebase. */
    suspend fun iceServers(ctx: Context): List<PeerConnection.IceServer> {
        cachedIce?.let { return it }
        val list = mutableListOf(
            PeerConnection.IceServer.builder(listOf("stun:stun.l.google.com:19302", "stun:stun1.l.google.com:19302")).createIceServer()
        )
        if (available(ctx) && uid() != null) {
            val snap = withTimeoutOrNull(4000) { runCatching { db().child("config").child("ice").get().await() }.getOrNull() }
            snap?.children?.forEach { s ->
                val url = s.child("url").getValue(String::class.java) ?: return@forEach
                val b = PeerConnection.IceServer.builder(url)
                s.child("user").getValue(String::class.java)?.let { b.setUsername(it) }
                s.child("pass").getValue(String::class.java)?.let { b.setPassword(it) }
                list.add(b.createIceServer())
            }
            cachedIce = list
        }
        return list
    }

    // ---------------- Cifrado de extremo a extremo ----------------

    private val rnd = SecureRandom()

    fun keyFor(token: String): SecretKeySpec =
        SecretKeySpec(SecureChannel.hmac(SecureChannel.tokenBytes(token), "probaby-remote-v1".toByteArray()), "AES")

    fun seal(key: SecretKeySpec, aad: String, msg: JSONObject): String {
        val iv = ByteArray(12).also { rnd.nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        c.updateAAD(aad.toByteArray())
        msg.put("_ts", System.currentTimeMillis())
        return Base64.encodeToString(iv + c.doFinal(msg.toString().toByteArray()), Base64.NO_WRAP)
    }

    fun open(key: SecretKeySpec, aad: String, data: String): JSONObject? = runCatching {
        val all = Base64.decode(data, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, all, 0, 12))
        c.updateAAD(aad.toByteArray())
        val m = JSONObject(String(c.doFinal(all, 12, all.size - 12)))
        // Mensajes viejos (repetidos o atrasados) se descartan.
        if (kotlin.math.abs(System.currentTimeMillis() - m.optLong("_ts")) > 120_000) null else m
    }.getOrNull()

    fun inbox(cameraId: String, parentId: String, toCamera: Boolean): DatabaseReference =
        room(cameraId).child("inbox").child(parentId).child(if (toCamera) "cam" else "mon")
}

/**
 * Canal remoto. Del lado del monitor escucha su buzón; del lado de la cámara los mensajes
 * llegan mediante [deliver] desde [CameraRemote].
 */
class RemoteChannel(
    private val cameraId: String,
    private val parentId: String,
    token: String,
    private val asCamera: Boolean,
    override val peerId: String,
    override val peerName: String,
) : MsgChannel {
    override val isRemote = true
    private val key = Remote.keyFor(token)
    private val queue = LinkedBlockingDeque<JSONObject>()
    private val out = Remote.inbox(cameraId, parentId, toCamera = !asCamera)
    private val aadOut = if (asCamera) "mon:$parentId" else "cam:$parentId"
    private val aadIn = if (asCamera) "cam:$parentId" else "mon:$parentId"
    @Volatile override var closed = false
        private set
    private var listener: ChildEventListener? = null

    /** Solo el monitor escucha por sí mismo. */
    fun listen() {
        val ref = Remote.inbox(cameraId, parentId, toCamera = false)
        val l = object : ChildEventListener {
            override fun onChildAdded(s: DataSnapshot, prev: String?) {
                s.ref.removeValue()
                s.child("d").getValue(String::class.java)?.let { d -> Remote.open(key, aadIn, d)?.let { queue.offer(it) } }
            }
            override fun onChildChanged(s: DataSnapshot, prev: String?) {}
            override fun onChildRemoved(s: DataSnapshot) {}
            override fun onChildMoved(s: DataSnapshot, prev: String?) {}
            override fun onCancelled(e: DatabaseError) { close() }
        }
        listener = l
        ref.addChildEventListener(l)
    }

    /** Espera el primer mensaje del otro lado sin consumirlo. */
    fun waitFirst(seconds: Long): Boolean {
        val m = queue.poll(seconds, TimeUnit.SECONDS) ?: return false
        queue.offerFirst(m)
        return m.optString("t") != "_close"
    }

    fun deliver(m: JSONObject) { if (!closed) queue.offer(m) }

    fun openIncoming(data: String): JSONObject? = Remote.open(key, aadIn, data)

    override fun send(msg: JSONObject) {
        if (closed) throw IOException("closed")
        out.push().setValue(mapOf("d" to Remote.seal(key, aadOut, msg)))
    }

    override fun receive(): JSONObject {
        while (true) {
            if (closed) throw IOException("closed")
            val m = queue.poll(TIMEOUT_S, TimeUnit.SECONDS) ?: throw IOException("timeout")
            if (m.optString("t") == "_close") throw IOException("closed")
            return m
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        listener?.let { Remote.inbox(cameraId, parentId, toCamera = false).removeEventListener(it) }
        queue.offer(JSONObject().put("t", "_close"))
    }

    companion object { const val TIMEOUT_S = 20L }
}
