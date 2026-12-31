package me.ritanium.riveauth.paper;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class PaperCommands implements CommandExecutor, TabCompleter {
    private final RiveAuthPaperPlugin plugin;

    public PaperCommands(RiveAuthPaperPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        Player player = sender instanceof Player online ? online : null;
        if (!name.equals("riveauth") && !name.equals("ra") && !name.equals("rauth")) {
            sender.sendMessage(plugin.configs().messages().component("error.not-authenticated", plugin.placeholders(player)));
            return true;
        }
        if (args.length == 0 || args[0].equalsIgnoreCase("help") || args[0].equalsIgnoreCase("setup")) {
            sender.sendMessage(plugin.configs().messages().kick("help.paper", plugin.placeholders(player)));
            sender.sendMessage(plugin.configs().messages().kick("admin.setup-help", plugin.placeholders(player)));
            return true;
        }
        String sub = args[0].equalsIgnoreCase("setloginsppawn") ? "setloginspawn" : args[0].toLowerCase(Locale.ROOT);
        if (!sender.hasPermission("riveauth.admin") && !sender.hasPermission("riveauth.admin.spawn")
                && !sender.hasPermission("riveauth.admin.reload")) {
            sender.sendMessage(plugin.configs().messages().component("error.no-permission", plugin.placeholders(player)));
            return true;
        }
        if (sub.equals("checksetup")) {
            boolean auth = plugin.spawns().read("auth") != null;
            sender.sendMessage(plugin.configs().messages().component(
                    auth ? "admin.spawn-present" : "admin.spawn-missing", plugin.placeholders(player)));
            return true;
        }
        if (sub.equals("reload")) {
            try {
                plugin.configs().reloadMessagesAndSafeConfig();
                sender.sendMessage(plugin.configs().messages().component("admin.reloaded", plugin.placeholders(player)));
            } catch (Exception ex) {
                sender.sendMessage(plugin.configs().messages().component("error.reload-failed", plugin.placeholders(player)));
            }
            return true;
        }
        if (!(sender instanceof Player onlinePlayer)) {
            sender.sendMessage(plugin.configs().messages().component("error.players-only", plugin.placeholders(null)));
            return true;
        }
        switch (sub) {
            case "setspawn" -> plugin.spawns().set(onlinePlayer, "auth");
            case "setloginspawn" -> plugin.spawns().set(onlinePlayer, "login");
            case "setregisterspawn" -> plugin.spawns().set(onlinePlayer, "register");
            case "setafterspawn" -> plugin.spawns().set(onlinePlayer, "after");
            case "spawn" -> plugin.spawns().teleport(onlinePlayer, "auth");
            case "delspawn" -> plugin.spawns().delete("auth");
            default -> {
                sender.sendMessage(plugin.configs().messages().component("admin.paper-unknown", plugin.placeholders(onlinePlayer)));
                return true;
            }
        }
        sender.sendMessage(plugin.configs().messages().component(
                "admin.spawn-set",
                plugin.placeholders(onlinePlayer, Map.of("reason", sub))
        ));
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
