#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
掌上求生 社交服务（动态 / 点赞 / 评论 / 私信 / 个人资料）
- 纯 Python 标准库 + sqlite3，零第三方依赖
- 只监听 127.0.0.1:8899，由 nginx 的 /zss/ 反代对外
- 所有数据以 uid 隔离：每个人的动态页只显示自己的动态
- 响应统一 {ok: bool, msg: str, data: ...}
"""
import json
import base64
import hashlib
import os
import sqlite3
import time
import traceback
import threading
import random
import mimetypes
from functools import lru_cache
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse, parse_qs
import urllib.request
import urllib.error
import urllib.parse

PORT = 8899
DATA_DIR = "/opt/zss-social"
DB_PATH = os.path.join(DATA_DIR, "zss.db")
DOWNLOAD_DIR = os.path.join(DATA_DIR, "downloads")
MEDIA_DIR = os.path.join(DATA_DIR, "media")
MAX_VIDEO_BYTES = 50 * 1024 * 1024  # 单视频上限 50MB

# ---- 玩家档案代理（管理令牌只留在服务端，绝不下发到 App）----
GAME_SERVER = os.environ.get("ZSS_GAME_SERVER", "http://8.148.81.243").rstrip("/")
ADMIN_TOKEN = os.environ.get("ZSS_ADMIN_TOKEN", "kos-admin-2026")
# ---- 极光推送（密钥只留服务端；留空则跳过推送，不影响其它功能）----
JPUSH_APPKEY = os.environ.get("JPUSH_APPKEY", "")
JPUSH_MASTER_SECRET = os.environ.get("JPUSH_MASTER_SECRET", "")
# 简单限流：同一调用者 60 秒内最多 40 次
_ARCHIVE_HITS = {}
_ARCHIVE_LOCK = threading.Lock()
_ARCHIVE_MAX = 40
_ARCHIVE_WINDOW = 60

os.makedirs(DATA_DIR, exist_ok=True)
os.makedirs(DOWNLOAD_DIR, exist_ok=True)
os.makedirs(MEDIA_DIR, exist_ok=True)
# 服务以 www 用户运行，确保 media 可写（历史踩坑：ubuntu:ubuntu 导致视频静默落盘失败）
try:
    import pwd
    _www = pwd.getpwnam("www")
    if os.stat(MEDIA_DIR).st_uid != _www.pw_uid:
        os.chown(MEDIA_DIR, _www.pw_uid, _www.pw_gid)
except Exception:
    pass


def db():
    conn = sqlite3.connect(DB_PATH, timeout=10)
    conn.row_factory = sqlite3.Row
    conn.execute("PRAGMA journal_mode=WAL")
    conn.execute("PRAGMA foreign_keys=ON")
    return conn


def init_db():
    conn = db()
    c = conn.cursor()
    c.executescript("""
    CREATE TABLE IF NOT EXISTS profiles (
        uid TEXT PRIMARY KEY,
        name TEXT DEFAULT '',
        nick TEXT DEFAULT '',
        avatar TEXT DEFAULT '',
        updated INTEGER,
        last_active INTEGER DEFAULT 0
    );
    CREATE TABLE IF NOT EXISTS posts (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        uid TEXT NOT NULL,
        text TEXT DEFAULT '',
        images TEXT DEFAULT '[]',
        created INTEGER NOT NULL,
        avatar TEXT DEFAULT '',
        videos TEXT DEFAULT '[]',
        poll TEXT DEFAULT ''
    );
    CREATE INDEX IF NOT EXISTS idx_posts_uid ON posts(uid, created DESC);
    CREATE TABLE IF NOT EXISTS post_likes (
        post_id INTEGER NOT NULL,
        uid TEXT NOT NULL,
        PRIMARY KEY (post_id, uid)
    );
    CREATE TABLE IF NOT EXISTS comments (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        post_id INTEGER NOT NULL,
        uid TEXT NOT NULL,
        parent_id INTEGER DEFAULT 0,
        text TEXT DEFAULT '',
        created INTEGER NOT NULL,
        avatar TEXT DEFAULT ''
    );
    CREATE INDEX IF NOT EXISTS idx_comments_post ON comments(post_id, created);
    CREATE TABLE IF NOT EXISTS comment_likes (
        comment_id INTEGER NOT NULL,
        uid TEXT NOT NULL,
        PRIMARY KEY (comment_id, uid)
    );
    CREATE TABLE IF NOT EXISTS conversations (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        a_uid TEXT NOT NULL,
        b_uid TEXT NOT NULL,
        updated INTEGER NOT NULL,
        UNIQUE (a_uid, b_uid)
    );
    CREATE TABLE IF NOT EXISTS messages (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        conv_id INTEGER NOT NULL,
        sender_uid TEXT NOT NULL,
        text TEXT DEFAULT '',
        image TEXT DEFAULT '',
        created INTEGER NOT NULL,
        read INTEGER DEFAULT 0,
        voice TEXT DEFAULT '',
        voice_ms INTEGER DEFAULT 0,
        file_data TEXT DEFAULT '',
        file_name TEXT DEFAULT ''
    );
    CREATE INDEX IF NOT EXISTS idx_msg_conv ON messages(conv_id, id);
    CREATE TABLE IF NOT EXISTS favorites (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        uid TEXT NOT NULL,
        msg_id INTEGER NOT NULL,
        text TEXT DEFAULT '',
        image TEXT DEFAULT '',
        created INTEGER NOT NULL,
        UNIQUE(uid, msg_id)
    );
    CREATE INDEX IF NOT EXISTS idx_fav_uid ON favorites(uid, id);
    CREATE TABLE IF NOT EXISTS groups (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        name TEXT NOT NULL,
        owner_uid TEXT NOT NULL,
        avatar TEXT DEFAULT '',
        created INTEGER NOT NULL
    );
    CREATE TABLE IF NOT EXISTS group_members (
        group_id INTEGER NOT NULL,
        uid TEXT NOT NULL,
        joined INTEGER NOT NULL,
        last_read INTEGER DEFAULT 0,
        PRIMARY KEY (group_id, uid)
    );
    CREATE INDEX IF NOT EXISTS idx_gm_uid ON group_members(uid, group_id);
    CREATE TABLE IF NOT EXISTS group_messages (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        group_id INTEGER NOT NULL,
        sender_uid TEXT NOT NULL,
        text TEXT DEFAULT '',
        image TEXT DEFAULT '',
        voice TEXT DEFAULT '',
        voice_ms INTEGER DEFAULT 0,
        file_data TEXT DEFAULT '',
        file_name TEXT DEFAULT '',
        sender_avatar TEXT DEFAULT '',
        created INTEGER NOT NULL,
        recalled INTEGER DEFAULT 0
    );
    CREATE INDEX IF NOT EXISTS idx_gmsg_group ON group_messages(group_id, id);
    CREATE TABLE IF NOT EXISTS push_tokens (
        uid TEXT PRIMARY KEY,
        regid TEXT DEFAULT '',
        platform TEXT DEFAULT 'android',
        updated INTEGER DEFAULT 0
    );
    CREATE TABLE IF NOT EXISTS poll_votes (
        post_id INTEGER NOT NULL,
        uid TEXT NOT NULL,
        option INTEGER NOT NULL,
        created INTEGER NOT NULL,
        PRIMARY KEY (post_id, uid, option)
    );
    CREATE INDEX IF NOT EXISTS idx_poll_votes_post ON poll_votes(post_id);
    """)
    # 兼容旧库：缺列则补上
    for table, col, ddl in [
        ("posts", "avatar", "TEXT DEFAULT ''"),
        ("posts", "videos", "TEXT DEFAULT '[]'"),
        ("posts", "poll", "TEXT DEFAULT ''"),
        ("comments", "avatar", "TEXT DEFAULT ''"),
        ("comments", "images", "TEXT DEFAULT '[]'"),
        ("messages", "sender_avatar", "TEXT DEFAULT ''"),
        ("profiles", "last_active", "INTEGER DEFAULT 0"),
        ("messages", "voice", "TEXT DEFAULT ''"),
        ("messages", "voice_ms", "INTEGER DEFAULT 0"),
        ("messages", "file_data", "TEXT DEFAULT ''"),
        ("messages", "file_name", "TEXT DEFAULT ''"),
        ("messages", "recalled", "INTEGER DEFAULT 0"),
    ]:
        cols = [r["name"] for r in conn.execute("PRAGMA table_info(%s)" % table).fetchall()]
        if col not in cols:
            conn.execute("ALTER TABLE %s ADD COLUMN %s %s" % (table, col, ddl))
    conn.commit()
    conn.close()


def now():
    return int(time.time())


# ===== 极光推送（REST API v3）=====
def jpush_send(regids, alert, title="掌上求生", extras=None):
    regids = [r for r in (regids or []) if r]
    if not JPUSH_APPKEY or not JPUSH_MASTER_SECRET or not regids:
        return False
    payload = {
        "platform": "android",
        "audience": {"registration_id": regids[:1000]},
        "notification": {"android": {"alert": str(alert)[:200], "title": str(title)[:50], "extras": extras or {}}},
        "options": {"apns_production": False},
    }
    try:
        auth = base64.b64encode(("%s:%s" % (JPUSH_APPKEY, JPUSH_MASTER_SECRET)).encode()).decode()
        req = urllib.request.Request(
            "https://api.jpush.cn/v3/push",
            data=json.dumps(payload, ensure_ascii=False).encode("utf-8"),
            headers={"Authorization": "Basic " + auth, "Content-Type": "application/json"},
            method="POST")
        with urllib.request.urlopen(req, timeout=8) as resp:
            return resp.status == 200
    except Exception as e:
        print("[jpush] send failed: %r" % e)
        return False

def push_to_uids(conn, uids, alert, title="掌上求生", extras=None):
    if not uids:
        return False
    qs = ",".join("?" for _ in uids)
    rows = conn.execute("SELECT regid FROM push_tokens WHERE uid IN (%s)" % qs, tuple(uids)).fetchall()
    return jpush_send([r["regid"] for r in rows], alert, title, extras)


# ===== 正在输入：纯内存状态 {(uid, target): 时间戳}，5 秒过期 =====
# target 私聊为对方 uid，群聊为 "grp_"+gid
_typing_lock = threading.Lock()
_typing = {}

def set_typing(uid, target, on):
    with _typing_lock:
        if on:
            _typing[(uid, target)] = now()
        else:
            _typing.pop((uid, target), None)

def get_typing_for(viewer):
    """返回 {target: [fromUid,...]}：谁正在给 viewer 的某会话输入"""
    ret = {}
    t = now()
    with _typing_lock:
        for (u, tg), ts in list(_typing.items()):
            if t - ts > 6:
                _typing.pop((u, tg), None)
            elif u != viewer:
                ret.setdefault(tg, []).append(u)
    return ret


_DEFAULT_AV_PALETTE = [
    (91, 140, 213), (224, 115, 115), (97, 183, 138), (154, 124, 214),
    (222, 158, 74), (70, 175, 190), (199, 110, 160), (120, 150, 180),
    (176, 138, 96), (108, 160, 120), (190, 120, 110), (130, 130, 190),
]
_DEFAULT_AV_FONT = "/usr/share/fonts/truetype/droid/DroidSansFallbackFull.ttf"
_DEFAULT_AV_FONT_LATIN = "/usr/share/fonts/truetype/lato/Lato-Bold.ttf"


@lru_cache(maxsize=512)
def default_avatar_b64(name, uid):
    """无头像用户的默认头像：昵称首字 + 按 uid 稳定的柔和背景色（128x128 JPEG base64）。"""
    try:
        import io
        from PIL import Image, ImageDraw, ImageFont
        h = hashlib.md5((str(uid) + "|" + str(name or "")).encode("utf-8")).hexdigest()
        bg = _DEFAULT_AV_PALETTE[int(h[:2], 16) % len(_DEFAULT_AV_PALETTE)]
        size = 128
        img = Image.new("RGB", (size, size), bg)
        d = ImageDraw.Draw(img)
        ch = (name or "").strip()[:1] or "未"
        # Droid 是中文 fallback 字体，缺英文字形（英文会渲染成方框）；英文/数字改用 Lato
        latin = ord(ch) < 128
        fp = _DEFAULT_AV_FONT_LATIN if latin else _DEFAULT_AV_FONT
        px = int(size * (0.46 if latin else 0.42))
        try:
            font = ImageFont.truetype(fp, px)
        except Exception:
            font = ImageFont.load_default()
        # anchor="mm" 直接以文字中心对齐画布中心，避免不同字体基线差异导致偏上/裁切
        try:
            d.text((size / 2, size / 2), ch, fill=(255, 255, 255), font=font, anchor="mm")
        except Exception:
            bbox = d.textbbox((0, 0), ch, font=font)
            w, ht = bbox[2] - bbox[0], bbox[3] - bbox[1]
            d.text(((size - w) / 2 - bbox[0], (size - ht) / 2 - bbox[1]),
                   ch, fill=(255, 255, 255), font=font)
        buf = io.BytesIO()
        img.save(buf, format="JPEG", quality=80)
        return base64.b64encode(buf.getvalue()).decode("ascii")
    except Exception:
        return ""


def avatar_v(b64, name, uid):
    """头像 URL 版本参数：有头像按内容 hash，无头像按默认头像依据(name+uid) hash。
    d 前缀确保与旧的 none/d41d8cd9 不同，强制 CDN/客户端拉新图。"""
    if b64:
        return hashlib.md5(b64.encode("utf-8")).hexdigest()[:8]
    # 样式版本前缀：英文改用 Lato 后用 f 前缀强制客户端/CDN 丢弃旧的方框图片缓存
    return "f" + hashlib.md5((str(uid) + "|" + str(name or "")).encode("utf-8")).hexdigest()[:7]


def thumb_avatar(b64):
    """把 base64 头像压成 64x64 缩略图，避免会话列表接口膨胀到数百 KB"""
    if not b64:
        return ""
    try:
        import base64, io
        from PIL import Image
        raw = base64.b64decode(b64)
        im = Image.open(io.BytesIO(raw)).convert("RGB")
        im.thumbnail((64, 64))
        buf = io.BytesIO()
        im.save(buf, format="JPEG", quality=70)
        return base64.b64encode(buf.getvalue()).decode("ascii")
    except Exception:
        return ""

def avatar_of(conn, uid):
    row = conn.execute("SELECT avatar, name, nick FROM profiles WHERE uid=?", (uid,)).fetchone()
    if row:
        return {"avatar": row["avatar"] or "", "name": row["name"] or "", "nick": row["nick"] or ""}
    return {"avatar": "", "name": "", "nick": ""}


def comment_obj(conn, row, viewer, light=False):
    likes = conn.execute("SELECT COUNT(*) n FROM comment_likes WHERE comment_id=?", (row["id"],)).fetchone()["n"]
    liked = conn.execute("SELECT 1 FROM comment_likes WHERE comment_id=? AND uid=?", (row["id"], viewer)).fetchone() is not None
    u = avatar_of(conn, row["uid"])
    snap_avatar = row["avatar"] if "avatar" in row.keys() else ""
    # 楼层号：同一动态下按 id 顺序（顶层评论从 1 开始）
    floor = conn.execute("SELECT COUNT(*) n FROM comments WHERE post_id=? AND id<=? AND parent_id=0",
                         (row["post_id"], row["id"])).fetchone()["n"]
    try:
        imgs = json.loads(row["images"] or "[]") if "images" in row.keys() else []
    except Exception:
        imgs = []
    obj = {
        "id": row["id"], "postId": row["post_id"], "uid": row["uid"],
        "parentId": row["parent_id"], "text": row["text"], "created": row["created"],
        "likeCount": likes, "liked": liked, "floor": floor,
        "name": u["nick"] or u["name"], "avatar": snap_avatar or u["avatar"],
        "images": imgs,
    }
    if light:
        # 信息流瘦身：头像/图片走 URL，不内嵌 base64
        obj["avatar"] = ""
        _b64 = snap_avatar or u["avatar"] or ""
        av_hash = avatar_v(_b64, u["nick"] or u["name"], row["uid"])
        obj["avatarUrl"] = "/api/comment_avatar?id=%d&v=%s" % (row["id"], av_hash)
        obj["imageUrls"] = ["/api/comment_image?id=%d&idx=%d&t=%d" % (row["id"], i, row["created"]) for i in range(len(imgs))]
        obj["images"] = []
    return obj


def post_obj(conn, row, viewer):
    likes = conn.execute("SELECT COUNT(*) n FROM post_likes WHERE post_id=?", (row["id"],)).fetchone()["n"]
    liked = conn.execute("SELECT 1 FROM post_likes WHERE post_id=? AND uid=?", (row["id"], viewer)).fetchone() is not None
    authors = avatar_of(conn, row["uid"])
    snap_avatar = row["avatar"] if "avatar" in row.keys() else ""
    comments = conn.execute("SELECT * FROM comments WHERE post_id=? ORDER BY created ASC, id ASC", (row["id"],)).fetchall()
    try:
        images = json.loads(row["images"] or "[]")
    except Exception:
        images = []
    # 视频：posts.videos 存文件名数组
    try:
        videos = json.loads(row["videos"] or "[]") if "videos" in row.keys() else []
    except Exception:
        videos = []
    if not isinstance(videos, list):
        videos = []
    # 投票：posts.poll 存 {question, options:[...], multiple:bool, closeAt:int}
    poll = None
    try:
        if "poll" in row.keys() and row["poll"]:
            pd = json.loads(row["poll"])
            opts = pd.get("options") or []
            if pd.get("question") and isinstance(opts, list) and len(opts) >= 2:
                # 每项票数
                counts = [0] * len(opts)
                for vr in conn.execute("SELECT option, COUNT(*) n FROM poll_votes WHERE post_id=? GROUP BY option",
                                       (row["id"],)).fetchall():
                    idx = vr["option"]
                    if 0 <= idx < len(counts):
                        counts[idx] = vr["n"]
                # 当前 viewer 投了哪些项
                mine = [vr["option"] for vr in conn.execute(
                    "SELECT option FROM poll_votes WHERE post_id=? AND uid=?", (row["id"], viewer)).fetchall()]
                poll = {
                    "question": pd.get("question"), "options": opts,
                    "multiple": bool(pd.get("multiple")), "closeAt": pd.get("closeAt", 0),
                    "counts": counts, "total": sum(counts), "mine": mine,
                }
    except Exception:
        poll = None
    return {
        "id": row["id"], "uid": row["uid"], "text": row["text"], "images": images,
        "videos": videos, "poll": poll,
        "created": row["created"], "likeCount": likes, "liked": liked,
        "name": authors["nick"] or authors["name"], "avatar": snap_avatar or authors["avatar"],
        "comments": [comment_obj(conn, c, viewer) for c in comments],
    }


def _sanitize_archive(d):
    """脱敏：去掉登录 IP、账号备注、原始上报数据等敏感字段，只留展示用档案。"""
    out = {}
    out["uid"] = str(d.get("uid") or "")
    acc = d.get("account") or {}
    out["account"] = {
        "uid": acc.get("uid"), "name": acc.get("name"),
        "created_at": acc.get("created_at"), "last_login": acc.get("last_login"),
    }
    p = d.get("profile") or {}
    out["profile"] = {k: p.get(k) for k in (
        "nick", "money", "diamond", "vipLv", "pay", "crown", "chars", "equips", "updated_at"
    )}
    # 角色明细只留展示字段，去掉 raw 原始串
    out["chars_detail"] = [
        {k: c.get(k) for k in ("i", "name", "state", "date", "level", "honour")}
        for c in (d.get("chars_detail") or [])[:30]
    ]
    # 战绩去掉时间戳以外的隐私无不留；流水 note 可能含敏感，去掉
    out["match"] = [
        {k: m.get(k) for k in ("mode", "rank", "kills", "damage", "chiji", "ts")}
        for m in (d.get("match") or [])[:20]
    ]
    out["tx"] = [
        {k: t.get(k) for k in ("kind", "delta", "balance", "ts")}
        for t in (d.get("tx") or [])[:20]
    ]
    out["login"] = [
        {k: l.get(k) for k in ("ok", "ts")}
        for l in (d.get("login") or [])[:20]
    ]
    out["rank"] = [
        {k: r.get(k) for k in ("board", "period", "value", "updated_at")}
        for r in (d.get("rank") or [])[:20]
    ]
    out["clubs"] = d.get("clubs") or []
    out["invite_count"] = d.get("invite_count") or 0
    out["invite_status"] = d.get("invite_status") or ""
    return out


def _archive_rate_ok(key):
    ts = time.time()
    with _ARCHIVE_LOCK:
        hits = [t for t in _ARCHIVE_HITS.get(key, []) if ts - t < _ARCHIVE_WINDOW]
        if len(hits) >= _ARCHIVE_MAX:
            _ARCHIVE_HITS[key] = hits
            return False
        hits.append(ts)
        _ARCHIVE_HITS[key] = hits
        # 顺手清理过期 key，避免无限增长
        if len(_ARCHIVE_HITS) > 500:
            for k in list(_ARCHIVE_HITS.keys()):
                if not _ARCHIVE_HITS[k] or ts - _ARCHIVE_HITS[k][-1] >= _ARCHIVE_WINDOW:
                    _ARCHIVE_HITS.pop(k, None)
        return True


class Handler(BaseHTTPRequestHandler):
    server_version = "ZSSSocial/1.0"

    def log_message(self, fmt, *args):
        print("[%s] %s" % (self.log_date_time_string(), fmt % args), flush=True)

    def _send(self, obj, status=200):
        body = json.dumps(obj, ensure_ascii=False).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(body)

    def ok(self, data=None, msg="ok"):
        self._send({"ok": True, "msg": msg, "data": data if data is not None else {}})

    def fail(self, msg="error", status=200):
        self._send({"ok": False, "msg": msg, "data": {}}, status)

    def body_json(self):
        try:
            length = int(self.headers.get("Content-Length", "0"))
        except Exception:
            length = 0
        if length <= 0:
            return {}
        raw = self.rfile.read(length)
        try:
            return json.loads(raw.decode("utf-8"))
        except Exception:
            return {}

    def q(self, qs, key, default=""):
        v = qs.get(key, [default])
        return v[0] if v else default

    def route(self, method):
        u = urlparse(self.path)
        path = u.path.rstrip("/") or "/"
        qs = parse_qs(u.query)
        b = self.body_json() if method == "POST" else {}

        conn = db()
        try:
            # 记录调用者活跃时间（在线状态文案依赖）
            # 只在明确的「本人操作」接口更新，避免把被查询者误刷成在线：
            #   uid 字段在 chat_send(发送方)/chat_read(本人)/auth/login/favorites 等接口里才是调用者；
            #   profile?uid=X、messages?uid=A&peer=B 里的 uid 是查询目标，不能据此刷活跃。
            active_writer_paths = (
                "/api/chat_send", "/api/chat_read", "/api/favorite_add",
                "/api/post", "/api/comment", "/api/login", "/api/auth",
                "/api/register", "/api/profile_update",
            )
            if path in active_writer_paths:
                caller_uid = str(b.get("uid") or b.get("fromUid") or "").strip()
                if caller_uid:
                    try:
                        conn.execute("UPDATE profiles SET last_active=? WHERE uid=?", (now(), caller_uid))
                        conn.commit()
                    except Exception:
                        pass
            # 健康检查
            if path in ("/", "/api/ping"):
                return self.ok({"pong": True, "ts": now()})

            # ---------- 玩家档案代理（只读，令牌留服务端）----------
            # App 调这里，不接触游戏服管理令牌；参数白名单、脱敏、限流。
            if path in ("/api/player_archive", "/api/player") and method in ("GET", "POST"):
                target = str((qs.get("uid") or qs.get("id") or qs.get("name") or qs.get("nick") or
                              b.get("uid") or b.get("id") or b.get("name") or b.get("nick") or [""])[0]).strip()
                if not target:
                    return self.fail("缺少 uid / 昵称参数")
                # 参数白名单：数字 uid 或昵称（限长、去控制字符）
                if len(target) > 40 or any(ord(c) < 32 for c in target):
                    return self.fail("参数不合法")
                # 限流按目标 uid + 来源 IP 双维度
                caller = self.client_address[0] if self.client_address else "?"
                if not _archive_rate_ok(caller) or not _archive_rate_ok("t:" + target):
                    return self.fail("查询太频繁，请稍后再试", status=429)
                api = "/api/1/admin/player"
                sep = "&" if "?" not in api else "&"
                url = "%s%s?%suid=%s&t=%s" % (
                    GAME_SERVER, api, "", urllib.parse.quote(target), urllib.parse.quote(ADMIN_TOKEN))
                try:
                    req = urllib.request.Request(url, headers={"Accept": "application/json"})
                    with urllib.request.urlopen(req, timeout=8) as resp:
                        payload = json.loads(resp.read().decode("utf-8"))
                except urllib.error.HTTPError as e:
                    try:
                        payload = json.loads(e.read().decode("utf-8"))
                    except Exception:
                        payload = {"ok": False, "code": "E_UPSTREAM", "msg": "游戏服返回 %s" % e.code}
                except Exception:
                    return self.fail("连接游戏服失败，请稍后再试")
                if not payload.get("ok"):
                    code = payload.get("code") or "E_NOTFOUND"
                    msg = "找不到该玩家" if code == "E_NOTFOUND" else (payload.get("msg") or "查询失败")
                    return self.ok({"found": False, "code": code, "msg": msg})
                return self.ok({"found": True, "player": _sanitize_archive(payload.get("data") or {})})

            # ---------- 活跃时间批量查询 ----------
            if path == "/api/actives" and method == "GET":
                uids = [x for x in (self.q(qs, "uids", "").split(",")) if x][:50]
                out = {}
                for u in uids:
                    r = conn.execute("SELECT last_active FROM profiles WHERE uid=?", (u,)).fetchone()
                    out[u] = (r["last_active"] if r and "last_active" in r.keys() else 0) or 0
                return self.ok({"actives": out})

            # ---------- 应用内更新版本信息 ----------
            if path == "/api/version" and method == "GET":
                return self.ok({
                    "android_lite": {
                        "version": "1.1", "versionCode": 2,
                        "url": "https://mctop.top/zss/api/download?f=lite",
                        "page": "https://mctop.top/zss/api/download?f=lite",
                        "notes": "社区评论盖楼、公告喇叭、文本展开、加载提速"
                    },
                    "android": {
                        "version": "3.1", "versionCode": 4,
                        "url": "https://mctop.top/zss/api/download?f=native",
                        "page": "https://mctop.top/zss/api/download?f=native",
                        "notes": "社区评论盖楼、公告喇叭、加载提速"
                    },
                    "ios": {
                        "version": "2.1",
                        "url": "https://mctop.top/zss/api/download?f=ios",
                        "page": "https://mctop.top/zss/api/download?f=ios",
                        "binUrl": "https://mctop.top/zss/api/download?f=iosbin",
                        "notes": "社区评论盖楼、公告喇叭、文本展开、加载提速"
                    }
                })

            # ---------- 安装包下载 ----------
            if path == "/api/download" and method == "GET":
                key = self.q(qs, "f", "")
                files = {
                    "lite": ("zss-lite.apk", "application/vnd.android.package-archive"),
                    "native": ("zss-native.apk", "application/vnd.android.package-archive"),
                    "ios": ("zss-ios.ipa", "application/octet-stream"),
                    "iosbin": ("zss-ios-bin", "application/octet-stream"),
                }
                if key not in files:
                    return self.fail("参数错误")
                fname, ctype = files[key]
                fpath = os.path.join(DOWNLOAD_DIR, fname)
                if not os.path.exists(fpath):
                    return self.fail("安装包不存在")
                size = os.path.getsize(fpath)
                # 断点续传：解析 Range: bytes=N-
                start = 0
                range_hdr = self.headers.get("Range", "")
                if range_hdr.startswith("bytes="):
                    try:
                        start = int(range_hdr.split("=")[1].split("-")[0])
                    except Exception:
                        start = 0
                start = max(0, min(start, size - 1))
                length = size - start
                self.send_response(206 if start > 0 else 200)
                self.send_header("Content-Type", ctype)
                self.send_header("Content-Length", str(length))
                self.send_header("Accept-Ranges", "bytes")
                if start > 0:
                    self.send_header("Content-Range", "bytes %d-%d/%d" % (start, size - 1, size))
                self.send_header("Content-Disposition", 'attachment; filename="%s"' % fname)
                self.send_header("Cache-Control", "no-cache")
                self.end_headers()
                try:
                    with open(fpath, "rb") as f:
                        f.seek(start)
                        remaining = length
                        while remaining > 0:
                            chunk = f.read(min(64 * 1024, remaining))
                            if not chunk:
                                break
                            self.wfile.write(chunk)
                            remaining -= len(chunk)
                except Exception:
                    pass
                return

            # ---------- 个人资料 ----------
            if path == "/api/profile" and method == "GET":
                uid = self.q(qs, "uid")
                if not uid:
                    return self.fail("缺少 uid")
                row = conn.execute("SELECT * FROM profiles WHERE uid=?", (uid,)).fetchone()
                data = {"uid": uid, "name": row["name"] if row else "", "nick": row["nick"] if row else "",
                        "avatar": row["avatar"] if row else "",
                        "lastActive": (row["last_active"] if row and "last_active" in row.keys() else 0) or 0}
                return self.ok(data)

            if path == "/api/profile" and method == "POST":
                uid = (b.get("uid") or "").strip()
                if not uid:
                    return self.fail("缺少 uid")
                conn.execute(
                    "INSERT INTO profiles(uid,name,nick,avatar,updated) VALUES(?,?,?,?,?) "
                    "ON CONFLICT(uid) DO UPDATE SET name=excluded.name,nick=excluded.nick,"
                    "avatar=CASE WHEN excluded.avatar!='' THEN excluded.avatar ELSE profiles.avatar END,updated=excluded.updated",
                    (uid, str(b.get("name") or ""), str(b.get("nick") or ""), str(b.get("avatar") or ""), now()),
                )
                conn.commit()
                return self.ok({"uid": uid})

            if path == "/api/push_token" and method == "POST":
                uid = (b.get("uid") or "").strip()
                regid = (b.get("regId") or "").strip()
                if not uid or not regid:
                    return self.fail("参数错误")
                conn.execute(
                    "INSERT INTO push_tokens(uid,regid,platform,updated) VALUES(?,?,?,?) "
                    "ON CONFLICT(uid) DO UPDATE SET regid=excluded.regid,updated=excluded.updated",
                    (uid, regid, str(b.get("platform") or "android"), now()))
                conn.commit()
                return self.ok({"uid": uid, "regId": regid})

            # ---------- 动态 ----------
            if path == "/api/posts/feed" and method == "GET":
                # 全局动态流（社区首页/推荐）：返回所有人动态，按时间倒序，支持 limit
                viewer = self.q(qs, "viewer", "")
                try:
                    limit = int(self.q(qs, "limit", "30"))
                except Exception:
                    limit = 30
                limit = max(1, min(limit, 50))
                rows = conn.execute("SELECT * FROM posts ORDER BY created DESC, id DESC LIMIT ?", (limit,)).fetchall()
                out = []
                for r in rows:
                    p = post_obj(conn, r, viewer)
                    # 信息流瘦身：图片改 URL 按需取，评论只留数量（去掉内嵌大头像 base64）
                    n = len(p.get("images", []))
                    p["imageUrls"] = ["/api/post_image?id=%d&idx=%d&t=%d" % (p["id"], i, r["created"]) for i in range(n)]
                    p["images"] = []
                    # 视频 URL
                    vnames = p.get("videos") or []
                    p["videoUrls"] = ["/api/post_video?f=%s" % urllib.parse.quote(v) for v in vnames]
                    p["videos"] = []
                    # 评论带回来（轻量版：楼层/文字/头像URL/图片URL），去掉内嵌大 base64
                    light_comments = [comment_obj(conn, c, viewer, light=True) for c in
                                      conn.execute("SELECT * FROM comments WHERE post_id=? ORDER BY created ASC, id ASC",
                                                   (p["id"],)).fetchall()]
                    p["commentCount"] = len(light_comments)
                    p["comments"] = light_comments
                    # 头像 URL 参数用实际头像内容 hash（post 快照 or 作者 profile，与头像接口 fallback 一致）
                    _av = p.get("avatar") or avatar_of(conn, p["uid"])["avatar"] or ""
                    av_hash = avatar_v(_av, p.get("name", ""), p["uid"])
                    p["avatar"] = ""  # 头像也走 URL
                    p["avatarUrl"] = "/api/post_avatar?id=%d&v=%s" % (p["id"], av_hash)
                    out.append(p)
                return self.ok({"posts": out})

            if path == "/api/post_video" and method == "GET":
                # 社区视频：流式返回，支持 Range（拖动进度）
                fname = self.q(qs, "f", "")
                # 防目录穿越：只允许白名单字符
                if not fname or any(c not in "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789_.-" for c in fname):
                    self.send_error(400); return
                fpath = os.path.join(MEDIA_DIR, fname)
                if not os.path.exists(fpath) or os.path.getsize(fpath) > MAX_VIDEO_BYTES:
                    self.send_error(404); return
                size = os.path.getsize(fpath)
                ctype = "video/mp4"
                start = 0
                rng = self.headers.get("Range", "")
                if rng.startswith("bytes="):
                    try:
                        start = int(rng.split("=")[1].split("-")[0])
                    except Exception:
                        start = 0
                start = max(0, min(start, size - 1))
                length = size - start
                self.send_response(206 if start > 0 else 200)
                self.send_header("Content-Type", ctype)
                self.send_header("Content-Length", str(length))
                self.send_header("Accept-Ranges", "bytes")
                if start > 0:
                    self.send_header("Content-Range", "bytes %d-%d/%d" % (start, size - 1, size))
                self.send_header("Cache-Control", "public, max-age=86400")
                self.end_headers()
                try:
                    with open(fpath, "rb") as vf:
                        vf.seek(start)
                        remaining = length
                        while remaining > 0:
                            chunk = vf.read(min(64 * 1024, remaining))
                            if not chunk:
                                break
                            self.wfile.write(chunk)
                            remaining -= len(chunk)
                except Exception:
                    pass
                return

            if path == "/api/poll_vote" and method == "POST":
                # 投票：支持单选/多选，按帖子 poll.multiple 校验
                uid = str(b.get("uid") or "").strip()
                try:
                    pid = int(b.get("id") or 0)
                except Exception:
                    pid = 0
                opts = b.get("options") or []
                if not isinstance(opts, list):
                    opts = []
                try:
                    opts = [int(x) for x in opts]
                except Exception:
                    opts = []
                if not uid or not pid or not opts:
                    return self.fail("参数错误")
                row = conn.execute("SELECT poll FROM posts WHERE id=?", (pid,)).fetchone()
                if not row:
                    return self.fail("动态不存在")
                try:
                    pd = json.loads(row["poll"] or "{}")
                except Exception:
                    pd = {}
                popts = pd.get("options") or []
                if not popts:
                    return self.fail("该动态没有投票")
                multiple = bool(pd.get("multiple"))
                if not multiple and len(opts) > 1:
                    return self.fail("该投票为单选")
                opts = sorted(set(x for x in opts if 0 <= x < len(popts)))
                if not opts:
                    return self.fail("选项无效")
                close_at = int(pd.get("closeAt") or 0)
                if close_at and int(time.time()) > close_at:
                    return self.fail("投票已结束")
                # 先删旧票再投（允许改票）
                conn.execute("DELETE FROM poll_votes WHERE post_id=? AND uid=?", (pid, uid))
                ts = int(time.time())
                for oi in opts:
                    conn.execute("INSERT INTO poll_votes(post_id,uid,option,created) VALUES(?,?,?,?)",
                                 (pid, uid, oi, ts))
                conn.commit()
                return self.ok({"id": pid, "options": opts})

            if path == "/api/post_image" and method == "GET":
                # 动态图片：按 post id + 序号取原图（base64 → JPEG），长缓存
                try:
                    pid = int(self.q(qs, "id", "0")); idx = int(self.q(qs, "idx", "0"))
                except Exception:
                    pid = idx = 0
                row = conn.execute("SELECT images FROM posts WHERE id=?", (pid,)).fetchone()
                if not row:
                    self.send_error(404); return
                try:
                    imgs = json.loads(row["images"] or "[]")
                    raw = base64.b64decode(imgs[idx])
                except Exception:
                    self.send_error(404); return
                self.send_response(200)
                self.send_header("Content-Type", "image/jpeg")
                self.send_header("Content-Length", str(len(raw)))
                self.send_header("Cache-Control", "public, max-age=86400")
                self.end_headers()
                self.wfile.write(raw)
                return

            if path == "/api/comment_image" and method == "GET":
                try:
                    cid = int(self.q(qs, "id", "0")); idx = int(self.q(qs, "idx", "0"))
                except Exception:
                    cid = idx = 0
                row = conn.execute("SELECT images FROM comments WHERE id=?", (cid,)).fetchone()
                if not row:
                    self.send_error(404); return
                try:
                    imgs = json.loads(row["images"] or "[]")
                    raw = base64.b64decode(imgs[idx])
                except Exception:
                    self.send_error(404); return
                self.send_response(200)
                self.send_header("Content-Type", "image/jpeg")
                self.send_header("Content-Length", str(len(raw)))
                self.send_header("Cache-Control", "public, max-age=86400")
                self.end_headers()
                self.wfile.write(raw)
                return

            if path == "/api/comment_avatar" and method == "GET":
                try:
                    cid = int(self.q(qs, "id", "0"))
                except Exception:
                    cid = 0
                row = conn.execute("SELECT avatar,uid FROM comments WHERE id=?", (cid,)).fetchone()
                if not row:
                    self.send_error(404); return
                b64 = row["avatar"] or avatar_of(conn, row["uid"])["avatar"]
                if not b64:
                    _u = avatar_of(conn, row["uid"])
                    b64 = default_avatar_b64(_u["nick"] or _u["name"], row["uid"])
                try:
                    raw = base64.b64decode(b64)
                except Exception:
                    self.send_error(404); return
                self.send_response(200)
                self.send_header("Content-Type", "image/jpeg")
                self.send_header("Content-Length", str(len(raw)))
                self.send_header("Cache-Control", "public, max-age=86400")
                self.end_headers()
                self.wfile.write(raw)
                return

            if path == "/api/post_avatar" and method == "GET":
                # 动态作者头像：取快照头像，长缓存
                try:
                    pid = int(self.q(qs, "id", "0"))
                except Exception:
                    pid = 0
                row = conn.execute("SELECT avatar,uid FROM posts WHERE id=?", (pid,)).fetchone()
                if not row:
                    self.send_error(404); return
                b64 = row["avatar"] or avatar_of(conn, row["uid"])["avatar"]
                if not b64:
                    _u = avatar_of(conn, row["uid"])
                    b64 = default_avatar_b64(_u["nick"] or _u["name"], row["uid"])
                try:
                    raw = base64.b64decode(b64)
                except Exception:
                    self.send_error(404); return
                self.send_response(200)
                self.send_header("Content-Type", "image/jpeg")
                self.send_header("Content-Length", str(len(raw)))
                self.send_header("Cache-Control", "public, max-age=86400")
                self.end_headers()
                self.wfile.write(raw)
                return

            if path == "/api/posts" and method == "GET":
                uid = self.q(qs, "uid")
                viewer = self.q(qs, "viewer", uid)
                if not uid:
                    return self.fail("缺少 uid")
                rows = conn.execute("SELECT * FROM posts WHERE uid=? ORDER BY created DESC, id DESC", (uid,)).fetchall()
                return self.ok({"uid": uid, "posts": [post_obj(conn, r, viewer) for r in rows]})

            if path == "/api/posts" and method == "POST":
                uid = (b.get("uid") or "").strip()
                if not uid:
                    return self.fail("缺少 uid")
                text = str(b.get("text") or "")
                images = b.get("images") or []
                if not isinstance(images, list):
                    images = []
                videos_b64 = b.get("videos") or []
                if not isinstance(videos_b64, list):
                    videos_b64 = []
                if not text.strip() and not images and not videos_b64 and not b.get("poll"):
                    return self.fail("内容和图片/视频/投票不能都为空")
                # 视频落盘：base64 -> media/<随机>.mp4
                video_files = []
                for vb in videos_b64[:3]:
                    try:
                        raw = base64.b64decode(vb)
                        if not raw or len(raw) > MAX_VIDEO_BYTES:
                            continue
                        fname = "v_%d_%d_%s.mp4" % (int(time.time()), random.randint(1000, 9999),
                                                    hashlib.md5(raw[:4096]).hexdigest()[:6])
                        with open(os.path.join(MEDIA_DIR, fname), "wb") as vf:
                            vf.write(raw)
                        video_files.append(fname)
                    except Exception:
                        pass
                # 投票数据校验
                poll_json = ""
                pd = b.get("poll")
                if isinstance(pd, dict):
                    q = str(pd.get("question") or "").strip()
                    popts = pd.get("options") or []
                    if q and isinstance(popts, list) and 2 <= len(popts) <= 10:
                        opts = [str(x).strip()[:80] for x in popts][:10]
                        poll_json = json.dumps({
                            "question": q[:120], "options": opts,
                            "multiple": bool(pd.get("multiple")),
                            "closeAt": int(pd.get("closeAt") or 0),
                        }, ensure_ascii=False)
                # 顺带更新作者资料里的昵称 / 头像
                nick = str(b.get("nick") or "")
                avatar = str(b.get("avatar") or "")
                if nick or avatar:
                    conn.execute(
                        "INSERT INTO profiles(uid,nick,avatar,updated) VALUES(?,?,?,?) "
                        "ON CONFLICT(uid) DO UPDATE SET "
                        "nick=CASE WHEN excluded.nick!='' THEN excluded.nick ELSE profiles.nick END,"
                        "avatar=CASE WHEN excluded.avatar!='' THEN excluded.avatar ELSE profiles.avatar END,"
                        "updated=excluded.updated",
                        (uid, nick, avatar, now()))
                cur = conn.execute(
                    "INSERT INTO posts(uid,text,images,videos,poll,created,avatar) VALUES(?,?,?,?,?,?,?)",
                    (uid, text, json.dumps(images, ensure_ascii=False),
                     json.dumps(video_files, ensure_ascii=False), poll_json, now(), avatar))
                conn.commit()
                return self.ok({"id": cur.lastrowid})

            if path == "/api/posts/delete" and method == "POST":
                uid = (b.get("uid") or "").strip()
                pid = b.get("id")
                row = conn.execute("SELECT uid FROM posts WHERE id=?", (pid,)).fetchone()
                if not row:
                    return self.fail("动态不存在")
                if row["uid"] != uid:
                    return self.fail("只能删除自己的动态")
                conn.execute("DELETE FROM post_likes WHERE post_id=?", (pid,))
                # 清理投票记录 + 视频文件
                conn.execute("DELETE FROM poll_votes WHERE post_id=?", (pid,))
                try:
                    _vrow = conn.execute("SELECT videos FROM posts WHERE id=?", (pid,)).fetchone()
                    if _vrow:
                        for _v in json.loads(_vrow["videos"] or "[]"):
                            _fp = os.path.join(MEDIA_DIR, _v)
                            if os.path.exists(_fp):
                                try: os.remove(_fp)
                                except Exception: pass
                except Exception:
                    pass
                cids = [r["id"] for r in conn.execute("SELECT id FROM comments WHERE post_id=?", (pid,)).fetchall()]
                for cid in cids:
                    conn.execute("DELETE FROM comment_likes WHERE comment_id=?", (cid,))
                conn.execute("DELETE FROM comments WHERE post_id=?", (pid,))
                conn.execute("DELETE FROM posts WHERE id=?", (pid,))
                conn.commit()
                return self.ok({"id": pid})

            # ---------- 动态点赞 ----------
            if path == "/api/post_like" and method == "POST":
                uid = (b.get("uid") or "").strip()
                pid = b.get("postId")
                if not uid or not pid:
                    return self.fail("参数错误")
                ex = conn.execute("SELECT 1 FROM post_likes WHERE post_id=? AND uid=?", (pid, uid)).fetchone()
                if ex:
                    conn.execute("DELETE FROM post_likes WHERE post_id=? AND uid=?", (pid, uid))
                    liked = False
                else:
                    conn.execute("INSERT INTO post_likes(post_id,uid) VALUES(?,?)", (pid, uid))
                    liked = True
                conn.commit()
                cnt = conn.execute("SELECT COUNT(*) n FROM post_likes WHERE post_id=?", (pid,)).fetchone()["n"]
                return self.ok({"liked": liked, "likeCount": cnt})

            # ---------- 评论 / 回复 ----------
            if path == "/api/comment" and method == "POST":
                uid = (b.get("uid") or "").strip()
                pid = b.get("postId")
                text = str(b.get("text") or "").strip()
                parent = int(b.get("parentId") or 0)
                images = b.get("images") or []
                if not isinstance(images, list):
                    images = []
                if not uid or not pid or (not text and not images):
                    return self.fail("参数错误")
                nick = str(b.get("nick") or "")
                avatar = str(b.get("avatar") or "")
                if nick or avatar:
                    conn.execute(
                        "INSERT INTO profiles(uid,nick,avatar,updated) VALUES(?,?,?,?) "
                        "ON CONFLICT(uid) DO UPDATE SET "
                        "nick=CASE WHEN excluded.nick!='' THEN excluded.nick ELSE profiles.nick END,"
                        "avatar=CASE WHEN excluded.avatar!='' THEN excluded.avatar ELSE profiles.avatar END,"
                        "updated=excluded.updated",
                        (uid, nick, avatar, now()))
                cur = conn.execute("INSERT INTO comments(post_id,uid,parent_id,text,created,avatar,images) VALUES(?,?,?,?,?,?,?)",
                                   (pid, uid, parent, text, now(), avatar, json.dumps(images, ensure_ascii=False)))
                conn.commit()
                return self.ok({"id": cur.lastrowid})

            if path == "/api/comment/delete" and method == "POST":
                uid = (b.get("uid") or "").strip()
                cid = b.get("id")
                row = conn.execute("SELECT uid FROM comments WHERE id=?", (cid,)).fetchone()
                if not row:
                    return self.fail("评论不存在")
                if row["uid"] != uid:
                    return self.fail("只能删除自己的评论")
                conn.execute("DELETE FROM comment_likes WHERE comment_id=?", (cid,))
                conn.execute("DELETE FROM comments WHERE id=?", (cid,))
                conn.commit()
                return self.ok({"id": cid})

            if path == "/api/comment_like" and method == "POST":
                uid = (b.get("uid") or "").strip()
                cid = b.get("commentId")
                if not uid or not cid:
                    return self.fail("参数错误")
                ex = conn.execute("SELECT 1 FROM comment_likes WHERE comment_id=? AND uid=?", (cid, uid)).fetchone()
                if ex:
                    conn.execute("DELETE FROM comment_likes WHERE comment_id=? AND uid=?", (cid, uid))
                    liked = False
                else:
                    conn.execute("INSERT INTO comment_likes(comment_id,uid) VALUES(?,?)", (cid, uid))
                    liked = True
                conn.commit()
                cnt = conn.execute("SELECT COUNT(*) n FROM comment_likes WHERE comment_id=?", (cid,)).fetchone()["n"]
                return self.ok({"liked": liked, "likeCount": cnt})

            # ---------- 聊天会话 ----------
            if path == "/api/conversations" and method == "GET":
                uid = self.q(qs, "uid")
                if not uid:
                    return self.fail("缺少 uid")
                rows = conn.execute(
                    "SELECT * FROM conversations WHERE a_uid=? OR b_uid=? ORDER BY updated DESC", (uid, uid)
                ).fetchall()
                out = []
                for r in rows:
                    peer = r["b_uid"] if r["a_uid"] == uid else r["a_uid"]
                    last = conn.execute("SELECT text,image,sender_uid,created,voice FROM messages WHERE conv_id=? ORDER BY id DESC LIMIT 1",
                                        (r["id"],)).fetchone()
                    unread = conn.execute("SELECT COUNT(*) n FROM messages WHERE conv_id=? AND sender_uid!=? AND read=0",
                                          (r["id"], uid)).fetchone()["n"]
                    pu = avatar_of(conn, peer)
                    av = thumb_avatar(pu["avatar"])
                    out.append({
                        "id": r["id"], "peerUid": peer, "peerName": pu["nick"] or pu["name"] or peer,
                        "peerAvatar": av, "updated": r["updated"], "unread": unread,
                        "lastText": (("[文件]" if last and (last["file_name"] if "file_name" in last.keys() else "") else
                                     ("[语音]" if last and (last["voice"] if "voice" in last.keys() else "") else
                                     (last["text"] if last and last["text"] else ("[图片]" if last and last["image"] else ""))))),
                        # 不返回完整 base64 图片，避免会话列表接口膨胀到数 MB
                        "lastImage": "",
                    })
                # ===== 追加群聊会话 =====
                grows = conn.execute(
                    "SELECT g.id, g.name, g.owner_uid, g.avatar, g.created, gm.last_read "
                    "FROM groups g JOIN group_members gm ON gm.group_id=g.id WHERE gm.uid=?", (uid,)
                ).fetchall()
                for g in grows:
                    lastm = conn.execute("SELECT text,image,voice,file_name,created FROM group_messages WHERE group_id=? ORDER BY id DESC LIMIT 1", (g["id"],)).fetchone()
                    unread = conn.execute("SELECT COUNT(*) n FROM group_messages WHERE group_id=? AND id>? AND sender_uid!=?",
                                          (g["id"], g["last_read"] or 0, uid)).fetchone()["n"]
                    last_text = ""
                    if lastm:
                        if lastm["file_name"]: last_text = "[文件]"
                        elif lastm["voice"]: last_text = "[语音]"
                        elif lastm["text"]: last_text = lastm["text"]
                        elif lastm["image"]: last_text = "[图片]"
                    mcnt = conn.execute("SELECT COUNT(*) n FROM group_members WHERE group_id=?", (g["id"],)).fetchone()["n"]
                    out.append({
                        "id": 1000000 + g["id"],  # 与私聊 conv id 错开
                        "peerUid": "grp_" + str(g["id"]),
                        "peerName": g["name"],
                        "peerAvatar": thumb_avatar(g["avatar"] or ""),
                        "updated": lastm["created"] if lastm else g["created"],
                        "unread": unread, "lastText": last_text, "lastImage": "",
                        "kind": "group", "groupId": g["id"], "memberCount": mcnt,
                    })
                out.sort(key=lambda x: x["updated"], reverse=True)
                return self.ok({"conversations": out})

            if path == "/api/chat_send" and method == "POST":
                a = (b.get("fromUid") or "").strip()
                c = (b.get("toUid") or "").strip()
                text = str(b.get("text") or "")
                image = str(b.get("image") or "")
                has_voice = bool(str(b.get("voice") or ""))
                file_data = str(b.get("file") or "")
                file_name = str(b.get("fileName") or "")[:200]
                if len(file_data) > 2000000:  # 约 1.5MB 文件上限
                    file_data = ""
                has_file = bool(file_data)
                if not a or not c or (not text.strip() and not image and not has_voice and not has_file):
                    return self.fail("参数错误")
                lo, hi = sorted([a, c])
                row = conn.execute("SELECT id FROM conversations WHERE a_uid=? AND b_uid=?", (lo, hi)).fetchone()
                if row:
                    conv_id = row["id"]
                else:
                    cur = conn.execute("INSERT INTO conversations(a_uid,b_uid,updated) VALUES(?,?,?)", (lo, hi, now()))
                    conv_id = cur.lastrowid
                sender_avatar = str(b.get("avatar") or "")
                voice = str(b.get("voice") or "")
                if len(voice) > 2000000:  # 限制约 1.5MB 音频（支持 8kHz wav 录音），防止接口膨胀
                    voice = ""
                try: voice_ms = max(0, min(120000, int(b.get("voiceMs") or 0)))
                except Exception: voice_ms = 0
                cur = conn.execute("INSERT INTO messages(conv_id,sender_uid,text,image,created,read,sender_avatar,voice,voice_ms,file_data,file_name) VALUES(?,?,?,?,?,0,?,?,?,?,?)",
                                   (conv_id, a, text, image, now(), sender_avatar, voice, voice_ms, file_data, file_name))
                conn.execute("UPDATE conversations SET updated=? WHERE id=?", (now(), conv_id))
                # 顺带给发送方补昵称 + 头像（会话列表头像依赖此）
                nick = str(b.get("nick") or "")
                if nick or sender_avatar:
                    conn.execute(
                        "INSERT INTO profiles(uid,nick,avatar,updated) VALUES(?,?,?,?) "
                        "ON CONFLICT(uid) DO UPDATE SET "
                        "nick=CASE WHEN excluded.nick!='' THEN excluded.nick ELSE profiles.nick END,"
                        "avatar=CASE WHEN excluded.avatar!='' THEN excluded.avatar ELSE profiles.avatar END,"
                        "updated=excluded.updated",
                        (a, nick, sender_avatar, now()))
                # 同时给接收方补昵称 + 头像（仅在其资料为空时补全，不覆盖对方自定义昵称）：
                # 这样双方的会话列表都能显示对方名字而非纯数字 UID
                peer_nick = str(b.get("peerNick") or "")
                peer_avatar = str(b.get("peerAvatar") or "")
                if peer_nick or peer_avatar:
                    conn.execute(
                        "INSERT INTO profiles(uid,nick,avatar,updated) VALUES(?,?,?,?) "
                        "ON CONFLICT(uid) DO UPDATE SET "
                        "nick=CASE WHEN profiles.nick!='' THEN profiles.nick ELSE excluded.nick END,"
                        "avatar=CASE WHEN profiles.avatar!='' THEN profiles.avatar ELSE excluded.avatar END,"
                        "updated=excluded.updated",
                        (c, peer_nick, peer_avatar, now()))
                conn.commit()
                if c != a:
                    _alert = text.strip() or ("[图片]" if image else ("[语音]" if has_voice else ("[文件]" if has_file else "新消息")))
                    try:
                        push_to_uids(conn, [c], _alert, title=(nick or "掌上求生"),
                                     extras={"type": "chat", "fromUid": a, "convId": conv_id})
                    except Exception as e:
                        print("[jpush] private push error: %r" % e)
                return self.ok({"id": cur.lastrowid, "convId": conv_id})

            # 进入会话时补全对方资料（仅填空，不覆盖对方已设置的昵称/头像）
            if path == "/api/profile_ensure" and method == "POST":
                uid = (b.get("uid") or "").strip()
                nick = str(b.get("nick") or "")
                avatar = str(b.get("avatar") or "")
                if not uid or (not nick and not avatar):
                    return self.ok({})
                conn.execute(
                    "INSERT INTO profiles(uid,nick,avatar,updated) VALUES(?,?,?,?) "
                    "ON CONFLICT(uid) DO UPDATE SET "
                    "nick=CASE WHEN profiles.nick!='' THEN profiles.nick ELSE excluded.nick END,"
                    "avatar=CASE WHEN profiles.avatar!='' THEN profiles.avatar ELSE excluded.avatar END,"
                    "updated=excluded.updated",
                    (uid, nick, avatar, now()))
                conn.commit()
                return self.ok({})

            if path == "/api/messages" and method == "GET":
                uid = self.q(qs, "uid")
                peer = self.q(qs, "peer")
                if not uid or not peer:
                    return self.fail("参数错误")
                lo, hi = sorted([uid, peer])
                conv = conn.execute("SELECT id FROM conversations WHERE a_uid=? AND b_uid=?", (lo, hi)).fetchone()
                if not conv:
                    return self.ok({"messages": []})
                cid = conv["id"]
                # 标记为已读
                conn.execute("UPDATE messages SET read=1 WHERE conv_id=? AND sender_uid!=?", (cid, uid))
                conn.commit()
                before = 0
                try: before = int(self.q(qs, "before") or 0)
                except Exception: before = 0
                if before > 0:
                    rows = conn.execute("SELECT * FROM messages WHERE conv_id=? AND id<? ORDER BY id DESC LIMIT 50", (cid, before)).fetchall()
                    rows = list(reversed(rows))
                else:
                    rows = conn.execute("SELECT * FROM messages WHERE conv_id=? ORDER BY id DESC LIMIT 50", (cid,)).fetchall()
                    rows = list(reversed(rows))
                out = []
                for r in rows:
                    # 不逐条返回 base64 头像（曾导致接口膨胀到数 MB）；
                    # 客户端用会话头像/本地头像兜底。如需头像可加 avatar 短标记。
                    sa = ""
                    out.append({
                        "id": r["id"], "convId": cid, "senderUid": r["sender_uid"],
                        "text": r["text"], "image": r["image"], "created": r["created"],
                        "mine": r["sender_uid"] == uid,
                        "senderAvatar": sa,
                        "read": bool(r["read"]),
                        "recalled": bool(r["recalled"]) if "recalled" in r.keys() else False,
                        "voice": (r["voice"] if "voice" in r.keys() else "") or "",
                        "voiceMs": (r["voice_ms"] if "voice_ms" in r.keys() else 0) or 0,
                        "fileName": (r["file_name"] if "file_name" in r.keys() else "") or "",
                        "file": (r["file_data"] if "file_data" in r.keys() else "") or "",
                    })
                return self.ok({"messages": out})

            # 增量拉取新消息（客户端实时轮询用）：只返回 after 之后的、别人发来的消息。
            # 关键：这里【不标记已读】—— 未读角标由进入会话时的 /api/messages 或 /api/chat_read 负责，
            # 轮询本身绝不能动 read 字段，否则会话列表的未读数会被轮询悄悄清零。
            if path == "/api/poll" and method == "GET":
                uid = self.q(qs, "uid")
                if not uid:
                    return self.fail("缺少 uid")
                try: after = int(self.q(qs, "after", "0") or 0)
                except Exception: after = 0
                convs = conn.execute(
                    "SELECT id, a_uid, b_uid FROM conversations WHERE a_uid=? OR b_uid=?", (uid, uid)
                ).fetchall()
                if not convs:
                    return self.ok({"messages": [], "groupMessages": [], "typing": get_typing_for(uid), "ts": now()})
                peer_of = {}
                for c in convs:
                    peer_of[c["id"]] = c["b_uid"] if c["a_uid"] == uid else c["a_uid"]
                ph = ",".join("?" * len(peer_of))
                rows = conn.execute(
                    "SELECT * FROM messages WHERE conv_id IN (%s) AND id>? AND sender_uid!=? ORDER BY id ASC LIMIT 50" % ph,
                    tuple(peer_of.keys()) + (after, uid)
                ).fetchall()
                out = []
                for r in rows:
                    out.append({
                        "id": r["id"], "convId": r["conv_id"], "peerUid": peer_of.get(r["conv_id"], ""),
                        "senderUid": r["sender_uid"], "text": r["text"], "image": r["image"],
                        "created": r["created"], "read": bool(r["read"]),
                        "voice": (r["voice"] if "voice" in r.keys() else "") or "",
                        "voiceMs": (r["voice_ms"] if "voice_ms" in r.keys() else 0) or 0,
                        "fileName": (r["file_name"] if "file_name" in r.keys() else "") or "",
                        "file": (r["file_data"] if "file_data" in r.keys() else "") or "",
                    })
                # 群消息：按每个群的 last_read 游标增量返回
                gmsgs = []
                grows = conn.execute(
                    "SELECT g.id, gm.last_read FROM groups g JOIN group_members gm ON gm.group_id=g.id WHERE gm.uid=?", (uid,)
                ).fetchall()
                for g in grows:
                    gr = conn.execute("SELECT * FROM group_messages WHERE group_id=? AND id>? ORDER BY id ASC LIMIT 50",
                                      (g["id"], g["last_read"] or 0)).fetchall()
                    for r in gr:
                        gmsgs.append({
                            "id": r["id"], "groupId": r["group_id"], "kind": "group",
                            "senderUid": r["sender_uid"], "text": r["text"], "image": r["image"],
                            "created": r["created"],
                            "recalled": bool(r["recalled"]) if "recalled" in r.keys() else False,
                            "voice": r["voice"] or "", "voiceMs": r["voice_ms"] or 0,
                            "fileName": r["file_name"] or "", "file": r["file_data"] or "",
                        })
                return self.ok({"messages": out, "groupMessages": gmsgs,
                                "typing": get_typing_for(uid), "ts": now()})

            if path == "/api/chat_read" and method == "POST":
                uid = (b.get("uid") or "").strip()
                peer = (b.get("peer") or "").strip()
                lo, hi = sorted([uid, peer])
                conv = conn.execute("SELECT id FROM conversations WHERE a_uid=? AND b_uid=?", (lo, hi)).fetchone()
                if conv:
                    conn.execute("UPDATE messages SET read=1 WHERE conv_id=? AND sender_uid!=?", (conv["id"], uid))
                    conn.commit()
                return self.ok({})

            # 删除消息（仅发送方可删自己的，微信式"删除"）
            if path == "/api/chat_delete" and method == "POST":
                uid = (b.get("uid") or "").strip()
                mid = b.get("msgId", 0)
                if not uid or not mid:
                    return self.fail("参数错误")
                row = conn.execute("SELECT sender_uid FROM messages WHERE id=?", (mid,)).fetchone()
                if not row or row["sender_uid"] != uid:
                    return self.fail("只能删除自己发送的消息")
                conn.execute("DELETE FROM messages WHERE id=?", (mid,))
                conn.commit()
                return self.ok({})

            # 收藏消息
            if path == "/api/favorite_add" and method == "POST":
                uid = (b.get("uid") or "").strip()
                mid = b.get("msgId", 0)
                text = str(b.get("text") or "")
                image = str(b.get("image") or "")
                if not uid or not mid:
                    return self.fail("参数错误")
                conn.execute("INSERT OR IGNORE INTO favorites(uid,msg_id,text,image,created) VALUES(?,?,?,?,?)",
                             (uid, mid, text, image, now()))
                conn.commit()
                return self.ok({})

            # 收藏列表
            if path == "/api/favorites" and method == "GET":
                uid = self.q(qs, "uid")
                if not uid:
                    return self.fail("参数错误")
                rows = conn.execute("SELECT * FROM favorites WHERE uid=? ORDER BY id DESC", (uid,)).fetchall()
                out = [{"id": r["id"], "msgId": r["msg_id"], "text": r["text"],
                        "image": r["image"], "created": r["created"]} for r in rows]
                return self.ok({"favorites": out})


            # ===== 群聊：建群 =====
            if path == "/api/group_create" and method == "POST":
                uid = (b.get("uid") or "").strip()
                name = str(b.get("name") or "").strip()[:50]
                avatar = str(b.get("avatar") or "")
                members = b.get("members") or []
                if not uid or not name or not isinstance(members, list):
                    return self.fail("参数错误")
                cur = conn.execute("INSERT INTO groups(name,owner_uid,avatar,created) VALUES(?,?,?,?)",
                                   (name, uid, avatar, now()))
                gid = cur.lastrowid
                conn.execute("INSERT OR IGNORE INTO group_members(group_id,uid,joined,last_read) VALUES(?,?,?,0)",
                             (gid, uid, now()))
                for m in members:
                    m = str(m).strip()
                    if m and m != uid:
                        conn.execute("INSERT OR IGNORE INTO group_members(group_id,uid,joined,last_read) VALUES(?,?,?,0)",
                                     (gid, m, now()))
                conn.commit()
                return self.ok({"groupId": gid})

            # 群聊：拉人
            if path == "/api/group_invite" and method == "POST":
                uid = (b.get("uid") or "").strip()
                gid = b.get("groupId", 0)
                member = (b.get("memberUid") or "").strip()
                if not uid or not gid or not member:
                    return self.fail("参数错误")
                if not conn.execute("SELECT 1 FROM group_members WHERE group_id=? AND uid=?", (gid, uid)).fetchone():
                    return self.fail("你不是群成员")
                conn.execute("INSERT OR IGNORE INTO group_members(group_id,uid,joined,last_read) VALUES(?,?,?,0)",
                             (gid, member, now()))
                conn.commit()
                return self.ok({})

            # 群聊：退群
            if path == "/api/group_leave" and method == "POST":
                uid = (b.get("uid") or "").strip()
                gid = b.get("groupId", 0)
                if not uid or not gid:
                    return self.fail("参数错误")
                conn.execute("DELETE FROM group_members WHERE group_id=? AND uid=?", (gid, uid))
                conn.commit()
                return self.ok({})

            # 群聊：群信息 + 成员列表
            if path == "/api/group_members" and method == "GET":
                uid = self.q(qs, "uid"); gid = self.q(qs, "groupId")
                if not uid or not gid:
                    return self.fail("参数错误")
                if not conn.execute("SELECT 1 FROM group_members WHERE group_id=? AND uid=?", (gid, uid)).fetchone():
                    return self.fail("你不是群成员")
                g = conn.execute("SELECT * FROM groups WHERE id=?", (gid,)).fetchone()
                if not g:
                    return self.fail("群不存在")
                rows = conn.execute(
                    "SELECT gm.uid, p.nick, p.name, p.avatar FROM group_members gm "
                    "LEFT JOIN profiles p ON p.uid=gm.uid WHERE gm.group_id=? ORDER BY gm.joined", (gid,)
                ).fetchall()
                out = [{"uid": r["uid"], "name": (r["nick"] or r["name"] or r["uid"]),
                        "avatar": thumb_avatar(r["avatar"] or ""),
                        "isOwner": r["uid"] == g["owner_uid"]} for r in rows]
                return self.ok({"group": {"id": g["id"], "name": g["name"], "ownerUid": g["owner_uid"],
                                          "avatar": thumb_avatar(g["avatar"] or "")}, "members": out})

            # 群聊：拉群消息（并标记已读）
            if path == "/api/group_messages" and method == "GET":
                uid = self.q(qs, "uid"); gid = self.q(qs, "groupId")
                if not uid or not gid:
                    return self.fail("参数错误")
                if not conn.execute("SELECT 1 FROM group_members WHERE group_id=? AND uid=?", (gid, uid)).fetchone():
                    return self.fail("你不是群成员")
                maxid = conn.execute("SELECT COALESCE(MAX(id),0) m FROM group_messages WHERE group_id=?", (gid,)).fetchone()["m"]
                conn.execute("UPDATE group_members SET last_read=? WHERE group_id=? AND uid=?", (maxid, gid, uid))
                conn.commit()
                try: before = int(self.q(qs, "before") or 0)
                except Exception: before = 0
                if before > 0:
                    rows = conn.execute("SELECT * FROM group_messages WHERE group_id=? AND id<? ORDER BY id DESC LIMIT 50", (gid, before)).fetchall()
                    rows = list(reversed(rows))
                else:
                    rows = conn.execute("SELECT * FROM group_messages WHERE group_id=? ORDER BY id DESC LIMIT 50", (gid,)).fetchall()
                    rows = list(reversed(rows))
                out = []
                for r in rows:
                    out.append({
                        "id": r["id"], "groupId": r["group_id"], "kind": "group",
                        "senderUid": r["sender_uid"], "text": r["text"], "image": r["image"],
                        "created": r["created"], "mine": r["sender_uid"] == uid,
                        "recalled": bool(r["recalled"]) if "recalled" in r.keys() else False,
                        "voice": r["voice"] or "", "voiceMs": r["voice_ms"] or 0,
                        "fileName": r["file_name"] or "", "file": r["file_data"] or "",
                    })
                return self.ok({"messages": out, "typing": get_typing_for(uid)})

            # 群聊：发消息
            if path == "/api/group_send" and method == "POST":
                a = (b.get("fromUid") or "").strip()
                gid = b.get("groupId", 0)
                text = str(b.get("text") or "")
                image = str(b.get("image") or "")
                avatar = str(b.get("avatar") or "")
                voice = str(b.get("voice") or "")
                if len(voice) > 2000000: voice = ""
                file_data = str(b.get("file") or "")
                if len(file_data) > 2000000: file_data = ""
                file_name = str(b.get("fileName") or "")[:200]
                if not a or not gid or (not text.strip() and not image and not voice and not file_data):
                    return self.fail("参数错误")
                if not conn.execute("SELECT 1 FROM group_members WHERE group_id=? AND uid=?", (gid, a)).fetchone():
                    return self.fail("你不是群成员")
                try: voice_ms = max(0, min(120000, int(b.get("voiceMs") or 0)))
                except Exception: voice_ms = 0
                cur = conn.execute(
                    "INSERT INTO group_messages(group_id,sender_uid,text,image,voice,voice_ms,file_data,file_name,sender_avatar,created) "
                    "VALUES(?,?,?,?,?,?,?,?,?,?)",
                    (gid, a, text, image, voice, voice_ms, file_data, file_name, avatar, now()))
                conn.execute("UPDATE group_members SET last_read=? WHERE group_id=? AND uid=?", (cur.lastrowid, gid, a))
                conn.commit()
                try:
                    members = [r["uid"] for r in conn.execute(
                        "SELECT uid FROM group_members WHERE group_id=? AND uid!=?", (gid, a)).fetchall()]
                    _alert = text.strip() or ("[图片]" if image else ("[语音]" if voice else ("[文件]" if file_data else "群消息")))
                    gname_row = conn.execute("SELECT name FROM groups WHERE id=?", (gid,)).fetchone()
                    _gtitle = (gname_row["name"] if gname_row else "") or "群消息"
                    push_to_uids(conn, members, _alert, title=_gtitle,
                                 extras={"type": "group", "groupId": gid, "fromUid": a})
                except Exception as e:
                    print("[jpush] group push error: %r" % e)
                return self.ok({"id": cur.lastrowid})

            # 正在输入上报
            if path == "/api/typing" and method == "POST":
                uid = (b.get("uid") or "").strip()
                target = (b.get("target") or "").strip()
                on = bool(b.get("typing"))
                if not uid or not target:
                    return self.fail("参数错误")
                set_typing(uid, target, on)
                return self.ok({})

            # 消息撤回（私聊/群聊通用，2 分钟内，内容抹除）
            if path == "/api/chat_recall" and method == "POST":
                uid = (b.get("uid") or "").strip()
                mid = b.get("msgId", 0)
                kind = str(b.get("kind") or "dm")
                try: mid = int(mid)
                except Exception: return self.fail("参数错误")
                if not uid or not mid:
                    return self.fail("参数错误")
                table = "group_messages" if kind == "group" else "messages"
                row = conn.execute("SELECT sender_uid,created FROM %s WHERE id=?" % table, (mid,)).fetchone()
                if not row or row["sender_uid"] != uid:
                    return self.fail("只能撤回自己发送的消息")
                if now() - row["created"] > 120:
                    return self.fail("超过 2 分钟不能撤回")
                conn.execute("UPDATE %s SET recalled=1,text='',image='',voice='',voice_ms=0,file_data='',file_name='' WHERE id=?" % table, (mid,))
                conn.commit()
                return self.ok({})

            return self.fail("未知接口: " + path, status=404)
        except Exception:
            traceback.print_exc()
            return self.fail("服务器内部错误", status=500)
        finally:
            conn.close()

    def do_GET(self):
        self.route("GET")

    def do_POST(self):
        self.route("POST")

    def do_OPTIONS(self):
        self._send({"ok": True})


if __name__ == "__main__":
    init_db()
    srv = ThreadingHTTPServer(("127.0.0.1", PORT), Handler)
    print("ZSS social server listening on 127.0.0.1:%d, db=%s" % (PORT, DB_PATH), flush=True)
    srv.serve_forever()
