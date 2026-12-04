# 掌上求生 · 社区

掌上求生 App 与配套社区服务端的完整源码仓库。

## 目录结构

| 目录 | 说明 |
|---|---|
| `android_zss_native/` | 安卓原版（Kotlin + Jetpack Compose，Material 3 / MIUIX） |
| `android_zss_lite/` | 安卓精简版（纯 Java View 体系） |
| `zss_server_migration/` | 社区服务端（Python 标准库 HTTP + SQLite） |
| `ios_zhangshang/` | iOS 构建脚本与 Sileo 仓库 |

## 已实现功能

**App 客户端（三端）**
- 玩家档案查询、战绩、排行榜
- 社区：发帖（图片 / 视频 / 投票）、评论、点赞
- 图片全屏预览 + 双指缩放
- 视频内置播放器（Media3 ExoPlayer / iOS AVPlayer）+ 真实封面
- 私聊 / 群聊 + 极光推送系统通知
- 玩家档案「我的游戏数据」卡片：段位、场数、胜率、KD、伤害等（来自游戏服 personalData）
- 应用内更新检查

**服务端**
- SQLite 存储、帖子/评论/点赞/投票
- 图片 base64 落库与按需 URL 返回
- 视频文件流式返回（支持 Range 拖动）
- 视频自动转码 H.264 + 封面抽帧（兼容各机型）
- 极光推送 REST v3 对接
- 版本检查接口

## 版本

| 端 | 最新版本 |
|---|---|
| 安卓原版 | 3.6 |
| 安卓精简版 | 1.6 |
| iOS | 2.6 |

安装包见 [Releases](../../releases)。v3.6 Release 提供当前最新版四个包，v3.5 Release 保留历史安装包，均采用 ASCII 文件名：

| 系列 | 命名前缀 |
|---|---|
| 安卓原版 | `zss-android-*`（如 `zss-android-3.6-gamedata.apk`） |
| 安卓精简版 | `zss-lite-*`（如 `zss-lite-1.6-gamedata.apk`） |
| iOS | `zss-ios-*`（如 `zss-ios-2.6-gamedata.ipa`）+ `zss-ios-bin-2.6` 裸二进制 |

> 注：GitHub Release 上传不支持中文文件名（会返回 404），故统一使用 ASCII 名称。

## 技术要点

- **安卓**：Compose 单 Activity + 返回栈管理；Coil 图片加载；Media3 ExoPlayer 播放
- **iOS**：SwiftUI + SwiftPM；AVPlayer 播放；AsyncImage 封面
- **服务端**：Python `http.server` 多线程、SQLite WAL、ffmpeg 转码

## 说明

本仓库为源码仓库，不含用户数据库、签名密钥、服务器凭据与逆向工程素材。
