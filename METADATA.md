# Metadata, curation and matching

NekoDrama uses [TVmaze's public API](https://www.tvmaze.com/api) for
metadata, including series search, show images, alternative names and
numbered episodes. It requires no token. The [TMDB FAQ](https://developer.themoviedb.org/docs/faq)
describes an API key, mandatory branding and terms that depend on how the
product is used. No TMDB credentials are distributed or required.

The adapted dataset in app/src/main/assets/discover.json is based on TVmaze
show records. It is shared under [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/).
Each record links to its source. The selection, country corrections, original
titles and BL/GL labels are editorial additions. These labels are not TVmaze
genre tags. This is a curated starting selection, not a comprehensive index.
Artwork is fetched from the TVmaze CDN, subject to its owners' rights.

Live title searches send the query to TVmaze after a short typing pause.
Opening a series sends its TVmaze ID to fetch episodes, aliases and backdrops.
Requests are serialized with a minimum 600 ms interval and a 24-entry process
cache. Search results can extend beyond the curated regions. Missing fields,
including unavailable original titles, are omitted. Watchlist snapshots stay
in local storage.

Metadata never supplies playback URLs. Active signed catalogue entries must
match the season and episode. A supplied TVmaze ID must match exactly. Without
one the normalized title, original title or an alias must match along with the
premiere year. Matching does not imply rights to distribute a stream. Only add
trusted publishers that have permission for third-party playback. The included
open-film example does not provide commercial Asian dramas.

The bundled 21-show snapshot includes status, programme type, rating when
available and the number of TVmaze episodes returned by /shows/{id}?embed=episodes.
Counts include listed upcoming episodes.
Multiple values within one filter are alternatives. All active filter groups
must match. Missing data fails an active range test. Playable only checks
enabled signed catalogues against known titles, original titles and IDs.
Additional aliases are resolved when opening the full details page.

Search also offers an optional TVmaze [show index](https://www.tvmaze.com/api#show-index)
browser. Each Next or Previous action requests one ID-ordered page or uses
a cached response. Page numbers start at one in the UI and zero in the API.
The browser keeps shows with a known supported country and uses the curated
record when available. Filters apply within a page. An empty region or genre
selection on a page does not imply the end of the catalogue.
