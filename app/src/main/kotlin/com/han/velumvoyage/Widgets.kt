package com.han.velumvoyage

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import java.time.LocalDate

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
        val rv = sheet.root(c, widgetId)
        val queue = dueQueue(items, System.currentTimeMillis())
        val item = queue.firstOrNull()
        rv.removeAllViews(R.id.widget_list)
        rv.setViewVisibility(R.id.widget_empty, if (item == null) 0 else 8)
        rv.setViewVisibility(R.id.widget_list, if (item == null) 8 else 0)
        val verses = listOf("云过松梢，心也闲。", "风轻水静，且听花开。", "一笺留白，半日清闲。", "舟泊闲云，且歇一歇。", "山色入窗，茶正温。")
        rv.setTextViewText(R.id.widget_empty, verses[Math.floorMod(LocalDate.now().toEpochDay(), verses.size.toLong()).toInt()])
        if (queue.size > 1) rv.setTextViewText(R.id.widget_hint, "待办 ${queue.size}  ↻")
        val open = Intent(c, MainActivity::class.java)
        val openPi = PendingIntent.getActivity(
            c, 1001, open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        rv.setOnClickPendingIntent(R.id.widget_header, openPi)
        rv.setOnClickPendingIntent(R.id.widget_hint, PendingIntent.getBroadcast(c, 0,
            Intent(c, AlarmReceiver::class.java).setAction(AlarmReceiver.REFRESH), PendingIntent.FLAG_IMMUTABLE))

        rv.setOnClickPendingIntent(R.id.widget_empty, openPi)
        if (item != null) {
            val days = if (item.timed) (if (item.due) -1 else 2) else item.daysLeft
            val row = sheet.row(c, widgetId, item.name, days, if (item.timed) item.statusText else null)
            val done = Intent(c, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_DONE)
                .setData(Uri.parse("vellum://check/${item.id}/${item.nextDueMillis}"))
                .putExtra("id", item.id).putExtra("expected", item.nextDueMillis)
            row.setOnClickPendingIntent(R.id.check_sheet, PendingIntent.getBroadcast(c, 0, done, PendingIntent.FLAG_IMMUTABLE))
            row.setOnClickPendingIntent(R.id.w_name, openPi)
            rv.addView(R.id.widget_list, row)
        }
        return rv
    }
}
