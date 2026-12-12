# Changelog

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
