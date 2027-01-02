package me.ritanium.riveauth.paper.service;

import me.ritanium.riveauth.config.YamlFiles;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.Map;
import me.ritanium.riveauth.paper.RiveAuthPaperPlugin;

public final class SpawnManager {
    private final RiveAuthPaperPlugin plugin;

    public SpawnManager(RiveAuthPaperPlugin plugin) {
        this.plugin = plugin;
    }

    public void teleportAuth(Player player, boolean registered) {
        String key = "auth";
        if (plugin.configs().config().separateLoginRegisterSpawns()) {
            key = registered ? "login" : "register";
        }
        teleport(player, key);
    }

    public void teleportAfter(Player player) {
        if (plugin.configs().config().teleportAfterAuth()) {
            teleport(player, "after");
        }
    }

    public void teleport(Player player, String key) {
        Location location = read(key);
        if (location == null) {
            plugin.getLogger().warning("Spawn '" + key + "' is missing or its world is unavailable");
            return;
        }
        player.teleportAsync(location);
    }

    public boolean set(Player player, String key) {
        Location location = player.getLocation();
        File file = new File(plugin.getDataFolder(), "config.yml");
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        yaml.set("spawn." + key + ".world", location.getWorld().getName());
        yaml.set("spawn." + key + ".x", location.getX());
        yaml.set("spawn." + key + ".y", location.getY());
        yaml.set("spawn." + key + ".z", location.getZ());
        yaml.set("spawn." + key + ".yaw", location.getYaw());
        yaml.set("spawn." + key + ".pitch", location.getPitch());
        try {
            yaml.save(file);
            plugin.configs().load();
            return true;
        } catch (IOException ex) {
            plugin.getLogger().severe("Unable to save spawn: " + ex.getMessage());
            return false;
        }
    }

    public void delete(String key) {
        File file = new File(plugin.getDataFolder(), "config.yml");
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        yaml.set("spawn." + key, null);
        try {
            yaml.save(file);
            plugin.configs().load();
        } catch (IOException ex) {
            plugin.getLogger().severe("Unable to delete spawn: " + ex.getMessage());
        }
    }

    public Location read(String key) {
        Map<String, Object> spawn = plugin.configs().config().spawnSection();
        Object section = spawn.get(key);
        if (!(section instanceof Map<?, ?> map)) {
            return null;
        }
        Map<String, Object> values = YamlFiles.asMap(map);
        World world = Bukkit.getWorld(String.valueOf(values.getOrDefault("world", "world")));
        if (world == null) {
            return null;
        }
        return new Location(
                world,
                toDouble(values.get("x"), 0.5),
                toDouble(values.get("y"), 64.0),
                toDouble(values.get("z"), 0.5),
                (float) toDouble(values.get("yaw"), 0.0),
                (float) toDouble(values.get("pitch"), 0.0)
        );
    }

    private static double toDouble(Object value, double fallback) {
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        if (value != null) {
            try {
                return Double.parseDouble(String.valueOf(value));
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }
}
