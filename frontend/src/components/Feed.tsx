import { useState } from 'react';
import { Sparkles } from 'lucide-react';
import type { Ball, Summary } from '../types';
import { token, tone } from './Scoreboard';

export default function Feed({ balls, summary }: { balls: Ball[]; summary: Summary | null }) {
  const [only, setOnly] = useState<'all' | 'key'>('all');
  const shown = [...balls].reverse().filter((b) => only === 'all' || b.wicket || b.runsBat >= 4).slice(0, 80);
  return (
    <section className="card" aria-labelledby="feed-title">
      <div className="card-head">
        <h2 id="feed-title">Ball by ball</h2>
        <div className="seg" role="group" aria-label="Filter deliveries">
          <button aria-pressed={only === 'all'} onClick={() => setOnly('all')}>All</button>
          <button aria-pressed={only === 'key'} onClick={() => setOnly('key')}>4s, 6s, wickets</button>
        </div>
      </div>
      {summary && (
        <aside className="summary" aria-label="Innings summary">
          <p className="summary-tag"><Sparkles size={14} aria-hidden="true" /> Innings summary</p>
          <h3>{summary.title}</h3>
          {summary.headline && <p>{summary.headline}</p>}
          <ul>{summary.highlights.map((h) => <li key={h}>{h}</li>)}</ul>
        </aside>
      )}
      {shown.length === 0 ? <p className="empty">No boundaries or wickets in the recent overs.</p> : (
        <ol className="feed" tabIndex={0} aria-label="Deliveries, newest first">
          {shown.map((b) => (
            <li key={b.seq} className={b.wicket ? 'is-wicket' : ''}>
              <span className={tone(b)} aria-label={b.wicket ? 'Wicket' : undefined}>{token(b)}</span>
              <div>
                <p className="feed-meta">{b.score.overs} overs, {b.battingTeam} {b.score.runs}/{b.score.wickets}</p>
                <p>{b.commentary}</p>
              </div>
            </li>
          ))}
        </ol>
      )}
    </section>
  );
}
