package me.ritanium.riveauth.paper.command;

import me.ritanium.riveauth.command.AdminAccess;
import me.ritanium.riveauth.command.AdminCompletions;
import me.ritanium.riveauth.command.AuthPhaseCommands;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandSendEvent;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import me.ritanium.riveauth.paper.RiveAuthPaperPlugin;

public final class PaperCommands implements CommandExecutor, TabCompleter, Listener {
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
                plugin.onConfigReloaded();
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
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (!name.equals("riveauth") && !name.equals("ra") && !name.equals("rauth")) {
            return List.of();
        }
        if (!PaperPermissions.canUseAdmin(sender)) {
            return List.of();
        }
        return AdminCompletions.paper(args, sub -> canSuggest(sender, sub));
    }

    private static boolean canSuggest(CommandSender sender, String sub) {
        if (sub.equals("help")) {
            return true;
        }
        if (sub.equals("reload")) {
            return PaperPermissions.canUse(sender, "riveauth.admin.reload")
                    || PaperPermissions.canUse(sender, "riveauth.admin");
        }
        return PaperPermissions.canUse(sender, "riveauth.admin.spawn")
                || PaperPermissions.canUse(sender, "riveauth.admin");
    }

    @EventHandler
    public void onCommandSend(PlayerCommandSendEvent event) {
        Player player = event.getPlayer();
        boolean authenticated = plugin.authenticated(player);
        boolean registered = plugin.registered(player);
        boolean admin = PaperPermissions.canUseAdmin(player);
        boolean authServer = plugin.authServer();
        boolean mustChangePassword = plugin.mustChangePassword(player);
        event.getCommands().removeIf(command ->
                !AuthPhaseCommands.visibleToPlayer(
                        command,
                        authenticated,
                        registered,
                        admin,
                        authServer,
                        mustChangePassword,
                        plugin.configs().config().allowedCommands())
                        && !(authenticated && !mustChangePassword && admin && AdminAccess.isAdminCommand(command)));
        event.getCommands().removeIf(AuthPhaseCommands::namespacedRiveAuth);
        if (authServer && !authenticated) {
            event.getCommands().removeIf(command ->
                    !AuthPhaseCommands.tabCompleteDuringAuth(registered).contains(AuthPhaseCommands.rawLabel(command)));
        } else if (authenticated && mustChangePassword) {
            event.getCommands().removeIf(command ->
                    !AuthPhaseCommands.visibleToPlayer(
                            command,
                            true,
                            registered,
                            admin,
                            authServer,
                            true,
                            plugin.configs().config().allowedCommands()));
        } else if (!admin) {
            event.getCommands().removeIf(AdminAccess::isAdminCommand);
        }
    }
}
