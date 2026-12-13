# NekoDrama 0.7.0

Asian dramas, without the drama.

Standalone Kotlin app for Android phones and Android TV (API 23+).
The Android app lives on `android-app`. It runs independently of Nuvio.

## Build and install

Install JDK 17, Android SDK platform 35, platform tools and build tools 34.0.0.
Set ANDROID_HOME or set sdk.dir in an untracked local.properties. From the repository root run

```sh
python3 ci/native.py
./gradlew testMobileDebugUnitTest testTvDebugUnitTest assembleDebug lintMobileDebug lintTvDebug
adb install -r app/build/outputs/apk/mobile/debug/app-mobile-debug.apk
```

Use gradlew.bat on Windows. Gradle 8.9 is pinned by the wrapper with SHA-256 verification.
The first build needs internet access to Google Maven, Maven Central and Gradle.
After dependencies have been cached the JVM tests can run offline with
`./gradlew --offline testMobileDebugUnitTest testTvDebugUnitTest`.

The Android debug workflow runs on push, pull requests and manual dispatch.
Open the successful run under Actions and download NekoDrama-mobile or NekoDrama-tv from Artifacts.
Extract the ZIP before installing. Debug keys may differ between builds. Android
requires matching signatures to upgrade. Uninstalling clears local data.
The earlier Java prototype remains in Git history. Its preferences are not imported.

## Use

* Phones have bottom navigation. TV uses a left rail, directional focus, Select and Back.
  Use the tv build for set-top boxes with a Leanback launcher.
* Home shows a featured title and viewing history. Search filters Asian drama,
  BL and GL across five regions. Search filters local media and queries TVmaze.
  See [metadata attribution and matching](METADATA.md). Add a series to your
  watchlist independently of whether you have a source for it.
* Settings → Diagnostics contains samples. Extensions handles direct links. Add a title,
  category and an authorized HTTPS URL ending in .mp4, .mkv, .m3u8 or .mpd.
  Optional sidecar captions use .vtt or .srt. Query strings are supported.
  Open a title to play, resume, save or remove it. Library shows saved and in-progress titles.
* Quality offers automatic or supported tracks exposed by the source. A single
  video track cannot provide additional resolutions. Captions depend on available
  tracks. Container support does not guarantee a device can decode every codec.
* Open Profile → Settings to select Mocha, AMOLED black, Macchiato,
  Frappé or Latte. The video overlay retains a dark palette for contrast.
* Extensions accepts signed, declarative catalogues. Follow the
  [publisher guide](extensions/README.md) to install Open cinema and test DASH.
  The approval step pins a publisher key. Verify the fingerprint independently.

## Diagnostics

In Settings, select a check to run it manually. The internet test uses
[Cloudflare Speedtest](https://github.com/cloudflare/speedtest)'s public
download endpoint over the default network. Default and VPN tests pin the current Android network. Direct requires confirmation
and an already non-VPN default route. The empty HTTPS GET includes setup.
Choose 5, 10 or 20 seconds and 64, 256, 512 or 1024 MiB per run. Protocol
overhead is additional. The suggested bitrate leaves 30% headroom. There is no packet loss measurement.

Extension health validates signatures and API compatibility, compares local
and current catalogue versions and samples the first media response. Running
all checks includes disabled installations. The device inspector reports
MediaCodec and display advertisements, including the height advertised at
maximum width. A decoder listing cannot guarantee sustained playback.

## Player controls

Phones start in landscape unless Settings disables that preference. Rotate from
the player toolbar. Back restores the previous orientation policy and screen
brightness. Tap to reveal or hide controls. Double-tap left or right to seek.
Slide vertically on the left for window brightness or on the right for device
media volume. Lock suppresses gestures until you tap Unlock or press Back.
Fit preserves aspect ratio, Fill stretches and Zoom crops to fill the screen.

On TV press Select to reveal controls. With controls hidden, Left and Right seek.
With controls visible, navigate with the D-pad and activate the highlighted button
with Select. Back closes a panel, hides controls during playback, then exits.
The seek step is configurable in Settings. Panels list the supported tracks for
the current source. English is preferred when captions are enabled. Subtitle
size and background, colour, outline and position apply to text captions on the next
playback session. Automatic uses Media3 defaults. Low, Balanced and High
use target buffering windows of 6–15, 18–40 and 40–90 seconds. Actual amounts
depend on bitrate, memory and available content.

The player prefers hardware decoders with fallback. H.264, HEVC, VP9, AV1,
HDR10, HDR10+, HLG and Dolby Vision require compatible containers, profiles,
platform decoders and display paths. Source HDR metadata does not prove display
output. The app does not force an HDR signal or upscale SDR to HDR.

### Measurements and TV display modes

Statistics distinguish Media3 video size, decoder counters, buffer duration
and network bytes from the active format's declared metadata. Network intake
includes prefetching and other tracks. It cannot measure encoded video bitrate
in isolation. A missing value is displayed as unavailable. No episode numbers
are inferred when media metadata is absent.

Media3 uses the default SurfaceView with seamless-only frame-rate hints on TV.
Android 11+ can use Surface.setFrameRate subject to platform support, display
modes and the user's matching preference. No non-seamless switch is requested.
Android display HDR capabilities and HDR conversion policy describe device
support and policy, not the actual HDMI signal. The app reports source transfer
metadata, leaves tone mapping and dynamic-range matching to Android and the
display, and never forces HDR. Verify real output with the TV's signal display.

### Upgrading

The application ID and existing DataStore keys are unchanged. Room migration
1 → 2 adds repository, installation and watchlist tables alongside Title.
Room migration 2 → 3 adds watched and hidden flags, both initially false.
Per-episode progress uses a unique stream URL. Changing a URL starts a new
progress entry.
Use the same debug signing key as the installed APK for an in-place update.
If Android reports incompatible signatures, retain the old installation to
protect its data. Fresh GitHub runners generate their own debug keys.

## Architecture and privacy

Mobile and TV Compose Material 3 shells share a Catppuccin Mocha palette.
Store exposes Room rows and DataStore preferences as flows. Media3 ExoPlayer
uses OkHttp for HTTPS media. Playback checkpoints run every 2.5 seconds and
on pause or exit for known durations. Live streams may not support seeking.

The provider interpreter ships with the app. No downloaded executable code,
scraping, accounts, analytics, ad SDKs, paid backend or subscription is required.
Only use trusted media hosts. A playlist can request other HTTPS resources.
Users control the direct provider. URLs, including query parameters, are stored
in the app's private Room database without application-level encryption.
Avoid sensitive URLs. Media requests go directly to media hosts. TVmaze supplies
metadata and artwork. Repository inspection contacts the address you supply.

## Sample sources and verification

The sample catalog links to the W3C-hosted Blender Foundation trailers
[Sintel](https://media.w3.org/2010/05/sintel/trailer.mp4) and
[Big Buck Bunny](https://media.w3.org/2010/05/bunny/trailer.mp4) and Google's
[Shaka Player Angel One HLS demo](https://storage.googleapis.com/shaka-demo-assets/angel-one-hls/hls.m3u8).
Media is streamed from the hosts. Availability can change.

JVM tests cover signed manifests, metadata matching, URL validation, filtering,
diagnostics calculations, player state, progress, track policy and settings.
The SQLite test applies the upgrade SQL to a populated version-one fixture.
On pushes to android-app, the layout jobs launch the APK on phone and TV
emulators, check tab positions, use touch or D-pad to open Search and save
screenshots plus UI hierarchy dumps.
For device QA, install on a Galaxy S25 Ultra and BuzzTV G-Series, then check

1. Phone and TV launchers, rotation, safe areas, D-pad focus, on-screen keyboard and Back.
2. Play each trailer and the adaptive demo. Seek, pause, resume and switch quality.
3. Add an authorized MKV with WebVTT or SRT and check caption switching and error recovery.
4. Save, relaunch, search and resume. Disable samples, clear progress and remove a direct title.

These physical checks are pending for 0.5.0. Local compilation and unit tests
do not verify playback. The public Apple advanced HLS sample listed by the
Shaka demo includes 3840 × 2160 PQ HEVC variants. Testing samples on a desktop
does not establish Android decoder support or confirm HDMI output.

## Cinematic Update

Select a Continue watching thumbnail to resume directly, even when automatic
resume is disabled for detail pages. More offers restart, details, alternate
sources, mark watched or hide. Hiding keeps your place until you play again.
Completion offers a matching next episode where a numbered source exists.
Progress checkpoints run every 2.5 seconds while playing and on pause or exit.

Choose Home rows and BL priority under Settings. Search stores applied
filters locally. Use the same year for both bounds to select a single year.
Select Reset filters to restore the full list.
The player gear opens quality, speed, audio, aspect ratio and statistics.
Subtitles stay on the main overlay.

## Profile and offline library

The four tabs are Home, Search, Library and Profile. Choose a profile image
through Android’s document picker or cycle the cat colours. New images are stored as bounded JPEGs in private storage. Legacy photos retain their existing permissions. Profile → Settings → Extensions
manages signed catalogues and direct links. Settings also controls each Home
row and provides device-specific recommendations in Diagnostics.

Open a personal direct MP4 or MKV title and select Download for offline viewing.
Confirm permission and keep the app running. The source must serve a direct
public HTTPS file on port 443 without redirects. Associated SRT/VTT subtitles
are saved too. Adaptive playlists, protected streams and provider catalogues
are streaming-only. A single transfer runs at a time. Pause holds the open transfer in memory. After a lost connection or process exit, reopen the title to resume if
the server supplied a strong ETag and supports matching ranges. A full response
restarts the download. Discard partial files from the title. Inactive partials
older than seven days are cleared at startup. Completed files live in private, non-backed-up app storage.
Library → Downloads plays and removes offline copies. Playback uses the
local copy automatically until you delete it. Removing the original direct
stream also deletes its download.

## 0.5.0 Settings and builds

Gradle produces app-mobile-debug.apk and app-tv-debug.apk in the corresponding
app/build/outputs/apk/{mobile,tv}/debug directories. Each variant registers its
own launcher category. Both use app.nekodrama, so installing one replaces the
other. Use the matching signing identity to retain settings and data.

In Profile → Settings, search for Playback to switch between manual episode
sources and automatic selection. Automatic prefers recent unfinished progress
and then unwatched sources. Home controls each shelf independently.
Appearance has separate flavour and accent menus. The Subtitles preview reflects
size, position, colour, background and outline. Embedded captions may differ.

### Optional personal integrations

- [TMDB](https://developer.themoviedb.org/docs/authentication-application)
  uses a v3 API key. Search for a show in Integrations and choose a result
  to add it by external IMDb ID through TVmaze. This product uses the TMDB
  API but is not endorsed or certified by TMDB.
- [MDBList](https://api.mdblist.com/docs/) uses a personal API key.
  Connection testing calls the user endpoint. Tracking imports
  up to 20 shows at a time from /watchlist/items/show and sends valid IMDb
  IDs to the TVmaze lookup endpoint. Existing entries stay intact. Titles
  without a match are skipped. Explicitly confirmed actions send watchlist
  changes, episode watched status or progress to MDBList. Verify TMDB episode
  numbering before sending. There is no automatic history upload.
- Credentials are encrypted with Android Keystore AES-GCM, sent only to
  their respective HTTPS services and excluded from backup. Disconnect
  removes a saved credential. Revoke keys with their issuer if necessary.

### VPN and gateway limits

VPN binding pins media sockets and DNS for new playback and download sessions
to the current Android VPN. Starting a new session is required after changing
VPNs. Buffered frames may play after disconnection. Offline files are exempt.
Use Android always-on VPN and block connections without VPN for device-wide
protection. Metadata, API requests, diagnostics and artwork use normal routing.

Gateway mode is for authorised HTTPS video served by an external torrent client.
It requires a VPN for personal links and offers a separate buffer preset and an
unmetered-network requirement. The external gateway controls its own peer
traffic and VPN. NekoDrama never starts a swarm.

## Local verification in 0.6.0

Under Settings → Extensions on API 26+, inspect a magnet and supply matching
local metadata, or open a .torrent directly. Choose an authorised local video
with complete v1 piece boundaries. Media3 reads from the local descriptor
and verifies each piece before playback. This temporary session is excluded
from history. No metadata is retrieved from peers and no uploading occurs.
Android 6 and 7 retain the non-native features. Device tests are still required.

The build helper downloads the pinned FrostWire jlibtorrent 2.1.3.3 AAR
and Linux x86_64 test JNI from GitHub, checking SHA-256 before installation.
Use Linux x86_64 for the native parser tests. Notices are in app/src/main/assets/licenses.

## Version 0.7.0

In Profile → Settings, save a personal API key before testing the connection.
Saving uses local encryption and checks the stored value immediately. A failed
online test does not remove the key. Entering a replacement requires explicit
saving. Use Disconnect to remove the saved key.

Appearance, Home, Playback and Subtitles have drafts. Use Save changes at the
bottom of the section, or choose Save when leaving. VPN settings remain immediate.
Apply filters in Search and create a shelf in Home to reuse them. TV defaults
to reduced effects and manual hero navigation. Custom subtitle fonts must be
valid TTF or OTF files up to 4 MiB. Embedded image subtitles cannot be restyled.

Device transfer uses encrypted snapshots and a private code. Read
[the transfer guide](SYNC-ARCHITECTURE.md) before creating a backup.
[Performance testing](PERFORMANCE.md) describes the physical-device protocol.
