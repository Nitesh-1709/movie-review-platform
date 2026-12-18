import { useEffect, useRef, useState } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import { get, post } from '../api.js';
import { useAuth } from '../auth.jsx';
import { ErrorNote, Logo } from '../components/ui.jsx';
import { useToast } from '../toast.jsx';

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
  const [f, setF] = useState({ username: '', displayName: '', email: '', password: '' });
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
        <ErrorNote error={error} />
        <button className="btn primary wide" disabled={busy}>{busy ? 'Creating…' : 'Create account'}</button>
      </form>
      <GoogleButton onDone={(me) => { setUser(me); nav(me.tasteDone ? "/dashboard" : "/welcome", { replace: true }); }} onError={setError} />
      <p className="muted center">Already a member? <Link to="/login">Sign in</Link></p>
    </Card>
  );
}

/** Step 1 of password recovery: ask for the email address, then go to the code page. */
export function Forgot() {
  const nav = useNavigate();
  const [email, setEmail] = useState('');
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);

  async function ask(e) {
    e.preventDefault();
    setError(null);
    setBusy(true);
    try {
      await post('/auth/forgot/request', { email: email.trim() });
      nav('/forgot/code', { state: { email: email.trim() } });
    } catch (err) { setError(err); setBusy(false); }
  }

  return (
    <Card title="Forgot your password?">
      <form onSubmit={ask} className="form">
        <p className="muted">Enter the email you signed up with. We will email you a 6-digit code.</p>
        <label>Email<input type="email" value={email} onChange={(e) => setEmail(e.target.value)} autoComplete="email" required autoFocus /></label>
        <ErrorNote error={error} />
        <button className="btn primary wide" disabled={busy}>{busy ? 'Sending…' : 'Send code'}</button>
      </form>
      <p className="muted center"><Link to="/login">Back to sign in</Link></p>
    </Card>
  );
}

/** Step 2: the code from the email. A correct code opens the new-password page. */
export function ForgotCode() {
  const nav = useNavigate();
  const loc = useLocation();
  const email = loc.state?.email;
  const [code, setCode] = useState('');
  const [error, setError] = useState(null);
  const [note, setNote] = useState(null);
  const [busy, setBusy] = useState(false);
  if (!email) return <Navigate to="/forgot" replace />;

  async function verify(e) {
    e.preventDefault();
    setError(null);
    setBusy(true);
    try {
      const { token } = await post('/auth/forgot/verify', { email, code: code.trim() });
      nav('/reset-password', { state: { token }, replace: true });
    } catch (err) { setError(err); setBusy(false); }
  }

  async function resend() {
    setError(null);
    setNote(null);
    try {
      await post('/auth/forgot/request', { email });
      setNote('If that email has an account, a new code is on its way. You can ask for one code a minute.');
    } catch (err) { setError(err); }
  }

  return (
    <Card title="Check your email">
      <form onSubmit={verify} className="form">
        <p className="muted">We sent a 6-digit code to <b>{email}</b>. It works for 10 minutes.</p>
        <label>Verification code<input value={code} onChange={(e) => setCode(e.target.value.replace(/\D/g, '').slice(0, 6))} inputMode="numeric" autoComplete="one-time-code" maxLength={6} required autoFocus /></label>
        <ErrorNote error={error} />
        {note && <p className="muted">{note}</p>}
        <button className="btn primary wide" disabled={busy || code.length !== 6}>{busy ? 'Checking…' : 'Verify code'}</button>
      </form>
      <p className="muted center"><button type="button" className="linklike" onClick={resend}>Send a new code</button> · <Link to="/login">Back to sign in</Link></p>
    </Card>
  );
}

/** Step 3: the page for choosing a new password. Only reachable with the token from a verified code. */
export function ResetPassword() {
  const nav = useNavigate();
  const loc = useLocation();
  const toast = useToast();
  const token = loc.state?.token;
  const [pw, setPw] = useState('');
  const [again, setAgain] = useState('');
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);
  if (!token) return <Navigate to="/forgot" replace />;

  async function save(e) {
    e.preventDefault();
    setError(null);
    if (pw !== again) { setError({ message: 'The two passwords do not match.' }); return; }
    setBusy(true);
    try {
      await post('/auth/forgot/reset', { token, newPassword: pw });
      toast('Password updated - sign in with your new password');
      nav('/login', { replace: true });
    } catch (err) { setError(err); setBusy(false); }
  }

  return (
    <Card title="Choose a new password">
      <form onSubmit={save} className="form">
        <label>New password<input type="password" value={pw} onChange={(e) => setPw(e.target.value)} minLength={8} autoComplete="new-password" required autoFocus /></label>
        <label>Repeat new password<input type="password" value={again} onChange={(e) => setAgain(e.target.value)} minLength={8} autoComplete="new-password" required /></label>
        <ErrorNote error={error} />
        <button className="btn primary wide" disabled={busy}>{busy ? 'Saving…' : 'Update password'}</button>
      </form>
    </Card>
  );
}
