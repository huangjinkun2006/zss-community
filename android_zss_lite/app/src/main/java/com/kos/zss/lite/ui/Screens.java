package com.kos.zss.lite.ui;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.kos.zss.lite.R;
import com.kos.zss.lite.api.ApiException;
import com.kos.zss.lite.api.GameApi;
import com.kos.zss.lite.api.SocialApi;
import com.kos.zss.lite.api.Models;
import com.kos.zss.lite.store.Stores;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** 五个主 tab 页面构建器 */
public final class Screens {
    private Screens() {}

    public interface Nav {
        void go(String route, String a, String b, String c);
    }

    // ================= 社区（信息流 + 发布）=================
    public static View community(final Activity act, final Nav nav) {
        final LinearLayout root = UI.vertical(act);
        final ScrollView sv = wrap(act, root);
        root.setTag(nav);

        // 顶部：标题 + 发布按钮（+）
        LinearLayout top = new LinearLayout(act);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(UI.text(act, "社区 · 推荐", 18, UI.INK, true));
        Button add = UI.button(act, "＋ 发布", UI.BLUE, new View.OnClickListener() {
            public void onClick(View v) { communityCompose(act, new Runnable() { public void run() { communityLoad(act, root); } }); }
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.gravity = Gravity.END;
        add.setLayoutParams(blp);
        top.addView(add);
        root.addView(top);

        communityLoad(act, root);
        return sv;
    }

    private static void communityLoad(final Activity act, final LinearLayout root) {
        // 保留顶部标题行（第0个 child），清掉旧列表
        while (root.getChildCount() > 1) root.removeViewAt(root.getChildCount() - 1);
        final String myUid = Stores.CurrentUser.uid();
        UI.async(act, null, new UI.Bg<List<Models.SocialPost>>() {
            public List<Models.SocialPost> run() throws Exception { return SocialApi.fetchFeed(myUid, 30); }
        }, new UI.Ui<List<Models.SocialPost>>() {
            public void ok(List<Models.SocialPost> posts) {
                root.addView(UI.text(act, "最近动态 · " + posts.size() + " 条", 12, UI.GRAY, false));
                if (posts.isEmpty()) {
                    root.addView(UI.text(act, "还没有人发动态，点右上角 ＋ 发第一条吧", 13, UI.GRAY, false));
                    return;
                }
                final Runnable reload = new Runnable() { public void run() { communityLoad(act, root); } };
                for (Models.SocialPost p : posts) root.addView(communityCard(act, p, myUid, navOf(root), reload));
            }
            public void fail(Exception e) { root.addView(UI.text(act, "加载失败：" + UI.msg(e), 13, UI.RED, false)); }
        });
    }

    // communityCard 的 nav 从 root 的 tag 拿不到，改为在 community() 里用匿名类传入；此处用一个静态 holder
    private static Nav navOf(LinearLayout root) { return (Nav) root.getTag(); }

    private static View communityCard(final Activity act, final Models.SocialPost p, final String myUid,
                                      final Nav nav, final Runnable reload) {
        LinearLayout card = UI.card(act);
        // 作者行：头像 + 昵称 + 时间
        LinearLayout head = new LinearLayout(act);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.ImageView av = new android.widget.ImageView(act);
        av.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        int avSize = UI.dp(act, 40);
        av.setLayoutParams(new LinearLayout.LayoutParams(avSize, avSize));
        av.setBackground(UI.rounded(UI.BLUE, 20, act));
        loadBitmapAsync(av, p.avatarUrl, p.avatar);
        head.addView(av);
        LinearLayout meta = UI.vertical(act);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        mlp.setMargins(UI.dp(act, 10), 0, 0, 0);
        meta.setLayoutParams(mlp);
        meta.addView(UI.text(act, p.name.isEmpty() ? "UID " + p.uid : p.name, 14, UI.INK, true));
        meta.addView(UI.text(act, fmtAgo(p.created) + " · UID " + p.uid, 11, UI.GRAY, false));
        head.addView(meta);
        // 作者行进入主页（图片点击改为全屏预览后保留此入口）
        if (nav != null) {
            final String uid = p.uid;
            head.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { nav.go("profile", uid, p.name, ""); }
            });
        }
        card.addView(head);
        // 正文（超长折叠 + 展开）
        if (!p.text.isEmpty()) {
            final TextView tx = UI.text(act, "", 14, UI.INK, false);
            final boolean[] expanded = {false};
            final String full = p.text;
            final int LIMIT = 200;
            if (full.length() > LIMIT) {
                tx.setText(full.substring(0, LIMIT) + "…");
                tx.setMaxLines(6);
            } else tx.setText(full);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            tlp.setMargins(0, UI.dp(act, 10), 0, 0);
            tx.setLayoutParams(tlp);
            card.addView(tx);
            if (full.length() > LIMIT) {
                final Button[] expandH = new Button[1];
                expandH[0] = UI.button(act, "展开全文", UI.GRAY, new View.OnClickListener() {
                    public void onClick(View v) {
                        expanded[0] = !expanded[0];
                        if (expanded[0]) { tx.setText(full); tx.setMaxLines(Integer.MAX_VALUE); expandH[0].setText("收起"); }
                        else { tx.setText(full.substring(0, LIMIT) + "…"); tx.setMaxLines(6); expandH[0].setText("展开全文"); }
                    }
                });
                card.addView(expandH[0]);
            }
        }
        // 图片（feed 走 URL 按需加载；兼容旧 base64）— 点击全屏预览，支持双指缩放
        java.util.List<String> imgs = p.imageUrls.isEmpty() ? p.images : p.imageUrls;
        final int[] imgIdx = {0};
        for (String img : imgs) {
            android.widget.ImageView iv = new android.widget.ImageView(act);
            iv.setAdjustViewBounds(true);
            iv.setMaxHeight(UI.dp(act, 220));
            iv.setScaleType(android.widget.ImageView.ScaleType.FIT_START);
            iv.setBackground(UI.rounded(UI.LINE, 8, act));
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            ilp.setMargins(0, UI.dp(act, 8), 0, 0);
            iv.setLayoutParams(ilp);
            loadBitmapAsync(iv, p.imageUrls.isEmpty() ? "" : img, p.imageUrls.isEmpty() ? img : "");
            final int pos = imgIdx[0]++;
            iv.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (p.imageUrls.isEmpty()) ImageViewer.openBase64(act, p.images, pos);
                    else ImageViewer.openUrls(act, p.imageUrls, pos);
                }
            });
            card.addView(iv);
        }
        // 视频：显示真实封面（黑色兜底），点击用 Media3 ExoPlayer 全屏播放
        for (int vi = 0; vi < p.videoUrls.size(); vi++) {
            final String v = p.videoUrls.get(vi);
            String thumb = vi < p.videoThumbUrls.size() ? p.videoThumbUrls.get(vi) : "";
            card.addView(videoCard(act, thumb, new View.OnClickListener() {
                public void onClick(View vv) { SubScreens.playVideo(act, v); }
            }));
        }
        // 投票区
        if (p.poll != null) card.addView(SubScreens.buildPollView(act, p, myUid, reload));
        // 点赞 / 评论数 / 删除
        LinearLayout actions = new LinearLayout(act);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, UI.dp(act, 8), 0, 0);
        Button like = UI.button(act, (p.liked ? "♥ " : "♡ ") + p.likeCount, p.liked ? UI.PINK : UI.GRAY, new View.OnClickListener() {
            public void onClick(View v) {
                UI.async(act, null, new UI.Bg<int[]>() {
                    public int[] run() throws Exception { return SocialApi.togglePostLike(myUid, p.id); }
                }, new UI.Ui<int[]>() {
                    public void ok(int[] r) { UI.toast(act, r[0] == 1 ? "已点赞" : "已取消"); }
                    public void fail(Exception e) { UI.toast(act, UI.msg(e)); }
                });
            }
        });
        actions.addView(like);
        final LinearLayout commentBox = UI.vertical(act);
        Button commentBtn = UI.button(act, "💬 " + p.commentCount + " 评论", UI.GRAY, new View.OnClickListener() {
            public void onClick(View v) {
                if (commentBox.getChildCount() > 0) { commentBox.removeAllViews(); return; }
                renderComments(act, commentBox, p, myUid);
            }
        });
        actions.addView(commentBtn);
        if (!myUid.isEmpty() && myUid.equals(p.uid)) {
            Button del = UI.button(act, "删除", UI.RED, new View.OnClickListener() {
                public void onClick(View v) {
                    UI.async(act, "删除中…", new UI.Bg<String>() {
                        public String run() throws Exception { SocialApi.deletePost(myUid, p.id); return "ok"; }
                    }, new UI.Ui<String>() {
                        public void ok(String r) { UI.toast(act, "已删除"); }
                        public void fail(Exception e) { UI.toast(act, UI.msg(e)); }
                    });
                }
            });
            actions.addView(del);
        }
        card.addView(actions);
        card.addView(commentBox);
        return card;
    }

    /** 渲染评论区：楼层制 + 楼中楼（parent_id 缩进） */
    private static void renderComments(final Activity act, final LinearLayout box,
                                       final Models.SocialPost post, final String myUid) {
        box.addView(UI.text(act, "—— 评论 ——", 12, UI.GRAY, false));
        if (post.comments.isEmpty()) box.addView(UI.text(act, "还没有评论，来说两句", 12, UI.GRAY, false));
        // 顶层评论（楼层）
        for (Models.SocialComment c : post.comments) {
            if (c.isReply()) continue;
            box.addView(commentRow(act, c, myUid, post, false));
            // 楼中楼：回复该评论的
            for (Models.SocialComment r : post.comments) {
                if (r.parentId == c.id) box.addView(commentRow(act, r, myUid, post, true));
            }
        }
        // 写评论按钮
        box.addView(UI.button(act, "＋ 写评论", UI.BLUE, new View.OnClickListener() {
            public void onClick(View v) { commentCompose(act, post, myUid, 0, box); }
        }));
    }

    /** 单条评论行（isReply 缩进显示） */
    private static View commentRow(final Activity act, final Models.SocialComment c, final String myUid,
                                   final Models.SocialPost post, final boolean isReply) {
        LinearLayout row = UI.card(act);
        if (isReply) row.setPadding(UI.dp(act, 24), UI.dp(act, 10), UI.dp(act, 12), UI.dp(act, 10));
        LinearLayout head = new LinearLayout(act);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.ImageView av = new android.widget.ImageView(act);
        av.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        int sz = UI.dp(act, 28);
        av.setLayoutParams(new LinearLayout.LayoutParams(sz, sz));
        av.setBackground(UI.rounded(UI.GREEN, 14, act));
        loadBitmapAsync(av, c.avatarUrl, c.avatar);
        head.addView(av);
        String who = (c.floor > 0 ? c.floor + "楼 " : "") + (c.name.isEmpty() ? "UID " + c.uid : c.name);
        head.addView(UI.text(act, who, 12, UI.BLUE, true));
        head.addView(UI.text(act, "  " + fmtAgo(c.created), 10, UI.GRAY, false));
        row.addView(head);
        if (!c.text.isEmpty()) row.addView(UI.text(act, c.text, 13, UI.INK, false));
        final int[] cimgIdx = {0};
        for (String img : c.imageUrls) {
            android.widget.ImageView iv = new android.widget.ImageView(act);
            iv.setAdjustViewBounds(true); iv.setMaxHeight(UI.dp(act, 160));
            iv.setScaleType(android.widget.ImageView.ScaleType.FIT_START);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, UI.dp(act, 6), 0, 0); iv.setLayoutParams(lp);
            loadBitmapAsync(iv, img, "");
            final int pos = cimgIdx[0]++;
            iv.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { ImageViewer.openUrls(act, c.imageUrls, pos); }
            });
            row.addView(iv);
        }
        LinearLayout ops = new LinearLayout(act);
        ops.setOrientation(LinearLayout.HORIZONTAL);
        ops.setPadding(0, UI.dp(act, 6), 0, 0);
        Button likeC = UI.button(act, (c.liked ? "♥" : "♡") + c.likeCount, c.liked ? UI.PINK : UI.GRAY, new View.OnClickListener() {
            public void onClick(View v) {
                UI.async(act, null, new UI.Bg<int[]>() {
                    public int[] run() throws Exception { return SocialApi.toggleCommentLike(myUid, c.id); }
                }, new UI.Ui<int[]>() {
                    public void ok(int[] r) { UI.toast(act, r[0] == 1 ? "已赞" : "已取消"); }
                    public void fail(Exception e) { UI.toast(act, UI.msg(e)); }
                });
            }
        });
        ops.addView(likeC);
        // 楼中楼里不再嵌套回复入口（只允许一级回复，避免无限缩进）
        if (!isReply) {
            ops.addView(UI.button(act, "回复", UI.GRAY, new View.OnClickListener() {
                public void onClick(View v) { commentCompose(act, post, myUid, c.id, null); }
            }));
        }
        row.addView(ops);
        return row;
    }

    /** 写评论 / 回复对话框（可加图） */
    private static void commentCompose(final Activity act, final Models.SocialPost post, final String myUid,
                                       final int parentId, final LinearLayout box) {
        final LinearLayout v = UI.vertical(act);
        final EditText et = UI.input(act, parentId > 0 ? "回复评论…" : "说点什么…", "", false);
        et.setSingleLine(false); et.setMinLines(3); v.addView(et);
        final android.graphics.Bitmap[] pick = new android.graphics.Bitmap[1];
        v.addView(UI.button(act, "添加图片", UI.GRAY, new View.OnClickListener() {
            public void onClick(View vv) { PickImage.pickFor(act, new PickImage.Callback() {
                public void onBitmap(android.graphics.Bitmap bmp) { pick[0] = bmp; UI.toast(act, "图片已添加"); }
            }); }
        }));
        new android.app.AlertDialog.Builder(act).setTitle(parentId > 0 ? "回复" : "写评论").setView(v)
            .setPositiveButton("发送", new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface d, int w) {
                    final String t = et.getText().toString().trim();
                    if (t.isEmpty() && pick[0] == null) { UI.toast(act, "请输入内容或加图片"); return; }
                    UI.async(act, "发送中…", new UI.Bg<String>() {
                        public String run() throws Exception {
                            java.util.List<String> imgs = new java.util.ArrayList<>();
                            if (pick[0] != null) imgs.add(SocialApi.b64Of(pick[0], 70));
                            SocialApi.addComment(myUid, post.id, t, parentId,
                                Stores.LocalProfile.effectiveNick(), Stores.LocalProfile.effectiveAvatarBase64(), imgs);
                            return "ok";
                        }
                    }, new UI.Ui<String>() {
                        public void ok(String r) {
                            UI.toast(act, "发送成功");
                            if (box != null) { box.removeAllViews(); renderComments(act, box, post, myUid); }
                        }
                        public void fail(Exception e) { UI.toast(act, UI.msg(e)); }
                    });
                }
            }).setNegativeButton("取消", null).show();
    }

    /** 显示游戏公告（主服纯文本） */
    private static void showAnnouncement(final Activity act) {
        final android.app.AlertDialog[] dlg = new android.app.AlertDialog[1];
        TextView tv = UI.text(act, "加载中…", 14, UI.INK, false);
        tv.setPadding(UI.dp(act, 18), UI.dp(act, 18), UI.dp(act, 18), UI.dp(act, 18));
        ScrollView sv = new ScrollView(act);
        sv.addView(tv);
        dlg[0] = new android.app.AlertDialog.Builder(act).setTitle("📢 游戏公告").setView(sv)
            .setPositiveButton("知道了", null).show();
        UI.async(act, null, new UI.Bg<String>() {
            public String run() throws Exception { return SocialApi.fetchAnnouncement(); }
        }, new UI.Ui<String>() {
            public void ok(String s) { tv.setText(s.isEmpty() ? "暂无公告" : s); }
            public void fail(Exception e) { tv.setText(UI.msg(e)); }
        });
    }

    /** 视频卡片：黑底 + 异步加载封面（CENTER_CROP 铺满）+ 居中播放按钮，点击由调用方处理 */
    public static View videoCard(final Activity act, final String thumbUrl, final View.OnClickListener onClick) {
        android.widget.FrameLayout frame = new android.widget.FrameLayout(act);
        frame.setBackgroundColor(0xFF000000);
        android.widget.FrameLayout.LayoutParams fp = new android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT, UI.dp(act, 200));
        fp.setMargins(0, UI.dp(act, 8), 0, 0);
        frame.setLayoutParams(fp);

        final android.widget.ImageView iv = new android.widget.ImageView(act);
        iv.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        frame.addView(iv, new android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT));

        TextView play = new TextView(act);
        play.setText("▶");
        play.setTextSize(36);
        play.setTextColor(Color.WHITE);
        play.setBackground(UI.rounded(0x99000000, 24, act));
        play.setGravity(Gravity.CENTER);
        play.setPadding(UI.dp(act, 18), UI.dp(act, 6), UI.dp(act, 22), UI.dp(act, 10));
        frame.addView(play, new android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        frame.setOnClickListener(onClick);
        if (thumbUrl != null && !thumbUrl.trim().isEmpty()) {
            final String t = thumbUrl;
            new Thread(new Runnable() {
                public void run() {
                    final android.graphics.Bitmap bmp = SocialApi.bitmapOfUrl(t);
                    if (bmp != null) iv.post(new Runnable() {
                        public void run() { iv.setImageBitmap(bmp); }
                    });
                }
            }).start();
        }
        return frame;
    }

    /** 后台加载图片（URL 或 base64），回到 UI 线程设置，避免阻塞界面 */
    private static void loadBitmapAsync(final android.widget.ImageView iv, final String url, final String b64) {
        new Thread(new Runnable() {
            public void run() {
                final android.graphics.Bitmap bmp = url.isEmpty() ? SocialApi.bitmapOf(b64) : SocialApi.bitmapOfUrl(url);
                if (bmp != null) iv.post(new Runnable() { public void run() { iv.setImageBitmap(bmp); } });
            }
        }).start();
    }

    private static String fmtAgo(int created) {
        if (created <= 0) return "";
        long diff = System.currentTimeMillis() / 1000 - created;
        if (diff < 60) return "刚刚";
        if (diff < 3600) return (diff / 60) + "分钟前";
        if (diff < 86400) return (diff / 3600) + "小时前";
        return (diff / 86400) + "天前";
    }

    private static void communityCompose(final Activity act, final Runnable after) {
        final LinearLayout box = UI.vertical(act);
        final EditText text = UI.input(act, "分享点什么…", "", false);
        text.setSingleLine(false);
        text.setMinLines(4);
        box.addView(text);
        final android.graphics.Bitmap[] picked = new android.graphics.Bitmap[1];
        box.addView(UI.button(act, "添加图片", UI.GRAY, new View.OnClickListener() {
            public void onClick(View v) { PickImage.pickFor(act, new PickImage.Callback() {
                public void onBitmap(android.graphics.Bitmap bmp) { picked[0] = bmp; UI.toast(act, "图片已添加"); }
            }); }
        }));
        final java.util.List<String> videos = new ArrayList<String>();
        final JSONObject[] pollHolder = new JSONObject[1];
        SubScreens.addComposeExtras(act, box, videos, pollHolder);
        new android.app.AlertDialog.Builder(act).setTitle("发动态").setView(box)
            .setPositiveButton("发布", new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface d, int w) {
                    final String t = text.getText().toString().trim();
                    if (t.isEmpty() && picked[0] == null && videos.isEmpty() && pollHolder[0] == null) {
                        UI.toast(act, "请输入内容或添加图片/视频/投票"); return;
                    }
                    UI.async(act, "发布中…", new UI.Bg<String>() {
                        public String run() throws Exception {
                            java.util.List<String> imgs = new ArrayList<>();
                            if (picked[0] != null) imgs.add(SocialApi.b64Of(picked[0], 70));
                            SocialApi.addPost(Stores.CurrentUser.uid(), t, imgs,
                                Stores.LocalProfile.effectiveNick(), Stores.LocalProfile.effectiveAvatarBase64(),
                                videos, pollHolder[0]);
                            return "ok";
                        }
                    }, new UI.Ui<String>() {
                        public void ok(String r) { UI.toast(act, "发布成功"); if (after != null) after.run(); }
                        public void fail(Exception e) { UI.toast(act, UI.msg(e)); }
                    });
                }
            }).setNegativeButton("取消", null).show();
    }

    // ================= 概览 =================
    public static View overview(final Activity act, final Nav nav) {
        final LinearLayout root = UI.vertical(act);
        final ScrollView sv = wrap(act, root);
        loadStats(act, root);
        // 自动刷新定时器
        final Handler h = new Handler(Looper.getMainLooper());
        final Runnable tick = new Runnable() {
            @Override public void run() {
                if (!act.isFinishing()) { loadStats(act, root); h.postDelayed(this, Math.max(5, Stores.Settings.refreshInterval()) * 1000L); }
            }
        };
        h.postDelayed(tick, Math.max(5, Stores.Settings.refreshInterval()) * 1000L);
        sv.setTag(tick);
        return sv;
    }

    private static void loadStats(final Activity act, final LinearLayout root) {
        UI.async(act, null, new UI.Bg<Models.StatsResponse>() {
            public Models.StatsResponse run() throws Exception { return GameApi.fetchStats(); }
        }, new UI.Ui<Models.StatsResponse>() {
            public void ok(Models.StatsResponse s) { renderOverview(act, root, s); }
            public void fail(Exception e) {
                if (root.getChildCount() == 0) {
                    root.addView(UI.text(act, "加载失败：" + UI.msg(e), 14, UI.RED, false));
                    Button retry = UI.button(act, "重试", UI.BLUE, new View.OnClickListener() {
                        public void onClick(View v) { root.removeAllViews(); loadStats(act, root); }
                    });
                    root.addView(retry);
                }
            }
        });
    }

    private static void renderOverview(Activity act, LinearLayout root, Models.StatsResponse s) {
        root.removeAllViews();
        // 服务端时间卡
        LinearLayout timeCard = UI.card(act);
        timeCard.addView(UI.text(act, "服务端实时时间", 13, UI.GRAY, false));
        String datePart = s.iso.length() >= 10 ? s.iso.substring(0, 10) : "—";
        String timePart = "—";
        try {
            SimpleDateFormat f = new SimpleDateFormat("HH:mm:ss", Locale.getDefault());
            f.setTimeZone(TimeZone.getTimeZone("Asia/Shanghai"));
            timePart = f.format(new Date((long) (s.ts * 1000)));
        } catch (Exception ignored) {}
        timeCard.addView(UI.text(act, datePart + "  " + timePart, 18, UI.INK, true));
        root.addView(timeCard);

        // 在线概览
        root.addView(UI.header(act, "当前在线", null));
        LinearLayout grid = grid2(act);
        if (s.online != null) {
            grid.addView(statCard(act, "总在线", String.valueOf(s.online.total), UI.BLUE));
            grid.addView(statCard(act, "大厅", String.valueOf(s.online.lobby), UI.GREEN));
            grid.addView(statCard(act, "等待室", String.valueOf(s.online.waiting), UI.GOLD));
            grid.addView(statCard(act, "游戏中", String.valueOf(s.online.ingame), UI.PURPLE));
        }
        root.addView(grid);

        // 日活
        if (s.dau != null) {
            root.addView(UI.header(act, "日活跃", s.dau.todayDate));
            LinearLayout g2 = grid2(act);
            g2.addView(statCard(act, "今日登录", String.valueOf(s.dau.today), UI.BLUE));
            g2.addView(statCard(act, "昨日同期", String.valueOf(s.dau.yesterday), UI.GRAY));
            root.addView(g2);
        }

        // 甜甜圈
        if (s.modesNow != null && !s.modesNow.isEmpty()) {
            root.addView(UI.header(act, "当前在线 · 各模式占比", "共 " + s.online.total + " 人"));
            LinearLayout card = UI.card(act);
            DrawViews.Donut donut = new DrawViews.Donut(act);
            donut.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UI.dp(act, 200)));
            List<Double> vals = new ArrayList<>();
            for (Models.ModeNow m : s.modesNow) vals.add((double) m.count);
            donut.setData(vals, s.online != null ? s.online.total : 0, null);
            card.addView(donut);
            // 图例
            LinearLayout legend = new LinearLayout(act);
            legend.setOrientation(LinearLayout.HORIZONTAL);
            legend.setGravity(Gravity.CENTER);
            legend.setPadding(0, UI.dp(act, 8), 0, 0);
            for (int i = 0; i < s.modesNow.size() && i < 5; i++) {
                Models.ModeNow m = s.modesNow.get(i);
                TextView t = UI.text(act, "● " + (m.modeCN.isEmpty() ? m.mode : m.modeCN), 11, UI.SUBINK, false);
                t.setTextColor(UI.CHART[i % UI.CHART.length]);
                t.setPadding(UI.dp(act, 6), 0, UI.dp(act, 6), 0);
                legend.addView(t);
            }
            card.addView(legend);
            root.addView(card);
        }

        // 24h 热门 / bar
        if (s.prefer24h != null && !s.prefer24h.modes.isEmpty()) {
            root.addView(UI.header(act, "近 24 小时热门", s.prefer24h.samples + " 样本"));
            LinearLayout card = UI.card(act);
            card.addView(UI.text(act, "统计 24 小时 · 进房 " + s.prefer24h.totalJoins + " 次 · 在线 " + s.prefer24h.totalMinutes + " 分钟", 11, UI.GRAY, false));
            for (int i = 0; i < Math.min(6, s.prefer24h.modes.size()); i++) {
                Models.PreferMode m = s.prefer24h.modes.get(i);
                card.addView(barRow(act, m.modeCN.isEmpty() ? m.mode : m.modeCN, m.pct, UI.CHART[i % UI.CHART.length]));
            }
            root.addView(card);
        }
    }

    // ================= 玩家 =================
    /** tab 用：玩家页 + 概况/趋势合并摘要 */
    public static View playersMerged(final Activity act, final Nav nav) {
        View base = players(act, nav);
        if (!(base instanceof LinearLayout)) return base;
        LinearLayout root = (LinearLayout) base;
        LinearLayout head = new LinearLayout(act);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setBackgroundColor(0xFFF0F4FF);
        head.setPadding(UI.dp(act, 12), UI.dp(act, 10), UI.dp(act, 12), UI.dp(act, 10));
        head.addView(UI.text(act, "数据总览 · 在线 / 游戏中 / 趋势峰值", 13, UI.BLUE, true));
        final TextView[] tv = new TextView[1];
        tv[0] = UI.text(act, "正在加载…", 12, UI.GRAY, false);
        head.addView(tv[0]);
        // 甜甜圈饼图（从概览合并过来）
        final DrawViews.Donut[] donut = new DrawViews.Donut[1];
        donut[0] = new DrawViews.Donut(act);
        donut[0].setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UI.dp(act, 190)));
        head.addView(donut[0]);
        final LinearLayout legend = new LinearLayout(act);
        legend.setOrientation(LinearLayout.HORIZONTAL); legend.setGravity(Gravity.CENTER);
        head.addView(legend);
        root.addView(head); // 放在玩家列表之后
        UI.async(act, null, new UI.Bg<Models.StatsResponse>() { public Models.StatsResponse run() throws Exception {
            return GameApi.fetchStats();
        }}, new UI.Ui<Models.StatsResponse>() { public void ok(Models.StatsResponse st) {
            if (st == null) { tv[0].setText("暂无数据"); return; }
            int peak = st.trend != null && st.trend.peakToday != null ? st.trend.peakToday : 0;
            tv[0].setText("在线 " + st.online.total + " · 游戏中 " + st.online.ingame + " · 今日峰值 " + peak);
            if (st.modesNow != null && !st.modesNow.isEmpty()) {
                java.util.List<Double> vals = new java.util.ArrayList<>();
                for (Models.ModeNow m : st.modesNow) vals.add((double) m.count);
                donut[0].setData(vals, st.online != null ? st.online.total : 0, null);
                legend.removeAllViews();
                for (int i = 0; i < st.modesNow.size() && i < 5; i++) {
                    Models.ModeNow m = st.modesNow.get(i);
                    TextView t = UI.text(act, "● " + (m.modeCN.isEmpty() ? m.mode : m.modeCN), 11, UI.SUBINK, false);
                    t.setTextColor(UI.CHART[i % UI.CHART.length]);
                    t.setPadding(UI.dp(act, 5), 0, UI.dp(act, 5), 0);
                    legend.addView(t);
                }
            }
        }
            public void fail(Exception e) { tv[0].setText("数据加载失败"); }});
        return root;
    }

    public static View players(final Activity act, final Nav nav) {
        final LinearLayout root = UI.vertical(act);
        final EditText search = UI.input(act, "搜索玩家名 / UID", "", false);
        root.addView(search);
        final String[] filters = {"全部", "大厅", "等待室", "游戏中"};
        final LinearLayout filterRow = new LinearLayout(act);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        final int[] selected = {0};
        final Runnable[] rerender = new Runnable[1];
        final Models.StatsResponse[] cache = new Models.StatsResponse[1];
        for (int i = 0; i < filters.length; i++) {
            final int idx = i;
            Button b = UI.button(act, filters[i], idx == 0 ? UI.BLUE : UI.LINE, new View.OnClickListener() {
                public void onClick(View v) {
                    selected[0] = idx;
                    for (int j = 0; j < filterRow.getChildCount(); j++)
                        UI.button(act, "", j == idx ? UI.BLUE : UI.LINE, null);
                    // 重新着色
                    for (int j = 0; j < filterRow.getChildCount(); j++)
                        ((Button) filterRow.getChildAt(j)).setBackground(UI.rounded(j == idx ? UI.BLUE : UI.LINE, 8, act));
                    if (rerender[0] != null) rerender[0].run();
                }
            });
            filterRow.addView(b);
        }
        root.addView(filterRow);
        final LinearLayout listBox = new LinearLayout(act);
        listBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(listBox);

        rerender[0] = new Runnable() {
            public void run() {
                if (cache[0] == null) return;
                renderPlayerList(act, listBox, cache[0], filters[selected[0]], search.getText().toString(), nav);
            }
        };
        search.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) { if (rerender[0] != null) rerender[0].run(); }
            public void afterTextChanged(android.text.Editable s) {}
        });

        UI.async(act, null, new UI.Bg<Models.StatsResponse>() {
            public Models.StatsResponse run() throws Exception { return GameApi.fetchStats(); }
        }, new UI.Ui<Models.StatsResponse>() {
            public void ok(Models.StatsResponse s) {
                cache[0] = s;
                renderPlayerList(act, listBox, s, "全部", "", nav);
                if (s.prefer24h != null && !s.prefer24h.modes.isEmpty()) {
                    root.addView(UI.header(act, "24 小时模式偏好", null));
                    LinearLayout card = UI.card(act);
                    card.addView(UI.text(act, "进房合计 " + s.prefer24h.totalJoins + " 次 · 累计在线 " + s.prefer24h.totalMinutes + " 分钟", 11, UI.GRAY, false));
                    for (int i = 0; i < Math.min(6, s.prefer24h.modes.size()); i++) {
                        Models.PreferMode m = s.prefer24h.modes.get(i);
                        card.addView(barRow(act, m.modeCN.isEmpty() ? m.mode : m.modeCN, m.pct, UI.CHART[i % UI.CHART.length]));
                    }
                    root.addView(card);
                }
            }
            public void fail(Exception e) { listBox.addView(UI.text(act, "加载失败：" + UI.msg(e), 13, UI.RED, false)); }
        });
        return wrap(act, root);
    }

    private static void renderPlayerList(final Activity act, LinearLayout box, Models.StatsResponse s,
                                         String filter, String keyword, final Nav nav) {
        box.removeAllViews();
        List<Models.Player> filtered = new ArrayList<>();
        for (Models.Player p : s.players) {
            if ("大厅".equals(filter) && !p.state.contains("大厅")) continue;
            if ("等待室".equals(filter) && !p.state.contains("等待")) continue;
            if ("游戏中".equals(filter) && !p.state.contains("游戏")) continue;
            if (!keyword.isEmpty() && !p.name.toLowerCase().contains(keyword.toLowerCase()) && !p.uid.contains(keyword)) continue;
            filtered.add(p);
        }
        box.addView(UI.header(act, "在线玩家", "共 " + filtered.size() + " 人"));
        if (filtered.isEmpty()) {
            box.addView(UI.text(act, keyword.isEmpty() ? "当前分类没有在线玩家" : "没有匹配的玩家", 13, UI.GRAY, false));
            return;
        }
        for (final Models.Player p : filtered.subList(0, Math.min(60, filtered.size()))) {
            LinearLayout row = UI.listRow(act, first(p.name), stateColor(p.state), p.name,
                    p.state + (p.room.isEmpty() ? "" : " · 房间 " + p.room) + " · " + lastSeen(p.idle),
                    new View.OnClickListener() {
                        public void onClick(View v) { nav.go("profile", p.uid, p.name, ""); }
                    });
            box.addView(row);
        }
    }
    private static String first(String s) { return s.isEmpty() ? "?" : s.substring(0, 1).toUpperCase(); }
    private static int stateColor(String state) {
        if (state.contains("游戏")) return UI.GREEN;
        if (state.contains("等待")) return UI.GOLD;
        if (state.contains("大厅")) return UI.BLUE;
        return UI.GRAY;
    }
    private static String lastSeen(int idle) {
        if (idle < 5) return "刚刚";
        if (idle < 60) return idle + " 秒前";
        return (idle / 60) + " 分钟前";
    }

    // ================= 趋势 =================
    public static View trend(final Activity act, final Nav nav) {
        final LinearLayout root = UI.vertical(act);
        root.addView(UI.header(act, "在线趋势", null));
        UI.async(act, null, new UI.Bg<Models.StatsResponse>() {
            public Models.StatsResponse run() throws Exception { return GameApi.fetchStats(); }
        }, new UI.Ui<Models.StatsResponse>() {
            public void ok(Models.StatsResponse s) {
                LinearLayout card = UI.card(act);
                card.addView(UI.text(act, "今日 / 昨日同时段在线人数对比", 13, UI.GRAY, false));
                DrawViews.Line line = new DrawViews.Line(act);
                line.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UI.dp(act, 240)));
                if (s.trend != null) line.setData(s.trend.today, s.trend.yesterday);
                card.addView(line);
                root.addView(card);
                if (s.trend != null && s.trend.peakToday != null)
                    root.addView(UI.header(act, "今日峰值", String.valueOf(s.trend.peakToday) + " 人"));
            }
            public void fail(Exception e) { root.addView(UI.text(act, "加载失败：" + UI.msg(e), 13, UI.RED, false)); }
        });
        return wrap(act, root);
    }

    // ================= 排行榜 =================
    public static View rank(final Activity act, final Nav nav) {
        final LinearLayout root = UI.vertical(act);
        final String[] boards = {"score", "today_chiji", "month_chiji", "honour", "vip", "club"};
        final String[] names = {"积分榜", "今日吃鸡", "本月吃鸡", "王者之路", "VIP积分", "军团榜"};
        final LinearLayout tabRow = new LinearLayout(act);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        final int[] selected = {0};
        final LinearLayout listBox = new LinearLayout(act);
        listBox.setOrientation(LinearLayout.VERTICAL);
        final Runnable[] load = new Runnable[1];
        for (int i = 0; i < boards.length; i++) {
            final int idx = i;
            Button b = UI.button(act, names[i], i == 0 ? UI.BLUE : UI.LINE, new View.OnClickListener() {
                public void onClick(View v) {
                    selected[0] = idx;
                    for (int j = 0; j < tabRow.getChildCount(); j++)
                        ((Button) tabRow.getChildAt(j)).setBackground(UI.rounded(j == idx ? UI.BLUE : UI.LINE, 8, act));
                    if (load[0] != null) load[0].run();
                }
            });
            b.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            b.setTextSize(11);
            tabRow.addView(b);
        }
        root.addView(tabRow);
        root.addView(listBox);
        load[0] = new Runnable() {
            public void run() {
                final String board = boards[selected[0]];
                final boolean isClub = "club".equals(board);
                UI.async(act, null, new UI.Bg<Models.RankResponse>() {
                    public Models.RankResponse run() throws Exception { return GameApi.fetchRank(board); }
                }, new UI.Ui<Models.RankResponse>() {
                    public void ok(Models.RankResponse r) {
                        listBox.removeAllViews();
                        listBox.addView(UI.header(act, r.cn.isEmpty() ? names[selected[0]] : r.cn, null));
                        for (final Models.RankRow row : r.rows) {
                            String sub = isClub
                                    ? "等级 " + (row.lv == null ? 0 : row.lv) + " · " + (row.players == null ? 0 : row.players) + " 人 · 皇冠 " + (row.crowns == null ? 0 : row.crowns.longValue())
                                    : "UID " + row.uid;
                            String val = row.value == null ? "" : fmt(row.value);
                            if (!val.isEmpty()) sub += "   " + val;
                            View item = UI.listRow(act, String.valueOf(row.rank == null ? "?" : row.rank),
                                    row.rank != null && row.rank <= 3 ? UI.GOLD : UI.BLUE,
                                    row.name, sub, isClub ? null : new View.OnClickListener() {
                                        public void onClick(View v) { nav.go("profile", row.uid, row.name, ""); }
                                    });
                            listBox.addView(item);
                        }
                    }
                    public void fail(Exception e) {
                        listBox.removeAllViews();
                        String m = (e instanceof ApiException && "E_AUTH".equals(((ApiException) e).code)) ? "请先登录游戏账号" : UI.msg(e);
                        listBox.addView(UI.text(act, m, 13, UI.RED, false));
                    }
                });
            }
        };
        load[0].run();
        return wrap(act, root);
    }
    private static String fmt(double v) {
        if (v >= 10000) return String.format(Locale.getDefault(), "%.0f", v);
        return String.format(Locale.getDefault(), "%.1f", v);
    }

    // ================= 我的 =================
    public static View me(final Activity act, final Nav nav) {
        final LinearLayout root = UI.vertical(act);
        // 顶部：标题 + 公告喇叭
        LinearLayout meHead = new LinearLayout(act);
        meHead.setOrientation(LinearLayout.HORIZONTAL);
        meHead.setGravity(Gravity.CENTER_VERTICAL);
        meHead.setPadding(UI.dp(act, 2), UI.dp(act, 16), UI.dp(act, 2), UI.dp(act, 8));
        meHead.addView(UI.text(act, "我的", 17, UI.INK, true));
        Button horn = UI.button(act, "📢 公告", UI.GOLD, new View.OnClickListener() {
            public void onClick(View v) { showAnnouncement(act); }
        });
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hlp.gravity = Gravity.END;
        horn.setLayoutParams(hlp);
        meHead.addView(horn);
        root.addView(meHead);
        final LinearLayout content = new LinearLayout(act);
        content.setOrientation(LinearLayout.VERTICAL);
        root.addView(content);
        final Runnable[] reload = new Runnable[1];
        reload[0] = new Runnable() {
            public void run() {
                content.removeAllViews();
                if (!Stores.TokenStore.isLoggedIn()) {
                    content.addView(loginCard(act, nav, reload[0]));
                    return;
                }
                final Models.ProfileResponse[] holder = new Models.ProfileResponse[1];
                LinearLayout loading = UI.card(act);
                loading.addView(UI.text(act, "加载中…", 13, UI.GRAY, false));
                content.addView(loading);
                UI.async(act, null, new UI.Bg<Models.ProfileResponse>() {
                    public Models.ProfileResponse run() throws Exception { return GameApi.fetchProfile(); }
                }, new UI.Ui<Models.ProfileResponse>() {
                    public void ok(Models.ProfileResponse p) {
                        holder[0] = p;
                        Stores.LocalProfile.setRemote(p.uid, p.displayName(), Stores.LocalProfile.remoteAvatar());
                        Stores.LocalProfile.bind(p.uid);
                        if (!p.uid.isEmpty()) Stores.CurrentUser.setUid(p.uid);
                        else Stores.CurrentUser.fromToken(Stores.TokenStore.load());
                        renderMe(act, content, p, nav, reload[0]);
                        // 社交库缺昵称时用游戏昵称补齐，避免社区/发帖显示"玩家"或匿名。
                        // 放到后台线程，不阻塞 UI；ensurePeer 不会覆盖服务端已有昵称。
                        final String uidFinal = p.uid;
                        final String nickFinal = p.nick.isEmpty() ? p.name : p.nick;
                        UI.async(act, null, new UI.Bg<Void>() {
                            public Void run() {
                                try {
                                    if (!uidFinal.isEmpty() && !nickFinal.isEmpty()) {
                                        SocialApi.ensurePeer(uidFinal, nickFinal, "");
                                    }
                                } catch (Exception ignored) {}
                                return null;
                            }
                        }, new UI.Ui<Void>() {
                            public void ok(Void v) {}
                            public void fail(Exception e) {}
                        });
                    }
                    public void fail(Exception e) {
                        content.removeAllViews();
                        if ("E_AUTH".equals(((ApiException) e).code)) {
                            Stores.TokenStore.clear();
                            content.addView(loginCard(act, nav, reload[0]));
                        } else content.addView(UI.text(act, "加载失败：" + UI.msg(e), 13, UI.RED, false));
                    }
                });
            }
        };
        reload[0].run();
        return wrap(act, root);
    }

    private static void renderMe(final Activity act, LinearLayout content, final Models.ProfileResponse p,
                                 final Nav nav, final Runnable reload) {
        content.removeAllViews();
        // 资料卡
        LinearLayout card = UI.card(act);
        card.addView(UI.text(act, p.displayName(), 20, UI.INK, true));
        card.addView(UI.text(act, "UID " + p.uid + (p.club.isEmpty() ? "" : " · " + p.club), 12, UI.GRAY, false));
        card.addView(UI.text(act, (p.isNormal() ? "正常" : "封禁") + " · 注册 " + p.createdAt + " · 最近登录 " + p.lastLogin, 11, UI.SUBINK, false));
        card.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { nav.go("profile", p.uid, p.name, ""); }
        });
        content.addView(card);

        // 资产
        content.addView(UI.header(act, "账号概览", "4 项资产"));
        LinearLayout g = grid2(act);
        g.addView(statCard(act, "钻石", fmt(p.diamond), UI.BLUE));
        g.addView(statCard(act, "金币", fmt(p.money), UI.GOLD));
        g.addView(statCard(act, "皇冠", fmt(p.crown), UI.PURPLE));
        g.addView(statCard(act, "充值", fmt(p.pay), UI.PINK));
        content.addView(g);

        // 常用功能
        content.addView(UI.header(act, "常用功能", "原生页面"));
        content.addView(UI.listRow(act, "邮", UI.BLUE, "邮件中心", "查看 / 领取", new View.OnClickListener() {
            public void onClick(View v) { nav.go("mail", "", "", ""); }
        }));
        content.addView(UI.listRow(act, "友", UI.GREEN, "我的好友", null, new View.OnClickListener() {
            public void onClick(View v) { nav.go("friends", "", "", ""); }
        }));
        content.addView(UI.listRow(act, "邀", UI.GOLD, "邀请好友", "已邀 " + p.inviteCount + " 人", new View.OnClickListener() {
            public void onClick(View v) { nav.go("invite", "", "", ""); }
        }));
        content.addView(UI.listRow(act, "团", UI.BLUE, "我的军团", p.club, new View.OnClickListener() {
            public void onClick(View v) { nav.go("club", "", "", ""); }
        }));
        content.addView(UI.listRow(act, "报", UI.ORANGE, "举报玩家", null, new View.OnClickListener() {
            public void onClick(View v) { nav.go("report", "", "", ""); }
        }));
        content.addView(UI.listRow(act, "绑", UI.GREEN, "邮箱绑定", p.emailBound ? p.emailMasked : "未绑定", new View.OnClickListener() {
            public void onClick(View v) { nav.go("bind", "", "", ""); }
        }));
        content.addView(UI.listRow(act, "聊", UI.PURPLE, "消息中心", null, new View.OnClickListener() {
            public void onClick(View v) { nav.go("conversations", "", "", ""); }
        }));

        content.addView(UI.header(act, "账号详情", p.inviteDone() + "/" + p.inviteStatus.length() + " 档"));
        LinearLayout dc = UI.card(act);
        detail(act, dc, "账号状态", p.isNormal() ? "正常" : "已封禁");
        detail(act, dc, "邀请进度", "已邀请 " + p.inviteCount + " 人 · 已领 " + p.inviteDone() + " 档");
        detail(act, dc, "邮箱", p.emailBound ? "已绑定 " + p.emailMasked : "未绑定");
        content.addView(dc);

        content.addView(UI.header(act, "更多", null));
        content.addView(UI.listRow(act, "赞", UI.PINK, "赞助名单", "感谢每一位支持者", new View.OnClickListener() {
            public void onClick(View v) { nav.go("donors", "", "", ""); }
        }));
        content.addView(UI.listRow(act, "设", UI.GRAY, "设置", "服务器 / 刷新 / 外观", new View.OnClickListener() {
            public void onClick(View v) { nav.go("settings", "", "", ""); }
        }));

        Button logout = UI.button(act, "退出登录", UI.RED, new View.OnClickListener() {
            public void onClick(View v) {
                Stores.TokenStore.clear();
                Stores.CurrentUser.fromToken("");
                Stores.LocalProfile.bind("");
                reload.run();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, UI.dp(act, 10), 0, 0);
        logout.setLayoutParams(lp);
        content.addView(logout);
        content.addView(UI.text(act, "掌上求生 · 精简版  |  纯原生 · 兼容 Android 4.4", 10, UI.GRAY, false));
    }

    private static View loginCard(final Activity act, final Nav nav, final Runnable reload) {
        LinearLayout card = UI.card(act);
        card.addView(UI.text(act, "登录游戏账号", 19, UI.INK, true));
        card.addView(UI.text(act, "查看账号资产、详情与全部功能", 12, UI.GRAY, false));
        final EditText acc = UI.input(act, "游戏账号", "", false);
        final EditText pwd = UI.input(act, "游戏密码", "", true);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ip.setMargins(0, UI.dp(act, 10), 0, 0);
        acc.setLayoutParams(ip); pwd.setLayoutParams(ip);
        card.addView(acc);
        card.addView(pwd);
        final TextView error = UI.text(act, "", 12, UI.RED, false);
        error.setPadding(0, UI.dp(act, 8), 0, 0);
        card.addView(error);
        Button login = UI.button(act, "登录", UI.BLUE, new View.OnClickListener() {
            public void onClick(View v) {
                final String a = acc.getText().toString().trim(), pw = pwd.getText().toString();
                if (a.isEmpty() || pw.isEmpty()) { error.setText("请输入账号和密码"); return; }
                UI.async(act, "登录中…", new UI.Bg<Models.LoginResponse>() {
                    public Models.LoginResponse run() throws Exception { return GameApi.login(a, pw, true); }
                }, new UI.Ui<Models.LoginResponse>() {
                    public void ok(Models.LoginResponse r) {
                        Stores.CurrentUser.fromToken(r.token);
                        Stores.LocalProfile.bind(Stores.CurrentUser.uid());
                        reload.run();
                    }
                    public void fail(Exception e) { error.setText(UI.msg(e)); }
                });
            }
        });
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.setMargins(0, UI.dp(act, 12), 0, 0);
        login.setLayoutParams(bp);
        card.addView(login);
        Button reg = UI.button(act, "注册（QQ 邮箱）", UI.GRAY, new View.OnClickListener() {
            public void onClick(View v) { nav.go("register", "", "", ""); }
        });
        reg.setLayoutParams(bp);
        card.addView(reg);
        return card;
    }

    // ---- helpers ----
    private static ScrollView wrap(Context c, LinearLayout root) {
        ScrollView sv = UI.scroll(c);
        sv.setBackgroundColor(UI.BG);
        sv.addView(root);
        return sv;
    }
    private static LinearLayout grid2(Context c) {
        LinearLayout g = new LinearLayout(c);
        g.setOrientation(LinearLayout.HORIZONTAL);
        return g;
    }
    private static View statCard(Context c, String label, String value, int color) {
        LinearLayout b = UI.card(c);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(0, 0, UI.dp(c, 8), 0);
        b.setLayoutParams(lp);
        TextView v = UI.text(c, value, 20, color, true);
        v.setMaxLines(1);
        b.addView(v);
        b.addView(UI.text(c, label, 11, UI.GRAY, false));
        return b;
    }
    private static View barRow(Context c, String label, double pct, int color) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, UI.dp(c, 6), 0, UI.dp(c, 6));
        LinearLayout head = new LinearLayout(c);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.addView(UI.text(c, label, 13, UI.INK, false));
        TextView p = UI.text(c, String.format(Locale.getDefault(), "%.1f%%", pct), 12, UI.GRAY, false);
        p.setGravity(Gravity.RIGHT);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        p.setLayoutParams(plp);
        head.addView(p);
        row.addView(head);
        DrawViews.Bar bar = new DrawViews.Bar(c);
        bar.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UI.dp(c, 10)));
        bar.set((float) (pct / 100.0), color);
        row.addView(bar);
        return row;
    }
    private static void detail(Context c, LinearLayout box, String key, String value) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, UI.dp(c, 5), 0, UI.dp(c, 5));
        TextView k = UI.text(c, key, 12, UI.GRAY, false);
        k.setMinWidth(UI.dp(c, 80));
        row.addView(k);
        TextView v = UI.text(c, value, 12, UI.INK, false);
        v.setMaxLines(1);
        v.setEllipsize(TextUtils.TruncateAt.END);
        v.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(v);
        box.addView(row);
    }
}
