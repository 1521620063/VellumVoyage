package com.han.velumvoyage;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;

public class WidgetProvider extends AppWidgetProvider {

    public static final String ACTION_DONE = "com.han.velumvoyage.ACTION_DONE";

    @Override
    public void onUpdate(Context ctx, AppWidgetManager mgr, int[] appWidgetIds) {
        for (int id : appWidgetIds) {
            Widgets.bind(ctx, mgr, id);
        }
        try {
            mgr.notifyAppWidgetViewDataChanged(appWidgetIds, R.id.widget_list);
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onReceive(Context ctx, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_DONE.equals(action)) {
            long id = intent.getLongExtra("id", -1L);
            if (id > 0) {
                ItemStore.markDone(ctx, id);
            }
            return;
        }
        super.onReceive(ctx, intent);
    }
}