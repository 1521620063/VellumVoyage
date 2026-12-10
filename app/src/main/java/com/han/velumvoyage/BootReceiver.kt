package com.han.velumvoyage

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context?, intent: Intent?) {
        ctx ?: return
        // 重启 / 覆盖安装 / 改时间后，把闹钟整体重建一遍
        Alarms.cancelAll(ctx)
        Alarms.rescheduleAll(ctx)
        Widgets.refresh(ctx)
    }
}