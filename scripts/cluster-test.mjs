// Usage: node scripts/cluster-test.mjs http://localhost:8080 http://localhost:8081   (Node 22+)
// Checks that two instances deliver the same balls, in order, and that replay has no gaps.
const [a = 'http://localhost:8080', b = 'http://localhost:8081'] = process.argv.slice(2);
const { matches } = await (await fetch(`${a}/api/matches`)).json();
const since = Math.max(0, matches[0].latestSeq - 20);
const listen = (base) => {
  const seqs = [];
  const ws = new WebSocket(`${base.replace(/^http/, 'ws')}/ws?matchId=demo&since=${since}`);
  ws.onmessage = (e) => { const m = JSON.parse(e.data); if (m.type === 'ball') seqs.push(m.seq); };
  return { seqs, ws };
};
const clients = [listen(a), listen(b)];
setTimeout(() => {
  const [x, y] = clients.map((c) => c.seqs);
  const gapless = [x, y].every((s) => s.length > 20 && s.every((v, i) => v === since + i + 1));
  const same = Math.abs(x.length - y.length) <= 1;
  console.log({ instanceA: x.length, instanceB: y.length, gapless, same });
  clients.forEach((c) => c.ws.close());
  process.exit(gapless && same ? 0 : 1);
}, 15_000);
