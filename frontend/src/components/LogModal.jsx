import { useState } from 'react';
import { post, put } from '../api.js';
import { useToast } from '../toast.jsx';
import { today } from '../util.js';
import { ErrorNote, FilmPicker, Modal, Poster, Stars } from './ui.jsx';

/** Log a film (or edit an existing diary entry). Rating uses half-star steps from 0.5 to 5. */
export default function LogModal({ film: initialFilm, entry, onClose, onSaved }) {
  const toast = useToast();
  const [film, setFilm] = useState(initialFilm || null);
  const [rating, setRating] = useState(entry?.rating ?? null);
  const [review, setReview] = useState(entry?.review ?? '');
  const [watchedOn, setWatchedOn] = useState(entry?.watchedOn ?? today());
  const [rewatch, setRewatch] = useState(entry?.rewatch ?? false);
  const [spoiler, setSpoiler] = useState(entry?.spoiler ?? false);
  const [liked, setLiked] = useState(initialFilm?.liked ?? false);
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);

  async function save(e) {
    e.preventDefault();
    if (!film) return setError(new Error('Choose a film first'));
    setBusy(true);
    setError(null);
    const body = { filmId: film.id, rating, review, watchedOn, rewatch, spoiler, liked };
    try {
      const saved = entry ? await put(`/diary/${entry.id}`, body) : await post('/diary', body);
      toast(entry ? 'Diary entry updated' : `Logged ${film.title}`);
      onSaved?.(saved);
      onClose();
    } catch (err) {
      setError(err);
      setBusy(false);
    }
  }

  return (
    <Modal title={entry ? 'Edit diary entry' : 'Log a film'} onClose={onClose}>
      <form onSubmit={save} className="form">
        {!film ? (
          <FilmPicker onPick={setFilm} autoFocus placeholder="Which film did you watch?" />
        ) : (
          <div className="log-film">
            <Poster film={film} size="sm" />
            <div>
              <h4>{film.title} <span className="muted">{film.year}</span></h4>
              {!entry && !initialFilm && <button type="button" className="link-btn" onClick={() => setFilm(null)}>Change film</button>}
            </div>
          </div>
        )}
        <div className="field" role="group" aria-label="Your rating">
          <span>Your rating</span>
          <div className="rating-row">
            <Stars value={rating} onChange={setRating} size={32} />
            <span className="muted">{rating ? `${rating} / 5` : 'tap a star (half steps allowed)'}</span>
            {rating && <button type="button" className="link-btn" onClick={() => setRating(null)}>clear</button>}
          </div>
        </div>
        <label>Watched on
          <input type="date" value={watchedOn} max={today()} onChange={(e) => setWatchedOn(e.target.value)} required />
        </label>
        <label>Review (optional)
          <textarea rows={4} maxLength={5000} value={review} onChange={(e) => setReview(e.target.value)} placeholder="What did you think?" />
        </label>
        <div className="checks">
          <label className="check"><input type="checkbox" checked={rewatch} onChange={(e) => setRewatch(e.target.checked)} /> I've watched this before</label>
          <label className="check"><input type="checkbox" checked={spoiler} onChange={(e) => setSpoiler(e.target.checked)} /> Contains spoilers</label>
          <label className="check"><input type="checkbox" checked={liked} onChange={(e) => setLiked(e.target.checked)} /> ♥ Like this film</label>
        </div>
        <p className="muted small">Reviews that mention endings, twists or deaths are blurred for people who haven't seen the film, even if you don't tick the box.</p>
        <ErrorNote error={error} />
        <div className="actions">
          <button type="button" className="btn ghost" onClick={onClose}>Cancel</button>
          <button className="btn primary" disabled={busy}>{busy ? 'Saving…' : 'Save'}</button>
        </div>
      </form>
    </Modal>
  );
}
