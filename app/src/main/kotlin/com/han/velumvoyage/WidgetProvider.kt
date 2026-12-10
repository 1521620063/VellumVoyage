package com.han.velumvoyage

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context

class WidgetProvider : AppWidgetProvider() {

    override fun onUpdate(ctx: Context?, mgr: AppWidgetManager?, appWidgetIds: IntArray?) {
        ctx ?: return
        mgr ?: return
        appWidgetIds ?: return
        for (id in appWidgetIds) Widgets.bind(ctx, mgr, id)
        try {
            mgr.notifyAppWidgetViewDataChanged(appWidgetIds, R.id.widget_list)
        } catch (_: Exception) {
        }
    }
}
