#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""给 server.py 打补丁：无头像用户显示按昵称首字生成的默认头像。

改动点（全部精确匹配，命中数必须=1）：
1. import lru_cache
2. 新增 default_avatar_b64 / avatar_v 函数
3. comment_obj(light) 的空头像 hash 走 avatar_v
4. posts/feed 的空头像 hash 走 avatar_v（去掉 v=none）
5. /api/comment_avatar 空头像回退到默认头像
6. /api/post_avatar 空头像回退到默认头像
"""
import sys

SRC = "server_current.py"
DST = "server_patched.py"

src = open(SRC, encoding="utf-8").read()


def rep(old, new, label):
    global src
    n = src.count(old)
    if n != 1:
        print("FAIL %s: 命中 %d 次（应为1）" % (label, n))
        sys.exit(1)
    src = src.replace(old, new, 1)
    print("OK  %s" % label)


# 1. import
rep(
    "import threading\nfrom http.server import BaseHTTPRequestHandler, ThreadingHTTPServer",
    "import threading\nfrom functools import lru_cache\nfrom http.server import BaseHTTPRequestHandler, ThreadingHTTPServer",
    "1 import lru_cache",
)

# 2. 新增函数（插在 thumb_avatar 前）
FUNCS = '''_DEFAULT_AV_PALETTE = [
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


'''
rep("def thumb_avatar(b64):", FUNCS + "def thumb_avatar(b64):", "2 新增默认头像函数")

# 3. comment_obj light
rep(
    '        av_hash = hashlib.md5((snap_avatar or u["avatar"] or "").encode("utf-8")).hexdigest()[:8]\n'
    '        obj["avatarUrl"] = "/api/comment_avatar?id=%d&v=%s" % (row["id"], av_hash)',
    '        _b64 = snap_avatar or u["avatar"] or ""\n'
    '        av_hash = avatar_v(_b64, u["nick"] or u["name"], row["uid"])\n'
    '        obj["avatarUrl"] = "/api/comment_avatar?id=%d&v=%s" % (row["id"], av_hash)',
    "3 comment_obj light hash",
)

# 4. posts/feed
rep(
    '                    av_hash = hashlib.md5(_av.encode("utf-8")).hexdigest()[:8] if _av else "none"',
    '                    av_hash = avatar_v(_av, p.get("name", ""), p["uid"])',
    "4 feed hash",
)

# 5. comment_avatar API
rep(
    '                row = conn.execute("SELECT avatar,uid FROM comments WHERE id=?", (cid,)).fetchone()\n'
    '                if not row:\n'
    '                    self.send_error(404); return\n'
    '                b64 = row["avatar"] or avatar_of(conn, row["uid"])["avatar"]\n'
    '                try:',
    '                row = conn.execute("SELECT avatar,uid FROM comments WHERE id=?", (cid,)).fetchone()\n'
    '                if not row:\n'
    '                    self.send_error(404); return\n'
    '                b64 = row["avatar"] or avatar_of(conn, row["uid"])["avatar"]\n'
    '                if not b64:\n'
    '                    _u = avatar_of(conn, row["uid"])\n'
    '                    b64 = default_avatar_b64(_u["nick"] or _u["name"], row["uid"])\n'
    '                try:',
    "5 comment_avatar fallback",
)

# 6. post_avatar API
rep(
    '                row = conn.execute("SELECT avatar,uid FROM posts WHERE id=?", (pid,)).fetchone()\n'
    '                if not row:\n'
    '                    self.send_error(404); return\n'
    '                b64 = row["avatar"] or avatar_of(conn, row["uid"])["avatar"]\n'
    '                try:',
    '                row = conn.execute("SELECT avatar,uid FROM posts WHERE id=?", (pid,)).fetchone()\n'
    '                if not row:\n'
    '                    self.send_error(404); return\n'
    '                b64 = row["avatar"] or avatar_of(conn, row["uid"])["avatar"]\n'
    '                if not b64:\n'
    '                    _u = avatar_of(conn, row["uid"])\n'
    '                    b64 = default_avatar_b64(_u["nick"] or _u["name"], row["uid"])\n'
    '                try:',
    "6 post_avatar fallback",
)

open(DST, "w", encoding="utf-8").write(src)
print("\n生成 %s，%d 行" % (DST, len(src.splitlines())))
