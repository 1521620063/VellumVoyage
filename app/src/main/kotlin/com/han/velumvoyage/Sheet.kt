package com.han.velumvoyage

import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.Context
import android.view.View
import android.widget.*
import java.time.LocalDate
import kotlin.math.roundToInt

class Sheet(c: Context) {
    private val prefs = c.getSharedPreferences("sheet", Context.MODE_PRIVATE)
    var ink = prefs.getInt("ink", 0)
    var shadow = prefs.getBoolean("shadow", true)
    fun save() = prefs.edit().clear().putInt("ink", ink).putBoolean("shadow", shadow).apply()
    private val text get() = if (ink == 2) 0xFF192E2B.toInt() else 0xFFFFFAEE.toInt()
    private fun size(c: Context, id: Int): Pair<Int, Int> {
        if (id == 0) return 260 to 150
        val options = AppWidgetManager.getInstance(c).getAppWidgetOptions(id)
        val wide = c.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val w = options.getInt(if (wide) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
        val h = options.getInt(if (wide) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
        return (if (w > 0) w else 180) to (if (h > 0) h else 140)
    }

    fun idle(c: Context, id: Int): RemoteViews {
        val (w, _) = size(c, id)
        val verse = verseAt(System.currentTimeMillis())
        return RemoteViews(c.packageName, if (shadow) R.layout.widget_root_shadow else R.layout.widget_root).apply {
            setTextColor(R.id.widget_empty, text)
            setTextViewText(R.id.widget_empty, if (w < 218 * c.resources.configuration.fontScale) verse.replace("，", "\n") else verse)
        }
    }

    fun punch(c: Context, id: Int, name: String): RemoteViews {
        val (_, h) = size(c, id)
        val line = 32 * c.resources.configuration.fontScale
        val compact = h < 82 + line
        val layout = if (compact) R.layout.widget_punch_wide else R.layout.widget_punch
        return RemoteViews(c.packageName, layout).apply {
            setTextViewText(R.id.w_name, name)
            setTextColor(R.id.w_name, text)
            setInt(R.id.w_name, "setMaxLines", if (h >= 82 + line * 2) 2 else 1)
            setContentDescription(R.id.check_sheet, "打卡：$name")
        }
    }
}
fun Activity.showSheet() {
    val sheet = Sheet(this)
    val pad = (16 * resources.displayMetrics.density).roundToInt()
    val panel = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(pad, pad, pad, pad)
    }
    val preview = FrameLayout(this).apply {
        setBackgroundResource(R.drawable.bg_widget_scene)
    }
    panel.addView(preview, -1, pad * 10)
    val examples = listOf(Item(name = "喂鱼", firstDue = LocalDate.now().toEpochDay().toInt(), hour = 0))
    val showTask = CheckBox(this).apply { text = "预览到期待办" }
    panel.addView(showTask)
    fun draw() {
        preview.removeAllViews()
        val items = if (showTask.isChecked) examples else emptyList()
        val views = Widgets.render(this, 0, sheet, items)
        preview.addView(views.apply(this, preview))
    }
    showTask.setOnCheckedChangeListener { _, _ -> draw() }
    fun choices(labels: List<String>, selected: Int, change: (Int) -> Unit) {
        val group = RadioGroup(this).apply { orientation = LinearLayout.HORIZONTAL }
        labels.forEachIndexed { i, name ->
            group.addView(RadioButton(this).apply {
                id = View.generateViewId()
                text = name
                textSize = 13f
                isChecked = i == selected
                setOnClickListener { change(i); draw() }
            }, RadioGroup.LayoutParams(0, -2, 1f))
        }
        panel.addView(group)
    }
    choices(listOf("月白", "墨青"), if (sheet.ink == 2) 1 else 0) { sheet.ink = it + 1 }
    fun toggle(name: String, checked: Boolean, change: (Boolean) -> Unit) {
        panel.addView(CheckBox(this).apply {
            text = name
            isChecked = checked
            setOnCheckedChangeListener { _, value -> change(value); draw() }
        })
    }
    toggle("文字阴影", sheet.shadow) { sheet.shadow = it }
    draw()
    AlertDialog.Builder(this).setTitle("无相 · 笺面设置")
        .setView(ScrollView(this).apply { addView(panel) })
        .setPositiveButton("应用") { _, _ -> sheet.save(); Widgets.refresh(this) }
        .setNegativeButton("取消", null)
        .setNeutralButton("恢复默认") { _, _ ->
            getSharedPreferences("sheet", Context.MODE_PRIVATE).edit().clear().apply()
            Widgets.refresh(this)
        }.show()
}
