import { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { del, get, post } from '../api.js';
import { useAuth } from '../auth.jsx';
import Entry from '../components/Entry.jsx';
import LogModal from '../components/LogModal.jsx';
import { Avatar, Empty, ErrorNote, Loading } from '../components/ui.jsx';
import { useToast } from '../toast.jsx';
import { timeAgo } from '../util.js';

export default function EntryPage() {
  const { id } = useParams();
  const { user } = useAuth();
  const nav = useNavigate();
  const toast = useToast();
  const [entry, setEntry] = useState(null);
  const [comments, setComments] = useState([]);
  const [body, setBody] = useState('');
  const [editing, setEditing] = useState(false);
  const [error, setError] = useState(null);
  const [key, setKey] = useState(0);

  const load = useCallback(() => {
    get(`/entries/${id}`).then((e) => { setEntry(e); setKey((k) => k + 1); }).catch(setError);
    get(`/entries/${id}/comments`).then(setComments).catch(() => {});
  }, [id, user?.id]); // eslint-disable-line react-hooks/exhaustive-deps
  useEffect(load, [load]);

  async function send(e) {
    e.preventDefault();
    try {
      await post(`/diary/${id}/comments`, { body });
      setBody('');
      load();
    } catch (err) { toast(err.message, 'err'); }
  }
  async function removeComment(cid) {
    await del(`/comments/${cid}`);
    load();
  }
  async function removeEntry() {
    if (!confirm('Delete this diary entry? Its likes and comments go with it.')) return;
    await del(`/diary/${id}`);
    toast('Entry deleted');
    nav(`/u/${user.username}`);
  }

  if (error) return <Empty>That entry doesn't exist (it may have been deleted).</Empty>;
  if (!entry) return <Loading />;
  const mine = user && user.id === entry.userId;
  return (
    <section className="narrow">
      <Entry key={key} entry={entry} full />
      {(mine || user?.role === 'ADMIN') && (
        <div className="actions left">
          {mine && <button className="btn ghost small-btn" onClick={() => setEditing(true)}>Edit</button>}
          <button className="btn danger small-btn" onClick={removeEntry}>Delete</button>
        </div>
      )}
      <h3>Comments</h3>
      {comments.length === 0 && <p className="muted">No comments yet.</p>}
      <ul className="comments">
        {comments.map((c) => (
          <li key={c.id}>
            <Avatar name={c.displayName} size={30} />
            <div>
              <Link to={`/u/${c.username}`}><b>{c.displayName}</b></Link> <span className="muted small">{timeAgo(c.createdAt)}</span>
              <p>{c.body}</p>
              {user && (user.id === c.userId || mine || user.role === 'ADMIN') && <button className="link-btn" onClick={() => removeComment(c.id)}>delete</button>}
            </div>
          </li>
        ))}
      </ul>
      {user ? (
        <form onSubmit={send} className="comment-form">
          <textarea rows={2} value={body} onChange={(e) => setBody(e.target.value)} maxLength={1000} placeholder="Add a comment…" required />
          <button className="btn primary">Post</button>
        </form>
      ) : <p className="muted"><Link to="/login">Sign in</Link> to comment.</p>}
      <ErrorNote error={null} />
      {editing && (
        <LogModal
          film={{ id: entry.filmId, title: entry.filmTitle, year: entry.filmYear, language: '' }}
          entry={entry}
          onClose={() => setEditing(false)}
          onSaved={load}
        />
      )}
    </section>
  );
}
