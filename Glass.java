package com.example.glassphone;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.View;

/** Lightweight frosted glass tuned for Android 12 and MIUI (no per-frame mesh or allocations). */
class Glass extends Drawable {
    static Bitmap backdrop;
    static int screenW, screenH, tint = 0x40101828;
    static float bend = 1f, density = 3f;

    private final View host;
    private final float radiusDp;
    int overlay;
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int[] at = new int[2];
    private final RectF rect = new RectF();
    private final Matrix shaderMatrix = new Matrix();
    private BitmapShader shader;
    private Bitmap shaderSource;
    private LinearGradient sheenShader;
    private LinearGradient rimShader;
    private float radius;
    private float cachedBend = -1f;
    private float strokeWidth;

    Glass(View host, float radiusDp) {
        this.host = host;
        this.radiusDp = radiusDp;
        strokePaint.setStyle(Paint.Style.STROKE);
    }

    private static int clamp255(int v) {
        return v < 0 ? 0 : (v > 255 ? 255 : v);
    }

    private void rebuildShaders() {
        cachedBend = bend;
        // Map Refraction (0.0 .. 1.6) to bevel sheen and rim highlight intensity cleanly
        float f = Math.max(0f, Math.min(1.6f, bend));
        strokeWidth = (0.9f + 0.55f * f) * density;
        strokePaint.setStrokeWidth(strokeWidth);

        int topSheen = clamp255(Math.round(28 + 30 * f));
        int botSheen = clamp255(Math.round(10 + 12 * f));
        sheenShader = new LinearGradient(
                rect.left, rect.top, rect.left, rect.bottom,
                new int[]{(topSheen << 24) | 0x00ffffff, 0x00ffffff, (botSheen << 24) | 0x00ffffff},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);

        int rimStart = clamp255(Math.round(130 + 68 * f));
        int rimMid = clamp255(Math.round(22 + 16 * f));
        int rimEnd = clamp255(Math.round(90 + 55 * f));
        rimShader = new LinearGradient(
                rect.left, rect.top, rect.right, rect.bottom,
                new int[]{(rimStart << 24) | 0x00ffffff, (rimMid << 24) | 0x00ffffff,
                        (rimMid << 24) | 0x00ffffff, (rimEnd << 24) | 0x00ffffff},
                new float[]{0f, 0.35f, 0.65f, 1f}, Shader.TileMode.CLAMP);
        strokePaint.setShader(rimShader);
    }

    @Override protected void onBoundsChange(Rect b) {
        rect.set(b);
        radius = Math.min(radiusDp * density, Math.min(b.width(), b.height()) / 2f);
        if (!rect.isEmpty()) rebuildShaders();
    }

    @Override public void draw(Canvas c) {
        if (rect.isEmpty()) return;
        if (cachedBend != bend || sheenShader == null || rimShader == null) rebuildShaders();

        if (backdrop != null && !backdrop.isRecycled()) {
            if (shaderSource != backdrop) {
                shaderSource = backdrop;
                shader = new BitmapShader(backdrop, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                bgPaint.setShader(shader);
            }
            host.getLocationInWindow(at);
            float sx = screenW / (float) backdrop.getWidth();
            float sy = screenH / (float) backdrop.getHeight();
            shaderMatrix.setScale(sx, sy);
            shaderMatrix.postTranslate(-at[0], -at[1]);
            shader.setLocalMatrix(shaderMatrix);
            c.drawRoundRect(rect, radius, radius, bgPaint);
        }

        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        paint.setColor(tint);
        c.drawRoundRect(rect, radius, radius, paint);

        if (overlay != 0) {
            paint.setColor(overlay);
            c.drawRoundRect(rect, radius, radius, paint);
        }

        paint.setShader(sheenShader);
        c.drawRoundRect(rect, radius, radius, paint);

        float h = strokeWidth * 0.5f;
        float rInner = Math.max(0f, radius - h);
        c.drawRoundRect(rect.left + h, rect.top + h, rect.right - h, rect.bottom - h, rInner, rInner, strokePaint);
    }

    /** Downscaled (1/10) and O(1) sliding-window box-blurred copy of the wallpaper. */
    static Bitmap blur(Bitmap wall, int w, int h, int radius) {
        int targetW = Math.max(1, w / 10);
        int targetH = Math.max(1, h / 10);
        Bitmap out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888);
        float s = Math.max(out.getWidth() / (float) wall.getWidth(), out.getHeight() / (float) wall.getHeight());
        Matrix m = new Matrix();
        m.setScale(s, s);
        m.postTranslate((out.getWidth() - wall.getWidth() * s) / 2f, (out.getHeight() - wall.getHeight() * s) / 2f);
        new Canvas(out).drawBitmap(wall, m, new Paint(Paint.FILTER_BITMAP_FLAG));
        if (radius < 1) return out;
        int W = out.getWidth(), H = out.getHeight();
        int[] a = new int[W * H], b = new int[W * H];
        out.getPixels(a, 0, W, 0, 0, W, H);
        int passes = radius > 4 ? 3 : 2;
        for (int pass = 0; pass < passes; pass++) {
            box(a, b, W, H, 1, W, radius);
            box(b, a, H, W, W, 1, radius);
        }
        out.setPixels(a, 0, W, 0, 0, W, H);
        return out;
    }

    private static void box(int[] in, int[] out, int len, int lines, int step, int lineStep, int r) {
        int hi = Math.min(len - 1, r);
        for (int l = 0; l < lines; l++) {
            int base = l * lineStep;
            int red = 0, green = 0, blue = 0, n = 0;
            for (int k = 0; k <= hi; k++, n++) {
                int p = in[base + k * step];
                red += (p >> 16) & 255;
                green += (p >> 8) & 255;
                blue += p & 255;
            }
            for (int i = 0; i < len; i++) {
                out[base + i * step] = 0xff000000 | ((red / n) << 16) | ((green / n) << 8) | (blue / n);
                int addIdx = i + 1 + r;
                if (addIdx < len) {
                    int p = in[base + addIdx * step];
                    red += (p >> 16) & 255;
                    green += (p >> 8) & 255;
                    blue += p & 255;
                    n++;
                }
                int remIdx = i - r;
                if (remIdx >= 0) {
                    int p = in[base + remIdx * step];
                    red -= (p >> 16) & 255;
                    green -= (p >> 8) & 255;
                    blue -= p & 255;
                    n--;
                }
            }
        }
    }

    @Override public void setAlpha(int a) { }
    @Override public void setColorFilter(ColorFilter f) { }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
