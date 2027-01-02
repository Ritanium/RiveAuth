package me.ritanium.riveauth;

import me.ritanium.riveauth.api.event.AuthEventBus;
import me.ritanium.riveauth.auth.model.AuthOutcome;
import me.ritanium.riveauth.auth.AuthService;
import me.ritanium.riveauth.command.AdminUsage;
import me.ritanium.riveauth.config.ConfigService;
import me.ritanium.riveauth.config.Messages;
import me.ritanium.riveauth.config.YamlFiles;
import me.ritanium.riveauth.database.model.AccountRecord;
import me.ritanium.riveauth.database.repository.AccountRepository;
import me.ritanium.riveauth.database.Database;
import me.ritanium.riveauth.log.JulLogger;
import me.ritanium.riveauth.security.PasswordHasher;
import me.ritanium.riveauth.security.PasswordPolicy;
import me.ritanium.riveauth.api.AccountType;
import me.ritanium.riveauth.command.AdminConfirmations;
import me.ritanium.riveauth.util.AdminTimes;
import me.ritanium.riveauth.util.InfoPlaceholders;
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
    void unregisterThenAdminRegisterSucceedsAndJoinStillAsksToRegister() {
        auth.register("AltAccount", "192.168.0.40", "CorrectHorse1", "CorrectHorse1");
        AccountRecord before = repository.findByUsername("AltAccount").orElseThrow();
        repository.resetCrackedPassword(before.id());
        AccountRecord unregistered = repository.findByUsername("AltAccount").orElseThrow();
        assertFalse(unregistered.registered());
        assertEquals(AuthOutcome.Status.NEED_REGISTER, auth.completeOfflineLogin("AltAccount", "192.168.0.40").status());
        assertTrue(auth.createPendingCracked("AltAccount", "admin").success());
        AccountRecord pending = repository.findByUsername("AltAccount").orElseThrow();
        assertEquals(before.id(), pending.id());
        assertEquals(before.offlineUuid(), pending.offlineUuid());
        assertFalse(pending.registered());
        assertEquals(AuthOutcome.Status.NEED_REGISTER, auth.completeOfflineLogin("AltAccount", "192.168.0.40").status());
        auth.register("AltAccount", "192.168.0.40", "AnotherPass1", "AnotherPass1");
        assertTrue(repository.findByUsername("AltAccount").orElseThrow().registered());
        assertEquals("register.already", auth.createPendingCracked("AltAccount", "admin").messageKey());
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
                "hash", "hash",
                "password_hash", "hash",
                "registered_at", AdminTimes.format(Instant.parse("2027-01-02T00:05:13Z")),
                "last_login", "Online",
                "session", "<green>Active"
        )));
        assertTrue(active.contains("Password Hash: hash"));
        assertTrue(active.contains("Registered at: 2027-01-02 12:05:13 AM"));
        assertTrue(active.contains("Last Login: Online"));
        assertTrue(active.contains("Session: Active"));
        assertFalse(active.contains("<green>"));
        assertFalse(active.contains("{hash}"));
        assertEquals("<green>Active", Placeholders.apply("{session}", Map.of("session", "<green>Active")));
        assertEquals("hash", Placeholders.apply("{hash}", Map.of("hash", "hash")));
    }

    @Test
    void infoHashPlaceholderUsesStoredHashAndNoneWhenMissing() throws Exception {
        auth.register("Miner", "192.168.0.10", "CorrectHorse1", "CorrectHorse1");
        AccountRecord cracked = repository.findByUsername("Miner").orElseThrow();
        assertEquals(cracked.passwordHash(), InfoPlaceholders.hash(cracked));
        repository.resetCrackedPassword(cracked.id());
        AccountRecord cleared = repository.findByUsername("Miner").orElseThrow();
        assertEquals("None", InfoPlaceholders.hash(cleared));

        AccountRecord premium = repository.createPremium("Steve", UUID.randomUUID(), "192.168.0.20");
        assertEquals(AccountType.PREMIUM, premium.type());
        assertEquals("None", InfoPlaceholders.hash(premium));

        Messages messages = new Messages(YamlFiles.loadResource("/messages.yml"));
        String rendered = PlainTextComponentSerializer.plainText().serialize(messages.kick("admin.info", InfoPlaceholders.of(
                premium, false, false, premium.premiumUuid().toString()
        )));
        assertTrue(rendered.contains("Password Hash: None"));
        assertFalse(rendered.contains("{hash}"));
    }

    @Test
    void lastLoginIsStoredOnLogoffAndShownOnlineWhileConnected() throws Exception {
        auth.register("Farmer", "10.0.0.5", "CorrectHorse1", "CorrectHorse1");
        AccountRecord beforeLogin = repository.findByUsername("Farmer").orElseThrow();
        Instant created = beforeLogin.lastLoginAt();
        assertTrue(auth.login("Farmer", "10.0.0.5", "CorrectHorse1").success());
        AccountRecord afterLogin = repository.findByUsername("Farmer").orElseThrow();
        assertEquals(created, afterLogin.lastLoginAt());
        assertEquals("Online", InfoPlaceholders.lastLogin(true, afterLogin.lastLoginAt()));

        Thread.sleep(5);
        auth.recordLogoff("Farmer");
        AccountRecord afterLogoff = repository.findByUsername("Farmer").orElseThrow();
        assertTrue(afterLogoff.lastLoginAt().isAfter(created));
        assertFalse(afterLogoff.lastLoginAt().isBefore(afterLogin.lastLoginAt()));
        String formatted = InfoPlaceholders.lastLogin(false, afterLogoff.lastLoginAt());
        assertTrue(formatted.endsWith(" AM") || formatted.endsWith(" PM"));
        assertFalse(formatted.endsWith(" am") || formatted.endsWith(" pm"));
    }

    @Test
    void premiumDeleteDoesNotNeedConfirmation() {
        AccountRecord premium = repository.createPremium("Alex", UUID.randomUUID(), "192.168.0.30");
        auth.register("Builder", "192.168.0.11", "CorrectHorse1", "CorrectHorse1");
        AccountRecord cracked = repository.findByUsername("Builder").orElseThrow();
        assertFalse(AdminConfirmations.deleteNeedsConfirm(premium));
        assertTrue(AdminConfirmations.deleteNeedsConfirm(cracked));
        assertFalse(AdminConfirmations.deleteNeedsConfirm(null));
    }

    @Test
    void usageUsesTheTypedAliasAndSlashChoices() {
        assertEquals("/riveauth info <player>", AdminUsage.of("riveauth", "info <player>"));
        assertEquals("/ra session info/remove/clearall/list/cleanup",
                AdminUsage.of("ra", "session info/remove/clearall/list/cleanup"));
        assertEquals("/rauth accounts [page]", AdminUsage.of("rauth", "accounts [page]"));
    }
}
