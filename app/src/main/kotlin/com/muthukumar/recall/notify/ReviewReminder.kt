package com.muthukumar.recall.notify

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.muthukumar.recall.R
import com.muthukumar.recall.data.FlashRepository
import com.muthukumar.recall.nav.RecallNav
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** The daily "cards are due" reminder: one alarm, re-armed every time it fires. */
object ReviewReminder {
    private const val CHANNEL = "flash_reminders"
    private const val NOTIFICATION = 7_420

    fun canPost(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    private fun alarm(context: Context) = PendingIntent.getBroadcast(
        context, 7_421, Intent(context, ReviewReminderReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Arms (or cancels) the next reminder from the saved settings. */
    fun schedule(context: Context) {
        val repo = FlashRepository.get(context)
        val am = context.getSystemService(AlarmManager::class.java)
        if (!repo.reminderOn) { am.cancel(alarm(context)); return }
        val zone = ZoneId.systemDefault()
        var at = LocalDate.now().atTime(LocalTime.of(repo.reminderAt / 60, repo.reminderAt % 60)).atZone(zone)
        if (!at.toInstant().isAfter(java.time.Instant.now())) at = at.plusDays(1)
        // A reminder doesn't need to be to-the-second; inexact keeps it free of the exact-alarm permission.
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toInstant().toEpochMilli(), alarm(context))
    }

    /** Restores the alarm on launch, boot, update, and clock/timezone changes. */
    fun syncIfEnabled(context: Context) {
        if (FlashRepository.get(context).reminderOn) schedule(context)
    }

    fun post(context: Context, due: Int) {
        if (due <= 0 || !canPost(context)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL, "Flash card reminders", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "Once a day, when cards are due" }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
        val open = PendingIntent.getActivity(
            context, NOTIFICATION,
            RecallNav.open(context, review = true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_recall)
            .setContentTitle(if (due == 1) "1 flash card is due" else "$due flash cards are due")
            .setContentText("A few minutes now keeps them for good.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTIFICATION, n) }
    }
}

private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

class ReviewReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        receiverScope.launch {
            try {
                val app = context.applicationContext
                ReviewReminder.post(app, FlashRepository.get(app).dueCount())
                ReviewReminder.schedule(app)
            } finally { pending.finish() }
        }
    }
}

class FlashBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED -> ReviewReminder.syncIfEnabled(context.applicationContext)
        }
    }
}
