package me.ritanium.riveauth.security;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

public final class RateLimiter {
    private final int maxEvents;
    private final long windowMs;
    private final Map<String, Deque<Long>> events = new ConcurrentHashMap<>();
    private final AtomicLong lastCleanup = new AtomicLong();

    public RateLimiter(int maxEvents, long windowMs) {
        this.maxEvents = Math.max(1, maxEvents);
        this.windowMs = Math.max(1000L, windowMs);
    }

    public boolean tryAcquire(String key) {
        long now = Instant.now().toEpochMilli();
        cleanup(now);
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

    private void cleanup(long now) {
        long previous = lastCleanup.get();
        if (now - previous < windowMs || !lastCleanup.compareAndSet(previous, now)) {
            return;
        }
        events.entrySet().removeIf(entry -> {
            Deque<Long> deque = entry.getValue();
            synchronized (deque) {
                while (!deque.isEmpty() && now - deque.peekFirst() > windowMs) {
                    deque.removeFirst();
                }
                return deque.isEmpty();
            }
        });
    }
}
