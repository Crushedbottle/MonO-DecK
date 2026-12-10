# MonO-DecK

**A dot-matrix, Nothing-style media player widget for your Android home screen, controlling any music app.**

## Overview

MonO-DecK is an Android app whose main purpose is a resizable 4×2 home screen widget. The widget shows what is playing in whatever music app you use (Spotify, Amazon Music, YouTube Music, local players and so on) and lets you play, pause and skip tracks from the home screen. It does this through Android's media session APIs, so it is not tied to one player.

The app installs as **Nothing Media Player** (package `com.nothingmedia.widget`). Opening it shows a small setup screen for granting Notification Access and pinning the widget.

## Key Features

**Widget**
- Resizable 4×2 home screen widget (minimum resize 180×70 dp, horizontal and vertical).
- Four separate translucent dark pills and circles on a transparent root, so the wallpaper shows between them.
- **Track pill:** circular album art converted to high-contrast grayscale, the player app name in Nothing red, and the song title and artist as single-line auto-scrolling (marquee) text. A dark vinyl placeholder is drawn when there is no art.
- **Play/Pause circle** that switches icon based on playback state.
- **Previous and Next circles.** They dim when no player session is active.
- **Progress pill** with 20 segmented bars, elapsed time in red, a dashed divider and total duration in white (`mm:ss`, or `--:--` when the duration is unknown).
- Dot-matrix icons, bars and the app name and times are drawn on a Canvas, so no font file is bundled. Characters outside the built-in 5×7 glyph table are sampled from the system font into dots.
- Tapping the track pill opens the active music app (or the setup screen if no player is cached).

**Playback and reliability**
- Works with any player that publishes a media session, via a `NotificationListenerService` and `MediaSessionManager`.
- Button taps are explicit broadcasts to the widget provider. The widget calls the active session's `transportControls`. If there is no usable session, it sends media key events (`ACTION_DOWN` and `ACTION_UP`) through `AudioManager`.
- Caches the last track title, artist, app package and monochrome album art (SharedPreferences plus a PNG in internal storage), so the widget keeps showing the last track when playback stops or the player is closed.
- Album art is read from the session metadata bitmaps, or from local `content://`, `file://` and `android.resource://` URIs. HTTP art URLs are not fetched.
- The progress bar ticks once per second only while the state is `STATE_PLAYING` and the screen is interactive. The tick redraws only the progress bitmap, so the title marquee isn't restarted.

**Setup screen**
- Status badge showing whether Notification Access is enabled.
- Button to open the system notification listener settings.
- Button to open App Info, with a note about **Allow restricted settings** for sideloaded installs.
- **Request Pin Widget** button (`AppWidgetManager.requestPinAppWidget()`).

## Screenshots

<!-- Add images to docs/screenshots/ and update the paths below. -->

| Widget | Setup screen |
|:------:|:------------:|
| _Screenshot coming soon_ | _Screenshot coming soon_ |

## Tech Stack & Dependencies

| Area | Details |
|---|---|
| Language | Kotlin 2.0.21 |
| Build | Android Gradle Plugin 8.7.3, Gradle 8.9 (Kotlin DSL), JDK 17 |
| Android versions | `minSdk` 26, `targetSdk` 35, `compileSdk` 35 |
| UI | Platform views and `RemoteViews` (App Widget), Material theme (`android:Theme.Material.NoActionBar`), custom Canvas rendering. No Jetpack Compose. |
| Libraries | `androidx.core:core-ktx:1.15.0` (the only declared dependency) |
| Android APIs | `AppWidgetProvider`, `NotificationListenerService`, `MediaSessionManager` / `MediaController`, `AudioManager`, `SharedPreferences` |
| CI | GitHub Actions (`actions/checkout@v4`, `setup-java@v4`, `gradle/actions/setup-gradle@v4`, `upload-artifact@v4`) |

**Permissions:** no `uses-permission` entries. The service is protected by `android.permission.BIND_NOTIFICATION_LISTENER_SERVICE`, and the user must enable Notification Access manually. A `<queries>` block for launcher intents lets the app resolve music app names and launch intents on Android 11+.

## Project Structure

```
app/src/main/java/com/nothingmedia/widget/
├── MainActivity.kt          # setup screen
├── MediaWidgetProvider.kt   # widget provider + button broadcasts
├── WidgetUpdater.kt         # widget layout building, click intents, partial updates
├── MediaListenerService.kt  # media session tracking, caching, 1 Hz ticker
├── MediaSessions.kt         # session lookup and selection
├── MediaStateStore.kt       # cached track / playback state / art
├── DotRenderer.kt           # dot-matrix text, icons, pills, progress bars
└── ArtUtils.kt              # monochrome conversion and art URI loading
```

## Build & Setup

No API keys or secrets are required.

### Android Studio
1. Clone the repo:
   ```bash
   git clone https://github.com/Crushedbottle/MonO-DecK.git
   ```
2. Open the folder in Android Studio (JDK 17). Let Gradle sync. Android Studio creates `local.properties` with your SDK path automatically.
3. Run the `app` configuration on a device or emulator.

### Command line
```bash
./gradlew assembleDebug
```
The APK is written to `app/build/outputs/apk/debug/`.

> `gradle-wrapper.jar` is not committed to the repo. If `./gradlew` fails, generate it once with `gradle wrapper --gradle-version 8.9`, or build through Android Studio.

### GitHub Actions
`.github/workflows/build.yml` runs on pushes to `main`/`master`, pull requests and manual dispatch. It builds the debug APK (generating the wrapper jar if it's missing) and uploads it as the **NothingMediaPlayer-debug-apk** artifact.

### Using the app
1. Open the app and tap **Open notification access**, then enable it for the app. If the toggle is greyed out (sideloaded APK), open **App Info → ⋮ → Allow restricted settings** first.
2. Tap **Request Pin Widget**, or long-press the home screen and add the widget from **Widgets**.
3. Play something in any music app.

## License

No `LICENSE` file is present in the repository yet. License: TBD.
