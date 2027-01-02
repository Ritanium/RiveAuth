package me.ritanium.riveauth.paper.listener;

import com.destroystokyo.paper.event.player.PlayerConnectionCloseEvent;
import io.papermc.paper.event.player.AsyncPlayerSpawnLocationEvent;
import me.ritanium.riveauth.paper.RiveAuthPaperPlugin;
import me.ritanium.riveauth.paper.service.SpawnManager;
import org.bukkit.Location;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.event.world.WorldUnloadEvent;

public final class AuthSpawnListener implements Listener {
    private final RiveAuthPaperPlugin plugin;
    private final SpawnManager spawns;

    public AuthSpawnListener(RiveAuthPaperPlugin plugin, SpawnManager spawns) {
        this.plugin = plugin;
        this.spawns = spawns;
    }

    /**
     * Runs on a Paper configuration thread while the client is still on the
     * loading screen. Paper loads the chosen chunks before it sends the first
     * position. Only the immutable spawn snapshot may be read here.
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onSpawnLocation(AsyncPlayerSpawnLocationEvent event) {
        if (!plugin.placesPlayersBeforeSpawn()) {
            return;
        }
        Location target = spawns.auth(!event.isNewPlayer());
        if (target == null) {
            return;
        }
        spawns.rememberDisplaced(event.getConnection().getProfile().getId(), event.getSpawnLocation());
        event.setSpawnLocation(target);
    }

    /** A dead player cannot be teleported, so the respawn has to pick the auth location. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRespawn(PlayerRespawnEvent event) {
        if (!plugin.restricted(event.getPlayer())) {
            return;
        }
        Location target = spawns.auth(plugin.usesLoginSpawn(event.getPlayer()));
        if (target != null) {
            event.setRespawnLocation(target);
        }
    }

    /** Fires after PlayerQuitEvent, and also for connections that never reached the world. */
    @EventHandler
    public void onConnectionClose(PlayerConnectionCloseEvent event) {
        spawns.forgetDisplaced(event.getPlayerUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldLoad(WorldLoadEvent event) {
        spawns.refresh();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onWorldUnload(WorldUnloadEvent event) {
        spawns.refreshWithout(event.getWorld());
    }
}
