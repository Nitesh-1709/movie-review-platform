import { useEffect, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { get, qs } from '../api.js';
import { Empty, FilmCard, Loading } from '../components/ui.jsx';

const SORTS = [['popular', 'Most logged'], ['rating', 'Highest rated'], ['newest', 'Newest'], ['oldest', 'Oldest'], ['title', 'A-Z']];

export default function Films() {
  const [params, setParams] = useSearchParams();
  const [facets, setFacets] = useState(null);
  const [data, setData] = useState(null);
  const [text, setText] = useState(params.get('q') || '');
  const timer = useRef();
  const page = Number(params.get('page') || 0);
  const key = params.toString();

  useEffect(() => { get('/facets').then(setFacets).catch(() => {}); }, []);
  // A search typed in the header lands here via ?q=; keep the box in step without eating what is being typed.
  const urlQ = params.get('q') || '';
  useEffect(() => { setText((t) => (t.trim() === urlQ ? t : urlQ)); }, [urlQ]);
  useEffect(() => {
    let alive = true;
    const p = Object.fromEntries(params.entries());
    get('/films' + qs({ ...p, size: 24 })).then((r) => alive && setData(r)).catch(() => alive && setData({ items: [], total: 0, page: 0, size: 24 }));
    return () => { alive = false; };
  }, [key]); // eslint-disable-line react-hooks/exhaustive-deps

  function set(k, v) {
    const n = new URLSearchParams(params);
    if (v) n.set(k, v); else n.delete(k);
    if (k !== 'page') n.delete('page');
    setParams(n, { replace: true });
  }
  function onText(v) {
    setText(v);
    clearTimeout(timer.current);
    timer.current = setTimeout(() => set('q', v.trim()), 250); // live search
  }
  const sel = (k, label, options, fmt = (x) => x) => (
    <select className={params.get(k) ? 'set' : ''} aria-label={label} value={params.get(k) || ''} onChange={(e) => set(k, e.target.value)}>
      <option value="">{label}</option>
      {options.map((o) => <option key={o} value={o}>{fmt(o)}</option>)}
    </select>
  );
  const active = ['q', 'genre', 'decade', 'language', 'minRating', 'window'].some((k) => params.get(k));
  const genre = params.get('genre') || '';

  return (
    <>
      <div className="page-title">
        <h1>Films</h1>
        {data && <span className="count">{data.total} film{data.total === 1 ? '' : 's'}</span>}
      </div>
      <div className="window-tabs" role="tablist" aria-label="Release window">
        {[['', 'All films'], ['now', 'In theatres'], ['soon', 'Coming soon']].map(([v, l]) => (
          <button key={v} role="tab" aria-selected={(params.get('window') || '') === v} className={(params.get('window') || '') === v ? 'on' : ''} onClick={() => set('window', v)}>{l}</button>
        ))}
      </div>
      <div className="filterbar">
        <input className="search" type="search" aria-label="Search films" value={text} onChange={(e) => onText(e.target.value)} placeholder="Search any film, even ones we have not listed yet" />
        {facets && (
          <div className="genre-row" role="group" aria-label="Genre">
            <button className={'chip' + (genre ? '' : ' on')} onClick={() => set('genre', '')}>All</button>
            {facets.genres.map((g) => <button key={g} className={'chip' + (genre === g ? ' on' : '')} onClick={() => set('genre', genre === g ? '' : g)}>{g}</button>)}
          </div>
        )}
        <div className="sel-row">
          {facets && sel('decade', 'Decade', facets.decades, (d) => d + 's')}
          {facets && sel('language', 'Language', facets.languages)}
          {sel('minRating', 'Rating', ['4', '3', '2'], (r) => r + '★ & up')}
          <select aria-label="Sort" value={params.get('sort') || 'popular'} onChange={(e) => set('sort', e.target.value)}>
            {SORTS.map(([v, l]) => <option key={v} value={v}>{l}</option>)}
          </select>
          {active && <button className="btn ghost small-btn" onClick={() => { setText(''); setParams({}); }}>Clear all</button>}
        </div>
      </div>
      {urlQ && data && data.items.length > 0 && <p className="muted search-note">Results for “{urlQ}”</p>}
      {!data ? <Loading text={urlQ ? `Searching for “${urlQ}”…` : 'Loading…'} /> : data.items.length === 0 ? <Empty>{urlQ ? `No films found for “${urlQ}”. Check the spelling or try fewer words.` : 'No films match those filters.'}</Empty> : (
        <>
          <div className="grid">{data.items.map((f) => <FilmCard key={f.id} film={f} />)}</div>
          <div className="pager">
            <button className="btn ghost" disabled={page <= 0} onClick={() => set('page', page - 1 || '')}>← Previous</button>
            <span className="muted">Page {page + 1} of {Math.max(1, Math.ceil(data.total / data.size))}</span>
            <button className="btn ghost" disabled={(page + 1) * data.size >= data.total} onClick={() => set('page', page + 1)}>Next →</button>
          </div>
        </>
      )}
    </>
  );
}
