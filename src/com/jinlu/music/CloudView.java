package com.jinlu.music;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import java.io.InputStream;

/** 云朵 + 米黄渐变背景，可换成自定义图片皮肤 */
public class CloudView extends View {

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cloud = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Bitmap bg;
    private int accent = 0xFFE8A33D;
    private boolean showClouds = true;
    private final long t0 = System.currentTimeMillis();

    public CloudView(Context c) {
        super(c);
        init();
    }

    public CloudView(Context c, AttributeSet a) {
        super(c, a);
        init();
    }

    public CloudView(Context c, AttributeSet a, int def) {
        super(c, a, def);
        init();
    }

    private void init() {
        cloud.setColor(0xE8FFFFFF);
    }

    public void setAccent(int color) {
        accent = color;
        invalidate();
    }

    public void setShowClouds(boolean on) {
        showClouds = on;
        invalidate();
    }

    /** 传空字符串表示清除自定义背景 */
    public void setBgImage(String uri) {
        bg = null;
        if (uri != null && uri.length() > 0) {
            try {
                InputStream in = getContext().getContentResolver().openInputStream(android.net.Uri.parse(uri));
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inSampleSize = 2;
                bg = BitmapFactory.decodeStream(in, null, o);
                if (in != null) in.close();
            } catch (Throwable ignore) {
            }
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) return;

        if (bg != null) {
            float scale = Math.max(w / (float) bg.getWidth(), h / (float) bg.getHeight());
            int dw = (int) (bg.getWidth() * scale);
            int dh = (int) (bg.getHeight() * scale);
            int left = (w - dw) / 2;
            int top = (h - dh) / 2;
            canvas.drawBitmap(bg, new Rect(0, 0, bg.getWidth(), bg.getHeight()),
                    new Rect(left, top, left + dw, top + dh), p);
            p.setColor(0x66FFF8E8);
            canvas.drawRect(0, 0, w, h, p);
        } else {
            p.setShader(new LinearGradient(0, 0, w * 0.35f, h,
                    new int[]{0xFFFFFBF2, 0xFFFDF1DA, 0xFFF7E5C6}, null, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, p);
            p.setShader(null);
        }

        // 主色柔光块
        p.setColor(withAlpha(accent, 26));
        canvas.drawCircle(w * 0.92f, h * 0.10f, w * 0.46f, p);
        p.setColor(withAlpha(accent, 18));
        canvas.drawCircle(w * 0.05f, h * 0.72f, w * 0.38f, p);
        p.setColor(withAlpha(0xFFFFFFFF, 90));
        canvas.drawCircle(w * 0.2f, h * 0.16f, w * 0.18f, p);

        if (showClouds) {
            float t = (System.currentTimeMillis() - t0) / 1000f;
            float drift1 = (float) Math.sin(t / 9.0) * w * 0.035f;
            float drift2 = (float) Math.cos(t / 12.0) * w * 0.05f;
            drawCloud(canvas, w * 0.24f + drift1, h * 0.07f, w * 0.115f, 236);
            drawCloud(canvas, w * 0.78f + drift2, h * 0.035f, w * 0.085f, 200);
            drawCloud(canvas, w * 0.66f + drift1, h * 0.30f, w * 0.07f, 130);
            drawCloud(canvas, w * 0.10f + drift2, h * 0.45f, w * 0.06f, 110);
        }

        // 低频重绘，省电
        postInvalidateDelayed(60);
    }

    private void drawCloud(Canvas canvas, float cx, float cy, float r, int alpha) {
        cloud.setColor(withAlpha(0xFFFFFF, alpha));
        canvas.drawCircle(cx, cy, r, cloud);
        canvas.drawCircle(cx + r * 0.85f, cy + r * 0.18f, r * 0.72f, cloud);
        canvas.drawCircle(cx - r * 0.85f, cy + r * 0.22f, r * 0.62f, cloud);
        canvas.drawRoundRect(cx - r * 1.35f, cy + r * 0.1f, cx + r * 1.5f, cy + r * 0.95f, r * 0.6f, r * 0.6f, cloud);
    }

    private static int withAlpha(int color, int a) {
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color));
    }
}
