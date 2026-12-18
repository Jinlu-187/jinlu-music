package com.jinlu.music;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.LinkedHashMap;
import java.util.Map;

/** QQ 音乐账号登录：直接加载腾讯官方网页扫码，登录态只存在本机 */
public class QQLoginActivity extends Activity {

    private WebView web;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean finished = false;
    private boolean polling = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFFFFF8E8);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(12), dp(22), dp(12), dp(10));

        TextView back = new TextView(this);
        back.setText("‹ 返回");
        back.setTextSize(16);
        back.setTextColor(0xFF4A3A2A);
        back.setPadding(dp(4), dp(6), dp(12), dp(6));
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        TextView title = new TextView(this);
        title.setText("登录 QQ 音乐");
        title.setTextSize(16);
        title.setTextColor(0xFF4A3A2A);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        title.setGravity(Gravity.CENTER);
        title.setLayoutParams(tp);

        TextView done = new TextView(this);
        done.setText("已登录");
        done.setTextSize(14);
        done.setTextColor(Color.WHITE);
        done.setBackgroundResource(R.drawable.bg_btn);
        done.setPadding(dp(16), dp(8), dp(16), dp(8));
        done.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finishLogin();
            }
        });

        bar.addView(back);
        bar.addView(title);
        bar.addView(done);
        root.addView(bar);

        TextView hint = new TextView(this);
        hint.setText("在下面的页面里用 QQ 扫码登录，手机上确认后会自动返回。登录信息只保存在本机，不会上传到任何服务器。");
        hint.setTextSize(12);
        hint.setTextColor(0xFF8A7052);
        hint.setPadding(dp(16), 0, dp(16), dp(8));
        root.addView(hint);

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setUserAgentString(QQApi.UA);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        s.setSupportZoom(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(web, true);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView v, String url) {
                startPolling();
            }
        });
        web.setWebChromeClient(new WebChromeClient());
        root.addView(web, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        web.loadUrl("https://y.qq.com/");
    }

    private void startPolling() {
        if (polling) return;
        polling = true;
        ui.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (finished || isFinishing()) return;
                String ck = readCookies();
                if (QQApi.hasKey(ck) && QQApi.extractUin(ck).length() > 0) {
                    finishLogin();
                    return;
                }
                ui.postDelayed(this, 1500);
            }
        }, 1500);
    }

    private String readCookies() {
        CookieManager cm = CookieManager.getInstance();
        String[] urls = {"https://y.qq.com", "https://y.qq.com/", "https://c.y.qq.com", "https://u.y.qq.com", "https://qq.com", "https://graph.qq.com"};
        Map<String, String> map = new LinkedHashMap<>();
        for (String u : urls) {
            String c = cm.getCookie(u);
            if (c == null) continue;
            for (String part : c.split(";")) {
                String t = part.trim();
                int i = t.indexOf('=');
                if (i <= 0) continue;
                map.put(t.substring(0, i), t.substring(i + 1));
            }
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : map.entrySet()) {
            if (sb.length() > 0) sb.append("; ");
            sb.append(e.getKey()).append("=").append(e.getValue());
        }
        return sb.toString();
    }

    private void finishLogin() {
        if (finished) return;
        String ck = readCookies();
        String u = QQApi.extractUin(ck);
        if (u.length() == 0 || !QQApi.hasKey(ck)) {
            Toast.makeText(this, "还没检测到登录，请先扫码并在手机上确认", Toast.LENGTH_SHORT).show();
            return;
        }
        finished = true;
        QQApi.save(ck, u);
        SkinStore.saveQQ(this, ck, u);
        Toast.makeText(this, "登录成功，uin=" + u, Toast.LENGTH_SHORT).show();
        setResult(RESULT_OK, new Intent());
        finish();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        finished = true;
        if (web != null) {
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
