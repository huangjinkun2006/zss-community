package com.kos.zss.lite.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.AsyncTask;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** 原生 View 通用工具：颜色 / 卡片 / 布局 / 异步任务 */
public final class UI {
    private UI() {}

    // 柔和配色（与原版 chart 色一致）
    public static final int BLUE = 0xFF4A7FB5, GREEN = 0xFF4A9E78, GOLD = 0xFFC99A4B,
            PURPLE = 0xFF8E6FB5, PINK = 0xFFD07090, RED = 0xFFD05A5A, ORANGE = 0xFFD08A4B,
            GRAY = 0xFF8A97A8, INK = 0xFF233046, SUBINK = 0xFF6B7890, CARD = 0xFFFFFFFF,
            BG = 0xFFF2F5F9, LINE = 0xFFE2E8F0;
    public static final int[] CHART = { 0xFF7FA6D4, 0xFF8FBF9F, 0xFFD9AE7C, 0xFFB39BC8, 0xFFD9A0A8 };

    public static int dp(Context c, float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics());
    }

    public static GradientDrawable rounded(int fill, int radiusDp, Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(c, radiusDp));
        return d;
    }
    public static GradientDrawable roundedStroke(int fill, int strokeColor, int strokePx, int radiusDp, Context c) {
        GradientDrawable d = rounded(fill, radiusDp, c);
        d.setStroke(strokePx, strokeColor);
        return d;
    }

    /** 卡片容器：白底圆角 + 内边距 */
    public static LinearLayout card(Context c) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(rounded(CARD, 12, c));
        int p = dp(c, 14);
        box.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(c, 12));
        box.setLayoutParams(lp);
        return box;
    }

    public static TextView text(Context c, String s, int sizeSp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sizeSp);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, android.graphics.Typeface.BOLD);
        return t;
    }

    public static TextView sectionTitle(Context c, String title, String sub) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(c, 12), 0, dp(c, 6));
        TextView t = text(c, title, 16, INK, true);
        row.addView(t);
        if (!TextUtils.isEmpty(sub)) {
            TextView s = text(c, "  " + sub, 11, GRAY, false);
            row.addView(s);
        }
        // 用不可见占位承载 row 的布局参数（返回 TextView 不便），改为直接返回带标签的 TextView
        TextView holder = new TextView(c);
        holder.setVisibility(View.GONE);
        holder.setTag(row);
        return holder;
    }

    /** 区块标题（直接可 addView 的水平 LinearLayout） */
    public static View header(Context c, String title, String sub) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(c, 2), dp(c, 16), dp(c, 2), dp(c, 8));
        row.addView(text(c, title, 17, INK, true));
        if (!TextUtils.isEmpty(sub)) row.addView(text(c, "   " + sub, 11, GRAY, false));
        return row;
    }

    public static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(LINE);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
        return v;
    }

    /** 可点击列表行：左侧色块图标(文字) + 标题 + 副标题 + 箭头 */
    public static LinearLayout listRow(Context c, String glyph, int glyphColor, String title, String sub, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int p = dp(c, 14);
        row.setPadding(p, p, p, p);
        row.setBackground(rounded(CARD, 10, c));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(c, 8));
        row.setLayoutParams(lp);

        TextView ic = text(c, glyph, 18, Color.WHITE, true);
        ic.setGravity(Gravity.CENTER);
        ic.setBackground(rounded(glyphColor, 8, c));
        int icSize = dp(c, 36);
        ic.setLayoutParams(new LinearLayout.LayoutParams(icSize, icSize));
        row.addView(ic);

        LinearLayout mid = new LinearLayout(c);
        mid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        mlp.setMargins(dp(c, 12), 0, dp(c, 8), 0);
        mid.setLayoutParams(mlp);
        mid.addView(text(c, title, 15, INK, true));
        if (!TextUtils.isEmpty(sub)) mid.addView(text(c, sub, 11, GRAY, false));
        row.addView(mid);

        row.addView(text(c, "›", 22, GRAY, false));
        if (click != null) row.setOnClickListener(click);
        return row;
    }

    public static Button button(Context c, String label, int bg, View.OnClickListener click) {
        Button b = new Button(c);
        b.setText(label);
        b.setTextColor(Color.WHITE);
        b.setTextSize(14);
        b.setBackground(rounded(bg, 8, c));
        b.setAllCaps(false);
        if (click != null) b.setOnClickListener(click);
        return b;
    }

    public static EditText input(Context c, String hint, String value, boolean password) {
        EditText e = new EditText(c);
        e.setHint(hint);
        if (value != null) e.setText(value);
        if (password) e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        e.setTextSize(15);
        e.setTextColor(INK);
        e.setBackground(roundedStroke(CARD, LINE, dp(c, 1), 8, c));
        e.setPadding(dp(c, 12), dp(c, 10), dp(c, 12), dp(c, 10));
        e.setSingleLine(true);
        return e;
    }

    /** 通用异步任务：doBg 在子线程，onUi 在主线程；自带 ProgressDialog */
    public static <T> void async(final Context c, final String loading,
                                 final Bg<T> bg, final Ui<T> ui) {
        final ProgressDialog pd = loading == null ? null : ProgressDialog.show(c, "", loading, true, true);
        new AsyncTask<Void, Void, Object[]>() {
            @Override protected Object[] doInBackground(Void... params) {
                try { return new Object[]{ Boolean.TRUE, bg.run() }; }
                catch (Exception e) { return new Object[]{ Boolean.FALSE, e }; }
            }
            @Override protected void onPostExecute(Object[] r) {
                if (pd != null && pd.isShowing()) { try { pd.dismiss(); } catch (Exception ignored) {} }
                if (Boolean.TRUE.equals(r[0])) ui.ok((T) r[1]);
                else ui.fail((Exception) r[1]);
            }
        }.execute();
    }

    public interface Bg<T> { T run() throws Exception; }
    public interface Ui<T> { void ok(T result); void fail(Exception e); }

    public static void toast(Context c, String s) { Toast.makeText(c, s, Toast.LENGTH_SHORT).show(); }
    public static String msg(Exception e) {
        if (e == null) return "未知错误";
        if (e instanceof com.kos.zss.lite.api.ApiException) return e.getMessage();
        String m = e.getMessage();
        return TextUtils.isEmpty(m) ? e.getClass().getSimpleName() : m;
    }

    /** 主页面根：滚动内容容器 */
    public static ScrollView scroll(Context c) {
        ScrollView sv = new ScrollView(c);
        sv.setFillViewport(true);
        return sv;
    }
    public static LinearLayout vertical(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        int p = dp(c, 14);
        l.setPadding(p, p, p, dp(c, 24));
        return l;
    }
}
