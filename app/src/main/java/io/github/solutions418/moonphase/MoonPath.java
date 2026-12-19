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

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * The Moon's path across the sky between two times, as unit vectors in a
 * true-north East/North/Up frame. Only the part above the horizon is kept.
 */
public final class MoonPath {

    /** A whole-hour position of the Moon (local clock time). */
    public static final class HourMark {
        public final int hour;
        public final long time;
        public final float x, y, z;

        HourMark(int hour, long time, double az, double alt) {
            this.hour = hour;
            this.time = time;
            float[] v = enu(az, alt);
            x = v[0];
            y = v[1];
            z = v[2];
        }
    }

    /** Where the path meets the horizon. */
    public static final class Crossing {
        public final long time;
        public final boolean rising;
        public final double azimuth;
        public final float x, y, z;

        Crossing(long time, boolean rising, double az) {
            this.time = time;
            this.rising = rising;
            this.azimuth = az;
            float[] v = enu(az, 0);
            x = v[0];
            y = v[1];
            z = v[2];
        }
    }

    public static final long SAMPLE_MS = 5 * 60000L;

    public final long start, end;
    /** Above-horizon stretches, each a flat array of x,y,z triples. */
    public final List<float[]> segments = new ArrayList<>();
    public final List<HourMark> hours = new ArrayList<>();
    public final List<Crossing> crossings = new ArrayList<>();

    public MoonPath(long start, long end, ZoneId zone, double lat, double lon, double heightM) {
        this.start = start;
        this.end = end;
        List<Float> cur = null;
        double[] prev = null;
        long prevT = start;
        for (long t = start; ; t = Math.min(t + SAMPLE_MS, end)) {
            MoonCalc.State s = MoonCalc.state(t, lat, lon, heightM);
            double[] p = {s.azimuth, s.altitude};
            boolean up = p[1] >= 0;
            if (prev != null && (prev[1] >= 0) != up) {
                // add the horizon crossing so segments end on the horizon
                double f = prev[1] / (prev[1] - p[1]);
                double az = interpAz(prev[0], p[0], f);
                if (cur == null) cur = new ArrayList<>();
                add(cur, enu(az, 0));
                crossings.add(new Crossing(prevT + Math.round((t - prevT) * f), up, az));
                if (!up) {
                    segments.add(toArray(cur));
                    cur = null;
                }
            }
            if (up) {
                if (cur == null) cur = new ArrayList<>();
                add(cur, enu(p[0], p[1]));
            }
            prev = p;
            prevT = t;
            if (t >= end) break;
        }
        if (cur != null && cur.size() >= 6) segments.add(toArray(cur));

        ZonedDateTime h = Instant.ofEpochMilli(start).atZone(zone).truncatedTo(ChronoUnit.HOURS);
        while (true) {
            long t = h.toInstant().toEpochMilli();
            if (t > end) break;
            if (t >= start) {
                MoonCalc.State s = MoonCalc.state(t, lat, lon, heightM);
                if (s.altitude >= 0) hours.add(new HourMark(h.getHour(), t, s.azimuth, s.altitude));
            }
            h = h.plusHours(1);
        }
    }

    /** Unit vector (east, north, up) for a true azimuth/altitude in degrees. */
    public static float[] enu(double azDeg, double altDeg) {
        double az = Math.toRadians(azDeg), alt = Math.toRadians(altDeg);
        double c = Math.cos(alt);
        return new float[]{(float) (Math.sin(az) * c), (float) (Math.cos(az) * c), (float) Math.sin(alt)};
    }

    private static double interpAz(double a, double b, double f) {
        double d = ((b - a + 540) % 360) - 180;
        return MoonCalc.mod360(a + d * f);
    }

    private static void add(List<Float> l, float[] v) {
        l.add(v[0]);
        l.add(v[1]);
        l.add(v[2]);
    }

    private static float[] toArray(List<Float> l) {
        float[] a = new float[l.size()];
        for (int i = 0; i < a.length; i++) a[i] = l.get(i);
        return a;
    }
}
