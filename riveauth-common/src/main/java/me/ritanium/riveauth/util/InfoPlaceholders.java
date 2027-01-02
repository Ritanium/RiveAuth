package me.ritanium.riveauth.util;

import me.ritanium.riveauth.database.model.AccountRecord;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Values for {@code /ra info}. {@code {hash}} and {@code {password_hash}} are
 * the same stored hash. Premium accounts and accounts without a password show
 * {@code None}. Last login is {@code Online} while the player is connected.
 */
public final class InfoPlaceholders {
    public static final String NONE = "None";
    public static final String ONLINE = "Online";

    private InfoPlaceholders() {
    }

    public static String hash(AccountRecord record) {
        if (record == null || record.premium()) {
            return NONE;
        }
        String stored = record.passwordHash();
        if (stored == null || stored.isBlank()) {
            return NONE;
        }
        return stored;
    }

    public static String lastLogin(boolean online, Instant lastLoginAt) {
        return online ? ONLINE : AdminTimes.format(lastLoginAt);
    }

    public static Map<String, String> of(
            AccountRecord record,
            boolean online,
            boolean sessionActive,
            String uuid
    ) {
        Map<String, String> values = new LinkedHashMap<>();
        String hash = hash(record);
        values.put("username", record.username());
        values.put("account_type", record.type().name());
        values.put("uuid", uuid == null ? "" : uuid);
        values.put("locked", String.valueOf(record.locked()));
        values.put("reason", String.valueOf(record.locked()));
        values.put("hash", hash);
        values.put("password_hash", hash);
        values.put("registered_at", AdminTimes.format(record.registeredAt()));
        values.put("last_login", lastLogin(online, record.lastLoginAt()));
        values.put("session", sessionActive ? "<green>Active" : "<red>Inactive");
        return values;
    }
}
