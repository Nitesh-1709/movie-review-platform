import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { get, qs } from '../api.js';
import { Avatar, Empty, Loading } from '../components/ui.jsx';

function Row({ u }) {
  return (
    <li><Avatar name={u.displayName} size={38} />
      <Link to={`/u/${u.username}`}><b>{u.displayName}</b> <span className="muted">@{u.username}</span></Link></li>
  );
}

/** /members = search all members; /u/:username/followers and /following = social graph lists. */
export default function Members({ mode }) {
  const { username } = useParams();
  const [q, setQ] = useState('');
  const [rows, setRows] = useState(null);
  useEffect(() => {
    const t = setTimeout(() => {
      const url = mode === 'search' ? '/users' + qs({ q }) : `/users/${username}/${mode}`;
      get(url).then(setRows);
    }, mode === 'search' ? 200 : 0);
    return () => clearTimeout(t);
  }, [mode, q, username]);
  const title = mode === 'search' ? 'Members' : mode === 'followers' ? `Followers of @${username}` : `@${username} is following`;
  return (
    <section className="narrow">
      <h1>{title}</h1>
      {mode === 'search' && <input type="search" value={q} onChange={(e) => setQ(e.target.value)} placeholder="Find members by name…" autoFocus />}
      {!rows ? <Loading /> : rows.length === 0 ? <Empty>Nobody here yet.</Empty> : <ul className="notifs">{rows.map((u) => <Row key={u.id} u={u} />)}</ul>}
    </section>
  );
}
