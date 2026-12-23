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

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.hardware.GeomagneticField;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.Html;
import android.text.method.LinkMovementMethod;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import java.io.OutputStream;
import java.text.DateFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity implements SensorEventListener, CameraController.Listener {

    private static final int REQ_LOCATION = 1, REQ_CAMERA = 2;
    private static final String[] COMPASS = {"N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE",
            "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW"};
    private static final String[] PHASE_SYMBOL = {"●", "◑", "○", "◐"};

    private SharedPreferences prefs;

    // info mode
    private View infoMode, cameraMode;
    private MoonView moonView;
    private CompassView compass;
    private AltitudeView altitudeView;
    private TextView dateTime, orientationNote, phaseName, illumination, age, riseText, setText, transitText,
            riseSetNote, azimuthText, elevationText, guidance, warning, compassStatus, phasesText,
            distanceText, locationText, message;
    private View messagePanel;
    private Button messageButton;

    // camera mode
    private CameraLayout cameraLayout;
    private TextureView preview;
    private OverlayView overlay;
    private TextView camMoon, camRiseSet, viewHeading, legend, camWarning, camMessage, nudgeValues, calibrationStatus;
    private View camMessagePanel, nudgePanel, calibrationCard, flash;
    private Button camMessageButton;
    private boolean inCamera;
    private Object backCallback;

    private CameraController camera;
    private SensorManager sensors;
    private Sensor rotationSensor, magSensor, accelSensor;
    private LocationManager locationManager;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();

    // orientation
    private final float[] quat = new float[4];
    private boolean haveQuat;
    private final float[] rot = new float[9], remapped = new float[9];
    private final float[] gravity = new float[3], geomag = new float[3];
    private boolean haveGravity, haveGeomag, haveRotation;
    private int magAccuracy = -1;
    private float headingAccuracyDeg = -1;
    private float fieldStrength;
    private long lastHeadingText;
    private boolean calibrationPromptShown;
    private double heading = Double.NaN;

    // location & moon
    private Location location;
    private boolean locationLive;
    private double declination;
    private double modelLat = Double.NaN, modelLon = Double.NaN;
    private LocalDate modelDate;
    private ZoneId modelZone;
    private long pathsBuiltAt;
    private MoonCalc.Day today;
    private double[] nextRise, nextSet;
    private MoonCalc.State moon;
    private long[] phaseTimes; // next new, first quarter, full, last quarter
    private long lastNew;
    private long upcomingRise = -1;
    private long phasesValidUntil;
    private Bitmap moonIcon;
    private double moonIconPhase = Double.NaN, moonIconLimb;

    private double yaw, pitch, fovScale = 1;
    private boolean nudging;
    private boolean askedLocationThisResume;

    /** Fixed clock for off-device rendering tests; 0 = real time. */
    static long testNow;

    static long now() {
        return testNow != 0 ? testNow : System.currentTimeMillis();
    }

    // A full implementation, not a lambda: before Android 11 the other methods
    // have no default bodies, so a lambda crashes (AbstractMethodError) when
    // location is switched on or off while the app is open.
    private final LocationListener locationListener = new LocationListener() {
        @Override
        public void onLocationChanged(Location l) {
            onLocation(l);
        }

        @Override
        public void onStatusChanged(String provider, int status, Bundle extras) {
        }

        @Override
        public void onProviderEnabled(String provider) {
            updateMessages();
        }

        @Override
        public void onProviderDisabled(String provider) {
            updateMessages();
        }
    };

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            updateMoon();
            handler.postDelayed(this, 5000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(R.layout.activity_main);

        View root = findViewById(R.id.root);
        View camUi = findViewById(R.id.cam_ui);
        infoMode = findViewById(R.id.info_mode);
        cameraMode = findViewById(R.id.camera_mode);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                Insets i = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout());
                camUi.setPadding(i.left, i.top, i.right, i.bottom);
                infoMode.setPadding(i.left, i.top, i.right, i.bottom);
                return WindowInsets.CONSUMED;
            });
        }

        prefs = getSharedPreferences("settings", MODE_PRIVATE);
        yaw = prefs.getFloat("yaw", 0);
        pitch = prefs.getFloat("pitch", 0);
        fovScale = prefs.getFloat("fov_scale", 1);

        moonView = findViewById(R.id.moon);
        compass = findViewById(R.id.compass);
        altitudeView = findViewById(R.id.altitude);
        dateTime = findViewById(R.id.date_time);
        orientationNote = findViewById(R.id.orientation_note);
        phaseName = findViewById(R.id.phase_name);
        illumination = findViewById(R.id.illumination);
        age = findViewById(R.id.age);
        riseText = findViewById(R.id.rise);
        setText = findViewById(R.id.set);
        transitText = findViewById(R.id.transit);
        riseSetNote = findViewById(R.id.rise_set_note);
        azimuthText = findViewById(R.id.azimuth);
        elevationText = findViewById(R.id.elevation);
        guidance = findViewById(R.id.guidance);
        warning = findViewById(R.id.warning);
        compassStatus = findViewById(R.id.compass_status);
        phasesText = findViewById(R.id.phases);
        distanceText = findViewById(R.id.distance);
        locationText = findViewById(R.id.location);
        messagePanel = findViewById(R.id.message_panel);
        message = findViewById(R.id.message);
        messageButton = findViewById(R.id.message_button);

        cameraLayout = findViewById(R.id.camera_layout);
        preview = findViewById(R.id.preview);
        overlay = findViewById(R.id.overlay);
        camMoon = findViewById(R.id.cam_moon);
        camRiseSet = findViewById(R.id.cam_rise_set);
        viewHeading = findViewById(R.id.view_heading);
        legend = findViewById(R.id.legend);
        camWarning = findViewById(R.id.cam_warning);
        camMessagePanel = findViewById(R.id.cam_message_panel);
        camMessage = findViewById(R.id.cam_message);
        camMessageButton = findViewById(R.id.cam_message_button);
        nudgePanel = findViewById(R.id.nudge_panel);
        nudgeValues = findViewById(R.id.nudge_values);
        calibrationCard = findViewById(R.id.calibration_card);
        calibrationStatus = findViewById(R.id.calibration_status);
        flash = findViewById(R.id.flash);

        overlay.setUse24h(android.text.format.DateFormat.is24HourFormat(this));
        overlay.setTimeFormat(timeFormat());
        overlay.setOffsets(yaw, pitch, fovScale);
        cameraLayout.setFocalListener(overlay::setBaseFocal);
        camera = new CameraController(this, preview, this);

        findViewById(R.id.camera_button).setOnClickListener(v -> openCamera());
        findViewById(R.id.back).setOnClickListener(v -> setCameraMode(false));
        findViewById(R.id.calibrate).setOnClickListener(v -> showCalibration(true));
        findViewById(R.id.info_calibrate).setOnClickListener(v -> showCalibration(true));
        findViewById(R.id.calibration_done).setOnClickListener(v -> showCalibration(false));
        warning.setOnClickListener(v -> showCalibration(true));
        camWarning.setOnClickListener(v -> showCalibration(true));
        findViewById(R.id.nudge).setOnClickListener(v -> setNudging(!nudging));
        findViewById(R.id.nudge_done).setOnClickListener(v -> setNudging(false));
        findViewById(R.id.nudge_reset).setOnClickListener(v -> {
            yaw = 0;
            pitch = 0;
            fovScale = 1;
            overlay.setOffsets(0, 0, 1);
            saveOffsets();
            updateNudgeText();
        });
        findViewById(R.id.snapshot).setOnClickListener(v -> snapshot());
        findViewById(R.id.about).setOnClickListener(v -> showAbout());

        sensors = getSystemService(SensorManager.class);
        if (sensors != null) {
            rotationSensor = sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
            magSensor = sensors.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
            accelSensor = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        }
        locationManager = getSystemService(LocationManager.class);

        // Start from the last saved location so everything shows straight away.
        if (prefs.contains("lat")) {
            Location l = new Location("saved");
            l.setLatitude(Double.longBitsToDouble(prefs.getLong("lat", 0)));
            l.setLongitude(Double.longBitsToDouble(prefs.getLong("lon", 0)));
            l.setAltitude(prefs.getFloat("alt", 0));
            l.setAccuracy(prefs.getFloat("acc", 0));
            l.setTime(prefs.getLong("time", 0));
            location = l;
        }
        refreshModel();
    }

    @Override
    protected void onResume() {
        super.onResume();
        askedLocationThisResume = false;
        startSensors();
        if (!locationGranted() && !askedLocationThisResume && !prefs.getBoolean("asked_location", false)) {
            askedLocationThisResume = true;
            prefs.edit().putBoolean("asked_location", true).apply();
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION);
        } else if (locationGranted()) {
            startLocation();
        }
        if (inCamera && granted(Manifest.permission.CAMERA)) camera.start();
        updateMessages();
        handler.post(ticker);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(ticker);
        if (sensors != null) sensors.unregisterListener(this);
        camera.stop();
        if (locationManager != null) locationManager.removeUpdates(locationListener);
        saveOffsets();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        io.shutdown();
    }

    private boolean granted(String p) {
        return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean locationGranted() {
        return granted(Manifest.permission.ACCESS_FINE_LOCATION)
                || granted(Manifest.permission.ACCESS_COARSE_LOCATION);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == REQ_LOCATION && locationGranted()) startLocation();
        if (requestCode == REQ_CAMERA) setCameraMode(true);
        updateMessages();
    }

    private void updateMessages() {
        boolean loc = locationGranted();
        String text = null;
        if (!loc) text = getString(R.string.perm_location_denied);
        else if (locationManager != null && !locationManager.isLocationEnabled()) text = getString(R.string.location_off);
        if (text == null) {
            messagePanel.setVisibility(View.GONE);
        } else {
            message.setText(text);
            messagePanel.setVisibility(View.VISIBLE);
            if (!loc && shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)) {
                messageButton.setText(R.string.allow);
                messageButton.setOnClickListener(v -> requestPermissions(new String[]{
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION));
            } else if (!loc) {
                messageButton.setText(R.string.open_settings);
                messageButton.setOnClickListener(v -> openAppSettings());
            } else {
                messageButton.setText(R.string.open_settings);
                messageButton.setOnClickListener(v ->
                        startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)));
            }
        }

        boolean cam = granted(Manifest.permission.CAMERA);
        if (cam || !inCamera) {
            camMessagePanel.setVisibility(View.GONE);
        } else {
            camMessage.setText(R.string.perm_camera_denied);
            camMessagePanel.setVisibility(View.VISIBLE);
            if (shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) {
                camMessageButton.setText(R.string.allow);
                camMessageButton.setOnClickListener(v ->
                        requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAMERA));
            } else {
                camMessageButton.setText(R.string.open_settings);
                camMessageButton.setOnClickListener(v -> openAppSettings());
            }
        }
    }

    private void openAppSettings() {
        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", getPackageName(), null)));
    }

    // ---------------------------------------------------------------- camera mode

    private void openCamera() {
        if (!granted(Manifest.permission.CAMERA) && !prefs.getBoolean("asked_camera", false)) {
            prefs.edit().putBoolean("asked_camera", true).apply();
            requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAMERA);
            return;
        }
        setCameraMode(true);
    }

    void setCameraMode(boolean on) {
        if (on == inCamera) return;
        inCamera = on;
        cameraMode.setVisibility(on ? View.VISIBLE : View.GONE);
        infoMode.setVisibility(on ? View.GONE : View.VISIBLE);
        if (on) {
            buildPaths();
            if (granted(Manifest.permission.CAMERA)) camera.start();
        } else {
            camera.stop();
            if (nudging) setNudging(false);
        }
        if (Build.VERSION.SDK_INT >= 33) registerBack(on);
        updateMessages();
        updateMoon();
    }

    @android.annotation.TargetApi(33)
    private void registerBack(boolean on) {
        OnBackInvokedDispatcher d = getOnBackInvokedDispatcher();
        if (on && backCallback == null) {
            OnBackInvokedCallback cb = () -> setCameraMode(false);
            backCallback = cb;
            d.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb);
        } else if (!on && backCallback != null) {
            d.unregisterOnBackInvokedCallback((OnBackInvokedCallback) backCallback);
            backCallback = null;
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    @android.annotation.SuppressLint("GestureBackNavigation") // Android 13+ uses registerBack()
    public void onBackPressed() {
        // Only reached before Android 13 (newer versions use the callback above).
        if (inCamera) setCameraMode(false);
        else super.onBackPressed();
    }

    @Override
    public void onPreviewConfigured(int longPx, int shortPx, float focalMm, float cropMm) {
        cameraLayout.setPreview(longPx, shortPx, focalMm, cropMm);
    }

    @Override
    public void onCameraError(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
    }

    // ---------------------------------------------------------------- location

    private void startLocation() {
        if (locationManager == null) return;
        List<String> all = locationManager.getAllProviders();
        for (String p : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER}) {
            if (!all.contains(p)) continue;
            try {
                Location last = locationManager.getLastKnownLocation(p);
                if (last != null && now() - last.getTime() < 6 * 3600_000L) {
                    onLocation(last);
                }
                locationManager.requestLocationUpdates(p, 5000, 0, locationListener, Looper.getMainLooper());
            } catch (SecurityException | IllegalArgumentException ignored) {
                // e.g. approximate-only permission on some versions
            }
        }
    }

    void onLocation(Location l) {
        if (!isBetter(l)) return;
        location = l;
        locationLive = true;
        prefs.edit()
                .putLong("lat", Double.doubleToLongBits(l.getLatitude()))
                .putLong("lon", Double.doubleToLongBits(l.getLongitude()))
                .putFloat("alt", (float) l.getAltitude())
                .putFloat("acc", l.getAccuracy())
                .putLong("time", l.getTime())
                .apply();
        refreshModel();
    }

    private boolean isBetter(Location l) {
        if (location == null || !locationLive) return true;
        long dt = l.getTime() - location.getTime();
        if (dt > 120_000) return true;
        if (dt < -120_000) return false;
        float da = l.getAccuracy() - location.getAccuracy();
        return da < 0 || (dt > 0 && da < 50);
    }

    private double height() {
        return location != null && location.hasAltitude() ? location.getAltitude() : 0;
    }

    // ---------------------------------------------------------------- moon model

    /** Recomputes rise/set and the paths if the location moved, the day changed or the time zone changed. */
    private void refreshModel() {
        ZoneId zone = ZoneId.systemDefault();
        LocalDate date = Instant.ofEpochMilli(now()).atZone(zone).toLocalDate();
        if (location == null) {
            updateMoon();
            return;
        }
        double lat = location.getLatitude(), lon = location.getLongitude();
        declination = new GeomagneticField((float) lat, (float) lon, (float) height(), now()).getDeclination();
        overlay.setDeclination(declination);

        float[] dist = new float[1];
        if (!Double.isNaN(modelLat)) Location.distanceBetween(lat, lon, modelLat, modelLon, dist);
        boolean moved = Double.isNaN(modelLat) || dist[0] > 300;
        if (moved || !date.equals(modelDate) || !zone.equals(modelZone)) {
            modelLat = lat;
            modelLon = lon;
            modelDate = date;
            modelZone = zone;
            upcomingRise = -1;
            today = MoonCalc.day(date, zone, lat, lon, height());
            long end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
            nextRise = today.rise < 0 ? MoonCalc.nextEvent(end, true, lat, lon, height(), 2) : null;
            nextSet = today.set < 0 ? MoonCalc.nextEvent(end, false, lat, lon, height(), 2) : null;
            pathsBuiltAt = 0;
            buildPaths();
        }
        updateMoon();
    }

    /** Camera paths: the last 12 hours (faint) and the next 12 hours. */
    private void buildPaths() {
        if (location == null || !inCamera) return;
        long t = now();
        if (pathsBuiltAt != 0 && Math.abs(t - pathsBuiltAt) < 10 * 60000L) return;
        pathsBuiltAt = t;
        double lat = location.getLatitude(), lon = location.getLongitude();
        ZoneId zone = ZoneId.systemDefault();
        List<OverlayView.Track> tracks = new ArrayList<>();
        tracks.add(new OverlayView.Track(new MoonPath(t - 12 * 3600000L, t, zone, lat, lon, height()),
                getColor(R.color.path_past), false));
        tracks.add(new OverlayView.Track(new MoonPath(t, t + 12 * 3600000L, zone, lat, lon, height()),
                getColor(R.color.path_future), true));
        overlay.setTracks(tracks);
    }

    private void updatePhases(long t) {
        if (phaseTimes != null && t < phasesValidUntil) return;
        phaseTimes = new long[4];
        long first = Long.MAX_VALUE;
        for (int q = 0; q < 4; q++) {
            phaseTimes[q] = MoonCalc.nextPhase(t, q);
            first = Math.min(first, phaseTimes[q]);
        }
        lastNew = MoonCalc.previousPhase(t, 0);
        phasesValidUntil = first;
    }

    private void updateMoon() {
        long t = now();
        ZoneId zone = ZoneId.systemDefault();
        if (location != null && modelDate != null && (!Instant.ofEpochMilli(t).atZone(zone).toLocalDate().equals(modelDate)
                || !zone.equals(modelZone))) {
            refreshModel();
            return;
        }
        updatePhases(t);
        double lat = location != null ? location.getLatitude() : 0, lon = location != null ? location.getLongitude() : 0;
        moon = MoonCalc.state(t, lat, lon, height());
        if (location != null && moon.altitude < -1 && upcomingRise < t) {
            double[] r = MoonCalc.nextEvent(t, true, lat, lon, height(), 2);
            upcomingRise = r != null ? (long) r[0] : t + 3600000L; // none found: look again in an hour
        }
        if (inCamera) buildPaths();
        updateTexts();
    }

    /** Clockwise turn of the north-up picture so it matches the sky (or the hemisphere's usual view). */
    private double pictureRotation() {
        if (location == null) return 0;
        if (moon.altitude > -1) return moon.parallacticAngle;
        return location.getLatitude() < 0 ? 180 : 0;
    }

    private String phaseName(MoonCalc.Phase p) {
        switch (p) {
            case NEW: return getString(R.string.phase_new);
            case WAXING_CRESCENT: return getString(R.string.phase_waxing_crescent);
            case FIRST_QUARTER: return getString(R.string.phase_first_quarter);
            case WAXING_GIBBOUS: return getString(R.string.phase_waxing_gibbous);
            case FULL: return getString(R.string.phase_full);
            case WANING_GIBBOUS: return getString(R.string.phase_waning_gibbous);
            case LAST_QUARTER: return getString(R.string.phase_last_quarter);
            default: return getString(R.string.phase_waning_crescent);
        }
    }

    private String[] quarterNames() {
        return new String[]{getString(R.string.phase_new), getString(R.string.phase_first_quarter),
                getString(R.string.phase_full), getString(R.string.phase_last_quarter)};
    }

    private DateFormat timeFormat() {
        DateFormat f = android.text.format.DateFormat.getTimeFormat(this);
        f.setTimeZone(TimeZone.getDefault());
        return f;
    }

    private String time(long t) {
        return timeFormat().format(new Date(t));
    }

    /** Time, prefixed with "tomorrow" or a short date if it isn't today. */
    private String dayTime(long t) {
        ZoneId z = ZoneId.systemDefault();
        LocalDate d = Instant.ofEpochMilli(t).atZone(z).toLocalDate();
        LocalDate today = Instant.ofEpochMilli(now()).atZone(z).toLocalDate();
        if (d.equals(today)) return time(t);
        if (d.equals(today.plusDays(1))) return getString(R.string.tomorrow, time(t));
        return DateTimeFormatter.ofPattern("EEE MMM d", Locale.getDefault()).format(d) + ", " + time(t);
    }

    private static String compassPoint(double az) {
        return COMPASS[(int) Math.round(MoonCalc.mod360(az) / 22.5) % 16];
    }

    private static String percent(double f) {
        double p = f * 100;
        if (p >= 99.95 || p < 0.05) return String.format(Locale.getDefault(), "%.0f%%", p);
        return String.format(Locale.getDefault(), p < 10 || p > 90 ? "%.1f%%" : "%.0f%%", p);
    }

    private void updateTexts() {
        long t = now();
        ZoneId zone = ZoneId.systemDefault();
        dateTime.setText(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.FULL, FormatStyle.SHORT)
                .withLocale(Locale.getDefault())
                .format(Instant.ofEpochMilli(t).atZone(zone)));

        // phase
        MoonCalc.Phase phase = MoonCalc.phase(moon.elongation);
        phaseName.setText(phaseName(phase));
        illumination.setText(getString(R.string.illumination, percent(moon.illumination),
                getString(moon.waxing ? R.string.waxing : R.string.waning)));
        double ageDays = (t - lastNew) / 86400000.0;
        double month = (phaseTimes[0] - lastNew) / 86400000.0;
        age.setText(getString(R.string.age, ageDays, month));
        moonView.setMoon(moon.phaseAngle, moon.brightLimbAngle, pictureRotation(), moon.illumination);
        orientationNote.setText(location == null ? "" : getString(moon.altitude > -1
                ? R.string.orientation_sky : R.string.orientation_north));

        // phases list, in time order
        Integer[] order = {0, 1, 2, 3};
        Arrays.sort(order, (a, b) -> Long.compare(phaseTimes[a], phaseTimes[b]));
        String[] names = quarterNames();
        StringBuilder sb = new StringBuilder();
        DateTimeFormatter df = DateTimeFormatter.ofPattern("EEE MMM d", Locale.getDefault());
        for (int q : order) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(PHASE_SYMBOL[q]).append("  ").append(names[q]).append(" — ")
                    .append(df.format(Instant.ofEpochMilli(phaseTimes[q]).atZone(zone)))
                    .append(", ").append(time(phaseTimes[q]));
        }
        phasesText.setText(sb);

        double km = moon.distance;
        distanceText.setText(getString(R.string.distance,
                String.format(Locale.getDefault(), "%,d", Math.round(km)),
                String.format(Locale.getDefault(), "%,d", Math.round(km / 1.609344)),
                getString(km < 384400 ? R.string.perigee_close : R.string.perigee_far)));

        if (location == null) {
            riseText.setText("–");
            setText.setText("–");
            transitText.setText("–");
            riseSetNote.setText(R.string.waiting_location);
            azimuthText.setText("–");
            elevationText.setText("–");
            guidance.setText("");
            locationText.setText(R.string.waiting_location);
            compass.setMoon(Double.NaN, 0, Double.NaN, Double.NaN);
            altitudeView.setAltitude(Double.NaN);
            camMoon.setText(phaseName(phase));
            camRiseSet.setText(R.string.waiting_location);
            return;
        }

        // rise / set
        String riseStr = eventText(today.rise, today.riseAzimuth, nextRise);
        String setStr = eventText(today.set, today.setAzimuth, nextSet);
        riseText.setText(riseStr);
        setText.setText(setStr);
        if (today.transit >= 0) {
            transitText.setText(getString(today.transitAltitude >= 0 ? R.string.highest_line : R.string.highest_below,
                    time(today.transit), Math.round(today.transitAltitude), compassPoint(today.transitAzimuth)));
        } else {
            transitText.setText("–");
        }
        String zoneName = TimeZone.getDefault().getDisplayName(
                TimeZone.getDefault().inDaylightTime(new Date(t)), TimeZone.SHORT, Locale.getDefault());
        String note = getString(R.string.times_in, zoneName);
        if (today.alwaysUp) note = getString(R.string.up_all_day) + " " + note;
        if (today.alwaysDown) note = getString(R.string.down_all_day) + " " + note;
        riseSetNote.setText(note);

        // position
        int az = (int) Math.round(moon.azimuth) % 360;
        int el = (int) Math.round(moon.altitude);
        azimuthText.setText(getString(R.string.az_value, az, compassPoint(moon.azimuth)));
        elevationText.setText(el >= 0 ? getString(R.string.el_up, el) : getString(R.string.el_down, -el));
        compass.setMoon(moon.azimuth, moon.altitude,
                today.rise >= 0 ? today.riseAzimuth : (nextRise != null ? nextRise[1] : Double.NaN),
                today.set >= 0 ? today.setAzimuth : (nextSet != null ? nextSet[1] : Double.NaN));
        altitudeView.setAltitude(moon.altitude);
        updateGuidance();

        String latLon = formatLatLon(location.getLatitude(), location.getLongitude());
        String decl = String.format(Locale.getDefault(), "%.1f° %s",
                Math.abs(declination), declination >= 0 ? "E" : "W");
        if (locationLive) {
            locationText.setText(getString(R.string.location_line, latLon,
                    Math.round(location.getAccuracy()), decl));
        } else {
            String when = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                    .format(Instant.ofEpochMilli(location.getTime()).atZone(zone));
            locationText.setText(getString(R.string.location_saved, latLon, when, decl));
        }

        // camera panel
        camMoon.setText(getString(R.string.cam_moon_line, phaseName(phase), percent(moon.illumination), az,
                compassPoint(moon.azimuth), el >= 0 ? getString(R.string.el_up, el) : getString(R.string.el_down, -el)));
        camRiseSet.setText(getString(R.string.moonrise) + " " + riseStr + "\n" + getString(R.string.moonset) + " " + setStr);
        overlay.setMoon(moon.azimuth, moon.altitude);
        if (inCamera) updateMoonIcon();
    }

    private void updateMoonIcon() {
        if (moonIcon == null || Math.abs(moon.phaseAngle - moonIconPhase) > 0.5
                || Math.abs(MoonCalc.wrap180(moon.brightLimbAngle - moonIconLimb)) > 1) {
            moonIconPhase = moon.phaseAngle;
            moonIconLimb = moon.brightLimbAngle;
            moonIcon = MoonRenderer.render(Math.round(96 * getResources().getDisplayMetrics().density),
                    moonIconPhase, moonIconLimb, 0.12);
        }
        overlay.setMoonIcon(moonIcon, moon.parallacticAngle);
    }

    private String eventText(long time, double az, double[] next) {
        if (time >= 0) return getString(R.string.event_time_az, time(time), Math.round(az), compassPoint(az));
        if (next != null) return getString(R.string.event_none_next, dayTime((long) next[0]),
                Math.round(next[1]), compassPoint(next[1]));
        return getString(R.string.event_none);
    }

    /** "Turn 40° right, look 30° up." from the phone's heading. */
    private void updateGuidance() {
        if (moon == null || location == null) return;
        int el = (int) Math.round(moon.altitude);
        String look;
        if (el >= 3) look = getString(R.string.look_up, el);
        else if (el >= -1) look = getString(R.string.look_horizon);
        else look = getString(R.string.look_below, -el);
        String text;
        if (Double.isNaN(heading)) {
            text = getString(R.string.no_heading, (int) Math.round(moon.azimuth) % 360, compassPoint(moon.azimuth), look);
        } else {
            double d = MoonCalc.wrap180(moon.azimuth - heading);
            int ad = (int) Math.round(Math.abs(d));
            String turn;
            if (ad <= 5) turn = getString(R.string.straight_ahead);
            else if (ad >= 165) turn = getString(R.string.turn_around, ad);
            else turn = getString(d > 0 ? R.string.turn_right : R.string.turn_left, ad);
            text = getString(R.string.guidance, turn, look);
        }
        if (el < -1 && upcomingRise > now()) {
            text += " " + getString(R.string.guidance_rises, dayTime(upcomingRise));
        }
        guidance.setText(text);
    }

    static String formatLatLon(double lat, double lon) {
        return String.format(Locale.getDefault(), "%.5f° %s, %.5f° %s",
                Math.abs(lat), lat >= 0 ? "N" : "S", Math.abs(lon), lon >= 0 ? "E" : "W");
    }

    // ---------------------------------------------------------------- sensors

    private void startSensors() {
        if (sensors == null) return;
        if (rotationSensor != null) {
            sensors.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_GAME);
        } else if (accelSensor != null && magSensor != null) {
            sensors.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_GAME);
        }
        if (magSensor != null) {
            sensors.registerListener(this, magSensor,
                    rotationSensor != null ? SensorManager.SENSOR_DELAY_UI : SensorManager.SENSOR_DELAY_GAME);
        }
        if (rotationSensor == null && (accelSensor == null || magSensor == null)) {
            for (TextView w : new TextView[]{warning, camWarning}) {
                w.setText(R.string.no_orientation_sensor);
                w.setVisibility(View.VISIBLE);
                w.setOnClickListener(null);
            }
        }
        handler.postDelayed(this::maybePromptCalibration, 2500);
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        int type = e.sensor.getType();
        if (type == Sensor.TYPE_ROTATION_VECTOR) {
            float[] q = new float[4];
            SensorManager.getQuaternionFromVector(q, e.values); // w, x, y, z
            smooth(q);
            if (e.values.length > 4 && e.values[4] >= 0) headingAccuracyDeg = (float) Math.toDegrees(e.values[4]);
            SensorManager.getRotationMatrixFromVector(rot, new float[]{quat[1], quat[2], quat[3], quat[0]});
            applyRotation();
        } else if (type == Sensor.TYPE_MAGNETIC_FIELD) {
            fieldStrength = (float) Math.sqrt(e.values[0] * e.values[0] + e.values[1] * e.values[1]
                    + e.values[2] * e.values[2]);
            lowPass(e.values, geomag, haveGeomag);
            haveGeomag = true;
            if (e.accuracy != magAccuracy) onAccuracyChanged(e.sensor, e.accuracy);
            if (rotationSensor == null) fallbackRotation();
        } else if (type == Sensor.TYPE_ACCELEROMETER) {
            lowPass(e.values, gravity, haveGravity);
            haveGravity = true;
            fallbackRotation();
        }
    }

    private static void lowPass(float[] in, float[] out, boolean have) {
        for (int i = 0; i < 3; i++) out[i] = have ? out[i] + 0.15f * (in[i] - out[i]) : in[i];
    }

    private void fallbackRotation() {
        if (haveGravity && haveGeomag && SensorManager.getRotationMatrix(rot, null, gravity, geomag)) {
            applyRotation();
        }
    }

    private void smooth(float[] q) {
        if (!haveQuat) {
            System.arraycopy(q, 0, quat, 0, 4);
            haveQuat = true;
            return;
        }
        float dot = 0;
        for (int i = 0; i < 4; i++) dot += q[i] * quat[i];
        float sign = dot < 0 ? -1 : 1;
        float n = 0;
        for (int i = 0; i < 4; i++) {
            quat[i] += 0.3f * (sign * q[i] - quat[i]);
            n += quat[i] * quat[i];
        }
        n = (float) Math.sqrt(n);
        for (int i = 0; i < 4; i++) quat[i] /= n;
    }

    private void applyRotation() {
        int r = Surface.ROTATION_0;
        try {
            @SuppressWarnings("deprecation")
            android.view.Display d = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                    ? getDisplay() : getWindowManager().getDefaultDisplay();
            if (d != null) r = d.getRotation();
        } catch (UnsupportedOperationException ignored) {
            // no display (off-device tests); the activity is portrait-only anyway
        }
        float[] m = rot;
        if (r != Surface.ROTATION_0) {
            int x, y;
            switch (r) {
                case Surface.ROTATION_90: x = SensorManager.AXIS_Y; y = SensorManager.AXIS_MINUS_X; break;
                case Surface.ROTATION_180: x = SensorManager.AXIS_MINUS_X; y = SensorManager.AXIS_MINUS_Y; break;
                default: x = SensorManager.AXIS_MINUS_Y; y = SensorManager.AXIS_X; break;
            }
            SensorManager.remapCoordinateSystem(rot, x, y, remapped);
            m = remapped;
        }
        haveRotation = true;
        overlay.setRotation(m);
        heading = headingOf(m, declination);
        compass.setHeading(heading);
        long now = System.currentTimeMillis();
        if (now - lastHeadingText > 250) {
            lastHeadingText = now;
            updateHeadingText();
            updateGuidance();
        }
    }

    /**
     * True heading of the phone from its rotation matrix (device -> magnetic
     * world): the direction its top edge points when it's held flat, or its
     * back (the camera) points when it's held upright.
     */
    static double headingOf(float[] m, double declinationDeg) {
        double ye = m[1], yn = m[4];          // device +Y (top edge)
        double ze = -m[2], zn = -m[5];        // device -Z (out of the back)
        double hy = Math.hypot(ye, yn), hz = Math.hypot(ze, zn);
        double e = hy >= hz ? ye : ze, n = hy >= hz ? yn : zn;
        if (Math.max(hy, hz) < 1e-3) return Double.NaN;
        return MoonCalc.mod360(Math.toDegrees(Math.atan2(e, n)) + declinationDeg);
    }

    private void updateHeadingText() {
        String acc = accuracyText();
        compassStatus.setText(getString(R.string.calibrate_status, acc));
        if (!overlay.hasOrientation()) {
            viewHeading.setText("");
            return;
        }
        Projector p = overlay.projector();
        overlay.updateProjector(overlay.getWidth(), overlay.getHeight());
        double az = p.viewAzimuth();
        viewHeading.setText(getString(R.string.camera_heading, (int) Math.round(az) % 360,
                compassPoint(az), Math.round(p.viewElevation()), acc));
    }

    private String accuracyText() {
        String s;
        switch (magAccuracy) {
            case SensorManager.SENSOR_STATUS_ACCURACY_HIGH: s = getString(R.string.accuracy_high); break;
            case SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM: s = getString(R.string.accuracy_medium); break;
            case SensorManager.SENSOR_STATUS_ACCURACY_LOW: s = getString(R.string.accuracy_low); break;
            case SensorManager.SENSOR_STATUS_UNRELIABLE: s = getString(R.string.accuracy_unreliable); break;
            default: s = "checking…";
        }
        if (headingAccuracyDeg > 0 && headingAccuracyDeg < 180) {
            s += String.format(Locale.getDefault(), " (±%.0f°)", headingAccuracyDeg);
        }
        return s;
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        if (sensor.getType() != Sensor.TYPE_MAGNETIC_FIELD) return;
        magAccuracy = accuracy;
        updateWarning();
        calibrationStatus.setText(getString(R.string.calibrate_status, accuracyText()));
        compassStatus.setText(getString(R.string.calibrate_status, accuracyText()));
    }

    private boolean compassPoor() {
        return magAccuracy == SensorManager.SENSOR_STATUS_UNRELIABLE
                || magAccuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW;
    }

    private void updateWarning() {
        if (rotationSensor == null && (accelSensor == null || magSensor == null)) return;
        String w = null;
        if (compassPoor()) w = getString(R.string.compass_warning, accuracyText());
        else if (fieldStrength > 70 || (fieldStrength > 0 && fieldStrength < 20)) {
            w = getString(R.string.interference_warning, Math.round(fieldStrength));
        }
        for (TextView v : new TextView[]{warning, camWarning}) {
            v.setVisibility(w == null ? View.GONE : View.VISIBLE);
            if (w != null) v.setText(w);
        }
    }

    private void maybePromptCalibration() {
        if (!calibrationPromptShown && compassPoor() && !isFinishing()) {
            calibrationPromptShown = true;
            showCalibration(true);
        }
    }

    private void showCalibration(boolean show) {
        if (show) {
            calibrationPromptShown = true;
            calibrationStatus.setText(getString(R.string.calibrate_status, accuracyText()));
        }
        calibrationCard.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show) findViewById(R.id.figure8).invalidate();
    }

    // ---------------------------------------------------------------- nudge

    private void setNudging(boolean on) {
        nudging = on;
        nudgePanel.setVisibility(on ? View.VISIBLE : View.GONE);
        overlay.setNudgeMode(on, (y, p, s) -> {
            yaw = y;
            pitch = p;
            fovScale = s;
            updateNudgeText();
        });
        if (!on) saveOffsets();
        updateNudgeText();
    }

    private void updateNudgeText() {
        String h = getString(yaw >= 0 ? R.string.right : R.string.left, Math.abs(yaw));
        String v = getString(pitch >= 0 ? R.string.up : R.string.down, Math.abs(pitch));
        nudgeValues.setText(getString(R.string.nudge_values, h, v, Math.round(fovScale * 100)));
    }

    private void saveOffsets() {
        prefs.edit().putFloat("yaw", (float) yaw).putFloat("pitch", (float) pitch)
                .putFloat("fov_scale", (float) fovScale).apply();
    }

    // ---------------------------------------------------------------- snapshot

    private void snapshot() {
        int sw = overlay.getWidth(), sh = overlay.getHeight();
        if (sw <= 0 || sh <= 0) return;
        Bitmap cam = camera.isStreaming() ? preview.getBitmap() : null;
        // The picture is the camera frame (or the whole view without a camera), with an info band below.
        android.graphics.Rect r = cam != null
                ? new android.graphics.Rect(Math.max(0, preview.getLeft()), Math.max(0, preview.getTop()),
                        Math.min(sw, preview.getRight()), Math.min(sh, preview.getBottom()))
                : new android.graphics.Rect(0, 0, sw, sh);
        if (r.width() <= 0 || r.height() <= 0) r.set(0, 0, sw, sh);
        List<CharSequence> lines = stampLines();
        float stampH = stampHeight(lines.size());
        Bitmap out = Bitmap.createBitmap(r.width(), r.height() + Math.round(stampH), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        c.save();
        c.clipRect(0, 0, r.width(), r.height());
        c.translate(-r.left, -r.top);
        if (cam != null) {
            c.drawBitmap(cam, preview.getLeft(), preview.getTop(), null);
            cam.recycle();
        } else {
            c.drawColor(0xFF0A1220);
        }
        overlay.drawOverlay(c, sw, sh);
        c.restore();
        drawStamp(c, r.width(), r.height(), lines);

        flash.animate().cancel();
        flash.setAlpha(0.8f);
        flash.animate().alpha(0).setDuration(350).start();

        String name = "MoonPhase_" + DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
                .format(java.time.LocalDateTime.now()) + ".jpg";
        lastSnapshot = out;
        io.execute(() -> {
            String err = save(out, name);
            runOnUiThread(() -> Toast.makeText(this,
                    err == null ? getString(R.string.saved) : getString(R.string.save_failed, err),
                    Toast.LENGTH_LONG).show());
        });
    }

    /** Last snapshot bitmap (kept for tests). */
    Bitmap lastSnapshot;

    private String save(Bitmap bmp, String name) {
        ContentResolver cr = getContentResolver();
        ContentValues v = new ContentValues();
        v.put(MediaStore.Images.Media.DISPLAY_NAME, name);
        v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        v.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/MoonPhase");
        v.put(MediaStore.Images.Media.IS_PENDING, 1);
        Uri uri = null;
        try {
            uri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
            if (uri == null) return "MediaStore insert failed";
            try (OutputStream os = cr.openOutputStream(uri)) {
                if (os == null || !bmp.compress(Bitmap.CompressFormat.JPEG, 92, os)) return "write failed";
            }
            v.clear();
            v.put(MediaStore.Images.Media.IS_PENDING, 0);
            cr.update(uri, v, null, null);
            return null;
        } catch (Exception e) {
            if (uri != null) {
                try {
                    cr.delete(uri, null, null);
                } catch (Exception ignored) {
                }
            }
            return String.valueOf(e.getMessage());
        }
    }

    private List<CharSequence> stampLines() {
        List<CharSequence> lines = new ArrayList<>();
        String when = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                .format(Instant.ofEpochMilli(now()).atZone(ZoneId.systemDefault())) + " "
                + ZoneId.systemDefault().getDisplayName(TextStyle.SHORT, Locale.getDefault());
        lines.add(getString(R.string.stamp_title, when));
        lines.add(camMoon.getText());
        for (String s : camRiseSet.getText().toString().split("\n")) lines.add(s);
        lines.add(viewHeading.getText());
        lines.add(locationText.getText());
        if (Math.abs(yaw) > 0.05 || Math.abs(pitch) > 0.05 || Math.abs(fovScale - 1) > 0.005) {
            updateNudgeText();
            lines.add(nudgeValues.getText());
        }
        return lines;
    }

    private float stampHeight(int lineCount) {
        float u = getResources().getDisplayMetrics().density;
        return 10 * u * 2 + 16 * u * lineCount;
    }

    /** Info band under a snapshot. */
    private void drawStamp(Canvas c, int w, int top, List<CharSequence> lines) {
        float u = getResources().getDisplayMetrics().density;
        float lh = 16 * u, pad = 10 * u;
        Paint bg = new Paint();
        bg.setColor(0xFF101418);
        c.drawRect(0, top, w, top + stampHeight(lines.size()), bg);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTextSize(12 * u);
        float y = top + pad + 12 * u;
        for (int i = 0; i < lines.size(); i++) {
            p.setColor(i == 0 ? Color.WHITE : i == 1 ? getColor(R.color.moon) : 0xFFCFD8DC);
            p.setTypeface(i <= 1 ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            c.drawText(lines.get(i).toString(), pad, y, p);
            y += lh;
        }
    }

    // ---------------------------------------------------------------- test hooks

    /** For off-device rendering tests. */
    void setOrientationForTest(float[] rotation) {
        if (sensors != null) sensors.unregisterListener(this);
        System.arraycopy(rotation, 0, rot, 0, 9);
        applyRotation();
        updateHeadingText();
    }

    void setAccuracyForTest(int accuracy) {
        magAccuracy = accuracy;
        updateWarning();
    }

    boolean hasRotationForTest() {
        return haveRotation;
    }

    private void showAbout() {
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(R.string.app_name)
                .setIcon(R.mipmap.ic_launcher)
                .setMessage(Html.fromHtml(getString(R.string.about_html, BuildConfig.VERSION_NAME),
                        Html.FROM_HTML_MODE_LEGACY))
                .setPositiveButton(R.string.close, null)
                .show();
        TextView message = d.findViewById(android.R.id.message);
        if (message != null) {
            message.setMovementMethod(LinkMovementMethod.getInstance());
        }
    }
}
