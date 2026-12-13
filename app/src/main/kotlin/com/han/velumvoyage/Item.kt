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
    var minute: Int = 0,
    val firstDue: Int? = null,
    val history: List<Int> = emptyList(),
    var unit: Int = 0,
    var amount: Int = 1,
    val start: Long = 0,
    val stamps: List<Long> = emptyList()
) {
    val timed get() = unit != 0
    val duration get() = amount * longArrayOf(0, 3600000, 60000, 1000)[unit]
    private val target get() = (stamps.lastOrNull()?.takeIf { it >= start } ?: start) + duration
    private fun local(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
    fun clock(ms: Long, pattern: String) = local(ms).format(java.time.format.DateTimeFormatter.ofPattern(pattern))
    val due get() = if (timed) target <= System.currentTimeMillis() else daysLeft <= 0
    fun completed(now: Long): Item? {
        val day = local(now).toLocalDate().toEpochDay().toInt()
        if (!timed && history.lastOrNull() == day) return null
        if (timed && now - (stamps.lastOrNull() ?: 0L) in 0..699L) return null
        return copy(history = history + day, stamps = stamps + now)
    }
    val lastDone: LocalDate
        get() = LocalDate.ofEpochDay(lastDoneEpochDay.toLong())

    val nextDue: LocalDate
        get() = when {
            timed -> local(target).toLocalDate()
            history.isNotEmpty() -> LocalDate.ofEpochDay(history.last().toLong()).plusDays(intervalDays.toLong())
            firstDue != null -> LocalDate.ofEpochDay(firstDue.toLong())
            else -> lastDone.plusDays(intervalDays.toLong())
        }

    /** 距离下次还差几天：负数=已逾期，0=今天该做 */
    val daysLeft: Int
        get() = (nextDue.toEpochDay() - LocalDate.now().toEpochDay()).toInt()

    val nextDueMillis: Long
        get() = if (timed) target else nextDue.atTime(hour, minute)
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    val statusText: String
        get() = when {
            timed && due -> "已到时"
            timed -> clock(target, if (daysLeft == 0) "HH:mm:ss" else "M/d HH:mm")
            daysLeft < 0 -> "逾期 ${-daysLeft} 天"
            daysLeft == 0 -> "今天该做了"
            daysLeft == 1 -> "明天"
            else -> "$daysLeft 天后"
        }

    val metaText: String
        get() = if (timed) "每 $amount ${units[unit]} · 下次 ${clock(target, "M/d HH:mm:ss")}" else "每 $intervalDays 天 · %02d:%02d · ".format(hour, minute) +
                "下次 ${nextDue.monthValue}月${nextDue.dayOfMonth}日"

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("intervalDays", intervalDays)
        put("lastDoneEpochDay", lastDoneEpochDay)
        put("hour", hour)
        put("minute", minute)
        put("firstDue", firstDue)
        put("history", org.json.JSONArray(history))
        put("unit", unit)
        put("amount", amount)
        put("start", start)
        put("stamps", org.json.JSONArray(stamps))
    }

    companion object {
        val units = listOf("天", "小时", "分钟", "秒")
        fun fromJson(o: JSONObject) = Item(
            id = o.optLong("id", System.currentTimeMillis()),
            name = o.optString("name", "未命名"),
            intervalDays = o.optInt("intervalDays", 7),
            lastDoneEpochDay = o.optInt("lastDoneEpochDay", LocalDate.now().toEpochDay().toInt()),
            hour = o.optInt("hour", 19),
            minute = o.optInt("minute", 0),
            firstDue = if (o.isNull("firstDue")) null else o.getInt("firstDue"),
            history = o.optJSONArray("history")?.let { a -> List(a.length()) { a.getInt(it) } }.orEmpty(),
            unit = o.optInt("unit", 0), amount = o.optInt("amount", 1), start = o.optLong("start", 0),
            stamps = o.optJSONArray("stamps")?.let { a -> List(a.length()) { a.getLong(it) } }.orEmpty()
        ).also {
            require(it.unit in units.indices && it.amount in 1..999999)
            require(!it.timed || it.start in 1..253402300799999L)
            require(it.stamps.size <= it.history.size && it.stamps.all { ms -> ms in 1..253402300799999L })
        }
    }
}
