package com.han.velumvoyage

import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId

/**
 * 一件事：每隔 intervalDays 天做一次，计时起点是"上次真正完成的那天"。
 */
data class Item(
    var id: Long = 0L,
    var name: String = "",
    var intervalDays: Int = 7,
    var lastDoneEpochDay: Int = LocalDate.now().toEpochDay().toInt(),
    var hour: Int = 19,
    var minute: Int = 0
) {
    val lastDone: LocalDate
        get() = LocalDate.ofEpochDay(lastDoneEpochDay.toLong())

    val nextDue: LocalDate
        get() = lastDone.plusDays(intervalDays.toLong())

    /** 距离下次还差几天：负数=已逾期，0=今天该做 */
    val daysLeft: Int
        get() = (nextDue.toEpochDay() - LocalDate.now().toEpochDay()).toInt()

    val nextDueMillis: Long
        get() = nextDue.atTime(hour, minute)
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    val statusText: String
        get() = when {
            daysLeft < 0 -> "逾期 ${-daysLeft} 天"
            daysLeft == 0 -> "今天要浇/喂"
            daysLeft == 1 -> "明天"
            else -> "$daysLeft 天后"
        }

    val metaText: String
        get() = "每 $intervalDays 天 · 上次 ${lastDone.monthValue}月${lastDone.dayOfMonth}日 · " +
                "下次 ${nextDue.monthValue}月${nextDue.dayOfMonth}日"

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("intervalDays", intervalDays)
        put("lastDoneEpochDay", lastDoneEpochDay)
        put("hour", hour)
        put("minute", minute)
    }

    companion object {
        fun fromJson(o: JSONObject) = Item(
            id = o.optLong("id", System.currentTimeMillis()),
            name = o.optString("name", "未命名"),
            intervalDays = o.optInt("intervalDays", 7),
            lastDoneEpochDay = o.optInt("lastDoneEpochDay", LocalDate.now().toEpochDay().toInt()),
            hour = o.optInt("hour", 19),
            minute = o.optInt("minute", 0)
        )
    }
}