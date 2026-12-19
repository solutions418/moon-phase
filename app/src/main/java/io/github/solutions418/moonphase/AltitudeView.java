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
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

/** Side view of the sky: the horizon, a 0-90 degree arc, and a line up (or down) to the Moon. */
public class AltitudeView extends View {

    private final float dp;
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dash = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private double altitude = Double.NaN;

    public AltitudeView(Context context) {
        this(context, null);
    }

    public AltitudeView(Context context, AttributeSet attrs) {
        super(context, attrs);
        dp = getResources().getDisplayMetrics().density;
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        dash.set(line);
        dash.setPathEffect(new DashPathEffect(new float[]{5 * dp, 5 * dp}, 0));
        text.setTypeface(Typeface.DEFAULT_BOLD);
    }

    public void setAltitude(double alt) {
        altitude = alt;
        invalidate();
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec);
        setMeasuredDimension(w, Math.round(170 * dp));
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float ox = 40 * dp, oy = h * 0.74f;            // ground under the observer
        float eyeY = oy - 15 * dp;
        float r = Math.min(w - ox - 56 * dp, eyeY - 26 * dp);
        // ground
        fill.setColor(0xFF1E2A22);
        c.drawRect(0, oy, w, h, fill);
        line.setColor(0xFF607D8B);
        line.setStrokeWidth(1.5f * dp);
        c.drawLine(0, oy, w, oy, line);
        // altitude arc and ticks, centred on the eye
        oval.set(ox - r, eyeY - r, ox + r, eyeY + r);
        dash.setColor(0xFF455A64);
        dash.setStrokeWidth(1.5f * dp);
        c.drawArc(oval, -90, 90, false, dash);
        text.setTextSize(10 * dp);
        text.setColor(0xFF90A4AE);
        for (int a = 0; a <= 90; a += 30) {
            double t = Math.toRadians(a);
            float x1 = (float) (ox + r * Math.cos(t)), y1 = (float) (eyeY - r * Math.sin(t));
            float x2 = (float) (ox + (r + 6 * dp) * Math.cos(t)), y2 = (float) (eyeY - (r + 6 * dp) * Math.sin(t));
            c.drawLine(x1, y1, x2, y2, line);
            float tx = (float) (ox + (r + 10 * dp) * Math.cos(t)), ty = (float) (eyeY - (r + 10 * dp) * Math.sin(t));
            text.setTextAlign(a == 90 ? Paint.Align.CENTER : Paint.Align.LEFT);
            c.drawText(a + "°", tx, a == 90 ? ty - 2 * dp : ty + 4 * dp, text);
        }
        // observer
        fill.setColor(0xFFB0BEC5);
        c.drawCircle(ox, eyeY, 4 * dp, fill);
        line.setColor(0xFFB0BEC5);
        line.setStrokeWidth(2.5f * dp);
        c.drawLine(ox, eyeY + 4 * dp, ox, oy, line);
        if (Double.isNaN(altitude)) return;
        double t = Math.toRadians(altitude);
        float mx = (float) (ox + r * 0.82f * Math.cos(t)), my = (float) (eyeY - r * 0.82f * Math.sin(t));
        boolean below = altitude < 0;
        int col = below ? 0xFF90A4AE : 0xFFFFE9A8;
        Paint p = below ? dash : line;
        p.setColor(col);
        p.setStrokeWidth(2.5f * dp);
        c.drawLine(ox, eyeY, mx, my, p);
        // angle arc at the eye
        line.setColor(col);
        line.setStrokeWidth(1.5f * dp);
        oval.set(ox - 26 * dp, eyeY - 26 * dp, ox + 26 * dp, eyeY + 26 * dp);
        c.drawArc(oval, 0, (float) -altitude, false, line);
        fill.setColor(col);
        c.drawCircle(mx, my, 9 * dp, fill);
        text.setTextAlign(Paint.Align.LEFT);
        text.setTextSize(14 * dp);
        text.setColor(col);
        String s = Math.round(Math.abs(altitude)) + "°" + (below ? " " + getContext().getString(R.string.below_horizon) : "");
        float tx = Math.min(mx + 14 * dp, w - text.measureText(s) - 4 * dp);
        c.drawText(s, tx, my + 5 * dp, text);
    }
}
