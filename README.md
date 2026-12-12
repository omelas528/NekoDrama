# NekoDrama

Asian dramas, without the drama.

## v0.4.0 provider integration status

The v0.4.0 review could not verify a publicly documented, authorized
direct-playback API for the requested Asian drama and BL services in this
research environment. DNS restrictions prevented access to official provider
documentation, so this is not a conclusion that compatible APIs do not exist.
No provider has been added; watch-page/app links are not treated as media
streams. See the [provider compatibility report](PROVIDER_COMPATIBILITY.md)
for service-by-service findings, format/authentication uncertainties, runtime
evidence, and the host changes needed to safely support TMDB v3 credentials.

## Metadata and matching

The bundled scraper now resolves movie or TV metadata from a TMDB ID: localized
and original titles, alternative titles, original language, release year,
countries, media type and requested episode details. The resolver uses the
TMDB details, alternative-titles and TV season/episode endpoints; it does not
use TMDB search. It is called for ordinary requests only when a bearer token
is available, and live TMDB testing remains deferred.

Nuvio and Arc pass `tmdbId`, `mediaType`, `season` and `episode` to
`getStreams`, expose a fetch implementation, and inject `TMDB_API_KEY`. The
inspected Arc app's own TMDB client passes that value as a v3 `api_key` query
parameter, while its plugin runtime logs fetch URLs. To avoid putting a
credential in those logs, NekoDrama does not send the v3 key in a URL. It
uses the injected value only if it is a TMDB v4 JWT-shaped read token, sent
in the `Authorization` header. If the host supplies only a v3 API key, metadata
resolution returns unavailable without making a request. No key is embedded
in this repository. A future host-side metadata bridge that does not log
credentials would allow safe use of the host's v3 key. Content providers
require resolved identity metadata by default and fail closed when it is
unavailable; only the isolated Big Buck Bunny smoke-test adapter bypasses it.

Provider results are rejected when their metadata disagrees with the target.
Different TMDB IDs never match; without IDs, matching requires an exact
normalized title/alias, release year, original language, and (when known)
overlapping country codes. TV results must also identify the exact requested
season and episode, including season-zero specials. URL checks reject
non-HTTP(S), malformed and credential-bearing URLs; subtitle URLs and language
labels are checked before English-first sorting. Resolution/quality labels
are normalized and equivalent stream URLs are deduplicated.

## Runtime limitations

Arc `1.2.0-arc.6` and NuvioTV `1.2.0-beta.5` use a native HTTP client with
30-second connect/read timeouts and a 60-second overall scraper execution
timeout. Arc's bundled JavaScript runtime has no `setTimeout`; per-provider
JavaScript deadlines therefore cannot interrupt pending Arc fetches. The
framework catches a failed provider independently, and Arc's native fetch
timeouts bound network requests. Where JavaScript timers exist, the registry
also applies its 18-second provider/request deadline.

Diagnostics contain only component, event, provider ID, duration, stream
count or a generic error code. They omit error messages, URLs, response
headers and credentials.

## Big Buck Bunny smoke test

The opt-in test remains available for movie ID `10378` and is disabled by
default in the manifest. It returns the Big Buck Bunny sample MP4 only for that
movie request. The sample is by the Blender Foundation under CC BY 3.0:
[attribution](https://peach.blender.org/about/).

Live TMDB search and device playback testing are deferred. The v0.2.0
environment could not reach the sample URL due to DNS monitoring, and playback
on your Android TV has not been verified.

## Nuvio Arc installation

Add this manifest URL from **Settings → Plugins**:

`https://raw.githubusercontent.com/omelas528/NekoDrama/main/manifest.json`

Confirm the repository trust prompt. The playback smoke test remains off until
you explicitly enable **NekoDrama Playback Test**.

## Compatibility references

- [NuvioTV manifest model](https://github.com/NuvioMedia/NuvioTV/blob/1.2.0-beta.5/app/src/main/java/com/nuvio/tv/domain/model/Plugin.kt)
- [NuvioTV runtime](https://github.com/NuvioMedia/NuvioTV/blob/1.2.0-beta.5/app/src/full/java/com/nuvio/tv/core/plugin/PluginRuntime.kt)
- [NuvioTV TMDB client](https://github.com/NuvioMedia/NuvioTV/blob/1.2.0-beta.5/app/src/main/java/com/nuvio/tv/data/remote/api/TmdbApi.kt)
- [Nuvio Arc manifest model](https://github.com/ysosrs123/NuvioTV-Fork/blob/1.2.0-arc.6/app/src/main/java/com/nuvio/tv/domain/model/Plugin.kt)
- [Nuvio Arc runtime](https://github.com/ysosrs123/NuvioTV-Fork/blob/1.2.0-arc.6/app/src/full/java/com/nuvio/tv/core/plugin/PluginRuntime.kt)
- [Nuvio Arc TMDB client](https://github.com/ysosrs123/NuvioTV-Fork/blob/1.2.0-arc.6/app/src/main/java/com/nuvio/tv/data/remote/api/TmdbApi.kt)

## Local checks

```sh
node --check providers/nekodrama.js
node --test
```
