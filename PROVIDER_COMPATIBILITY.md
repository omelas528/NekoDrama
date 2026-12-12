# NekoDrama provider compatibility report

**Reviewed:** 2026-12-12
**Runtime baseline:** NuvioTV `1.2.0-beta.5`; Nuvio Arc `1.2.0-arc.6`

## Summary

No publicly documented, authorized direct-playback API was verified for the
requested drama services in this review. Their official sites and developer
documentation could not be fetched because DNS resolution is blocked in this
environment. This is an evidence limitation, not proof that partner APIs do
not exist. No provider has been implemented, and no private endpoints,
extractors, DRM flows or account/subscription restrictions are bypassed.

An official app or watch page is a **link**, not a direct playable stream.
Nuvio's scraper result accepts a stream URL, title, type/quality, headers and
subtitle entries; it does not document a general web-page-to-player bridge or
service sign-in API. Returning a service URL as a stream would therefore make
an unsupported playback claim.

## Service matrix

| Service / priority | Official interface found in this review | Playback classification | Authentication, regions, formats and subtitles | v0.4.0 decision |
| --- | --- | --- | --- | --- |
| GMMTV — Thai BL and drama | Official site URL identified; site and integration docs could not be fetched. | No direct third-party playback API verified. Official app/site/channel URLs are watch links unless the service documents otherwise. | API auth, account/subscription, regional rights, direct formats and subtitle languages are unverified. | No provider |
| Viki — Korean, Japanese, Taiwanese and other Asian drama/BL | Developer docs and official site could not be fetched. | No direct third-party playback API verified. Do not treat a Viki page URL as media. | All service-specific access and playback details remain unverified. | No provider |
| GagaOOLala — BL and LGBTQ+ drama | Official site could not be fetched; no official integration contract could be checked. | No direct third-party playback API verified. | Account/subscription, territory, formats and subtitles remain unverified. | No provider |
| iQIYI — Asian drama | Official site and developer materials could not be fetched. | No documented direct-playback API verified; links to the official service are not stream URLs. | Authentication, regional rights, supported stream formats and subtitle availability remain unverified. | No provider |
| WeTV — Asian drama | Official site and developer materials could not be fetched. | No documented direct-playback API verified; links to the official service are not stream URLs. | Authentication, regional rights, supported stream formats and subtitle availability remain unverified. | No provider |
| Official distributor channels (including YouTube) | YouTube's public Data API documentation describes video metadata, not direct media playback. | A YouTube watch URL is a link for YouTube's player, not a direct stream URL. No Nuvio/Arc YouTube playback contract was verified. | YouTube playback restrictions and territory/account rules remain those of YouTube; no external stream or subtitle extraction is used. | Metadata/watch links only; no provider |

Official sites checked (fetch failed at DNS resolution): [GMMTV](https://www.gmm-tv.com/),
[Viki](https://www.viki.com/), [GagaOOLala](https://www.gagaoolala.com/),
[iQIYI](https://www.iq.com/), and [WeTV](https://wetv.vip/). The YouTube
metadata reference is [Videos: list](https://developers.google.com/youtube/v3/docs/videos);
it was also unreachable in this environment.

## Nuvio / Arc metadata boundary

The inspected scraper runtime invokes
`getStreams(tmdbId, mediaType, season, episode)`. Its argument object contains
only those four values; no resolved title, aliases, year, countries or episode
metadata is supplied to the plugin. The host does have TMDB detail services,
but no plugin-facing metadata resolver was found.

Both inspected runtimes inject `TMDB_API_KEY` and provide `fetch`. Arc's
`TmdbApi` passes the v3 key as an `api_key` query parameter. Arc's native fetch
implementation logs the full request URL at request start and on successful
response; failure logs also include the URL. This means a plugin request using
`?api_key=...` can expose the key in Android logs. Sending a v3 key in an
Authorization header is not a supported substitute for TMDB's v3 query-key
authentication. The plugin does not send the v3 key in a URL.

The v0.3 metadata client only uses a host-injected value if it is
v4-JWT-shaped, sending it in an Authorization header. A regular v3 key does
not resolve metadata; content providers remain fail-closed in that case.

### Secure host-side options

1. **Preferred:** have the host resolve its already-known TMDB item and pass a
   minimal, credential-free metadata object to the scraper runtime. The host
   can reuse its native TMDB client/cache; no API credential or redundant
   plugin-side request is needed.
2. **Alternative:** redact sensitive query values (`api_key`, `access_token`,
   `token`) before every native fetch log, including request, response and
   error paths. Then a plugin may use the host's v3 key in the documented
   query parameter, without logging its value.

Neither option can be implemented from this plugin repository alone; both
require a Nuvio/Arc host change. No external hosting or paid service is needed.

## Playback contract and test status

The native result model accepts a media `url`, optional `type`, `quality`,
headers and subtitle records with `url` and `language`. This confirms the data
shape, not the playable codecs, adaptive-streaming support or subtitle
compatibility of every Android TV device. The Big Buck Bunny MP4 remains an
opt-in smoke test only. Live TMDB requests and device playback are deferred.

Arc's inspected runtime has 30-second connect/read timeouts and a 60-second
overall plugin timeout. Its JavaScript runtime has no `setTimeout`, so a plugin
cannot enforce a shorter asynchronous request timeout there.

## Evidence links

- [Arc plugin runtime](https://github.com/ysosrs123/NuvioTV-Fork/blob/1.2.0-arc.6/app/src/full/java/com/nuvio/tv/core/plugin/PluginRuntime.kt)
- [Arc TMDB API interface](https://github.com/ysosrs123/NuvioTV-Fork/blob/1.2.0-arc.6/app/src/main/java/com/nuvio/tv/data/remote/api/TmdbApi.kt)
- [Arc TMDB metadata service](https://github.com/ysosrs123/NuvioTV-Fork/blob/1.2.0-arc.6/app/src/main/java/com/nuvio/tv/core/tmdb/TmdbMetadataService.kt)
- [NuvioTV plugin runtime](https://github.com/NuvioMedia/NuvioTV/blob/1.2.0-beta.5/app/src/full/java/com/nuvio/tv/core/plugin/PluginRuntime.kt)
- [YouTube Data API: Videos list](https://developers.google.com/youtube/v3/docs/videos)
