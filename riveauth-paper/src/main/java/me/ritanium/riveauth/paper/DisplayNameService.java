package me.ritanium.riveauth.paper;

import me.ritanium.riveauth.network.DisplayNamePayload;
import me.ritanium.riveauth.network.MessageTypes;
import me.ritanium.riveauth.util.DisplayNames;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.ServiceRegisterEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

final class DisplayNameService implements Listener {
    private final RiveAuthPaperPlugin plugin;
    private final Map<UUID, String> cache = new ConcurrentHashMap<>();

    DisplayNameService(RiveAuthPaperPlugin plugin) {
        this.plugin = plugin;
    }

    String current(Player player) {
        if (player == null) {
            return "";
        }
        return cache.getOrDefault(player.getUniqueId(), DisplayNames.fallback(player.getName()));
    }

    void refresh(Player player) {
        if (player == null || !player.isOnline()) {
            return;
        }
        if (!riveCorePresent()) {
            storeAndSend(player, DisplayNames.fallback(player.getName()));
            return;
        }
        try {
            RiveCoreDisplayNames.resolve(player).whenComplete((value, error) -> Bukkit.getScheduler().runTask(plugin, () -> {
                if (!player.isOnline()) {
                    return;
                }
                String resolved = error != null || value == null || value.isBlank()
                        ? DisplayNames.fallback(player.getName())
                        : value;
                storeAndSend(player, resolved);
            }));
        } catch (Throwable ex) {
            storeAndSend(player, DisplayNames.fallback(player.getName()));
        }
    }

    void forget(UUID playerId) {
        cache.remove(playerId);
    }

    void reply(Player player) {
        String cached = cache.get(player.getUniqueId());
        if (cached != null) {
            send(player, cached);
        }
        refresh(player);
    }

    void replyLookup(Player connection, UUID targetId, String username) {
        if (connection == null || targetId == null || username == null || username.isBlank()) {
            return;
        }
        Player online = Bukkit.getPlayer(targetId);
        if (online == null) {
            online = Bukkit.getPlayerExact(username);
        }
        if (!riveCorePresent()) {
            sendSubject(connection, username, DisplayNames.fallback(username));
            return;
        }
        Player subject = online;
        try {
            RiveCoreDisplayNames.resolve(targetId, username, subject).whenComplete((value, error) ->
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        String resolved = error != null || value == null || value.isBlank()
                                ? DisplayNames.fallback(username)
                                : DisplayNames.preferPrefixed(value, username);
                        if (!DisplayNames.hasPrefix(resolved, username)) {
                            resolved = DisplayNames.fallback(username);
                        }
                        if (subject != null && subject.isOnline()) {
                            cache.put(subject.getUniqueId(), resolved);
                        }
                        sendSubject(connection, username, resolved);
                    }));
        } catch (Throwable ex) {
            sendSubject(connection, username, DisplayNames.fallback(username));
        }
    }

    @EventHandler
    public void onServiceRegister(ServiceRegisterEvent event) {
        if (!riveCorePresent()) {
            return;
        }
        String type = event.getProvider().getService().getName();
        if (!type.startsWith("dev.rive.api.")) {
            return;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            refresh(player);
        }
    }

    private void storeAndSend(Player player, String displayName) {
        cache.put(player.getUniqueId(), displayName);
        send(player, displayName);
    }

    private void send(Player player, String displayName) {
        if (plugin.crypto() == null) {
            return;
        }
        try {
            byte[] signed = plugin.crypto().sign(
                    MessageTypes.DISPLAY_NAME,
                    player.getUniqueId(),
                    DisplayNamePayload.encode(displayName)
            );
            player.sendPluginMessage(plugin, MessageTypes.CHANNEL, signed);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Unable to send display name for " + player.getName());
        }
    }

    private void sendSubject(Player connection, String username, String displayName) {
        if (plugin.crypto() == null) {
            return;
        }
        try {
            byte[] signed = plugin.crypto().sign(
                    MessageTypes.DISPLAY_SUBJECT,
                    connection.getUniqueId(),
                    DisplayNamePayload.encodeSubject(username, displayName)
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
