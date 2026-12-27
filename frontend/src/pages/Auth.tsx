import { FormEvent, useEffect, useState } from 'react';
import { Eye, EyeOff } from 'lucide-react';
import { Link, useNavigate } from 'react-router-dom';
import { api, message, saveSession } from '../api';
import type { Ball } from '../types';

export default function Auth({ mode }: { mode: 'login' | 'signup' }) {
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [show, setShow] = useState(false);
  useEffect(() => { setShow(false); setError(''); }, [mode]);
  const navigate = useNavigate();
  const signup = mode === 'signup';
  const [live, setLive] = useState<Ball | null>(null);

  // the score is public, so show it before anyone logs in
  useEffect(() => {
    const load = () => api.get('/matches').then((r) => setLive(r.data.matches[0]?.latest ?? null)).catch(() => {});
    load();
    const timer = window.setInterval(load, 5000);
    return () => clearInterval(timer);
  }, []);

  async function submit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setBusy(true);
    setError('');
    try {
      const { data } = await api.post(`/auth/${mode}`, Object.fromEntries(new FormData(e.currentTarget)));
      saveSession(data);
      navigate('/');
    } catch (err) {
      setError(message(err));
    } finally {
      setBusy(false);
    }
  }

  return (
    <main className="auth">
      <section className="auth-hero" aria-label="Krikbuzz Live">
        <h1 className="brand big"><span aria-hidden="true" className="brand-dot" />Krikbuzz<em>Live</em></h1>
        <p className="tagline">Every ball, the moment it happens.</p>
        <ul>
          <li>Live score and ball-by-ball commentary</li>
          <li>Predict each over and climb the leaderboard</li>
          <li>Fan chat and answers from real match data</li>
        </ul>
        {live && (
          <div className="ticker">
            <span className="status status-live">Live now</span>
            <b>{live.battingTeam}</b>
            <span className="ticker-score">{live.score.runs}/{live.score.wickets}</span>
            <span className="muted">{live.score.overs} ov</span>
          </div>
        )}
      </section>
      <section className="auth-form" aria-labelledby="auth-title">
        <h2 id="auth-title">{signup ? 'Create your account' : 'Welcome back'}</h2>
        <p className="muted">{signup ? 'Join to predict overs and chat with fans.' : 'Log in to follow the match.'}</p>
        <form onSubmit={submit} className="card stack">
          {signup && <label>Name<input className="field" name="name" required maxLength={60} autoComplete="name" /></label>}
          <label>Email<input className="field" name="email" type="email" required autoComplete="email" /></label>
          <div className="pw">
            <label htmlFor="password">Password</label>
            <input id="password" className="field" name="password" type={show ? 'text' : 'password'} required minLength={signup ? 8 : 1} maxLength={72} autoComplete={signup ? 'new-password' : 'current-password'} />
            <button type="button" className="eye" onClick={() => setShow(!show)} aria-label={show ? 'Hide password' : 'Show password'} aria-pressed={show}>
              {show ? <EyeOff size={18} aria-hidden="true" /> : <Eye size={18} aria-hidden="true" />}
            </button>
          </div>
          {signup && <p className="muted">At least 8 characters.</p>}
          {error && <p role="alert" className="error">{error}</p>}
          <button className="btn wide" disabled={busy}>{busy ? 'Please wait' : signup ? 'Sign up' : 'Log in'}</button>
        </form>
        <Link className="link" to={signup ? '/login' : '/signup'}>
          {signup ? 'I already have an account' : 'Create an account'}
        </Link>
      </section>
    </main>
  );
}
