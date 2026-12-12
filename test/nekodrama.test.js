const assert = require('node:assert/strict');
const { test } = require('node:test');

const manifest = require('../manifest.json');
const { getStreams } = require('../providers/nekodrama.js');

test('manifest follows the Nuvio scraper repository shape', () => {
  assert.equal(manifest.name, 'NekoDrama');
  assert.equal(typeof manifest.version, 'string');
  assert.equal(manifest.scrapers.length, 1);

  const [scraper] = manifest.scrapers;
  assert.equal(scraper.filename, 'providers/nekodrama.js');
  assert.deepEqual(scraper.supportedTypes, ['movie']);
  assert.equal(scraper.enabled, false);
});

test('exports getStreams and returns a supported stream for the test movie', async () => {
  assert.equal(typeof getStreams, 'function');

  const streams = await getStreams('10378', 'movie');
  assert.equal(streams.length, 1);
  assert.equal(streams[0].title, 'Big Buck Bunny | Playback test');
  assert.equal(streams[0].url, 'https://storage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4');
  assert.equal(new URL(streams[0].url).protocol, 'https:');
});

test('returns no streams for unrelated media requests', async () => {
  assert.deepEqual(await getStreams('12345', 'movie'), []);
  assert.deepEqual(await getStreams('10378', 'tv'), []);
});
