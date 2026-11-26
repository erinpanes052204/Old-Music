package com.example.oldmusic;

import android.content.Context;
import android.graphics.*;
import android.view.View;

// 0 play 1 pause 2 prev 3 next 4 songs 5 albums 6 search 7 settings 8 shuffle 9 repeat
class Ico extends View {
    int type, color = 0xFF000000;
    Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    Path pa = new Path(), pb = new Path(), pt = new Path(); RectF rf = new RectF(); // reused every draw
    RectF rect(float l, float t, float r, float b) { rf.set(l, t, r, b); return rf; }
    Ico(Context c, int t) { super(c); type = t; }
    void set(int t, int c) { type = t; color = c; invalidate(); }

    void tri(Canvas c, float ax, float ay, float bx, float by, float cx, float cy) {
        pt.reset(); pt.moveTo(ax, ay); pt.lineTo(bx, by); pt.lineTo(cx, cy); pt.close();
        p.setStyle(Paint.Style.FILL); c.drawPath(pt, p);
    }

    @Override protected void onDraw(Canvas c) {
        float x = getWidth() / 2f, y = getHeight() / 2f, u = Math.min(x, y);
        p.setColor(color); p.setStyle(Paint.Style.FILL); p.setStrokeWidth(u * .14f);
        p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
        Path a = pa, b = pb; a.reset(); b.reset();
        switch (type) {
            case 0: tri(c, x - u * .3f, y - u * .5f, x + u * .5f, y, x - u * .3f, y + u * .5f); break;
            case 1: c.drawRect(x - u * .4f, y - u * .5f, x - u * .12f, y + u * .5f, p); c.drawRect(x + u * .12f, y - u * .5f, x + u * .4f, y + u * .5f, p); break;
            case 2: c.drawRect(x - u * .5f, y - u * .45f, x - u * .36f, y + u * .45f, p); tri(c, x + u * .5f, y - u * .45f, x - u * .26f, y, x + u * .5f, y + u * .45f); break;
            case 3: c.drawRect(x + u * .36f, y - u * .45f, x + u * .5f, y + u * .45f, p); tri(c, x - u * .5f, y - u * .45f, x + u * .26f, y, x - u * .5f, y + u * .45f); break;
            case 4:
                c.drawCircle(x - u * .22f, y + u * .38f, u * .24f, p);
                c.drawRect(x - u * .02f, y - u * .55f, x + u * .12f, y + u * .38f, p);
                c.drawRect(x - u * .02f, y - u * .55f, x + u * .5f, y - u * .32f, p); break;
            case 5: {
                float s = u * .4f, g = u * .06f;
                for (int i = 0; i < 2; i++) for (int j = 0; j < 2; j++) {
                    float l = x + (i == 0 ? -g - s : g), t = y + (j == 0 ? -g - s : g);
                    c.drawRoundRect(rect(l, t, l + s, t + s), u * .08f, u * .08f, p);
                } break; }
            case 6:
                p.setStyle(Paint.Style.STROKE); c.drawCircle(x - u * .12f, y - u * .12f, u * .36f, p);
                c.drawLine(x + u * .15f, y + u * .15f, x + u * .5f, y + u * .5f, p); break;
            case 7:
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(u * .2f); c.drawCircle(x, y, u * .34f, p); p.setStyle(Paint.Style.FILL);
                for (int i = 0; i < 8; i++) { c.save(); c.rotate(i * 45, x, y); c.drawRect(x - u * .1f, y - u * .62f, x + u * .1f, y - u * .36f, p); c.restore(); }
                break;
            case 8:
                a.moveTo(x - u * .5f, y - u * .3f); a.lineTo(x - u * .1f, y - u * .3f); a.lineTo(x + u * .1f, y + u * .3f); a.lineTo(x + u * .3f, y + u * .3f);
                b.moveTo(x - u * .5f, y + u * .3f); b.lineTo(x - u * .1f, y + u * .3f); b.lineTo(x + u * .1f, y - u * .3f); b.lineTo(x + u * .3f, y - u * .3f);
                p.setStyle(Paint.Style.STROKE); c.drawPath(a, p); c.drawPath(b, p);
                tri(c, x + u * .3f, y + u * .12f, x + u * .55f, y + u * .3f, x + u * .3f, y + u * .48f);
                tri(c, x + u * .3f, y - u * .48f, x + u * .55f, y - u * .3f, x + u * .3f, y - u * .12f); break;
            case 10:
                for (int i = -1; i <= 1; i++) c.drawRoundRect(rect(x - u * .5f, y + i * u * .36f - u * .08f, x + u * .5f, y + i * u * .36f + u * .08f), u * .08f, u * .08f, p);
                break;
            case 9:
                p.setStyle(Paint.Style.STROKE); c.drawRoundRect(rect(x - u * .5f, y - u * .3f, x + u * .5f, y + u * .3f), u * .2f, u * .2f, p);
                tri(c, x + u * .05f, y - u * .5f, x + u * .3f, y - u * .3f, x + u * .05f, y - u * .1f);
                tri(c, x - u * .05f, y + u * .1f, x - u * .3f, y + u * .3f, x - u * .05f, y + u * .5f); break;
        }
    }
}
