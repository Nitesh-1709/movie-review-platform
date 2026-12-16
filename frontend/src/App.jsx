import { useEffect, useState } from 'react';
import { Link, NavLink, Navigate, Route, Routes, useLocation, useNavigate } from 'react-router-dom';
import { post } from './api.js';
import { useAuth } from './auth.jsx';
import LogModal from './components/LogModal.jsx';
import { Avatar, FilmPicker, Loading, Logo, PosterDefs } from './components/ui.jsx';
import Admin from './pages/Admin.jsx';
import { Forgot, Login, Register } from './pages/AuthPages.jsx';
import EntryPage from './pages/EntryPage.jsx';
import Film from './pages/Film.jsx';
import Films from './pages/Films.jsx';
import Home from './pages/Home.jsx';
import { ListEdit, ListPage, Lists } from './pages/Lists.jsx';
import Reviews from './pages/Reviews.jsx';
import Members from './pages/Members.jsx';
import Notifications from './pages/Notifications.jsx';
import Profile from './pages/Profile.jsx';
import Settings from './pages/Settings.jsx';
import Welcome from './pages/Welcome.jsx';
import Year from './pages/Year.jsx';

function Protected({ children, admin }) {
  const { user } = useAuth();
  const loc = useLocation();
  if (user === undefined) return <Loading />;
  if (!user) return <Navigate to="/login" state={{ from: loc.pathname }} replace />;
  if (admin && user.role !== 'ADMIN') return <Navigate to="/" replace />;
  return children;
}

function Header({ onLog }) {
  const { user, setUser } = useAuth();
  const nav = useNavigate();
  async function logout() {
    await post('/auth/logout');
    setUser(null);
    nav('/');
  }
  return (
    <header className="topbar">
      <Link to="/" aria-label="Frameline home"><Logo /></Link>
      <nav className="main-nav" aria-label="Main">
        <NavLink to="/films">Films</NavLink>
        <NavLink to="/lists">Lists</NavLink>
        <NavLink to="/reviews">Reviews</NavLink>
        <NavLink to="/members">Members</NavLink>
        {user && <NavLink to="/" end>Feed</NavLink>}
        {user?.role === 'ADMIN' && <NavLink to="/admin">Admin</NavLink>}
      </nav>
      <div className="search-slot">
        <FilmPicker placeholder="Search films…" onPick={(f) => nav(`/film/${f.id}`)} />
      </div>
      <div className="top-actions">
        {user ? (
          <>
            <button className="btn primary small-btn" onClick={onLog}>＋ Log</button>
            <Link to="/notifications" className="bell" aria-label={`Notifications (${user.unreadNotifications} unread)`}>
              🔔{user.unreadNotifications > 0 && <span className="badge">{user.unreadNotifications}</span>}
            </Link>
            <div className="menu">
              <Link to={`/u/${user.username}`} aria-label="My profile"><Avatar name={user.displayName} size={32} /></Link>
              <div className="menu-pop">
                <Link to={`/u/${user.username}`}>Profile</Link>
                <Link to={`/u/${user.username}?tab=diary`}>Diary</Link>
                <Link to={`/u/${user.username}?tab=watchlist`}>Watchlist</Link>
                <Link to={`/u/${user.username}/year`}>Year in review</Link>
                <Link to="/settings">Settings</Link>
                <button onClick={logout}>Sign out</button>
              </div>
            </div>
          </>
        ) : user === null ? (
          <>
            <Link to="/login" className="btn ghost small-btn">Sign in</Link>
            <Link to="/register" className="btn primary small-btn">Join</Link>
          </>
        ) : null}
      </div>
    </header>
  );
}

function BottomNav({ onLog }) {
  const { user } = useAuth();
  return (
    <nav className="bottom-nav" aria-label="Mobile">
      <NavLink to="/" end>🏠<span>Home</span></NavLink>
      <NavLink to="/films">🎞️<span>Films</span></NavLink>
      <button onClick={user ? onLog : undefined} aria-label="Log a film" className="fab">＋</button>
      <NavLink to="/lists">📋<span>Lists</span></NavLink>
      <NavLink to={user ? `/u/${user.username}` : '/login'}>👤<span>{user ? 'Me' : 'Sign in'}</span></NavLink>
    </nav>
  );
}

export default function App() {
  const { user } = useAuth();
  const loc = useLocation();
  const [logging, setLogging] = useState(false);
  useEffect(() => { window.scrollTo(0, 0); }, [loc.pathname]);

  // First run: send new members through taste setup once.
  if (user && !user.tasteDone && !['/welcome', '/settings'].includes(loc.pathname) && loc.pathname === '/') {
    return <Navigate to="/welcome" replace />;
  }

  return (
    <>
      <PosterDefs />
      <a href="#main" className="skip">Skip to content</a>
      <Header onLog={() => setLogging(true)} />
      <main id="main" className="page">
        <Routes>
          <Route path="/" element={<Home onLog={() => setLogging(true)} />} />
          <Route path="/films" element={<Films />} />
          <Route path="/film/:id" element={<Film />} />
          <Route path="/entry/:id" element={<EntryPage />} />
          <Route path="/reviews" element={<Reviews />} />
          <Route path="/members" element={<Members mode="search" />} />
          <Route path="/u/:username/followers" element={<Members mode="followers" />} />
          <Route path="/u/:username/following" element={<Members mode="following" />} />
          <Route path="/lists" element={<Lists />} />
          <Route path="/lists/new" element={<Protected><ListEdit /></Protected>} />
          <Route path="/lists/:id" element={<ListPage />} />
          <Route path="/lists/:id/edit" element={<Protected><ListEdit /></Protected>} />
          <Route path="/u/:username" element={<Profile />} />
          <Route path="/u/:username/year" element={<Year />} />
          <Route path="/u/:username/year/:year" element={<Year />} />
          <Route path="/login" element={<Login />} />
          <Route path="/register" element={<Register />} />
          <Route path="/forgot" element={<Forgot />} />
          <Route path="/welcome" element={<Protected><Welcome /></Protected>} />
          <Route path="/notifications" element={<Protected><Notifications /></Protected>} />
          <Route path="/settings" element={<Protected><Settings /></Protected>} />
          <Route path="/admin" element={<Protected admin><Admin /></Protected>} />
          <Route path="*" element={<div className="empty"><h2>Lost in the dark</h2><p>That page doesn't exist. <Link to="/">Back to the lobby</Link></p></div>} />
        </Routes>
      </main>
      <footer className="footer"><Logo size={18} /> <span className="muted">A film diary for friends. Not affiliated with any other film site.</span></footer>
      <BottomNav onLog={() => setLogging(true)} />
      {logging && <LogModal onClose={() => setLogging(false)} onSaved={() => window.dispatchEvent(new Event('frameline:changed'))} />}
    </>
  );
}
