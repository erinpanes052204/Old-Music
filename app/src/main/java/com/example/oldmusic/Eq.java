package com.example.oldmusic;

import android.content.Context;
import android.graphics.*;
import android.view.View;

// Three little dancing bars shown in the mini player while music plays.
class Eq extends View {
    boolean on; Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); RectF rf = new RectF();
    Eq(Context c) { super(c); }
    void set(boolean o, int color) { on = o; p.setColor(color); invalidate(); }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), bw = w / 5f;
        long t = System.currentTimeMillis();
        for (int i = 0; i < 3; i++) {
            float k = on ? 0.35f + 0.65f * (float) Math.abs(Math.sin(t / 260.0 + i * 1.7)) : 0.3f;
            rf.set(i * 2 * bw, h * (1 - k), i * 2 * bw + bw, h); c.drawRoundRect(rf, bw / 2, bw / 2, p);
        }
        if (on) postInvalidateDelayed(90);
    }
}
