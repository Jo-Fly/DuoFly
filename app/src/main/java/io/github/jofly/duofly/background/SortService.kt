package io.github.jofly.duofly.background

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.getSystemService
import io.github.jofly.duofly.MainActivity
import io.github.jofly.duofly.R
import io.github.jofly.duofly.container
import io.github.jofly.duofly.files.SortProgress
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Hält die App am Leben, während sie viele Bilder einsortiert, auch wenn man sie verlässt oder den
 * Bildschirm ausschaltet. Die Arbeit macht der Sorter; der Dienst zeigt nur, wie weit er ist.
 */
class SortService : Service() {
    private val scope = MainScope()
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_NOT_STICKY

    override fun onCreate() {
        super.onCreate()
        val progress = container.sorter.progress
        try {
            NotificationManagerCompat.from(this).createNotificationChannel(
                NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_LOW)
                    .setName("Einsortieren").setDescription("Zeigt, wie weit das Einsortieren ist").build(),
            )
            ServiceCompat.startForeground(
                this, NOTIFICATION, notification(progress.value), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } catch (e: IllegalStateException) {
            // Android erlaubt es gerade nicht (etwa nach sechs Stunden am Tag). Dann geht es eben nur
            // weiter, solange die App offen ist.
            Log.i(TAG, "Kein Dienst im Vordergrund: ${e.message}")
            stopSelf()
            return
        }
        wakeLock = getSystemService<PowerManager>()
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DuoFly:Einsortieren")
            ?.apply { acquire(MAX_DURATION) }
        scope.launch {
            progress.collect { now ->
                if (now is SortProgress.Idle) stopSelf() else update(now)
                delay(1_000)
            }
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) = stopSelf()

    override fun onDestroy() {
        scope.cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    private fun update(progress: SortProgress) {
        val manager = NotificationManagerCompat.from(this)
        if (!manager.areNotificationsEnabled()) return
        try {
            manager.notify(NOTIFICATION, notification(progress))
        } catch (e: SecurityException) {
            Log.i(TAG, "Keine Benachrichtigung erlaubt")
        }
    }

    private fun notification(progress: SortProgress): Notification {
        val open = PendingIntent.getActivity(
            this, 0, MainActivity.intentForSettings(this), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title(progress))
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .apply {
                if (progress is SortProgress.Counted) {
                    setContentText(describe(progress))
                    setProgress(progress.total, progress.done, false)
                } else {
                    setProgress(0, 0, true)
                }
            }
            .build()
    }

    companion object {
        private const val TAG = "DuoFly"
        private const val CHANNEL = "einsortieren"
        private const val NOTIFICATION = 1
        private const val MAX_DURATION = 6 * 60 * 60 * 1000L

        /** Nur aufrufen, solange die App zu sehen ist; Android verbietet es sonst. */
        fun start(context: Context) {
            try {
                context.startService(Intent(context, SortService::class.java))
            } catch (e: IllegalStateException) {
                Log.i(TAG, "Dienst nicht gestartet: ${e.message}")
            }
        }

        fun title(progress: SortProgress): String = when (progress) {
            is SortProgress.Reading -> "Texte werden gelesen"
            is SortProgress.Grouping -> "Gruppen werden gesucht"
            else -> "Screenshots werden einsortiert"
        }

        /** „120 von 4 321, noch etwa 50 Minuten“ */
        fun describe(progress: SortProgress.Counted): String {
            val numbers = NumberFormat.getIntegerInstance(Locale.GERMANY)
            val count = "${numbers.format(progress.done)} von ${numbers.format(progress.total)}"
            val minutes = progress.minutesLeft ?: return count
            return count + when {
                minutes < 1 -> ", gleich fertig"
                minutes < 90 -> ", noch etwa $minutes Min."
                else -> ", noch etwa ${(minutes + 30) / 60} Std."
            }
        }
    }
}
