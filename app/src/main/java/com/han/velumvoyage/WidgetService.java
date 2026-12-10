package com.han.velumvoyage;

import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import java.util.ArrayList;
import java.util.List;

public class WidgetService extends RemoteViewsService {

    @Override
    public RemoteViewsFactory onGetViewFactory(Intent intent) {
        return new Factory(getApplicationContext());
    }

    static class Factory implements RemoteViewsFactory {

        private final Context ctx;
        private List<Item> items = new ArrayList<>();

        Factory(Context ctx) {
            this.ctx = ctx;
        }

        @Override
        public void onCreate() {
        }

        @Override
        public void onDataSetChanged() {
            items = ItemStore.loadSorted(ctx);
        }

        @Override
        public void onDestroy() {
            items = new ArrayList<>();
        }

        @Override
        public int getCount() {
            return items.size();
        }

        @Override
        public RemoteViews getViewAt(int position) {
            if (position < 0 || position >= items.size()) return null;
            Item it = items.get(position);

            RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_row);
            rv.setTextViewText(R.id.w_name, it.name);

            int d = it.daysLeft();
            String status;
            int color;
            if (d < 0) {
                status = "逾期" + (-d) + "天";
                color = Color.parseColor("#E5484D");
            } else if (d == 0) {
                status = "今天";
                color = Color.parseColor("#F5A623");
            } else {
                status = d + "天后";
                color = Color.parseColor("#7C8B80");
            }
            rv.setTextViewText(R.id.w_status, status);
            rv.setTextColor(R.id.w_status, color);

            Intent fill = new Intent();
            fill.putExtra("id", it.id);
            rv.setOnClickFillInIntent(R.id.widget_row_root, fill);
            return rv;
        }

        @Override
        public RemoteViews getLoadingView() {
            return null;
        }

        @Override
        public int getViewTypeCount() {
            return 1;
        }

        @Override
        public long getItemId(int position) {
            if (position >= 0 && position < items.size()) return items.get(position).id;
            return position;
        }

        @Override
        public boolean hasStableIds() {
            return true;
        }
    }
}