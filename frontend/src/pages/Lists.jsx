import { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { del, get, post, put } from '../api.js';
import { useAuth } from '../auth.jsx';
import { Empty, ErrorNote, FilmPicker, Loading, Poster } from '../components/ui.jsx';
import { useToast } from '../toast.jsx';
import { ListCard } from './Home.jsx';

export function Lists() {
  const { user } = useAuth();
  const [lists, setLists] = useState(null);
  useEffect(() => { get('/lists').then(setLists); }, []);
  return (
    <>
      <div className="section-head">
        <h1>Lists</h1>
        {user && <Link to="/lists/new" className="btn primary">＋ New list</Link>}
      </div>
      {!lists ? <Loading /> : lists.length === 0 ? <Empty>No lists yet.</Empty> : <div className="list-grid">{lists.map((l) => <ListCard key={l.id} l={l} />)}</div>}
    </>
  );
}

export function ListPage() {
  const { id } = useParams();
  const { user } = useAuth();
  const nav = useNavigate();
  const toast = useToast();
  const [d, setD] = useState(null);
  const [error, setError] = useState(null);
  const load = useCallback(() => { get(`/lists/${id}`).then(setD).catch(setError); }, [id, user?.id]); // eslint-disable-line react-hooks/exhaustive-deps
  useEffect(load, [load]);

  async function like() {
    if (!user) return nav('/login');
    setD(d.summary.likedByMe ? await del(`/lists/${id}/like`) : await post(`/lists/${id}/like`));
  }
  async function remove() {
    if (!confirm('Delete this list?')) return;
    await del(`/lists/${id}`);
    toast('List deleted');
    nav('/lists');
  }

  if (error) return <Empty>List not found.</Empty>;
  if (!d) return <Loading />;
  const s = d.summary;
  const mine = user && user.id === s.userId;
  return (
    <>
      <div className="section-head">
        <div>
          <h1>{s.title}</h1>
          <p className="muted">A {s.ranked ? 'ranked ' : ''}list by <Link to={`/u/${s.username}`}>{s.displayName}</Link> · {s.filmCount} films</p>
        </div>
        <div className="actions">
          <button className={'btn toggle heart' + (s.likedByMe ? ' on' : '')} onClick={like} aria-pressed={s.likedByMe}>{s.likedByMe ? '♥' : '♡'} {s.likes}</button>
          {mine && <Link to={`/lists/${id}/edit`} className="btn ghost">Edit</Link>}
          {(mine || user?.role === 'ADMIN') && <button className="btn danger" onClick={remove}>Delete</button>}
        </div>
      </div>
      {s.description && <p className="lead">{s.description}</p>}
      {d.items.length === 0 ? <Empty>This list is empty.</Empty> : (
        <ol className={'list-items' + (s.ranked ? ' ranked' : '')}>
          {d.items.map((it) => (
            <li key={it.film.id}>
              {s.ranked && <span className="rank">{it.position}</span>}
              <Link to={`/film/${it.film.id}`}><Poster film={it.film} size="sm" /></Link>
              <div>
                <Link to={`/film/${it.film.id}`}><strong>{it.film.title}</strong></Link> <span className="muted">{it.film.year}</span>
                {it.note && <p className="muted">{it.note}</p>}
              </div>
            </li>
          ))}
        </ol>
      )}
    </>
  );
}

export function ListEdit() {
  const { id } = useParams();
  const nav = useNavigate();
  const toast = useToast();
  const [meta, setMeta] = useState({ title: '', description: '', ranked: false });
  const [items, setItems] = useState([]);
  const [error, setError] = useState(null);

  useEffect(() => {
    if (id) get(`/lists/${id}`).then((d) => {
      setMeta({ title: d.summary.title, description: d.summary.description || '', ranked: d.summary.ranked });
      setItems(d.items.map((i) => i.film));
    }).catch(setError);
  }, [id]);

  const add = (f) => setItems((l) => (l.some((x) => x.id === f.id) ? l : [...l, f]));
  const move = (i, dir) => setItems((l) => {
    const n = [...l];
    const j = i + dir;
    if (j < 0 || j >= n.length) return l;
    [n[i], n[j]] = [n[j], n[i]];
    return n;
  });

  async function save(e) {
    e.preventDefault();
    setError(null);
    try {
      const body = { ...meta, filmIds: items.map((f) => f.id) };
      let d;
      if (id) {
        await put(`/lists/${id}`, body);
        // films removed in the editor
        const current = (await get(`/lists/${id}`)).items.map((i) => i.film.id);
        for (const fid of current.filter((x) => !body.filmIds.includes(x))) await del(`/lists/${id}/items/${fid}`);
        for (const fid of body.filmIds.filter((x) => !current.includes(x))) await post(`/lists/${id}/items`, { filmId: fid });
        d = await put(`/lists/${id}/order`, { filmIds: body.filmIds });
      } else {
        d = await post('/lists', body);
      }
      toast('List saved');
      nav(`/lists/${d.summary.id}`);
    } catch (err) { setError(err); }
  }

  return (
    <section className="narrow">
      <h1>{id ? 'Edit list' : 'New list'}</h1>
      <form onSubmit={save} className="form">
        <label>Title<input value={meta.title} maxLength={120} onChange={(e) => setMeta({ ...meta, title: e.target.value })} required /></label>
        <label>Description<textarea rows={3} maxLength={1000} value={meta.description} onChange={(e) => setMeta({ ...meta, description: e.target.value })} /></label>
        <label className="check"><input type="checkbox" checked={meta.ranked} onChange={(e) => setMeta({ ...meta, ranked: e.target.checked })} /> Ranked list (numbered, order matters)</label>
        <h3>Films</h3>
        <FilmPicker onPick={add} placeholder="Add a film…" />
        <ol className="edit-items">
          {items.map((f, i) => (
            <li key={f.id}>
              {meta.ranked && <span className="rank">{i + 1}</span>}
              <span className="grow">{f.title} <span className="muted">{f.year}</span></span>
              <button type="button" className="icon-btn" onClick={() => move(i, -1)} aria-label="Move up">↑</button>
              <button type="button" className="icon-btn" onClick={() => move(i, 1)} aria-label="Move down">↓</button>
              <button type="button" className="icon-btn" onClick={() => setItems(items.filter((x) => x.id !== f.id))} aria-label="Remove">✕</button>
            </li>
          ))}
        </ol>
        <ErrorNote error={error} />
        <div className="actions"><button type="button" className="btn ghost" onClick={() => nav(-1)}>Cancel</button><button className="btn primary">Save list</button></div>
      </form>
    </section>
  );
}
