package com.kos.zss.stats.api

import android.graphics.Bitmap
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object SocialApi {
    private const val BASE = "https://mctop.top/zss"
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json".toMediaType()
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun <T> envelope(raw: String, parse: (JSONObject) -> T): T {
        val o = J.obj(raw)
        if (!J.bool(o, "ok")) {
            val code = J.str(o, "code")
            if (code == "E_AUTH" || code == "E_TOKEN") throw ApiException("E_AUTH", "登录已失效")
            throw ApiException(code, J.str(o, "msg").ifBlank { "请求失败" })
        }
        return parse(o.optJSONObject("data") ?: JSONObject())
    }

    private fun get(path: String, params: Map<String, String> = emptyMap()): String {
        val q = params.map { "${enc(it.key)}=${enc(it.value)}" }.joinToString("&")
        val url = if (q.isEmpty()) "$BASE$path" else "$BASE$path?$q"
        client.newCall(Request.Builder().url(url).get().build()).execute().use { resp ->
            val raw = resp.body?.string() ?: ""
            if (!resp.isSuccessful) throw ApiException("HTTP${resp.code}", "服务器返回 ${resp.code}")
            return raw
        }
    }
    private fun post(path: String, body: JSONObject): String {
        val req = Request.Builder().url("$BASE$path")
            .post(body.toString().toRequestBody(jsonType)).build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string() ?: ""
            if (!resp.isSuccessful) throw ApiException("HTTP${resp.code}", "服务器返回 ${resp.code}")
            return raw
        }
    }

    suspend fun getProfile(uid: String): SocialProfile = withContext(Dispatchers.IO) {
        envelope(get("/api/profile", mapOf("uid" to uid))) { SocialProfile.parse(it) }
    }

    /** 上报极光推送 registrationId（服务端按 uid 存，发消息时据此推送） */
    suspend fun registerPushToken(uid: String, regId: String): Boolean = withContext(Dispatchers.IO) {
        if (uid.isBlank() || regId.isBlank()) return@withContext false
        try {
            val r = post("/api/push_token", JSONObject().apply {
                put("uid", uid); put("regId", regId)
            })
            J.bool(J.obj(r), "ok")
        } catch (_: Exception) { false }
    }

    /**
     * 查询任意玩家的游戏档案（uid 或昵称）。
     * 走 mctop.top 的服务端代理，管理令牌只留服务端；代理已脱敏。
     * @return null 表示查无此人
     */
    suspend fun fetchPlayerArchive(keyword: String): PlayerArchive? = withContext(Dispatchers.IO) {
        val d = envelope(get("/api/player_archive", mapOf("uid" to keyword))) { it }
        if (!J.bool(d, "found")) return@withContext null
        PlayerArchive.parse(d.optJSONObject("player"))
    }

    /** 只取战绩列表（个人主页「游戏战绩」按钮），同样走代理 */
    suspend fun fetchMatchHistory(keyword: String): List<ArchiveMatch> = withContext(Dispatchers.IO) {
        val d = envelope(get("/api/player_archive", mapOf("uid" to keyword))) { it }
        if (!J.bool(d, "found")) return@withContext emptyList()
        val p = PlayerArchive.parse(d.optJSONObject("player"))
        p.matches
    }
    /** 对方真实最后活跃时间（Unix 秒），来自 /api/profile 的 data.lastActive。 */
    suspend fun fetchLastActive(uid: String): Long = withContext(Dispatchers.IO) {
        envelope(get("/api/profile", mapOf("uid" to uid))) { J.long(it, "lastActive") }
    }
    suspend fun ensurePeer(uid: String, nick: String, avatar: String) = withContext(Dispatchers.IO) {
        if (uid.isBlank() || (nick.isBlank() && avatar.isBlank())) return@withContext
        try { post("/api/profile_ensure", JSONObject().apply {
            put("uid", uid); put("nick", nick); put("avatar", avatar)
        }) } catch (_: Exception) {}
    }
    suspend fun saveProfile(uid: String, name: String, nick: String, avatarB64: String) = withContext(Dispatchers.IO) {
        post("/api/profile", JSONObject().apply {
            put("uid", uid); put("name", name); put("nick", nick); put("avatar", avatarB64)
        })
    }

    /** 全局动态流（社区首页/推荐）：返回所有人动态，按时间倒序 */
    suspend fun fetchFeed(viewer: String, limit: Int = 30): List<SocialPost> = withContext(Dispatchers.IO) {
        envelope(get("/api/posts/feed", mapOf("viewer" to viewer, "limit" to limit.toString()))) { d ->
            J.arr(d, "posts").let { a -> (0 until a.length()).map { SocialPost.parse(a.optJSONObject(it)) } }
        }
    }

    /** 游戏公告（主服纯文本） */
    suspend fun fetchAnnouncement(): String = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("http://8.148.81.243/funcity/announcement").build()
        client.newCall(req).execute().use { r ->
            r.body?.string()?.trim() ?: ""
        }
    }

    suspend fun fetchPosts(uid: String, viewer: String): List<SocialPost> = withContext(Dispatchers.IO) {
        envelope(get("/api/posts", mapOf("uid" to uid, "viewer" to viewer))) { d ->
            J.arr(d, "posts").let { a -> (0 until a.length()).map { SocialPost.parse(a.optJSONObject(it)) } }
        }
    }
    suspend fun addPost(uid: String, text: String, images: List<String>, nick: String, avatar: String,
                        videos: List<String> = emptyList(), poll: JSONObject? = null) = withContext(Dispatchers.IO) {
        post("/api/posts", JSONObject().apply {
            put("uid", uid); put("text", text); put("images", JSONArray(images)); put("nick", nick); put("avatar", avatar)
            if (videos.isNotEmpty()) put("videos", JSONArray(videos))
            if (poll != null) put("poll", poll)
        })
    }
    /** 帖子投票：options 为选项索引数组（单选 1 个，多选多个），允许改票覆盖旧票。 */
    suspend fun votePoll(uid: String, postId: Int, options: List<Int>) = withContext(Dispatchers.IO) {
        envelope(post("/api/poll_vote", JSONObject().apply {
            put("uid", uid); put("id", postId); put("options", JSONArray(options))
        })) { Unit }
    }
    suspend fun deletePost(uid: String, id: Int) = withContext(Dispatchers.IO) {
        post("/api/posts/delete", JSONObject().apply { put("uid", uid); put("id", id) })
    }
    suspend fun togglePostLike(uid: String, postId: Int): Pair<Boolean, Int> = withContext(Dispatchers.IO) {
        envelope(post("/api/post_like", JSONObject().apply { put("uid", uid); put("postId", postId) })) { d ->
            J.bool(d, "liked") to J.int(d, "likeCount")
        }
    }
    suspend fun toggleCommentLike(uid: String, commentId: Int): Pair<Boolean, Int> = withContext(Dispatchers.IO) {
        envelope(post("/api/comment_like", JSONObject().apply { put("uid", uid); put("commentId", commentId) })) { d ->
            J.bool(d, "liked") to J.int(d, "likeCount")
        }
    }
    suspend fun addComment(uid: String, postId: Int, text: String, parentId: Int, nick: String, avatar: String, images: List<String> = emptyList()) = withContext(Dispatchers.IO) {
        post("/api/comment", JSONObject().apply {
            put("uid", uid); put("postId", postId); put("text", text); put("parentId", parentId); put("nick", nick); put("avatar", avatar)
            put("images", JSONArray(images))
        })
    }
    suspend fun deleteComment(uid: String, id: Int) = withContext(Dispatchers.IO) {
        post("/api/comment/delete", JSONObject().apply { put("uid", uid); put("id", id) })
    }

    suspend fun fetchConversations(uid: String): List<SocialConversation> = withContext(Dispatchers.IO) {
        envelope(get("/api/conversations", mapOf("uid" to uid))) { d ->
            J.arr(d, "conversations").let { a -> (0 until a.length()).map { SocialConversation.parse(a.optJSONObject(it)) } }
        }
    }
    suspend fun fetchMessages(uid: String, peer: String): List<SocialMessage> = withContext(Dispatchers.IO) {
        envelope(get("/api/messages", mapOf("uid" to uid, "peer" to peer))) { d ->
            J.arr(d, "messages").let { a -> (0 until a.length()).map { SocialMessage.parse(a.optJSONObject(it)) } }
        }
    }
    // 增量拉取新消息（实时轮询用）。服务端只返回别人发来的、id>after 的消息，且不动已读状态。
    suspend fun poll(uid: String, after: Int): List<SocialMessage> = withContext(Dispatchers.IO) {
        envelope(get("/api/poll", mapOf("uid" to uid, "after" to after.toString()))) { d ->
            J.arr(d, "messages").let { a -> (0 until a.length()).map { SocialMessage.parse(a.optJSONObject(it)) } }
        }
    }
    // 标记某会话对方发来的消息为已读（用户正在看这个会话时调用）
    suspend fun markRead(uid: String, peer: String) = withContext(Dispatchers.IO) {
        envelope(post("/api/chat_read", JSONObject().apply {
            put("uid", uid); put("peer", peer)
        })) { Unit }
    }
    suspend fun sendMessage(fromUid: String, toUid: String, text: String, image: String,
                            nick: String, avatar: String, peerNick: String, peerAvatar: String,
                            voice: String = "", voiceMs: Int = 0,
                            fileName: String = "", file: String = "") = withContext(Dispatchers.IO) {
        post("/api/chat_send", JSONObject().apply {
            put("fromUid", fromUid); put("toUid", toUid); put("text", text); put("image", image)
            put("nick", nick); put("avatar", avatar); put("peerNick", peerNick); put("peerAvatar", peerAvatar)
            put("voice", voice); put("voiceMs", voiceMs)
            put("fileName", fileName); put("file", file)
        })
    }

    // MARK: - 群聊
    suspend fun groupCreate(uid: String, name: String, members: List<String>, avatar: String): Int = withContext(Dispatchers.IO) {
        envelope(post("/api/group_create", JSONObject().apply {
            put("uid", uid); put("name", name); put("members", JSONArray(members)); put("avatar", avatar)
        })) { J.int(it, "groupId") }
    }
    suspend fun groupInvite(uid: String, groupId: Int, memberUid: String) = withContext(Dispatchers.IO) {
        envelope(post("/api/group_invite", JSONObject().apply {
            put("uid", uid); put("groupId", groupId); put("memberUid", memberUid)
        })) { Unit }
    }
    suspend fun groupLeave(uid: String, groupId: Int) = withContext(Dispatchers.IO) {
        envelope(post("/api/group_leave", JSONObject().apply {
            put("uid", uid); put("groupId", groupId)
        })) { Unit }
    }
    suspend fun groupMembers(uid: String, groupId: Int): GroupMembers = withContext(Dispatchers.IO) {
        envelope(get("/api/group_members", mapOf("uid" to uid, "groupId" to groupId.toString()))) {
            GroupMembers.parse(it)
        }
    }
    suspend fun groupMessages(uid: String, groupId: Int, before: Int = 0): List<SocialMessage> = withContext(Dispatchers.IO) {
        val params = mutableMapOf("uid" to uid, "groupId" to groupId.toString())
        if (before > 0) params["before"] = before.toString()
        envelope(get("/api/group_messages", params)) { d ->
            J.arr(d, "messages").let { a -> (0 until a.length()).map { SocialMessage.parse(a.optJSONObject(it)) } }
        }
    }
    suspend fun groupSend(fromUid: String, groupId: Int, text: String, image: String,
                          voice: String = "", voiceMs: Int = 0, file: String = "", fileName: String = "",
                          avatar: String = "") = withContext(Dispatchers.IO) {
        post("/api/group_send", JSONObject().apply {
            put("fromUid", fromUid); put("groupId", groupId); put("text", text); put("image", image)
            put("voice", voice); put("voiceMs", voiceMs); put("file", file); put("fileName", fileName)
            put("avatar", avatar)
        })
    }

    // MARK: - 正在输入 / 撤回
    suspend fun sendTyping(uid: String, target: String, typing: Boolean) = withContext(Dispatchers.IO) {
        post("/api/typing", JSONObject().apply {
            put("uid", uid); put("target", target); put("typing", typing)
        })
    }
    suspend fun recallMessage(uid: String, msgId: Int, kind: String) = withContext(Dispatchers.IO) {
        envelope(post("/api/chat_recall", JSONObject().apply {
            put("uid", uid); put("msgId", msgId); put("kind", kind)
        })) { Unit }
    }

    /** 增量轮询完整数据：私聊新消息 + 群聊新消息 + 正在输入字典（供聊天页读取 typing）。 */
    suspend fun pollFull(uid: String, after: Int): PollData = withContext(Dispatchers.IO) {
        envelope(get("/api/poll", mapOf("uid" to uid, "after" to after.toString()))) { d ->
            val typing = mutableMapOf<String, List<String>>()
            val t = try { d.optJSONObject("typing") } catch (_: Exception) { null }
            t?.keys()?.let { keys ->
                while (keys.hasNext()) {
                    val k = keys.next()
                    typing[k] = J.stringList(J.arr(t, k))
                }
            }
            PollData(
                messages = J.arr(d, "messages").let { a -> (0 until a.length()).map { SocialMessage.parse(a.optJSONObject(it)) } },
                groupMessages = J.arr(d, "groupMessages").let { a -> (0 until a.length()).map { SocialMessage.parse(a.optJSONObject(it)) } },
                typing = typing
            )
        }
    }

    // 微信式：收藏 / 删除消息
    suspend fun favorite(uid: String, msgId: Int, text: String, image: String) = withContext(Dispatchers.IO) {
        val body = JSONObject().put("uid", uid).put("msgId", msgId).put("text", text).put("image", image)
        envelope(post("/api/favorite_add", body)) { Unit }
    }
    suspend fun deleteMessage(uid: String, msgId: Int) = withContext(Dispatchers.IO) {
        val body = JSONObject().put("uid", uid).put("msgId", msgId)
        envelope(post("/api/chat_delete", body)) { Unit }
    }
    suspend fun fetchFavorites(uid: String): List<org.json.JSONObject> = withContext(Dispatchers.IO) {
        val raw = get("/api/favorites", mapOf("uid" to uid))
        val arr = envelope(raw) { it.optJSONArray("favorites") ?: org.json.JSONArray() }
        (0 until arr.length()).map { arr.getJSONObject(it) }
    }
    fun b64Of(bitmap: Bitmap?, quality: Int = 70): String {
        if (bitmap == null) return ""
        return try {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } catch (_: Exception) { "" }
    }
    fun bitmapOf(b64: String): Bitmap? = try {
        if (b64.isBlank()) null else {
            val b = Base64.decode(b64, Base64.DEFAULT)
            android.graphics.BitmapFactory.decodeByteArray(b, 0, b.size)
        }
    } catch (_: Exception) { null }
}
