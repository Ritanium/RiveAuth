package me.ritanium.riveauth;

import me.ritanium.riveauth.api.event.AuthEventBus;
import me.ritanium.riveauth.auth.AuthService;
import me.ritanium.riveauth.auth.model.PreLoginDecision;
import me.ritanium.riveauth.config.ConfigService;
import me.ritanium.riveauth.database.Database;
import me.ritanium.riveauth.database.repository.AccountRepository;
import me.ritanium.riveauth.log.JulLogger;
import me.ritanium.riveauth.security.PasswordHasher;
import me.ritanium.riveauth.security.PasswordPolicy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthSnapshotTest {
    @TempDir
    Path dataDir;

    private Database database;
    private AccountRepository repository;
    private AuthService auth;

    @BeforeEach
    void setUp() throws Exception {
        ConfigService configs = new ConfigService(dataDir, new JulLogger(Logger.getLogger("test"), false));
        configs.load();
        database = new Database(configs.config(), dataDir, new JulLogger(Logger.getLogger("test"), false));
        repository = new AccountRepository(database);
        PasswordHasher hasher = new PasswordHasher(8192, 2, 1);
        auth = new AuthService(configs.config(), repository, hasher, new PasswordPolicy(configs.config()), new AuthEventBus(),
                new JulLogger(Logger.getLogger("test"), false));
    }

    @AfterEach
    void tearDown() {
        database.close();
    }

    @Test
    void preLoginSnapshotMatchesSeparateLookups() {
        repository.createCracked("Steve", "hash", "10.0.0.8");
        repository.blockIp("10.0.0.9", "manual", "test");
        repository.reserveUsername("Alex", null, "test");

        AccountRepository.PreLoginSnapshot blocked = repository.preLoginSnapshot("Steve", "10.0.0.9");
        assertTrue(blocked.ipBlocked());
        assertTrue(blocked.account().isPresent());
        assertEquals("Steve", blocked.account().get().username());

        AccountRepository.PreLoginSnapshot reserved = repository.preLoginSnapshot("Alex", "10.0.0.8");
        assertTrue(reserved.reserved());
        assertFalse(reserved.ipBlocked());

        PreLoginDecision decision = auth.decidePreLogin("Alex", "cracked.localhost", "10.0.0.8");
        assertEquals(PreLoginDecision.Mode.DENY, decision.mode());
        assertEquals("premium.protected", decision.messageKey());
    }

    @Test
    void loginSnapshotKeepsAttemptAndReservationState() {
        repository.createCracked("Miner", "hash", "10.0.0.3");
        repository.recordAttempt("Miner", "10.0.0.3", false);
        repository.recordAttempt("Miner", "10.0.0.3", false);
        AccountRepository.LoginSnapshot snapshot = repository.loginSnapshot("Miner", 0L);
        assertTrue(snapshot.account().isPresent());
        assertEquals(2, snapshot.failedAttempts());
        assertFalse(snapshot.reserved());
    }
}
