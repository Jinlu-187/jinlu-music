package com.jinlu.music;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * QQ 音乐接口封装：全部直接访问腾讯服务器，不经过任何自建服务器。
 * 登录态来自 WebView 扫码登录后拿到的 Cookie（uin + qm_keyst）。
 */
public class QQApi {

    public static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";

    public static final StringBuilder DIAG = new StringBuilder();
    public static String lastCookieRaw = "";

    static void log(String m) {
        if (DIAG.length() > 9000) DIAG.delete(0, DIAG.length() - 4000);
        DIAG.append(m).append("\n");
    }

    public static String diagText() {
        return DIAG.length() == 0 ? "暂无记录" : DIAG.toString();
    }

    private static String snippet(String s) {
        if (s == null) return "null";
        s = s.replace("\n", " ");
        return s.length() > 260 ? s.substring(0, 260) + "…" : s;
    }

    private static String cookie = "";
    private static String uin = "";
    private static String guid = String.valueOf(1000000000 + new Random().nextInt(899999999));

    public static void init(Context c) {
        cookie = SkinStore.cookie(c);
        uin = SkinStore.uin(c);
    }

    public static boolean loggedIn() {
        return cookie != null && cookie.length() > 10 && uin != null && uin.length() > 0;
    }

    public static String uinValue() {
        return uin;
    }

    public static void save(String ck, String u) {
        cookie = ck;
        uin = u;
    }

    public static void logout() {
        cookie = "";
        uin = "";
    }

    // ---------------- 基础请求 ----------------

    private static String read(InputStream in) throws Exception {
        BufferedReader br = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line);
        br.close();
        return sb.toString();
    }

    private static HttpURLConnection open(String url, boolean post) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setConnectTimeout(12000);
        con.setReadTimeout(18000);
        con.setRequestProperty("User-Agent", UA);
        con.setRequestProperty("Referer", "https://y.qq.com/");
        con.setRequestProperty("Origin", "https://y.qq.com");
        if (cookie != null && cookie.length() > 0) con.setRequestProperty("Cookie", cookie);
        if (post) {
            con.setRequestMethod("POST");
            con.setDoOutput(true);
            con.setRequestProperty("Content-Type", "application/json");
        }
        return con;
    }

    private static JSONObject postJson(String url, JSONObject body) throws Exception {
        HttpURLConnection con = open(url, true);
        byte[] data = body.toString().getBytes("UTF-8");
        con.setFixedLengthStreamingMode(data.length);
        OutputStream os = con.getOutputStream();
        os.write(data);
        os.flush();
        os.close();
        int code = con.getResponseCode();
        InputStream in = code >= 400 ? con.getErrorStream() : con.getInputStream();
        String s = read(in);
        con.disconnect();
        log("POST " + url.replace("https://u.y.qq.com/cgi-bin/musicu.fcg", "musicu") + " http=" + code + " " + snippet(s));
        return new JSONObject(stripJsonp(s));
    }

    private static JSONObject getJson(String url) throws Exception {
        HttpURLConnection con = open(url, false);
        int code = con.getResponseCode();
        InputStream in = code >= 400 ? con.getErrorStream() : con.getInputStream();
        String s = read(in);
        con.disconnect();
        log("POST " + url.replace("https://u.y.qq.com/cgi-bin/musicu.fcg", "musicu") + " http=" + code + " " + snippet(s));
        return new JSONObject(stripJsonp(s));
    }

    private static String stripJsonp(String s) {
        if (s == null) return "";
        String t = s.trim();
        int i = t.indexOf('(');
        int j = t.lastIndexOf(')');
        if (i > 0 && i < 20 && j > i) return t.substring(i + 1, j).trim();
        return t;
    }

    // ---------- sign：zza + 随机串 + md5("CJBPACrRuNy7"+data) ----------

    private static final String SIGN_KEY = "CJBPACrRuNy7";

    public static String md5(String s) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("MD5");
            byte[] b = md.digest(s.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte x : b) sb.append(String.format("%02x", x & 0xff));
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    private static String randStr(int n) {
        String chars = "abcdefghijklmnopqrstuvwxyz0123456789";
        StringBuilder sb = new StringBuilder();
        java.util.Random r = new java.util.Random();
        for (int i = 0; i < n; i++) sb.append(chars.charAt(r.nextInt(chars.length())));
        return sb.toString();
    }

    public static String signFor(String data) {
        return "zza" + randStr(11) + md5(SIGN_KEY + data);
    }

    /** 取 Cookie 里某个值 */
    public static String cookieValue(String key) {
        if (cookie == null) return "";
        for (String part : cookie.split(";")) {
            String t = part.trim();
            int i = t.indexOf('=');
            if (i > 0 && t.substring(0, i).equals(key)) return t.substring(i + 1);
        }
        return "";
    }

    /** 网页端的 g_tk（bkn），写操作要靠它过校验 */
    public static int gtK() {
        String key = cookieValue("skey");
        if (key.length() == 0) key = cookieValue("p_skey");
        if (key.length() == 0) return 5381;
        int hash = 5381;
        for (int i = 0; i < key.length(); i++) hash += (hash << 5) + key.charAt(i);
        return hash & 0x7fffffff;
    }

    /** 带 sign 的 musicu 请求地址（网页端就是这么发的） */
    public static String signedUrl(String data) throws Exception {
        String rnd = String.valueOf((long) (Math.random() * 1e15));
        return "https://u.y.qq.com/cgi-bin/musicu.fcg?-=getplaysongvkey" + rnd
                + "&g_tk=" + gtK() + "&sign=" + signFor(data)
                + "&loginUin=" + (uin.length() == 0 ? "0" : uin)
                + "&hostUin=0&format=json&inCharset=utf8&outCharset=utf-8&notice=0"
                + "&platform=yqq.json&needNewCode=0&data=" + URLEncoder.encode(data, "UTF-8");
    }

    private static JSONObject comm() throws Exception {
        JSONObject c = new JSONObject();
        c.put("ct", 24);
        c.put("cv", 0);
        c.put("format", "json");
        if (uin != null && uin.matches("\\d+")) c.put("uin", Long.parseLong(uin));
        return c;
    }

    // ---------------- 我的歌单 ----------------

    /** 私有歌单请求体 */
    private static JSONObject playlistBody() throws Exception {
        JSONObject body = new JSONObject();
        body.put("comm", comm());
        JSONObject req = new JSONObject();
        req.put("module", "music.musicasset.PlaylistBaseRead");
        req.put("method", "GetPlaylistByUin");
        JSONObject p = new JSONObject();
        p.put("uin", uin);
        req.put("param", p);
        body.put("req_0", req);
        return body;
    }

    public static String playlistsUrl() throws Exception {
        return signedUrl(playlistBody().toString());
    }

    /** 直接从返回 JSON 里解析歌单（给网页通道用） */
    public static List<Song.Playlist> parsePlaylists(String json) {
        List<Song.Playlist> out = new ArrayList<>();
        try {
            if (json == null || json.length() == 0) return out;
            JSONObject o = new JSONObject(stripJsonp(json));
            collectDiss(o, out, 0);
        } catch (Throwable t) {
            log("解析歌单失败 " + t);
        }
        return out;
    }

    public static List<Song.Playlist> playlists() {
        List<Song.Playlist> out = new ArrayList<>();
        log("=== 读取歌单 uin=" + uin + " cookieLen=" + (cookie == null ? 0 : cookie.length()) + " ===");

        // 1) musicu：私有歌单
        try {
            JSONObject body = new JSONObject();
            body.put("comm", comm());
            JSONObject req = new JSONObject();
            req.put("module", "music.musicasset.PlaylistBaseRead");
            req.put("method", "GetPlaylistByUin");
            JSONObject p = new JSONObject();
            p.put("uin", uin);
            req.put("param", p);
            body.put("req_0", req);
            JSONObject r = null;
            try {
                r = getJson(signedUrl(body.toString()));
            } catch (Throwable t) {
                log("策略1 签名请求失败：" + t);
            }
            if (r == null) r = postJson("https://u.y.qq.com/cgi-bin/musicu.fcg", body);
            collectDiss(r, out, 0);
            log("策略1 musicu 得到 " + out.size() + " 个");
        } catch (Throwable t) {
            log("策略1 失败：" + t);
        }

        // 2) 旧版创建的歌单接口
        if (out.isEmpty()) {
            try {
                collectDiss(getJson("https://c.y.qq.com/rsc/fcgi-bin/fcg_user_created_diss?hostuin=" + uin
                        + "&format=json&inCharset=utf8&outCharset=utf-8&notice=0&platform=yqq.json&needNewCode=0"), out, 0);
                log("策略2 旧接口 得到 " + out.size() + " 个");
            } catch (Throwable t) {
                log("策略2 失败：" + t);
            }
        }

        // 3) 我喜欢的歌曲
        try {
            JSONObject fav = getJson("https://c.y.qq.com/fav/fcgi-bin/fcg_get_profile_order_asset.fcg"
                    + "?cid=205360956&userid=" + uin + "&reqtype=3&format=json");
            JSONObject data = fav.optJSONObject("data");
            if (data != null) {
                JSONArray cd = data.optJSONArray("cdlist");
                if (cd != null && cd.length() > 0) {
                    JSONObject one = cd.getJSONObject(0);
                    String id = one.optString("dissid", "");
                    if (id.length() > 0) {
                        add(out, id, "我喜欢的歌曲", one.optString("logo", ""), one.optInt("songnum", 0));
                        log("策略3 我喜欢 id=" + id);
                    }
                }
            }
        } catch (Throwable t) {
            log("策略3 失败：" + t);
        }

        log("=== 最终歌单数 " + out.size() + " ===");
        return out;
    }

    private static void add(List<Song.Playlist> out, String id, String name, String cover, int count) {
        add(out, id, name, cover, count, 0);
    }

    private static void add(List<Song.Playlist> out, String id, String name, String cover, int count, long dirId) {
        for (Song.Playlist p : out) {
            if (p.id.equals(id)) {
                if (p.dirId == 0 && dirId > 0) p.dirId = dirId;
                return;
            }
        }
        Song.Playlist p = new Song.Playlist();
        p.id = id;
        p.dirId = dirId;
        p.name = name == null || name.length() == 0 ? "歌单" : name;
        p.cover = cover == null ? "" : cover;
        p.count = count;
        out.add(p);
    }

    /** 递归收集歌单节点，兼容几种不同返回结构 */
    private static void collectDiss(Object node, List<Song.Playlist> out, int depth) {
        if (node == null || depth > 12) return;
        if (node instanceof JSONObject) {
            JSONObject o = (JSONObject) node;
            String id = null;
            String k = optString(o, "dissid", "tid");
            if (k != null && k.length() > 0 && !k.equals("0")) id = k;
            long dirId = 0;
            Object dv = o.opt("dirId");
            if (dv instanceof Number) dirId = ((Number) dv).longValue();
            else if (dv != null && String.valueOf(dv).matches("\\d+")) dirId = Long.parseLong(String.valueOf(dv));
            if (id != null) {
                String name = optString(o, "dissname", "title", "dirName", "name");
                String cover = optString(o, "logo", "picurl", "coverUrlStr", "picUrl", "pic");
                int cnt = optInt(o, "songnum", "songNum", "song_count");
                if (name != null && name.length() > 0) add(out, id, name, cover, cnt, dirId);
            }
            Iterator<String> it = o.keys();
            while (it.hasNext()) collectDiss(o.opt(it.next()), out, depth + 1);
        } else if (node instanceof JSONArray) {
            JSONArray a = (JSONArray) node;
            for (int i = 0; i < a.length(); i++) collectDiss(a.opt(i), out, depth + 1);
        }
    }

    private static String optString(JSONObject o, String... keys) {
        for (String k : keys) {
            Object v = o.opt(k);
            if (v != null && v != JSONObject.NULL) {
                String s = String.valueOf(v);
                if (s.length() > 0 && !s.equals("null")) return s;
            }
        }
        return null;
    }

    private static int optInt(JSONObject o, String... keys) {
        for (String k : keys) {
            Object v = o.opt(k);
            if (v instanceof Number) return ((Number) v).intValue();
            if (v != null) {
                try {
                    return Integer.parseInt(String.valueOf(v));
                } catch (Throwable ignore) {
                }
            }
        }
        return 0;
    }

    // ---------------- 歌单里的歌 ----------------

    private static JSONObject dissBody(String dissid) throws Exception {
        JSONObject body = new JSONObject();
        body.put("comm", comm());
        JSONObject req = new JSONObject();
        req.put("module", "music.srfDissInfo.DissInfo");
        req.put("method", "CgiGetDiss");
        JSONObject p = new JSONObject();
        if (dissid.matches("\\d+")) p.put("disstid", Long.parseLong(dissid));
        else p.put("disstid", dissid);
        p.put("dirid", 0);
        p.put("tag", 1);
        p.put("song_begin", 0);
        p.put("song_num", 300);
        req.put("param", p);
        body.put("req_0", req);
        return body;
    }

    public static String dissUrl(String dissid) throws Exception {
        return dissUrl(dissid, 0, 200);
    }

    public static String dissUrl(String dissid, int begin, int num) throws Exception {
        JSONObject body = new JSONObject();
        body.put("comm", comm());
        JSONObject req = new JSONObject();
        req.put("module", "music.srfDissInfo.DissInfo");
        req.put("method", "CgiGetDiss");
        JSONObject p = new JSONObject();
        if (dissid.matches("\\d+")) p.put("disstid", Long.parseLong(dissid));
        else p.put("disstid", dissid);
        p.put("dirid", 0);
        p.put("tag", 1);
        p.put("song_begin", begin);
        p.put("song_num", num);
        req.put("param", p);
        body.put("req_0", req);
        return signedUrl(body.toString());
    }

    /** 探测音频地址是否真的能下（404 就是文件不存在，需要换音质） */
    /** 直连播不了时，把音频下到本地缓存再播（带 Referer，绕过部分 CDN 的防盗链） */
    public static String downloadAudio(android.content.Context ctx, String url, String mid) {
        if (url == null || url.length() == 0) return null;
        HttpURLConnection con = null;
        java.io.FileOutputStream fos = null;
        try {
            con = (HttpURLConnection) new URL(url).openConnection();
            con.setConnectTimeout(12000);
            con.setReadTimeout(20000);
            con.setInstanceFollowRedirects(true);
            con.setRequestProperty("User-Agent", UA);
            con.setRequestProperty("Referer", "https://y.qq.com/");
            int code = con.getResponseCode();
            if (code != 200 && code != 206) {
                log("下载音频失败 http=" + code);
                return null;
            }
            java.io.File f = new java.io.File(ctx.getCacheDir(), "qq_" + mid + ".m4a");
            if (f.exists() && !f.delete()) log("旧缓存删不掉");
            fos = new java.io.FileOutputStream(f);
            InputStream in = con.getInputStream();
            byte[] buf = new byte[16384];
            int n;
            long total = 0;
            while ((n = in.read(buf)) > 0) {
                fos.write(buf, 0, n);
                total += n;
                if (total > 300L * 1024 * 1024) break;
            }
            fos.flush();
            log("下载音频完成 " + total + " 字节");
            return total > 200 * 1024 ? f.getAbsolutePath() : null;
        } catch (Throwable t) {
            log("下载音频异常 " + t);
            return null;
        } finally {
            if (fos != null) try { fos.close(); } catch (Throwable ignore) {}
            if (con != null) try { con.disconnect(); } catch (Throwable ignore) {}
        }
    }

    public static boolean urlAlive(String url) {
        if (url == null || url.length() == 0) return false;
        HttpURLConnection con = null;
        try {
            con = (HttpURLConnection) new URL(url).openConnection();
            con.setConnectTimeout(9000);
            con.setReadTimeout(9000);
            con.setInstanceFollowRedirects(true);
            con.setRequestProperty("User-Agent", UA);
            con.setRequestProperty("Range", "bytes=0-2047");
            int code = con.getResponseCode();
            log("音频探测 http=" + code + " " + url.substring(0, Math.min(70, url.length())));
            return code == 200 || code == 206;
        } catch (Throwable t) {
            log("音频探测异常 " + t);
            return false;
        } finally {
            if (con != null) try { con.disconnect(); } catch (Throwable ignore) {}
        }
    }

    /** 从歌单详情 JSON 解析歌曲（给网页通道用） */
    public static List<Song> parseSongs(String json) throws Exception {
        List<Song> out = new ArrayList<>();
        if (json == null || json.length() == 0) return out;
        JSONObject resp = new JSONObject(stripJsonp(json));
        JSONObject r0 = resp.optJSONObject("req_0");
        if (r0 == null) return out;
        JSONObject data = r0.optJSONObject("data");
        if (data == null) return out;
        JSONArray list = data.optJSONArray("songlist");
        if (list == null) return out;
        for (int i = 0; i < list.length(); i++) {
            JSONObject o = list.optJSONObject(i);
            if (o == null) continue;
            String mid = o.optString("mid", "");
            String name = o.optString("name", "");
            if (mid.length() == 0) continue;
            String singer = "";
            JSONArray singers = o.optJSONArray("singer");
            if (singers != null) {
                StringBuilder sb = new StringBuilder();
                for (int j = 0; j < singers.length(); j++) {
                    JSONObject sj = singers.optJSONObject(j);
                    if (sj != null) {
                        if (sb.length() > 0) sb.append(" / ");
                        sb.append(sj.optString("name", ""));
                    }
                }
                singer = sb.toString();
            }
            JSONObject album = o.optJSONObject("album");
            String albumName = album != null ? album.optString("name", "") : "";
            String albumMid = album != null ? album.optString("mid", "") : "";
            String cover = albumMid.length() > 0
                    ? "https://y.gtimg.cn/music/photo_new/T002R300x300M000" + albumMid + ".jpg" : "";
            long dur = o.optLong("interval", 0) * 1000L;
            Song one = Song.qq(name, singer, albumName, mid, cover, dur);
            one.songId = o.optLong("id", 0);
            one.songType = o.optInt("type", 0);
            out.add(one);
        }
        return out;
    }

    public static List<Song> songs(String dissid) throws Exception {
        JSONObject body = dissBody(dissid);
        String json = null;
        try {
            json = getJson(signedUrl(body.toString())).toString();
        } catch (Throwable t) {
            log("歌单详情签名请求失败 " + t);
        }
        if (json == null) json = postJson("https://u.y.qq.com/cgi-bin/musicu.fcg", body).toString();
        return parseSongs(json);
    }

    // ---------------- 歌单写操作 ----------------

    private static JSONObject writeBody(String method, Song.Playlist pl, Song song, int variant) throws Exception {
        JSONObject body = new JSONObject();
        body.put("comm", comm());
        JSONObject req = new JSONObject();
        req.put("module", "music.musicasset.PlaylistDetailWrite");
        req.put("method", method);
        JSONObject p = new JSONObject();
        if (pl.dirId <= 0) throw new Exception("这个歌单缺少 dirId，不能改动");
        if (pl.dirId == 201) throw new Exception("「我喜欢」不参与改动");
        p.put("dirId", pl.dirId);
        p.put("tid", Long.parseLong(pl.id));
        JSONArray arr = new JSONArray();
        JSONObject one = new JSONObject();
        if (variant == 2) {
            one.put("songId", String.valueOf(song.songId));
            one.put("songType", String.valueOf(song.songType));
        } else {
            one.put("songId", song.songId);
            one.put("songType", song.songType);
        }
        if (variant >= 1) {
            if (song.songmid.length() > 0) one.put("mid", song.songmid);
            if (song.title.length() > 0) one.put("name", song.title);
            if (song.album.length() > 0) one.put("album", song.album);
            if (song.durationMs > 0) one.put("interval", (int) (song.durationMs / 1000));
        }
        arr.put(one);
        p.put("v_songInfo", arr);
        req.put("param", p);
        body.put("req_0", req);
        return body;
    }

    /** 把一首歌从歌单移出 */
    public static String delSongUrl(Song.Playlist pl, Song song) throws Exception {
        return signedUrl(writeBody("DelSonglist", pl, song, 1).toString());
    }

    /** 把一首歌加回歌单（撤回用），variant 0/1/2 三种参数写法依次试 */
    public static String addSongUrl(Song.Playlist pl, Song song, int variant) throws Exception {
        return signedUrl(writeBody("AddSonglist", pl, song, variant).toString());
    }

    /** 解析写操作结果：成功 true，失败写进日志 */
    public static boolean parseWrite(String json, String what) {
        try {
            JSONObject o = new JSONObject(stripJsonp(json));
            int code = o.optInt("code", -1);
            JSONObject r0 = o.optJSONObject("req_0");
            int rc = r0 == null ? -1 : r0.optInt("code", -1);
            log(what + " code=" + code + " req_code=" + rc + " " + snippet(json));
            return code == 0 && rc == 0;
        } catch (Throwable t) {
            log(what + " 结果解析失败 " + t + " " + snippet(json));
            return false;
        }
    }

    // ---------------- 播放地址 ----------------

    public static JSONObject vkeyRequest(String mid) throws Exception {
        return vkeyRequest(mid, "C400" + mid + ".m4a");
    }

    /** filename 传 null 表示让服务器自己挑文件 */
    public static JSONObject vkeyRequestAny(String mid) throws Exception {
        JSONObject body = new JSONObject();
        body.put("comm", comm());
        JSONObject req = new JSONObject();
        req.put("module", "vkey.GetVkeyServer");
        req.put("method", "CgiGetVkey");
        JSONObject p = new JSONObject();
        p.put("guid", guid);
        JSONArray mids = new JSONArray();
        mids.put(mid);
        p.put("songmid", mids);
        JSONArray types = new JSONArray();
        types.put(0);
        p.put("songtype", types);
        p.put("uin", uin);
        p.put("loginflag", 1);
        p.put("platform", "20");
        req.put("param", p);
        body.put("req_0", req);
        return body;
    }

    public static JSONObject vkeyRequest(String mid, String filename) throws Exception {
        JSONObject body = new JSONObject();
        body.put("comm", comm());
        JSONObject req = new JSONObject();
        req.put("module", "vkey.GetVkeyServer");
        req.put("method", "CgiGetVkey");
        JSONObject p = new JSONObject();
        p.put("guid", guid);
        JSONArray mids = new JSONArray();
        mids.put(mid);
        p.put("songmid", mids);
        JSONArray types = new JSONArray();
        types.put(0);
        p.put("songtype", types);
        p.put("uin", uin);
        p.put("loginflag", 1);
        p.put("platform", "20");
        JSONArray fns = new JSONArray();
        fns.put(filename);
        p.put("filename", fns);
        p.put("ctx", 0);
        req.put("param", p);
        body.put("req_0", req);
        return body;
    }

    /** 从 vkey 返回里取播放地址，取不到返回 null */
    public static String parseVkey(JSONObject resp) {
        try {
            JSONObject r0 = resp.optJSONObject("req_0");
            if (r0 == null) return null;
            JSONObject data = r0.optJSONObject("data");
            if (data == null) return null;
            JSONArray infos = data.optJSONArray("midurlinfo");
            if (infos == null || infos.length() == 0) return null;
            JSONObject one = infos.optJSONObject(0);
            String purl = one == null ? "" : one.optString("purl", "");
            log("vkey purl=" + (purl.length() > 0 ? purl.substring(0, Math.min(60, purl.length())) : "空"));
            if (purl.length() == 0) return null;
            if (purl.startsWith("http")) return purl;
            // 拼 sip 时斜杠必须补齐，否则会拼成 aqqmusic.tc.qq.comC400xxx.m4a 这种坏域名
            if (purl.startsWith("/")) purl = purl.substring(1);
            String sip = "";
            JSONArray sips = data.optJSONArray("sip");
            if (sips != null) {
                for (int i = 0; i < sips.length(); i++) {
                    String one2 = sips.optString(i, "");
                    if (one2.startsWith("http")) {
                        sip = one2;
                        break;
                    }
                }
            }
            if (sip.length() == 0) sip = "http://aqqmusic.tc.qq.com/";
            if (!sip.endsWith("/")) sip = sip + "/";
            String full = sip + purl;
            log("完整地址 " + full.substring(0, Math.min(90, full.length())));
            return full;
        } catch (Throwable t) {
            log("vkey 解析失败 " + t);
            return null;
        }
    }

    public static String songUrl(String mid) throws Exception {
        if (!loggedIn()) throw new Exception("请先登录 QQ 音乐");
        String data = vkeyRequest(mid).toString();
        String url = null;
        try {
            url = parseVkey(getJson(signedUrl(data)));
            log("签名请求结果：" + (url == null ? "空" : "有地址"));
        } catch (Throwable t) {
            log("签名请求失败：" + t);
        }
        if (url == null) {
            try {
                url = parseVkey(postJson("https://u.y.qq.com/cgi-bin/musicu.fcg", vkeyRequest(mid)));
                log("普通请求结果：" + (url == null ? "空" : "有地址"));
            } catch (Throwable t) {
                log("普通请求失败：" + t);
            }
        }
        if (url == null) {
            String[] fns = {"M500" + mid + ".mp3", "C400" + mid + ".m4a", "F000" + mid + ".flac"};
            for (String fn : fns) {
                try {
                    String d = vkeyRequest(mid, fn).toString();
                    url = parseVkey(getJson(signedUrl(d)));
                    log("换音质 " + fn.substring(0, 4) + " -> " + (url == null ? "空" : "有地址"));
                    if (url != null) break;
                } catch (Throwable t) {
                    log("换音质失败：" + t);
                }
            }
        }
        if (url != null) return url;
        throw new Exception("这首歌拿不到播放地址（可能账号权益或登录态失效，详见诊断信息）");
    }

    /** 网页内请求用的 GET 地址（给 WebView 兜底） */
    public static String vkeyGetUrl(String mid) {
        return vkeyGetUrl(mid, "C400" + mid + ".m4a");
    }

    /** 网页通道的带签名地址；filename 传 null 表示不指定文件 */
    public static String vkeyGetUrl(String mid, String filename) {
        try {
            JSONObject body = filename == null ? vkeyRequestAny(mid) : vkeyRequest(mid, filename);
            return signedUrl(body.toString());
        } catch (Throwable t) {
            return null;
        }
    }

    // ---------------- 搜索 ----------------

    public static List<Song> search(String kw) throws Exception {
        JSONObject body = new JSONObject();
        body.put("comm", comm());
        JSONObject req = new JSONObject();
        req.put("module", "music.search.SearchCgiService");
        req.put("method", "DoSearchForQQMusicDesktop");
        JSONObject p = new JSONObject();
        p.put("num_per_page", 30);
        p.put("page_num", 1);
        p.put("query", kw);
        p.put("search_type", 0);
        req.put("param", p);
        body.put("req_0", req);

        JSONObject resp = null;
        try {
            resp = getJson(signedUrl(body.toString()));
        } catch (Throwable t) {
            log("搜索签名请求失败：" + t);
        }
        if (resp == null) resp = postJson("https://u.y.qq.com/cgi-bin/musicu.fcg", body);
        List<Song> out = new ArrayList<>();
        JSONObject r0 = resp.optJSONObject("req_0");
        parseSearch(r0 == null ? null : r0.optJSONObject("data"), out);
        if (!out.isEmpty()) return out;
        // 兜底：网页版搜索接口
        try {
            JSONObject alt = getJson("https://c.y.qq.com/soso/fcgi-bin/client_search_cp?ct=24&qqmusic_ver=1298&new_json=1"
                    + "&remoteplace=txt.yqq.song&searchid=0&t=0&aggr=1&cr=1&catZhida=1&lossless=0&flag_qc=0"
                    + "&p=1&n=30&w=" + URLEncoder.encode(kw, "UTF-8")
                    + "&g_tk=5381&loginUin=0&hostUin=0&format=json&inCharset=utf8&outCharset=utf-8"
                    + "&notice=0&platform=yqq.json&needNewCode=0");
            JSONObject data = alt.optJSONObject("data");
            JSONObject song = data == null ? null : data.optJSONObject("song");
            JSONArray list = song == null ? null : song.optJSONArray("list");
            if (list != null) {
                for (int i = 0; i < list.length(); i++) {
                    JSONObject o = list.optJSONObject(i);
                    if (o == null) continue;
                    String mid = o.optString("mid", "");
                    if (mid.length() == 0) continue;
                    String name = o.optString("name", o.optString("title", ""));
                    String singer = singerOf(o);
                    JSONObject album = o.optJSONObject("album");
                    String albumMid = album != null ? album.optString("mid", "") : "";
                    String cover = albumMid.length() > 0
                            ? "https://y.gtimg.cn/music/photo_new/T002R300x300M000" + albumMid + ".jpg" : "";
                    out.add(Song.qq(name, singer, album != null ? album.optString("name", "") : "",
                            mid, cover, o.optLong("interval", 0) * 1000L));
                }
            }
        } catch (Throwable ignore) {
        }
        return out;
    }

    private static String singerOf(JSONObject o) {
        JSONArray singers = o.optJSONArray("singer");
        StringBuilder sb = new StringBuilder();
        if (singers != null) {
            for (int j = 0; j < singers.length(); j++) {
                JSONObject sj = singers.optJSONObject(j);
                if (sj != null) {
                    if (sb.length() > 0) sb.append(" / ");
                    sb.append(sj.optString("name", ""));
                }
            }
        }
        return sb.toString();
    }

    /** 从歌单链接里取出 disstid */
    public static String dissIdFromInput(String s) {
        if (s == null) return "";
        String t = s.trim();
        if (t.matches("\\d+")) return t;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?:disstid|dissid|id|playlistId)=([0-9]+)").matcher(t);
        if (m.find()) return m.group(1);
        m = java.util.regex.Pattern.compile("(/taoge/[a-zA-Z0-9]+|detail/)([0-9]{6,})").matcher(t);
        if (m.find()) return m.group(2);
        m = java.util.regex.Pattern.compile("([0-9]{8,})").matcher(t);
        if (m.find()) return m.group(1);
        return "";
    }

    private static void parseSearch(JSONObject data, List<Song> out) {
        if (data == null) return;
        JSONObject bodyObj = data.optJSONObject("body");
        JSONObject song = bodyObj == null ? null : bodyObj.optJSONObject("song");
        JSONArray list = song == null ? null : song.optJSONArray("list");
        if (list == null) return;
        for (int i = 0; i < list.length(); i++) {
            JSONObject o = list.optJSONObject(i);
            if (o == null) continue;
            String mid = o.optString("mid", "");
            if (mid.length() == 0) continue;
            String name = o.optString("title", o.optString("name", ""));
            JSONObject album = o.optJSONObject("album");
            String albumMid = album != null ? album.optString("mid", "") : "";
            String cover = albumMid.length() > 0
                    ? "https://y.gtimg.cn/music/photo_new/T002R300x300M000" + albumMid + ".jpg" : "";
            out.add(Song.qq(name, singerOf(o), album != null ? album.optString("name", "") : "",
                    mid, cover, o.optLong("interval", 0) * 1000L));
        }
    }

    // ---------------- 登录 Cookie 解析 ----------------

    public static String extractUin(String cookieStr) {
        if (cookieStr == null) return "";
        lastCookieRaw = cookieStr;
        String[] parts = cookieStr.split(";");
        String wx = "", u = "", p = "";
        for (String s : parts) {
            String t = s.trim();
            if (t.startsWith("uin=")) u = t.substring(4);
            else if (t.startsWith("wxuin=")) wx = t.substring(6);
            else if (t.startsWith("p_uin=")) p = t.substring(6);
        }
        String pick = u.length() > 0 ? u : (wx.length() > 0 ? wx : p);
        pick = pick.replace("%40", "").trim();
        if (pick.startsWith("o") || pick.startsWith("O")) pick = pick.substring(1);
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < pick.length(); i++) {
            char ch = pick.charAt(i);
            if (ch >= '0' && ch <= '9') digits.append(ch);
        }
        // uin 是去掉前导 0 的纯数字
        int k = 0;
        while (k < digits.length() - 1 && digits.charAt(k) == '0') k++;
        return digits.substring(k);
    }

    public static boolean hasKey(String cookieStr) {
        return cookieStr != null && cookieStr.contains("qm_keyst=");
    }
}
