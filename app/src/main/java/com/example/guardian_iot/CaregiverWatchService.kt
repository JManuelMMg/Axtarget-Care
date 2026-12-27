package com.example.guardian_iot

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * Keeps the caregiver informed while the app is closed by polling the shared events.
 * It is not a push channel: Android or the phone maker may still stop it, and SMS and calls
 * from the protected phone remain the primary alert.
 */
class CaregiverWatchService : Service() {
    private var executor: ScheduledExecutorService? = null
    private var lastSuccessAt = 0L
    private var offlineReported = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            AppStore(this).prefs.edit().putBoolean(PREF_ENABLED, false).apply()
            stopSelf()
            return START_NOT_STICKY
        }
        createChannels()
        try {
            if (Build.VERSION.SDK_INT >= 34) startForeground(WATCH_ID, watchNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            else startForeground(WATCH_ID, watchNotification())
        } catch (_: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (executor == null) {
            lastSuccessAt = System.currentTimeMillis()
            executor = Executors.newSingleThreadScheduledExecutor().also {
                it.scheduleWithFixedDelay(::poll, 0, POLL_SECONDS, TimeUnit.SECONDS)
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        executor?.shutdownNow()
        executor = null
        super.onDestroy()
    }

    /** Never let an exception escape: it would silently cancel the schedule. */
    private fun poll() {
        try {
            val store = AppStore(applicationContext)
            val access = CaregiverAccess(store)
            val scope = access.snapshot()
            if (scope == null || !store.prefs.getBoolean(PREF_ENABLED, false)) {
                stopSelf()
                return
            }
            val backend = SupabaseBackend(EncryptedSessionStore(applicationContext), expectedUserId = store.ownerUserId())
            if (!backend.isConfigured) {
                stopSelf()
                return
            }
            val events = backend.sharedEventPage(scope.owner, scope.device, 0, 30)
            if (!access.isCurrent(scope)) return
            lastSuccessAt = System.currentTimeMillis()
            if (offlineReported) {
                offlineReported = false
                manager().cancel(OFFLINE_ID)
            }
            val since = store.prefs.getLong(PREF_SINCE, 0L).takeIf { it > 0L } ?: System.currentTimeMillis().also { now ->
                access.write(scope) { putLong(PREF_SINCE, now) }
            }
            val notified = store.prefs.getStringSet(PREF_NOTIFIED, emptySet()).orEmpty()
            val due = CaregiverAlertPolicy.due(events, notified, System.currentTimeMillis(), since)
            if (due.isEmpty()) return
            val name = store.prefs.getString("caregiver_shared_name", "").orEmpty().ifBlank { "La persona que cuidas" }
            due.forEach { alert ->
                val title = if (alert.manual) "$name pidió ayuda" else "$name: posible caída"
                manager().notify(alert.id.hashCode(), alertNotification(title, "Llama para comprobar cómo está."))
            }
            // Only the ids still in the fetched page matter; older ones can never come back as new.
            val visible = (0 until events.length()).mapNotNull { events.optJSONObject(it)?.optString("id") }.toSet()
            access.write(scope) { putStringSet(PREF_NOTIFIED, (notified intersect visible) + due.map { it.id }) }
        } catch (_: Exception) {
            if (!offlineReported && System.currentTimeMillis() - lastSuccessAt >= OFFLINE_AFTER_MS) {
                offlineReported = true
                runCatching {
                    manager().notify(OFFLINE_ID, alertNotification("Sin avisos en este momento",
                        "Llevamos 10 minutos sin poder consultar. Revisa tu conexión y abre la app."))
                }
            }
        }
    }

    private fun manager() = getSystemService(NOTIFICATION_SERVICE) as NotificationManager

    private fun createChannels() {
        if (Build.VERSION.SDK_INT < 26) return
        manager().createNotificationChannel(NotificationChannel(WATCH_CHANNEL, "Acompañamiento activo", NotificationManager.IMPORTANCE_LOW))
        manager().createNotificationChannel(NotificationChannel(ALERT_CHANNEL, "Alertas de tu círculo", NotificationManager.IMPORTANCE_HIGH)
            .apply { enableVibration(true) })
    }

    private fun openApp() = PendingIntent.getActivity(this, 0,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun watchNotification(): Notification = NotificationCompat.Builder(this, WATCH_CHANNEL)
        .setSmallIcon(R.drawable.ic_launcher)
        .setContentTitle("AxTarget Care te avisará")
        .setContentText("Consultando las alertas compartidas cada 30 segundos.")
        .setOngoing(true)
        .setContentIntent(openApp())
        .addAction(0, "Detener", PendingIntent.getService(this, 1,
            Intent(this, CaregiverWatchService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE))
        .build()

    private fun alertNotification(title: String, text: String): Notification = NotificationCompat.Builder(this, ALERT_CHANNEL)
        .setSmallIcon(R.drawable.ic_launcher)
        .setContentTitle(title)
        .setContentText(text)
        .setCategory(NotificationCompat.CATEGORY_ALARM)
        .setPriority(NotificationCompat.PRIORITY_MAX)
        .setAutoCancel(true)
        .setContentIntent(openApp())
        .build()

    companion object {
        const val PREF_ENABLED = "caregiver_watch_enabled"
        private const val PREF_SINCE = "caregiver_watch_since"
        private const val PREF_NOTIFIED = "caregiver_watch_notified"
        private const val ACTION_STOP = "com.example.guardian_iot.STOP_CAREGIVER_WATCH"
        private const val WATCH_CHANNEL = "caregiver_watch"
        private const val ALERT_CHANNEL = "caregiver_alerts"
        private const val WATCH_ID = 2420
        private const val OFFLINE_ID = 2421
        private const val POLL_SECONDS = 30L
        private const val OFFLINE_AFTER_MS = 10 * 60_000L

        /** Starts the watch if the person turned it on and there is an active link. */
        fun sync(context: Context) {
            val store = AppStore(context)
            if (!store.prefs.getBoolean(PREF_ENABLED, false) || CaregiverAccess(store).snapshot() == null) return
            if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
            val intent = Intent(context, CaregiverWatchService::class.java)
            runCatching { if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent) else context.startService(intent) }
        }
    }
}
