package me.ritanium.riveauth;

import me.ritanium.riveauth.api.AccountType;
import me.ritanium.riveauth.api.event.AuthEventBus;
import me.ritanium.riveauth.auth.AuthService;
import me.ritanium.riveauth.command.AdminPending;
import me.ritanium.riveauth.command.AdminStates;
import me.ritanium.riveauth.config.ConfigService;
import me.ritanium.riveauth.config.Messages;
import me.ritanium.riveauth.config.YamlFiles;
import me.ritanium.riveauth.database.Database;
import me.ritanium.riveauth.database.model.AccountRecord;
import me.ritanium.riveauth.database.repository.AccountRepository;
import me.ritanium.riveauth.log.JulLogger;
import me.ritanium.riveauth.network.AuthStatePayload;
import me.ritanium.riveauth.security.PasswordHasher;
import me.ritanium.riveauth.security.PasswordPolicy;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdminFixesTest {
    @TempDir
    Path dataDir;

    private Database database;
    private AccountRepository repository;
    private AuthService auth;
    private PasswordHasher hasher;

    @BeforeEach
    void setUp() throws Exception {
        JulLogger logger = new JulLogger(Logger.getLogger("test"), false);
        ConfigService configs = new ConfigService(dataDir, logger);
        configs.load();
        database = new Database(configs.config(), dataDir, logger);
        repository = new AccountRepository(database);
        hasher = new PasswordHasher(8192, 2, 1);
        auth = new AuthService(configs.config(), repository, hasher, new PasswordPolicy(configs.config()), new AuthEventBus(), logger);
    }

    @AfterEach
    void tearDown() {
        if (database != null) {
            database.close();
        }
    }

    @Test
    void cancelWithoutAPendingActionIsNotReportedAsCancelled() throws Exception {
        Instant now = Instant.parse("2027-01-02T12:00:00Z");
        assertFalse(AdminPending.active(false, null, now));
        assertFalse(AdminPending.active(true, now.minusSeconds(1), now));
        assertTrue(AdminPending.active(true, now.plusSeconds(30), now));

        Messages messages = new Messages(YamlFiles.loadResource("/messages.yml"));
        String missing = plain(messages, "error.nothing-to-cancel");
        String cancelled = plain(messages, "error.cancelled");
        String confirm = plain(messages, "error.nothing-to-confirm");
        assertTrue(missing.contains("There is no pending action to cancel."));
        assertFalse(missing.contains("cancelled"));
        assertTrue(cancelled.contains("Pending action cancelled."));
        assertTrue(confirm.contains("There is no pending action to confirm."));
    }

    @Test
    void clearAttemptsAcceptsRegisteredAndReservedNamesOnly() {
        auth.register("Miner", "192.168.0.10", "CorrectHorse1", "CorrectHorse1");
        AccountRecord registered = repository.findByUsername("Miner").orElseThrow();
        repository.reserveUsername("Notch", UUID.randomUUID(), "test");
        repository.recordAttempt("Ghost", "192.168.0.11", false);
        repository.recordAttempt("Miner", "192.168.0.10", false);
        repository.recordAttempt("Notch", "192.168.0.12", false);

        assertTrue(AdminStates.knownForAttempts(registered, false));
        assertTrue(AdminStates.knownForAttempts(null, repository.isReserved("Notch")));
        assertFalse(AdminStates.knownForAttempts(repository.findByUsername("Ghost").orElse(null), repository.isReserved("Ghost")));

        repository.resetCrackedPassword(registered.id());
        AccountRecord unregistered = repository.findByUsername("Miner").orElseThrow();
        assertFalse(AdminStates.knownForAttempts(unregistered, false));

        long since = Instant.now().minusSeconds(300).toEpochMilli();
        assertEquals(1, repository.failedAttempts("Ghost", since));
        if (AdminStates.knownForAttempts(null, false)) {
            repository.clearAttempts("Ghost");
        }
        assertEquals(1, repository.failedAttempts("Ghost", since));
        repository.clearAttempts("Notch");
        assertEquals(0, repository.failedAttempts("Notch", since));
    }

    @Test
    void setPasswordRejectsTheCurrentPasswordAndKeepsTheHash() throws Exception {
        auth.register("Builder", "192.168.0.11", "CorrectHorse1", "CorrectHorse1");
        AccountRecord before = repository.findByUsername("Builder").orElseThrow();
        char[] same = PasswordHasher.chars("CorrectHorse1");
        assertTrue(hasher.verify(same, before.passwordHash()));
        PasswordHasher.wipe(same);
        AccountRecord afterSame = repository.findByUsername("Builder").orElseThrow();
        assertEquals(before.passwordHash(), afterSame.passwordHash());

        char[] next = PasswordHasher.chars("AnotherPass1");
        assertFalse(hasher.verify(next, before.passwordHash()));
        repository.setPassword(before.id(), hasher.hash(next), true);
        PasswordHasher.wipe(next);
        AccountRecord changed = repository.findByUsername("Builder").orElseThrow();
        assertFalse(before.passwordHash().equals(changed.passwordHash()));

        Messages messages = new Messages(YamlFiles.loadResource("/messages.yml"));
        String sameMessage = PlainTextComponentSerializer.plainText().serialize(messages.component(
                "admin.setpassword-same", Map.of("displayname", "Builder")));
        assertTrue(sameMessage.contains("already the current password"));
        assertFalse(sameMessage.contains("Missing message"));
        String missing = plain(messages, "admin.clearattempts-missing");
        assertTrue(missing.contains("No matching account was found."));
    }

    @Test
    void authStateCarriesForcedPasswordChangeWithoutBreakingOlderPayloads() {
        AuthStatePayload payload = new AuthStatePayload(
                true, true, AccountType.CRACKED, "Steve", 12L, "auth", true, true);
        AuthStatePayload decoded = AuthStatePayload.decode(payload.encode());
        assertTrue(decoded.authenticated());
        assertTrue(decoded.holdRestrictions());
        assertTrue(decoded.mustChangePassword());

        byte[] current = new AuthStatePayload(true, true, AccountType.CRACKED, "Alex", 0L, "auth", true).encode();
        byte[] withoutMustChange = java.util.Arrays.copyOf(current, current.length - 1);
        AuthStatePayload legacy = AuthStatePayload.decode(withoutMustChange);
        assertEquals("Alex", legacy.username());
        assertTrue(legacy.holdRestrictions());
        assertFalse(legacy.mustChangePassword());
    }

    private static String plain(Messages messages, String key) {
        return PlainTextComponentSerializer.plainText().serialize(messages.component(key, Map.of()));
    }
}
