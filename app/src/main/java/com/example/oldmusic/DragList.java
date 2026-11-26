package com.example.oldmusic;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;
import android.widget.ListView;

// ListView that lets a row's drag handle pick the row up like YouTube's reorder:
// the row floats under your finger, then settles into its slot when you let go.
class DragList extends ListView {
    interface Drag { void move(float y); void end(); }
    boolean dragging; Drag cb;
    Bitmap ghost; float ghostY, grab, liftK;
    Paint gp = new Paint(Paint.ANTI_ALIAS_FLAG), sp = new Paint(Paint.ANTI_ALIAS_FLAG); RectF rf = new RectF();

    DragList(Context c) { super(c); sp.setColor(0xFF000000); }

    void lift(View row, float touchY) {
        if (row == null || row.getWidth() == 0) return;
        ghost = Bitmap.createBitmap(row.getWidth(), row.getHeight(), Bitmap.Config.ARGB_8888);
        row.draw(new Canvas(ghost));
        ghostY = row.getTop(); grab = touchY - row.getTop(); liftK = 0f;
        ValueAnimator a = ValueAnimator.ofFloat(0f, 1f); a.setDuration(140);
        a.addUpdateListener(v -> { liftK = (Float) v.getAnimatedValue(); invalidate(); });
        a.start();
    }

    void follow(float y) {
        if (ghost == null) return;
        ghostY = Math.max(0, Math.min(getHeight() - ghost.getHeight(), y - grab)); invalidate();
    }

    void drop(final float slotTop, final Runnable done) {
        if (ghost == null) { done.run(); return; }
        final float from = ghostY, k0 = liftK;
        ValueAnimator a = ValueAnimator.ofFloat(0f, 1f); a.setDuration(170);
        a.addUpdateListener(v -> { float f = (Float) v.getAnimatedValue(); ghostY = from + (slotTop - from) * f; liftK = k0 * (1 - f); invalidate(); });
        a.addListener(new AnimatorListenerAdapter() { @Override public void onAnimationEnd(Animator x) { ghost = null; invalidate(); done.run(); } });
        a.start();
    }

    @Override protected void dispatchDraw(Canvas c) {
        super.dispatchDraw(c);
        if (ghost == null) return;
        float w = ghost.getWidth(), h = ghost.getHeight(), dn = getResources().getDisplayMetrics().density, pad = 16 * dn;
        c.save();
        c.scale(1f + .03f * liftK, 1f + .03f * liftK, w / 2f, ghostY + h / 2f);
        for (int i = 4; i >= 1; i--) { // soft shadow made of a few see-through layers
            float g = i * 3 * dn * liftK; sp.setAlpha((int) (24 * liftK));
            rf.set(pad - g, ghostY + 3 * dn, w - pad + g, ghostY + h - 3 * dn + g * 1.5f); c.drawRoundRect(rf, 12 * dn + g, 12 * dn + g, sp);
        }
        c.drawBitmap(ghost, 0, ghostY, gp);
        c.restore();
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN && dragging) { dragging = false; if (cb != null) cb.end(); }
        if (dragging && a == MotionEvent.ACTION_MOVE) return true;
        return super.onInterceptTouchEvent(e);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (!dragging) return super.onTouchEvent(e);
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_MOVE && cb != null) cb.move(e.getY());
        else if ((a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) && cb != null) cb.end();
        return true;
    }
}
