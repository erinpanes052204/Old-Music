package com.example.oldmusic;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.os.*;
import android.media.MediaScannerConnection;
import android.provider.MediaStore;
import android.text.*;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.*;
import java.util.*;
import java.io.File;
import java.util.concurrent.atomic.AtomicInteger;

public class MainActivity extends Activity {
    static final int BLACK = 0xFF000000;
    static final int[] ACC = {0xFFFFD60A, 0xFF3DDC97, 0xFFFF6B5B, 0xFF4DB8FF, 0xFFFF8FC7};
    static final String[] FN = {"Condensed", "Clean", "Light", "Serif", "Mono"};
    static final String[] FF = {"sans-serif-condensed", "sans-serif", "sans-serif-light", "serif", "monospace"};
    static int Y, BG, SURF, SURF2, TEXT, MUTE, HL;
    static String FONT;

    boolean dark, drag; int accI, fontI, cs, cw, tw; float d;
    MusicService svc; Handler h = new Handler();
    FrameLayout root; LinearLayout main, mini, header, plBlock, plRow, fBlock; ScrollView player, settings;
    GridView grid; DragList list; EditText search;
    int dragPos = -1, edge, bw, bh; boolean dropping, scanning, reportScan; TextView scanNote, scanBtn; float lastY; TextView fEdit; Eq eq; ImageView banner; Song lastSong;
    TextView empty, fTitle, songsLabel, pTitle, pArtist, pAlbum, pEl, pTot, navSL, navAL, mTitle, mArtist;
    Ico navS, navA, mPlay, bigPlay, pShuf, pRep; ImageView mArt, pArt; SeekBar sb;
    String fAlbum, fPl, q = "", pickKey; BaseAdapter albumsA, songsA;

    ServiceConnection conn = new ServiceConnection() {
        public void onServiceConnected(ComponentName n, IBinder b) { svc = ((MusicService.B) b).svc(); svc.onChange = () -> refresh(); refresh(); }
        public void onServiceDisconnected(ComponentName n) { svc = null; }
    };

    // ---------- helpers ----------
    int dp(int v) { return (int) (v * d + .5f); }
    static String fmt(int ms) { int s = ms / 1000; return (s / 60) + ":" + (s % 60 < 10 ? "0" : "") + (s % 60); }
    LinearLayout col() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    LinearLayout.LayoutParams lp(int w, int hh, float wt) { return new LinearLayout.LayoutParams(w, hh, wt); }
    GradientDrawable rr(int color, int r) { GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(r); return g; }
    Ico ico(int t, int c) { Ico i = new Ico(this, t); i.color = c; press(i); return i; }
    // Buttons squish a little when pressed and bounce back
    void press(View v) {
        v.setOnTouchListener((x, e) -> {
            if (!x.isClickable()) return false;
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) x.animate().scaleX(.92f).scaleY(.92f).setDuration(90).setInterpolator(new DecelerateInterpolator());
            else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) x.animate().scaleX(1f).scaleY(1f).setDuration(240).setInterpolator(new OvershootInterpolator(3f));
            return false;
        });
    }
    // Lists and grids fade and slide up a touch when they appear
    void enter(View v) {
        v.setAlpha(0f); v.setTranslationY(dp(14));
        v.animate().alpha(1f).translationY(0f).setDuration(240).setInterpolator(new DecelerateInterpolator()).withLayer();
    }
    TextView tv(String t, int sp, int col, boolean bold) {
        TextView v = new TextView(this); v.setText(t); v.setTextSize(sp); v.setTextColor(col);
        v.setTypeface(Typeface.create(FONT, bold ? Typeface.BOLD : Typeface.NORMAL));
        v.setSingleLine(); v.setEllipsize(TextUtils.TruncateAt.END); return v;
    }
    TextView pill(String t, boolean on) {
        TextView v = tv(t, 13, on ? BLACK : TEXT, true); v.setGravity(Gravity.CENTER); v.setPadding(dp(16), dp(8), dp(16), dp(8));
        v.setBackground(rr(on ? Y : SURF, dp(20))); press(v); return v;
    }
    SharedPreferences pl() { return getSharedPreferences("pl", MODE_PRIVATE); }
    SharedPreferences ord() { return getSharedPreferences("ord", MODE_PRIVATE); } // saved song order per album
    SharedPreferences an() { return getSharedPreferences("an", MODE_PRIVATE); }  // album display names

    void applyTheme() {
        SharedPreferences c = getSharedPreferences("cfg", MODE_PRIVATE);
        dark = c.getBoolean("dark", true); accI = c.getInt("acc", 0); fontI = c.getInt("font", 0);
        Y = ACC[accI]; FONT = FF[fontI]; Art.accent = Y;
        BG = dark ? 0xFF000000 : 0xFFFFFFFF; SURF = dark ? 0xFF1C1C1E : 0xFFF0F0F2; SURF2 = dark ? 0xFF2C2C2E : 0xFFD9D9DE;
        TEXT = dark ? 0xFFFFFFFF : BLACK; MUTE = dark ? 0xFF8E8E93 : 0xFF6C6C70;
        HL = dark ? Y : Color.rgb((int) (Color.red(Y) * .6f), (int) (Color.green(Y) * .6f), (int) (Color.blue(Y) * .6f));
        Art.cache.evictAll();
    }

    // ---------- lifecycle ----------
    // Nothing runs in the UI while the app is off screen, so background play uses less battery
    boolean visible;
    Runnable tick = new Runnable() { public void run() {
        if (svc != null && svc.song() != null && !drag && player.getVisibility() == View.VISIBLE) { sb.setProgress(svc.pos()); pEl.setText(fmt(svc.pos())); }
        h.postDelayed(this, 500);
    }};
    @Override protected void onStart() { super.onStart(); visible = true; h.removeCallbacks(tick); h.post(tick); refresh(); }
    @Override protected void onStop() { super.onStop(); visible = false; h.removeCallbacks(tick); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        d = getResources().getDisplayMetrics().density;
        int W = getResources().getDisplayMetrics().widthPixels, H = getResources().getDisplayMetrics().heightPixels;
        cs = Math.min(W - dp(48), (int) (H * 0.34f)); cw = (W - dp(46)) / 2; tw = (W - dp(32) - dp(20)) / 3; bw = W - dp(32); bh = (int) (bw * 0.4f);
        build();
        Intent si = new Intent(this, MusicService.class);
        startService(si); bindService(si, conn, BIND_AUTO_CREATE);
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, 1);
        else load();
    }

    void build() {
        applyTheme();
        root = new FrameLayout(this); root.setBackgroundColor(BG); root.setFocusableInTouchMode(true); setContentView(root);
        buildMain(); buildPlayer(); buildSettings();
        root.addView(main); root.addView(player); root.addView(settings);
        player.setVisibility(View.GONE); settings.setVisibility(View.GONE);
        root.requestFocus();
        applyFilter(); tab(true); refresh();
    }

    // ---------- main screen: search, playlists, songs, albums, nav ----------
    void buildMain() {
        main = col();
        LinearLayout top = new LinearLayout(this); top.setGravity(Gravity.CENTER_VERTICAL); top.setPadding(dp(16), dp(14), dp(12), dp(8));
        LinearLayout sbar = new LinearLayout(this); sbar.setGravity(Gravity.CENTER_VERTICAL); sbar.setPadding(dp(16), 0, dp(14), 0); sbar.setBackground(rr(SURF, dp(24)));
        search = new EditText(this); search.setHint("Search"); search.setHintTextColor(MUTE); search.setTextColor(TEXT); search.setTextSize(15);
        search.setSingleLine(); search.setBackgroundColor(0); search.setPadding(0, dp(10), 0, dp(10)); search.setTypeface(Typeface.create(FONT, Typeface.NORMAL));
        search.setText(q);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) { q = s.toString().trim().toLowerCase(); applyFilter(); }
            public void afterTextChanged(Editable e) {}
        });
        sbar.addView(search, lp(0, -2, 1)); sbar.addView(ico(6, MUTE), lp(dp(22), dp(22), 0));
        top.addView(sbar, lp(0, -2, 1));
        Ico gear = ico(7, TEXT); gear.setOnClickListener(v -> openSettings());
        LinearLayout.LayoutParams gp = lp(dp(44), dp(44), 0); gp.leftMargin = dp(4); gp.setMargins(dp(4), 0, 0, 0);
        top.addView(gear, gp); main.addView(top);

        FrameLayout body = new FrameLayout(this);
        grid = new GridView(this); grid.setVerticalScrollBarEnabled(false); grid.setNumColumns(2); grid.setHorizontalSpacing(dp(14)); grid.setVerticalSpacing(dp(16));
        grid.setPadding(dp(16), dp(10), dp(16), dp(10)); grid.setClipToPadding(false); grid.setSelector(new ColorDrawable(0));
        list = new DragList(this); list.cb = new DragList.Drag() { public void move(float y) { dragMove(y); } public void end() { dragEnd(); } }; list.setVerticalScrollBarEnabled(false); list.setDivider(null); list.setCacheColorHint(0); list.setSelector(new ColorDrawable(0));
        empty = tv("No music found\nCopy songs onto this phone, then reopen the app", 15, MUTE, false);
        empty.setSingleLine(false); empty.setGravity(Gravity.CENTER); empty.setVisibility(View.GONE);

        header = col();
        fBlock = new LinearLayout(this); fBlock.setGravity(Gravity.CENTER_VERTICAL); fBlock.setPadding(dp(16), dp(4), dp(16), dp(8));
        TextView bk = pill("Back", false);
        bk.setOnClickListener(v -> { boolean wasAlbum = fAlbum != null; fAlbum = null; fPl = null; applyFilter(); tab(!wasAlbum); });
        fTitle = tv("", 20, TEXT, true); fTitle.setPadding(dp(12), 0, 0, 0);
        fEdit = pill("Edit", false); fEdit.setOnClickListener(v -> { if (fAlbum != null) albumMenu(fAlbum); });
        fBlock.addView(bk); fBlock.addView(fTitle, lp(0, -2, 1)); fBlock.addView(fEdit); header.addView(fBlock);
        banner = new ImageView(this); banner.setVisibility(View.GONE); // album banner, only inside an album
        LinearLayout.LayoutParams bpr = lp(bw, bh, 0); bpr.setMargins(dp(16), dp(2), dp(16), dp(10)); header.addView(banner, bpr);
        plBlock = col();
        TextView pt = tv("Playlists", 18, TEXT, true); pt.setPadding(dp(20), dp(4), dp(20), dp(8)); plBlock.addView(pt);
        HorizontalScrollView hs = new HorizontalScrollView(this); hs.setHorizontalScrollBarEnabled(false);
        plRow = new LinearLayout(this); plRow.setPadding(dp(16), 0, dp(6), dp(12)); hs.addView(plRow); plBlock.addView(hs); header.addView(plBlock);
        songsLabel = tv("Songs", 18, TEXT, true); songsLabel.setPadding(dp(20), dp(4), dp(20), dp(8)); header.addView(songsLabel);
        list.addHeaderView(header, null, false); // must come before setAdapter on old Android
        body.addView(grid); body.addView(list); body.addView(empty, new FrameLayout.LayoutParams(-1, -1));
        main.addView(body, lp(-1, 0, 1));

        mini = new LinearLayout(this); mini.setGravity(Gravity.CENTER_VERTICAL); mini.setPadding(dp(12), dp(10), dp(12), dp(10));
        mini.setBackgroundColor(SURF); mini.setVisibility(View.GONE);
        mArt = new ImageView(this); mini.addView(mArt, lp(dp(46), dp(46), 0));
        LinearLayout mc = col(); mc.setPadding(dp(12), 0, dp(8), 0);
        mTitle = tv("", 15, TEXT, true); mArtist = tv("", 12, MUTE, false); mc.addView(mTitle); mc.addView(mArtist);
        mini.addView(mc, lp(0, -2, 1));
        mPlay = ico(0, BLACK); GradientDrawable cg = new GradientDrawable(); cg.setShape(GradientDrawable.OVAL); cg.setColor(Y); mPlay.setBackground(cg);
        eq = new Eq(this); LinearLayout.LayoutParams ep = lp(dp(20), dp(20), 0); ep.rightMargin = dp(12); mini.addView(eq, ep);
        mini.addView(mPlay, lp(dp(42), dp(42), 0));
        mini.setOnClickListener(v -> openPlayer());
        mPlay.setOnClickListener(v -> { if (svc != null) svc.toggle(); });
        main.addView(mini, lp(-1, -2, 0));

        View div = new View(this); div.setBackgroundColor(SURF2); main.addView(div, lp(-1, 1, 0));
        LinearLayout nav = new LinearLayout(this); nav.setBackgroundColor(BG);
        LinearLayout n1 = col(), n2 = col(); n1.setGravity(Gravity.CENTER_HORIZONTAL); n2.setGravity(Gravity.CENTER_HORIZONTAL);
        n1.setPadding(0, dp(8), 0, dp(8)); n2.setPadding(0, dp(8), 0, dp(8));
        navS = ico(4, MUTE); navSL = tv("Songs", 11, MUTE, true); navSL.setGravity(Gravity.CENTER);
        navA = ico(5, MUTE); navAL = tv("Albums", 11, MUTE, true); navAL.setGravity(Gravity.CENTER);
        n1.addView(navS, lp(dp(24), dp(24), 0)); n1.addView(navSL, lp(-2, -2, 0));
        n2.addView(navA, lp(dp(24), dp(24), 0)); n2.addView(navAL, lp(-2, -2, 0));
        nav.addView(n1, lp(0, -2, 1)); nav.addView(n2, lp(0, -2, 1)); main.addView(nav, lp(-1, -2, 0)); press(n1); press(n2);
        n1.setOnClickListener(v -> { fAlbum = null; fPl = null; applyFilter(); tab(true); });
        n2.setOnClickListener(v -> { fAlbum = null; fPl = null; applyFilter(); tab(false); });

        albumsA = new BaseAdapter() {
            public int getCount() { return Lib.albumsShown.size(); }
            public Object getItem(int i) { return null; }
            public long getItemId(int i) { return i; }
            public View getView(int i, View cv, ViewGroup g) {
                LinearLayout v = (LinearLayout) cv;
                if (v == null) {
                    v = col(); v.addView(new ImageView(MainActivity.this), lp(cw, cw, 0));
                    TextView t = tv("", 15, TEXT, true); t.setPadding(0, dp(8), 0, 0); v.addView(t); v.addView(tv("", 12, MUTE, false));
                }
                Song s = Lib.albumsShown.get(i);
                ((TextView) v.getChildAt(1)).setText(Lib.disp(s.album)); ((TextView) v.getChildAt(2)).setText(s.artist);
                Art.load((ImageView) v.getChildAt(0), s, cw, true);
                return v;
            }
        };
        grid.setAdapter(albumsA);
        grid.setOnItemClickListener((p, v, i, id) -> { fAlbum = Lib.albumsShown.get(i).album; fPl = null; applyFilter(); tab(true); });
        grid.setOnItemLongClickListener((p, v, i, id) -> { albumMenu(Lib.albumsShown.get(i).album); return true; });

        songsA = new BaseAdapter() {
            public int getCount() { return Lib.shown.size(); }
            public Object getItem(int i) { return null; }
            public long getItemId(int i) { return i; }
            public View getView(int i, View cv, ViewGroup g) {
                FrameLayout w = (FrameLayout) cv;
                if (w == null) {
                    w = new FrameLayout(MainActivity.this); w.setPadding(dp(16), dp(3), dp(16), dp(3));
                    LinearLayout r = new LinearLayout(MainActivity.this); r.setGravity(Gravity.CENTER_VERTICAL);
                    r.setPadding(dp(4), dp(8), dp(14), dp(8)); r.setBackground(rr(SURF, dp(12))); r.setTag(Boolean.FALSE);
                    Ico hd = ico(10, MUTE); // drag handle, only visible inside an album
                    hd.setOnTouchListener((v, e) -> {
                        int a = e.getActionMasked();
                        if (a == MotionEvent.ACTION_DOWN) dragStart((Integer) v.getTag(), e.getRawY());
                        else if (a == MotionEvent.ACTION_UP) dragEnd();
                        return true;
                    });
                    r.addView(hd, lp(dp(36), dp(48), 0));
                    r.addView(new ImageView(MainActivity.this), lp(dp(48), dp(48), 0));
                    LinearLayout c = col(); c.setPadding(dp(12), 0, dp(8), 0);
                    c.addView(tv("", 16, TEXT, true)); c.addView(tv("", 13, MUTE, false)); r.addView(c, lp(0, -2, 1));
                    r.addView(tv("", 13, MUTE, false)); w.addView(r);
                }
                LinearLayout r = (LinearLayout) w.getChildAt(0), c = (LinearLayout) r.getChildAt(2);
                if (w.getTranslationY() != 0f) { w.animate().cancel(); w.setTranslationY(0f); } w.setAlpha(i == dragPos ? 0f : 1f); // the lifted row leaves an empty gap
                Ico hd = (Ico) r.getChildAt(0);
                boolean show = fAlbum != null && fPl == null && q.length() == 0, drg = i == dragPos;
                hd.setVisibility(show ? View.VISIBLE : View.GONE); hd.setTag(i); hd.color = drg ? HL : MUTE; hd.invalidate();
                r.setPadding(show ? dp(4) : dp(10), dp(8), dp(14), dp(8));
                if (((Boolean) r.getTag()).booleanValue() != drg) { r.setBackground(rr(drg ? SURF2 : SURF, dp(12))); r.setTag(Boolean.valueOf(drg)); }
                Song s = Lib.shown.get(i);
                ((TextView) c.getChildAt(0)).setText(s.title); ((TextView) c.getChildAt(1)).setText(s.artist);
                ((TextView) c.getChildAt(0)).setTextColor(svc != null && svc.song() != null && svc.song().path.equals(s.path) ? HL : TEXT);
                ((TextView) r.getChildAt(3)).setText(fmt(s.dur));
                Art.load((ImageView) r.getChildAt(1), s, dp(48));
                return w;
            }
        };
        list.setAdapter(songsA);
        list.setOnItemClickListener((p, v, i, id) -> {
            int k = i - list.getHeaderViewsCount();
            if (svc != null && k >= 0 && k < Lib.shown.size()) {
                // the play queue is the whole list you are browsing, not just what the search box left on screen
                ArrayList<Song> base = context(); Song sel = Lib.shown.get(k);
                int at = q.length() == 0 ? k : base.indexOf(sel);
                if (at >= 0) { Lib.queue = base; svc.play(at); }
            }
        });
        list.setOnItemLongClickListener((p, v, i, id) -> {
            int k = i - list.getHeaderViewsCount();
            if (k >= 0 && k < Lib.shown.size()) songMenu(Lib.shown.get(k), false);
            return true;
        });
    }

    // The songs in the list you're browsing (all songs, one album or one playlist), ignoring the search box
    ArrayList<Song> context() {
        ArrayList<Song> out = new ArrayList<>();
        List<Song> src = fPl != null ? plSongs(fPl) : Lib.all;
        for (Song s : src) if (fAlbum == null || s.album.equals(fAlbum)) out.add(s);
        if (fAlbum != null && fPl == null) orderAlbum(out, fAlbum);
        return out;
    }

    boolean match(Song s) { return q.length() == 0 || s.hay.contains(q) || (Lib.names.containsKey(s.album) && Lib.disp(s.album).toLowerCase().contains(q)); }

    void applyFilter() {
        Lib.shown = new ArrayList<>(); Lib.albumsShown = new ArrayList<>();
        for (Song s : context()) if (match(s)) Lib.shown.add(s);
        for (Song s : Lib.albums) if (match(s)) Lib.albumsShown.add(s);
        boolean f = fAlbum != null || fPl != null;
        fBlock.setVisibility(f ? View.VISIBLE : View.GONE); fTitle.setText(f ? (fPl != null ? fPl : Lib.disp(fAlbum)) : ""); fEdit.setVisibility(fAlbum != null ? View.VISIBLE : View.GONE);
        Song br = fAlbum != null ? rep(fAlbum) : null;
        banner.setVisibility(br != null ? View.VISIBLE : View.GONE);
        if (br != null) Art.loadBanner(banner, br, bw, bh);
        plBlock.setVisibility(!f && q.length() == 0 ? View.VISIBLE : View.GONE); songsLabel.setVisibility(f ? View.GONE : View.VISIBLE);
        if (plBlock.getVisibility() == View.VISIBLE) buildPlaylists();
        songsA.notifyDataSetChanged(); albumsA.notifyDataSetChanged();
    }

    void tab(boolean songs) {
        list.setVisibility(songs ? View.VISIBLE : View.GONE); grid.setVisibility(songs ? View.GONE : View.VISIBLE);
        boolean sOn = songs && fAlbum == null; // being inside an album counts as the Albums tab
        navS.set(4, sOn ? HL : MUTE); navSL.setTextColor(sOn ? HL : MUTE);
        navA.set(5, sOn ? MUTE : HL); navAL.setTextColor(sOn ? MUTE : HL);
        enter(songs ? list : grid);
    }

    // ---------- playlists (stored on the phone, by song path) ----------
    ArrayList<String> plNames() { ArrayList<String> n = new ArrayList<>(pl().getAll().keySet()); Collections.sort(n, String.CASE_INSENSITIVE_ORDER); return n; }
    ArrayList<Song> plSongs(String n) {
        ArrayList<Song> out = new ArrayList<>();
        for (String p : pl().getString(n, "").split("\n")) { Song s = Lib.byPath.get(p); if (s != null) out.add(s); }
        return out;
    }
    void plAdd(String n, Song s) { String v = pl().getString(n, ""); pl().edit().putString(n, v.length() == 0 ? s.path : v + "\n" + s.path).commit(); }
    void plRemove(String n, Song s) {
        ArrayList<String> k = new ArrayList<>(Arrays.asList(pl().getString(n, "").split("\n"))); k.remove(s.path);
        pl().edit().putString(n, TextUtils.join("\n", k)).commit();
    }

    void buildPlaylists() {
        plRow.removeAllViews();
        LinearLayout nw = col(); TextView plus = tv("+", 34, HL, true); plus.setGravity(Gravity.CENTER); plus.setBackground(rr(SURF, dp(12)));
        nw.addView(plus, lp(tw, tw, 0)); TextView nl = tv("New", 13, TEXT, true); nl.setPadding(0, dp(6), 0, 0); nw.addView(nl);
        nw.setOnClickListener(v -> newPlaylist(null)); press(nw);
        LinearLayout.LayoutParams np = lp(tw, -2, 0); np.rightMargin = dp(10); plRow.addView(nw, np);
        for (final String n : plNames()) {
            ArrayList<Song> ss = plSongs(n); Song c;
            if (ss.isEmpty()) { c = new Song(); c.album = n; c.title = n; c.artist = ""; c.path = "pl:" + n; c.albumId = -1; } else c = ss.get(0);
            LinearLayout t = col(); ImageView iv = new ImageView(this); Art.load(iv, c, tw); t.addView(iv, lp(tw, tw, 0));
            TextView nm = tv(n, 13, TEXT, true); nm.setPadding(0, dp(6), 0, 0); t.addView(nm);
            t.setOnClickListener(v -> { fPl = n; fAlbum = null; applyFilter(); tab(true); });
            t.setOnLongClickListener(v -> {
                new AlertDialog.Builder(this).setTitle(n).setItems(new String[]{"Delete playlist"}, (dd, w) -> { pl().edit().remove(n).commit(); applyFilter(); }).show();
                return true;
            });
            LinearLayout.LayoutParams tp = lp(tw, -2, 0); tp.rightMargin = dp(10); plRow.addView(t, tp); press(t);
        }
    }

    void newPlaylist(final Song add) {
        final EditText e = new EditText(this); e.setSingleLine(); e.setHint("Playlist name");
        new AlertDialog.Builder(this).setTitle("New playlist").setView(e)
            .setPositiveButton("Create", (dd, w) -> {
                String n = e.getText().toString().trim(); if (n.length() == 0) return;
                if (!pl().contains(n)) pl().edit().putString(n, "").commit();
                if (add != null) plAdd(n, add);
                applyFilter();
            }).setNegativeButton("Cancel", null).show();
    }

    void addToPlaylist(final Song s) {
        final ArrayList<String> n = plNames(); ArrayList<String> items = new ArrayList<>(n); items.add("New playlist");
        new AlertDialog.Builder(this).setTitle("Add to playlist").setItems(items.toArray(new String[0]), (dd, w) -> {
            if (w < n.size()) { plAdd(n.get(w), s); applyFilter(); Toast.makeText(this, "Added to " + n.get(w), Toast.LENGTH_SHORT).show(); }
            else newPlaylist(s);
        }).show();
    }

    // ---------- long-press menu for a song (also opened by the player's settings icon) ----------
    void songMenu(final Song s, boolean fromPlayer) {
        final ArrayList<String> it = new ArrayList<>(Arrays.asList("Add to playlist", "Change cover", "Reset cover"));
        if (fPl != null && !fromPlayer) it.add("Remove from playlist");
        if (fromPlayer) it.add("App settings");
        new AlertDialog.Builder(this).setTitle(s.title).setItems(it.toArray(new String[0]), (dd, w) -> {
            String c = it.get(w);
            if (c.equals("Add to playlist")) addToPlaylist(s);
            else if (c.equals("Change cover")) pick(s.key());
            else if (c.equals("Reset cover")) { Art.reset(this, s.key()); coversChanged(); }
            else if (c.equals("Remove from playlist")) { plRemove(fPl, s); applyFilter(); }
            else openSettings();
        }).show();
    }

    // ---------- album editing and song reordering ----------
    Song rep(String a) { for (Song s : Lib.albums) if (s.album.equals(a)) return s; return null; }
    void sortAlbums() { Collections.sort(Lib.albums, (x, y) -> Lib.disp(x.album).compareToIgnoreCase(Lib.disp(y.album))); }

    void orderAlbum(ArrayList<Song> l, String album) {
        final List<String> o = Arrays.asList(ord().getString(album, "").split("\n"));
        Collections.sort(l, (a, b) -> {
            int x = o.indexOf(a.path), y = o.indexOf(b.path);
            if (x >= 0 && y >= 0) return x - y;
            if (x >= 0) return -1;
            if (y >= 0) return 1;
            int ta = a.track % 1000, tb = b.track % 1000; if (ta == 0) ta = 9999; if (tb == 0) tb = 9999;
            return ta != tb ? ta - tb : a.title.compareToIgnoreCase(b.title);
        });
    }

    void albumMenu(final String album) {
        final Song r = rep(album); if (r == null) return;
        new AlertDialog.Builder(this).setTitle(Lib.disp(album)).setItems(new String[]{"Rename album", "Change cover", "Reset cover", "Reset song order"}, (dd, w) -> {
            if (w == 0) renameAlbum(album);
            else if (w == 1) pick(r.akey());
            else if (w == 2) { Art.reset(this, r.akey()); coversChanged(); }
            else { ord().edit().remove(album).commit(); applyFilter(); }
        }).show();
    }

    void renameAlbum(final String album) {
        final EditText e = new EditText(this); e.setSingleLine(); e.setText(Lib.disp(album)); e.setSelection(e.getText().length());
        new AlertDialog.Builder(this).setTitle("Rename album").setView(e).setPositiveButton("Save", (dd, w) -> {
            String n = e.getText().toString().trim();
            if (n.length() == 0 || n.equals(album)) { Lib.names.remove(album); an().edit().remove(album).commit(); }
            else { Lib.names.put(album, n); an().edit().putString(album, n).commit(); }
            sortAlbums(); applyFilter(); refresh();
        }).setNegativeButton("Cancel", null).show();
    }

    Runnable scroller = new Runnable() { public void run() {
        if (dragPos < 0) return;
        if (edge != 0) { list.smoothScrollBy(edge * dp(14), 40); reorderAt(lastY); }
        h.postDelayed(this, 40);
    }};

    void dragStart(int idx, float rawY) {
        if (dropping) return;
        int[] loc = new int[2]; list.getLocationOnScreen(loc);
        lastY = rawY - loc[1];
        list.lift(list.getChildAt(idx + list.getHeaderViewsCount() - list.getFirstVisiblePosition()), lastY);
        dragPos = idx; list.dragging = true; edge = 0;
        songsA.notifyDataSetChanged(); h.postDelayed(scroller, 40);
    }

    void dragMove(float y) { lastY = y; list.follow(y); edge = y < dp(70) ? -1 : y > list.getHeight() - dp(70) ? 1 : 0; reorderAt(y); }

    void reorderAt(float y) {
        if (dragPos < 0 || !list.dragging) return;
        final int k = list.pointToPosition(list.getWidth() / 2, (int) y) - list.getHeaderViewsCount(), from = dragPos;
        if (k >= 0 && k < Lib.shown.size() && k != from)
            animateReorder(() -> { Lib.shown.add(k, Lib.shown.remove(from)); dragPos = k; songsA.notifyDataSetChanged(); });
    }

    // Rows that get bumped slide smoothly to their new spot instead of snapping
    void animateReorder(Runnable change) {
        final HashMap<Long, Integer> old = new HashMap<>();
        final int hc = list.getHeaderViewsCount(), first = list.getFirstVisiblePosition();
        for (int i = 0; i < list.getChildCount(); i++) {
            int p = first + i - hc;
            if (p >= 0 && p < Lib.shown.size()) { View c = list.getChildAt(i); old.put(Long.valueOf((long) Lib.shown.get(p).path.hashCode()), c.getTop() + (int) c.getTranslationY()); }
        }
        change.run();
        list.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() { public boolean onPreDraw() {
            list.getViewTreeObserver().removeOnPreDrawListener(this);
            int f2 = list.getFirstVisiblePosition();
            for (int i = 0; i < list.getChildCount(); i++) {
                int p = f2 + i - hc; if (p < 0 || p >= Lib.shown.size()) continue;
                View c = list.getChildAt(i); Integer ot = old.get(Long.valueOf((long) Lib.shown.get(p).path.hashCode()));
                if (ot != null && ot.intValue() != c.getTop()) {
                    c.setTranslationY(ot.intValue() - c.getTop());
                    c.animate().translationY(0f).setDuration(180).setInterpolator(new DecelerateInterpolator());
                }
            }
            return true;
        }});
    }

    void dragEnd() {
        if (dragPos < 0 || !list.dragging) return;
        list.dragging = false; edge = 0; dropping = true;
        View slot = list.getChildAt(dragPos + list.getHeaderViewsCount() - list.getFirstVisiblePosition());
        float top = slot == null ? list.getHeight() : slot.getTop() + slot.getTranslationY();
        list.drop(top, () -> {  // the lifted row glides into its slot, then the order is saved
            dragPos = -1; dropping = false;
            if (fAlbum != null) {
                ArrayList<String> p = new ArrayList<>(); for (Song s : Lib.shown) p.add(s.path);
                ord().edit().putString(fAlbum, TextUtils.join("\n", p)).commit();
            }
            songsA.notifyDataSetChanged();
        });
    }

    void pick(String key) {
        pickKey = key;
        try { startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), 7); }
        catch (ActivityNotFoundException e) { Toast.makeText(this, "No gallery app found", Toast.LENGTH_SHORT).show(); }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (req != 7 || res != RESULT_OK || data == null || pickKey == null) return;
        try { Art.save(this, data.getData(), pickKey); }
        catch (Exception e) { Toast.makeText(this, "Couldn\u2019t use that photo. Try another.", Toast.LENGTH_SHORT).show(); }
        coversChanged();
    }

    void coversChanged() { applyFilter(); refresh(); if (svc != null) svc.update(); }

    // ---------- full player ----------
    void buildPlayer() {
        player = new ScrollView(this); player.setVerticalScrollBarEnabled(false); player.setFillViewport(true); player.setBackgroundColor(BG);
        LinearLayout pc = col(); pc.setPadding(dp(24), dp(16), dp(24), dp(16)); player.addView(pc);
        LinearLayout tr = new LinearLayout(this); tr.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = pill("Back", false); back.setOnClickListener(v -> closePlayer());
        View sp = new View(this); Ico gear = ico(7, TEXT);
        gear.setOnClickListener(v -> { if (svc != null && svc.song() != null) songMenu(svc.song(), true); });
        tr.addView(back, lp(-2, -2, 0)); tr.addView(sp, lp(0, 1, 1)); tr.addView(gear, lp(dp(44), dp(44), 0)); pc.addView(tr);
        pArt = new ImageView(this);
        LinearLayout.LayoutParams ap = lp(cs, cs, 0); ap.gravity = Gravity.CENTER_HORIZONTAL; ap.topMargin = dp(10); pc.addView(pArt, ap);
        pAlbum = pill("", false); pAlbum.setMaxWidth(dp(220));
        LinearLayout.LayoutParams chp = lp(-2, -2, 0); chp.topMargin = dp(18); pc.addView(pAlbum, chp);
        pTitle = tv("", 26, TEXT, true); pArtist = tv("", 16, HL, false); pArtist.setPadding(0, 0, 0, dp(14));
        LinearLayout.LayoutParams tp = lp(-1, -2, 0); tp.topMargin = dp(14); pc.addView(pTitle, tp); pc.addView(pArtist);

        LinearLayout sr = new LinearLayout(this); sr.setGravity(Gravity.CENTER_VERTICAL);
        pEl = tv("0:00", 12, MUTE, false); pTot = tv("0:00", 12, MUTE, false); pTot.setGravity(Gravity.RIGHT);
        sb = new SeekBar(this);
        GradientDrawable track = rr(SURF2, dp(2)); track.setSize(-1, dp(4));
        GradientDrawable prog = rr(Y, dp(2)); prog.setSize(-1, dp(4));
        LayerDrawable ld = new LayerDrawable(new Drawable[]{track, new ClipDrawable(prog, Gravity.LEFT, ClipDrawable.HORIZONTAL)});
        ld.setId(0, android.R.id.background); ld.setId(1, android.R.id.progress);
        GradientDrawable th = new GradientDrawable(); th.setShape(GradientDrawable.OVAL); th.setColor(TEXT); th.setSize(dp(16), dp(16));
        sb.setProgressDrawable(ld); sb.setThumb(th); sb.setThumbOffset(0); sb.setPadding(dp(10), 0, dp(10), 0);
        sr.addView(pEl, lp(dp(36), -2, 0)); sr.addView(sb, lp(0, -2, 1)); sr.addView(pTot, lp(dp(36), -2, 0)); pc.addView(sr);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean user) { if (user && svc != null) { svc.seek(p); pEl.setText(fmt(p)); } }
            public void onStartTrackingTouch(SeekBar s) { drag = true; }
            public void onStopTrackingTouch(SeekBar s) { drag = false; }
        });

        // shuffle | prev | play | next | repeat
        LinearLayout cr = new LinearLayout(this); cr.setGravity(Gravity.CENTER); cr.setPadding(0, dp(12), 0, dp(8));
        pShuf = ico(8, MUTE); Ico pv = ico(2, TEXT), nx = ico(3, TEXT); pRep = ico(9, MUTE);
        bigPlay = ico(0, BLACK); GradientDrawable cg = new GradientDrawable(); cg.setShape(GradientDrawable.OVAL); cg.setColor(Y); bigPlay.setBackground(cg);
        for (Ico i : new Ico[]{pShuf, pv}) { LinearLayout.LayoutParams q1 = lp(0, dp(48), 1); q1.setMargins(dp(10), 0, dp(10), 0); cr.addView(i, q1); }
        cr.addView(bigPlay, lp(dp(76), dp(76), 0));
        for (Ico i : new Ico[]{nx, pRep}) { LinearLayout.LayoutParams q1 = lp(0, dp(48), 1); q1.setMargins(dp(10), 0, dp(10), 0); cr.addView(i, q1); }
        pc.addView(cr);
        pv.setOnClickListener(v -> { if (svc != null) svc.prev(); });
        nx.setOnClickListener(v -> { if (svc != null) svc.next(); });
        bigPlay.setOnClickListener(v -> { if (svc != null) svc.toggle(); });
        pShuf.setOnClickListener(v -> { if (svc != null) svc.toggleShuffle(); });
        pRep.setOnClickListener(v -> { if (svc != null) { svc.repeat = !svc.repeat; svc.update(); } });
    }

    void refresh() {
        if (!visible) return; // screen off: skip art loading and list updates, onStart catches up
        Song s = svc == null ? null : svc.song();
        boolean pl = svc != null && svc.playing();
        if (s == null) mini.setVisibility(View.GONE);
        else if (mini.getVisibility() != View.VISIBLE) { // mini player slides up the first time
            mini.setVisibility(View.VISIBLE); mini.setTranslationY(dp(70)); mini.setAlpha(0f);
            mini.animate().translationY(0f).alpha(1f).setDuration(260).setInterpolator(new DecelerateInterpolator());
        }
        if (s != null && s != lastSong) { // new song: covers pop in
            lastSong = s; pArt.setScaleX(.9f); pArt.setScaleY(.9f); pArt.setAlpha(.4f);
            pArt.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(380).setInterpolator(new OvershootInterpolator(2f));
            mArt.setAlpha(.3f); mArt.animate().alpha(1f).setDuration(300);
        }
        if (s != null) {
            mTitle.setText(s.title); mArtist.setText(s.artist); Art.load(mArt, s, dp(46));
            pTitle.setText(s.title); pArtist.setText(s.artist); pAlbum.setText(Lib.disp(s.album)); Art.load(pArt, s, cs);
            sb.setMax(svc.dur()); pTot.setText(fmt(svc.dur()));
            pShuf.set(8, svc.shuffle ? HL : MUTE); pRep.set(9, svc.repeat ? HL : MUTE);
        }
        mPlay.set(pl ? 1 : 0, BLACK); bigPlay.set(pl ? 1 : 0, BLACK); eq.set(pl, HL);
        songsA.notifyDataSetChanged();
    }

    // ---------- settings: theme, accent, font ----------
    void buildSettings() {
        settings = new ScrollView(this); settings.setVerticalScrollBarEnabled(false); settings.setBackgroundColor(BG);
        LinearLayout c = col(); c.setPadding(dp(24), dp(16), dp(24), dp(24)); settings.addView(c);
        LinearLayout tr = new LinearLayout(this); tr.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = pill("Back", false); back.setOnClickListener(v -> closeSettings());
        TextView st = tv("Settings", 22, TEXT, true); st.setPadding(dp(14), 0, 0, 0);
        tr.addView(back); tr.addView(st, lp(0, -2, 1)); c.addView(tr);

        c.addView(sec("Theme"));
        LinearLayout tm = new LinearLayout(this);
        TextView dk = pill("Dark", dark), lt = pill("Light", !dark);
        dk.setOnClickListener(v -> cfg("dark", 1)); lt.setOnClickListener(v -> cfg("dark", 0));
        LinearLayout.LayoutParams m1 = lp(-2, -2, 0); m1.rightMargin = dp(8); tm.addView(dk, m1); tm.addView(lt); c.addView(tm);

        c.addView(sec("Accent color"));
        LinearLayout ac = new LinearLayout(this);
        for (int i = 0; i < ACC.length; i++) {
            final int k = i; View dot = new View(this); GradientDrawable g = new GradientDrawable(); g.setShape(GradientDrawable.OVAL); g.setColor(ACC[i]);
            if (i == accI) g.setStroke(dp(3), TEXT);
            dot.setBackground(g); dot.setOnClickListener(v -> cfg("acc", k));
            LinearLayout.LayoutParams dp1 = lp(dp(40), dp(40), 0); dp1.rightMargin = dp(10); ac.addView(dot, dp1);
        }
        c.addView(ac);

        c.addView(sec("Font"));
        for (int i = 0; i < FN.length; i++) {
            final int k = i; TextView f = pill(FN[i], i == fontI); f.setTypeface(Typeface.create(FF[i], Typeface.BOLD)); f.setTextSize(15);
            f.setOnClickListener(v -> cfg("font", k));
            LinearLayout.LayoutParams fp = lp(-2, -2, 0); fp.bottomMargin = dp(8); c.addView(f, fp);
        }
        c.addView(sec("Library"));
        scanBtn = pill("Rescan music", true); scanBtn.setOnClickListener(v -> rescan()); c.addView(scanBtn);
        scanNote = tv("Looks for new songs on this phone and refreshes your lists.", 13, MUTE, false);
        scanNote.setSingleLine(false); scanNote.setPadding(0, dp(8), 0, 0); c.addView(scanNote);
        TextView note = tv("Hold a song or album to change its cover. Covers are saved on this phone.", 13, MUTE, false);
        note.setSingleLine(false); note.setPadding(0, dp(24), 0, 0); c.addView(note);
    }

    TextView sec(String t) { TextView v = tv(t, 16, TEXT, true); v.setPadding(0, dp(22), 0, dp(10)); return v; }

    void cfg(String k, int val) {
        SharedPreferences.Editor e = getSharedPreferences("cfg", MODE_PRIVATE).edit();
        if (k.equals("dark")) e.putBoolean("dark", val == 1); else e.putInt(k, val);
        e.commit(); build(); openSettings(false);
    }

    // ---------- rescan: ask the phone to index new songs, then reload the lists ----------
    static final String[] EXT = {".mp3", ".m4a", ".aac", ".ogg", ".oga", ".opus", ".flac", ".wav", ".wma", ".amr", ".mka"};

    ArrayList<File> roots() { // phone storage plus any SD card
        ArrayList<File> r = new ArrayList<>();
        r.add(Environment.getExternalStorageDirectory());
        if (Build.VERSION.SDK_INT >= 19) {
            for (File f : getExternalFilesDirs(null)) {
                if (f == null) continue;
                String p = f.getAbsolutePath(); int i = p.indexOf("/Android/");
                if (i > 0) { File root = new File(p.substring(0, i)); if (!r.contains(root)) r.add(root); }
            }
        }
        return r;
    }

    void walk(File dir, int depth, HashSet<String> known, ArrayList<String> out) {
        File[] fs = dir.listFiles();
        if (fs == null || depth > 12 || new File(dir, ".nomedia").exists()) return;
        for (File f : fs) {
            String n = f.getName();
            if (f.isDirectory()) {
                if (!n.startsWith(".") && !n.equals("Android") && !n.equals("Ringtones") && !n.equals("Notifications") && !n.equals("Alarms")) walk(f, depth + 1, known, out);
            } else {
                String l = n.toLowerCase();
                for (String e : EXT) if (l.endsWith(e)) { if (!known.contains(f.getAbsolutePath())) out.add(f.getAbsolutePath()); break; }
            }
        }
    }

    void rescan() {
        if (scanning) return;
        scanning = true; scanBtn.setAlpha(.5f); scanNote.setText("Scanning... this can take a minute.");
        final HashSet<String> known = new HashSet<>(Lib.byPath.keySet());
        new AsyncTask<Void, Void, String[]>() {
            protected String[] doInBackground(Void... v) {
                ArrayList<String> todo = new ArrayList<>();
                for (File r : roots()) walk(r, 0, known, todo);
                for (String p : known) if (!new File(p).exists()) todo.add(p); // deleted files: the phone drops them from its list
                return todo.toArray(new String[0]);
            }
            protected void onPostExecute(String[] paths) {
                if (isFinishing()) return;
                if (paths.length == 0) { finishScan(); return; }
                final AtomicInteger left = new AtomicInteger(paths.length);
                MediaScannerConnection.scanFile(MainActivity.this, paths, null, (path, uri) -> { if (left.decrementAndGet() == 0) runOnUiThread(() -> finishScan()); });
                h.postDelayed(() -> finishScan(), 90000); // safety net so it never gets stuck on "Scanning"
            }
        }.execute();
    }

    void finishScan() { if (isFinishing() || !scanning) return; scanning = false; reportScan = true; load(); }

    // ---------- navigation ----------
    void openPlayer() {
        refresh(); player.setVisibility(View.VISIBLE); player.setTranslationY(getResources().getDisplayMetrics().heightPixels);
        player.animate().translationY(0f).setDuration(280).setInterpolator(new DecelerateInterpolator()).withEndAction(() -> main.setVisibility(View.GONE));
    }
    void closePlayer() {
        main.setVisibility(View.VISIBLE);
        player.animate().translationY(getResources().getDisplayMetrics().heightPixels).setDuration(240).setInterpolator(new DecelerateInterpolator())
            .withEndAction(() -> { player.setVisibility(View.GONE); player.setTranslationY(0f); });
    }
    void openSettings() { openSettings(true); }
    void openSettings(boolean anim) {
        main.setVisibility(View.GONE); player.setVisibility(View.GONE); settings.setVisibility(View.VISIBLE);
        if (anim) { settings.setAlpha(0f); settings.animate().alpha(1f).setDuration(180); }
    }
    void closeSettings() { settings.setVisibility(View.GONE); main.setVisibility(View.VISIBLE); main.setAlpha(0f); main.animate().alpha(1f).setDuration(160); }

    @Override public void onBackPressed() {
        if (settings.getVisibility() == View.VISIBLE) closeSettings();
        else if (player.getVisibility() == View.VISIBLE) closePlayer();
        else if (fAlbum != null || fPl != null) { boolean wasAlbum = fAlbum != null; fAlbum = null; fPl = null; applyFilter(); tab(!wasAlbum); }
        else super.onBackPressed();
    }

    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) {
        if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) load();
        else { empty.setText("Storage access needed\nAllow it in Settings, then reopen the app"); empty.setVisibility(View.VISIBLE); }
    }

    // Reads the phone's music library in the background so the app opens instantly even with thousands of songs
    void load() {
        new AsyncTask<Void, Void, ArrayList<Song>>() {
            protected ArrayList<Song> doInBackground(Void... v) {
                ArrayList<Song> out = new ArrayList<>();
                Cursor c = getContentResolver().query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    new String[]{MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM,
                        MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.ALBUM_ID, MediaStore.Audio.Media.TRACK},
                    MediaStore.Audio.Media.IS_MUSIC + "!=0", null, MediaStore.Audio.Media.TITLE + " COLLATE NOCASE");
                if (c != null) {
                    while (c.moveToNext()) {
                        Song s = new Song(); String t = c.getString(0), a = c.getString(1), al = c.getString(2);
                        s.title = t == null ? "Unknown song" : t; s.artist = a == null || a.equals("<unknown>") ? "Unknown artist" : a;
                        s.album = al == null || al.length() == 0 ? "Unknown album" : al;
                        s.path = c.getString(3); s.dur = c.getInt(4); s.albumId = c.getLong(5); s.track = c.getInt(6);
                        s.hay = (s.title + " " + s.artist + " " + s.album).toLowerCase();
                        out.add(s);
                    }
                    c.close();
                }
                return out;
            }
            protected void onPostExecute(ArrayList<Song> all) {
                if (isFinishing()) return;
                Lib.all = all; Lib.albums.clear(); Lib.byPath.clear(); Lib.names.clear();
                for (Map.Entry<String, ?> en : an().getAll().entrySet()) Lib.names.put(en.getKey(), String.valueOf(en.getValue()));
                HashSet<String> seen = new HashSet<>();
                for (Song s : all) { Lib.byPath.put(s.path, s); if (seen.add(s.album)) Lib.albums.add(s); }
                sortAlbums();
                empty.setVisibility(all.isEmpty() ? View.VISIBLE : View.GONE);
                if (reportScan) {
                    reportScan = false;
                    if (scanNote != null) scanNote.setText("Done. " + all.size() + " songs in your library.");
                    if (scanBtn != null) scanBtn.setAlpha(1f);
                }
                applyFilter();
            }
        }.execute();
    }

    @Override protected void onDestroy() {
        super.onDestroy(); h.removeCallbacksAndMessages(null);
        if (svc != null) svc.onChange = null;
        unbindService(conn);
    }
}
