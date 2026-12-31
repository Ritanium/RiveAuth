package me.ritanium.riveauth.auth;

import me.ritanium.riveauth.api.AccountType;
import me.ritanium.riveauth.api.RiveAuthAPI;
import me.ritanium.riveauth.api.event.AuthEventBus;
import me.ritanium.riveauth.config.ConfigService;
import me.ritanium.riveauth.database.AccountRecord;
import me.ritanium.riveauth.database.AccountRepository;
import me.ritanium.riveauth.database.Database;
import me.ritanium.riveauth.database.SessionRecord;
import me.ritanium.riveauth.log.RiveLogger;
import me.ritanium.riveauth.security.NetworkCrypto;
import me.ritanium.riveauth.security.PasswordHasher;
import me.ritanium.riveauth.security.PasswordPolicy;
import me.ritanium.riveauth.security.RateLimiter;

import java.nio.file.Path;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class AuthRuntime implements RiveAuthAPI, AutoCloseable {
    private final ConfigService configs;
    private final Database database;
    private final AccountRepository repository;
    private final AuthService auth;
    private final AuthEventBus events;
    private final NetworkCrypto crypto;
    private final RateLimiter hashLimiter;
    private final Map<UUID, LiveAuth> live = new ConcurrentHashMap<>();

    public AuthRuntime(Path dataDirectory, RiveLogger logger) throws Exception {
        this.configs = new ConfigService(dataDirectory, logger);
        this.configs.load();
        this.database = new Database(configs.config(), dataDirectory, logger);
        this.repository = new AccountRepository(database);
        this.events = new AuthEventBus();
        PasswordHasher hasher = new PasswordHasher(
                configs.config().argonMemoryKb(),
                configs.config().argonIterations(),
                configs.config().argonParallelism()
        );
        this.auth = new AuthService(configs.config(), repository, hasher, new PasswordPolicy(configs.config()), events, logger);
        this.crypto = new NetworkCrypto(configs.config().sharedSecret());
        this.hashLimiter = new RateLimiter(20, 10_000);
    }

    public ConfigService configs() {
        return configs;
    }

    public AccountRepository repository() {
        return repository;
    }

    public AuthService auth() {
        return auth;
    }

    public AuthEventBus events() {
        return events;
    }

    public NetworkCrypto crypto() {
        return crypto;
    }

    public Database database() {
        return database;
    }

    public RateLimiter hashLimiter() {
        return hashLimiter;
    }

    public void markLive(UUID playerId, LiveAuth state) {
        live.put(playerId, state);
    }

    public void clearLive(UUID playerId) {
        live.remove(playerId);
    }

    public Optional<LiveAuth> live(UUID playerId) {
        return Optional.ofNullable(live.get(playerId));
    }

    @Override
    public boolean isAuthenticated(UUID player) {
        LiveAuth state = live.get(player);
        return state != null && state.authenticated();
    }

    @Override
    public Optional<AccountType> getAccountType(UUID player) {
        LiveAuth state = live.get(player);
        if (state != null && state.accountType() != null) {
            return Optional.of(state.accountType());
        }
        return repository.findByAnyUuid(player).map(AccountRecord::type);
    }

    @Override
    public boolean hasValidSession(UUID player) {
        Optional<AccountRecord> account = repository.findByAnyUuid(player);
        if (account.isEmpty() || account.get().premium()) {
            return false;
        }
        return repository.findSession(account.get().id())
                .filter(session -> !session.expired(Instant.now()))
                .isPresent();
    }

    @Override
    public boolean isPremiumProtected(String username) {
        return repository.isReserved(username);
    }

    @Override
    public Optional<Instant> getSessionExpiration(UUID player) {
        Optional<AccountRecord> account = repository.findByAnyUuid(player);
        if (account.isEmpty()) {
            return Optional.empty();
        }
        return repository.findSession(account.get().id()).map(SessionRecord::expiresAt);
    }

    @Override
    public void close() {
        database.close();
    }

    public record LiveAuth(boolean authenticated, boolean registered, AccountType accountType, String username, String ip) {
    }
}
