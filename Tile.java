package com.example.glassphone;

import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;

/** One control centre tile, drawn entirely on canvas with reusable objects. */
class Tile extends View {
    final Control cc;
    final String id;
    int w, h;
    private final Glass glass;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private final Path iconPath = new Path();
    private float downX, downY, value;
    private boolean dragging, moved;

    Tile(Control cc, String id, int w, int h) {
        super(cc.main);
        this.cc = cc; this.id = id; this.w = w; this.h = h;
        glass = new Glass(this, 28);
        setContentDescription(cc.label(id));
    }

    boolean slider() { return id.equals("bright") || id.equals("volume"); }
    float d(float v) { return v * Glass.density; }

    @Override protected void onSizeChanged(int W, int H, int oldW, int oldH) {
        super.onSizeChanged(W, H, oldW, oldH);
        // circles and capsules like iOS; only large blocks keep rounded corners
        glass.radiusDp = slider() || w == 1 || h == 1 ? 100 : 34;
        glass.setBounds(0, 0, W, H);
        clip.reset();
        float rad = Math.min(d(glass.radiusDp), Math.min(W, H) / 2f);
        clip.addRoundRect(0, 0, W, H, rad, rad, Path.Direction.CW);
    }

    @Override protected void onDraw(Canvas c) {
        int W = getWidth(), H = getHeight();
        if (W <= 0 || H <= 0) return;
        boolean on = cc.active(id);
        glass.overlay = on && !slider() && !id.equals("net") && !id.equals("media") ? 0xd9ffffff : 0;
        glass.draw(c);
        int ink = glass.overlay == 0 ? 0xffffffff
                : id.equals("rotate") ? 0xffe5484d : id.equals("dnd") ? 0xff5e5ce6 : 0xff1565d8;
        if (slider()) {
            value = dragging && !cc.editing ? value : cc.level(id);
            c.save();
            c.clipPath(clip);
            p.setStyle(Paint.Style.FILL);
            p.setShader(null);
            p.setColor(0xe6ffffff);
            if (h > w) c.drawRect(0, H * (1 - value), W, H, p); else c.drawRect(0, 0, W * value, H, p);
            c.restore();
            boolean covered = h > w ? value > .2f : value > .5f / w;
            icon(c, id, h > w ? W / 2f : d(36), h > w ? H - d(34) : H / 2f, d(12), covered ? (id.equals("bright") ? 0xfff5b800 : 0xff17aee8) : 0xffffffff);
        } else if (id.equals("net")) {
            String[] k = {"airplane", "data", "wifi", "bt"};
            for (int i = 0; i < 4; i++) {
                float x = W * (i % 2 == 0 ? .29f : .71f), y = H * (i < 2 ? .29f : .71f);
                p.setStyle(Paint.Style.FILL);
                p.setShader(null);
                p.setColor(!cc.active(k[i]) ? 0x40ffffff : i == 0 ? 0xffff9500 : i == 1 ? 0xff34c759 : 0xff2484ff);
                c.drawCircle(x, y, Math.min(W, H) * .17f, p);
                icon(c, k[i], x, y, Math.min(W, H) * .085f, 0xffffffff);
            }
        } else if (id.equals("media")) {
            text(c, "Media", W / 2f, H * .28f, 14, 0xffffffff);
            String[] k = {"prev", "play", "next"};
            for (int i = 0; i < 3; i++) icon(c, k[i], W * (.22f + .28f * i), H * (h > 1 ? .64f : .66f), d(11), 0xffffffff);
        } else {
            boolean wide = w > 1;
            float ix = wide ? d(36) : W / 2f;
            icon(c, id, ix, H / 2f, d(13), ink);
            if (wide) {
                p.setTextAlign(Paint.Align.LEFT);
                text(c, cc.label(id), d(62), H / 2f + d(5), 13, ink);
            }
        }
        if (cc.editing) {
            p.setStyle(Paint.Style.FILL);
            p.setShader(null);
            p.setColor(0xffe5484d);
            c.drawCircle(d(13), d(13), d(11), p);
            p.setColor(0xffffffff);
            c.drawRect(d(7), d(12), d(19), d(14), p);
            p.setColor(0xf2ffffff);
            c.drawCircle(W - d(13), H - d(13), d(11), p);
            p.setTextAlign(Paint.Align.CENTER);
            text(c, "\u2921", W - d(13), H - d(8), 15, 0xff222222);
        }
    }

    private void text(Canvas c, String s, float x, float y, float sp, int color) {
        if (x == getWidth() / 2f || x > getWidth() - d(20)) p.setTextAlign(Paint.Align.CENTER);
        p.setStyle(Paint.Style.FILL);
        p.setShader(null);
        p.setColor(color);
        p.setTextSize(d(sp));
        c.drawText(s, x, y, p);
        p.setTextAlign(Paint.Align.LEFT);
    }

    private void icon(Canvas c, String k, float x, float y, float s, int color) {
        p.setShader(null);
        p.setColor(color);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStyle(Paint.Style.STROKE);
        c.save();
        c.translate(x, y);
        c.scale(s / 10, s / 10);
        p.setStrokeWidth(1.8f);
        iconPath.reset();
        switch (k) {
            case "wifi":
                for (int r = 5; r <= 13; r += 4) c.drawArc(-r, 6 - r, r, 6 + r, 225, 90, false, p);
                c.drawPoint(0, 6, p);
                break;
            case "bt":
                line(iconPath, -5, -5, 5, 5, 0, 10, 0, -10, 5, -5, -5, 5);
                c.drawPath(iconPath, p);
                break;
            case "data":
                for (int i = 0; i < 4; i++) c.drawLine(-8 + i * 5.3f, 8, -8 + i * 5.3f, 4 - i * 4, p);
                break;
            case "airplane":
                line(iconPath, 0, -10, 2, -3, 10, 2, 10, 4, 2, 2, 1, 7, 4, 9, -4, 9, -1, 7, -2, 2, -10, 4, -10, 2, -2, -3, 0, -10);
                p.setStyle(Paint.Style.FILL);
                c.drawPath(iconPath, p);
                break;
            case "torch":
                line(iconPath, -5, -10, 5, -10, 5, -6, 3, -3, 3, 10, -3, 10, -3, -3, -5, -6, -5, -10);
                c.drawPath(iconPath, p);
                c.drawPoint(0, 1, p);
                break;
            case "rotate":
                c.drawRoundRect(-4, 0, 4, 8, 1, 1, p);
                c.drawArc(-4, -6, 4, 4, 180, 180, false, p);
                c.drawArc(-10, -10, 10, 10, 30, 300, false, p);
                break;
            case "dnd":
                iconPath.addArc(-9, -9, 9, 9, 325, 270);
                iconPath.quadTo(-2, 4, 7.4f, -5.2f);
                c.drawPath(iconPath, p);
                break;
            case "ringer":
                line(iconPath, -8, 5, 8, 5, 6, 2, 6, -3, 3, -8, -3, -8, -6, -3, -6, 2, -8, 5);
                c.drawPath(iconPath, p);
                c.drawLine(-2, 9, 2, 9, p);
                if (cc.active("ringer")) c.drawLine(-9, -9, 9, 9, p);
                break;
            case "bright":
                c.drawCircle(0, 0, 4, p);
                for (int i = 0; i < 8; i++) { c.drawLine(0, -7, 0, -10, p); c.rotate(45); }
                break;
            case "volume":
                line(iconPath, -9, -3, -5, -3, 0, -8, 0, 8, -5, 3, -9, 3, -9, -3);
                c.drawPath(iconPath, p);
                c.drawArc(-5, -5, 5, 5, -45, 90, false, p);
                c.drawArc(-9, -9, 9, 9, -45, 90, false, p);
                break;
            case "camera":
                c.drawRoundRect(-10, -6, 10, 8, 3, 3, p);
                c.drawCircle(0, 1, 4, p);
                c.drawLine(-4, -9, 4, -9, p);
                break;
            case "calc":
                c.drawRoundRect(-7, -10, 7, 10, 2, 2, p);
                c.drawLine(-3, -5, 3, -5, p);
                for (int i = -3; i <= 3; i += 3) for (int j = 0; j <= 5; j += 5) c.drawPoint(i, j, p);
                break;
            case "clock":
                c.drawCircle(0, 0, 9, p);
                line(iconPath, 0, -5, 0, 0, 4, 2);
                c.drawPath(iconPath, p);
                break;
            case "saver":
                c.drawRoundRect(-6, -7, 6, 10, 2, 2, p);
                c.drawLine(-2, -10, 2, -10, p);
                c.drawLine(-3, 2, 3, 2, p);
                c.drawLine(0, -1, 0, 5, p);
                break;
            case "settings":
                c.drawCircle(0, 0, 3, p);
                c.drawCircle(0, 0, 7, p);
                for (int i = 0; i < 8; i++) { c.drawLine(0, -7, 0, -10, p); c.rotate(45); }
                break;
            case "play": case "prev": case "next":
                p.setStyle(Paint.Style.FILL);
                if (k.equals("prev")) c.scale(-1, 1);
                line(iconPath, -7, -7, 2, 0, -7, 7, -7, -7);
                c.drawPath(iconPath, p);
                if (k.equals("play")) { c.drawRect(3, -7, 5, 7, p); c.drawRect(8, -7, 10, 7, p); }
                else c.drawRect(5, -7, 8, 7, p);
                break;
        }
        c.restore();
    }

    private static void line(Path a, float... v) {
        a.moveTo(v[0], v[1]);
        for (int i = 2; i < v.length; i += 2) a.lineTo(v[i], v[i + 1]);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getRawX(); downY = e.getRawY(); moved = false; dragging = true;
                if (cc.editing || slider()) getParent().requestDisallowInterceptTouchEvent(true);
                if (slider()) { value = cc.level(id); cc.sliderHeld = !cc.editing; }
                if (!cc.editing) animate().scaleX(.96f).scaleY(.96f).setDuration(90);
                return true;
            case MotionEvent.ACTION_MOVE:
                float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                if (Math.hypot(dx, dy) > d(10)) moved = true;
                if (cc.editing && moved) { setTranslationX(dx); setTranslationY(dy); setElevation(d(8)); }
                else if (slider() && moved && getWidth() > 0 && getHeight() > 0) {
                    float v = h > w ? 1 - y / getHeight() : x / getWidth();
                    value = Math.max(0, Math.min(1, v));
                    if (!cc.setLevel(id, value)) dragging = false;
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
                dragging = false;
                animate().scaleX(1).scaleY(1).setDuration(90);
                if (cc.editing) {
                    if (moved) cc.drop(this, getLeft() + getTranslationX() + getWidth() / 2f, getTop() + getTranslationY() + getHeight() / 2f);
                    else if (x < d(34) && y < d(34)) cc.remove(this);
                    else if (x > getWidth() - d(34) && y > getHeight() - d(34)) cc.resize(this);
                } else if (!moved && !slider()) {
                    String k = id;
                    if (id.equals("net")) k = y < getHeight() / 2f ? (x < getWidth() / 2f ? "airplane" : "data") : (x < getWidth() / 2f ? "wifi" : "bt");
                    if (id.equals("media")) k = x < getWidth() * .36f ? "prev" : x < getWidth() * .64f ? "play" : "next";
                    performClick();
                    cc.tap(k);
                }
                invalidate();
                return true;
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                setTranslationX(0); setTranslationY(0);
                animate().scaleX(1).scaleY(1).setDuration(90);
                return true; 
        }
        return true;
    }
}
