import { useEffect, useState } from 'react';
import { Link, NavLink, Navigate, Route, Routes, useLocation, useNavigate } from 'react-router-dom';
import { post } from './api.js';
import { useAuth } from './auth.jsx';
import LogModal from './components/LogModal.jsx';
import { Avatar, FilmPicker, Loading, Logo, PosterDefs } from './components/ui.jsx';
import Admin from './pages/Admin.jsx';
import Dashboard from './pages/Dashboard.jsx';
import { Forgot, ForgotCode, ResetPassword, Login, Register } from './pages/AuthPages.jsx';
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

function Protected({ children, admin, member }) {
  const { user } = useAuth();
  const loc = useLocation();
  if (user === undefined) return <Loading />;
  // The admin console does not advertise itself: everyone else just gets the ordinary "not found" page.
  if (admin && user?.role !== 'ADMIN') return <NotFound />;
  if (!user) return <Navigate to="/login" state={{ from: loc.pathname }} replace />;
  // Administrators have their own console; the member dashboard is not for them.
  if (member && user.role === 'ADMIN') return <Navigate to="/admin" replace />;
  return children;
}

function NotFound() {
  return <div className="empty"><h2>Lost in the dark</h2><p>That page doesn't exist. <Link to="/">Back to the lobby</Link></p></div>;
}

function Header({ onLog }) {
  const { user, setUser } = useAuth();
  const nav = useNavigate();
  async function logout() {
    await post('/auth/logout');
    setUser(null);
    nav('/');
  }
  const [scrolled, setScrolled] = useState(false);
  useEffect(() => { const f = () => setScrolled(window.scrollY > 24); f(); window.addEventListener('scroll', f, { passive: true }); return () => window.removeEventListener('scroll', f); }, []);
  return (
    <header className={'topbar' + (scrolled ? ' solid' : '')}>
      <Link to="/" aria-label="Frameline home"><Logo /></Link>
      <nav className="main-nav" aria-label="Main">
        <NavLink to="/films">Films</NavLink>
        <NavLink to="/lists">Lists</NavLink>
        <NavLink to="/reviews">Reviews</NavLink>
        <NavLink to="/members">Members</NavLink>
        {user && user.role !== 'ADMIN' && <NavLink to="/dashboard">Dashboard</NavLink>}
        {user?.role === 'ADMIN' && <NavLink to="/admin">Admin console</NavLink>}
      </nav>
      <div className="search-slot">
        <FilmPicker placeholder="Search films…" onPick={(f) => nav(`/film/${f.id}`)} onSubmit={(q) => nav(`/films?q=${encodeURIComponent(q)}`)} />
      </div>
      <div className="top-actions">
        {user ? (
          <>
            {user.role !== 'ADMIN' && <button className="btn primary small-btn" onClick={onLog}>＋ Log</button>}
            <Link to="/notifications" className="bell" aria-label={`Notifications (${user.unreadNotifications} unread)`}>
              <Ico d={ICONS.bell} />{user.unreadNotifications > 0 && <span className="badge">{user.unreadNotifications}</span>}
            </Link>
            <div className="menu">
              <Link to={`/u/${user.username}`} aria-label="My profile"><Avatar name={user.displayName} size={32} /></Link>
              <div className="menu-pop">
                {user.role === 'ADMIN' ? <Link to="/admin">Admin console</Link> : <Link to="/dashboard">Dashboard</Link>}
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

function Ico({ d }) {
  return <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d={d} /></svg>;
}
const ICONS = {
  home: 'M3 11l9-8 9 8M5 10v10h5v-6h4v6h5V10',
  films: 'M4 4h16v16H4zM4 9h16M4 15h16M9 4v16M15 4v16',
  lists: 'M8 6h12M8 12h12M8 18h12M3.5 6h.01M3.5 12h.01M3.5 18h.01',
  me: 'M12 12a4 4 0 100-8 4 4 0 000 8zM4 21a8 8 0 0116 0',
  bell: 'M6 9a6 6 0 0112 0c0 6 2 7 2 7H4s2-1 2-7M10 20a2 2 0 004 0',
};

function BottomNav({ onLog }) {
  const { user } = useAuth();
  const navigate = useNavigate();
  return (
    <nav className="bottom-nav" aria-label="Mobile">
      <NavLink to="/" end><Ico d={ICONS.home} /><span>Home</span></NavLink>
      <NavLink to="/films"><Ico d={ICONS.films} /><span>Films</span></NavLink>
      <button onClick={user ? onLog : () => navigate('/login')} aria-label={user ? 'Log a film' : 'Sign in to log a film'} className="fab">＋</button>
      <NavLink to="/lists"><Ico d={ICONS.lists} /><span>Lists</span></NavLink>
      <NavLink to={!user ? '/login' : user.role === 'ADMIN' ? '/admin' : '/dashboard'}><Ico d={ICONS.me} /><span>{user ? (user.role === 'ADMIN' ? 'Admin' : 'Me') : 'Sign in'}</span></NavLink>
    </nav>
  );
}

export default function App() {
  const { user } = useAuth();
  const loc = useLocation();
  const [logging, setLogging] = useState(false);
  useEffect(() => { window.scrollTo(0, 0); }, [loc.pathname]);

  // Motion: reveal shelves as they scroll into view, and drive the progress bar.
  useEffect(() => {
    if (window.matchMedia('(prefers-reduced-motion: reduce)').matches) return undefined;
    const io = new IntersectionObserver((entries) => {
      entries.forEach((e) => { if (e.isIntersecting) { e.target.setAttribute('data-rv', '1'); io.unobserve(e.target); } });
    }, { rootMargin: '0px 0px -8% 0px', threshold: 0.08 });
    const scan = () => document.querySelectorAll('.rail:not([data-rv]), .shelf:not([data-rv]), .join-band:not([data-rv]), .grid:not([data-rv])').forEach((el) => { el.setAttribute('data-rv', '0'); io.observe(el); });
    scan();
    let raf = 0;
    const mo = new MutationObserver(() => { cancelAnimationFrame(raf); raf = requestAnimationFrame(scan); });
    mo.observe(document.getElementById('main'), { childList: true, subtree: true });
    const onScroll = () => {
      const h = document.documentElement;
      h.style.setProperty('--sp', String(h.scrollTop / Math.max(1, h.scrollHeight - h.clientHeight)));
    };
    window.addEventListener('scroll', onScroll, { passive: true });
    onScroll();
    return () => { io.disconnect(); mo.disconnect(); cancelAnimationFrame(raf); window.removeEventListener('scroll', onScroll); };
  }, []);

  // First run: send new members through taste setup once.
  if (user && user.role !== 'ADMIN' && !user.tasteDone && loc.pathname === '/') {
    return <Navigate to="/welcome" replace />;
  }

  // The admin console has its own layout: no public header, footer or tab bar.
  const inAdmin = loc.pathname.startsWith('/admin') && user?.role === 'ADMIN';

  return (
    <>
      <PosterDefs />
      <a href="#main" className="skip">Skip to content</a>
      <div className="progress" aria-hidden="true" />
      {!inAdmin && <Header onLog={() => setLogging(true)} />}
      <main id="main" className={'page' + (inAdmin ? ' admin-page' : '')}>
        <div key={inAdmin ? '/admin' : loc.pathname} className="route">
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
          <Route path="/dashboard" element={<Protected member><Dashboard onLog={() => setLogging(true)} /></Protected>} />
          <Route path="/register" element={<Register />} />
          <Route path="/forgot" element={<Forgot />} />
          <Route path="/forgot/code" element={<ForgotCode />} />
          <Route path="/reset-password" element={<ResetPassword />} />
          <Route path="/welcome" element={<Protected><Welcome /></Protected>} />
          <Route path="/notifications" element={<Protected><Notifications /></Protected>} />
          <Route path="/settings" element={<Protected><Settings /></Protected>} />
          <Route path="/admin/*" element={<Protected admin><Admin /></Protected>} />
          <Route path="*" element={<NotFound />} />
        </Routes>
        </div>
      </main>
      {!inAdmin && <footer className="footer">
        <Logo size={20} />
        <p className="muted small">Film data and images are provided by TMDB. This product uses the TMDB API but is not endorsed or certified by TMDB. Frameline is not affiliated with any other film site.</p>
      </footer>}
      {!inAdmin && <BottomNav onLog={() => setLogging(true)} />}
      {logging && <LogModal onClose={() => setLogging(false)} onSaved={() => window.dispatchEvent(new Event('frameline:changed'))} />}
    </>
  );
}
