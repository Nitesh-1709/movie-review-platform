import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { get } from '../api.js';
import { useAuth } from '../auth.jsx';
import Entry from '../components/Entry.jsx';
import { Empty, FilmCard, Loading, Poster, Rail, TrailerModal } from '../components/ui.jsx';
import { backdropSrc, runtimeText } from '../util.js';

function ListCard({ l }) {
  return (
    <Link to={`/lists/${l.id}`} className="list-card">
      <div className="list-stack">{l.preview.slice(0, 4).map((f, i) => <div key={f.id} style={{ left: i * 30 }}><Poster film={f} size="sm" /></div>)}</div>
      <strong>{l.title}</strong>
      <span className="muted small">{l.ranked ? 'Ranked · ' : ''}{l.filmCount} films · by {l.displayName} · ♥ {l.likes}</span>
    </Link>
  );
}

/** Full-bleed feature: the most-watched films right now, one at a time. */
function Hero({ films, user }) {
  const [i, setI] = useState(0);
  const [paused, setPaused] = useState(false);
  const [trailer, setTrailer] = useState(false);
  const reduce = typeof window !== 'undefined' && window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
  useEffect(() => {
    if (paused || reduce || films.length < 2) return undefined;
    const t = setInterval(() => setI((n) => (n + 1) % films.length), 8000);
    return () => clearInterval(t);
  }, [paused, reduce, films.length, i]);
  const go = (d) => setI((n) => (n + d + films.length) % films.length);
  const f = films[i];
  return (
    <section className="hero" onMouseEnter={() => setPaused(true)} onMouseLeave={() => setPaused(false)} aria-roledescription="carousel" aria-label="Featured films" tabIndex={0} onKeyDown={(e) => { if (e.key === 'ArrowRight') go(1); if (e.key === 'ArrowLeft') go(-1); }} onTouchStart={(e) => { e.currentTarget.dataset.x = e.touches[0].clientX; }} onTouchEnd={(e) => { const dx = e.changedTouches[0].clientX - Number(e.currentTarget.dataset.x || 0); if (Math.abs(dx) > 50) go(dx < 0 ? 1 : -1); }}>
      {films.map((x, n) => (
        <img key={x.id} className={'hero-img' + (n === i ? ' on' : '')} src={backdropSrc(x.backdropPath)} alt="" fetchpriority={n === 0 ? 'high' : 'low'} />
      ))}
      <div className="hero-shade" />
      <div className="hero-body" key={f.id}>
        <p className="hero-meta">{[f.year, f.genres.slice(0, 2).join(' / '), runtimeText(f.runtime)].filter(Boolean).join('   ·   ')}</p>
        <h1 aria-label={f.title}>{f.title.split(' ').map((w, k) => <span key={k} className="w"><i style={{ '--i': k }}>{w}</i></span>)}</h1>
        <p className="hero-tag">{f.tagline || f.description}</p>
        <div className="actions left wrap">
          <Link to={`/film/${f.id}`} className="btn primary big">View film</Link>
          {f.trailerKey && <button className="btn big" onClick={() => setTrailer(true)}>Watch trailer</button>}
          {!user && <Link to="/register" className="btn big">Start your diary</Link>}
        </div>
      </div>
      <div className="hero-count"><button className="hero-nav" aria-label="Previous featured film" onClick={() => go(-1)}>←</button><button className="hero-nav" aria-label="Next featured film" onClick={() => go(1)}>→</button><span aria-hidden="true">{String(i + 1).padStart(2, '0')} / {String(films.length).padStart(2, '0')}</span><div className="bar" aria-hidden="true"><i key={(paused ? 'p' : 'r') + i} /></div></div>
      <div className="hero-pick" role="tablist" aria-label="Choose a featured film">
        {films.map((x, n) => (
          <button key={x.id} role="tab" aria-selected={n === i} aria-label={x.title} className={n === i ? 'on' : ''} onClick={() => setI(n)}>
            <img src={backdropSrc(x.backdropPath, 300)} alt="" loading="lazy" />
          </button>
        ))}
      </div>
      {trailer && <TrailerModal film={f} onClose={() => setTrailer(false)} />}
    </section>
  );
}

function CatalogueEmpty({ user }) {
  return (
    <section className="empty-hero">
      <h1>The film catalogue is on its way.</h1>
      <p className="lead">Frameline fills itself with real, current films from TMDB. It hasn't been connected yet, or the first import is still running.</p>
      {user?.role === 'ADMIN'
        ? <p>Add <code>TMDB_TOKEN</code> to your <code>.env</code>, restart the API, then open <Link to="/admin">Admin</Link> to run a sync.</p>
        : <p>Check back in a minute. Your diary will be ready when the films are.</p>}
    </section>
  );
}

export default function Home({ onLog }) {
  const { user } = useAuth();
  const [shelves, setShelves] = useState(null);
  const [lists, setLists] = useState([]);
  const [recs, setRecs] = useState(null);
  const [feed, setFeed] = useState(null);

  const load = useCallback(async () => {
    const items = (p) => get(p).then((r) => r.items).catch(() => []);
    const [popular, now, soon, facets] = await Promise.all([
      items('/films?sort=popular&size=24'), items('/films?window=now&size=20'), items('/films?window=soon&size=20'),
      get('/facets').catch(() => ({ languages: [] })),
    ]);
    const langs = facets.languages.filter((l) => l !== 'English').slice(0, 4);
    const regional = await Promise.all(langs.map((l) => items(`/films?language=${encodeURIComponent(l)}&sort=popular&size=18`).then((f) => ({ l, f }))));
    const top = await items('/films?sort=rating&size=18');
    setShelves({ popular, now, soon, regional, top });
    get('/lists').then((l) => setLists(l.slice(0, 6))).catch(() => {});
    if (user) {
      get('/recommendations?limit=10').then(setRecs).catch(() => setRecs([]));
      get('/feed?size=20').then(setFeed).catch(() => setFeed({ items: [] }));
    }
  }, [user]);

  useEffect(() => {
    load();
    window.addEventListener('frameline:changed', load);
    return () => window.removeEventListener('frameline:changed', load);
  }, [load]);

  if (user === undefined || !shelves) return <Loading />;
  const featured = shelves.popular.filter((f) => f.backdropPath).slice(0, 6);
  if (shelves.popular.length === 0) return <CatalogueEmpty user={user} />;

  return (
    <>
      {featured.length > 0 && <Hero films={featured} user={user} />}

      <div className="ticker" aria-hidden="true">
        <div className="ticker-track">
          {[0, 1].map((n) => (
            <span key={n}>{shelves.popular.slice(0, 14).map((x) => <b key={x.id}>{x.title}<i /></b>)}</span>
          ))}
        </div>
      </div>

      {user && recs && recs.length > 0 && (
        <section className="rail">
          <div className="rail-head"><h2>Picked for you</h2><span className="muted small">based on your ratings and taste</span></div>
          <div className="rail-track">
            {recs.map((r) => (
              <div key={r.film.id} className="rec">
                <FilmCard film={r.film} />
                <ul className="why">{r.reasons.slice(0, 2).map((w) => <li key={w}>{w}</li>)}</ul>
              </div>
            ))}
          </div>
        </section>
      )}

      <Rail title="In theatres" to="/films?window=now" films={shelves.now} />
      <Rail title="Coming soon" to="/films?window=soon" films={shelves.soon} />
      <Rail title="Trending now" to="/films" films={shelves.popular} />

      {user && (
        <section className="shelf">
          <div className="section-head"><h2>From you and the people you follow</h2></div>
          {!feed ? <Loading /> : feed.items.length === 0 ? (
            <Empty>Nothing yet. <button className="link-btn" onClick={onLog}>Log your first film</button> or find people in <Link to="/members">Members</Link>.</Empty>
          ) : <div className="feed">{feed.items.slice(0, 8).map((e) => <Entry key={e.id} entry={e} />)}</div>}
        </section>
      )}

      {shelves.regional.map(({ l, f }) => <Rail key={l} title={`${l} cinema`} to={`/films?language=${encodeURIComponent(l)}`} films={f} />)}
      <Rail title="Highest rated" to="/films?sort=rating" films={shelves.top} />

      {!user && (
        <section className="join-band">
          <h2>Keep your own film diary.</h2>
          <p className="lead">Rate in half stars, write reviews, follow friends and get a year in review. Free, and spoilers stay blurred until you have seen the film.</p>
          <div className="actions left"><Link to="/register" className="btn primary big">Create an account</Link><Link to="/login" className="btn ghost big">Sign in</Link></div>
        </section>
      )}

      {lists.length > 0 && (
        <section className="shelf">
          <div className="section-head"><h2>Lists from members</h2><Link to="/lists">All lists</Link></div>
          <div className="list-grid">{lists.map((l) => <ListCard key={l.id} l={l} />)}</div>
        </section>
      )}
    </>
  );
}
export { ListCard };
