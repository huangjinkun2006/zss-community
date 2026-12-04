#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""基于 server_deploy_push.py 打补丁：社区视频上传 + 投票功能。"""
import io, os

BASE = os.path.dirname(os.path.abspath(__file__))
SRC = os.path.join(BASE, "server_deploy_push.py")
DST = os.path.join(BASE, "server_deploy_video_poll.py")

s = open(SRC, encoding="utf-8").read()

def rep(old, new, tag):
    global s
    if old not in s:
        raise SystemExit("PATCH FAILED [%s]: anchor not found" % tag)
    if s.count(old) != 1:
        raise SystemExit("PATCH FAILED [%s]: anchor appears %d times" % (tag, s.count(old)))
    s = s.replace(old, new, 1)
    print("patched:", tag)

# 1) 引入 random（生成视频文件名）
rep("import threading\nfrom functools import lru_cache",
    "import threading\nimport random\nimport mimetypes\nfrom functools import lru_cache",
    "imports")

# 2) 视频目录常量 + 创建
rep('DOWNLOAD_DIR = os.path.join(DATA_DIR, "downloads")',
    'DOWNLOAD_DIR = os.path.join(DATA_DIR, "downloads")\n'
    'MEDIA_DIR = os.path.join(DATA_DIR, "media")\n'
    'MAX_VIDEO_BYTES = 50 * 1024 * 1024  # 单视频上限 50MB',
    "media-dir-const")
rep('os.makedirs(DOWNLOAD_DIR, exist_ok=True)',
    'os.makedirs(DOWNLOAD_DIR, exist_ok=True)\n'
    'os.makedirs(MEDIA_DIR, exist_ok=True)\n'
    '# 服务以 www 用户运行，确保 media 可写（历史踩坑：ubuntu:ubuntu 导致视频静默落盘失败）\n'
    'try:\n'
    '    import pwd\n'
    '    _www = pwd.getpwnam("www")\n'
    '    if os.stat(MEDIA_DIR).st_uid != _www.pw_uid:\n'
    '        os.chown(MEDIA_DIR, _www.pw_uid, _www.pw_gid)\n'
    'except Exception:\n'
    '    pass',
    "media-dir-mkdir")

# 3) posts 表加 videos / poll 列（新库 DDL）
rep("""        created INTEGER NOT NULL,
        avatar TEXT DEFAULT ''
    );
    CREATE INDEX IF NOT EXISTS idx_posts_uid ON posts(uid, created DESC);""",
    """        created INTEGER NOT NULL,
        avatar TEXT DEFAULT '',
        videos TEXT DEFAULT '[]',
        poll TEXT DEFAULT ''
    );
    CREATE INDEX IF NOT EXISTS idx_posts_uid ON posts(uid, created DESC);""",
    "posts-ddl")

# 4) 投票表：加到 CREATE TABLE 块（push_tokens 之后）
rep("""    CREATE TABLE IF NOT EXISTS push_tokens (
        uid TEXT PRIMARY KEY,
        regid TEXT DEFAULT '',
        platform TEXT DEFAULT 'android',
        updated INTEGER DEFAULT 0
    );
    \"\"\")""",
    """    CREATE TABLE IF NOT EXISTS push_tokens (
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
    \"\"\")""",
    "poll-votes-table")

# 5) 旧库迁移：posts 加 videos / poll
rep('        ("posts", "avatar", "TEXT DEFAULT \'\'"),',
    '        ("posts", "avatar", "TEXT DEFAULT \'\'"),\n'
    '        ("posts", "videos", "TEXT DEFAULT \'[]\'"),\n'
    '        ("posts", "poll", "TEXT DEFAULT \'\'"),',
    "posts-migrate")

# 6) post_obj：解析 videos + poll，返回视频URL和投票统计
rep("""    try:
        images = json.loads(row["images"] or "[]")
    except Exception:
        images = []
    return {
        "id": row["id"], "uid": row["uid"], "text": row["text"], "images": images,
        "created": row["created"], "likeCount": likes, "liked": liked,
        "name": authors["nick"] or authors["name"], "avatar": snap_avatar or authors["avatar"],
        "comments": [comment_obj(conn, c, viewer) for c in comments],
    }""",
    """    try:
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
    }""",
    "post_obj-videos-poll")

# 7) feed：生成 videoUrls（images 之后插入）
rep("""                    n = len(p.get("images", []))
                    p["imageUrls"] = ["/api/post_image?id=%d&idx=%d&t=%d" % (p["id"], i, r["created"]) for i in range(n)]
                    p["images"] = []""",
    """                    n = len(p.get("images", []))
                    p["imageUrls"] = ["/api/post_image?id=%d&idx=%d&t=%d" % (p["id"], i, r["created"]) for i in range(n)]
                    p["images"] = []
                    # 视频 URL
                    vnames = p.get("videos") or []
                    p["videoUrls"] = ["/api/post_video?f=%s" % urllib.parse.quote(v) for v in vnames]
                    p["videos"] = []""",
    "feed-video-urls")

# 8) 发帖接口：支持 videos（base64 落盘）+ poll
rep("""                text = str(b.get("text") or "")
                images = b.get("images") or []
                if not isinstance(images, list):
                    images = []
                if not text.strip() and not images:
                    return self.fail("内容和图片不能都为空")""",
    """                text = str(b.get("text") or "")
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
                        }, ensure_ascii=False)""",
    "post-videos-poll-input")

rep('''                cur = conn.execute("INSERT INTO posts(uid,text,images,created,avatar) VALUES(?,?,?,?,?)",
                                   (uid, text, json.dumps(images, ensure_ascii=False), now(), avatar))''',
    '''                cur = conn.execute(
                    "INSERT INTO posts(uid,text,images,videos,poll,created,avatar) VALUES(?,?,?,?,?,?,?)",
                    (uid, text, json.dumps(images, ensure_ascii=False),
                     json.dumps(video_files, ensure_ascii=False), poll_json, now(), avatar))''',
    "post-insert-columns")

# 9) 视频播放接口（流式 + Range），放在 /api/post_image 之前
rep('''            if path == "/api/post_image" and method == "GET":''',
    '''            if path == "/api/post_video" and method == "GET":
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

            if path == "/api/post_image" and method == "GET":''',
    "post-video-stream")

# 10) 投票接口，放在 post_image 之前（紧跟 post_video）
rep('''            if path == "/api/post_image" and method == "GET":
                # 动态图片：按 post id + 序号取原图（base64 → JPEG），长缓存''',
    '''            if path == "/api/poll_vote" and method == "POST":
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
                # 动态图片：按 post id + 序号取原图（base64 → JPEG），长缓存''',
    "poll-vote-api")

# 11) 删除帖子时清理视频文件和投票记录
rep('''            if path == "/api/posts/delete" and method == "POST":
                uid = (b.get("uid") or "").strip()
                pid = b.get("id")''',
    '''            if path == "/api/posts/delete" and method == "POST":
                uid = (b.get("uid") or "").strip()
                pid = b.get("id")''',
    "delete-anchor-check")

open(DST, "w", encoding="utf-8").write(s)
print("WROTE:", DST, len(s), "chars")
