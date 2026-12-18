package com.jinlu.music;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;

public class PlayerActivity extends Activity implements Player.Listener {

    private ImageView cover, play, next, prev;
    private TextView title, artist, pos, dur;
    private SeekBar seek;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean dragging = false;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            Player p = Player.get(PlayerActivity.this);
            if (!dragging) {
                int d = p.duration();
                int c = p.position();
                if (d > 0) {
                    seek.setMax(d);
                    seek.setProgress(c);
                    dur.setText(fmt(d));
                }
                pos.setText(fmt(c));
            }
            ui.postDelayed(this, 500);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_player);
        cover = (ImageView) findViewById(R.id.pCover);
        play = (ImageView) findViewById(R.id.pPlay);
        next = (ImageView) findViewById(R.id.pNext);
        prev = (ImageView) findViewById(R.id.pPrev);
        title = (TextView) findViewById(R.id.pTitle);
        artist = (TextView) findViewById(R.id.pArtist);
        pos = (TextView) findViewById(R.id.pPos);
        dur = (TextView) findViewById(R.id.pDur);
        seek = (SeekBar) findViewById(R.id.pSeek);

        ((CloudView) findViewById(R.id.pCloud)).setAccent(SkinStore.accent(this));

        findViewById(R.id.pBack).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        play.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Player.get(PlayerActivity.this).toggle();
            }
        });
        next.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Player.get(PlayerActivity.this).next();
            }
        });
        prev.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Player.get(PlayerActivity.this).prev();
            }
        });
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                if (fromUser) pos.setText(fmt(progress));
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
                dragging = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
                dragging = false;
                Player.get(PlayerActivity.this).seekTo(s.getProgress());
            }
        });

        render(Player.get(this).current);
        ui.postDelayed(tick, 300);
    }

    private void render(Song s) {
        if (s == null) {
            title.setText("未在播放");
            artist.setText("");
            return;
        }
        title.setText(s.title);
        artist.setText(s.artist + (s.album != null && s.album.length() > 0 ? " · " + s.album : ""));
        if (s.coverUrl != null && s.coverUrl.length() > 0) {
            cover.setPadding(0, 0, 0, 0);
            ImageLoader.into(s.coverUrl, cover, R.drawable.ic_note);
        } else {
            cover.setPadding(56, 56, 56, 56);
            cover.setImageResource(R.drawable.ic_note);
        }
    }

    static String fmt(int ms) {
        if (ms < 0) ms = 0;
        int s = ms / 1000;
        return String.format("%02d:%02d", s / 60, s % 60);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Player.get(this).setListener(this);
        render(Player.get(this).current);
        upd(Player.get(this).isPlaying());
    }

    @Override
    protected void onPause() {
        super.onPause();
        Player.get(this).setListener(null);
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacks(tick);
        super.onDestroy();
    }

    private void upd(boolean playing) {
        play.setImageResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);
    }

    @Override
    public void onSong(Song s) {
        render(s);
    }

    @Override
    public void onState(boolean playing) {
        upd(playing);
    }

    @Override
    public void onError(String msg) {
        android.widget.Toast.makeText(this, msg, android.widget.Toast.LENGTH_SHORT).show();
        upd(false);
    }
}
