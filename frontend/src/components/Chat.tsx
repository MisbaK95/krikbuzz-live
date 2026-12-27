import { FormEvent, useEffect, useRef, useState } from 'react';
import { Send } from 'lucide-react';
import { api, loadSession, message } from '../api';
import type { Chat as Msg } from '../types';

const QUICK = ['What a shot!', 'Howzat!', 'Come on!'];

export default function Chat({ messages, visible }: { messages: Msg[]; visible: boolean }) {
  const [text, setText] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const list = useRef<HTMLOListElement>(null);
  const pinned = useRef(true); // follow new messages unless the reader scrolled up
  const myName = loadSession()?.user.name;
  useEffect(() => { if (pinned.current) list.current?.scrollTo(0, list.current.scrollHeight); }, [messages, visible]);

  async function send(value: string) {
    if (!value.trim() || busy) return;
    setBusy(true);
    setError('');
    try {
      await api.post('/matches/demo/chat', { text: value });
      pinned.current = true;
      setText((t) => (t === value ? '' : t));
    } catch (err) {
      setError(message(err));
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="card" aria-labelledby="chat-title">
      <div className="card-head"><h2 id="chat-title">Fan chat</h2><span className="muted">{messages.length} recent</span></div>
      <ol ref={list} className="chat" role="log" aria-label="Messages" tabIndex={0}
        onScroll={(e) => { const el = e.currentTarget; pinned.current = el.scrollHeight - el.scrollTop - el.clientHeight < 40; }}>
        {messages.length === 0 && <li className="empty">No messages yet. Say hello.</li>}
        {messages.map((m) => (
          <li key={m.id} className={m.name === myName ? 'mine' : ''}>
            <p className="chat-meta"><b>{m.name}</b> <time dateTime={m.at}>{new Date(m.at).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}</time></p>
            <p>{m.text}</p>
          </li>
        ))}
      </ol>
      <div className="quick">{QUICK.map((q) => <button key={q} type="button" onClick={() => send(q)} disabled={busy}>{q}</button>)}</div>
      {error && <p role="alert" className="error">{error}</p>}
      <form onSubmit={(e: FormEvent) => { e.preventDefault(); send(text); }} className="row">
        <input className="field" aria-label="Message" value={text} maxLength={300} onChange={(e) => setText(e.target.value)} placeholder="Cheer for your team" />
        <button className="btn" disabled={busy || !text.trim()} aria-label="Send message"><Send size={18} aria-hidden="true" /></button>
      </form>
    </section>
  );
}
