package cl.negociospyme.core.transport

import org.json.JSONObject

/** Canal de mensajes entre la cámara y un monitor (WiFi local o remoto por internet). */
interface MsgChannel {
    val peerId: String
    val peerName: String
    val closed: Boolean
    /** true si el canal pasa por internet (se limitan los mensajes frecuentes). */
    val isRemote: Boolean
    fun send(msg: JSONObject)
    /** Bloqueante. Lanza IOException al cerrarse o si el otro lado deja de responder. */
    fun receive(): JSONObject
    fun close()
}
