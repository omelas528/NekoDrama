# Changelog

## 0.3.0

- Added TMDB-ID metadata resolution for movie/TV titles, original titles,
  alternative titles, years, countries and exact episode details. The resolver
  only uses an injected v4 bearer token; it does not place credentials in URLs.
- Added remake/identity safeguards using TMDB IDs, exact aliases, release year,
  original language and country overlap.
- Added credential-free HTTP(S) URL validation and subtitle URL/language checks.
- Audited the Arc runtime's fetch, logging and timeout behavior. No service
  provider was enabled because official direct-playback interfaces and
  permissions could not be verified in this environment.
- Added offline metadata, multilingual-alias, remake, URL and episode tests.
- Live TMDB and device playback tests remain deferred.

## 0.2.0

- Added a bundled provider registry with provider-level timeout handling and
  independent failure isolation.
- Added Unicode-aware title normalization for Korean, Chinese, Japanese,
  Thai and other supported scripts, plus alternative-title matching helpers.
- Added strict season/episode validation, including season-zero specials.
- Added stream URL deduplication, resolution/quality normalization and English
  subtitle preference.
- Added structured diagnostics that avoid logging error messages, URLs,
  headers or credentials.
- Added offline tests with mock providers. Retained the Big Buck Bunny smoke
  test as disabled by default.
- No live playback check was performed; see README for current runtime and
  testing limitations.
