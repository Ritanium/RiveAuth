package me.ritanium.riveauth.network;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Tracks in-flight display-name requests by request id. A later lookup for the
 * same username does not replace an earlier future. Late or foreign replies
 * are ignored.
 */
public final class DisplayLookups {
    private final Map<UUID, Pending> pending = new ConcurrentHashMap<>();

    public Pending begin(String username, UUID targetId, UUID connectionId, int expectedReplies) {
        Pending lookup = new Pending(
                UUID.randomUUID(),
                username,
                targetId,
                connectionId,
                Math.max(1, expectedReplies)
        );
        pending.put(lookup.requestId, lookup);
        return lookup;
    }

    public Optional<Pending> find(UUID requestId) {
        return Optional.ofNullable(requestId == null ? null : pending.get(requestId));
    }

    public boolean complete(UUID requestId, UUID connectionId, String username, String displayName, byte status) {
        Pending lookup = pending.get(requestId);
        if (lookup == null || lookup.future.isDone()) {
            return false;
        }
        if (connectionId == null || !lookup.accepts(connectionId)) {
            return false;
        }
        if (username != null && lookup.username != null
                && !lookup.username.equalsIgnoreCase(username)) {
            return false;
        }
        if (status == DisplayNameStatus.RESOLVED) {
            return finish(lookup, displayName);
        }
        if (lookup.remaining.decrementAndGet() <= 0) {
            return finish(lookup, lookup.fallback);
        }
        return false;
    }

    public boolean timeout(UUID requestId, String fallback) {
        Pending lookup = pending.get(requestId);
        if (lookup == null) {
            return false;
        }
        return finish(lookup, fallback);
    }

    public void forget(UUID requestId) {
        if (requestId != null) {
            pending.remove(requestId);
        }
    }

    private boolean finish(Pending lookup, String displayName) {
        if (!pending.remove(lookup.requestId, lookup)) {
            return false;
        }
        lookup.future.complete(displayName == null ? lookup.fallback : displayName);
        return true;
    }

    public static final class Pending {
        private final UUID requestId;
        private final String username;
        private final UUID targetId;
        private final UUID connectionId;
        private final String fallback;
        private final CompletableFuture<String> future = new CompletableFuture<>();
        private final AtomicInteger remaining;
        private final Map<UUID, Boolean> connections = new ConcurrentHashMap<>();

        private Pending(UUID requestId, String username, UUID targetId, UUID connectionId, int expected) {
            this.requestId = requestId;
            this.username = username;
            this.targetId = targetId;
            this.connectionId = connectionId;
            this.fallback = username == null ? "" : username;
            this.remaining = new AtomicInteger(expected);
            if (connectionId != null) {
                connections.put(connectionId, Boolean.TRUE);
            }
        }

        public UUID requestId() {
            return requestId;
        }

        public String username() {
            return username;
        }

        public UUID targetId() {
            return targetId;
        }

        public UUID connectionId() {
            return connectionId;
        }

        public CompletableFuture<String> future() {
            return future;
        }

        public void expect(UUID connection) {
            if (connection != null) {
                connections.put(connection, Boolean.TRUE);
            }
        }

        public boolean accepts(UUID connection) {
            return connection != null && connections.containsKey(connection);
        }
    }
}
