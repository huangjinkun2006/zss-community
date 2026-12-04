package com.kos.zss.lite.store;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;
import java.io.ByteArrayOutputStream;
import java.io.File;

/** 全局设置 / Token / 本地资料 / 当前用户 — 移植自原版 Stores.kt */
public final class Stores {
    private Stores() {}

    public static class Settings {
        private static final String PREF = "zss_settings";
        public static final String DEFAULT_HOST = "8.148.81.243";
        private static SharedPreferences sp;

        public static void init(Context ctx) { sp = ctx.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE); }
        public static String host() {
            String h = sp.getString("host", "");
            return (h == null || h.trim().isEmpty()) ? DEFAULT_HOST : h;
        }
        public static void host(String v) { sp.edit().putString("host", v).apply(); }
        public static String baseURL() {
            String h = host().trim();
            if (h.startsWith("http://")) h = h.substring(7);
            if (h.startsWith("https://")) h = h.substring(8);
            return "http://" + h;
        }
        public static int appearance() { return sp.getInt("appearance", 0); }
        public static void appearance(int v) { sp.edit().putInt("appearance", v).apply(); }
        public static long refreshInterval() { return sp.getLong("refresh_interval", 5L); }
        public static void refreshInterval(long v) { sp.edit().putLong("refresh_interval", v).apply(); }
    }

    public static class TokenStore {
        private static final String PREF = "zss_auth";
        private static SharedPreferences sp;
        private static File file;
        public static void init(Context ctx) {
            Context c = ctx.getApplicationContext();
            sp = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
            file = new File(c.getFilesDir(), "zss_token.txt");
        }
        public static void save(String token) {
            sp.edit().putString("token", token).apply();
            try { writeFile(file, token); } catch (Exception ignored) {}
        }
        public static String load() {
            String s = sp.getString("token", "");
            if (s != null && !s.isEmpty()) return s;
            try { return (file != null && file.exists()) ? new String(readBytes(file)).trim() : ""; }
            catch (Exception e) { return ""; }
        }
        public static void clear() {
            sp.edit().remove("token").apply();
            try { if (file != null && file.exists()) file.delete(); } catch (Exception ignored) {}
        }
        public static boolean isLoggedIn() { return !load().isEmpty(); }
    }

    public static class LocalProfile {
        private static final String PREF = "zss_local_profile";
        private static SharedPreferences sp;
        private static File dir;
        private static String currentUID = "";
        private static String remoteAvatarB64 = "", remoteNick = "";

        public static void init(Context ctx) {
            Context c = ctx.getApplicationContext();
            sp = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
            dir = new File(c.getFilesDir(), "zss_media");
            if (!dir.exists()) dir.mkdirs();
        }
        public static void bind(String uid) {
            currentUID = uid == null ? "" : uid;
            remoteAvatarB64 = ""; remoteNick = "";
            File legacy = new File(dir, "avatar.jpg");
            File target = avatarFile(uid);
            if (legacy.exists() && !target.exists()) {
                try { copyFile(legacy, target); legacy.delete(); } catch (Exception ignored) {}
            }
        }
        public static String currentUid() { return currentUID; }
        private static File avatarFile(String uid) { return new File(dir, (uid == null || uid.isEmpty()) ? "avatar.jpg" : "avatar_" + uid + ".jpg"); }
        private static String nickKey() { return "nick_" + currentUID; }

        public static String nickname() { String s = sp.getString(nickKey(), ""); return s == null ? "" : s; }
        public static void nickname(String v) { sp.edit().putString(nickKey(), v).apply(); }
        public static String remoteAvatar() { return remoteAvatarB64; }
        public static void remoteAvatar(String v) { remoteAvatarB64 = v == null ? "" : v; }
        public static String remoteNick() { return remoteNick; }
        public static void remoteNick(String v) { remoteNick = v == null ? "" : v; }
        public static void setRemote(String uid, String nick, String avatarB64) {
            if (uid != null && !uid.isEmpty() && !uid.equals(currentUID) && !currentUID.isEmpty()) return;
            remoteNick = nick == null ? "" : nick;
            remoteAvatarB64 = avatarB64 == null ? "" : avatarB64;
        }
        public static Bitmap loadLocalAvatar() {
            try { File f = avatarFile(currentUID); return f.exists() ? BitmapFactory.decodeFile(f.getPath()) : null; }
            catch (Exception e) { return null; }
        }
        public static void saveLocalAvatar(Bitmap bmp) {
            try {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                bmp.compress(Bitmap.CompressFormat.JPEG, 80, out);
                writeFile(avatarFile(currentUID), out.toByteArray());
            } catch (Exception ignored) {}
        }
        public static void removeLocalAvatar() {
            try { avatarFile(currentUID).delete(); } catch (Exception ignored) {}
            remoteAvatarB64 = "";
        }
        public static String effectiveAvatarBase64() { return !remoteAvatarB64.isEmpty() ? remoteAvatarB64 : localAvatarB64(); }
        public static String effectiveNick() { return !remoteNick.isEmpty() ? remoteNick : nickname(); }
        public static String localAvatarB64() {
            Bitmap bmp = loadLocalAvatar();
            if (bmp == null) return "";
            try {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                bmp.compress(Bitmap.CompressFormat.JPEG, 70, out);
                return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
            } catch (Exception e) { return ""; }
        }
        public static Bitmap bitmapFromB64(String b64) {
            try {
                if (b64 == null || b64.trim().isEmpty()) return null;
                byte[] bytes = Base64.decode(b64, Base64.DEFAULT);
                return BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            } catch (Exception e) { return null; }
        }
    }


    /** 社区/聊天身份：统一使用游戏 uid（不再生成独立 ios_ 身份，避免出现"iOS用户"这类孤立账号） */
    public static class SocialIdentity {
        public static String uid(android.content.Context ctx) { return CurrentUser.uid(); }
    }

    public static class CurrentUser {
        private static volatile String uid = "";
        public static String uid() { return uid; }
        public static void setUid(String v) { uid = (v == null ? "" : v); }
        public static void fromToken(String token) {
            try {
                if (token == null || token.isEmpty()) { uid = ""; return; }
                String[] seg = token.split("\\.");
                if (seg.length >= 2) {
                    // 游戏服 token 是三段式 uid.ts.sign，第一段就是 uid（纯数字）
                    String first = seg[0].trim();
                    if (!first.isEmpty() && first.matches("\\d+")) { uid = first; return; }
                    // 否则按 JWT 解析 payload
                    String payload = new String(Base64.decode(seg[1], Base64.URL_SAFE | Base64.NO_PADDING), "UTF-8");
                    org.json.JSONObject o = new org.json.JSONObject(payload);
                    Object v = o.has("uid") ? o.opt("uid") : (o.has("sub") ? o.opt("sub") : o.opt("id"));
                    if (v instanceof Number) uid = String.valueOf(((Number) v).longValue());
                    else if (v instanceof String) uid = (String) v;
                    else uid = "";
                } else uid = "";
            } catch (Exception e) { uid = ""; }
        }
    }

    // ---- io helpers ----
    private static void writeFile(File f, String s) throws Exception { writeFile(f, s.getBytes("UTF-8")); }
    private static void writeFile(File f, byte[] data) throws Exception {
        java.io.FileOutputStream out = new java.io.FileOutputStream(f);
        try { out.write(data); } finally { out.close(); }
    }
    private static byte[] readBytes(File f) throws Exception {
        java.io.FileInputStream in = new java.io.FileInputStream(f);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        try {
            byte[] buf = new byte[4096]; int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toByteArray();
        } finally { in.close(); }
    }
    private static void copyFile(File from, File to) throws Exception { writeFile(to, readBytes(from)); }
}
