package com.han.velumvoyage

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.time.LocalDate
import java.time.ZoneId

object Alarms {

    fun cancelAll(c: Context) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        for (it in ItemStore.load(c)) am.cancel(piFor(c, it.id))
    }

    fun rescheduleAll(c: Context) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val now = System.currentTimeMillis()
        for (it in ItemStore.load(c)) {
            var whenTime = it.nextDueMillis
            if (whenTime <= now) {
                // 已逾期：不立刻轰炸，10 分钟后给一次提醒，之后由 AlarmReceiver 每天补一次
                whenTime = now + 10 * 60 * 1000L
            }
            set(c, it.id, whenTime)
        }
    }

    /** 逾期未完成时，第二天同一时刻再提醒一次 */
    fun scheduleNextDay(c: Context, it: Item) {
        val dt = LocalDate.now().plusDays(1).atTime(it.hour, it.minute)
        set(c, it.id, dt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
    }

    private fun set(c: Context, id: Long, whenTime: Long) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = piFor(c, id)
        am.cancel(pi)
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        try {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenTime, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenTime, pi)
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenTime, pi)
        }
    }

    private fun piFor(c: Context, id: Long): PendingIntent {
        val i = Intent(c, AlarmReceiver::class.java)
            .setAction(AlarmReceiver.ACTION_REMIND)
            .putExtra("id", id)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(c, (id and 0x7fffffff).toInt(), i, flags)
    }
}