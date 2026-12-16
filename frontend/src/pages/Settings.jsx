import { useEffect, useState } from 'react';
import { get, post, put } from '../api.js';
import { useAuth } from '../auth.jsx';
import { Chips, ErrorNote, FilmPicker, Loading } from '../components/ui.jsx';
import { useToast } from '../toast.jsx';

export default function Settings() {
  const { user, refresh } = useAuth();
  const toast = useToast();
  const [profile, setProfile] = useState(null);
  const [favs, setFavs] = useState([]);
  const [facets, setFacets] = useState(null);
  const [genres, setGenres] = useState([]);
  const [languages, setLanguages] = useState([]);
  const [pw, setPw] = useState({ currentPassword: '', newPassword: '' });
  const [err, setErr] = useState({});

  useEffect(() => {
    get(`/users/${user.username}`).then((p) => { setProfile({ displayName: p.user.displayName, bio: p.bio || '' }); setFavs(p.favorites); });
    get('/facets').then(setFacets);
  }, [user.username]);

  const run = (key, fn, ok) => async (e) => {
    e?.preventDefault();
    setErr((x) => ({ ...x, [key]: null }));
    try { await fn(); toast(ok); } catch (x) { setErr((o) => ({ ...o, [key]: x })); }
  };
  const toggle = (list, set) => (v) => set(list.includes(v) ? list.filter((x) => x !== v) : [...list, v]);

  if (!profile || !facets) return <Loading />;
  return (
    <section className="narrow">
      <h1>Settings</h1>

      <form className="form card" onSubmit={run('profile', async () => { await put('/me/profile', profile); refresh(); }, 'Profile saved')}>
        <h3>Profile</h3>
        <label>Display name<input value={profile.displayName} maxLength={60} onChange={(e) => setProfile({ ...profile, displayName: e.target.value })} required /></label>
        <label>Bio<textarea rows={3} maxLength={400} value={profile.bio} onChange={(e) => setProfile({ ...profile, bio: e.target.value })} /></label>
        <ErrorNote error={err.profile} />
        <button className="btn primary">Save profile</button>
      </form>

      <div className="card form">
        <h3>Top four favourite films</h3>
        <ol className="edit-items">
          {favs.map((f, i) => (
            <li key={f.id}><span className="rank">{i + 1}</span><span className="grow">{f.title} <span className="muted">{f.year}</span></span>
              <button className="icon-btn" onClick={() => setFavs(favs.filter((x) => x.id !== f.id))} aria-label="Remove">✕</button></li>
          ))}
        </ol>
        {favs.length < 4 && <FilmPicker placeholder="Add a favourite…" onPick={(f) => !favs.some((x) => x.id === f.id) && setFavs([...favs, f])} />}
        <ErrorNote error={err.favs} />
        <button className="btn primary" onClick={run('favs', () => put('/me/favorites', { filmIds: favs.map((f) => f.id) }), 'Favourites saved')}>Save favourites</button>
      </div>

      <div className="card form">
        <h3>Your taste (powers recommendations)</h3>
        <Chips options={facets.genres} selected={genres} onToggle={toggle(genres, setGenres)} />
        <Chips options={facets.languages} selected={languages} onToggle={toggle(languages, setLanguages)} />
        <ErrorNote error={err.taste} />
        <button className="btn primary" onClick={run('taste', async () => { await post('/auth/taste', { genres, languages }); refresh(); }, 'Taste saved')}>Save taste</button>
      </div>

      <form className="form card" onSubmit={run('pw', async () => { await post('/auth/change-password', pw); setPw({ currentPassword: '', newPassword: '' }); }, 'Password changed')}>
        <h3>Change password</h3>
        <label>Current password<input type="password" value={pw.currentPassword} onChange={(e) => setPw({ ...pw, currentPassword: e.target.value })} autoComplete="current-password" required /></label>
        <label>New password<input type="password" value={pw.newPassword} minLength={8} onChange={(e) => setPw({ ...pw, newPassword: e.target.value })} autoComplete="new-password" required /></label>
        <ErrorNote error={err.pw} />
        <button className="btn primary">Change password</button>
      </form>
    </section>
  );
}
