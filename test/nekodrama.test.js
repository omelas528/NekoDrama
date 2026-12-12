const assert = require('node:assert/strict');
const { test } = require('node:test');

const manifest = require('../manifest.json');
const {
  getStreams,
  createProviderRegistry,
  normalizeTitle,
  matchesAlternativeTitle,
  parseEpisodePosition,
  matchesEpisode,
  normalizeResolution,
  normalizeQuality,
  normalizeSubtitles,
  deduplicateStreams,
} = require('../providers/nekodrama.js');

test('manifest follows the Nuvio scraper contract and keeps the smoke test opt-in', () => {
  assert.equal(manifest.name, 'NekoDrama');
  assert.equal(manifest.version, '0.2.0');
  assert.equal(manifest.description, 'Asian dramas, without the drama.');
  assert.equal(manifest.scrapers.length, 1);

  const [scraper] = manifest.scrapers;
  assert.equal(scraper.version, '0.2.0');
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
    { language: 'ko', url: 'ko.vtt' },
    { language: 'English (US)', url: 'en.vtt' },
    { language: 'ja', url: 'ja.vtt' },
    { language: 'en', url: 'en2.vtt' },
  ]);
  assert.deepEqual(subtitles.slice(0, 2).map((item) => item.language), ['English (US)', 'en']);
  assert.equal(subtitles.length, 4);
});

test('deduplicates equivalent stream URLs without changing the retained URL', () => {
  const streams = deduplicateStreams([
    { url: 'HTTPS://Example.COM:443/drama.m3u8#one', title: 'first' },
    { url: 'https://example.com/drama.m3u8#two', title: 'duplicate' },
    { url: 'https://example.com/other.m3u8', title: 'other' },
  ]);
  assert.deepEqual(streams.map((item) => item.title), ['first', 'other']);
});

test('isolates provider failures and returns healthy provider results', async () => {
  const registry = createProviderRegistry();
  registry.register({
    id: 'supports-throws',
    supports: () => { throw new Error('api_key=must-not-be-logged'); },
    search: async () => [],
  });
  registry.register({
    id: 'throws',
    search: async function () {
      throw new Error('api_key=must-not-be-logged');
    },
  });
  registry.register({
    id: 'healthy',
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
    timeoutMs: 10,
    search: () => new Promise(() => {}),
  });
  registry.register({
    id: 'fast',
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
