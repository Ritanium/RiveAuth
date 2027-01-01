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
import java.util.Map;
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
    private final Map<String, java.util.concurrent.CompletableFuture<String>> pendingLookups = new ConcurrentHashMap<>();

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
            subjectDisplayNames.put(key, displayName);
            completeLookup(key, displayName);
        }
    }

    public void rememberSubjectDisplayName(String username, String displayName) {
        if (username == null || username.isBlank() || displayName == null || displayName.isBlank()) {
            return;
        }
        String key = username.toLowerCase(java.util.Locale.ROOT);
        subjectDisplayNames.put(key, displayName);
        proxy.getPlayer(username).ifPresent(player -> {
            displayNames.put(player.getUniqueId(), displayName);
            displayNameIndex.put(key, player.getUniqueId());
        });
        completeLookup(key, displayName);
    }

    public String displayName(String username) {
        return resolveDisplayName(username, null, null);
    }

    public String resolveDisplayName(String username, UUID accountId, com.velocitypowered.api.command.CommandSource requester) {
        if (username == null || username.isBlank() || "CONSOLE".equals(username)) {
            return username == null ? "" : username;
        }
        String key = username.toLowerCase(java.util.Locale.ROOT);
        String cached = cachedDisplayNameOrNull(key, username);
        if (cached != null) {
            return cached;
        }
        UUID targetId = accountId;
        if (targetId == null) {
            targetId = displayNameIndex.get(key);
        }
        if (targetId == null) {
            targetId = proxy.getPlayer(username).map(player -> player.getUniqueId()).orElse(null);
        }
        com.velocitypowered.api.proxy.Player connection = lookupConnection(username, requester);
        if (connection != null && targetId != null && messenger != null) {
            java.util.concurrent.CompletableFuture<String> pending = new java.util.concurrent.CompletableFuture<>();
            pendingLookups.put(key, pending);
            messenger.requestDisplayLookup(connection, targetId, username);
            try {
                String resolved = pending.get(750, java.util.concurrent.TimeUnit.MILLISECONDS);
                if (resolved != null && !resolved.isBlank()) {
                    return resolved;
                }
            } catch (Exception ignored) {
                pendingLookups.remove(key, pending);
            }
        }
        return me.ritanium.riveauth.util.DisplayNames.fallback(username);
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

    private com.velocitypowered.api.proxy.Player lookupConnection(
            String username,
            com.velocitypowered.api.command.CommandSource requester
    ) {
        if (requester instanceof com.velocitypowered.api.proxy.Player player
                && player.getCurrentServer().isPresent()) {
            return player;
        }
        return proxy.getPlayer(username)
                .filter(player -> player.getCurrentServer().isPresent())
                .orElseGet(() -> proxy.getAllPlayers().stream()
                        .filter(player -> player.getCurrentServer().isPresent())
                        .findFirst()
                        .orElse(null));
    }

    private void completeLookup(String key, String displayName) {
        java.util.concurrent.CompletableFuture<String> pending = pendingLookups.remove(key);
        if (pending != null) {
            pending.complete(displayName);
        }
    }
}
