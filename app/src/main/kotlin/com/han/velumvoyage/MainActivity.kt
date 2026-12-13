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
        findViewById<Button>(R.id.tools).setOnClickListener { tools() }
        askForPermissions()
    }

    override fun onResume() {
        super.onResume()
        Alarms.rescheduleAll(this)
        Widgets.refresh(this)
        render()
    }

    private val releases by lazy { Releases(this) }
    var started = false
        private set
    override fun onStart() {
        super.onStart()
        started = true
        releases.check(false)
    }
    override fun onStop() {
        started = false
        super.onStop()
    }

    private fun tools() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        val enabled = nm.areNotificationsEnabled() && nm.getNotificationChannel("velumvoyage_remind")?.importance != 0
        val exact = Build.VERSION.SDK_INT < 31 || (getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()
        val options = arrayOf("通知：" + if (enabled) "已开启" else "已关闭",
            "准时提醒：" + if (exact) "已允许" else "未允许，可能延迟", "导出备份", "导入备份", "笺面设置", "检查更新 · ${releases.version}")
        AlertDialog.Builder(this).setTitle("提醒权限与数据备份").setItems(options) { _, n ->
            try {
                when (n) {
                    4 -> showSheet()
                    5 -> releases.check(true)
                    0 -> startActivity(Intent("android.settings.APP_NOTIFICATION_SETTINGS")
                        .putExtra("android.provider.extra.APP_PACKAGE", packageName))
                    1 -> if (Build.VERSION.SDK_INT >= 31) startActivity(Intent("android.settings.REQUEST_SCHEDULE_EXACT_ALARM", Uri.parse("package:$packageName")))
                        else toast("此系统不需要额外授权")
                    2 -> startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("application/json").putExtra(Intent.EXTRA_TITLE, "云笺渡-${LocalDate.now()}.json"), 501)
                    3 -> startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 502)
                }
            } catch (e: Exception) {
                android.util.Log.e("MainActivity", "工具页面打开失败: $n", e)
                toast(if (n == 4) "笺面预览加载失败" else "无法打开系统页面")
            }
        }.show()
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || requestCode !in 501..502) return
        val uri = data?.data ?: return
        Thread {
            try {
                if (requestCode == 501) {
                    val json = org.json.JSONArray(ItemStore.load(this).map { it.toJson() }).toString()
                    requireNotNull(contentResolver.openOutputStream(uri, "wt")).bufferedWriter().use { it.write(json) }
                    runOnUiThread { toast("备份已导出") }
                } else {
                    val items = requireNotNull(contentResolver.openInputStream(uri)).bufferedReader().use { reader ->
                        val text = StringBuilder()
                        val buffer = CharArray(8192)
                        while (true) {
                            val count = reader.read(buffer)
                            if (count < 0) break
                            require(text.length + count <= 2000000)
                            text.append(buffer, 0, count)
                        }
                        val arr = org.json.JSONArray(text.toString())
                        require(arr.length() <= 500)
                        List(arr.length()) { i ->
                            val obj = arr.getJSONObject(i)
                            require(obj.get("name") is String && obj.getString("name").isNotBlank())
                            require(obj.getInt("intervalDays") in 1..365 && obj.getInt("hour") in 0..23 && obj.getInt("minute") in 0..59)
                            require(obj.getInt("lastDoneEpochDay") in -100000..3000000)
                            if (obj.has("history")) obj.getJSONArray("history")
                            val item = Item.fromJson(obj).copy(id = 0L)
                            require(item.history.all { it in -100000..3000000 } && (item.firstDue ?: 0) in -100000..3000000)
                            item
                        }
                    }
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        val existing = ItemStore.load(this).map { it.copy(id = 0L) }.toSet()
                        val additions = items.distinct().filterNot { it in existing }
                        if (additions.isEmpty()) toast("没有新事项")
                        else if (existing.size + additions.size > 500) toast("导入后超过 500 项，未修改清单")
                        else AlertDialog.Builder(this).setMessage("追加 ${additions.size} 项？原有事项将保留。")
                            .setNegativeButton("取消", null).setPositiveButton("导入") { _, _ ->
                                ItemStore.append(this, additions)
                                render()
                            }.show()
                    }
                }
            } catch (_: Exception) { runOnUiThread { toast("备份操作失败，请检查文件格式、大小和访问权限") } }
        }.start()
    }

    private fun render() {
        val items = ItemStore.loadSorted(this)
        listBox.removeAllViews()

        val today = LocalDate.now()
        val due = items.count { it.due }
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
                        item.timed && !item.due -> R.color.status_ok
                        item.daysLeft < 0 -> R.color.status_overdue
                        item.daysLeft == 0 -> R.color.status_today
                        else -> R.color.status_ok
                    }
                )
            )

            done.setOnClickListener {
                val ok = ItemStore.markDone(this, item.id, item.nextDueMillis)
                toast(if (ok) "已打卡：${item.name}" else "已经打卡或事项已更新")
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
            .setItems(arrayOf("编辑", "打卡历史与撤销", "删除")) { _, which ->
                when (which) {
                    0 -> showEdit(it)
                    1 -> {
                        val dialog = AlertDialog.Builder(this).setTitle(it.name + " · 打卡历史")
                            .setNegativeButton("关闭", null)
                        if (it.history.isEmpty()) dialog.setMessage("暂无打卡记录")
                        else {
                            val dates = it.history.asReversed().mapIndexed { i, day ->
                                it.stamps.getOrNull(it.stamps.lastIndex - i)?.let { ms -> it.clock(ms, "yyyy-MM-dd HH:mm:ss") }
                                    ?: LocalDate.ofEpochDay(day.toLong()).toString()
                            }
                            dialog.setItems(dates.toTypedArray(), null)
                            dialog.setPositiveButton("撤销最近一次") { _, _ ->
                                ItemStore.undo(this, it)
                                render()
                            }
                        }
                        dialog.show()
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
            hint = "间隔"
            inputType = InputType.TYPE_CLASS_NUMBER
            setText((if (editing?.timed == true) editing.amount else editing?.intervalDays ?: 7).toString())
        }
        var hour = editing?.hour ?: 19
        var minute = editing?.minute ?: 0
        val timeIn = Button(this).apply {
            text = "提醒时间   %02d:%02d".format(hour, minute)
            setOnClickListener {
                android.app.TimePickerDialog(this@MainActivity, { _, h, m ->
                    hour = h
                    minute = m
                    text = "提醒时间   %02d:%02d".format(h, m)
                }, hour, minute, true).show()
            }
        }
        box.addView(nameIn)
        val units = android.widget.Spinner(this).apply {
            adapter = android.widget.ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, Item.units)
            setSelection(editing?.unit ?: 0)
        }
        box.addView(LinearLayout(this).apply {
            addView(TextView(context).apply { text = "每隔" })
            addView(daysIn, LinearLayout.LayoutParams(0, -2, 1f))
            addView(units, dp(112), dp(48))
        })
        box.addView(timeIn)
        var first: LocalDate? = null
        val firstButton = Button(this).apply {
            text = "首次提醒：按间隔计算"
            setOnClickListener {
                val date = first ?: LocalDate.now().plusDays(daysIn.text.toString().toLongOrNull()?.coerceIn(1L, 365L) ?: 7L)
                android.app.DatePickerDialog(this@MainActivity, { _, y, m, d ->
                    first = LocalDate.of(y, m + 1, d)
                    text = "首次提醒：$first"
                }, date.year, date.monthValue - 1, date.dayOfMonth).apply {
                    datePicker.minDate = System.currentTimeMillis()
                    show()
                }
            }
        }
        if (editing == null) box.addView(firstButton)
        val tip = TextView(this).apply {
            text = "从你打卡的那天开始算，不是固定日期。晚浇一天，下次就整体往后挪一天。"
            textSize = 12f
            setTextColor(getColor(R.color.ink_soft))
            setPadding(0, dp(10), 0, 0)
        }
        box.addView(tip)
        units.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, pos: Int, id: Long) {
                timeIn.visibility = if (pos == 0) 0 else 8
                firstButton.visibility = timeIn.visibility
                tip.text = if (pos == 0) "按打卡日期顺延，在指定时刻提醒。" else "从创建或上次打卡时刻起算。系统省电时提醒可能延迟。"
            }
        }

        val dlg = AlertDialog.Builder(this)
            .setTitle(if (editing == null) "添加一件事" else "编辑")
            .setView(android.widget.ScrollView(this).apply { addView(box) })
            .setPositiveButton("保存", null)
            .setNegativeButton("取消", null)
            .create()

        dlg.setOnShowListener {
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = nameIn.text.toString().trim()
                if (name.isBlank() || name.length > 80 || name.any { it.isISOControl() }) {
                    nameIn.error = "请输入 1 至 80 个字符的单行名称"
                    nameIn.requestFocus()
                    return@setOnClickListener
                }
                val days = daysIn.text.toString().trim().toIntOrNull() ?: 0
                val unit = units.selectedItemPosition
                if (unit != 0 && days !in 1..999999) {
                    toast("间隔填 1 到 999999")
                    return@setOnClickListener
                }
                if (unit == 0 && days !in 1..365) {
                    Toast.makeText(this, "天数填 1 到 365", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val date = first?.takeIf { unit == 0 }
                if (date != null && !date.atTime(hour, minute).isAfter(java.time.LocalDateTime.now())) {
                    toast("首次提醒已过，请重新选择日期或时间")
                    return@setOnClickListener
                }

                val item = editing?.copy() ?: Item(firstDue = date?.toEpochDay()?.toInt())
                if (editing == null) {
                    item.id = ItemStore.nextId(this)
                    item.lastDoneEpochDay = LocalDate.now().toEpochDay().toInt()
                }
                item.name = name
                item.unit = unit
                if (unit == 0) item.intervalDays = days else item.amount = days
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
