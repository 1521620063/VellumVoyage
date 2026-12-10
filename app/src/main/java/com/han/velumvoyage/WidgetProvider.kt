package com.han.velumvoyage

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent

class WidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_DONE = "com.han.velumvoyage.ACTION_DONE"
    }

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

    override fun onReceive(ctx: Context?, intent: Intent?) {
        val action = intent?.action
        if (ACTION_DONE == action) {
            val id = intent?.getLongExtra("id", -1L) ?: -1L
            if (id > 0 && ctx != null) ItemStore.markDone(ctx, id)
            return
        }
        super.onReceive(ctx, intent)
    }
}