package com.example.oldmusic;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.*;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.View;
import android.widget.RemoteViews;

// Builds the one panel (disc + song name + buttons) used by BOTH the widget and the notification
class Panel {
    static RemoteViews build(Context c, MusicService s, boolean notif) {
        RemoteViews rv = new RemoteViews(c.getPackageName(), notif ? R.layout.widget_notif : R.layout.widget);
        Song song = s == null ? null : s.song();
        boolean pl = s != null && s.playing();
        float d = c.getResources().getDisplayMetrics().density;
        int acc = MainActivity.ACC[c.getSharedPreferences("cfg", Context.MODE_PRIVATE).getInt("acc", 0)];
        int px = (int) ((notif ? 34 : 28) * d), white = 0xFFFFFFFF, dim = 0x99FFFFFF;

        String a = song == null ? "Old Music" : song.title, b = song == null ? "   Tap to open" : "   " + song.artist;
        SpannableStringBuilder t = new SpannableStringBuilder(a);
        t.setSpan(new StyleSpan(Typeface.BOLD), 0, a.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        t.append(b); t.setSpan(new ForegroundColorSpan(0xFF8E8E93), a.length(), t.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        rv.setTextViewText(R.id.w_title, t);

        if (song == null) rv.setImageViewResource(R.id.w_art, R.mipmap.ic_launcher);
        else { int ap = (int) ((notif ? 30 : 26) * d); rv.setImageViewBitmap(R.id.w_art, Art.circle(Art.get(c, song, ap), ap)); }
        // the ring only spins while music plays (hidden views don't animate, so no battery use when paused)
        rv.setViewVisibility(R.id.w_spin, pl ? View.VISIBLE : View.GONE);
        rv.setViewVisibility(R.id.w_ring, pl ? View.GONE : View.VISIBLE);

        rv.setImageViewBitmap(R.id.w_shuf, icon(c, 8, s != null && s.shuffle ? acc : dim, px, 0));
        rv.setImageViewBitmap(R.id.w_prev, icon(c, 2, white, px, 0));
        rv.setImageViewBitmap(R.id.w_play, icon(c, pl ? 1 : 0, 0xFF000000, px, acc));
        rv.setImageViewBitmap(R.id.w_next, icon(c, 3, white, px, 0));
        rv.setImageViewBitmap(R.id.w_rep, icon(c, 9, s != null && s.repeat ? acc : dim, px, 0));

        int[] ids = {R.id.w_shuf, R.id.w_prev, R.id.w_play, R.id.w_next, R.id.w_rep};
        String[] acts = {"s", "p", "t", "n", "r"};
        PendingIntent open = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT);
        for (int i = 0; i < ids.length; i++)
            rv.setOnClickPendingIntent(ids[i], song == null ? open : PendingIntent.getService(c, acts[i].hashCode(), new Intent(c, MusicService.class).setAction(acts[i]), PendingIntent.FLAG_UPDATE_CURRENT));
        rv.setOnClickPendingIntent(R.id.w_root, open);
        return rv;
    }

    // Draws one of the app's own icons (see Ico) into a small picture the widget can show
    static Bitmap icon(Context c, int type, int color, int px, int circle) {
        Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        if (circle != 0) { Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(circle); cv.drawCircle(px / 2f, px / 2f, px / 2f, p); }
        Ico ico = new Ico(c, type); ico.color = color;
        ico.measure(View.MeasureSpec.makeMeasureSpec(px, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(px, View.MeasureSpec.EXACTLY));
        ico.layout(0, 0, px, px); ico.draw(cv);
        return b;
    }

    static void refreshWidgets(Context c, MusicService s) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, MusicWidget.class));
        if (ids != null && ids.length > 0) m.updateAppWidget(ids, build(c, s, false));
    }
}
