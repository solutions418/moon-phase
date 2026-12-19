package io.github.solutions418.moonphase;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import org.junit.Test;

public class MoonCalcTest {

    private static long utc(int y, int mo, int d, int h, int mi) {
        return ZonedDateTime.of(y, mo, d, h, mi, 0, 0, ZoneId.of("UTC")).toInstant().toEpochMilli();
    }

    @Test
    public void meeusExample47a() {
        // 1992 April 12, 0h TD
        double jde = 2448724.5;
        MoonCalc.Geo g = MoonCalc.geocentric(jde - 58.0 / 86400, jde);
        assertEquals(133.167265, g.lambda, 0.002); // apparent longitude
        assertEquals(-3.229126, g.beta, 0.002);
        assertEquals(368409.7, g.distance, 2);
        assertEquals(134.688470, g.ra, 0.003);
        assertEquals(13.768368, g.dec, 0.003);
    }

    @Test
    public void meeusExample48a() {
        // same instant: illuminated fraction 0.6786 (Meeus gets 0.6775 with the low-accuracy method)
        long t = Math.round((2448724.5 - 2440587.5) * 86400000.0) - 58000;
        MoonCalc.State s = MoonCalc.state(t, 0, 0, 0);
        assertEquals(0.679, s.illumination, 0.004);
        assertTrue(s.waxing);
        // bright limb at position angle 285.0 (Meeus example 48.a)
        assertEquals(285.0, s.brightLimbAngle, 0.5);
    }

    @Test
    public void knownPhases() {
        // 2024 April 8 new moon (total solar eclipse) 18:21 UTC
        long nm = MoonCalc.nextPhase(utc(2024, 4, 1, 0, 0), 0);
        assertEquals(utc(2024, 4, 8, 18, 21), nm, 3 * 60000);
        // 2024 September 18 full moon 02:34 UTC
        long fm = MoonCalc.nextPhase(utc(2024, 9, 10, 0, 0), 2);
        assertEquals(utc(2024, 9, 18, 2, 34), fm, 3 * 60000);
        // 1977 Feb 18 new moon 3:37:42 TD (Meeus example 49.a), about 48 s earlier in UT
        long nm77 = MoonCalc.nextPhase(utc(1977, 2, 10, 0, 0), 0);
        assertEquals(utc(1977, 2, 18, 3, 37), nm77, 3 * 60000);
        assertEquals(nm, MoonCalc.previousPhase(nm + 86400000L, 0), 2000);
    }

    @Test
    public void riseAndSetAreOnTheHorizon() {
        double lat = 40.015, lon = -105.2705;
        ZoneId z = ZoneId.of("America/Denver");
        for (int i = 0; i < 30; i++) {
            LocalDate d = LocalDate.of(2026, 12, 1).plusDays(i);
            MoonCalc.Day day = MoonCalc.day(d, z, lat, lon, 1655);
            int events = 0;
            if (day.rise >= 0) {
                events++;
                MoonCalc.State s = MoonCalc.state(day.rise, lat, lon, 1655);
                assertEquals(-0.27 + 0.27, s.altitude + s.semiDiameter, 0.3); // upper limb on the apparent horizon
                assertTrue(day.riseAzimuth > 20 && day.riseAzimuth < 160);
            }
            if (day.set >= 0) {
                events++;
                assertTrue(day.setAzimuth > 200 && day.setAzimuth < 340);
            }
            assertTrue(events >= 1); // at 40 N there's at most one day a month without a rise or a set
            System.out.println(d + " rise " + (day.rise < 0 ? "-" : Instant.ofEpochMilli(day.rise).atZone(z).toLocalTime())
                    + " set " + (day.set < 0 ? "-" : Instant.ofEpochMilli(day.set).atZone(z).toLocalTime())
                    + " az " + Math.round(day.riseAzimuth) + "/" + Math.round(day.setAzimuth));
        }
    }

    @Test
    public void phaseNames() {
        assertEquals(MoonCalc.Phase.NEW, MoonCalc.phase(2));
        assertEquals(MoonCalc.Phase.WAXING_CRESCENT, MoonCalc.phase(40));
        assertEquals(MoonCalc.Phase.FIRST_QUARTER, MoonCalc.phase(92));
        assertEquals(MoonCalc.Phase.WAXING_GIBBOUS, MoonCalc.phase(130));
        assertEquals(MoonCalc.Phase.FULL, MoonCalc.phase(178));
        assertEquals(MoonCalc.Phase.WANING_GIBBOUS, MoonCalc.phase(220));
        assertEquals(MoonCalc.Phase.LAST_QUARTER, MoonCalc.phase(268));
        assertEquals(MoonCalc.Phase.WANING_CRESCENT, MoonCalc.phase(330));
        assertEquals(MoonCalc.Phase.NEW, MoonCalc.phase(358));
    }
}
