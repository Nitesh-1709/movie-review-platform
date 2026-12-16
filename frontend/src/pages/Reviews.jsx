import { useEffect, useState } from 'react';
import { get } from '../api.js';
import Entry from '../components/Entry.jsx';
import { Empty, Loading } from '../components/ui.jsx';

export default function Reviews() {
  const [mode, setMode] = useState('week');
  const [items, setItems] = useState(null);
  useEffect(() => {
    setItems(null);
    get(mode === 'week' ? '/reviews?sort=popular&period=week' : mode === 'all' ? '/reviews?sort=popular' : '/reviews?sort=recent').then(setItems);
  }, [mode]);
  return (
    <>
      <div className="section-head">
        <h1>Reviews</h1>
        <div className="seg">
          {[['week', 'Popular this week'], ['all', 'Popular ever'], ['recent', 'Newest']].map(([k, l]) => (
            <button key={k} className={mode === k ? 'on' : ''} onClick={() => setMode(k)}>{l}</button>
          ))}
        </div>
      </div>
      {!items ? <Loading /> : items.length === 0 ? <Empty>No reviews here yet.</Empty> : <div className="feed">{items.map((e) => <Entry key={e.id} entry={e} />)}</div>}
    </>
  );
}
