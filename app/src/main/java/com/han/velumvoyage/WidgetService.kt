package com.han.velumvoyage

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import android.widget.RemoteViewsService

class WidgetService : RemoteViewsService() {

    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = Factory(applicationContext)

    private class Factory(private val ctx: Context) : RemoteViewsFactory {
        private var items: List<Item> = emptyList()

        override fun onCreate() {}

        override fun onDataSetChanged() {
            items = ItemStore.loadSorted(ctx)
        }

        override fun onDestroy() {
            items = emptyList()
        }

        override fun getCount(): Int = items.size

        override fun getViewAt(position: Int): RemoteViews? {
            if (position < 0 || position >= items.size) return null
            val it = items[position]

            val rv = RemoteViews(ctx.packageName, R.layout.widget_row)
            rv.setTextViewText(R.id.w_name, it.name)

            val d = it.daysLeft
            val (status, color) = when {
                d < 0 -> "逾期${-d}天" to Color.parseColor("#E5484D")
                d == 0 -> "今天" to Color.parseColor("#F5A623")
                else -> "${d}天后" to Color.parseColor("#7C8B80")
            }
            rv.setTextViewText(R.id.w_status, status)
            rv.setTextColor(R.id.w_status, color)

            val fill = Intent().putExtra("id", it.id)
            rv.setOnClickFillInIntent(R.id.widget_row_root, fill)
            return rv
        }

        override fun getLoadingView(): RemoteViews? = null

        override fun getViewTypeCount(): Int = 1

        override fun getItemId(position: Int): Long {
            return if (position in items.indices) items[position].id else position.toLong()
        }

        override fun hasStableIds(): Boolean = true
    }
}