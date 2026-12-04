package com.kos.zss.lite.api;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/** 全部数据模型，移植自原版 Models.kt */
public final class Models {
    private Models() {}

    public static class OnlineInfo {
        public int total, lobby, waiting, ingame;
        static OnlineInfo parse(JSONObject o) {
            OnlineInfo x = new OnlineInfo();
            x.total = J.intOf(o, "total"); x.lobby = J.intOf(o, "lobby");
            x.waiting = J.intOf(o, "waiting"); x.ingame = J.intOf(o, "ingame");
            return x;
        }
    }
    public static class Player {
        public String uid, name, state, mode, modeCN, room;
        public int idle;
        static Player parse(JSONObject o) {
            Player x = new Player();
            x.uid = J.str(o, "uid"); x.name = J.str(o, "name"); x.state = J.str(o, "state");
            x.mode = J.str(o, "mode"); x.modeCN = J.str(o, "mode_cn"); x.room = J.str(o, "room");
            x.idle = J.intOf(o, "idle"); return x;
        }
    }
    public static class ModeNow {
        public String mode, modeCN; public int count; public double pct;
        static ModeNow parse(JSONObject o) {
            ModeNow x = new ModeNow();
            x.mode = J.str(o, "mode"); x.modeCN = J.str(o, "mode_cn");
            x.count = J.intOf(o, "count"); x.pct = J.doubleOf(o, "pct"); return x;
        }
    }
    public static class PreferMode {
        public String mode, modeCN; public int joins, seconds, minutes; public double pct, pctSecs;
        static PreferMode parse(JSONObject o) {
            PreferMode x = new PreferMode();
            x.mode = J.str(o, "mode"); x.modeCN = J.str(o, "mode_cn");
            x.joins = J.intOf(o, "joins"); x.seconds = J.intOf(o, "seconds"); x.minutes = J.intOf(o, "minutes");
            x.pct = J.doubleOf(o, "pct"); x.pctSecs = J.doubleOf(o, "pct_secs"); return x;
        }
    }
    public static class Prefer24h {
        public List<PreferMode> modes = new ArrayList<>();
        public String best; public int samples, totalJoins, totalMinutes;
        static Prefer24h parse(JSONObject o) {
            Prefer24h x = new Prefer24h();
            JSONArray a = J.arr(o, "modes");
            for (int i = 0; i < a.length(); i++) x.modes.add(PreferMode.parse(a.optJSONObject(i)));
            x.best = J.str(o, "best"); x.samples = J.intOf(o, "samples");
            x.totalJoins = J.intOf(o, "total_joins"); x.totalMinutes = J.intOf(o, "total_minutes");
            return x;
        }
    }
    public static class DAU {
        public int today, yesterday; public String todayDate, yesterdayDate;
        static DAU parse(JSONObject o) {
            DAU x = new DAU();
            x.today = J.intOf(o, "today"); x.yesterday = J.intOf(o, "yesterday");
            x.todayDate = J.str(o, "today_date"); x.yesterdayDate = J.str(o, "yesterday_date"); return x;
        }
    }
    public static class Trend {
        public List<List<Integer>> today = new ArrayList<>(), yesterday = new ArrayList<>();
        public Integer peakToday;
        private static List<List<Integer>> pairs(JSONArray a) {
            List<List<Integer>> out = new ArrayList<>();
            for (int i = 0; i < a.length(); i++) {
                JSONArray inner = a.optJSONArray(i);
                if (inner == null) continue;
                List<Integer> row = new ArrayList<>();
                for (int j = 0; j < inner.length(); j++) {
                    Object v = inner.opt(j);
                    if (v instanceof Number) row.add(((Number) v).intValue());
                }
                out.add(row);
            }
            return out;
        }
        static Trend parse(JSONObject o) {
            Trend x = new Trend();
            x.today = pairs(J.arr(o, "today")); x.yesterday = pairs(J.arr(o, "yesterday"));
            x.peakToday = (o != null && o.has("peak_today")) ? J.intOf(o, "peak_today") : null;
            return x;
        }
    }
    public static class StatsResponse {
        public double ts; public String iso; public OnlineInfo online;
        public List<Player> players = new ArrayList<>();
        public List<ModeNow> modesNow = new ArrayList<>();
        public Prefer24h prefer24h; public DAU dau; public Trend trend; public String statsFile;
        public static StatsResponse parse(String root) {
            JSONObject o = J.obj(root);
            StatsResponse x = new StatsResponse();
            x.ts = J.doubleOf(o, "ts"); x.iso = J.str(o, "iso");
            x.online = OnlineInfo.parse(o.optJSONObject("online"));
            JSONArray pa = J.arr(o, "players");
            for (int i = 0; i < pa.length(); i++) x.players.add(Player.parse(pa.optJSONObject(i)));
            JSONArray ma = J.arr(o, "modes_now");
            for (int i = 0; i < ma.length(); i++) x.modesNow.add(ModeNow.parse(ma.optJSONObject(i)));
            x.prefer24h = Prefer24h.parse(o.optJSONObject("prefer_24h"));
            x.dau = DAU.parse(o.optJSONObject("dau"));
            x.trend = Trend.parse(o.optJSONObject("trend"));
            x.statsFile = J.str(o, "stats_file");
            return x;
        }
    }

    public static class LoginResponse {
        public String token; public Integer ttlSecs;
        public LoginResponse(String token, Integer ttlSecs) { this.token = token; this.ttlSecs = ttlSecs; }
    }
    public static class RankRow {
        public Integer rank; public String uid, name; public Double value;
        public Integer lv, players; public Double crowns;
        static RankRow parse(JSONObject o) {
            RankRow x = new RankRow();
            if (o != null && o.has("rank")) x.rank = J.intOf(o, "rank");
            x.uid = J.str(o, "uid"); x.name = J.str(o, "name");
            if (o != null && o.has("value")) x.value = J.doubleOf(o, "value");
            if (o != null && o.has("lv")) x.lv = J.intOf(o, "lv");
            if (o != null && o.has("players")) x.players = J.intOf(o, "players");
            if (o != null && o.has("crowns")) x.crowns = J.doubleOf(o, "crowns");
            return x;
        }
    }
    public static class RankResponse {
        public String board, cn; public List<RankRow> rows = new ArrayList<>();
        public static RankResponse parse(String root) {
            JSONObject o = J.obj(root);
            RankResponse x = new RankResponse();
            x.board = J.str(o, "board"); x.cn = J.str(o, "cn");
            JSONArray a = J.arr(o, "rows");
            for (int i = 0; i < a.length(); i++) x.rows.add(RankRow.parse(a.optJSONObject(i)));
            return x;
        }
    }
    public static class ProfileResponse {
        public String uid, name, nick, club, status, createdAt, lastLogin;
        public int inviteCount; public String inviteStatus;
        public boolean emailBound; public String emailMasked;
        public double diamond, money, crown, pay;
        public boolean isNormal() { return "1".equals(status); }
        public int inviteDone() { int n = 0; for (char c : inviteStatus.toCharArray()) if (c == '1') n++; return n; }
        public String displayName() { return !nick.isEmpty() ? nick : (!name.isEmpty() ? name : "玩家"); }
        public static ProfileResponse parse(String root) {
            JSONObject o = J.obj(root);
            ProfileResponse x = new ProfileResponse();
            x.uid = J.str(o, "uid"); x.name = J.str(o, "name"); x.nick = J.str(o, "nick");
            x.club = J.str(o, "club"); x.status = J.str(o, "status");
            x.createdAt = J.str(o, "created_at"); x.lastLogin = J.str(o, "last_login");
            x.inviteCount = J.intOf(o, "invite_count"); x.inviteStatus = J.str(o, "invite_status");
            x.emailBound = J.bool(o, "email_bound"); x.emailMasked = J.str(o, "email_masked");
            x.diamond = J.doubleOf(o, "diamond"); x.money = J.doubleOf(o, "money");
            x.crown = J.doubleOf(o, "crown"); x.pay = J.doubleOf(o, "pay");
            return x;
        }
    }

    /** 玩家游戏数据：/api/player_archive 的 data.player.gameData，缺字段走默认值 */
    public static class GameData {
        public int rankScore;
        public String rankTier = "";
        public int rankProgress;
        public int matches;
        public int wins;
        public int kills;
        public int deaths;
        public int damage;
        public int bestKills;
        public int revives;
        public int healing;
        public double winRate;
        public double kdRatio;

        static GameData parse(JSONObject o) {
            GameData x = new GameData();
            if (o == null) return x;
            x.rankScore = J.intOf(o, "rankScore");
            x.rankTier = J.str(o, "rankTier");
            x.rankProgress = J.intOf(o, "rankProgress");
            x.matches = J.intOf(o, "matches");
            x.wins = J.intOf(o, "wins");
            x.kills = J.intOf(o, "kills");
            x.deaths = J.intOf(o, "deaths");
            x.damage = J.intOf(o, "damage");
            x.bestKills = J.intOf(o, "bestKills");
            x.revives = J.intOf(o, "revives");
            x.healing = J.intOf(o, "healing");
            x.winRate = J.doubleOf(o, "winRate");
            x.kdRatio = J.doubleOf(o, "kdRatio");
            return x;
        }
    }

    /** 玩家档案：/api/player_archive 的 data.player，gameData 缺失时为 null */
    public static class PlayerArchive {
        public GameData gameData;

        static PlayerArchive parse(JSONObject o) {
            PlayerArchive x = new PlayerArchive();
            if (o == null) return x;
            JSONObject gd = o.optJSONObject("gameData");
            if (gd != null) x.gameData = GameData.parse(gd);
            return x;
        }

        public static PlayerArchive parse(String root) {
            return parse(J.obj(root));
        }
    }

    public static class SocialComment {
        public int id, postId, parentId, created, likeCount, floor;
        public String uid, text, name, avatar; public boolean liked;
        public String avatarUrl = "";
        public List<String> imageUrls = new ArrayList<>();
        public boolean isReply() { return parentId > 0; }
        static SocialComment parse(JSONObject o) {
            SocialComment x = new SocialComment();
            x.id = J.intOf(o, "id"); x.postId = J.intOf(o, "postId"); x.uid = J.str(o, "uid");
            x.parentId = J.intOf(o, "parentId"); x.text = J.str(o, "text"); x.created = J.intOf(o, "created");
            x.likeCount = J.intOf(o, "likeCount"); x.liked = J.bool(o, "liked");
            x.name = J.str(o, "name"); x.avatar = J.str(o, "avatar");
            x.floor = J.intOf(o, "floor"); x.avatarUrl = J.str(o, "avatarUrl");
            x.imageUrls = J.stringList(J.arr(o, "imageUrls")); return x;
        }
    }
    /** 帖子投票数据：feed / 个人动态页的 poll 字段，缺字段时全部走默认值 */
    public static class PollData {
        public String question = "";
        public List<String> options = new ArrayList<>();
        public boolean multiple;
        public long closeAt;
        public List<Integer> counts = new ArrayList<>();
        public int total;
        public List<Integer> mine = new ArrayList<>();
        static PollData parse(JSONObject o) {
            PollData x = new PollData();
            if (o == null) return x;
            x.question = J.str(o, "question");
            x.options = J.stringList(J.arr(o, "options"));
            x.multiple = J.bool(o, "multiple");
            x.closeAt = J.longOf(o, "closeAt");
            x.counts = J.intList(J.arr(o, "counts"));
            x.total = J.intOf(o, "total");
            x.mine = J.intList(J.arr(o, "mine"));
            return x;
        }
        public int countAt(int i) { return i >= 0 && i < counts.size() ? counts.get(i) : 0; }
        public boolean isMine(int i) { return mine.contains(i); }
        public boolean closed() { return closeAt > 0 && System.currentTimeMillis() / 1000 > closeAt; }
    }
    public static class SocialPost {
        public int id, created, likeCount, commentCount;
        public String uid, text, name, avatar; public boolean liked;
        public List<String> images = new ArrayList<>();       // 旧：base64（个人动态页用）
        public List<String> imageUrls = new ArrayList<>();    // 新：feed 图片 URL
        public String avatarUrl = "";                          // 新：feed 头像 URL
        public List<String> videoUrls = new ArrayList<>();    // 视频 URL（拼 https://mctop.top/zss 前缀）
        public List<String> videoThumbUrls = new ArrayList<>();// 视频封面 jpg URL（与 videoUrls 一一对应）
        public PollData poll;                                  // 投票（无投票为 null）
        public List<SocialComment> comments = new ArrayList<>();
        static SocialPost parse(JSONObject o) {
            SocialPost x = new SocialPost();
            x.id = J.intOf(o, "id"); x.uid = J.str(o, "uid"); x.text = J.str(o, "text");
            x.images = J.stringList(J.arr(o, "images")); x.created = J.intOf(o, "created");
            x.likeCount = J.intOf(o, "likeCount"); x.liked = J.bool(o, "liked");
            x.name = J.str(o, "name"); x.avatar = J.str(o, "avatar");
            x.imageUrls = J.stringList(J.arr(o, "imageUrls"));
            x.avatarUrl = J.str(o, "avatarUrl");
            x.videoUrls = J.stringList(J.arr(o, "videoUrls"));
            x.videoThumbUrls = J.stringList(J.arr(o, "videoThumbUrls"));
            if (o != null) {
                JSONObject po = o.optJSONObject("poll");
                if (po != null) x.poll = PollData.parse(po);
            }
            x.commentCount = J.intOf(o, "commentCount");
            JSONArray ca = J.arr(o, "comments");
            for (int i = 0; i < ca.length(); i++) x.comments.add(SocialComment.parse(ca.optJSONObject(i)));
            if (x.commentCount == 0 && !x.comments.isEmpty()) x.commentCount = x.comments.size();
            return x;
        }
    }
    public static class SocialConversation {
        public int id, updated, unread; public String peerUid, peerName, peerAvatar, lastText, lastImage;
        // 群聊新增：kind="group" 表示群会话；groupId 为群数字 id；memberCount 为成员数
        public String kind = ""; public int groupId; public int memberCount;
        static SocialConversation parse(JSONObject o) {
            SocialConversation x = new SocialConversation();
            x.id = J.intOf(o, "id"); x.peerUid = J.str(o, "peerUid"); x.peerName = J.str(o, "peerName");
            x.peerAvatar = J.str(o, "peerAvatar"); x.updated = J.intOf(o, "updated");
            x.unread = J.intOf(o, "unread"); x.lastText = J.str(o, "lastText"); x.lastImage = J.str(o, "lastImage");
            x.kind = J.str(o, "kind"); x.groupId = J.intOf(o, "groupId"); x.memberCount = J.intOf(o, "memberCount");
            return x;
        }
    }
    public static class SocialMessage {
        public int id, convId, created, voiceMs; public String senderUid, text, image, senderAvatar, voice;
        public String fileName = "", file = ""; // 真文件：文件名 + base64（无文件为 ""）
        public boolean mine, read;
        // 撤回标记（缺省 false，兼容老服务端）
        public boolean recalled;
        // 群聊消息：groupId + kind="group"（私聊消息这些字段为空/0）
        public int groupId; public String kind = "";
        static SocialMessage parse(JSONObject o) {
            SocialMessage x = new SocialMessage();
            x.id = J.intOf(o, "id"); x.convId = J.intOf(o, "convId"); x.senderUid = J.str(o, "senderUid");
            x.text = J.str(o, "text"); x.image = J.str(o, "image"); x.created = J.intOf(o, "created");
            x.mine = J.bool(o, "mine"); x.senderAvatar = J.str(o, "senderAvatar"); x.read = J.bool(o, "read");
            x.voice = J.str(o, "voice"); x.voiceMs = J.intOf(o, "voiceMs");
            x.fileName = J.str(o, "fileName"); x.file = J.str(o, "file");
            x.recalled = J.bool(o, "recalled");
            x.groupId = J.intOf(o, "groupId"); x.kind = J.str(o, "kind");
            return x;
        }
    }
    public static class SocialProfile {
        public String uid, name, nick, avatar;
        public long lastActive; // 服务端真实活跃时间（Unix 秒）
        static SocialProfile parse(JSONObject o) {
            SocialProfile x = new SocialProfile();
            x.uid = J.str(o, "uid"); x.name = J.str(o, "name"); x.nick = J.str(o, "nick"); x.avatar = J.str(o, "avatar");
            x.lastActive = J.longOf(o, "lastActive");
            return x;
        }
    }

    // ================= 群聊 / 正在输入 =================
    public static class GroupInfo {
        public int id; public String name = "", ownerUid = "", avatar = "";
        static GroupInfo parse(JSONObject o) {
            GroupInfo x = new GroupInfo();
            if (o == null) return x;
            x.id = J.intOf(o, "id"); x.name = J.str(o, "name");
            x.ownerUid = J.str(o, "ownerUid"); x.avatar = J.str(o, "avatar");
            return x;
        }
    }
    public static class GroupMember {
        public String uid = "", name = "", avatar = ""; public boolean isOwner;
        static GroupMember parse(JSONObject o) {
            GroupMember x = new GroupMember();
            if (o == null) return x;
            x.uid = J.str(o, "uid"); x.name = J.str(o, "name"); x.avatar = J.str(o, "avatar");
            x.isOwner = J.bool(o, "isOwner");
            return x;
        }
    }
    public static class GroupDetail {
        public GroupInfo group = new GroupInfo();
        public List<GroupMember> members = new ArrayList<>();
        static GroupDetail parse(JSONObject o) {
            GroupDetail x = new GroupDetail();
            if (o == null) return x;
            x.group = GroupInfo.parse(o.optJSONObject("group"));
            JSONArray a = J.arr(o, "members");
            for (int i = 0; i < a.length(); i++) x.members.add(GroupMember.parse(a.optJSONObject(i)));
            return x;
        }
    }
    /** 群消息拉取结果：messages + typing 字典 */
    public static class GroupMessagesResult {
        public List<SocialMessage> messages = new ArrayList<>();
        public Map<String, List<String>> typing = new HashMap<>();
        static GroupMessagesResult parse(JSONObject o) {
            GroupMessagesResult x = new GroupMessagesResult();
            if (o == null) return x;
            JSONArray a = J.arr(o, "messages");
            for (int i = 0; i < a.length(); i++) {
                JSONObject mo = a.optJSONObject(i);
                if (mo != null) x.messages.add(SocialMessage.parse(mo));
            }
            x.typing = parseTyping(o.optJSONObject("typing"));
            return x;
        }
    }
    /** /api/poll 完整结果：私聊新消息 + 群新消息 + 正在输入字典 */
    public static class PollResult {
        public List<SocialMessage> messages = new ArrayList<>();
        public List<SocialMessage> groupMessages = new ArrayList<>();
        public Map<String, List<String>> typing = new HashMap<>();
        static PollResult parse(JSONObject o) {
            PollResult x = new PollResult();
            if (o == null) return x;
            JSONArray msgs = J.arr(o, "messages");
            for (int i = 0; i < msgs.length(); i++) {
                JSONObject mo = msgs.optJSONObject(i);
                if (mo != null) x.messages.add(SocialMessage.parse(mo));
            }
            JSONArray gmsgs = J.arr(o, "groupMessages");
            for (int i = 0; i < gmsgs.length(); i++) {
                JSONObject mo = gmsgs.optJSONObject(i);
                if (mo != null) x.groupMessages.add(SocialMessage.parse(mo));
            }
            x.typing = parseTyping(o.optJSONObject("typing"));
            return x;
        }
    }
    /** typing = {target:[uid,...]}；私聊 target=对方 uid，群聊 target="grp_"+groupId */
    public static Map<String, List<String>> parseTyping(JSONObject o) {
        Map<String, List<String>> out = new HashMap<>();
        if (o == null) return out;
        Iterator<String> it = o.keys();
        while (it.hasNext()) {
            String k = it.next();
            Object v = o.opt(k);
            List<String> uids = new ArrayList<>();
            if (v instanceof org.json.JSONArray) {
                JSONArray a = (JSONArray) v;
                for (int i = 0; i < a.length(); i++) {
                    Object el = a.opt(i);
                    if (el instanceof String) uids.add((String) el);
                    else if (el instanceof Number) uids.add(String.valueOf(el));
                }
            }
            out.put(k, uids);
        }
        return out;
    }
}
