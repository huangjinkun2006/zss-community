package com.kos.zss.lite.ui;

import android.app.Activity;
import android.app.Dialog;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import com.kos.zss.lite.api.SocialApi;

import java.util.ArrayList;
import java.util.List;

/**
 * 社区图片全屏预览：黑底 Dialog + 双指缩放 + 双击放大/还原 + 放大后单指拖动 +
 * 原始/缩小状态下左右滑动切换多图。纯系统 API，无第三方依赖。
 */
public final class ImageViewer {
    private ImageViewer() {}

    private static final int NONE = 0;
    private static final int DRAG = 1;
    private static final int ZOOM = 2;
    private static final float MAX_SCALE_MULTIPLE = 4f;

    /** 一项图片来源：url 与 b64 二选一（url 可为相对路径，自动拼服务域名） */
    private static final class Src {
        final String url;
        final String b64;
        Src(String url, String b64) { this.url = url; this.b64 = b64; }
    }

    /** 图片 URL 列表（相对路径拼 https://mctop.top/zss，完整 http 直接用） */
    public static void openUrls(Activity act, List<String> urls, int index) {
        if (urls == null || urls.isEmpty()) return;
        List<Src> list = new ArrayList<Src>();
        for (String u : urls) list.add(new Src(u, null));
        open(act, list, index);
    }

    /** 旧格式 base64 图片列表 */
    public static void openBase64(Activity act, List<String> b64s, int index) {
        if (b64s == null || b64s.isEmpty()) return;
        List<Src> list = new ArrayList<Src>();
        for (String b : b64s) list.add(new Src(null, b));
        open(act, list, index);
    }

    private static void open(Activity act, List<Src> srcs, int index) {
        if (act == null || srcs == null || srcs.isEmpty()) return;
        new Viewer(act, srcs, index);
    }

    private static final class Viewer {
        private final Activity act;
        private final Dialog dlg;
        private final ImageView iv;
        private final TextView hint;
        private final List<Src> srcs;
        private final Matrix matrix = new Matrix();
        private final Matrix baseMatrix = new Matrix();
        private final float[] mv = new float[9];

        private int index;
        private int loadSeq;
        private int mode = NONE;
        private int vw, vh;
        private float baseScale = 1f;
        private float lastX, lastY, downX, downY;
        private Bitmap current;

        Viewer(Activity act, List<Src> srcs, int index) {
            this.act = act;
            this.srcs = srcs;
            this.index = index >= 0 && index < srcs.size() ? index : 0;

            dlg = new Dialog(act, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
            FrameLayout root = new FrameLayout(act);
            root.setBackgroundColor(0xFF000000);
            iv = new ImageView(act);
            iv.setBackgroundColor(0xFF000000);
            iv.setScaleType(ImageView.ScaleType.MATRIX);
            root.addView(iv, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

            hint = new TextView(act);
            hint.setTextColor(0xB3FFFFFF);
            hint.setTextSize(12);
            hint.setPadding(UI.dp(act, 12), UI.dp(act, 8), UI.dp(act, 12), UI.dp(act, 16));
            FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
            hp.gravity = android.view.Gravity.BOTTOM | android.view.Gravity.CENTER_HORIZONTAL;
            hint.setLayoutParams(hp);
            root.addView(hint);
            dlg.setContentView(root);

            final GestureDetector gd = new GestureDetector(act, new GestureDetector.SimpleOnGestureListener() {
                @Override public boolean onDown(MotionEvent e) { return true; }
                @Override public boolean onDoubleTap(MotionEvent e) {
                    float s = getScale();
                    float target = s > baseScale * 1.6f ? baseScale : baseScale * 2.5f;
                    matrix.postScale(target / s, target / s, e.getX(), e.getY());
                    clampTranslate();
                    iv.setImageMatrix(matrix);
                    return true;
                }
            });
            final ScaleGestureDetector sgd = new ScaleGestureDetector(act,
                    new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                        @Override public boolean onScale(ScaleGestureDetector d) {
                            float s = getScale();
                            float factor = d.getScaleFactor();
                            float next = s * factor;
                            if (next < baseScale * 0.8f) factor = (baseScale * 0.8f) / s;
                            else if (next > baseScale * MAX_SCALE_MULTIPLE)
                                factor = (baseScale * MAX_SCALE_MULTIPLE) / s;
                            matrix.postScale(factor, factor, d.getFocusX(), d.getFocusY());
                            clampTranslate();
                            iv.setImageMatrix(matrix);
                            return true;
                        }
                    });

            iv.setOnTouchListener(new View.OnTouchListener() {
                public boolean onTouch(View v, MotionEvent e) {
                    sgd.onTouchEvent(e);
                    gd.onTouchEvent(e);
                    switch (e.getActionMasked()) {
                        case MotionEvent.ACTION_DOWN:
                            mode = DRAG;
                            lastX = downX = e.getX();
                            lastY = downY = e.getY();
                            break;
                        case MotionEvent.ACTION_POINTER_DOWN:
                            mode = ZOOM;
                            break;
                        case MotionEvent.ACTION_MOVE:
                            if (mode == DRAG && e.getPointerCount() == 1 && current != null
                                    && getScale() > baseScale * 1.02f) {
                                matrix.postTranslate(e.getX() - lastX, e.getY() - lastY);
                                clampTranslate();
                                iv.setImageMatrix(matrix);
                            }
                            lastX = e.getX();
                            lastY = e.getY();
                            break;
                        case MotionEvent.ACTION_POINTER_UP:
                            mode = DRAG;
                            break;
                        case MotionEvent.ACTION_UP:
                            mode = NONE;
                            float dx = e.getX() - downX;
                            float dy = e.getY() - downY;
                            if (current != null && getScale() <= baseScale * 1.05f
                                    && Math.abs(dx) > UI.dp(act, 45)
                                    && Math.abs(dx) > Math.abs(dy) * 1.4f) {
                                int ni = index + (dx < 0 ? 1 : -1);
                                if (ni >= 0 && ni < srcs.size()) load(ni);
                            }
                            break;
                        case MotionEvent.ACTION_CANCEL:
                            mode = NONE;
                            break;
                        default:
                            break;
                    }
                    return true;
                }
            });

            dlg.setOnDismissListener(new DialogInterface.OnDismissListener() {
                public void onDismiss(DialogInterface d) {
                    loadSeq++;
                    current = null;
                    iv.setImageBitmap(null);
                    matrix.reset();
                }
            });
            dlg.show();
            load(this.index);
        }

        private void load(final int i) {
            if (i < 0 || i >= srcs.size()) return;
            index = i;
            hint.setText((i + 1) + "/" + srcs.size() + " · 双击放大 · 双指缩放 · 左右滑动切换");
            final int seq = ++loadSeq;
            current = null;
            iv.setImageBitmap(null);
            matrix.reset();
            new Thread(new Runnable() {
                public void run() {
                    Src s = srcs.get(i);
                    Bitmap bmp = s.url != null ? SocialApi.bitmapOfUrl(s.url) : SocialApi.bitmapOf(s.b64);
                    if (bmp == null) return;
                    final Bitmap result = bmp;
                    iv.post(new Runnable() {
                        public void run() {
                            if (seq != loadSeq || !dlg.isShowing()) return;
                            current = result;
                            iv.setImageBitmap(result);
                            computeBase(result);
                        }
                    });
                }
            }).start();
        }

        private void computeBase(Bitmap bmp) {
            vw = iv.getWidth() > 0 ? iv.getWidth() : act.getResources().getDisplayMetrics().widthPixels;
            vh = iv.getHeight() > 0 ? iv.getHeight() : act.getResources().getDisplayMetrics().heightPixels;
            float s = Math.min(vw / (float) bmp.getWidth(), vh / (float) bmp.getHeight());
            baseScale = s;
            baseMatrix.reset();
            baseMatrix.setScale(s, s);
            baseMatrix.postTranslate((vw - bmp.getWidth() * s) / 2f, (vh - bmp.getHeight() * s) / 2f);
            matrix.set(baseMatrix);
            iv.setImageMatrix(matrix);
        }

        private float getScale() {
            matrix.getValues(mv);
            return mv[Matrix.MSCALE_X];
        }

        /** 放大时限制平移范围，保证图片边缘不会脱离屏幕；未铺满的维度居中 */
        private void clampTranslate() {
            if (current == null) return;
            matrix.getValues(mv);
            float s = mv[Matrix.MSCALE_X];
            float sw = current.getWidth() * s;
            float sh = current.getHeight() * s;
            float tx = mv[Matrix.MTRANS_X];
            float ty = mv[Matrix.MTRANS_Y];
            if (sw <= vw) tx = (vw - sw) / 2f;
            else if (tx > 0) tx = 0;
            else if (tx < vw - sw) tx = vw - sw;
            if (sh <= vh) ty = (vh - sh) / 2f;
            else if (ty > 0) ty = 0;
            else if (ty < vh - sh) ty = vh - sh;
            mv[Matrix.MTRANS_X] = tx;
            mv[Matrix.MTRANS_Y] = ty;
            matrix.setValues(mv);
        }
    }
}
