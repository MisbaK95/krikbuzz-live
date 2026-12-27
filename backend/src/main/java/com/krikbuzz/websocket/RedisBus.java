package com.krikbuzz.websocket;

import java.io.IOException;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/** Pub/sub, a leader lock for the simulator and a shared sliding-window rate limit. */
public final class RedisBus implements AutoCloseable {
    private static final String CHANNEL = "krikbuzz:events";
    private static final String LEADER = """
            if redis.call('get', KEYS[1]) == ARGV[1] then redis.call('pexpire', KEYS[1], ARGV[2]) return 1 end
            if redis.call('set', KEYS[1], ARGV[1], 'NX', 'PX', ARGV[2]) then return 1 end
            return 0""";
    private static final String LIMIT = """
            redis.call('zremrangebyscore', KEYS[1], '-inf', ARGV[1] - ARGV[2])
            if redis.call('zcard', KEYS[1]) >= tonumber(ARGV[3]) then return 0 end
            redis.call('zadd', KEYS[1], ARGV[1], ARGV[4])
            redis.call('pexpire', KEYS[1], ARGV[2])
            return 1""";

    private final String host, password;
    private final int port;
    private final String instance = UUID.randomUUID().toString();
    private RedisClient commands;
    private volatile RedisClient subscription;
    private volatile boolean closed, subscribed;

    public RedisBus(String host, int port, String password, Consumer<String> onMessage) {
        this.host = host; this.port = port; this.password = password;
        Thread.ofVirtual().start(() -> {
            while (!closed) {
                try (var sub = new RedisClient(host, port, password, 0)) {
                    subscription = sub;
                    sub.send("SUBSCRIBE", CHANNEL);
                    while (!closed) {
                        var reply = (List<?>) sub.read();
                        if ("subscribe".equals(reply.get(0))) subscribed = true;
                        else if ("message".equals(reply.get(0))) {
                            try { onMessage.accept((String) reply.get(2)); }
                            catch (RuntimeException e) { System.getLogger("redis").log(System.Logger.Level.WARNING, "Dropped message", e); }
                        }
                    }
                } catch (IOException | RuntimeException e) {
                    subscribed = false;
                    try { Thread.sleep(1000); } catch (InterruptedException i) { return; }
                }
            }
        });
    }

    private synchronized Object run(String... args) throws IOException {
        try {
            if (commands == null) commands = new RedisClient(host, port, password, 1000);
            return commands.command(args);
        } catch (IOException e) {
            if (commands != null) commands.close();
            commands = null;
            throw e;
        }
    }

    /** @return false if this instance must deliver locally itself. */
    public boolean publish(String message) {
        if (!subscribed) return false;
        try { run("PUBLISH", CHANNEL, message); return true; }
        catch (IOException e) { return false; }
    }

    /** True if this instance holds the lease. If Redis is down every instance leads; the DB lock keeps data safe. */
    public boolean lead(long leaseMs) {
        try { return (Long) run("EVAL", LEADER, "1", "krikbuzz:simulator", instance, Long.toString(leaseMs)) == 1; }
        catch (IOException e) { return true; }
    }

    /** null when Redis is unreachable, so the caller can fall back to its own limiter. */
    public Boolean tryAcquire(String key, int max, long windowMs, long now) {
        try {
            return (Long) run("EVAL", LIMIT, "1", "krikbuzz:limit:" + key, Long.toString(now), Long.toString(windowMs),
                    Integer.toString(max), UUID.randomUUID().toString()) == 1;
        } catch (IOException e) { return null; }
    }

    public boolean subscribed() { return subscribed; }

    @Override public synchronized void close() {
        closed = true;
        try {
            if (subscription != null) subscription.close();
            if (commands != null) commands.close();
        } catch (IOException ignored) { /* shutting down */ }
    }
}
