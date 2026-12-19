# Moon Phase

A moon phase and moon position app for Android. It shows tonight's Moon as it looks in your sky, moonrise and moonset with their directions, and a compass arrow that shows where to look. A camera view draws the Moon's path over the live camera picture. No ads, no tracking, and no network access. The only permissions are location and (only if you open the camera view) the camera.

<img src="docs/screenshot.png" alt="Main screen: the Moon as it looks now, phase name, percent illuminated and rise/set times" width="260"> <img src="docs/full.png" alt="The whole main screen: compass arrow, elevation gauge, next phases and details" width="150"> <img src="docs/camera.png" alt="Camera view with the Moon's path, hour marks and the Moon's current position" width="260">

<sub>Rendered off-device (no real camera, so the sky is drawn), at 40° N on Dec 19, 2026 at 7:30 PM.</sub>

**Phase**
- A picture of the Moon with its **current phase**, turned the way it looks in **your** sky right now (the tilt of the lit side changes through the night and with your latitude).
- **Phase name** (New, Waxing Crescent, First Quarter, Waxing Gibbous, Full, Waning Gibbous, Last Quarter, Waning Crescent), **percent illuminated**, **waxing or waning**, and the **Moon's age** in days.
- Dates and times of the **next new moon, first quarter, full moon and last quarter**.
- **Distance** to the Moon, and whether it's closer or farther than average.

**Rise and set**
- **Moonrise** time and **azimuth** (compass direction), **moonset** time and azimuth, and when the Moon is **highest** and how high it gets.
- On days the Moon doesn't rise or set (it happens about once a month), the next one is shown instead.

**Where to look now**
- The Moon's current **azimuth** and **elevation**.
- A **compass** that turns with the phone, with an **arrow to the Moon** and marks where it rises and sets. The marker at the top is where the phone points: its top edge when you hold it flat, its back when you hold it upright.
- Plain directions, like *Turn 35° right, look 40° up*. When the Moon is down it tells you when it rises.
- A side view **elevation gauge** showing how high to look.

**Camera view** (button at the bottom)
- The Moon's **path across the sky** over the live camera picture: the next 12 hours solid, the last 12 hours faint, with a dot and time for **every hour**, plus the **moonrise and moonset points** on the horizon.
- The **Moon's current position**, drawn with its phase. If it's out of view, an arrow at the edge points to it.
- **Calibrate** (compass figure-8 help), **Nudge** (drag/pinch, or tap the real Moon, to line the overlay up; remembered), and **Snapshot** (saves a photo with the path drawn on it to *Pictures/MoonPhase*, with an info band).

Positions come from the lunar theory in Meeus, *Astronomical Algorithms* (the main ELP-2000/82 terms, about 0.01° accuracy), corrected for where you stand on the Earth (parallax shifts the Moon by up to 1°) and for atmospheric refraction. Moonrise/moonset is when the top edge of the Moon touches the horizon. Compass directions are true north: the phone's magnetic compass is corrected with the declination for your location. The Moon picture is drawn by the app (no photo), with the maria and bright craters in their real places.

## Install

1. On your phone, open the [latest release](https://github.com/solutions418/moon-phase/releases/latest) and download `moon-phase-*.apk`.
2. Open the downloaded file. Android will ask you to allow your browser (or Files app) to install unknown apps. Allow it for that app, then go back and tap **Install**.
3. If Google Play Protect warns that it doesn't recognise the app, choose **Install anyway**. It only says this because the app isn't from the Play Store.
4. On first launch, allow location access. Camera access is asked for the first time you open the camera view.

Requires Android 10 or newer. Portrait only.

## Build from source

Needs JDK 17+ and the Android SDK (platform 36).

```
./gradlew testDebugUnitTest assembleRelease
```

The APK is written to `app/build/outputs/apk/release/`. Release signing is read from
`~/.android-keys/moon-phase.properties` (keys `storeFile`, `storePassword`, `keyAlias`,
`keyPassword`). Without that file the release APK is unsigned.

The unit tests check the Moon calculations against worked examples in Meeus and known phase times (e.g. the 2024 April 8 eclipse new moon), and render the screens off-device into `app/build/screenshots/`.

## License

GNU General Public License v3.0 or later. See [LICENSE](LICENSE).
