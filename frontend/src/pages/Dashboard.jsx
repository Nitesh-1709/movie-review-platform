import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { get } from '../api.js';
import { useAuth } from '../auth.jsx';
import Entry from '../components/Entry.jsx';
import { Empty, FilmCard, Histogram, Loading, Rail, Stars } from '../components/ui.jsx';
import { formatDate } from '../util.js';

function greeting() {
  const h = new Date().getHours();
  return h < 5 ? 'Still up' : h < 12 ? 'Good morning' : h < 18 ? 'Good afternoon' : 'Good evening';
}

function Tile({ value, label, to }) {
  const inner = <><b>{value}</b><span>{label}</span></>;
  return to ? <Link to={to} className="tile">{inner}</Link> : <div className="tile">{inner}</div>;
}

/** The member's own home: their numbers, what they logged last, what to watch next, and what friends are up to. */
export default function Dashboard({ onLog }) {
  const { user } = useAuth();
  const [profile, setProfile] = useState(null);
  const [watchlist, setWatchlist] = useState(null);
  const [recs, setRecs] = useState(null);
  const [airing, setAiring] = useState(null);
  const [feed, setFeed] = useState(null);
  const [error, setError] = useState(false);

  const load = useCallback(() => {
    if (!user) return;
    get(`/users/${user.username}`).then(setProfile).catch(() => setError(true));
    get(`/users/${user.username}/films?status=watchlist`).then(setWatchlist).catch(() => setWatchlist([]));
    get('/recommendations?limit=12').then(setRecs).catch(() => setRecs([]));
    get('/films?window=now&size=14').then((r) => setAiring(r.items)).catch(() => setAiring([]));
    get('/feed?size=8').then((r) => setFeed(r.items)).catch(() => setFeed([]));
  }, [user]);

  useEffect(() => {
    load();
    window.addEventListener('frameline:changed', load);
    return () => window.removeEventListener('frameline:changed', load);
  }, [load]);

  if (error) return <Empty>Could not load your dashboard. Refresh the page to try again.</Empty>;
  if (!profile) return <Loading />;
  const me = `/u/${user.username}`;

  return (
    <div className="dash">
      <header className="dash-head">
        <div>
          <p className="muted">{greeting()},</p>
          <h1>{user.displayName}</h1>
        </div>
        <div className="actions left wrap">
          <button className="btn primary big" onClick={onLog}>＋ Log a film</button>
          <Link to="/films" className="btn big">Find films</Link>
        </div>
      </header>

      <div className="stat-tiles wide big">
        <Tile value={profile.filmsWatched} label="films watched" to={`${me}?tab=watched`} />
        <Tile value={profile.watchedThisYear} label="this year" to={`${me}/year`} />
        <Tile value={profile.reviews} label="reviews written" to={`${me}?tab=diary`} />
        <Tile value={profile.watchlist} label="on your watchlist" to={`${me}?tab=watchlist`} />
        <Tile value={profile.avgRating != null ? profile.avgRating.toFixed(1) + '★' : '–'} label="average rating" />
        <Tile value={profile.lists} label="lists" to={`${me}?tab=lists`} />
        <Tile value={profile.followers} label="followers" to={`${me}/followers`} />
        <Tile value={profile.following} label="following" to={`${me}/following`} />
      </div>

      <section className="dash-grid">
        <div className="card">
          <div className="section-head"><h2>Recently logged</h2><Link to={`${me}?tab=diary`}>Full diary</Link></div>
          {profile.recent.length === 0 ? (
            <Empty>Nothing logged yet. <button className="link-btn" onClick={onLog}>Log your first film</button>.</Empty>
          ) : (
            <ul className="dash-list">
              {profile.recent.slice(0, 6).map((e) => (
                <li key={e.id}>
                  <Link to={`/film/${e.filmId}`}><b>{e.filmTitle}</b> <span className="muted">{e.filmYear}</span></Link>
                  <span className="muted small">{formatDate(e.watchedOn)}</span>
                  {e.rating != null && <Stars value={e.rating} size={13} />}
                </li>
              ))}
            </ul>
          )}
        </div>

        <div className="card">
          <div className="section-head"><h2>Your taste</h2><Link to="/welcome">Edit</Link></div>
          {profile.ratingHistogram.some((n) => n > 0) ? (
            <Histogram data={profile.ratingHistogram} average={profile.avgRating || 0} count={profile.ratingHistogram.reduce((a, b) => a + b, 0)} />
          ) : <p className="muted">Rate a few films and your rating spread shows up here.</p>}
          {profile.topGenres.length > 0 && <div className="chips dash-genres">{profile.topGenres.map((g) => <span key={g} className="chip on">{g}</span>)}</div>}
        </div>
      </section>

      {watchlist && watchlist.length > 0 && <Rail title="Your watchlist" to={`${me}?tab=watchlist`} films={watchlist.slice(0, 16)} />}

      {recs && recs.length > 0 && (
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

      <Rail title="Top airing now" to="/films?window=now" films={airing} />

      <section className="shelf">
        <div className="section-head"><h2>From you and the people you follow</h2><Link to="/members">Find people</Link></div>
        {!feed ? <Loading /> : feed.length === 0 ? <Empty>Nothing yet. Follow members to see their diaries here.</Empty>
          : <div className="feed">{feed.map((e) => <Entry key={e.id} entry={e} />)}</div>}
      </section>

      <nav className="dash-links" aria-label="Shortcuts">
        <Link to={me}>My profile</Link>
        <Link to={`${me}/year`}>Year in review</Link>
        <Link to="/lists/new">New list</Link>
        <Link to="/settings">Settings</Link>
      </nav>
    </div>
  );
}
