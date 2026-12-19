package com.jinlu.music;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class MainActivity extends Activity implements Player.Listener {

    private static final int TAB_LOCAL = 0, TAB_QQ = 1, TAB_SKIN = 2;
    private static final int REQ_TREE = 1001, REQ_BG = 1002, REQ_PERM = 1003;

    private int tab = TAB_LOCAL;
    private boolean qqInSongs = false;

    private CloudView cloud;
    private ListView list;
    private ScrollView panelScroll;
    private LinearLayout panel;
    private LinearLayout miniPlayer;
    private ImageView miniPlay;
    private TextView miniTitle, miniArtist;
    private TextView tabLocal, tabQq, tabSkin;

    private final List<Object> rows = new ArrayList<>();
    private final List<Song> localSongs = new ArrayList<>();
    private final List<Song> qqSongs = new ArrayList<>();
    private final List<Song.Playlist> playlists = new ArrayList<>();
    private RowAdapter adapter;
    private final Handler ui = new Handler(Looper.getMainLooper());

    private WebView probe;
    private WebCb webCb;

    /** 当前打开的歌单（自动移出只对它生效） */
    private Song.Playlist curPlaylist;
    /** 本轮已经处理过的歌曲 mid，避免重复弹窗 */
    private final java.util.HashSet<String> autoDone = new java.util.HashSet<>();
    private final Handler tick = new Handler(Looper.getMainLooper());

    interface WebCb {
        void onJson(String s);
    }

    /** 列表里的工具行 */
    static class Hdr {
        String text;
        String action;

        Hdr(String t, String a) {
            text = t;
            action = a;
        }
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        CrashHandler.install(this);
        setContentView(R.layout.activity_main);
        QQApi.init(this);
        Player.get(this);

        cloud = (CloudView) findViewById(R.id.cloud);
        list = (ListView) findViewById(R.id.listView);
        panelScroll = (ScrollView) findViewById(R.id.panelScroll);
        panel = (LinearLayout) findViewById(R.id.panel);
        miniPlayer = (LinearLayout) findViewById(R.id.miniPlayer);
        miniPlay = (ImageView) findViewById(R.id.miniPlay);
        miniTitle = (TextView) findViewById(R.id.miniTitle);
        miniArtist = (TextView) findViewById(R.id.miniArtist);
        tabLocal = (TextView) findViewById(R.id.tabLocal);
        tabQq = (TextView) findViewById(R.id.tabQq);
        tabSkin = (TextView) findViewById(R.id.tabSkin);

        adapter = new RowAdapter();
        list.setAdapter(adapter);

        findViewById(R.id.btnSkin).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setTab(TAB_SKIN);
            }
        });
        tabLocal.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setTab(TAB_LOCAL);
            }
        });
        tabQq.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setTab(TAB_QQ);
            }
        });
        tabSkin.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setTab(TAB_SKIN);
            }
        });

        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int pos, long id) {
                Object o = rows.get(pos);
                if (o instanceof Song) {
                    playSongAt(pos);
                } else if (o instanceof Song.Playlist) {
                    openPlaylist((Song.Playlist) o);
                } else if (o instanceof Hdr) {
                    handleHeader((Hdr) o);
                }
            }
        });

        list.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> parent, View view, int pos, long id) {
                Object o = rows.get(pos);
                if (o instanceof Song && ((Song) o).source == Song.SRC_QQ) {
                    songMenu((Song) o);
                    return true;
                }
                return false;
            }
        });

        miniPlay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Player.get(MainActivity.this).toggle();
            }
        });
        miniPlayer.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, PlayerActivity.class));
            }
        });
        findViewById(R.id.miniNext).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Player.get(MainActivity.this).next();
            }
        });

        applySkin();
        setTab(TAB_LOCAL);
        restoreLocal();

        initProbe();

        ui.postDelayed(new Runnable() {
            @Override
            public void run() {
                maybeShowCrash();
            }
        }, 700);
    }

    private void maybeShowCrash() {
        final String log = CrashHandler.readLast(this);
        if (log == null) return;
        new AlertDialog.Builder(this)
                .setTitle("上次运行崩溃了")
                .setMessage(log.length() > 3000 ? log.substring(0, 3000) : log)
                .setPositiveButton("复制给开发者", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int w) {
                        copyText(log);
                    }
                })
                .setNegativeButton("关闭", null)
                .setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
                    @Override
                    public void onDismiss(android.content.DialogInterface d) {
                        CrashHandler.clear(MainActivity.this);
                    }
                })
                .show();
    }

    private void copyText(String t) {
        try {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(android.content.ClipData.newPlainText("jinlu", t));
            hint("已复制到剪贴板");
        } catch (Throwable ignore) {
        }
    }

    private void showDiag() {
        String info = "登录 uin：" + (QQApi.uinValue().length() == 0 ? "未登录" : QQApi.uinValue())
                + "\n版本：" + BuildInfo.VERSION + "\n\n" + QQApi.diagText();
        final String text = info;
        new AlertDialog.Builder(this)
                .setTitle("诊断信息")
                .setMessage(info.length() > 4000 ? info.substring(0, 4000) : info)
                .setPositiveButton("复制", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int w) {
                        copyText(text);
                    }
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    // ---------------- 皮肤 ----------------

    private void applySkin() {
        int accent = SkinStore.accent(this);
        cloud.setAccent(accent);
        cloud.setShowClouds(SkinStore.clouds(this));
        cloud.setBgImage(SkinStore.bgUri(this));
        miniPlay.setBackground(pill(accent));
    }

    private GradientDrawable pill(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(30));
        g.setColor(color);
        return g;
    }

    private void setTab(int t) {
        tab = t;
        panelScroll.setVisibility(View.GONE);
        list.setVisibility(View.VISIBLE);
        int on = 0xFF4A3A2A, off = 0xFFB8A38A;
        tabLocal.setTextColor(t == TAB_LOCAL ? on : off);
        tabQq.setTextColor(t == TAB_QQ ? on : off);
        tabSkin.setTextColor(t == TAB_SKIN ? on : off);
        tabLocal.setTypeface(null, t == TAB_LOCAL ? 1 : 0);
        tabQq.setTypeface(null, t == TAB_QQ ? 1 : 0);
        tabSkin.setTypeface(null, t == TAB_SKIN ? 1 : 0);

        try {
            if (t == TAB_LOCAL) {
                qqInSongs = false;
                showLocal();
            } else if (t == TAB_QQ) {
                showQQ();
            } else {
                showSkin();
            }
        } catch (Throwable e) {
            logError("切换标签", e);
        }
    }

    // ---------------- 本地 ----------------

    private void restoreLocal() {
        String dir = SkinStore.localDir(this);
        if (dir.length() > 0) scanTree(Uri.parse(dir), false);
        else if (hasAudioPermission()) scanMediaStore(false);
    }

    private boolean hasAudioPermission() {
        if (Build.VERSION.SDK_INT < 23) return true;
        String p = Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_AUDIO : Manifest.permission.READ_EXTERNAL_STORAGE;
        return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED;
    }

    private void ensurePermission() {
        if (hasAudioPermission()) {
            scanMediaStore(true);
            return;
        }
        String p = Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_AUDIO : Manifest.permission.READ_EXTERNAL_STORAGE;
        requestPermissions(new String[]{p}, REQ_PERM);
    }

    private void showLocal() {
        rows.clear();
        rows.add(new Hdr("本地曲库 · " + localSongs.size() + " 首（点这里重新扫描手机音乐）", "scan"));
        rows.add(new Hdr("＋ 添加一个音乐文件夹", "folder"));
        rows.addAll(localSongs);
        adapter.notifyDataSetChanged();
        if (localSongs.isEmpty()) hint("还没有本地歌曲，点上面的「重新扫描」或「添加文件夹」");
    }

    private void hint(String s) {
        // 轻提示，不打断操作
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private void scanMediaStore(boolean toast) {
        List<Song> found = new ArrayList<>();
        try {
            ContentResolver cr = getContentResolver();
            Uri base = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
            String[] proj = {MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE,
                    MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM,
                    MediaStore.Audio.Media.DURATION};
            Cursor c = cr.query(base, proj, MediaStore.Audio.Media.IS_MUSIC + "!=0", null,
                    MediaStore.Audio.Media.TITLE + " COLLATE NOCASE ASC");
            if (c != null) {
                while (c.moveToNext()) {
                    long id = c.getLong(0);
                    String title = c.getString(1);
                    String artist = c.getString(2);
                    String album = c.getString(3);
                    long dur = c.getLong(4);
                    Uri u = ContentUris.withAppendedId(base, id);
                    found.add(Song.local(or(title, "未知歌曲"), or(artist, "未知歌手"), or(album, ""), u.toString(), dur));
                }
                c.close();
            }
        } catch (Throwable ignore) {
        }
        if (!found.isEmpty()) {
            localSongs.clear();
            localSongs.addAll(found);
        }
        if (tab == TAB_LOCAL) showLocal();
        if (toast) hint(found.isEmpty() ? "没有扫描到音乐文件" : "扫描到 " + found.size() + " 首");
    }

    private static String or(String s, String def) {
        return s == null || s.length() == 0 || "<unknown>".equals(s) ? def : s;
    }

    private void pickFolder() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(i, REQ_TREE);
    }

    private void scanTree(final Uri tree, final boolean toast) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<Song> found = new ArrayList<>();
                try {
                    String rootId = DocumentsContract.getTreeDocumentId(tree);
                    walk(tree, rootId, found, 0);
                } catch (Throwable ignore) {
                }
                Collections.sort(found, new Comparator<Song>() {
                    @Override
                    public int compare(Song a, Song b) {
                        return a.title.compareToIgnoreCase(b.title);
                    }
                });
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        if (!found.isEmpty()) {
                            localSongs.clear();
                            localSongs.addAll(found);
                            if (tab == TAB_LOCAL) showLocal();
                        } else if (toast) {
                            hint("这个文件夹里没有找到 MP3 / FLAC 等音频");
                        }
                    }
                });
            }
        }).start();
    }

    private void walk(Uri tree, String parentId, List<Song> out, int depth) {
        if (depth > 6 || out.size() > 3000) return;
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId);
        Cursor c = null;
        try {
            c = getContentResolver().query(children, new String[]{
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE}, null, null, null);
            if (c == null) return;
            while (c.moveToNext()) {
                String id = c.getString(0);
                String name = c.getString(1);
                String mime = c.getString(2);
                if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) {
                    walk(tree, id, out, depth + 1);
                } else if (isAudio(name)) {
                    Uri doc = DocumentsContract.buildDocumentUriUsingTree(tree, id);
                    String title = name;
                    int dot = title.lastIndexOf('.');
                    if (dot > 0) title = title.substring(0, dot);
                    out.add(Song.local(title, "本地文件", "", doc.toString(), 0));
                }
            }
        } catch (Throwable ignore) {
        } finally {
            if (c != null) c.close();
        }
    }

    private boolean isAudio(String n) {
        if (n == null) return false;
        String s = n.toLowerCase();
        return s.endsWith(".mp3") || s.endsWith(".flac") || s.endsWith(".m4a") || s.endsWith(".aac")
                || s.endsWith(".wav") || s.endsWith(".ogg") || s.endsWith(".ape");
    }

    // ---------------- QQ 音乐 ----------------

    private void showQQ() {
        try {
            if (!QQApi.loggedIn()) {
                qqInSongs = false;
                showQQLoginPanel();
                return;
            }
            qqInSongs = false;
            if (playlists.isEmpty()) {
                loadPlaylists();
            } else {
                renderPlaylists();
            }
        } catch (Throwable t) {
            logError("打开 QQ 音乐页", t);
        }
    }

    private void logError(String where, Throwable t) {
        String stack = android.util.Log.getStackTraceString(t);
        QQApi.log("异常[" + where + "] " + stack);
        try {
            Toast.makeText(this, where + "出错：" + t.getClass().getSimpleName() + "，可在「皮肤 → 诊断信息」里看详情",
                    Toast.LENGTH_LONG).show();
        } catch (Throwable ignore) {
        }
    }

    private void showQQLoginPanel() {
        list.setVisibility(View.GONE);
        panelScroll.setVisibility(View.VISIBLE);
        panel.removeAllViews();

        panel.addView(card("QQ 音乐还没登录",
                "登录后就能看到你自己的歌单和收藏，点歌直接播。登录走腾讯官方网页扫码，登录信息只保存在这台手机上。"));
        panel.addView(button("扫码登录 QQ 音乐", SkinStore.accent(this), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivityForResult(new Intent(MainActivity.this, QQLoginActivity.class), 2001);
            }
        }));
        panel.addView(button("手动粘贴 Cookie 登录", 0xFFB79BD6, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pasteCookie();
            }
        }));
        panel.addView(note("如果扫码页面打不开，可以在手机浏览器登录 y.qq.com，把 Cookie 复制过来粘贴。"));
    }

    private void showQQEmptyPanel() {
        list.setVisibility(View.GONE);
        panelScroll.setVisibility(View.VISIBLE);
        panel.removeAllViews();
        panel.addView(card("登录成功了，但没读到歌单",
                "可能是接口返回空、账号里确实没有歌单，或者腾讯那边临时风控。可以先重试；还不行就看诊断信息，把里面的内容发我。"));
        panel.addView(button("重新读取歌单", SkinStore.accent(this), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                playlists.clear();
                loadPlaylists();
            }
        }));
        panel.addView(button("查看诊断信息", 0xFFB79BD6, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showDiag();
            }
        }));
        panel.addView(button("用歌单链接听歌（不依赖我的歌单）", 0xFF8FB98A, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                searchQQ();
            }
        }));
        panel.addView(button("退出登录，重新扫码", 0xFFD9A26B, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                QQApi.logout();
                SkinStore.clearQQ(MainActivity.this);
                playlists.clear();
                showQQ();
            }
        }));
    }

    private void pasteCookie() {
        final EditText et = new EditText(this);
        et.setHint("粘贴包含 uin 和 qm_keyst 的 Cookie");
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        et.setMinLines(3);
        new AlertDialog.Builder(this)
                .setTitle("手动登录")
                .setView(et)
                .setPositiveButton("保存", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int w) {
                        String ck = et.getText().toString().trim();
                        String u = QQApi.extractUin(ck);
                        if (u.length() == 0 || !QQApi.hasKey(ck)) {
                            hint("Cookie 里没有找到 uin 或 qm_keyst");
                            return;
                        }
                        QQApi.save(ck, u);
                        SkinStore.saveQQ(MainActivity.this, ck, u);
                        playlists.clear();
                        showQQ();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void loadPlaylists() {
        hint("正在读取你的歌单…");
        if (probe != null && QQApi.loggedIn()) {
            String url = null;
            try {
                url = QQApi.playlistsUrl();
            } catch (Throwable t) {
                QQApi.log("歌单地址构造失败 " + t);
            }
            if (url != null) {
                webGet("歌单", url, new WebCb() {
                    @Override
                    public void onJson(String json) {
                        List<Song.Playlist> got = QQApi.parsePlaylists(json);
                        QQApi.log("网页通道歌单 " + got.size() + " 个");
                        if (!got.isEmpty()) applyPlaylists(got);
                        else loadPlaylistsHttp();
                    }
                });
                return;
            }
        }
        loadPlaylistsHttp();
    }

    private void applyPlaylists(List<Song.Playlist> got) {
        try {
            playlists.clear();
            playlists.addAll(got);
            if (playlists.isEmpty()) showQQEmptyPanel();
            else renderPlaylists();
        } catch (Throwable t) {
            logError("渲染歌单", t);
        }
    }

    private void loadPlaylistsHttp() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<Song.Playlist> got = QQApi.playlists();
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        applyPlaylists(got);
                    }
                });
            }
        }).start();
    }

    private void renderPlaylists() {
        qqInSongs = false;
        curPlaylist = null;
        rows.clear();
        rows.add(new Hdr("我的歌单 · uin " + QQApi.uinValue() + "（点这里刷新）", "refresh"));
        rows.add(new Hdr("🔍 搜索歌曲 / 粘贴歌单链接", "search"));
        rows.addAll(playlists);
        rows.add(new Hdr("退出 QQ 音乐登录", "logout"));
        list.setVisibility(View.VISIBLE);
        panelScroll.setVisibility(View.GONE);
        adapter.notifyDataSetChanged();
    }

    private void openPlaylist(final Song.Playlist p) {
        hint("正在打开「" + p.name + "」…");
        loadSongsPage(p, 0, new java.util.ArrayList<Song>());
    }

    /** 分页读取歌单（每页 200 首），大歌单也不会超时 */
    private void loadSongsPage(final Song.Playlist p, final int begin, final List<Song> acc) {
        if (probe != null && QQApi.loggedIn()) {
            String url = null;
            try {
                url = QQApi.dissUrl(p.id, begin, 200);
            } catch (Throwable t) {
                QQApi.log("歌单详情地址构造失败 " + t);
            }
            if (url != null) {
                webGet("歌单详情@" + begin, url, 30000, new WebCb() {
                    @Override
                    public void onJson(String json) {
                        List<Song> got = null;
                        try {
                            got = QQApi.parseSongs(json);
                        } catch (Throwable t) {
                            QQApi.log("网页通道歌曲解析失败 " + t);
                        }
                        int n = got == null ? 0 : got.size();
                        QQApi.log("网页通道歌曲 @" + begin + " 共 " + n + " 首");
                        if (n > 0) {
                            acc.addAll(got);
                            applySongs(p, acc);
                            if (n >= 200 && acc.size() < 3000) {
                                ui.post(new Runnable() {
                                    @Override
                                    public void run() {
                                        loadSongsPage(p, begin + 200, acc);
                                    }
                                });
                            }
                            return;
                        }
                        if (acc.isEmpty()) openPlaylistHttp(p);
                    }
                });
                return;
            }
        }
        openPlaylistHttp(p);
    }

    private void applySongs(Song.Playlist p, List<Song> f) {
        try {
            curPlaylist = p;
            qqSongs.clear();
            qqSongs.addAll(f);
            qqInSongs = true;
            rows.clear();
            rows.add(new Hdr("‹ 返回我的歌单", "back"));
            rows.add(new Hdr(p.name + " · " + f.size() + " 首（长按歌曲可移出歌单）", "noop"));
            rows.add(new Hdr(SkinStore.autoRemove(this)
                    ? "🧹 自动移出：开 · 听到 " + SkinStore.autoRemovePercent(this) + "% 触发（点这里关闭）"
                    : "🧹 自动移出：关（点这里开启）", "autotoggle"));
            int rm = RemovedStore.all(this).size();
            if (rm > 0) rows.add(new Hdr("🧹 已移出 " + rm + " 首 · 点这里撤回", "removed"));
            rows.addAll(f);
            adapter.notifyDataSetChanged();
            list.setSelection(0);
            panelScroll.setVisibility(View.GONE);
            list.setVisibility(View.VISIBLE);
        } catch (Throwable t) {
            logError("渲染歌曲", t);
        }
    }

    private void openPlaylistHttp(final Song.Playlist p) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                List<Song> got = null;
                String err = null;
                try {
                    got = QQApi.songs(p.id);
                } catch (Throwable t) {
                    err = t.getMessage();
                }
                final List<Song> f = got;
                final String e = err;
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        if (f == null || f.isEmpty()) {
                            hint(e == null ? "这个歌单读不出来" : e);
                            return;
                        }
                        applySongs(p, f);
                    }
                });
            }
        }).start();
    }

    private void searchQQ() {
        final EditText et = new EditText(this);
        et.setHint("歌名 / 歌手，或歌单链接");
        new AlertDialog.Builder(this)
                .setTitle("搜索歌曲 / 打开歌单")
                .setMessage("可以直接贴 QQ 音乐歌单的分享链接，也能贴歌单 ID。")
                .setView(et)
                .setPositiveButton("确定", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int w) {
                        String txt = et.getText().toString().trim();
                        if (txt.length() == 0) return;
                        boolean looksLink = txt.contains("http") || txt.matches("\\d{6,}");
                        String id = QQApi.dissIdFromInput(txt);
                        if (looksLink && id.length() > 0) {
                            Song.Playlist p = new Song.Playlist();
                            p.id = id;
                            p.name = "歌单 " + id;
                            openPlaylist(p);
                            return;
                        }
                        doSearch(txt);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void doSearch(final String kw) {
        if (kw.length() == 0) return;
        hint("搜索中…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                List<Song> got = null;
                String err = null;
                try {
                    got = QQApi.search(kw);
                } catch (Throwable t) {
                    err = t.getMessage();
                }
                final List<Song> f = got;
                final String e = err;
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        if (f == null || f.isEmpty()) {
                            hint(e == null ? "没有搜到结果" : e);
                            return;
                        }
                        qqSongs.clear();
                        qqSongs.addAll(f);
                        qqInSongs = true;
                        rows.clear();
                        rows.add(new Hdr("‹ 返回我的歌单", "back"));
                        rows.add(new Hdr("搜索「" + kw + "」· " + f.size() + " 首", "noop"));
                        rows.addAll(f);
                        adapter.notifyDataSetChanged();
                    }
                });
            }
        }).start();
    }

    private void handleHeader(Hdr h) {
        try {
            handleHeaderInner(h);
        } catch (Throwable t) {
            logError("列表操作", t);
        }
    }

    private void handleHeaderInner(Hdr h) {
        if ("scan".equals(h.action)) {
            ensurePermission();
        } else if ("folder".equals(h.action)) {
            pickFolder();
        } else if ("refresh".equals(h.action)) {
            loadPlaylists();
        } else if ("search".equals(h.action)) {
            searchQQ();
        } else if ("logout".equals(h.action)) {
            QQApi.logout();
            SkinStore.clearQQ(this);
            playlists.clear();
            qqSongs.clear();
            showQQ();
        } else if ("back".equals(h.action)) {
            renderPlaylists();
        } else if ("autotoggle".equals(h.action)) {
            SkinStore.setAutoRemove(this, !SkinStore.autoRemove(this));
            if (curPlaylist != null) applySongs(curPlaylist, new ArrayList<>(qqSongs));
            hint(SkinStore.autoRemove(this) ? "已开启自动移出" : "已关闭自动移出");
        } else if ("removed".equals(h.action)) {
            showRemoved();
        }
    }

    private void initProbe() {
        try {
            probe = (WebView) findViewById(R.id.probe);
            WebSettings st = probe.getSettings();
            st.setJavaScriptEnabled(true);
            st.setDomStorageEnabled(true);
            st.setUserAgentString(QQApi.UA);
            CookieManager.getInstance().setAcceptThirdPartyCookies(probe, true);
            probe.setWebViewClient(new WebViewClient() {
                @Override
                public void onPageFinished(WebView v, String url) {
                    if (webCb == null) return;
                    if (webExpect != null && !baseOf(url).equals(webExpect)
                            && !baseOf(url).startsWith(webExpect)) {
                        QQApi.log("忽略过期网页回调 " + baseOf(url));
                        return;
                    }
                    v.evaluateJavascript("(document.body && document.body.innerText) || ''", new ValueCallback<String>() {
                        @Override
                        public void onReceiveValue(String value) {
                            WebCb cb = webCb;
                            webCb = null;
                            if (cb == null) return;
                            cb.onJson(decodeJs(value));
                        }
                    });
                }
            });
        } catch (Throwable t) {
            logError("初始化网页通道", t);
        }
    }

    /** evaluateJavascript 返回的是带转义的 JSON 字符串，这里还原 */
    private String decodeJs(String v) {
        if (v == null) return "";
        try {
            JSONArray a = new JSONArray("[" + v + "]");
            return a.optString(0, "");
        } catch (Throwable t) {
            return v;
        }
    }

    private int webToken = 0;
    private String webExpect = null;

    private static String baseOf(String u) {
        if (u == null) return "";
        int i = u.indexOf('?');
        return i > 0 ? u.substring(0, i) : u;
    }

    /** 用内置网页通道（自带真实登录 Cookie）请求一个接口，返回响应正文 */
    private void webGet(String tag, String url, WebCb cb) {
        webGet(tag, url, 15000, cb);
    }

    private void webGet(String tag, final String url, final int timeoutMs, final WebCb cb) {
        if (probe == null || url == null) {
            if (cb != null) cb.onJson("");
            return;
        }
        final int token = ++webToken;
        webExpect = baseOf(url);
        QQApi.log("网页通道请求 " + tag);
        webCb = new WebCb() {
            @Override
            public void onJson(String json) {
                if (token != webToken) return;
                String head = json == null ? "" : (json.length() > 240 ? json.substring(0, 240) : json);
                QQApi.log("网页通道返回 " + tag + " len=" + (json == null ? 0 : json.length()) + " " + head);
                if (cb != null) cb.onJson(json);
            }
        };
        probe.loadUrl(url);
        ui.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (token != webToken || webCb == null) return;
                webCb = null;
                QQApi.log("网页通道超时 " + tag);
                if (cb != null) cb.onJson("");
            }
        }, timeoutMs);
    }

    private void playSongAt(int pos) {
        final List<Song> queue = tab == TAB_QQ ? qqSongs : localSongs;
        int idx = 0;
        for (int i = 0; i <= pos && i < rows.size(); i++) {
            if (rows.get(i) instanceof Song) {
                if (i == pos) break;
                idx++;
            }
        }
        resolveAndPlay(queue, idx);
    }

    /** QQ 曲目先解析播放地址：先用直连接口，失败再用内置网页通道兜底 */
    private static final String[] FILE_NAMES = new String[]{
            "C400%1$s.m4a", "M500%1$s.mp3", "F000%1$s.flac", null
    };

    private void resolveAndPlay(final List<Song> queue, final int idx) {
        if (queue.isEmpty()) return;
        final Song s = queue.get(Math.max(0, Math.min(idx, queue.size() - 1)));
        if (s.source != Song.SRC_QQ || Player.cachedUrl(s.songmid) != null || probe == null) {
            Player.get(this).playQueue(queue, idx);
            updMini();
            return;
        }
        hint("正在解析播放地址…");
        tryResolve(s, queue, idx, 0);
    }

    /** 逐个音质试：拿到地址后先探测能不能真的下下来 */
    private void tryResolve(final Song s, final List<Song> queue, final int idx, final int step) {
        if (step >= FILE_NAMES.length) {
            QQApi.log("所有音质都没拿到可用地址");
            resolveHttp(s, queue, idx);
            return;
        }
        String fn = FILE_NAMES[step] == null ? null : String.format(FILE_NAMES[step], s.songmid);
        String url = QQApi.vkeyGetUrl(s.songmid, fn);
        webGet("播放地址" + (fn == null ? "自动" : fn.substring(0, 4)), url, 30000, new WebCb() {
            @Override
            public void onJson(String json) {
                String u = null;
                try {
                    if (json != null && json.length() > 0) u = QQApi.parseVkey(new JSONObject(json));
                } catch (Throwable t) {
                    QQApi.log("网页通道地址解析失败 " + t);
                }
                if (u == null) {
                    tryResolve(s, queue, idx, step + 1);
                    return;
                }
                final String audio = u;
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        boolean ok = QQApi.urlAlive(audio);
                        String local = null;
                        if (!ok) local = QQApi.downloadAudio(MainActivity.this, audio, s.songmid);
                        final boolean good = ok;
                        final String file = local;
                        ui.post(new Runnable() {
                            @Override
                            public void run() {
                                if (good) startPlay(s, queue, idx, audio);
                                else if (file != null) startPlay(s, queue, idx, file);
                                else tryResolve(s, queue, idx, step + 1);
                            }
                        });
                    }
                }).start();
            }
        });
    }

    private void resolveHttp(final Song s, final List<Song> queue, final int idx) {
        QQApi.log("改走直连解析");
        new Thread(new Runnable() {
            @Override
            public void run() {
                String url = null;
                String err = null;
                try {
                    url = QQApi.songUrl(s.songmid);
                } catch (Throwable t) {
                    err = t.getMessage();
                }
                final String u = url;
                final String e = err;
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        if (u != null) {
                            startPlay(s, queue, idx, u);
                        } else {
                            QQApi.log("直连解析失败：" + e);
                            hint(e == null ? "这首歌没有可用播放地址" : e);
                        }
                    }
                });
            }
        }).start();
    }

    private void startPlay(Song s, List<Song> queue, int idx, String url) {
        Player.putUrl(s.songmid, url);
        Player.get(this).playQueue(queue, idx);
        updMini();
    }


    // ---------------- 移出歌单（听完清理） ----------------

    private void songMenu(final Song s) {
        if (curPlaylist == null) {
            hint("先打开一个歌单，再长按歌曲");
            return;
        }
        if (isLikePlaylist(curPlaylist)) {
            hint("「我喜欢」不参与移出，避免误删收藏");
            return;
        }
        String[] items = new String[]{"从这个歌单移出", "播放这首", "取消"};
        new AlertDialog.Builder(this)
                .setTitle(s.title + (s.artist.length() > 0 ? " - " + s.artist : ""))
                .setItems(items, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int w) {
                        if (w == 0) doRemove(curPlaylist, s);
                        else if (w == 1) {
                            int idx = qqSongs.indexOf(s);
                            resolveAndPlay(qqSongs, idx < 0 ? 0 : idx);
                        }
                    }
                })
                .show();
    }

    private boolean isLikePlaylist(Song.Playlist p) {
        return p != null && (p.dirId == 201 || "我喜欢".equals(p.name));
    }

    private void doRemove(final Song.Playlist pl, final Song s) {
        if (pl == null || isLikePlaylist(pl)) {
            hint("这个歌单不支持移出");
            return;
        }
        if (!QQApi.loggedIn()) {
            hint("请先登录 QQ 音乐");
            return;
        }
        if (s.songId <= 0) {
            hint("这首歌缺少歌曲 id，读一次歌单再试");
            return;
        }
        String url = null;
        try {
            url = QQApi.delSongUrl(pl, s);
        } catch (Throwable t) {
            QQApi.log("构造成移出地址失败 " + t);
        }
        if (url == null) {
            hint("移出失败：地址构造异常");
            return;
        }
        hint("正在移出《" + s.title + "》…");
        final String finalUrl = url;
        webGet("移出歌单", finalUrl, 30000, new WebCb() {
            @Override
            public void onJson(String json) {
                if (!QQApi.parseWrite(json, "移出歌单")) {
                    hint("移出失败，腾讯那边没同意，可到诊断信息看返回");
                    return;
                }
                RemovedStore.add(MainActivity.this, pl, s);
                qqSongs.remove(s);
                applySongs(pl, new ArrayList<>(qqSongs));
                hint("已移出《" + s.title + "》，可在「已移出」里撤回");
            }
        });
    }

    private void showRemoved() {
        list.setVisibility(View.GONE);
        panelScroll.setVisibility(View.VISIBLE);
        panel.removeAllViews();

        final List<RemovedStore.Rec> all = RemovedStore.all(this);
        panel.addView(sectionTitle("已移出记录（" + all.size() + " 首）"));
        panel.addView(note("点一首可以撤回，重新加回原来的歌单。记录只存在本机。"));
        if (all.isEmpty()) {
            panel.addView(note("还没有记录。"));
        }
        for (final RemovedStore.Rec r : all) {
            panel.addView(button("撤回  " + r.label(), SkinStore.accent(this), new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    restoreOne(r);
                }
            }));
        }
        if (!all.isEmpty()) {
            panel.addView(button("清空记录", 0xFFB79BD6, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    RemovedStore.clear(MainActivity.this);
                    showRemoved();
                }
            }));
        }
        panel.addView(button("‹ 返回歌单", 0xFFD9A26B, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (curPlaylist != null) applySongs(curPlaylist, new ArrayList<>(qqSongs));
                else renderPlaylists();
            }
        }));
    }

    private void restoreOne(final RemovedStore.Rec r) {
        hint("正在撤回《" + r.title + "》…");
        restoreTry(r, 0);
    }

    /** 加回歌单的参数写法腾讯改过几次，这里三种依次试 */
    private void restoreTry(final RemovedStore.Rec r, final int variant) {
        if (variant > 2) {
            hint("撤回失败：三种参数写法都被拒绝，接口可能改了，先把诊断信息发我");
            return;
        }
        String url = null;
        try {
            url = QQApi.addSongUrl(r.playlist(), r.song(), variant);
        } catch (Throwable t) {
            QQApi.log("构造成加回地址失败 " + t);
            hint("撤回失败：" + t.getMessage());
            return;
        }
        if (url == null) {
            hint("撤回失败：地址构造异常");
            return;
        }
        webGet("加回歌单#" + variant, url, 30000, new WebCb() {
            @Override
            public void onJson(String json) {
                if (QQApi.parseWrite(json, "加回歌单#" + variant)) {
                    RemovedStore.remove(MainActivity.this, r);
                    hint("已加回「" + r.playlistName + "」");
                    showRemoved();
                } else {
                    restoreTry(r, variant + 1);
                }
            }
        });
    }

    /** 播到设定比例就移出当前歌单 */
    private void tryAutoRemove() {
        try {
            if (!SkinStore.autoRemove(this)) return;
            if (curPlaylist == null || isLikePlaylist(curPlaylist)) return;
            if (!QQApi.loggedIn()) return;
            Player p = Player.get(this);
            Song s = p.current;
            if (s == null || s.source != Song.SRC_QQ || s.songmid.length() == 0) return;
            if (autoDone.contains(s.songmid)) return;
            int dur = p.duration();
            if (dur <= 0) return;
            final int pct = (int) (p.position() * 100L / dur);
            if (pct < SkinStore.autoRemovePercent(this)) return;
            autoDone.add(s.songmid);
            final Song target = s;
            final Song.Playlist list = curPlaylist;
            if (SkinStore.autoRemoveAsk(this)) {
                new AlertDialog.Builder(this)
                        .setTitle("移出这个歌单？")
                        .setMessage("《" + target.title + "》已经听了 " + pct + "% 。\n\n从「" + list.name + "」里移出吗？")
                        .setPositiveButton("移出", new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface d, int w) {
                                doRemove(list, target);
                            }
                        })
                        .setNeutralButton("以后不再问", new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface d, int w) {
                                SkinStore.setAutoRemoveAsk(MainActivity.this, false);
                                doRemove(list, target);
                            }
                        })
                        .setNegativeButton("留着", null)
                        .show();
            } else {
                doRemove(list, target);
            }
        } catch (Throwable t) {
            QQApi.log("自动移出出错 " + t);
        }
    }

    private final Runnable autoTick = new Runnable() {
        @Override
        public void run() {
            tryAutoRemove();
            tick.postDelayed(this, 3000);
        }
    };

    // ---------------- 皮肤页 ----------------

    private void showSkin() {
        qqInSongs = false;
        list.setVisibility(View.GONE);
        panelScroll.setVisibility(View.VISIBLE);
        panel.removeAllViews();

        panel.addView(sectionTitle("配色"));
        LinearLayout colors = new LinearLayout(this);
        colors.setOrientation(LinearLayout.HORIZONTAL);
        colors.setPadding(0, dp(6), 0, dp(10));
        for (int i = 0; i < SkinStore.ACCENTS.length; i++) {
            final int color = SkinStore.ACCENTS[i];
            View v = new View(this);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(color);
            int cur = SkinStore.accent(this);
            if (cur == color) {
                g.setStroke(dp(3), 0xFF4A3A2A);
            }
            v.setBackground(g);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(44), dp(44));
            lp.rightMargin = dp(10);
            v.setLayoutParams(lp);
            v.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    SkinStore.setAccent(MainActivity.this, color);
                    applySkin();
                    showSkin();
                    hint("已换肤");
                }
            });
            colors.addView(v);
        }
        panel.addView(colors);

        panel.addView(sectionTitle("背景"));
        panel.addView(button("选择一张图片当背景", SkinStore.accent(this), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.setType("image/*");
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivityForResult(i, REQ_BG);
            }
        }));
        panel.addView(button("恢复默认米黄云朵背景", 0xFFD9A26B, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SkinStore.setBgUri(MainActivity.this, "");
                applySkin();
                hint("已恢复默认背景");
            }
        }));

        panel.addView(sectionTitle("云朵"));
        final TextView sw = new TextView(this);
        sw.setText(SkinStore.clouds(this) ? "云朵：开启（点一下关闭）" : "云朵：关闭（点一下开启）");
        sw.setTextColor(0xFF6B5740);
        sw.setTextSize(14);
        sw.setPadding(dp(14), dp(14), dp(14), dp(14));
        sw.setBackgroundResource(R.drawable.bg_card);
        sw.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SkinStore.setClouds(MainActivity.this, !SkinStore.clouds(MainActivity.this));
                applySkin();
                showSkin();
            }
        });
        panel.addView(sw);

        panel.addView(sectionTitle("听歌清理"));
        TextView autoSw = new TextView(this);
        autoSw.setText(SkinStore.autoRemove(this)
                ? "听完自动移出当前歌单：开启（点一下关闭）"
                : "听完自动移出当前歌单：关闭（点一下开启）");
        autoSw.setTextColor(0xFF6B5740);
        autoSw.setTextSize(14);
        autoSw.setPadding(dp(14), dp(14), dp(14), dp(14));
        autoSw.setBackgroundResource(R.drawable.bg_card);
        autoSw.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SkinStore.setAutoRemove(MainActivity.this, !SkinStore.autoRemove(MainActivity.this));
                showSkin();
            }
        });
        panel.addView(autoSw);

        final int pctNow = SkinStore.autoRemovePercent(this);
        panel.addView(button("触发条件：听到 " + pctNow + "%（点一下切换）", 0xFF8FB98A, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int now = SkinStore.autoRemovePercent(MainActivity.this);
                int next = now == 70 ? 90 : (now == 90 ? 100 : 70);
                SkinStore.setAutoRemovePercent(MainActivity.this, next);
                showSkin();
            }
        }));

        panel.addView(button(SkinStore.autoRemoveAsk(this) ? "移出前确认：开启（点一下关闭）" : "移出前确认：关闭（点一下开启）",
                0xFF7FA8D9, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        SkinStore.setAutoRemoveAsk(MainActivity.this, !SkinStore.autoRemoveAsk(MainActivity.this));
                        showSkin();
                    }
                }));

        final int rmCount = RemovedStore.all(this).size();
        panel.addView(button("已移出记录（" + rmCount + " 首）· 可撤回", 0xFFB79BD6, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showRemoved();
            }
        }));
        panel.addView(note("只对当前打开的歌单生效，「我喜欢」永远不动。\n手动移出：在歌单里长按任意一首歌。"));

        panel.addView(sectionTitle("关于"));
        panel.addView(button("诊断信息（排查问题用）", 0xFFB79BD6, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showDiag();
            }
        }));
        panel.addView(note("Eva Music " + BuildInfo.VERSION + "\n本地曲库播放 + QQ 音乐歌单直连。\n所有数据只存本机，没有自建服务器。\nQQ 音乐部分走的是官方网页登录后的接口，仅限个人自用，请低频使用以免触发风控。"));
    }

    // ---------------- 通用控件 ----------------

    private TextView sectionTitle(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(13);
        t.setTextColor(0xFFA78F72);
        t.setPadding(dp(4), dp(16), dp(4), dp(6));
        return t;
    }

    private View card(String title, String desc) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.bg_card);
        box.setPadding(dp(16), dp(16), dp(16), dp(16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(14);
        box.setLayoutParams(lp);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(17);
        t.setTextColor(0xFF4A3A2A);
        t.setTypeface(null, 1);
        box.addView(t);

        TextView d = new TextView(this);
        d.setText(desc);
        d.setTextSize(12);
        d.setTextColor(0xFF8A7052);
        d.setLineSpacing(dp(3), 1f);
        d.setPadding(0, dp(6), 0, 0);
        box.addView(d);
        return box;
    }

    private View note(String s) {
        TextView d = new TextView(this);
        d.setText(s);
        d.setTextSize(12);
        d.setTextColor(0xFF8A7052);
        d.setLineSpacing(dp(4), 1f);
        d.setPadding(dp(4), dp(12), dp(4), dp(4));
        return d;
    }

    private View button(String text, int color, View.OnClickListener l) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setTextSize(15);
        b.setTextColor(Color.WHITE);
        b.setGravity(Gravity.CENTER);
        b.setBackground(pill(color));
        b.setPadding(dp(10), dp(14), dp(10), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        b.setLayoutParams(lp);
        b.setOnClickListener(l);
        return b;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    // ---------------- 列表适配 ----------------

    private class RowAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return rows.size();
        }

        @Override
        public Object getItem(int i) {
            return rows.get(i);
        }

        @Override
        public long getItemId(int i) {
            return i;
        }

        @Override
        public int getViewTypeCount() {
            return 2;
        }

        @Override
        public int getItemViewType(int i) {
            return rows.get(i) instanceof Hdr ? 1 : 0;
        }

        @Override
        public boolean isEnabled(int i) {
            return !(rows.get(i) instanceof Hdr && "noop".equals(((Hdr) rows.get(i)).action));
        }

        @Override
        public View getView(int i, View convert, ViewGroup parent) {
            try {
                return buildRow(i, parent);
            } catch (Throwable t) {
                TextView tv = new TextView(MainActivity.this);
                tv.setText("这一行显示不出来");
                tv.setPadding(dp(12), dp(12), dp(12), dp(12));
                return tv;
            }
        }

        private View buildRow(int i, ViewGroup parent) {
            Object o = rows.get(i);
            if (o instanceof Hdr) {
                TextView t = new TextView(MainActivity.this);
                t.setText(((Hdr) o).text);
                t.setTextSize("noop".equals(((Hdr) o).action) ? 13 : 12);
                t.setTextColor(0xFF9A8368);
                t.setPadding(dp(6), dp(14), dp(6), dp(8));
                t.setLineSpacing(dp(2), 1f);
                return t;
            }
            View v = getLayoutInflater().inflate(R.layout.item_row, parent, false);
            TextView title = (TextView) v.findViewById(R.id.itemTitle);
            TextView sub = (TextView) v.findViewById(R.id.itemSub);
            ImageView arrow = (ImageView) v.findViewById(R.id.itemArrow);
            if (o instanceof Song.Playlist) {
                Song.Playlist p = (Song.Playlist) o;
                title.setText(p.name);
                sub.setText(p.count > 0 ? p.count + " 首" : "歌单");
                arrow.setVisibility(View.VISIBLE);
            } else {
                Song s = (Song) o;
                title.setText(s.title);
                String a = s.artist == null || s.artist.length() == 0 ? "未知歌手" : s.artist;
                if (s.source == Song.SRC_LOCAL) {
                    sub.setText(a + " · 本地");
                    arrow.setVisibility(View.GONE);
                } else {
                    sub.setText(a + (s.album != null && s.album.length() > 0 ? " · " + s.album : ""));
                    arrow.setVisibility(View.GONE);
                }
                boolean playing = Player.get(MainActivity.this).current == s
                        || (s.songmid.length() > 0 && Player.get(MainActivity.this).current != null
                        && s.songmid.equals(Player.get(MainActivity.this).current.songmid));
                title.setTextColor(playing ? SkinStore.accent(MainActivity.this) : 0xFF4A3A2A);
            }
            v.setPadding(dp(14), dp(12), dp(14), dp(12));
            v.setBackgroundResource(R.drawable.bg_card);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(8);
            v.setLayoutParams(lp);
            return v;
        }
    }

    // ---------------- 播放器回调 ----------------

    private void updMini() {
        Player p = Player.get(this);
        Song s = p.current;
        if (s == null) {
            miniPlayer.setVisibility(View.GONE);
            return;
        }
        miniPlayer.setVisibility(View.VISIBLE);
        miniTitle.setText(s.title);
        miniArtist.setText(s.artist == null || s.artist.length() == 0 ? "未知歌手" : s.artist);
        miniPlay.setImageResource(p.isPlaying() ? R.drawable.ic_pause : R.drawable.ic_play);
    }

    @Override
    public void onSong(Song s) {
        updMini();
        adapter.notifyDataSetChanged();
    }

    @Override
    public void onState(boolean playing) {
        miniPlay.setImageResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);
    }

    @Override
    public void onError(String msg) {
        miniPlay.setImageResource(R.drawable.ic_play);
        hint(msg);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Player.get(this).setListener(this);
        updMini();
        tick.removeCallbacks(autoTick);
        tick.postDelayed(autoTick, 3000);
    }

    @Override
    protected void onPause() {
        super.onPause();
        tick.removeCallbacks(autoTick);
        Player.get(this).setListener(null);
    }

    // ---------------- 结果回调 ----------------

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_TREE && res == RESULT_OK && data != null && data.getData() != null) {
            Uri tree = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Throwable ignore) {
            }
            SkinStore.setLocalDir(this, tree.toString());
            hint("正在扫描文件夹…");
            scanTree(tree, true);
        } else if (req == REQ_BG && res == RESULT_OK && data != null && data.getData() != null) {
            Uri u = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Throwable ignore) {
            }
            SkinStore.setBgUri(this, u.toString());
            applySkin();
            hint("背景已更换");
        } else if (req == 2001) {
            QQApi.init(this);
            playlists.clear();
            if (res == RESULT_OK) {
                showQQ();
            } else {
                showQQ();
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] grant) {
        super.onRequestPermissionsResult(req, perms, grant);
        if (req == REQ_PERM) {
            if (grant.length > 0 && grant[0] == PackageManager.PERMISSION_GRANTED) {
                scanMediaStore(true);
            } else {
                hint("没有权限就扫不到手机里的歌，可以改用「添加文件夹」");
            }
        }
    }
}
