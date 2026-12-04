package com.kos.zss.lite.ui;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.provider.MediaStore;

import java.io.InputStream;

/** 图片选择（兼容 API 19 的 startActivityForResult） */
public final class PickImage {
    private PickImage() {}
    public static final int REQ = 2001;

    public interface Callback { void onBitmap(Bitmap bmp); }
    private static Callback callback;
    /** 私聊发送用：选中的图暂存为 base64 */
    private static Bitmap pendingChatBitmap;
    private static boolean chatMode;

    public static void pick(Activity act) {
        chatMode = true;
        callback = null;
        pendingChatBitmap = null;
        launch(act);
    }
    public static void pickFor(Activity act, Callback cb) {
        chatMode = false;
        callback = cb;
        pendingChatBitmap = null;
        launch(act);
    }
    private static void launch(Activity act) {
        Intent intent = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
        intent.setType("image/*");
        act.startActivityForResult(intent, REQ);
    }

    /** 在 Activity.onActivityResult 中调用 */
    public static void handleResult(Activity act, int reqCode, int resultCode, Intent data) {
        if (reqCode != REQ || resultCode != Activity.RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        Bitmap bmp = null;
        try {
            InputStream in = act.getContentResolver().openInputStream(uri);
            if (in != null) {
                bmp = BitmapFactory.decodeStream(in);
                in.close();
            }
        } catch (Exception ignored) {}
        if (bmp == null) return;
        // 压缩大图，避免 base64 过大 / OOM
        bmp = scaleDown(bmp, 1280);
        if (chatMode) pendingChatBitmap = bmp;
        else if (callback != null) callback.onBitmap(bmp);
    }

    /** 私聊：取出并清空待发送图片，返回 base64 */
    public static String consume(Activity act) {
        if (pendingChatBitmap == null) return "";
        String b64 = com.kos.zss.lite.api.SocialApi.b64Of(pendingChatBitmap, 70);
        pendingChatBitmap = null;
        return b64;
    }
    /** 私聊：是否有待发送图片（供 UI 提示） */
    public static boolean hasPending() { return pendingChatBitmap != null; }

    private static Bitmap scaleDown(Bitmap src, int max) {
        int w = src.getWidth(), h = src.getHeight();
        int maxSide = Math.max(w, h);
        if (maxSide <= max) return src;
        float ratio = (float) max / maxSide;
        return Bitmap.createScaledBitmap(src, Math.round(w * ratio), Math.round(h * ratio), true);
    }
}
