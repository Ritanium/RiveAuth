package me.ritanium.riveauth.paper.command;

import me.ritanium.riveauth.command.AdminAccess;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class PaperPermissions {
    private PaperPermissions() {
    }

    public static boolean isOperator(CommandSender sender) {
        return !(sender instanceof Player) || sender.isOp();
    }

    public static boolean canUseAdmin(CommandSender sender) {
        return AdminAccess.canUseAdmin(isOperator(sender), sender::hasPermission);
    }

    public static boolean canUse(CommandSender sender, String node) {
        return AdminAccess.canUse(isOperator(sender), sender::hasPermission, node);
    }
}
