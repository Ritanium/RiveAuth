package me.ritanium.riveauth;

import me.ritanium.riveauth.api.event.AuthEventBus;
import me.ritanium.riveauth.auth.AuthOutcome;
import me.ritanium.riveauth.auth.AuthService;
import me.ritanium.riveauth.command.AdminUsage;
import me.ritanium.riveauth.config.ConfigService;
import me.ritanium.riveauth.config.Messages;
import me.ritanium.riveauth.config.YamlFiles;
import me.ritanium.riveauth.database.AccountRecord;
import me.ritanium.riveauth.database.AccountRepository;
import me.ritanium.riveauth.database.Database;
import me.ritanium.riveauth.log.JulLogger;
import me.ritanium.riveauth.security.PasswordHasher;
import me.ritanium.riveauth.security.PasswordPolicy;
import me.ritanium.riveauth.util.AdminTimes;
import me.ritanium.riveauth.util.Placeholders;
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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AccountAdminTest {
    @TempDir
    Path dataDir;

    private Database database;
    private AccountRepository repository;
    private AuthService auth;

    @BeforeEach
    void setUp() throws Exception {
        JulLogger logger = new JulLogger(Logger.getLogger("test"), false);
        ConfigService configs = new ConfigService(dataDir, logger);
        configs.load();
        database = new Database(configs.config(), dataDir, logger);
        repository = new AccountRepository(database);
        PasswordHasher hasher = new PasswordHasher(8192, 2, 1);
        auth = new AuthService(configs.config(), repository, hasher, new PasswordPolicy(configs.config()), new AuthEventBus(), logger);
    }

    @AfterEach
    void tearDown() {
        if (database != null) {
            database.close();
        }
    }

    @Test
    void unregisterKeepsUuidAndRequiresRegisterAgain() {
        auth.register("Miner", "192.168.0.10", "CorrectHorse1", "CorrectHorse1");
        AccountRecord before = repository.findByUsername("Miner").orElseThrow();
        UUID uuid = before.offlineUuid();
        repository.resetCrackedPassword(before.id());
        AccountRecord after = repository.findByUsername("Miner").orElseThrow();
        assertEquals(uuid, after.offlineUuid());
        assertEquals(before.id(), after.id());
        assertEquals(AuthOutcome.Status.NEED_REGISTER, auth.completeOfflineLogin("Miner", "192.168.0.10").status());
        assertTrue(auth.register("Miner", "192.168.0.10", "AnotherPass1", "AnotherPass1").success());
        assertEquals(uuid, repository.findByUsername("Miner").orElseThrow().offlineUuid());
    }

    @Test
    void deleteAccountChangesStoredUuid() {
        auth.register("Builder", "192.168.0.11", "CorrectHorse1", "CorrectHorse1");
        AccountRecord before = repository.findByUsername("Builder").orElseThrow();
        repository.resetCrackedPassword(before.id());
        UUID next = repository.reassignOfflineUuid(before.id());
        AccountRecord after = repository.findByUsername("Builder").orElseThrow();
        assertNotEquals(before.offlineUuid(), next);
        assertEquals(next, after.offlineUuid());
        assertEquals(before.id(), after.id());
        assertEquals(next, repository.resolveOfflineIdentity("Builder"));
    }

    @Test
    void forceChangeRequiresLoginEvenWhenASessionRemains() {
        auth.register("Farmer", "10.0.0.5", "CorrectHorse1", "CorrectHorse1");
        AccountRecord account = repository.findByUsername("Farmer").orElseThrow();
        repository.setMustChangePassword(account.id(), true);
        assertTrue(repository.findSession(account.id()).isPresent());
        AuthOutcome outcome = auth.completeOfflineLogin("Farmer", "10.0.0.5");
        assertEquals(AuthOutcome.Status.NEED_LOGIN, outcome.status());
        assertTrue(repository.findSession(account.id()).isPresent());
        AuthService.CommandResult login = auth.login("Farmer", "10.0.0.5", "CorrectHorse1");
        assertTrue(login.success());
        assertEquals("login.must-change", login.messageKey());
        assertTrue(login.account().mustChangePassword());
    }

    @Test
    void infoSessionPlaceholderKeepsMiniMessageColors() throws Exception {
        Messages messages = new Messages(YamlFiles.loadResource("/messages.yml"));
        String active = PlainTextComponentSerializer.plainText().serialize(messages.kick("admin.info", Map.of(
                "displayname", "Miner",
                "uuid", "uuid",
                "account_type", "CRACKED",
                "reason", "false",
                "password_hash", "hash",
                "registered_at", AdminTimes.format(Instant.parse("2027-01-02T00:05:13Z")),
                "last_login", "Online",
                "session", "<green>Active"
        )));
        assertTrue(active.contains("Password Hash: hash"));
        assertTrue(active.contains("Registered at: 2027-01-02 12:05:13 am"));
        assertTrue(active.contains("Last Login: Online"));
        assertTrue(active.contains("Session: Active"));
        assertFalse(active.contains("<green>"));
        assertEquals("<green>Active", Placeholders.apply("{session}", Map.of("session", "<green>Active")));
    }

    @Test
    void usageUsesTheTypedAliasAndSlashChoices() {
        assertEquals("/riveauth info <player>", AdminUsage.of("riveauth", "info <player>"));
        assertEquals("/ra session info/remove/clearall/list/cleanup",
                AdminUsage.of("ra", "session info/remove/clearall/list/cleanup"));
        assertEquals("/rauth accounts [page]", AdminUsage.of("rauth", "accounts [page]"));
    }
}
