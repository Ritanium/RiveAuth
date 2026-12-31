package me.ritanium.riveauth.paper;

import me.ritanium.riveauth.command.AdminAccess;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandSendEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class PaperCommands implements CommandExecutor, TabCompleter, Listener {
    private static final List<String> SUBCOMMANDS = List.of(
            "help", "setup", "setspawn", "spawn", "delspawn", "setloginspawn",
            "setregisterspawn", "setafterspawn", "checksetup", "reload"
    );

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
        if (!PaperPermissions.canUseAdmin(sender)) {
            PaperUnknownCommand.send(sender, label, args);
            return true;
        }
        if (args.length == 0 || args[0].equalsIgnoreCase("help") || args[0].equalsIgnoreCase("setup")) {
            sender.sendMessage(plugin.configs().messages().kick("help.paper", plugin.placeholders(player)));
            sender.sendMessage(plugin.configs().messages().kick("admin.setup-help", plugin.placeholders(player)));
            return true;
        }
        String sub = args[0].equalsIgnoreCase("setloginsppawn") ? "setloginspawn" : args[0].toLowerCase(Locale.ROOT);
        String permission = sub.equals("reload") ? "riveauth.admin.reload" : "riveauth.admin.spawn";
        if (!PaperPermissions.canUse(sender, permission) && !PaperPermissions.canUse(sender, "riveauth.admin")) {
            PaperUnknownCommand.send(sender, label, args);
            return true;
        }
        if (sub.equals("checksetup")) {
            boolean auth = plugin.spawns().read("auth") != null;
            sender.sendMessage(plugin.configs().messages().kick(
                    auth ? "admin.spawn-present" : "admin.spawn-missing", plugin.placeholders(player)));
            return true;
        }
        if (sub.equals("reload")) {
            try {
                plugin.configs().reloadMessagesAndSafeConfig();
                sender.sendMessage(plugin.configs().messages().kick("admin.reloaded", plugin.placeholders(player)));
            } catch (Exception ex) {
                sender.sendMessage(plugin.configs().messages().kick("error.reload-failed", plugin.placeholders(player)));
            }
            return true;
        }
        if (!(sender instanceof Player onlinePlayer)) {
            sender.sendMessage(plugin.configs().messages().kick("error.players-only", plugin.placeholders(null)));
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
                sender.sendMessage(plugin.configs().messages().kick("admin.paper-unknown", plugin.placeholders(onlinePlayer)));
                return true;
            }
        }
        sender.sendMessage(plugin.configs().messages().kick(
                "admin.spawn-set",
                plugin.placeholders(onlinePlayer, Map.of("reason", sub))
        ));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!PaperPermissions.canUseAdmin(sender) || args.length != 1) {
            return List.of();
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        List<String> result = new ArrayList<>();
        for (String sub : SUBCOMMANDS) {
            if (!sub.startsWith(prefix)) {
                continue;
            }
            if (sub.equals("reload") && !PaperPermissions.canUse(sender, "riveauth.admin.reload")) {
                continue;
            }
            if (!sub.equals("reload") && !sub.equals("help") && !PaperPermissions.canUse(sender, "riveauth.admin.spawn")) {
                continue;
            }
            result.add(sub);
        }
        return result;
    }

    @EventHandler
    public void onCommandSend(PlayerCommandSendEvent event) {
        if (PaperPermissions.canUseAdmin(event.getPlayer())) {
            return;
        }
        event.getCommands().removeIf(command -> AdminAccess.isAdminCommand(command)
                || command.toLowerCase(Locale.ROOT).endsWith(":riveauth")
                || command.toLowerCase(Locale.ROOT).endsWith(":ra")
                || command.toLowerCase(Locale.ROOT).endsWith(":rauth"));
    }
}
