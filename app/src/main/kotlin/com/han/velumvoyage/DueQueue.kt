package com.han.velumvoyage

// 从当前清单重建队列，编辑、删除、撤销后不必同步第二份状态。
fun dueQueue(items: List<Item>, now: Long): List<Item> = items
    .filter { it.nextDueMillis <= now }
    .sortedWith(compareBy<Item> { it.nextDueMillis }.thenBy { it.id })
