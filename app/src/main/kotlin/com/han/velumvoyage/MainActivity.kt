package com.han.velumvoyage

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.time.LocalDate

class MainActivity : Activity() {

    private lateinit var listBox: LinearLayout
    private lateinit var subtitle: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        listBox = findViewById(R.id.list)
        subtitle = findViewById(R.id.subtitle)
        findViewById<Button>(R.id.add).setOnClickListener { showEdit(null) }
        askForPermissions()
    }

    override fun onResume() {
        super.onResume()
        Alarms.rescheduleAll(this)
        Widgets.refresh(this)
        render()
    }

    private fun render() {
        val items = ItemStore.loadSorted(this)
        listBox.removeAllViews()

        val today = LocalDate.now()
        val due = items.count { it.daysLeft <= 0 }
        subtitle.text = when {
            items.isEmpty() -> "${today.monthValue}月${today.dayOfMonth}日 · 还没有事项"
            due == 0 -> "${today.monthValue}月${today.dayOfMonth}日 · 今天没有要做的，歇着"
            else -> "${today.monthValue}月${today.dayOfMonth}日 · $due 件该做了"
        }

        val inf = LayoutInflater.from(this)
        for (item in items) {
            val row = inf.inflate(R.layout.item_row, listBox, false)
            val name = row.findViewById<TextView>(R.id.name)
            val meta = row.findViewById<TextView>(R.id.meta)
            val status = row.findViewById<TextView>(R.id.status)
            val done = row.findViewById<Button>(R.id.done)

            name.text = item.name
            meta.text = item.metaText
            status.text = item.statusText
            status.setTextColor(
                getColor(
                    when {
                        item.daysLeft < 0 -> R.color.status_overdue
                        item.daysLeft == 0 -> R.color.status_today
                        else -> R.color.status_ok
                    }
                )
            )

            done.setOnClickListener {
                ItemStore.markDone(this, item.id)
                Toast.makeText(this, "已打卡：${item.name}", Toast.LENGTH_SHORT).show()
                render()
            }
            row.setOnClickListener { showEdit(item) }
            row.setOnLongClickListener {
                showRowMenu(item)
                true
            }
            listBox.addView(row)
        }
    }

    private fun showRowMenu(it: Item) {
        AlertDialog.Builder(this)
            .setTitle(it.name)
            .setItems(arrayOf("编辑", "把上次完成改回今天", "删除")) { _, which ->
                when (which) {
                    0 -> showEdit(it)
                    1 -> {
                        ItemStore.markDone(this, it.id)
                        render()
                    }
                    2 -> confirmDelete(it)
                }
            }
            .show()
    }

    private fun confirmDelete(it: Item) {
        AlertDialog.Builder(this)
            .setMessage("删除「${it.name}」？")
            .setPositiveButton("删除") { _, _ ->
                ItemStore.remove(this, it.id)
                render()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun showEdit(editing: Item?) {
        val pad = dp(20)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, dp(8), pad, 0)
        }

        val nameIn = EditText(this).apply {
            hint = "名称，例如：浇水 · 3天组"
            inputType = InputType.TYPE_CLASS_TEXT
            if (editing != null) setText(editing.name)
        }
        val daysIn = EditText(this).apply {
            hint = "隔几天一次，例如 3"
            inputType = InputType.TYPE_CLASS_NUMBER
            setText((editing?.intervalDays ?: 7).toString())
        }
        val timeIn = EditText(this).apply {
            hint = "每天几点提醒，24 小时制，例如 19:00"
            inputType = InputType.TYPE_CLASS_DATETIME
            setText(editing?.let { String.format("%02d:%02d", it.hour, it.minute) } ?: "19:00")
        }
        box.addView(nameIn)
        box.addView(daysIn)
        box.addView(timeIn)

        val tip = TextView(this).apply {
            text = "从你打卡的那天开始算，不是固定日期。晚浇一天，下次就整体往后挪一天。"
            textSize = 12f
            setTextColor(getColor(R.color.ink_soft))
            setPadding(0, dp(10), 0, 0)
        }
        box.addView(tip)

        val dlg = AlertDialog.Builder(this)
            .setTitle(if (editing == null) "添加一件事" else "编辑")
            .setView(box)
            .setPositiveButton("保存", null)
            .setNegativeButton("取消", null)
            .create()

        dlg.setOnShowListener {
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = nameIn.text.toString().trim()
                if (name.isEmpty()) {
                    Toast.makeText(this, "给它起个名字", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val days = daysIn.text.toString().trim().toIntOrNull() ?: 0
                if (days < 1 || days > 365) {
                    Toast.makeText(this, "天数填 1 到 365", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                var hour = 19
                var minute = 0
                val t = timeIn.text.toString().trim().replace("：", ":").replace(".", ":")
                try {
                    val parts = t.split(":")
                    hour = parts[0].trim().toInt()
                    if (parts.size > 1) minute = parts[1].trim().toInt()
                    if (hour < 0 || hour > 23 || minute < 0 || minute > 59) throw IllegalArgumentException()
                } catch (_: Exception) {
                    Toast.makeText(this, "时间写成 19:00 这样", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }

                val item = editing ?: Item()
                if (editing == null) {
                    item.id = ItemStore.nextId(this)
                    item.lastDoneEpochDay = LocalDate.now().toEpochDay().toInt()
                }
                item.name = name
                item.intervalDays = days
                item.hour = hour
                item.minute = minute

                ItemStore.upsert(this, item)
                dlg.dismiss()
                render()
            }
        }
        dlg.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        dlg.show()
        dlg.getButton(AlertDialog.BUTTON_POSITIVE)?.setTextColor(getColor(R.color.primary))
        dlg.getButton(AlertDialog.BUTTON_NEGATIVE)?.setTextColor(getColor(R.color.ink_soft))
    }

    private fun askForPermissions() {
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
            }
        }
        if (Build.VERSION.SDK_INT >= 31) {
            val am = getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            if (am != null && !am.canScheduleExactAlarms()) {
                try {
                    val i = Intent(
                        android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        Uri.parse("package:$packageName")
                    )
                    startActivity(i)
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun dp(v: Int): Int = (resources.displayMetrics.density * v).toInt()
}