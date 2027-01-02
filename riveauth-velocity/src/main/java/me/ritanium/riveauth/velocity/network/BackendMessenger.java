package me.ritanium.riveauth.velocity.network;

import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import me.ritanium.riveauth.api.AccountType;
import me.ritanium.riveauth.auth.session.JoinPresentation;
import me.ritanium.riveauth.network.AuthStatePayload;
import me.ritanium.riveauth.network.DisplayNamePayload;
import me.ritanium.riveauth.network.MessageTypes;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import me.ritanium.riveauth.velocity.RiveAuthVelocityPlugin;
import me.ritanium.riveauth.velocity.auth.PendingAuth;

public final class BackendMessenger {
    public static final MinecraftChannelIdentifier CHANNEL = MinecraftChannelIdentifier.from(MessageTypes.CHANNEL);

    private final RiveAuthVelocityPlugin plugin;

    public BackendMessenger(RiveAuthVelocityPlugin plugin) {
        this.plugin = plugin;
    }

    public void sendAuthState(Player player) {
        PendingAuth pending = plugin.pending(player.getUniqueId());
        boolean authenticated = pending != null && pending.authenticated();
        boolean registered = pending != null && JoinPresentation.registeredForPrompt(pending.outcome());
        AccountType type = pending == null ? null : pending.outcome().accountType();
        long expires = 0L;
        if (pending != null && pending.outcome().sessionExpiresAt() != null) {
            expires = pending.outcome().sessionExpiresAt().toEpochMilli();
        }
        String serverName = player.getCurrentServer()
                .map(connection -> connection.getServerInfo().getName())
                .orElse("");
        boolean hold = pending != null && pending.authenticated() && pending.holdRestrictions();
        boolean mustChange = pending != null && pending.authenticated() && pending.mustChangePassword();
        AuthStatePayload payload = new AuthStatePayload(
                authenticated, registered, type, player.getUsername(), expires, serverName, hold, mustChange);
        byte[] signed = plugin.runtime().crypto().sign(MessageTypes.AUTH_STATE, player.getUniqueId(), payload.encode());
        player.getCurrentServer().ifPresent(connection -> connection.sendPluginMessage(CHANNEL, signed));
    }

    public void requestDisplayName(Player player) {
        requestDisplayName(player, UUID.randomUUID());
    }

    public void requestDisplayName(Player player, UUID requestId) {
        if (player == null || requestId == null) {
            return;
        }
        byte[] signed = plugin.runtime().crypto().sign(
                MessageTypes.DISPLAY_REQUEST,
                player.getUniqueId(),
                DisplayNamePayload.encodeRequest(requestId)
        );
        player.getCurrentServer().ifPresent(connection -> connection.sendPluginMessage(CHANNEL, signed));
    }

    public void requestDisplayLookup(Player connection, UUID requestId, UUID targetId, String username) {
        if (connection == null || requestId == null || targetId == null || username == null || username.isBlank()) {
            return;
        }
        byte[] signed = plugin.runtime().crypto().sign(
                MessageTypes.DISPLAY_LOOKUP,
                connection.getUniqueId(),
                DisplayNamePayload.encodeLookup(requestId, targetId, username)
        );
        connection.getCurrentServer().ifPresent(server -> server.sendPluginMessage(CHANNEL, signed));
    }

    public void sendSpawnCommand(Player player, String command) {
        byte[] signed = plugin.runtime().crypto().sign(
                MessageTypes.SPAWN_COMMAND,
                player.getUniqueId(),
                command.getBytes(StandardCharsets.UTF_8)
        );
        player.getCurrentServer().ifPresent(connection -> connection.sendPluginMessage(CHANNEL, signed));
    }
}
