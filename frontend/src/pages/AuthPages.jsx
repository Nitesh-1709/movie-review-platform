import { useEffect, useRef, useState } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import { get, post } from '../api.js';
import { useAuth } from '../auth.jsx';
import { ErrorNote, Logo } from '../components/ui.jsx';
import { useToast } from '../toast.jsx';

const QUESTIONS = [
  'What was the name of your first school?',
  'What was your first pet\'s name?',
  'In which town were you born?',
  'What is your favourite film of all time?',
];

function Card({ title, children }) {
  return (
    <div className="auth-card">
      <Logo size={40} />
      <h1>{title}</h1>
      {children}
    </div>
  );
}

/** Google's "Continue with Google" button. Only shown when the server has a Google client id configured. */
function GoogleButton({ onDone, onError }) {
  const [clientId, setClientId] = useState(null);
  const holder = useRef(null);
  useEffect(() => { get('/auth/config').then((c) => setClientId(c.googleClientId || '')).catch(() => setClientId('')); }, []);
  useEffect(() => {
    if (!clientId) return undefined;
    let dead = false;
    const init = () => {
      if (dead || !window.google?.accounts?.id || !holder.current) return;
      window.google.accounts.id.initialize({
        client_id: clientId,
        callback: async (resp) => {
          try { onDone(await post('/auth/google', { credential: resp.credential })); } catch (err) { onError(err); }
        },
      });
      window.google.accounts.id.renderButton(holder.current, { theme: 'filled_black', size: 'large', shape: 'pill', text: 'continue_with', width: 320 });
    };
    if (window.google?.accounts?.id) init();
    else {
      let tag = document.getElementById('gsi-client');
      if (!tag) {
        tag = document.createElement('script');
        tag.id = 'gsi-client'; tag.src = 'https://accounts.google.com/gsi/client'; tag.async = true; tag.defer = true;
        document.head.appendChild(tag);
      }
      tag.addEventListener('load', init);
    }
    return () => { dead = true; };
  }, [clientId]); // eslint-disable-line react-hooks/exhaustive-deps
  if (!clientId) return null;
  return (
    <>
      <div className="or-line"><span>or</span></div>
      <div className="google-slot" ref={holder} />
    </>
  );
}

/** One sign-in for everyone. Administrators use the same form and are taken to their own console automatically. */
export function Login() {
  const { user, setUser } = useAuth();
  const nav = useNavigate();
  const loc = useLocation();
  const [f, setF] = useState({ username: '', password: '' });
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);

  if (user && !busy) return <Navigate to={user.role === 'ADMIN' ? '/admin' : '/dashboard'} replace />;

  function signedIn(me) {
    setUser(me);
    if (me.role === 'ADMIN') nav('/admin', { replace: true });
    else nav(me.tasteDone ? loc.state?.from || '/dashboard' : '/welcome', { replace: true });
  }

  async function submit(e) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      signedIn(await post('/auth/login', f));
    } catch (err) {
      setError(err);
      setBusy(false);
    }
  }

  return (
    <Card title="Welcome back">
      <form onSubmit={submit} className="form">
        <label>Email or username<input value={f.username} onChange={(e) => setF({ ...f, username: e.target.value })} autoComplete="username" required autoFocus /></label>
        <label>Password<input type="password" value={f.password} onChange={(e) => setF({ ...f, password: e.target.value })} autoComplete="current-password" required /></label>
        <ErrorNote error={error} />
        <button className="btn primary wide" disabled={busy}>{busy ? 'Signing in…' : 'Sign in'}</button>
      </form>
      <GoogleButton onDone={signedIn} onError={setError} />
      <p className="muted center"><Link to="/forgot">Forgot your password?</Link> · <Link to="/register">Create an account</Link></p>
    </Card>
  );
}

export function Register() {
  const { setUser } = useAuth();
  const nav = useNavigate();
  const [f, setF] = useState({ username: '', displayName: '', email: '', password: '', securityQuestion: QUESTIONS[0], securityAnswer: '' });
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value });

  async function submit(e) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      setUser(await post('/auth/register', f));
      nav('/welcome', { replace: true });
    } catch (err) {
      setError(err);
      setBusy(false);
    }
  }

  return (
    <Card title="Start your film diary">
      <form onSubmit={submit} className="form">
        <label>Username<input value={f.username} onChange={set('username')} pattern="[A-Za-z0-9_]{3,20}" title="3-20 letters, digits or _" required autoFocus /></label>
        <label>Display name<input value={f.displayName} onChange={set('displayName')} maxLength={60} required /></label>
        <label>Email<input type="email" value={f.email} onChange={set('email')} required /></label>
        <label>Password<input type="password" value={f.password} onChange={set('password')} minLength={8} autoComplete="new-password" required />
          <small className="muted">At least 8 characters with a letter and a digit.</small></label>
        <label>Security question (for password recovery)
          <select value={f.securityQuestion} onChange={set('securityQuestion')}>{QUESTIONS.map((q) => <option key={q}>{q}</option>)}</select></label>
        <label>Your answer<input value={f.securityAnswer} onChange={set('securityAnswer')} required /></label>
        <ErrorNote error={error} />
        <button className="btn primary wide" disabled={busy}>{busy ? 'Creating…' : 'Create account'}</button>
      </form>
      <GoogleButton onDone={(me) => { setUser(me); nav(me.tasteDone ? "/dashboard" : "/welcome", { replace: true }); }} onError={setError} />
      <p className="muted center">Already a member? <Link to="/login">Sign in</Link></p>
    </Card>
  );
}

export function Forgot() {
  const toast = useToast();
  const nav = useNavigate();
  const [step, setStep] = useState(1);
  const [username, setUsername] = useState('');
  const [question, setQuestion] = useState('');
  const [answer, setAnswer] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [error, setError] = useState(null);

  async function ask(e) {
    e.preventDefault();
    setError(null);
    try {
      setQuestion((await post('/auth/forgot/question', { username })).question);
      setStep(2);
    } catch (err) { setError(err); }
  }

  async function reset(e) {
    e.preventDefault();
    setError(null);
    try {
      await post('/auth/forgot/reset', { username, answer, newPassword });
      toast('Password updated - sign in with your new password');
      nav('/login');
    } catch (err) { setError(err); }
  }

  return (
    <Card title="Reset your password">
      {step === 1 ? (
        <form onSubmit={ask} className="form">
          <label>Username<input value={username} onChange={(e) => setUsername(e.target.value)} required autoFocus /></label>
          <ErrorNote error={error} />
          <button className="btn primary wide">Continue</button>
        </form>
      ) : (
        <form onSubmit={reset} className="form">
          <p><b>{question}</b></p>
          <label>Your answer<input value={answer} onChange={(e) => setAnswer(e.target.value)} required autoFocus /></label>
          <label>New password<input type="password" value={newPassword} onChange={(e) => setNewPassword(e.target.value)} minLength={8} required /></label>
          <ErrorNote error={error} />
          <button className="btn primary wide">Set new password</button>
        </form>
      )}
      <p className="muted center"><Link to="/login">Back to sign in</Link></p>
    </Card>
  );
}
