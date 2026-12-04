package com.kos.zss.stats.store

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.File

/** 全局设置：服务器地址 / 外观 / 刷新间隔 */
object Settings {
    private const val PREF = "zss_settings"
    const val DEFAULT_HOST = "8.148.81.243"
    private lateinit var sp: SharedPreferences

    fun init(ctx: Context) { sp = ctx.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE) }

    var host: String
        get() = sp.getString("host", "")?.takeIf { it.isNotBlank() } ?: DEFAULT_HOST
        set(value) = sp.edit().putString("host", value).apply()

    val baseURL: String
        get() {
            var h = host.trim()
            if (h.startsWith("http://")) h = h.removePrefix("http://")
            if (h.startsWith("https://")) h = h.removePrefix("https://")
            return "http://$h"
        }

    /** 外观模式 0=跟随系统 1=浅色 2=深色 */
    var appearance: Int
        get() = sp.getInt("appearance", 0)
        set(value) = sp.edit().putInt("appearance", value).apply()

    var refreshInterval: Long
        get() = sp.getLong("refresh_interval", 5L)
        set(value) = sp.edit().putLong("refresh_interval", value).apply()
}

/** Token 存储：SharedPreferences + 文件双通道 */
object TokenStore {
    private const val PREF = "zss_auth"
    private lateinit var sp: SharedPreferences
    private lateinit var file: File

    fun init(ctx: Context) {
        val c = ctx.applicationContext
        sp = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        file = File(c.filesDir, "zss_token.txt")
    }

    fun save(token: String) {
        sp.edit().putString("token", token).apply()
        try { file.writeText(token) } catch (_: Exception) {}
    }
    fun load(): String {
        val fromSp = sp.getString("token", "") ?: ""
        if (fromSp.isNotEmpty()) return fromSp
        return try { if (file.exists()) file.readText().trim() else "" } catch (_: Exception) { "" }
    }
    fun clear() {
        sp.edit().remove("token").apply()
        try { if (file.exists()) file.delete() } catch (_: Exception) {}
    }
    fun isLoggedIn(): Boolean = load().isNotEmpty()
}

/** 按 UID 隔离的本地头像/昵称。服务端 > 本地该账号 */
object LocalProfileStore {
    private const val PREF = "zss_local_profile"
    private lateinit var sp: SharedPreferences
    private lateinit var dir: File
    private var currentUID: String = ""

    // 服务端权威资料（内存缓存）
    private var remoteAvatarB64: String = ""
    private var remoteNick: String = ""

    fun init(ctx: Context) {
        val c = ctx.applicationContext
        sp = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        dir = File(c.filesDir, "zss_media").apply { mkdirs() }
    }

    fun bind(uid: String) {
        currentUID = uid
        remoteAvatarB64 = ""
        remoteNick = ""
        // 迁移旧版 avatar.jpg 到当前账号
        val legacy = File(dir, "avatar.jpg")
        val target = avatarFile(uid)
        if (legacy.exists() && !target.exists()) {
            try { legacy.copyTo(target, overwrite = true); legacy.delete() } catch (_: Exception) {}
        }
    }
    fun currentUid(): String = currentUID

    private fun avatarFile(uid: String): File =
        File(dir, if (uid.isBlank()) "avatar.jpg" else "avatar_$uid.jpg")
    private val nickKey: String get() = "nick_$currentUID"

    var nickname: String
        get() = sp.getString(nickKey, "") ?: ""
        set(value) = sp.edit().putString(nickKey, value).apply()

    var remoteAvatar: String
        get() = remoteAvatarB64
        set(value) { remoteAvatarB64 = value }
    var remoteNickname: String
        get() = remoteNick
        set(value) { remoteNick = value }

    fun setRemote(uid: String, nick: String, avatarB64: String) {
        if (uid != currentUID && currentUID.isNotBlank()) return
        remoteNick = nick
        remoteAvatarB64 = avatarB64
    }

    fun loadLocalAvatar(): Bitmap? = try {
        val f = avatarFile(currentUID)
        if (f.exists()) BitmapFactory.decodeFile(f.path) else null
    } catch (_: Exception) { null }

    fun saveLocalAvatar(bmp: Bitmap) {
        try {
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 80, out)
            avatarFile(currentUID).writeBytes(out.toByteArray())
        } catch (_: Exception) {}
    }
    fun removeLocalAvatar() {
        try { avatarFile(currentUID).delete() } catch (_: Exception) {}
        remoteAvatarB64 = ""
    }

    val effectiveAvatarBase64: String
        get() = if (remoteAvatarB64.isNotBlank()) remoteAvatarB64 else localAvatarB64()
    val effectiveNick: String
        get() = remoteNick.ifBlank { nickname }

    fun localAvatarB64(): String {
        val bmp = loadLocalAvatar() ?: return ""
        return try {
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 70, out)
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } catch (_: Exception) { "" }
    }
    fun bitmapFromB64(b64: String): Bitmap? = try {
        if (b64.isBlank()) null else {
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }
    } catch (_: Exception) { null }
}

/** 当前登录账号 uid（从 token 第二段 JWT 解析，失败时为空） */
object CurrentUser {
    @Volatile var uid: String = ""
    fun fromToken(token: String) {
        uid = try {
            val seg = token.split(".")
            if (seg.size >= 2) {
                // 游戏服 token 是三段式 uid.timestamp.sign，第一段就是 uid（纯数字）
                val first = seg[0].trim()
                if (first.isNotEmpty() && first.matches(Regex("\\d+"))) {
                    first
                } else {
                    // 否则按 JWT 解析 payload
                    val payload = String(android.util.Base64.decode(seg[1], android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING))
                    val o = org.json.JSONObject(payload)
                    val v = o.opt("uid") ?: o.opt("sub") ?: o.opt("id")
                    when (v) {
                        is Number -> v.toLong().toString()
                        is String -> v
                        else -> ""
                    }
                }
            } else ""
        } catch (_: Exception) { "" }
    }
}

/** 社区/聊天身份：统一使用游戏 uid（不再生成独立 ios_ 身份，避免出现"iOS用户"这类孤立账号） */
object SocialIdentity {
    /** 身份即游戏 uid；未登录时为空，由调用方决定如何提示。 */
    fun uid(ctx: android.content.Context): String = CurrentUser.uid
}
