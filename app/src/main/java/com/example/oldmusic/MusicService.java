package com.example.oldmusic;

import android.app.*;
import android.content.*;
import android.media.*;
import android.os.*;
import java.util.ArrayList;

public class MusicService extends Service implements MediaPlayer.OnCompletionListener, AudioManager.OnAudioFocusChangeListener {
    public class B extends Binder { MusicService svc() { return MusicService.this; } }

    int[] order; int opos; ArrayList<Song> orderFor; // the shuffled play order and where we are in it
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
        else if ("s".equals(a)) toggleShuffle(); else if ("r".equals(a)) { repeat = !repeat; update(); }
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
        if (shuffle) {
            if (order == null || orderFor != Lib.queue || order.length != Lib.queue.size()) buildOrder(i); // new list: shuffle it, picked song first
            else for (int k = 0; k < order.length; k++) if (order[k] == i) { opos = k; break; }
        }
        ((AudioManager) getSystemService(AUDIO_SERVICE)).requestAudioFocus(this, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
        cur = i;
        try { mp.reset(); mp.setDataSource(Lib.queue.get(i).path); mp.prepare(); mp.start(); ready = true; }
        catch (Exception e) { ready = false; }
        update();
    }

    void toggle() { if (!ready) return; if (mp.isPlaying()) mp.pause(); else mp.start(); update(); }

    // Shuffle rearranges the whole list once, like shuffling a deck of cards, so no song repeats until every song has played.
    void buildOrder(int first) {
        int n = Lib.queue.size();
        order = new int[n];
        for (int i = 0; i < n; i++) order[i] = i;
        for (int i = n - 1; i > 0; i--) { int j = (int) (Math.random() * (i + 1)); int t = order[i]; order[i] = order[j]; order[j] = t; }
        for (int i = 0; i < n; i++) if (order[i] == first) { int t = order[0]; order[0] = order[i]; order[i] = t; break; } // current song goes first
        opos = 0; orderFor = Lib.queue;
    }

    void toggleShuffle() {
        shuffle = !shuffle;
        if (shuffle && cur >= 0) buildOrder(cur); else order = null;
        update();
    }

    boolean orderOk(int n) { return order != null && orderFor == Lib.queue && order.length == n; }

    void next() {
        int n = Lib.queue.size(); if (n == 0) return;
        if (!shuffle || n == 1) { play((cur + 1) % n); return; }
        if (cur < 0) { buildOrder(-1); play(order[0]); return; }
        if (!orderOk(n)) buildOrder(cur);
        if (opos + 1 < n) { play(order[opos + 1]); return; }
        buildOrder(-1); // reached the end: reshuffle for a new round, not starting with the song that just played
        if (order[0] == cur) { int t = order[0]; order[0] = order[1]; order[1] = t; }
        play(order[0]);
    }

    void prev() {
        int n = Lib.queue.size(); if (n == 0) return;
        if (ready && mp.getCurrentPosition() > 3000) { mp.seekTo(0); return; }
        if (!shuffle || n == 1) { play((cur - 1 + n) % n); return; }
        if (!orderOk(n)) buildOrder(cur);
        play(order[(opos - 1 + n) % n]); // goes back through the songs in the order they were played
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
        b.setSmallIcon(android.R.drawable.ic_media_play).setOngoing(true).setContent(Panel.build(this, this, true))
         .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT));
        return b.build();
    }
}
