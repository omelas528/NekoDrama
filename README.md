# NekoDrama

Asian dramas, without the drama.

Standalone Android phone and TV prototype for Android 6.0 and newer.

## Try it

Select a sample, then Play. On TV use the directional pad to navigate and
the center button to select. During playback use the center button for controls
and Back to exit. On phones tap the video for controls.

Add a stream accepts a title and direct HTTPS media URL. Use authorized MP4
or HLS media compatible with the device's Android VideoView. Web pages, DRM,
provider plugins and account login are unsupported. No drama catalog is included.
URLs and viewing progress are stored locally in app preferences. Avoid sensitive
URLs. Use Delete stream on a custom title to remove it.

Sample links point to Blender Foundation trailers hosted by W3C and Google's
Shaka Player Angel One test stream. Availability may change.

## Build

Use Android SDK 35, JDK 17 and Gradle 8.9. Run
`gradle :app:assembleDebug` from the project root. The debug APK is in
`app/build/outputs/apk/debug/`.

## Offline checks

    mkdir -p build/tests
    javac -d build/tests app/src/main/java/app/nekodrama/Entry.java tests/EntryTest.java
    java -ea -cp build/tests app.nekodrama.EntryTest

On both a phone and a TV, test playing a sample, pausing, seeking, returning
to the library and resuming. Check that saves survive relaunch, search works
and a bad URL displays an error. Device checks are pending.
