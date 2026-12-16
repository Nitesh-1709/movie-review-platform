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

  useEffect(() => { get('/facets').then(setFacets); }, []);
  useEffect(() => {
    let alive = true;
    const p = Object.fromEntries(params.entries());
    get('/films' + qs({ ...p, size: 24 })).then((r) => alive && setData(r));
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
    <label className="filter">{label}
      <select value={params.get(k) || ''} onChange={(e) => set(k, e.target.value)}>
        <option value="">Any</option>
        {options.map((o) => <option key={o} value={o}>{fmt(o)}</option>)}
      </select>
    </label>
  );
  const active = ['q', 'genre', 'decade', 'language', 'director', 'minRating'].some((k) => params.get(k));

  return (
    <>
      <h1>Films</h1>
      <div className="filters">
        <label className="filter grow">Search
          <input type="search" value={text} onChange={(e) => onText(e.target.value)} placeholder="Title, director, genre…" />
        </label>
        {facets && sel('genre', 'Genre', facets.genres)}
        {facets && sel('decade', 'Decade', facets.decades, (d) => d + 's')}
        {facets && sel('language', 'Language', facets.languages)}
        {facets && sel('director', 'Director', facets.directors)}
        {sel('minRating', 'Rating', ['4', '3', '2'], (r) => r + '★ & up')}
        <label className="filter">Sort
          <select value={params.get('sort') || 'popular'} onChange={(e) => set('sort', e.target.value)}>
            {SORTS.map(([v, l]) => <option key={v} value={v}>{l}</option>)}
          </select>
        </label>
        {active && <button className="btn ghost small-btn" onClick={() => { setText(''); setParams({}); }}>Clear</button>}
      </div>
      {!data ? <Loading /> : data.items.length === 0 ? <Empty>No films match those filters.</Empty> : (
        <>
          <p className="muted">{data.total} film{data.total === 1 ? '' : 's'}</p>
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
