import type { Ball } from '../types';

export const token = (b: Ball) =>
  b.wicket ? 'W' : b.extraType === 'wide' ? 'Wd' : b.extraType === 'noball' ? 'Nb' : b.extraType ? `${b.extras}b` : String(b.runsBat);

export const tone = (b: Ball) =>
  b.wicket ? 'ball ball-w' : b.runsBat === 6 ? 'ball ball-6' : b.runsBat === 4 ? 'ball ball-4' : b.extraType ? 'ball ball-x' : 'ball';

export const short = (team: string) => team.split(' ').map((w) => w[0]).join('');

export default function Scoreboard({ balls }: { balls: Ball[] }) {
  const last = balls[balls.length - 1];
  const thisOver = balls.filter((b) => b.game === last.game && b.innings === last.innings && b.over === last.over);
  const [whole, part] = last.score.overs.split('.').map(Number);
  const bowled = whole * 6 + part;
  const target = last.score.target;
  const need = target ? Math.max(0, target - last.score.runs) : 0;
  const required = target && bowled < 120 && !last.inningsEnd ? (need * 6) / (120 - bowled) : null;

  return (
    <section className="hero" aria-labelledby="score-title">
      <div className="hero-top">
        <span className={`crest crest-${last.innings}`} aria-hidden="true">{short(last.battingTeam)}</span>
        <div>
          <h2 id="score-title" className="hero-team">{last.battingTeam}</h2>
          <p className="muted">Demo T20, {last.innings === 1 ? '1st' : '2nd'} innings</p>
        </div>
      </div>
      <p className="score">
        <span className="score-main" key={`${last.score.runs}-${last.score.wickets}`}>{last.score.runs}<i>/</i>{last.score.wickets}</span>
        <span className="score-overs">{last.score.overs} <small>/ 20 ov</small></span>
      </p>
      <div className="progress" role="progressbar" aria-label="Overs bowled" aria-valuemin={0} aria-valuemax={20} aria-valuenow={whole}>
        <span style={{ width: `${(bowled / 120) * 100}%` }} />
      </div>
      <dl className="stats">
        <div><dt>Run rate</dt><dd>{last.score.runRate.toFixed(2)}</dd></div>
        {target ? <div><dt>Target</dt><dd>{target}</dd></div> : null}
        {target && !last.inningsEnd ? <div><dt>Need</dt><dd>{need} off {120 - bowled}</dd></div> : null}
        {required !== null ? <div><dt>Required</dt><dd>{required.toFixed(2)}</dd></div> : null}
      </dl>
      {last.result ? <p className="result">{last.result}</p> : (
        <p className="matchup"><span>Last ball: <b>{last.bowler}</b> to <b>{last.batter}</b></span></p>
      )}
      <div className="this-over">
        <span className="muted">Over {last.over}</span>
        <ol aria-label={`Balls in over ${last.over}`}>
          {thisOver.map((b) => <li key={b.seq} className={tone(b)}>{token(b)}</li>)}
        </ol>
        <span className="over-total">{thisOver.reduce((sum, b) => sum + b.runs, 0)} runs</span>
      </div>
    </section>
  );
}
