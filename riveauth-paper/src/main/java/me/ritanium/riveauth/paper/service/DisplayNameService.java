package me.ritanium.riveauth.paper.service;

import me.ritanium.riveauth.network.DisplayNamePayload;
import me.ritanium.riveauth.network.DisplayNameStatus;
import me.ritanium.riveauth.network.MessageTypes;
import me.ritanium.riveauth.util.DisplayNames;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import me.ritanium.riveauth.paper.RiveAuthPaperPlugin;
import me.ritanium.riveauth.paper.integration.RiveCoreDisplayNames;

public final class DisplayNameService implements Listener {
    private final RiveAuthPaperPlugin plugin;
    private final Map<UUID, String> cache = new ConcurrentHashMap<>();
    private RiveCoreDisplayNames riveCore;

    public DisplayNameService(RiveAuthPaperPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        if (riveCorePresent()) {
            try {
                riveCore = new RiveCoreDisplayNames(plugin);
            } catch (Throwable ex) {
                plugin.getLogger().warning("RiveCore display names are unavailable: " + ex.getMessage());
                riveCore = null;
            }
        }
    }

    public void stop() {
        if (riveCore != null) {
            riveCore.close();
            riveCore = null;
        }
        cache.clear();
    }

    public String current(Player player) {
        if (player == null) {
            return "";
        }
        return cache.getOrDefault(player.getUniqueId(), DisplayNames.fallback(player.getName()));
    }

    public void refresh(Player player) {
        if (player == null || !player.isOnline()) {
            return;
        }
        resolve(player.getUniqueId(), player.getName(), player).whenComplete((resolved, error) ->
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (!player.isOnline()) {
                        return;
                    }
                    storeAndSend(player, displayOf(resolved, error, player.getName()), UUID.randomUUID());
                }));
    }

    public void refreshOnline() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            refresh(player);
        }
    }

    public void forget(UUID playerId) {
        cache.remove(playerId);
    }

    public void reply(Player player, UUID requestId) {
        if (player == null || requestId == null) {
            return;
        }
        resolve(player.getUniqueId(), player.getName(), player).whenComplete((resolved, error) ->
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (!player.isOnline()) {
                        return;
                    }
                    storeAndSend(player, displayOf(resolved, error, player.getName()), requestId);
                }));
    }

    public void replyLookup(Player connection, UUID requestId, UUID targetId, String username) {
        if (connection == null || requestId == null || targetId == null || username == null || username.isBlank()) {
            return;
        }
        Player online = Bukkit.getPlayer(targetId);
        if (online != null && !username.equalsIgnoreCase(online.getName())) {
            sendSubject(connection, requestId, username, DisplayNames.fallback(username), DisplayNameStatus.FAILED);
            return;
        }
        Player named = Bukkit.getPlayerExact(username);
        if (named != null && !named.getUniqueId().equals(targetId)) {
            sendSubject(connection, requestId, username, DisplayNames.fallback(username), DisplayNameStatus.FAILED);
            return;
        }
        resolve(targetId, username, online).whenComplete((resolved, error) ->
                Bukkit.getScheduler().runTask(plugin, () -> {
                    RiveCoreDisplayNames.Resolved value = displayOf(resolved, error, username);
                    if (online != null && online.isOnline() && value.status() == DisplayNameStatus.RESOLVED) {
                        cache.put(online.getUniqueId(), value.displayName());
                    }
                    sendSubject(connection, requestId, username, value.displayName(), value.status());
                }));
    }

    private java.util.concurrent.CompletionStage<RiveCoreDisplayNames.Resolved> resolve(
            UUID playerId,
            String username,
            Player online
    ) {
        if (!riveCorePresent() || riveCore == null) {
            return java.util.concurrent.CompletableFuture.completedFuture(
                    RiveCoreDisplayNames.Resolved.unavailable(username));
        }
        try {
            return riveCore.resolve(playerId, username, online);
        } catch (Throwable ex) {
            return java.util.concurrent.CompletableFuture.completedFuture(
                    RiveCoreDisplayNames.Resolved.failed(username));
        }
    }

    private static RiveCoreDisplayNames.Resolved displayOf(
            RiveCoreDisplayNames.Resolved resolved,
            Throwable error,
            String username
    ) {
        if (error != null || resolved == null || resolved.displayName() == null || resolved.displayName().isBlank()) {
            return RiveCoreDisplayNames.Resolved.failed(username);
        }
        return resolved;
    }

    private void storeAndSend(Player player, RiveCoreDisplayNames.Resolved resolved, UUID requestId) {
        if (resolved.status() == DisplayNameStatus.RESOLVED) {
            cache.put(player.getUniqueId(), resolved.displayName());
        } else {
            cache.put(player.getUniqueId(), DisplayNames.fallback(player.getName()));
        }
        send(player, requestId, cache.get(player.getUniqueId()), resolved.status());
    }

    private void send(Player player, UUID requestId, String displayName, byte status) {
        if (plugin.crypto() == null) {
            return;
        }
        try {
            byte[] signed = plugin.crypto().sign(
                    MessageTypes.DISPLAY_NAME,
                    player.getUniqueId(),
                    DisplayNamePayload.encodeName(requestId, displayName, status)
            );
            player.sendPluginMessage(plugin, MessageTypes.CHANNEL, signed);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Unable to send display name for " + player.getName());
        }
    }

    private void sendSubject(Player connection, UUID requestId, String username, String displayName, byte status) {
        if (plugin.crypto() == null || !connection.isOnline()) {
            return;
        }
        try {
            byte[] signed = plugin.crypto().sign(
                    MessageTypes.DISPLAY_SUBJECT,
                    connection.getUniqueId(),
                    DisplayNamePayload.encodeSubject(requestId, username, displayName, status)
            );
            connection.sendPluginMessage(plugin, MessageTypes.CHANNEL, signed);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Unable to send display name for " + username);
        }
    }

    private boolean riveCorePresent() {
        return Bukkit.getPluginManager().isPluginEnabled("RiveCore");
    }
}
