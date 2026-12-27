import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Activity, Bell, BellOff, LogOut, MessageCircle, Sparkles, Target, Table } from 'lucide-react';
import { api, clearSession, loadSession, message } from '../api';
import { useLiveMatch } from '../hooks/useLiveMatch';
import { alertsOn, canNotify, setAlerts } from '../notify';
import Scoreboard from '../components/Scoreboard';
import Feed from '../components/Feed';
import Scorecard from '../components/Scorecard';
import Predictions from '../components/Predictions';
import Chat from '../components/Chat';
import Ask from '../components/Ask';

const TABS = [
  { id: 'live', label: 'Live', icon: Activity },
  { id: 'card', label: 'Scorecard', icon: Table },
  { id: 'predict', label: 'Predict', icon: Target },
  { id: 'chat', label: 'Chat', icon: MessageCircle },
  { id: 'ask', label: 'Ask', icon: Sparkles },
] as const;
type Tab = (typeof TABS)[number]['id'];

const STATUS = { live: 'Live', reconnecting: 'Reconnecting', offline: 'Offline' };

export default function Match() {
  const { balls, chat, rows, summary, event, status, loading, error } = useLiveMatch('demo');
  const [tab, setTab] = useState<Tab>('live');
  const [main, setMain] = useState<'live' | 'card'>('live'); // left column on wide screens
  const [alerts, setAlertState] = useState(alertsOn);
  const [toast, setToast] = useState('');
  const navigate = useNavigate();
  const last = balls[balls.length - 1];
  const user = loadSession()?.user;
  const [adminNote, setAdminNote] = useState('');
  const bowl = () => api.post('/matches/demo/simulate')
    .then((r) => setAdminNote(`Ball ${r.data.ball.seq} bowled.`))
    .catch((e) => setAdminNote(message(e)));

  useEffect(() => {
    if (!event) return;
    setToast(event.wicket ? `Wicket! ${event.batter} is out` : `${event.runsBat === 6 ? 'Six' : 'Four'}! ${event.batter}`);
    const timer = window.setTimeout(() => setToast(''), 2600);
    return () => clearTimeout(timer);
  }, [event]);

  const select = (t: Tab) => { setTab(t); if (t === 'live' || t === 'card') setMain(t); };
  const panel = (t: Tab) => `panel ${tab === t ? 'on-mobile' : ''} ${(t === 'live' || t === 'card') && main !== t ? 'off-desktop' : ''}`;
  // refetch the card every ball while it is on screen, otherwise only at the end of each over
  const version = !last ? 0 : tab === 'card' || main === 'card' ? last.seq : last.game * 1000 + last.innings * 100 + last.over;

  return (
    <div className="shell">
      <a href="#content" className="skip">Skip to match</a>
      <header className="top">
        <h1 className="brand"><span aria-hidden="true" className="brand-dot" />Krikbuzz<em>Live</em></h1>
        <span role="status" className={`status status-${status}`}>{STATUS[status]}</span>
        {canNotify() && (
          <button className="icon-btn" aria-pressed={alerts} aria-label="Wicket alerts" title={alerts ? 'Wicket alerts on' : 'Wicket alerts off'}
            onClick={async () => setAlertState(await setAlerts(!alerts))}>
            {alerts ? <Bell size={18} aria-hidden="true" /> : <BellOff size={18} aria-hidden="true" />}
          </button>
        )}
        <span className="who">{user?.name}</span>
        <button className="icon-btn" onClick={() => { clearSession(); navigate('/login'); }} aria-label={`Log out ${user?.name ?? ''}`} title="Log out">
          <LogOut size={18} aria-hidden="true" />
        </button>
      </header>
      {error && <p role="alert" className="notice error">{error}</p>}
      {status !== 'live' && last && <p className="notice">Connection lost. Missed balls will arrive when you are back.</p>}
      <div className={`toast ${toast ? 'show' : ''} ${toast.startsWith('Wicket') ? 'toast-w' : ''}`} role="status">{toast}</div>

      {user?.role === 'admin' && (
        <section className="admin" aria-label="Admin controls">
          <b>Admin</b>
          <button className="btn" onClick={bowl}>Bowl next ball</button>
          <span role="status" className="muted">{adminNote}</span>
        </section>
      )}

      <main id="content">
        {!last ? (
          <div className="card" role="status">
            <div className="skeleton tall" />
            <p className="empty">{loading ? 'Loading the match' : 'Waiting for the first ball.'}</p>
          </div>
        ) : (
          <>
            <Scoreboard balls={balls} />
            <div className="columns">
              <div className="col">
                <div className="seg main-switch" role="group" aria-label="Main view">
                  <button aria-pressed={main === 'live'} onClick={() => select('live')}>Commentary</button>
                  <button aria-pressed={main === 'card'} onClick={() => select('card')}>Scorecard</button>
                </div>
                <div className={panel('live')}><Feed balls={balls} summary={summary} /></div>
                <div className={panel('card')}><Scorecard version={version} /></div>
                <div className={panel('ask')}><Ask /></div>
              </div>
              <div className="col">
                <div className={panel('predict')}><Predictions last={last} rows={rows} /></div>
                <div className={panel('chat')}><Chat messages={chat} visible={tab === 'chat'} /></div>
              </div>
            </div>
          </>
        )}
      </main>

      <nav className="tabbar" aria-label="Match sections">
        {TABS.map(({ id, label, icon: Icon }) => (
          <button key={id} onClick={() => select(id)} aria-current={tab === id ? 'page' : undefined}>
            <Icon size={20} aria-hidden="true" /><span>{label}</span>
          </button>
        ))}
      </nav>
    </div>
  );
}
