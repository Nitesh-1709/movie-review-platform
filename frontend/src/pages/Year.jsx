import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { get } from '../api.js';
import { Empty, FilmCard, Histogram, Loading, Stars } from '../components/ui.jsx';
import { formatDate } from '../util.js';

const MONTHS = ['J', 'F', 'M', 'A', 'M', 'J', 'J', 'A', 'S', 'O', 'N', 'D'];

function Bars({ items, unit }) {
  const max = Math.max(1, ...items.map((i) => i.count));
  return (
    <ul className="bars">
      {items.map((i) => (
        <li key={i.name}><span className="bar-name">{i.name}</span>
          <span className="bar-track"><span style={{ width: `${(i.count / max) * 100}%` }} /></span>
          <span className="muted">{i.count}{unit}</span></li>
      ))}
    </ul>
  );
}

export default function Year() {
  const { username, year } = useParams();
  const nav = useNavigate();
  const [s, setS] = useState(null);
  const [error, setError] = useState(null);
  useEffect(() => {
    setS(null);
    get(`/users/${username}/year${year ? '/' + year : ''}`).then(setS).catch(setError);
  }, [username, year]);

  if (error) return <Empty>Couldn't load that year.</Empty>;
  if (!s) return <Loading />;
  const maxM = Math.max(1, ...s.perMonth);
  return (
    <>
      <div className="year-hero">
        <p className="muted">@{username}'s</p>
        <h1>{s.year} <em>in film</em></h1>
        <label className="filter inline">Year
          <select value={s.year} onChange={(e) => nav(`/u/${username}/year/${e.target.value}`)}>
            {[...new Set([s.year, ...s.years])].sort((a, b) => b - a).map((y) => <option key={y}>{y}</option>)}
          </select>
        </label>
        <Link to={`/u/${username}`} className="muted">← profile</Link>
      </div>

      {s.logs === 0 ? <Empty>No films logged in {s.year}.</Empty> : (
        <>
          <div className="stat-tiles wide big">
            <div className="tile"><b>{s.films}</b><span>films watched</span></div>
            <div className="tile"><b>{s.logs}</b><span>diary entries</span></div>
            <div className="tile"><b>{s.avgRating ?? '–'}</b><span>average rating</span></div>
            <div className="tile"><b>{s.rewatches}</b><span>rewatches</span></div>
            <div className="tile"><b>{s.reviews}</b><span>reviews</span></div>
            <div className="tile"><b>{s.likesReceived}</b><span>likes received</span></div>
            <div className="tile"><b>{s.longestStreak}</b><span>longest streak (days)</span></div>
            <div className="tile"><b>{s.busiestMonth}</b><span>busiest month</span></div>
          </div>

          <section className="two-col">
            <div><h3>Films per month</h3>
              <div className="months">{s.perMonth.map((n, i) => (
                <div key={i} className="month"><span className="m-bar" style={{ height: `${(n / maxM) * 100}%` }} title={`${n}`} /><span>{MONTHS[i]}</span></div>))}</div></div>
            <div><h3>How you rated</h3><Histogram data={s.ratingDistribution} average={s.avgRating || 0} count={s.ratingDistribution.reduce((a, b) => a + b, 0)} /></div>
          </section>

          <section className="two-col three">
            <div><h3>Top genres</h3><Bars items={s.topGenres} /></div>
            <div><h3>Directors</h3><Bars items={s.topDirectors} /></div>
            <div><h3>Languages</h3><Bars items={s.languages} /></div>
            <div><h3>Decades</h3><Bars items={s.decades} /></div>
          </section>

          <section>
            <h2>Your highest rated</h2>
            <ol className="top-rated">
              {s.highestRated.map((e) => (
                <li key={e.id}><Link to={`/film/${e.filmId}`}>{e.filmTitle}</Link> <span className="muted">{e.filmYear}</span> <Stars value={e.rating} size={15} /></li>
              ))}
            </ol>
          </section>
          <section className="two-col">
            <div><h3>First film of {s.year}</h3><p><Link to={`/film/${s.first.filmId}`}>{s.first.filmTitle}</Link> · <span className="muted">{formatDate(s.first.watchedOn)}</span></p></div>
            <div><h3>Latest so far</h3><p><Link to={`/film/${s.last.filmId}`}>{s.last.filmTitle}</Link> · <span className="muted">{formatDate(s.last.watchedOn)}</span></p></div>
          </section>
        </>
      )}
    </>
  );
}
