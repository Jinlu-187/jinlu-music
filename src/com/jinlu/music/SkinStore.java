package com.jinlu.music;

import android.content.Context;
import android.content.SharedPreferences;

/** 皮肤与登录态存储 */
public class SkinStore {
    private static final String P = "jinlu_music_v1";
    public static final int[] ACCENTS = {0xFFE8A33D, 0xFFE58C8C, 0xFF8FB98A, 0xFF7FA8D9, 0xFFB79BD6, 0xFFD9A26B};

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(P, Context.MODE_PRIVATE);
    }

    public static int accent(Context c) {
        return sp(c).getInt("accent", ACCENTS[0]);
    }

    public static void setAccent(Context c, int color) {
        sp(c).edit().putInt("accent", color).apply();
    }

    public static String bgUri(Context c) {
        return sp(c).getString("bg", "");
    }

    public static void setBgUri(Context c, String uri) {
        sp(c).edit().putString("bg", uri).apply();
    }

    public static boolean clouds(Context c) {
        return sp(c).getBoolean("clouds", true);
    }

    public static void setClouds(Context c, boolean on) {
        sp(c).edit().putBoolean("clouds", on).apply();
    }

    public static String cookie(Context c) {
        return sp(c).getString("qq_cookie", "");
    }

    public static String uin(Context c) {
        return sp(c).getString("qq_uin", "");
    }

    public static String nick(Context c) {
        return sp(c).getString("qq_nick", "");
    }

    public static void saveQQ(Context c, String cookie, String uin) {
        sp(c).edit().putString("qq_cookie", cookie).putString("qq_uin", uin).apply();
    }

    public static void clearQQ(Context c) {
        sp(c).edit().remove("qq_cookie").remove("qq_uin").remove("qq_nick").apply();
    }

    // ---- 听完自动移出歌单 ----

    public static boolean autoRemove(Context c) {
        return sp(c).getBoolean("auto_remove", false);
    }

    public static void setAutoRemove(Context c, boolean on) {
        sp(c).edit().putBoolean("auto_remove", on).apply();
    }

    /** 触发阈值，百分比 */
    public static int autoRemovePercent(Context c) {
        return sp(c).getInt("auto_remove_pct", 90);
    }

    public static void setAutoRemovePercent(Context c, int pct) {
        sp(c).edit().putInt("auto_remove_pct", pct).apply();
    }

    /** true = 每次都问一下；false = 直接移出 */
    public static boolean autoRemoveAsk(Context c) {
        return sp(c).getBoolean("auto_remove_ask", true);
    }

    public static void setAutoRemoveAsk(Context c, boolean ask) {
        sp(c).edit().putBoolean("auto_remove_ask", ask).apply();
    }

    public static String localDir(Context c) {
        return sp(c).getString("local_dir", "");
    }

    public static void setLocalDir(Context c, String uri) {
        sp(c).edit().putString("local_dir", uri).apply();
    }
}
