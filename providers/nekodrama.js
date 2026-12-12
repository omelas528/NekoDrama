const TEST_MOVIE_ID = '10378';
const TEST_STREAM_URL =
  'https://storage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4';
const DEFAULT_PROVIDER_TIMEOUT_MS = 18000;

function logDiagnostic(event, providerId, fields) {
  if (typeof console === 'undefined' || typeof console.log !== 'function') return;

  const record = Object.assign(
    { component: 'NekoDrama', event: event, provider: providerId },
    fields || {},
  );
  console.log('[NekoDrama] ' + JSON.stringify(record));
}

function normalizeTitle(value) {
  let normalized = String(value == null ? '' : value);
  if (typeof normalized.normalize === 'function') {
    normalized = normalized.normalize('NFKC').toLowerCase();
  } else {
    normalized = normalized.toLowerCase();
  }

  let result = '';
  let pendingSpace = false;
  for (let index = 0; index < normalized.length;) {
    const codePoint = normalized.codePointAt(index);
    let character = String.fromCodePoint(codePoint);
    index += codePoint > 0xffff ? 2 : 1;

    if (isLatinCombiningMark(codePoint)) continue;
    if (
      typeof character.normalize === 'function' &&
      ((codePoint >= 0x00c0 && codePoint <= 0x024f) ||
        (codePoint >= 0x1e00 && codePoint <= 0x1eff))
    ) {
      character = character.normalize('NFD').replace(/[\u0300-\u036f]/g, '');
    }
    if (isTitleCharacter(codePoint)) {
      if (pendingSpace && result) result += ' ';
      result += character;
      pendingSpace = false;
    } else {
      pendingSpace = true;
    }
  }
  return result;
}

function isLatinCombiningMark(codePoint) {
  return (
    (codePoint >= 0x0300 && codePoint <= 0x036f) ||
    (codePoint >= 0x1ab0 && codePoint <= 0x1aff) ||
    (codePoint >= 0x1dc0 && codePoint <= 0x1dff) ||
    (codePoint >= 0x20d0 && codePoint <= 0x20ff) ||
    (codePoint >= 0xfe20 && codePoint <= 0xfe2f)
  );
}

function isTitleCharacter(codePoint) {
  if (
    (codePoint >= 0x30 && codePoint <= 0x39) ||
    (codePoint >= 0x61 && codePoint <= 0x7a) ||
    (codePoint >= 0x00c0 && codePoint <= 0x02af) ||
    (codePoint >= 0x0370 && codePoint <= 0x052f) ||
    (codePoint >= 0x0590 && codePoint <= 0x05ff) ||
    (codePoint >= 0x0600 && codePoint <= 0x06ff) ||
    (codePoint >= 0x0900 && codePoint <= 0x0dff) ||
    (codePoint >= 0x0e00 && codePoint <= 0x0e7f) ||
    (codePoint >= 0x10a0 && codePoint <= 0x10ff) ||
    (codePoint >= 0x1200 && codePoint <= 0x137f) ||
    (codePoint >= 0x1100 && codePoint <= 0x11ff) ||
    (codePoint >= 0xa960 && codePoint <= 0xa97f) ||
    (codePoint >= 0x3040 && codePoint <= 0x30ff) ||
    (codePoint >= 0x3100 && codePoint <= 0x312f) ||
    (codePoint >= 0x3130 && codePoint <= 0x318f) ||
    (codePoint >= 0x31a0 && codePoint <= 0x31bf) ||
    (codePoint >= 0x31f0 && codePoint <= 0x31ff) ||
    (codePoint >= 0x3400 && codePoint <= 0x4dbf) ||
    (codePoint >= 0x4e00 && codePoint <= 0x9fff) ||
    (codePoint >= 0xac00 && codePoint <= 0xd7af) ||
    (codePoint >= 0xd7b0 && codePoint <= 0xd7ff) ||
    (codePoint >= 0xf900 && codePoint <= 0xfaff) ||
    (codePoint >= 0xff10 && codePoint <= 0xff19) ||
    (codePoint >= 0xff21 && codePoint <= 0xff3a) ||
    (codePoint >= 0xff41 && codePoint <= 0xff5a) ||
    (codePoint >= 0x20000 && codePoint <= 0x3134f)
  ) {
    return true;
  }
  return false;
}

function matchesAlternativeTitle(queryTitles, candidateTitles) {
  const queries = toTitleList(queryTitles).map(normalizeTitle).filter(Boolean);
  const candidates = toTitleList(candidateTitles).map(normalizeTitle).filter(Boolean);
  return queries.some(function (query) {
    return candidates.indexOf(query) !== -1;
  });
}

function toTitleList(value) {
  if (Array.isArray(value)) return value;
  return value == null ? [] : [value];
}

function parseEpisodePosition(value) {
  const text = String(value == null ? '' : value);
  let match = text.match(/(?:^|[^a-z0-9])s(\d{1,2})[\s._-]*e(\d{1,3})(?:$|[^0-9])/i);
  if (!match) {
    match = text.match(/(?:^|[^0-9])(\d{1,2})x(\d{1,3})(?:$|[^0-9])/i);
  }
  if (!match) {
    match = text.match(/(?:season|s)[\s._-]*(\d{1,2})[\s\S]{0,20}?(?:episode|ep|e)[\s._-]*(\d{1,3})/i);
  }
  if (match) return { season: Number(match[1]), episode: Number(match[2]) };

  const special = text.match(/(?:^|[^a-z0-9])specials?[\s._#-]*(\d{1,3})(?:$|[^0-9])/i);
  if (special) return { season: 0, episode: Number(special[1]) };
  return null;
}

function matchesEpisode(query, stream) {
  const season = query && query.season;
  const episode = query && query.episode;
  if (season == null && episode == null) return true;
  if (season == null || episode == null) return false;

  let position = null;
  if (
    stream &&
    stream.season != null &&
    stream.episode != null &&
    Number.isFinite(Number(stream.season)) &&
    Number.isFinite(Number(stream.episode))
  ) {
    position = { season: Number(stream.season), episode: Number(stream.episode) };
  } else {
    position = parseEpisodePosition(
      [stream && stream.title, stream && stream.name].filter(Boolean).join(' '),
    );
  }
  return Boolean(
    position &&
      position.season === Number(season) &&
      position.episode === Number(episode),
  );
}

function normalizeResolution(value) {
  const text = String(value == null ? '' : value).toLowerCase();
  if (/\b8k\b|\b4320p?\b/.test(text)) return '4320p';
  if (/\b4k\b|\bufhd\b|\b2160p?\b/.test(text)) return '2160p';
  if (/\b1440p?\b|\bqhd\b/.test(text)) return '1440p';
  if (/\b1080p?\b|\bfhd\b|full[\s-]*hd/.test(text)) return '1080p';
  if (/\b720p?\b|\bhd\b/.test(text)) return '720p';
  if (/\b576p?\b/.test(text)) return '576p';
  if (/\b480p?\b|\bsd\b/.test(text)) return '480p';
  if (/\b360p?\b/.test(text)) return '360p';
  return null;
}

function normalizeQuality(value) {
  const text = String(value == null ? '' : value);
  const resolution = normalizeResolution(text);
  const sources = [
    { pattern: /blu[\s.-]?ray|bdrip/i, value: 'BluRay' },
    { pattern: /web[\s.-]?dl/i, value: 'WEB-DL' },
    { pattern: /web[\s.-]?rip/i, value: 'WEBRip' },
    { pattern: /hdtv/i, value: 'HDTV' },
    { pattern: /\bdvd\b/i, value: 'DVD' },
    { pattern: /\bremux\b/i, value: 'Remux' },
    { pattern: /\bdolby[\s.-]?vision\b|\bdv\b/i, value: 'Dolby Vision' },
    { pattern: /\bhdr10\+?\b|\bhdr\b/i, value: 'HDR' },
  ].filter(function (entry) {
    return entry.pattern.test(text);
  }).map(function (entry) {
    return entry.value;
  });

  return [resolution].concat(sources).filter(Boolean).join(' ') || null;
}

function normalizeSubtitles(subtitles) {
  if (!Array.isArray(subtitles)) return subtitles;
  return subtitles.slice().sort(function (left, right) {
    return Number(isEnglishSubtitle(right)) - Number(isEnglishSubtitle(left));
  });
}

function isEnglishSubtitle(subtitle) {
  const language = String((subtitle && subtitle.language) || '')
    .trim()
    .toLowerCase()
    .replace(/_/g, '-');
  return language === 'en' || language === 'eng' || language.indexOf('english') === 0 || language.indexOf('en-') === 0;
}

function canonicalizeStreamUrl(value) {
  const url = String(value == null ? '' : value).trim();
  const match = url.match(/^([a-z][a-z0-9+.-]*:\/\/)([^/?#]+)([^#]*)/i);
  if (!match) return url;

  let authority = match[2].toLowerCase();
  const protocol = match[1].toLowerCase();
  if (protocol === 'https://' && authority.slice(-4) === ':443') {
    authority = authority.slice(0, -4);
  } else if (protocol === 'http://' && authority.slice(-3) === ':80') {
    authority = authority.slice(0, -3);
  }
  return protocol + authority + match[3];
}

function normalizeStream(stream) {
  if (!stream || typeof stream !== 'object' || typeof stream.url !== 'string') return null;
  const url = stream.url.trim();
  if (!url) return null;

  const inferredQuality = normalizeQuality(
    [stream.quality, stream.title, stream.name].filter(Boolean).join(' '),
  );
  const result = Object.assign({}, stream, { url: url });
  if (inferredQuality) result.quality = inferredQuality;
  if (Array.isArray(stream.subtitles)) {
    result.subtitles = normalizeSubtitles(stream.subtitles);
  }
  return result;
}

function deduplicateStreams(streams) {
  const seen = Object.create(null);
  return streams.filter(function (stream) {
    const key = canonicalizeStreamUrl(stream.url);
    if (seen[key]) return false;
    seen[key] = true;
    return true;
  });
}

function createTimeoutError() {
  const error = new Error('Provider request timed out');
  error.name = 'TimeoutError';
  return error;
}

function createTimeoutController(timerApi) {
  if (
    timerApi &&
    typeof timerApi.setTimeout === 'function' &&
    typeof timerApi.clearTimeout === 'function'
  ) return timerApi;
  if (
    typeof globalThis !== 'undefined' &&
    typeof globalThis.setTimeout === 'function' &&
    typeof globalThis.clearTimeout === 'function'
  ) {
    return globalThis;
  }
  return null;
}

function withTimeout(operation, timeoutMs, timerApi, signal) {
  const timers = createTimeoutController(timerApi);
  if (!timers) return Promise.resolve().then(operation);

  return new Promise(function (resolve, reject) {
    let settled = false;
    const timerId = timers.setTimeout(function () {
      if (settled) return;
      settled = true;
      if (signal && typeof signal.abort === 'function') {
        signal.abort();
      }
      reject(createTimeoutError());
    }, timeoutMs);

    Promise.resolve()
      .then(operation)
      .then(
        function (value) {
          if (settled) return;
          settled = true;
          timers.clearTimeout(timerId);
          resolve(value);
        },
        function (error) {
          if (settled) return;
          settled = true;
          timers.clearTimeout(timerId);
          reject(error);
        },
      );
  });
}

function createProviderRegistry(options) {
  const settings = options || {};
  const timerApi = settings.timerApi;
  const providers = [];

  function register(provider) {
    if (!provider || typeof provider.id !== 'string' || typeof provider.search !== 'function') {
      throw new TypeError('Provider must have an id and search function');
    }
    if (providers.some(function (entry) { return entry.id === provider.id; })) {
      throw new Error('Duplicate provider id');
    }
    providers.push(provider);
  }

  async function runProvider(provider, query) {
    const startedAt = Date.now();
    const timeoutMs = Number(provider.timeoutMs) || settings.defaultTimeoutMs || DEFAULT_PROVIDER_TIMEOUT_MS;
    const abortSignal = typeof AbortController === 'function' ? new AbortController() : null;
    const context = Object.assign({}, query, {
      timeoutMs: timeoutMs,
      signal: abortSignal && abortSignal.signal,
      fetch: function (url, fetchOptions) {
        if (typeof fetch !== 'function') {
          throw new Error('Fetch is unavailable in this runtime');
        }
        return withTimeout(
          function () {
            const optionsWithSignal = Object.assign({}, fetchOptions || {});
            if (abortSignal && !optionsWithSignal.signal) {
              optionsWithSignal.signal = abortSignal.signal;
            }
            return fetch(url, optionsWithSignal);
          },
          timeoutMs,
          timerApi,
          abortSignal,
        );
      },
    });

    try {
      if (typeof provider.supports === 'function' && !provider.supports(query)) {
        return [];
      }
      const results = await withTimeout(
        function () { return provider.search(context); },
        timeoutMs,
        timerApi,
        abortSignal,
      );
      const normalized = (Array.isArray(results) ? results : [])
        .map(normalizeStream)
        .filter(Boolean)
        .filter(function (stream) { return matchesEpisode(query, stream); });
      logDiagnostic('provider_complete', provider.id, {
        duration_ms: Date.now() - startedAt,
        streams: normalized.length,
      });
      return normalized;
    } catch (error) {
      logDiagnostic('provider_error', provider.id, {
        duration_ms: Date.now() - startedAt,
        error_code: error && error.name === 'TimeoutError' ? 'timeout' : 'provider_error',
      });
      return [];
    }
  }

  return {
    register: register,
    async search(query) {
      const results = await Promise.all(
        providers
          .filter(function (provider) { return provider.enabled !== false; })
          .map(function (provider) { return runProvider(provider, query); }),
      );
      return deduplicateStreams([].concat.apply([], results));
    },
  };
}

const providerRegistry = createProviderRegistry();
providerRegistry.register({
  id: 'bbb-playback-test',
  enabled: true,
  timeoutMs: DEFAULT_PROVIDER_TIMEOUT_MS,
  supports: function (query) {
    return String(query.tmdbId) === TEST_MOVIE_ID && query.mediaType === 'movie';
  },
  search: async function () {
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
  },
});

async function getStreams(tmdbId, mediaType, season, episode) {
  return providerRegistry.search({
    tmdbId: tmdbId,
    mediaType: mediaType,
    season: season,
    episode: episode,
  });
}

module.exports = {
  getStreams: getStreams,
  createProviderRegistry: createProviderRegistry,
  normalizeTitle: normalizeTitle,
  matchesAlternativeTitle: matchesAlternativeTitle,
  parseEpisodePosition: parseEpisodePosition,
  matchesEpisode: matchesEpisode,
  normalizeResolution: normalizeResolution,
  normalizeQuality: normalizeQuality,
  normalizeSubtitles: normalizeSubtitles,
  deduplicateStreams: deduplicateStreams,
};
