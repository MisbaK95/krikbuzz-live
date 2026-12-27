package com.krikbuzz.websocket;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * Per-client ordering. The client is registered BEFORE history is read; live messages are held until
 * replay finishes, and any ball at or below the last queued seq is dropped. So there are no gaps
 * (nothing published after registration is lost) and no duplicates.
 */
public final class FanChannel {
    public record Msg(long seq, String json) {}   // seq 0 = not a ball

    private final BlockingQueue<String> out = new LinkedBlockingQueue<>();
    private final List<Msg> pending = new ArrayList<>();
    private boolean replaying = true;
    private long lastSeq;
    private int limit = 5_000;

    public FanChannel(long since) { this.lastSeq = since; }

    /** @return false if the client is too slow and should be disconnected. */
    public synchronized boolean offer(Msg m) {
        if (replaying) pending.add(m); else emit(m);
        return out.size() <= limit && pending.size() <= 5_000;
    }

    public synchronized void finishReplay(List<Msg> history) {
        limit += history.size();
        history.forEach(this::emit);
        pending.forEach(this::emit);
        pending.clear();
        replaying = false;
    }

    private void emit(Msg m) {
        if (m.seq() > 0) {
            if (m.seq() <= lastSeq) return;
            lastSeq = m.seq();
        }
        out.add(m.json());
    }

    public BlockingQueue<String> queue() { return out; }
}
