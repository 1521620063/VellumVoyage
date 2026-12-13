import com.han.velumvoyage.Item
import com.han.velumvoyage.newer
import com.han.velumvoyage.dueQueue

fun main() {
    check((0L..31L).map { com.han.velumvoyage.verseAt(it * 1800000L) }.distinct().size == 32)
    check(com.han.velumvoyage.verseAt(0) == com.han.velumvoyage.verseAt(1799999))
    check(newer("v1.10.0", "1.9.9"))
    check(!newer("1.0.0", "1.0.0"))
    check(!newer("v0.9.9", "1.0.0"))
    check(runCatching { newer("v1.2.0-beta", "1.0.0") }.isFailure)
    val start = 1700000000000L
    for ((unit, scale) in listOf(1 to 3600000L, 2 to 60000L, 3 to 1000L)) {
        val item = Item(unit = unit, amount = 2, start = start)
        check(item.nextDueMillis == start + 2 * scale)
        val done = item.completed(start + 3500)!!
        check(done.nextDueMillis == start + 3500 + 2 * scale)
        check(done.completed(start + 3600) == null)
        check(done.completed(start + 5500)!!.history.size == 2)
    }
    val daily = Item(intervalDays = 3).completed(start)!!
    check(daily.nextDue.toEpochDay() == daily.history.last() + 3L)
    check(daily.completed(start + 1000) == null)
    val base = Item(id = 1, name = "喂鱼", unit = 3, amount = 10, start = start)
    val queue = mutableListOf(base.copy(id = 3, name = "换水", amount = 15),
        base.copy(id = 2, name = "浇花"), base, base.copy(id = 4, amount = 60))
    check(dueQueue(queue, start + 9999).isEmpty())
    check(dueQueue(queue, start + 10000).map { it.id } == listOf(1L, 2L))
    val now = start + 15000
    for (id in 1L..3L) {
        val head = dueQueue(queue, now).first()
        check(head.id == id)
        queue[queue.indexOf(head)] = head.completed(now)!!
    }
    check(dueQueue(queue, now).isEmpty())
    check(dueQueue(queue, now + 10000).first().id == 1L)
    val day = Item(hour = 19, firstDue = 20000)
    check(dueQueue(listOf(day), day.nextDueMillis - 1).isEmpty())
    check(dueQueue(listOf(day), day.nextDueMillis).single() == day)
    println("Period and queue checks passed")
}
