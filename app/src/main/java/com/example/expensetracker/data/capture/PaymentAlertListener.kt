package com.example.expensetracker.data.capture

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.expensetracker.AppContainer
import com.example.expensetracker.ExpenseTrackerApp
import com.example.expensetracker.MainActivity
import com.example.expensetracker.R
import com.example.expensetracker.domain.capture.CaptureResult
import com.example.expensetracker.domain.capture.ParsedAlert
import com.example.expensetracker.domain.model.TransactionType
import com.example.expensetracker.domain.money.Money
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Reads notifications of payment, bank and SMS apps while auto-capture is on, and puts payments
 * into the review list. Runs only after the user allows notification access in Android settings.
 * Other apps' notifications are ignored at once; alert text is parsed in memory and never stored
 * or logged. Nothing leaves the phone.
 */
class PaymentAlertListener : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName || sbn.packageName !in PaymentApps.packages) return
        val notification = sbn.notification ?: return
        // A group summary repeats a message that already came on its own.
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val container = (applicationContext as ExpenseTrackerApp).container
        if (!container.settings.autoCapture.value) return
        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val body = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (body.isBlank() && title.isBlank()) return
        scope.launch {
            val result = runCatching { container.capture("$title. $body", sbn.packageName, sbn.postTime) }.getOrNull()
            if (result is CaptureResult.Added) CaptureNotifier.newPayment(applicationContext, container, result.alert)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        /** True when the user allowed this app to read notifications (Android settings). */
        fun hasAccess(context: Context): Boolean =
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

        /** Android's page where notification access is switched on for this app. */
        fun accessSettingsIntent(context: Context): Intent =
            if (Build.VERSION.SDK_INT >= 30) {
                Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                    .putExtra(
                        android.provider.Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                        ComponentName(context, PaymentAlertListener::class.java).flattenToString(),
                    )
            } else {
                listSettingsIntent()
            }

        /** The list of all apps with notification access (fallback when the detail page is missing). */
        fun listSettingsIntent(): Intent = Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    }
}

/** Apps whose notifications are read (package → name shown in the review list). All others are ignored unread. */
object PaymentApps {
    private const val SMS = "SMS"
    val names = mapOf(
        // UPI and wallets
        "com.google.android.apps.nbu.paisa.user" to "Google Pay",
        "com.phonepe.app" to "PhonePe",
        "net.one97.paytm" to "Paytm",
        "in.org.npci.upiapp" to "BHIM",
        "in.amazon.mShop.android.shopping" to "Amazon Pay",
        "com.dreamplug.androidapp" to "CRED",
        "com.mobikwik_new" to "MobiKwik",
        "com.freecharge.android" to "Freecharge",
        "money.super.payments" to "super.money",
        "com.navi.android" to "Navi",
        // Banks
        "com.sbi.lotusintouch" to "YONO SBI",
        "com.sbi.upi" to "BHIM SBI Pay",
        "com.csam.icici.bank.imobile" to "iMobile ICICI",
        "com.snapwork.hdfc" to "HDFC Bank",
        "com.hdfcbank.payzapp" to "PayZapp",
        "com.axis.mobile" to "Axis Mobile",
        "com.msf.kbank.mobile" to "Kotak",
        "com.bankofbaroda.mconnect" to "bob World",
        "com.infrasofttech.indianbank" to "IndOASIS",
        "com.pnb.pnbone" to "PNB ONE",
        "com.canarabank.mobility" to "Canara ai1",
        "com.unionbankofindia.vyom" to "Union Vyom",
        "com.idfcfirstbank.optimus" to "IDFC FIRST",
        "com.fedbank.fedmobile" to "FedMobile",
        "com.YesBank" to "YES Bank",
        "com.indusind.indie" to "IndusInd",
        "com.aubank.aumobilebank" to "AU Bank",
        "com.jio.myjio" to "Jio",
        // SMS apps (bank SMS alerts)
        "com.google.android.apps.messaging" to SMS,
        "com.samsung.android.messaging" to SMS,
        "com.android.mms" to SMS,
        "com.android.messaging" to SMS,
        "com.oneplus.mms" to SMS,
        "com.miui.smsextra" to SMS,
        "com.coloros.mms" to SMS,
        "com.truecaller" to SMS,
    )
    val packages: Set<String> get() = names.keys
}

/** Local notifications for auto-capture: a new payment, and a daily "still to review". */
object CaptureNotifier {
    private const val CHANNEL = "auto_capture"
    private const val NEW_PAYMENT_ID = 2
    private const val DAILY_ID = 3
    private const val DAY = 20L * 60 * 60 * 1000 // about once a day, whatever the job's timing

    /** Extra on the launch intent: open the review list. */
    const val EXTRA_OPEN_REVIEW = "open_capture_review"

    fun newPayment(context: Context, container: AppContainer, alert: ParsedAlert) {
        val strings = container.settings.localizedContext()
        val sign = if (alert.type == TransactionType.EXPENSE) "−" else "+"
        val amount = sign + Money.format(alert.amountMinor, alert.currency)
        val text = if (alert.merchant.isBlank()) amount else "$amount · ${alert.merchant}"
        post(context, container, NEW_PAYMENT_ID, "💸 " + strings.getString(R.string.capture_notif_title), text)
    }

    /** Once a day while payments wait in the review list. */
    suspend fun dailySummary(context: Context, container: AppContainer, now: Long = System.currentTimeMillis()) {
        val settings = container.settings
        if (!settings.autoCapture.value || now - settings.lastCaptureReminderAt < DAY) return
        val pending = container.captures.observePending().first().size
        if (pending == 0) return
        val strings = settings.localizedContext()
        if (post(context, container, DAILY_ID, strings.getString(R.string.capture_daily_title, pending), strings.getString(R.string.capture_daily_text))) {
            settings.lastCaptureReminderAt = now
        }
    }

    private fun post(context: Context, container: AppContainer, id: Int, title: String, text: String): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        val strings = container.settings.localizedContext()
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL, strings.getString(R.string.capture_channel), NotificationManager.IMPORTANCE_DEFAULT))
        }
        val open = PendingIntent.getActivity(
            context, id,
            Intent(context, MainActivity::class.java).putExtra(EXTRA_OPEN_REVIEW, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(id, notification)
            true
        } catch (e: SecurityException) {
            false // permission withdrawn in the meantime
        }
    }
}
