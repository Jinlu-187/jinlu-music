package com.jinlu.music;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.List;

/** 全局播放器（无第三方依赖） */
public class Player {

    public interface Listener {
        void onSong(Song s);

        void onState(boolean playing);

        void onError(String msg);
    }

    private static Player inst;

    private final Context ctx;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private MediaPlayer mp;
    public final List<Song> queue = new ArrayList<>();
    public int index = -1;
    public Song current;
    private Listener listener;
    private boolean preparing = false;
    private Integer pendingSeek;

    private static final java.util.HashMap<String, String> URL_CACHE = new java.util.HashMap<>();

    public static void putUrl(String mid, String url) {
        if (mid != null && url != null && url.length() > 0) URL_CACHE.put(mid, url);
    }

    public static String cachedUrl(String mid) {
        return mid == null ? null : URL_CACHE.get(mid);
    }

    private Player(Context c) {
        ctx = c;
    }

    public static Player get(Context c) {
        if (inst == null) inst = new Player(c.getApplicationContext());
        return inst;
    }

    public void setListener(Listener l) {
        listener = l;
    }

    public boolean isPlaying() {
        try {
            return mp != null && mp.isPlaying();
        } catch (Throwable t) {
            return false;
        }
    }

    public int position() {
        try {
            return mp != null ? mp.getCurrentPosition() : 0;
        } catch (Throwable t) {
            return 0;
        }
    }

    public int duration() {
        if (current != null && current.durationMs > 0) return (int) current.durationMs;
        try {
            return mp != null ? mp.getDuration() : 0;
        } catch (Throwable t) {
            return 0;
        }
    }

    public void playQueue(List<Song> list, int pos) {
        queue.clear();
        if (list != null) queue.addAll(list);
        playAt(pos);
    }

    public void playAt(int pos) {
        if (queue.isEmpty()) return;
        if (pos < 0) pos = queue.size() - 1;
        if (pos >= queue.size()) pos = 0;
        index = pos;
        final Song s = queue.get(pos);
        current = s;
        if (listener != null) listener.onSong(s);
        preparing = true;
        release();

        if (s.source == Song.SRC_LOCAL) {
            prepareLocal(s);
        } else {
            final String cached = URL_CACHE.get(s.songmid);
            if (cached != null && cached.length() > 0) {
                prepareUrl(cached);
                return;
            }
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        final String url = QQApi.songUrl(s.songmid);
                        putUrl(s.songmid, url);
                        ui.post(new Runnable() {
                            @Override
                            public void run() {
                                prepareUrl(url);
                            }
                        });
                    } catch (Throwable t) {
                        fail(t.getMessage() == null ? "这首歌暂时拿不到播放地址" : t.getMessage());
                    }
                }
            }).start();
        }
    }

    private void prepareLocal(Song s) {
        try {
            mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            mp.setDataSource(ctx, Uri.parse(s.uri));
            attach();
            mp.prepareAsync();
        } catch (Throwable t) {
            fail("本地文件打不开：" + t.getMessage());
        }
    }

    private void prepareUrl(String url) {
        try {
            mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            mp.setDataSource(url);
            attach();
            mp.prepareAsync();
        } catch (Throwable t) {
            fail("播放失败：" + t.getMessage());
        }
    }

    private void attach() {
        mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
            @Override
            public void onPrepared(MediaPlayer m) {
                preparing = false;
                m.start();
                if (pendingSeek != null) {
                    m.seekTo(pendingSeek);
                    pendingSeek = null;
                }
                if (listener != null) listener.onState(true);
            }
        });
        mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
            @Override
            public void onCompletion(MediaPlayer m) {
                next();
            }
        });
        mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
            @Override
            public boolean onError(MediaPlayer m, int what, int extra) {
                QQApi.log("MediaPlayer 出错 what=" + what + " extra=" + extra);
                fail("播放出错（what=" + what + "，extra=" + extra + "）");
                return true;
            }
        });
    }

    private void fail(final String msg) {
        preparing = false;
        ui.post(new Runnable() {
            @Override
            public void run() {
                if (listener != null) listener.onError(msg);
            }
        });
    }

    public void toggle() {
        if (mp == null) {
            if (!queue.isEmpty()) playAt(index < 0 ? 0 : index);
            return;
        }
        try {
            if (mp.isPlaying()) {
                mp.pause();
                if (listener != null) listener.onState(false);
            } else {
                mp.start();
                if (listener != null) listener.onState(true);
            }
        } catch (Throwable ignore) {
        }
    }

    public void next() {
        if (queue.isEmpty()) return;
        playAt(index + 1);
    }

    public void prev() {
        if (queue.isEmpty()) return;
        playAt(index - 1);
    }

    public void seekTo(int ms) {
        if (mp == null) {
            pendingSeek = ms;
            return;
        }
        try {
            mp.seekTo(ms);
        } catch (Throwable ignore) {
        }
    }

    public boolean isPreparing() {
        return preparing;
    }

    public void release() {
        try {
            if (mp != null) {
                mp.reset();
                mp.release();
            }
        } catch (Throwable ignore) {
        }
        mp = null;
    }
}
