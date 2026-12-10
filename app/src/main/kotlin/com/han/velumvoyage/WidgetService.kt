package com.han.velumvoyage

import android.content.Context
import android.content.Intent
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
            val (status, colorRes, chipRes) = when {
                d < 0 -> Triple("逾期${-d}天", R.color.status_overdue, R.drawable.bg_chip_overdue)
                d == 0 -> Triple("今天", R.color.status_today, R.drawable.bg_chip_today)
                else -> Triple("${d}天后", R.color.status_ok, R.drawable.bg_chip_ok)
            }
            rv.setTextViewText(R.id.w_status, status)
            rv.setTextColor(R.id.w_status, ctx.getColor(colorRes))
            rv.setInt(R.id.w_status, "setBackgroundResource", chipRes)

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