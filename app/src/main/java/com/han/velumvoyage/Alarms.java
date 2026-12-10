package com.han.velumvoyage;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

public class Alarms {

    public static void cancelAll(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        for (Item it : ItemStore.load(c)) {
            am.cancel(piFor(c, it.id));
        }
    }

    public static void rescheduleAll(Context c) {
        List<Item> list = ItemStore.load(c);
        long now = System.currentTimeMillis();
        for (Item it : list) {
            long when = it.nextDueMillis();
            if (when <= now) {
                // 已逾期：不立刻轰炸，10 分钟后给一次提醒，之后由 AlarmReceiver 每天补一次
                when = now + 10 * 60 * 1000L;
            }
            set(c, it.id, when);
        }
    }

    /** 逾期未完成时，第二天同一时刻再提醒一次 */
    public static void scheduleNextDay(Context c, Item it) {
        LocalDateTime dt = LocalDate.now().plusDays(1).atTime(it.hour, it.minute);
        long when = dt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        set(c, it.id, when);
    }

    public static void set(Context c, long id, long when) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = piFor(c, id);
        am.cancel(pi);
        try {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
            }
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
        }
    }

    private static PendingIntent piFor(Context c, long id) {
        Intent i = new Intent(c, AlarmReceiver.class)
                .setAction(AlarmReceiver.ACTION_REMIND)
                .putExtra("id", id);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(c, (int) (id & 0x7fffffff), i, flags);
    }
}