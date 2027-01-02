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
import me.ritanium.riveauth.database.model.AccountRecord;
import me.ritanium.riveauth.network.DisplayLookups;
import me.ritanium.riveauth.network.DisplayNameStatus;
import me.ritanium.riveauth.util.DisplayNameIdentity;
import me.ritanium.riveauth.util.DisplayNameStore;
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
import me.ritanium.riveauth.velocity.auth.PendingAuth;
import me.ritanium.riveauth.velocity.command.AdminCommands;
import me.ritanium.riveauth.velocity.command.PlayerAuthCommands;
import me.ritanium.riveauth.velocity.listener.CommandVisibilityListener;
import me.ritanium.riveauth.velocity.listener.ConnectionListener;
import me.ritanium.riveauth.velocity.listener.FailClosedLoginListener;
import me.ritanium.riveauth.velocity.listener.RestrictionListener;
import me.ritanium.riveauth.velocity.network.BackendMessenger;
import me.ritanium.riveauth.velocity.service.Slf4jLogger;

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
    private final DisplayNameStore displayNames = new DisplayNameStore();
    private final DisplayLookups displayLookups = new DisplayLookups();

    private AuthRuntime runtime;
    private BackendMessenger messenger;
    private ConnectionListener connections;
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
            ConnectionListener connections = new ConnectionListener(this);
            this.connections = connections;
            proxy.getEventManager().register(this, connections);
            proxy.getEventManager().register(this, new RestrictionListener(this));
            proxy.getEventManager().register(this, new CommandVisibilityListener(this));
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
        pending.remove(id);
        displayNames.forgetConnection(id);
        if (connections != null) {
            connections.clearChallenge(id);
        }
    }

    public void ensureLoginChallenge(Player player) {
        if (connections != null) {
            connections.ensureLoginChallenge(player);
        }
    }

    public void beginAuthWait(Player player) {
        if (connections != null) {
            connections.beginAuthWait(player);
        }
    }

    public void stopLoginChallenge(Player player) {
        if (connections != null) {
            connections.stopLoginChallenge(player);
        }
    }

    public void announceJoin(Player player) {
        if (connections != null) {
            connections.announceJoin(player);
        }
    }

    public void rememberDisplayName(UUID id, String username, String displayName) {
        displayNames.remember(id, username, displayName);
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
            displayNames.markResolved(username);
        }
        return accepted;
    }

    public void rememberSubjectDisplayName(String username, String displayName) {
        displayNames.rememberSubject(username, displayName);
        if (username != null && !username.isBlank() && displayName != null && !displayName.isBlank()) {
            proxy.getPlayer(username).ifPresent(player ->
                    displayNames.remember(player.getUniqueId(), username, displayName));
        }
    }

    public String displayName(String username) {
        return displayNames.displayName(username, onlineId(username));
    }

    public String displayNameForReply(String username) {
        return displayNames.forReply(username, onlineId(username));
    }

    public boolean displayNameReady(String username) {
        return displayNames.ready(username, onlineId(username));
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
                .delay(DisplayNameWait.LOOKUP_TIMEOUT)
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

    private UUID onlineId(String username) {
        if (username == null || username.isBlank()) {
            return null;
        }
        return proxy.getPlayer(username).map(Player::getUniqueId).orElse(null);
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

    private List<Player> lookupConnections() {
        Map<String, Player> byServer = new LinkedHashMap<>();
        for (Player player : proxy.getAllPlayers()) {
            player.getCurrentServer().ifPresent(connection ->
                    byServer.putIfAbsent(connection.getServerInfo().getName(), player));
        }
        return new ArrayList<>(byServer.values());
    }
}
