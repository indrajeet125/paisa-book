package com.example.expensetracker.work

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
import com.example.expensetracker.ExpenseTrackerApp
import com.example.expensetracker.MainActivity
import com.example.expensetracker.R
import com.example.expensetracker.domain.model.ShoppingItem
import com.example.expensetracker.domain.model.ShoppingList
import com.example.expensetracker.domain.report.Shopping
import com.example.expensetracker.domain.report.ShoppingDeadlines
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Local alarms for shopping-list deadlines: one 5 minutes before, one at the deadline. Alarms are
 * only hints; the receiver re-checks the list when one fires, so a list that was finished, changed
 * or deleted since stays silent. Nothing leaves the phone.
 */
class ShoppingReminders(private val context: Context) {

    private val alarms get() = context.getSystemService(AlarmManager::class.java)

    /** Sets (or replaces) the alarms of every list that has a deadline and items left to buy. */
    fun reschedule(lists: List<ShoppingList>, items: List<ShoppingItem>, now: Long = System.currentTimeMillis()) {
        for (list in lists) {
            val deadline = list.deadline ?: continue
            if (!ShoppingDeadlines.needsReminder(Shopping.summary(list, items))) continue
            ShoppingDeadlines.reminderTimes(deadline).forEachIndexed { kind, at ->
                if (at > now) set(at, pending(list.id, kind, deadline))
            }
        }
    }

    private fun pending(listId: String, kind: Int, deadline: Long): PendingIntent {
        val intent = Intent(context, ShoppingReminderReceiver::class.java).setAction(ACTION)
            .putExtra(EXTRA_LIST, listId).putExtra(EXTRA_KIND, kind).putExtra(EXTRA_DEADLINE, deadline)
        // One slot per list and kind, so a changed deadline replaces the old alarm.
        return PendingIntent.getBroadcast(context, listId.hashCode() * 2 + kind, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun set(at: Long, intent: PendingIntent) {
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()
        // Without the exact-alarm permission Android may deliver it a few minutes late.
        if (exact) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
    }

    companion object {
        const val ACTION = "com.example.expensetracker.SHOPPING_REMINDER"
        const val EXTRA_LIST = "list"
        const val EXTRA_KIND = "kind" // 0 = due in 5 minutes, 1 = missed
        const val EXTRA_DEADLINE = "deadline"
        private const val CHANNEL = "shopping"

        /** Posts the reminder if the list still has the same deadline and items left to buy. */
        suspend fun notifyIfStillDue(context: Context, listId: String, kind: Int, deadline: Long) {
            val container = (context.applicationContext as ExpenseTrackerApp).container
            val list = container.shopping.observeLists().first().firstOrNull { it.id == listId } ?: return
            if (list.deadline != deadline) return
            val summary = Shopping.summary(list, container.shopping.observeItems().first())
            if (!ShoppingDeadlines.needsReminder(summary)) return
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) return
            val strings = container.settings.localizedContext()
            val manager = context.getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= 26) {
                manager.createNotificationChannel(NotificationChannel(CHANNEL, strings.getString(R.string.shopping_channel), NotificationManager.IMPORTANCE_HIGH))
            }
            val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(deadline))
            val title = if (kind == 0) strings.getString(R.string.shopping_due_soon, list.name, time)
            else strings.getString(R.string.shopping_missed, list.name)
            val open = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val notification = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("🛒 $title")
                .setContentText(strings.getString(R.string.shopping_items_left, summary.itemCount - summary.doneCount))
                .setContentIntent(open)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()
            try {
                NotificationManagerCompat.from(context).notify(listId.hashCode(), notification)
            } catch (e: SecurityException) {
                // Permission withdrawn in the meantime: nothing to show.
            }
        }
    }
}

/** Receives the deadline alarms (not exported: only this app's own alarms reach it). */
class ShoppingReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ShoppingReminders.ACTION) return
        val listId = intent.getStringExtra(ShoppingReminders.EXTRA_LIST) ?: return
        val done = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ShoppingReminders.notifyIfStillDue(
                    context, listId,
                    intent.getIntExtra(ShoppingReminders.EXTRA_KIND, 1),
                    intent.getLongExtra(ShoppingReminders.EXTRA_DEADLINE, 0),
                )
            } finally {
                done.finish()
            }
        }
    }
}

/** Alarms do not survive a restart: sets them again from the saved lists. */
class ShoppingBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val done = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val container = (context.applicationContext as ExpenseTrackerApp).container
                container.shoppingReminders.reschedule(container.shopping.observeLists().first(), container.shopping.observeItems().first())
            } finally {
                done.finish()
            }
        }
    }
}
