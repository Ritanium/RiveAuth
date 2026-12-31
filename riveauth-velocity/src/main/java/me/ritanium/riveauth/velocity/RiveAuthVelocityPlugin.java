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
        for (String name : new String[]{"login", "l", "register", "reg", "changepassword", "changepass", "logout", "session", "authhelp"}) {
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
    }
}
