package com.han.velumvoyage;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.RemoteViews;

import java.time.LocalDate;

public class Widgets {

    public static void refresh(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        if (m == null) return;
        ComponentName cn = new ComponentName(c, WidgetProvider.class);
        int[] ids = m.getAppWidgetIds(cn);
        if (ids == null || ids.length == 0) return;
        Intent i = new Intent(c, WidgetProvider.class)
                .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids);
        c.sendBroadcast(i);
        try {
            m.notifyAppWidgetViewDataChanged(ids, R.id.widget_list);
        } catch (Exception ignored) {
        }
    }

    static void bind(Context c, AppWidgetManager m, int widgetId) {
        RemoteViews rv = new RemoteViews(c.getPackageName(), R.layout.widget_root);

        Intent svc = new Intent(c, WidgetService.class);
        svc.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId);
        svc.setData(Uri.parse(svc.toUri(Intent.URI_INTENT_SCHEME)));
        rv.setRemoteAdapter(R.id.widget_list, svc);
        rv.setEmptyView(R.id.widget_list, R.id.widget_empty);

        // 点条目 = 打卡。fill-in 需要 mutable 的 template
        Intent doneTpl = new Intent(c, WidgetProvider.class).setAction(WidgetProvider.ACTION_DONE);
        PendingIntent tpl = PendingIntent.getBroadcast(c, 1000, doneTpl,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
        rv.setPendingIntentTemplate(R.id.widget_list, tpl);

        Intent open = new Intent(c, MainActivity.class);
        PendingIntent openPi = PendingIntent.getActivity(c, 1001, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        rv.setOnClickPendingIntent(R.id.widget_header, openPi);
        rv.setOnClickPendingIntent(R.id.widget_hint, openPi);

        LocalDate d = LocalDate.now();
        rv.setTextViewText(R.id.widget_hint, d.getMonthValue() + "月" + d.getDayOfMonth() + "日");

        m.updateAppWidget(widgetId, rv);
    }
}