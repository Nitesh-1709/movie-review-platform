import { useState } from 'react';
import { Link } from 'react-router-dom';
import { del, post } from '../api.js';
import { useAuth } from '../auth.jsx';
import { useToast } from '../toast.jsx';
import { formatDate, isBlurred, timeAgo } from '../util.js';
import { Avatar, Stars } from './ui.jsx';

/** One diary entry / review, with auto spoiler blurring and a like button. */
export default function Entry({ entry: initial, onChange, showFilm = true, full = false }) {
  const { user } = useAuth();
  const toast = useToast();
  const [e, setE] = useState(initial);
  const [revealed, setRevealed] = useState(false);
  const blurred = isBlurred(e, user) && !revealed;

  async function toggleLike() {
    if (!user) return toast('Sign in to like reviews', 'err');
    try {
      const next = e.likedByMe ? await del(`/diary/${e.id}/like`) : await post(`/diary/${e.id}/like`);
      setE(next);
      onChange?.(next);
    } catch (err) {
      toast(err.message, 'err');
    }
  }

  return (
    <article className="entry">
      <Link to={`/u/${e.username}`} className="entry-avatar"><Avatar name={e.displayName} /></Link>
      <div className="entry-body">
        <header className="entry-head">
          <Link to={`/u/${e.username}`} className="who">{e.displayName}</Link>
          <span className="muted"> watched </span>
          {showFilm && <Link to={`/film/${e.filmId}`} className="film-link">{e.filmTitle} <span className="muted">{e.filmYear}</span></Link>}
          {e.rating != null && <Stars value={e.rating} size={15} />}
          {e.rewatch && <span className="tag" title="Rewatch">↻ rewatch</span>}
          {e.spoiler && <span className="tag warn">spoilers</span>}
        </header>
        <div className="muted small">{formatDate(e.watchedOn)} · logged {timeAgo(e.createdAt)}</div>
        {e.review && (
          <div className={'review' + (blurred ? ' blurred' : '')} onClick={blurred ? () => setRevealed(true) : undefined}>
            <p>{e.review}</p>
            {blurred && <button type="button" className="reveal" onClick={() => setRevealed(true)}>Contains spoilers - click to reveal</button>}
          </div>
        )}
        <footer className="entry-foot">
          <button className={'like-btn' + (e.likedByMe ? ' on' : '')} onClick={toggleLike} aria-pressed={e.likedByMe}>
            {e.likedByMe ? '♥' : '♡'} {e.likes}
          </button>
          <Link to={`/entry/${e.id}`} className="muted">💬 {e.comments}{full ? '' : e.comments === 1 ? ' comment' : ' comments'}</Link>
        </footer>
      </div>
    </article>
  );
}
