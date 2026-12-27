import { FormEvent, useState } from 'react';
import { Mic, Sparkles } from 'lucide-react';
import { api, message } from '../api';

const Recognition = (window as any).SpeechRecognition || (window as any).webkitSpeechRecognition;
const IDEAS = ['What is the score?', 'Who is the top scorer?', 'Who is the top bowler?', 'How many sixes?', 'How many runs in the last over?'];

export default function Ask() {
  const [question, setQuestion] = useState('');
  const [history, setHistory] = useState<{ id: number; q: string; a: string }[]>([]);
  const [busy, setBusy] = useState(false);
  const [listening, setListening] = useState(false);

  async function ask(q: string, spoken = false) {
    if (!q.trim() || busy) return;
    setBusy(true);
    let answer: string;
    try {
      answer = (await api.post('/matches/demo/ask', { question: q })).data.answer;
      setQuestion('');
    } catch (e) {
      answer = message(e);
    }
    setHistory((h) => [{ id: Date.now(), q, a: answer }, ...h].slice(0, 5));
    setBusy(false);
    // a spoken question gets a spoken answer
    if (spoken && 'speechSynthesis' in window) window.speechSynthesis.speak(new SpeechSynthesisUtterance(answer));
  }

  function listen() {
    const r = new Recognition();
    r.lang = 'en-IN';
    r.onresult = (e: any) => { const q = e.results[0][0].transcript; setQuestion(q); ask(q, true); };
    r.onerror = () => setHistory((h) => [{ id: Date.now(), q: 'Voice question', a: 'Voice input did not work. Type your question instead.' }, ...h]);
    r.onend = () => setListening(false);
    setListening(true);
    r.start();
  }

  return (
    <section className="card ask" aria-labelledby="ask-title">
      <div className="card-head">
        <h2 id="ask-title"><Sparkles size={18} aria-hidden="true" /> Ask the match</h2>
        <span className="muted">Answers come from ball data</span>
      </div>
      <form onSubmit={(e: FormEvent) => { e.preventDefault(); ask(question); }} className="row">
        <input className="field" aria-label="Your question" maxLength={200} value={question} onChange={(e) => setQuestion(e.target.value)} placeholder="Who is the top scorer?" />
        {Recognition && <button type="button" className="btn ghost" onClick={listen} disabled={listening} aria-label={listening ? 'Listening' : 'Ask by voice'}><Mic size={18} aria-hidden="true" /></button>}
        <button className="btn" disabled={busy || !question.trim()}>{busy ? 'Asking' : 'Ask'}</button>
      </form>
      <div className="quick">{IDEAS.map((i) => <button key={i} type="button" onClick={() => ask(i)} disabled={busy}>{i}</button>)}</div>
      <ul className="answers" aria-live="polite">
        {history.map((h) => <li key={h.id}><p className="muted">{h.q}</p><p>{h.a}</p></li>)}
      </ul>
      {history.length === 0 && <p className="empty">Pick a question above or type your own.</p>}
    </section>
  );
}
