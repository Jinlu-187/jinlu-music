package com.jinlu.music;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 极简异步封面加载 */
public class ImageLoader {

    private static final LruCache<String, Bitmap> cache = new LruCache<>(60);
    private static final ExecutorService pool = Executors.newFixedThreadPool(3);
    private static final Handler ui = new Handler(Looper.getMainLooper());

    public static void into(final String url, final ImageView iv, final int fallback) {
        if (iv == null) return;
        if (url == null || url.length() == 0) {
            iv.setImageResource(fallback);
            return;
        }
        Bitmap b = cache.get(url);
        if (b != null) {
            iv.setImageBitmap(b);
            return;
        }
        iv.setImageResource(fallback);
        iv.setTag(url);
        pool.execute(new Runnable() {
            @Override
            public void run() {
                Bitmap bmp = null;
                try {
                    HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
                    con.setConnectTimeout(10000);
                    con.setReadTimeout(12000);
                    con.setRequestProperty("User-Agent", QQApi.UA);
                    InputStream in = con.getInputStream();
                    bmp = BitmapFactory.decodeStream(in);
                    if (in != null) in.close();
                } catch (Throwable ignore) {
                }
                if (bmp == null) return;
                cache.put(url, bmp);
                final Bitmap fb = bmp;
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        if (url.equals(iv.getTag())) iv.setImageBitmap(fb);
                    }
                });
            }
        });
    }
}
