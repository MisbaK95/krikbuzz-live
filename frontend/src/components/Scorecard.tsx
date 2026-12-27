import { useEffect, useRef, useState } from 'react';
import { api, readCache, writeCache } from '../api';
import type { Card } from '../types';

/** `version` changes when the card should be refetched. The last copy is kept for offline use. */
export default function Scorecard({ version }: { version: number }) {
  const [card, setCard] = useState<Card | null>(() => readCache<Card>('scorecard'));
  const [stale, setStale] = useState(false);
  const [loading, setLoading] = useState(true);
  const fetching = useRef(false);

  useEffect(() => {
    if (fetching.current) return;
    fetching.current = true;
    api.get('/matches/demo/scorecard')
      .then((r) => { setCard(r.data.scorecard); setStale(false); writeCache('scorecard', r.data.scorecard); })
      .catch(() => setStale(true))
      .finally(() => { fetching.current = false; setLoading(false); });
  }, [version]);

  return (
    <section className="card" aria-labelledby="card-title">
      <div className="card-head"><h2 id="card-title">Scorecard</h2></div>
      {stale && <p className="notice" role="status">{card ? 'You are offline. Showing the last saved scorecard.' : 'The scorecard could not be loaded.'}</p>}
      {!card && loading && <div className="skeleton" role="status" aria-label="Loading the scorecard" />}
      {card && card.innings.length === 0 && <p className="empty">The scorecard starts with the first ball.</p>}
      {card?.result && <p className="result">{card.result}</p>}
      {card && [...card.innings].reverse().map((i) => (
        <article key={i.innings} className="innings">
          <h3><span>{i.team}</span><span>{i.runs}/{i.wickets} <small>({i.overs})</small></span></h3>
          <div className="table-wrap" tabIndex={0} role="region" aria-label={`${i.team} batting`}>
            <table>
              <thead><tr><th scope="col">Batter</th><th scope="col">R</th><th scope="col">B</th><th scope="col">4s</th><th scope="col">6s</th><th scope="col">SR</th></tr></thead>
              <tbody>{i.batting.map((b) => (
                <tr key={b.name}>
                  <th scope="row">{b.name}<span>{b.dismissal}</span></th>
                  <td><b>{b.runs}</b></td><td>{b.balls}</td><td>{b.fours}</td><td>{b.sixes}</td><td>{b.strikeRate.toFixed(1)}</td>
                </tr>
              ))}</tbody>
            </table>
          </div>
          <p className="muted">Extras {i.extras}. Run rate {i.runRate.toFixed(2)}.</p>
          <div className="table-wrap" tabIndex={0} role="region" aria-label={`Bowling against ${i.team}`}>
            <table>
              <thead><tr><th scope="col">Bowler</th><th scope="col">O</th><th scope="col">R</th><th scope="col">W</th><th scope="col">Econ</th></tr></thead>
              <tbody>{i.bowling.map((b) => (
                <tr key={b.name}><th scope="row">{b.name}</th><td>{b.overs}</td><td>{b.runs}</td><td><b>{b.wickets}</b></td><td>{b.economy.toFixed(2)}</td></tr>
              ))}</tbody>
            </table>
          </div>
          {i.fallOfWickets.length > 0 && <p className="muted">Fall of wickets: {i.fallOfWickets.join(', ')}</p>}
        </article>
      ))}
    </section>
  );
}
