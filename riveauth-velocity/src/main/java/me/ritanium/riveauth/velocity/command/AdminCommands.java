package me.ritanium.riveauth.velocity.command;

import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.proxy.Player;
import me.ritanium.riveauth.RiveAuthVersion;
import me.ritanium.riveauth.api.AccountType;
import me.ritanium.riveauth.auth.AuthService;
import me.ritanium.riveauth.command.AccountsListing;
import me.ritanium.riveauth.command.AdminListing;
import me.ritanium.riveauth.command.AdminCompletions;
import me.ritanium.riveauth.command.AdminConfirmations;
import me.ritanium.riveauth.command.AdminPending;
import me.ritanium.riveauth.command.AdminStates;
import me.ritanium.riveauth.command.AdminUsage;
import me.ritanium.riveauth.util.AdminTimes;
import me.ritanium.riveauth.util.InfoPlaceholders;
import me.ritanium.riveauth.database.model.AccountRecord;
import me.ritanium.riveauth.database.model.AuditEntry;
import me.ritanium.riveauth.database.model.ConflictRecord;
import me.ritanium.riveauth.database.model.SessionRecord;
import me.ritanium.riveauth.security.PasswordHasher;
import me.ritanium.riveauth.security.PasswordPolicy;
import me.ritanium.riveauth.util.IpAddresses;
import me.ritanium.riveauth.util.Usernames;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import me.ritanium.riveauth.util.DisplayNames;
import me.ritanium.riveauth.util.SubjectPlaceholders;
import me.ritanium.riveauth.velocity.RiveAuthVelocityPlugin;
import me.ritanium.riveauth.velocity.auth.PendingAuth;
import me.ritanium.riveauth.velocity.service.MessageSupport;

public final class AdminCommands implements SimpleCommand {
    private final RiveAuthVelocityPlugin plugin;
    private final Map<String, PendingAction> pending = new ConcurrentHashMap<>();
    private final ThreadLocal<String> typedAlias = new ThreadLocal<>();

    public AdminCommands(RiveAuthVelocityPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void execute(Invocation invocation) {
        CommandSource source = invocation.source();
        String alias = invocation.alias();
        String[] args = invocation.arguments();
        plugin.runAsync(() -> handle(source, alias, args));
    }

    private void handle(CommandSource source, String alias, String[] args) {
        typedAlias.set(alias);
        try {
            handleCommand(source, alias, args);
        } finally {
            typedAlias.remove();
        }
    }

    private void handleCommand(CommandSource source, String alias, String[] args) {
        if (!Permissions.canUseAdmin(source)) {
            unknown(source, alias, args);
            return;
        }
        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            source.sendMessage(plugin.runtime().configs().messages().kick("help.admin", values(source)));
            return;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "info" -> info(source, args);
            case "accounts" -> accounts(source, args);
            case "search" -> search(source, args);
            case "register" -> adminRegister(source, args);
            case "unregister" -> confirm(source, "unregister", args);
            case "setpassword" -> setPassword(source, args);
            case "forcechangepassword" -> forceChange(source, args);
            case "forcelogout" -> forceLogout(source, args);
            case "lock" -> lock(source, args, true, false);
            case "unlock" -> lock(source, args, false, false);
            case "block" -> lock(source, args, true, true);
            case "unblock" -> lock(source, args, false, true);
            case "rename" -> rename(source, args);
            case "deleteaccount" -> deleteAccount(source, args);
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
            case "version" -> send(source, "admin.version", Map.of("version", RiveAuthVersion.VERSION));
            case "debug" -> debug(source);
            case "confirm" -> confirmPending(source);
            case "cancel" -> cancel(source);
            case "setup", "checksetup", "setspawn", "spawn", "delspawn", "setloginspawn", "setloginsppawn",
                 "setregisterspawn", "setafterspawn", "setauthserver", "setdefaultserver" -> spawn(source, args);
            default -> usage(source, "help");
        }
    }

    private void info(CommandSource source, String[] args) {
        if (!require(source, Permissions.INFO)) {
            return;
        }
        if (args.length < 2) {
            usage(source, "info <player>");
            return;
        }
        Optional<AccountRecord> account = plugin.runtime().repository().findByUsername(args[1]);
        if (account.isEmpty()) {
            send(source, "admin.not-found");
            return;
        }
        AccountRecord record = account.get();
        boolean online = plugin.proxy().getPlayer(record.username()).isPresent()
                || plugin.proxy().getPlayer(args[1]).isPresent();
        Optional<SessionRecord> session = plugin.runtime().repository().findSession(record.id());
        boolean sessionActive = session.isPresent() && !session.get().expired(Instant.now());
        send(source, "admin.info", InfoPlaceholders.of(
                record,
                online,
                sessionActive,
                record.premiumUuid() == null ? record.offlineUuid().toString() : record.premiumUuid().toString()
        ));
    }

    private void accounts(CommandSource source, String[] args) {
        if (!require(source, Permissions.INFO)) {
            return;
        }
        int page = args.length > 1 ? parsePage(args[1]) : 1;
        int total = plugin.runtime().repository().countAccounts();
        int pages = Math.max(1, (int) Math.ceil(total / 10.0));
        Map<String, String> pageValues = AccountsListing.pageValues(page, pages, total);
        List<AccountRecord> records = plugin.runtime().repository().listAccounts((page - 1) * 10, 10);
        sendAccounts(source, pageValues, records);
    }

    private void sendAccounts(CommandSource source, Map<String, String> pageValues, List<AccountRecord> records) {
        List<String> names = records.stream().map(AccountRecord::username).toList();
        boolean needsPrefix = needsDisplayName("admin.accounts-header", "admin.account-line", "admin.accounts-footer");
        if (!needsPrefix || names.stream().allMatch(plugin::displayNameReady)) {
            replyAccounts(source, pageValues, records);
            return;
        }
        java.util.concurrent.CompletableFuture<?>[] lookups = names.stream()
                .map(plugin::resolveDisplayNameAsync)
                .toArray(java.util.concurrent.CompletableFuture[]::new);
        java.util.concurrent.CompletableFuture.allOf(lookups).whenComplete((ignored, error) ->
                replyAccounts(source, pageValues, records));
    }

    private void replyAccounts(CommandSource source, Map<String, String> pageValues, List<AccountRecord> records) {
        Map<String, String> headerValues = values(source);
        headerValues.putAll(pageValues);
        List<String> lines = AccountsListing.lines(
                plugin.runtime().configs().messages(),
                headerValues,
                records,
                record -> {
                    Map<String, String> line = new HashMap<>(headerValues);
                    line.put("username", record.username());
                    line.put("account_type", record.type().name());
                    line.put("id", String.valueOf(record.id()));
                    line.put("reason", String.valueOf(record.id()));
                    applyRequested(line, record.username(), plugin.displayNameForReply(record.username()));
                    return line;
                }
        );
        source.sendMessage(plugin.runtime().configs().messages().join(lines));
    }

    private void search(CommandSource source, String[] args) {
        if (!require(source, Permissions.INFO)) {
            return;
        }
        if (args.length < 2) {
            usage(source, "search <username>");
            return;
        }
        List<AccountRecord> matches = plugin.runtime().repository().search(args[1]);
        if (matches.isEmpty()) {
            send(source, "admin.search-empty");
            return;
        }
        Map<String, String> headerValues = values(source);
        List<String> lines = AdminListing.lines(
                plugin.runtime().configs().messages(),
                "admin.search-header",
                "admin.search-line",
                "admin.search-footer",
                headerValues,
                matches,
                record -> {
                    Map<String, String> line = new HashMap<>(headerValues);
                    line.put("username", record.username());
                    line.put("account_type", record.type().name());
                    applyRequested(line, record.username(), plugin.displayNameForReply(record.username()));
                    return line;
                }
        );
        source.sendMessage(plugin.runtime().configs().messages().join(lines));
    }

    private void adminRegister(CommandSource source, String[] args) {
        if (!require(source, Permissions.REGISTER)) {
            return;
        }
        if (args.length < 2) {
            usage(source, "register <player>");
            return;
        }
        AuthService.CommandResult result = plugin.runtime().auth().createPendingCracked(args[1], "admin");
        if (!result.success()) {
            send(source, result.messageKey(), Map.of("username", args[1]));
            return;
        }
        Optional<Player> player = plugin.proxy().getPlayer(args[1]);
        send(source, player.isPresent() ? "admin.register-created" : "admin.register-offline", Map.of("username", args[1]));
        player.ifPresent(online -> online.sendMessage(plugin.runtime().configs().messages().component(
                "register.pending", MessageSupport.placeholders(plugin, online.getUsername(), null, null))));
        plugin.runtime().repository().audit(actor(source), "ADMIN_REGISTER", Usernames.normalize(args[1]), "pending-password");
    }

    private void setPassword(CommandSource source, String[] args) {
        if (!require(source, Permissions.PASSWORD_SET)) {
            return;
        }
        if (args.length < 3) {
            usage(source, "setpassword <player> <password>");
            return;
        }
        if (!plugin.runtime().configs().config().allowAdminSetPassword()) {
            send(source, "password.set-disabled");
            return;
        }
        send(source, "password.set-warning");
        plugin.logger().warn("Administrator " + actor(source) + " used setpassword; command logs may contain secrets.");
        Optional<AccountRecord> account = cracked(args[1]);
        if (account.isEmpty()) {
            send(source, "admin.setpassword-missing", Map.of("username", args[1]));
            return;
        }
        PasswordPolicy.Result validation = new PasswordPolicy(plugin.runtime().configs().config()).validate(args[2], args[2]);
        if (validation != PasswordPolicy.Result.OK) {
            send(source, "admin.setpassword-invalid");
            return;
        }
        char[] chars = PasswordHasher.chars(args[2]);
        PasswordHasher hasher = new PasswordHasher(
                plugin.runtime().configs().config().argonMemoryKb(),
                plugin.runtime().configs().config().argonIterations(),
                plugin.runtime().configs().config().argonParallelism()
        );
        if (hasher.verify(chars, account.get().passwordHash())) {
            PasswordHasher.wipe(chars);
            send(source, "admin.setpassword-same", Map.of("username", account.get().username()));
            return;
        }
        String hash = hasher.hash(chars);
        PasswordHasher.wipe(chars);
        plugin.runtime().repository().setPassword(account.get().id(), hash, true);
        plugin.runtime().repository().audit(actor(source), "SET_PASSWORD", account.get().usernameNormalized(), "sessions-invalidated");
        send(source, "admin.setpassword-success", Map.of("username", account.get().username()));
    }

    private void forceChange(CommandSource source, String[] args) {
        if (!require(source, Permissions.PASSWORD_RESET)) {
            return;
        }
        if (args.length < 2) {
            usage(source, "forcechangepassword <player>");
            return;
        }
        Optional<AccountRecord> account = cracked(args[1]);
        if (account.isEmpty()) {
            send(source, "admin.forcechange-missing", Map.of("username", args[1]));
            return;
        }
        if (AdminStates.alreadyMustChange(account.get())) {
            send(source, "admin.forcechange-already", Map.of("username", account.get().username()));
            return;
        }
        plugin.runtime().repository().setMustChangePassword(account.get().id(), true);
        plugin.runtime().repository().audit(actor(source), "FORCE_CHANGE_PASSWORD", account.get().usernameNormalized(), "login-required");
        plugin.proxy().getPlayer(args[1]).ifPresent(player -> {
            PendingAuth pendingAuth = plugin.pending(player.getUniqueId());
            if (pendingAuth != null) {
                pendingAuth.unauthenticate();
                pendingAuth.setMustChangePassword(true);
                plugin.messenger().sendAuthState(player);
                plugin.ensureLoginChallenge(player);
            }
            player.sendMessage(plugin.runtime().configs().messages().component(
                    "login.must-change", MessageSupport.placeholders(plugin, player.getUsername(), null, null)));
        });
        send(source, "admin.forcechange-success", Map.of("username", account.get().username()));
    }

    private void forceLogout(CommandSource source, String[] args) {
        if (!require(source, Permissions.SESSION)) {
            return;
        }
        if (args.length < 2) {
            usage(source, "forcelogout <player>");
            return;
        }
        Optional<AccountRecord> account = plugin.runtime().repository().findByUsername(args[1]);
        if (account.isEmpty()) {
            send(source, "admin.forcelogout-missing", Map.of("username", args[1]));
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
        send(source, "admin.forcelogout-success", Map.of("username", account.get().username()));
    }

    private void lock(CommandSource source, String[] args, boolean locked, boolean blockWording) {
        if (!require(source, Permissions.ADMIN)) {
            return;
        }
        if (args.length < 2) {
            usage(source, blockWording
                    ? (locked ? "block <player>" : "unblock <player>")
                    : (locked ? "lock <player>" : "unlock <player>"));
            return;
        }
        Optional<AccountRecord> account = plugin.runtime().repository().findByUsername(args[1]);
        if (account.isEmpty()) {
            send(source, "admin.lock-missing", Map.of("username", args[1]));
            return;
        }
        if (locked && AdminStates.alreadyLocked(account.get())) {
            send(source, blockWording ? "admin.block-already" : "admin.lock-already",
                    Map.of("username", account.get().username()));
            return;
        }
        if (!locked && AdminStates.alreadyUnlocked(account.get())) {
            send(source, blockWording ? "admin.unblock-not-blocked" : "admin.unlock-not-locked",
                    Map.of("username", account.get().username()));
            return;
        }
        plugin.runtime().repository().setLocked(account.get().id(), locked);
        plugin.runtime().repository().audit(actor(source), locked ? "LOCK" : "UNLOCK", account.get().usernameNormalized(), "");
        if (locked) {
            plugin.proxy().getPlayer(args[1]).ifPresent(player -> player.disconnect(
                    plugin.runtime().configs().messages().kick("error.locked",
                            MessageSupport.placeholders(plugin, player.getUsername(), null, null))));
        }
        String success = locked
                ? (blockWording ? "admin.block-success" : "admin.lock-success")
                : (blockWording ? "admin.unblock-success" : "admin.unlock-success");
        send(source, success, Map.of("username", account.get().username()));
    }

    private void rename(CommandSource source, String[] args) {
        if (!require(source, Permissions.ADMIN)) {
            return;
        }
        if (args.length < 3) {
            usage(source, "rename <player> <newname>");
            return;
        }
        Optional<AccountRecord> account = cracked(args[1]);
        if (account.isEmpty()) {
            send(source, "admin.rename-missing", Map.of("username", args[1]));
            return;
        }
        if (!Usernames.isValid(args[2])) {
            send(source, "admin.rename-invalid");
            return;
        }
        try {
            plugin.runtime().repository().updateUsername(account.get().id(), args[2]);
        } catch (RuntimeException ex) {
            send(source, "admin.rename-taken", Map.of("username", args[2]));
            return;
        }
        plugin.runtime().repository().audit(actor(source), "RENAME", Usernames.normalize(args[2]),
                "from=" + args[1] + " uuid=" + account.get().offlineUuid());
        send(source, "admin.rename-success", Map.of("username", args[1], "reason", args[2]));
    }

    private void session(CommandSource source, String[] args) {
        if (!require(source, Permissions.SESSION)) {
            return;
        }
        if (args.length < 2) {
            usage(source, "session info/remove/clearall/list/cleanup");
            return;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "info" -> {
                if (args.length < 3) {
                    usage(source, "session info <player>");
                    return;
                }
                Optional<AccountRecord> account = plugin.runtime().repository().findByUsername(args[2]);
                if (account.isEmpty()) {
                    send(source, "admin.not-found");
                    return;
                }
                Optional<SessionRecord> session = plugin.runtime().repository().findSession(account.get().id());
                if (session.isEmpty()) {
                    send(source, "admin.session-none", Map.of("username", args[2]));
                    return;
                }
                send(source, "admin.session-info", Map.of(
                        "username", args[2],
                        "ip", session.get().ip(),
                        "reason", session.get().ip(),
                        "time", AdminTimes.format(session.get().expiresAt())
                ));
            }
            case "remove" -> {
                if (args.length < 3) {
                    usage(source, "session remove <player>");
                    return;
                }
                Optional<AccountRecord> account = plugin.runtime().repository().findByUsername(args[2]);
                if (account.isEmpty()) {
                    send(source, "admin.session-remove-missing", Map.of("username", args[2]));
                    return;
                }
                if (plugin.runtime().repository().findSession(account.get().id()).isEmpty()) {
                    send(source, "admin.session-remove-none", Map.of("username", account.get().username()));
                    return;
                }
                plugin.runtime().repository().deleteSession(account.get().id());
                send(source, "admin.session-removed", Map.of("username", account.get().username()));
            }
            case "clearall" -> confirm(source, "session-clearall", args);
            case "list" -> {
                List<SessionRecord> sessions = plugin.runtime().repository().listSessions();
                if (sessions.isEmpty()) {
                    send(source, "admin.session-empty");
                    return;
                }
                Map<String, String> headerValues = values(source);
                java.util.Map<Long, String> usernames = plugin.runtime().repository().usernamesByIds(
                        sessions.stream().map(SessionRecord::accountId).toList());
                List<String> lines = AdminListing.lines(
                        plugin.runtime().configs().messages(),
                        "admin.session-header",
                        "admin.session-line",
                        "admin.session-footer",
                        headerValues,
                        sessions,
                        session -> {
                            Map<String, String> line = new HashMap<>(headerValues);
                            String username = usernames.getOrDefault(session.accountId(), String.valueOf(session.accountId()));
                            line.put("username", username);
                            line.put("id", String.valueOf(session.accountId()));
                            line.put("reason", String.valueOf(session.accountId()));
                            line.put("ip", session.ip());
                            line.put("uuid", session.ip());
                            line.put("time", AdminTimes.format(session.expiresAt()));
                            applyRequested(line, username, plugin.displayNameForReply(username));
                            return line;
                        }
                );
                source.sendMessage(plugin.runtime().configs().messages().join(lines));
            }
            case "cleanup" -> send(source, "admin.session-cleanup", Map.of(
                    "attempts", String.valueOf(plugin.runtime().repository().cleanupExpiredSessions())));
            default -> usage(source, "session info/remove/clearall/list/cleanup");
        }
    }

    private void premium(CommandSource source, String[] args) {
        if (!require(source, Permissions.PREMIUM)) {
            return;
        }
        if (args.length < 2) {
            usage(source, "premium info/verify/reserve/unreserve/list");
            return;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "info" -> {
                if (args.length < 3) {
                    usage(source, "premium info <player>");
                    return;
                }
                boolean reserved = plugin.runtime().repository().isReserved(args[2]);
                Optional<AccountRecord> account = plugin.runtime().repository().findByUsername(args[2]);
                send(source, "admin.premium-info", Map.of(
                        "username", args[2],
                        "reserved", String.valueOf(reserved),
                        "reason", String.valueOf(reserved),
                        "account_type", account.map(AccountRecord::type).map(Enum::name).orElse("none"),
                        "uuid", account.flatMap(value -> Optional.ofNullable(value.premiumUuid())).map(Object::toString).orElse("-")
                ));
            }
            case "verify" -> verifyPremium(source, args);
            case "reserve" -> {
                if (args.length < 3) {
                    usage(source, "premium reserve <username>");
                    return;
                }
                if (!Usernames.isValid(args[2])) {
                    send(source, "admin.premium-reserve-invalid");
                    return;
                }
                if (plugin.runtime().repository().isReserved(args[2])) {
                    send(source, "admin.premium-already-reserved", Map.of("username", args[2]));
                    return;
                }
                plugin.runtime().repository().reserveUsername(args[2], null, actor(source));
                plugin.runtime().repository().audit(actor(source), "RESERVE", Usernames.normalize(args[2]), "manual");
                send(source, "admin.premium-reserved", Map.of("username", args[2]));
            }
            case "unreserve" -> confirm(source, "unreserve", args);
            case "list" -> {
                List<String> names = plugin.runtime().repository().listReservations();
                if (names.isEmpty()) {
                    send(source, "admin.premium-list-empty");
                    return;
                }
                Map<String, String> headerValues = values(source);
                List<String> lines = AdminListing.lines(
                        plugin.runtime().configs().messages(),
                        "admin.premium-list-header",
                        "admin.premium-list-line",
                        "admin.premium-list-footer",
                        headerValues,
                        names,
                        name -> {
                            Map<String, String> line = new HashMap<>(headerValues);
                            line.put("username", name);
                            applyRequested(line, name, plugin.displayNameForReply(name));
                            return line;
                        }
                );
                source.sendMessage(plugin.runtime().configs().messages().join(lines));
            }
            default -> usage(source, "premium info/verify/reserve/unreserve/list");
        }
    }

    private void verifyPremium(CommandSource source, String[] args) {
        if (args.length < 3) {
            usage(source, "premium verify <player>");
            return;
        }
        Optional<Player> online = plugin.proxy().getPlayer(args[2]);
        if (online.isEmpty()) {
            send(source, "admin.premium-verify-reconnect", Map.of("username", args[2]));
            plugin.runtime().repository().audit(actor(source), "PREMIUM_VERIFY", Usernames.normalize(args[2]), "awaiting-reconnect");
            return;
        }
        Player player = online.get();
        if (!player.isOnlineMode()) {
            send(source, "admin.premium-verify-offline-mode", Map.of("username", player.getUsername()));
            return;
        }
        Optional<AccountRecord> account = plugin.runtime().repository().findByUsername(player.getUsername());
        if (account.isPresent() && account.get().premiumUuid() != null
                && !account.get().premiumUuid().equals(player.getUniqueId())) {
            send(source, "admin.premium-verify-mismatch", Map.of("username", player.getUsername(), "uuid", player.getUniqueId().toString()));
            return;
        }
        send(source, "admin.premium-verify-online", Map.of("username", player.getUsername(), "uuid", player.getUniqueId().toString()));
        plugin.runtime().repository().audit(actor(source), "PREMIUM_VERIFY", Usernames.normalize(player.getUsername()),
                "verified-uuid=" + player.getUniqueId());
    }

    private void conflicts(CommandSource source) {
        if (!require(source, Permissions.CONFLICT)) {
            return;
        }
        List<ConflictRecord> conflicts = plugin.runtime().repository().unresolvedConflicts();
        if (conflicts.isEmpty()) {
            send(source, "admin.conflict-none");
            return;
        }
        send(source, "admin.conflict-header");
        for (ConflictRecord conflict : conflicts) {
            send(source, "admin.conflict-line", Map.of(
                    "username", conflict.usernameNormalized(),
                    "id", String.valueOf(conflict.id()),
                    "reason", String.valueOf(conflict.id()),
                    "uuid", conflict.premiumUuid().toString()
            ));
        }
    }

    private void conflict(CommandSource source, String[] args) {
        if (!require(source, Permissions.CONFLICT)) {
            return;
        }
        if (args.length < 2) {
            usage(source, "conflict info/resolve <player> [action]");
            return;
        }
        if (args[1].equalsIgnoreCase("info") && args.length >= 3) {
            Optional<ConflictRecord> conflict = plugin.runtime().repository().findConflict(args[2]);
            if (conflict.isEmpty()) {
                send(source, "admin.conflict-missing", Map.of("username", args[2]));
                return;
            }
            send(source, "admin.conflict-info", Map.of(
                    "username", conflict.get().usernameNormalized(),
                    "resolved", String.valueOf(conflict.get().resolved()),
                    "reason", String.valueOf(conflict.get().resolved()),
                    "uuid", conflict.get().premiumUuid().toString(),
                    "account_type", conflict.get().crackedAccountId() == null ? "none" : String.valueOf(conflict.get().crackedAccountId())
            ));
            return;
        }
        if (args[1].equalsIgnoreCase("resolve") && args.length >= 4) {
            String action = args[3].toLowerCase(Locale.ROOT);
            if (action.equals("rename") && (args.length < 5 || !Usernames.isValid(args[4]))) {
                send(source, "admin.conflict-rename-needed");
                return;
            }
            confirm(source, "conflict-resolve", args);
            return;
        }
        usage(source, "conflict resolve <player> keep/rename [newname]/release/reserve/deny");
    }

    private void attempts(CommandSource source, String[] args) {
        if (!require(source, Permissions.AUDIT)) {
            return;
        }
        if (args.length < 2) {
            usage(source, "attempts <player>");
            return;
        }
        long since = Instant.now().minusSeconds(plugin.runtime().configs().config().loginCooldownSeconds()).toEpochMilli();
        send(source, "admin.attempts", Map.of(
                "username", args[1],
                "attempts", String.valueOf(plugin.runtime().repository().failedAttempts(args[1], since))
        ));
    }

    private void clearAttempts(CommandSource source, String[] args) {
        if (!require(source, Permissions.AUDIT)) {
            return;
        }
        if (args.length < 2) {
            usage(source, "clearattempts <player>");
            return;
        }
        Optional<AccountRecord> account = plugin.runtime().repository().findByUsername(args[1]);
        boolean reserved = plugin.runtime().repository().isReserved(args[1]);
        if (!AdminStates.knownForAttempts(account.orElse(null), reserved)) {
            send(source, "admin.clearattempts-missing", Map.of("username", args[1]));
            return;
        }
        plugin.runtime().repository().clearAttempts(args[1]);
        send(source, "admin.attempts-cleared", Map.of("username", args[1]));
    }

    private void ipInfo(CommandSource source, String[] args) {
        if (!require(source, Permissions.AUDIT)) {
            return;
        }
        if (args.length < 2 || !IpAddresses.isValid(args[1])) {
            send(source, "error.invalid-ip");
            return;
        }
        boolean blocked = plugin.runtime().repository().isIpBlocked(args[1]);
        send(source, "admin.ip-info", Map.of(
                "ip", args[1],
                "reason", args[1],
                "blocked", String.valueOf(blocked),
                "attempts", String.valueOf(blocked)
        ));
        List<AccountRecord> accounts = plugin.runtime().repository().accountsByIp(args[1]);
        if (accounts.isEmpty()) {
            send(source, "admin.ip-empty");
            return;
        }
        accounts.forEach(account -> send(source, "admin.ip-account", Map.of("username", account.username())));
    }

    private void ipBlock(CommandSource source, String[] args, boolean block) {
        if (!require(source, Permissions.ADMIN)) {
            return;
        }
        if (args.length < 2 || !IpAddresses.isValid(args[1])) {
            usage(source, block ? "ipblock <ip>" : "ipunblock <ip>");
            return;
        }
        boolean alreadyBlocked = plugin.runtime().repository().isIpBlocked(args[1]);
        if (block && alreadyBlocked) {
            send(source, "admin.ip-already-blocked", Map.of("ip", args[1]));
            return;
        }
        if (!block && !alreadyBlocked) {
            send(source, "admin.ip-not-blocked", Map.of("ip", args[1]));
            return;
        }
        if (block) {
            plugin.runtime().repository().blockIp(args[1], "manual", actor(source));
        } else {
            plugin.runtime().repository().unblockIp(args[1]);
        }
        plugin.runtime().repository().audit(actor(source), block ? "IP_BLOCK" : "IP_UNBLOCK", args[1], "");
        send(source, block ? "admin.ip-blocked" : "admin.ip-unblocked", Map.of("ip", args[1]));
    }

    private void audit(CommandSource source, String[] args) {
        if (!require(source, Permissions.AUDIT)) {
            return;
        }
        if (args.length < 2) {
            usage(source, "audit <player>");
            return;
        }
        List<AuditEntry> rows = plugin.runtime().repository().auditEntries(args[1], 15);
        if (rows.isEmpty()) {
            send(source, "admin.audit-empty", Map.of("username", args[1]));
            return;
        }
        sendAudit(source, args[1], rows);
    }

    private void sendAudit(CommandSource source, String username, List<AuditEntry> rows) {
        Map<String, String> extra = new HashMap<>();
        extra.put("username", username);
        withDisplayName(source, extra, needsDisplayName("admin.audit-header", "admin.audit-line", "admin.audit-footer"), values -> {
            List<String> lines = new java.util.ArrayList<>();
            lines.addAll(plugin.runtime().configs().messages().resolvedLines("admin.audit-header", values));
            for (AuditEntry entry : rows) {
                String details = entry.details() == null || entry.details().isBlank() ? "-" : entry.details();
                Map<String, String> lineValues = new HashMap<>(values);
                lineValues.put("time", AdminTimes.format(entry.createdAt()));
                lineValues.put("actor", entry.actor());
                lineValues.put("action", entry.action());
                lineValues.put("details", details);
                lineValues.put("reason", AdminTimes.format(entry.createdAt()) + " " + entry.actor() + " " + entry.action() + " " + details);
                lines.addAll(plugin.runtime().configs().messages().resolvedLines("admin.audit-line", lineValues));
            }
            lines.addAll(plugin.runtime().configs().messages().resolvedLines("admin.audit-footer", values));
            source.sendMessage(plugin.runtime().configs().messages().join(lines));
        });
    }

    private void stats(CommandSource source) {
        if (!require(source, Permissions.INFO)) {
            return;
        }
        String accounts = String.valueOf(plugin.runtime().repository().countAccounts());
        String premium = String.valueOf(plugin.runtime().repository().countByType(AccountType.PREMIUM));
        String cracked = String.valueOf(plugin.runtime().repository().countByType(AccountType.CRACKED));
        String sessions = String.valueOf(plugin.runtime().repository().countSessions());
        String conflicts = String.valueOf(plugin.runtime().repository().countConflicts());
        send(source, "admin.stats", Map.of(
                "accounts", accounts,
                "premium", premium,
                "cracked", cracked,
                "sessions", sessions,
                "conflicts", conflicts,
                "attempts", accounts,
                "uuid", premium,
                "account_type", cracked,
                "remaining", sessions,
                "time", conflicts
        ));
    }

    private void database(CommandSource source, String[] args) {
        if (!require(source, Permissions.DATABASE)) {
            return;
        }
        if (args.length < 2) {
            usage(source, "database status/backup/cleanup");
            return;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "status" -> send(source, plugin.runtime().database().healthy() ? "admin.database-ok" : "admin.database-down");
            case "backup" -> backup(source);
            case "cleanup" -> send(source, "admin.database-cleanup", Map.of(
                    "attempts", String.valueOf(plugin.runtime().repository().cleanup(plugin.runtime().configs().config().retentionDays()))));
            default -> usage(source, "database status/backup/cleanup");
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
                send(source, "admin.backup-sqlite", Map.of("reason", target.getFileName().toString()));
            } else {
                send(source, "admin.backup-networked");
            }
        } catch (Exception ex) {
            plugin.logger().error("Backup failed", ex);
            send(source, "error.backup-failed");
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
            send(source, "error.reload-failed");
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
        if (sub.equals("setup")) {
            source.sendMessage(plugin.runtime().configs().messages().kick("admin.setup-help", values(source)));
            checkSetup(source);
            return;
        }
        if (sub.equals("checksetup")) {
            checkSetup(source);
            return;
        }
        if (sub.equals("setauthserver") || sub.equals("setdefaultserver")) {
            if (args.length < 2) {
                usage(source, sub + " <server>");
                return;
            }
            if (plugin.proxy().getServer(args[1]).isEmpty()) {
                send(source, "error.unknown-server", Map.of("server", args[1]));
                return;
            }
            try {
                String key = sub.equals("setauthserver") ? "auth-server" : "default-server";
                plugin.runtime().configs().setNetworkServer(key, args[1]);
                send(source, "admin.server-set", Map.of("reason", key, "server", args[1]));
            } catch (Exception ex) {
                plugin.logger().error("Unable to save server setting", ex);
                send(source, "error.reload-failed");
            }
            return;
        }
        if (!(source instanceof Player player)) {
            send(source, "error.players-only");
            return;
        }
        plugin.messenger().sendSpawnCommand(player, String.join(" ", args));
        send(source, "admin.spawn-forwarded");
    }

    private void checkSetup(CommandSource source) {
        boolean auth = plugin.proxy().getServer(plugin.runtime().configs().config().authServer()).isPresent();
        boolean lobby = plugin.proxy().getServer(plugin.runtime().configs().config().defaultServer()).isPresent();
        boolean secret = plugin.runtime().configs().config().sharedSecret().length() >= 16;
        send(source, "admin.setup", Map.of(
                "server", plugin.runtime().configs().config().authServer(),
                "reason", plugin.runtime().configs().config().defaultServer()
        ));
        if (auth && lobby && secret) {
            send(source, "admin.checksetup-ok");
        } else {
            send(source, "admin.checksetup-problem", Map.of("reason", "auth=" + auth + " default=" + lobby + " secret=" + secret));
        }
    }

    private void deleteAccount(CommandSource source, String[] args) {
        if (source instanceof Player) {
            send(source, "admin.delete-console");
            return;
        }
        if (!require(source, Permissions.UNREGISTER)) {
            return;
        }
        if (args.length < 2) {
            usage(source, "deleteaccount <player>");
            return;
        }
        Optional<AccountRecord> account = plugin.runtime().repository().findByUsername(args[1]);
        if (account.isEmpty()) {
            send(source, "admin.delete-missing", Map.of("username", args[1]));
            return;
        }
        if (!AdminConfirmations.deleteNeedsConfirm(account.get())) {
            send(source, "admin.delete-premium", Map.of("username", account.get().username()));
            return;
        }
        confirm(source, "deleteaccount", args);
    }

    private void confirm(CommandSource source, String action, String[] args) {
        String permission = switch (action) {
            case "unregister", "deleteaccount" -> Permissions.UNREGISTER;
            case "session-clearall" -> Permissions.SESSION;
            case "unreserve" -> Permissions.PREMIUM;
            case "conflict-resolve" -> Permissions.CONFLICT;
            default -> Permissions.ADMIN;
        };
        if (!require(source, permission)) {
            return;
        }
        if ("unregister".equals(action) && args.length < 2) {
            usage(source, "unregister <player>");
            return;
        }
        if ("unregister".equals(action)) {
            Optional<AccountRecord> account = plugin.runtime().repository().findByUsername(args[1]);
            if (account.isEmpty() || AdminStates.unregisteredCracked(account.get())) {
                send(source, account.isEmpty() ? "admin.unregister-missing" : "admin.unregister-not-registered",
                        Map.of("username", args[1]));
                return;
            }
            if (!AdminConfirmations.unregisterNeedsConfirm(account.get())) {
                send(source, "admin.unregister-premium", Map.of("username", account.get().username()));
                return;
            }
        }
        if ("deleteaccount".equals(action) && args.length < 2) {
            usage(source, "deleteaccount <player>");
            return;
        }
        if ("unreserve".equals(action) && args.length < 3) {
            usage(source, "premium unreserve <username>");
            return;
        }
        if ("unreserve".equals(action) && !plugin.runtime().repository().isReserved(args[2])) {
            send(source, "admin.unreserve-missing", Map.of("username", args[2]));
            return;
        }
        if ("conflict-resolve".equals(action) && args.length >= 3
                && plugin.runtime().repository().findConflict(args[2]).isEmpty()) {
            send(source, "admin.conflict-missing", Map.of("username", args[2]));
            return;
        }
        pending.put(actor(source), new PendingAction(action, args, Instant.now().plusSeconds(30)));
        send(source, "error.confirm");
    }

    private void confirmPending(CommandSource source) {
        if (!Permissions.canUseAdmin(source)) {
            unknown(source, "riveauth", new String[]{"confirm"});
            return;
        }
        PendingAction action = pending.remove(actor(source));
        if (!AdminPending.active(action != null, action == null ? null : action.expires(), Instant.now())) {
            send(source, "error.nothing-to-confirm");
            return;
        }
        switch (action.action()) {
            case "unregister" -> finishUnregister(source, action.args()[1]);
            case "deleteaccount" -> finishDeleteAccount(source, action.args()[1]);
            case "session-clearall" -> {
                plugin.runtime().repository().clearSessions();
                send(source, "admin.session-cleared");
            }
            case "unreserve" -> finishUnreserve(source, action.args());
            case "conflict-resolve" -> resolveConflict(source, action.args());
            default -> {
            }
        }
    }

    private void finishUnregister(CommandSource source, String username) {
        try {
            Optional<AccountRecord> account = plugin.runtime().repository().findByUsername(username);
            if (account.isEmpty()) {
                send(source, "admin.unregister-missing", Map.of("username", username));
                return;
            }
            if (AdminStates.unregisteredCracked(account.get())) {
                send(source, "admin.unregister-not-registered", Map.of("username", account.get().username()));
                return;
            }
            if (account.get().premium()) {
                send(source, "admin.unregister-premium", Map.of("username", account.get().username()));
                return;
            }
            plugin.runtime().repository().resetCrackedPassword(account.get().id());
            plugin.runtime().repository().audit(actor(source), "UNREGISTER", account.get().usernameNormalized(),
                    "uuid-kept=" + account.get().offlineUuid());
            requireRegisterOnline(username, "register.pending");
            send(source, "admin.unregister-success", Map.of("username", account.get().username()));
        } catch (RuntimeException ex) {
            plugin.logger().error("Unregister failed", ex);
            send(source, "admin.unregister-error");
        }
    }

    private void finishDeleteAccount(CommandSource source, String username) {
        if (source instanceof Player) {
            send(source, "admin.delete-console");
            return;
        }
        try {
            Optional<AccountRecord> account = plugin.runtime().repository().findByUsername(username);
            if (account.isEmpty()) {
                send(source, "admin.delete-missing", Map.of("username", username));
                return;
            }
            if (account.get().premium()) {
                send(source, "admin.delete-premium", Map.of("username", account.get().username()));
                return;
            }
            plugin.runtime().repository().resetCrackedPassword(account.get().id());
            UUID next = plugin.runtime().repository().reassignOfflineUuid(account.get().id());
            plugin.runtime().repository().audit(actor(source), "DELETE_ACCOUNT", account.get().usernameNormalized(),
                    "uuid-changed=" + next);
            plugin.proxy().getPlayer(username).ifPresent(player -> player.disconnect(
                    plugin.runtime().configs().messages().kick("admin.delete-kick",
                            MessageSupport.placeholders(plugin, player.getUsername(), null, null))));
            send(source, "admin.delete-success", Map.of("username", account.get().username()));
        } catch (RuntimeException ex) {
            plugin.logger().error("Delete account failed", ex);
            send(source, "admin.delete-error");
        }
    }

    private void finishUnreserve(CommandSource source, String[] args) {
        if (args.length < 3) {
            usage(source, "premium unreserve <username>");
            return;
        }
        if (!plugin.runtime().repository().isReserved(args[2])) {
            send(source, "admin.unreserve-missing", Map.of("username", args[2]));
            return;
        }
        plugin.runtime().repository().unreserveUsername(args[2]);
        plugin.runtime().repository().audit(actor(source), "UNRESERVE", Usernames.normalize(args[2]), "");
        send(source, "admin.unreserve-success", Map.of("username", args[2]));
    }

    private void requireRegisterOnline(String username, String messageKey) {
        plugin.proxy().getPlayer(username).ifPresent(player -> {
            PendingAuth pendingAuth = plugin.pending(player.getUniqueId());
            if (pendingAuth != null) {
                pendingAuth.requireRegister();
                plugin.messenger().sendAuthState(player);
                plugin.beginAuthWait(player);
            }
            player.sendMessage(plugin.runtime().configs().messages().component(
                    messageKey, MessageSupport.placeholders(plugin, player.getUsername(), null, null)));
        });
    }

    private void resolveConflict(CommandSource source, String[] args) {
        Optional<ConflictRecord> conflict = plugin.runtime().repository().findConflict(args[2]);
        Optional<AccountRecord> cracked = plugin.runtime().repository().findByUsername(args[2]);
        if (conflict.isEmpty()) {
            send(source, "admin.conflict-missing", Map.of("username", args[2]));
            return;
        }
        String action = args[3].toLowerCase(Locale.ROOT);
        switch (action) {
            case "keep" -> send(source, "admin.conflict-kept", Map.of("username", args[2]));
            case "deny" -> send(source, "admin.conflict-denied", Map.of("username", args[2]));
            case "rename" -> {
                if (cracked.isEmpty() || args.length < 5) {
                    send(source, "admin.conflict-rename-needed");
                    return;
                }
                try {
                    plugin.runtime().repository().updateUsername(cracked.get().id(), args[4]);
                } catch (RuntimeException ex) {
                    send(source, "admin.not-found");
                    return;
                }
                plugin.runtime().repository().reserveUsername(args[2], conflict.get().premiumUuid(), actor(source));
                send(source, "admin.conflict-renamed", Map.of("username", args[2], "reason", args[4]));
            }
            case "release" -> {
                cracked.ifPresent(account -> plugin.runtime().repository().deleteAccount(account.id()));
                send(source, "admin.conflict-released", Map.of("username", args[2]));
            }
            case "reserve" -> {
                if (cracked.isPresent()) {
                    send(source, "admin.conflict-blocked", Map.of("username", args[2]));
                    return;
                }
                plugin.runtime().repository().reserveUsername(args[2], conflict.get().premiumUuid(), actor(source));
                send(source, "admin.conflict-reserved", Map.of("username", args[2]));
            }
            default -> {
                usage(source, "conflict resolve <player> keep/rename [newname]/release/reserve/deny");
                return;
            }
        }
        plugin.runtime().repository().resolveConflict(conflict.get().id(), action, actor(source));
        plugin.runtime().repository().audit(actor(source), "CONFLICT_RESOLVE", Usernames.normalize(args[2]), action);
    }

    private void cancel(CommandSource source) {
        PendingAction action = pending.remove(actor(source));
        if (!AdminPending.active(action != null, action == null ? null : action.expires(), Instant.now())) {
            send(source, "error.nothing-to-cancel");
            return;
        }
        send(source, "error.cancelled");
    }

    private Optional<AccountRecord> cracked(String username) {
        return plugin.runtime().repository().findByUsername(username).filter(AccountRecord::cracked);
    }

    private boolean require(CommandSource source, String permission) {
        if (Permissions.has(source, permission)) {
            return true;
        }
        if (source instanceof Player) {
            unknown(source, "riveauth", new String[0]);
        } else {
            send(source, "error.no-permission");
        }
        return false;
    }

    private void send(CommandSource source, String key) {
        send(source, key, Map.of());
    }

    private void send(CommandSource source, String key, Map<String, String> extra) {
        withDisplayName(source, extra, needsDisplayName(key), resolved ->
                source.sendMessage(plugin.runtime().configs().messages().kick(key, resolved)));
    }

    private boolean needsDisplayName(String... keys) {
        for (String key : keys) {
            if (plugin.runtime().configs().messages().usesPlaceholder(key, "displayname")) {
                return true;
            }
        }
        return false;
    }

    private void withDisplayName(
            CommandSource source,
            Map<String, String> extra,
            boolean needsPrefix,
            java.util.function.Consumer<Map<String, String>> reply
    ) {
        Map<String, String> values = values(source);
        values.putAll(extra);
        String requested = extra.get("username");
        if (requested == null || requested.isBlank()) {
            reply.accept(values);
            return;
        }
        if (!needsPrefix || plugin.displayNameReady(requested)) {
            applyRequested(values, requested, plugin.displayNameForReply(requested));
            reply.accept(values);
            return;
        }
        plugin.resolveDisplayNameAsync(requested).whenComplete((displayName, error) -> {
            try {
                applyRequested(
                        values,
                        requested,
                        error != null ? me.ritanium.riveauth.util.DisplayNames.fallback(requested) : displayName
                );
                reply.accept(values);
            } catch (RuntimeException ex) {
                plugin.logger().debug("Unable to send admin reply for " + requested);
            }
        });
    }

    private static void applyRequested(Map<String, String> values, String requested, String displayName) {
        me.ritanium.riveauth.util.SubjectPlaceholders.applyRequestedPlayer(values, requested, displayName);
    }

    private void usage(CommandSource source, String usage) {
        send(source, "error.usage", Map.of("reason", AdminUsage.of(typedAlias.get(), usage)));
    }

    private Map<String, String> values(CommandSource source) {
        return new HashMap<>(MessageSupport.placeholders(plugin, actor(source), null, null));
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

    static void unknown(CommandSource source, String alias, String[] args) {
        if (!(source instanceof Player)) {
            source.sendMessage(Component.text("Command not found.", NamedTextColor.RED));
            return;
        }
        StringBuilder command = new StringBuilder(alias == null || alias.isBlank() ? "riveauth" : alias);
        if (args != null) {
            for (String arg : args) {
                command.append(' ').append(arg);
            }
        }
        source.sendMessage(Component.translatable("command.unknown.command", NamedTextColor.RED)
                .append(Component.newline())
                .append(Component.text(command.toString(), NamedTextColor.GRAY)
                        .append(Component.translatable("command.context.here", NamedTextColor.RED)
                                .decorate(TextDecoration.ITALIC))));
    }

    @Override
    public boolean hasPermission(Invocation invocation) {
        return Permissions.canUseAdmin(invocation.source());
    }

    @Override
    public List<String> suggest(Invocation invocation) {
        if (!Permissions.canUseAdmin(invocation.source())) {
            return List.of();
        }
        List<String> players = plugin.proxy().getAllPlayers().stream()
                .map(Player::getUsername)
                .toList();
        List<String> servers = plugin.proxy().getAllServers().stream()
                .map(server -> server.getServerInfo().getName())
                .toList();
        return AdminCompletions.velocity(
                invocation.arguments(),
                sub -> canSuggest(invocation.source(), sub),
                players,
                servers
        );
    }

    private static boolean canSuggest(CommandSource source, String sub) {
        return switch (sub) {
            case "help", "version", "confirm", "cancel" -> true;
            case "info", "accounts", "search", "stats" -> Permissions.has(source, Permissions.INFO);
            case "register" -> Permissions.has(source, Permissions.REGISTER);
            case "unregister", "deleteaccount" -> Permissions.has(source, Permissions.UNREGISTER);
            case "forcechangepassword" -> Permissions.has(source, Permissions.PASSWORD_RESET);
            case "setpassword" -> Permissions.has(source, Permissions.PASSWORD_SET);
            case "forcelogout", "session" -> Permissions.has(source, Permissions.SESSION);
            case "premium" -> Permissions.has(source, Permissions.PREMIUM);
            case "conflicts", "conflict" -> Permissions.has(source, Permissions.CONFLICT);
            case "attempts", "clearattempts", "ipinfo", "audit" -> Permissions.has(source, Permissions.AUDIT);
            case "lock", "unlock", "block", "unblock", "rename", "ipblock", "ipunblock" -> Permissions.has(source, Permissions.ADMIN);
            case "database" -> Permissions.has(source, Permissions.DATABASE);
            case "reload" -> Permissions.has(source, Permissions.RELOAD);
            case "debug" -> Permissions.has(source, Permissions.DEBUG);
            default -> Permissions.has(source, Permissions.SPAWN);
        };
    }

    private record PendingAction(String action, String[] args, Instant expires) {
    }
}
