package com.han.velumvoyage

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject

private const val repo = "1521620063/VellumVoyage"
private const val releases = "https://github.com/$repo/releases"

fun newer(tag: String, current: String): Boolean {
    fun parts(v: String): List<Int> {
        require(Regex("[vV]?[0-9]{1,8}\\.[0-9]{1,8}\\.[0-9]{1,8}").matches(v))
        return v.trimStart('v','V').split('.').map { it.toInt() }
    }
    val a = parts(tag)
    val b = parts(current)
    for (i in a.indices) if (a[i] != b[i]) return a[i] > b[i]
    return false
}

class Releases(private val activity: MainActivity) {
    val version = requireNotNull(activity.packageManager.getPackageInfo(activity.packageName, 0).versionName)
    private var busy = false
    private var report = false
    private var dialog: AlertDialog? = null
    private data class Release(val tag: String, val url: String, val notes: String = "")

    private fun request(url: String, read: (HttpURLConnection) -> Release): Release {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 3500
        connection.readTimeout = 3500
        connection.setRequestProperty("User-Agent", "VellumVoyage/$version")
        return try { read(connection) } finally { connection.disconnect() }
    }

    private fun latest(): Release = try {
        request("https://api.github.com/repos/$repo/releases/latest") { conn ->
            require(conn.responseCode == 200)
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            require(!json.getBoolean("draft") && !json.getBoolean("prerelease"))
            val tag = json.getString("tag_name")
            val assets = json.getJSONArray("assets")
            val apk = "$releases/download/$tag/VellumVoyage.apk"
            val ready = (0 until assets.length()).any { assets.getJSONObject(it).optString("browser_download_url") == apk }
            Release(tag, if (ready) apk else "$releases/tag/$tag", json.optString("body").take(500))
        }
    } catch (_: Exception) {
        request("$releases/latest") { conn ->
            require(conn.responseCode in 301..308)
            val location = conn.getHeaderField("Location")
            require(location.startsWith("$releases/tag/"))
            Release(location.removePrefix("$releases/tag/"), location)
        }
    }

    private fun message(text: String) = Toast.makeText(activity, text, Toast.LENGTH_SHORT).show()
    fun check(manual: Boolean) {
        if (dialog?.isShowing == true) return
        if (manual) { report = true; message("正在检查更新…") }
        if (busy) return
        busy = true
        Thread {
            val result = runCatching { latest().takeIf { newer(it.tag, version) } }
            activity.runOnUiThread {
                busy = false
                val feedback = report
                report = false
                if (activity.isFinishing || activity.isDestroyed || !activity.started) return@runOnUiThread
                val release = result.getOrNull()
                if (result.isFailure) message("暂时无法检查更新，清单和提醒仍可使用")
                else if (release == null) {
                    if (feedback) message("已是最新版本 $version")
                } else {
                    dialog = AlertDialog.Builder(activity).setTitle("云笺渡 · 发现新版本 ${release.tag}")
                        .setMessage("当前版本 $version\n${release.notes}\n是否前往 GitHub 下载更新？")
                        .setNegativeButton("暂不更新", null)
                        .setPositiveButton("前往更新") { _, _ ->
                            try { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.url))) }
                            catch (_: Exception) { message("未能打开下载页面，请检查浏览器") }
                        }.show()
                }
            }
        }.start()
    }
}
