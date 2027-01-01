package me.ritanium.riveauth.util;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Bounds how long a command reply may wait for a rank prefix. A cached or
 * quickly returned prefix can be used. A slow lookup falls back to the username
 * without holding the reply for the full plugin-message timeout.
 */
public final class DisplayNameWait {
    public static final Duration SHORT_WAIT = Duration.ofMillis(150);
    public static final Duration LOOKUP_TIMEOUT = Duration.ofSeconds(2);

    private DisplayNameWait() {
    }

    public static boolean readyWithoutLookup(String cached, String username, boolean resolved) {
        return resolved || DisplayNames.hasPrefix(cached, username);
    }

    public static String cachedOrFallback(String cached, String username) {
        return DisplayNames.resolved(cached, username);
    }

    public static CompletableFuture<String> bound(
            CompletableFuture<String> lookup,
            String fallback,
            Duration wait,
            ScheduledExecutorService scheduler
    ) {
        CompletableFuture<String> reply = new CompletableFuture<>();
        String safeFallback = fallback == null ? "" : fallback;
        if (lookup == null) {
            reply.complete(safeFallback);
            return reply;
        }
        lookup.whenComplete((value, error) -> complete(reply, value, error, safeFallback));
        Duration bound = wait == null ? SHORT_WAIT : wait;
        if (scheduler != null) {
            scheduler.schedule(() -> reply.complete(safeFallback), Math.max(0L, bound.toMillis()), TimeUnit.MILLISECONDS);
        } else {
            reply.complete(safeFallback);
        }
        return reply;
    }

    private static void complete(CompletableFuture<String> reply, String value, Throwable error, String fallback) {
        if (error != null || value == null || value.isBlank()) {
            reply.complete(fallback);
            return;
        }
        reply.complete(value);
    }
}
