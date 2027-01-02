package me.ritanium.riveauth;

import me.ritanium.riveauth.api.AccountType;
import me.ritanium.riveauth.command.AdminStates;
import me.ritanium.riveauth.config.Messages;
import me.ritanium.riveauth.config.YamlFiles;
import me.ritanium.riveauth.database.model.AccountRecord;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdminStatesTest {
    @Test
    void alreadyInStateChecksCoverLockBlockAndUnregister() throws Exception {
        AccountRecord locked = account("Miner", "hash", true, false);
        AccountRecord unlocked = account("Miner", "hash", false, false);
        AccountRecord unregistered = account("Miner", null, false, true);
        AccountRecord registered = account("Miner", "hash", false, false);

        assertTrue(AdminStates.alreadyLocked(locked));
        assertFalse(AdminStates.alreadyLocked(unlocked));
        assertTrue(AdminStates.alreadyUnlocked(unlocked));
        assertFalse(AdminStates.alreadyUnlocked(locked));
        assertTrue(AdminStates.registered(registered));
        assertFalse(AdminStates.registered(unregistered));
        assertTrue(AdminStates.unregisteredCracked(unregistered));
        assertFalse(AdminStates.unregisteredCracked(registered));
        assertTrue(AdminStates.alreadyMustChange(account("Miner", "hash", false, true)));

        Messages messages = new Messages(YamlFiles.loadResource("/messages.yml"));
        Map<String, String> values = Map.of("displayname", "Miner", "ip", "127.0.0.1");
        String alreadyBlocked = plain(messages, "admin.block-already", values);
        String notBlocked = plain(messages, "admin.unblock-not-blocked", values);
        String notLocked = plain(messages, "admin.unlock-not-locked", values);
        String alreadyLocked = plain(messages, "admin.lock-already", values);
        String ipAlready = plain(messages, "admin.ip-already-blocked", values);
        String ipNot = plain(messages, "admin.ip-not-blocked", values);
        String notRegistered = plain(messages, "admin.unregister-not-registered", values);

        assertTrue(alreadyBlocked.contains("already blocked"));
        assertTrue(notBlocked.contains("not blocked"));
        assertTrue(notLocked.contains("not locked"));
        assertTrue(alreadyLocked.contains("already locked"));
        assertFalse(notBlocked.equals(notLocked));
        assertTrue(ipAlready.contains("already blocked"));
        assertTrue(ipNot.contains("not blocked"));
        assertTrue(notRegistered.contains("not registered"));
        assertFalse(alreadyBlocked.contains("Missing message"));
        assertFalse(notBlocked.contains("Missing message"));
    }

    private static String plain(Messages messages, String key, Map<String, String> values) {
        return PlainTextComponentSerializer.plainText().serialize(messages.component(key, values));
    }

    private static AccountRecord account(String username, String hash, boolean locked, boolean mustChange) {
        Instant now = Instant.parse("2027-01-02T00:00:00Z");
        return new AccountRecord(
                1L,
                username,
                username.toLowerCase(),
                AccountType.CRACKED,
                UUID.randomUUID(),
                null,
                hash,
                now,
                now,
                locked,
                mustChange,
                "127.0.0.1"
        );
    }
}
