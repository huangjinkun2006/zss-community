package com.kos.zss.stats.api

import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.app.AlertDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/** 应用内更新：从服务端 /api/version 检查版本 */
object UpdateChecker {
    const val CURRENT_VERSION = "3.6"

    data class VersionInfo(val version: String, val url: String, val page: String, val notes: String)

    suspend fun check(): VersionInfo? = withContext(Dispatchers.IO) {
        try {
            val c = URL("https://mctop.top/zss/api/version").openConnection() as HttpURLConnection
            c.connectTimeout = 8000; c.readTimeout = 8000
            val text = BufferedReader(InputStreamReader(c.inputStream, "UTF-8")).use { it.readText() }
            c.disconnect()
            val info = JSONObject(text).getJSONObject("data").getJSONObject("android")
            val ver = info.optString("version", "")
            if (ver.isEmpty() || !needsUpdate(CURRENT_VERSION, ver)) return@withContext null
            VersionInfo(ver, info.optString("url", ""), info.optString("page", ""), info.optString("notes", ""))
        } catch (e: Exception) { null }
    }

    private fun needsUpdate(cur: String, latest: String): Boolean {
        val a = cur.replace(Regex("[^0-9.].*$"), "").split(".")
        val b = latest.split(".")
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrNull(i)?.toIntOrNull() ?: 0
            val y = b.getOrNull(i)?.toIntOrNull() ?: 0
            if (y > x) return true
            if (y < x) return false
        }
        return false
    }

    fun showDialog(act: Activity, info: VersionInfo) {
        AlertDialog.Builder(act)
            .setTitle("发现新版本 ${info.version}")
            .setMessage((if (info.notes.isNotBlank()) info.notes + "\n\n" else "") + "是否现在更新？")
            .setPositiveButton("下载安装") { _, _ ->
                if (info.url.isNotBlank()) {
                    try {
                        val dm = act.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                        val req = DownloadManager.Request(Uri.parse(info.url))
                        req.setTitle("掌上求生 ${info.version}")
                        req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                        req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "zss-${info.version}.apk")
                        dm.enqueue(req)
                    } catch (e: Exception) { openPage(act, info.page) }
                } else openPage(act, info.page)
            }
            .setNeutralButton("详情页") { _, _ -> openPage(act, info.page) }
            .setNegativeButton("稍后", null)
            .show()
    }

    private fun openPage(act: Activity, page: String) {
        if (page.isBlank()) return
        try { act.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(page))) } catch (_: Exception) {}
    }
}
