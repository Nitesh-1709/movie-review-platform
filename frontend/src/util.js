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
