package com.kos.zss.stats.api

import com.kos.zss.stats.store.Settings
import com.kos.zss.stats.store.TokenStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class ApiException(val code: String, message: String) : Exception(message)

object GameApi {
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .build()

    private val formType = "application/x-www-form-urlencoded".toMediaType()
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private data class Envelope(val ok: Boolean, val code: String, val msg: String, val dataRaw: String)

    private fun envelope(raw: String): Envelope {
        val o = J.obj(raw)
        val has = o.has("ok")
        val d = if (o.has("data")) {
            val v = o.opt("data")
            when (v) { is JSONObject -> v.toString(); is org.json.JSONArray -> v.toString(); else -> "{}" }
        } else raw
        return Envelope(if (has) J.bool(o, "ok") else true, J.str(o, "code"), J.str(o, "msg"), d)
    }

    private fun request(url: String, method: String = "GET", body: String? = null,
                        token: String? = null, acceptJson: Boolean = true): String {
        val b = Request.Builder().url(url)
        if (acceptJson) b.header("Accept", "application/json")
        if (!token.isNullOrEmpty()) b.header("X-Token", token)
        when (method.uppercase()) {
            "POST" -> b.post((body ?: "").toRequestBody(formType))
            else -> b.get()
        }
        client.newCall(b.build()).execute().use { resp ->
            val raw = resp.body?.string() ?: ""
            if (!resp.isSuccessful) throw ApiException("HTTP${resp.code}", "服务器返回 ${resp.code}")
            return raw
        }
    }

    // 免费接口
    suspend fun fetchStats(): StatsResponse = withContext(Dispatchers.IO) {
        val raw = request("${Settings.baseURL}/stats.json?cb=${System.currentTimeMillis() / 1000}")
        StatsResponse.parse(raw)
    }

    suspend fun fetchDonateHTML(): String = withContext(Dispatchers.IO) {
        request("${Settings.baseURL}/donate.html", acceptJson = false)
    }

    suspend fun login(account: String, password: String, remember: Boolean = true): LoginResponse = withContext(Dispatchers.IO) {
        var body = "account=${enc(account)}&password=${enc(password)}"
        if (remember) body += "&remember=1"
        val raw = request("${Settings.baseURL}/api/1/login", "POST", body)
        val env = envelope(raw)
        if (!env.ok) {
            if (env.code == "E_TOKEN") throw ApiException(env.code, "令牌失效")
            throw ApiException(env.code, env.msg.ifBlank { "登录失败" })
        }
        val o = J.obj(raw)
        val d = o.optJSONObject("data") ?: o
        val token = J.str(d, "token")
        if (token.isBlank()) throw ApiException("E_PARSE", "未获取到登录令牌")
        val ttl = J.int(d, "ttl_secs").let { if (it != 0) it else J.int(d, "ttl") }
        TokenStore.save(token)
        LoginResponse(token, if (ttl != 0) ttl else null)
    }

    suspend fun registerSendCode(email: String): Int = withContext(Dispatchers.IO) {
        val raw = request("${Settings.baseURL}/reg/send", "POST", "email=${enc(email)}")
        val env = envelope(raw)
        if (!env.ok) throw ApiException(env.code, env.msg)
        val d = J.obj(env.dataRaw)
        val retry = J.int(d, "retry_after").let { if (it != 0) it else J.int(d, "wait") }
        if (retry > 0) retry else 60
    }

    suspend fun register(name: String, email: String, code: String, password: String): String = withContext(Dispatchers.IO) {
        val body = "name=${enc(name)}&email=${enc(email)}&code=${enc(code)}&password=${enc(password)}"
        val raw = request("${Settings.baseURL}/reg/do", "POST", body)
        val env = envelope(raw)
        if (!env.ok) throw ApiException(env.code, env.msg)
        J.obj(env.dataRaw).optString("name").ifBlank { name }
    }

    // 需 token 的 GET：?t= 与 X-Token 双通道
    suspend fun fetchProfile(): ProfileResponse = withContext(Dispatchers.IO) {
        val token = TokenStore.load().ifEmpty { throw ApiException("E_AUTH", "请先登录") }
        val raw = request("${Settings.baseURL}/api/1/profile?t=${enc(token)}", token = token)
        val env = envelope(raw)
        if (!env.ok || env.code == "E_TOKEN" || env.code == "E_AUTH")
            throw ApiException("E_AUTH", "登录已失效，请重新登录")
        ProfileResponse.parse(env.dataRaw)
    }

    suspend fun fetchRank(board: String): RankResponse = withContext(Dispatchers.IO) {
        val token = TokenStore.load().ifEmpty { throw ApiException("E_AUTH", "请先登录") }
        val raw = request("${Settings.baseURL}/api/1/rank?board=${enc(board)}&t=${enc(token)}", token = token)
        val env = envelope(raw)
        if (!env.ok || env.code == "E_TOKEN" || env.code == "E_AUTH")
            throw ApiException("E_AUTH", "登录已失效，请重新登录")
        RankResponse.parse(env.dataRaw)
    }

    /** 通用功能请求。POST 时 t 必须拼进 body（原服只认 body 的 t） */
    suspend fun requestRaw(fullPath: String, method: String = "GET", params: Map<String, String> = emptyMap()): String = withContext(Dispatchers.IO) {
        val token = TokenStore.load().ifEmpty { throw ApiException("E_AUTH", "请先登录") }
        var url = "${Settings.baseURL}$fullPath"
        if (method.uppercase() == "GET") {
            val q = buildList { add("t=${enc(token)}"); params.forEach { add("${enc(it.key)}=${enc(it.value)}") } }
            url += "?" + q.joinToString("&")
        }
        val body = if (method.uppercase() == "POST") {
            buildList { params.forEach { add("${enc(it.key)}=${enc(it.value)}") }; add("t=${enc(token)}") }.joinToString("&")
        } else null
        val raw = request(url, method, body, token = token)
        // 非 JSON 成功响应（如 /friends/add 返回 HTML）→ 包装为成功 envelope
        val isJson = try { JSONObject(raw); true } catch (_: Exception) { false }
        if (!isJson) {
            val friendly = friendNotice(raw, fullPath)
            return@withContext "{\"ok\":true,\"code\":\"OK\",\"msg\":\"$friendly\",\"data\":{}}"
        }
        val env = envelope(raw)
        if (!env.ok || env.code == "E_TOKEN" || env.code == "E_AUTH") throw ApiException("E_AUTH", "登录已失效，请重新登录")
        raw
    }

    /** 从好友页 HTML 中提取「已发送好友申请：XXX」 */
    private fun friendNotice(html: String, path: String): String {
        val i = html.indexOf("已发送好友申请")
        if (i >= 0) {
            val tail = html.substring(i)
            val end = minOf(tail.indexOf('（').let { if (it < 0) tail.length else it },
                            tail.indexOf('<').let { if (it < 0) tail.length else it })
            val s = tail.substring(0, end).trim()
            if (s.isNotBlank()) return s.replace("\"", "'")
        }
        return when {
            path.contains("friends/add") -> "申请已发送，等待对方同意"
            path.contains("friends/del") -> "已删除好友"
            else -> "操作成功"
        }
    }
}
