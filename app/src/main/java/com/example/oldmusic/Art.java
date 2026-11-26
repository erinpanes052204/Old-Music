package com.example.oldmusic;

import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.AsyncTask;
import android.util.LruCache;
import android.widget.ImageView;
import java.io.*;

class Art {
    // Cache is limited by memory (an eighth of the app's heap), not by item count, so old phones don't run out of memory
    static LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>((int) Math.max(2L << 20, Runtime.getRuntime().maxMemory() / 8)) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };
    static int accent = 0xFFFFD60A;
    static final int[] BG = {0, 0xFFF2F2F2, 0xFF2C2C2E};

    static Bitmap get(Context c, Song s, int px) { return get(c, s, px, false); }

    // Song cover: its own photo -> the album's photo -> art inside the file -> generated tile.
    // Album cover skips the song's own photo.
    static Bitmap get(Context c, Song s, int px, boolean album) {
        String k = (album ? s.akey() : s.key()) + "@" + px;
        Bitmap b = cache.get(k);
        if (b != null) return b;
        File own = new File(c.getFilesDir(), s.key() + ".jpg"), alb = new File(c.getFilesDir(), s.akey() + ".jpg");
        try {
            File f = !album && own.exists() ? own : alb.exists() ? alb : null;
            if (f != null) { // load covers at the size needed, not full size
                BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(f.getPath(), o);
                o.inSampleSize = Math.max(1, Math.min(o.outWidth, o.outHeight) / px); o.inJustDecodeBounds = false;
                b = BitmapFactory.decodeFile(f.getPath(), o);
            } else b = decodeSampled(c, ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), s.albumId), px);
        } catch (Exception e) { b = null; }
        if (b == null) b = tile(s, px);
        b = round(b, px);
        cache.put(k, b);
        return b;
    }

    static Bitmap decodeSampled(Context c, Uri u, int px) throws Exception {
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
        InputStream in = c.getContentResolver().openInputStream(u); BitmapFactory.decodeStream(in, null, o); in.close();
        o.inSampleSize = Math.max(1, Math.min(o.outWidth, o.outHeight) / px); o.inJustDecodeBounds = false;
        in = c.getContentResolver().openInputStream(u); Bitmap b = BitmapFactory.decodeStream(in, null, o); in.close();
        return b;
    }

    static Bitmap circle(Bitmap b, int px) {
        Bitmap out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new BitmapShader(b.getWidth() == px ? b : Bitmap.createScaledBitmap(b, px, px, true), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        new Canvas(out).drawCircle(px / 2f, px / 2f, px / 2f, p);
        return out;
    }

    static Bitmap tile(Song s, int px) {
        Bitmap bm = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bm);
        int i = Math.abs(s.album.hashCode()) % 3;
        c.drawColor(i == 0 ? accent : BG[i]);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(i == 2 ? accent : 0xFF000000); p.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        p.setTextAlign(Paint.Align.CENTER); p.setTextSize(px * 0.38f);
        String lb = Lib.disp(s.album);
        c.drawText(lb.length() > 1 ? lb.substring(0, 2) : lb, px / 2f, px / 2f + p.getTextSize() * 0.35f, p);
        return bm;
    }

    static Bitmap round(Bitmap b, int px) {
        int w = b.getWidth(), h = b.getHeight(), m = Math.min(w, h);
        Bitmap sq = Bitmap.createScaledBitmap(Bitmap.createBitmap(b, (w - m) / 2, (h - m) / 2, m, m), px, px, true);
        Bitmap out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new BitmapShader(sq, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        new Canvas(out).drawRoundRect(new RectF(0, 0, px, px), px * 0.09f, px * 0.09f, p);
        return out;
    }

    static void save(Context c, Uri u, String key) throws Exception {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        InputStream in = c.getContentResolver().openInputStream(u);
        BitmapFactory.decodeStream(in, null, o); in.close();
        o.inSampleSize = Math.max(1, Math.min(o.outWidth, o.outHeight) / 600); o.inJustDecodeBounds = false;
        in = c.getContentResolver().openInputStream(u);
        Bitmap b = BitmapFactory.decodeStream(in, null, o); in.close();
        int m = Math.min(b.getWidth(), b.getHeight());
        b = Bitmap.createBitmap(b, (b.getWidth() - m) / 2, (b.getHeight() - m) / 2, m, m);
        FileOutputStream out = new FileOutputStream(new File(c.getFilesDir(), key + ".jpg"));
        b.compress(Bitmap.CompressFormat.JPEG, 88, out); out.close();
        cache.evictAll();
    }

    static void reset(Context c, String key) { new File(c.getFilesDir(), key + ".jpg").delete(); cache.evictAll(); }

    // Wide banner for the top of an album: the album cover, centre-cropped.
    static Bitmap banner(Context c, Song s, int w, int h) {
        String k = s.akey() + "b" + w + "x" + h;
        Bitmap b = cache.get(k);
        if (b != null) return b;
        Bitmap sq = get(c, s, w, true);
        Bitmap band = Bitmap.createBitmap(sq, 0, Math.max(0, (w - h) / 2), w, h);
        b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new BitmapShader(band, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        new Canvas(b).drawRoundRect(new RectF(0, 0, w, h), h * 0.12f, h * 0.12f, p);
        cache.put(k, b);
        return b;
    }

    static void loadBanner(final ImageView iv, final Song s, final int w, final int h) {
        final String k = s.akey() + "b" + w + "x" + h;
        iv.setTag(k);
        Bitmap b = cache.get(k);
        if (b != null) { iv.setImageBitmap(b); return; }
        iv.setImageBitmap(null);
        new AsyncTask<Void, Void, Bitmap>() {
            protected Bitmap doInBackground(Void... v) { return k.equals(iv.getTag()) ? Art.banner(iv.getContext(), s, w, h) : null; }
            protected void onPostExecute(Bitmap r) { if (r != null && k.equals(iv.getTag())) iv.setImageBitmap(r); }
        }.execute();
    }

    static void load(ImageView iv, Song s, int px) { load(iv, s, px, false); }

    static void load(final ImageView iv, final Song s, final int px, final boolean album) {
        final String k = (album ? s.akey() : s.key()) + "@" + px;
        iv.setTag(k);
        Bitmap b = cache.get(k);
        if (b != null) { iv.setImageBitmap(b); return; }
        iv.setImageBitmap(null);
        new AsyncTask<Void, Void, Bitmap>() {
            protected Bitmap doInBackground(Void... v) { return k.equals(iv.getTag()) ? Art.get(iv.getContext(), s, px, album) : null; } // skip rows already scrolled past
            protected void onPostExecute(Bitmap r) { if (r != null && k.equals(iv.getTag())) iv.setImageBitmap(r); }
        }.execute();
    }
}
