package me.ritanium.riveauth.velocity;

import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.proxy.Player;
import me.ritanium.riveauth.RiveAuthVersion;
import me.ritanium.riveauth.database.AccountRecord;
import me.ritanium.riveauth.database.ConflictRecord;
import me.ritanium.riveauth.database.SessionRecord;
import me.ritanium.riveauth.security.PasswordHasher;
import me.ritanium.riveauth.security.PasswordPolicy;
import me.ritanium.riveauth.util.IpAddresses;
import me.ritanium.riveauth.util.Usernames;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class AdminCommands implements SimpleCommand {
    private final RiveAuthVelocityPlugin plugin;
    private final Map<String, PendingAction> pending = new ConcurrentHashMap<>();

    public AdminCommands(RiveAuthVelocityPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void execute(Invocation invocation) {
        CommandSource source = invocation.source();
        if (!Permissions.has(source, Permissions.ADMIN) && !source.hasPermission(Permissions.INFO)
                && invocation.arguments().length == 0) {
            source.sendMessage(plugin.runtime().configs().messages().component(
                    "error.no-permission", MessageSupport.placeholders(plugin, actor(source), null, null)));
            return;
        }
        plugin.proxy().getScheduler().buildTask(plugin, () -> handle(source, invocation.arguments())).schedule();
    }

    private void handle(CommandSource source, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            source.sendMessage(plugin.runtime().configs().messages().kick(
                    "help.admin", MessageSupport.placeholders(plugin, actor(source), null, null)));
            sendRaw(source, "/ra info|accounts|search|register|unregister|resetpassword|setpassword|forcechangepassword|forcelogout|lock|unlock|rename|deleteaccount");
            sendRaw(source, "/ra session|premium|conflicts|conflict|attempts|clearattempts|ipinfo|ipblock|ipunblock|audit|stats|database|reload|version|debug|confirm|cancel");
            sendRaw(source, "/ra setup|setspawn|spawn|delspawn|setloginspawn|setregisterspawn|setafterspawn|setauthserver|setdefaultserver|checksetup");
            return;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "info" -> info(source, args);
            case "accounts" -> accounts(source, args);
            case "search" -> search(source, args);
            case "register" -> adminRegister(source, args);
            case "unregister" -> confirm(source, "unregister", args);
            case "resetpassword" -> resetPassword(source, args);
            case "setpassword" -> setPassword(source, args);
            case "forcechangepassword" -> forceChange(source, args);
            case "forcelogout" -> forceLogout(source, args);
            case "lock" -> lock(source, args, true);
            case "unlock" -> lock(source, args, false);
            case "rename" -> rename(source, args);
            case "deleteaccount" -> confirm(source, "deleteaccount", args);
            case "session" -> session(source, args);
            case "premium" -> premium(source, args);
            case "conflicts" -> conflicts(source);
            case "conflict" -> conflict(source, args);
            case "attempts" -> attempts(source, args);
            case "clearattempts" -> clearAttempts(source, args);
            case "ipinfo" -> ipInfo(source, args);
            case "ipblock" -> ipBlock(source, args, true);
            case "ipunblock" -> ipBlock(source, args, false);
            case "audit" -> audit(source, args);
            case "stats" -> stats(source);
            case "database" -> database(source, args);
            case "reload" -> reload(source);
            case "version" -> source.sendMessage(plugin.runtime().configs().messages().component(
                    "admin.version", MessageSupport.placeholders(plugin, actor(source), "version", RiveAuthVersion.VERSION)));
            case "debug" -> debug(source);
            case "confirm" -> confirmPending(source);
            case "cancel" -> cancel(source);
            case "setup", "checksetup", "setspawn", "spawn", "delspawn", "setloginspawn", "setloginsppawn",
                 "setregisterspawn", "setafterspawn", "setauthserver", "setdefaultserver" -> spawn(source, args);
            default -> source.sendMessage(plugin.runtime().configs().messages().component(
                    "error.usage", MessageSupport.placeholders(plugin, actor(source), "reason", "/ra help")));
        }
    }

    private void info(CommandSource source, String[] args) {
        if (!require(source, Permissions.INFO) || args.length < 2) {
            usage(source, "/ra info <player>");
            return;
        }
        Optional<AccountRecord> account = plugin.runtime().repository().findByUsername(args[1]);
        if (account.isEmpty()) {
            send(source, "admin.not-found");
            return;
        }
        AccountRecord record = account.get();
        source.sendMessage(plugin.runtime().configs().messages().component(
                "admin.info",
                MessageSupport.placeholders(plugin, record.username(), "reason",
                        record.type() + " locked=" + record.locked() + " uuid=" + record.offlineUuid())
        ));
    }

    private void accounts(CommandSource source, String[] args) {
        if (!require(source, Permissions.INFO)) {
            return;
        }
        int page = args.length > 1 ? parsePage(args[1]) : 1;
        List<AccountRecord> list = plugin.runtime().repository().listAccounts((page - 1) * 10, 10);
        sendRaw(source, "Accounts page " + page + " / total " + plugin.runtime().repository().countAccounts());
        for (AccountRecord record : list) {
            sendRaw(source, record.id() + " " + record.username() + " " + record.type());
        }
    }

    private void search(CommandSource source, String[] args) {
        if (!require(source, Permissions.INFO) || args.length < 2) {
            usage(source, "/ra search <username>");
            return;
        }
        for (AccountRecord record : plugin.runtime().repository().search(args[1])) {
            sendRaw(source, record.username() + " " + record.type());
        }
    }

    private void adminRegister(CommandSource source, String[] args) {
        if (!require(source, Permissions.REGISTER) || args.length < 2) {
            usage(source, "/ra register <player>");
            return;
        }
        Optional<Player> player = plugin.proxy().getPlayer(args[1]);
        if (player.isEmpty()) {
            sendRaw(source, "Player must be online so they can complete /register themselves.");
            return;
        }
        sendRaw(source, "Ask " + args[1] + " to run /register <password> <confirm>. Passwords are never set through this command.");
        plugin.runtime().repository().audit(actor(source), "ADMIN_REGISTER_PROMPT", Usernames.normalize(args[1]), "prompted");
    }

    private void resetPassword(CommandSource source, String[] args) {
        if (!require(source, Permissions.PASSWORD_RESET) || args.length < 2) {
            usage(source, "/ra resetpassword <player>");
            return;
        }
        Optional<AccountRecord> account = cracked(args[1]);
        if (account.isEmpty()) {
            send(source, "admin.not-found");
            return;
        }
        plugin.runtime().repository().setPassword(account.get().id(), null, true);
        plugin.runtime().repository().audit(actor(source), "RESET_PASSWORD", account.get().usernameNormalized(), "hash-cleared");
        plugin.proxy().getPlayer(args[1]).ifPresent(player -> {
            PendingAuth pendingAuth = plugin.pending(player.getUniqueId());
            if (pendingAuth != null) {
                pendingAuth.unauthenticate();
                plugin.messenger().sendAuthState(player);
            }
            player.sendMessage(plugin.runtime().configs().messages().component(
                    "register.required", MessageSupport.placeholders(plugin, player.getUsername(), null, null)));
        });
        send(source, "admin.done");
    }

    private void setPassword(CommandSource source, String[] args) {
        if (!require(source, Permissions.PASSWORD_SET) || args.length < 3) {
            usage(source, "/ra setpassword <player> <password>");
            return;
        }
        if (!plugin.runtime().configs().config().allowAdminSetPassword()) {
            sendRaw(source, "Direct password setting is disabled. Use /ra resetpassword instead.");
            return;
        }
        plugin.logger().warn("Administrator " + actor(source) + " used setpassword; command logs may contain secrets.");
        Optional<AccountRecord> account = cracked(args[1]);
        if (account.isEmpty()) {
            send(source, "admin.not-found");
            return;
        }
        PasswordPolicy.Result validation = new PasswordPolicy(plugin.runtime().configs().config()).validate(args[2], args[2]);
        if (validation != PasswordPolicy.Result.OK) {
            sendRaw(source, "Password rejected by policy.");
            return;
        }
        char[] chars = PasswordHasher.chars(args[2]);
        String hash = new PasswordHasher(
                plugin.runtime().configs().config().argonMemoryKb(),
                plugin.runtime().configs().config().argonIterations(),
                plugin.runtime().configs().config().argonParallelism()
        ).hash(chars);
        PasswordHasher.wipe(chars);
        plugin.runtime().repository().setPassword(account.get().id(), hash, true);
        plugin.runtime().repository().audit(actor(source), "SET_PASSWORD", account.get().usernameNormalized(), "sessions-invalidated");
        send(source, "admin.done");
    }

    private void forceChange(CommandSource source, String[] args) {
        if (!require(source, Permissions.PASSWORD_RESET) || args.length < 2) {
            usage(source, "/ra forcechangepassword <player>");
            return;
        }
        Optional<AccountRecord> account = cracked(args[1]);
        if (account.isEmpty()) {
            send(source, "admin.not-found");
            return;
        }
        plugin.runtime().repository().setMustChangePassword(account.get().id(), true);
        plugin.runtime().repository().deleteSession(account.get().id());
        send(source, "admin.done");
    }

    private void forceLogout(CommandSource source, String[] args) {
        if (!require(source, Permissions.SESSION) || args.length < 2) {
            usage(source, "/ra forcelogout <player>");
            return;
        }
        plugin.runtime().auth().logout(args[1]);
        plugin.proxy().getPlayer(args[1]).ifPresent(player -> {
            PendingAuth pendingAuth = plugin.pending(player.getUniqueId());
            if (pendingAuth != null) {
                pendingAuth.unauthenticate();
            }
            plugin.messenger().sendAuthState(player);
            player.disconnect(plugin.runtime().configs().messages().component(
                    "logout.success", MessageSupport.placeholders(plugin, player.getUsername(), null, null)));
        });
        send(source, "admin.done");
    }

    private void lock(CommandSource source, String[] args, boolean locked) {
        if (!require(source, Permissions.ADMIN) || args.length < 2) {
            usage(source, locked ? "/ra lock <player>" : "/ra unlock <player>");
            return;
        }
        Optional<AccountRecord> account = plugin.runtime().repository().findByUsername(args[1]);
        if (account.isEmpty()) {
            send(source, "admin.not-found");
            return;
        }
        plugin.runtime().repository().setLocked(account.get().id(), locked);
        plugin.runtime().repository().audit(actor(source), locked ? "LOCK" : "UNLOCK", account.get().usernameNormalized(), "");
        if (locked) {
            plugin.proxy().getPlayer(args[1]).ifPresent(player -> player.disconnect(
                    plugin.runtime().configs().messages().kick("error.locked",
                            MessageSupport.placeholders(plugin, player.getUsername(), null, null))));
        }
        send(source, "admin.done");
    }

    private void rename(CommandSource source, String[] args) {
        if (!require(source, Permissions.ADMIN) || args.length < 3) {
            usage(source, "/ra rename <player> <newname>");
            return;
        }
        Optional<AccountRecord> account = cracked(args[1]);
        if (account.isEmpty() || !Usernames.isValid(args[2])) {
            send(source, "admin.not-found");
            return;
        }
        plugin.runtime().repository().updateUsername(account.get().id(), args[2]);
        plugin.runtime().repository().audit(actor(source), "RENAME", Usernames.normalize(args[2]), "from=" + args[1]);
        send(source, "admin.done");
    }

    private void session(CommandSource source, String[] args) {
        if (!require(source, Permissions.SESSION) || args.length < 2) {
            usage(source, "/ra session <info|remove|clearall|list|cleanup>");
            return;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "info" -> {
                if (args.length < 3) {
                    usage(source, "/ra session info <player>");
                    return;
                }
                Optional<AccountRecord> account = plugin.runtime().repository().findByUsername(args[2]);
                if (account.isEmpty()) {
                    send(source, "admin.not-found");
                    return;
                }
                Optional<SessionRecord> session = plugin.runtime().repository().findSession(account.get().id());
                sendRaw(source, session.map(value -> "ip=" + value.ip() + " expires=" + value.expiresAt()).orElse("no session"));
            }
            case "remove" -> {
                if (args.length < 3) {
                    usage(source, "/ra session remove <player>");
                    return;
                }
                plugin.runtime().repository().findByUsername(args[2])
                        .ifPresent(account -> plugin.runtime().repository().deleteSession(account.id()));
                send(source, "admin.done");
            }
            case "clearall" -> confirm(source, "session-clearall", args);
            case "list" -> {
                for (SessionRecord session : plugin.runtime().repository().listSessions()) {
                    sendRaw(source, "account=" + session.accountId() + " ip=" + session.ip() + " expires=" + session.expiresAt());
                }
            }
            case "cleanup" -> sendRaw(source, "Removed " + plugin.runtime().repository().cleanupExpiredSessions() + " expired sessions");
            default -> usage(source, "/ra session <info|remove|clearall|list|cleanup>");
        }
    }

    private void premium(CommandSource source, String[] args) {
        if (!require(source, Permissions.PREMIUM) || args.length < 2) {
            usage(source, "/ra premium <info|verify|reserve|unreserve|list>");
            return;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "info" -> {
                if (args.length < 3) {
                    usage(source, "/ra premium info <player>");
                    return;
                }
                boolean reserved = plugin.runtime().repository().isReserved(args[2]);
                Optional<AccountRecord> account = plugin.runtime().repository().findByUsername(args[2]);
                sendRaw(source, "reserved=" + reserved + " account=" + account.map(AccountRecord::type).map(Enum::name).orElse("none"));
            }
            case "verify" -> sendRaw(source, "Premium ownership is verified only through Minecraft session authentication on the premium hostname. Ask the player to reconnect there.");
            case "reserve" -> {
                if (args.length < 3) {
                    usage(source, "/ra premium reserve <username>");
                    return;
                }
                plugin.runtime().repository().reserveUsername(args[2], null, actor(source));
                plugin.runtime().repository().audit(actor(source), "RESERVE", Usernames.normalize(args[2]), "manual");
                send(source, "admin.done");
            }
            case "unreserve" -> confirm(source, "unreserve", args);
            case "list" -> plugin.runtime().repository().listReservations().forEach(name -> sendRaw(source, name));
            default -> usage(source, "/ra premium <info|verify|reserve|unreserve|list>");
        }
    }

    private void conflicts(CommandSource source) {
        if (!require(source, Permissions.CONFLICT)) {
            return;
        }
        for (ConflictRecord conflict : plugin.runtime().repository().unresolvedConflicts()) {
            sendRaw(source, conflict.id() + " " + conflict.usernameNormalized() + " premium=" + conflict.premiumUuid());
        }
    }

    private void conflict(CommandSource source, String[] args) {
        if (!require(source, Permissions.CONFLICT) || args.length < 2) {
            usage(source, "/ra conflict <info|resolve> <player> [action]");
            return;
        }
        if (args[1].equalsIgnoreCase("info") && args.length >= 3) {
            Optional<ConflictRecord> conflict = plugin.runtime().repository().findConflict(args[2]);
            sendRaw(source, conflict.map(value -> value.usernameNormalized() + " resolved=" + value.resolved()
                    + " premium=" + value.premiumUuid()).orElse("none"));
            return;
        }
        if (args[1].equalsIgnoreCase("resolve") && args.length >= 4) {
            confirm(source, "conflict-resolve", args);
            return;
        }
        usage(source, "/ra conflict resolve <player> <keep|rename|release|reserve|deny>");
    }

    private void attempts(CommandSource source, String[] args) {
        if (!require(source, Permissions.AUDIT) || args.length < 2) {
            usage(source, "/ra attempts <player>");
            return;
        }
        long since = Instant.now().minusSeconds(plugin.runtime().configs().config().loginCooldownSeconds()).toEpochMilli();
        sendRaw(source, "Failed attempts: " + plugin.runtime().repository().failedAttempts(args[1], since));
    }

    private void clearAttempts(CommandSource source, String[] args) {
        if (!require(source, Permissions.AUDIT) || args.length < 2) {
            usage(source, "/ra clearattempts <player>");
            return;
        }
        plugin.runtime().repository().clearAttempts(args[1]);
        send(source, "admin.done");
    }

    private void ipInfo(CommandSource source, String[] args) {
        if (!require(source, Permissions.AUDIT) || args.length < 2 || !IpAddresses.isValid(args[1])) {
            usage(source, "/ra ipinfo <ip>");
            return;
        }
        sendRaw(source, "blocked=" + plugin.runtime().repository().isIpBlocked(args[1]));
        plugin.runtime().repository().accountsByIp(args[1]).forEach(account -> sendRaw(source, account.username()));
    }

    private void ipBlock(CommandSource source, String[] args, boolean block) {
        if (!require(source, Permissions.ADMIN) || args.length < 2 || !IpAddresses.isValid(args[1])) {
            usage(source, block ? "/ra ipblock <ip>" : "/ra ipunblock <ip>");
            return;
        }
        if (block) {
            plugin.runtime().repository().blockIp(args[1], "manual", actor(source));
        } else {
            plugin.runtime().repository().unblockIp(args[1]);
        }
        plugin.runtime().repository().audit(actor(source), block ? "IP_BLOCK" : "IP_UNBLOCK", args[1], "");
        send(source, "admin.done");
    }

    private void audit(CommandSource source, String[] args) {
        if (!require(source, Permissions.AUDIT) || args.length < 2) {
            usage(source, "/ra audit <player>");
            return;
        }
        plugin.runtime().repository().auditFor(args[1], 15).forEach(line -> sendRaw(source, line));
    }

    private void stats(CommandSource source) {
        if (!require(source, Permissions.INFO)) {
            return;
        }
        sendRaw(source, "accounts=" + plugin.runtime().repository().countAccounts()
                + " premium=" + plugin.runtime().repository().countByType(me.ritanium.riveauth.api.AccountType.PREMIUM)
                + " cracked=" + plugin.runtime().repository().countByType(me.ritanium.riveauth.api.AccountType.CRACKED)
                + " sessions=" + plugin.runtime().repository().countSessions()
                + " conflicts=" + plugin.runtime().repository().countConflicts());
    }

    private void database(CommandSource source, String[] args) {
        if (!require(source, Permissions.DATABASE) || args.length < 2) {
            usage(source, "/ra database <status|backup|cleanup>");
            return;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "status" -> sendRaw(source, plugin.runtime().database().healthy() ? "database=ok" : "database=down");
            case "backup" -> backup(source);
            case "cleanup" -> sendRaw(source, "Removed " + plugin.runtime().repository()
                    .cleanup(plugin.runtime().configs().config().retentionDays()) + " obsolete records");
            default -> usage(source, "/ra database <status|backup|cleanup>");
        }
    }

    private void backup(CommandSource source) {
        try {
            Path dir = plugin.runtime().configs().dataDirectory().resolve("backups");
            Files.createDirectories(dir);
            if (plugin.runtime().database().sqlite()) {
                Path sourceDb = plugin.runtime().configs().dataDirectory()
                        .resolve(plugin.runtime().configs().config().sqliteFile());
                Path target = dir.resolve("riveauth-" + Instant.now().toEpochMilli() + ".db");
                Files.copy(sourceDb, target);
                sendRaw(source, "Backup written to " + target.getFileName());
            } else {
                sendRaw(source, "Use your MySQL/MariaDB backup tooling for networked databases.");
            }
        } catch (Exception ex) {
            plugin.logger().error("Backup failed", ex);
            sendRaw(source, "Backup failed.");
        }
    }

    private void reload(CommandSource source) {
        if (!require(source, Permissions.RELOAD)) {
            return;
        }
        try {
            plugin.runtime().configs().reloadMessagesAndSafeConfig();
            send(source, "admin.reloaded");
        } catch (Exception ex) {
            plugin.logger().error("Reload failed", ex);
            sendRaw(source, "Reload failed.");
        }
    }

    private void debug(CommandSource source) {
        if (!require(source, Permissions.DEBUG)) {
            return;
        }
        boolean next = !plugin.logger().debugEnabled();
        plugin.logger().setDebug(next);
        send(source, next ? "admin.debug-on" : "admin.debug-off");
    }

    private void spawn(CommandSource source, String[] args) {
        if (!require(source, Permissions.SPAWN)) {
            return;
        }
        String sub = args[0].equalsIgnoreCase("setloginsppawn") ? "setloginspawn" : args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("setup") || sub.equals("checksetup")) {
            boolean auth = plugin.proxy().getServer(plugin.runtime().configs().config().authServer()).isPresent();
            boolean lobby = plugin.proxy().getServer(plugin.runtime().configs().config().defaultServer()).isPresent();
            source.sendMessage(plugin.runtime().configs().messages().component(
                    "admin.setup",
                    MessageSupport.placeholders(plugin, actor(source), "reason",
                            plugin.runtime().configs().config().defaultServer())
            ));
            if (auth && lobby && plugin.runtime().configs().config().sharedSecret().length() >= 16) {
                send(source, "admin.checksetup-ok");
            } else {
                source.sendMessage(plugin.runtime().configs().messages().component(
                        "admin.checksetup-problem",
                        MessageSupport.placeholders(plugin, actor(source), "reason",
                                "auth=" + auth + " default=" + lobby)
                ));
            }
            return;
        }
        if (sub.equals("setauthserver") && args.length >= 2) {
            sendRaw(source, "Set network.auth-server to '" + args[1] + "' in config.yml and restart.");
            return;
        }
        if (sub.equals("setdefaultserver") && args.length >= 2) {
            sendRaw(source, "Set network.default-server to '" + args[1] + "' in config.yml and restart.");
            return;
        }
        if (!(source instanceof Player player)) {
            send(source, "error.players-only");
            return;
        }
        plugin.messenger().sendSpawnCommand(player, String.join(" ", args));
        sendRaw(source, "Forwarded spawn command to the backend.");
    }

    private void confirm(CommandSource source, String action, String[] args) {
        pending.put(actor(source), new PendingAction(action, args, Instant.now().plusSeconds(30)));
        send(source, "error.confirm");
    }

    private void confirmPending(CommandSource source) {
        PendingAction action = pending.remove(actor(source));
        if (action == null || action.expires().isBefore(Instant.now())) {
            send(source, "error.nothing-to-confirm");
            return;
        }
        switch (action.action()) {
            case "unregister", "deleteaccount" -> {
                Optional<AccountRecord> account = plugin.runtime().repository().findByUsername(action.args()[1]);
                if (account.isPresent() && account.get().cracked()) {
                    plugin.runtime().repository().deleteAccount(account.get().id());
                    plugin.runtime().repository().audit(actor(source), "DELETE_ACCOUNT", account.get().usernameNormalized(),
                            "reservation-retained");
                }
            }
            case "session-clearall" -> plugin.runtime().repository().clearSessions();
            case "unreserve" -> {
                if (action.args().length >= 3) {
                    plugin.runtime().repository().unreserveUsername(action.args()[2]);
                    plugin.runtime().repository().audit(actor(source), "UNRESERVE", Usernames.normalize(action.args()[2]), "");
                }
            }
            case "conflict-resolve" -> resolveConflict(source, action.args());
            default -> {
            }
        }
        send(source, "admin.done");
    }

    private void resolveConflict(CommandSource source, String[] args) {
        Optional<ConflictRecord> conflict = plugin.runtime().repository().findConflict(args[2]);
        Optional<AccountRecord> cracked = plugin.runtime().repository().findByUsername(args[2]);
        if (conflict.isEmpty()) {
            sendRaw(source, "No conflict found.");
            return;
        }
        String action = args[3].toLowerCase(Locale.ROOT);
        switch (action) {
            case "keep" -> {
            }
            case "rename" -> {
                if (cracked.isPresent()) {
                    plugin.runtime().repository().updateUsername(cracked.get().id(), cracked.get().username() + "_old");
                }
            }
            case "release" -> cracked.ifPresent(account -> plugin.runtime().repository().deleteAccount(account.id()));
            case "reserve" -> plugin.runtime().repository().reserveUsername(args[2], conflict.get().premiumUuid(), actor(source));
            case "deny" -> {
            }
            default -> {
                sendRaw(source, "Unknown action.");
                return;
            }
        }
        plugin.runtime().repository().resolveConflict(conflict.get().id(), action, actor(source));
        plugin.runtime().repository().audit(actor(source), "CONFLICT_RESOLVE", Usernames.normalize(args[2]), action);
    }

    private void cancel(CommandSource source) {
        pending.remove(actor(source));
        send(source, "error.cancelled");
    }

    private Optional<AccountRecord> cracked(String username) {
        return plugin.runtime().repository().findByUsername(username).filter(AccountRecord::cracked);
    }

    private boolean require(CommandSource source, String permission) {
        if (Permissions.has(source, permission)) {
            return true;
        }
        send(source, "error.no-permission");
        return false;
    }

    private void send(CommandSource source, String key) {
        source.sendMessage(plugin.runtime().configs().messages().component(
                key, MessageSupport.placeholders(plugin, actor(source), null, null)));
    }

    private void sendRaw(CommandSource source, String text) {
        source.sendMessage(net.kyori.adventure.text.Component.text(text));
    }

    private void usage(CommandSource source, String usage) {
        source.sendMessage(plugin.runtime().configs().messages().component(
                "error.usage", MessageSupport.placeholders(plugin, actor(source), "reason", usage)));
    }

    private static String actor(CommandSource source) {
        return source instanceof Player player ? player.getUsername() : "CONSOLE";
    }

    private static int parsePage(String value) {
        try {
            return Math.max(1, Integer.parseInt(value));
        } catch (NumberFormatException ex) {
            return 1;
        }
    }

    @Override
    public List<String> suggest(Invocation invocation) {
        String[] args = invocation.arguments();
        if (args.length <= 1) {
            return filter(List.of("help", "info", "accounts", "search", "register", "unregister", "resetpassword",
                    "setpassword", "forcechangepassword", "forcelogout", "lock", "unlock", "rename", "deleteaccount",
                    "session", "premium", "conflicts", "conflict", "attempts", "clearattempts", "ipinfo", "ipblock",
                    "ipunblock", "audit", "stats", "database", "reload", "version", "debug", "confirm", "cancel",
                    "setup", "checksetup", "setspawn", "spawn"), args.length == 0 ? "" : args[0]);
        }
        return List.of();
    }

    private static List<String> filter(List<String> values, String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        List<String> result = new ArrayList<>();
        for (String value : values) {
            if (value.startsWith(lower)) {
                result.add(value);
            }
        }
        return result;
    }

    private record PendingAction(String action, String[] args, Instant expires) {
    }
}
