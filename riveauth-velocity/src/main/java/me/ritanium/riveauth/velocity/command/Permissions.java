package me.ritanium.riveauth.velocity.command;

import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.proxy.Player;
import me.ritanium.riveauth.command.AdminAccess;

public final class Permissions {
    public static final String ADMIN = "riveauth.admin";
    public static final String ADMIN_ALL = "riveauth.admin.*";
    public static final String INFO = "riveauth.admin.info";
    public static final String REGISTER = "riveauth.admin.register";
    public static final String UNREGISTER = "riveauth.admin.unregister";
    public static final String PASSWORD_RESET = "riveauth.admin.password.reset";
    public static final String PASSWORD_SET = "riveauth.admin.password.set";
    public static final String SESSION = "riveauth.admin.session";
    public static final String PREMIUM = "riveauth.admin.premium";
    public static final String CONFLICT = "riveauth.admin.conflict";
    public static final String SPAWN = "riveauth.admin.spawn";
    public static final String DATABASE = "riveauth.admin.database";
    public static final String RELOAD = "riveauth.admin.reload";
    public static final String AUDIT = "riveauth.admin.audit";
    public static final String DEBUG = "riveauth.admin.debug";
    public static final String BYPASS_REG_LIMIT = "riveauth.bypass.registrationlimit";

    private Permissions() {
    }

    public static boolean has(CommandSource source, String node) {
        return AdminAccess.canUse(isOperator(source), source::hasPermission, node);
    }

    public static boolean canUseAdmin(CommandSource source) {
        return AdminAccess.canUseAdmin(isOperator(source), source::hasPermission);
    }

    public static boolean isOperator(CommandSource source) {
        return !(source instanceof Player) || source.hasPermission("*");
    }
}
