package me.ritanium.riveauth;

import me.ritanium.riveauth.api.AccountType;
import me.ritanium.riveauth.api.event.AuthEventBus;
import me.ritanium.riveauth.auth.model.AuthOutcome;
import me.ritanium.riveauth.auth.AuthService;
import me.ritanium.riveauth.auth.model.PreLoginDecision;
import me.ritanium.riveauth.config.ConfigService;
import me.ritanium.riveauth.database.model.AccountRecord;
import me.ritanium.riveauth.database.repository.AccountRepository;
import me.ritanium.riveauth.database.Database;
import me.ritanium.riveauth.database.DatabaseException;
import me.ritanium.riveauth.log.JulLogger;
import me.ritanium.riveauth.security.NetworkCrypto;
import me.ritanium.riveauth.security.PasswordHasher;
import me.ritanium.riveauth.security.PasswordPolicy;
import me.ritanium.riveauth.util.OfflineUuids;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthServiceTest {
    @TempDir
    Path dataDir;

    private Database database;
    private AccountRepository repository;
    private AuthService auth;
    private ConfigService configs;
    private PasswordHasher hasher;

    @BeforeEach
    void setUp() throws Exception {
        JulLogger logger = new JulLogger(Logger.getLogger("test"), false);
        configs = new ConfigService(dataDir, logger);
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
    void premiumPlayerJoinsBeforeCrackedPlayer() {
        UUID premium = UUID.randomUUID();
        AuthOutcome outcome = auth.completePremiumLogin("Ritanium", premium, "127.0.0.1");
        assertEquals(AuthOutcome.Status.AUTHENTICATED, outcome.status());
        assertEquals(AccountType.PREMIUM, outcome.account().type());
        assertTrue(outcome.authenticated());
        assertTrue(repository.isReserved("ritanium"));

        PreLoginDecision cracked = auth.decidePreLogin("Ritanium", "cracked.localhost", "10.0.0.2");
        assertEquals(PreLoginDecision.Mode.DENY, cracked.mode());
        assertEquals("premium.protected", cracked.messageKey());

        PreLoginDecision premiumOnCracked = auth.decidePreLogin("Ritanium", "cracked.localhost", "10.0.0.2", premium);
        assertEquals(PreLoginDecision.Mode.DENY, premiumOnCracked.mode());
        assertEquals("premium.cracked-hostname", premiumOnCracked.messageKey());
    }

    @Test
    void crackedPlayerRegistersBeforePremiumOwner() {
        AuthService.CommandResult register = auth.register("Hero", "10.0.0.8", "CorrectHorse1", "CorrectHorse1");
        assertTrue(register.success());
        assertEquals(AccountType.CRACKED, register.account().type());

        UUID premium = UUID.randomUUID();
        AuthOutcome conflict = auth.completePremiumLogin("Hero", premium, "10.0.0.9");
        assertEquals(AuthOutcome.Status.CONFLICT, conflict.status());
        assertTrue(repository.findByUsername("Hero").orElseThrow().cracked());
        assertFalse(repository.findByUsername("Hero").orElseThrow().premium());
        assertTrue(repository.findConflict("hero").isPresent());
    }

    @Test
    void crackedPlayerCannotUseProtectedPremiumUsername() {
        UUID premium = UUID.randomUUID();
        auth.completePremiumLogin("Notch", premium, "127.0.0.1");
        AuthOutcome offline = auth.completeOfflineLogin("notch", "8.8.8.8");
        assertEquals(AuthOutcome.Status.DENIED, offline.status());
        AuthService.CommandResult register = auth.register("NOTCH", "8.8.8.8", "CorrectHorse1", "CorrectHorse1");
        assertFalse(register.success());
        AuthService.CommandResult login = auth.login("Notch", "8.8.8.8", "CorrectHorse1");
        assertFalse(login.success());
    }

    @Test
    void failedPremiumVerificationCannotFallBackToOffline() {
        assertFalse(configs.config().allowOfflineFallback());
        PreLoginDecision decision = auth.decidePreLogin("Steve", "play.example.com", "1.1.1.1");
        assertEquals(PreLoginDecision.Mode.FORCE_ONLINE, decision.mode());
        PreLoginDecision crackedHost = auth.decidePreLogin("Steve", "cracked.localhost", "1.1.1.1");
        assertEquals(PreLoginDecision.Mode.FORCE_OFFLINE, crackedHost.mode());
    }

    @Test
    void crackedClientOnPremiumHostnameIsRejectedWithCustomKick() {
        UUID offline = OfflineUuids.vanilla("Steve");
        PreLoginDecision cracked = auth.decidePreLogin("Steve", "play.example.com", "1.1.1.1", offline);
        assertEquals(PreLoginDecision.Mode.DENY, cracked.mode());
        assertEquals("premium.cracked-rejected", cracked.messageKey());

        UUID premium = UUID.randomUUID();
        PreLoginDecision premiumClient = auth.decidePreLogin("Steve", "play.example.com", "1.1.1.1", premium);
        assertEquals(PreLoginDecision.Mode.FORCE_ONLINE, premiumClient.mode());

        PreLoginDecision crackedHost = auth.decidePreLogin("Steve", "cracked.localhost", "1.1.1.1", offline);
        assertEquals(PreLoginDecision.Mode.FORCE_OFFLINE, crackedHost.mode());

        PreLoginDecision premiumOnCracked = auth.decidePreLogin("Steve", "cracked.localhost", "1.1.1.1", premium);
        assertEquals(PreLoginDecision.Mode.DENY, premiumOnCracked.mode());
        assertEquals("premium.cracked-hostname", premiumOnCracked.messageKey());

        auth.completePremiumLogin("Alex", UUID.randomUUID(), "127.0.0.1");
        PreLoginDecision reservedOffline = auth.decidePreLogin("Alex", "play.example.com", "1.1.1.1",
                OfflineUuids.vanilla("Alex"));
        assertEquals(PreLoginDecision.Mode.DENY, reservedOffline.mode());
        assertEquals("premium.cracked-rejected", reservedOffline.messageKey());
    }

    @Test
    void passwordHashingAndVerification() {
        char[] password = "CorrectHorse1".toCharArray();
        String hash = hasher.hash(password);
        assertTrue(hash.startsWith("$argon2id$"));
        assertTrue(hasher.verify(password, hash));
        assertFalse(hasher.verify("wrong-password".toCharArray(), hash));
        PasswordHasher.wipe(password);
    }

    @Test
    void sessionExpiresAfterEightHours() {
        AuthService.CommandResult register = auth.register("Miner", "192.168.0.10", "CorrectHorse1", "CorrectHorse1");
        assertTrue(register.success());
        AccountRecord account = register.account();
        Instant created = Instant.now().minusSeconds(28800 + 5);
        Instant expired = created.plusSeconds(28800);
        repository.saveSession(account.id(), "192.168.0.10", created, expired);

        AuthOutcome outcome = auth.completeOfflineLogin("Miner", "192.168.0.10");
        assertEquals(AuthOutcome.Status.NEED_LOGIN, outcome.status());
        assertEquals("session.expired", outcome.messageKey());
    }

    @Test
    void sessionInvalidatedAfterIpChange() {
        auth.register("Miner", "192.168.0.10", "CorrectHorse1", "CorrectHorse1");
        AuthOutcome restored = auth.completeOfflineLogin("Miner", "192.168.0.10");
        assertEquals(AuthOutcome.Status.AUTHENTICATED, restored.status());

        AuthOutcome moved = auth.completeOfflineLogin("Miner", "192.168.0.11");
        assertEquals(AuthOutcome.Status.NEED_LOGIN, moved.status());
    }

    @Test
    void passwordResetInvalidatesSessions() {
        AuthService.CommandResult register = auth.register("Miner", "192.168.0.10", "CorrectHorse1", "CorrectHorse1");
        assertTrue(repository.findSession(register.account().id()).isPresent());
        repository.setPassword(register.account().id(), hasher.hash("AnotherPass1".toCharArray()), true);
        assertTrue(repository.findSession(register.account().id()).isEmpty());
    }

    @Test
    void caseInsensitiveUsernameProtection() {
        auth.completePremiumLogin("Alex", UUID.randomUUID(), "127.0.0.1");
        assertTrue(repository.isReserved("ALEX"));
        assertTrue(repository.isReserved("alex"));
        PreLoginDecision decision = auth.decidePreLogin("aLeX", "cracked.localhost", "9.9.9.9");
        assertEquals(PreLoginDecision.Mode.DENY, decision.mode());
        assertEquals("premium.protected", decision.messageKey());
    }

    @Test
    void concurrentRegistrationAllowsOnlyOneAccount() throws Exception {
        int threads = 8;
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        try (var pool = Executors.newFixedThreadPool(threads)) {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                int index = i;
                futures.add(pool.submit(() -> {
                    start.await();
                    AuthService.CommandResult result = auth.register("Racer", "10.1.1." + index, "CorrectHorse1", "CorrectHorse1");
                    if (result.success()) {
                        successes.incrementAndGet();
                    }
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> future : futures) {
                future.get();
            }
        }
        assertEquals(1, successes.get());
        assertEquals(1, repository.countAccounts());
    }

    @Test
    void unauthorizedAuthenticationMessagesAreRejected() {
        NetworkCrypto crypto = new NetworkCrypto(configs.config().sharedSecret());
        UUID player = UUID.randomUUID();
        byte[] signed = crypto.sign((byte) 1, player, new byte[]{1, 2, 3});
        assertTrue(crypto.verify(signed, player).valid());
        assertFalse(crypto.verify(signed, player).valid());

        byte[] tampered = signed.clone();
        tampered[tampered.length - 1] ^= 0x5A;
        assertFalse(crypto.verify(tampered, player).valid());
        assertFalse(crypto.verify(signed, UUID.randomUUID()).valid());
        assertFalse(new NetworkCrypto("ffffffffffffffffffffffffffffffff").verify(signed, player).valid());
    }

    @Test
    void pendingAdminRegistrationRequiresPlayerPasswordSetup() {
        AuthService.CommandResult pending = auth.createPendingCracked("Newbie", "admin");
        assertTrue(pending.success());
        assertEquals(AuthOutcome.Status.NEED_REGISTER, auth.completeOfflineLogin("Newbie", "10.0.0.4").status());
        AuthService.CommandResult finished = auth.register("Newbie", "10.0.0.4", "CorrectHorse1", "CorrectHorse1");
        assertTrue(finished.success());
        assertTrue(hasher.verify("CorrectHorse1".toCharArray(), repository.findByUsername("Newbie").orElseThrow().passwordHash()));
    }

    @Test
    void passwordResetRequiresRegistrationAgain() {
        auth.register("Miner", "192.168.0.10", "CorrectHorse1", "CorrectHorse1");
        AccountRecord account = repository.findByUsername("Miner").orElseThrow();
        repository.setPassword(account.id(), null, true);
        assertEquals(AuthOutcome.Status.NEED_REGISTER, auth.completeOfflineLogin("Miner", "192.168.0.10").status());
        assertTrue(auth.register("Miner", "192.168.0.10", "AnotherPass1", "AnotherPass1").success());
    }

    @Test
    void databaseFailureFailsClosed() {
        database.close();
        PreLoginDecision decision = auth.decidePreLogin("Steve", "play.example.com", "1.1.1.1");
        assertEquals(PreLoginDecision.Mode.DENY, decision.mode());
        assertEquals("error.database", decision.messageKey());
        AuthOutcome outcome = auth.completePremiumLogin("Steve", UUID.randomUUID(), "1.1.1.1");
        assertEquals(AuthOutcome.Status.DATABASE_FAILURE, outcome.status());
        assertThrows(DatabaseException.class, () -> repository.findByUsername("Steve"));
    }
}
