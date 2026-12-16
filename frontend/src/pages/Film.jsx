import { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { get, post, put } from '../api.js';
import { useAuth } from '../auth.jsx';
import Entry from '../components/Entry.jsx';
import LogModal from '../components/LogModal.jsx';
import { Empty, Histogram, Loading, Poster, Stars, TrailerModal } from '../components/ui.jsx';
import { useToast } from '../toast.jsx';
import { backdropSrc, runtimeText } from '../util.js';

export default function Film() {
  const { id } = useParams();
  const { user } = useAuth();
  const nav = useNavigate();
  const toast = useToast();
  const [d, setD] = useState(null);
  const [reviews, setReviews] = useState(null);
  const [friends, setFriends] = useState([]);
  const [sort, setSort] = useState('popular');
  const [logging, setLogging] = useState(false);
  const [trailer, setTrailer] = useState(false);
  const [myLists, setMyLists] = useState([]);
  const [error, setError] = useState(null);

  const load = useCallback(() => {
    get(`/films/${id}`).then(setD).catch(setError);
    get(`/films/${id}/friends`).then(setFriends).catch(() => setFriends([]));
    get(`/films/${id}/reviews?sort=${sort}`).then(setReviews).catch(() => setReviews([]));
  }, [id, sort, user?.id]); // eslint-disable-line react-hooks/exhaustive-deps
  useEffect(load, [load]);
  useEffect(() => { if (user) get(`/users/${user.username}/lists`).then(setMyLists); }, [user]);

  async function status(patch) {
    if (!user) return nav('/login');
    try {
      await put(`/films/${id}/status`, patch);
      load();
    } catch (err) { toast(err.message, 'err'); }
  }
  async function addToList(listId) {
    if (!listId) return;
    try {
      await post(`/lists/${listId}/items`, { filmId: Number(id) });
      toast('Added to list');
    } catch (err) { toast(err.message, 'err'); }
  }

  if (error) return <Empty>{error.status === 404 ? 'We couldn\'t find that film.' : error.message}</Empty>;
  if (!d) return <Loading />;
  const f = d.film;

  return (
    <>
      <section className="film-hero">
        {f.backdropPath && <img className="film-backdrop" src={backdropSrc(f.backdropPath)} alt="" fetchpriority="high" />}
        <div className="film-shade" />
        <div className="film-hero-in">
          <Poster film={f} size="lg" />
          <div className="film-main">
            <p className="hero-meta">{[f.year, runtimeText(f.runtime), f.language].filter(Boolean).join('   ·   ')}</p>
            <h1 aria-label={f.title}>{f.title.split(' ').map((w, k) => <span key={k} className="w"><i style={{ '--i': k }}>{w}</i></span>)}</h1>
            {f.tagline && <p className="hero-tag">{f.tagline}</p>}
            <div className="chips">{f.genres.map((g) => <Link key={g} className="chip" to={`/films?genre=${encodeURIComponent(g)}`}>{g}</Link>)}</div>
            <p className="desc">{f.description || 'No synopsis yet.'}</p>
            {f.director && <p className="credit"><span className="muted">Directed by</span> {f.director}</p>}

            <div className="actions left wrap">
              <button className="btn primary" onClick={() => (user ? setLogging(true) : nav('/login'))}>Log or review</button>
              {f.trailerKey && <button className="btn" onClick={() => setTrailer(true)}>Trailer</button>}
              <button className={'btn toggle' + (f.watched ? ' on' : '')} aria-pressed={f.watched} onClick={() => status({ watched: !f.watched })}>{f.watched ? '● Watched' : '○ Mark watched'}</button>
              <button className={'btn toggle heart' + (f.liked ? ' on' : '')} aria-pressed={f.liked} onClick={() => status({ liked: !f.liked })}>{f.liked ? '♥ Liked' : '♡ Like'}</button>
              <button className={'btn toggle' + (f.watchlist ? ' on' : '')} aria-pressed={f.watchlist} disabled={f.watched} onClick={() => status({ watchlist: !f.watchlist })}>{f.watchlist ? '✓ On watchlist' : '＋ Watchlist'}</button>
              {user && myLists.length > 0 && (
                <select className="btn ghost" value="" onChange={(e) => addToList(e.target.value)} aria-label="Add to list">
                  <option value="">Add to list…</option>
                  {myLists.map((l) => <option key={l.id} value={l.id}>{l.title}</option>)}
                </select>
              )}
            </div>
            {d.myRating != null && <p>Your rating: <Stars value={d.myRating} size={20} /></p>}
          </div>
        </div>
      </section>

      <section className="film-stats">
        <div>
          <h3>Ratings</h3>
          <Histogram data={d.histogram} average={f.avgRating} count={f.ratingCount} />
        </div>
        <div className="stat-tiles">
          {f.tmdbRating != null && <div className="tile"><b>{f.tmdbRating.toFixed(1)}</b><span>TMDB score</span></div>}
          <div className="tile"><b>{d.watchedCount}</b><span>watched</span></div>
          <div className="tile"><b>{d.likedCount}</b><span>likes</span></div>
          <div className="tile"><b>{d.watchlistCount}</b><span>watchlists</span></div>
        </div>
      </section>

      {friends.length > 0 && (
        <section>
          <h2>From people you follow</h2>
          <div className="feed">{friends.map((e) => <Entry key={e.id} entry={e} showFilm={false} />)}</div>
        </section>
      )}

      <section>
        <div className="section-head">
          <h2>Reviews</h2>
          <div className="seg">
            <button className={sort === 'popular' ? 'on' : ''} onClick={() => setSort('popular')}>Popular</button>
            <button className={sort === 'recent' ? 'on' : ''} onClick={() => setSort('recent')}>Recent</button>
          </div>
        </div>
        {!reviews ? <Loading /> : reviews.length === 0 ? <Empty>No reviews yet. Be the first to write one.</Empty> : (
          <div className="feed">{reviews.map((e) => <Entry key={e.id} entry={e} showFilm={false} />)}</div>
        )}
      </section>
      {trailer && <TrailerModal film={f} onClose={() => setTrailer(false)} />}
      {logging && <LogModal film={f} onClose={() => setLogging(false)} onSaved={load} />}
    </>
  );
}
