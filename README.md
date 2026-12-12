# NekoDrama

Asian dramas, without the drama.

## v0.2.0 provider framework

NekoDrama now has a bundled, modular provider registry with independent
provider failure handling, request/provider deadlines when JavaScript timers
are available, Unicode-aware title matching, strict season/episode matching,
stream normalization and structured diagnostics. No third-party packages or
cross-file imports are used: both Nuvio and Nuvio Arc load the scraper as one
CommonJS JavaScript file.

The registry is infrastructure only. It contains no Asian drama or BL
streaming sources, and does not include unverified endpoints or access-control
bypasses. Future providers must use authorized APIs and playback sources.
Alternative-title helpers are available to those adapters; the Nuvio scraper
contract supplies only TMDB ID, media type, season and episode, not title
metadata.

## Runtime limitations

Both apps support the same `module.exports.getStreams(tmdbId, mediaType,
season, episode)` API and array-of-streams response format. Arc
`1.2.0-arc.6` and NuvioTV `1.2.0-beta.5` use a native HTTP client with 30-second
connect/read timeouts and a 60-second overall scraper execution timeout.
Arc's bundled JavaScript runtime does not provide `setTimeout`; the registry
therefore relies on the host network deadlines there. Where timers exist, the
framework applies an 18-second deadline per provider and request. Timed-out
or failed providers are logged and do not discard results from other providers.

Diagnostics contain component, event, provider ID, duration, stream count or a
generic error code only. They deliberately omit exception messages, URLs,
titles, headers and credentials.

## Big Buck Bunny smoke test

The original test remains in the manifest, for movie ID `10378`, and is
disabled by default. It returns the Big Buck Bunny sample MP4 only for that
movie request. The sample is by the Blender Foundation under CC BY 3.0:
[attribution](https://peach.blender.org/about/).

Live stream testing is intentionally skipped in this release because TMDB
search is currently malfunctioning across Nuvio clients. Prior testing in this
environment was also unable to reach the sample URL due to DNS monitoring.
Actual stream availability and playback on your Android TV remain unverified.

## Nuvio Arc installation

Add this manifest URL from **Settings → Plugins**:

`https://raw.githubusercontent.com/omelas528/NekoDrama/main/manifest.json`

Confirm the repository trust prompt. The smoke-test provider remains off until
you explicitly enable **NekoDrama Playback Test**.

## Compatibility references

- [NuvioTV manifest model](https://github.com/NuvioMedia/NuvioTV/blob/1.2.0-beta.5/app/src/main/java/com/nuvio/tv/domain/model/Plugin.kt)
- [NuvioTV runtime](https://github.com/NuvioMedia/NuvioTV/blob/1.2.0-beta.5/app/src/full/java/com/nuvio/tv/core/plugin/PluginRuntime.kt)
- [Nuvio Arc manifest model](https://github.com/ysosrs123/NuvioTV-Fork/blob/1.2.0-arc.6/app/src/main/java/com/nuvio/tv/domain/model/Plugin.kt)
- [Nuvio Arc runtime](https://github.com/ysosrs123/NuvioTV-Fork/blob/1.2.0-arc.6/app/src/full/java/com/nuvio/tv/core/plugin/PluginRuntime.kt)

## Local checks

```sh
node --check providers/nekodrama.js
node --test
```
