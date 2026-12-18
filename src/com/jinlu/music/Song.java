package com.jinlu.music;

import java.util.ArrayList;
import java.util.List;

/** 一首歌：本地文件或 QQ 音乐曲目 */
public class Song {
    public static final int SRC_LOCAL = 0;
    public static final int SRC_QQ = 1;

    public String title = "";
    public String artist = "";
    public String album = "";
    public int source = SRC_LOCAL;
    /** 本地为 content:// 或 file:// */
    public String uri = "";
    /** QQ 音乐用 */
    public String songmid = "";
    /** QQ 音乐数字 id 与曲库类型，移出歌单要用 */
    public long songId = 0;
    public int songType = 0;
    public String coverUrl = "";
    public long durationMs = 0;

    public Song() {
    }

    public static Song local(String title, String artist, String album, String uri, long dur) {
        Song s = new Song();
        s.title = title;
        s.artist = artist;
        s.album = album;
        s.uri = uri;
        s.durationMs = dur;
        s.source = SRC_LOCAL;
        return s;
    }

    public static Song qq(String title, String artist, String album, String mid, String cover, long dur) {
        Song s = new Song();
        s.title = title;
        s.artist = artist;
        s.album = album;
        s.songmid = mid;
        s.coverUrl = cover;
        s.durationMs = dur;
        s.source = SRC_QQ;
        return s;
    }

    /** QQ 音乐歌单 */
    public static class Playlist {
        public String id = "";
        /** 歌单 dirId，「我喜欢」是 201 */
        public long dirId = 0;
        public String name = "";
        public String cover = "";
        public int count = 0;
        public List<Song> songs = new ArrayList<>();
    }
}
