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

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Moon position, phase and rise/set, after Meeus, "Astronomical Algorithms"
 * (2nd ed.), chapters 22, 25, 47 and 48. The lunar series is the main part of
 * ELP-2000/82 as given by Meeus (about 10" in longitude, 4" in latitude), and
 * positions are topocentric: the moon is close enough that where you stand on
 * the Earth shifts it by up to a degree.
 *
 * Azimuth is in degrees clockwise from true north, altitude in degrees above
 * the horizon.
 */
public final class MoonCalc {

    private MoonCalc() {}

    /** Mean radius of the Moon, km. */
    public static final double MOON_RADIUS_KM = 1737.4;
    private static final double EARTH_RADIUS_KM = 6378.14;
    private static final double AU_KM = 149597870.7;
    /** Mean synodic month, days. */
    public static final double SYNODIC_MONTH = 29.530588853;

    /** TT - UT, seconds (about 69 s in the 2020s; good enough for the Moon's position). */
    private static double deltaT(double year) {
        double t = year - 2000;
        return 62.92 + 0.32217 * t + 0.005589 * t * t; // Espenak & Meeus, 2005-2050 fit
    }

    // Periodic terms for longitude/distance (Meeus table 47.A): D, M, M', F, sum l (1e-6 deg), sum r (m).
    private static final int[][] LR = {
            {0, 0, 1, 0, 6288774, -20905355}, {2, 0, -1, 0, 1274027, -3699111},
            {2, 0, 0, 0, 658314, -2955968}, {0, 0, 2, 0, 213618, -569925},
            {0, 1, 0, 0, -185116, 48888}, {0, 0, 0, 2, -114332, -3149},
            {2, 0, -2, 0, 58793, 246158}, {2, -1, -1, 0, 57066, -152138},
            {2, 0, 1, 0, 53322, -170733}, {2, -1, 0, 0, 45758, -204586},
            {0, 1, -1, 0, -40923, -129620}, {1, 0, 0, 0, -34720, 108743},
            {0, 1, 1, 0, -30383, 104755}, {2, 0, 0, -2, 15327, 10321},
            {0, 0, 1, 2, -12528, 0}, {0, 0, 1, -2, 10980, 79661},
            {4, 0, -1, 0, 10675, -34782}, {0, 0, 3, 0, 10034, -23210},
            {4, 0, -2, 0, 8548, -21636}, {2, 1, -1, 0, -7888, 24208},
            {2, 1, 0, 0, -6766, 30824}, {1, 0, -1, 0, -5163, -8379},
            {1, 1, 0, 0, 4987, -16675}, {2, -1, 1, 0, 4036, -12831},
            {2, 0, 2, 0, 3994, -10445}, {4, 0, 0, 0, 3861, -11650},
            {2, 0, -3, 0, 3665, 14403}, {0, 1, -2, 0, -2689, -7003},
            {2, 0, -1, 2, -2602, 0}, {2, -1, -2, 0, 2390, 10056},
            {1, 0, 1, 0, -2348, 6322}, {2, -2, 0, 0, 2236, -9884},
            {0, 1, 2, 0, -2120, 5751}, {0, 2, 0, 0, -2069, 0},
            {2, -2, -1, 0, 2048, -4950}, {2, 0, 1, -2, -1773, 4130},
            {2, 0, 0, 2, -1595, 0}, {4, -1, -1, 0, 1215, -3958},
            {0, 0, 2, 2, -1110, 0}, {3, 0, -1, 0, -892, 3258},
            {2, 1, 1, 0, -810, 2616}, {4, -1, -2, 0, 759, -1897},
            {0, 2, -1, 0, -713, -2117}, {2, 2, -1, 0, -700, 2354},
            {2, 1, -2, 0, 691, 0}, {2, -1, 0, -2, 596, 0},
            {4, 0, 1, 0, 549, -1423}, {0, 0, 4, 0, 537, -1117},
            {4, -1, 0, 0, 520, -1571}, {1, 0, -2, 0, -487, -1739},
            {2, 1, 0, -2, -399, 0}, {0, 0, 2, -2, -381, -4421},
            {1, 1, 1, 0, 351, 0}, {3, 0, -2, 0, -340, 0},
            {4, 0, -3, 0, 330, 0}, {2, -1, 2, 0, 327, 0},
            {0, 2, 1, 0, -323, 1165}, {1, 1, -1, 0, 299, 0},
            {2, 0, 3, 0, 294, 0}, {2, 0, -1, -2, 0, 8752},
    };

    // Periodic terms for latitude (Meeus table 47.B): D, M, M', F, sum b (1e-6 deg).
    private static final int[][] B = {
            {0, 0, 0, 1, 5128122}, {0, 0, 1, 1, 280602}, {0, 0, 1, -1, 277693},
            {2, 0, 0, -1, 173237}, {2, 0, -1, 1, 55413}, {2, 0, -1, -1, 46271},
            {2, 0, 0, 1, 32573}, {0, 0, 2, 1, 17198}, {2, 0, 1, -1, 9266},
            {0, 0, 2, -1, 8822}, {2, -1, 0, -1, 8216}, {2, 0, -2, -1, 4324},
            {2, 0, 1, 1, 4200}, {2, 1, 0, -1, -3359}, {2, -1, -1, 1, 2463},
            {2, -1, 0, 1, 2211}, {2, -1, -1, -1, 2065}, {0, 1, -1, -1, -1870},
            {4, 0, -1, -1, 1828}, {0, 1, 0, 1, -1794}, {0, 0, 0, 3, -1749},
            {0, 1, -1, 1, -1565}, {1, 0, 0, 1, -1491}, {0, 1, 1, 1, -1475},
            {0, 1, 1, -1, -1410}, {0, 1, 0, -1, -1344}, {1, 0, 0, -1, -1335},
            {0, 0, 3, 1, 1107}, {4, 0, 0, -1, 1021}, {4, 0, -1, 1, 833},
            {0, 0, 1, -3, 777}, {4, 0, -2, 1, 671}, {2, 0, 0, -3, 607},
            {2, 0, 2, -1, 596}, {2, -1, 1, -1, 491}, {2, 0, -2, 1, -451},
            {0, 0, 3, -1, 439}, {2, 0, 2, 1, 422}, {2, 0, -3, -1, 421},
            {2, 1, -1, 1, -366}, {2, 1, 0, 1, -351}, {4, 0, 0, 1, 331},
            {2, -1, 1, 1, 315}, {2, -2, 0, -1, 302}, {0, 0, 1, 3, -283},
            {2, 1, 1, -1, -229}, {1, 1, 0, -1, 223}, {1, 1, 0, 1, 223},
            {0, 1, -2, -1, -220}, {2, 1, -1, -1, -220}, {1, 0, 1, 1, -185},
            {2, -1, -2, -1, 181}, {0, 1, 2, 1, -177}, {4, 0, -2, -1, 176},
            {4, -1, -1, -1, 166}, {1, 0, 1, -1, -164}, {4, 0, 1, -1, 132},
            {1, 0, -1, -1, -119}, {4, -1, 0, -1, 115}, {2, -2, 0, 1, 107},
    };

    /** Geocentric apparent coordinates of the Moon and Sun at one instant. */
    public static final class Geo {
        /** Moon: apparent ecliptic longitude/latitude (deg), distance (km), RA/Dec (deg). */
        public double lambda, beta, distance, ra, dec;
        /** Sun: apparent ecliptic longitude (deg), distance (km), RA/Dec (deg). */
        public double sunLambda, sunDistance, sunRa, sunDec;
        /** Apparent sidereal time at Greenwich, degrees. */
        public double gast;
        /** Obliquity of the ecliptic, degrees. */
        public double obliquity;
    }

    public static Geo geocentric(long epochMillis) {
        double jdUt = epochMillis / 86400000.0 + 2440587.5;
        double year = 2000 + (jdUt - 2451545.0) / 365.25;
        return geocentric(jdUt, jdUt + deltaT(year) / 86400.0);
    }

    /** Same, for a Julian Day in UT (for sidereal time) and in dynamical time (for positions). */
    static Geo geocentric(double jdUt, double jde) {
        double t = (jde - 2451545.0) / 36525.0;
        double t2 = t * t, t3 = t2 * t, t4 = t3 * t;

        double lp = 218.3164477 + 481267.88123421 * t - 0.0015786 * t2 + t3 / 538841 - t4 / 65194000;
        double d = 297.8501921 + 445267.1114034 * t - 0.0018819 * t2 + t3 / 545868 - t4 / 113065000;
        double m = 357.5291092 + 35999.0502909 * t - 0.0001536 * t2 + t3 / 24490000;
        double mp = 134.9633964 + 477198.8675055 * t + 0.0087414 * t2 + t3 / 69699 - t4 / 14712000;
        double f = 93.2720950 + 483202.0175233 * t - 0.0036539 * t2 - t3 / 3526000 + t4 / 863310000;
        double a1 = 119.75 + 131.849 * t, a2 = 53.09 + 479264.290 * t, a3 = 313.45 + 481266.484 * t;
        double e = 1 - 0.002516 * t - 0.0000074 * t2;

        double sl = 0, sr = 0, sb = 0;
        for (int[] r : LR) {
            double arg = Math.toRadians(r[0] * d + r[1] * m + r[2] * mp + r[3] * f);
            double ef = r[1] == 0 ? 1 : (Math.abs(r[1]) == 1 ? e : e * e);
            sl += r[4] * ef * Math.sin(arg);
            sr += r[5] * ef * Math.cos(arg);
        }
        for (int[] r : B) {
            double arg = Math.toRadians(r[0] * d + r[1] * m + r[2] * mp + r[3] * f);
            double ef = r[1] == 0 ? 1 : (Math.abs(r[1]) == 1 ? e : e * e);
            sb += r[4] * ef * Math.sin(arg);
        }
        sl += 3958 * sin(a1) + 1962 * sin(lp - f) + 318 * sin(a2);
        sb += -2235 * sin(lp) + 382 * sin(a3) + 175 * sin(a1 - f) + 175 * sin(a1 + f)
                + 127 * sin(lp - mp) - 115 * sin(lp + mp);

        // nutation (low-precision, Meeus ch. 22)
        double omega = 125.04452 - 1934.136261 * t + 0.0020708 * t2 + t3 / 450000;
        double ls = 280.4665 + 36000.7698 * t;
        double dPsi = (-17.20 * sin(omega) - 1.32 * sin(2 * ls) - 0.23 * sin(2 * lp) + 0.21 * sin(2 * omega)) / 3600;
        double dEps = (9.20 * cos(omega) + 0.57 * cos(2 * ls) + 0.10 * cos(2 * lp) - 0.09 * cos(2 * omega)) / 3600;
        double eps0 = 23 + 26 / 60.0 + 21.448 / 3600 - (46.8150 * t + 0.00059 * t2 - 0.001813 * t3) / 3600;
        double eps = eps0 + dEps;

        Geo g = new Geo();
        g.obliquity = eps;
        g.lambda = mod360(lp + sl / 1e6 + dPsi);
        g.beta = sb / 1e6;
        g.distance = 385000.56 + sr / 1000;
        double[] radec = toEquatorial(g.lambda, g.beta, eps);
        g.ra = radec[0];
        g.dec = radec[1];

        // Sun (Meeus ch. 25, low accuracy: about 0.01 deg)
        double l0 = 280.46646 + 36000.76983 * t + 0.0003032 * t2;
        double ms = 357.52911 + 35999.05029 * t - 0.0001537 * t2;
        double ecc = 0.016708634 - 0.000042037 * t - 0.0000001267 * t2;
        double c = (1.914602 - 0.004817 * t - 0.000014 * t2) * sin(ms)
                + (0.019993 - 0.000101 * t) * sin(2 * ms) + 0.000289 * sin(3 * ms);
        double trueLon = l0 + c, v = ms + c;
        double rAu = 1.000001018 * (1 - ecc * ecc) / (1 + ecc * cos(v));
        g.sunLambda = mod360(trueLon - 0.00569 - 0.00478 * sin(omega));
        g.sunDistance = rAu * AU_KM;
        double[] sunRd = toEquatorial(g.sunLambda, 0, eps);
        g.sunRa = sunRd[0];
        g.sunDec = sunRd[1];

        double tu = (jdUt - 2451545.0) / 36525.0;
        double gmst = 280.46061837 + 360.98564736629 * (jdUt - 2451545.0)
                + 0.000387933 * tu * tu - tu * tu * tu / 38710000;
        g.gast = mod360(gmst + dPsi * cos(eps));
        return g;
    }

    private static double[] toEquatorial(double lambda, double beta, double eps) {
        double l = Math.toRadians(lambda), b = Math.toRadians(beta), e = Math.toRadians(eps);
        double ra = Math.atan2(Math.sin(l) * Math.cos(e) - Math.tan(b) * Math.sin(e), Math.cos(l));
        double dec = Math.asin(Math.sin(b) * Math.cos(e) + Math.cos(b) * Math.sin(e) * Math.sin(l));
        return new double[]{mod360(Math.toDegrees(ra)), Math.toDegrees(dec)};
    }

    /** Everything the app shows about the Moon at one instant and place. */
    public static final class State {
        public long time;
        /** Topocentric azimuth and altitude (deg). altitude includes refraction; geometricAltitude doesn't. */
        public double azimuth, altitude, geometricAltitude;
        /** Distance from the observer, km. */
        public double distance;
        /** Illuminated fraction 0..1, phase angle (deg, 0 = full, 180 = new). */
        public double illumination, phaseAngle;
        /** Moon's ecliptic longitude minus the Sun's, 0..360: 0 new, 90 first quarter, 180 full, 270 last quarter. */
        public double elongation;
        public boolean waxing;
        /** Position angle of the bright limb's midpoint, deg east of celestial north (Meeus 48.5). */
        public double brightLimbAngle;
        /** Parallactic angle, deg: how far celestial north at the Moon is tilted from straight up. */
        public double parallacticAngle;
        /** Apparent angular radius, deg. */
        public double semiDiameter;
    }

    public static State state(long epochMillis, double latDeg, double lonDeg, double heightM) {
        Geo g = geocentric(epochMillis);
        State s = new State();
        s.time = epochMillis;

        // topocentric correction (Meeus ch. 11 and 40)
        double phi = Math.toRadians(latDeg);
        double u = Math.atan(0.99664719 * Math.tan(phi));
        double h = heightM / 6378140.0;
        double rhoSin = 0.99664719 * Math.sin(u) + h * Math.sin(phi);
        double rhoCos = Math.cos(u) + h * Math.cos(phi);
        double sinPi = EARTH_RADIUS_KM / g.distance;
        double ha = Math.toRadians(mod360(g.gast + lonDeg - g.ra));
        double dec = Math.toRadians(g.dec);
        double denom = Math.cos(dec) - rhoCos * sinPi * Math.cos(ha);
        double dRa = Math.atan2(-rhoCos * sinPi * Math.sin(ha), denom);
        double decT = Math.atan2((Math.sin(dec) - rhoSin * sinPi) * Math.cos(dRa), denom);
        double haT = ha - dRa;
        double raT = Math.toRadians(g.ra) + dRa;

        double sinAlt = Math.sin(phi) * Math.sin(decT) + Math.cos(phi) * Math.cos(decT) * Math.cos(haT);
        double alt = Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, sinAlt))));
        double az = Math.toDegrees(Math.atan2(Math.sin(haT),
                Math.cos(haT) * Math.sin(phi) - Math.tan(decT) * Math.cos(phi))) + 180;
        s.azimuth = mod360(az);
        s.geometricAltitude = alt;
        s.altitude = alt + refraction(alt);

        // distance from the observer (law of cosines with the observer's geocentric radius)
        double zenithGeo = Math.acos(Math.max(-1, Math.min(1, Math.sin(phi) * Math.sin(dec)
                + Math.cos(phi) * Math.cos(dec) * Math.cos(ha))));
        double rho = Math.hypot(rhoSin, rhoCos) * EARTH_RADIUS_KM;
        s.distance = Math.sqrt(g.distance * g.distance + rho * rho - 2 * g.distance * rho * Math.cos(zenithGeo));
        s.semiDiameter = Math.toDegrees(Math.asin(MOON_RADIUS_KM / s.distance));

        // phase (Meeus ch. 48)
        double b = Math.toRadians(g.beta);
        double cosPsi = Math.cos(b) * Math.cos(Math.toRadians(g.lambda - g.sunLambda));
        double psi = Math.acos(Math.max(-1, Math.min(1, cosPsi)));
        double i = Math.atan2(g.sunDistance * Math.sin(psi), g.distance - g.sunDistance * Math.cos(psi));
        s.phaseAngle = Math.toDegrees(i);
        s.illumination = (1 + Math.cos(i)) / 2;
        s.elongation = mod360(g.lambda - g.sunLambda);
        s.waxing = s.elongation < 180;

        double ra0 = Math.toRadians(g.sunRa), dec0 = Math.toRadians(g.sunDec);
        double chi = Math.atan2(Math.cos(dec0) * Math.sin(ra0 - raT),
                Math.sin(dec0) * Math.cos(decT) - Math.cos(dec0) * Math.sin(decT) * Math.cos(ra0 - raT));
        s.brightLimbAngle = mod360(Math.toDegrees(chi));
        double q = Math.atan2(Math.sin(haT), Math.tan(phi) * Math.cos(decT) - Math.sin(decT) * Math.cos(haT));
        s.parallacticAngle = Math.toDegrees(q);
        return s;
    }

    /** Atmospheric refraction in degrees for a geometric altitude (NOAA approximation). */
    public static double refraction(double alt) {
        if (alt > 85) return 0;
        double te = Math.tan(Math.toRadians(alt));
        double r;
        if (alt > 5) r = 58.1 / te - 0.07 / (te * te * te) + 0.000086 / Math.pow(te, 5);
        else if (alt > -0.575) r = 1735 + alt * (-518.2 + alt * (103.4 + alt * (-12.79 + alt * 0.711)));
        else r = -20.774 / te;
        return r / 3600;
    }

    /** Topocentric geometric altitude minus the altitude at rise/set (upper limb on the horizon with refraction). */
    static double riseSetFunction(long t, double lat, double lon, double heightM) {
        State s = state(t, lat, lon, heightM);
        return s.geometricAltitude - (-34.0 / 60 - s.semiDiameter);
    }

    // -------------------------------------------------------------- rise / set

    /** Moonrise, moonset and the highest point for one local calendar day. */
    public static final class Day {
        /** Epoch millis, or -1 if it doesn't happen that day. */
        public long rise = -1, set = -1, transit = -1;
        public double riseAzimuth, setAzimuth, transitAltitude, transitAzimuth;
        /** With no rise and no set: true if the Moon is up all day. */
        public boolean alwaysUp, alwaysDown;
    }

    private static final long STEP = 10 * 60000L;

    public static Day day(LocalDate date, ZoneId zone, double lat, double lon, double heightM) {
        long start = date.atStartOfDay(zone).toInstant().toEpochMilli();
        long end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
        Day d = new Day();
        double prev = riseSetFunction(start, lat, lon, heightM);
        boolean anyUp = prev > 0;
        double best = -1e9;
        long bestT = start;
        for (long t = start; t < end; ) {
            long t2 = Math.min(t + STEP, end);
            double cur = riseSetFunction(t2, lat, lon, heightM);
            if (prev <= 0 && cur > 0 && d.rise < 0) d.rise = crossing(t, t2, lat, lon, heightM);
            if (prev > 0 && cur <= 0 && d.set < 0) d.set = crossing(t, t2, lat, lon, heightM);
            if (cur > 0) anyUp = true;
            if (cur > best) {
                best = cur;
                bestT = t2;
            }
            prev = cur;
            t = t2;
        }
        double startF = riseSetFunction(start, lat, lon, heightM);
        if (startF > best) {
            best = startF;
            bestT = start;
        }
        // refine the highest point (golden-section search); keep it only if it's a real peak inside the day
        long a = Math.max(start, bestT - STEP), b = Math.min(end, bestT + STEP);
        for (int i = 0; i < 40; i++) {
            long m1 = a + (b - a) / 3, m2 = b - (b - a) / 3;
            if (riseSetFunction(m1, lat, lon, heightM) < riseSetFunction(m2, lat, lon, heightM)) a = m1; else b = m2;
        }
        long peak = (a + b) / 2;
        if (peak - start > 60000 && end - peak > 60000) {
            State s = state(peak, lat, lon, heightM);
            d.transit = peak;
            d.transitAltitude = s.altitude;
            d.transitAzimuth = s.azimuth;
        }
        if (d.rise >= 0) d.riseAzimuth = state(d.rise, lat, lon, heightM).azimuth;
        if (d.set >= 0) d.setAzimuth = state(d.set, lat, lon, heightM).azimuth;
        if (d.rise < 0 && d.set < 0) {
            d.alwaysUp = anyUp;
            d.alwaysDown = !anyUp;
        }
        return d;
    }

    /**
     * Next moonrise (rising = true) or moonset after the given time, within
     * maxDays; returns {time, azimuth} or null.
     */
    public static double[] nextEvent(long from, boolean rising, double lat, double lon, double heightM, int maxDays) {
        long end = from + maxDays * 86400000L;
        double prev = riseSetFunction(from, lat, lon, heightM);
        for (long t = from; t < end; t += STEP) {
            double cur = riseSetFunction(t + STEP, lat, lon, heightM);
            if (rising ? (prev <= 0 && cur > 0) : (prev > 0 && cur <= 0)) {
                long c = crossing(t, t + STEP, lat, lon, heightM);
                return new double[]{c, state(c, lat, lon, heightM).azimuth};
            }
            prev = cur;
        }
        return null;
    }

    private static long crossing(long a, long b, double lat, double lon, double heightM) {
        double fa = riseSetFunction(a, lat, lon, heightM);
        while (b - a > 1000) {
            long mid = (a + b) / 2;
            double fm = riseSetFunction(mid, lat, lon, heightM);
            if ((fm > 0) == (fa > 0)) {
                a = mid;
                fa = fm;
            } else {
                b = mid;
            }
        }
        return (a + b) / 2;
    }

    // -------------------------------------------------------------- phases

    /** Geocentric elongation in longitude (Moon minus Sun), 0..360. */
    public static double elongation(long t) {
        Geo g = geocentric(t);
        return mod360(g.lambda - g.sunLambda);
    }

    /**
     * Time of the next principal phase after {@code from}: quarter 0 = new,
     * 1 = first quarter, 2 = full, 3 = last quarter.
     */
    public static long nextPhase(long from, int quarter) {
        double target = quarter * 90.0;
        long step = 6 * 3600000L;
        double prev = wrap180(elongation(from) - target);
        for (long t = from; t < from + 40 * 86400000L; t += step) {
            double cur = wrap180(elongation(t + step) - target);
            if (prev < 0 && cur >= 0) return refinePhase(t, t + step, target);
            prev = cur;
        }
        return -1;
    }

    /** Time of the most recent principal phase before {@code from}. */
    public static long previousPhase(long from, int quarter) {
        double target = quarter * 90.0;
        long step = 6 * 3600000L;
        double next = wrap180(elongation(from) - target);
        for (long t = from; t > from - 40 * 86400000L; t -= step) {
            double cur = wrap180(elongation(t - step) - target);
            if (cur < 0 && next >= 0) return refinePhase(t - step, t, target);
            next = cur;
        }
        return -1;
    }

    private static long refinePhase(long a, long b, double target) {
        while (b - a > 1000) {
            long mid = (a + b) / 2;
            if (wrap180(elongation(mid) - target) < 0) a = mid; else b = mid;
        }
        return (a + b) / 2;
    }

    /** Phase names, by elongation (the principal phases cover about half a day either side). */
    public enum Phase {
        NEW, WAXING_CRESCENT, FIRST_QUARTER, WAXING_GIBBOUS, FULL, WANING_GIBBOUS, LAST_QUARTER, WANING_CRESCENT
    }

    public static Phase phase(double elongation) {
        double e = mod360(elongation);
        double w = 6.1; // the Moon gains about 12.2 deg a day on the Sun
        if (e < w || e > 360 - w) return Phase.NEW;
        if (Math.abs(e - 90) < w) return Phase.FIRST_QUARTER;
        if (Math.abs(e - 180) < w) return Phase.FULL;
        if (Math.abs(e - 270) < w) return Phase.LAST_QUARTER;
        if (e < 90) return Phase.WAXING_CRESCENT;
        if (e < 180) return Phase.WAXING_GIBBOUS;
        if (e < 270) return Phase.WANING_GIBBOUS;
        return Phase.WANING_CRESCENT;
    }

    // -------------------------------------------------------------- helpers

    private static double sin(double deg) {
        return Math.sin(Math.toRadians(deg));
    }

    private static double cos(double deg) {
        return Math.cos(Math.toRadians(deg));
    }

    static double wrap180(double a) {
        a = mod360(a);
        return a >= 180 ? a - 360 : a;
    }

    static double mod360(double a) {
        a %= 360;
        return a < 0 ? a + 360 : a;
    }
}
