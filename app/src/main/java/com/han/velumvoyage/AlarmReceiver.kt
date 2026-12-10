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
        const val ACTION_REMIND = "com.han.velumvoyage.ACTION_REMIND"
        const val ACTION_DONE = "com.han.velumvoyage.ACTION_DONE_FROM_NOTIFICATION"
        private const val CHANNEL = "velumvoyage_remind"
    }

    override fun onReceive(ctx: Context, intent: Intent?) {
        intent ?: return
        val id = intent.getLongExtra("id", -1L)

        if (ACTION_DONE == intent.action) {
            ItemStore.markDone(ctx, id)
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel((id and 0x7fffffff).toInt())
            return
        }

        val it = ItemStore.byId(ctx, id) ?: return
        notify(ctx, it)
        Alarms.scheduleNextDay(ctx, it)
        Widgets.refresh(ctx)
    }

    private fun notify(ctx: Context, it: Item) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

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
        val donePi = PendingIntent.getBroadcast(
            ctx, ((it.id + 7) and 0x7fffffff).toInt(), done,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val body = if (it.daysLeft < 0) {
            "已经逾期 ${-it.daysLeft} 天，做完点这里"
        } else {
            "今天是第 ${it.intervalDays} 天，该它了"
        }

        val n = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(it.name)
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(openPi)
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