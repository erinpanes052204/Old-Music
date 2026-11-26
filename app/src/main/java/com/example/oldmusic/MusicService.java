package com.example.oldmusic;

import android.app.*;
import android.content.*;
import android.media.*;
import android.os.*;

public class MusicService extends Service implements MediaPlayer.OnCompletionListener, AudioManager.OnAudioFocusChangeListener {
    public class B extends Binder { MusicService svc() { return MusicService.this; } }

    static MusicService inst; // lets the home-screen widget see the player
    MediaPlayer mp;
    int cur = -1;
    boolean ready, shuffle, repeat;
    Runnable onChange;
    NotificationManager nm;

    @Override public IBinder onBind(Intent i) { return new B(); }

    @Override public void onCreate() {
        inst = this;
        mp = new MediaPlayer();
        mp.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK); // keeps playing with the screen off
        mp.setOnCompletionListener(this);
        nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(new NotificationChannel("m", "Playback", NotificationManager.IMPORTANCE_LOW));
    }

    @Override public int onStartCommand(Intent i, int f, int id) {
        String a = i == null ? null : i.getAction();
        if ("t".equals(a)) toggle(); else if ("n".equals(a)) next(); else if ("p".equals(a)) prev();
        else if ("s".equals(a)) { shuffle = !shuffle; update(); } else if ("r".equals(a)) { repeat = !repeat; update(); }
        return START_NOT_STICKY;
    }

    @Override public void onTaskRemoved(Intent i) { if (!playing()) stopSelf(); }
    @Override public void onDestroy() { mp.release(); stopForeground(true); inst = null; Panel.refreshWidgets(this, null); }

    Song song() { return cur >= 0 && cur < Lib.queue.size() ? Lib.queue.get(cur) : null; }
    boolean playing() { return ready && mp.isPlaying(); }
    int pos() { return ready ? mp.getCurrentPosition() : 0; }
    int dur() { return ready ? mp.getDuration() : 0; }
    void seek(int p) { if (ready) mp.seekTo(p); }

    void play(int i) {
        if (i < 0 || i >= Lib.queue.size()) return;
        ((AudioManager) getSystemService(AUDIO_SERVICE)).requestAudioFocus(this, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
        cur = i;
        try { mp.reset(); mp.setDataSource(Lib.queue.get(i).path); mp.prepare(); mp.start(); ready = true; }
        catch (Exception e) { ready = false; }
        update();
    }

    void toggle() { if (!ready) return; if (mp.isPlaying()) mp.pause(); else mp.start(); update(); }

    void next() {
        int n = Lib.queue.size(); if (n == 0) return;
        int r = (cur + 1) % n;
        if (shuffle && n > 1) do r = (int) (Math.random() * n); while (r == cur);
        play(r);
    }

    void prev() {
        int n = Lib.queue.size(); if (n == 0) return;
        if (ready && mp.getCurrentPosition() > 3000) mp.seekTo(0); else play((cur - 1 + n) % n);
    }

    @Override public void onCompletion(MediaPlayer m) { if (repeat) play(cur); else next(); }
    @Override public void onAudioFocusChange(int f) { if (f < 0 && playing()) { mp.pause(); update(); } }

    void update() {
        Song s = song();
        if (s != null) startForeground(1, build(s));
        if (onChange != null) onChange.run();
        Panel.refreshWidgets(this, this);
    }

    PendingIntent act(String a) {
        return PendingIntent.getService(this, a.hashCode(), new Intent(this, MusicService.class).setAction(a), PendingIntent.FLAG_UPDATE_CURRENT);
    }

    Notification build(Song s) {
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, "m") : new Notification.Builder(this);
        // the notification uses the same panel as the home-screen widget
        b.setSmallIcon(android.R.drawable.ic_media_play).setOngoing(true).setContent(Panel.build(this, this))
         .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT));
        return b.build();
    }
}
