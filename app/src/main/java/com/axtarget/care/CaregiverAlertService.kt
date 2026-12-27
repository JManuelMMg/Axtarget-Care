package com.axtarget.care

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
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * Keeps the caregiver informed while the app is closed: checks the linked person's events and
 * raises a notification for each new alert. Android can delay it while the phone is idle, so it
 * complements the SMS and call made by the protected phone and does not replace them.
 */
class CaregiverAlertService : Service() {
    private var executor: ScheduledExecutorService? = null
    private var failures = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        channels(this)
        try {
            val notification = ongoing("Te avisaremos de caídas y peticiones de ayuda.")
            if (Build.VERSION.SDK_INT >= 34) startForeground(ONGOING_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            else startForeground(ONGOING_ID, notification)
        } catch (_: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_DISABLE) {
            setEnabled(this, false)
            return START_NOT_STICKY
        }
        if (!shouldRun(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (executor == null) {
            executor = Executors.newSingleThreadScheduledExecutor().also {
                it.scheduleWithFixedDelay(::poll, 0, POLL_SECONDS, TimeUnit.SECONDS)
            }
        }
        return START_STICKY
    }

    private fun poll() {
        try {
            if (!shouldRun(this)) { stopSelf(); return }
            val store = AppStore(applicationContext)
            val access = CaregiverAccess(store)
            val scope = access.snapshot() ?: run { stopSelf(); return }
            val backend = SupabaseBackend(EncryptedSessionStore(applicationContext), expectedUserId = scope.actor)
            val events = backend.sharedEvents(scope.owner, scope.device).objects()
            val followups = AlertFollowupPolicy.latestByEvent(backend.sharedAlertFollowups(scope.owner).objects())
            val seenJson = runCatching { JSONArray(store.prefs.getString(KEY_SEEN, "[]")) }.getOrDefault(JSONArray())
            val seen = (0 until seenJson.length()).map { seenJson.optString(it) }
            val fresh = CaregiverAlertPolicy.newAlerts(events, followups, seen.toSet(), System.currentTimeMillis())
            if (fresh.isNotEmpty()) {
                val updated = JSONArray()
                (seen + fresh.map { it.optString("id") }).takeLast(200).forEach(updated::put)
                // Refused when the caregiver switched person or signed out during the request.
                if (!access.write(scope) { putString(KEY_SEEN, updated.toString()) }) return
                val person = store.prefs.getString("caregiver_shared_name", "").orEmpty().ifBlank { "La persona protegida" }
                fresh.take(3).forEach { alert(it, person) }
            }
            if (failures >= FAILURES_BEFORE_WARNING) update("Te avisaremos de caídas y peticiones de ayuda.")
            failures = 0
        } catch (_: Exception) {
            if (++failures == FAILURES_BEFORE_WARNING) update("Sin conexión: los avisos pueden retrasarse.")
        }
    }

    private fun alert(event: JSONObject, person: String) {
        val id = event.optString("id")
        getSystemService(NotificationManager::class.java).notify(ALERT_TAG, id.hashCode(), NotificationCompat.Builder(this, ALERT_CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(CaregiverAlertPolicy.title(event, person))
            .setContentText("Comunícate con esa persona para saber cómo está.")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setAutoCancel(true)
            .setContentIntent(openApp(id.hashCode()))
            .build())
    }

    private fun openApp(request: Int): PendingIntent = PendingIntent.getActivity(
        this, request,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun ongoing(text: String): Notification = NotificationCompat.Builder(this, ONGOING_CHANNEL)
        .setSmallIcon(R.drawable.ic_launcher)
        .setContentTitle("AxTarget Care · acompañando")
        .setContentText(text)
        .setOngoing(true)
        .setContentIntent(openApp(ONGOING_ID))
        .addAction(0, "Dejar de avisar", PendingIntent.getService(
            this, ONGOING_ID, Intent(this, CaregiverAlertService::class.java).setAction(ACTION_DISABLE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        ))
        .build()

    private fun update(text: String) {
        getSystemService(NotificationManager::class.java).notify(ONGOING_ID, ongoing(text))
    }

    override fun onDestroy() {
        executor?.shutdownNow()
        executor = null
        super.onDestroy()
    }

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }

    companion object {
        private const val ACTION_DISABLE = "com.axtarget.care.caregiver.DISABLE"
        private const val ONGOING_CHANNEL = "caregiver_watch"
        private const val ALERT_CHANNEL = "caregiver_alerts"
        private const val ALERT_TAG = "caregiver_alert"
        private const val ONGOING_ID = 2420
        private const val POLL_SECONDS = 30L
        private const val FAILURES_BEFORE_WARNING = 10
        private const val KEY_ENABLED = "bg_alerts_enabled"
        private const val KEY_SEEN = "caregiver_seen_alerts"

        fun enabled(context: Context): Boolean = AppStore(context).prefs.getBoolean(KEY_ENABLED, true)

        fun setEnabled(context: Context, value: Boolean) {
            AppStore(context).prefs.edit().putBoolean(KEY_ENABLED, value).commit()
            sync(context)
        }

        private fun shouldRun(context: Context): Boolean = enabled(context) &&
            (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            CaregiverAccess(AppStore(context)).snapshot() != null

        /** Starts or stops the service to match the current role, link and permissions. */
        fun sync(context: Context) {
            val app = context.applicationContext
            val intent = Intent(app, CaregiverAlertService::class.java)
            runCatching {
                if (!shouldRun(app)) app.stopService(intent)
                else if (Build.VERSION.SDK_INT >= 26) app.startForegroundService(intent)
                else app.startService(intent)
            }
        }

        private fun channels(context: Context) {
            if (Build.VERSION.SDK_INT < 26) return
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            manager.createNotificationChannel(NotificationChannel(ONGOING_CHANNEL, "Acompañamiento activo", NotificationManager.IMPORTANCE_LOW))
            manager.createNotificationChannel(NotificationChannel(ALERT_CHANNEL, "Alertas de la persona vinculada", NotificationManager.IMPORTANCE_HIGH).apply {
                enableVibration(true)
            })
        }
    }
}
