package com.kos.zss.stats.api

import org.json.JSONArray
import org.json.JSONObject

// MARK: - JSON 容错工具（服务器字段类型不稳定，全部走这里）
object J {
    fun obj(s: String?): JSONObject = try { JSONObject(s ?: "{}") } catch (_: Exception) { JSONObject() }
    fun str(o: JSONObject?, k: String): String {
        if (o == null) return ""
        val v = try { o.opt(k) } catch (_: Exception) { null } ?: return ""
        return when (v) {
            is String -> v
            is Number -> if (v is Double && v == v.toLong().toDouble()) v.toLong().toString() else v.toString()
            is Boolean -> if (v) "1" else "0"
            else -> ""
        }
    }
    fun int(o: JSONObject?, k: String): Int = str(o, k).toIntOrNull() ?: str(o, k).toDoubleOrNull()?.toInt() ?: 0
    fun long(o: JSONObject?, k: String): Long = str(o, k).toLongOrNull() ?: str(o, k).toDoubleOrNull()?.toLong() ?: 0L
    fun double(o: JSONObject?, k: String): Double = str(o, k).toDoubleOrNull() ?: 0.0
    fun bool(o: JSONObject?, k: String): Boolean {
        if (o == null) return false
        val v = o.opt(k) ?: return false
        return when (v) {
            is Boolean -> v
            is Number -> v.toInt() == 1
            is String -> v == "1" || v.equals("true", true)
            else -> false
        }
    }
    fun arr(o: JSONObject?, k: String): JSONArray = try { o?.optJSONArray(k) ?: JSONArray() } catch (_: Exception) { JSONArray() }
    fun arr(s: String?): JSONArray = try { JSONArray(s ?: "[]") } catch (_: Exception) { JSONArray() }
    fun stringList(a: JSONArray): List<String> = (0 until a.length()).mapNotNull {
        val v = a.opt(it) ?: return@mapNotNull null
        if (v is String) v else null
    }
}

// MARK: - 主服统计
data class OnlineInfo(val total: Int, val lobby: Int, val waiting: Int, val ingame: Int) {
    companion object { fun parse(o: JSONObject?) = OnlineInfo(J.int(o,"total"), J.int(o,"lobby"), J.int(o,"waiting"), J.int(o,"ingame")) }
}
data class Player(val uid: String, val name: String, val state: String, val mode: String,
                  val modeCN: String, val room: String, val idle: Int) {
    companion object { fun parse(o: JSONObject?) = Player(J.str(o,"uid"), J.str(o,"name"), J.str(o,"state"), J.str(o,"mode"), J.str(o,"mode_cn"), J.str(o,"room"), J.int(o,"idle")) }
}
data class ModeNow(val mode: String, val modeCN: String, val count: Int, val pct: Double) {
    companion object { fun parse(o: JSONObject?) = ModeNow(J.str(o,"mode"), J.str(o,"mode_cn"), J.int(o,"count"), J.double(o,"pct")) }
}
data class PreferMode(val mode: String, val modeCN: String, val joins: Int, val seconds: Int,
                      val minutes: Int, val pct: Double, val pctSecs: Double) {
    companion object { fun parse(o: JSONObject?) = PreferMode(J.str(o,"mode"), J.str(o,"mode_cn"), J.int(o,"joins"), J.int(o,"seconds"), J.int(o,"minutes"), J.double(o,"pct"), J.double(o,"pct_secs")) }
}
data class Prefer24h(val modes: List<PreferMode>, val best: String, val samples: Int,
                     val totalJoins: Int, val totalMinutes: Int) {
    companion object {
        fun parse(o: JSONObject?) = Prefer24h(
            J.arr(o,"modes").let { a -> (0 until a.length()).map { PreferMode.parse(a.optJSONObject(it)) } },
            J.str(o,"best"), J.int(o,"samples"), J.int(o,"total_joins"), J.int(o,"total_minutes"))
    }
}
data class DAU(val today: Int, val yesterday: Int, val todayDate: String, val yesterdayDate: String) {
    companion object { fun parse(o: JSONObject?) = DAU(J.int(o,"today"), J.int(o,"yesterday"), J.str(o,"today_date"), J.str(o,"yesterday_date")) }
}
data class Trend(val today: List<List<Int>>, val yesterday: List<List<Int>>, val peakToday: Int?) {
    companion object {
        private fun pairs(a: JSONArray): List<List<Int>> = (0 until a.length()).mapNotNull { i ->
            val inner = a.optJSONArray(i) ?: return@mapNotNull null
            (0 until inner.length()).mapNotNull { inner.opt(it) as? Int }
        }
        fun parse(o: JSONObject?) = Trend(
            pairs(J.arr(o,"today")), pairs(J.arr(o,"yesterday")),
            if (o?.has("peak_today") == true) J.int(o,"peak_today") else null)
    }
}
data class StatsResponse(val ts: Double, val iso: String, val online: OnlineInfo, val players: List<Player>,
                         val modesNow: List<ModeNow>, val prefer24h: Prefer24h, val dau: DAU,
                         val trend: Trend, val statsFile: String) {
    companion object {
        fun parse(root: String): StatsResponse {
            val o = J.obj(root)
            return StatsResponse(
                J.double(o,"ts"), J.str(o,"iso"), OnlineInfo.parse(o.optJSONObject("online")),
                J.arr(o,"players").let { a -> (0 until a.length()).map { Player.parse(a.optJSONObject(it)) } },
                J.arr(o,"modes_now").let { a -> (0 until a.length()).map { ModeNow.parse(a.optJSONObject(it)) } },
                Prefer24h.parse(o.optJSONObject("prefer_24h")), DAU.parse(o.optJSONObject("dau")),
                Trend.parse(o.optJSONObject("trend")), J.str(o,"stats_file"))
        }
    }
}

// MARK: - 登录 / 排行榜 / 我的
data class LoginResponse(val token: String, val ttlSecs: Int?)

data class RankRow(val rank: Int?, val uid: String, val name: String, val value: Double?,
                   val lv: Int?, val players: Int?, val crowns: Double?) {
    companion object { fun parse(o: JSONObject?) = RankRow(
        if (o?.has("rank")==true) J.int(o,"rank") else null,
        J.str(o,"uid"), J.str(o,"name"),
        if (o?.has("value")==true) J.double(o,"value") else null,
        if (o?.has("lv")==true) J.int(o,"lv") else null,
        if (o?.has("players")==true) J.int(o,"players") else null,
        if (o?.has("crowns")==true) J.double(o,"crowns") else null) }
}
data class RankResponse(val board: String, val cn: String, val rows: List<RankRow>) {
    companion object { fun parse(root: String): RankResponse {
        val o = J.obj(root)
        return RankResponse(J.str(o,"board"), J.str(o,"cn"),
            J.arr(o,"rows").let { a -> (0 until a.length()).map { RankRow.parse(a.optJSONObject(it)) } })
    } }
}

data class ProfileResponse(
    val uid: String, val name: String, val nick: String, val club: String,
    val status: String, val createdAt: String, val lastLogin: String,
    val inviteCount: Int, val inviteStatus: String,
    val emailBound: Boolean, val emailMasked: String,
    val diamond: Double, val money: Double, val crown: Double, val pay: Double
) {
    val isNormal: Boolean get() = status == "1"
    val inviteDone: Int get() = inviteStatus.count { it == '1' }
    val displayName: String get() = listOf(nick, name).firstOrNull { it.isNotBlank() } ?: "玩家"
    companion object { fun parse(root: String): ProfileResponse {
        val o = J.obj(root)
        return ProfileResponse(
            J.str(o,"uid"), J.str(o,"name"), J.str(o,"nick"), J.str(o,"club"), J.str(o,"status"),
            J.str(o,"created_at"), J.str(o,"last_login"), J.int(o,"invite_count"), J.str(o,"invite_status"),
            J.bool(o,"email_bound"), J.str(o,"email_masked"),
            J.double(o,"diamond"), J.double(o,"money"), J.double(o,"crown"), J.double(o,"pay"))
    } }
}

// MARK: - 常用功能
data class ZSSMail(val id: Int, val title: String, val body: String, val rewardsCN: String,
                   val claimed: Boolean, val claimable: Boolean, val period: String, val claimedAt: String) {
    companion object { fun parse(o: JSONObject?) = ZSSMail(J.int(o,"id"), J.str(o,"title"), J.str(o,"body"), J.str(o,"rewards_cn"), J.bool(o,"claimed"), J.bool(o,"claimable"), J.str(o,"period"), J.str(o,"claimed_at")) }
}
data class ZSSFriend(val uid: String, val name: String)
data class ZSSInvite(val uid: String, val inviteCount: Int, val inviteStatus: String) {
    val padded: String get() = inviteStatus.padEnd(11, '0')
}

// MARK: - 社交服务
data class SocialComment(val id: Int, val postId: Int, val uid: String, val parentId: Int, val text: String,
                         val created: Int, val likeCount: Int, val liked: Boolean, val name: String, val avatar: String,
                         val floor: Int = 0, val avatarUrl: String = "", val imageUrls: List<String> = emptyList()) {
    val isReply: Boolean get() = parentId > 0
    companion object { fun parse(o: JSONObject?) = SocialComment(J.int(o,"id"), J.int(o,"postId"), J.str(o,"uid"), J.int(o,"parentId"), J.str(o,"text"), J.int(o,"created"), J.int(o,"likeCount"), J.bool(o,"liked"), J.str(o,"name"), J.str(o,"avatar"), J.int(o,"floor"), J.str(o,"avatarUrl"), J.stringList(J.arr(o,"imageUrls"))) }
}
/** 社区帖子内发起的投票（/api/posts/feed 中 post.poll）。
 *  注意：本文件已有一个 PollData（/api/poll 长轮询消息），故命名为 PostPoll 避免冲突。 */
data class PostPoll(
    val question: String = "",
    val options: List<String> = emptyList(),
    val multiple: Boolean = false,
    val closeAt: Int = 0,
    val counts: List<Int> = emptyList(),
    val total: Int = 0,
    val mine: List<Int> = emptyList()
) {
    companion object {
        private fun intList(a: JSONArray): List<Int> = (0 until a.length()).mapNotNull {
            when (val v = a.opt(it)) {
                is Number -> v.toInt()
                is String -> v.toIntOrNull()
                else -> null
            }
        }
        /** 容错解析：字段缺失/类型异常都走 J 工具给默认值。null 表示该帖子没有投票。 */
        fun parse(o: JSONObject?): PostPoll? {
            if (o == null) return null
            return PostPoll(
                question = J.str(o, "question"),
                options = J.stringList(J.arr(o, "options")),
                multiple = J.bool(o, "multiple"),
                closeAt = J.int(o, "closeAt"),
                counts = intList(J.arr(o, "counts")),
                total = J.int(o, "total"),
                mine = intList(J.arr(o, "mine"))
            )
        }
    }
}
data class SocialPost(val id: Int, val uid: String, val text: String, val images: List<String>, val created: Int,
                      val likeCount: Int, val liked: Boolean, val name: String, val avatar: String,
                      val comments: List<SocialComment>,
                      val imageUrls: List<String> = emptyList(), val avatarUrl: String = "", val commentCount: Int = 0,
                      val videoUrls: List<String> = emptyList(), val videoThumbUrls: List<String> = emptyList(),
                      val poll: PostPoll? = null) {
    companion object { fun parse(o: JSONObject?) = SocialPost(
        J.int(o,"id"), J.str(o,"uid"), J.str(o,"text"),
        J.stringList(J.arr(o,"images")), J.int(o,"created"), J.int(o,"likeCount"), J.bool(o,"liked"),
        J.str(o,"name"), J.str(o,"avatar"),
        J.arr(o,"comments").let { a -> (0 until a.length()).map { SocialComment.parse(a.optJSONObject(it)) } },
        J.stringList(J.arr(o,"imageUrls")), J.str(o,"avatarUrl"), J.int(o,"commentCount"),
        J.stringList(J.arr(o,"videoUrls")),
        J.stringList(J.arr(o,"videoThumbUrls")),
        try { PostPoll.parse(o?.optJSONObject("poll")) } catch (_: Exception) { null }) }
}
data class SocialConversation(val id: Int, val peerUid: String, val peerName: String, val peerAvatar: String,
                              val updated: Int, val unread: Int, val lastText: String, val lastImage: String,
                              val kind: String? = null, val groupId: Int = 0, val memberCount: Int = 0) {
    val isGroup: Boolean get() = kind == "group" || peerUid.startsWith("grp_")
    companion object { fun parse(o: JSONObject?) = SocialConversation(
        J.int(o,"id"), J.str(o,"peerUid"), J.str(o,"peerName"), J.str(o,"peerAvatar"),
        J.int(o,"updated"), J.int(o,"unread"), J.str(o,"lastText"), J.str(o,"lastImage"),
        if (o?.has("kind") == true && !o.isNull("kind")) J.str(o,"kind") else null,
        J.int(o,"groupId"), J.int(o,"memberCount")) }
}
data class SocialMessage(val id: Int, val convId: Int, val senderUid: String, val text: String, val image: String,
                         val created: Int, val mine: Boolean, val senderAvatar: String, val read: Boolean,
                         val voice: String = "", val voiceMs: Int = 0,
                         val fileName: String = "", val file: String = "",
                         val recalled: Boolean = false, val groupId: Int = 0, val kind: String = "") {
    companion object { fun parse(o: JSONObject?) = SocialMessage(
        J.int(o,"id"), J.int(o,"convId"), J.str(o,"senderUid"), J.str(o,"text"), J.str(o,"image"),
        J.int(o,"created"), J.bool(o,"mine"), J.str(o,"senderAvatar"), J.bool(o,"read"),
        J.str(o,"voice"), J.int(o,"voiceMs"), J.str(o,"fileName"), J.str(o,"file"),
        J.bool(o,"recalled"), J.int(o,"groupId"), J.str(o,"kind")) }
}

// MARK: - 群聊 / 正在输入
data class GroupInfo(val id: Int, val name: String, val ownerUid: String, val avatar: String) {
    companion object { fun parse(o: JSONObject?) = GroupInfo(J.int(o,"id"), J.str(o,"name"), J.str(o,"ownerUid"), J.str(o,"avatar")) }
}
data class GroupMember(val uid: String, val name: String, val avatar: String, val isOwner: Boolean) {
    companion object { fun parse(o: JSONObject?) = GroupMember(J.str(o,"uid"), J.str(o,"name"), J.str(o,"avatar"), J.bool(o,"isOwner")) }
}
data class GroupMembers(val group: GroupInfo, val members: List<GroupMember>) {
    companion object { fun parse(o: JSONObject?) = GroupMembers(
        GroupInfo.parse(o?.optJSONObject("group")),
        J.arr(o, "members").let { a -> (0 until a.length()).map { GroupMember.parse(a.optJSONObject(it)) } }) }
}
/** /api/poll 的完整数据：私聊新消息、群聊新消息、各会话正在输入者。 */
data class PollData(val messages: List<SocialMessage>,
                    val groupMessages: List<SocialMessage>,
                    val typing: Map<String, List<String>>)
data class SocialProfile(val uid: String, val name: String, val nick: String, val avatar: String) {
    companion object { fun parse(o: JSONObject?) = SocialProfile(J.str(o,"uid"), J.str(o,"name"), J.str(o,"nick"), J.str(o,"avatar")) }
}

data class Donor(val name: String, val seal: String, val hue: Double, val sat: Double, val light: Double)

// MARK: - 玩家档案（服务端代理 /api/player_archive，已脱敏）
data class ArchiveMatch(val mode: String, val rank: Int, val kills: Int, val damage: Int,
                        val chiji: Int, val ts: String) {
    companion object { fun parse(o: JSONObject?) = ArchiveMatch(
        J.str(o,"mode"), J.int(o,"rank"), J.int(o,"kills"), J.int(o,"damage"),
        J.int(o,"chiji"), J.str(o,"ts")) }
}
data class ArchiveTx(val kind: String, val delta: Long, val balance: Long, val ts: String) {
    companion object { fun parse(o: JSONObject?) = ArchiveTx(J.str(o,"kind"), J.long(o,"delta"), J.long(o,"balance"), J.str(o,"ts")) }
}
data class ArchiveChar(val name: String, val state: String, val date: String, val level: Int, val honour: Int) {
    companion object { fun parse(o: JSONObject?) = ArchiveChar(J.str(o,"name"), J.str(o,"state"), J.str(o,"date"), J.int(o,"level"), J.int(o,"honour")) }
}

/** 游戏个人数据：服务端从存档 personalData 解析后放在档案响应的 gameData 字段。 */
data class GameData(
    val rankScore: Int = 0, val rankTier: String = "", val rankProgress: Int = 0,
    val matches: Int = 0, val wins: Int = 0, val kills: Int = 0, val deaths: Int = 0,
    val damage: Int = 0, val bestKills: Int = 0, val revives: Int = 0, val healing: Int = 0,
    val winRate: Double = 0.0, val kdRatio: Double = 0.0
) {
    /** 老玩家可能没有存档数据，全空时不对外展示卡片。 */
    val hasData: Boolean get() = rankTier.isNotBlank() || matches > 0 || kills > 0 || damage > 0 || wins > 0
    companion object {
        /** null 表示接口未返回 gameData 字段（或字段不是对象）。 */
        fun parse(o: JSONObject?): GameData? {
            if (o == null) return null
            return GameData(
                rankScore = J.int(o, "rankScore"), rankTier = J.str(o, "rankTier"),
                rankProgress = J.int(o, "rankProgress"), matches = J.int(o, "matches"),
                wins = J.int(o, "wins"), kills = J.int(o, "kills"), deaths = J.int(o, "deaths"),
                damage = J.int(o, "damage"), bestKills = J.int(o, "bestKills"),
                revives = J.int(o, "revives"), healing = J.int(o, "healing"),
                winRate = J.double(o, "winRate"), kdRatio = J.double(o, "kdRatio")
            )
        }
    }
}
data class PlayerArchive(
    val uid: String, val name: String, val nick: String,
    val money: Long, val diamond: Long, val vipLv: Int, val pay: Long, val crown: Long,
    val chars: Int, val equips: Int, val inviteCount: Int, val lastLogin: String, val createdAt: String,
    val matches: List<ArchiveMatch>, val tx: List<ArchiveTx>, val charsDetail: List<ArchiveChar>,
    val gameData: GameData? = null
) {
    companion object {
        fun parse(o: JSONObject?): PlayerArchive {
            val p = o?.optJSONObject("profile")
            val a = o?.optJSONObject("account")
            return PlayerArchive(
                uid = J.str(o, "uid"), name = J.str(a, "name"), nick = J.str(p, "nick"),
                money = J.long(p, "money"), diamond = J.long(p, "diamond"), vipLv = J.int(p, "vipLv"),
                pay = J.long(p, "pay"), crown = J.long(p, "crown"),
                chars = J.int(p, "chars"), equips = J.int(p, "equips"),
                inviteCount = J.int(o, "invite_count"),
                lastLogin = J.str(a, "last_login"), createdAt = J.str(a, "created_at"),
                matches = J.arr(o, "match").let { arr -> (0 until arr.length()).map { ArchiveMatch.parse(arr.optJSONObject(it)) } },
                tx = J.arr(o, "tx").let { arr -> (0 until arr.length()).map { ArchiveTx.parse(arr.optJSONObject(it)) } },
                charsDetail = J.arr(o, "chars_detail").let { arr -> (0 until arr.length()).map { ArchiveChar.parse(arr.optJSONObject(it)) } },
                gameData = GameData.parse(o?.optJSONObject("gameData"))
            )
        }
    }
}
