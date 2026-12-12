const assert = require('node:assert/strict');
const { test } = require('node:test');

const manifest = require('../manifest.json');
const {
  getStreams,
  createProviderRegistry,
  resolveTmdbMetadata,
  matchesMetadataIdentity,
  normalizeTitle,
  matchesAlternativeTitle,
  parseEpisodePosition,
  matchesEpisode,
  normalizeResolution,
  normalizeQuality,
  normalizeSubtitles,
  deduplicateStreams,
  isValidStreamUrl,
} = require('../providers/nekodrama.js');

test('manifest follows the Nuvio scraper contract and keeps the smoke test opt-in', () => {
  assert.equal(manifest.name, 'NekoDrama');
  assert.equal(manifest.version, '0.3.0');
  assert.equal(manifest.description, 'Asian dramas, without the drama.');
  assert.equal(manifest.scrapers.length, 1);

  const [scraper] = manifest.scrapers;
  assert.equal(scraper.version, '0.3.0');
  assert.equal(scraper.filename, 'providers/nekodrama.js');
  assert.deepEqual(scraper.supportedTypes, ['movie']);
  assert.equal(scraper.enabled, false);
});

test('CommonJS scraper export returns the retained Big Buck Bunny test stream', async () => {
  assert.equal(typeof getStreams, 'function');
  const streams = await getStreams('10378', 'movie');
  assert.equal(streams.length, 1);
  assert.equal(streams[0].title, 'Big Buck Bunny | Playback test');
  assert.equal(streams[0].url, 'https://storage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4');
  assert.equal(new URL(streams[0].url).protocol, 'https:');
  assert.deepEqual(await getStreams('12345', 'movie'), []);
  assert.deepEqual(await getStreams('10378', 'tv'), []);
});

test('normalizes Latin accents and title punctuation', () => {
  assert.equal(normalizeTitle('  Café: My—Drama! '), 'cafe my drama');
});

test('normalizes Korean, Chinese, Japanese and Thai without dropping their scripts', () => {
  assert.equal(normalizeTitle('사랑의 불시착'), '사랑의 불시착');
  assert.equal(normalizeTitle('长相思'), '长相思');
  assert.equal(normalizeTitle('君の名は。'), '君の名は');
  assert.equal(normalizeTitle('รักแห่งสยาม'), 'รักแห่งสยาม');
});

test('normalizes full-width forms and matches known alternative titles', () => {
  assert.equal(normalizeTitle('ＡＬＩＣＥ：ＩＮ　ＢＯＲＤＥＲＬＡＮＤ'), 'alice in borderland');
  assert.equal(
    matchesAlternativeTitle(['Crash Landing on You', '사랑의 불시착'], ['사랑의 불시착']),
    true,
  );
  assert.equal(matchesAlternativeTitle('Crash Landing on You', 'Queen of Tears'), false);
});

test('parses episode positions including season-zero specials', () => {
  assert.deepEqual(parseEpisodePosition('Drama.Name.S02E03.1080p'), { season: 2, episode: 3 });
  assert.deepEqual(parseEpisodePosition('Drama 2x03'), { season: 2, episode: 3 });
  assert.deepEqual(parseEpisodePosition('Drama Special 2'), { season: 0, episode: 2 });
  assert.equal(matchesEpisode({ season: 0, episode: 2 }, { title: 'Drama Special 2' }), true);
  assert.equal(matchesEpisode({ season: 0, episode: 2 }, { title: 'Drama S01E02' }), false);
  assert.equal(matchesEpisode({ season: 2, episode: 3 }, { title: 'Drama S02E04' }), false);
  assert.equal(matchesEpisode({ season: 2, episode: 3 }, { title: 'Drama' }), false);
  assert.equal(matchesEpisode({ season: 2, episode: 3 }, { season: 2, episode: 3 }), true);
});

test('normalizes common resolution and quality labels', () => {
  assert.equal(normalizeResolution('UHD 4K'), '2160p');
  assert.equal(normalizeResolution('Full HD'), '1080p');
  assert.equal(normalizeResolution('HDTV 720'), '720p');
  assert.equal(normalizeQuality('Blu-ray 1080P'), '1080p BluRay');
  assert.equal(normalizeQuality('WEB-DL 2160p HDR10'), '2160p WEB-DL HDR');
  assert.equal(normalizeQuality('unknown'), null);
});

test('puts English subtitles first without dropping other languages', () => {
  const subtitles = normalizeSubtitles([
    { language: 'ko', url: 'https://subs.example/ko.vtt' },
    { language: 'English (US)', url: 'https://subs.example/en.vtt' },
    { language: 'ja', url: 'https://subs.example/ja.vtt' },
    { language: 'en', url: 'https://subs.example/en2.vtt' },
    { language: 'en', url: 'javascript:alert(1)' },
    { language: '', url: 'https://example.com/no-language.vtt' },
  ]);
  assert.deepEqual(subtitles.slice(0, 2).map((item) => item.language), ['English (US)', 'en']);
  assert.equal(subtitles.length, 4);
});

test('accepts only credential-free HTTP(S) stream URLs', () => {
  assert.equal(isValidStreamUrl('https://cdn.example/drama.m3u8'), true);
  assert.equal(isValidStreamUrl('http://cdn.example:8080/drama.mp4'), true);
  assert.equal(isValidStreamUrl('javascript:alert(1)'), false);
  assert.equal(isValidStreamUrl('file:///etc/passwd'), false);
  assert.equal(isValidStreamUrl('https://user:password@cdn.example/video'), false);
  assert.equal(isValidStreamUrl('https://cdn.example:99999/video'), false);
  assert.equal(isValidStreamUrl('https://bad host/video'), false);
});

test('deduplicates equivalent stream URLs without changing the retained URL', () => {
  const streams = deduplicateStreams([
    { url: 'HTTPS://Example.COM:443/drama.m3u8#one', title: 'first' },
    { url: 'https://example.com/drama.m3u8#two', title: 'duplicate' },
    { url: 'https://example.com/other.m3u8', title: 'other' },
  ]);
  assert.deepEqual(streams.map((item) => item.title), ['first', 'other']);
});

test('resolves movie metadata with original and alternative titles without query credentials', async () => {
  const requests = [];
  const responses = {
    'https://api.themoviedb.org/3/movie/42': {
      id: 42,
      title: 'The Same Name',
      original_title: '이름이 같은 영화',
      original_language: 'ko',
      release_date: '2021-08-03',
      production_countries: [{ iso_3166_1: 'KR', name: 'South Korea' }],
    },
    'https://api.themoviedb.org/3/movie/42/alternative_titles': {
      id: 42,
      titles: [
        { iso_3166_1: 'TH', title: 'ชื่อเดียวกัน' },
        { iso_3166_1: 'US', title: 'The Same Name' },
      ],
    },
  };
  const metadata = await resolveTmdbMetadata('42', 'movie', null, null, {
    authToken: 'header.payload.signature',
    fetch: async (url, options) => {
      requests.push({ url, options });
      return { ok: true, json: async () => responses[url] };
    },
  });

  assert.deepEqual(metadata, {
    tmdbId: '42',
    mediaType: 'movie',
    title: 'The Same Name',
    originalTitle: '이름이 같은 영화',
    originalLanguageTitle: '이름이 같은 영화',
    alternativeTitles: ['ชื่อเดียวกัน'],
    releaseYear: 2021,
    originalLanguage: 'ko',
    countries: [{ code: 'KR', name: 'South Korea' }],
    episode: null,
  });
  assert.equal(requests.length, 2);
  assert.ok(requests.every(({ url }) => !url.includes('api_key=') && !url.includes('signature')));
  assert.ok(requests.every(({ options }) => options.headers.Authorization === 'Bearer header.payload.signature'));
});

test('resolves TV metadata and exact season-zero episode details', async () => {
  const responses = {
    'https://api.themoviedb.org/3/tv/77': {
      id: 77,
      name: 'รักแห่งสยาม',
      original_name: 'รักแห่งสยาม',
      original_language: 'th',
      first_air_date: '2020-12-01',
      origin_country: ['TH'],
    },
    'https://api.themoviedb.org/3/tv/77/alternative_titles': {
      results: [{ iso_3166_1: 'KR', title: '사랑의 시암' }],
    },
    'https://api.themoviedb.org/3/tv/77/season/0/episode/1': {
      season_number: 0,
      episode_number: 1,
      name: 'ตอนพิเศษ',
      air_date: '2020-12-02',
      runtime: 45,
    },
  };
  const metadata = await resolveTmdbMetadata('77', 'tv', 0, 1, {
    authToken: 'header.payload.signature',
    fetch: async (url) => ({ ok: true, json: async () => responses[url] }),
  });

  assert.equal(metadata.mediaType, 'tv');
  assert.equal(metadata.title, 'รักแห่งสยาม');
  assert.deepEqual(metadata.alternativeTitles, ['사랑의 시암']);
  assert.equal(metadata.releaseYear, 2020);
  assert.deepEqual(metadata.countries, [{ code: 'TH', name: '' }]);
  assert.deepEqual(metadata.episode, {
    seasonNumber: 0,
    episodeNumber: 1,
    title: 'ตอนพิเศษ',
    airDate: '2020-12-02',
    runtimeMinutes: 45,
  });
});

test('rejects metadata episode results that do not match the requested episode', async () => {
  const responses = {
    'https://api.themoviedb.org/3/tv/77': {
      id: 77,
      name: 'Series',
      original_name: 'Series',
      original_language: 'ko',
      first_air_date: '2020-01-01',
      origin_country: ['KR'],
    },
    'https://api.themoviedb.org/3/tv/77/alternative_titles': { results: [] },
    'https://api.themoviedb.org/3/tv/77/season/1/episode/2': {
      season_number: 1,
      episode_number: 3,
      name: 'Wrong episode',
    },
  };
  const metadata = await resolveTmdbMetadata('77', 'tv', 1, 2, {
    authToken: 'header.payload.signature',
    fetch: async (url) => ({ ok: true, json: async () => responses[url] }),
  });
  assert.equal(metadata, null);
});

test('rejects remakes and identical-title works with different TMDB identities', () => {
  const original = {
    tmdbId: '100',
    mediaType: 'tv',
    title: 'Boys Over Flowers',
    originalTitle: '꽃보다 남자',
    alternativeTitles: ['Hana Yori Dango'],
    releaseYear: 2009,
    originalLanguage: 'ko',
    countries: [{ code: 'KR' }],
  };
  const remake = {
    tmdbId: '200',
    mediaType: 'tv',
    title: 'Boys Over Flowers',
    originalTitle: '花より男子',
    alternativeTitles: ['Hana Yori Dango'],
    releaseYear: 2018,
    originalLanguage: 'ja',
    countries: [{ code: 'JP' }],
  };
  assert.equal(matchesMetadataIdentity(original, remake), false);
  assert.equal(matchesMetadataIdentity(original, Object.assign({}, original)), true);
  assert.equal(
    matchesMetadataIdentity(original, {
      mediaType: 'tv',
      title: 'Hana Yori Dango',
      releaseYear: 2009,
      originalLanguage: 'ko',
      countries: [{ code: 'KR' }],
    }),
    true,
  );
  assert.equal(
    matchesMetadataIdentity(original, {
      mediaType: 'tv',
      title: 'Hana Yori Dango',
      releaseYear: 2009,
      originalLanguage: 'ja',
      countries: [{ code: 'JP' }],
    }),
    false,
  );
});

test('provider results require matching metadata and strip it before returning streams', async () => {
  const registry = createProviderRegistry();
  registry.register({
    id: 'identity-check',
    search: async () => [
      {
        url: 'https://example.com/remake.m3u8',
        title: 'Same title S01E02',
        metadata: {
          tmdbId: '200',
          mediaType: 'tv',
          title: 'Same title',
          releaseYear: 2018,
          originalLanguage: 'ja',
          countries: ['JP'],
        },
      },
      {
        url: 'https://example.com/original.m3u8',
        title: 'Original S01E02',
        metadata: {
          tmdbId: '100',
          mediaType: 'tv',
          title: 'Original',
          releaseYear: 2009,
          originalLanguage: 'ko',
          countries: ['KR'],
        },
      },
    ],
  });

  const results = await registry.search({
    mediaType: 'tv',
    season: 1,
    episode: 2,
    metadata: {
      tmdbId: '100',
      mediaType: 'tv',
      title: 'Original',
      originalTitle: '원작',
      alternativeTitles: ['Shared alias'],
      releaseYear: 2009,
      originalLanguage: 'ko',
      countries: ['KR'],
    },
  });
  assert.equal(results.length, 1);
  assert.equal(results[0].url, 'https://example.com/original.m3u8');
  assert.equal(Object.hasOwn(results[0], 'metadata'), false);
});

test('does not execute content providers when TMDB identity metadata is unavailable', async () => {
  let called = false;
  const registry = createProviderRegistry();
  registry.register({
    id: 'metadata-required',
    search: async () => {
      called = true;
      return [{ url: 'https://example.com/unverified.m3u8', title: 'Unverified' }];
    },
  });
  assert.deepEqual(await registry.search({ tmdbId: '123', mediaType: 'tv' }), []);
  assert.equal(called, false);
});

test('does not send an injected v3 key in a request URL', async () => {
  const previousKey = globalThis.TMDB_API_KEY;
  const previousFetch = globalThis.fetch;
  let fetchCalled = false;
  globalThis.TMDB_API_KEY = 'injected-v3-key';
  globalThis.fetch = async () => {
    fetchCalled = true;
    throw new Error('unexpected network request');
  };
  try {
    assert.deepEqual(await getStreams('12345', 'movie'), []);
    assert.equal(fetchCalled, false);
  } finally {
    if (previousKey === undefined) delete globalThis.TMDB_API_KEY;
    else globalThis.TMDB_API_KEY = previousKey;
    globalThis.fetch = previousFetch;
  }
});

test('isolates provider failures and returns healthy provider results', async () => {
  const registry = createProviderRegistry();
  registry.register({
    id: 'supports-throws',
    requiresMetadata: false,
    supports: () => { throw new Error('api_key=must-not-be-logged'); },
    search: async () => [],
  });
  registry.register({
    id: 'throws',
    requiresMetadata: false,
    search: async function () {
      throw new Error('api_key=must-not-be-logged');
    },
  });
  registry.register({
    id: 'healthy',
    requiresMetadata: false,
    search: async function () {
      return [{ url: 'https://example.com/episode.m3u8', title: 'Show S01E02' }];
    },
  });

  const originalLog = console.log;
  const logs = [];
  console.log = (line) => logs.push(String(line));
  try {
    const results = await registry.search({ season: 1, episode: 2 });
    assert.equal(results.length, 1);
    assert.equal(results[0].title, 'Show S01E02');
    assert.equal(logs.some((line) => line.includes('api_key=must-not-be-logged')), false);
    assert.ok(logs.some((line) => line.includes('"event":"provider_error"')));
  } finally {
    console.log = originalLog;
  }
});

test('times out a slow provider without blocking another provider', async () => {
  const registry = createProviderRegistry();
  registry.register({
    id: 'slow',
    requiresMetadata: false,
    timeoutMs: 10,
    search: () => new Promise(() => {}),
  });
  registry.register({
    id: 'fast',
    requiresMetadata: false,
    timeoutMs: 100,
    search: async () => [{ url: 'https://example.com/fast.m3u8', title: 'Fast' }],
  });

  const startedAt = Date.now();
  const results = await registry.search({});
  assert.ok(Date.now() - startedAt < 500);
  assert.deepEqual(results.map((item) => item.title), ['Fast']);
});

test('applies the per-provider timeout to fetch requests', async () => {
  const registry = createProviderRegistry();
  registry.register({
    id: 'fetch-timeout',
    requiresMetadata: false,
    timeoutMs: 10,
    search: async function (context) {
      await context.fetch('https://example.invalid/slow');
      return [];
    },
  });

  const originalFetch = global.fetch;
  global.fetch = () => new Promise(() => {});
  const originalLog = console.log;
  console.log = () => {};
  try {
    assert.deepEqual(await registry.search({}), []);
  } finally {
    global.fetch = originalFetch;
    console.log = originalLog;
  }
});
