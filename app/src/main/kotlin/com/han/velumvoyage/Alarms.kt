package com.han.velumvoyage

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.time.LocalDate
import java.time.ZoneId

object Alarms {

    private const val PREF = "velumvoyage_alarms"
    private const val GRACE_PREFIX = "grace_"

    fun cancel(c: Context, id: Long) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        am.cancel(piFor(c, id))
        clearGrace(c, id)
    }

    fun cancelAll(c: Context) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        for (it in ItemStore.load(c)) {
            am.cancel(piFor(c, it.id))
            clearGrace(c, it.id)
        }
    }

    fun rescheduleAll(c: Context) {
        val now = System.currentTimeMillis()
        for (it in ItemStore.load(c)) {
            var whenTime = it.nextDueMillis
            if (whenTime <= now) {
                // 已逾期：若"每天补一次"的链条还在（下次补提醒时间未到），不动它，
                // 避免每次打开 App 都把提醒重置成"10 分钟后"造成轰炸。
                // 用持久化时间戳判断而非 PendingIntent 是否存在——PI 在闹钟取消/触发后
                // 并不会销毁，重启或被强停后 PI 还在但闹钟已丢，必须能重新补排。
                if (graceAt(c, it.id) > now) continue
                whenTime = now + 10 * 60 * 1000L
                setGrace(c, it.id, whenTime)
            } else {
                clearGrace(c, it.id)
            }
            set(c, it.id, whenTime)
        }
    }

    /** 逾期未完成时，第二天同一时刻再提醒一次 */
    fun scheduleNextDay(c: Context, it: Item) {
        val dt = LocalDate.now().plusDays(1).atTime(it.hour, it.minute)
        val whenTime = dt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        setGrace(c, it.id, whenTime)
        set(c, it.id, whenTime)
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

    private fun graceAt(c: Context, id: Long): Long =
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getLong(GRACE_PREFIX + id, 0L)

    private fun setGrace(c: Context, id: Long, at: Long) {
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit().putLong(GRACE_PREFIX + id, at).apply()
    }

    private fun clearGrace(c: Context, id: Long) {
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit().remove(GRACE_PREFIX + id).apply()
    }

    private fun piFor(c: Context, id: Long): PendingIntent {
        val i = Intent(c, AlarmReceiver::class.java)
            .setAction(AlarmReceiver.ACTION_REMIND)
            .putExtra("id", id)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(c, requestCode(id), i, flags)
    }

    /** id 是小的自增整数（见 ItemStore.nextId），31 位截断不再造成碰撞 */
    private fun requestCode(id: Long): Int = (id and 0x7fffffff).toInt()
}
