package io.github.solutions418.moonphase;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.hardware.SensorManager;
import android.location.Location;
import android.view.View;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.TimeZone;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

/**
 * Renders the real activity off-device with a fixed place, time and phone
 * orientation (there's no camera here, so a drawn night sky stands in for it).
 * Writes PNGs to app/build/screenshots/.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, qualifiers = "w411dp-h891dp-port-xxhdpi")
public class ScreenshotTest {

    private static final double LAT = 40.0150, LON = -105.2705;

    @After
    public void tearDown() {
        MainActivity.testNow = 0;
        MoonView.synchronous = false;
    }

    private MainActivity start(int month, int day, int hour, int minute) {
        TimeZone.setDefault(TimeZone.getTimeZone("America/Denver"));
        MoonView.synchronous = true;
        MainActivity.testNow = ZonedDateTime.of(2026, month, day, hour, minute, 0, 0,
                ZoneId.of("America/Denver")).toInstant().toEpochMilli();
        Application app = RuntimeEnvironment.getApplication();
        shadowOf(app).grantPermissions(Manifest.permission.CAMERA,
                Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a = c.get();
        a.onPreviewConfigured(1440, 1080, 4.3f, 5.6f);
        Location l = new Location("gps");
        l.setLatitude(LAT);
        l.setLongitude(LON);
        l.setAltitude(1655);
        l.setAccuracy(4);
        l.setTime(MainActivity.testNow);
        a.onLocation(l);
        ShadowLooper.idleMainLooper();
        return a;
    }

    private static double decl() {
        return new android.hardware.GeomagneticField((float) LAT, (float) LON, 1655,
                MainActivity.testNow).getDeclination();
    }

    private static String text(MainActivity a, int id) {
        return ((TextView) a.findViewById(id)).getText().toString();
    }

    @Test
    public void infoScreen() throws Exception {
        MainActivity a = start(12, 19, 19, 30);
        // phone flat, top edge pointing at true azimuth 150 (moon is to the south-west)
        float[] flat = {1, 0, 0, 0, 1, 0, 0, 0, 1};
        double h = Math.toRadians(150 - decl());
        float c = (float) Math.cos(h), s = (float) Math.sin(h);
        // device +Y at magnetic azimuth h: world = R * device, columns are device axes
        float[] r = {c, s, 0, -s, c, 0, 0, 0, 1};
        a.setOrientationForTest(r);
        a.setAccuracyForTest(SensorManager.SENSOR_STATUS_ACCURACY_HIGH);
        a.findViewById(R.id.warning).setVisibility(View.GONE);
        ShadowLooper.idleMainLooper();

        assertEquals("Waxing Gibbous", text(a, R.id.phase_name));
        String ill = text(a, R.id.illumination);
        assertTrue(ill, ill.contains("Waxing"));
        String rise = text(a, R.id.rise), set = text(a, R.id.set);
        assertTrue(rise, rise.startsWith("12:5"));  // 12:56 PM
        assertTrue(set, set.startsWith("2:1"));     // 2:14 AM
        String g = text(a, R.id.guidance);
        assertTrue(g, g.contains("right") && g.contains("up"));
        String az = text(a, R.id.azimuth);
        assertTrue(az, az.contains("S"));
        assertEquals(150, ((CompassView) a.findViewById(R.id.compass)).heading(), 0.5);
        renderInfo(a, "info");
        assertEquals(flat.length, 9);
    }

    @Test
    public void infoScreenMoonDown() throws Exception {
        MainActivity a = start(12, 8, 21, 0); // new moon, below the horizon
        ShadowLooper.idleMainLooper();
        assertEquals("New Moon", text(a, R.id.phase_name));
        String g = text(a, R.id.guidance);
        assertTrue(g, g.contains("below the horizon") && g.contains("rises"));
        renderInfo(a, "info_new");
    }

    @Test
    public void cameraView() throws Exception {
        MainActivity a = start(12, 19, 19, 30);
        a.setCameraMode(true);
        // look at the Moon: about azimuth 200, 40 degrees up
        a.setOrientationForTest(Projector.uprightMatrix(195 - decl(), 35));
        a.setAccuracyForTest(SensorManager.SENSOR_STATUS_ACCURACY_HIGH);
        a.findViewById(R.id.cam_warning).setVisibility(View.GONE);
        ShadowLooper.idleMainLooper();
        assertEquals(View.VISIBLE, a.findViewById(R.id.camera_mode).getVisibility());
        String cm = text(a, R.id.cam_moon);
        assertTrue(cm, cm.startsWith("Waxing Gibbous"));
        renderCamera(a, "camera");
        a.findViewById(R.id.snapshot).performClick();
        Bitmap snap = a.lastSnapshot;
        assertNotNull(snap);
        save(snap, "snapshot");
        a.findViewById(R.id.back).performClick();
        assertEquals(View.VISIBLE, a.findViewById(R.id.info_mode).getVisibility());
    }

    @Test
    public void phaseGallery() throws Exception {
        // the renderer through a month, north up, lit from the west (right) while waxing
        int n = 8, size = 220;
        Bitmap out = Bitmap.createBitmap(n * size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        c.drawColor(0xFF05080D);
        for (int i = 0; i < n; i++) {
            double elong = i * 45 + 10;
            double phaseAngle = 180 - elong;
            if (phaseAngle < 0) phaseAngle = -phaseAngle;
            double limb = elong < 180 ? 270 : 90;
            Bitmap b = MoonRenderer.render(size - 20, phaseAngle, limb, 0.05);
            c.drawBitmap(b, i * size + 10, 10, null);
        }
        save(out, "phases");
    }

    private void renderInfo(MainActivity a, String name) throws Exception {
        ScrollView sv = a.findViewById(R.id.scroll);
        View content = sv.getChildAt(0);
        assertTrue(content.getHeight() > 0);
        View root = a.getWindow().getDecorView();
        // first screen as shown
        Bitmap screen = Bitmap.createBitmap(root.getWidth(), root.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas sc = new Canvas(screen);
        root.draw(sc);
        save(screen, name);
        // whole scroll content
        Bitmap all = Bitmap.createBitmap(content.getWidth(), content.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(all);
        c.drawColor(0xFF05080D);
        content.draw(c);
        save(all, name + "_full");
    }

    private void renderCamera(MainActivity a, String name) throws Exception {
        View root = a.getWindow().getDecorView();
        a.getWindow().setBackgroundDrawable(null);
        a.findViewById(R.id.root).setBackground(null);
        a.findViewById(R.id.camera_mode).setBackground(null);
        Bitmap bmp = Bitmap.createBitmap(root.getWidth(), root.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        c.drawColor(0xFF000000);
        View pv = a.findViewById(R.id.preview);
        int[] loc = new int[2];
        pv.getLocationInWindow(loc);
        OverlayView ov = a.findViewById(R.id.overlay);
        ov.updateProjector(ov.getWidth(), ov.getHeight());
        Projector p = ov.projector();
        int[] ol = new int[2];
        ov.getLocationInWindow(ol);
        float[] v = MoonPath.enu(p.viewAzimuth(), 0), s = new float[2];
        p.project(v[0], v[1], v[2], s);
        s[1] += ol[1];
        c.save();
        c.clipRect(loc[0], loc[1], loc[0] + pv.getWidth(), loc[1] + pv.getHeight());
        Paint sky = new Paint();
        sky.setShader(new LinearGradient(0, loc[1], 0, s[1], 0xFF050A18, 0xFF1A2A48, Shader.TileMode.CLAMP));
        c.drawRect(loc[0], loc[1], loc[0] + pv.getWidth(), s[1], sky);
        Paint ground = new Paint();
        ground.setColor(0xFF0B0F0A);
        c.drawRect(loc[0], s[1], loc[0] + pv.getWidth(), loc[1] + pv.getHeight(), ground);
        c.restore();
        pv.setVisibility(View.INVISIBLE); // draws white in Robolectric
        root.draw(c);
        pv.setVisibility(View.VISIBLE);
        save(bmp, name);
    }

    private static void save(Bitmap bmp, String name) throws Exception {
        File dir = new File("build/screenshots");
        dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(dir, name + ".png"))) {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }
}
