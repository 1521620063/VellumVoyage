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
    var theme = prefs.getInt("theme", 0)
    var transparency = prefs.getInt("transparency", 72)
    var ink = prefs.getInt("ink", 0)
    var art = prefs.getBoolean("art", true)
    var title = prefs.getBoolean("title", true)
    var date = prefs.getBoolean("date", true)
    var shadow = prefs.getBoolean("shadow", true)

    fun save() = prefs.edit().putInt("theme", theme).putInt("transparency", transparency)
        .putInt("ink", ink).putBoolean("art", art)
        .putBoolean("title", title).putBoolean("date", date).putBoolean("shadow", shadow)
        .apply()

    private val light get() = ink == 1 || (ink == 0 && theme != 1)
    private val text get() = if (light) 0xFFFFFAEE.toInt() else 0xFF192E2B.toInt()
    private fun visible(show: Boolean) = if (show) View.VISIBLE else View.GONE
    private fun Context.px(dp: Int) = (dp * resources.displayMetrics.density).roundToInt()

    private fun size(c: Context, id: Int): Pair<Int, Int> {
        if (id == 0) return 260 to 150
        val options = AppWidgetManager.getInstance(c).getAppWidgetOptions(id)
        val wide = c.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val w = options.getInt(if (wide) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
        val h = options.getInt(if (wide) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
        return (if (w > 0) w else 180) to (if (h > 0) h else 140)
    }

    fun root(c: Context, id: Int, active: Boolean): RemoteViews {
        val (w, h) = size(c, id)
        val narrow = w < 198 * c.resources.configuration.fontScale
        val side = c.px(if (narrow) 9 else 14)
        val edge = c.px(if (h < 160) 4 else 9)
        val d = LocalDate.now()
        return RemoteViews(c.packageName, if (shadow) R.layout.widget_root_shadow else R.layout.widget_root).apply {
            setViewPadding(R.id.content_sheet, side, edge, side, edge)
            val alpha = if (active) 196 else if (theme == 2) 0 else (100 - transparency) * 255 / 100
            val bitmap = android.graphics.Bitmap.createBitmap(w.coerceIn(100, 640), h.coerceIn(80, 640), android.graphics.Bitmap.Config.ARGB_8888)
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            paint.color = (alpha shl 24) or (if (theme == 1) 0xFFF9EB else 0x142D30)
            if (active) {
                val frost = android.graphics.BitmapFactory.decodeResource(c.resources, R.drawable.frost)
                val shader = android.graphics.BitmapShader(frost, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP)
                shader.setLocalMatrix(android.graphics.Matrix().apply {
                    setScale(bitmap.width.toFloat() / frost.width, bitmap.height.toFloat() / frost.height)
                })
                paint.shader = shader
                paint.isFilterBitmap = true
                paint.colorFilter = android.graphics.PorterDuffColorFilter(if (light) 0xB8113638.toInt() else 0x9AFFF8E8.toInt(), android.graphics.PorterDuff.Mode.SRC_ATOP)
            }
            setViewVisibility(R.id.widget_header, visible(!active))
            android.graphics.Canvas(bitmap).drawRoundRect(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat(), 20f, 20f, paint)
            setImageViewBitmap(R.id.paper, bitmap)
            setViewVisibility(R.id.ferry, visible(!active && art && theme != 2 && w >= 175))
            setInt(R.id.ferry, "setImageAlpha", 105)
            setViewVisibility(R.id.title_sheet, visible(title))
            setViewVisibility(R.id.seal, visible(title && !narrow && theme != 2))
            setTextViewText(R.id.widget_hint, if (date && !narrow) "${d.monthValue}月${d.dayOfMonth}日  ↻" else "↻")
            for (v in listOf(R.id.title_sheet, R.id.widget_hint, R.id.widget_empty)) setTextColor(v, text)
        }
    }

    fun punch(c: Context, id: Int, name: String): RemoteViews {
        val (w, h) = size(c, id)
        val compact = h < 130 * c.resources.configuration.fontScale
        return RemoteViews(c.packageName, R.layout.widget_punch).apply {
            setTextViewText(R.id.w_name, name)
            setTextColor(R.id.w_name, text)
            setInt(R.id.w_name, "setMaxLines", if (compact) 1 else 2)
            setViewPadding(R.id.w_name, 0, 0, 0, c.px(if (compact) 0 else 8))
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
    val label = TextView(this)
    val slider = SeekBar(this).apply {
        max = 100
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, value: Int, user: Boolean) {
                sheet.transparency = value
                label.text = "背景透明度    $value%"
                draw()
            }
            override fun onStartTrackingTouch(bar: SeekBar) {}
            override fun onStopTrackingTouch(bar: SeekBar) {}
        })
    }
    fun sync() {
        slider.isEnabled = sheet.theme != 2
        slider.progress = sheet.transparency
        label.text = "背景透明度    ${sheet.transparency}%"
    }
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
    choices(listOf("暮云", "晴岚", "无相"), sheet.theme) {
        if (sheet.theme != it) {
            sheet.theme = it

            sheet.transparency = listOf(72, 40, 100)[it]
            sync()
        }
    }
    panel.addView(label)
    panel.addView(slider)
    choices(listOf("随主题", "白字", "黑字"), sheet.ink) { sheet.ink = it }
    fun toggle(name: String, checked: Boolean, change: (Boolean) -> Unit) {
        panel.addView(CheckBox(this).apply {
            text = name
            isChecked = checked
            setOnCheckedChangeListener { _, value -> change(value); draw() }
        })
    }
    toggle("远山轻舟", sheet.art) { sheet.art = it }
    toggle("标题与印章", sheet.title) { sheet.title = it }
    toggle("日期", sheet.date) { sheet.date = it }
    toggle("文字阴影", sheet.shadow) { sheet.shadow = it }
    sync()
    draw()
    AlertDialog.Builder(this).setTitle("笺面设置")
        .setView(ScrollView(this).apply { addView(panel) })
        .setPositiveButton("应用") { _, _ -> sheet.save(); Widgets.refresh(this) }
        .setNegativeButton("取消", null)
        .setNeutralButton("恢复默认") { _, _ ->
            getSharedPreferences("sheet", Context.MODE_PRIVATE).edit().clear().apply()
            Widgets.refresh(this)
        }.show()
}
