package com.kos.zss.lite.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.method.LinkMovementMethod;
import android.text.style.URLSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.kos.zss.lite.R;
import com.kos.zss.lite.api.ApiException;
import com.kos.zss.lite.api.GameApi;
import com.kos.zss.lite.api.J;
import com.kos.zss.lite.api.Models;
import com.kos.zss.lite.api.SocialApi;
import com.kos.zss.lite.store.Stores;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 二级页面：路由 + 各功能子页 */
public final class SubScreens {
    private SubScreens() {}

    public static View build(final Activity act, final Screens.Nav nav,
                             final String route, final String a, final String b, final String c) {
        if ("settings".equals(route)) return settings(act, nav);
        if ("donors".equals(route)) return donors(act);
        if ("register".equals(route)) return register(act, nav);
        if ("mail".equals(route)) return mail(act);
        if ("friends".equals(route)) return friends(act, nav);
        if ("invite".equals(route)) return invite(act);
        if ("club".equals(route)) return club(act);
        if ("bind".equals(route)) return bind(act);
        if ("report".equals(route)) return report(act, a);
        if ("conversations".equals(route)) return conversations(act, nav);
        if ("chat".equals(route)) return chat(act, nav, a, b, c);
        if ("group_chat".equals(route)) return groupChat(act, nav, parseIntSafe(a), b, c);
        if ("group_members".equals(route)) return groupMembers(act, nav, parseIntSafe(a), b, c);
        if ("create_group".equals(route)) return createGroupScreen(act, nav);
        if ("profile".equals(route)) return profile(act, nav, a, b);
        return UI.text(act, "未知页面", 14, UI.GRAY, false);
    }

    private static ScrollView wrap(Activity act, CharSequence title, LinearLayout body) {
        ScrollView sv = UI.scroll(act);
        sv.setBackgroundColor(UI.BG);
        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.addView(UI.header(act, title.toString(), null));
        root.addView(body);
        int p = UI.dp(act, 14);
        root.setPadding(p, p, p, UI.dp(act, 24));
        sv.addView(root);
        return sv;
    }
    private static LinearLayout vertical(Activity act) {
        LinearLayout b = new LinearLayout(act);
        b.setOrientation(LinearLayout.VERTICAL);
        return b;
    }
    private static String msgOf(String raw, String fallback) {
        try { String m = J.str(J.obj(raw), "msg"); return m.isEmpty() ? fallback : m; }
        catch (Exception e) { return fallback; }
    }
    private static int parseIntSafe(String s) {
        try { return Integer.parseInt(s); } catch (Exception e) { return 0; }
    }

    // ================= 邮件中心 =================
    private static View mail(final Activity act) {
        final LinearLayout body = vertical(act);
        final long openedAt = System.currentTimeMillis();
        loadMail(act, body, openedAt);
        return wrap(act, "邮件中心", body);
    }
    private static void loadMail(final Activity act, final LinearLayout body, final long openedAt) {
        UI.async(act, null, new UI.Bg<String>() {
            public String run() throws Exception { return GameApi.requestRaw("/api/1/mail", "GET", null); }
        }, new UI.Ui<String>() {
            public void ok(String raw) {
                body.removeAllViews();
                JSONObject data = J.obj(J.obj(raw).optJSONObject("data"));
                JSONArray arr = J.arr(data, "mails");
                body.addView(UI.header(act, "邮件总数", String.valueOf(arr.length())));
                int pending = 0;
                for (int i = 0; i < arr.length(); i++) if (!J.bool(arr.optJSONObject(i), "claimed")) pending++;
                body.addView(UI.text(act, "待领取 " + pending + " 封", 12, UI.GOLD, false));
                if (arr.length() == 0) body.addView(UI.text(act, "暂无邮件", 13, UI.GRAY, false));
                for (int i = 0; i < arr.length(); i++) {
                    final JSONObject m = arr.optJSONObject(i);
                    if (m == null) continue;
                    LinearLayout card = UI.card(act);
                    card.addView(UI.text(act, J.str(m, "title"), 15, UI.INK, true));
                    card.addView(UI.text(act, J.str(m, "body"), 12, UI.SUBINK, false));
                    card.addView(UI.text(act, "奖励：" + J.str(m, "rewards_cn"), 12, UI.GOLD, false));
                    final int id = J.intOf(m, "id");
                    boolean claimed = J.bool(m, "claimed");
                    if (!claimed) {
                        Button claim = UI.button(act, "领取", UI.BLUE, new View.OnClickListener() {
                            public void onClick(View v) {
                                Map<String, String> p = new HashMap<>();
                                p.put("id", String.valueOf(id));
                                p.put("w", String.valueOf(openedAt / 1000));
                                UI.async(act, "领取中…", new UI.Bg<String>() {
                                    public String run() throws Exception { return GameApi.requestRaw("/api/1/mail/claim", "POST", p); }
                                }, new UI.Ui<String>() {
                                    public void ok(String r) { UI.toast(act, msgOf(r, "领取成功")); loadMail(act, body, openedAt); }
                                    public void fail(Exception e) { UI.toast(act, UI.msg(e)); }
                                });
                            }
                        });
                        card.addView(claim);
                    } else card.addView(UI.text(act, "已领取", 12, UI.GRAY, false));
                    body.addView(card);
                }
            }
            public void fail(Exception e) { body.addView(UI.text(act, "加载失败：" + UI.msg(e), 13, UI.RED, false)); }
        });
    }

    // ================= 好友 =================
    private static View friends(final Activity act, final Screens.Nav nav) {
        final LinearLayout body = vertical(act);
        final EditText input = UI.input(act, "对方游戏 ID 或账号", "", false);
        body.addView(input);
        Button add = UI.button(act, "发送申请", UI.BLUE, new View.OnClickListener() {
            public void onClick(View v) {
                final String fid = input.getText().toString().trim();
                if (fid.isEmpty()) { UI.toast(act, "请输入对方 ID"); return; }
                Map<String, String> p = new HashMap<>(); p.put("fid", fid);
                UI.async(act, "发送中…", new UI.Bg<String>() {
                    public String run() throws Exception { return GameApi.requestRaw("/friends/add", "POST", p); }
                }, new UI.Ui<String>() {
                    public void ok(String r) { UI.toast(act, msgOf(r, "申请已发送")); }
                    public void fail(Exception e) { UI.toast(act, UI.msg(e)); }
                });
            }
        });
        body.addView(add);
        final String[] tabs = {"好友列表", "好友申请"};
        final LinearLayout tabRow = new LinearLayout(act);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        final int[] sel = {0};
        final LinearLayout listBox = vertical(act);
        final Runnable[] load = new Runnable[1];
        for (int i = 0; i < 2; i++) {
            final int idx = i;
            Button t = UI.button(act, tabs[i], i == 0 ? UI.BLUE : UI.LINE, new View.OnClickListener() {
                public void onClick(View v) {
                    sel[0] = idx;
                    for (int j = 0; j < tabRow.getChildCount(); j++)
                        ((Button) tabRow.getChildAt(j)).setBackground(UI.rounded(j == idx ? UI.BLUE : UI.LINE, 8, act));
                    load[0].run();
                }
            });
            t.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            tabRow.addView(t);
        }
        body.addView(tabRow);
        body.addView(listBox);
        load[0] = new Runnable() {
            public void run() {
                final String fv = sel[0] == 0 ? "list" : "req";
                UI.async(act, null, new UI.Bg<String>() {
                    public String run() throws Exception { return GameApi.requestRaw("/api/1/friends", "GET", one("fv", fv)); }
                }, new UI.Ui<String>() {
                    public void ok(String raw) {
                        listBox.removeAllViews();
                        JSONObject d = J.obj(J.obj(raw).optJSONObject("data"));
                        String key = sel[0] == 0 ? "friends" : "requests";
                        JSONArray arr = J.arr(d, "rows");
                        if (arr.length() == 0) arr = J.arr(d, key);
                        if (arr.length() == 0) arr = J.arr(d, "list");
                        if (arr.length() == 0) listBox.addView(UI.text(act, sel[0] == 0 ? "暂无好友" : "暂无申请", 13, UI.GRAY, false));
                        for (int i = 0; i < arr.length(); i++) {
                            final JSONObject o = arr.optJSONObject(i);
                            if (o == null) continue;
                            final String uid = !J.str(o, "uid").isEmpty() ? J.str(o, "uid") : J.str(o, "fid");
                            String name = !J.str(o, "name").isEmpty() ? J.str(o, "name") : J.str(o, "nick");
                            LinearLayout row = UI.listRow(act, first(name), UI.BLUE, name.isEmpty() ? "UID " + uid : name, "UID " + uid,
                                    new View.OnClickListener() { public void onClick(View v) { nav.go("profile", uid, name, ""); } });
                            if (sel[0] == 1) {
                                LinearLayout actions = new LinearLayout(act);
                                actions.setOrientation(LinearLayout.HORIZONTAL);
                                actions.addView(smallButton(act, "同意", UI.GREEN, new View.OnClickListener() {
                                    public void onClick(View v) { friendAct(act, "/friends/req", two("rid", uid, "act", "accept"), load[0]); }
                                }));
                                actions.addView(smallButton(act, "拒绝", UI.GRAY, new View.OnClickListener() {
                                    public void onClick(View v) { friendAct(act, "/friends/req", two("rid", uid, "act", "reject"), load[0]); }
                                }));
                                ((LinearLayout) row).addView(actions);
                            } else {
                                final String fid = uid;
                                final String fname = name;
                                ((LinearLayout) row).addView(smallButton(act, "私聊", UI.BLUE, new View.OnClickListener() {
                                    public void onClick(View v) { nav.go("chat", uid, fname, ""); }
                                }));
                                ((LinearLayout) row).addView(smallButton(act, "删除", UI.RED, new View.OnClickListener() {
                                    public void onClick(View v) { friendAct(act, "/friends/del", one("fid", fid), load[0]); }
                                }));
                            }
                            listBox.addView(row);
                        }
                    }
                    public void fail(Exception e) { listBox.addView(UI.text(act, "加载失败：" + UI.msg(e), 13, UI.RED, false)); }
                });
            }
        };
        load[0].run();
        return wrap(act, "我的好友", body);
    }
    private static void friendAct(final Activity act, String path, Map<String, String> p, final Runnable reload) {
        UI.async(act, "处理中…", new UI.Bg<String>() {
            public String run() throws Exception { return GameApi.requestRaw(path, "POST", p); }
        }, new UI.Ui<String>() {
            public void ok(String r) { UI.toast(act, msgOf(r, "操作成功")); reload.run(); }
            public void fail(Exception e) { UI.toast(act, UI.msg(e)); }
        });
    }

    // ================= 邀请好友 =================
    private static View invite(final Activity act) {
        final LinearLayout body = vertical(act);
        UI.async(act, null, new UI.Bg<String>() {
            public String run() throws Exception { return GameApi.requestRaw("/api/1/invite", "GET", null); }
        }, new UI.Ui<String>() {
            public void ok(String raw) {
                body.removeAllViews();
                JSONObject d = J.obj(J.obj(raw).optJSONObject("data"));
                final String myUid = J.str(d, "uid");
                int count = J.intOf(d, "invite_count");
                String status = J.str(d, "invite_status");
                body.addView(UI.text(act, "已邀请 " + count + " 人", 18, UI.GOLD, true));
                LinearLayout uidCard = UI.card(act);
                uidCard.addView(UI.text(act, "我的游戏 ID", 12, UI.GRAY, false));
                uidCard.addView(UI.text(act, myUid, 18, UI.INK, true));
                uidCard.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        ClipboardManager cm = (ClipboardManager) act.getSystemService(Context.CLIPBOARD_SERVICE);
                        cm.setPrimaryClip(ClipData.newPlainText("uid", myUid));
                        UI.toast(act, "游戏 ID 已复制");
                    }
                });
                body.addView(uidCard);
                final EditText input = UI.input(act, "绑定邀请人（对方游戏 ID）", "", false);
                body.addView(input);
                body.addView(UI.button(act, "绑定", UI.BLUE, new View.OnClickListener() {
                    public void onClick(View v) {
                        final String inviter = input.getText().toString().trim();
                        if (inviter.isEmpty()) { UI.toast(act, "请输入对方 ID"); return; }
                        UI.async(act, "绑定中…", new UI.Bg<String>() {
                            public String run() throws Exception { return GameApi.requestRaw("/api/1/invite/bind", "POST", one("inviter", inviter)); }
                        }, new UI.Ui<String>() {
                            public void ok(String r) { UI.toast(act, msgOf(r, "绑定成功")); }
                            public void fail(Exception e) { UI.toast(act, UI.msg(e)); }
                        });
                    }
                }));
                body.addView(UI.header(act, "大礼包进度", null));
                StringBuilder sb = new StringBuilder();
                int done = 0;
                for (int i = 0; i < Math.max(11, status.length()); i++) {
                    boolean got = i < status.length() && status.charAt(i) == '1';
                    if (got) done++;
                    sb.append("第 ").append(i + 1).append(" 档：").append(got ? "已领 ✓" : "未解锁").append("\n");
                }
                body.addView(UI.text(act, sb.toString().trim() + "\n（已领 " + done + " 档）", 13, UI.SUBINK, false));
            }
            public void fail(Exception e) { body.addView(UI.text(act, "加载失败：" + UI.msg(e), 13, UI.RED, false)); }
        });
        return wrap(act, "邀请好友", body);
    }

    // ================= 军团榜 =================
    private static View club(final Activity act) {
        final LinearLayout body = vertical(act);
        UI.async(act, null, new UI.Bg<Object[]>() {
            public Object[] run() throws Exception {
                Models.ProfileResponse p = null;
                try { p = GameApi.fetchProfile(); } catch (Exception ignored) {}
                Models.RankResponse r = GameApi.fetchRank("club");
                return new Object[]{ p, r };
            }
        }, new UI.Ui<Object[]>() {
            public void ok(Object[] res) {
                Models.ProfileResponse p = (Models.ProfileResponse) res[0];
                Models.RankResponse r = (Models.RankResponse) res[1];
                final String myClub = (p == null || p.club == null) ? "" : p.club;

                // 顶部：共 N 个军团 · 我已加入：X
                String joined = myClub.isEmpty() ? "未加入军团" : myClub;
                body.addView(UI.text(act, "共 " + r.rows.size() + " 个军团 · 我已加入：" + joined,
                        12, UI.GRAY, false));

                // 我已加入的军团卡片
                if (!myClub.isEmpty()) {
                    Models.RankRow mine = null;
                    for (Models.RankRow row : r.rows) {
                        if (myClub.equals(row.name)) { mine = row; break; }
                    }
                    LinearLayout card = UI.card(act);
                    card.addView(UI.text(act, "我的军团", 12, UI.GRAY, false));
                    card.addView(UI.text(act, myClub, 20, UI.GOLD, true));
                    if (mine != null) {
                        card.addView(UI.text(act, "等级 " + (mine.lv == null ? 0 : mine.lv)
                                + " · 成员 " + (mine.players == null ? 0 : mine.players)
                                + " 人 · 皇冠 " + (mine.crowns == null ? 0 : mine.crowns.longValue()),
                                13, UI.SUBINK, false));
                        card.addView(UI.text(act, "军团榜第 "
                                + (mine.rank == null ? "?" : String.valueOf(mine.rank)) + " 名",
                                13, UI.BLUE, false));
                    }
                    body.addView(card);
                }

                // 军团榜表格（保留原有）
                body.addView(UI.text(act, "#    军团    等级   人数    皇冠", 11, UI.GRAY, false));
                for (int i = 0; i < r.rows.size(); i++) {
                    Models.RankRow row = r.rows.get(i);
                    body.addView(UI.text(act, (row.rank == null ? i + 1 : row.rank) + "    " + row.name
                            + "    Lv." + (row.lv == null ? 0 : row.lv) + "    " + (row.players == null ? 0 : row.players)
                            + "    " + (row.crowns == null ? 0 : row.crowns.longValue()), 12, UI.INK, false));
                }
                body.addView(UI.text(act, "军团创建 / 申请加入 / 退出都在游戏内操作", 11, UI.GRAY, false));
            }
            public void fail(Exception e) { body.addView(UI.text(act, "加载失败：" + UI.msg(e), 13, UI.RED, false)); }
        });
        return wrap(act, "我的军团", body);
    }

    // ================= 邮箱绑定 =================
    private static View bind(final Activity act) {
        final LinearLayout body = vertical(act);
        final EditText email = UI.input(act, "邮箱", "", false);
        final EditText code = UI.input(act, "验证码", "", false);
        body.addView(email);
        final Button send = UI.button(act, "发送验证码", UI.BLUE, new View.OnClickListener() {
            public void onClick(View v) {
                final String e = email.getText().toString().trim();
                if (e.isEmpty()) { UI.toast(act, "请输入邮箱"); return; }
                UI.async(act, "发送中…", new UI.Bg<String>() {
                    public String run() throws Exception { return GameApi.requestRaw("/bind/send", "POST", one("email", e)); }
                }, new UI.Ui<String>() {
                    public void ok(String r) { UI.toast(act, msgOf(r, "验证码已发送")); }
                    public void fail(Exception ex) { UI.toast(act, UI.msg(ex)); }
                });
            }
        });
        body.addView(send);
        body.addView(code);
        body.addView(UI.button(act, "确认绑定", UI.GREEN, new View.OnClickListener() {
            public void onClick(View v) {
                final String e = email.getText().toString().trim(), c = code.getText().toString().trim();
                if (e.isEmpty() || c.isEmpty()) { UI.toast(act, "请填写邮箱和验证码"); return; }
                UI.async(act, "绑定中…", new UI.Bg<String>() {
                    public String run() throws Exception { return GameApi.requestRaw("/bind/do", "POST", two("email", e, "code", c)); }
                }, new UI.Ui<String>() {
                    public void ok(String r) { UI.toast(act, msgOf(r, "绑定成功")); }
                    public void fail(Exception ex) { UI.toast(act, UI.msg(ex)); }
                });
            }
        }));
        return wrap(act, "邮箱绑定", body);
    }

    // ================= 举报 =================
    private static View report(final Activity act, String initialUid) {
        final LinearLayout body = vertical(act);
        body.addView(UI.text(act, "举报对象", 13, UI.GRAY, false));
        final EditText uid = UI.input(act, "对方游戏 ID", initialUid, false);
        body.addView(uid);
        body.addView(UI.text(act, "举报原因（最多 300 字）", 13, UI.GRAY, false));
        final EditText reason = UI.input(act, "例如：使用外挂 / 恶意刷屏 / 挂机", "", false);
        reason.setSingleLine(false);
        reason.setMinLines(4);
        body.addView(reason);
        body.addView(UI.button(act, "提交举报", UI.RED, new View.OnClickListener() {
            public void onClick(View v) {
                final String u = uid.getText().toString().trim(), r = reason.getText().toString().trim();
                if (u.isEmpty() || r.isEmpty()) { UI.toast(act, "请填写完整"); return; }
                UI.async(act, "提交中…", new UI.Bg<String>() {
                    public String run() throws Exception {
                        return GameApi.requestRaw("/api/1/report", "POST", two("target_uid", u, "reason", r));
                    }
                }, new UI.Ui<String>() {
                    public void ok(String x) { UI.toast(act, msgOf(x, "举报已提交")); act.finish(); }
                    public void fail(Exception e) { UI.toast(act, UI.msg(e)); }
                });
            }
        }));
        return wrap(act, "举报玩家", body);
    }

    // ================= 赞助名单 =================
    private static View donors(final Activity act) {
        final LinearLayout body = vertical(act);
        body.addView(UI.text(act, "衷心感谢每一位支持我们的朋友，以及屏幕前仍然热爱求生的你们。名单持续更新 · 排名不分先后。", 13, UI.SUBINK, false));
        final String[] fallbackNames = {"墨镜", "酆宁", "宝多六花", "无感", "王维", "爸爸", "洪秀全", "爱从未走散", "番茄", "妈妈", "鱼籽", "xr66", "衡锐", "冷公子"};
        final String[] fallbackSeals = {"墨", "酆", "宝", "无", "王", "爸", "洪", "爱", "番", "妈", "鱼", "xr", "衡", "冷"};
        final int[] fallbackHue = {210, 280, 330, 30, 150, 15, 100, 350, 5, 320, 190, 250, 120, 200};
        renderDonors(act, body, fallbackNames, fallbackSeals, fallbackHue, false);
        UI.async(act, null, new UI.Bg<String>() {
            public String run() throws Exception { return GameApi.fetchDonateHTML(); }
        }, new UI.Ui<String>() {
            public void ok(String html) {
                Pattern pat = Pattern.compile("hsl\\((\\d+),\\s*(\\d+)%,\\s*(\\d+)%\\)[^>]*>([^<]+)</span>\\s*<span class=\"name\">([^<]+)</span>");
                Matcher m = pat.matcher(html);
                List<String> names = new ArrayList<>(), seals = new ArrayList<>();
                List<Integer> hues = new ArrayList<>();
                while (m.find()) {
                    try {
                        names.add(m.group(5).trim()); seals.add(m.group(4).trim());
                        hues.add(Integer.parseInt(m.group(1)));
                    } catch (Exception ignored) {}
                }
                if (!names.isEmpty()) {
                    renderDonors(act, body, names.toArray(new String[0]), seals.toArray(new String[0]),
                            ints(hues), true);
                }
            }
            public void fail(Exception e) {}
        });
        return wrap(act, "赞助名单", body);
    }
    private static void renderDonors(Activity act, LinearLayout body, String[] names, String[] seals, int[] hues, boolean live) {
        body.removeAllViews();
        body.addView(UI.text(act, "衷心感谢每一位支持我们的朋友，以及屏幕前仍然热爱求生的你们。名单持续更新 · 排名不分先后。", 13, UI.SUBINK, false));
        LinearLayout grid = new LinearLayout(act);
        grid.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < names.length; i++) {
            LinearLayout item = new LinearLayout(act);
            item.setOrientation(LinearLayout.HORIZONTAL);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setBackground(UI.rounded(UI.CARD, 10, act));
            item.setPadding(UI.dp(act, 10), UI.dp(act, 8), UI.dp(act, 10), UI.dp(act, 8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(0, 0, UI.dp(act, 8), UI.dp(act, 8));
            item.setLayoutParams(lp);
            TextView seal = UI.text(act, seals[i], 12, Color.WHITE, true);
            seal.setGravity(Gravity.CENTER);
            seal.setBackground(UI.rounded(hsl(hues[i % hues.length], 75, 48), 7, act));
            seal.setMinWidth(UI.dp(act, 26));
            seal.setPadding(UI.dp(act, 4), UI.dp(act, 4), UI.dp(act, 4), UI.dp(act, 4));
            item.addView(seal);
            TextView nm = UI.text(act, names[i], 13, UI.INK, false);
            nm.setMaxLines(1);
            nm.setPadding(UI.dp(act, 8), 0, 0, 0);
            item.addView(nm);
            grid.addView(item);
            if ((i + 1) % 2 == 0) { body.addView(grid); grid = new LinearLayout(act); grid.setOrientation(LinearLayout.HORIZONTAL); }
        }
        if (grid.getChildCount() > 0) body.addView(grid);
        body.addView(UI.text(act, "共 " + names.length + " 位 · " + (live ? "数据来自服务器实时名单" : "当前显示离线名单"), 11, UI.GRAY, false));
    }
    private static int hsl(int h, int s, int l) {
        float hh = ((h % 360) + 360) % 360 / 360f, ss = s / 100f, ll = l / 100f;
        float c = (1 - Math.abs(2 * ll - 1)) * ss, x = c * (1 - Math.abs((hh * 6) % 2 - 1)), m = ll - c / 2;
        float r = 0, g = 0, b = 0;
        if (hh < 1f / 6) { r = c; g = x; }
        else if (hh < 2f / 6) { r = x; g = c; }
        else if (hh < 3f / 6) { g = c; b = x; }
        else if (hh < 4f / 6) { g = x; b = c; }
        else if (hh < 5f / 6) { r = x; b = c; }
        else { r = c; b = x; }
        return Color.rgb(clamp255(r + m), clamp255(g + m), clamp255(b + m));
    }
    private static int clamp255(float v) { int i = Math.round(v * 255); return Math.max(0, Math.min(255, i)); }
    private static int[] ints(List<Integer> l) { int[] a = new int[l.size()]; for (int i = 0; i < l.size(); i++) a[i] = l.get(i); return a; }

    // ================= 设置 =================
    private static View settings(final Activity act, final Screens.Nav nav) {
        final LinearLayout body = vertical(act);
        // 服务器
        body.addView(UI.text(act, "服务器", 14, UI.INK, true));
        final EditText host = UI.input(act, "IP 或域名", Stores.Settings.host(), false);
        body.addView(host);
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(UI.button(act, "保存并重连", UI.BLUE, new View.OnClickListener() {
            public void onClick(View v) {
                String h = host.getText().toString().trim();
                if (h.isEmpty()) { UI.toast(act, "请输入服务器地址"); return; }
                Stores.Settings.host(h);
                UI.toast(act, "服务器已保存：" + Stores.Settings.baseURL());
            }
        }));
        row.addView(UI.button(act, "恢复默认", UI.GRAY, new View.OnClickListener() {
            public void onClick(View v) {
                Stores.Settings.host(Stores.Settings.DEFAULT_HOST);
                host.setText(Stores.Settings.DEFAULT_HOST);
                UI.toast(act, "已恢复默认服务器");
            }
        }));
        body.addView(row);
        body.addView(UI.text(act, "默认 " + Stores.Settings.DEFAULT_HOST + " · 当前 " + Stores.Settings.baseURL(), 10, UI.GRAY, false));

        // 自动刷新
        body.addView(UI.header(act, "自动刷新", null));
        final long[] intervals = {5, 10, 30, 60};
        LinearLayout ir = new LinearLayout(act);
        ir.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < intervals.length; i++) {
            final long itv = intervals[i];
            Button b = UI.button(act, itv + " 秒", Stores.Settings.refreshInterval() == itv ? UI.BLUE : UI.LINE, new View.OnClickListener() {
                public void onClick(View v) {
                    Stores.Settings.refreshInterval(itv);
                    for (int j = 0; j < ir.getChildCount(); j++)
                        ((Button) ir.getChildAt(j)).setBackground(UI.rounded(Stores.Settings.refreshInterval() == intervals[j] ? UI.BLUE : UI.LINE, 8, act));
                }
            });
            b.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            b.setTextSize(12);
            ir.addView(b);
        }
        body.addView(ir);

        // 外观
        body.addView(UI.header(act, "外观", "重启 App 生效"));
        final String[] looks = {"跟随系统", "浅色", "深色"};
        LinearLayout ar = new LinearLayout(act);
        ar.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            Button b = UI.button(act, looks[i], Stores.Settings.appearance() == i ? UI.BLUE : UI.LINE, new View.OnClickListener() {
                public void onClick(View v) {
                    Stores.Settings.appearance(idx);
                    for (int j = 0; j < ar.getChildCount(); j++)
                        ((Button) ar.getChildAt(j)).setBackground(UI.rounded(Stores.Settings.appearance() == j ? UI.BLUE : UI.LINE, 8, act));
                }
            });
            b.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            b.setTextSize(12);
            ar.addView(b);
        }
        body.addView(ar);

        // 关于
        body.addView(UI.header(act, "关于", null));
        LinearLayout ac = UI.card(act);
        ac.addView(UI.text(act, "版本", 12, UI.GRAY, false));
        ac.addView(UI.text(act, "1.0 精简版 · 兼容 Android 4.4", 14, UI.INK, true));
        ac.addView(UI.text(act, "纯原生实现 · 无第三方依赖 · 直连真服数据", 11, UI.SUBINK, false));
        body.addView(ac);
        return wrap(act, "设置", body);
    }

    // ================= 消息会话列表 =================
    /** tab 用：会话列表 */
    public static View conversationsTab(final Activity act, final Screens.Nav nav) {
        return conversations(act, nav);
    }

    private static View conversations(final Activity act, final Screens.Nav nav) {
        final LinearLayout body = vertical(act);
        // 顶部操作行：建群入口（独立于列表容器，轮询刷新列表时不会被清掉）
        LinearLayout top = new LinearLayout(act);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        Button create = UI.button(act, "＋ 建群", UI.BLUE, new View.OnClickListener() {
            public void onClick(View v) { nav.go("create_group", "", "", ""); }
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.gravity = Gravity.END;
        create.setLayoutParams(clp);
        top.addView(create);
        body.addView(top);
        final LinearLayout listBox = vertical(act);
        body.addView(listBox);
        loadConversationsInto(act, nav, listBox);
        // 会话列表实时轮询：每 5 秒查一次有无新消息（含群消息），有则重绘未读角标
        final Handler h = new Handler(Looper.getMainLooper());
        final int[] after = {0};
        final Runnable tick = new Runnable() {
            public void run() {
                if (!body.isAttachedToWindow()) return;
                UI.async(act, null, new UI.Bg<Integer>() {
                    public Integer run() throws Exception {
                        Models.PollResult pr = SocialApi.pollFull(Stores.CurrentUser.uid(), after[0]);
                        int max = after[0];
                        for (Models.SocialMessage m : pr.messages) if (m.id > max) max = m.id;
                        for (Models.SocialMessage m : pr.groupMessages) if (m.id > max) max = m.id;
                        after[0] = max;
                        return (pr.messages.isEmpty() && pr.groupMessages.isEmpty()) ? 0 : 1;
                    }
                }, new UI.Ui<Integer>() {
                    public void ok(Integer fresh) {
                        if (fresh != null && fresh == 1 && body.isAttachedToWindow()) {
                            listBox.removeAllViews();
                            loadConversationsInto(act, nav, listBox);
                        }
                    }
                    public void fail(Exception e) { /* 静默重试 */ }
                });
                h.postDelayed(this, 5000);
            }
        };
        h.postDelayed(tick, 5000);
        return wrap(act, "消息", body);
    }

    private static void loadConversationsInto(final Activity act, final Screens.Nav nav, final LinearLayout body) {
        UI.async(act, null, new UI.Bg<List<Models.SocialConversation>>() {
            public List<Models.SocialConversation> run() throws Exception {
                return SocialApi.fetchConversations(Stores.CurrentUser.uid());
            }
        }, new UI.Ui<List<Models.SocialConversation>>() {
            public void ok(List<Models.SocialConversation> list) {
                if (list.isEmpty()) body.addView(UI.text(act, "还没有消息，去玩家列表找人聊聊", 13, UI.GRAY, false));
                for (final Models.SocialConversation c : list) {
                    final boolean isGroup = "group".equals(c.kind) || c.peerUid.startsWith("grp_");
                    String sub = c.lastText.isEmpty() ? (c.lastImage.isEmpty() ? "" : "[图片]") : c.lastText;
                    if (isGroup) sub = "[群聊] " + sub + (c.memberCount > 0 ? " · " + c.memberCount + " 人" : "");
                    String title = c.peerName.isEmpty() ? (isGroup ? "群聊" : "UID " + c.peerUid) : c.peerName;
                    View row = UI.listRow(act, isGroup ? "群" : first(c.peerName), isGroup ? UI.GREEN : UI.PURPLE,
                            title, sub + (c.unread > 0 ? "  ·  " + c.unread + " 条未读" : ""),
                            new View.OnClickListener() {
                                public void onClick(View v) {
                                    if (isGroup) {
                                        int gid = c.groupId;
                                        if (gid <= 0 && c.peerUid.startsWith("grp_")) gid = parseIntSafe(c.peerUid.substring(4));
                                        nav.go("group_chat", String.valueOf(gid), c.peerName, c.peerAvatar);
                                    } else {
                                        nav.go("chat", c.peerUid, c.peerName, c.peerAvatar);
                                    }
                                }
                            });
                    body.addView(row);
                }
            }
            public void fail(Exception e) { body.addView(UI.text(act, "加载失败：" + UI.msg(e), 13, UI.RED, false)); }
        });
    }

    // ================= 私聊 =================
    /** 供 Activity 在图片选择回调后刷新聊天 */
    public static Runnable chatReload;

    // ===== 语音消息：录音 / 播放 状态 =====
    private static final int REQ_RECORD_AUDIO = 2001;
    private static final int VOICE_MAX_MS = 60000;
    private static MediaRecorder voiceRecorder = null;
    private static String voiceFilePath = null;
    private static long voiceStartMs = 0;
    private static final Handler voiceHandler = new Handler(Looper.getMainLooper());
    private static Runnable voiceTicker = null;
    private static Runnable voicePermGranted = null;
    private static MediaPlayer voicePlayer = null;
    private static TextView playingVoiceView = null;
    private static String playingVoiceLabel = null;
    private static String playingVoiceToken = null;

    // ===== 仿 Telegram 完整聊天 =====
    private static boolean[] tgSelecting = new boolean[]{false};
    // 气泡主题色（微信绿 / 对方白），统一取色
    private static final int BUBBLE_MINE = 0xFF95EC69, BUBBLE_OTHER = 0xFFFFFFFF;
    // 本地"发送中"消息集合（text 作为 key）：发送时加入，服务端确认回调后移除
    private static final Set<String> tgPending =
            java.util.Collections.synchronizedSet(new java.util.HashSet<String>());
    private static View chat(final Activity act, final Screens.Nav nav,
                             final String peerUid, final String peerName, final String peerAvatar) {
        // 进入聊天页先结束上一页可能残留的录音/播放，避免麦克风被占用或播放器泄漏
        stopVoicePlayback();
        stopVoiceRecordingQuiet();
        final LinearLayout body = vertical(act);
        body.setBackground(new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[]{0xFFE88CC7, 0xFFF9C06B}));
        final LinearLayout msgs = vertical(act);
        msgs.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        body.addView(msgs);
        // 正在输入提示（轮询到对方 typing 时显示）
        final TextView typingView = UI.text(act, "", 12, 0xFF5E6D82, false);
        typingView.setVisibility(View.GONE);
        typingView.setPadding(UI.dp(act, 12), 0, UI.dp(act, 12), UI.dp(act, 2));
        body.addView(typingView);
        tgSelecting[0] = false;
        final LinearLayout inputBar = tgInputBar(act, msgs, peerUid, peerName, peerAvatar);
        body.addView(inputBar);
        final LinearLayout finalMsgs = msgs;
        chatReload = new Runnable() { public void run() { loadChat(act, finalMsgs, peerUid, peerName, peerAvatar); } };
        loadChat(act, msgs, peerUid, peerName, peerAvatar);
        startChatPoll(act, finalMsgs, peerUid, peerName, peerAvatar, typingView);
        return wrap(act, peerName.isEmpty() ? "聊天" : peerName, body);
    }

    // ===== 实时收消息：每 3 秒增量拉取新消息 =====
    // poll 只返回别人发来的消息，当前会话里"别人"就是 peer，用 senderUid 过滤。
    // 页面 view 从 window 分离时自动停止轮询，避免退出后继续请求。
    /** 异步上报正在输入状态（空 Ui 实现，避免 UI.async 回调 NPE） */
    private static void sendTyping(final Activity act, final String target, final boolean typing) {
        if (target == null || target.isEmpty()) return;
        UI.async(act, null, new UI.Bg<String>() {
            public String run() throws Exception {
                SocialApi.sendTyping(Stores.CurrentUser.uid(), target, typing);
                return "ok";
            }
        }, new UI.Ui<String>() {
            public void ok(String r) {}
            public void fail(Exception e) {}
        });
    }

    private static void startChatPoll(final Activity act, final LinearLayout msgs,
                                      final String peerUid, final String peerName, final String peerAvatar,
                                      final TextView typingView) {
        final Handler h = new Handler(Looper.getMainLooper());
        final int[] after = {0};
        final boolean[] left = {false};
        final Runnable tick = new Runnable() {
            public void run() {
                // 页面已销毁则停止，并上报停止输入
                if (!msgs.isAttachedToWindow()) {
                    if (!left[0]) { left[0] = true; sendTyping(act, peerUid, false); }
                    return;
                }
                UI.async(act, null, new UI.Bg<Models.PollResult>() {
                    public Models.PollResult run() throws Exception {
                        Models.PollResult pr = SocialApi.pollFull(Stores.CurrentUser.uid(), after[0]);
                        boolean fresh = false;
                        for (Models.SocialMessage m : pr.messages) {
                            if (m.senderUid != null && m.senderUid.equals(peerUid)) { fresh = true; break; }
                        }
                        if (fresh) {
                            try { SocialApi.markRead(Stores.CurrentUser.uid(), peerUid); } catch (Exception ignored) {}
                        }
                        return pr;
                    }
                }, new UI.Ui<Models.PollResult>() {
                    public void ok(Models.PollResult pr) {
                        if (pr == null || !msgs.isAttachedToWindow()) return;
                        int max = after[0];
                        boolean fresh = false;
                        for (Models.SocialMessage m : pr.messages) {
                            if (m.senderUid != null && m.senderUid.equals(peerUid)) {
                                fresh = true;
                                if (m.id > max) max = m.id;
                            }
                        }
                        after[0] = max;
                        if (fresh) loadChat(act, msgs, peerUid, peerName, peerAvatar);
                        // 正在输入：私聊取 typing[peerUid]
                        List<String> tys = pr.typing.get(peerUid);
                        if (tys != null && !tys.isEmpty()) {
                            typingView.setText((peerName.isEmpty() ? "对方" : peerName) + "正在输入…");
                            typingView.setVisibility(View.VISIBLE);
                        } else {
                            typingView.setVisibility(View.GONE);
                        }
                    }
                    public void fail(Exception e) { /* 静默重试 */ }
                });
                h.postDelayed(this, 3000);
            }
        };
        h.postDelayed(tick, 3000);
    }

    private static LinearLayout tgInputBar(final Activity act, final LinearLayout msgs,
                                          final String peerUid, final String peerName, final String peerAvatar) {
        LinearLayout bar = new LinearLayout(act);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0xCCFFFFFF);
        bar.setPadding(UI.dp(act, 8), UI.dp(act, 6), UI.dp(act, 8), UI.dp(act, 6));
        // 🎤 语音按钮：点击开始录音（显示计时），再点停止并发送；最长 60 秒自动停止
        final TextView recTimer = UI.text(act, "0:00", 12, UI.RED, true);
        recTimer.setVisibility(View.GONE);
        recTimer.setGravity(Gravity.CENTER);
        recTimer.setLayoutParams(new LinearLayout.LayoutParams(UI.dp(act, 50), ViewGroup.LayoutParams.WRAP_CONTENT));
        final Button voiceBtn = UI.button(act, "🎤", UI.GRAY, null);
        voiceBtn.setLayoutParams(new LinearLayout.LayoutParams(UI.dp(act, 42), ViewGroup.LayoutParams.WRAP_CONTENT));
        voiceBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (voiceRecorder != null)
                    stopVoiceRecording(act, msgs, peerUid, peerName, peerAvatar, recTimer, voiceBtn);
                else
                    startVoiceRecording(act, msgs, peerUid, peerName, peerAvatar, recTimer, voiceBtn);
            }
        });
        bar.addView(voiceBtn);
        bar.addView(recTimer);
        final EditText input = UI.input(act, "输入消息", "", false);
        input.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        // 正在输入：空->非空上报 true，停止 2 秒或发送后上报 false
        final Handler typingHandler = new Handler(Looper.getMainLooper());
        final Runnable typingOff = new Runnable() { public void run() { sendTyping(act, peerUid, false); } };
        final boolean[] wasEmpty = {true};
        input.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                boolean empty = s.length() == 0;
                if (!empty && wasEmpty[0]) sendTyping(act, peerUid, true);
                wasEmpty[0] = empty;
                typingHandler.removeCallbacks(typingOff);
                typingHandler.postDelayed(typingOff, 2000);
            }
            public void afterTextChanged(android.text.Editable s) {}
        });
        Button emoji = UI.button(act, "☺", UI.GRAY, new View.OnClickListener() {
            public void onClick(View v) { showEmojiPanel(act, input); }
        });
        emoji.setLayoutParams(new LinearLayout.LayoutParams(UI.dp(act, 42), ViewGroup.LayoutParams.WRAP_CONTENT));
        bar.addView(emoji);
        bar.addView(input);
        Button attach = UI.button(act, "📎", UI.GRAY, new View.OnClickListener() {
            public void onClick(View v) { showAttachPanel(act, input, peerUid, peerName, peerAvatar); }
        });
        attach.setLayoutParams(new LinearLayout.LayoutParams(UI.dp(act, 42), ViewGroup.LayoutParams.WRAP_CONTENT));
        bar.addView(attach);
        Button send = UI.button(act, "➤", UI.BLUE, new View.OnClickListener() {
            public void onClick(View v) {
                typingHandler.removeCallbacks(typingOff);
                sendTyping(act, peerUid, false);
                wasEmpty[0] = true;
                final String t = input.getText().toString().trim();
                final String imgB64 = PickImage.consume(act);
                if (t.isEmpty() && imgB64.isEmpty()) {
                    PickImage.pick(act); return;
                }
                // 发送中：本地 pending 标记（text+时间作为 key），回调后移除
                final String pendingKey = t + "|" + System.currentTimeMillis();
                if (!t.isEmpty()) tgPending.add(pendingKey);
                UI.async(act, "发送中…", new UI.Bg<String>() {
                    public String run() throws Exception {
                        SocialApi.ensurePeer(peerUid, peerName, peerAvatar);
                        SocialApi.sendMessage(Stores.CurrentUser.uid(), peerUid, t, imgB64,
                            Stores.LocalProfile.effectiveNick(), Stores.LocalProfile.effectiveAvatarBase64(), peerName, peerAvatar);
                        return "ok";
                    }
                }, new UI.Ui<String>() {
                    public void ok(String r) {
                        input.setText("");
                        // 刷新后新消息命中 pending，短暂显示"发送中"半勾 ◌
                        loadChat(act, msgs, peerUid, peerName, peerAvatar);
                        msgs.postDelayed(new Runnable() { public void run() {
                            tgPending.remove(pendingKey);
                            loadChat(act, msgs, peerUid, peerName, peerAvatar); // 确认后改为 ✓
                        }}, 700);
                    }
                    public void fail(Exception e) {
                        tgPending.remove(pendingKey);
                        loadChat(act, msgs, peerUid, peerName, peerAvatar);
                        UI.toast(act, UI.msg(e));
                    }
                });
            }
        });
        send.setLayoutParams(new LinearLayout.LayoutParams(UI.dp(act, 46), ViewGroup.LayoutParams.WRAP_CONTENT));
        bar.addView(send);
        return bar;
    }

    private static void showEmojiPanel(final Activity act, final EditText input) {
        LinearLayout p = new LinearLayout(act);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setBackgroundColor(0xFFF5F5F5);
        p.setPadding(UI.dp(act, 10), UI.dp(act, 10), UI.dp(act, 10), UI.dp(act, 10));
        p.addView(UI.text(act, "热门表情", 13, 0xFF333333, true));
        android.widget.HorizontalScrollView hv = new android.widget.HorizontalScrollView(act);
        LinearLayout row = new LinearLayout(act);
        final String[] emojis = {"🥰","🐶","🦊","🍑","🐱","🐸","😻","🐼","🦁","🐯","❤️","👍","🙏","👋","😊","🎉"};
        for (final String e : emojis) {
            Button b = UI.button(act, e, 0x00000000, new View.OnClickListener() {
                public void onClick(View v) { input.setText(input.getText().toString() + e); input.setSelection(input.getText().length()); }
            });
            b.setTextSize(24); row.addView(b);
        }
        hv.addView(row); p.addView(hv);
        p.addView(UI.text(act, "表情符号   GIF   贴纸", 12, 0xFF888888, false));
        android.app.AlertDialog d = new android.app.AlertDialog.Builder(act).setView(p).create();
        d.show();
    }

    // ===== 真文件发送：加号面板「文件」→ 系统文件选择器 → base64 上传 =====
    private static final int REQ_PICK_FILE = 3001;
    private static final int MAX_FILE_BYTES = 1500000; // base64 约 200 万字符，超服务端上限前拦截
    private static String filePeerUid = "", filePeerName = "", filePeerAvatar = "";

    private static void showAttachPanel(final Activity act, final EditText input,
                                        final String peerUid, final String peerName, final String peerAvatar) {
        String[] items = {"相册", "文件", "位置", "文章", "联系人", "音乐"};
        new android.app.AlertDialog.Builder(act).setTitle("添加附件")
            .setItems(items, new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface d, int which) {
                    if (which == 0) UI.toast(act, "相册：请在输入栏选图发送");
                    else if (which == 1) pickFile(act, peerUid, peerName, peerAvatar);
                    else if (which == 5) UI.toast(act, "音乐暂未开放");
                    else UI.toast(act, items[which] + " 暂未开放");
                }
            }).show();
    }

    /** 打开系统文件选择器（ACTION_OPEN_DOCUMENT，minSdk19 可用） */
    private static void pickFile(Activity act, String peerUid, String peerName, String peerAvatar) {
        filePeerUid = peerUid == null ? "" : peerUid;
        filePeerName = peerName == null ? "" : peerName;
        filePeerAvatar = peerAvatar == null ? "" : peerAvatar;
        try {
            android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);
            intent.setType("*/*");
            intent.addCategory(android.content.Intent.CATEGORY_OPENABLE);
            act.startActivityForResult(intent, REQ_PICK_FILE);
        } catch (Exception e) {
            UI.toast(act, "无法打开文件选择器：" + e.getMessage());
        }
    }

    /** 由 MainActivity.onActivityResult 转发：读取 Uri → 校验大小 → base64 → 调用 sendMessage 发送 */
    public static void onFileResult(final Activity act, int requestCode, int resultCode,
                                    final android.content.Intent data) {
        if (requestCode != REQ_PICK_FILE || resultCode != Activity.RESULT_OK
                || data == null || data.getData() == null) return;
        final android.net.Uri uri = data.getData();
        UI.async(act, "读取文件中…", new UI.Bg<String[]>() {
            public String[] run() throws Exception {
                String name = displayNameOf(act, uri);
                byte[] bytes = readUriBytes(act, uri, MAX_FILE_BYTES);
                return new String[]{ name, Base64.encodeToString(bytes, Base64.NO_WRAP) };
            }
        }, new UI.Ui<String[]>() {
            public void ok(String[] payload) {
                final String name = sanitizeFileName(payload[0]);
                final String b64 = payload[1];
                UI.async(act, "发送中…", new UI.Bg<String>() {
                    public String run() throws Exception {
                        SocialApi.ensurePeer(filePeerUid, filePeerName, filePeerAvatar);
                        SocialApi.sendMessage(Stores.CurrentUser.uid(), filePeerUid, "", "",
                                Stores.LocalProfile.effectiveNick(), Stores.LocalProfile.effectiveAvatarBase64(),
                                filePeerName, filePeerAvatar, "", 0, name, b64);
                        return "ok";
                    }
                }, new UI.Ui<String>() {
                    public void ok(String r) {
                        UI.toast(act, "文件已发送：" + name);
                        if (chatReload != null) chatReload.run();
                    }
                    public void fail(Exception e) { UI.toast(act, UI.msg(e)); }
                });
            }
            public void fail(Exception e) { UI.toast(act, UI.msg(e)); }
        });
    }

    /** 读取 Uri 输入流，超过 max 字节立即中止，避免 OOM / 超出服务端 base64 上限 */
    private static byte[] readUriBytes(Activity act, android.net.Uri uri, int max) throws Exception {
        java.io.InputStream in = act.getContentResolver().openInputStream(uri);
        if (in == null) throw new Exception("无法读取文件");
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        try {
            byte[] buf = new byte[8192]; int n; int total = 0;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > max) throw new Exception("文件超过 1.5MB，无法发送");
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } finally { in.close(); }
    }

    /** 从文档 Uri 取文件名：查询 OpenableColumns.DISPLAY_NAME */
    private static String displayNameOf(Activity act, android.net.Uri uri) {
        String n = "";
        String[] proj = {android.provider.OpenableColumns.DISPLAY_NAME};
        try {
            android.database.Cursor c = act.getContentResolver().query(uri, proj, null, null, null);
            if (c != null) {
                try { if (c.moveToFirst()) { int i = c.getColumnIndex(proj[0]); if (i >= 0) n = c.getString(i); } }
                finally { c.close(); }
            }
        } catch (Exception ignored) {}
        return (n == null || n.isEmpty()) ? "file" : n;
    }

    /** 文件名清洗：去路径分隔符与非法字符，限制 100 字符 */
    private static String sanitizeFileName(String name) {
        if (name == null) name = "";
        String s = name.replace('\\', '_').replace('/', '_').replace(':', '_')
                       .replace('*', '_').replace('?', '_').replace('"', '_')
                       .replace('<', '_').replace('>', '_').replace('|', '_').trim();
        if (s.length() > 100) s = s.substring(0, 100);
        return s.isEmpty() ? "file" : s;
    }
    private static void loadChat(final Activity act, final LinearLayout msgs, final String peerUid,
                                 final String peerName, final String peerAvatar) {
        UI.async(act, null, new UI.Bg<List<Models.SocialMessage>>() {
            public List<Models.SocialMessage> run() throws Exception {
                SocialApi.ensurePeer(peerUid, peerName, peerAvatar);
                return SocialApi.fetchMessages(Stores.CurrentUser.uid(), peerUid);
            }
        }, new UI.Ui<List<Models.SocialMessage>>() {
            public void ok(List<Models.SocialMessage> list) {
                msgs.removeAllViews();
                // 顶部在线状态：先用最后消息时间推断即时展示，再用服务端真实 lastActive 刷新
                long peerLast = -1;
                for (Models.SocialMessage pm : list) {
                    if (!pm.mine && pm.created > 0) peerLast = pm.created * 1000L;
                }
                final TextView statusV = UI.text(act, onlineStatusText(peerLast), 12, 0xFF5E6D82, false);
                statusV.setPadding(UI.dp(act, 12), UI.dp(act, 6), UI.dp(act, 12), UI.dp(act, 2));
                msgs.addView(statusV);
                UI.async(act, null, new UI.Bg<Long>() {
                    public Long run() throws Exception {
                        Models.SocialProfile sp = SocialApi.getProfile(peerUid);
                        return (sp != null && sp.lastActive > 0) ? sp.lastActive * 1000L : -1L;
                    }
                }, new UI.Ui<Long>() {
                    public void ok(Long lastActiveMillis) { statusV.setText(onlineStatusText(lastActiveMillis)); }
                    public void fail(Exception e) { /* 拉取失败保留近似显示 */ }
                });
                if (list.isEmpty()) { msgs.addView(UI.text(act, "还没有消息，打个招呼吧", 12, 0xFF666666, false)); return; }
                // 置顶消息横幅（仿 Telegram）
                LinearLayout pinBar = new LinearLayout(act);
                pinBar.setOrientation(LinearLayout.HORIZONTAL);
                pinBar.setBackgroundColor(0xB3FFFFFF);
                pinBar.setPadding(UI.dp(act, 12), UI.dp(act, 9), UI.dp(act, 12), UI.dp(act, 9));
                pinBar.addView(UI.text(act, "📌 置顶消息 #" + list.size(), 12, UI.BLUE, true));
                msgs.addView(pinBar);
                // 日期分隔
                TextView date = UI.text(act, "今天", 11, 0xFF666666, false);
                date.setGravity(Gravity.CENTER);
                date.setBackground(UI.rounded(0x99FFFFFF, 12, act));
                date.setPadding(UI.dp(act, 10), UI.dp(act, 4), UI.dp(act, 10), UI.dp(act, 4));
                LinearLayout dp = new LinearLayout(act);
                dp.setGravity(Gravity.CENTER);
                dp.addView(date);
                msgs.addView(dp);
                final String myAvatarB64 = Stores.LocalProfile.effectiveAvatarBase64();
                int[] palette = {0xFFFF8C00, 0xFF2196F3, 0xFF9C27B0, 0xFF4CAF50, 0xFFF44336, 0xFF009688};
                for (Models.SocialMessage m : list) {
                    // 已撤回：居中灰字提示，不再渲染气泡/头像
                    if (m.recalled) {
                        TextView rt = UI.text(act, recallLabel(m, peerName), 12, 0xFF888888, false);
                        rt.setGravity(Gravity.CENTER);
                        LinearLayout rp = new LinearLayout(act);
                        rp.setGravity(Gravity.CENTER);
                        rp.setPadding(0, UI.dp(act, 6), 0, UI.dp(act, 6));
                        rp.addView(rt);
                        msgs.addView(rp);
                        continue;
                    }
                    boolean mine = m.mine;
                    LinearLayout wrap = new LinearLayout(act);
                    wrap.setOrientation(LinearLayout.HORIZONTAL);
                    wrap.setGravity(mine ? Gravity.RIGHT : Gravity.LEFT);
                    wrap.setPadding(UI.dp(act, 6), UI.dp(act, 4), UI.dp(act, 6), UI.dp(act, 4));
                    wrap.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                    // 长按只负责触发，具体操作交给独立 handler（delegate 解耦）
                    final Models.SocialMessage fm = m;
                    wrap.setOnLongClickListener(new View.OnLongClickListener() {
                        public boolean onLongClick(View v) {
                            showChatLongPressMenu(act, msgs, peerUid, peerName, peerAvatar, fm, "dm", null);
                            return true;
                        }
                    });

                    // 气泡卡片：16dp 圆角 + 统一主题色；最大宽度 = 屏宽 - 32dp
                    final int bubbleMaxW = act.getResources().getDisplayMetrics().widthPixels - UI.dp(act, 32);
                    LinearLayout bubble = new LinearLayout(act) {
                        @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                            int capped = android.view.View.MeasureSpec.makeMeasureSpec(
                                    bubbleMaxW, android.view.View.MeasureSpec.AT_MOST);
                            super.onMeasure(capped, heightMeasureSpec);
                        }
                    };
                    bubble.setOrientation(LinearLayout.VERTICAL);
                    bubble.setBackground(UI.rounded(mine ? BUBBLE_MINE : BUBBLE_OTHER, 16, act));
                    bubble.setPadding(UI.dp(act, 12), UI.dp(act, 10), UI.dp(act, 12), UI.dp(act, 10));
                    bubble.setLayoutParams(new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                    // 发送者名（彩色）+ 标签 + 时间
                    LinearLayout head = new LinearLayout(act);
                    head.setOrientation(LinearLayout.HORIZONTAL);
                    head.setGravity(Gravity.CENTER_VERTICAL);
                    String dn = mine ? (Stores.LocalProfile.effectiveNick().isEmpty() ? "我" : Stores.LocalProfile.effectiveNick())
                                     : (peerName.isEmpty() ? "玩家" : peerName);
                    int nc = palette[Math.abs(dn.hashCode()) % palette.length];
                    TextView nameV = UI.text(act, dn, 12, nc, true);
                    head.addView(nameV);
                    head.addView(UI.text(act, mine ? " 我 " : " 频道 ", 10, 0xFF888888, false));
                    // 时间椭圆胶囊（半透明灰底）
                    TextView timeV = UI.text(act, fmtTime(m.created), 10, 0xFFDDDDDD, false);
                    timeV.setBackground(UI.rounded(0x99000000, 999, act));
                    timeV.setPadding(UI.dp(act, 6), UI.dp(act, 2), UI.dp(act, 6), UI.dp(act, 2));
                    LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    tlp.setMargins(UI.dp(act, 6), 0, 0, 0);
                    timeV.setLayoutParams(tlp);
                    head.addView(timeV);
                    // 已读三态勾：发送中 ◌ / 已送达 ✓ / 已读 ✓✓（仅自己发的）
                    if (mine) {
                        String tick = isTgPending(m.text) ? " ◌" : (m.read ? " ✓✓" : " ✓");
                        head.addView(UI.text(act, tick, 11, UI.BLUE, true));
                    }
                    bubble.addView(head);
                    // 正文（解析引用 > / 话题 # / 链接）
                    if (!m.text.isEmpty()) {
                        for (String line : m.text.split("\n")) {
                            if (line.startsWith(">")) {
                                LinearLayout quote = new LinearLayout(act);
                                android.graphics.drawable.GradientDrawable qbg = UI.rounded(0xFFFFF4E8, 4, act);
                                quote.setBackground(qbg);
                                View barv = new View(act);
                                barv.setBackgroundColor(0xFFFF8C00);
                                barv.setLayoutParams(new LinearLayout.LayoutParams(UI.dp(act, 3), ViewGroup.LayoutParams.MATCH_PARENT));
                                quote.addView(barv);
                                // 引用行单行显示，超长省略号
                                TextView qtv = UI.text(act, line.substring(1).trim(), 12, 0xFF666666, false);
                                qtv.setSingleLine(true);
                                qtv.setEllipsize(TextUtils.TruncateAt.END);
                                quote.addView(qtv);
                                bubble.addView(quote);
                            } else if (line.startsWith("#")) {
                                bubble.addView(UI.text(act, line, 13, UI.BLUE, false));
                            } else if (line.contains("http")) {
                                // http(s) 链接可点击
                                bubble.addView(linkifiedText(act, line, 13, 0xFFFF8C00));
                            } else {
                                bubble.addView(UI.text(act, line, 13, UI.INK, false));
                            }
                        }
                    }
                    // 语音气泡：▶ + 时长，宽度按时长伸缩；点击播放，再点停止
                    if (fm.voice != null && !fm.voice.isEmpty()) {
                        final int vdur = fm.voiceMs > 0 ? fm.voiceMs : 1000;
                        final String vlabel = "▶ " + fmtVoiceDur(vdur);
                        final TextView vb = UI.text(act, vlabel, 14, mine ? 0xFF1A1A1A : 0xFF333333, true);
                        int vw = UI.dp(act, Math.min(220, Math.max(110, 90 + vdur / 1000 * 5)));
                        vb.setLayoutParams(new LinearLayout.LayoutParams(vw, ViewGroup.LayoutParams.WRAP_CONTENT));
                        vb.setBackground(UI.rounded(mine ? 0x6688C055 : 0x66AAAAAA, 10, act));
                        vb.setPadding(UI.dp(act, 10), UI.dp(act, 6), UI.dp(act, 10), UI.dp(act, 6));
                        vb.setGravity(Gravity.CENTER_VERTICAL);
                        final String vtoken = fm.id + "|" + fm.voice.hashCode();
                        vb.setOnClickListener(new View.OnClickListener() {
                            public void onClick(View v) { toggleVoicePlay(act, vb, vlabel, fm.voice, vdur, vtoken); }
                        });
                        bubble.addView(vb);
                    }
                    if (!m.image.isEmpty()) {
                        android.widget.ImageView iv = new android.widget.ImageView(act);
                        iv.setAdjustViewBounds(true);
                        iv.setMaxWidth(UI.dp(act, 200));
                        iv.setMaxHeight(UI.dp(act, 160));
                        android.graphics.Bitmap bmp = SocialApi.bitmapOf(m.image);
                        if (bmp != null) iv.setImageBitmap(bmp);
                        bubble.addView(iv);
                    }
                    // 文件卡片：📄 文件名 + 大小（base64 只在点击打开时解码，列表里不解码）
                    if (fm.file != null && !fm.file.isEmpty()) {
                        final String rawName = (fm.fileName == null || fm.fileName.isEmpty()) ? "文件" : fm.fileName;
                        String disp = rawName.length() > 40 ? rawName.substring(0, 40) + "…" : rawName;
                        final String b64 = fm.file;
                        TextView fc = UI.text(act, "📄 " + disp + "\n" + fileSizeLabel(b64),
                                13, mine ? 0xFF1A1A1A : 0xFF333333, true);
                        fc.setBackground(UI.rounded(mine ? 0x6688C055 : 0x66AAAAAA, 10, act));
                        fc.setPadding(UI.dp(act, 10), UI.dp(act, 8), UI.dp(act, 10), UI.dp(act, 8));
                        fc.setLayoutParams(new LinearLayout.LayoutParams(
                                UI.dp(act, 200), ViewGroup.LayoutParams.WRAP_CONTENT));
                        fc.setOnClickListener(new View.OnClickListener() {
                            public void onClick(View v) { showFileActions(act, rawName, b64); }
                        });
                        bubble.addView(fc);
                    }
                    // 头像
                    String avatarB64 = mine ? myAvatarB64 : (m.senderAvatar == null || m.senderAvatar.isEmpty() ? peerAvatar : m.senderAvatar);
                    android.widget.ImageView av = new android.widget.ImageView(act);
                    android.graphics.Bitmap abmp = SocialApi.bitmapOf(avatarB64);
                    if (abmp != null) av.setImageBitmap(abmp);
                    else av.setBackgroundColor(UI.LINE);
                    av.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
                    int as = UI.dp(act, 30);
                    LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(as, as);
                    alp.setMargins(UI.dp(act, 6), 0, UI.dp(act, 6), 0);
                    av.setLayoutParams(alp);

                    if (mine) { wrap.addView(av); wrap.addView(bubble); }
                    else { wrap.addView(av); wrap.addView(bubble); }
                    msgs.addView(wrap);
                }
            }
            public void fail(Exception e) { msgs.addView(UI.text(act, "加载失败：" + UI.msg(e), 12, UI.RED, false)); }
        });
    }
    private static String fmtTime(int created) {
        try { return new java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(new java.util.Date(created * 1000L)); }
        catch (Exception e) { return ""; }
    }

    // ================= 语音消息：录音 / 播放 辅助 =================
    /** 时长格式化：毫秒 -> 0:08 */
    private static String fmtVoiceDur(int ms) {
        int s = Math.max(0, ms / 1000);
        return (s / 60) + ":" + String.format(Locale.getDefault(), "%02d", s % 60);
    }

    /** 麦克风权限结果，由 MainActivity.onRequestPermissionsResult 转发过来 */
    public static void onVoicePermissionResult(Activity act, int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode != REQ_RECORD_AUDIO) return;
        boolean granted = grantResults != null && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        Runnable cb = voicePermGranted;
        voicePermGranted = null;
        if (granted) {
            if (cb != null) cb.run();
        } else {
            UI.toast(act, "未获得麦克风权限，无法发送语音");
        }
    }

    private static boolean hasRecordPermission(Activity act) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true; // 安装时已授权
        return PackageManager.PERMISSION_GRANTED ==
                act.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO);
    }

    /** 开始录音：AAC / MPEG_4，最长 60 秒；无权限时先申请，拒绝给 toast */
    private static void startVoiceRecording(final Activity act, final LinearLayout msgs,
                                            final String peerUid, final String peerName, final String peerAvatar,
                                            final TextView recTimer, final Button voiceBtn) {
        if (!hasRecordPermission(act)) {
            voicePermGranted = new Runnable() {
                public void run() { startVoiceRecording(act, msgs, peerUid, peerName, peerAvatar, recTimer, voiceBtn); }
            };
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                act.requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, REQ_RECORD_AUDIO);
            } else {
                voicePermGranted = null;
                UI.toast(act, "当前系统版本不支持动态申请麦克风权限");
            }
            return;
        }
        if (voiceRecorder != null) return; // 已在录音中
        stopVoicePlayback();               // 录音时停掉正在播放的语音
        MediaRecorder r = new MediaRecorder();
        try {
            java.io.File f = new java.io.File(act.getCacheDir(), "voice_" + System.currentTimeMillis() + ".m4a");
            r.setAudioSource(MediaRecorder.AudioSource.MIC);
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            // 32kbps 单声道：60 秒约 240KB，base64 后约 32 万字符，低于服务端 50 万上限
            r.setAudioEncodingBitRate(32000);
            r.setAudioChannels(1);
            r.setAudioSamplingRate(44100);
            r.setOutputFile(f.getAbsolutePath());
            r.prepare();
            r.start();
            voiceFilePath = f.getAbsolutePath();
            voiceRecorder = r;
            voiceStartMs = System.currentTimeMillis();
            recTimer.setVisibility(View.VISIBLE);
            voiceBtn.setText("⏹");
            UI.toast(act, "开始录音，最长 60 秒");
            startVoiceTicker(act, msgs, peerUid, peerName, peerAvatar, recTimer, voiceBtn);
        } catch (Exception e) {
            try { r.release(); } catch (Exception ignored) {}
            voiceRecorder = null; voiceFilePath = null;
            recTimer.setVisibility(View.GONE);
            voiceBtn.setText("🎤");
            UI.toast(act, "录音启动失败：" + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
        }
    }

    /** 录音计时：每 250ms 刷新，到 60 秒自动停止并发送 */
    private static void startVoiceTicker(final Activity act, final LinearLayout msgs,
                                         final String peerUid, final String peerName, final String peerAvatar,
                                         final TextView recTimer, final Button voiceBtn) {
        stopVoiceTicker();
        voiceTicker = new Runnable() {
            public void run() {
                if (voiceRecorder == null) return;
                long elapsed = System.currentTimeMillis() - voiceStartMs;
                recTimer.setText(fmtVoiceDur((int) elapsed));
                if (elapsed >= VOICE_MAX_MS) {
                    stopVoiceRecording(act, msgs, peerUid, peerName, peerAvatar, recTimer, voiceBtn);
                    return;
                }
                voiceHandler.postDelayed(this, 250);
            }
        };
        voiceHandler.postDelayed(voiceTicker, 250);
    }
    private static void stopVoiceTicker() {
        if (voiceTicker != null) { voiceHandler.removeCallbacks(voiceTicker); voiceTicker = null; }
    }

    /** 停止录音并把音频转 base64 发送（text/image 均为空，走 voice 参数） */
    private static void stopVoiceRecording(final Activity act, final LinearLayout msgs,
                                           final String peerUid, final String peerName, final String peerAvatar,
                                           final TextView recTimer, final Button voiceBtn) {
        MediaRecorder r = voiceRecorder;
        if (r == null) return;
        stopVoiceTicker();
        final int dur = (int) Math.max(100, Math.min(VOICE_MAX_MS, System.currentTimeMillis() - voiceStartMs));
        try { r.stop(); } catch (Exception ignored) {}
        try { r.release(); } catch (Exception ignored) {}
        voiceRecorder = null;
        recTimer.setVisibility(View.GONE);
        voiceBtn.setText("🎤");
        final String path = voiceFilePath;
        voiceFilePath = null;
        if (path == null) return;
        UI.async(act, "发送中…", new UI.Bg<String>() {
            public String run() throws Exception {
                String b64 = Base64.encodeToString(readVoiceFile(path), Base64.NO_WRAP);
                SocialApi.ensurePeer(peerUid, peerName, peerAvatar);
                SocialApi.sendMessage(Stores.CurrentUser.uid(), peerUid, "", "",
                        Stores.LocalProfile.effectiveNick(), Stores.LocalProfile.effectiveAvatarBase64(),
                        peerName, peerAvatar, b64, dur);
                return "ok";
            }
        }, new UI.Ui<String>() {
            public void ok(String r) { deleteVoiceFile(path); loadChat(act, msgs, peerUid, peerName, peerAvatar); }
            public void fail(Exception e) { deleteVoiceFile(path); UI.toast(act, UI.msg(e)); }
        });
    }

    /** 静默停止录音（离开聊天页时调用，不发送） */
    private static void stopVoiceRecordingQuiet() {
        stopVoiceTicker();
        if (voiceRecorder != null) {
            try { voiceRecorder.stop(); } catch (Exception ignored) {}
            try { voiceRecorder.release(); } catch (Exception ignored) {}
            voiceRecorder = null;
        }
        if (voiceFilePath != null) { deleteVoiceFile(voiceFilePath); voiceFilePath = null; }
        voicePermGranted = null;
    }

    private static byte[] readVoiceFile(String path) throws Exception {
        java.io.FileInputStream in = new java.io.FileInputStream(path);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        try {
            byte[] buf = new byte[8192]; int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toByteArray();
        } finally { in.close(); }
    }
    private static void deleteVoiceFile(String path) {
        try { if (path != null) new java.io.File(path).delete(); } catch (Exception ignored) {}
    }

    /** 点语音气泡：同一条再点停止；否则停掉当前的并播放新的（base64 播放时才解码） */
    private static void toggleVoicePlay(final Activity act, final TextView bubble, final String label,
                                        final String voiceB64, final int voiceMs, final String token) {
        if (voiceB64 == null || voiceB64.isEmpty()) { UI.toast(act, "语音数据为空"); return; }
        if (token.equals(playingVoiceToken) && voicePlayer != null) {
            stopVoicePlayback();
            return;
        }
        stopVoicePlayback();
        stopVoiceRecordingQuiet(); // 播放前停掉可能正在进行的录音
        UI.async(act, null, new UI.Bg<String>() {
            public String run() throws Exception {
                byte[] data = Base64.decode(voiceB64, Base64.DEFAULT);
                java.io.File f = new java.io.File(act.getCacheDir(), "vplay_" + System.currentTimeMillis() + ".m4a");
                java.io.FileOutputStream out = new java.io.FileOutputStream(f);
                try { out.write(data); } finally { out.close(); }
                return f.getAbsolutePath();
            }
        }, new UI.Ui<String>() {
            public void ok(String path) {
                MediaPlayer mp = null;
                try {
                    mp = new MediaPlayer();
                    mp.setDataSource(path);
                    mp.prepare();
                    mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                        public void onCompletion(MediaPlayer m) { stopVoicePlayback(); }
                    });
                    mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                        public boolean onError(MediaPlayer m, int what, int extra) {
                            try { m.reset(); m.release(); } catch (Exception ignored) {}
                            if (voicePlayer == m) voicePlayer = null;
                            if (token.equals(playingVoiceToken)) {
                                if (playingVoiceView != null) playingVoiceView.setText(playingVoiceLabel);
                                playingVoiceView = null; playingVoiceLabel = null; playingVoiceToken = null;
                            }
                            deleteVoiceFile(path);
                            UI.toast(act, "语音播放失败");
                            return true;
                        }
                    });
                    mp.start();
                    voicePlayer = mp;
                    playingVoiceView = bubble;
                    playingVoiceLabel = label;
                    playingVoiceToken = token;
                    bubble.setText("⏸ " + fmtVoiceDur(voiceMs) + " 播放中");
                } catch (Exception e) {
                    if (mp != null) { try { mp.release(); } catch (Exception ignored) {} }
                    deleteVoiceFile(path);
                    UI.toast(act, "播放失败：" + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
                }
            }
            public void fail(Exception e) { UI.toast(act, "语音加载失败"); }
        });
    }

    /** 停止当前播放并复位气泡文字 */
    private static void stopVoicePlayback() {
        if (voicePlayer != null) {
            try { if (voicePlayer.isPlaying()) voicePlayer.stop(); } catch (Exception ignored) {}
            try { voicePlayer.release(); } catch (Exception ignored) {}
            voicePlayer = null;
        }
        if (playingVoiceView != null && playingVoiceLabel != null) {
            try { playingVoiceView.setText(playingVoiceLabel); } catch (Exception ignored) {}
        }
        playingVoiceView = null;
        playingVoiceLabel = null;
        playingVoiceToken = null;
    }

    /** 文本中 http(s) 链接转可点击 URLSpan（命中区由富文本自带 span 管理，无需手写 Rect 缓存） */
    private static TextView linkifiedText(Activity act, String text, int sizeSp, int color) {
        TextView tv = UI.text(act, text, sizeSp, color, false);
        SpannableString ss = new SpannableString(text);
        Matcher m = Pattern.compile("https?://[^\\s]+").matcher(text);
        while (m.find()) {
            ss.setSpan(new URLSpan(m.group()), m.start(), m.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        tv.setText(ss);
        tv.setMovementMethod(LinkMovementMethod.getInstance());
        tv.setLinkTextColor(color);
        return tv;
    }

    /** 该文本是否仍在本地"发送中"集合里（key = text|本地时间，按 text 前缀匹配） */
    private static boolean isTgPending(String text) {
        if (text == null || text.isEmpty()) return false;
        String prefix = text + "|";
        synchronized (tgPending) {
            for (String k : tgPending) if (k.startsWith(prefix)) return true;
        }
        return false;
    }

    // ===== 接收文件：卡片点击 → 打开 / 保存到 Downloads =====
    private static final int REQ_WRITE_STORAGE = 3002;
    private static Runnable filePermGranted = null;

    /** 根据 base64 长度估算原始大小，消息列表里不解码 */
    private static String fileSizeLabel(String b64) {
        if (b64 == null) return "0 B";
        int pad = 0;
        for (int i = b64.length() - 1; i >= 0 && b64.charAt(i) == '='; i--) pad++;
        long bytes = Math.max(0, (long) b64.length() * 3L / 4L - pad);
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024L * 1024L) return String.format(Locale.getDefault(), "%.1f KB", bytes / 1024.0);
        return String.format(Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024.0));
    }

    /** 点击文件卡片：打开 / 保存到下载（写外部存储需动态权限） */
    private static void showFileActions(final Activity act, final String rawName, final String b64) {
        if (b64 == null || b64.isEmpty()) { UI.toast(act, "文件数据为空"); return; }
        final String name = sanitizeFileName(rawName);
        new AlertDialog.Builder(act).setTitle("📄 " + name)
            .setItems(new String[]{"打开文件", "保存到下载", "取消"},
                new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int which) {
                        if (which == 2) return;
                        final boolean open = which == 0;
                        Runnable action = new Runnable() {
                            public void run() { saveAndMaybeOpen(act, name, b64, open); }
                        };
                        if (!hasWriteStoragePerm(act)) {
                            filePermGranted = action;
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                act.requestPermissions(
                                    new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE},
                                    REQ_WRITE_STORAGE);
                            } else {
                                filePermGranted = null;
                                UI.toast(act, "当前系统不支持动态申请存储权限");
                            }
                            return;
                        }
                        action.run();
                    }
                }).show();
    }

    /** 存储权限结果，由 MainActivity.onRequestPermissionsResult 转发 */
    public static void onFilePermissionResult(Activity act, int requestCode, int[] grantResults) {
        if (requestCode != REQ_WRITE_STORAGE) return;
        boolean granted = grantResults != null && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        Runnable cb = filePermGranted;
        filePermGranted = null;
        if (granted) { if (cb != null) cb.run(); }
        else UI.toast(act, "未获得存储权限，无法保存文件");
    }

    private static boolean hasWriteStoragePerm(Activity act) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true; // 安装时授权
        return PackageManager.PERMISSION_GRANTED == act.checkSelfPermission(
                android.Manifest.permission.WRITE_EXTERNAL_STORAGE);
    }

    /** 解码 base64 → 保存到 Downloads → 按需 ACTION_VIEW（base64 仅此处解码） */
    private static void saveAndMaybeOpen(final Activity act, final String name,
                                         final String b64, final boolean open) {
        UI.async(act, "处理文件中…", new UI.Bg<String[]>() {
            public String[] run() throws Exception {
                byte[] data = Base64.decode(b64, Base64.DEFAULT);
                android.net.Uri uri = saveFileToDownloads(act, name, data);
                return new String[]{ uri.toString(), mimeOf(name) };
            }
        }, new UI.Ui<String[]>() {
            public void ok(String[] r) {
                if (open) viewFile(act, android.net.Uri.parse(r[0]), r[1]);
                else UI.toast(act, "已保存到下载：" + name);
            }
            public void fail(Exception e) { UI.toast(act, "文件处理失败：" + UI.msg(e)); }
        });
    }

    /** 保存到 Downloads（MediaStore），返回可供 ACTION_VIEW 使用的 content Uri */
    private static android.net.Uri saveFileToDownloads(Activity act, String name, byte[] data) throws Exception {
        String safe = sanitizeFileName(name);
        String mime = mimeOf(safe);
        android.content.ContentValues cv = new android.content.ContentValues();
        cv.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, safe);
        cv.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime);
        java.io.File dir = android.os.Environment.getExternalStoragePublicDirectory(
                android.os.Environment.DIRECTORY_DOWNLOADS);
        if (!dir.exists() && !dir.mkdirs()) throw new Exception("无法创建下载目录");
        java.io.File f = new java.io.File(dir, safe);
        cv.put(android.provider.MediaStore.MediaColumns.DATA, f.getAbsolutePath());
        if (Build.VERSION.SDK_INT >= 29)
            cv.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH,
                    android.os.Environment.DIRECTORY_DOWNLOADS);
        android.net.Uri uri = act.getContentResolver().insert(
                android.provider.MediaStore.Files.getContentUri("external"), cv);
        if (uri == null) throw new Exception("无法创建文件");
        java.io.OutputStream out = act.getContentResolver().openOutputStream(uri);
        if (out == null) throw new Exception("无法写入文件");
        try { out.write(data); } finally { out.close(); }
        return uri;
    }

    /** 用系统应用打开文件（content Uri 无需 FileProvider） */
    private static void viewFile(Activity act, android.net.Uri uri, String mime) {
        try {
            android.content.Intent v = new android.content.Intent(android.content.Intent.ACTION_VIEW);
            v.setDataAndType(uri, mime);
            v.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
            act.startActivity(android.content.Intent.createChooser(v, "打开文件"));
        } catch (Exception e) {
            UI.toast(act, "没有可打开该文件的应用：" + UI.msg(e));
        }
    }

    /** 常见扩展名 → MIME，未知用 application/octet-stream */
    private static String mimeOf(String name) {
        String n = name.toLowerCase(Locale.getDefault());
        if (n.endsWith(".pdf")) return "application/pdf";
        if (n.endsWith(".txt") || n.endsWith(".md") || n.endsWith(".csv")) return "text/plain";
        if (n.endsWith(".html") || n.endsWith(".htm")) return "text/html";
        if (n.endsWith(".json")) return "application/json";
        if (n.endsWith(".doc")) return "application/msword";
        if (n.endsWith(".docx")) return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        if (n.endsWith(".xls")) return "application/vnd.ms-excel";
        if (n.endsWith(".xlsx")) return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
        if (n.endsWith(".ppt")) return "application/vnd.ms-powerpoint";
        if (n.endsWith(".pptx")) return "application/vnd.openxmlformats-officedocument.presentationml.presentation";
        if (n.endsWith(".png")) return "image/png";
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) return "image/jpeg";
        if (n.endsWith(".gif")) return "image/gif";
        if (n.endsWith(".mp3")) return "audio/mpeg";
        if (n.endsWith(".mp4")) return "video/mp4";
        if (n.endsWith(".zip")) return "application/zip";
        return "application/octet-stream";
    }

    /** 自己发的、2 分钟内、未撤回的消息才允许撤回 */
    private static boolean canRecall(Models.SocialMessage m) {
        if (m == null || !m.mine || m.recalled || m.id <= 0 || m.created <= 0) return false;
        long diff = System.currentTimeMillis() / 1000L - m.created;
        return diff < 120L;
    }
    /** 撤回提示文案：我 / 群成员名（或对方名） */
    private static String recallLabel(Models.SocialMessage m, String peerName, Map<String, String> memberNames) {
        if (m.mine) return "你撤回了一条消息";
        String who = "";
        if (memberNames != null && m.senderUid != null) {
            String n = memberNames.get(m.senderUid);
            if (n != null && !n.isEmpty()) who = n;
        }
        if (who.isEmpty() && peerName != null) who = peerName;
        if (who.isEmpty()) who = "对方";
        return who + "撤回了一条消息";
    }
    private static String recallLabel(Models.SocialMessage m, String peerName) { return recallLabel(m, peerName, null); }

    /** 长按菜单：仅弹出选项，操作交给 handleChatAction（delegate 解耦） */
    private static void showChatLongPressMenu(final Activity act, final LinearLayout msgs,
                                             final String peerUid, final String peerName, final String peerAvatar,
                                             final Models.SocialMessage msg, final String kind,
                                             final Map<String, String> memberNames) {
        List<String> labels = new ArrayList<>();
        if ("group".equals(kind)) {
            // 群聊只提供通用安全操作，避免误用私聊专用接口
            labels.add("复制");
            if (canRecall(msg)) labels.add("撤回");
        } else {
            labels.add("复制"); labels.add("转发"); labels.add("收藏"); labels.add("保存图片");
            if (msg.file != null && !msg.file.isEmpty()) labels.add("保存文件");
            if (msg.mine) {
                if (canRecall(msg)) labels.add("撤回");
                labels.add("删除");
            }
        }
        labels.add("取消");
        final String[] arr = labels.toArray(new String[0]);
        new AlertDialog.Builder(act).setTitle("消息").setItems(arr,
            new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface d, int which) {
                    String op = arr[which];
                    if ("取消".equals(op)) return;
                    handleChatAction(act, msgs, peerUid, peerName, peerAvatar, msg, op, kind, memberNames);
                }
            }).show();
    }

    /** 长按菜单具体操作：复制 / 转发 / 收藏 / 删除 / 撤回 / 保存图片（均为真调用） */
    private static void handleChatAction(final Activity act, final LinearLayout msgs,
                                        final String peerUid, final String peerName, final String peerAvatar,
                                        final Models.SocialMessage msg, final String op, final String kind,
                                        final Map<String, String> memberNames) {
        if ("复制".equals(op)) {
            ClipboardManager cm = (ClipboardManager) act.getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("msg", msg.text)); UI.toast(act, "已复制");
        } else if ("转发".equals(op)) {
            UI.async(act, "转发中…", new UI.Bg<String>() { public String run() throws Exception {
                SocialApi.sendMessage(Stores.CurrentUser.uid(), peerUid, "转发：" + msg.text, msg.image,
                    Stores.LocalProfile.effectiveNick(), Stores.LocalProfile.effectiveAvatarBase64(), peerName, peerAvatar);
                return "ok";
            }}, new UI.Ui<String>() {
                public void ok(String r) { loadChat(act, msgs, peerUid, peerName, peerAvatar); UI.toast(act, "已转发"); }
                public void fail(Exception e) { UI.toast(act, UI.msg(e)); }
            });
        } else if ("收藏".equals(op)) {
            UI.async(act, null, new UI.Bg<String>() { public String run() throws Exception {
                SocialApi.favorite(Stores.CurrentUser.uid(), msg.id, msg.text, msg.image); return "ok";
            }}, new UI.Ui<String>() {
                public void ok(String r) { UI.toast(act, "已收藏"); }
                public void fail(Exception e) { UI.toast(act, "收藏失败"); }
            });
        } else if ("撤回".equals(op)) {
            final String recallKind = "group".equals(kind) ? "group" : "dm";
            UI.async(act, "撤回中…", new UI.Bg<String>() { public String run() throws Exception {
                SocialApi.recallMessage(Stores.CurrentUser.uid(), msg.id, recallKind); return "ok";
            }}, new UI.Ui<String>() {
                public void ok(String r) {
                    UI.toast(act, "已撤回");
                    if ("group".equals(kind)) {
                        int gid = msg.groupId > 0 ? msg.groupId : parseIntSafe(peerUid.startsWith("grp_") ? peerUid.substring(4) : "");
                        groupLoadChat(act, msgs, gid, peerName, peerAvatar);
                    } else {
                        loadChat(act, msgs, peerUid, peerName, peerAvatar);
                    }
                }
                public void fail(Exception e) { UI.toast(act, "撤回失败：" + UI.msg(e)); }
            });
        } else if ("删除".equals(op)) {
            UI.async(act, null, new UI.Bg<String>() { public String run() throws Exception {
                SocialApi.deleteMessage(Stores.CurrentUser.uid(), msg.id); return "ok";
            }}, new UI.Ui<String>() {
                public void ok(String r) { UI.toast(act, "已删除"); loadChat(act, msgs, peerUid, peerName, peerAvatar); }
                public void fail(Exception e) { UI.toast(act, UI.msg(e)); }
            });
        } else if ("保存图片".equals(op)) {
            if (msg.image == null || msg.image.isEmpty()) { UI.toast(act, "这条消息没有图片"); return; }
            try {
                android.graphics.Bitmap bmp = SocialApi.bitmapOf(msg.image);
                if (bmp == null) { UI.toast(act, "图片解析失败"); return; }
                android.content.ContentValues cv = new android.content.ContentValues();
                cv.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, "zss_" + System.currentTimeMillis() + ".png");
                cv.put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png");
                cv.put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, android.os.Environment.DIRECTORY_PICTURES + "/掌上求生");
                android.net.Uri uri = act.getContentResolver().insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
                if (uri != null) {
                    java.io.OutputStream out = act.getContentResolver().openOutputStream(uri);
                    if (out != null) { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out); out.close(); }
                    UI.toast(act, "已保存到相册");
                } else UI.toast(act, "保存失败");
            } catch (Exception e) { UI.toast(act, "保存失败：" + e.getMessage()); }
        } else if ("保存文件".equals(op)) {
            showFileActions(act, msg.fileName, msg.file);
        }
    }

    /** 在线状态统一格式化（Telegram 规则）；lastActive 为毫秒时间戳，<=0 兜底"最近上线" */
    private static String onlineStatusText(long lastActiveMillis) {
        if (lastActiveMillis <= 0) return "最近上线";
        long now = System.currentTimeMillis();
        long diff = now - lastActiveMillis;
        if (diff < 0 || diff < 2L * 60 * 1000) return "在线";
        if (diff < 60L * 60 * 1000) return "最近上线";
        java.util.Calendar nowCal = java.util.Calendar.getInstance();
        java.util.Calendar lastCal = java.util.Calendar.getInstance();
        lastCal.setTimeInMillis(lastActiveMillis);
        if (nowCal.get(java.util.Calendar.YEAR) == lastCal.get(java.util.Calendar.YEAR)) {
            int dayDiff = nowCal.get(java.util.Calendar.DAY_OF_YEAR) - lastCal.get(java.util.Calendar.DAY_OF_YEAR);
            if (dayDiff == 0) {
                String hm = new java.text.SimpleDateFormat("HH:mm", Locale.getDefault()).format(new java.util.Date(lastActiveMillis));
                return "今天 " + hm + " 上线";
            }
            if (dayDiff == 1) return "昨天上线";
        }
        if (diff < 7L * 24 * 60 * 60 * 1000) return (diff / (24L * 60 * 60 * 1000)) + " 天前上线";
        return new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new java.util.Date(lastActiveMillis)) + " 上线";
    }

    // ================= 群聊 =================
    /** 群消息最后一 id（用于群轮询增量判断） */
    private static final Map<Integer, Integer> groupLastMsgId = new HashMap<>();
    private static class GroupChatData {
        List<Models.SocialMessage> messages = new ArrayList<>();
        Map<String, String> names = new HashMap<>();
    }

    private static View groupChat(final Activity act, final Screens.Nav nav, final int gid,
                                  final String groupName, final String groupAvatar) {
        stopVoicePlayback();
        stopVoiceRecordingQuiet();
        final LinearLayout body = vertical(act);
        body.setBackground(new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[]{0xFFE88CC7, 0xFFF9C06B}));
        // 顶部：群名 + 群成员入口
        LinearLayout top = new LinearLayout(act);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(UI.text(act, groupName.isEmpty() ? "群聊" : groupName, 14, 0xFF5E6D82, true));
        Button memBtn = UI.button(act, "群成员", UI.BLUE, new View.OnClickListener() {
            public void onClick(View v) { nav.go("group_members", String.valueOf(gid), groupName, groupAvatar); }
        });
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        mlp.gravity = Gravity.END;
        memBtn.setLayoutParams(mlp);
        top.addView(memBtn);
        body.addView(top);
        final LinearLayout msgs = vertical(act);
        msgs.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        body.addView(msgs);
        final TextView typingView = UI.text(act, "", 12, 0xFF5E6D82, false);
        typingView.setVisibility(View.GONE);
        typingView.setPadding(UI.dp(act, 12), 0, UI.dp(act, 12), UI.dp(act, 2));
        body.addView(typingView);
        body.addView(groupInputBar(act, msgs, gid, groupName, groupAvatar));
        groupLoadChat(act, msgs, gid, groupName, groupAvatar);
        startGroupChatPoll(act, msgs, gid, groupName, groupAvatar, typingView);
        return wrap(act, groupName.isEmpty() ? "群聊" : groupName, body);
    }

    /** 拉取群消息 + 成员名映射并渲染（命令式） */
    private static void groupLoadChat(final Activity act, final LinearLayout msgs, final int gid,
                                      final String groupName, final String groupAvatar) {
        UI.async(act, null, new UI.Bg<GroupChatData>() {
            public GroupChatData run() throws Exception {
                GroupChatData d = new GroupChatData();
                String uid = Stores.CurrentUser.uid();
                Models.GroupMessagesResult r = SocialApi.fetchGroupMessages(uid, gid, 0);
                d.messages = r.messages;
                try {
                    Models.GroupDetail gd = SocialApi.fetchGroupDetail(uid, gid);
                    for (Models.GroupMember gm : gd.members)
                        d.names.put(gm.uid, gm.name.isEmpty() ? ("UID " + gm.uid) : gm.name);
                } catch (Exception ignored) {}
                return d;
            }
        }, new UI.Ui<GroupChatData>() {
            public void ok(GroupChatData d) {
                msgs.removeAllViews();
                int maxId = 0;
                for (Models.SocialMessage m : d.messages) if (m.id > maxId) maxId = m.id;
                groupLastMsgId.put(gid, maxId);
                if (d.messages.isEmpty()) {
                    msgs.addView(UI.text(act, "群里还没有消息，打个招呼吧", 12, 0xFF666666, false));
                    return;
                }
                int[] palette = {0xFFFF8C00, 0xFF2196F3, 0xFF9C27B0, 0xFF4CAF50, 0xFFF44336, 0xFF009688};
                final String myAvatarB64 = Stores.LocalProfile.effectiveAvatarBase64();
                for (Models.SocialMessage m : d.messages) {
                    if (m.recalled) {
                        TextView rt = UI.text(act, recallLabel(m, groupName, d.names), 12, 0xFF888888, false);
                        rt.setGravity(Gravity.CENTER);
                        LinearLayout rp = new LinearLayout(act);
                        rp.setGravity(Gravity.CENTER);
                        rp.setPadding(0, UI.dp(act, 6), 0, UI.dp(act, 6));
                        rp.addView(rt);
                        msgs.addView(rp);
                        continue;
                    }
                    final boolean mine = m.mine;
                    final Models.SocialMessage fm = m;
                    LinearLayout wrap = new LinearLayout(act);
                    wrap.setOrientation(LinearLayout.HORIZONTAL);
                    wrap.setGravity(mine ? Gravity.RIGHT : Gravity.LEFT);
                    wrap.setPadding(UI.dp(act, 6), UI.dp(act, 4), UI.dp(act, 6), UI.dp(act, 4));
                    wrap.setLayoutParams(new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                    wrap.setOnLongClickListener(new View.OnLongClickListener() {
                        public boolean onLongClick(View v) {
                            showChatLongPressMenu(act, msgs, "grp_" + gid, groupName, groupAvatar,
                                    fm, "group", d.names);
                            return true;
                        }
                    });
                    final int bubbleMaxW = act.getResources().getDisplayMetrics().widthPixels - UI.dp(act, 32);
                    LinearLayout bubble = new LinearLayout(act) {
                        @Override protected void onMeasure(int w, int h) {
                            super.onMeasure(android.view.View.MeasureSpec.makeMeasureSpec(
                                    bubbleMaxW, android.view.View.MeasureSpec.AT_MOST), h);
                        }
                    };
                    bubble.setOrientation(LinearLayout.VERTICAL);
                    bubble.setBackground(UI.rounded(mine ? BUBBLE_MINE : BUBBLE_OTHER, 16, act));
                    bubble.setPadding(UI.dp(act, 12), UI.dp(act, 10), UI.dp(act, 12), UI.dp(act, 10));
                    bubble.setLayoutParams(new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                    String who = mine ? "我" : (d.names.get(m.senderUid) == null ? "UID " + m.senderUid : d.names.get(m.senderUid));
                    int nc = palette[Math.abs(who.hashCode()) % palette.length];
                    LinearLayout head = new LinearLayout(act);
                    head.setOrientation(LinearLayout.HORIZONTAL);
                    head.setGravity(Gravity.CENTER_VERTICAL);
                    head.addView(UI.text(act, who, 12, nc, true));
                    TextView timeV = UI.text(act, fmtTime(m.created), 10, 0xFFDDDDDD, false);
                    timeV.setBackground(UI.rounded(0x99000000, 999, act));
                    timeV.setPadding(UI.dp(act, 6), UI.dp(act, 2), UI.dp(act, 6), UI.dp(act, 2));
                    LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    tlp.setMargins(UI.dp(act, 6), 0, 0, 0);
                    timeV.setLayoutParams(tlp);
                    head.addView(timeV);
                    if (mine) head.addView(UI.text(act, " ✓", 11, UI.BLUE, true));
                    bubble.addView(head);
                    if (!m.text.isEmpty()) {
                        for (String line : m.text.split("\n")) {
                            if (line.contains("http")) bubble.addView(linkifiedText(act, line, 13, 0xFFFF8C00));
                            else bubble.addView(UI.text(act, line, 13, UI.INK, false));
                        }
                    }
                    if (m.voice != null && !m.voice.isEmpty()) {
                        final int vdur = m.voiceMs > 0 ? m.voiceMs : 1000;
                        final String vlabel = "▶ " + fmtVoiceDur(vdur);
                        TextView vb = UI.text(act, vlabel, 14, mine ? 0xFF1A1A1A : 0xFF333333, true);
                        vb.setLayoutParams(new LinearLayout.LayoutParams(
                                UI.dp(act, Math.min(220, Math.max(110, 90 + vdur / 1000 * 5))),
                                ViewGroup.LayoutParams.WRAP_CONTENT));
                        vb.setBackground(UI.rounded(mine ? 0x6688C055 : 0x66AAAAAA, 10, act));
                        vb.setPadding(UI.dp(act, 10), UI.dp(act, 6), UI.dp(act, 10), UI.dp(act, 6));
                        final String vtoken = fm.id + "|" + fm.voice.hashCode();
                        vb.setOnClickListener(new View.OnClickListener() {
                            public void onClick(View v) { toggleVoicePlay(act, vb, vlabel, fm.voice, vdur, vtoken); }
                        });
                        bubble.addView(vb);
                    }
                    if (!m.image.isEmpty()) {
                        android.widget.ImageView iv = new android.widget.ImageView(act);
                        iv.setAdjustViewBounds(true);
                        iv.setMaxWidth(UI.dp(act, 200));
                        iv.setMaxHeight(UI.dp(act, 160));
                        android.graphics.Bitmap bmp = SocialApi.bitmapOf(m.image);
                        if (bmp != null) iv.setImageBitmap(bmp);
                        bubble.addView(iv);
                    }
                    if (fm.file != null && !fm.file.isEmpty()) {
                        String rawName = (fm.fileName == null || fm.fileName.isEmpty()) ? "文件" : fm.fileName;
                        String disp = rawName.length() > 40 ? rawName.substring(0, 40) + "…" : rawName;
                        TextView fc = UI.text(act, "📄 " + disp + "\n" + fileSizeLabel(fm.file), 13,
                                mine ? 0xFF1A1A1A : 0xFF333333, true);
                        fc.setBackground(UI.rounded(mine ? 0x6688C055 : 0x66AAAAAA, 10, act));
                        fc.setPadding(UI.dp(act, 10), UI.dp(act, 8), UI.dp(act, 10), UI.dp(act, 8));
                        fc.setLayoutParams(new LinearLayout.LayoutParams(
                                UI.dp(act, 200), ViewGroup.LayoutParams.WRAP_CONTENT));
                        fc.setOnClickListener(new View.OnClickListener() {
                            public void onClick(View v) { showFileActions(act, rawName, fm.file); }
                        });
                        bubble.addView(fc);
                    }
                    // 头像：自己用本地头像；群成员用名字首字色块（群消息不带 senderAvatar）
                    android.widget.ImageView av = new android.widget.ImageView(act);
                    android.graphics.Bitmap abmp = SocialApi.bitmapOf(mine ? myAvatarB64 : "");
                    if (abmp != null) av.setImageBitmap(abmp);
                    else {
                        av.setBackgroundColor(palette[Math.abs(who.hashCode()) % palette.length]);
                        av.setImageBitmap(letterBitmap(who.substring(0, 1)));
                    }
                    av.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
                    int as = UI.dp(act, 30);
                    LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(as, as);
                    alp.setMargins(UI.dp(act, 6), 0, UI.dp(act, 6), 0);
                    av.setLayoutParams(alp);
                    wrap.addView(av);
                    wrap.addView(bubble);
                    msgs.addView(wrap);
                }
            }
            public void fail(Exception e) { msgs.addView(UI.text(act, "加载失败：" + UI.msg(e), 12, UI.RED, false)); }
        });
    }

    /** 单字头像位图 */
    private static android.graphics.Bitmap letterBitmap(String ch) {
        try {
            android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas c = new android.graphics.Canvas(b);
            android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            p.setColor(Color.WHITE); p.setTextSize(36); p.setTextAlign(android.graphics.Paint.Align.CENTER);
            c.drawText(ch, 32, 44, p);
            return b;
        } catch (Exception e) { return null; }
    }

    private static LinearLayout groupInputBar(final Activity act, final LinearLayout msgs, final int gid,
                                              final String groupName, final String groupAvatar) {
        final String target = "grp_" + gid;
        LinearLayout bar = new LinearLayout(act);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0xCCFFFFFF);
        bar.setPadding(UI.dp(act, 8), UI.dp(act, 6), UI.dp(act, 8), UI.dp(act, 6));
        final EditText input = UI.input(act, "输入群消息", "", false);
        input.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final Handler typingHandler = new Handler(Looper.getMainLooper());
        final Runnable typingOff = new Runnable() { public void run() { sendTyping(act, target, false); } };
        final boolean[] wasEmpty = {true};
        input.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                boolean empty = s.length() == 0;
                if (!empty && wasEmpty[0]) sendTyping(act, target, true);
                wasEmpty[0] = empty;
                typingHandler.removeCallbacks(typingOff);
                typingHandler.postDelayed(typingOff, 2000);
            }
            public void afterTextChanged(android.text.Editable s) {}
        });
        bar.addView(input);
        Button attach = UI.button(act, "📎", UI.GRAY, new View.OnClickListener() {
            public void onClick(View v) { PickImage.pick(act); }
        });
        attach.setLayoutParams(new LinearLayout.LayoutParams(UI.dp(act, 42), ViewGroup.LayoutParams.WRAP_CONTENT));
        bar.addView(attach);
        Button send = UI.button(act, "➤", UI.BLUE, new View.OnClickListener() {
            public void onClick(View v) {
                typingHandler.removeCallbacks(typingOff);
                sendTyping(act, target, false);
                wasEmpty[0] = true;
                final String t = input.getText().toString().trim();
                final String imgB64 = PickImage.consume(act);
                if (t.isEmpty() && imgB64.isEmpty()) { PickImage.pick(act); return; }
                UI.async(act, "发送中…", new UI.Bg<String>() {
                    public String run() throws Exception {
                        SocialApi.sendGroupMessage(Stores.CurrentUser.uid(), gid, t, imgB64,
                                "", 0, "", "", Stores.LocalProfile.effectiveAvatarBase64());
                        return "ok";
                    }
                }, new UI.Ui<String>() {
                    public void ok(String r) { input.setText(""); groupLoadChat(act, msgs, gid, groupName, groupAvatar); }
                    public void fail(Exception e) { UI.toast(act, UI.msg(e)); }
                });
            }
        });
        send.setLayoutParams(new LinearLayout.LayoutParams(UI.dp(act, 46), ViewGroup.LayoutParams.WRAP_CONTENT));
        bar.addView(send);
        return bar;
    }

    /** 群消息轮询：每 3 秒拉增量群消息 + 读 typing[grp_gid] */
    private static void startGroupChatPoll(final Activity act, final LinearLayout msgs, final int gid,
                                           final String groupName, final String groupAvatar, final TextView typingView) {
        final Handler h = new Handler(Looper.getMainLooper());
        final int[] after = {0};
        final boolean[] left = {false};
        final Runnable tick = new Runnable() {
            public void run() {
                if (!msgs.isAttachedToWindow()) {
                    if (!left[0]) { left[0] = true; sendTyping(act, "grp_" + gid, false); }
                    return;
                }
                UI.async(act, null, new UI.Bg<Models.PollResult>() {
                    public Models.PollResult run() throws Exception {
                        return SocialApi.pollFull(Stores.CurrentUser.uid(), after[0]);
                    }
                }, new UI.Ui<Models.PollResult>() {
                    public void ok(Models.PollResult pr) {
                        if (pr == null || !msgs.isAttachedToWindow()) return;
                        int max = after[0];
                        for (Models.SocialMessage m : pr.messages) if (m.id > max) max = m.id;
                        after[0] = max;
                        int known = groupLastMsgId.containsKey(gid) ? groupLastMsgId.get(gid) : 0;
                        int gmax = known;
                        for (Models.SocialMessage m : pr.groupMessages)
                            if (m.groupId == gid && m.id > gmax) gmax = m.id;
                        if (gmax > known) {
                            groupLastMsgId.put(gid, gmax);
                            groupLoadChat(act, msgs, gid, groupName, groupAvatar);
                        }
                        List<String> tys = pr.typing.get("grp_" + gid);
                        if (tys != null && !tys.isEmpty()) {
                            typingView.setText("群友正在输入…");
                            typingView.setVisibility(View.VISIBLE);
                        } else {
                            typingView.setVisibility(View.GONE);
                        }
                    }
                    public void fail(Exception e) { /* 静默重试 */ }
                });
                h.postDelayed(this, 3000);
            }
        };
        h.postDelayed(tick, 3000);
    }

    /** 群成员页：成员列表 + 群主标记；群主拉人、成员退群 */
    private static View groupMembers(final Activity act, final Screens.Nav nav, final int gid,
                                     final String groupName, final String groupAvatar) {
        final LinearLayout body = vertical(act);
        final LinearLayout listBox = vertical(act);
        body.addView(listBox);
        listBox.addView(UI.text(act, "成员加载中…", 13, UI.GRAY, false));
        final String myUid = Stores.CurrentUser.uid();
        UI.async(act, null, new UI.Bg<Models.GroupDetail>() {
            public Models.GroupDetail run() throws Exception {
                return SocialApi.fetchGroupDetail(myUid, gid);
            }
        }, new UI.Ui<Models.GroupDetail>() {
            public void ok(final Models.GroupDetail gd) {
                listBox.removeAllViews();
                listBox.addView(UI.header(act, "群成员", gd.members.size() + " 人"));
                for (Models.GroupMember gm : gd.members) {
                    String title = gm.name.isEmpty() ? ("UID " + gm.uid) : gm.name;
                    String sub = "UID " + gm.uid + (gm.isOwner ? "  ·  👑 群主" : "");
                    listBox.addView(UI.listRow(act, gm.isOwner ? "👑" : first(title),
                            gm.isOwner ? UI.GOLD : UI.GREEN, title, sub, null));
                }
                boolean isOwner = gd.group != null && myUid.equals(gd.group.ownerUid);
                if (isOwner) {
                    listBox.addView(UI.button(act, "＋ 邀请成员", UI.BLUE, new View.OnClickListener() {
                        public void onClick(View v) { showGroupInvite(act, gid, groupName, groupAvatar); }
                    }));
                }
                listBox.addView(UI.button(act, "退出群聊", UI.RED, new View.OnClickListener() {
                    public void onClick(View v) {
                        new AlertDialog.Builder(act).setTitle("退出群聊")
                            .setMessage("确定要退出「" + (groupName.isEmpty() ? "该群" : groupName) + "」吗？")
                            .setPositiveButton("确定", new android.content.DialogInterface.OnClickListener() {
                                public void onClick(android.content.DialogInterface d, int w) {
                                    UI.async(act, "处理中…", new UI.Bg<String>() {
                                        public String run() throws Exception {
                                            SocialApi.leaveGroup(myUid, gid); return "ok";
                                        }
                                    }, new UI.Ui<String>() {
                                        public void ok(String r) {
                                            UI.toast(act, "已退群");
                                            nav.go("conversations", "", "", "");
                                        }
                                        public void fail(Exception e) { UI.toast(act, UI.msg(e)); }
                                    });
                                }
                            }).setNegativeButton("取消", null).show();
                    }
                }));
            }
            public void fail(Exception e) { listBox.removeAllViews(); listBox.addView(UI.text(act, "加载失败：" + UI.msg(e), 13, UI.RED, false)); }
        });
        return wrap(act, "群成员", body);
    }

    /** 群主拉人：从现有私聊会话中多选，逐个 group_invite */
    private static void showGroupInvite(final Activity act, final int gid,
                                        final String groupName, final String groupAvatar) {
        UI.async(act, null, new UI.Bg<List<Models.SocialConversation>>() {
            public List<Models.SocialConversation> run() throws Exception {
                return SocialApi.fetchConversations(Stores.CurrentUser.uid());
            }
        }, new UI.Ui<List<Models.SocialConversation>>() {
            public void ok(List<Models.SocialConversation> list) {
                final List<String> uids = new ArrayList<>();
                List<String> names = new ArrayList<>();
                for (Models.SocialConversation c : list) {
                    if ("group".equals(c.kind) || c.peerUid.startsWith("grp_")) continue;
                    uids.add(c.peerUid);
                    names.add(c.peerName.isEmpty() ? ("UID " + c.peerUid) : c.peerName);
                }
                if (uids.isEmpty()) { UI.toast(act, "还没有可邀请的私聊联系人"); return; }
                final boolean[] checked = new boolean[uids.size()];
                final String[] items = names.toArray(new String[0]);
                new AlertDialog.Builder(act).setTitle("邀请成员（多选）")
                    .setMultiChoiceItems(items, checked, null)
                    .setPositiveButton("邀请", new android.content.DialogInterface.OnClickListener() {
                        public void onClick(android.content.DialogInterface d, int w) {
                            final List<String> chosen = new ArrayList<>();
                            for (int i = 0; i < checked.length; i++) if (checked[i]) chosen.add(uids.get(i));
                            if (chosen.isEmpty()) { UI.toast(act, "请先选择成员"); return; }
                            UI.async(act, "邀请中…", new UI.Bg<String>() {
                                public String run() throws Exception {
                                    for (String u : chosen) {
                                        try { SocialApi.inviteGroup(Stores.CurrentUser.uid(), gid, u); }
                                        catch (Exception ignored) {}
                                    }
                                    return "ok";
                                }
                            }, new UI.Ui<String>() {
                                public void ok(String r) { UI.toast(act, "已邀请 " + chosen.size() + " 人"); }
                                public void fail(Exception e) { UI.toast(act, UI.msg(e)); }
                            });
                        }
                    }).setNegativeButton("取消", null).show();
            }
            public void fail(Exception e) { UI.toast(act, UI.msg(e)); }
        });
    }

    /** 建群页：输入群名 + 多选现有会话联系人 */
    private static View createGroupScreen(final Activity act, final Screens.Nav nav) {
        final LinearLayout body = vertical(act);
        final EditText nameInput = UI.input(act, "群名称", "", false);
        body.addView(nameInput);
        body.addView(UI.text(act, "选择成员（可多选，至少 1 人）", 13, UI.GRAY, false));
        final LinearLayout memberBox = vertical(act);
        body.addView(memberBox);
        memberBox.addView(UI.text(act, "联系人加载中…", 12, UI.GRAY, false));
        UI.async(act, null, new UI.Bg<List<Models.SocialConversation>>() {
            public List<Models.SocialConversation> run() throws Exception {
                return SocialApi.fetchConversations(Stores.CurrentUser.uid());
            }
        }, new UI.Ui<List<Models.SocialConversation>>() {
            public void ok(List<Models.SocialConversation> list) {
                memberBox.removeAllViews();
                boolean any = false;
                for (Models.SocialConversation c : list) {
                    if ("group".equals(c.kind) || c.peerUid.startsWith("grp_")) continue;
                    any = true;
                    android.widget.CheckBox cb = new android.widget.CheckBox(act);
                    cb.setText((c.peerName.isEmpty() ? ("UID " + c.peerUid) : c.peerName) + "  ·  UID " + c.peerUid);
                    cb.setTag(c.peerUid);
                    cb.setTextColor(UI.INK);
                    cb.setTextSize(14);
                    memberBox.addView(cb);
                }
                if (!any) memberBox.addView(UI.text(act, "还没有私聊联系人，先去找人聊聊吧", 12, UI.GRAY, false));
            }
            public void fail(Exception e) { memberBox.removeAllViews(); memberBox.addView(UI.text(act, "加载失败：" + UI.msg(e), 12, UI.RED, false)); }
        });
        Button create = UI.button(act, "创建群聊", UI.BLUE, new View.OnClickListener() {
            public void onClick(View v) {
                final String name = nameInput.getText().toString().trim();
                if (name.isEmpty()) { UI.toast(act, "请输入群名称"); return; }
                final List<String> members = new ArrayList<>();
                for (int i = 0; i < memberBox.getChildCount(); i++) {
                    View cv = memberBox.getChildAt(i);
                    if (cv instanceof android.widget.CheckBox && ((android.widget.CheckBox) cv).isChecked()
                            && cv.getTag() instanceof String) members.add((String) cv.getTag());
                }
                if (members.isEmpty()) { UI.toast(act, "请至少选择一位成员"); return; }
                UI.async(act, "创建中…", new UI.Bg<Integer>() {
                    public Integer run() throws Exception {
                        return SocialApi.createGroup(Stores.CurrentUser.uid(), name, members, "");
                    }
                }, new UI.Ui<Integer>() {
                    public void ok(Integer gid) {
                        UI.toast(act, "群聊已创建");
                        nav.go("group_chat", String.valueOf(gid), name, "");
                    }
                    public void fail(Exception e) { UI.toast(act, "创建失败：" + UI.msg(e)); }
                });
            }
        });
        body.addView(create);
        return wrap(act, "新建群聊", body);
    }

    // ================= 个人主页 =================
    private static View profile(final Activity act, final Screens.Nav nav, final String uidArg, final String nameArg) {
        final LinearLayout body = vertical(act);
        final String myUid = Stores.CurrentUser.uid();
        final boolean isSelf = uidArg == null || uidArg.isEmpty() || uidArg.equals(myUid);
        final String targetUid = isSelf ? myUid : (uidArg == null ? "" : uidArg);
        final TextView nameView = UI.text(act, nameArg.isEmpty() ? (isSelf ? Stores.LocalProfile.effectiveNick() : "玩家") : nameArg, 20, UI.INK, true);
        final android.widget.ImageView avatarView = new android.widget.ImageView(act);
        avatarView.setLayoutParams(new LinearLayout.LayoutParams(UI.dp(act, 72), UI.dp(act, 72)));
        avatarView.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        avatarView.setBackground(UI.rounded(UI.BLUE, 36, act));
        LinearLayout head = UI.card(act);
        head.setGravity(Gravity.CENTER_HORIZONTAL);
        head.addView(avatarView);
        head.addView(nameView);
        head.addView(UI.text(act, "UID " + targetUid, 12, UI.GRAY, false));
        LinearLayout actions = new LinearLayout(act);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER);
        if (isSelf) {
            actions.addView(smallButton(act, "编辑资料", UI.BLUE, new View.OnClickListener() {
                public void onClick(View v) { editProfileDialog(act, avatarView, nameView, targetUid); }
            }));
            actions.addView(smallButton(act, "发动态", UI.GREEN, new View.OnClickListener() {
                public void onClick(View v) { composePostDialog(act, targetUid); }
            }));
        } else {
            actions.addView(smallButton(act, "加好友", UI.BLUE, new View.OnClickListener() {
                public void onClick(View v) {
                    UI.async(act, "发送中…", new UI.Bg<String>() {
                        public String run() throws Exception { return GameApi.requestRaw("/friends/add", "POST", one("fid", targetUid)); }
                    }, new UI.Ui<String>() {
                        public void ok(String r) { UI.toast(act, msgOf(r, "申请已发送")); }
                        public void fail(Exception e) { UI.toast(act, UI.msg(e)); }
                    });
                }
            }));
            actions.addView(smallButton(act, "发私信", UI.BLUE, new View.OnClickListener() {
                public void onClick(View v) { nav.go("chat", targetUid, nameArg.isEmpty() ? "玩家" : nameArg, ""); }
            }));
        }
        actions.addView(smallButton(act, "游戏战绩", UI.GRAY, new View.OnClickListener() {
            public void onClick(View v) { UI.toast(act, "战绩数据需要游戏服务器接口支持，目前暂未开放。"); }
        }));
        head.addView(actions);
        body.addView(head);

        // 游戏数据卡片（gameData 为空时不显示）
        final LinearLayout gameBox = vertical(act);
        body.addView(gameBox);
        if (!targetUid.isEmpty()) {
            UI.async(act, null, new UI.Bg<Models.GameData>() {
                public Models.GameData run() throws Exception {
                    try {
                        Models.PlayerArchive a = GameApi.fetchPlayerArchive(targetUid);
                        return a == null ? null : a.gameData;
                    } catch (Exception ignored) { return null; }
                }
            }, new UI.Ui<Models.GameData>() {
                public void ok(Models.GameData g) { if (g != null) renderGameDataCard(act, gameBox, g); }
                public void fail(Exception e) {}
            });
        }

        final LinearLayout postsBox = vertical(act);
        body.addView(UI.header(act, "动态", null));
        body.addView(postsBox);
        final Runnable[] reloadPosts = new Runnable[1];
        reloadPosts[0] = new Runnable() {
            public void run() {
                UI.async(act, null, new UI.Bg<List<Models.SocialPost>>() {
                    public List<Models.SocialPost> run() throws Exception { return SocialApi.fetchPosts(targetUid, myUid); }
                }, new UI.Ui<List<Models.SocialPost>>() {
                    public void ok(List<Models.SocialPost> posts) {
                        renderPosts(act, postsBox, posts, targetUid, myUid, reloadPosts[0]);
                    }
                    public void fail(Exception e) { UI.toast(act, UI.msg(e)); }
                });
            }
        };
        // 加载资料 + 动态
        UI.async(act, null, new UI.Bg<Object[]>() {
            public Object[] run() throws Exception {
                Models.SocialProfile sp = null;
                try { if (!targetUid.isEmpty()) sp = SocialApi.getProfile(targetUid); } catch (Exception ignored) {}
                List<Models.SocialPost> posts = new ArrayList<>();
                try { posts = SocialApi.fetchPosts(targetUid, myUid); } catch (Exception ignored) {}
                return new Object[]{ sp, posts };
            }
        }, new UI.Ui<Object[]>() {
            public void ok(Object[] r) {
                Models.SocialProfile sp = (Models.SocialProfile) r[0];
                @SuppressWarnings("unchecked") List<Models.SocialPost> posts = (List<Models.SocialPost>) r[1];
                if (sp != null) {
                    String n = !sp.nick.isEmpty() ? sp.nick : sp.name;
                    if (!n.isEmpty()) nameView.setText(n);
                    if (!sp.avatar.isEmpty()) {
                        android.graphics.Bitmap bmp = SocialApi.bitmapOf(sp.avatar);
                        if (bmp != null) avatarView.setImageBitmap(bmp);
                    }
                } else if (isSelf) {
                    android.graphics.Bitmap bmp = Stores.LocalProfile.loadLocalAvatar();
                    if (bmp != null) avatarView.setImageBitmap(bmp);
                }
                renderPosts(act, postsBox, posts, targetUid, myUid, reloadPosts[0]);
            }
            public void fail(Exception e) { postsBox.addView(UI.text(act, "加载失败：" + UI.msg(e), 13, UI.RED, false)); }
        });
        return wrap(act, "个人主页", body);
    }

    /** 游戏数据卡片：段位 + 两列数据网格 */
    private static void renderGameDataCard(final Activity act, final LinearLayout box, final Models.GameData g) {
        if (g == null) return;
        box.removeAllViews();
        LinearLayout card = UI.card(act);
        card.addView(UI.text(act, "游戏数据", 16, UI.INK, true));
        String tier = (g.rankTier == null || g.rankTier.isEmpty()) ? "未定级" : g.rankTier;
        card.addView(UI.text(act, tier + "  " + g.rankProgress + "/1000", 18, UI.GOLD, true));
        String[][] cells = {
                {"场数", String.valueOf(g.matches)},
                {"总吃鸡", String.valueOf(g.wins)},
                {"胜率", g.winRate + "%"},
                {"总击败", String.valueOf(g.kills)},
                {"击败/被击败", String.valueOf(g.kdRatio)},
                {"总伤害", String.valueOf(g.damage)},
                {"单局最大击败", String.valueOf(g.bestKills)},
                {"救人", String.valueOf(g.revives)},
                {"治疗", String.valueOf(g.healing)}
        };
        for (int i = 0; i < cells.length; i += 2) {
            LinearLayout row = new LinearLayout(act);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setWeightSum(2);
            for (int j = 0; j < 2 && i + j < cells.length; j++) {
                LinearLayout cell = new LinearLayout(act);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setLayoutParams(new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                cell.addView(UI.text(act, cells[i + j][0], 12, UI.GRAY, false));
                cell.addView(UI.text(act, cells[i + j][1], 16, UI.INK, true));
                row.addView(cell);
            }
            card.addView(row);
        }
        box.addView(card);
    }

    private static void renderPosts(final Activity act, final LinearLayout box, final List<Models.SocialPost> posts,
                                    final String ownerUid, final String myUid, final Runnable reload) {
        box.removeAllViews();
        if (posts.isEmpty()) { box.addView(UI.text(act, "还没有动态", 13, UI.GRAY, false)); return; }
        for (final Models.SocialPost p : posts) {
            LinearLayout card = UI.card(act);
            String who = p.name.isEmpty() ? "UID " + p.uid : p.name;
            card.addView(UI.text(act, who, 13, UI.BLUE, true));
            if (!p.text.isEmpty()) card.addView(UI.text(act, p.text, 14, UI.INK, false));
            for (int ii = 0; ii < p.images.size(); ii++) {
                final int pos = ii;
                android.graphics.Bitmap bmp = SocialApi.bitmapOf(p.images.get(ii));
                if (bmp != null) {
                    android.widget.ImageView iv = new android.widget.ImageView(act);
                    iv.setAdjustViewBounds(true);
                    iv.setMaxHeight(UI.dp(act, 200));
                    iv.setScaleType(android.widget.ImageView.ScaleType.FIT_START);
                    iv.setImageBitmap(bmp);
                    iv.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) { ImageViewer.openBase64(act, p.images, pos); }
                    });
                    card.addView(iv);
                }
            }
            for (int vi = 0; vi < p.videoUrls.size(); vi++) {
                final String v = p.videoUrls.get(vi);
                String thumb = vi < p.videoThumbUrls.size() ? p.videoThumbUrls.get(vi) : "";
                card.addView(Screens.videoCard(act, thumb, new View.OnClickListener() {
                    public void onClick(View vv) { playVideo(act, v); }
                }));
            }
            if (p.poll != null) card.addView(buildPollView(act, p, myUid, reload));
            LinearLayout likeRow = new LinearLayout(act);
            likeRow.setOrientation(LinearLayout.HORIZONTAL);
            likeRow.addView(smallButton(act, (p.liked ? "♥ " : "♡ ") + p.likeCount, p.liked ? UI.PINK : UI.GRAY, new View.OnClickListener() {
                public void onClick(View v) {
                    UI.async(act, null, new UI.Bg<int[]>() {
                        public int[] run() throws Exception { return SocialApi.togglePostLike(myUid, p.id); }
                    }, new UI.Ui<int[]>() {
                        public void ok(int[] r) { UI.toast(act, r[0] == 1 ? "已点赞" : "已取消"); }
                        public void fail(Exception e) { UI.toast(act, UI.msg(e)); }
                    });
                }
            }));
            if (!ownerUid.isEmpty() && ownerUid.equals(myUid)) {
                likeRow.addView(smallButton(act, "删除", UI.RED, new View.OnClickListener() {
                    public void onClick(View v) {
                        UI.async(act, "删除中…", new UI.Bg<String>() {
                            public String run() throws Exception { SocialApi.deletePost(myUid, p.id); return "ok"; }
                        }, new UI.Ui<String>() {
                            public void ok(String r) { UI.toast(act, "已删除"); }
                            public void fail(Exception e) { UI.toast(act, UI.msg(e)); }
                        });
                    }
                }));
            }
            card.addView(likeRow);
            // 评论
            for (Models.SocialComment cm : p.comments) {
                card.addView(UI.text(act, (cm.isReply() ? "  ↳ " : "") + (cm.name.isEmpty() ? cm.uid : cm.name) + "：" + cm.text, 12, UI.SUBINK, false));
            }
            final int postId = p.id;
            final EditText cmt = UI.input(act, "评论…", "", false);
            card.addView(cmt);
            card.addView(smallButton(act, "发送评论", UI.BLUE, new View.OnClickListener() {
                public void onClick(View v) {
                    final String t = cmt.getText().toString().trim();
                    if (t.isEmpty()) return;
                    UI.async(act, "发送中…", new UI.Bg<String>() {
                        public String run() throws Exception {
                            SocialApi.addComment(myUid, postId, t, 0, Stores.LocalProfile.effectiveNick(), Stores.LocalProfile.effectiveAvatarBase64());
                            return "ok";
                        }
                    }, new UI.Ui<String>() {
                        public void ok(String r) { UI.toast(act, "评论成功"); }
                        public void fail(Exception e) { UI.toast(act, UI.msg(e)); }
                    });
                }
            }));
            box.addView(card);
        }
    }

    private static void editProfileDialog(final Activity act, final android.widget.ImageView avatarView,
                                          final TextView nameView, final String uid) {
        LinearLayout box = vertical(act);
        final EditText nick = UI.input(act, "昵称", Stores.LocalProfile.effectiveNick(), false);
        box.addView(nick);
        box.addView(UI.text(act, "点击下面按钮从相册选择新头像", 12, UI.GRAY, false));
        final android.graphics.Bitmap[] picked = new android.graphics.Bitmap[1];
        final android.widget.ImageView preview = new android.widget.ImageView(act);
        preview.setLayoutParams(new LinearLayout.LayoutParams(UI.dp(act, 80), UI.dp(act, 80)));
        preview.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        preview.setBackground(UI.rounded(UI.BLUE, 40, act));
        box.addView(preview);
        box.addView(UI.button(act, "更换头像", UI.GRAY, new View.OnClickListener() {
            public void onClick(View v) { PickImage.pickFor(act, new PickImage.Callback() {
                public void onBitmap(android.graphics.Bitmap bmp) {
                    picked[0] = bmp;
                    preview.setImageBitmap(bmp);
                }
            }); }
        }));
        box.addView(UI.text(act, "资料保存在服务器上，其他玩家访问你的主页也能看到。", 11, UI.SUBINK, false));
        new AlertDialog.Builder(act).setTitle("编辑资料").setView(box)
                .setPositiveButton("保存", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int w) {
                        final String n = nick.getText().toString().trim();
                        final String avatarB64 = picked[0] != null ? SocialApi.b64Of(picked[0], 70) : Stores.LocalProfile.effectiveAvatarBase64();
                        UI.async(act, "保存中…", new UI.Bg<String>() {
                            public String run() throws Exception {
                                SocialApi.saveProfile(uid, "", n, avatarB64);
                                Stores.LocalProfile.nickname(n);
                                Stores.LocalProfile.setRemote(uid, n, avatarB64);
                                if (picked[0] != null) Stores.LocalProfile.saveLocalAvatar(picked[0]);
                                return "ok";
                            }
                        }, new UI.Ui<String>() {
                            public void ok(String r) {
                                nameView.setText(n);
                                if (picked[0] != null) avatarView.setImageBitmap(picked[0]);
                                UI.toast(act, "资料已保存");
                            }
                            public void fail(Exception e) { UI.toast(act, UI.msg(e)); }
                        });
                    }
                })
                .setNegativeButton("取消", null).show();
    }

    // ================= 社区视频 / 投票（精简版公共逻辑）=================
    private static final int REQ_PICK_VIDEO = 3002;
    private static final int MAX_VIDEO_BYTES = 50 * 1024 * 1024;

    public interface VideoCb { void onVideo(String base64); }
    private static VideoCb videoCb;

    /** 发帖区「视频」入口：系统选择器取 Uri，结果由 MainActivity 转发到 onVideoResult */
    public static void pickVideo(Activity act, VideoCb cb) {
        videoCb = cb;
        try {
            android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_GET_CONTENT);
            intent.setType("video/*");
            intent.addCategory(android.content.Intent.CATEGORY_OPENABLE);
            act.startActivityForResult(intent, REQ_PICK_VIDEO);
        } catch (Exception e) {
            videoCb = null;
            UI.toast(act, "无法打开视频选择器：" + e.getMessage());
        }
    }

    /** MainActivity.onActivityResult 转发：读 Uri → base64 → 回调加入待发列表 */
    public static void onVideoResult(final Activity act, int requestCode, int resultCode,
                                     final android.content.Intent data) {
        final VideoCb cb = videoCb;
        videoCb = null;
        if (cb == null || requestCode != REQ_PICK_VIDEO || resultCode != Activity.RESULT_OK
                || data == null || data.getData() == null) return;
        final android.net.Uri uri = data.getData();
        UI.async(act, "读取视频中…", new UI.Bg<String>() {
            public String run() throws Exception {
                byte[] bytes = readVideoBytes(act, uri);
                return Base64.encodeToString(bytes, Base64.NO_WRAP);
            }
        }, new UI.Ui<String>() {
            public void ok(String b64) { cb.onVideo(b64); }
            public void fail(Exception e) { UI.toast(act, UI.msg(e)); }
        });
    }

    private static byte[] readVideoBytes(Activity act, android.net.Uri uri) throws Exception {
        java.io.InputStream in = act.getContentResolver().openInputStream(uri);
        if (in == null) throw new Exception("无法读取视频");
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        try {
            byte[] buf = new byte[16384];
            int n, total = 0;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > MAX_VIDEO_BYTES) throw new Exception("视频超过 50MB，无法添加");
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } finally { in.close(); }
    }

    /** 内置视频播放器：全屏 Dialog + Media3 ExoPlayer + PlayerView（自带控制条），关闭时 release */
    public static void playVideo(Activity act, String url) {
        if (url == null || url.trim().isEmpty()) return;
        final String full = url.startsWith("http") ? url : "https://mctop.top/zss" + url;
        try {
            final androidx.media3.exoplayer.ExoPlayer player =
                    new androidx.media3.exoplayer.ExoPlayer.Builder(act).build();
            final androidx.media3.ui.PlayerView pv = new androidx.media3.ui.PlayerView(act);
            pv.setPlayer(player);
            pv.setUseController(true);

            android.widget.FrameLayout root = new android.widget.FrameLayout(act);
            root.addView(pv, new android.widget.FrameLayout.LayoutParams(
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT));

            final android.app.Dialog dlg = new android.app.Dialog(act, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
            dlg.setContentView(root);
            dlg.setCancelable(true); // 返回键关闭

            // 左上角关闭按钮（返回键同样可关闭）
            android.widget.Button close = new android.widget.Button(act);
            close.setText("✕ 关闭");
            close.setTextColor(android.graphics.Color.WHITE);
            close.setBackgroundColor(0x99000000);
            close.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { dlg.dismiss(); }
            });
            android.widget.FrameLayout.LayoutParams clp = new android.widget.FrameLayout.LayoutParams(
                    android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                    android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP | Gravity.START);
            clp.setMargins(UI.dp(act, 8), UI.dp(act, 8), 0, 0);
            root.addView(close, clp);

            final boolean[] released = {false};
            final Runnable release = new Runnable() {
                public void run() {
                    if (released[0]) return;
                    released[0] = true;
                    pv.setPlayer(null);
                    player.release();
                }
            };
            dlg.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
                public void onDismiss(android.content.DialogInterface d) { release.run(); }
            });
            root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                public void onViewAttachedToWindow(View v) {}
                public void onViewDetachedFromWindow(View v) { release.run(); }
            });

            player.addListener(new androidx.media3.common.Player.Listener() {
                @Override
                public void onPlayerError(androidx.media3.common.PlaybackException error) {
                    UI.toast(act, "视频播放失败");
                }
            });
            player.setMediaItem(androidx.media3.common.MediaItem.fromUri(full));
            player.prepare();
            player.play();
            dlg.show();
        } catch (Exception e) { UI.toast(act, "无法播放视频：" + e.getMessage()); }
    }

    public interface PollCb { void onCreate(JSONObject poll); }

    /** 「发起投票」弹层：问题 + 2~10 个选项 + 单选/多选 */
    public static void showPollDialog(final Activity act, final PollCb cb) {
        final LinearLayout box = vertical(act);
        final EditText q = UI.input(act, "投票问题", "", false);
        box.addView(q);
        final LinearLayout opts = vertical(act);
        box.addView(opts);
        addPollOption(act, opts);
        addPollOption(act, opts);
        final android.widget.CheckBox multi = new android.widget.CheckBox(act);
        multi.setText("多选（可同时投多个选项）");
        multi.setTextColor(UI.INK);
        multi.setTextSize(14);
        box.addView(multi);
        box.addView(UI.button(act, "＋ 添加选项（最多10个）", UI.GRAY, new View.OnClickListener() {
            public void onClick(View v) {
                if (opts.getChildCount() >= 10) { UI.toast(act, "最多 10 个选项"); return; }
                addPollOption(act, opts);
            }
        }));
        new AlertDialog.Builder(act).setTitle("发起投票").setView(box)
            .setPositiveButton("确定", new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface d, int w) {
                    String question = q.getText().toString().trim();
                    if (question.isEmpty()) { UI.toast(act, "请输入投票问题"); return; }
                    JSONArray arr = new JSONArray();
                    for (int i = 0; i < opts.getChildCount(); i++) {
                        String s = ((EditText) opts.getChildAt(i)).getText().toString().trim();
                        if (!s.isEmpty()) arr.put(s);
                    }
                    if (arr.length() < 2) { UI.toast(act, "至少填写 2 个选项"); return; }
                    try {
                        JSONObject poll = new JSONObject();
                        poll.put("question", question);
                        poll.put("options", arr);
                        poll.put("multiple", multi.isChecked());
                        poll.put("closeAt", 0);
                        cb.onCreate(poll);
                    } catch (Exception e) { UI.toast(act, "投票创建失败"); }
                }
            }).setNegativeButton("取消", null).show();
    }
    private static void addPollOption(Activity act, LinearLayout opts) {
        EditText e = UI.input(act, "选项 " + (opts.getChildCount() + 1), "", false);
        opts.addView(e);
    }

    /** 发帖通用附件区：视频（最多3个）+ 投票；结果写入 videos / pollHolder，保留原图片逻辑 */
    public static void addComposeExtras(final Activity act, final LinearLayout box,
                                        final java.util.List<String> videos,
                                        final JSONObject[] pollHolder) {
        final LinearLayout status = vertical(act);
        box.addView(status);
        final Runnable[] refresh = new Runnable[1];
        refresh[0] = new Runnable() {
            public void run() {
                status.removeAllViews();
                for (int i = 0; i < videos.size(); i++) {
                    final int idx = i;
                    LinearLayout row = new LinearLayout(act);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.addView(UI.text(act, "视频 " + (idx + 1) + " 已选", 12, UI.GREEN, false));
                    row.addView(smallButton(act, "移除", UI.RED, new View.OnClickListener() {
                        public void onClick(View v) { videos.remove(idx); refresh[0].run(); }
                    }));
                    status.addView(row);
                }
                if (pollHolder[0] != null) {
                    LinearLayout row = new LinearLayout(act);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.addView(UI.text(act, "投票：" + J.str(pollHolder[0], "question"), 12, UI.GREEN, false));
                    row.addView(smallButton(act, "移除", UI.RED, new View.OnClickListener() {
                        public void onClick(View v) { pollHolder[0] = null; refresh[0].run(); }
                    }));
                    status.addView(row);
                }
            }
        };
        box.addView(UI.button(act, "＋ 视频（最多3个）", UI.GRAY, new View.OnClickListener() {
            public void onClick(View v) {
                if (videos.size() >= 3) { UI.toast(act, "最多添加 3 个视频"); return; }
                pickVideo(act, new VideoCb() {
                    public void onVideo(String b64) { videos.add(b64); refresh[0].run(); }
                });
            }
        }));
        box.addView(UI.button(act, "＋ 发起投票", UI.GRAY, new View.OnClickListener() {
            public void onClick(View v) {
                showPollDialog(act, new PollCb() {
                    public void onCreate(JSONObject poll) { pollHolder[0] = poll; refresh[0].run(); }
                });
            }
        }));
        refresh[0].run();
    }

    /** 投票区：每个选项一行（文字 + 票数 + 进度条），单选点击即投，多选勾选后提交 */
    public static View buildPollView(final Activity act, final Models.SocialPost post,
                                     final String myUid, final Runnable reload) {
        final Models.PollData poll = post.poll;
        final java.util.List<Integer> selected = new java.util.ArrayList<Integer>();
        selected.addAll(poll.mine);
        LinearLayout box = vertical(act);
        box.addView(UI.text(act, "投票：" + poll.question + (poll.multiple ? "（多选）" : "（单选）"),
                13, UI.INK, true));
        final LinearLayout optsBox = vertical(act);
        box.addView(optsBox);
        final Runnable[] render = new Runnable[1];
        render[0] = new Runnable() {
            public void run() {
                optsBox.removeAllViews();
                for (int i = 0; i < poll.options.size(); i++) {
                    final int idx = i;
                    int cnt = poll.countAt(idx);
                    boolean mine = poll.multiple ? selected.contains(idx) : poll.isMine(idx);
                    LinearLayout row = vertical(act);
                    row.setPadding(UI.dp(act, 8), UI.dp(act, 6), UI.dp(act, 8), UI.dp(act, 6));
                    row.setBackground(UI.rounded(mine ? UI.GREEN : UI.LINE, 8, act));
                    row.addView(UI.text(act, poll.options.get(idx) + "   " + cnt + " 票" + (mine ? "  ✓已投" : ""),
                            13, mine ? UI.GREEN : UI.INK, mine));
                    android.widget.ProgressBar bar = new android.widget.ProgressBar(act, null,
                            android.R.attr.progressBarStyleHorizontal);
                    bar.setMax(poll.total > 0 ? poll.total : 1);
                    bar.setProgress(cnt);
                    bar.setLayoutParams(new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, UI.dp(act, 8)));
                    row.addView(bar);
                    row.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            if (poll.closed()) { UI.toast(act, "投票已截止"); return; }
                            if (poll.multiple) {
                                if (selected.contains(idx)) selected.remove(Integer.valueOf(idx));
                                else selected.add(idx);
                                render[0].run();
                            } else {
                                vote(act, post.id, java.util.Collections.singletonList(Integer.valueOf(idx)), reload);
                            }
                        }
                    });
                    optsBox.addView(row);
                }
            }
        };
        render[0].run();
        if (poll.multiple) {
            box.addView(UI.button(act, "提交投票", UI.BLUE, new View.OnClickListener() {
                public void onClick(View v) {
                    if (poll.closed()) { UI.toast(act, "投票已截止"); return; }
                    if (selected.isEmpty()) { UI.toast(act, "请选择至少一个选项"); return; }
                    vote(act, post.id, selected, reload);
                }
            }));
        }
        box.addView(UI.text(act, "共 " + poll.total + " 票", 11, UI.GRAY, false));
        return box;
    }
    private static void vote(final Activity act, final int postId, final java.util.List<Integer> options,
                             final Runnable reload) {
        UI.async(act, "投票中…", new UI.Bg<String>() {
            public String run() throws Exception {
                SocialApi.votePoll(Stores.CurrentUser.uid(), postId, options);
                return "ok";
            }
        }, new UI.Ui<String>() {
            public void ok(String r) { UI.toast(act, "投票成功"); if (reload != null) reload.run(); }
            public void fail(Exception e) { UI.toast(act, UI.msg(e)); }
        });
    }

    private static void composePostDialog(final Activity act, final String uid) {
        LinearLayout box = vertical(act);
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
        addComposeExtras(act, box, videos, pollHolder);
        new AlertDialog.Builder(act).setTitle("发动态").setView(box)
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
                                SocialApi.addPost(uid, t, imgs, Stores.LocalProfile.effectiveNick(),
                                        Stores.LocalProfile.effectiveAvatarBase64(), videos, pollHolder[0]);
                                return "ok";
                            }
                        }, new UI.Ui<String>() {
                            public void ok(String r) { UI.toast(act, "发布成功"); }
                            public void fail(Exception e) { UI.toast(act, UI.msg(e)); }
                        });
                    }
                }).setNegativeButton("取消", null).show();
    }

    // ================= 注册 =================
    private static View register(final Activity act, final Screens.Nav nav) {
        final LinearLayout body = vertical(act);
        body.addView(UI.text(act, "QQ 邮箱注册", 17, UI.INK, true));
        body.addView(UI.text(act, "一个 QQ 邮箱最多注册 2 个账号；注册成功后用游戏账号密码在游戏内登录。邀请码不用在注册时填写 —— 登录后到「邀请好友」页绑定邀请人即可。", 11, UI.SUBINK, false));
        final EditText name = UI.input(act, "游戏账号（4-16 位字母或数字）", "", false);
        final EditText email = UI.input(act, "QQ 邮箱，例如 12345678@qq.com", "", false);
        final EditText code = UI.input(act, "6 位邮箱验证码", "", false);
        final EditText pwd = UI.input(act, "设置登录密码（6-20 位）", "", true);
        final EditText pwd2 = UI.input(act, "确认密码", "", true);
        body.addView(name); body.addView(email); body.addView(code); body.addView(pwd); body.addView(pwd2);
        final TextView message = UI.text(act, "", 12, UI.GRAY, false);
        final Button[] sendCode = new Button[1];
        sendCode[0] = UI.button(act, "发送验证码", UI.BLUE, new View.OnClickListener() {
            public void onClick(View v) {
                final String e = email.getText().toString().trim();
                if (!e.contains("@")) { message.setText("请输入正确的 QQ 邮箱"); return; }
                UI.async(act, "发送中…", new UI.Bg<Integer>() {
                    public Integer run() throws Exception { return GameApi.registerSendCode(e); }
                }, new UI.Ui<Integer>() {
                    public void ok(Integer wait) { message.setText("验证码已发送，请查收邮箱（" + wait + " 秒内不要重复发送）"); startCountdown(sendCode[0], wait); }
                    public void fail(Exception ex) { message.setText(UI.msg(ex)); }
                });
            }
        });
        body.addView(sendCode[0]);
        body.addView(UI.button(act, "注册", UI.BLUE, new View.OnClickListener() {
            public void onClick(View v) {
                final String n = name.getText().toString().trim(), e = email.getText().toString().trim();
                final String c = code.getText().toString().trim(), p = pwd.getText().toString(), p2 = pwd2.getText().toString();
                if (n.isEmpty() || e.isEmpty() || c.isEmpty() || p.isEmpty() || p2.isEmpty()) { message.setText("请填完整游戏账号、邮箱、验证码和两次密码"); return; }
                if (!n.matches("[A-Za-z0-9_]{4,16}")) { message.setText("账号需 4-16 位字母或数字"); return; }
                if (!c.matches("\\d{6}")) { message.setText("验证码为 6 位数字"); return; }
                if (!p.equals(p2)) { message.setText("两次密码不一致"); return; }
                if (p.length() < 6 || p.length() > 20) { message.setText("密码需 6-20 位"); return; }
                UI.async(act, "注册中…", new UI.Bg<String>() {
                    public String run() throws Exception { return GameApi.register(n, e, c, p); }
                }, new UI.Ui<String>() {
                    public void ok(String rn) {
                        message.setText("注册成功！账号：" + rn);
                        UI.toast(act, "注册成功，请返回登录");
                        name.setText(rn);
                    }
                    public void fail(Exception ex) { message.setText(UI.msg(ex)); }
                });
            }
        }));
        body.addView(message);
        return wrap(act, "注册", body);
    }
    private static void startCountdown(final Button b, final int seconds) {
        final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
        final int[] left = {seconds};
        b.setEnabled(false);
        h.post(new Runnable() {
            public void run() {
                if (left[0] <= 0) { b.setEnabled(true); b.setText("重新发送"); return; }
                b.setText("重新发送(" + left[0] + ")");
                left[0]--;
                h.postDelayed(this, 1000);
            }
        });
    }

    // ---- helpers ----
    private static Map<String, String> one(String k, String v) { Map<String, String> m = new HashMap<>(); m.put(k, v); return m; }
    private static Map<String, String> two(String k1, String v1, String k2, String v2) {
        Map<String, String> m = new HashMap<>(); m.put(k1, v1); m.put(k2, v2); return m;
    }
    private static String first(String s) { return s == null || s.isEmpty() ? "?" : s.substring(0, 1).toUpperCase(); }
    private static Button smallButton(final Activity act, String label, int bg, View.OnClickListener l) {
        Button b = UI.button(act, label, bg, l);
        b.setTextSize(12);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(UI.dp(act, 6), 0, 0, 0);
        b.setLayoutParams(lp);
        b.setPadding(UI.dp(act, 10), UI.dp(act, 4), UI.dp(act, 10), UI.dp(act, 4));
        b.setMinimumHeight(0);
        b.setMinHeight(0);
        return b;
    }
}
