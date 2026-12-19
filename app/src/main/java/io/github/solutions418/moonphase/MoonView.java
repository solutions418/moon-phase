/*
 * Moon Phase - a moon phase and position app for Android.
 * Copyright (C) 2026 Mike Howell
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package io.github.solutions418.moonphase;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.View;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The Moon with its current phase, turned to match the sky. Rendering runs off the UI thread. */
public class MoonView extends View {

    private static final ExecutorService RENDER = Executors.newSingleThreadExecutor();

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF dst = new RectF();
    private Bitmap bitmap;
    private double phaseAngle = Double.NaN, limbAngle, rotation;
    private double renderedPhase = Double.NaN, renderedLimb;
    private int renderedSize;
    private boolean pending;
    private double illumination = 1;
    private long glowKey;

    /** Draw synchronously (for off-device tests, where background threads aren't idled). */
    static boolean synchronous;

    public MoonView(Context context) {
        this(context, null);
    }

    public MoonView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    /**
     * @param phaseAngle deg, 0 = full
     * @param limbAngle  bright limb position angle, deg east of north
     * @param rotation   clockwise turn of the north-up picture, deg
     */
    public void setMoon(double phaseAngle, double limbAngle, double rotation, double illumination) {
        this.phaseAngle = phaseAngle;
        this.limbAngle = limbAngle;
        this.rotation = rotation;
        this.illumination = illumination;
        maybeRender();
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        maybeRender();
    }

    private int targetSize() {
        return Math.min(900, Math.round(Math.min(getWidth(), getHeight()) * 0.86f));
    }

    private void maybeRender() {
        int size = targetSize();
        if (size <= 0 || Double.isNaN(phaseAngle)) return;
        boolean stale = bitmap == null || size != renderedSize
                || Math.abs(phaseAngle - renderedPhase) > 0.3
                || Math.abs(MoonCalc.wrap180(limbAngle - renderedLimb)) > 0.5;
        if (!stale || pending) return;
        final double p = phaseAngle, l = limbAngle;
        if (synchronous) {
            setBitmap(MoonRenderer.render(size, p, l, 0.05), size, p, l);
            return;
        }
        pending = true;
        RENDER.execute(() -> {
            Bitmap b = MoonRenderer.render(size, p, l, 0.05);
            main.post(() -> {
                pending = false;
                setBitmap(b, size, p, l);
                maybeRender(); // values may have moved on meanwhile
            });
        });
    }

    private void setBitmap(Bitmap b, int size, double p, double l) {
        bitmap = b;
        renderedSize = size;
        renderedPhase = p;
        renderedLimb = l;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        float r = targetSize() / 2f;
        if (r <= 0) return;
        // faint halo, stronger the fuller the Moon
        int a = (int) (20 + 50 * illumination);
        long key = ((long) a << 40) ^ ((long) Float.floatToIntBits(r) << 8) ^ Float.floatToIntBits(cx + cy * 7);
        if (key != glowKey) {
            glowKey = key;
            glow.setShader(new RadialGradient(cx, cy, r * 1.16f,
                    new int[]{(a << 24) | 0xFFF3D0, (a << 24) | 0xFFF3D0, 0x00FFF3D0},
                    new float[]{0, 0.84f, 1}, Shader.TileMode.CLAMP));
        }
        c.drawCircle(cx, cy, r * 1.16f, glow);
        if (bitmap == null) return;
        c.save();
        c.rotate((float) rotation, cx, cy);
        dst.set(cx - r, cy - r, cx + r, cy + r);
        c.drawBitmap(bitmap, null, dst, bmpPaint);
        c.restore();
    }
}
