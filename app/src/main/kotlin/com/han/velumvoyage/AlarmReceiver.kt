package com.han.velumvoyage

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon

class AlarmReceiver : BroadcastReceiver() {

    companion object {
        const val REFRESH = "com.han.velumvoyage.REFRESH"
        private const val LATER = "com.han.velumvoyage.LATER"
        const val ACTION_REMIND = "com.han.velumvoyage.ACTION_REMIND"
        const val ACTION_DONE = "com.han.velumvoyage.ACTION_DONE_FROM_NOTIFICATION"
        private const val CHANNEL = "velumvoyage_remind"
    }

    override fun onReceive(ctx: Context, intent: Intent?) {
        intent ?: return
        if (intent.action == REFRESH) {
            Widgets.refresh(ctx)
            return
        }
        val id = intent.getLongExtra("id", -1L)
        if (id <= 0) return

        if (ACTION_DONE == intent.action) {
            val ok = ItemStore.markDone(ctx, id, intent.getLongExtra("expected", 0))
            android.widget.Toast.makeText(ctx, if (ok) "已打卡 · 长按清单事项可撤销" else "已经打卡或事项已更新", 0).show()
            return
        }

        val it = ItemStore.byId(ctx, id) ?: return
        // 已打卡（或残留闹钟迟到）就不再打扰；逾期链条也到此为止
        if (it.nextDueMillis > System.currentTimeMillis()) return
        if (intent.action == LATER) {
            Alarms.snooze(ctx, it)
            return
        }
        if (intent.action != ACTION_REMIND) return
        notify(ctx, it)
        Alarms.scheduleNextDay(ctx, it)
        Widgets.refresh(ctx)
    }

    private fun notify(ctx: Context, it: Item) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        // 用户关了通知（含 API 33+ 拒绝授权）就别白构建
        if (!nm.areNotificationsEnabled()) return

        val ch = NotificationChannel(CHANNEL, "云笺渡提醒", NotificationManager.IMPORTANCE_HIGH)
        ch.description = "该浇水、喂鱼或换水时提醒"
        ch.enableVibration(true)
        nm.createNotificationChannel(ch)

        val open = Intent(ctx, MainActivity::class.java)
        val openPi = PendingIntent.getActivity(
            ctx, (it.id and 0x7fffffff).toInt(), open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val done = Intent(ctx, AlarmReceiver::class.java)
            .setAction(ACTION_DONE)
            .putExtra("id", it.id)
        // 与提醒闹钟的 requestCode 空间错开，避免同组件广播互相顶掉
        val donePi = PendingIntent.getBroadcast(
            ctx, ((it.id + 1_000_000L) and 0x7fffffff).toInt(), done,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val body = if (it.timed) "${it.amount}${Item.units[it.unit]}已到，完成后重新计时" else if (it.daysLeft < 0) {
            "已经逾期 ${-it.daysLeft} 天，做完点这里"
        } else {
            "今天该做了"
        }

        val later = PendingIntent.getBroadcast(ctx, it.id.toInt(),
            Intent(ctx, AlarmReceiver::class.java).setAction(LATER).putExtra("id", it.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(it.name)
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(openPi)
            .addAction(Notification.Action.Builder(Icon.createWithResource(ctx, R.drawable.ic_notify),
                "1 小时后提醒", later).build())
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(ctx, R.drawable.ic_notify), "已完成", donePi
                ).build()
            )
            .build()

        try {
            nm.notify((it.id and 0x7fffffff).toInt(), n)
        } catch (_: SecurityException) {
        }
    }
}
