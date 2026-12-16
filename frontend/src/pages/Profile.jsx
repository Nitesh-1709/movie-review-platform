import { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import { del, get, post } from '../api.js';
import { useAuth } from '../auth.jsx';
import Entry from '../components/Entry.jsx';
import LogModal from '../components/LogModal.jsx';
import { Avatar, Empty, FilmCard, Histogram, Loading, Poster, Stars } from '../components/ui.jsx';
import { useToast } from '../toast.jsx';
import { formatDate } from '../util.js';
import { ListCard } from './Home.jsx';

const TABS = [['overview', 'Overview'], ['diary', 'Diary'], ['watched', 'Films'], ['liked', 'Likes'], ['watchlist', 'Watchlist'], ['lists', 'Lists']];

function DiaryTable({ username, mine }) {
  const [rows, setRows] = useState(null);
  const [edit, setEdit] = useState(null);
  const load = useCallback(() => { get(`/users/${username}/diary`).then(setRows); }, [username]);
  useEffect(load, [load]);
  if (!rows) return <Loading />;
  if (rows.length === 0) return <Empty>Nothing logged yet.</Empty>;
  let lastMonth = '';
  return (
    <>
      <table className="diary">
        <thead><tr><th>Date</th><th>Film</th><th>Rating</th><th title="Rewatch">↻</th><th>Review</th>{mine && <th />}</tr></thead>
        <tbody>
          {rows.map((r) => {
            const month = new Date(r.watchedOn + 'T00:00:00').toLocaleDateString(undefined, { month: 'long', year: 'numeric' });
            const header = month !== lastMonth ? <tr key={'m' + r.id} className="month-row"><td colSpan={mine ? 6 : 5}>{month}</td></tr> : null;
            lastMonth = month;
            return [header, (
              <tr key={r.id}>
                <td>{formatDate(r.watchedOn)}</td>
                <td><Link to={`/film/${r.filmId}`}>{r.filmTitle}</Link> <span className="muted">{r.filmYear}</span></td>
                <td>{r.rating != null && <Stars value={r.rating} size={14} />}</td>
                <td>{r.rewatch ? '↻' : ''}</td>
                <td>{r.review ? <Link to={`/entry/${r.id}`} className="muted">{r.spoiler ? '⚠ spoilers · ' : ''}read</Link> : ''}</td>
                {mine && <td><button className="link-btn" onClick={() => setEdit(r)}>edit</button></td>}
              </tr>
            )];
          })}
        </tbody>
      </table>
      {edit && <LogModal film={{ id: edit.filmId, title: edit.filmTitle, year: edit.filmYear }} entry={edit} onClose={() => setEdit(null)} onSaved={load} />}
    </>
  );
}

function FilmGrid({ username, status }) {
  const [films, setFilms] = useState(null);
  useEffect(() => { setFilms(null); get(`/users/${username}/films?status=${status}`).then(setFilms); }, [username, status]);
  if (!films) return <Loading />;
  return films.length === 0 ? <Empty>No films here yet.</Empty> : <div className="grid">{films.map((f) => <FilmCard key={f.id} film={f} />)}</div>;
}

export default function Profile() {
  const { username } = useParams();
  const [params, setParams] = useSearchParams();
  const { user } = useAuth();
  const nav = useNavigate();
  const toast = useToast();
  const [p, setP] = useState(null);
  const [lists, setLists] = useState(null);
  const [error, setError] = useState(null);
  const tab = params.get('tab') || 'overview';

  const load = useCallback(() => {
    get(`/users/${username}`).then((r) => { setP(r); setError(null); }).catch(setError);
  }, [username, user?.id]); // eslint-disable-line react-hooks/exhaustive-deps
  useEffect(load, [load]);
  useEffect(() => { if (tab === 'lists') get(`/users/${username}/lists`).then(setLists); }, [tab, username]);

  async function toggleFollow() {
    if (!user) return nav('/login');
    try {
      await (p.followedByMe ? del(`/users/${username}/follow`) : post(`/users/${username}/follow`));
      load();
    } catch (err) { toast(err.message, 'err'); }
  }

  if (error) return <Empty>No member called <b>{username}</b>.</Empty>;
  if (!p) return <Loading />;
  const year = new Date().getFullYear();

  return (
    <>
      <section className="profile-head">
        <Avatar name={p.user.displayName} size={84} />
        <div className="grow">
          <h1>{p.user.displayName} <span className="muted handle">@{p.user.username}</span></h1>
          {p.bio && <p>{p.bio}</p>}
          <p className="muted small">Joined {formatDate(p.joined)} · <Link to={`/u/${username}/followers`}><b>{p.followers}</b> followers</Link> · <Link to={`/u/${username}/following`}><b>{p.following}</b> following</Link></p>
          {p.topGenres.length > 0 && <p className="muted small">Mostly watches: {p.topGenres.join(', ')}</p>}
        </div>
        <div className="actions">
          {p.me ? <Link to="/settings" className="btn ghost">Edit profile</Link>
            : <button className={'btn ' + (p.followedByMe ? 'ghost' : 'primary')} onClick={toggleFollow}>{p.followedByMe ? 'Following ✓' : '＋ Follow'}</button>}
          <Link to={`/u/${username}/year/${year}`} className="btn ghost">{year} in review</Link>
        </div>
      </section>

      <div className="stat-tiles wide">
        <div className="tile"><b>{p.filmsWatched}</b><span>films</span></div>
        <div className="tile"><b>{p.watchedThisYear}</b><span>this year</span></div>
        <div className="tile"><b>{p.reviews}</b><span>reviews</span></div>
        <div className="tile"><b>{p.avgRating ?? '–'}</b><span>avg rating</span></div>
        <div className="tile"><b>{p.watchlist}</b><span>watchlist</span></div>
        <div className="tile"><b>{p.lists}</b><span>lists</span></div>
      </div>

      <div className="tabs" role="tablist">
        {TABS.map(([k, l]) => <button key={k} role="tab" aria-selected={tab === k} className={tab === k ? 'on' : ''} onClick={() => setParams(k === 'overview' ? {} : { tab: k })}>{l}</button>)}
      </div>

      {tab === 'overview' && (
        <>
          <section>
            <h2>Top four</h2>
            {p.favorites.length === 0 ? <Empty>{p.me ? <>Pick your four favourite films in <Link to="/settings">settings</Link>.</> : 'No favourites chosen yet.'}</Empty> : (
              <div className="grid four">{p.favorites.map((f) => <FilmCard key={f.id} film={f} />)}</div>
            )}
          </section>
          <section className="film-stats">
            <div><h3>Rating distribution</h3><Histogram data={p.ratingHistogram} average={p.avgRating || 0} count={p.ratingHistogram.reduce((a, b) => a + b, 0)} /></div>
          </section>
          <section>
            <h2>Recent activity</h2>
            {p.recent.length === 0 ? <Empty>No diary entries yet.</Empty> : <div className="feed">{p.recent.map((e) => <Entry key={e.id} entry={e} />)}</div>}
          </section>
        </>
      )}
      {tab === 'diary' && <DiaryTable username={username} mine={p.me} />}
      {['watched', 'liked', 'watchlist'].includes(tab) && <FilmGrid username={username} status={tab} />}
      {tab === 'lists' && (!lists ? <Loading /> : lists.length === 0 ? <Empty>No lists yet.</Empty> : <div className="list-grid">{lists.map((l) => <ListCard key={l.id} l={l} />)}</div>)}
    </>
  );
}
