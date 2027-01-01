package me.ritanium.riveauth.velocity;

import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import me.ritanium.riveauth.api.AccountType;
import me.ritanium.riveauth.network.AuthStatePayload;
import me.ritanium.riveauth.network.DisplayNamePayload;
import me.ritanium.riveauth.network.MessageTypes;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

public final class BackendMessenger {
    public static final MinecraftChannelIdentifier CHANNEL = MinecraftChannelIdentifier.from(MessageTypes.CHANNEL);

    private final RiveAuthVelocityPlugin plugin;

    public BackendMessenger(RiveAuthVelocityPlugin plugin) {
        this.plugin = plugin;
    }

    public void sendAuthState(Player player) {
        PendingAuth pending = plugin.pending(player.getUniqueId());
        boolean authenticated = pending != null && pending.authenticated();
        boolean registered = pending != null && pending.outcome().account() != null;
        AccountType type = pending == null ? null : pending.outcome().accountType();
        long expires = 0L;
        if (pending != null && pending.outcome().sessionExpiresAt() != null) {
            expires = pending.outcome().sessionExpiresAt().toEpochMilli();
        }
        AuthStatePayload payload = new AuthStatePayload(authenticated, registered, type, player.getUsername(), expires);
        byte[] signed = plugin.runtime().crypto().sign(MessageTypes.AUTH_STATE, player.getUniqueId(), payload.encode());
        player.getCurrentServer().ifPresent(connection -> connection.sendPluginMessage(CHANNEL, signed));
    }

    public void requestDisplayName(Player player) {
        byte[] signed = plugin.runtime().crypto().sign(MessageTypes.DISPLAY_REQUEST, player.getUniqueId(), new byte[]{1});
        player.getCurrentServer().ifPresent(connection -> connection.sendPluginMessage(CHANNEL, signed));
    }

    public void requestDisplayLookup(Player connection, UUID targetId, String username) {
        if (connection == null || targetId == null || username == null || username.isBlank()) {
            return;
        }
        byte[] signed = plugin.runtime().crypto().sign(
                MessageTypes.DISPLAY_LOOKUP,
                connection.getUniqueId(),
                DisplayNamePayload.encodeLookup(targetId, username)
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
