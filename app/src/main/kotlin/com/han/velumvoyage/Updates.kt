package com.han.velumvoyage

import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.*
import java.net.URL
import java.security.MessageDigest

class Updates(private val a: MainActivity) {
    private val dm = a.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    private val prefs = a.getSharedPreferences("updates", 0)
    private val current get() = prefs.getLong("id", -1)
    private val tag get() = prefs.getString("tag", "").orEmpty()
    private val version = a.packageManager.getPackageInfo(a.packageName, 0).versionName!!
    private var watching = -1L
    private var hidden = false
    private var window: AlertDialog? = null
    private var bar: ProgressBar? = null
    private var label: TextView? = null
    private fun url(t: String) = "https://github.com/1521620063/VellumVoyage/releases/download/$t/VellumVoyage.apk"

    private fun clear() {
        val id = current
        prefs.edit().clear().apply()
        if (id >= 0) Thread { runCatching { dm.remove(id) } }.start()
    }

    fun start(t: String) {
        if (current >= 0 || !newer(t, version)) return
        try {
            val req = DownloadManager.Request(Uri.parse(url(t))).setTitle("云笺渡 $t")
                .setMimeType("application/octet-stream")
                .setDestinationInExternalFilesDir(a, null, "update-${System.nanoTime()}.apk")
            val id = dm.enqueue(req)
            prefs.edit().putLong("id", id).putString("tag", t).apply()
            resume(true)
        } catch (_: Exception) { toast("无法启动下载，请检查系统下载服务和可用空间") }
    }

    private fun toast(s: String) = Toast.makeText(a, s, Toast.LENGTH_LONG).show()
    private fun progress() {
        hidden = false
        if (window?.isShowing == true) return
        val pad = (22 * a.resources.displayMetrics.density).toInt()
        val panel = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        bar = ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            progressTintList = android.content.res.ColorStateList.valueOf(0xff327567.toInt())
            panel.addView(this)
        }
        label = TextView(a).apply { text = "正在连接…"; panel.addView(this) }
        window = AlertDialog.Builder(a).setTitle("下载云笺渡 $tag").setView(panel)
            .setNegativeButton("取消下载") { _, _ -> clear() }
            .setPositiveButton("后台下载") { _, _ -> hidden = true }
            .setOnCancelListener { hidden = true }.show()
    }

    fun resume(manual: Boolean): Boolean {
        val id = current
        if (id < 0) return false
        val t = tag
        if (!newer(t, version)) { clear(); return false }
        if (manual) progress()
        if (watching == id || window?.isShowing == true && !manual) return true
        watching = id
        Thread {
            val start = android.os.SystemClock.elapsedRealtime()
            var initial = -1L
            val result = runCatching {
                while (true) {
                    if (a.isDestroyed || current != id) return@Thread
                    dm.query(DownloadManager.Query().setFilterById(id)).use { cursor ->
                        check(cursor.moveToFirst())
                        fun value(key: String) = cursor.getLong(cursor.getColumnIndexOrThrow(key))
                        val state = value(DownloadManager.COLUMN_STATUS).toInt()
                        check(state != DownloadManager.STATUS_FAILED)
                        val bytes = value(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                        val total = value(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                        if (initial < 0) initial = bytes
                        val speed = (bytes - initial).coerceAtLeast(0) * 1000 / (android.os.SystemClock.elapsedRealtime() - start + 1) / 1024
                        val percent = if (total > 0) (100 * bytes / total).toInt() else -1
                        val message = when (state) {
                            DownloadManager.STATUS_SUCCESSFUL -> "正在校验安装包…"
                            DownloadManager.STATUS_PAUSED -> "下载暂停，等待网络恢复"
                            else -> (if (total > 0) "$percent%   ${bytes/1024} / ${total/1024} KB" else "${bytes/1024} KB") + "   $speed KB/s"
                        }
                        a.runOnUiThread {
                            if (a.started && current == id && !hidden) {
                                bar?.isIndeterminate = percent < 0
                                bar?.progress = percent
                                label?.text = message
                            }
                        }
                        if (state == DownloadManager.STATUS_SUCCESSFUL) cursor.getString(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI)) else null
                    }?.let { local ->
                        verify(t, requireNotNull(Uri.parse(local).path))
                        return@runCatching requireNotNull(dm.getUriForDownloadedFile(id))
                    }
                    Thread.sleep(450)
                }
                error("missing download")
            }
            a.runOnUiThread {
                if (watching == id) watching = -1L
                if (current != id || a.isDestroyed) return@runOnUiThread
                window?.dismiss()
                if (!a.started || a.isFinishing) return@runOnUiThread
                val uri = result.getOrNull()
                if (uri == null) {
                    clear()
                    window = AlertDialog.Builder(a).setTitle("下载或校验失败")
                        .setMessage("未安装任何更新。请检查网络和存储空间后重试。")
                        .setPositiveButton("重试") { _, _ -> start(t) }.setNegativeButton("关闭", null).show()
                } else {
                    window = AlertDialog.Builder(a).setTitle("云笺渡 $t 已就绪").setMessage("安装包校验通过")
                        .setNegativeButton("稍后安装", null).setPositiveButton("立即安装") { _, _ -> install(uri) }.show()
                }
            }
        }.start()
        return true
    }

    private fun verify(t: String, path: String) {
        val conn = URL(url(t) + ".sha256").openConnection().apply { connectTimeout = 7000; readTimeout = 7000 }
        val expected = conn.getInputStream().bufferedReader().use { it.readLine().take(64) }
        val digest = MessageDigest.getInstance("SHA-256")
        java.io.File(path).inputStream().use { input ->
            val buf = ByteArray(32768)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        check(digest.digest().joinToString("") { "%02x".format(it) }.equals(expected, true))
        val pm = a.packageManager
        val installed = pm.getPackageInfo(a.packageName, PackageManager.GET_SIGNATURES)
        val next = requireNotNull(pm.getPackageArchiveInfo(path, PackageManager.GET_SIGNATURES))
        check(next.packageName == installed.packageName && next.versionCode > installed.versionCode)
        check(next.versionName == t.trimStart('v','V'))
        check(!installed.signatures.isNullOrEmpty() && installed.signatures.contentEquals(next.signatures))
    }

    private fun install(uri: Uri) {
        try {
            if (!a.packageManager.canRequestPackageInstalls()) {
                toast("请允许云笺渡安装应用，返回后再确认安装")
                a.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${a.packageName}")))
            } else {
                a.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            }
        } catch (_: Exception) { toast("无法打开系统安装界面，请检查安装权限") }
    }
}
