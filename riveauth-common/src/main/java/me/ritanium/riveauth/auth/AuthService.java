package me.ritanium.riveauth.auth;

import me.ritanium.riveauth.api.AccountType;
import me.ritanium.riveauth.api.event.AuthEventBus;
import me.ritanium.riveauth.api.event.RiveAuthLoginEvent;
import me.ritanium.riveauth.api.event.RiveAuthLogoutEvent;
import me.ritanium.riveauth.api.event.RiveAuthOwnershipConflictEvent;
import me.ritanium.riveauth.api.event.RiveAuthPremiumLoginEvent;
import me.ritanium.riveauth.api.event.RiveAuthRegisterEvent;
import me.ritanium.riveauth.api.event.RiveAuthSessionRestoreEvent;
import me.ritanium.riveauth.config.RiveConfig;
import me.ritanium.riveauth.database.model.AccountRecord;
import me.ritanium.riveauth.database.repository.AccountRepository;
import me.ritanium.riveauth.database.DatabaseException;
import me.ritanium.riveauth.database.model.SessionRecord;
import me.ritanium.riveauth.log.RiveLogger;
import me.ritanium.riveauth.security.PasswordHasher;
import me.ritanium.riveauth.security.PasswordPolicy;
import me.ritanium.riveauth.util.OfflineUuids;
import me.ritanium.riveauth.util.Usernames;

import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import me.ritanium.riveauth.auth.model.AuthOutcome;
import me.ritanium.riveauth.auth.model.PreLoginDecision;
import me.ritanium.riveauth.database.repository.AccountRepository.LoginSnapshot;
import me.ritanium.riveauth.database.repository.AccountRepository.OfflineLoginSnapshot;
import me.ritanium.riveauth.database.repository.AccountRepository.PreLoginSnapshot;

public final class AuthService {
    private final java.util.function.Supplier<RiveConfig> configSupplier;
    private final AccountRepository repository;
    private final PasswordHasher hasher;
    private final AuthEventBus events;
    private final RiveLogger logger;
    private final ConcurrentHashMap<String, Object> usernameLocks = new ConcurrentHashMap<>();

    public AuthService(RiveConfig config, AccountRepository repository, PasswordHasher hasher,
                       PasswordPolicy policy, AuthEventBus events, RiveLogger logger) {
        this(() -> config, repository, hasher, events, logger);
    }

    public AuthService(java.util.function.Supplier<RiveConfig> configSupplier, AccountRepository repository,
                       PasswordHasher hasher, AuthEventBus events, RiveLogger logger) {
        this.configSupplier = configSupplier;
        this.repository = repository;
        this.hasher = hasher;
        this.events = events;
        this.logger = logger;
    }

    private RiveConfig config() {
        return configSupplier.get();
    }

    private PasswordPolicy policy() {
        return new PasswordPolicy(config());
    }

    public PreLoginDecision decidePreLogin(String username, String hostname, String ip) {
        return decidePreLogin(username, hostname, ip, null);
    }

    public PreLoginDecision decidePreLogin(String username, String hostname, String ip, UUID clientUuid) {
        try {
            if (!Usernames.isValid(username)) {
                return PreLoginDecision.deny("error.invalid-username");
            }
            PreLoginSnapshot snapshot = repository.preLoginSnapshot(username, ip);
            if (snapshot.ipBlocked()) {
                return PreLoginDecision.deny("error.ip-blocked");
            }
            boolean crackedHost = isCrackedHostname(hostname);
            boolean reserved = config().protectUsernames() && snapshot.reserved();
            Optional<AccountRecord> account = snapshot.account();

            if (account.isPresent() && account.get().locked()) {
                return PreLoginDecision.deny("error.locked");
            }
            if (crackedHost && looksPremiumClient(username, clientUuid)) {
                return PreLoginDecision.deny("premium.cracked-hostname");
            }
            if (reserved) {
                if (crackedHost) {
                    return PreLoginDecision.deny("premium.protected");
                }
                return onlineOrRejectOffline(username, clientUuid);
            }
            if (crackedHost) {
                if (!config().crackedEnabled()) {
                    return PreLoginDecision.deny("error.cracked-disabled");
                }
                if (account.isPresent() && account.get().premium()) {
                    return PreLoginDecision.deny("premium.protected");
                }
                return PreLoginDecision.offline();
            }
            if (config().premiumEnabled()) {
                return onlineOrRejectOffline(username, clientUuid);
            }
            return config().crackedEnabled() ? PreLoginDecision.offline() : PreLoginDecision.deny("error.auth-disabled");
        } catch (DatabaseException ex) {
            logger.error("Database unavailable during pre-login", ex);
            return PreLoginDecision.deny("error.database");
        }
    }

    /**
     * Premium hostnames stay online-mode. An offline client UUID is rejected
     * before the Mojang handshake so the player sees the custom kick instead of
     * the vanilla Invalid session screen. Failed premium verification is never
     * converted into cracked authentication.
     */
    private PreLoginDecision onlineOrRejectOffline(String username, UUID clientUuid) {
        if (OfflineUuids.looksOffline(username, clientUuid)) {
            return PreLoginDecision.deny("premium.cracked-rejected");
        }
        return PreLoginDecision.online();
    }

    /**
     * Minecraft 1.20.2+ premium clients send a version 4 UUID. Offline clients
     * send a version 3 identity. A missing UUID cannot be classified as premium.
     */
    private static boolean looksPremiumClient(String username, UUID clientUuid) {
        return clientUuid != null && !OfflineUuids.looksOffline(username, clientUuid);
    }

    public AuthOutcome completePremiumLogin(String username, UUID premiumUuid, String ip) {
        Object lock = usernameLocks.computeIfAbsent(Usernames.normalize(username), key -> new Object());
        synchronized (lock) {
            try {
                Optional<AccountRecord> byUuid = repository.findByPremiumUuid(premiumUuid);
                if (byUuid.isPresent()) {
                    AccountRecord account = byUuid.get();
                    if (account.locked()) {
                        return AuthOutcome.denied("error.locked");
                    }
                    if (!Usernames.equalsIgnoreCase(account.username(), username)) {
                        Optional<AccountRecord> taken = repository.findByUsername(username);
                        if (taken.isPresent() && taken.get().id() != account.id()) {
                            return conflict(username, premiumUuid, taken.get());
                        }
                        repository.updateUsername(account.id(), username);
                        account = repository.findById(account.id()).orElse(account);
                    }
                    return authenticatePremium(account, false);
                }

                Optional<AccountRecord> byName = repository.findByUsername(username);
                if (byName.isPresent()) {
                    AccountRecord existing = byName.get();
                    if (existing.cracked()) {
                        return conflict(username, premiumUuid, existing);
                    }
                    if (existing.premiumUuid() != null && !existing.premiumUuid().equals(premiumUuid)) {
                        return AuthOutcome.denied("premium.protected");
                    }
                }
                if (repository.isReserved(username)) {
                    Optional<UUID> reserved = repository.reservedUuid(username);
                    if (reserved.isPresent() && !reserved.get().equals(premiumUuid)) {
                        return AuthOutcome.denied("premium.protected");
                    }
                }
                AccountRecord created = repository.createPremium(username, premiumUuid, ip);
                return authenticatePremium(created, true);
            } catch (DatabaseException ex) {
                logger.error("Database unavailable during premium login", ex);
                return AuthOutcome.databaseFailure();
            } finally {
                usernameLocks.remove(Usernames.normalize(username), lock);
            }
        }
    }

    public AuthOutcome completeOfflineLogin(String username, String ip) {
        try {
            OfflineLoginSnapshot snapshot = repository.offlineLoginSnapshot(username);
            if (config().protectUsernames() && snapshot.reserved()) {
                return AuthOutcome.denied("premium.protected");
            }
            Optional<AccountRecord> account = snapshot.account();
            if (account.isEmpty()) {
                if (!config().crackedEnabled()) {
                    return AuthOutcome.denied("error.cracked-disabled");
                }
                return AuthOutcome.needRegister();
            }
            AccountRecord record = account.get();
            if (record.premium()) {
                return AuthOutcome.denied("premium.protected");
            }
            if (record.locked()) {
                return AuthOutcome.denied("error.locked");
            }
            if (record.passwordHash() == null) {
                return AuthOutcome.needRegister();
            }
            Optional<SessionRecord> session = snapshot.session();
            Instant now = Instant.now();
            if (record.mustChangePassword()) {
                return AuthOutcome.needLogin(record);
            }
            if (config().sessionsEnabled() && session.isPresent()) {
                SessionRecord current = session.get();
                boolean sameIp = !config().sessionRequireSameIp() || current.ip().equals(ip);
                if (!current.expired(now) && sameIp) {
                    if (config().sessionRefreshOnReconnect()) {
                        Instant expires = now.plusSeconds(config().sessionDurationSeconds());
                        repository.saveSession(record.id(), ip, now, expires);
                        current = new SessionRecord(record.id(), ip, now, expires);
                    }
                    events.publish(new RiveAuthSessionRestoreEvent(record.offlineUuid(), record.username(), current.expiresAt()));
                    events.publish(new RiveAuthLoginEvent(record.offlineUuid(), record.username(), AccountType.CRACKED, true));
                    return AuthOutcome.authenticated(record, current.expiresAt(), "session.restored");
                }
                if (!sameIp || current.expired(now)) {
                    repository.deleteSession(record.id());
                    if (current.expired(now)) {
                        return new AuthOutcome(AuthOutcome.Status.NEED_LOGIN, "session.expired", record, null);
                    }
                }
            }
            return AuthOutcome.needLogin(record);
        } catch (DatabaseException ex) {
            logger.error("Database unavailable during offline login", ex);
            return AuthOutcome.databaseFailure();
        }
    }

    public CommandResult register(String username, String ip, String password, String confirm) {
        return register(username, ip, password, confirm, false, null);
    }

    public CommandResult register(String username, String ip, String password, String confirm, boolean bypassLimit) {
        return register(username, ip, password, confirm, bypassLimit, null);
    }

    public CommandResult register(String username, String ip, String password, String confirm, boolean bypassLimit,
                                  UUID connectionUuid) {
        Object lock = usernameLocks.computeIfAbsent(Usernames.normalize(username), key -> new Object());
        synchronized (lock) {
            try {
                if (repository.isReserved(username)) {
                    return CommandResult.fail("premium.protected");
                }
                Optional<AccountRecord> existing = repository.findByUsername(username);
                if (existing.isPresent() && existing.get().passwordHash() != null) {
                    return CommandResult.fail("register.already");
                }
                if (existing.isPresent() && existing.get().premium()) {
                    return CommandResult.fail("premium.protected");
                }
                if (!bypassLimit && existing.isEmpty()
                        && repository.countRegistrationsByIp(ip) >= config().maxRegistrationsPerIp()) {
                    return CommandResult.fail("register.ip-limit");
                }
                PasswordPolicy.Result validation = policy().validate(password, confirm);
                if (validation != PasswordPolicy.Result.OK) {
                    return CommandResult.fail(policyKey(validation));
                }
                char[] chars = PasswordHasher.chars(password);
                String hash = hasher.hash(chars);
                PasswordHasher.wipe(chars);
                AccountRecord account;
                if (existing.isPresent()) {
                    repository.setPassword(existing.get().id(), hash, false);
                    account = repository.findById(existing.get().id()).orElseThrow();
                } else {
                    account = repository.createCracked(username, hash, ip, connectionUuid);
                }
                Instant expires = startSession(account, ip);
                repository.audit(username, "REGISTER", Usernames.normalize(username), "ip=" + ip);
                events.publish(new RiveAuthRegisterEvent(account.offlineUuid(), account.username()));
                events.publish(new RiveAuthLoginEvent(account.offlineUuid(), account.username(), AccountType.CRACKED, false));
                return CommandResult.ok("register.success", account, expires);
            } catch (DatabaseException ex) {
                logger.error("Database unavailable during registration", ex);
                return CommandResult.fail("error.database");
            } finally {
                usernameLocks.remove(Usernames.normalize(username), lock);
            }
        }
    }

    public CommandResult createPendingCracked(String username, String ip) {
        try {
            if (!Usernames.isValid(username)) {
                return CommandResult.fail("error.invalid-username");
            }
            if (repository.isReserved(username)) {
                return CommandResult.fail("premium.protected");
            }
            Optional<AccountRecord> existing = repository.findByUsername(username);
            if (existing.isPresent() && existing.get().registered()) {
                return CommandResult.fail("register.already");
            }
            if (existing.isPresent() && existing.get().premium()) {
                return CommandResult.fail("premium.protected");
            }
            AccountRecord account;
            if (existing.isPresent()) {
                repository.resetCrackedPassword(existing.get().id());
                account = repository.findById(existing.get().id()).orElseThrow();
            } else {
                account = repository.createCracked(username, null, ip);
                repository.setMustChangePassword(account.id(), true);
            }
            repository.audit("ADMIN", "ADMIN_REGISTER", Usernames.normalize(username), "pending-password");
            return CommandResult.ok("admin.register-created", account, null);
        } catch (DatabaseException ex) {
            logger.error("Database unavailable during administrative registration", ex);
            return CommandResult.fail("error.database");
        }
    }

    public CommandResult login(String username, String ip, String password) {
        Object lock = usernameLocks.computeIfAbsent(Usernames.normalize(username), key -> new Object());
        synchronized (lock) {
            try {
                long windowStart = Instant.now().minusSeconds(config().loginCooldownSeconds()).toEpochMilli();
                LoginSnapshot snapshot = repository.loginSnapshot(username, windowStart);
                Optional<AccountRecord> found = snapshot.account();
                if (found.isEmpty()) {
                    return CommandResult.fail("login.not-registered");
                }
                AccountRecord account = found.get();
                if (account.premium()) {
                    return CommandResult.fail("premium.no-password");
                }
                if (account.passwordHash() == null) {
                    return CommandResult.fail("register.pending");
                }
                if (account.locked()) {
                    return CommandResult.fail("error.locked");
                }
                if (snapshot.reserved()) {
                    return CommandResult.fail("premium.protected");
                }
                if (snapshot.failedAttempts() >= config().maximumAttempts()) {
                    return CommandResult.fail("login.cooldown");
                }
                char[] chars = PasswordHasher.chars(password);
                boolean matches = hasher.verify(chars, account.passwordHash());
                PasswordHasher.wipe(chars);
                repository.recordAttempt(username, ip, matches);
                if (!matches) {
                    return CommandResult.fail("login.incorrect");
                }
                if (account.passwordHash() != null && hasher.needsRehash(account.passwordHash())) {
                    char[] again = PasswordHasher.chars(password);
                    repository.setPassword(account.id(), hasher.hash(again), account.mustChangePassword());
                    PasswordHasher.wipe(again);
                }
                Instant expires = startSession(account, ip);
                repository.clearAttempts(username);
                events.publish(new RiveAuthLoginEvent(account.offlineUuid(), account.username(), AccountType.CRACKED, false));
                String key = account.mustChangePassword() ? "login.must-change" : "login.success";
                return CommandResult.ok(key, account, expires);
            } catch (DatabaseException ex) {
                logger.error("Database unavailable during login", ex);
                return CommandResult.fail("error.database");
            } finally {
                usernameLocks.remove(Usernames.normalize(username), lock);
            }
        }
    }

    public CommandResult changePassword(String username, String oldPassword, String newPassword, String confirm) {
        try {
            Optional<AccountRecord> found = repository.findByUsername(username);
            if (found.isEmpty() || found.get().premium()) {
                return CommandResult.fail("login.not-registered");
            }
            AccountRecord account = found.get();
            char[] oldChars = PasswordHasher.chars(oldPassword);
            boolean matches = hasher.verify(oldChars, account.passwordHash());
            PasswordHasher.wipe(oldChars);
            if (!matches) {
                return CommandResult.fail("login.incorrect");
            }
            PasswordPolicy.Result validation = policy().validate(newPassword, confirm);
            if (validation != PasswordPolicy.Result.OK) {
                return CommandResult.fail(policyKey(validation));
            }
            char[] next = PasswordHasher.chars(newPassword);
            repository.setPassword(account.id(), hasher.hash(next), false);
            PasswordHasher.wipe(next);
            repository.audit(username, "CHANGE_PASSWORD", Usernames.normalize(username), "session-invalidated");
            return CommandResult.ok("password.changed", account, null);
        } catch (DatabaseException ex) {
            return CommandResult.fail("error.database");
        }
    }

    public void recordLogoff(String username) {
        try {
            repository.findByUsername(username).ifPresent(account -> repository.updateLastLogin(account.id()));
        } catch (DatabaseException ex) {
            logger.error("Unable to store logoff time for " + username, ex);
        }
    }

    public CommandResult logout(String username) {
        try {
            Optional<AccountRecord> found = repository.findByUsername(username);
            if (found.isEmpty()) {
                return CommandResult.fail("login.not-registered");
            }
            repository.deleteSession(found.get().id());
            events.publish(new RiveAuthLogoutEvent(found.get().offlineUuid(), found.get().username()));
            return CommandResult.ok("logout.success", found.get(), null);
        } catch (DatabaseException ex) {
            return CommandResult.fail("error.database");
        }
    }

    public Optional<SessionRecord> session(String username) {
        return repository.findByUsername(username).flatMap(account -> repository.findSession(account.id()));
    }

    public boolean isCrackedHostname(String hostname) {
        if (hostname == null || hostname.isBlank()) {
            return false;
        }
        String host = hostname.toLowerCase(Locale.ROOT);
        int colon = host.indexOf(':');
        if (colon >= 0) {
            host = host.substring(0, colon);
        }
        String cracked = config().crackedHostname().toLowerCase(Locale.ROOT);
        return host.equals(cracked) || host.endsWith("." + cracked);
    }

    public UUID identity(AccountRecord account, boolean onlineMode) {
        if (onlineMode && account.premiumUuid() != null) {
            return account.premiumUuid();
        }
        return account.offlineUuid() != null ? account.offlineUuid() : OfflineUuids.fromUsername(account.username());
    }

    /**
     * UUID Velocity assigns to an offline-mode connection. After a cracked
     * rename this is the original stored UUID, not the vanilla UUID of the new
     * or old username.
     */
    public UUID offlineIdentity(String username) {
        return repository.resolveOfflineIdentity(username);
    }

    private AuthOutcome authenticatePremium(AccountRecord account, boolean firstJoin) {
        events.publish(new RiveAuthPremiumLoginEvent(account.premiumUuid(), account.username(), account.premiumUuid(), firstJoin));
        events.publish(new RiveAuthLoginEvent(account.premiumUuid(), account.username(), AccountType.PREMIUM, false));
        return AuthOutcome.authenticated(account, null, "premium.success");
    }

    private AuthOutcome conflict(String username, UUID premiumUuid, AccountRecord cracked) {
        if (config().logConflicts()) {
            repository.recordConflict(username, cracked.id(), premiumUuid, username);
        }
        events.publish(new RiveAuthOwnershipConflictEvent(premiumUuid, username, premiumUuid, cracked.id()));
        return AuthOutcome.conflict(cracked);
    }

    private Instant startSession(AccountRecord account, String ip) {
        if (!config().sessionsEnabled() || !config().sessionPersistAcrossRestarts()) {
            Instant expires = Instant.now().plusSeconds(config().sessionDurationSeconds());
            if (config().sessionsEnabled()) {
                repository.saveSession(account.id(), ip, Instant.now(), expires);
            }
            return expires;
        }
        Instant now = Instant.now();
        Instant expires = now.plusSeconds(config().sessionDurationSeconds());
        repository.saveSession(account.id(), ip, now, expires);
        return expires;
    }

    private static String policyKey(PasswordPolicy.Result result) {
        return switch (result) {
            case MISMATCH -> "password.mismatch";
            case TOO_SHORT -> "password.too-short";
            case TOO_LONG -> "password.too-long";
            case COMMON -> "password.common";
            case COMPLEXITY -> "password.complexity";
            default -> "password.invalid";
        };
    }

    public record CommandResult(boolean success, String messageKey, AccountRecord account, Instant sessionExpiresAt) {
        static CommandResult ok(String key, AccountRecord account, Instant expires) {
            return new CommandResult(true, key, account, expires);
        }

        static CommandResult fail(String key) {
            return new CommandResult(false, key, null, null);
        }
    }
}
