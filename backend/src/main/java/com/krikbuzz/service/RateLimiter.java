package com.krikbuzz.service;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Sliding window limiter (per instance). */
public final class RateLimiter {
    private final int max;
    private final long windowMs;
    private final Map<String, ArrayDeque<Long>> hits = new ConcurrentHashMap<>();

    public RateLimiter(int max, long windowMs) { this.max = max; this.windowMs = windowMs; }

    public boolean tryAcquire(String key, long now) {
        // forget idle keys so the map cannot grow for ever
        if (hits.size() > 10_000) hits.values().removeIf(d -> {
            synchronized (d) { return d.isEmpty() || now - d.peekLast() >= windowMs; }
        });
        ArrayDeque<Long> q = hits.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (q) {
            while (!q.isEmpty() && now - q.peekFirst() >= windowMs) q.pollFirst();
            if (q.size() >= max) return false;
            q.addLast(now);
            return true;
        }
    }
}
