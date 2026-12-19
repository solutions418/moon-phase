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

import android.graphics.Bitmap;

import java.util.Random;

/**
 * Draws the Moon's near side with its current phase. The surface is drawn by
 * the app itself (no photo): the main maria, bright ray craters and a field of
 * smaller craters at their real selenographic positions, so the familiar
 * "face" is recognisable.
 *
 * The picture is drawn with celestial north up and east to the left, the way
 * the Moon looks to the naked eye from the northern hemisphere. The caller
 * rotates it to match the sky.
 */
public final class MoonRenderer {

    private MoonRenderer() {}

    // Maria as soft discs: selenographic longitude, latitude, radius (deg), darkness 0..1.
    private static final float[][] MARIA = {
            // Oceanus Procellarum
            {-57, 20, 20, 0.85f}, {-48, 6, 14, 0.8f}, {-64, 36, 11, 0.75f}, {-68, 5, 12, 0.75f},
            {-40, 30, 10, 0.8f}, {-55, -5, 9, 0.7f},
            {-16, 33, 17, 0.95f},  // Imbrium
            {-31, 44, 5, 0.75f},   // Sinus Iridum
            {17, 28, 10, 1f},      // Serenitatis
            {31, 8, 11, 0.95f}, {22, 3, 6, 0.85f}, // Tranquillitatis
            {59, 17, 7, 1f},       // Crisium
            {51, -7, 9, 0.85f},    // Fecunditatis
            {35, -15, 5.5f, 0.85f}, // Nectaris
            {-17, -21, 10, 0.8f},  // Nubium
            {-23, -10, 6, 0.75f},  // Cognitum
            {-31, 7, 8, 0.75f},    // Insularum
            {-39, -24, 5.5f, 0.9f}, // Humorum
            {4, 13, 5, 0.75f},     // Vaporum
            {1, 2, 4, 0.6f},       // Sinus Medii
            {-20, 57, 6, 0.7f}, {0, 57, 6, 0.7f}, {20, 57, 6, 0.7f}, {-42, 56, 6, 0.65f}, // Frigoris
            {86, 2, 6, 0.7f}, {84, 20, 5, 0.65f}, // Smythii, Marginis
            {-60, -20, 5, 0.6f},   // Grimaldi region
            {-68, -6, 3, 0.95f},   // Grimaldi
            {9, -40, 3, 0.4f},
    };

    // Bright young craters: lon, lat, radius (deg), ray length (deg, 0 = no rays).
    private static final float[][] BRIGHT = {
            {-11.4f, -43.3f, 1.6f, 25},  // Tycho
            {-20.1f, 9.6f, 1.7f, 12},    // Copernicus
            {-38f, 8.1f, 0.9f, 8},       // Kepler
            {-47.4f, 23.7f, 0.9f, 4},    // Aristarchus
            {61.1f, -2.4f, 1.0f, 5},     // Langrenus area
            {9.2f, -52.5f, 0.9f, 0},
            {26.4f, -29.4f, 1.4f, 0},    // Theophilus
            {-1.9f, -13.4f, 1.0f, 0},
            {44.4f, 2.6f, 0.6f, 3},      // Proclus-ish
    };

    private static int[] albedo; // texture, size TEX x TEX, values 0..1023, north up, east (Crisium) right
    private static final int TEX = 512;

    /** Albedo texture of the near side (cached; built on first use). */
    static synchronized int[] texture() {
        if (albedo != null) return albedo;
        int n = TEX;
        int[] a = new int[n * n];
        Random rnd = new Random(418);
        int craterCount = 220;
        float[][] craters = new float[craterCount][];
        for (int i = 0; i < craterCount; i++) {
            // random points over the visible hemisphere, more small ones than big ones
            double z = rnd.nextDouble();
            double lat = Math.toDegrees(Math.asin(rnd.nextDouble() * 2 - 1));
            double lon = Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, (rnd.nextDouble() * 2 - 1)))) * 1.0);
            float r = (float) (0.7 + 3.5 * Math.pow(z, 4));
            craters[i] = new float[]{(float) lon, (float) lat, r, (float) (0.5 + rnd.nextDouble() * 0.5)};
        }
        // ray directions for the ray craters
        float[][] rays = new float[BRIGHT.length][];
        for (int i = 0; i < BRIGHT.length; i++) {
            rays[i] = new float[14];
            for (int k = 0; k < rays[i].length; k++) rays[i][k] = (float) (rnd.nextDouble() * Math.PI * 2);
        }
        double[][] mv = vectors(MARIA), cv = vectors(craters), bv = vectors(BRIGHT);
        for (int py = 0; py < n; py++) {
            double y = 1 - (py + 0.5) * 2.0 / n;
            for (int px = 0; px < n; px++) {
                double x = (px + 0.5) * 2.0 / n - 1;
                double rr = x * x + y * y;
                if (rr > 1) continue;
                double z = Math.sqrt(1 - rr);
                // surface point as a unit vector: x right (east, toward Crisium), y north, z toward Earth
                double v = 0.80 + 0.05 * noise(x * 9, y * 9) + 0.03 * noise(x * 23 + 5, y * 23 - 3) + 0.02 * noise(x * 60, y * 60);
                for (int k = 0; k < MARIA.length; k++) {
                    float[] m = MARIA[k];
                    double dot = x * mv[k][0] + y * mv[k][1] + z * mv[k][2];
                    if (dot < mv[k][3]) continue; // farther than radius * 1.18 + 2.5 deg
                    double d = Math.toDegrees(Math.acos(Math.min(1, dot)));
                    double edge = m[2] * (1 + 0.18 * noise(x * 6 + m[0], y * 6 + m[1]));
                    double t = smooth(edge + 2.5, edge - 2.5, d);
                    v -= t * m[3] * 0.36 * (1 - 0.2 * noise(x * 14, y * 14));
                }
                for (int k = 0; k < craters.length; k++) {
                    float[] c = craters[k];
                    double dot = x * cv[k][0] + y * cv[k][1] + z * cv[k][2];
                    if (dot < cv[k][3]) continue;
                    double f = Math.toDegrees(Math.acos(Math.min(1, dot))) / c[2];
                    if (f > 1.4) continue;
                    // slightly darker floor, faint bright rim
                    if (f < 0.9) v -= 0.035 * c[3] * (1 - f * f * 0.5);
                    else v += 0.045 * c[3] * Math.max(0, 1 - Math.abs(f - 1.05) / 0.3);
                }
                for (int k = 0; k < BRIGHT.length; k++) {
                    float[] b = BRIGHT[k];
                    double dot = x * bv[k][0] + y * bv[k][1] + z * bv[k][2];
                    if (dot < bv[k][3]) continue;
                    double d = Math.toDegrees(Math.acos(Math.min(1, dot)));
                    if (d < b[2] * 2.2) v += 0.35 * smooth(b[2] * 2.2, b[2] * 0.6, d);
                    if (b[3] > 0 && d < b[3]) {
                        double bearing = bearing(b[0], b[1], x, y, z);
                        double ray = 0;
                        for (float dir : rays[k]) {
                            double da = Math.abs(Math.IEEEremainder(bearing - dir, Math.PI * 2));
                            ray = Math.max(ray, smooth(0.07, 0.0, da));
                        }
                        v += 0.18 * ray * (1 - d / b[3]);
                    }
                }
                a[py * n + px] = (int) Math.round(Math.max(0.05, Math.min(1, v)) * 1023);
            }
        }
        albedo = a;
        return a;
    }

    /**
     * Renders the Moon into a square ARGB bitmap.
     *
     * @param size            bitmap size in pixels
     * @param phaseAngle      deg, 0 = full, 180 = new
     * @param brightLimbAngle position angle of the bright limb, deg east of north
     * @param earthshine      brightness of the night side, 0..1
     */
    public static Bitmap render(int size, double phaseAngle, double brightLimbAngle, double earthshine) {
        int[] tex = texture();
        int[] px = new int[size * size];
        double i = Math.toRadians(phaseAngle);
        double chi = Math.toRadians(brightLimbAngle);
        // direction of the bright limb in the picture (x right, y up): north up, east left
        double bx = -Math.sin(chi), by = Math.cos(chi);
        double sx = Math.sin(i) * bx, sy = Math.sin(i) * by, sz = Math.cos(i);
        double r = size / 2.0;
        double aa = 1.5 / r; // anti-aliasing width at the limb
        for (int py = 0; py < size; py++) {
            double y = (r - (py + 0.5)) / r;
            for (int qx = 0; qx < size; qx++) {
                double x = ((qx + 0.5) - r) / r;
                double rr = x * x + y * y;
                if (rr > 1 + aa) continue;
                double z = Math.sqrt(Math.max(0, 1 - rr));
                int tx = (int) ((x + 1) / 2 * TEX), ty = (int) ((1 - y) / 2 * TEX);
                tx = Math.max(0, Math.min(TEX - 1, tx));
                ty = Math.max(0, Math.min(TEX - 1, ty));
                double alb = tex[ty * TEX + tx] / 1023.0;
                if (alb <= 0) alb = 0.6;
                double cosInc = x * sx + y * sy + z * sz;
                // soft terminator; slight brightening toward the sub-solar point
                double lit = smooth(-0.025, 0.045, cosInc);
                double shade = 0.88 + 0.12 * Math.min(1, Math.max(0, cosInc) * 2.5);
                double b = alb * (lit * shade + (1 - lit) * earthshine);
                double edge = Math.min(1, Math.max(0, (1 - Math.sqrt(rr)) / aa + 0.5));
                int cr = clamp(b * 248), cg = clamp(b * 244), cb = clamp(b * 232);
                int alpha = clamp(edge * 255);
                px[py * size + qx] = (alpha << 24) | (cr << 16) | (cg << 8) | cb;
            }
        }
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        bmp.setPixels(px, 0, size, 0, 0, size, size);
        return bmp;
    }

    private static int clamp(double v) {
        return (int) Math.max(0, Math.min(255, Math.round(v)));
    }

    /**
     * Unit vectors of features {lon, lat, radius, x, ...} plus the cosine of the
     * largest angle at which each one still has an effect.
     */
    private static double[][] vectors(float[][] f) {
        double[][] out = new double[f.length][];
        for (int i = 0; i < f.length; i++) {
            double lon = Math.toRadians(f[i][0]), lat = Math.toRadians(f[i][1]);
            double reach = Math.max(f[i][2] * 1.18 + 2.6, Math.max(f[i][2] * 2.3, f[i].length > 3 && f == BRIGHT ? f[i][3] : 0));
            out[i] = new double[]{Math.cos(lat) * Math.sin(lon), Math.sin(lat), Math.cos(lat) * Math.cos(lon),
                    Math.cos(Math.toRadians(reach))};
        }
        return out;
    }

    /** Direction (radians) from a crater centre to the point, measured in the local tangent plane. */
    private static double bearing(double lonDeg, double latDeg, double x, double y, double z) {
        double lon = Math.toRadians(lonDeg), lat = Math.toRadians(latDeg);
        double cx = Math.cos(lat) * Math.sin(lon), cy = Math.sin(lat), cz = Math.cos(lat) * Math.cos(lon);
        // local east and north at the crater
        double ex = Math.cos(lon), ey = 0, ez = -Math.sin(lon);
        double nx = -Math.sin(lat) * Math.sin(lon), ny = Math.cos(lat), nz = -Math.sin(lat) * Math.cos(lon);
        double dx = x - cx, dy = y - cy, dz = z - cz;
        return Math.atan2(dx * nx + dy * ny + dz * nz, dx * ex + dy * ey + dz * ez);
    }

    /** Smoothstep from edge0 (0) to edge1 (1); edge0 may be larger than edge1. */
    static double smooth(double edge0, double edge1, double v) {
        double t = Math.max(0, Math.min(1, (v - edge0) / (edge1 - edge0)));
        return t * t * (3 - 2 * t);
    }

    /** Cheap smooth value noise in -1..1. */
    private static double noise(double x, double y) {
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y);
        double fx = x - xi, fy = y - yi;
        double ux = fx * fx * (3 - 2 * fx), uy = fy * fy * (3 - 2 * fy);
        double a = hash(xi, yi), b = hash(xi + 1, yi), c = hash(xi, yi + 1), d = hash(xi + 1, yi + 1);
        return (a + (b - a) * ux) + ((c + (d - c) * ux) - (a + (b - a) * ux)) * uy;
    }

    private static double hash(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFF) / 32767.5 - 1;
    }
}
