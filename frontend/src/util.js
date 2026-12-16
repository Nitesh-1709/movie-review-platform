// Small pure helpers (unit-tested in util.test.js).

/** Stable hue 0-359 derived from a title, used to colour generated posters. */
export function hueFor(title = '') {
  let h = 0;
  for (let i = 0; i < title.length; i++) h = (h * 31 + title.charCodeAt(i)) >>> 0;
  return h % 360;
}

/** "4.5" -> "★★★★½" */
export function starString(rating) {
  if (rating == null) return '';
  const full = Math.floor(rating);
  return '★'.repeat(full) + (rating - full >= 0.5 ? '½' : '');
}

/** Rating from a click position inside a star: left half = .5, right half = whole star. */
export function ratingFromClick(starIndex, offsetX, width) {
  return starIndex + (offsetX < width / 2 ? 0.5 : 1);
}

/** Spoiler text is blurred unless the viewer wrote it or has already watched the film. */
export function isBlurred(entry, me) {
  if (!entry.spoiler) return false;
  if (me && entry.userId === me.id) return false;
  return !entry.viewerWatched;
}

export function formatDate(iso) {
  if (!iso) return '';
  const d = new Date(iso.length === 10 ? iso + 'T00:00:00' : iso);
  return d.toLocaleDateString(undefined, { day: 'numeric', month: 'short', year: 'numeric' });
}

export function timeAgo(iso) {
  const s = Math.max(1, Math.round((Date.now() - new Date(iso).getTime()) / 1000));
  if (s < 60) return 'just now';
  const m = Math.round(s / 60);
  if (m < 60) return m + 'm ago';
  const h = Math.round(m / 60);
  if (h < 24) return h + 'h ago';
  const d = Math.round(h / 24);
  if (d < 30) return d + 'd ago';
  return formatDate(iso);
}

export function today() {
  const d = new Date();
  const p = (n) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`;
}

// ---- generated poster art -------------------------------------------------
// Each palette is [background, accent 1, accent 2, ink]. No violet on purpose.
export const POSTER_PALETTES = [
  ['#14213d', '#fca311', '#e5e5e5', '#ffffff'],
  ['#2b0a0a', '#ff5a36', '#ffb36b', '#fff3e6'],
  ['#06303a', '#2ec4b6', '#cbf3f0', '#f2fffd'],
  ['#3b0d11', '#d62839', '#f4d6a0', '#fff4e0'],
  ['#0f2a1d', '#6fbf73', '#e9f5db', '#f4fff0'],
  ['#efe2c6', '#d1495b', '#1d3557', '#1d3557'],
  ['#0b2545', '#13a8d6', '#8da9c4', '#eef4ed'],
  ['#e0a526', '#1b1b1b', '#fff4d6', '#111111'],
  ['#f6d7cf', '#e63946', '#1d1d1f', '#1d1d1f'],
  ['#1f2933', '#f0b429', '#9fb3c8', '#f5f7fa'],
  ['#0d3b36', '#f4a259', '#8cb369', '#fdf6e3'],
  ['#161616', '#ff3d3d', '#fafafa', '#ffffff'],
];
export const POSTER_TEMPLATES = 8;

function mix(title, salt) {
  let h = 2166136261 ^ salt;
  for (let i = 0; i < title.length; i++) { h ^= title.charCodeAt(i); h = Math.imul(h, 16777619) >>> 0; }
  h ^= h >>> 13; h = Math.imul(h, 0x5bd1e995) >>> 0; h ^= h >>> 15;
  return h >>> 0;
}

/** Greedy word wrap for the poster title; returns lines and a font size that fits the 200px-wide art. */
export function wrapTitle(title = '', maxChars = 11) {
  const words = title.toUpperCase().split(/\s+/).filter(Boolean);
  const lines = [];
  let cur = '';
  for (const w of words) {
    if (cur && (cur + ' ' + w).length > maxChars) { lines.push(cur); cur = w; } else cur = cur ? cur + ' ' + w : w;
  }
  if (cur) lines.push(cur);
  const longest = Math.max(1, ...lines.map((l) => l.length));
  const size = Math.max(22, Math.min(44, Math.floor(390 / longest)));
  return { lines: lines.slice(0, 4), size };
}

/** Everything the Poster needs, derived only from the title so it never changes between visits. */
export function posterSpec(title = '') {
  const a = mix(title, 1), b = mix(title, 2), c = mix(title, 3);
  return {
    palette: POSTER_PALETTES[a % POSTER_PALETTES.length],
    template: b % POSTER_TEMPLATES,
    seed: c,
    ...wrapTitle(title),
  };
}

// ---- real artwork (TMDB image CDN; no key needed to display) ----
const IMG = 'https://image.tmdb.org/t/p/';
export const posterSrc = (path, w = 342) => (path ? `${IMG}w${w}${path}` : null);
export const backdropSrc = (path, w = 1280) => (path ? `${IMG}w${w}${path}` : null);

export function runtimeText(min) {
  if (!min) return '';
  const h = Math.floor(min / 60), m = min % 60;
  return h ? `${h}h ${m ? m + 'm' : ''}`.trim() : `${m}m`;
}
