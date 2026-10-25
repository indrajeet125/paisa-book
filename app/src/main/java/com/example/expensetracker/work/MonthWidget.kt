package com.example.expensetracker.work

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.expensetracker.ExpenseTrackerApp
import com.example.expensetracker.MainActivity
import com.example.expensetracker.R
import com.example.expensetracker.domain.money.Money
import com.example.expensetracker.domain.report.Reports
import com.example.expensetracker.ui.common.Dates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Home-screen widget: this month's spending and income in the main currency, and "+" to add an
 * entry. With the PIN lock on it shows no amounts, only the lock. Everything is read on the phone.
 */
class MonthWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val done = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val views = render(context)
                ids.forEach { manager.updateAppWidget(it, views) }
            } finally {
                done.finish()
            }
        }
    }

    companion object {
        /** Redraws every placed widget, e.g. after an entry was saved. Does nothing if none is placed. */
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, MonthWidget::class.java))
            if (ids.isEmpty()) return
            context.sendBroadcast(
                Intent(context, MonthWidget::class.java)
                    .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids),
            )
        }

        private suspend fun render(context: Context): RemoteViews {
            val container = (context.applicationContext as ExpenseTrackerApp).container
            val settings = container.settings
            val strings = settings.localizedContext()
            val views = RemoteViews(context.packageName, R.layout.widget_month)

            val add = PendingIntent.getActivity(
                context, 10,
                Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_QUICK_ADD, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val openApp = PendingIntent.getActivity(
                context, 11, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            views.setOnClickPendingIntent(R.id.widget_add, add)
            views.setOnClickPendingIntent(R.id.widget_root, openApp)

            if (settings.pinEnabled.value) {
                // No amounts on the home screen while the app is locked with a PIN.
                views.setTextViewText(R.id.widget_title, strings.getString(R.string.app_name))
                views.setTextViewText(R.id.widget_spent, "🔒")
                views.setTextViewText(R.id.widget_income, strings.getString(R.string.widget_locked))
                return views
            }
            Dates.monthStartDay = settings.monthStartDay.value
            val currency = settings.mainCurrency.value
            val start = Dates.monthStart(System.currentTimeMillis())
            val ledger = container.ledger.first()
            val totals = Reports.totals(Reports.entries(ledger, start, Dates.addMonths(start, 1)), currency, settings.rates.value)
            views.setTextViewText(R.id.widget_title, strings.getString(R.string.widget_title, Dates.periodLabel(start)))
            views.setTextViewText(R.id.widget_spent, strings.getString(R.string.widget_spent, Money.format(totals.expenseMinor, currency)))
            views.setTextViewText(R.id.widget_income, strings.getString(R.string.widget_income, Money.format(totals.incomeMinor, currency)))
            return views
        }
    }
}
