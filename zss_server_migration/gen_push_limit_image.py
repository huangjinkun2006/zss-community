#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""生成「关于系统通知的说明」图文长图，输出 PNG(预览) + JPEG base64(入库)。"""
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
ITEM_H = 122
GAP = 14
FOOT_H = 130

# 说明条目（坦诚告知局限）
ITEMS = [
    ("基础通知正常可用", "私聊/群聊在 App 后台或锁屏时仍能收到通知"),
    ("进程被杀有局限", "App 被系统彻底清理后，部分机型可能收不到"),
    ("厂商通道暂缓接入", "小米/OPPO/vivo 需应用上架商店，暂不满足"),
    ("我们会继续推进", "上架后立即接入厂商通道，大幅提升送达率"),
]
PALETTE = [
    (44, 168, 128),   # 绿（可用）
    (230, 160, 52),   # 橙（局限）
    (215, 90, 90),    # 红（暂缓）
    (47, 111, 237),   # 蓝（推进）
]

H = HEADER_H + 22 + len(ITEMS) * (ITEM_H + GAP) + 8 + FOOT_H
img = Image.new("RGB", (W, H), (242, 245, 250))
d = ImageDraw.Draw(img)

# 顶部 header：真 App 图标
d.rectangle([0, 0, W, HEADER_H], fill=(47, 111, 237))
_icon = Image.open(APP_ICON).convert("RGBA").resize((80, 80), Image.LANCZOS)
_mask = Image.new("L", (80, 80), 0)
ImageDraw.Draw(_mask).rounded_rectangle([0, 0, 79, 79], radius=18, fill=255)
img.paste(_icon, (56, 60), _mask)
d.text((158, 80), "掌上求生", font=font(CJK, 42), fill=(255, 255, 255), anchor="lm")
d.text((158, 138), "关于系统通知的说明", font=font(CJK, 24), fill=(214, 229, 255), anchor="lm")
d.text((W - 56, 108), "2026.12.03", font=font(LAT, 22), fill=(214, 229, 255), anchor="rm")

# 说明条目卡片
y = HEADER_H + 22
for i, (title, desc) in enumerate(ITEMS):
    d.rounded_rectangle([40, y, W - 40, y + ITEM_H], radius=18, fill=(255, 255, 255))
    c = PALETTE[i % len(PALETTE)]
    d.ellipse([68, y + 32, 124, y + 88], fill=c)
    d.text((96, y + 60), str(i + 1), font=font(LAT, 30), fill=(255, 255, 255), anchor="mm")
    d.text((146, y + 42), title, font=font(CJK, 27), fill=(28, 30, 34), anchor="lm")
    d.text((146, y + 86), desc, font=font(CJK, 17), fill=(96, 106, 120), anchor="lm")
    y += ITEM_H + GAP

# 底部落款
y += 8
d.text((W // 2, y + 34), "掌上求生运营团队", font=font(CJK, 21), fill=(96, 106, 120), anchor="mm")
d.text((W // 2, y + 70), "mctop.top · 感谢一路相伴", font=font(CJK, 16), fill=(150, 160, 175), anchor="mm")

png_path = os.path.join(BASE, "push_limit_notice.png")
img.save(png_path)

buf = io.BytesIO()
img.save(buf, format="JPEG", quality=80, optimize=True)
raw = buf.getvalue()
b64 = base64.b64encode(raw).decode("ascii")
with open(os.path.join(BASE, "push_limit_notice.b64"), "w") as f:
    f.write(b64)

print("PNG:", png_path, img.size)
print("JPEG bytes:", len(raw), "base64 chars:", len(b64))
