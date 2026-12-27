import { useEffect, useState } from 'react';
import { api, readCache, writeCache } from '../api';
import { notifyWicket } from '../notify';
import type { Ball, Chat, Row, Status, Summary } from '../types';

const addChats = (old: Chat[], more: Chat[]) =>
  [...new Map([...old, ...more].map((c) => [c.id, c])).values()].sort((a, b) => a.id - b.id).slice(-100);

export function useLiveMatch(id: string) {
  const [balls, setBalls] = useState<Ball[]>([]); // oldest first
  const [chat, setChat] = useState<Chat[]>([]);
  const [rows, setRows] = useState<Row[]>([]);
  const [event, setEvent] = useState<Ball | null>(null); // latest live four, six or wicket
  const [cached] = useState<Ball[]>(() => readCache<Ball[]>(`balls.${id}`) ?? []);
  const [summary, setSummary] = useState<Summary | null>(null);
  const [status, setStatus] = useState<Status>('reconnecting');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  useEffect(() => {
    let socket: WebSocket | undefined;
    let timer = 0;
    let stopped = false;
    let lastSeq: number | null = null;
    let liveAfter = Infinity; // balls above this happened while we were watching, not replayed history
    let recent: Ball[] = [];
    let delay = 500;
    let heard = Date.now();

    const sideData = () => {
      api.get(`/matches/${id}/chat`).then((r) => setChat((c) => addChats(c, r.data.messages))).catch(() => {});
      api.get(`/matches/${id}/summary`).then((r) => setSummary(r.data.summary)).catch(() => {});
      api.get(`/matches/${id}/leaderboard`).then((r) => setRows(r.data.leaderboard)).catch(() => {});
    };

    const retry = () => {
      if (stopped) return;
      setStatus(navigator.onLine ? 'reconnecting' : 'offline');
      clearTimeout(timer);
      timer = window.setTimeout(connect, delay * (0.5 + Math.random()));
      delay = Math.min(delay * 2, 5000);
    };

    async function connect() {
      if (socket && socket.readyState <= WebSocket.OPEN) return;
      try {
        if (lastSeq === null) {
          const { data } = await api.get('/matches');
          liveAfter = data.matches.find((m: { id: string }) => m.id === id)?.latestSeq ?? 0;
          lastSeq = Math.max(0, liveAfter - 60);
          setError('');
          setLoading(false);
        }
      } catch {
        setError('The match could not be loaded. Retrying.');
        setLoading(false);
        return retry();
      }
      if (stopped) return;
      const protocol = location.protocol === 'https:' ? 'wss' : 'ws';
      socket = new WebSocket(`${protocol}://${location.host}/ws?matchId=${id}&since=${lastSeq}`);
      socket.onopen = () => { delay = 500; heard = Date.now(); setStatus('live'); sideData(); };
      socket.onclose = retry;
      socket.onmessage = (event) => {
        heard = Date.now();
        const m = JSON.parse(event.data);
        if (m.type === 'ball') {
          if (m.seq <= lastSeq!) return;
          lastSeq = m.seq;
          recent = [...recent, m].slice(-60);
          setBalls((b) => [...b, m].slice(-200));
          writeCache(`balls.${id}`, recent);
          if (m.seq > liveAfter && (m.wicket || m.runsBat >= 4)) {
            setEvent(m);
            if (m.wicket) notifyWicket(`${m.batter} b ${m.bowler}. ${m.battingTeam} ${m.score.runs}/${m.score.wickets}`);
          }
        } else if (m.type === 'commentary') {
          setBalls((b) => b.map((x) => (x.seq === m.seq ? { ...x, commentary: m.text } : x)));
        } else if (m.type === 'chat') setChat((c) => addChats(c, [m]));
        else if (m.type === 'leaderboard') setRows(m.leaderboard);
        else if (m.type === 'summary') setSummary(m);
      };
    }

    // Balls arrive every few seconds, so prolonged silence means a dead connection.
    const watchdog = window.setInterval(() => {
      if (socket?.readyState === WebSocket.OPEN && Date.now() - heard > 12_000) socket.close();
    }, 3000);
    const offline = () => { setStatus('offline'); socket?.close(); };
    const online = () => { delay = 500; if (socket?.readyState !== WebSocket.OPEN) retry(); };
    window.addEventListener('offline', offline);
    window.addEventListener('online', online);
    connect();

    return () => {
      stopped = true;
      clearTimeout(timer);
      clearInterval(watchdog);
      window.removeEventListener('offline', offline);
      window.removeEventListener('online', online);
      if (socket) { socket.onclose = null; socket.close(); }
    };
  }, [id]);

  // until the server answers (or while offline) show the last balls this device saw
  return { balls: balls.length ? balls : cached, chat, rows, summary, event, status, loading, error };
}
