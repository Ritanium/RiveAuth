package me.ritanium.riveauth.paper;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

public final class PaperCommands implements CommandExecutor, TabCompleter {
    private final RiveAuthPaperPlugin plugin;

    public PaperCommands(RiveAuthPaperPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (!name.equals("riveauth") && !name.equals("ra") && !name.equals("rauth")) {
            sender.sendMessage(plugin.configs().messages().component(
                    "error.not-authenticated",
                    sender instanceof Player player ? plugin.placeholders(player) : plugin.placeholders(null)
            ));
            return true;
        }
        if (args.length == 0 || args[0].equalsIgnoreCase("help") || args[0].equalsIgnoreCase("setup")) {
            sender.sendMessage(plugin.configs().messages().component(
                    "admin.setup",
                    plugin.placeholders(sender instanceof Player player ? player : null)
            ));
            sender.sendMessage("Spawn commands: setspawn, spawn, delspawn, setloginspawn, setregisterspawn, setafterspawn, checksetup");
            return true;
        }
        String sub = args[0].equalsIgnoreCase("setloginsppawn") ? "setloginspawn" : args[0].toLowerCase(Locale.ROOT);
        if (!sender.hasPermission("riveauth.admin") && !sender.hasPermission("riveauth.admin.spawn")) {
            sender.sendMessage(plugin.configs().messages().component("error.no-permission", plugin.placeholders(null)));
            return true;
        }
        if (sub.equals("checksetup")) {
            boolean auth = plugin.spawns().read("auth") != null;
            sender.sendMessage(auth ? "Auth spawn is set." : "Auth spawn is missing or world unavailable.");
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.configs().messages().component("error.players-only", plugin.placeholders(null)));
            return true;
        }
        switch (sub) {
            case "setspawn" -> plugin.spawns().set(player, "auth");
            case "setloginspawn" -> plugin.spawns().set(player, "login");
            case "setregisterspawn" -> plugin.spawns().set(player, "register");
            case "setafterspawn" -> plugin.spawns().set(player, "after");
            case "spawn" -> plugin.spawns().teleport(player, "auth");
            case "delspawn" -> plugin.spawns().delete("auth");
            case "reload" -> {
                try {
                    plugin.configs().reloadMessagesAndSafeConfig();
                    sender.sendMessage(plugin.configs().messages().component("admin.reloaded", plugin.placeholders(player)));
                } catch (Exception ex) {
                    sender.sendMessage("Reload failed.");
                }
                return true;
            }
            default -> sender.sendMessage("Unknown spawn subcommand.");
        }
        sender.sendMessage(plugin.configs().messages().component("admin.done", plugin.placeholders(player)));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return List.of("help", "setup", "setspawn", "spawn", "delspawn", "setloginspawn",
                    "setregisterspawn", "setafterspawn", "checksetup", "reload");
        }
        return List.of();
    }
}
