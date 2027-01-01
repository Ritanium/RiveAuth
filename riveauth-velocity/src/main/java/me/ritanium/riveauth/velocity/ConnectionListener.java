package me.ritanium.riveauth.velocity;

import com.velocitypowered.api.event.EventTask;
import com.velocitypowered.api.event.ResultedEvent;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.DisconnectEvent;
import com.velocitypowered.api.event.connection.LoginEvent;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.event.connection.PostLoginEvent;
import com.velocitypowered.api.event.connection.PreLoginEvent;
import com.velocitypowered.api.event.player.GameProfileRequestEvent;
import com.velocitypowered.api.event.player.ServerConnectedEvent;
import com.velocitypowered.api.event.player.ServerPreConnectEvent;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ServerConnection;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import com.velocitypowered.api.util.GameProfile;
import me.ritanium.riveauth.api.event.RiveAuthOwnershipConflictEvent;
import me.ritanium.riveauth.auth.AuthOutcome;
import me.ritanium.riveauth.auth.AuthRuntime;
import me.ritanium.riveauth.auth.PreLoginDecision;
import me.ritanium.riveauth.network.DisplayNamePayload;
import me.ritanium.riveauth.network.MessageTypes;
import me.ritanium.riveauth.security.NetworkCrypto;
import me.ritanium.riveauth.util.IpAddresses;
import me.ritanium.riveauth.util.OfflineUuids;
import net.kyori.adventure.text.Component;

import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public final class ConnectionListener {
    private final RiveAuthVelocityPlugin plugin;
    private final Map<String, AuthOutcome> loginOutcomes = new ConcurrentHashMap<>();

    public ConnectionListener(RiveAuthVelocityPlugin plugin) {
        this.plugin = plugin;
    }

    @Subscribe
    public EventTask onPreLogin(PreLoginEvent event) {
        return EventTask.async(() -> {
            String ip = IpAddresses.stringify(event.getConnection().getRemoteAddress());
            String hostname = hostname(event.getConnection().getVirtualHost(), event.getConnection().getRawVirtualHost());
            PreLoginDecision decision = plugin.runtime().auth().decidePreLogin(
                    event.getUsername(), hostname, ip, event.getUniqueId());
            switch (decision.mode()) {
                case DENY -> event.setResult(PreLoginEvent.PreLoginComponentResult.denied(kick(decision.messageKey(), event.getUsername())));
                case FORCE_OFFLINE -> event.setResult(PreLoginEvent.PreLoginComponentResult.forceOfflineMode());
                case FORCE_ONLINE -> event.setResult(PreLoginEvent.PreLoginComponentResult.forceOnlineMode());
            }
        });
    }

    @Subscribe
    public void onGameProfile(GameProfileRequestEvent event) {
        if (!event.isOnlineMode()) {
            GameProfile profile = event.getGameProfile();
            event.setGameProfile(profile.withId(OfflineUuids.fromUsername(event.getUsername())));
        }
    }

    @Subscribe
    public EventTask onLogin(LoginEvent event) {
        return EventTask.async(() -> {
            Player player = event.getPlayer();
            String ip = IpAddresses.stringify(player.getRemoteAddress());
            AuthOutcome outcome;
            if (player.isOnlineMode()) {
                outcome = plugin.runtime().auth().completePremiumLogin(player.getUsername(), player.getUniqueId(), ip);
            } else {
                // Failed premium authentication never reaches this branch as a cracked fallback.
                outcome = plugin.runtime().auth().completeOfflineLogin(player.getUsername(), ip);
            }
            loginOutcomes.put(player.getUniqueId().toString(), outcome);
            if (outcome.status() == AuthOutcome.Status.DENIED
                    || outcome.status() == AuthOutcome.Status.CONFLICT
                    || outcome.status() == AuthOutcome.Status.DATABASE_FAILURE) {
                event.setResult(ResultedEvent.ComponentResult.denied(kick(outcome.messageKey(), player.getUsername())));
                if (outcome.status() == AuthOutcome.Status.CONFLICT && plugin.runtime().configs().config().notifyAdministrators()) {
                    notifyConflict(player.getUsername());
                }
            }
        });
    }

    @Subscribe
    public void onPostLogin(PostLoginEvent event) {
        Player player = event.getPlayer();
        AuthOutcome outcome = loginOutcomes.remove(player.getUniqueId().toString());
        if (outcome == null) {
            player.disconnect(kick("error.database", player.getUsername()));
            return;
        }
        String ip = IpAddresses.stringify(player.getRemoteAddress());
        PendingAuth pending = new PendingAuth(player.getUniqueId(), player.getUsername(), ip, outcome);
        plugin.putPending(pending);
        plugin.runtime().markLive(player.getUniqueId(), new AuthRuntime.LiveAuth(
                outcome.authenticated(),
                outcome.account() != null,
                outcome.accountType(),
                player.getUsername(),
                ip
        ));
        if (!outcome.authenticated()) {
            player.sendMessage(plugin.runtime().configs().messages().component(
                    outcome.messageKey(),
                    MessageSupport.placeholders(plugin, player.getUsername(), null, null)
            ));
            scheduleTimeout(player);
            scheduleReminders(player);
        } else {
            player.sendMessage(plugin.runtime().configs().messages().component(
                    outcome.messageKey(),
                    MessageSupport.placeholders(plugin, player.getUsername(), null, null)
            ));
            if (outcome.accountType() == me.ritanium.riveauth.api.AccountType.PREMIUM) {
                pending.setHoldOnAuth(true);
                schedulePremiumTransfer(player);
            }
        }
    }

    @Subscribe
    public void onServerPreConnect(ServerPreConnectEvent event) {
        Player player = event.getPlayer();
        PendingAuth pending = plugin.pending(player.getUniqueId());
        if (pending == null) {
            event.setResult(ServerPreConnectEvent.ServerResult.denied());
            return;
        }
        String authServer = plugin.runtime().configs().config().authServer();
        if (!pending.authenticated() || pending.holdOnAuth()) {
            Optional<RegisteredServer> auth = plugin.proxy().getServer(authServer);
            if (auth.isEmpty()) {
                player.disconnect(kick("error.database", player.getUsername()));
                event.setResult(ServerPreConnectEvent.ServerResult.denied());
                return;
            }
            event.setResult(ServerPreConnectEvent.ServerResult.allowed(auth.get()));
            return;
        }
        if (event.getPreviousServer() == null) {
            String destination = plugin.runtime().configs().config().defaultServer();
            if (plugin.runtime().configs().config().returnToPreviousServer() && pending.lastServer() != null) {
                destination = pending.lastServer();
            }
            Optional<RegisteredServer> target = plugin.proxy().getServer(destination);
            if (target.isPresent()) {
                event.setResult(ServerPreConnectEvent.ServerResult.allowed(target.get()));
            }
        } else if (plugin.runtime().configs().config().restrictServerSwitching() && !pending.authenticated()) {
            event.setResult(ServerPreConnectEvent.ServerResult.denied());
        }
    }

    @Subscribe
    public void onServerConnected(ServerConnectedEvent event) {
        Player player = event.getPlayer();
        PendingAuth pending = plugin.pending(player.getUniqueId());
        if (pending != null && pending.authenticated()) {
            String name = event.getServer().getServerInfo().getName();
            if (!name.equalsIgnoreCase(plugin.runtime().configs().config().authServer())) {
                pending.setLastServer(name);
            }
        }
        plugin.messenger().sendAuthState(player);
        plugin.messenger().requestDisplayName(player);
        if (pending != null && pending.authenticated()
                && event.getPreviousServer().isPresent()
                && event.getPreviousServer().get().getServerInfo().getName()
                .equalsIgnoreCase(plugin.runtime().configs().config().authServer())) {
            plugin.messenger().sendSpawnCommand(player, "afterauth");
        }
    }

    @Subscribe
    public void onDisconnect(DisconnectEvent event) {
        Player player = event.getPlayer();
        plugin.removePending(player.getUniqueId());
        plugin.runtime().clearLive(player.getUniqueId());
        loginOutcomes.remove(player.getUniqueId().toString());
    }

    @Subscribe
    public void onPluginMessage(PluginMessageEvent event) {
        if (!BackendMessenger.CHANNEL.equals(event.getIdentifier())) {
            return;
        }
        event.setResult(PluginMessageEvent.ForwardResult.handled());
        if (!(event.getSource() instanceof ServerConnection backend)) {
            plugin.logger().warn("Rejected client-supplied RiveAuth plugin message");
            return;
        }
        Player player = backend.getPlayer();
        NetworkCrypto.VerifiedMessage verified = plugin.runtime().crypto().verify(event.getData(), player.getUniqueId());
        if (!verified.valid()) {
            plugin.logger().warn("Rejected backend authentication message: " + verified.reason());
            return;
        }
        if (verified.type() == MessageTypes.AUTH_REQUEST || verified.type() == MessageTypes.AUTH_CONFIRM) {
            plugin.messenger().sendAuthState(player);
            plugin.messenger().requestDisplayName(player);
        } else if (verified.type() == MessageTypes.DISPLAY_NAME) {
            String displayName = DisplayNamePayload.decode(verified.payload());
            if (!displayName.isBlank()) {
                plugin.rememberDisplayName(player.getUniqueId(), player.getUsername(), displayName);
            }
        } else if (verified.type() == MessageTypes.DISPLAY_SUBJECT) {
            DisplayNamePayload.Subject subject = DisplayNamePayload.decodeSubject(verified.payload());
            if (subject != null && !subject.displayName().isBlank()) {
                plugin.rememberSubjectDisplayName(subject.username(), subject.displayName());
            }
        }
    }

    private void schedulePremiumTransfer(Player player) {
        int hold = Math.max(0, plugin.runtime().configs().config().premiumHoldSeconds());
        plugin.proxy().getScheduler().buildTask(plugin, () -> {
            PendingAuth pending = plugin.pending(player.getUniqueId());
            if (pending == null || !pending.authenticated() || !player.isActive()) {
                return;
            }
            pending.setHoldOnAuth(false);
            String destination = plugin.runtime().configs().config().defaultServer();
            if (plugin.runtime().configs().config().returnToPreviousServer() && pending.lastServer() != null) {
                destination = pending.lastServer();
            }
            plugin.proxy().getServer(destination)
                    .ifPresent(server -> player.createConnectionRequest(server).fireAndForget());
        }).delay(Duration.ofSeconds(hold)).schedule();
    }

    private void scheduleTimeout(Player player) {
        int timeout = plugin.runtime().configs().config().authTimeoutSeconds();
        plugin.proxy().getScheduler().buildTask(plugin, () -> {
            PendingAuth pending = plugin.pending(player.getUniqueId());
            if (pending != null && !pending.authenticated() && player.isActive()) {
                player.disconnect(kick("timeout.kick", player.getUsername()));
            }
        }).delay(Duration.ofSeconds(timeout)).schedule();
    }

    private void scheduleReminders(Player player) {
        int interval = Math.max(3, plugin.runtime().configs().config().reminderIntervalSeconds());
        plugin.proxy().getScheduler().buildTask(plugin, task -> {
            PendingAuth pending = plugin.pending(player.getUniqueId());
            if (pending == null || pending.authenticated() || !player.isActive()) {
                task.cancel();
                return;
            }
            String key = pending.outcome().status() == AuthOutcome.Status.NEED_REGISTER ? "register.reminder" : "login.reminder";
            player.sendMessage(plugin.runtime().configs().messages().component(
                    key, MessageSupport.placeholders(plugin, player.getUsername(), null, null)));
        }).repeat(Duration.ofSeconds(interval)).schedule();
    }

    private void notifyConflict(String username) {
        Component message = plugin.runtime().configs().messages().component(
                "conflict.notify",
                MessageSupport.placeholders(plugin, username, null, null)
        );
        plugin.proxy().getAllPlayers().stream()
                .filter(player -> player.hasPermission(Permissions.CONFLICT) || player.hasPermission(Permissions.ADMIN))
                .forEach(player -> player.sendMessage(message));
        plugin.logger().warn("Ownership conflict for username " + username);
    }

    private Component kick(String key, String username) {
        return plugin.runtime().configs().messages().kick(key, MessageSupport.placeholders(plugin, username, null, null));
    }

    private static String hostname(Optional<InetSocketAddress> virtualHost, Optional<String> raw) {
        if (virtualHost.isPresent() && virtualHost.get().getHostString() != null) {
            return virtualHost.get().getHostString();
        }
        return raw.orElse("");
    }
}
