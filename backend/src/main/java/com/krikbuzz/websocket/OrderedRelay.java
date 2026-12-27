package com.krikbuzz.websocket;

import java.util.*;
import java.util.function.LongFunction;

/**
 * Keeps one match's ball stream gap-free. Redis pub/sub is fire-and-forget and two instances may publish
 * out of order, so a jump in seq is filled from the database before the newer ball is passed on.
 */
public final class OrderedRelay {
    private long last;

    /** @param loader balls with seq greater than the argument, oldest first. */
    public synchronized void accept(FanChannel.Msg msg, LongFunction<List<FanChannel.Msg>> loader,
            java.util.function.Consumer<FanChannel.Msg> out) {
        if (last > 0 && msg.seq() <= last) return;
        if (last > 0 && msg.seq() > last + 1 && loader != null)
            for (var missed : loader.apply(last))
                if (missed.seq() > last && missed.seq() < msg.seq()) { last = missed.seq(); out.accept(missed); }
        last = msg.seq();
        out.accept(msg);
    }
}
