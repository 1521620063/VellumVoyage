package com.han.velumvoyage

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context

class WidgetProvider : AppWidgetProvider() {
    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, options: android.os.Bundle) {
        onUpdate(ctx, mgr, intArrayOf(id))
    }

    override fun onUpdate(ctx: Context?, mgr: AppWidgetManager?, appWidgetIds: IntArray?) {
        ctx ?: return
        mgr ?: return
        appWidgetIds ?: return
        for (id in appWidgetIds) Widgets.bind(ctx, mgr, id)
    }
}
