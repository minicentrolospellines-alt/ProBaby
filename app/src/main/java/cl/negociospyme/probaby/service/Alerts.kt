package cl.negociospyme.probaby.service

import cl.negociospyme.probaby.tr
import cl.negociospyme.probaby.trf
import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import cl.negociospyme.probaby.MainActivity
import cl.negociospyme.probaby.R

object Alerts {
    const val CH_SERVICE = "probaby_service"
    const val CH_ALERTS = "probaby_alerts_v1"
    const val CH_CONNECTION = "probaby_connection_v1"
    const val CH_INFO = "probaby_info"

    const val ID_SERVICE = 1
    const val ID_CONNECTION = 2
    private var nextId = 100

    fun createChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val alarmAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        nm.createNotificationChannels(listOf(
            NotificationChannel(CH_SERVICE, tr("Monitor activo"), NotificationManager.IMPORTANCE_LOW).apply {
                description = tr("Indica que ProBaby está transmitiendo o vigilando")
                setShowBadge(false)
            },
            NotificationChannel(CH_ALERTS, tr("Llanto y movimiento"), NotificationManager.IMPORTANCE_HIGH).apply {
                description = tr("Avisos de posible llanto o movimiento del bebé")
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 400, 200, 400)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            },
            NotificationChannel(CH_CONNECTION, tr("Conexión y batería"), NotificationManager.IMPORTANCE_HIGH).apply {
                description = tr("Alertas de desconexión de la cámara y batería baja")
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 700, 300, 700, 300, 700)
                setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), alarmAttrs)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
            },
            NotificationChannel(CH_INFO, tr("Información"), NotificationManager.IMPORTANCE_DEFAULT),
        ))
    }

    fun openAppIntent(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun serviceNotification(ctx: Context, title: String, text: String) =
        NotificationCompat.Builder(ctx, CH_SERVICE)
            .setSmallIcon(R.drawable.ic_stat_bear)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent(ctx))
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

    private fun canPost(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun event(ctx: Context, title: String, text: String) {
        if (!canPost(ctx)) return
        val n = NotificationCompat.Builder(ctx, CH_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_bear)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openAppIntent(ctx))
            .build()
        notify(ctx, nextId++, n)
    }

    fun connection(ctx: Context, title: String, text: String) {
        if (!canPost(ctx)) return
        val n = NotificationCompat.Builder(ctx, CH_CONNECTION)
            .setSmallIcon(R.drawable.ic_stat_bear)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openAppIntent(ctx))
            .build()
        notify(ctx, ID_CONNECTION, n)
    }

    /** Publica una notificación solo si el usuario concedió el permiso. */
    @SuppressLint("MissingPermission")
    fun notify(ctx: Context, id: Int, n: Notification) {
        if (!canPost(ctx)) return
        runCatching { NotificationManagerCompat.from(ctx).notify(id, n) }
    }

    fun cancelConnection(ctx: Context) = NotificationManagerCompat.from(ctx).cancel(ID_CONNECTION)
}
