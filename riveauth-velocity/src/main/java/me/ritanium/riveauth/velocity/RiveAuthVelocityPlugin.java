package me.ritanium.riveauth.velocity;

import com.google.inject.Inject;
import com.velocitypowered.api.command.CommandManager;
import com.velocitypowered.api.command.CommandMeta;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.ProxyServer;
import me.ritanium.riveauth.RiveAuthVersion;
import me.ritanium.riveauth.auth.AuthRuntime;
import org.slf4j.Logger;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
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
    private final Map<String, PendingLookup> pendingLookups = new ConcurrentHashMap<>();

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
            rememberSubjectDisplayName(username, displayName);
        }
    }

    public void rememberSubjectDisplayName(String username, String displayName) {
        if (username == null || username.isBlank() || displayName == null || displayName.isBlank()) {
            return;
        }
        String key = username.toLowerCase(java.util.Locale.ROOT);
        String existing = subjectDisplayNames.get(key);
        if (me.ritanium.riveauth.util.DisplayNames.hasPrefix(displayName, username)
                || !me.ritanium.riveauth.util.DisplayNames.hasPrefix(existing, username)) {
            subjectDisplayNames.put(key, displayName);
        }
        proxy.getPlayer(username).ifPresent(player -> {
            String current = displayNames.get(player.getUniqueId());
            if (me.ritanium.riveauth.util.DisplayNames.hasPrefix(displayName, username)
                    || !me.ritanium.riveauth.util.DisplayNames.hasPrefix(current, username)) {
                displayNames.put(player.getUniqueId(), displayName);
                displayNameIndex.put(key, player.getUniqueId());
            }
        });
        completeLookup(key, displayName);
    }

    public String displayName(String username) {
        return resolveDisplayName(username, List.of(), null);
    }

    public String resolveDisplayName(
            String username,
            List<UUID> accountIds,
            com.velocitypowered.api.command.CommandSource requester
    ) {
        if (username == null || username.isBlank() || "CONSOLE".equals(username)) {
            return username == null ? "" : username;
        }
        String key = username.toLowerCase(java.util.Locale.ROOT);
        String cached = cachedPrefixedDisplayName(key, username);
        if (cached != null) {
            return cached;
        }
        List<UUID> targetIds = lookupIds(username, accountIds);
        List<com.velocitypowered.api.proxy.Player> connections = lookupConnections(username, requester);
        if (!connections.isEmpty() && !targetIds.isEmpty() && messenger != null) {
            PendingLookup pending = new PendingLookup(username, connections.size() * targetIds.size());
            pendingLookups.put(key, pending);
            for (com.velocitypowered.api.proxy.Player connection : connections) {
                for (UUID targetId : targetIds) {
                    messenger.requestDisplayLookup(connection, targetId, username);
                }
            }
            try {
                String resolved = pending.future.get(2, java.util.concurrent.TimeUnit.SECONDS);
                if (me.ritanium.riveauth.util.DisplayNames.hasPrefix(resolved, username)) {
                    return resolved;
                }
            } catch (Exception ignored) {
                pendingLookups.remove(key, pending);
            }
        }
        String fallbackCache = cachedDisplayNameOrNull(key, username);
        return me.ritanium.riveauth.util.DisplayNames.preferPrefixed(fallbackCache, username);
    }

    private List<UUID> lookupIds(String username, List<UUID> accountIds) {
        Set<UUID> ids = new LinkedHashSet<>();
        proxy.getPlayer(username).ifPresent(player -> ids.add(player.getUniqueId()));
        UUID indexed = displayNameIndex.get(username.toLowerCase(java.util.Locale.ROOT));
        if (indexed != null) {
            ids.add(indexed);
        }
        if (accountIds != null) {
            for (UUID id : accountIds) {
                if (id != null) {
                    ids.add(id);
                }
            }
        }
        return List.copyOf(ids);
    }

    private String cachedPrefixedDisplayName(String key, String username) {
        String cached = cachedDisplayNameOrNull(key, username);
        return me.ritanium.riveauth.util.DisplayNames.hasPrefix(cached, username) ? cached : null;
    }

    private String cachedDisplayNameOrNull(String key, String username) {
        String subject = subjectDisplayNames.get(key);
        if (subject != null && !subject.isBlank()) {
            return subject;
        }
        UUID id = displayNameIndex.get(key);
        if (id == null) {
            id = proxy.getPlayer(username).map(player -> player.getUniqueId()).orElse(null);
        }
        if (id != null) {
            String cached = displayNames.get(id);
            if (cached != null && !cached.isBlank()) {
                return cached;
            }
        }
        return null;
    }

    private List<com.velocitypowered.api.proxy.Player> lookupConnections(
            String username,
            com.velocitypowered.api.command.CommandSource requester
    ) {
        Map<String, com.velocitypowered.api.proxy.Player> byServer = new java.util.LinkedHashMap<>();
        proxy.getPlayer(username)
                .filter(player -> player.getCurrentServer().isPresent())
                .ifPresent(player -> byServer.put(player.getCurrentServer().get().getServerInfo().getName(), player));
        if (requester instanceof com.velocitypowered.api.proxy.Player player
                && player.getCurrentServer().isPresent()) {
            byServer.putIfAbsent(player.getCurrentServer().get().getServerInfo().getName(), player);
        }
        for (com.velocitypowered.api.proxy.Player player : proxy.getAllPlayers()) {
            player.getCurrentServer().ifPresent(connection ->
                    byServer.putIfAbsent(connection.getServerInfo().getName(), player));
        }
        return new ArrayList<>(byServer.values());
    }

    private void completeLookup(String key, String displayName) {
        PendingLookup pending = pendingLookups.get(key);
        if (pending == null) {
            return;
        }
        if (me.ritanium.riveauth.util.DisplayNames.hasPrefix(displayName, pending.username)) {
            pendingLookups.remove(key, pending);
            pending.future.complete(displayName);
            return;
        }
        if (pending.remaining.decrementAndGet() <= 0) {
            pendingLookups.remove(key, pending);
            pending.future.complete(displayName);
        }
    }

    private static final class PendingLookup {
        private final String username;
        private final java.util.concurrent.CompletableFuture<String> future = new java.util.concurrent.CompletableFuture<>();
        private final java.util.concurrent.atomic.AtomicInteger remaining;

        private PendingLookup(String username, int expected) {
            this.username = username;
            this.remaining = new java.util.concurrent.atomic.AtomicInteger(Math.max(1, expected));
        }
    }
}
