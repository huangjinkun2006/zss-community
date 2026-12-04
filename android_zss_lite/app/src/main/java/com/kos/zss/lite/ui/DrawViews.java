package com.kos.zss.lite.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import java.util.List;

/** 自绘图表：甜甜圈 / 水平条 / 折线趋势（不依赖任何图表库） */
public final class DrawViews {
    private DrawViews() {}

    public static class Donut extends View {
        private List<Double> values; private int total; private String center;
        public Donut(Context c) { super(c); }
        public void setData(List<Double> v, int total, String center) {
            this.values = v; this.total = total; this.center = center; invalidate();
        }
        @Override protected void onDraw(Canvas cv) {
            super.onDraw(cv);
            int w = getWidth(), h = getHeight();
            float cx = w / 2f, cy = h / 2f;
            float r = Math.min(w, h) / 2f - UI.dp(getContext(), 24);
            if (r < 10) return;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(UI.dp(getContext(), 26));
            RectF rect = new RectF(cx - r, cy - r, cx + r, cy + r);
            double sum = 0;
            if (values != null) for (Double d : values) sum += d == null ? 0 : d;
            if (values == null || sum <= 0) {
                p.setColor(UI.LINE); cv.drawCircle(cx, cy, r, p);
            } else {
                float start = -90;
                for (int i = 0; i < values.size(); i++) {
                    double v = values.get(i) == null ? 0 : values.get(i);
                    if (v <= 0) continue;
                    float sweep = (float) (v / sum * 360);
                    p.setColor(UI.CHART[i % UI.CHART.length]);
                    cv.drawArc(rect, start, Math.max(sweep, 1.5f), false, p);
                    start += sweep;
                }
            }
            Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
            tp.setTextAlign(Paint.Align.CENTER);
            tp.setColor(UI.INK); tp.setTextSize(UI.dp(getContext(), 30));
            tp.setTypeface(android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD));
            cv.drawText(total > 0 ? String.valueOf(total) : (center == null ? "0" : center), cx, cy + 4, tp);
            tp.setTextSize(UI.dp(getContext(), 12)); tp.setColor(UI.GRAY);
            cv.drawText("当前在线", cx, cy + UI.dp(getContext(), 22), tp);
        }
    }

    /** 单条水平进度条 */
    public static class Bar extends View {
        private float pct; private int color = UI.BLUE;
        public Bar(Context c) { super(c); }
        public void set(float pct, int color) { this.pct = pct; this.color = color; invalidate(); }
        @Override protected void onDraw(Canvas cv) {
            super.onDraw(cv);
            int w = getWidth(), h = getHeight();
            float r = h / 2f;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(0xFFE8EDF4); cv.drawRoundRect(new RectF(0, 0, w, h), r, r, p);
            p.setColor(color);
            float fw = Math.max(r * 2, w * Math.max(0f, Math.min(1f, pct)));
            cv.drawRoundRect(new RectF(0, 0, fw, h), r, r, p);
        }
    }

    /** 折线：两组序列（今日/昨日） */
    public static class Line extends View {
        private List<List<Integer>> today, yest;
        public Line(Context c) { super(c); }
        public void setData(List<List<Integer>> t, List<List<Integer>> y) { today = t; yest = y; invalidate(); }
        @Override protected void onDraw(Canvas cv) {
            super.onDraw(cv);
            int w = getWidth(), h = getHeight();
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(UI.dp(getContext(), 2));
            // 背景网格
            p.setColor(UI.LINE); p.setStrokeWidth(1);
            for (int i = 1; i < 4; i++) { float y = h * i / 4f; cv.drawLine(0, y, w, y, p); }
            drawSeries(cv, yest, 0xFFB9C6D8, w, h);
            drawSeries(cv, today, UI.BLUE, w, h);
            // 图例
            p.setStyle(Paint.Style.FILL);
            p.setColor(UI.BLUE); cv.drawCircle(UI.dp(getContext(), 8), h - UI.dp(getContext(), 6), UI.dp(getContext(), 4), p);
            p.setColor(UI.GRAY);
            p.setTextSize(UI.dp(getContext(), 12));
            cv.drawText("今日", UI.dp(getContext(), 18), h - UI.dp(getContext(), 2), p);
            p.setColor(0xFFB9C6D8); cv.drawCircle(UI.dp(getContext(), 66), h - UI.dp(getContext(), 6), UI.dp(getContext(), 4), p);
            p.setColor(UI.GRAY); cv.drawText("昨日", UI.dp(getContext(), 76), h - UI.dp(getContext(), 2), p);
        }
        private void drawSeries(Canvas cv, List<List<Integer>> data, int color, int w, int h) {
            if (data == null || data.isEmpty()) return;
            // 每个点是 [时间戳, 在线人数]，提取在线人数（第二个元素）形成折线
            double[] vals = new double[data.size()];
            double max = 0; int n = 0;
            for (List<Integer> row : data) {
                if (row == null || row.size() < 2) continue;
                double v = row.get(1);
                vals[n++] = v;
                if (v > max) max = v;
            }
            if (n < 2) return;
            if (max <= 0) max = 1;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(UI.dp(getContext(), 2)); p.setColor(color);
            float padTop = UI.dp(getContext(), 10), padBottom = UI.dp(getContext(), 24);
            float plotH = h - padTop - padBottom;
            float prevX = 0, prevY = 0;
            for (int i = 0; i < n; i++) {
                float x = (float) i / (n - 1) * w;
                float y = padTop + plotH - (float) (vals[i] / max) * plotH;
                if (i > 0) cv.drawLine(prevX, prevY, x, y, p);
                prevX = x; prevY = y;
            }
        }
    }
}
