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
        // onUpdate 里已经做了绑定 + notifyAppWidgetViewDataChanged，这里只发广播，避免双重刷新
        val i = Intent(c, WidgetProvider::class.java)
            .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
        c.sendBroadcast(i)
    }

    fun bind(c: Context, m: AppWidgetManager, widgetId: Int) {
        val rv = RemoteViews(c.packageName, R.layout.widget_root)

        val svc = Intent(c, WidgetService::class.java)
        svc.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        svc.data = Uri.parse(svc.toUri(Intent.URI_INTENT_SCHEME))
        rv.setRemoteAdapter(R.id.widget_list, svc)
        rv.setEmptyView(R.id.widget_list, R.id.widget_empty)

        // 点条目 = 打卡。fill-in 需要 mutable 的 template。
        // 目标指向 exported=false 的 AlarmReceiver：PendingIntent 以本应用身份发送，
        // 非导出组件照常收到；而第三方 App 无法伪造显式广播到非导出组件，防止被恶意打卡
        val doneTpl = Intent(c, AlarmReceiver::class.java)
            .setAction(AlarmReceiver.ACTION_DONE)
        val tpl = PendingIntent.getBroadcast(
            c, 1000, doneTpl,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
        rv.setPendingIntentTemplate(R.id.widget_list, tpl)

        val open = Intent(c, MainActivity::class.java)
        val openPi = PendingIntent.getActivity(
            c, 1001, open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        rv.setOnClickPendingIntent(R.id.widget_header, openPi)
        rv.setOnClickPendingIntent(R.id.widget_hint, openPi)

        val d = LocalDate.now()
        rv.setTextViewText(R.id.widget_hint, "${d.monthValue}月${d.dayOfMonth}日")

        m.updateAppWidget(widgetId, rv)
    }
}