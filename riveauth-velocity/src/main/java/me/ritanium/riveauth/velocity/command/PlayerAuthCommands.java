package me.ritanium.riveauth.velocity.command;

import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.proxy.Player;
import me.ritanium.riveauth.auth.model.AuthOutcome;
import me.ritanium.riveauth.auth.AuthService;
import me.ritanium.riveauth.database.model.SessionRecord;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import me.ritanium.riveauth.auth.AuthRuntime;
import me.ritanium.riveauth.velocity.RiveAuthVelocityPlugin;
import me.ritanium.riveauth.velocity.auth.PendingAuth;
import me.ritanium.riveauth.velocity.service.MessageSupport;

public final class PlayerAuthCommands implements SimpleCommand {
    private final RiveAuthVelocityPlugin plugin;
    private final String name;

    public PlayerAuthCommands(RiveAuthVelocityPlugin plugin, String name) {
        this.plugin = plugin;
        this.name = name.toLowerCase(Locale.ROOT);
    }

    @Override
    public void execute(Invocation invocation) {
        CommandSource source = invocation.source();
        if (!(source instanceof Player player)) {
            source.sendMessage(plugin.runtime().configs().messages().component(
                    "error.players-only", MessageSupport.placeholders(plugin, "", null, null)));
            return;
        }
        String[] args = invocation.arguments();
        plugin.runAsync(() -> handle(player, args));
    }

    private void handle(Player player, String[] args) {
        PendingAuth pending = plugin.pending(player.getUniqueId());
        if (pending == null) {
            return;
        }
        switch (name) {
            case "register", "reg" -> register(player, pending, args);
            case "login", "l" -> login(player, pending, args);
            case "changepassword", "changepass" -> changePassword(player, pending, args);
            case "logout" -> logout(player, pending);
            case "session" -> session(player);
            default -> {
            }
        }
    }

    private void register(Player player, PendingAuth pending, String[] args) {
        if (pending.authenticated()) {
            send(player, "login.already");
            return;
        }
        if (args.length < 2) {
            usage(player, "/register <password> <confirm>");
            return;
        }
        if (!plugin.runtime().hashLimiter().tryAcquire(pending.ip())) {
            send(player, "login.cooldown");
            return;
        }
        boolean bypass = player.hasPermission(Permissions.BYPASS_REG_LIMIT);
        AuthService.CommandResult result = plugin.runtime().auth()
                .register(player.getUsername(), pending.ip(), args[0], args[1], bypass, player.getUniqueId());
        finishAuth(player, pending, result);
    }

    private void login(Player player, PendingAuth pending, String[] args) {
        if (pending.authenticated()) {
            send(player, "login.already");
            return;
        }
        if (args.length < 1) {
            usage(player, "/login <password>");
            return;
        }
        if (!plugin.runtime().hashLimiter().tryAcquire(pending.ip())) {
            send(player, "login.cooldown");
            return;
        }
        AuthService.CommandResult result = plugin.runtime().auth().login(player.getUsername(), pending.ip(), args[0]);
        finishAuth(player, pending, result);
    }

    private void changePassword(Player player, PendingAuth pending, String[] args) {
        if (!pending.authenticated()) {
            send(player, "error.not-authenticated");
            return;
        }
        if (args.length < 3) {
            usage(player, "/changepassword <old> <new> <confirm>");
            return;
        }
        AuthService.CommandResult result = plugin.runtime().auth()
                .changePassword(player.getUsername(), args[0], args[1], args[2]);
        send(player, result.messageKey());
        if (result.success()) {
            if (pending.mustChangePassword()) {
                pending.setMustChangePassword(false);
                pending.setHoldOnAuth(false);
                plugin.runtime().repository().findByUsername(player.getUsername()).ifPresent(account -> {
                    pending.authenticate(AuthOutcome.authenticated(account, result.sessionExpiresAt(), "password.changed"));
                    plugin.runtime().markLive(player.getUniqueId(), new me.ritanium.riveauth.auth.AuthRuntime.LiveAuth(
                            true, true, account.type(), player.getUsername(), pending.ip()));
                });
                plugin.messenger().sendAuthState(player);
                plugin.proxy().getServer(plugin.runtime().configs().config().defaultServer())
                        .ifPresent(server -> player.createConnectionRequest(server).fireAndForget());
                return;
            }
            pending.unauthenticate();
            plugin.messenger().sendAuthState(player);
            plugin.ensureLoginChallenge(player);
        }
    }

    private void logout(Player player, PendingAuth pending) {
        AuthService.CommandResult result = plugin.runtime().auth().logout(player.getUsername());
        send(player, result.messageKey());
        if (result.success()) {
            pending.unauthenticate();
            plugin.messenger().sendAuthState(player);
            plugin.beginAuthWait(player);
            plugin.proxy().getServer(plugin.runtime().configs().config().authServer())
                    .ifPresent(server -> player.createConnectionRequest(server).fireAndForget());
        }
    }

    private void session(Player player) {
        Optional<SessionRecord> session = plugin.runtime().auth().session(player.getUsername());
        if (session.isEmpty() || session.get().expired(Instant.now())) {
            send(player, "session.none");
            return;
        }
        Duration remaining = Duration.between(Instant.now(), session.get().expiresAt());
        player.sendMessage(plugin.runtime().configs().messages().component(
                "session.remaining",
                MessageSupport.placeholders(plugin, player.getUsername(), "remaining", format(remaining))
        ));
    }

    private void finishAuth(Player player, PendingAuth pending, AuthService.CommandResult result) {
        send(player, result.messageKey());
        if (!result.success()) {
            return;
        }
        pending.authenticate(AuthOutcome.authenticated(result.account(), result.sessionExpiresAt(), result.messageKey()));
        pending.markJoinAnnounced();
        pending.markJoinSoundPlayed();
        plugin.stopLoginChallenge(player);
        plugin.runtime().markLive(player.getUniqueId(), new me.ritanium.riveauth.auth.AuthRuntime.LiveAuth(
                true, true, result.account().type(), player.getUsername(), pending.ip()));
        boolean dedicated = dedicatedAuthServer();
        if (dedicated) {
            pending.setRestrictUntilLeave(true);
        }
        if (result.account() != null && result.account().mustChangePassword()) {
            pending.setMustChangePassword(true);
            pending.setHoldOnAuth(true);
            plugin.messenger().sendAuthState(player);
            return;
        }
        plugin.messenger().sendAuthState(player);
        String destination = plugin.runtime().configs().config().defaultServer();
        plugin.proxy().getServer(destination)
                .ifPresent(server -> player.createConnectionRequest(server).fireAndForget());
        plugin.messenger().sendSpawnCommand(player, "afterauth");
    }

    private boolean dedicatedAuthServer() {
        return me.ritanium.riveauth.auth.session.JoinPresentation.dedicatedAuthServer(
                plugin.runtime().configs().config().authServer(),
                plugin.runtime().configs().config().defaultServer());
    }

    private void send(Player player, String key) {
        player.sendMessage(plugin.runtime().configs().messages().component(
                key, MessageSupport.placeholders(plugin, player.getUsername(), null, null)));
    }

    private void usage(Player player, String usage) {
        player.sendMessage(plugin.runtime().configs().messages().component(
                "error.usage", MessageSupport.placeholders(plugin, player.getUsername(), "reason", usage)));
    }

    private static String format(Duration duration) {
        long seconds = Math.max(0, duration.toSeconds());
        return (seconds / 3600) + "h " + ((seconds % 3600) / 60) + "m " + (seconds % 60) + "s";
    }

    @Override
    public List<String> suggest(Invocation invocation) {
        return List.of();
    }
}
