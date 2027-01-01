package me.ritanium.riveauth.util;

import java.util.Map;

/**
 * Admin replies start with the command sender's placeholders. When a command names
 * another player, {@code username} and {@code displayname} must switch to that player.
 */
public final class SubjectPlaceholders {
    private SubjectPlaceholders() {
    }

    public static void applyRequestedPlayer(Map<String, String> values, String requestedUsername, String displayName) {
        if (values == null || requestedUsername == null || requestedUsername.isBlank()) {
            return;
        }
        values.put("username", requestedUsername);
        values.put("displayname", displayName == null || displayName.isBlank()
                ? DisplayNames.fallback(requestedUsername)
                : displayName);
    }
}
