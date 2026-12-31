package me.ritanium.riveauth.security;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class RateLimiter {
    private final int maxEvents;
    private final long windowMs;
    private final Map<String, Deque<Long>> events = new ConcurrentHashMap<>();

    public RateLimiter(int maxEvents, long windowMs) {
        this.maxEvents = Math.max(1, maxEvents);
        this.windowMs = Math.max(1000L, windowMs);
    }

    public boolean tryAcquire(String key) {
        long now = Instant.now().toEpochMilli();
        Deque<Long> deque = events.computeIfAbsent(key, ignored -> new ArrayDeque<>());
        synchronized (deque) {
            while (!deque.isEmpty() && now - deque.peekFirst() > windowMs) {
                deque.removeFirst();
            }
            if (deque.size() >= maxEvents) {
                return false;
            }
            deque.addLast(now);
            return true;
        }
    }
}
