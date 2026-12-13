package com.han.velumvoyage

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews


object Widgets {

    fun refresh(c: Context) {
        val m = AppWidgetManager.getInstance(c) ?: return
        val cn = ComponentName(c, WidgetProvider::class.java)
        val ids = m.getAppWidgetIds(cn)
        if (ids.isEmpty()) return

        val i = Intent(c, WidgetProvider::class.java)
            .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
        c.sendBroadcast(i)
    }

    fun bind(c: Context, m: AppWidgetManager, widgetId: Int) {
        m.updateAppWidget(widgetId, render(c, widgetId, Sheet(c), ItemStore.load(c)))
    }

    fun render(c: Context, widgetId: Int, sheet: Sheet, items: List<Item>): RemoteViews {

        val item = dueQueue(items, System.currentTimeMillis()).firstOrNull()
        val rv = if (item == null) sheet.idle(c, widgetId) else sheet.punch(c, widgetId, item.name)
        if (widgetId == 0) return rv
        val open = Intent(c, MainActivity::class.java)
        val openPi = PendingIntent.getActivity(
            c, 1001, open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (item == null) {
            rv.setOnClickPendingIntent(R.id.widget_empty, openPi)
        } else {
            val done = Intent(c, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_DONE)
                .setData(Uri.parse("vellum://check/${item.id}/${item.nextDueMillis}"))
                .putExtra("id", item.id).putExtra("expected", item.nextDueMillis)
            rv.setOnClickPendingIntent(R.id.check_sheet, PendingIntent.getBroadcast(c, 0, done, PendingIntent.FLAG_IMMUTABLE))
            rv.setOnClickPendingIntent(R.id.w_name, openPi)

        }
        return rv
    }
}
