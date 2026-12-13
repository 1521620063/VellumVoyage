package com.han.velumvoyage

import android.content.Context
import org.json.JSONArray
import java.time.LocalDate

object ItemStore {
    private const val PREF = "velumvoyage_store"
    private const val KEY = "items"

    @Synchronized
    fun load(ctx: Context): MutableList<Item> {
        val sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val raw = sp.getString(KEY, null)
        if (raw == null) {
            val list = seed()
            save(ctx, list)
            return list
        }
        val list = mutableListOf<Item>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) list.add(Item.fromJson(arr.getJSONObject(i)))
        } catch (_: Exception) {
        }
        return list
    }

    @Synchronized
    fun save(ctx: Context, list: List<Item>) {
        val arr = JSONArray()
        for (it in list) arr.put(it.toJson())
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit().putString(KEY, arr.toString()).apply()
    }

    fun loadSorted(ctx: Context): List<Item> =
        load(ctx).sortedWith(compareBy({ it.nextDueMillis }, { it.name }))

    fun byId(ctx: Context, id: Long): Item? = load(ctx).firstOrNull { it.id == id }

    /**
     * 删除最大编号后仍保留分配记录，避免旧点击命中新事项。
     * 保持小整数，避免毫秒时间戳在 PendingIntent requestCode 的 31 位截断下发生碰撞。
     */
    @Synchronized
    fun nextId(ctx: Context): Long {
        val sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val id = maxOf(sp.getLong("last_id", 0L), load(ctx).maxOfOrNull { it.id } ?: 0L) + 1L
        sp.edit().putLong("last_id", id).apply()
        return id
    }

    /** 打卡：把"上次完成日"设成今天，下次自动从今天往后推 intervalDays 天 */
    @Synchronized
    fun markDone(ctx: Context, id: Long, expected: Long = 0): Boolean {
        val list = load(ctx)
        val item = list.firstOrNull { it.id == id } ?: return false
        if (expected != 0L && expected != item.nextDueMillis) return false
        list[list.indexOf(item)] = item.completed(System.currentTimeMillis()) ?: return false
        save(ctx, list)
        Alarms.cancel(ctx, id)
        Alarms.rescheduleAll(ctx)
        Widgets.refresh(ctx)
        return true
    }

    @Synchronized
    fun upsert(ctx: Context, item: Item) {
        val list = load(ctx)
        val idx = list.indexOfFirst { it.id == item.id }
        if (idx >= 0) list[idx] = list[idx].copy(name = item.name, intervalDays = item.intervalDays,
            hour = item.hour, minute = item.minute, unit = item.unit, amount = item.amount,
            start = if (item.timed && !list[idx].timed) System.currentTimeMillis() else list[idx].start)
        else list.add(if (item.timed) item.copy(start = System.currentTimeMillis()) else item)
        save(ctx, list)
        // 编辑过的事项（含仍逾期的）必须重排，先撤掉旧排期
        Alarms.cancel(ctx, item.id)
        Alarms.rescheduleAll(ctx)
        Widgets.refresh(ctx)
    }

    @Synchronized
    fun remove(ctx: Context, id: Long) {
        // 先取消该事项的闹钟，再从存储删除；顺序反了会残留系统闹钟
        Alarms.cancel(ctx, id)
        val list = load(ctx)
        if (!list.removeAll { it.id == id }) return
        val sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        if (id > sp.getLong("last_id", 0L)) sp.edit().putLong("last_id", id).apply()
        save(ctx, list)
        Alarms.rescheduleAll(ctx)
        Widgets.refresh(ctx)
    }

    @Synchronized
    fun undo(ctx: Context, item: Item) {
        val list = load(ctx)
        val index = list.indexOf(item)
        if (index < 0 || item.history.isEmpty()) return
        list[index] = item.copy(history = item.history.dropLast(1), stamps = item.stamps.dropLast(1))
        save(ctx, list)
        Alarms.cancel(ctx, item.id)
        Alarms.rescheduleAll(ctx)
        Widgets.refresh(ctx)
    }

    @Synchronized
    fun append(ctx: Context, items: List<Item>) {
        val list = load(ctx)
        val start = nextId(ctx)
        save(ctx, list + items.mapIndexed { i, item -> item.copy(id = start + i) })
        Alarms.rescheduleAll(ctx)
        Widgets.refresh(ctx)
    }

    private fun seed(): MutableList<Item> = mutableListOf(
        Item(id = 1, name = "浇水 · 3天组", intervalDays = 3, hour = 19, minute = 0),
        Item(id = 2, name = "喂凤尾鱼", intervalDays = 5, hour = 19, minute = 0),
        Item(id = 3, name = "浇水 · 7天组", intervalDays = 7, hour = 19, minute = 0),
        Item(id = 4, name = "给鱼换水", intervalDays = 7, hour = 19, minute = 30),
        Item(id = 5, name = "浇水 · 14天组", intervalDays = 14, hour = 19, minute = 0),
        Item(id = 6, name = "浇水 · 20天组", intervalDays = 20, hour = 19, minute = 0)
    )
}
