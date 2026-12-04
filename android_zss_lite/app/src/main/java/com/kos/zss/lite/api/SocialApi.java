package com.kos.zss.lite.api;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

/** 社交服务 API — https://mctop.top/zss */
public final class SocialApi {
    private SocialApi() {}
    private static final String BASE = "https://mctop.top/zss";
    private static String enc(String s) throws java.io.UnsupportedEncodingException { return URLEncoder.encode(s, "UTF-8"); }

    private static String request(String url, String method, String body) throws ApiException {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setRequestMethod(method);
            conn.setInstanceFollowRedirects(true);
            if ("POST".equals(method)) {
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                OutputStream os = conn.getOutputStream();
                try { os.write((body == null ? "{}" : body).getBytes("UTF-8")); } finally { os.close(); }
            }
            int code = conn.getResponseCode();
            InputStream is = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
            String raw = readAll(is);
            if (code >= 400) throw new ApiException("HTTP" + code, "服务器返回 " + code);
            return raw;
        } catch (ApiException ae) { throw ae; }
        catch (Exception e) { throw new ApiException("E_NET", "网络错误：" + e.getMessage()); }
        finally { if (conn != null) conn.disconnect(); }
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

    private static String get(String path, java.util.Map<String, String> params) throws ApiException {
        try {
            StringBuilder q = new StringBuilder();
            if (params != null) for (java.util.Map.Entry<String, String> p : params.entrySet()) {
                if (q.length() > 0) q.append('&');
                q.append(enc(p.getKey())).append('=').append(enc(p.getValue()));
            }
            String url = q.length() == 0 ? BASE + path : BASE + path + "?" + q;
            return request(url, "GET", null);
        } catch (java.io.UnsupportedEncodingException ue) { throw new ApiException("E_ENC", "编码错误"); }
    }
    private static String post(String path, JSONObject body) throws ApiException {
        return request(BASE + path, "POST", body.toString());
    }

    private static <T> T envelope(String raw, Parser<T> parser) throws ApiException {
        JSONObject o = J.obj(raw);
        if (!J.bool(o, "ok")) {
            String code = J.str(o, "code");
            if ("E_AUTH".equals(code) || "E_TOKEN".equals(code)) throw new ApiException("E_AUTH", "登录已失效");
            String msg = J.str(o, "msg");
            throw new ApiException(code, msg.isEmpty() ? "请求失败" : msg);
        }
        JSONObject d = o.optJSONObject("data");
        return parser.parse(d != null ? d : new JSONObject());
    }
    private interface Parser<T> { T parse(JSONObject o); }

    public static Models.SocialProfile getProfile(String uid) throws ApiException {
        java.util.Map<String, String> p = new java.util.HashMap<>();
        p.put("uid", uid);
        return envelope(get("/api/profile", p), new Parser<Models.SocialProfile>() {
            public Models.SocialProfile parse(JSONObject o) {
                Models.SocialProfile x = new Models.SocialProfile();
                x.uid = J.str(o, "uid"); x.name = J.str(o, "name"); x.nick = J.str(o, "nick"); x.avatar = J.str(o, "avatar");
                x.lastActive = J.longOf(o, "lastActive");
                return x;
            }
        });
    }
    public static void ensurePeer(String uid, String nick, String avatar) {
        if (uid == null || uid.isEmpty() || ((nick == null || nick.isEmpty()) && (avatar == null || avatar.isEmpty()))) return;
        try {
            JSONObject b = new JSONObject();
            b.put("uid", uid); b.put("nick", nick == null ? "" : nick); b.put("avatar", avatar == null ? "" : avatar);
            post("/api/profile_ensure", b);
        } catch (Exception ignored) {}
    }
    public static void saveProfile(String uid, String name, String nick, String avatarB64) throws ApiException {
        try {
            JSONObject b = new JSONObject();
            b.put("uid", uid); b.put("name", name); b.put("nick", nick); b.put("avatar", avatarB64);
            post("/api/profile", b);
        } catch (org.json.JSONException je) { throw new ApiException("E_JSON", "数据错误"); }
    }

    public static java.util.List<Models.SocialPost> fetchPosts(String uid, String viewer) throws ApiException {
        java.util.Map<String, String> p = new java.util.HashMap<>();
        p.put("uid", uid); p.put("viewer", viewer);
        return envelope(get("/api/posts", p), new Parser<java.util.List<Models.SocialPost>>() {
            public java.util.List<Models.SocialPost> parse(JSONObject o) {
                java.util.List<Models.SocialPost> out = new java.util.ArrayList<>();
                JSONArray a = J.arr(o, "posts");
                for (int i = 0; i < a.length(); i++) {
                    JSONObject po = a.optJSONObject(i);
                    // 复用 Models 内 parse（包内可见改 public 需要，这里直接手动构造）
                    out.add(parsePost(po));
                }
                return out;
            }
        });
    }
    // Models.SocialPost.parse 是包内可见，这里同包可直接调用
    private static Models.SocialPost parsePost(JSONObject o) {
        Models.SocialPost x = new Models.SocialPost();
        if (o == null) return x;
        x.id = J.intOf(o, "id"); x.uid = J.str(o, "uid"); x.text = J.str(o, "text");
        x.images = J.stringList(J.arr(o, "images")); x.created = J.intOf(o, "created");
        x.likeCount = J.intOf(o, "likeCount"); x.liked = J.bool(o, "liked");
        x.name = J.str(o, "name"); x.avatar = J.str(o, "avatar");
        x.videoUrls = J.stringList(J.arr(o, "videoUrls"));
        x.videoThumbUrls = J.stringList(J.arr(o, "videoThumbUrls"));
        JSONObject po = o.optJSONObject("poll");
        if (po != null) x.poll = Models.PollData.parse(po);
        JSONArray ca = J.arr(o, "comments");
        for (int i = 0; i < ca.length(); i++) {
            JSONObject co = ca.optJSONObject(i);
            if (co == null) continue;
            Models.SocialComment c = new Models.SocialComment();
            c.id = J.intOf(co, "id"); c.postId = J.intOf(co, "postId"); c.uid = J.str(co, "uid");
            c.parentId = J.intOf(co, "parentId"); c.text = J.str(co, "text"); c.created = J.intOf(co, "created");
            c.likeCount = J.intOf(co, "likeCount"); c.liked = J.bool(co, "liked");
            c.name = J.str(co, "name"); c.avatar = J.str(co, "avatar");
            x.comments.add(c);
        }
        return x;
    }

    /** 全局动态流（社区首页/推荐）：返回所有人动态，按时间倒序 */
    public static java.util.List<Models.SocialPost> fetchFeed(String viewer, int limit) throws ApiException {
        java.util.Map<String, String> p = new java.util.HashMap<>();
        p.put("viewer", viewer == null ? "" : viewer);
        p.put("limit", String.valueOf(limit > 0 ? limit : 30));
        return envelope(get("/api/posts/feed", p), new Parser<java.util.List<Models.SocialPost>>() {
            public java.util.List<Models.SocialPost> parse(JSONObject o) {
                java.util.List<Models.SocialPost> out = new java.util.ArrayList<>();
                JSONArray a = J.arr(o, "posts");
                for (int i = 0; i < a.length(); i++) {
                    Models.SocialPost m = Models.SocialPost.parse(a.optJSONObject(i));
                    if (m != null) out.add(m);
                }
                return out;
            }
        });
    }

    public static void addPost(String uid, String text, java.util.List<String> images, String nick, String avatar) throws ApiException {
        addPost(uid, text, images, nick, avatar, null, null);
    }
    /** 发帖：videos 为 base64 视频列表（可不传），poll 为投票对象（可不传） */
    public static void addPost(String uid, String text, java.util.List<String> images, String nick, String avatar,
                               java.util.List<String> videos, JSONObject poll) throws ApiException {
        try {
            JSONObject b = new JSONObject();
            b.put("uid", uid); b.put("text", text); b.put("images", new JSONArray(images));
            b.put("nick", nick); b.put("avatar", avatar);
            b.put("videos", videos == null ? new JSONArray() : new JSONArray(videos));
            if (poll != null) b.put("poll", poll);
            post("/api/posts", b);
        } catch (org.json.JSONException je) { throw new ApiException("E_JSON", "数据错误"); }
    }
    /** 投票：options 为选项索引数组，单选传 1 个，多选传多个（重复投票覆盖旧票） */
    public static void votePoll(String uid, int postId, java.util.List<Integer> options) throws ApiException {
        try {
            JSONObject b = new JSONObject();
            b.put("uid", uid); b.put("id", postId);
            JSONArray arr = new JSONArray();
            if (options != null) for (Integer i : options) if (i != null) arr.put(i.intValue());
            b.put("options", arr);
            post("/api/poll_vote", b);
        } catch (org.json.JSONException je) { throw new ApiException("E_JSON", "数据错误"); }
    }
    public static void deletePost(String uid, int id) throws ApiException {
        try { JSONObject b = new JSONObject(); b.put("uid", uid); b.put("id", id); post("/api/posts/delete", b); }
        catch (org.json.JSONException je) { throw new ApiException("E_JSON", "数据错误"); }
    }
    /** 返回 [liked(0/1), likeCount] */
    public static int[] togglePostLike(String uid, int postId) throws ApiException {
        try {
            JSONObject b = new JSONObject(); b.put("uid", uid); b.put("postId", postId);
            return envelope(post("/api/post_like", b), new Parser<int[]>() {
                public int[] parse(JSONObject o) { return new int[]{ J.bool(o, "liked") ? 1 : 0, J.intOf(o, "likeCount") }; }
            });
        } catch (org.json.JSONException je) { throw new ApiException("E_JSON", "数据错误"); }
    }
    public static int[] toggleCommentLike(String uid, int commentId) throws ApiException {
        try {
            JSONObject b = new JSONObject(); b.put("uid", uid); b.put("commentId", commentId);
            return envelope(post("/api/comment_like", b), new Parser<int[]>() {
                public int[] parse(JSONObject o) { return new int[]{ J.bool(o, "liked") ? 1 : 0, J.intOf(o, "likeCount") }; }
            });
        } catch (org.json.JSONException je) { throw new ApiException("E_JSON", "数据错误"); }
    }
    public static void addComment(String uid, int postId, String text, int parentId, String nick, String avatar) throws ApiException {
        addComment(uid, postId, text, parentId, nick, avatar, null);
    }
    /** 评论/回复，支持图片（imageUrls 为 base64 列表） */
    public static void addComment(String uid, int postId, String text, int parentId, String nick, String avatar,
                                  java.util.List<String> imageUrls) throws ApiException {
        try {
            JSONObject b = new JSONObject();
            b.put("uid", uid); b.put("postId", postId); b.put("text", text); b.put("parentId", parentId);
            b.put("nick", nick); b.put("avatar", avatar);
            b.put("images", imageUrls == null ? new JSONArray() : new JSONArray(imageUrls));
            post("/api/comment", b);
        } catch (org.json.JSONException je) { throw new ApiException("E_JSON", "数据错误"); }
    }
    public static void deleteComment(String uid, int id) throws ApiException {
        try { JSONObject b = new JSONObject(); b.put("uid", uid); b.put("id", id); post("/api/comment/delete", b); }
        catch (org.json.JSONException je) { throw new ApiException("E_JSON", "数据错误"); }
    }

    public static java.util.List<Models.SocialConversation> fetchConversations(String uid) throws ApiException {
        java.util.Map<String, String> p = new java.util.HashMap<>(); p.put("uid", uid);
        return envelope(get("/api/conversations", p), new Parser<java.util.List<Models.SocialConversation>>() {
            public java.util.List<Models.SocialConversation> parse(JSONObject o) {
                java.util.List<Models.SocialConversation> out = new java.util.ArrayList<>();
                JSONArray a = J.arr(o, "conversations");
                for (int i = 0; i < a.length(); i++) out.add(parseConv(a.optJSONObject(i)));
                return out;
            }
        });
    }
    private static Models.SocialConversation parseConv(JSONObject o) {
        Models.SocialConversation x = new Models.SocialConversation();
        if (o == null) return x;
        x.id = J.intOf(o, "id"); x.peerUid = J.str(o, "peerUid"); x.peerName = J.str(o, "peerName");
        x.peerAvatar = J.str(o, "peerAvatar"); x.updated = J.intOf(o, "updated");
        x.unread = J.intOf(o, "unread"); x.lastText = J.str(o, "lastText"); x.lastImage = J.str(o, "lastImage");
        x.kind = J.str(o, "kind"); x.groupId = J.intOf(o, "groupId"); x.memberCount = J.intOf(o, "memberCount");
        return x;
    }
    public static java.util.List<Models.SocialMessage> fetchMessages(String uid, String peer) throws ApiException {
        java.util.Map<String, String> p = new java.util.HashMap<>(); p.put("uid", uid); p.put("peer", peer);
        return envelope(get("/api/messages", p), new Parser<java.util.List<Models.SocialMessage>>() {
            public java.util.List<Models.SocialMessage> parse(JSONObject o) {
                java.util.List<Models.SocialMessage> out = new java.util.ArrayList<>();
                JSONArray a = J.arr(o, "messages");
                for (int i = 0; i < a.length(); i++) {
                    JSONObject mo = a.optJSONObject(i);
                    if (mo == null) continue;
                    Models.SocialMessage m = new Models.SocialMessage();
                    m.id = J.intOf(mo, "id"); m.convId = J.intOf(mo, "convId"); m.senderUid = J.str(mo, "senderUid");
                    m.text = J.str(mo, "text"); m.image = J.str(mo, "image"); m.created = J.intOf(mo, "created");
                    m.mine = J.bool(mo, "mine"); m.senderAvatar = J.str(mo, "senderAvatar"); m.read = J.bool(mo, "read");
                    m.voice = J.str(mo, "voice"); m.voiceMs = J.intOf(mo, "voiceMs");
                    m.fileName = J.str(mo, "fileName"); m.file = J.str(mo, "file");
                    m.recalled = J.bool(mo, "recalled");
                    out.add(m);
                }
                return out;
            }
        });
    }
    // 增量拉取新消息（实时轮询用）：服务端只返回别人发来的、id>after 的消息，不动已读状态
    public static java.util.List<Models.SocialMessage> poll(String uid, int after) throws ApiException {
        return pollFull(uid, after).messages;
    }
    /** 完整轮询：私聊新消息 + 群新消息 + 正在输入字典 */
    public static Models.PollResult pollFull(String uid, int after) throws ApiException {
        java.util.Map<String, String> p = new java.util.HashMap<>();
        p.put("uid", uid); p.put("after", String.valueOf(after));
        return envelope(get("/api/poll", p), new Parser<Models.PollResult>() {
            public Models.PollResult parse(JSONObject o) { return Models.PollResult.parse(o); }
        });
    }
    // 标记某会话对方发来的消息为已读
    public static void markRead(String uid, String peer) throws ApiException {
        try {
            JSONObject b = new JSONObject();
            b.put("uid", uid); b.put("peer", peer);
            envelope(post("/api/chat_read", b), new Parser<Object>() { public Object parse(JSONObject o) { return null; } });
        } catch (org.json.JSONException je) { throw new ApiException("E_JSON", "数据错误"); }
    }
    public static void sendMessage(String fromUid, String toUid, String text, String image, String nick, String avatar,
                                   String peerNick, String peerAvatar) throws ApiException {
        sendMessage(fromUid, toUid, text, image, nick, avatar, peerNick, peerAvatar, "", 0, "", "");
    }
    /** 发送私聊消息，支持语音（voice 为 base64 m4a/AAC，voiceMs 为时长毫秒） */
    public static void sendMessage(String fromUid, String toUid, String text, String image, String nick, String avatar,
                                   String peerNick, String peerAvatar, String voice, int voiceMs) throws ApiException {
        sendMessage(fromUid, toUid, text, image, nick, avatar, peerNick, peerAvatar, voice, voiceMs, "", "");
    }
    /** 发送私聊消息，支持真文件（file 为文件 base64，fileName 为文件名；text/image/voice 可为空） */
    public static void sendMessage(String fromUid, String toUid, String text, String image, String nick, String avatar,
                                   String peerNick, String peerAvatar, String voice, int voiceMs,
                                   String fileName, String file) throws ApiException {
        try {
            JSONObject b = new JSONObject();
            b.put("fromUid", fromUid); b.put("toUid", toUid); b.put("text", text); b.put("image", image);
            b.put("nick", nick); b.put("avatar", avatar); b.put("peerNick", peerNick); b.put("peerAvatar", peerAvatar);
            b.put("voice", voice == null ? "" : voice); b.put("voiceMs", voiceMs > 0 ? voiceMs : 0);
            b.put("fileName", fileName == null ? "" : fileName); b.put("file", file == null ? "" : file);
            post("/api/chat_send", b);
        } catch (org.json.JSONException je) { throw new ApiException("E_JSON", "数据错误"); }
    }

    // ================= 群聊 =================
    /** 建群，返回新群 id */
    public static int createGroup(String uid, String name, java.util.List<String> members, String avatar) throws ApiException {
        try {
            JSONObject b = new JSONObject();
            b.put("uid", uid); b.put("name", name);
            b.put("members", new org.json.JSONArray(members == null ? new java.util.ArrayList<String>() : members));
            b.put("avatar", avatar == null ? "" : avatar);
            return envelope(post("/api/group_create", b), new Parser<Integer>() {
                public Integer parse(JSONObject o) { return J.intOf(o, "groupId"); }
            });
        } catch (org.json.JSONException je) { throw new ApiException("E_JSON", "数据错误"); }
    }
    /** 群主拉人入群 */
    public static void inviteGroup(String uid, int groupId, String memberUid) throws ApiException {
        try {
            JSONObject b = new JSONObject();
            b.put("uid", uid); b.put("groupId", groupId); b.put("memberUid", memberUid);
            post("/api/group_invite", b);
        } catch (org.json.JSONException je) { throw new ApiException("E_JSON", "数据错误"); }
    }
    /** 成员退群 */
    public static void leaveGroup(String uid, int groupId) throws ApiException {
        try {
            JSONObject b = new JSONObject();
            b.put("uid", uid); b.put("groupId", groupId);
            post("/api/group_leave", b);
        } catch (org.json.JSONException je) { throw new ApiException("E_JSON", "数据错误"); }
    }
    /** 群资料 + 成员列表 */
    public static Models.GroupDetail fetchGroupDetail(String uid, int groupId) throws ApiException {
        java.util.Map<String, String> p = new java.util.HashMap<>();
        p.put("uid", uid); p.put("groupId", String.valueOf(groupId));
        return envelope(get("/api/group_members", p), new Parser<Models.GroupDetail>() {
            public Models.GroupDetail parse(JSONObject o) { return Models.GroupDetail.parse(o); }
        });
    }
    /** 群消息 + 正在输入；before 为可选的分页游标（0 或不传表示最新） */
    public static Models.GroupMessagesResult fetchGroupMessages(String uid, int groupId, int before) throws ApiException {
        java.util.Map<String, String> p = new java.util.HashMap<>();
        p.put("uid", uid); p.put("groupId", String.valueOf(groupId));
        if (before > 0) p.put("before", String.valueOf(before));
        return envelope(get("/api/group_messages", p), new Parser<Models.GroupMessagesResult>() {
            public Models.GroupMessagesResult parse(JSONObject o) { return Models.GroupMessagesResult.parse(o); }
        });
    }
    /** 发群消息，返回新消息 id */
    public static int sendGroupMessage(String fromUid, int groupId, String text, String image,
                                       String voice, int voiceMs, String fileName, String file,
                                       String avatar) throws ApiException {
        try {
            JSONObject b = new JSONObject();
            b.put("fromUid", fromUid); b.put("groupId", groupId); b.put("text", text);
            b.put("image", image == null ? "" : image);
            b.put("voice", voice == null ? "" : voice); b.put("voiceMs", voiceMs > 0 ? voiceMs : 0);
            b.put("fileName", fileName == null ? "" : fileName); b.put("file", file == null ? "" : file);
            b.put("avatar", avatar == null ? "" : avatar);
            return envelope(post("/api/group_send", b), new Parser<Integer>() {
                public Integer parse(JSONObject o) { return J.intOf(o, "id"); }
            });
        } catch (org.json.JSONException je) { throw new ApiException("E_JSON", "数据错误"); }
    }
    /** 正在输入状态：target 私聊=对方 uid，群聊="grp_"+groupId */
    public static void sendTyping(String uid, String target, boolean typing) throws ApiException {
        try {
            JSONObject b = new JSONObject();
            b.put("uid", uid); b.put("target", target); b.put("typing", typing);
            post("/api/typing", b);
        } catch (org.json.JSONException je) { throw new ApiException("E_JSON", "数据错误"); }
    }
    /** 撤回消息：kind="dm" 私聊 / "group" 群聊；2 分钟内且仅自己的消息 */
    public static void recallMessage(String uid, int msgId, String kind) throws ApiException {
        try {
            JSONObject b = new JSONObject();
            b.put("uid", uid); b.put("msgId", msgId); b.put("kind", kind);
            post("/api/chat_recall", b);
        } catch (org.json.JSONException je) { throw new ApiException("E_JSON", "数据错误"); }
    }

    /** 收藏消息 */
    public static void favorite(String uid, int msgId, String text, String image) throws ApiException {
        try {
            JSONObject b = new JSONObject();
            b.put("uid", uid); b.put("msgId", msgId); b.put("text", text); b.put("image", image);
            post("/api/favorite_add", b);
        } catch (org.json.JSONException je) { throw new ApiException("E_JSON", "数据错误"); }
    }
    /** 删除自己的消息 */
    public static void deleteMessage(String uid, int msgId) throws ApiException {
        try {
            JSONObject b = new JSONObject();
            b.put("uid", uid); b.put("msgId", msgId);
            post("/api/chat_delete", b);
        } catch (org.json.JSONException je) { throw new ApiException("E_JSON", "数据错误"); }
    }
    /** 收藏列表 */
    public static java.util.List<String> fetchFavorites(String uid) throws ApiException {
        try {
            String raw = get("/api/favorites", java.util.Collections.singletonMap("uid", uid));
            JSONObject o = new JSONObject(raw);
            java.util.List<String> out = new java.util.ArrayList<>();
            if (J.bool(o, "ok")) {
                JSONArray arr = o.optJSONObject("data").optJSONArray("favorites");
                if (arr != null) for (int i=0;i<arr.length();i++) {
                    JSONObject f = arr.getJSONObject(i);
                    out.add(J.str(f, "text").isEmpty() ? "[图片]" : J.str(f, "text"));
                }
            }
            return out;
        } catch (Exception e) { throw new ApiException("E_NET", "加载失败"); }
    }

    /** 游戏公告（主服纯文本） */
    public static String fetchAnnouncement() throws ApiException {
        try {
            java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(
                "http://8.148.81.243/funcity/announcement").openConnection();
            c.setConnectTimeout(8000); c.setReadTimeout(8000);
            java.io.InputStream in = c.getInputStream();
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[4096]; int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close(); c.disconnect();
            return new String(bo.toByteArray(), "UTF-8").trim();
        } catch (Exception e) { throw new ApiException("E_NET", "公告加载失败"); }
    }

    public static String b64Of(Bitmap bitmap, int quality) {
        if (bitmap == null) return "";
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out);
            return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
        } catch (Exception e) { return ""; }
    }
    /** 从服务端图片端点加载（feed 里的 imageUrls/avatarUrl），带内存 LRU 缓存 */
    private static final java.util.Map<String, Bitmap> IMG_CACHE =
        java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<String, Bitmap>(64) {
            @Override protected boolean removeEldestEntry(java.util.Map.Entry<String, Bitmap> e) { return size() > 48; }
        });
    public static Bitmap bitmapOfUrl(String url) {
        if (url == null || url.trim().isEmpty()) return null;
        Bitmap hit = IMG_CACHE.get(url);
        if (hit != null) return hit;
        try {
            String full = url.startsWith("http") ? url : BASE + url;
            java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(full).openConnection();
            c.setConnectTimeout(8000); c.setReadTimeout(8000);
            c.setRequestMethod("GET");
            int code = c.getResponseCode();
            if (code != 200) { c.disconnect(); return null; }
            Bitmap bmp = BitmapFactory.decodeStream(c.getInputStream());
            c.disconnect();
            if (bmp != null) IMG_CACHE.put(url, bmp);
            return bmp;
        } catch (Exception e) { return null; }
    }

    public static Bitmap bitmapOf(String b64) {
        try {
            if (b64 == null || b64.trim().isEmpty()) return null;
            byte[] b = Base64.decode(b64, Base64.DEFAULT);
            return BitmapFactory.decodeByteArray(b, 0, b.length);
        } catch (Exception e) { return null; }
    }
}
