package cl.negociospyme.probaby.session

import cl.negociospyme.probaby.data.AuthorizedParent
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError

/**
 * Lado cámara de la conexión remota: escucha el buzón de cada padre autorizado y abre
 * una sesión cuando un padre envía "hello" cifrado con su propio token.
 */
class CameraRemote(private val cameraId: String, private val onSession: (RemoteChannel) -> Unit) {
    private class Watch(val parent: AuthorizedParent, val listener: ChildEventListener) {
        @Volatile var channel: RemoteChannel? = null
    }

    private val watches = HashMap<String, Watch>()

    @Synchronized
    fun refresh(parents: List<AuthorizedParent>) {
        val ids = parents.map { it.id }.toSet()
        watches.keys.filter { it !in ids }.forEach { id -> watches.remove(id)?.let { detach(id, it) } }
        parents.filter { it.id !in watches }.forEach { p -> attach(p) }
    }

    private fun attach(p: AuthorizedParent) {
        val key = Remote.keyFor(p.token)
        val ref = Remote.inbox(cameraId, p.id, toCamera = true)
        lateinit var w: Watch
        val l = object : ChildEventListener {
            override fun onChildAdded(s: DataSnapshot, prev: String?) {
                s.ref.removeValue()
                val d = s.child("d").getValue(String::class.java) ?: return
                val m = Remote.open(key, "cam:${p.id}", d) ?: return
                val current = w.channel
                if (m.optString("t") == "hello" || current == null || current.closed) {
                    if (m.optString("t") != "hello") return
                    current?.close()
                    val ch = RemoteChannel(cameraId, p.id, p.token, asCamera = true, peerId = p.id, peerName = p.name)
                    w.channel = ch
                    onSession(ch)
                } else {
                    current.deliver(m)
                }
            }
            override fun onChildChanged(s: DataSnapshot, prev: String?) {}
            override fun onChildRemoved(s: DataSnapshot) {}
            override fun onChildMoved(s: DataSnapshot, prev: String?) {}
            override fun onCancelled(e: DatabaseError) {}
        }
        w = Watch(p, l)
        watches[p.id] = w
        ref.addChildEventListener(l)
    }

    private fun detach(id: String, w: Watch) {
        Remote.inbox(cameraId, id, toCamera = true).removeEventListener(w.listener)
        w.channel?.close()
    }

    @Synchronized
    fun stop() {
        watches.forEach { (id, w) -> detach(id, w) }
        watches.clear()
    }
}
