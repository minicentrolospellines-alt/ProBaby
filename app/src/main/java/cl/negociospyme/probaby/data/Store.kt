package cl.negociospyme.probaby.data

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Cifra secretos (tokens de vinculación) con una clave del Android Keystore que nunca sale del equipo. */
object Vault {
    private const val ALIAS = "probaby_vault"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    fun seal(plain: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val ct = c.doFinal(plain.toByteArray())
        return Base64.encodeToString(c.iv + ct, Base64.NO_WRAP)
    }

    fun open(sealed: String): String? = runCatching {
        val all = Base64.decode(sealed, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, all, 0, 12))
        String(c.doFinal(all, 12, all.size - 12))
    }.getOrNull()

    fun wipe() {
        runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(ALIAS) }
    }
}

/** Cámara vinculada (guardada en el monitor). */
data class PairedCamera(val id: String, val name: String, val token: String, val host: String, val port: Int)

/** Padre autorizado (guardado en la cámara). */
data class AuthorizedParent(val id: String, val name: String, val token: String, val addedAt: Long, val lastSeen: Long, val uid: String = "")

class Prefs(context: Context) {
    private val sp: SharedPreferences = context.getSharedPreferences("probaby", Context.MODE_PRIVATE)

    val deviceId: String
        get() = sp.getString("device_id", null) ?: UUID.randomUUID().toString().also { sp.edit().putString("device_id", it).apply() }

    var role: String?
        get() = sp.getString("role", null)
        set(v) = sp.edit().putString("role", v).apply()

    var babyName: String
        get() = sp.getString("baby_name", "") ?: ""
        set(v) = sp.edit().putString("baby_name", v.trim().take(30)).apply()

    var deviceName: String
        get() = sp.getString("device_name", null) ?: android.os.Build.MODEL
        set(v) = sp.edit().putString("device_name", v.trim().take(30)).apply()

    var theme: String
        get() = sp.getString("theme", "OSITOS") ?: "OSITOS"
        set(v) = sp.edit().putString("theme", v).apply()

    /** "auto", "day", "night" */
    var nightUi: String
        get() = sp.getString("night_ui", "auto") ?: "auto"
        set(v) = sp.edit().putString("night_ui", v).apply()

    var crySensitivity: Int
        get() = sp.getInt("cry_sens", 2)
        set(v) = sp.edit().putInt("cry_sens", v).apply()

    var motionSensitivity: Int
        get() = sp.getInt("motion_sens", 2)
        set(v) = sp.edit().putInt("motion_sens", v).apply()

    var motionAlerts: Boolean
        get() = sp.getBoolean("motion_alerts", true)
        set(v) = sp.edit().putBoolean("motion_alerts", v).apply()

    var lowBatteryAt: Int
        get() = sp.getInt("low_batt", 20)
        set(v) = sp.edit().putInt("low_batt", v).apply()

    var quality: String
        get() = sp.getString("quality", "MEDIUM") ?: "MEDIUM"
        set(v) = sp.edit().putString("quality", v).apply()

    var activeCameraId: String?
        get() = sp.getString("active_camera", null)
        set(v) = sp.edit().putString("active_camera", v).apply()

    /** "auto", "es", "en" o "pt" */
    var lang: String
        get() = sp.getString("lang", "auto") ?: "auto"
        set(v) = sp.edit().putString("lang", v).apply()

    // ---- Plan ----
    var trialStart: Long
        get() = sp.getLong("trial_start", 0L)
        set(v) = sp.edit().putLong("trial_start", v).apply()
    var subCacheUntil: Long
        get() = sp.getLong("sub_until", 0L)
        set(v) = sp.edit().putLong("sub_until", v).apply()
    var familyUntil: Long
        get() = sp.getLong("family_until", 0L)
        set(v) = sp.edit().putLong("family_until", v).apply()
    var lifetime: Boolean
        get() = sp.getBoolean("lifetime", false)
        set(v) = sp.edit().putBoolean("lifetime", v).apply()

    var disclaimerAccepted: Boolean
        get() = sp.getBoolean("disclaimer", false)
        set(v) = sp.edit().putBoolean("disclaimer", v).apply()

    // ---- Cámaras vinculadas (monitor) ----
    fun cameras(): List<PairedCamera> = readList("cameras").mapNotNull { o ->
        val token = Vault.open(o.getString("token")) ?: return@mapNotNull null
        PairedCamera(o.getString("id"), o.getString("name"), token, o.optString("host"), o.optInt("port"))
    }

    fun saveCamera(c: PairedCamera) {
        val list = readList("cameras").filter { it.getString("id") != c.id }.toMutableList()
        list.add(JSONObject().put("id", c.id).put("name", c.name).put("token", Vault.seal(c.token)).put("host", c.host).put("port", c.port))
        writeList("cameras", list)
    }

    fun updateCameraAddress(id: String, host: String, port: Int) {
        writeList("cameras", readList("cameras").map { if (it.getString("id") == id) it.put("host", host).put("port", port) else it })
    }

    fun removeCamera(id: String) = writeList("cameras", readList("cameras").filter { it.getString("id") != id })

    // ---- Padres autorizados (cámara) ----
    fun parents(): List<AuthorizedParent> = readList("parents").mapNotNull { o ->
        val token = Vault.open(o.getString("token")) ?: return@mapNotNull null
        AuthorizedParent(o.getString("id"), o.getString("name"), token, o.optLong("added"), o.optLong("seen"), o.optString("uid"))
    }

    fun saveParent(p: AuthorizedParent) {
        val list = readList("parents").filter { it.getString("id") != p.id }.toMutableList()
        list.add(JSONObject().put("id", p.id).put("name", p.name).put("token", Vault.seal(p.token)).put("added", p.addedAt).put("seen", p.lastSeen).put("uid", p.uid))
        writeList("parents", list)
    }

    fun touchParent(id: String) {
        writeList("parents", readList("parents").map { if (it.getString("id") == id) it.put("seen", System.currentTimeMillis()) else it })
    }

    fun setParentUid(id: String, uid: String) {
        writeList("parents", readList("parents").map { if (it.getString("id") == id) it.put("uid", uid) else it })
    }

    fun removeParent(id: String) = writeList("parents", readList("parents").filter { it.getString("id") != id })

    private fun readList(k: String): List<JSONObject> {
        val arr = JSONArray(sp.getString(k, "[]"))
        return (0 until arr.length()).map { arr.getJSONObject(it) }
    }

    private fun writeList(k: String, list: List<JSONObject>) {
        sp.edit().putString(k, JSONArray(list).toString()).apply()
    }

    fun wipeAll() {
        val trial = trialStart
        sp.edit().clear().putLong("trial_start", trial).commit()
        Vault.wipe()
    }
}
