import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { get, qs } from '../api.js';
import { backdropSrc, formatDate, hueFor, posterSpec, posterSrc, ratingFromClick } from '../util.js';

export function Logo({ size = 28, text = true }) {
  return (
    <span className="logo">
      <svg width={size} height={size} viewBox="0 0 32 32" aria-hidden="true">
        <rect width="32" height="32" rx="4" fill="var(--accent)" />
        {[6, 11, 16, 21, 26].map((x) => <g key={x}><circle cx={x} cy="3.6" r="1.25" fill="#000" /><circle cx={x} cy="28.4" r="1.25" fill="#000" /></g>)}
        <path d="M8.5 23V10l7.5 8.5L23.5 10v13" fill="none" stroke="#000" strokeWidth="2.8" strokeLinecap="round" strokeLinejoin="round" />
      </svg>
      {text && <span className="logo-text">Marquee</span>}
    </span>
  );
}

/** One shared grain filter for every generated poster. Rendered once, near the top of <App />. */
export function PosterDefs() {
  return (
    <svg width="0" height="0" style={{ position: 'absolute' }} aria-hidden="true" focusable="false">
      <defs>
        <filter id="fl-grain" x="0" y="0" width="100%" height="100%">
          <feTurbulence type="fractalNoise" baseFrequency="0.85" numOctaves="2" seed="4" result="n" />
          <feColorMatrix in="n" type="matrix" values="0 0 0 0 0  0 0 0 0 0  0 0 0 0 0  0 0 0 0.9 -0.25" />
        </filter>
      </defs>
    </svg>
  );
}

function Art({ t, c1, c2, bg, ink, seed }) {
  const r = (n, m = 1) => ((seed >>> n) & 255) / 255 * m;
  switch (t) {
    case 0: // sun over water
      return (<g><circle cx={70 + r(0, 60)} cy="112" r="54" fill={c1} />{[0, 1, 2, 3, 4, 5].map((i) => <rect key={i} x="0" y={176 + i * 12} width="200" height={7 - i * 0.8} fill={c2} opacity={0.85 - i * 0.12} />)}</g>);
    case 1: // arches
      return (<g><path d="M30 214V122a70 70 0 0 1 140 0v92z" fill={c1} /><path d="M54 214V126a46 46 0 0 1 92 0v88z" fill={c2} /><path d="M78 214V130a22 22 0 0 1 44 0v84z" fill={bg} /></g>);
    case 2: // diagonal split
      return (<g><polygon points="0,0 200,0 200,110 0,214" fill={c1} /><circle cx={120 + r(0, 40)} cy="86" r="34" fill={c2} /></g>);
    case 3: // dot grid and disc
      return (<g>{Array.from({ length: 6 * 8 }, (_, i) => <circle key={i} cx={20 + (i % 6) * 32} cy={18 + Math.floor(i / 6) * 26} r="3" fill={c2} opacity=".55" />)}<circle cx={100} cy={104} r={58 + r(0, 14)} fill={c1} /></g>);
    case 4: // mountains
      return (<g><polygon points="-10,216 72,96 154,216" fill={c1} /><polygon points="60,216 140,64 216,216" fill={c2} opacity=".92" /><circle cx={150} cy={44} r="15" fill={ink} /></g>);
    case 5: // city bars
      return (<g>{Array.from({ length: 9 }, (_, i) => { const h = 60 + r(i * 3, 120); return <rect key={i} x={i * 22 + 1} y={216 - h} width="20" height={h} fill={i % 2 ? c1 : c2} />; })}</g>);
    case 6: // rings
      return (<g>{[78, 58, 38, 18].map((rad, i) => <circle key={rad} cx={138} cy={92} r={rad} fill={i % 2 ? c2 : c1} />)}</g>);
    default: // rays
      return (<g>{Array.from({ length: 10 }, (_, i) => { const a1 = (i / 10) * Math.PI, a2 = ((i + 0.5) / 10) * Math.PI; return <polygon key={i} points={`100,-10 ${100 + Math.cos(a1) * 320},${-10 + Math.sin(a1) * 320} ${100 + Math.cos(a2) * 320},${-10 + Math.sin(a2) * 320}`} fill={c1} opacity={0.55} />; })}<circle cx="100" cy="-6" r="54" fill={c2} /></g>);
  }
}

/** Generated poster: original artwork from the title, so every film has its own look without copying real posters. */
export function Poster({ film, size = 'md' }) {
  if (film.posterPath) {
    const w = size === 'lg' ? 500 : size === 'sm' ? 154 : 342;
    return (
      <div className={'poster real ' + size} aria-hidden="true">
        <img src={posterSrc(film.posterPath, w)} srcSet={size === 'md' ? `${posterSrc(film.posterPath, 185)} 185w, ${posterSrc(film.posterPath, 342)} 342w, ${posterSrc(film.posterPath, 500)} 500w` : undefined}
          sizes="(max-width: 760px) 44vw, 200px" alt="" loading="lazy" decoding="async" />
      </div>
    );
  }
  const { palette, template, seed, lines, size: fs } = posterSpec(film.title);
  const [bg, c1, c2, ink] = palette;
  const lead = fs * 0.92;
  const baseY = 286 - (lines.length - 1) * lead;
  return (
    <div className={'poster ' + size} aria-hidden="true">
      <svg viewBox="0 0 200 300" preserveAspectRatio="xMidYMid slice" role="presentation">
        <rect width="200" height="300" fill={bg} />
        <Art t={template} c1={c1} c2={c2} bg={bg} ink={ink} seed={seed} />
        <defs>
          <linearGradient id={`fade-${film.id ?? seed}`} x1="0" y1="0" x2="0" y2="1">
            <stop offset="0" stopColor={bg} stopOpacity="0" />
            <stop offset=".55" stopColor={bg} stopOpacity=".92" />
            <stop offset="1" stopColor={bg} stopOpacity="1" />
          </linearGradient>
        </defs>
        <rect x="0" y="150" width="200" height="150" fill={`url(#fade-${film.id ?? seed})`} />
        <text x="16" y="27" className="p-meta" fill={ink}>{film.year}</text>
        <text x="184" y="27" className="p-meta" fill={ink} textAnchor="end">{(film.language || '').toUpperCase()}</text>
        {lines.map((l, i) => (
          <text key={i} x="16" y={baseY + i * lead} className="p-title" fontSize={fs} fill={ink}>{l}</text>
        ))}
        <rect x="8" y="8" width="184" height="284" fill="none" stroke={ink} strokeOpacity=".28" strokeWidth="1" />
        <rect width="200" height="300" filter="url(#fl-grain)" opacity=".16" />
      </svg>
    </div>
  );
}

const TILTS = [-1.8, 1.2, -0.8, 2, -1.2, 0.8, -2.2];
const PLANES = ['var(--rose)', 'var(--accent)', 'var(--sky)', 'var(--bone)', 'var(--rose)', 'var(--sky)', 'var(--accent)'];

export function FilmCard({ film }) {
  const soon = film.releaseDate && film.releaseDate > new Date().toISOString().slice(0, 10);
  return (
    <Link to={`/film/${film.id}`} className="film-card" aria-label={`${film.title} (${film.year ?? 'TBA'})`}>
      <Poster film={film} />
      <div className="film-hover">
        <span>{film.avgRating > 0 ? `★ ${film.avgRating.toFixed(1)}` : film.tmdbRating ? `TMDB ${film.tmdbRating.toFixed(1)}` : soon ? 'Coming soon' : 'Not rated yet'}</span>
        <span className="flags">
          {film.watched && <span title="Watched">●</span>}
          {film.liked && <span title="Liked" className="heart">♥</span>}
          {film.watchlist && <span title="On your watchlist">＋</span>}
        </span>
      </div>
      <div className="film-card-info">
        <strong>{film.title}</strong>
        <span className="muted small">{soon ? `Opens ${formatDate(film.releaseDate)}` : film.year}</span>
      </div>
    </Link>
  );
}

/** One backdrop broken into cubist planes: three crops of the same still, re-assembled with flat colour shapes on top. */
export function Shards({ path, variant = 'hero' }) {
  const url = `url(${backdropSrc(path)})`;
  return (
    <div className={'shards ' + variant} aria-hidden="true">
      <div className="shard-set">
        <span className="shard s1" style={{ backgroundImage: url }} />
        <span className="shard s2" style={{ backgroundImage: url }} />
        <span className="shard s3" style={{ backgroundImage: url }} />
        <span className="blob b1" />
        <span className="blob b2" />
        <span className="blob b3" />
        <span className="blob b4" />
      </div>
    </div>
  );
}

/** Horizontal shelf of films with Netflix-style side arrows that appear on hover. */
export function Rail({ title, to, films, children }) {
  const ref = useRef(null);
  const [edge, setEdge] = useState({ start: true, end: false });
  const sync = () => {
    const el = ref.current;
    if (el) setEdge({ start: el.scrollLeft < 8, end: el.scrollLeft + el.clientWidth >= el.scrollWidth - 8 });
  };
  useEffect(() => { sync(); window.addEventListener('resize', sync); return () => window.removeEventListener('resize', sync); }, [films]);
  if (!films || films.length === 0) return null;
  const scroll = (dir) => ref.current?.scrollBy({ left: dir * ref.current.clientWidth * 0.9, behavior: 'smooth' });
  return (
    <section className="rail">
      <div className="rail-head">
        <h2>{to ? <Link to={to}>{title}</Link> : title}</h2>
        {to && <Link to={to} className="rail-all">See all</Link>}
      </div>
      {children}
      <div className="rail-body">
        <button className="rail-side prev" aria-label={`Scroll ${title} back`} onClick={() => scroll(-1)} hidden={edge.start}><span>‹</span></button>
        <div className="rail-track" ref={ref} onScroll={sync}>
          {films.map((f) => <FilmCard key={f.id} film={f} />)}
        </div>
        <button className="rail-side next" aria-label={`Scroll ${title} forward`} onClick={() => scroll(1)} hidden={edge.end}><span>›</span></button>
      </div>
    </section>
  );
}

/** YouTube trailer in a dialog (privacy-friendly embed). */
export function TrailerModal({ film, onClose }) {
  useEffect(() => {
    const k = (e) => e.key === 'Escape' && onClose();
    window.addEventListener('keydown', k);
    return () => window.removeEventListener('keydown', k);
  }, [onClose]);
  return (
    <div className="modal-backdrop" role="dialog" aria-modal="true" aria-label={`${film.title} trailer`} onClick={onClose}>
      <div className="trailer" onClick={(e) => e.stopPropagation()}>
        <button className="icon-btn trailer-x" onClick={onClose} aria-label="Close trailer">✕</button>
        <iframe src={`https://www.youtube-nocookie.com/embed/${film.trailerKey}?autoplay=1&rel=0`} title={`${film.title} trailer`}
          allow="autoplay; encrypted-media; picture-in-picture" allowFullScreen />
      </div>
    </div>
  );
}

/** Read-only or interactive star rating with half-star steps. */
export function Stars({ value, onChange, size = 20, label }) {
  const [hover, setHover] = useState(null);
  const shown = hover ?? value ?? 0;
  const interactive = !!onChange;
  return (
    <span className={'stars' + (interactive ? ' interactive' : '')} style={{ fontSize: size }} aria-label={label || (value ? `${value} out of 5 stars` : 'No rating')}>
      {[0, 1, 2, 3, 4].map((i) => {
        const fill = Math.max(0, Math.min(1, shown - i));
        return (
          <span
            key={i}
            className="star"
            style={{ '--fill': fill }}
            onMouseMove={interactive ? (e) => {
              const r = e.currentTarget.getBoundingClientRect();
              setHover(ratingFromClick(i, e.clientX - r.left, r.width));
            } : undefined}
            onMouseLeave={interactive ? () => setHover(null) : undefined}
            onClick={interactive ? (e) => {
              const r = e.currentTarget.getBoundingClientRect();
              const v = ratingFromClick(i, e.clientX - r.left, r.width);
              onChange(v === value ? null : v);
            } : undefined}
          >
            ★
          </span>
        );
      })}
    </span>
  );
}

export function Histogram({ data, average, count }) {
  const max = Math.max(1, ...data);
  return (
    <div className="histogram" aria-label="Rating distribution">
      <div className="hist-bars">
        {data.map((n, i) => (
          <div key={i} className="hist-col" title={`${(i + 1) / 2}★: ${n}`}>
            <div className="hist-bar" style={{ height: `${(n / max) * 100}%` }} />
          </div>
        ))}
      </div>
      <div className="hist-axis">
        <span>½</span>
        <span className="hist-avg">
          {count > 0 ? (<><b>{average.toFixed(1)}</b> avg · {count} rating{count === 1 ? '' : 's'}</>) : 'No ratings yet'}
        </span>
        <span>★★★★★</span>
      </div>
    </div>
  );
}

export function Avatar({ name, size = 36 }) {
  const h = hueFor(name || '?');
  return (
    <span className="avatar" style={{ width: size, height: size, background: `hsl(${h} 45% 36%)`, fontSize: size * 0.42 }}>
      {(name || '?').trim().charAt(0).toUpperCase()}
    </span>
  );
}

export function Loading({ text = 'Loading…' }) {
  return <div className="loading">{text}</div>;
}

export function Empty({ children }) {
  return <div className="empty">{children}</div>;
}

export function ErrorNote({ error }) {
  return error ? <div className="error-note" role="alert">{error.message || String(error)}</div> : null;
}

/** Type-ahead film search; calls onPick(film). */
export function FilmPicker({ onPick, placeholder = 'Search films…', autoFocus }) {
  const [q, setQ] = useState('');
  const [results, setResults] = useState([]);
  const seq = useRef(0);
  useEffect(() => {
    if (!q.trim()) { setResults([]); return; }
    const id = ++seq.current;
    const t = setTimeout(async () => {
      const r = await get('/films' + qs({ q, size: 8 })).catch(() => null);
      if (r && id === seq.current) setResults(r.items);
    }, 200);
    return () => clearTimeout(t);
  }, [q]);
  return (
    <div className="picker">
      <input autoFocus={autoFocus} value={q} onChange={(e) => setQ(e.target.value)} placeholder={placeholder} aria-label="Search films" />
      {results.length > 0 && (
        <ul className="picker-list">
          {results.map((f) => (
            <li key={f.id}>
              <button type="button" onClick={() => { onPick(f); setQ(''); setResults([]); }}>
                <b>{f.title}</b> <span className="muted">{f.year} · {f.director}</span>
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}

export function Modal({ title, onClose, children }) {
  useEffect(() => {
    const onKey = (e) => e.key === 'Escape' && onClose();
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [onClose]);
  return (
    <div className="modal-backdrop" onMouseDown={(e) => e.target === e.currentTarget && onClose()}>
      <div className="modal" role="dialog" aria-modal="true" aria-label={title}>
        <div className="modal-head">
          <h3>{title}</h3>
          <button className="icon-btn" onClick={onClose} aria-label="Close">✕</button>
        </div>
        {children}
      </div>
    </div>
  );
}

export function Chips({ options, selected, onToggle }) {
  return (
    <div className="chips">
      {options.map((o) => (
        <button type="button" key={o} className={'chip' + (selected.includes(o) ? ' on' : '')} onClick={() => onToggle(o)} aria-pressed={selected.includes(o)}>
          {o}
        </button>
      ))}
    </div>
  );
}
