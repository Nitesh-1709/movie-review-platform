import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { get } from '../api.js';
import { useAuth } from '../auth.jsx';
import Entry from '../components/Entry.jsx';
import { Avatar, Empty, FilmCard, Loading, Poster, Stars } from '../components/ui.jsx';

function ListCard({ l }) {
  return (
    <Link to={`/lists/${l.id}`} className="list-card">
      <div className="list-stack">{l.preview.slice(0, 4).map((f, i) => <div key={f.id} style={{ left: i * 26 }}><Poster film={f} size="sm" /></div>)}</div>
      <strong>{l.title}</strong>
      <span className="muted small">{l.ranked ? 'Ranked · ' : ''}{l.filmCount} films · by {l.displayName} · ♥ {l.likes}</span>
    </Link>
  );
}

export default function Home({ onLog }) {
  const { user } = useAuth();
  const [popular, setPopular] = useState(null);
  const [lists, setLists] = useState([]);
  const [recs, setRecs] = useState(null);
  const [feed, setFeed] = useState(null);

  const load = useCallback(() => {
    get('/films?sort=popular&size=12').then((r) => setPopular(r.items));
    get('/lists').then((l) => setLists(l.slice(0, 6)));
    if (user) {
      get('/recommendations?limit=8').then(setRecs).catch(() => setRecs([]));
      get('/feed?size=20').then(setFeed);
    }
  }, [user]);

  useEffect(() => {
    load();
    window.addEventListener('frameline:changed', load);
    return () => window.removeEventListener('frameline:changed', load);
  }, [load]);

  if (user === undefined) return <Loading />;

  return (
    <>
      {!user && (
        <>
          <section className="hero">
            <div>
              <span className="eyebrow">Your film diary</span>
              <h1>Every film you watch, <em>remembered.</em></h1>
              <p className="lead">Rate in half stars, write the review while it is fresh, follow friends and look back on your year in film.</p>
              <div className="actions left">
                <Link to="/register" className="btn primary big">Start your diary</Link>
                <Link to="/films" className="btn ghost big">Browse films</Link>
              </div>
              <p className="hero-note">Free to join. Spoilers stay blurred until you have seen the film.</p>
            </div>
            <div className="hero-fan" aria-hidden="true">
              {(popular || []).slice(0, 3).map((f) => <Poster key={f.id} film={f} />)}
            </div>
          </section>
          <section className="features">
            <div className="feature">
              <div className="mini"><Stars value={4.5} size={26} /></div>
              <h3>Log it your way</h3>
              <p>Half-star ratings, a review, the day you watched it, and a flag for rewatches and spoilers.</p>
            </div>
            <div className="feature">
              <div className="mini">{['M', 'A', 'K', 'R'].map((n, i) => <Avatar key={n} name={n} size={34 + (i % 2) * 4} />)}</div>
              <h3>Follow friends</h3>
              <p>See what they watched, like their reviews and talk back in the comments.</p>
            </div>
            <div className="feature">
              <div className="mini">{[22, 34, 18, 46, 30, 52, 38].map((n, i) => <span key={i} className="mini-bar" style={{ height: n }} />)}</div>
              <h3>Your year in film</h3>
              <p>Films watched, favourite genres and directors, busiest month and your longest streak.</p>
            </div>
          </section>
        </>
      )}

      {user && (
        <section>
          <div className="section-head"><h2>Recommended for you</h2><span className="muted small">with the reasons why</span></div>
          {!recs ? <Loading /> : recs.length === 0 ? <Empty>Log or rate a few films and we'll start suggesting.</Empty> : (
            <div className="rec-row">
              {recs.map((r) => (
                <div key={r.film.id} className="rec">
                  <FilmCard film={r.film} />
                  <ul className="why">{r.reasons.map((w) => <li key={w}>{w}</li>)}</ul>
                </div>
              ))}
            </div>
          )}
        </section>
      )}

      {user && (
        <section>
          <div className="section-head"><h2>Activity from you and people you follow</h2></div>
          {!feed ? <Loading /> : feed.items.length === 0 ? (
            <Empty>Nothing yet. <button className="link-btn" onClick={onLog}>Log your first film</button> or follow people from the <Link to="/films">film pages</Link>.</Empty>
          ) : (
            <div className="feed">{feed.items.map((e) => <Entry key={e.id} entry={e} />)}</div>
          )}
        </section>
      )}

      <section>
        <div className="section-head"><h2>Popular on Frameline</h2><Link to="/films">All films →</Link></div>
        {!popular ? <Loading /> : <div className="grid">{popular.map((f) => <FilmCard key={f.id} film={f} />)}</div>}
      </section>

      {lists.length > 0 && (
        <section>
          <div className="section-head"><h2>Popular lists</h2><Link to="/lists">All lists →</Link></div>
          <div className="list-grid">{lists.map((l) => <ListCard key={l.id} l={l} />)}</div>
        </section>
      )}
    </>
  );
}
export { ListCard };
