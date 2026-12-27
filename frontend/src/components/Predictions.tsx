import { useEffect, useState } from 'react';
import { Trophy } from 'lucide-react';
import { api, loadSession, message } from '../api';
import type { Ball, Pick, Row } from '../types';

const BUCKETS = ['0-5', '6-10', '11+'];

export default function Predictions({ last, rows }: { last: Ball; rows: Row[] }) {
  const [picks, setPicks] = useState<Pick[]>([]);
  const [note, setNote] = useState('');
  const [busy, setBusy] = useState(false);
  const me = loadSession()?.user.id;

  // The next over that has not started. After an innings (or its 20th over starts), over 1 of the next one.
  const rollOver = last.inningsEnd || (last.over >= 20 && last.innings === 1);
  const innings = rollOver ? (last.innings === 1 ? 2 : 1) : last.innings;
  const over = rollOver ? 1 : last.over + 1;
  const game = last.inningsEnd && last.innings === 2 ? last.game + 1 : last.game;
  const mine = picks.find((p) => p.game === game && p.innings === innings && p.over === over);

  const refresh = () => api.get('/matches/demo/predictions/me').then((r) => setPicks(r.data.predictions)).catch(() => {});
  useEffect(() => { setNote(''); }, [over, innings]);
  useEffect(() => { refresh(); }, [over, innings, rows]);

  async function pick(bucket: string) {
    setBusy(true);
    try {
      await api.post('/matches/demo/predictions', { innings, over, bucket });
      setNote(`Locked in ${bucket} runs for over ${over}.`);
      await refresh();
    } catch (e) {
      setNote(message(e));
    } finally {
      setBusy(false);
    }
  }

  const points = picks.reduce((sum, p) => sum + (p.points ?? 0), 0);
  return (
    <section className="card" aria-labelledby="predict-title">
      <div className="card-head">
        <h2 id="predict-title">{over > 20 ? 'Predictions' : `Predict over ${over}`}</h2>
        <span className="chip">{points} pts recently</span>
      </div>
      {over > 20 ? <p className="empty">Predictions reopen with the next match.</p> : (
        <>
          <p className="muted">How many runs? Locks when the over starts. 10 points if right, 3 if one bucket away.</p>
          <div className="buckets" role="group" aria-label={`Runs in over ${over}`}>
            {BUCKETS.map((b) => (
              <button key={b} disabled={busy || !!mine} aria-pressed={mine?.bucket === b} onClick={() => pick(b)}>
                <strong>{b}</strong><span>runs</span>
              </button>
            ))}
          </div>
        </>
      )}
      <p role="status" className="note">{note}</p>
      {picks.length > 0 && (
        <ul className="picks" aria-label="Your recent picks">
          {picks.slice(0, 6).map((p) => (
            <li key={p.id} className={p.points === 10 ? 'good' : ''}>
              <span>Over {p.over}, inn {p.innings}</span><b>{p.bucket}</b>
              <span>{p.points === null ? (p.game === game ? 'open' : 'void') : `+${p.points}`}</span>
            </li>
          ))}
        </ul>
      )}
      <h3 className="subhead"><Trophy size={18} aria-hidden="true" /> Leaderboard</h3>
      {rows.length === 0 ? <p className="empty">No predictions yet. Make the first one.</p> : (
        <div className="table-wrap">
          <table>
            <thead><tr><th scope="col">Fan</th><th scope="col">Picks</th><th scope="col">Exact</th><th scope="col">Points</th></tr></thead>
            <tbody>{rows.slice(0, 10).map((r) => (
              <tr key={r.userId} className={r.userId === me ? 'me' : ''}>
                <th scope="row"><i className={`rank rank-${r.rank}`}>{r.rank}</i> {r.name}{r.userId === me ? ' (you)' : ''}</th>
                <td>{r.predictions}</td><td>{r.exact}</td><td><b>{r.points}</b></td>
              </tr>
            ))}</tbody>
          </table>
        </div>
      )}
    </section>
  );
}
