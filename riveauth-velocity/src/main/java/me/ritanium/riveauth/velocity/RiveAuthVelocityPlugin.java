package me.ritanium.riveauth.velocity;

import com.google.inject.Inject;
import com.velocitypowered.api.command.CommandManager;
import com.velocitypowered.api.command.CommandMeta;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import me.ritanium.riveauth.RiveAuthVersion;
import me.ritanium.riveauth.auth.AuthRuntime;
import me.ritanium.riveauth.database.AccountRecord;
import me.ritanium.riveauth.network.DisplayLookups;
import me.ritanium.riveauth.network.DisplayNameStatus;
import me.ritanium.riveauth.util.DisplayNameIdentity;
import me.ritanium.riveauth.util.DisplayNameWait;
import me.ritanium.riveauth.util.DisplayNames;
import org.slf4j.Logger;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Plugin(
        id = "riveauth",
        name = "RiveAuth",
        version = RiveAuthVersion.VERSION,
        description = "Premium and cracked authentication for Velocity networks",
        authors = {RiveAuthVersion.AUTHOR}
)
public final class RiveAuthVelocityPlugin {
    private final ProxyServer proxy;
    private final Logger slf4j;
    private final Path dataDirectory;
    private final Slf4jLogger logger;
    private final Map<UUID, PendingAuth> pending = new ConcurrentHashMap<>();
    private final Map<UUID, String> displayNames = new ConcurrentHashMap<>();
    private final Map<String, UUID> displayNameIndex = new ConcurrentHashMap<>();
    private final Map<String, String> subjectDisplayNames = new ConcurrentHashMap<>();
    private final Map<String, Boolean> resolvedDisplayNames = new ConcurrentHashMap<>();
    private final DisplayLookups displayLookups = new DisplayLookups();

    private AuthRuntime runtime;
    private BackendMessenger messenger;
    private final ExecutorService async = Executors.newFixedThreadPool(4, runnable -> {
        Thread thread = new Thread(runnable, "riveauth-async");
        thread.setDaemon(true);
        return thread;
    });

    @Inject
    public RiveAuthVelocityPlugin(ProxyServer proxy, Logger logger, @DataDirectory Path dataDirectory) {
        this.proxy = proxy;
        this.slf4j = logger;
        this.dataDirectory = dataDirectory;
        this.logger = new Slf4jLogger(logger, false);
    }

    @Subscribe
    public void onInit(ProxyInitializeEvent event) {
        try {
            this.runtime = new AuthRuntime(dataDirectory, logger);
            this.messenger = new BackendMessenger(this);
            proxy.getChannelRegistrar().register(BackendMessenger.CHANNEL);
            proxy.getEventManager().register(this, new ConnectionListener(this));
            proxy.getEventManager().register(this, new RestrictionListener(this));
            registerCommands();
            runtime.events().subscribe(authEvent -> logger.debug(authEvent.getClass().getSimpleName()
                    + " " + authEvent.username()));
            logger.info("RiveAuth " + RiveAuthVersion.VERSION + " enabled on Velocity");
            logger.info("Cracked players must join through hostname " + runtime.configs().config().crackedHostname());
        } catch (Exception ex) {
            logger.error("RiveAuth failed to start; refusing to authenticate players", ex);
            proxy.getEventManager().register(this, new FailClosedLoginListener());
        }
    }

    @Subscribe
    public void onShutdown(ProxyShutdownEvent event) {
        if (runtime != null) {
            runtime.close();
        }
        async.shutdownNow();
    }

    public void runAsync(Runnable task) {
        async.execute(task);
    }

    private void registerCommands() {
        CommandManager commands = proxy.getCommandManager();
        for (String name : new String[]{"login", "l", "register", "reg", "changepassword", "changepass", "logout", "session"}) {
            CommandMeta meta = commands.metaBuilder(name).plugin(this).build();
            commands.register(meta, new PlayerAuthCommands(this, name));
        }
        CommandMeta admin = commands.metaBuilder("riveauth").aliases("ra", "rauth").plugin(this).build();
        commands.register(admin, new AdminCommands(this));
    }

    public ProxyServer proxy() {
        return proxy;
    }

    public AuthRuntime runtime() {
        return runtime;
    }

    public Slf4jLogger logger() {
        return logger;
    }

    public BackendMessenger messenger() {
        return messenger;
    }

    public PendingAuth pending(UUID id) {
        return pending.get(id);
    }

    public void putPending(PendingAuth auth) {
        pending.put(auth.playerId(), auth);
    }

    public void removePending(UUID id) {
        PendingAuth removed = pending.remove(id);
        displayNames.remove(id);
        if (removed != null) {
            String key = removed.username().toLowerCase(java.util.Locale.ROOT);
            displayNameIndex.remove(key);
            subjectDisplayNames.remove(key);
            resolvedDisplayNames.remove(key);
        } else {
            displayNameIndex.values().removeIf(id::equals);
        }
    }

    public void rememberDisplayName(UUID id, String username, String displayName) {
        if (id == null || displayName == null || displayName.isBlank()) {
            return;
        }
        displayNames.put(id, displayName);
        if (username != null && !username.isBlank()) {
            String key = username.toLowerCase(java.util.Locale.ROOT);
            displayNameIndex.put(key, id);
            subjectDisplayNames.put(key, displayName);
            resolvedDisplayNames.put(key, Boolean.TRUE);
        }
    }

    public boolean completeDisplayLookup(
            UUID requestId,
            UUID connectionId,
            String username,
            String displayName,
            byte status
    ) {
        boolean accepted = displayLookups.complete(requestId, connectionId, username, displayName, status);
        if (accepted && status == DisplayNameStatus.RESOLVED && username != null) {
            rememberSubjectDisplayName(username, DisplayNames.resolved(displayName, username));
            resolvedDisplayNames.put(username.toLowerCase(java.util.Locale.ROOT), Boolean.TRUE);
        }
        return accepted;
    }

    public void rememberSubjectDisplayName(String username, String displayName) {
        if (username == null || username.isBlank() || displayName == null || displayName.isBlank()) {
            return;
        }
        String key = username.toLowerCase(java.util.Locale.ROOT);
        subjectDisplayNames.put(key, displayName);
        resolvedDisplayNames.put(key, Boolean.TRUE);
        proxy.getPlayer(username).ifPresent(player -> {
            displayNames.put(player.getUniqueId(), displayName);
            displayNameIndex.put(key, player.getUniqueId());
        });
    }

    public String displayName(String username) {
        if (username == null || username.isBlank() || "CONSOLE".equals(username)) {
            return username == null ? "" : username;
        }
        String cached = cachedDisplayNameOrNull(username.toLowerCase(java.util.Locale.ROOT), username);
        return DisplayNames.resolved(cached, username);
    }

    public String displayNameForReply(String username) {
        if (username == null || username.isBlank() || "CONSOLE".equals(username)) {
            return username == null ? "" : username;
        }
        String key = username.toLowerCase(java.util.Locale.ROOT);
        String cached = cachedDisplayNameOrNull(key, username);
        if (DisplayNameWait.readyWithoutLookup(cached, username, resolvedDisplayNames.containsKey(key))) {
            return DisplayNameWait.cachedOrFallback(cached, username);
        }
        return DisplayNames.fallback(username);
    }

    public boolean displayNameReady(String username) {
        if (username == null || username.isBlank() || "CONSOLE".equals(username)) {
            return true;
        }
        String key = username.toLowerCase(java.util.Locale.ROOT);
        return DisplayNameWait.readyWithoutLookup(
                cachedDisplayNameOrNull(key, username),
                username,
                resolvedDisplayNames.containsKey(key)
        );
    }

    public CompletableFuture<String> resolveDisplayNameAsync(String username) {
        CompletableFuture<String> result = new CompletableFuture<>();
        if (username == null || username.isBlank() || "CONSOLE".equals(username)) {
            result.complete(username == null ? "" : username);
            return result;
        }
        if (displayNameReady(username)) {
            result.complete(displayNameForReply(username));
            return result;
        }
        proxy.getScheduler().buildTask(this, () -> result.complete(DisplayNames.fallback(username)))
                .delay(DisplayNameWait.SHORT_WAIT)
                .schedule();
        runAsync(() -> {
            try {
                startLookup(username).whenComplete((value, error) -> {
                    if (result.isDone()) {
                        return;
                    }
                    if (error != null || value == null || value.isBlank()) {
                        result.complete(DisplayNames.fallback(username));
                    } else {
                        result.complete(value);
                    }
                });
            } catch (Throwable ex) {
                logger.debug("Display name lookup failed for " + username);
                result.complete(DisplayNames.fallback(username));
            }
        });
        return result;
    }

    private CompletableFuture<String> startLookup(String username) {
        String fallback = DisplayNames.fallback(username);
        Optional<AccountRecord> account = Optional.empty();
        try {
            if (runtime != null) {
                account = runtime.repository().findByUsername(username);
            }
        } catch (RuntimeException ex) {
            logger.debug("Display name account lookup failed for " + username);
        }
        UUID onlineUuid = proxy.getPlayer(username).map(Player::getUniqueId).orElse(null);
        Optional<UUID> targetId = DisplayNameIdentity.persistentUuid(account.orElse(null), onlineUuid);
        List<Player> connections = lookupConnections();
        if (targetId.isEmpty() || connections.isEmpty() || messenger == null) {
            return CompletableFuture.completedFuture(fallback);
        }
        DisplayLookups.Pending lookup = displayLookups.begin(
                username, targetId.get(), connections.getFirst().getUniqueId(), connections.size());
        for (Player connection : connections) {
            lookup.expect(connection.getUniqueId());
            messenger.requestDisplayLookup(connection, lookup.requestId(), targetId.get(), username);
        }
        proxy.getScheduler().buildTask(this, () -> displayLookups.timeout(lookup.requestId(), fallback))
                .delay(DisplayNameWait.LOOKUP_TIMEOUT)
                .schedule();
        return lookup.future();
    }

    private String cachedDisplayNameOrNull(String key, String username) {
        String subject = subjectDisplayNames.get(key);
        if (subject != null && !subject.isBlank()) {
            return subject;
        }
        UUID id = displayNameIndex.get(key);
        if (id == null) {
            id = proxy.getPlayer(username).map(Player::getUniqueId).orElse(null);
        }
        if (id != null) {
            String cached = displayNames.get(id);
            if (cached != null && !cached.isBlank()) {
                return cached;
            }
        }
        return null;
    }

    private List<Player> lookupConnections() {
        Map<String, Player> byServer = new LinkedHashMap<>();
        for (Player player : proxy.getAllPlayers()) {
            player.getCurrentServer().ifPresent(connection ->
                    byServer.putIfAbsent(connection.getServerInfo().getName(), player));
        }
        return new ArrayList<>(byServer.values());
    }
}
