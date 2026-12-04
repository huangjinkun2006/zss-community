package com.kos.zss.lite;

import android.app.Activity;
import android.app.Application;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.kos.zss.lite.api.SocialApi;
import com.kos.zss.lite.store.Stores;
import com.kos.zss.lite.api.UpdateChecker;
import com.kos.zss.lite.ui.PickImage;
import com.kos.zss.lite.ui.Screens;
import com.kos.zss.lite.ui.SubScreens;
import com.kos.zss.lite.ui.UI;

/** 主 Activity：五个 tab + 二级页面路由 + 原生顶部栏 */
public class MainActivity extends Activity implements Screens.Nav {

    private LinearLayout content;
    private View[] tabButtons;
    private final String[] tabs = {"聊天", "社区", "玩家", "排行榜", "我的"};
    private final int[] tabColors = {UI.BLUE, UI.RED, UI.GREEN, UI.GOLD, UI.PINK};
    private TextView titleView;
    private Button backBtn;
    private int selected = 0;
    private String route = null;
    private String argA = "", argB = "", argC = "";

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // 初始化存储
        Stores.Settings.init(this);
        Stores.TokenStore.init(this);
        Stores.LocalProfile.init(this);
        if (Stores.TokenStore.isLoggedIn()) {
            Stores.CurrentUser.fromToken(Stores.TokenStore.load());
            Stores.LocalProfile.bind(Stores.CurrentUser.uid());
        } else Stores.LocalProfile.bind("");
        applyTheme();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(UI.BG);
        root.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 顶部栏
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setBackgroundColor(0xFF2B3A55);
        int tp = UI.dp(this, 12);
        top.setPadding(tp, tp, tp, tp);
        backBtn = UI.button(this, "‹", Color.TRANSPARENT, new View.OnClickListener() {
            public void onClick(View v) { onBack(); }
        });
        backBtn.setTextColor(Color.WHITE);
        backBtn.setTextSize(24);
        backBtn.setPadding(UI.dp(this, 6), 0, UI.dp(this, 12), 0);
        backBtn.setMinWidth(0);
        backBtn.setMinimumWidth(0);
        backBtn.setVisibility(View.GONE);
        top.addView(backBtn);
        titleView = UI.text(this, "掌上求生", 18, Color.WHITE, true);
        titleView.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(titleView);
        root.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 内容区
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(content);

        // 底部 tab
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setBackgroundColor(Color.WHITE);
        nav.setPadding(0, UI.dp(this, 6), 0, UI.dp(this, 6));
        tabButtons = new View[tabs.length];
        for (int i = 0; i < tabs.length; i++) {
            final int idx = i;
            Button b = new Button(this);
            b.setText(tabs[i]);
            b.setTextSize(12);
            b.setAllCaps(false);
            b.setBackgroundColor(Color.TRANSPARENT);
            b.setTextColor(i == 0 ? tabColors[i] : UI.GRAY);
            b.setPadding(0, UI.dp(this, 6), 0, UI.dp(this, 6));
            b.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            b.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { selectTab(idx); }
            });
            tabButtons[i] = b;
            nav.addView(b);
        }
        root.addView(nav, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(root);
        showMain();
        // 后台检查应用内更新（有新版本弹窗提示下载）
        UpdateChecker.check(new UpdateChecker.Callback() {
            public void onResult(String version, String url, String page, String notes) {
                if (!isFinishing()) UpdateChecker.showDialog(MainActivity.this, version, url, page, notes);
            }
        });
    }

    private void applyTheme() {
        int a = Stores.Settings.appearance();
        if (a == 1) setTheme(R.style.AppTheme);
        else if (a == 2) setTheme(android.R.style.Theme_Holo);
        else setTheme(R.style.AppTheme);
    }

    private void showMain() {
        route = null;
        titleView.setText("掌上求生");
        backBtn.setVisibility(View.GONE);
        for (int i = 0; i < tabButtons.length; i++)
            ((Button) tabButtons[i]).setTextColor(i == selected ? tabColors[i] : UI.GRAY);
        renderContent();
    }

    private void selectTab(int idx) {
        selected = idx;
        showMain();
    }

    private void renderContent() {
        content.removeAllViews();
        View v;
        if (route != null) {
            titleView.setText(titleOf(route));
            backBtn.setVisibility(View.VISIBLE);
            v = SubScreens.build(this, this, route, argA, argB, argC);
        } else {
            switch (selected) {
                case 0: v = SubScreens.conversationsTab(this, this); break;
                case 1: v = Screens.community(this, this); break;
                case 2: v = Screens.playersMerged(this, this); break;
                case 3: v = Screens.rank(this, this); break;
                case 4: v = Screens.me(this, this); break;
                default: v = SubScreens.conversationsTab(this, this);
            }
        }
        content.addView(v, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    }

    private String titleOf(String r) {
        if ("settings".equals(r)) return "设置";
        if ("donors".equals(r)) return "赞助名单";
        if ("register".equals(r)) return "注册";
        if ("mail".equals(r)) return "邮件中心";
        if ("friends".equals(r)) return "我的好友";
        if ("invite".equals(r)) return "邀请好友";
        if ("club".equals(r)) return "军团榜";
        if ("bind".equals(r)) return "邮箱绑定";
        if ("report".equals(r)) return "举报玩家";
        if ("conversations".equals(r)) return "消息";
        if ("chat".equals(r)) return argB.isEmpty() ? "私聊" : "与 " + argB;
        if ("profile".equals(r)) return "个人主页";
        return "掌上求生";
    }

    private void onBack() {
        if (route != null) {
            route = null;
            // 从注册返回时停留在"我的"
            showMain();
        } else finish();
    }

    @Override public void onBackPressed() { onBack(); }

    @Override public void go(String r, String a, String b, String c) {
        this.route = r;
        this.argA = a == null ? "" : a;
        this.argB = b == null ? "" : b;
        this.argC = c == null ? "" : c;
        renderContent();
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        PickImage.handleResult(this, requestCode, resultCode, data);
        SubScreens.onFileResult(this, requestCode, resultCode, data);
        SubScreens.onVideoResult(this, requestCode, resultCode, data);
        if (SubScreens.chatReload != null && resultCode == RESULT_OK) {
            // 私聊选图后刷新预览（图片在发送时才用到）
        }
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        SubScreens.onVoicePermissionResult(this, requestCode, permissions, grantResults);
        SubScreens.onFilePermissionResult(this, requestCode, grantResults);
    }
}
