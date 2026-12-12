package cl.negociospyme.probaby.session

import android.content.Context
import android.net.Uri
import cl.negociospyme.core.transport.FoundCamera
import cl.negociospyme.core.transport.LanBrowser
import cl.negociospyme.core.transport.SecureChannel
import cl.negociospyme.probaby.ProBabyApp
import cl.negociospyme.probaby.data.PairedCamera
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.coroutines.resume

data class QrPayload(val cameraId: String, val name: String, val host: String, val port: Int, val secret: String)

object Pairing {
    fun parseQr(text: String): QrPayload? = runCatching {
        val u = Uri.parse(text)
        if (u.scheme != "probaby" || u.authority != "pair") return null
        QrPayload(
            u.getQueryParameter("id")!!, u.getQueryParameter("n") ?: "Cámara",
            u.getQueryParameter("h") ?: "", u.getQueryParameter("p")?.toInt() ?: CameraSession.PORT,
            u.getQueryParameter("s")!!,
        )
    }.getOrNull()

    class PairError(msg: String) : Exception(msg)

    /** Busca en la red local una cámara concreta (o la primera, si [cameraId] es null). */
    suspend fun findOnLan(context: Context, cameraId: String?, timeoutMs: Long = 5000): FoundCamera? =
        withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                val holder = arrayOfNulls<LanBrowser>(1)
                val b = LanBrowser(context) { f ->
                    if ((cameraId == null || f.cameraId == cameraId) && cont.isActive) {
                        holder[0]?.stop(); cont.resume(f)
                    }
                }
                holder[0] = b
                b.start()
                cont.invokeOnCancellation { b.stop() }
            }
        }

    fun connectSocket(host: String, port: Int, timeoutMs: Int = 3000): Socket? = runCatching {
        Socket().apply { connect(InetSocketAddress(host, port), timeoutMs) }
    }.getOrNull()

    /**
     * Emparejamiento con la cámara. [secret] es el secreto del QR o el código de 6 dígitos.
     * Devuelve la cámara guardada (con su token propio para este teléfono).
     */
    suspend fun pair(context: Context, host: String, port: Int, cameraId: String, secret: String, viaQr: Boolean): PairedCamera =
        withContext(Dispatchers.IO) {
            val prefs = ProBabyApp.instance.prefs
            val myUid = Remote.signIn(context) ?: ""
            var h = host; var p = port
            var sock = if (h.isNotBlank()) connectSocket(h, p) else null
            if (sock == null) {
                val f = findOnLan(context, cameraId) ?: throw PairError("No encontramos la cámara. Revisa que ambos teléfonos estén en la misma red WiFi.")
                h = f.host; p = f.port
                sock = connectSocket(h, p) ?: throw PairError("No pudimos conectar con la cámara.")
            }
            val mode = if (viaQr) SecureChannel.MODE_PAIR_QR else SecureChannel.MODE_PAIR_CODE
            val ch = try {
                SecureChannel.connect(sock, prefs.deviceId, prefs.deviceName, mode,
                    SecureChannel.pairingKey(secret, cameraId), cameraId)
            } catch (e: SecureChannel.AuthException) {
                runCatching { sock.close() }
                throw PairError(if (e.message == "pairing_closed") "La cámara no está esperando vinculación. Toca \"Vincular a mamá o papá\" en el teléfono del bebé."
                    else if (viaQr) "El código QR ya no es válido. Genera uno nuevo en la cámara." else "El código no es correcto o expiró.")
            } catch (e: Exception) {
                runCatching { sock.close() }
                throw PairError(if (viaQr) "El código QR no es válido o expiró. Genera uno nuevo en la cámara."
                    else "El código no es correcto o expiró. Revísalo en la pantalla de la cámara.")
            }
            try {
                val m = ch.receive()
                if (m.optString("t") != "paired") throw PairError("Respuesta inesperada de la cámara.")
                val cam = PairedCamera(m.getString("cid"), m.optString("name", "Cámara"), m.getString("token"), h, p)
                prefs.saveCamera(cam)
                prefs.activeCameraId = cam.id
                if (prefs.babyName.isBlank()) prefs.babyName = m.optString("baby", "")
                runCatching { ch.send(JSONObject().put("t", "ok").put("uid", myUid)) }
                cam
            } finally {
                ch.close()
            }
        }
}
