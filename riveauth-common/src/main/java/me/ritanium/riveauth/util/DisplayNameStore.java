package me.ritanium.riveauth.util;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Username-keyed rank prefixes survive disconnect so the first admin check
 * after logoff can still show {@code {displayname}} with the prefix.
 */
public final class DisplayNameStore {
    private final Map<UUID, String> byId = new ConcurrentHashMap<>();
    private final Map<String, UUID> index = new ConcurrentHashMap<>();
    private final Map<String, String> byUsername = new ConcurrentHashMap<>();
    private final Map<String, Boolean> resolved = new ConcurrentHashMap<>();

    public void remember(UUID id, String username, String displayName) {
        if (id == null || displayName == null || displayName.isBlank()) {
            return;
        }
        byId.put(id, displayName);
        if (username != null && !username.isBlank()) {
            String key = key(username);
            index.put(key, id);
            byUsername.put(key, displayName);
            resolved.put(key, Boolean.TRUE);
        }
    }

    public void rememberSubject(String username, String displayName) {
        if (username == null || username.isBlank() || displayName == null || displayName.isBlank()) {
            return;
        }
        String key = key(username);
        byUsername.put(key, displayName);
        resolved.put(key, Boolean.TRUE);
        UUID id = index.get(key);
        if (id != null) {
            byId.put(id, displayName);
        }
    }

    public void markResolved(String username) {
        if (username != null && !username.isBlank()) {
            resolved.put(key(username), Boolean.TRUE);
        }
    }

    public void forgetConnection(UUID id) {
        if (id == null) {
            return;
        }
        byId.remove(id);
        index.values().removeIf(id::equals);
    }

    public String cachedOrNull(String username, UUID onlineId) {
        if (username == null || username.isBlank()) {
            return null;
        }
        String key = key(username);
        String subject = byUsername.get(key);
        if (subject != null && !subject.isBlank()) {
            return subject;
        }
        UUID id = index.get(key);
        if (id == null) {
            id = onlineId;
        }
        if (id != null) {
            String cached = byId.get(id);
            if (cached != null && !cached.isBlank()) {
                return cached;
            }
        }
        return null;
    }

    public boolean ready(String username, UUID onlineId) {
        if (username == null || username.isBlank() || "CONSOLE".equals(username)) {
            return true;
        }
        String key = key(username);
        return DisplayNameWait.readyWithoutLookup(
                cachedOrNull(username, onlineId),
                username,
                resolved.containsKey(key)
        );
    }

    public String forReply(String username, UUID onlineId) {
        if (username == null || username.isBlank() || "CONSOLE".equals(username)) {
            return username == null ? "" : username;
        }
        String cached = cachedOrNull(username, onlineId);
        if (ready(username, onlineId)) {
            return DisplayNameWait.cachedOrFallback(cached, username);
        }
        return DisplayNames.fallback(username);
    }

    public String displayName(String username, UUID onlineId) {
        if (username == null || username.isBlank() || "CONSOLE".equals(username)) {
            return username == null ? "" : username;
        }
        return DisplayNames.resolved(cachedOrNull(username, onlineId), username);
    }

    private static String key(String username) {
        return username.toLowerCase(Locale.ROOT);
    }
}
