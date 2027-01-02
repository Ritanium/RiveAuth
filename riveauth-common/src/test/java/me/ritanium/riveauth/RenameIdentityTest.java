package me.ritanium.riveauth;

import me.ritanium.riveauth.api.event.AuthEventBus;
import me.ritanium.riveauth.auth.model.AuthOutcome;
import me.ritanium.riveauth.auth.AuthService;
import me.ritanium.riveauth.config.ConfigService;
import me.ritanium.riveauth.database.model.AccountRecord;
import me.ritanium.riveauth.database.repository.AccountRepository;
import me.ritanium.riveauth.database.Database;
import me.ritanium.riveauth.log.JulLogger;
import me.ritanium.riveauth.security.PasswordHasher;
import me.ritanium.riveauth.security.PasswordPolicy;
import me.ritanium.riveauth.util.OfflineUuids;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RenameIdentityTest {
    @TempDir
    Path dataDir;

    private Database database;
    private AccountRepository repository;
    private AuthService auth;

    @BeforeEach
    void setUp() throws Exception {
        JulLogger logger = new JulLogger(Logger.getLogger("rename-test"), false);
        ConfigService configs = new ConfigService(dataDir, logger);
        configs.load();
        database = new Database(configs.config(), dataDir, logger);
        repository = new AccountRepository(database);
        PasswordHasher hasher = new PasswordHasher(8192, 2, 1);
        auth = new AuthService(configs.config(), repository, hasher, new PasswordPolicy(configs.config()),
                new AuthEventBus(), logger);
    }

    @AfterEach
    void tearDown() {
        if (database != null) {
            database.close();
        }
    }

    @Test
    void renameKeepsCrackedUuidAndMovesItToTheNewName() {
        AuthService.CommandResult register = auth.register("Steve", "10.0.0.1", "CorrectHorse1", "CorrectHorse1");
        assertTrue(register.success());
        UUID original = register.account().offlineUuid();
        assertEquals(OfflineUuids.fromUsername("Steve"), original);

        repository.updateUsername(register.account().id(), "Steve2");

        AccountRecord renamed = repository.findByUsername("Steve2").orElseThrow();
        assertEquals(original, renamed.offlineUuid());
        assertEquals(original, auth.offlineIdentity("Steve2"));
        assertEquals(original, auth.identity(renamed, false));
        assertTrue(repository.findByUsername("Steve").isEmpty());
        assertTrue(repository.findByAnyUuid(original).isPresent());
        assertEquals("steve2", repository.findByAnyUuid(original).orElseThrow().usernameNormalized());
    }

    @Test
    void laterCrackedJoinOnOldNameGetsANewUuid() {
        AuthService.CommandResult first = auth.register("Steve", "10.0.0.1", "CorrectHorse1", "CorrectHorse1");
        UUID original = first.account().offlineUuid();
        repository.updateUsername(first.account().id(), "Steve2");

        UUID assigned = auth.offlineIdentity("Steve");
        assertNotEquals(original, assigned);
        assertNotEquals(OfflineUuids.fromUsername("Steve"), assigned);

        AuthService.CommandResult second = auth.register("Steve", "10.0.0.2", "CorrectHorse1", "CorrectHorse1", false, assigned);
        assertTrue(second.success());
        assertEquals(assigned, second.account().offlineUuid());
        assertNotEquals(original, second.account().offlineUuid());
        assertEquals(original, repository.findByUsername("Steve2").orElseThrow().offlineUuid());
        assertEquals("steve2", repository.findByAnyUuid(original).orElseThrow().usernameNormalized());
        assertEquals("steve", repository.findByAnyUuid(assigned).orElseThrow().usernameNormalized());
    }

    @Test
    void premiumOwnerOfOldNameUsesVerifiedPremiumUuid() {
        AuthService.CommandResult cracked = auth.register("Hero", "10.0.0.8", "CorrectHorse1", "CorrectHorse1");
        UUID crackedUuid = cracked.account().offlineUuid();
        UUID premium = UUID.randomUUID();

        AuthOutcome conflict = auth.completePremiumLogin("Hero", premium, "10.0.0.9");
        assertEquals(AuthOutcome.Status.CONFLICT, conflict.status());

        repository.updateUsername(cracked.account().id(), "Hero2");
        repository.reserveUsername("Hero", premium, "ADMIN");

        AuthOutcome premiumLogin = auth.completePremiumLogin("Hero", premium, "10.0.0.9");
        assertEquals(AuthOutcome.Status.AUTHENTICATED, premiumLogin.status());
        assertTrue(premiumLogin.account().premium());
        assertEquals(premium, premiumLogin.account().premiumUuid());
        assertEquals(premium, auth.identity(premiumLogin.account(), true));
        assertNotEquals(crackedUuid, premiumLogin.account().premiumUuid());
        assertEquals(crackedUuid, repository.findByUsername("Hero2").orElseThrow().offlineUuid());
        assertEquals(crackedUuid, auth.offlineIdentity("Hero2"));
        assertFalse(repository.findByUsername("Hero").orElseThrow().cracked());
    }

    @Test
    void registerStoresTheUuidAssignedToTheLiveConnection() {
        UUID assigned = auth.offlineIdentity("Miner");
        assertEquals(OfflineUuids.fromUsername("Miner"), assigned);
        AuthService.CommandResult register = auth.register("Miner", "10.0.0.3", "CorrectHorse1", "CorrectHorse1", false, assigned);
        assertTrue(register.success());
        assertEquals(assigned, register.account().offlineUuid());
        assertEquals(assigned, auth.offlineIdentity("Miner"));
    }
}
