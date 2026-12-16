import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { get, post } from '../api.js';
import { useAuth } from '../auth.jsx';
import { Avatar, Empty, Loading } from '../components/ui.jsx';
import { timeAgo } from '../util.js';

function text(n) {
  switch (n.type) {
    case 'LIKE': return <>liked your review of <b>{n.filmTitle}</b></>;
    case 'COMMENT': return <>commented on your review of <b>{n.filmTitle}</b></>;
    case 'FOLLOW': return <>started following you</>;
    default: return n.type;
  }
}

export default function Notifications() {
  const { refresh } = useAuth();
  const [items, setItems] = useState(null);
  useEffect(() => {
    get('/notifications').then(setItems);
    post('/notifications/read').then(refresh); // opening the page marks everything as read
  }, []); // eslint-disable-line react-hooks/exhaustive-deps
  return (
    <section className="narrow">
      <h1>Notifications</h1>
      {!items ? <Loading /> : items.length === 0 ? <Empty>You're all caught up.</Empty> : (
        <ul className="notifs">
          {items.map((n) => (
            <li key={n.id} className={n.read ? '' : 'unread'}>
              <Avatar name={n.actor.displayName} size={34} />
              <div>
                <Link to={`/u/${n.actor.username}`}><b>{n.actor.displayName}</b></Link> {text(n)}
                <div className="muted small">{timeAgo(n.createdAt)}</div>
              </div>
              {n.entryId && <Link className="btn ghost small-btn" to={`/entry/${n.entryId}`}>View</Link>}
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
