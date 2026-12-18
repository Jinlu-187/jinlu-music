package com.jinlu.music;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** 「已移出歌单」记录，用来撤回 */
public class RemovedStore {

    private static final String P = "jinlu_music_removed";
    private static final String K = "list";
    private static final int MAX = 200;

    public static class Rec {
        public String tid = "";
        public long dirId = 201;
        public String playlistName = "";
        public String mid = "";
        public long songId = 0;
        public int songType = 0;
        public String title = "";
        public String artist = "";
        public long time = 0;

        public Song.Playlist playlist() {
            Song.Playlist p = new Song.Playlist();
            p.id = tid;
            p.dirId = dirId;
            p.name = playlistName;
            return p;
        }

        public Song song() {
            Song s = Song.qq(title, artist, "", mid, "", 0);
            s.songId = songId;
            s.songType = songType;
            return s;
        }

        public String label() {
            return title + (artist.length() > 0 ? " - " + artist : "") + "\n来自「" + playlistName + "」";
        }
    }

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(P, Context.MODE_PRIVATE);
    }

    public static List<Rec> all(Context c) {
        List<Rec> out = new ArrayList<>();
        try {
            String raw = sp(c).getString(K, "[]");
            JSONArray a = new JSONArray(raw);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                Rec r = new Rec();
                r.tid = o.optString("tid", "");
                r.dirId = o.optLong("dirId", 201);
                r.playlistName = o.optString("pname", "");
                r.mid = o.optString("mid", "");
                r.songId = o.optLong("songId", 0);
                r.songType = o.optInt("songType", 0);
                r.title = o.optString("title", "");
                r.artist = o.optString("artist", "");
                r.time = o.optLong("time", 0);
                out.add(r);
            }
        } catch (Throwable ignore) {
        }
        return out;
    }

    private static void save(Context c, List<Rec> list) {
        JSONArray a = new JSONArray();
        for (Rec r : list) {
            try {
                JSONObject o = new JSONObject();
                o.put("tid", r.tid);
                o.put("dirId", r.dirId);
                o.put("pname", r.playlistName);
                o.put("mid", r.mid);
                o.put("songId", r.songId);
                o.put("songType", r.songType);
                o.put("title", r.title);
                o.put("artist", r.artist);
                o.put("time", r.time);
                a.put(o);
            } catch (Throwable ignore) {
            }
        }
        sp(c).edit().putString(K, a.toString()).apply();
    }

    public static void add(Context c, Song.Playlist pl, Song s) {
        List<Rec> list = all(c);
        Rec r = new Rec();
        r.tid = pl.id;
        r.dirId = pl.dirId > 0 ? pl.dirId : 201;
        r.playlistName = pl.name;
        r.mid = s.songmid;
        r.songId = s.songId;
        r.songType = s.songType;
        r.title = s.title;
        r.artist = s.artist;
        r.time = System.currentTimeMillis();
        list.add(0, r);
        while (list.size() > MAX) list.remove(list.size() - 1);
        save(c, list);
    }

    public static void remove(Context c, Rec r) {
        List<Rec> list = all(c);
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).mid.equals(r.mid) && list.get(i).tid.equals(r.tid) && list.get(i).time == r.time) {
                list.remove(i);
                break;
            }
        }
        save(c, list);
    }

    public static void clear(Context c) {
        sp(c).edit().remove(K).apply();
    }
}
