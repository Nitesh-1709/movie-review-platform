import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { get, post } from '../api.js';
import { useAuth } from '../auth.jsx';
import { Chips, Loading } from '../components/ui.jsx';

/** First-run taste setup: picks genres and languages that seed recommendations. */
export default function Welcome() {
  const { user, setUser } = useAuth();
  const nav = useNavigate();
  const [facets, setFacets] = useState(null);
  const [genres, setGenres] = useState([]);
  const [languages, setLanguages] = useState([]);
  useEffect(() => { get('/facets').then(setFacets); }, []);
  const toggle = (list, set) => (v) => set(list.includes(v) ? list.filter((x) => x !== v) : [...list, v]);

  async function save(skip) {
    setUser(await post('/auth/taste', skip ? { genres: [], languages: [] } : { genres, languages }));
    nav('/');
  }
  if (!facets) return <Loading />;
  return (
    <section className="narrow">
      <h1>Welcome, {user.displayName.split(' ')[0]} 🎬</h1>
      <p className="lead">Tell us what you like and we'll suggest films - with the reason for each one.</p>
      <h3>Genres you enjoy</h3>
      <Chips options={facets.genres} selected={genres} onToggle={toggle(genres, setGenres)} />
      <h3>Languages you watch in</h3>
      <Chips options={facets.languages} selected={languages} onToggle={toggle(languages, setLanguages)} />
      <div className="actions">
        <button className="btn ghost" onClick={() => save(true)}>Skip for now</button>
        <button className="btn primary" onClick={() => save(false)}>Show me films</button>
      </div>
    </section>
  );
}
