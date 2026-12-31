package me.ritanium.riveauth.util;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

public final class OfflineUuids {
    private OfflineUuids() {
    }

    /**
     * Consistent offline identity derived from the normalized username so that
     * case variants of the same cracked name share one UUID.
     */
    public static UUID fromUsername(String username) {
        String normalized = Usernames.normalize(username);
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + normalized).getBytes(StandardCharsets.UTF_8));
    }
}
