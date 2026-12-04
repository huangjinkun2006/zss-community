#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""生成「掌上求生 App 更新说明」图文长图，输出 PNG(预览) + JPEG base64(入库)。"""
from PIL import Image, ImageDraw, ImageFont
import base64, io, os

BASE = os.path.dirname(os.path.abspath(__file__))
# 用 macOS 系统黑体：同时含中文/英文/标点，避免 Droid fallback 字体缺英文变方框
CJK = "/System/Library/Fonts/Hiragino Sans GB.ttc"
LAT = "/System/Library/Fonts/Hiragino Sans GB.ttc"
# App 真实启动图标（最高清 mipmap）
APP_ICON = os.path.join(os.path.dirname(BASE), "android_zss_native", "app", "src", "main",
                        "res", "mipmap-xxxhdpi", "ic_launcher.png")

def font(path, size):
    return ImageFont.truetype(path, size, index=0)

W = 800
HEADER_H = 196
ITEM_H = 116
GAP = 14
FOOT_H = 130

# 本次更新条目
ITEMS = [
    ("全新界面 · 现代化改造", "Material 3 设计，统一蓝色主题、圆角卡片与清爽排版"),
    ("苹果同款图标", "全站换成 SF Symbols 风格图标，与 iOS 版一致"),
    ("玩家档案查询", "输入关键词即可查看玩家资料，服务端代理保护隐私"),
    ("游戏战绩查询", "吃鸡数、场均排名、总击杀、总伤害与对局明细"),
    ("社区头像进主页", "点击头像或昵称，直接进入玩家主页"),
    ("屏幕边缘适配", "修复状态栏与手势区遮挡，玩家卡片布局重做"),
    ("返回键修复", "系统返回逐级退出子页面，不再一按就退出"),
]
PALETTE = [
    (47, 111, 237),   # 蓝
    (215, 90, 90),    # 红
    (44, 168, 128),   # 绿
    (230, 160, 52),   # 橙
    (126, 92, 214),   # 紫
    (38, 160, 190),   # 青
    (90, 105, 125),   # 灰蓝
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
d.text((158, 138), "App 更新说明", font=font(CJK, 24), fill=(214, 229, 255), anchor="lm")
d.text((W - 56, 108), "2026.12.03", font=font(LAT, 22), fill=(214, 229, 255), anchor="rm")

# 更新条目卡片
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

png_path = os.path.join(BASE, "app_update_notice.png")
img.save(png_path)

buf = io.BytesIO()
img.save(buf, format="JPEG", quality=80, optimize=True)
raw = buf.getvalue()
b64 = base64.b64encode(raw).decode("ascii")
with open(os.path.join(BASE, "app_update_notice.b64"), "w") as f:
    f.write(b64)

print("PNG:", png_path, img.size)
print("JPEG bytes:", len(raw), "base64 chars:", len(b64))
