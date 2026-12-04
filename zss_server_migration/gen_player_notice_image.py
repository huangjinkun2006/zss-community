#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""生成「掌上求生 App 3.5 真实播放器上线」图文长图，输出 PNG(预览) + JPEG base64(入库)。"""
from PIL import Image, ImageDraw, ImageFont
import base64, io, os

BASE = os.path.dirname(os.path.abspath(__file__))
CJK = "/System/Library/Fonts/Hiragino Sans GB.ttc"
LAT = "/System/Library/Fonts/Hiragino Sans GB.ttc"
APP_ICON = os.path.join(os.path.dirname(BASE), "android_zss_native", "app", "src", "main",
                        "res", "mipmap-xxxhdpi", "ic_launcher.png")

def font(path, size):
    return ImageFont.truetype(path, size, index=0)

W = 800
HEADER_H = 196
ITEM_H = 116
GAP = 14
FOOT_H = 130

ITEMS = [
    ("真实播放器组件", "安卓换用 Media3 播放器，播放/暂停/拖动进度条齐全"),
    ("视频封面上线", "社区视频显示真实封面，不再是黑屏，一眼看清内容"),
    ("播放兼容性修复", "服务端自动转码 H.264，解决部分机型视频放不出的问题"),
    ("三端同步更新", "安卓 3.5 / 精简版 1.5 / iOS 2.4，打开 App 即可更新"),
]
PALETTE = [
    (47, 111, 237),   # 蓝
    (44, 168, 128),   # 绿
    (230, 160, 52),   # 橙
    (215, 90, 90),    # 红
]

H = HEADER_H + 22 + len(ITEMS) * (ITEM_H + GAP) + 8 + FOOT_H
img = Image.new("RGB", (W, H), (242, 245, 250))
d = ImageDraw.Draw(img)

# 顶部 header：贴 App 真实启动图标（圆角裁剪到 80×80）
d.rectangle([0, 0, W, HEADER_H], fill=(47, 111, 237))
_icon = Image.open(APP_ICON).convert("RGBA").resize((80, 80), Image.LANCZOS)
_mask = Image.new("L", (80, 80), 0)
ImageDraw.Draw(_mask).rounded_rectangle([0, 0, 79, 79], radius=18, fill=255)
img.paste(_icon, (56, 60), _mask)
d.text((158, 80), "掌上求生", font=font(CJK, 42), fill=(255, 255, 255), anchor="lm")
d.text((158, 138), "真实播放器正式上线", font=font(CJK, 24), fill=(214, 229, 255), anchor="lm")
d.text((W - 56, 108), "2026.12.04", font=font(LAT, 22), fill=(214, 229, 255), anchor="rm")

# 公告条目卡片
y = HEADER_H + 22
for i, (title, desc) in enumerate(ITEMS):
    d.rounded_rectangle([40, y, W - 40, y + ITEM_H], radius=18, fill=(255, 255, 255))
    c = PALETTE[i % len(PALETTE)]
    d.ellipse([68, y + 30, 124, y + 86], fill=c)
    d.text((96, y + 58), str(i + 1), font=font(LAT, 30), fill=(255, 255, 255), anchor="mm")
    d.text((146, y + 40), title, font=font(CJK, 27), fill=(28, 30, 34), anchor="lm")
    d.text((146, y + 82), desc, font=font(CJK, 18), fill=(96, 106, 120), anchor="lm")
    y += ITEM_H + GAP

# 底部落款
y += 8
d.text((W // 2, y + 34), "掌上求生运营团队", font=font(CJK, 21), fill=(96, 106, 120), anchor="mm")
d.text((W // 2, y + 70), "mctop.top · 感谢一路相伴", font=font(CJK, 16), fill=(150, 160, 175), anchor="mm")

png_path = os.path.join(BASE, "player_notice.png")
img.save(png_path)

buf = io.BytesIO()
img.save(buf, format="JPEG", quality=80, optimize=True)
raw = buf.getvalue()
b64 = base64.b64encode(raw).decode("ascii")
with open(os.path.join(BASE, "player_notice.b64"), "w") as f:
    f.write(b64)

print("PNG:", png_path, img.size)
print("JPEG bytes:", len(raw), "base64 chars:", len(b64))
