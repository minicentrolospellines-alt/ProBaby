package cl.negociospyme.probaby.service

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import cl.negociospyme.probaby.ProBabyApp
import cl.negociospyme.probaby.session.CameraSession
import cl.negociospyme.probaby.session.Link
import cl.negociospyme.probaby.session.MonitorSession
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Mantiene WiFi y CPU despiertos mientras se vigila. */
abstract class KeepAliveService : LifecycleService() {
    private var wifiLock: WifiManager.WifiLock? = null
    private var wakeLock: PowerManager.WakeLock? = null

    @SuppressLint("WakelockTimeout")
    @Suppress("DEPRECATION")
    protected fun acquireLocks(tag: String) {
        val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val mode = if (Build.VERSION.SDK_INT >= 29) WifiManager.WIFI_MODE_FULL_LOW_LATENCY else WifiManager.WIFI_MODE_FULL_HIGH_PERF
        wifiLock = wm.createWifiLock(mode, "ProBaby:$tag").apply { setReferenceCounted(false); acquire() }
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ProBaby:$tag").apply { setReferenceCounted(false); acquire() }
    }

    protected fun releaseLocks() {
        runCatching { wifiLock?.release() }
        runCatching { wakeLock?.release() }
    }

    override fun onDestroy() {
        releaseLocks()
        super.onDestroy()
    }
}

/** Teléfono del bebé: transmite con la pantalla bloqueada (servicio de cámara y micrófono). */
class CameraService : KeepAliveService() {
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_STOP) { stopSelf(); return START_NOT_STICKY }
        val n = Alerts.serviceNotification(this, "ProBaby está cuidando", "La cámara del bebé está activa")
        val type = if (Build.VERSION.SDK_INT >= 30)
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
        if (runCatching { ServiceCompat.startForeground(this, Alerts.ID_SERVICE, n, type) }.isFailure) {
            stopSelf(); return START_NOT_STICKY
        }
        acquireLocks("camera")
        CameraSession.start(this)
        lifecycleScope.launch {
            CameraSession.ui.map { it.parents.size }.distinctUntilChanged().collectLatest { count ->
                val text = if (count == 0) "Esperando a mamá o papá" else if (count == 1) "1 padre mirando" else "$count padres mirando"
                runCatching {
                    androidx.core.app.NotificationManagerCompat.from(this@CameraService)
                        .notify(Alerts.ID_SERVICE, Alerts.serviceNotification(this@CameraService, "ProBaby está cuidando", text))
                }
            }
        }
        // Android no permite reabrir la cámara desde segundo plano: no se reinicia sola.
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        CameraSession.stop()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "stop"
        fun start(ctx: Context) = ContextCompat.startForegroundService(ctx, Intent(ctx, CameraService::class.java))
        fun stop(ctx: Context) { ctx.stopService(Intent(ctx, CameraService::class.java)) }
    }
}

/** Teléfono de mamá/papá: mantiene el audio y las alertas con la pantalla apagada. */
class MonitorService : KeepAliveService() {
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        val baby = ProBabyApp.instance.prefs.babyName.ifBlank { "tu bebé" }
        val n = Alerts.serviceNotification(this, "Vigilando a $baby", "Conectando con la cámara…")
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
        if (runCatching { ServiceCompat.startForeground(this, Alerts.ID_SERVICE, n, type) }.isFailure) {
            stopSelf(); return START_NOT_STICKY
        }
        acquireLocks("monitor")
        MonitorSession.start(this)
        lifecycleScope.launch {
            MonitorSession.ui.map { it.link }.distinctUntilChanged().collectLatest { link ->
                val text = when (link) {
                    Link.STREAMING, Link.CONNECTED -> "Conectado · escuchando"
                    Link.RECONNECTING -> "Reconectando…"
                    Link.REVOKED -> "Este teléfono ya no está autorizado"
                    else -> "Conectando con la cámara…"
                }
                runCatching {
                    androidx.core.app.NotificationManagerCompat.from(this@MonitorService)
                        .notify(Alerts.ID_SERVICE, Alerts.serviceNotification(this@MonitorService, "Vigilando a $baby", text))
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        MonitorSession.stop()
        super.onDestroy()
    }

    companion object {
        fun start(ctx: Context) = ContextCompat.startForegroundService(ctx, Intent(ctx, MonitorService::class.java))
        fun stop(ctx: Context) { ctx.stopService(Intent(ctx, MonitorService::class.java)) }
    }
}
