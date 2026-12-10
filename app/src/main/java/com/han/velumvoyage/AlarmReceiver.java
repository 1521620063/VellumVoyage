package com.han.velumvoyage;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class AlarmReceiver extends BroadcastReceiver {

    public static final String ACTION_REMIND = "com.han.velumvoyage.ACTION_REMIND";
    public static final String ACTION_DONE = "com.han.velumvoyage.ACTION_DONE_FROM_NOTIFICATION";
    private static final String CHANNEL = "velumvoyage_remind";

    @Override
    public void onReceive(Context ctx, Intent intent) {
        if (intent == null) return;
        long id = intent.getLongExtra("id", -1L);

        if (ACTION_DONE.equals(intent.getAction())) {
            ItemStore.markDone(ctx, id);
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel((int) (id & 0x7fffffff));
            return;
        }

        Item it = ItemStore.byId(ctx, id);
        if (it == null) return;
        notify(ctx, it);
        Alarms.scheduleNextDay(ctx, it);
        Widgets.refresh(ctx);
    }

    static void notify(Context ctx, Item it) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        NotificationChannel ch = new NotificationChannel(CHANNEL, "养花养鱼提醒", NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription("该浇水、喂鱼或换水时提醒");
        ch.enableVibration(true);
        nm.createNotificationChannel(ch);

        Intent open = new Intent(ctx, MainActivity.class);
        PendingIntent openPi = PendingIntent.getActivity(ctx, (int) (it.id & 0x7fffffff), open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent done = new Intent(ctx, AlarmReceiver.class)
                .setAction(ACTION_DONE)
                .putExtra("id", it.id);
        PendingIntent donePi = PendingIntent.getBroadcast(ctx, (int) ((it.id + 7) & 0x7fffffff), done,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String body = it.daysLeft() < 0
                ? "已经逾期 " + (-it.daysLeft()) + " 天，做完点这里"
                : "今天是第 " + it.intervalDays + " 天，该它了";

        Notification n = new Notification.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle(it.name)
                .setContentText(body)
                .setAutoCancel(true)
                .setContentIntent(openPi)
                .addAction(new Notification.Action.Builder(
                        android.graphics.drawable.Icon.createWithResource(ctx, R.drawable.ic_notify),
                        "已完成", donePi).build())
                .build();

        try {
            nm.notify((int) (it.id & 0x7fffffff), n);
        } catch (SecurityException ignored) {
        }
    }
}