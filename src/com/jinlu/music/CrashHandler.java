package com.jinlu.music;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;

/** 把崩溃堆栈存到本地，下次启动弹出来，方便定位问题 */
public class CrashHandler implements Thread.UncaughtExceptionHandler {

    private static final String FILE = "last_crash.txt";
    private final Context ctx;
    private final Thread.UncaughtExceptionHandler def;

    public CrashHandler(Context c) {
        ctx = c.getApplicationContext();
        def = Thread.getDefaultUncaughtExceptionHandler();
    }

    public static void install(Context c) {
        Thread.setDefaultUncaughtExceptionHandler(new CrashHandler(c));
    }

    @Override
    public void uncaughtException(Thread t, Throwable e) {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append("时间：").append(new java.util.Date().toString()).append("\n");
            sb.append("线程：").append(t.getName()).append("\n");
            sb.append("版本：").append(BuildInfo.VERSION).append("\n\n");
            sb.append(android.util.Log.getStackTraceString(e));
            FileOutputStream out = new FileOutputStream(new File(ctx.getFilesDir(), FILE));
            out.write(sb.toString().getBytes("UTF-8"));
            out.close();
        } catch (Throwable ignore) {
        }
        if (def != null) def.uncaughtException(t, e);
    }

    public static String readLast(Context c) {
        File f = new File(c.getFilesDir(), FILE);
        if (!f.exists()) return null;
        try {
            BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append("\n");
            br.close();
            return sb.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    public static void clear(Context c) {
        File f = new File(c.getFilesDir(), FILE);
        if (f.exists()) f.delete();
    }
}
