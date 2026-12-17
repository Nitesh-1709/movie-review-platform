import { useCallback, useEffect, useState } from 'react';
import { Link, NavLink, Navigate, Route, Routes, useNavigate } from 'react-router-dom';
import { del, get, post, put, qs } from '../api.js';
import { useAuth } from '../auth.jsx';
import { Empty, ErrorNote, Loading, Logo } from '../components/ui.jsx';
import { useToast } from '../toast.jsx';
import { formatDate } from '../util.js';

const BLANK = { title: '', genres: '', language: '', releaseYear: '', director: '', description: '' };

function SyncCard() {
  const toast = useToast();
  const [st, setSt] = useState(null);
  const refresh = useCallback(() => get('/admin/sync').then(setSt).catch(() => {}), []);
  useEffect(() => { refresh(); const t = setInterval(refresh, 4000); return () => clearInterval(t); }, [refresh]);
  async function run() {
    const r = await post('/admin/sync');
    toast(r.message);
    refresh();
  }
  if (!st) return null;
  return (
    <div className="card">
      <h3>Film catalogue (TMDB)</h3>
      {!st.enabled ? (
        <p className="muted">Not connected. Put <code>TMDB_TOKEN=...</code> in your <code>.env</code> and restart the API. Films then import by themselves and refresh every 6 hours.</p>
      ) : (
        <>
          <p>{st.tmdbFilms} films from TMDB. {st.running ? 'Syncing now…' : st.lastRun ? `Last sync ${formatDate(st.lastRun)}: ${st.lastAdded} new, ${st.lastRefreshed} refreshed.` : 'No sync has finished yet.'}</p>
          {st.lastError && <div className="error-note">{st.lastError}</div>}
          <button className="btn primary" disabled={st.running} onClick={run}>{st.running ? 'Syncing…' : 'Sync now'}</button>
        </>
      )}
    </div>
  );
}

function FilmsAdmin() {
  const toast = useToast();
  const [q, setQ] = useState('');
  const [data, setData] = useState(null);
  const [form, setForm] = useState(null);
  const [editId, setEditId] = useState(null);
  const [error, setError] = useState(null);
  const load = useCallback(() => { get('/films' + qs({ q, size: 60, sort: 'title' })).then(setData); }, [q]);
  useEffect(() => { const t = setTimeout(load, 200); return () => clearTimeout(t); }, [load]);

  function edit(f) {
    setEditId(f.id);
    setForm({ title: f.title, genres: f.genres.join(', '), language: f.language || '', releaseYear: f.year || '', director: f.director || '', description: f.description || '' });
  }
  async function save(e) {
    e.preventDefault();
    setError(null);
    const body = { ...form, releaseYear: form.releaseYear ? Number(form.releaseYear) : null };
    try {
      await (editId ? put(`/admin/films/${editId}`, body) : post('/admin/films', body));
      toast('Film saved');
      setForm(null); setEditId(null); load();
    } catch (err) { setError(err); }
  }
  async function remove(f) {
    if (!confirm(`Delete "${f.title}"? All diary entries for it are deleted too. This cannot be undone.`)) return;
    await del(`/admin/films/${f.id}`);
    toast('Film deleted'); load();
  }
  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value });

  return (
    <>
      <div className="filters">
        <label className="filter grow">Search<input value={q} onChange={(e) => setQ(e.target.value)} placeholder="Find a film" /></label>
        <button className="btn primary" onClick={() => { setEditId(null); setForm({ ...BLANK }); }}>＋ Add film</button>
      </div>
      {form && (
        <form onSubmit={save} className="form card">
          <h3>{editId ? 'Edit film' : 'Add film'}</h3>
          <div className="row2">
            <label>Title<input value={form.title} onChange={set('title')} required /></label>
            <label>Year<input type="number" min="1888" max="2100" value={form.releaseYear} onChange={set('releaseYear')} /></label>
          </div>
          <div className="row2">
            <label>Genres (comma separated)<input value={form.genres} onChange={set('genres')} /></label>
            <label>Language<input value={form.language} onChange={set('language')} /></label>
          </div>
          <label>Director<input value={form.director} onChange={set('director')} /></label>
          <label>Description<textarea rows={3} value={form.description} onChange={set('description')} /></label>
          <ErrorNote error={error} />
          <div className="actions"><button type="button" className="btn ghost" onClick={() => setForm(null)}>Cancel</button><button className="btn primary">Save</button></div>
        </form>
      )}
      {!data ? <Loading /> : (
        <table className="admin-table">
          <thead><tr><th>Title</th><th>Year</th><th>Language</th><th>Director</th><th>Ratings</th><th /></tr></thead>
          <tbody>{data.items.map((f) => (
            <tr key={f.id}><td><Link to={`/film/${f.id}`}>{f.title}</Link></td><td>{f.year}</td><td>{f.language}</td><td>{f.director}</td><td>{f.ratingCount}</td>
              <td className="nowrap"><button className="link-btn" onClick={() => edit(f)}>edit</button> · <button className="link-btn danger-text" onClick={() => remove(f)}>delete</button></td></tr>
          ))}</tbody>
        </table>
      )}
    </>
  );
}

function UsersAdmin() {
  const { user: me } = useAuth();
  const toast = useToast();
  const [q, setQ] = useState('');
  const [rows, setRows] = useState(null);
  const load = useCallback(() => { get('/admin/users' + qs({ q })).then(setRows); }, [q]);
  useEffect(() => { const t = setTimeout(load, 200); return () => clearTimeout(t); }, [load]);
  async function patch(u, body, msg) {
    try { await put(`/admin/users/${u.id}`, body); toast(msg); load(); } catch (e) { toast(e.message, 'err'); }
  }
  return (
    <>
      <div className="filters"><label className="filter grow">Search<input value={q} onChange={(e) => setQ(e.target.value)} placeholder="Username, name or email" /></label></div>
      {!rows ? <Loading /> : (
        <table className="admin-table">
          <thead><tr><th>User</th><th>Email</th><th>Role</th><th>Status</th><th>Joined</th><th /></tr></thead>
          <tbody>{rows.map((u) => (
            <tr key={u.id}>
              <td><Link to={`/u/${u.username}`}>{u.displayName}</Link> <span className="muted">@{u.username}</span></td>
              <td>{u.email}</td><td>{u.role}</td>
              <td>{!u.enabled ? <span className="tag warn">disabled</span> : u.locked ? <span className="tag warn">locked</span> : <span className="tag">active</span>}</td>
              <td>{formatDate(u.createdAt)}</td>
              <td className="nowrap">
                {u.locked && <button className="link-btn" onClick={() => patch(u, { unlock: true }, 'Account unlocked')}>unlock</button>}{' '}
                {u.id !== me.id && <>
                  <button className="link-btn" onClick={() => patch(u, { enabled: !u.enabled }, u.enabled ? 'User disabled' : 'User enabled')}>{u.enabled ? 'disable' : 'enable'}</button>{' '}
                  <button className="link-btn" onClick={() => patch(u, { role: u.role === 'ADMIN' ? 'USER' : 'ADMIN' }, 'Role changed')}>{u.role === 'ADMIN' ? 'make user' : 'make admin'}</button>
                </>}
              </td>
            </tr>
          ))}</tbody>
        </table>
      )}
    </>
  );
}

function ReviewsAdmin() {
  const toast = useToast();
  const [q, setQ] = useState('');
  const [rows, setRows] = useState(null);
  const load = useCallback(() => { get('/admin/reviews' + qs({ q })).then(setRows); }, [q]);
  useEffect(() => { const t = setTimeout(load, 200); return () => clearTimeout(t); }, [load]);
  async function remove(r) {
    if (!confirm('Delete this entry and its likes and comments?')) return;
    await del(`/admin/reviews/${r.id}`);
    toast('Entry deleted'); load();
  }
  return (
    <>
      <div className="filters"><label className="filter grow">Search<input value={q} onChange={(e) => setQ(e.target.value)} placeholder="Text, film or username" /></label></div>
      {!rows ? <Loading /> : rows.length === 0 ? <Empty>No reviews.</Empty> : (
        <ul className="admin-reviews">{rows.map((r) => (
          <li key={r.id}>
            <div><b>@{r.username}</b> on <Link to={`/film/${r.filmId}`}>{r.filmTitle}</Link> {r.rating != null && <span className="muted">· {r.rating}★</span>} <span className="muted">· {formatDate(r.watchedOn)}</span>
              <p>{r.review}</p></div>
            <button className="btn danger small-btn" onClick={() => remove(r)}>Delete</button>
          </li>
        ))}</ul>
      )}
    </>
  );
}

function Overview() {
  const [s, setS] = useState(null);
  const [sync, setSync] = useState(null);
  const [error, setError] = useState(null);
  useEffect(() => {
    get('/admin/stats').then(setS).catch(setError);
    get('/admin/sync').then(setSync).catch(() => {});
  }, []);
  if (error) return <ErrorNote error={error} />;
  if (!s) return <Loading />;
  const max = Math.max(1, ...s.activity.map((d) => d.count));
  return (
    <>
      <div className="stat-tiles wide big">
        <Link className="tile" to="/admin/users"><b>{s.users}</b><span>members</span></Link>
        <Link className="tile" to="/admin/users"><b>{s.newUsers7d}</b><span>new this week</span></Link>
        <Link className="tile" to="/admin/films"><b>{s.films}</b><span>films</span></Link>
        <Link className="tile" to="/admin/films"><b>{s.inTheatres}</b><span>in theatres</span></Link>
        <div className="tile"><b>{s.comingSoon}</b><span>coming soon</span></div>
        <div className="tile"><b>{s.entries}</b><span>diary entries</span></div>
        <Link className="tile" to="/admin/reviews"><b>{s.reviews}</b><span>reviews</span></Link>
        <div className="tile"><b>{s.lists}</b><span>lists</span></div>
      </div>
      {(s.locked > 0 || s.disabled > 0) && (
        <p className="admin-alert">{s.locked > 0 && <>{s.locked} account{s.locked === 1 ? ' is' : 's are'} locked. </>}{s.disabled > 0 && <>{s.disabled} disabled. </>}<Link to="/admin/users">Review members</Link></p>
      )}
      <div className="dash-grid">
        <div className="card">
          <div className="section-head"><h2>Diary activity</h2><span className="muted small">last 14 days · {s.entries7d} this week</span></div>
          <div className="bars" role="img" aria-label="Diary entries per day, last 14 days">
            {s.activity.map((d) => (
              <div key={d.day} className="bar-col" title={`${d.day}: ${d.count}`}>
                <i style={{ height: `${Math.max(3, (d.count / max) * 100)}%` }} />
                <span>{new Date(d.day + 'T00:00:00').getDate()}</span>
              </div>
            ))}
          </div>
        </div>
        <div className="card">
          <div className="section-head"><h2>Most logged films</h2></div>
          {s.topFilms.length === 0 ? <p className="muted">No diary entries yet.</p> : (
            <ol className="dash-list">{s.topFilms.map((f) => <li key={f.id}><Link to={`/film/${f.id}`}><b>{f.title}</b> <span className="muted">{f.year}</span></Link><span className="muted small">{f.logs} log{f.logs === 1 ? '' : 's'}</span></li>)}</ol>
          )}
        </div>
      </div>
      <div className="dash-grid">
        <div className="card">
          <div className="section-head"><h2>Newest members</h2><Link to="/admin/users">All members</Link></div>
          {s.latestUsers.length === 0 ? <p className="muted">Nobody has registered yet.</p> : (
            <ul className="dash-list">{s.latestUsers.map((u) => <li key={u.id}><Link to={`/u/${u.username}`}><b>{u.displayName}</b> <span className="muted">@{u.username}</span></Link><span className="muted small">{formatDate(u.createdAt)}</span></li>)}</ul>
          )}
        </div>
        <div className="card">
          <div className="section-head"><h2>Film catalogue</h2><Link to="/admin/catalogue">Manage</Link></div>
          {!sync ? <p className="muted">Loading…</p> : !sync.enabled ? <p className="muted">TMDB is not connected.</p> : (
            <p>{sync.tmdbFilms} films from TMDB. {sync.running ? 'Syncing now…' : sync.lastRun ? `Last sync ${formatDate(sync.lastRun)}: ${sync.lastAdded} new, ${sync.lastRefreshed} refreshed.` : 'No sync has finished yet.'}</p>
          )}
        </div>
      </div>
    </>
  );
}

const NAV = [['/admin', 'Overview', true], ['/admin/films', 'Films'], ['/admin/users', 'Members'], ['/admin/reviews', 'Reviews'], ['/admin/catalogue', 'Catalogue']];

/** The administrator's own console: separate from the public site, with its own navigation. */
export default function Admin() {
  const { user, setUser } = useAuth();
  const nav = useNavigate();
  async function logout() {
    await post('/auth/logout');
    setUser(null);
    nav('/admin/login');
  }
  return (
    <div className="admin-shell">
      <aside className="admin-side">
        <Link to="/admin" aria-label="Admin overview"><Logo size={26} /></Link>
        <span className="admin-badge">Admin console</span>
        <nav aria-label="Admin">
          {NAV.map(([to, label, end]) => <NavLink key={to} to={to} end={!!end}>{label}</NavLink>)}
        </nav>
        <div className="admin-side-foot">
          <Link to="/" className="muted">View public site</Link>
          <span className="muted small">Signed in as {user.displayName}</span>
          <button className="btn ghost small-btn" onClick={logout}>Sign out</button>
        </div>
      </aside>
      <section className="admin-main">
        <Routes>
          <Route index element={<><h1>Overview</h1><Overview /></>} />
          <Route path="films" element={<><h1>Films</h1><FilmsAdmin /></>} />
          <Route path="users" element={<><h1>Members</h1><UsersAdmin /></>} />
          <Route path="reviews" element={<><h1>Reviews</h1><ReviewsAdmin /></>} />
          <Route path="catalogue" element={<><h1>Catalogue</h1><SyncCard /></>} />
          <Route path="*" element={<Navigate to="/admin" replace />} />
        </Routes>
      </section>
    </div>
  );
}
