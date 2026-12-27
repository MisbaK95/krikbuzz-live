package com.krikbuzz.websocket;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;

/** Fans messages out to this instance's sockets; with REDIS_HOST set, to every instance's sockets. */
@Component
public class Hub {
    private record Client(String matchId, WebSocketSession session, FanChannel channel, Thread sender) {}
    private final Map<String, Client> clients = new ConcurrentHashMap<>();
    private final Map<String, OrderedRelay> relays = new ConcurrentHashMap<>();
    private final ObjectMapper json;
    private final RedisBus redis;
    private volatile BiFunction<String, Long, List<FanChannel.Msg>> backfill;

    public Hub(ObjectMapper json, @Value("${app.redis.host:}") String host, @Value("${app.redis.port:}") String port,
            @Value("${app.redis.password:}") String password) {
        this.json = json;
        this.redis = host.isBlank() ? null
                : new RedisBus(host, port.isBlank() ? 6379 : Integer.parseInt(port), password, this::receive);
    }

    public String encode(Object o) {
        try { return json.writeValueAsString(o); }
        catch (JsonProcessingException e) { throw new IllegalStateException(e); }
    }

    public void backfillWith(BiFunction<String, Long, List<FanChannel.Msg>> loader) { this.backfill = loader; }

    /** Registers first; the caller loads history afterwards and calls finishReplay. */
    public FanChannel add(String matchId, WebSocketSession session, long since) {
        var channel = new FanChannel(since);
        var sender = Thread.ofVirtual().unstarted(() -> {
            try {
                while (session.isOpen()) session.sendMessage(new TextMessage(channel.queue().take()));
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                drop(session);
            }
        });
        clients.put(session.getId(), new Client(matchId, session, channel, sender));
        sender.start();
        return channel;
    }

    public boolean hasFans(String matchId) {
        return redis != null || clients.values().stream().anyMatch(c -> c.matchId().equals(matchId));
    }

    public void publish(String matchId, long seq, Object payload) {
        String body = encode(payload);
        if (redis != null && redis.publish(matchId + "\n" + seq + "\n" + body)) return;
        deliver(matchId, new FanChannel.Msg(seq, body));
    }

    private void receive(String envelope) {
        var parts = envelope.split("\n", 3);
        deliver(parts[0], new FanChannel.Msg(Long.parseLong(parts[1]), parts[2]));
    }

    private void deliver(String matchId, FanChannel.Msg msg) {
        if (msg.seq() == 0) { broadcast(matchId, msg); return; }
        var loader = backfill;
        relays.computeIfAbsent(matchId, k -> new OrderedRelay()).accept(msg,
                loader == null ? null : since -> loader.apply(matchId, since), m -> broadcast(matchId, m));
    }

    private void broadcast(String matchId, FanChannel.Msg msg) {
        clients.values().forEach(c -> {
            if (c.matchId().equals(matchId) && !c.channel().offer(msg)) drop(c.session());
        });
    }

    /** Only one instance should run the simulator. */
    public boolean isLeader() { return redis == null || redis.lead(7000); }

    /** Cluster-wide rate limit; null when there is no Redis to ask. */
    public Boolean sharedLimit(String key, int max, long windowMs) {
        return redis == null ? null : redis.tryAcquire(key, max, windowMs, System.currentTimeMillis());
    }

    public void drop(WebSocketSession session) {
        var c = clients.remove(session.getId());
        if (c == null) return;
        c.sender().interrupt();
        Thread.ofVirtual().start(() -> {
            try { c.session().close(CloseStatus.SESSION_NOT_RELIABLE); } catch (Exception ignored) { /* already gone */ }
        });
    }

    @PreDestroy void shutdown() { if (redis != null) redis.close(); }
}
