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

    /**
     * Vanilla offline UUID computed from the username as the client sent it.
     */
    public static UUID vanilla(String username) {
        String name = username == null ? "" : username;
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Version 3 identity that is not derived from a current username. Used when
     * the vanilla offline UUID for a name is already owned by another account.
     */
    public static UUID unique() {
        return UUID.nameUUIDFromBytes(("RiveAuthOffline:" + UUID.randomUUID()).getBytes(StandardCharsets.UTF_8));
    }

    /**
     * True when the client-declared login UUID is an offline identity.
     * Minecraft 1.20.2+ always sends this UUID. Premium accounts use version 4.
     * A missing UUID cannot be classified and is treated as not offline.
     */
    public static boolean looksOffline(String username, UUID uuid) {
        if (uuid == null) {
            return false;
        }
        if (uuid.version() == 3) {
            return true;
        }
        return uuid.equals(vanilla(username)) || uuid.equals(fromUsername(username));
    }
}
