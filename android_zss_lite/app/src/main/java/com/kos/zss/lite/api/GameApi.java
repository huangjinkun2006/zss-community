package com.kos.zss.lite.api;

import com.kos.zss.lite.store.Stores;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

/** 主服 API — 用系统 HttpURLConnection 实现（无 OkHttp 依赖） */
public final class GameApi {
    private GameApi() {}
    private static String enc(String s) throws java.io.UnsupportedEncodingException { return URLEncoder.encode(s, "UTF-8"); }

    private static class Envelope {
        boolean ok; String code, msg, dataRaw;
    }
    private static Envelope envelope(String raw) {
        Envelope e = new Envelope();
        JSONObject o = J.obj(raw);
        e.ok = o.has("ok") ? J.bool(o, "ok") : true;
        e.code = J.str(o, "code"); e.msg = J.str(o, "msg");
        if (o.has("data")) {
            Object v = o.opt("data");
            e.dataRaw = (v instanceof JSONObject || v instanceof org.json.JSONArray) ? v.toString() : "{}";
        } else e.dataRaw = raw;
        return e;
    }

    /** 底层请求：同步，返回原始字符串 */
    private static String request(String url, String method, String body, String token, boolean acceptJson) throws ApiException {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(12000);
            conn.setReadTimeout(20000);
            conn.setRequestMethod(method);
            conn.setInstanceFollowRedirects(true);
            if (acceptJson) conn.setRequestProperty("Accept", "application/json");
            if (token != null && !token.isEmpty()) conn.setRequestProperty("X-Token", token);
            if ("POST".equals(method)) {
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
                OutputStream os = conn.getOutputStream();
                try { os.write((body == null ? "" : body).getBytes("UTF-8")); } finally { os.close(); }
            }
            int code = conn.getResponseCode();
            InputStream is = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
            String raw = readAll(is);
            if (code >= 400) throw new ApiException("HTTP" + code, "服务器返回 " + code);
            return raw;
        } catch (ApiException ae) {
            throw ae;
        } catch (Exception e) {
            throw new ApiException("E_NET", "网络错误：" + e.getMessage());
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String readAll(InputStream is) throws Exception {
        if (is == null) return "";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            byte[] buf = new byte[4096]; int n;
            while ((n = is.read(buf)) > 0) out.write(buf, 0, n);
            return new String(out.toByteArray(), "UTF-8");
        } finally { is.close(); }
    }

    public static Models.StatsResponse fetchStats() throws ApiException {
        String raw = request(Stores.Settings.baseURL() + "/stats.json?cb=" + (System.currentTimeMillis() / 1000), "GET", null, null, true);
        return Models.StatsResponse.parse(raw);
    }

    public static String fetchDonateHTML() throws ApiException {
        return request(Stores.Settings.baseURL() + "/donate.html", "GET", null, null, false);
    }

    public static Models.LoginResponse login(String account, String password, boolean remember) throws ApiException {
        try {
            String body = "account=" + enc(account) + "&password=" + enc(password);
            if (remember) body += "&remember=1";
            String raw = request(Stores.Settings.baseURL() + "/api/1/login", "POST", body, null, true);
            Envelope e = envelope(raw);
            if (!e.ok) {
                if ("E_TOKEN".equals(e.code)) throw new ApiException(e.code, "令牌失效");
                throw new ApiException(e.code, e.msg.isEmpty() ? "登录失败" : e.msg);
            }
            JSONObject o = J.obj(raw);
            JSONObject d = o.optJSONObject("data") != null ? o.optJSONObject("data") : o;
            String token = J.str(d, "token");
            if (token.isEmpty()) throw new ApiException("E_PARSE", "未获取到登录令牌");
            Stores.TokenStore.save(token);
            int ttl = J.intOf(d, "ttl_secs");
            if (ttl == 0) ttl = J.intOf(d, "ttl");
            return new Models.LoginResponse(token, ttl != 0 ? ttl : null);
        } catch (java.io.UnsupportedEncodingException ue) {
            throw new ApiException("E_ENC", "编码错误");
        }
    }

    public static int registerSendCode(String email) throws ApiException {
        try {
            String raw = request(Stores.Settings.baseURL() + "/reg/send", "POST", "email=" + enc(email), null, true);
            Envelope e = envelope(raw);
            if (!e.ok) throw new ApiException(e.code, e.msg);
            JSONObject d = J.obj(e.dataRaw);
            int retry = J.intOf(d, "retry_after");
            if (retry == 0) retry = J.intOf(d, "wait");
            return retry > 0 ? retry : 60;
        } catch (java.io.UnsupportedEncodingException ue) { throw new ApiException("E_ENC", "编码错误"); }
    }

    public static String register(String name, String email, String code, String password) throws ApiException {
        try {
            String body = "name=" + enc(name) + "&email=" + enc(email) + "&code=" + enc(code) + "&password=" + enc(password);
            String raw = request(Stores.Settings.baseURL() + "/reg/do", "POST", body, null, true);
            Envelope e = envelope(raw);
            if (!e.ok) throw new ApiException(e.code, e.msg);
            String n = J.obj(e.dataRaw).optString("name");
            return n.isEmpty() ? name : n;
        } catch (java.io.UnsupportedEncodingException ue) { throw new ApiException("E_ENC", "编码错误"); }
    }

    public static Models.ProfileResponse fetchProfile() throws ApiException {
        String token = Stores.TokenStore.load();
        if (token.isEmpty()) throw new ApiException("E_AUTH", "请先登录");
        try {
            String raw = request(Stores.Settings.baseURL() + "/api/1/profile?t=" + enc(token), "GET", null, token, true);
            Envelope e = envelope(raw);
            if (!e.ok || "E_TOKEN".equals(e.code) || "E_AUTH".equals(e.code)) throw new ApiException("E_AUTH", "登录已失效，请重新登录");
            return Models.ProfileResponse.parse(e.dataRaw);
        } catch (java.io.UnsupportedEncodingException ue) { throw new ApiException("E_ENC", "编码错误"); }
    }

    /** 玩家档案：GET /api/player_archive?uid=xxx，取 data.player.gameData */
    public static Models.PlayerArchive fetchPlayerArchive(String uid) throws ApiException {
        java.util.Map<String, String> params = new java.util.HashMap<>();
        params.put("uid", uid == null ? "" : uid);
        String raw = requestRaw("/api/player_archive", "GET", params);
        JSONObject root = J.obj(raw);
        JSONObject data = root.optJSONObject("data");
        if (data == null) return Models.PlayerArchive.parse(root);
        JSONObject player = data.optJSONObject("player");
        return Models.PlayerArchive.parse(player == null ? data : player);
    }

    public static Models.RankResponse fetchRank(String board) throws ApiException {
        String token = Stores.TokenStore.load();
        if (token.isEmpty()) throw new ApiException("E_AUTH", "请先登录");
        try {
            String raw = request(Stores.Settings.baseURL() + "/api/1/rank?board=" + enc(board) + "&t=" + enc(token), "GET", null, token, true);
            Envelope e = envelope(raw);
            if (!e.ok || "E_TOKEN".equals(e.code) || "E_AUTH".equals(e.code)) throw new ApiException("E_AUTH", "登录已失效，请重新登录");
            return Models.RankResponse.parse(e.dataRaw);
        } catch (java.io.UnsupportedEncodingException ue) { throw new ApiException("E_ENC", "编码错误"); }
    }

    /** 通用功能请求：POST 时 t 必须拼进 body；返回 envelope JSON */
    public static String requestRaw(String fullPath, String method, java.util.Map<String, String> params) throws ApiException {
        String token = Stores.TokenStore.load();
        if (token.isEmpty()) throw new ApiException("E_AUTH", "请先登录");
        try {
            String url = Stores.Settings.baseURL() + fullPath;
            String body = null;
            if ("GET".equalsIgnoreCase(method)) {
                StringBuilder q = new StringBuilder("t=" + enc(token));
                if (params != null) for (java.util.Map.Entry<String, String> p : params.entrySet())
                    q.append('&').append(enc(p.getKey())).append('=').append(enc(p.getValue()));
                url += "?" + q;
            } else {
                StringBuilder b = new StringBuilder();
                if (params != null) for (java.util.Map.Entry<String, String> p : params.entrySet()) {
                    if (b.length() > 0) b.append('&');
                    b.append(enc(p.getKey())).append('=').append(enc(p.getValue()));
                }
                if (b.length() > 0) b.append('&');
                b.append("t=").append(enc(token));
                body = b.toString();
            }
            String raw = request(url, method, body, token, true);
            // 非 JSON 成功响应（好友页 HTML）→ 包装为成功
            boolean isJson;
            try { new JSONObject(raw); isJson = true; } catch (Exception ex) { isJson = false; }
            if (!isJson) {
                String friendly = friendNotice(raw, fullPath);
                return "{\"ok\":true,\"code\":\"OK\",\"msg\":\"" + friendly.replace("\"", "'") + "\",\"data\":{}}";
            }
            Envelope e = envelope(raw);
            if (!e.ok || "E_TOKEN".equals(e.code) || "E_AUTH".equals(e.code)) throw new ApiException("E_AUTH", "登录已失效，请重新登录");
            return raw;
        } catch (java.io.UnsupportedEncodingException ue) { throw new ApiException("E_ENC", "编码错误"); }
    }

    private static String friendNotice(String html, String path) {
        int i = html.indexOf("已发送好友申请");
        if (i >= 0) {
            String tail = html.substring(i);
            int end = tail.length();
            int a = tail.indexOf('（'), b = tail.indexOf('<');
            if (a >= 0) end = Math.min(end, a);
            if (b >= 0) end = Math.min(end, b);
            String s = tail.substring(0, end).trim();
            if (!s.isEmpty()) return s;
        }
        if (path.contains("friends/add")) return "申请已发送，等待对方同意";
        if (path.contains("friends/del")) return "已删除好友";
        return "操作成功";
    }
}
