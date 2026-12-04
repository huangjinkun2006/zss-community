package com.kos.zss.lite.api;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

/** 应用内更新：从服务端 /api/version 检查版本，提示并下载安装 */
public final class UpdateChecker {
    private UpdateChecker() {}

    /** 当前 App 版本（与服务端 version 字段对比） */
    public static final String CURRENT_VERSION = "1.6";

    public interface Callback {
        void onResult(String version, String url, String page, String notes);
    }

    /** 后台检查，结果回到主线程 */
    public static void check(final Callback cb) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    HttpURLConnection c = (HttpURLConnection) new URL("https://mctop.top/zss/api/version").openConnection();
                    c.setConnectTimeout(8000); c.setReadTimeout(8000);
                    BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
                    StringBuilder sb = new StringBuilder(); String line;
                    while ((line = br.readLine()) != null) sb.append(line);
                    br.close(); c.disconnect();
                    JSONObject root = new JSONObject(sb.toString());
                    JSONObject data = root.optJSONObject("data");
                    final JSONObject info = data == null ? null : data.optJSONObject("android_lite");
                    if (info == null) return;
                    final String ver = info.optString("version", "");
                    if (ver.isEmpty() || !needsUpdate(CURRENT_VERSION, ver)) return;
                    final String url = info.optString("url", "");
                    final String page = info.optString("page", "");
                    final String notes = info.optString("notes", "");
                    new Handler(Looper.getMainLooper()).post(new Runnable() {
                        public void run() { if (cb != null) cb.onResult(ver, url, page, notes); }
                    });
                } catch (Exception ignored) {}
            }
        }).start();
    }

    /** 版本号比较：1.1 < 1.2；忽略 -lite 等后缀 */
    private static boolean needsUpdate(String cur, String latest) {
        try {
            String c = cur.replaceAll("[^0-9.].*$", "");
            String[] a = c.split("\\."), b = latest.split("\\.");
            int n = Math.max(a.length, b.length);
            for (int i = 0; i < n; i++) {
                int x = i < a.length ? intOf(a[i]) : 0;
                int y = i < b.length ? intOf(b[i]) : 0;
                if (y > x) return true;
                if (y < x) return false;
            }
            return false;
        } catch (Exception e) { return false; }
    }
    private static int intOf(String s) { try { return Integer.parseInt(s); } catch (Exception e) { return 0; } }

    /** 弹窗 + 下载安装 / 打开浏览器 */
    public static void showDialog(final Activity act, final String ver, final String url, final String page, final String notes) {
        new AlertDialog.Builder(act)
            .setTitle("发现新版本 " + ver)
            .setMessage((notes.isEmpty() ? "" : notes + "\n\n") + "是否现在更新？")
            .setPositiveButton("下载安装", new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface d, int w) {
                    if (!url.isEmpty()) {
                        // 下载到公共下载目录并调起安装
                        android.app.DownloadManager dm = (android.app.DownloadManager) act.getSystemService(Context.DOWNLOAD_SERVICE);
                        if (dm != null) {
                            android.app.DownloadManager.Request req = new android.app.DownloadManager.Request(Uri.parse(url));
                            req.setTitle("掌上求生精简版 " + ver);
                            req.setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                            req.setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS, "zss-lite-" + ver + ".apk");
                            try { dm.enqueue(req); } catch (Exception e) { openBrowser(act, page); }
                        } else openBrowser(act, page);
                    } else openBrowser(act, page);
                }
            })
            .setNegativeButton("稍后", null)
            .setNeutralButton("详情页", new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface d, int w) { openBrowser(act, page); }
            })
            .show();
    }

    private static void openBrowser(Activity act, String page) {
        if (page.isEmpty()) return;
        try { act.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(page))); } catch (Exception ignored) {}
    }
}
