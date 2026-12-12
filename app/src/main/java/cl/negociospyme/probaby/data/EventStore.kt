package cl.negociospyme.probaby.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

enum class EventType(val label: String) {
    CRY("Posible llanto"),
    MOTION("Movimiento"),
    LOW_BATTERY("Batería baja en la cámara"),
    DISCONNECTED("Conexión perdida"),
    RECONNECTED("Conexión recuperada"),
    PHOTO("Foto guardada"),
    SOUND("Sonido iniciado"),
    SLEEP_START("Se durmió"),
    SLEEP_END("Despertó"),
}

data class BabyEvent(val id: Long, val ts: Long, val type: EventType, val detail: String)
data class SleepSession(val id: Long, val start: Long, val end: Long?)

/** Historial local de eventos y sueño. Nunca se guardan imágenes ni audio. */
class EventStore(context: Context) : SQLiteOpenHelper(context, "probaby.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE events(id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER NOT NULL, type TEXT NOT NULL, detail TEXT)")
        db.execSQL("CREATE INDEX ev_ts ON events(ts)")
        db.execSQL("CREATE TABLE sleep(id INTEGER PRIMARY KEY AUTOINCREMENT, start INTEGER NOT NULL, `end` INTEGER)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldV: Int, newV: Int) {}

    fun add(type: EventType, detail: String = "", ts: Long = System.currentTimeMillis()) {
        writableDatabase.insert("events", null, ContentValues().apply {
            put("ts", ts); put("type", type.name); put("detail", detail)
        })
        // Retención: 30 días en el plan gratuito.
        writableDatabase.delete("events", "ts < ?", arrayOf((ts - 30L * 86_400_000).toString()))
    }

    fun events(since: Long, limit: Int = 300): List<BabyEvent> {
        val out = ArrayList<BabyEvent>()
        readableDatabase.rawQuery("SELECT id, ts, type, detail FROM events WHERE ts >= ? ORDER BY ts DESC LIMIT $limit", arrayOf(since.toString())).use { c ->
            while (c.moveToNext()) {
                val t = runCatching { EventType.valueOf(c.getString(2)) }.getOrNull() ?: continue
                out.add(BabyEvent(c.getLong(0), c.getLong(1), t, c.getString(3) ?: ""))
            }
        }
        return out
    }

    fun openSleep(): SleepSession? = readableDatabase.rawQuery("SELECT id, start FROM sleep WHERE `end` IS NULL ORDER BY start DESC LIMIT 1", null).use { c ->
        if (c.moveToFirst()) SleepSession(c.getLong(0), c.getLong(1), null) else null
    }

    fun startSleep() {
        if (openSleep() != null) return
        writableDatabase.insert("sleep", null, ContentValues().apply { put("start", System.currentTimeMillis()) })
        add(EventType.SLEEP_START)
    }

    fun endSleep() {
        val s = openSleep() ?: return
        writableDatabase.update("sleep", ContentValues().apply { put("end", System.currentTimeMillis()) }, "id = ?", arrayOf(s.id.toString()))
        add(EventType.SLEEP_END)
    }

    fun sleeps(since: Long): List<SleepSession> {
        val out = ArrayList<SleepSession>()
        readableDatabase.rawQuery("SELECT id, start, `end` FROM sleep WHERE start >= ? OR `end` IS NULL ORDER BY start DESC", arrayOf(since.toString())).use { c ->
            while (c.moveToNext()) out.add(SleepSession(c.getLong(0), c.getLong(1), if (c.isNull(2)) null else c.getLong(2)))
        }
        return out
    }

    fun clear() {
        writableDatabase.delete("events", null, null)
        writableDatabase.delete("sleep", null, null)
    }
}
