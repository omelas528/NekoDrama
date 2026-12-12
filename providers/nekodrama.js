const TEST_MOVIE_ID = '10378';
const TEST_STREAM_URL =
  'https://storage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4';

async function getStreams(tmdbId, mediaType) {
  if (String(tmdbId) !== TEST_MOVIE_ID || mediaType !== 'movie') {
    return [];
  }

  return [
    {
      name: 'NekoDrama',
      title: 'Big Buck Bunny | Playback test',
      url: TEST_STREAM_URL,
      type: 'mp4',
      language: 'en',
      provider: 'NekoDrama',
    },
  ];
}

module.exports = { getStreams };
