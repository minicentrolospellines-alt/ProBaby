package cl.negociospyme.core.transport

import android.util.Base64
import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.Socket
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Canal cifrado y autenticado entre la cámara y un monitor.
 *
 * Handshake:
 *  1. Cada lado envía HELLO con su id, una clave efímera ECDH P-256 y un nonce.
 *  2. secreto = ECDH(efímeras) -> la clave de sesión se deriva con HMAC usando la
 *     clave de autenticación (token del dispositivo vinculado o clave de emparejamiento)
 *     y el hash de ambos HELLO (transcript).
 *  3. Ambos lados prueban conocer la clave de sesión (FIN). Sin la clave de
 *     autenticación correcta nadie puede completar el canal.
 *  4. Todo mensaje posterior va cifrado con AES-256-GCM.
 */
class SecureChannel private constructor(
    private val socket: Socket,
    private val input: DataInputStream,
    private val output: DataOutputStream,
    sessionKey: ByteArray,
    override val peerId: String,
    override val peerName: String,
    val mode: String,
) : MsgChannel {
    override val isRemote = false
    private val key = SecretKeySpec(sessionKey, "AES")
    private val rnd = SecureRandom()
    @Volatile override var closed = false
        private set

    val remoteAddress: String? get() = socket.inetAddress?.hostAddress

    @Synchronized
    override fun send(msg: JSONObject) {
        if (closed) throw IOException("closed")
        val iv = ByteArray(12).also { rnd.nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val ct = c.doFinal(msg.toString().toByteArray(Charsets.UTF_8))
        writeFrame(output, iv + ct)
    }

    /** Bloqueante. Lanza IOException al cerrarse o al expirar el timeout. */
    override fun receive(): JSONObject {
        val frame = readFrame(input)
        if (frame.size < 13) throw IOException("frame")
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, frame, 0, 12))
        val pt = c.doFinal(frame, 12, frame.size - 12)
        return JSONObject(String(pt, Charsets.UTF_8))
    }

    override fun close() {
        closed = true
        runCatching { socket.close() }
    }

    class AuthException(msg: String) : IOException(msg)

    companion object {
        const val MODE_AUTH = "auth"
        const val MODE_PAIR_QR = "pairqr"
        const val MODE_PAIR_CODE = "paircode"
        private const val VERSION = 1
        private const val MAX_FRAME = 512 * 1024
        const val HEARTBEAT_TIMEOUT_MS = 12_000

        private fun writeFrame(out: DataOutputStream, data: ByteArray) {
            out.writeInt(data.size)
            out.write(data)
            out.flush()
        }

        private fun readFrame(inp: DataInputStream): ByteArray {
            val len = inp.readInt()
            if (len <= 0 || len > MAX_FRAME) throw IOException("bad frame size")
            val b = ByteArray(len)
            inp.readFully(b)
            return b
        }

        private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
        private fun unb64(s: String) = Base64.decode(s, Base64.NO_WRAP)

        fun hmac(key: ByteArray, vararg parts: ByteArray): ByteArray {
            val m = Mac.getInstance("HmacSHA256")
            m.init(SecretKeySpec(key, "HmacSHA256"))
            parts.forEach { m.update(it) }
            return m.doFinal()
        }

        fun sha256(vararg parts: ByteArray): ByteArray {
            val d = MessageDigest.getInstance("SHA-256")
            parts.forEach { d.update(it) }
            return d.digest()
        }

        /** Clave de emparejamiento derivada del secreto QR o del código numérico. */
        fun pairingKey(secret: String, cameraId: String): ByteArray =
            sha256("probaby-pair-v1|".toByteArray(), cameraId.toByteArray(), "|".toByteArray(), secret.toByteArray())

        fun randomBytes(n: Int) = ByteArray(n).also { SecureRandom().nextBytes(it) }
        fun randomToken(): String = b64(randomBytes(32))
        fun tokenBytes(token: String): ByteArray = unb64(token)

        private class Ephemeral {
            val kp = KeyPairGenerator.getInstance("EC").apply {
                initialize(ECGenParameterSpec("secp256r1"))
            }.generateKeyPair()
            fun pub(): String = b64(kp.public.encoded)
            fun agree(peerPub: String): ByteArray {
                val pk = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(unb64(peerPub)))
                val ka = KeyAgreement.getInstance("ECDH")
                ka.init(kp.private)
                ka.doPhase(pk, true)
                return ka.generateSecret()
            }
        }

        private fun deriveSession(authKey: ByteArray, shared: ByteArray, helloC: ByteArray, helloS: ByteArray) =
            hmac(authKey, "probaby-session-v1".toByteArray(), shared, sha256(helloC, helloS))

        /** Lado monitor (cliente). */
        fun connect(
            socket: Socket,
            myId: String,
            myName: String,
            mode: String,
            authKey: ByteArray,
            expectedPeerId: String?,
        ): SecureChannel {
            socket.soTimeout = 8000
            socket.tcpNoDelay = true
            val inp = DataInputStream(socket.getInputStream().buffered())
            val out = DataOutputStream(socket.getOutputStream().buffered())
            val eph = Ephemeral()
            val hello = JSONObject()
                .put("v", VERSION).put("id", myId).put("name", myName).put("mode", mode)
                .put("pub", eph.pub()).put("n", b64(randomBytes(16)))
                .toString().toByteArray()
            writeFrame(out, hello)
            val sHelloBytes = readFrame(inp)
            val sHello = JSONObject(String(sHelloBytes))
            if (sHello.has("err")) throw AuthException(sHello.getString("err"))
            val peerId = sHello.getString("id")
            if (expectedPeerId != null && expectedPeerId != peerId) throw AuthException("wrong_peer")
            val session = deriveSession(authKey, eph.agree(sHello.getString("pub")), hello, sHelloBytes)
            writeFrame(out, hmac(session, "fin-client".toByteArray()))
            val fin = readFrame(inp)
            if (!MessageDigest.isEqual(fin, hmac(session, "fin-server".toByteArray()))) throw AuthException("bad_server_proof")
            socket.soTimeout = HEARTBEAT_TIMEOUT_MS
            return SecureChannel(socket, inp, out, session, peerId, sHello.optString("name"), mode)
        }

        /**
         * Lado cámara (servidor). [keyFor] devuelve la clave de autenticación para
         * (idDelPar, modo) o null si el dispositivo no está autorizado.
         */
        fun accept(
            socket: Socket,
            myId: String,
            myName: String,
            keyFor: (peerId: String, mode: String) -> ByteArray?,
        ): SecureChannel {
            socket.soTimeout = 8000
            socket.tcpNoDelay = true
            val inp = DataInputStream(socket.getInputStream().buffered())
            val out = DataOutputStream(socket.getOutputStream().buffered())
            val cHelloBytes = readFrame(inp)
            val cHello = JSONObject(String(cHelloBytes))
            val peerId = cHello.getString("id")
            val mode = cHello.getString("mode")
            val authKey = keyFor(peerId, mode)
            if (authKey == null) {
                writeFrame(out, JSONObject().put("err", if (mode == MODE_AUTH) "revoked" else "pairing_closed").toString().toByteArray())
                throw AuthException("unauthorized")
            }
            val eph = Ephemeral()
            val hello = JSONObject()
                .put("v", VERSION).put("id", myId).put("name", myName)
                .put("pub", eph.pub()).put("n", b64(randomBytes(16)))
                .toString().toByteArray()
            writeFrame(out, hello)
            val session = deriveSession(authKey, eph.agree(cHello.getString("pub")), cHelloBytes, hello)
            val fin = readFrame(inp)
            if (!MessageDigest.isEqual(fin, hmac(session, "fin-client".toByteArray()))) throw AuthException("bad_client_proof:$mode")
            writeFrame(out, hmac(session, "fin-server".toByteArray()))
            socket.soTimeout = HEARTBEAT_TIMEOUT_MS
            return SecureChannel(socket, inp, out, session, peerId, cHello.optString("name"), mode)
        }
    }
}
