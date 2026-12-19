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
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

/**
 * A compass card that turns with the phone, with an arrow to the Moon and
 * marks where it rises and sets. The fixed marker at the top is the way the
 * phone is pointing. Without a heading the card is drawn north-up.
 */
public class CompassView extends View {

    private static final String[] POINTS = {"N", "E", "S", "W"};

    private final float dp;
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    private double heading = Double.NaN, moonAz = Double.NaN, moonAlt, riseAz = Double.NaN, setAz = Double.NaN;
    private int moonColor = 0xFFFFE9A8, riseColor = 0xFF81C784, setColor = 0xFFFFB74D;

    public CompassView(Context context) {
        this(context, null);
    }

    public CompassView(Context context, AttributeSet attrs) {
        super(context, attrs);
        dp = getResources().getDisplayMetrics().density;
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeCap(Paint.Cap.ROUND);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Typeface.DEFAULT_BOLD);
    }

    /** True heading of the phone in degrees, or NaN if unknown. */
    public void setHeading(double h) {
        heading = h;
        invalidate();
    }

    public void setMoon(double az, double alt, double riseAzimuth, double setAzimuth) {
        moonAz = az;
        moonAlt = alt;
        riseAz = riseAzimuth;
        setAz = setAzimuth;
        invalidate();
    }

    public double heading() {
        return heading;
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec);
        setMeasuredDimension(w, Math.min(w, Math.round(300 * dp)));
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float cx = w / 2, cy = h / 2 + 6 * dp;
        float r = Math.min(w, h) / 2 - 22 * dp;
        double up = Double.isNaN(heading) ? 0 : heading; // azimuth at the top of the card

        // phone direction marker (fixed, at the top)
        path.reset();
        path.moveTo(cx, cy - r - 4 * dp);
        path.lineTo(cx - 9 * dp, cy - r - 18 * dp);
        path.lineTo(cx + 9 * dp, cy - r - 18 * dp);
        path.close();
        fill.setColor(Double.isNaN(heading) ? 0x60FFFFFF : 0xFFECEFF1);
        c.drawPath(path, fill);

        fill.setColor(0xFF0E141B);
        c.drawCircle(cx, cy, r, fill);
        ring.setColor(0xFF455A64);
        ring.setStrokeWidth(2 * dp);
        c.drawCircle(cx, cy, r, ring);

        // ticks
        for (int az = 0; az < 360; az += 10) {
            float[] o = polar(cx, cy, r, az - up), i = polar(cx, cy, r - (az % 90 == 0 ? 14 : az % 30 == 0 ? 10 : 6) * dp, az - up);
            ring.setColor(az % 90 == 0 ? 0xFFECEFF1 : 0xFF78909C);
            ring.setStrokeWidth((az % 30 == 0 ? 2f : 1.2f) * dp);
            c.drawLine(o[0], o[1], i[0], i[1], ring);
        }
        for (int k = 0; k < 4; k++) {
            float[] p = polar(cx, cy, r - 28 * dp, k * 90 - up);
            text.setTextSize(17 * dp);
            text.setColor(k == 0 ? 0xFFFF5252 : 0xFFECEFF1);
            c.drawText(POINTS[k], p[0], p[1] + 6 * dp, text);
        }

        // rise and set marks on the rim
        if (!Double.isNaN(riseAz)) rimMark(c, cx, cy, r, riseAz - up, riseColor, "rise");
        if (!Double.isNaN(setAz)) rimMark(c, cx, cy, r, setAz - up, setColor, "set");

        if (Double.isNaN(moonAz)) return;
        boolean below = moonAlt < 0;
        int col = below ? 0xFF90A4AE : moonColor;
        // arrow from the centre to the Moon
        float ang = (float) (moonAz - up);
        c.save();
        c.rotate(ang, cx, cy);
        path.reset();
        float len = r - 44 * dp;
        path.moveTo(cx, cy - len);
        path.lineTo(cx - 13 * dp, cy - len + 26 * dp);
        path.lineTo(cx - 4.5f * dp, cy - len + 22 * dp);
        path.lineTo(cx - 4.5f * dp, cy + 14 * dp);
        path.lineTo(cx + 4.5f * dp, cy + 14 * dp);
        path.lineTo(cx + 4.5f * dp, cy - len + 22 * dp);
        path.lineTo(cx + 13 * dp, cy - len + 26 * dp);
        path.close();
        fill.setColor(col);
        c.drawPath(path, fill);
        c.restore();
        fill.setColor(0xFF0E141B);
        c.drawCircle(cx, cy, 7 * dp, fill);
        ring.setColor(col);
        ring.setStrokeWidth(2 * dp);
        c.drawCircle(cx, cy, 7 * dp, ring);
        // moon disc on the rim
        float[] m = polar(cx, cy, r, moonAz - up);
        fill.setColor(0xFF0E141B);
        c.drawCircle(m[0], m[1], 12 * dp, fill);
        fill.setColor(col);
        c.drawCircle(m[0], m[1], 9 * dp, fill);
        if (below) {
            ring.setColor(0xFF0E141B);
            ring.setStrokeWidth(2 * dp);
            c.drawLine(m[0] - 6 * dp, m[1] - 6 * dp, m[0] + 6 * dp, m[1] + 6 * dp, ring);
        }
    }

    private void rimMark(Canvas c, float cx, float cy, float r, double az, int color, String label) {
        float[] p = polar(cx, cy, r + 2 * dp, az);
        c.save();
        c.rotate((float) az, p[0], p[1]);
        path.reset();
        path.moveTo(p[0], p[1] + 10 * dp);
        path.lineTo(p[0] - 7 * dp, p[1] - 4 * dp);
        path.lineTo(p[0] + 7 * dp, p[1] - 4 * dp);
        path.close();
        fill.setColor(color);
        c.drawPath(path, fill);
        c.restore();
        float[] t = polar(cx, cy, r + 14 * dp, az);
        text.setTextSize(10 * dp);
        text.setColor(color);
        c.drawText(label, t[0], t[1] + 4 * dp, text);
    }

    private static float[] polar(float cx, float cy, float r, double azDeg) {
        double a = Math.toRadians(azDeg);
        return new float[]{(float) (cx + r * Math.sin(a)), (float) (cy - r * Math.cos(a))};
    }
}
