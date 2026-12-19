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
import android.view.*
import android.widget.*
import android.graphics.drawable.GradientDrawable
import android.graphics.Typeface
import android.app.Dialog
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.time.LocalDate

class MainActivity : Activity() {

    private lateinit var listBox: LinearLayout
    private var page = 0
    private var day = LocalDate.now()
    private lateinit var nav: LinearLayout
    private lateinit var addTask: TextView
    private val dark get() = resources.configuration.uiMode and 48 == 32
    private val paper get() = if (dark) 0xff14201e.toInt() else 0xfffafaf8.toInt()
    private val ink get() = if (dark) 0xfff4f6ef.toInt() else 0xff192923.toInt()
    private val jade get() = if (dark) 0xff98d8bc.toInt() else 0xff246349.toInt()
    private val mute get() = if (dark) 0xffb5c4be.toInt() else 0xff63716b.toInt()
    private fun shape(color: Int, radius: Int = 0) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
    }
    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun strip() = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
    private fun label(value: String, size: Int = 16, color: Int = ink) = TextView(this).apply {
        text = value; textSize = size.toFloat(); setTextColor(color)
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(5), 0, dp(5))
    }
    private fun LinearLayout.flex(v: View) = addView(v, LinearLayout.LayoutParams(0, -2, 1f))
    private fun section(title: String) {
        listBox.addView(label(title, 18, jade).apply {
            setPadding(0, dp(22), 0, dp(8)); typeface = Typeface.DEFAULT_BOLD
        })
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.AppTheme)
        super.onCreate(savedInstanceState)
        page = savedInstanceState?.getInt("page") ?: 0
        day = savedInstanceState?.getString("day")?.let { LocalDate.parse(it) } ?: LocalDate.now()
        val root = column().apply { fitsSystemWindows = true; setBackgroundColor(paper) }
        val body = FrameLayout(this)
        listBox = column().apply { setPadding(dp(22),dp(20),dp(22),dp(90)) }
        body.addView(ScrollView(this).apply { addView(listBox) })
        addTask = label("＋", 29, paper).apply {
            gravity = Gravity.CENTER; background = shape(jade, 30); elevation = dp(4).toFloat()
            contentDescription = "新建待办"; setOnClickListener { showEdit(null) }
        }
        body.addView(addTask, FrameLayout.LayoutParams(dp(56),dp(56),Gravity.END or Gravity.BOTTOM).apply {
            marginEnd = dp(22); bottomMargin = dp(14)
        })
        root.addView(body, LinearLayout.LayoutParams(-1,0,1f))
        root.addView(View(this).apply { setBackgroundColor(0x24888888) }, -1, 1)
        nav = strip()
        root.addView(nav)
        setContentView(root)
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
        for (n in listOf(4,0,1,3,2,5)) {
            if (n == 4) section("外观与提醒")
            if (n == 3) section("数据与版本")
            val row = strip().apply { minimumHeight = dp(60) }
            row.flex(label(options[n].substringBefore("：").substringBefore(" · "),17))
            val detail = when(n) {
                4 -> "无相"
                5 -> releases.version
                else -> options[n].substringAfter("：", "")
            }
            row.addView(label("$detail  ›",14,mute))
            listBox.addView(row)
            listBox.addView(View(this).apply { setBackgroundColor(0x24888888) },-1,1)
            row.setOnClickListener {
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
            }
        }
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

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("page",page); outState.putString("day",day.toString())
        super.onSaveInstanceState(outState)
    }

    private fun render() {
        val today = LocalDate.now()
        listBox.removeAllViews(); nav.removeAllViews()
        addTask.visibility = if (page == 0) View.VISIBLE else View.GONE
        val navIcons = intArrayOf(R.drawable.ic_nav_todo, R.drawable.ic_nav_trail, R.drawable.ic_nav_settings)
        listOf("待办","足迹","设置").forEachIndexed { index, title ->
            val active = index == page
            val color = if (active) jade else mute
            val item = column().apply {
                gravity = Gravity.CENTER; minimumHeight = dp(66); isSelected = active
                contentDescription = title
                setOnClickListener {
                    page = index; day = LocalDate.now(); render()
                    (listBox.parent as ScrollView).scrollTo(0,0)
                }
            }
            // 选中页的图标托一枚淡青墨晕，未选中留白
            val wash = (color and 0x00FFFFFF) or (if (dark) 0x26000000 else 0x1F000000)
            item.addView(ImageView(this).apply {
                setImageResource(navIcons[index])
                setColorFilter(color)
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                if (active) background = shape(wash, 15)
            }, LinearLayout.LayoutParams(dp(52), dp(30)).apply { bottomMargin = dp(2) })
            item.addView(TextView(this).apply {
                text = title; textSize = 12.5f; setTextColor(color)
                gravity = Gravity.CENTER_HORIZONTAL; letterSpacing = 0.12f
                typeface = if (active) Typeface.create("sans-serif-medium", Typeface.NORMAL) else Typeface.DEFAULT
            })
            nav.flex(item)
        }
        val header = FrameLayout(this)
        if (page == 0) header.addView(ImageView(this).apply {
            setImageResource(R.drawable.river); if (dark) setColorFilter(jade)
        }, FrameLayout.LayoutParams(dp(185),dp(104),Gravity.END))
        header.addView(column().apply {
            addView(label(listOf("今日","足迹","设置")[page],34).apply { typeface = Typeface.SERIF })
            if (page == 0) addView(label("${today.monthValue}月${today.dayOfMonth}日  周${"一二三四五六日"[today.dayOfWeek.value-1]}",14,mute))
        })
        listBox.addView(header)
        if (page == 2) return tools()
        val items = ItemStore.loadSorted(this)
        if (page == 1) {
            val week = day.minusDays(day.dayOfWeek.value-1L)
            val bar = strip()
            fun arrow(step: Long) = label(if(step < 0) "‹" else "›",26,jade).apply {
                gravity = Gravity.CENTER; minimumWidth = dp(48)
                contentDescription = if(step < 0) "上一周" else "下一周"
                setOnClickListener { day = day.plusWeeks(step); render() }
            }
            bar.addView(arrow(-1)); bar.flex(label("${day.year}年${day.monthValue}月",17).apply { gravity = Gravity.CENTER }); bar.addView(arrow(1))
            listBox.addView(bar)
            val dates = strip()
            repeat(7) { i ->
                val d = week.plusDays(i.toLong())
                dates.flex(label("${"一二三四五六日"[i]}\n${d.dayOfMonth}",14,if (d == day) paper else ink).apply {
                    gravity = Gravity.CENTER; minimumHeight = dp(58)
                    if(d == day) background = shape(jade,18)
                    setOnClickListener { day = d; render() }
                })
            }
            listBox.addView(dates)
            section(if(day == today) "今天" else "${day.monthValue}月${day.dayOfMonth}日")
            val events = items.flatMap { item -> item.history.mapIndexedNotNull { i, date ->
                if(date.toLong() != day.toEpochDay()) null else item to item.stamps.getOrNull(item.stamps.size-item.history.size+i)
            } }.sortedByDescending { it.second }
            if(events.isEmpty()) listBox.addView(label("这一天还没有打卡记录",15,mute))
            for ((item,stamp) in events) {
                val row = strip().apply { minimumHeight = dp(62) }
                row.addView(label("✓   ",18,jade)); row.flex(label(item.name,17))
                row.addView(label(stamp?.let { item.clock(it,"HH:mm:ss") } ?: "已完成",14,mute))
                row.setOnClickListener { showRowMenu(item) }; listBox.addView(row)
            }
            return
        }
        val (due,later) = items.partition { it.due }
        if(due.isEmpty() && later.none { it.daysLeft == 0 }) {
            listBox.addView(ImageView(this).apply {
                setImageResource(R.drawable.river); if(dark) setColorFilter(jade)
            },-1,dp(155))
            listBox.addView(label(if(items.isEmpty()) "一笺留白，静待落笔。" else "今日事毕，且听风吟。",18,jade).apply {
                typeface = Typeface.SERIF; gravity = Gravity.CENTER
            })
        }
        for ((title,group) in listOf("待打卡" to due,"稍后" to later)) {
            if(group.isEmpty()) continue
            section(title)
            for(item in group) {
                val row = strip().apply { minimumHeight = dp(78) }
                row.addView(label("◯",23,if(item in due) jade else mute).apply {
                    contentDescription = "打卡：${item.name}"
                    setOnClickListener {
                        val ok = ItemStore.markDone(this@MainActivity,item.id,item.nextDueMillis)
                        toast(if(ok) "已打卡：${item.name}" else "已经打卡或事项已更新")
                        render()
                    }
                },dp(48),dp(56))
                row.flex(column().apply {
                    addView(label(item.name,18)); addView(label(item.metaText,13,mute))
                })
                row.addView(label(item.statusText,13,if(item in due) (if(dark) 0xffffa496.toInt() else 0xffa43b30.toInt()) else mute).apply { maxWidth = dp(90) })
                row.setOnClickListener { showEdit(item) }
                row.setOnLongClickListener { showRowMenu(item); true }
                listBox.addView(row)
            }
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
        val dlg = Dialog(this, android.R.style.Theme_Material_Light_NoActionBar)
        val screen = column().apply { fitsSystemWindows = true; setBackgroundColor(paper) }
        val actions = strip().apply { setPadding(pad,dp(10),pad,dp(10)) }
        val save = label("保存",17,jade).apply { minimumHeight = dp(48) }
        actions.addView(label("取消",16,mute).apply { minimumHeight = dp(48); setOnClickListener { dlg.dismiss() } })
        actions.flex(label(if(editing == null) "新建待办" else "编辑待办",19).apply { gravity = Gravity.CENTER; typeface = Typeface.SERIF })
        actions.addView(save)
        screen.addView(actions)
        screen.addView(ScrollView(this).apply { addView(box) })
        dlg.setContentView(screen)
        nameIn.apply {
            textSize = 25f; typeface = Typeface.SERIF; hint = "写下一件事"; setSingleLine()
            setTextColor(ink); setHintTextColor(mute); backgroundTintList = android.content.res.ColorStateList.valueOf(jade)
        }
        box.addView(nameIn,-1,dp(84))
        var unit = editing?.unit ?: 0
        var first: LocalDate? = null
        val firstButton = label("首次日期　　按周期推算  ›").apply {
            minimumHeight = dp(64)
            setOnClickListener {
                val date = first ?: LocalDate.now().plusDays(daysIn.text.toString().toLongOrNull()?.coerceIn(1L,365L) ?: 7L)
                android.app.DatePickerDialog(this@MainActivity,{ _,y,m,d ->
                    first = LocalDate.of(y,m+1,d); text = "首次日期　　$first  ›"
                }, date.year,date.monthValue-1,date.dayOfMonth).apply {
                    datePicker.minDate = System.currentTimeMillis(); show()
                }
            }
        }
        if(editing == null) box.addView(firstButton)
        fun timeLabel() = "提醒时间　　%02d:%02d  ›".format(hour,minute)
        val timeIn = label(timeLabel()).apply applyTime@ {
            minimumHeight = dp(64)
            setOnClickListener {
                val picker = Dialog(this@MainActivity,if(dark) android.R.style.Theme_Material_Dialog_NoActionBar else android.R.style.Theme_Material_Light_Dialog_NoActionBar)
                fun wheel(limit: Int, initial: Int) = NumberPicker(picker.context).apply {
                    minValue = 0; maxValue = limit; value = initial
                    setFormatter { "%02d".format(it) }; descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                }
                val hours = wheel(23,hour); val minutes = wheel(59,minute)
                val panel = column().apply { background = shape(paper,24); setPadding(pad,pad,pad,pad) }
                val bar = strip(); bar.flex(label("选择时间",19))
                bar.addView(label("完成",17,jade).apply {
                    minimumHeight = dp(48)
                    setOnClickListener {
                        hour = hours.value; minute = minutes.value
                        this@applyTime.text = timeLabel(); picker.dismiss()
                    }
                })
                panel.addView(bar)
                panel.addView(strip().apply { flex(hours); addView(label(":",24)); flex(minutes) })
                picker.setContentView(panel)
                picker.window?.apply { setGravity(Gravity.BOTTOM); setBackgroundDrawableResource(android.R.color.transparent) }
                picker.show(); picker.window?.setLayout(-1,-2)
            }
        }
        box.addView(timeIn)
        val counter = strip().apply { minimumHeight = dp(76) }
        counter.flex(label("重复周期"))
        fun step(delta: Int) = label(if(delta < 0) "−" else "＋",23,jade).apply {
            gravity = Gravity.CENTER; minimumWidth = dp(48); minimumHeight = dp(48)
            setOnClickListener {
                val current = daysIn.text.toString().toLongOrNull() ?: 1L
                val limit = if(unit == 0) 365L else 999999L
                daysIn.setText((current.coerceIn(0,limit)+delta).coerceIn(1,limit).toString())
            }
        }
        daysIn.apply { gravity = Gravity.CENTER; setTextColor(ink); background = null; setSingleLine() }
        counter.addView(step(-1)); counter.addView(daysIn,dp(82),dp(52)); counter.addView(step(1))
        box.addView(counter)
        val tabs = strip().apply { background = shape(0x182d9270,24) }
        box.addView(tabs)
        val tip = label("",14,mute).apply { setPadding(0,pad,0,pad) }
        box.addView(tip)
        fun select(pos: Int) {
            unit = pos
            timeIn.visibility = if(pos == 0) View.VISIBLE else View.GONE
            firstButton.visibility = timeIn.visibility
            tip.text = if(pos == 0) "按打卡日期顺延，在指定时刻提醒。" else "从创建或上次打卡时刻起算。系统省电时提醒可能延迟。"
            for(i in 0..3) (tabs.getChildAt(i) as TextView).apply {
                isSelected = i == pos; background = if(isSelected) shape(jade,24) else null
                setTextColor(if(isSelected) paper else ink)
            }
        }
        listOf("天","时","分","秒").forEachIndexed { i,title ->
            tabs.flex(label(title).apply { gravity = Gravity.CENTER; minimumHeight = dp(48); setOnClickListener { select(i) } })
        }
        select(unit)
        dlg.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        dlg.show()
        save.setOnClickListener {
                val name = nameIn.text.toString().trim()
                if (name.isBlank() || name.length > 80 || name.any { it.isISOControl() }) {
                    nameIn.error = "请输入 1 至 80 个字符的单行名称"
                    nameIn.requestFocus()
                    return@setOnClickListener
                }
                val days = daysIn.text.toString().trim().toIntOrNull() ?: 0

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
