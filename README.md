# NekoDrama

Asian dramas, without the drama.

## v0.1.0 playback smoke test

This prototype contains one opt-in stream for Big Buck Bunny (TMDB movie ID
`10378`). It does not search for or provide Asian dramas yet. The sample film
is by the Blender Foundation and is available under CC BY 3.0:
[Blender Foundation attribution](https://peach.blender.org/about/).

The provider returns a stream only for that movie ID and `mediaType ===
"movie"`; all other requests return an empty list.

## Nuvio and Nuvio Arc compatibility

The manifest uses NuvioTV's native scraper-repository format: a JSON object
with a `scrapers` array, where each entry has `id`, `name`, `version`, and
`filename`. The JavaScript file is resolved relative to the manifest URL.

Both apps execute CommonJS scraper files and call
`module.exports.getStreams(tmdbId, mediaType, season, episode)`. They await its
result, which must be an array of stream objects with a `url` and preferably a
`title` (this provider also supplies `name`). The plugin runtime source at
NuvioTV `1.2.0-beta.5` and Nuvio Arc `1.2.0-arc.6` has the same Git blob, and
the scraper manifest fields used here are supported by both.

References:

- [NuvioTV manifest model](https://github.com/NuvioMedia/NuvioTV/blob/1.2.0-beta.5/app/src/main/java/com/nuvio/tv/domain/model/Plugin.kt)
- [NuvioTV runtime](https://github.com/NuvioMedia/NuvioTV/blob/1.2.0-beta.5/app/src/full/java/com/nuvio/tv/core/plugin/PluginRuntime.kt)
- [Nuvio Arc manifest model](https://github.com/ysosrs123/NuvioTV-Fork/blob/1.2.0-arc.6/app/src/main/java/com/nuvio/tv/domain/model/Plugin.kt)
- [Nuvio Arc runtime](https://github.com/ysosrs123/NuvioTV-Fork/blob/1.2.0-arc.6/app/src/full/java/com/nuvio/tv/core/plugin/PluginRuntime.kt)

## Install and test on Nuvio Arc

After this repository is pushed to `main`:

1. In Arc, open **Settings → Plugins** and add this repository URL:
   `https://raw.githubusercontent.com/omelas528/NekoDrama/main/manifest.json`
2. Confirm the repository trust prompt.
3. In the provider list, enable **NekoDrama Playback Test**. It is disabled
   by default so the test is opt-in.
4. Open the Big Buck Bunny movie entry (TMDB ID `10378`) and run the provider
   test, or open the movie and select the NekoDrama stream.
5. Start playback and confirm video, audio, seeking, and external-player
   behavior on your device.

The draft's Google-hosted sample URL was blocked in this environment by its
DNS-monitoring proxy (`403 Blocked by DNS monitoring proxy`), before a
successful request to the media origin. The URL and response format are
implemented, but live availability and playback have not been verified here.
Successful playback on your BuzzTV Android TV device still needs to be tested.

## Local checks

Run the syntax and contract tests with:

```sh
node --check providers/nekodrama.js
node --test
```
