import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { get, qs } from '../api.js';
import { hueFor, ratingFromClick } from '../util.js';

export function Logo({ size = 28, text = true }) {
  return (
    <span className="logo">
      <svg width={size} height={size} viewBox="0 0 64 64" aria-hidden="true">
        <rect x="12" y="14" width="40" height="36" rx="6" fill="none" stroke="#f5a524" strokeWidth="4" />
        <path d="M4 32h56" stroke="currentColor" strokeWidth="4" strokeLinecap="round" />
        <circle cx="40" cy="32" r="6.5" fill="#f5a524" stroke="var(--bg)" strokeWidth="3" />
      </svg>
      {text && (
        <span className="logo-text">
          Frame<b>line</b>
        </span>
      )}
    </span>
  );
}

/** Generated poster: a colour derived from the title, framed like a film cell. */
export function Poster({ film, size = 'md' }) {
  const h = hueFor(film.title);
  const style = {
    background: `linear-gradient(155deg, hsl(${h} 55% 34%), hsl(${(h + 40) % 360} 60% 14%))`,
  };
  return (
    <div className={'poster ' + size} style={style} aria-hidden="true">
      <span className="poster-year">{film.year}</span>
      <span className="poster-title">{film.title}</span>
      <span className="poster-lang">{film.language}</span>
    </div>
  );
}

export function FilmCard({ film, extra }) {
  return (
    <Link to={`/film/${film.id}`} className="film-card" title={`${film.title} (${film.year})`}>
      <Poster film={film} />
      <div className="film-card-info">
        <strong>{film.title}</strong>
        <span className="muted">
          {film.year} · {film.avgRating > 0 ? `★ ${film.avgRating.toFixed(1)}` : 'Not rated yet'}
        </span>
        {extra}
      </div>
      <div className="film-flags">
        {film.watched && <span title="Watched">●</span>}
        {film.liked && <span title="Liked" className="heart">♥</span>}
        {film.watchlist && <span title="On your watchlist">＋</span>}
      </div>
    </Link>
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
