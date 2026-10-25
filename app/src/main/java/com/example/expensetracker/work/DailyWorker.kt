package com.example.expensetracker.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.expensetracker.AppContainer
import com.example.expensetracker.ExpenseTrackerApp
import com.example.expensetracker.MainActivity
import com.example.expensetracker.R
import com.example.expensetracker.data.capture.CaptureNotifier
import com.example.expensetracker.domain.balance.BalanceEngine
import com.example.expensetracker.domain.money.Money
import com.example.expensetracker.domain.report.Warranties
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Runs about once a day on the device (no network): creates due recurring entries and, when the
 * user turned it on, shows a weekly local reminder about money friends owe them and a daily one
 * about auto-captured payments still to review.
 */
class DailyWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as ExpenseTrackerApp).container
        container.recurring.runDue(System.currentTimeMillis())
        Reminders.maybeNotify(applicationContext, container)
        CaptureNotifier.dailySummary(applicationContext, container)
        WarrantyReminders.maybeNotify(applicationContext, container)
        return Result.success()
    }

    companion object {
        private const val NAME = "daily-local-work"

        fun schedule(context: Context) {
            try {
                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    PeriodicWorkRequestBuilder<DailyWorker>(1, TimeUnit.DAYS).build(),
                )
            } catch (e: IllegalStateException) {
                // WorkManager is not initialised in some test environments.
                Log.w("DailyWorker", "Could not schedule daily work", e)
            }
        }
    }
}

object Reminders {
    private const val CHANNEL = "reminders"
    private const val WEEK = 7L * 24 * 60 * 60 * 1000

    suspend fun maybeNotify(context: Context, container: AppContainer, now: Long = System.currentTimeMillis()) {
        val settings = container.settings
        if (!settings.remindersEnabled.value || now - settings.lastReminderAt < WEEK) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        val ledger = container.ledger.first()
        val owed = BalanceEngine.overall(ledger.balancesWithSelf()).filter { it.value.first > 0 }
        if (owed.isEmpty()) return
        val friends = ledger.balancesWithSelf().count { (_, byCurrency) -> byCurrency.values.any { it > 0 } }
        val text = owed.entries.joinToString(", ") { (currency, pair) -> Money.format(pair.first, currency) }

        val strings = settings.localizedContext()
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL, strings.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_DEFAULT))
        }
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(strings.getString(R.string.reminder_title, friends))
            .setContentText(strings.getString(R.string.reminder_text, text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(1, notification)
            settings.lastReminderAt = now
        } catch (e: SecurityException) {
            Log.w("Reminders", "Notification permission missing", e)
        }
    }
}

/** At most once a week: purchases whose warranty ends within 30 days, so a repair can still be claimed. */
object WarrantyReminders {
    private const val CHANNEL = "reminders"
    private const val WEEK = 7L * 24 * 60 * 60 * 1000

    suspend fun maybeNotify(context: Context, container: AppContainer, now: Long = System.currentTimeMillis()) {
        val settings = container.settings
        if (now - settings.lastWarrantyReminderAt < WEEK) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val soon = Warranties.endingSoon(container.ledger.first().transactions, now)
        if (soon.isEmpty()) return
        val strings = settings.localizedContext()
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL, strings.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_DEFAULT))
        }
        val open = PendingIntent.getActivity(
            context, 4, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(strings.getString(R.string.warranty_reminder_title, soon.size))
            .setContentText(soon.joinToString(", ") { it.note.ifBlank { it.description } }.take(120))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(4, notification)
            settings.lastWarrantyReminderAt = now
        } catch (e: SecurityException) {
            Log.w("WarrantyReminders", "Notification permission missing", e)
        }
    }
}
