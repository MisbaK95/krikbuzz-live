// Usage: node scripts/load-test.mjs https://your-app.example [clients] [seconds]   (Node 22+)
const base = process.argv[2] ?? 'http://localhost:8080';
const count = Number(process.argv[3] ?? 50);
const seconds = Number(process.argv[4] ?? 30);
const { matches } = await (await fetch(`${base}/api/matches`)).json();
const since = matches[0].latestSeq;
const url = `${base.replace(/^http/, 'ws')}/ws?matchId=demo&since=${since}`;
const arrivals = new Map(); // seq -> receipt times
const seen = [];
let problems = 0;
const sockets = Array.from({ length: count }, (_, i) => {
  const ws = new WebSocket(url);
  seen[i] = since;
  ws.onmessage = (e) => {
    const m = JSON.parse(e.data);
    if (m.type !== 'ball') return;
    if (m.seq !== seen[i] + 1) problems++;
    seen[i] = m.seq;
    if (!arrivals.has(m.seq)) arrivals.set(m.seq, []);
    arrivals.get(m.seq).push(performance.now());
  };
  return ws;
});
setTimeout(() => {
  // ignore the newest ball, which may still be in flight
  const balls = [...arrivals.keys()].sort((a, b) => a - b).slice(0, -1);
  const short = balls.filter((s) => arrivals.get(s).length !== count).length;
  const spread = Math.max(0, ...balls.map((s) => Math.max(...arrivals.get(s)) - Math.min(...arrivals.get(s))));
  console.log({ clients: count, balls: balls.length, ballsMissingSomeClient: short, orderingProblems: problems, worstSpreadMs: Math.round(spread) });
  sockets.forEach((s) => s.close());
  process.exit(balls.length && !short && !problems && spread < 1000 ? 0 : 1);
}, seconds * 1000);
