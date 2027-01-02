package me.ritanium.riveauth.velocity.listener;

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
import com.velocitypowered.api.event.player.ServerPostConnectEvent;
import com.velocitypowered.api.event.player.ServerPreConnectEvent;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ServerConnection;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import com.velocitypowered.api.scheduler.ScheduledTask;
import com.velocitypowered.api.util.GameProfile;
import me.ritanium.riveauth.api.event.RiveAuthOwnershipConflictEvent;
import me.ritanium.riveauth.auth.challenge.AuthChallenge;
import me.ritanium.riveauth.auth.model.AuthOutcome;
import me.ritanium.riveauth.auth.AuthRuntime;
import me.ritanium.riveauth.auth.session.JoinPresentation;
import me.ritanium.riveauth.auth.challenge.LoginChallenge;
import me.ritanium.riveauth.auth.model.PreLoginDecision;
import me.ritanium.riveauth.auth.session.SessionHold;
import me.ritanium.riveauth.network.DisplayNamePayload;
import me.ritanium.riveauth.network.MessageTypes;
import me.ritanium.riveauth.security.NetworkCrypto;
import me.ritanium.riveauth.database.DatabaseException;
import me.ritanium.riveauth.util.IpAddresses;
import me.ritanium.riveauth.util.OfflineUuids;
import me.ritanium.riveauth.util.Usernames;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;

import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import me.ritanium.riveauth.api.AccountType;
import me.ritanium.riveauth.database.Database;
import me.ritanium.riveauth.network.DisplayNameStatus;
import me.ritanium.riveauth.util.DisplayNames;
import me.ritanium.riveauth.velocity.RiveAuthVelocityPlugin;
import me.ritanium.riveauth.velocity.auth.PendingAuth;
import me.ritanium.riveauth.velocity.command.Permissions;
import me.ritanium.riveauth.velocity.network.BackendMessenger;
import me.ritanium.riveauth.velocity.service.MessageSupport;

public final class ConnectionListener {
    private final RiveAuthVelocityPlugin plugin;
    private final Map<String, AuthOutcome> loginOutcomes = new ConcurrentHashMap<>();
    private final Map<String, UUID> offlineIdentities = new ConcurrentHashMap<>();
    private final Map<UUID, LoginChallenge> challenges = new ConcurrentHashMap<>();
    private final Map<UUID, ScheduledTask> reminderTasks = new ConcurrentHashMap<>();
    private final Map<UUID, ScheduledTask> timeoutTasks = new ConcurrentHashMap<>();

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
                case FORCE_OFFLINE -> {
                    try {
                        offlineIdentities.put(Usernames.normalize(event.getUsername()),
                                plugin.runtime().auth().offlineIdentity(event.getUsername()));
                        event.setResult(PreLoginEvent.PreLoginComponentResult.forceOfflineMode());
                    } catch (DatabaseException ex) {
                        plugin.logger().error("Database unavailable while assigning an offline UUID", ex);
                        event.setResult(PreLoginEvent.PreLoginComponentResult.denied(kick("error.database", event.getUsername())));
                    }
                }
                case FORCE_ONLINE -> event.setResult(PreLoginEvent.PreLoginComponentResult.forceOnlineMode());
            }
        });
    }

    @Subscribe
    public void onGameProfile(GameProfileRequestEvent event) {
        if (!event.isOnlineMode()) {
            GameProfile profile = event.getGameProfile();
            UUID identity = offlineIdentities.get(Usernames.normalize(event.getUsername()));
            if (identity == null) {
                try {
                    identity = plugin.runtime().auth().offlineIdentity(event.getUsername());
                } catch (DatabaseException ex) {
                    plugin.logger().error("Database unavailable while assigning an offline UUID", ex);
                    identity = OfflineUuids.unique();
                }
            }
            event.setGameProfile(profile.withId(identity));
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
            if (!player.isOnlineMode() && outcome.account() != null
                    && outcome.account().offlineUuid() != null
                    && !player.getUniqueId().equals(outcome.account().offlineUuid())) {
                event.setResult(ResultedEvent.ComponentResult.denied(kick("error.database", player.getUsername())));
                return;
            }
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
        if (JoinPresentation.announceUnauthenticatedOnPostLogin(outcome.authenticated())) {
            // Join chat waits until the auth backend is connected. Post-login
            // messages can be dropped, and getCurrentServer() is still empty.
            challenge(player.getUniqueId()).onJoin(false, false);
            scheduleTimeout(player);
        } else {
            if (dedicatedAuthServer()) {
                pending.setRestrictUntilLeave(true);
            }
            if (outcome.accountType() == me.ritanium.riveauth.api.AccountType.PREMIUM
                    || SessionHold.holdOnAuth(outcome)) {
                pending.setHoldOnAuth(true);
                scheduleHoldTransfer(player);
            }
            if (!SessionHold.silentTransfer(outcome)) {
                player.getCurrentServer().ifPresent(server -> announceJoin(
                        player,
                        LoginChallenge.joiningAuthServer(
                                server.getServerInfo().getName(),
                                plugin.runtime().configs().config().authServer())));
            } else {
                pending.markJoinAnnounced();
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
        if (!pending.authenticated() || pending.holdOnAuth() || pending.mustChangePassword()) {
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
                pending.setRestrictUntilLeave(false);
                pending.setHoldOnAuth(false);
            }
        }
        plugin.messenger().sendAuthState(player);
        plugin.messenger().requestDisplayName(player);
        boolean joiningAuth = LoginChallenge.joiningAuthServer(
                event.getServer().getServerInfo().getName(),
                plugin.runtime().configs().config().authServer());
        if (pending == null || !SessionHold.silentTransfer(pending.outcome())) {
            announceJoin(player, joiningAuth);
        }
        if (pending != null && pending.authenticated()
                && event.getPreviousServer().isPresent()
                && event.getPreviousServer().get().getServerInfo().getName()
                .equalsIgnoreCase(plugin.runtime().configs().config().authServer())) {
            plugin.messenger().sendSpawnCommand(player, "afterauth");
        }
        if (pending != null && JoinPresentation.announceUnauthenticatedOnAuthJoin(pending.authenticated(), joiningAuth)) {
            ensureLoginChallenge(player, true, false);
        } else if (pending != null && !pending.authenticated()) {
            stopRemindersOnly(player);
        }
    }

    @Subscribe
    public void onServerPostConnect(ServerPostConnectEvent event) {
        Player player = event.getPlayer();
        PendingAuth pending = plugin.pending(player.getUniqueId());
        plugin.messenger().sendAuthState(player);
        plugin.messenger().requestDisplayName(player);
        if (pending == null || !SessionHold.silentTransfer(pending.outcome())) {
            announceJoin(player, onAuthServer(player));
        }
        if (pending != null && JoinPresentation.announceUnauthenticatedOnAuthJoin(pending.authenticated(), onAuthServer(player))) {
            ensureLoginChallenge(player, true, true);
        }
    }

    @Subscribe
    public void onDisconnect(DisconnectEvent event) {
        Player player = event.getPlayer();
        clearChallenge(player.getUniqueId());
        plugin.removePending(player.getUniqueId());
        plugin.runtime().clearLive(player.getUniqueId());
        loginOutcomes.remove(player.getUniqueId().toString());
        offlineIdentities.remove(Usernames.normalize(player.getUsername()));
        String username = player.getUsername();
        plugin.runAsync(() -> plugin.runtime().auth().recordLogoff(username));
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
        if (AuthChallenge.replyWithAuthState(verified.type())) {
            plugin.messenger().sendAuthState(player);
            plugin.messenger().requestDisplayName(player);
        } else if (verified.type() == MessageTypes.AUTH_CONFIRM) {
            plugin.messenger().requestDisplayName(player);
        } else if (verified.type() == MessageTypes.DISPLAY_NAME) {
            try {
                DisplayNamePayload.Name name = DisplayNamePayload.decodeName(verified.payload());
                if (name != null && name.status() == me.ritanium.riveauth.network.DisplayNameStatus.RESOLVED
                        && !name.displayName().isBlank()) {
                    plugin.rememberDisplayName(player.getUniqueId(), player.getUsername(), name.displayName());
                } else if (name != null) {
                    plugin.rememberDisplayName(
                            player.getUniqueId(),
                            player.getUsername(),
                            me.ritanium.riveauth.util.DisplayNames.fallback(player.getUsername())
                    );
                }
            } catch (RuntimeException ex) {
                plugin.logger().debug("Ignored display name update for " + player.getUsername());
            }
        } else if (verified.type() == MessageTypes.DISPLAY_SUBJECT) {
            try {
                DisplayNamePayload.Subject subject = DisplayNamePayload.decodeSubject(verified.payload());
                if (subject == null) {
                    return;
                }
                String displayName = subject.status() == me.ritanium.riveauth.network.DisplayNameStatus.RESOLVED
                        ? me.ritanium.riveauth.util.DisplayNames.resolved(subject.displayName(), subject.username())
                        : me.ritanium.riveauth.util.DisplayNames.fallback(subject.username());
                plugin.completeDisplayLookup(
                        subject.requestId(),
                        player.getUniqueId(),
                        subject.username(),
                        displayName,
                        subject.status()
                );
            } catch (RuntimeException ex) {
                plugin.logger().debug("Ignored display lookup response");
            }
        }
    }

    private boolean dedicatedAuthServer() {
        return JoinPresentation.dedicatedAuthServer(
                plugin.runtime().configs().config().authServer(),
                plugin.runtime().configs().config().defaultServer());
    }

    private void schedulePremiumTransfer(Player player) {
        scheduleHoldTransfer(player);
    }

    private void scheduleHoldTransfer(Player player) {
        PendingAuth current = plugin.pending(player.getUniqueId());
        int hold = current != null && SessionHold.holdOnAuth(current.outcome())
                ? SessionHold.holdSeconds(plugin.runtime().configs().config().sessionHoldSeconds())
                : Math.max(0, plugin.runtime().configs().config().premiumHoldSeconds());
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

    public void beginAuthWait(Player player) {
        PendingAuth pending = plugin.pending(player.getUniqueId());
        if (pending == null || pending.authenticated() || !player.isActive()) {
            return;
        }
        stopRemindersOnly(player);
        challenge(player.getUniqueId()).onLogout();
        scheduleTimeout(player);
        if (LoginChallenge.shouldSendReminders(false, onAuthServer(player))) {
            ensureLoginChallenge(player, true, true);
        }
    }

    public void ensureLoginChallenge(Player player) {
        ensureLoginChallenge(player, onAuthServer(player), true);
    }

    public void ensureLoginChallenge(Player player, boolean onAuthServer) {
        ensureLoginChallenge(player, onAuthServer, true);
    }

    public void ensureLoginChallenge(Player player, boolean onAuthServer, boolean sendPrompt) {
        PendingAuth pending = plugin.pending(player.getUniqueId());
        if (pending == null || pending.authenticated() || !player.isActive()) {
            return;
        }
        scheduleTimeout(player);
        if (!LoginChallenge.shouldSendReminders(false, onAuthServer)) {
            stopRemindersOnly(player);
            challenge(player.getUniqueId()).onLogout();
            return;
        }
        LoginChallenge challenge = challenge(player.getUniqueId());
        challenge.onAuthServer(false);
        boolean registered = JoinPresentation.registeredForPrompt(pending.outcome());
        if (sendPrompt && LoginChallenge.sendImmediateReminder(false, true, challenge.promptSent())) {
            sendAuthPrompt(player, registered, false);
            challenge.markPromptSent();
        }
        scheduleReminders(player, true);
    }

    public void stopLoginChallenge(Player player) {
        LoginChallenge challenge = challenges.get(player.getUniqueId());
        if (challenge != null) {
            challenge.onAuthenticated();
        }
        cancelTask(reminderTasks.remove(player.getUniqueId()));
        cancelTask(timeoutTasks.remove(player.getUniqueId()));
    }

    public void clearChallenge(UUID playerId) {
        challenges.remove(playerId);
        cancelTask(reminderTasks.remove(playerId));
        cancelTask(timeoutTasks.remove(playerId));
    }

    public void announceJoin(Player player) {
        announceJoin(player, onAuthServer(player));
    }

    public void announceJoin(Player player, boolean authServer) {
        PendingAuth pending = plugin.pending(player.getUniqueId());
        if (pending == null || !player.isActive() || !JoinPresentation.paperAuthPresentation(authServer)) {
            return;
        }
        if (SessionHold.silentTransfer(pending.outcome())) {
            pending.markJoinAnnounced();
            return;
        }
        if (JoinPresentation.announceOnConnect(pending.authenticated(), pending.joinAnnounced())) {
            pending.markJoinAnnounced();
            player.sendMessage(plugin.runtime().configs().messages().component(
                    JoinPresentation.messageKey(pending.outcome()),
                    MessageSupport.placeholders(plugin, player.getUsername(), null, null)
            ));
        }
        if (pending.authenticated() && !pending.joinSoundPlayed()) {
            pending.markJoinSoundPlayed();
        }
    }

    private LoginChallenge challenge(UUID playerId) {
        return challenges.computeIfAbsent(playerId, id -> new LoginChallenge());
    }

    private void scheduleTimeout(Player player) {
        if (timeoutTasks.containsKey(player.getUniqueId())) {
            return;
        }
        int timeout = plugin.runtime().configs().config().authTimeoutSeconds();
        ScheduledTask task = plugin.proxy().getScheduler().buildTask(plugin, () -> {
            timeoutTasks.remove(player.getUniqueId());
            PendingAuth pending = plugin.pending(player.getUniqueId());
            if (pending != null && !pending.authenticated() && player.isActive()) {
                player.disconnect(kick("timeout.kick", player.getUsername()));
            }
        }).delay(Duration.ofSeconds(timeout)).schedule();
        timeoutTasks.put(player.getUniqueId(), task);
    }

    private void scheduleReminders(Player player) {
        scheduleReminders(player, onAuthServer(player));
    }

    private void scheduleReminders(Player player, boolean onAuthServer) {
        if (reminderTasks.containsKey(player.getUniqueId())) {
            return;
        }
        if (!LoginChallenge.shouldSendReminders(false, onAuthServer)) {
            return;
        }
        LoginChallenge challenge = challenge(player.getUniqueId());
        if (!challenge.remindersRunning()) {
            challenge.startReminders();
        }
        int interval = JoinPresentation.reminderIntervalSeconds();
        ScheduledTask scheduled = plugin.proxy().getScheduler().buildTask(plugin, task -> {
            PendingAuth pending = plugin.pending(player.getUniqueId());
            if (pending == null || pending.authenticated() || !player.isActive()
                    || !LoginChallenge.shouldSendReminders(false, onAuthServer(player))) {
                task.cancel();
                reminderTasks.remove(player.getUniqueId(), task);
                LoginChallenge current = challenges.get(player.getUniqueId());
                if (current != null) {
                    current.stopReminders();
                }
                return;
            }
            boolean registered = JoinPresentation.registeredForPrompt(pending.outcome());
            sendAuthPrompt(player, registered, false);
        }).delay(Duration.ofSeconds(interval)).repeat(Duration.ofSeconds(interval)).schedule();
        reminderTasks.put(player.getUniqueId(), scheduled);
    }

    private void stopRemindersOnly(Player player) {
        LoginChallenge challenge = challenges.get(player.getUniqueId());
        if (challenge != null) {
            challenge.stopReminders();
        }
        cancelTask(reminderTasks.remove(player.getUniqueId()));
    }

    private boolean onAuthServer(Player player) {
        String authServer = plugin.runtime().configs().config().authServer();
        return player.getCurrentServer()
                .map(connection -> connection.getServerInfo().getName().equalsIgnoreCase(authServer))
                .orElse(false);
    }

    private void sendAuthPrompt(Player player, boolean registered, boolean required) {
        String key = required ? AuthChallenge.requiredKey(registered) : AuthChallenge.reminderKey(registered);
        player.sendMessage(plugin.runtime().configs().messages().component(
                key, MessageSupport.placeholders(plugin, player.getUsername(), null, null)));
        if (AuthChallenge.sendTitleWithReminder(plugin.runtime().configs().config())) {
            var config = plugin.runtime().configs().config();
            player.showTitle(Title.title(
                    plugin.runtime().configs().messages().component(
                            AuthChallenge.titleKey(registered),
                            MessageSupport.placeholders(plugin, player.getUsername(), null, null)),
                    plugin.runtime().configs().messages().component(
                            AuthChallenge.subtitleKey(registered),
                            MessageSupport.placeholders(plugin, player.getUsername(), null, null)),
                    Title.Times.times(
                            Duration.ofMillis(Math.max(0, config.titleFadeIn()) * 50L),
                            Duration.ofMillis(Math.max(1, config.titleStay()) * 50L),
                            Duration.ofMillis(Math.max(0, config.titleFadeOut()) * 50L)
                    )
            ));
        }
        if (!required && JoinPresentation.soundsEnabled(plugin.runtime().configs().config())) {
            playSound(player, JoinPresentation.sound(plugin.runtime().configs().config(), "reminder"));
        }
    }

    private void playSound(Player player, String sound) {
        if (sound == null || sound.isBlank()) {
            return;
        }
        String key = sound.contains(":") ? sound : "minecraft:" + sound;
        try {
            player.playSound(Sound.sound(Key.key(key), Sound.Source.MASTER, 1.0f, 1.0f));
        } catch (RuntimeException ignored) {
            plugin.logger().debug("Unable to play sound " + sound);
        }
    }

    private static void cancelTask(ScheduledTask task) {
        if (task != null) {
            task.cancel();
        }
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
