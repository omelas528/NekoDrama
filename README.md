# NekoDrama 0.1.0

Asian dramas, without the drama.

Standalone Kotlin app for Android phones and Android TV (API 23+).
The Android app lives on `android-app`. It runs independently of Nuvio.

## Build and install

Install JDK 17, Android SDK platform 35, platform tools and build tools 34.0.0.
Set ANDROID_HOME or set sdk.dir in an untracked local.properties. From the repository root run

```sh
./gradlew testDebugUnitTest assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Use gradlew.bat on Windows. Gradle 8.9 is pinned by the wrapper with SHA-256 verification.
The first build needs internet access to Google Maven, Maven Central and Gradle.
After dependencies have been cached the JVM tests can run offline with
`./gradlew --offline testDebugUnitTest`.

The Android debug workflow runs on push, pull requests and manual dispatch.
Open the successful run under Actions and download NekoDrama-debug from Artifacts.
Extract the ZIP before installing. Debug keys may differ between builds. Android
requires matching signatures to upgrade. Uninstalling clears local data.
The earlier Java prototype remains in Git history. Its preferences are not imported.

## Use

* Phones have bottom navigation. TV uses a left rail, directional focus, Select and Back.
  Settings can override TV detection for set-top boxes.
* Home shows a featured title and viewing history. Discover filters Asian drama,
  BL and GL. These categories start empty. Search filters the local catalog.
* Extensions controls the sample provider and direct link entry. Add a title,
  category and an authorized HTTPS URL ending in .mp4, .mkv or .m3u8.
  Optional sidecar captions use .vtt or .srt. Query strings are supported.
  Open a title to play, resume, save or remove it. Library shows saved and in-progress titles.
* Quality offers automatic or supported tracks exposed by the source. A single
  video track cannot provide additional resolutions. Captions depend on available
  tracks. Container support does not guarantee a device can decode every codec.
* Settings controls resume, subtitles, TV layout and progress clearing.

## Architecture and privacy

Compose Material 3 and Compose for TV share a Catppuccin Mocha palette.
Store exposes Room rows and DataStore preferences as flows. Media3 ExoPlayer
uses OkHttp for HTTPS media. Playback checkpoints run every five seconds and
on pause or exit for known durations. Live streams may not support seeking.

Provider implementations ship with the app. No downloaded executable code,
scraping, accounts, analytics, ad SDKs, paid backend or subscription is required.
Only use trusted media hosts. A playlist can request other HTTPS resources.
Users control the direct provider. URLs, including query parameters, are stored
in the app's private Room database without application-level encryption.
Avoid sensitive URLs. Requests go directly to the media hosts.

## Sample sources and verification

The sample catalog links to the W3C-hosted Blender Foundation trailers
[Sintel](https://media.w3.org/2010/05/sintel/trailer.mp4) and
[Big Buck Bunny](https://media.w3.org/2010/05/bunny/trailer.mp4) and Google's
[Shaka Player Angel One HLS demo](https://storage.googleapis.com/shaka-demo-assets/angel-one-hls/hls.m3u8).
Media is streamed from the hosts. Availability can change.

JVM tests cover provider isolation, metadata, URLs, filtering and resume arithmetic.
For device QA, install on a Galaxy S25 Ultra and BuzzTV G-Series, then check

1. Phone and TV launchers, rotation, safe areas, D-pad focus, on-screen keyboard and Back.
2. Play each trailer and the adaptive demo. Seek, pause, resume and switch quality.
3. Add an authorized MKV with WebVTT or SRT and check caption switching and error recovery.
4. Save, relaunch, search and resume. Disable samples, clear progress and remove a direct title.

These device checks are pending. Local compilation and unit tests do not verify playback.
