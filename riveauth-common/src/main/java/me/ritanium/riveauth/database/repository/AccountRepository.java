package me.ritanium.riveauth.database.repository;

import me.ritanium.riveauth.api.AccountType;
import me.ritanium.riveauth.util.OfflineUuids;
import me.ritanium.riveauth.util.Usernames;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import me.ritanium.riveauth.database.Database;
import me.ritanium.riveauth.database.DatabaseException;
import me.ritanium.riveauth.database.model.AccountRecord;
import me.ritanium.riveauth.database.model.AuditEntry;
import me.ritanium.riveauth.database.model.ConflictRecord;
import me.ritanium.riveauth.database.model.SessionRecord;

public final class AccountRepository {
    private final Database database;

    public AccountRepository(Database database) {
        this.database = database;
    }

    public Optional<AccountRecord> findByUsername(String username) {
        return database.transaction(connection -> findByNormalized(connection, Usernames.normalize(username)));
    }

    public Optional<AccountRecord> findById(long id) {
        return database.transaction(connection -> {
            try (PreparedStatement ps = connection.prepareStatement("SELECT * FROM riveauth_accounts WHERE id = ?")) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(map(rs)) : Optional.empty();
                }
            }
        });
    }

    public Optional<AccountRecord> findByPremiumUuid(UUID uuid) {
        return database.transaction(connection -> {
            try (PreparedStatement ps = connection.prepareStatement("SELECT * FROM riveauth_accounts WHERE premium_uuid = ?")) {
                ps.setString(1, uuid.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(map(rs)) : Optional.empty();
                }
            }
        });
    }

    public Optional<AccountRecord> findByAnyUuid(UUID uuid) {
        return database.transaction(connection -> {
            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT * FROM riveauth_accounts WHERE premium_uuid = ? OR offline_uuid = ?")) {
                String value = uuid.toString();
                ps.setString(1, value);
                ps.setString(2, value);
                try (ResultSet rs = ps.executeQuery()) {
                    AccountRecord premium = null;
                    AccountRecord offline = null;
                    while (rs.next()) {
                        AccountRecord record = map(rs);
                        if (uuid.equals(record.premiumUuid())) {
                            premium = record;
                        } else {
                            offline = record;
                        }
                    }
                    if (premium != null) {
                        return Optional.of(premium);
                    }
                    return Optional.ofNullable(offline);
                }
            }
        });
    }

    public PreLoginSnapshot preLoginSnapshot(String username, String ip) {
        return database.transaction(connection -> new PreLoginSnapshot(
                ipBlocked(connection, ip),
                reserved(connection, Usernames.normalize(username)),
                findByNormalized(connection, Usernames.normalize(username))
        ));
    }

    public OfflineLoginSnapshot offlineLoginSnapshot(String username) {
        return database.transaction(connection -> {
            String normalized = Usernames.normalize(username);
            Optional<AccountRecord> account = findByNormalized(connection, normalized);
            Optional<SessionRecord> session = account.isEmpty()
                    ? Optional.empty()
                    : findSession(connection, account.get().id());
            return new OfflineLoginSnapshot(reserved(connection, normalized), account, session);
        });
    }

    public LoginSnapshot loginSnapshot(String username, long sinceEpochMs) {
        return database.transaction(connection -> {
            String normalized = Usernames.normalize(username);
            return new LoginSnapshot(
                    findByNormalized(connection, normalized),
                    reserved(connection, normalized),
                    failedAttempts(connection, normalized, sinceEpochMs)
            );
        });
    }

    public Map<Long, String> usernamesByIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        return database.transaction(connection -> {
            Map<Long, String> names = new java.util.LinkedHashMap<>();
            StringBuilder sql = new StringBuilder("SELECT id, username FROM riveauth_accounts WHERE id IN (");
            for (int i = 0; i < ids.size(); i++) {
                if (i > 0) {
                    sql.append(',');
                }
                sql.append('?');
            }
            sql.append(')');
            try (PreparedStatement ps = connection.prepareStatement(sql.toString())) {
                for (int i = 0; i < ids.size(); i++) {
                    ps.setLong(i + 1, ids.get(i));
                }
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        names.put(rs.getLong(1), rs.getString(2));
                    }
                }
            }
            return names;
        });
    }

    public boolean isReserved(String username) {
        return database.transaction(connection -> reserved(connection, Usernames.normalize(username)));
    }

    public Optional<UUID> reservedUuid(String username) {
        return database.transaction(connection -> {
            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT premium_uuid FROM riveauth_premium_reservations WHERE username_normalized = ?")) {
                ps.setString(1, Usernames.normalize(username));
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return Optional.empty();
                    }
                    String value = rs.getString(1);
                    return value == null ? Optional.empty() : Optional.of(UUID.fromString(value));
                }
            }
        });
    }

    public AccountRecord createPremium(String username, UUID premiumUuid, String ip) {
        return database.transaction(connection -> {
            String normalized = Usernames.normalize(username);
            if (findByNormalized(connection, normalized).isPresent()) {
                throw new DatabaseException("Username already claimed");
            }
            if (reserved(connection, normalized) && !reservationMatches(connection, normalized, premiumUuid)) {
                throw new DatabaseException("Username already claimed");
            }
            insertAccount(connection, username, normalized, AccountType.PREMIUM,
                    allocateOfflineUuid(connection, username, null), premiumUuid, null, ip, false);
            reserve(connection, normalized, premiumUuid, "SYSTEM");
            return findByNormalized(connection, normalized).orElseThrow();
        });
    }

    public AccountRecord createCracked(String username, String passwordHash, String ip) {
        return createCracked(username, passwordHash, ip, null);
    }

    public AccountRecord createCracked(String username, String passwordHash, String ip, UUID preferredUuid) {
        return database.transaction(connection -> {
            String normalized = Usernames.normalize(username);
            if (findByNormalized(connection, normalized).isPresent()) {
                throw new DatabaseException("Username already registered");
            }
            if (reserved(connection, normalized)) {
                throw new DatabaseException("Username is premium protected");
            }
            insertAccount(connection, username, normalized, AccountType.CRACKED,
                    allocateOfflineUuid(connection, username, preferredUuid), null, passwordHash, ip, false);
            return findByNormalized(connection, normalized).orElseThrow();
        });
    }

    /**
     * UUID a cracked connection must use. Existing cracked accounts keep the
     * stored identity after a rename. A free name uses the vanilla offline UUID
     * unless that UUID is already owned by another account.
     */
    public UUID resolveOfflineIdentity(String username) {
        return database.transaction(connection -> {
            Optional<AccountRecord> account = findByNormalized(connection, Usernames.normalize(username));
            if (account.isPresent() && account.get().cracked() && account.get().offlineUuid() != null) {
                return account.get().offlineUuid();
            }
            return allocateOfflineUuid(connection, username, null);
        });
    }

    public UUID allocateOfflineUuid(String username) {
        return database.transaction(connection -> allocateOfflineUuid(connection, username, null));
    }

    public void updateLastLogin(long accountId) {
        database.transaction(connection -> {
            try (PreparedStatement ps = connection.prepareStatement(
                    "UPDATE riveauth_accounts SET last_login_at = ? WHERE id = ?")) {
                ps.setLong(1, Instant.now().toEpochMilli());
                ps.setLong(2, accountId);
                ps.executeUpdate();
            }
            return null;
        });
    }

    public void updateUsername(long accountId, String username) {
        database.transaction(connection -> {
            String normalized = Usernames.normalize(username);
            Optional<AccountRecord> existing = findByNormalized(connection, normalized);
            if (existing.isPresent() && existing.get().id() != accountId) {
                throw new DatabaseException("Target username is already used");
            }
            Optional<AccountRecord> current = findByIdInternal(connection, accountId);
            if (current.isEmpty()) {
                throw new DatabaseException("Account not found");
            }
            if (!Usernames.isValid(username)) {
                throw new DatabaseException("Invalid username");
            }
            if (current.get().cracked() && reserved(connection, normalized)) {
                throw new DatabaseException("Username is premium protected");
            }
            try (PreparedStatement ps = connection.prepareStatement(
                    "UPDATE riveauth_accounts SET username = ?, username_normalized = ? WHERE id = ?")) {
                ps.setString(1, username);
                ps.setString(2, normalized);
                ps.setLong(3, accountId);
                ps.executeUpdate();
            }
            if (current.get().premium()) {
                try (PreparedStatement ps = connection.prepareStatement(
                        "DELETE FROM riveauth_premium_reservations WHERE username_normalized = ?")) {
                    ps.setString(1, current.get().usernameNormalized());
                    ps.executeUpdate();
                }
                reserve(connection, normalized, current.get().premiumUuid(), "SYSTEM");
            }
            return null;
        });
    }

    public void setPassword(long accountId, String hash, boolean mustChange) {
        database.transaction(connection -> {
            try (PreparedStatement ps = connection.prepareStatement(
                    "UPDATE riveauth_accounts SET password_hash = ?, must_change_password = ? WHERE id = ?")) {
                ps.setString(1, hash);
                ps.setInt(2, mustChange ? 1 : 0);
                ps.setLong(3, accountId);
                ps.executeUpdate();
            }
            deleteSession(connection, accountId);
            return null;
        });
    }

    public void setLocked(long accountId, boolean locked) {
        database.transaction(connection -> {
            try (PreparedStatement ps = connection.prepareStatement("UPDATE riveauth_accounts SET locked = ? WHERE id = ?")) {
                ps.setInt(1, locked ? 1 : 0);
                ps.setLong(2, accountId);
                ps.executeUpdate();
            }
            if (locked) {
                deleteSession(connection, accountId);
            }
            return null;
        });
    }

    public void setMustChangePassword(long accountId, boolean mustChange) {
        database.transaction(connection -> {
            try (PreparedStatement ps = connection.prepareStatement(
                    "UPDATE riveauth_accounts SET must_change_password = ? WHERE id = ?")) {
                ps.setInt(1, mustChange ? 1 : 0);
                ps.setLong(2, accountId);
                ps.executeUpdate();
            }
            return null;
        });
    }

    public void resetCrackedPassword(long accountId) {
        setPassword(accountId, null, true);
    }

    public UUID reassignOfflineUuid(long accountId) {
        return database.transaction(connection -> {
            Optional<AccountRecord> current = findByIdInternal(connection, accountId);
            if (current.isEmpty() || !current.get().cracked()) {
                throw new DatabaseException("Cracked account not found");
            }
            UUID previous = current.get().offlineUuid();
            UUID next = null;
            for (int attempt = 0; attempt < 32; attempt++) {
                UUID candidate = OfflineUuids.unique();
                if ((previous == null || !previous.equals(candidate)) && !uuidTaken(connection, candidate)) {
                    next = candidate;
                    break;
                }
            }
            if (next == null) {
                throw new DatabaseException("Unable to allocate an offline UUID");
            }
            try (PreparedStatement ps = connection.prepareStatement(
                    "UPDATE riveauth_accounts SET offline_uuid = ? WHERE id = ?")) {
                ps.setString(1, next.toString());
                ps.setLong(2, accountId);
                ps.executeUpdate();
            }
            return next;
        });
    }

    public void deleteAccount(long accountId) {
        database.transaction(connection -> {
            deleteSession(connection, accountId);
            try (PreparedStatement ps = connection.prepareStatement("DELETE FROM riveauth_accounts WHERE id = ?")) {
                ps.setLong(1, accountId);
                ps.executeUpdate();
            }
            return null;
        });
    }

    public void reserveUsername(String username, UUID premiumUuid, String actor) {
        database.transaction(connection -> {
            reserve(connection, Usernames.normalize(username), premiumUuid, actor);
            return null;
        });
    }

    public void unreserveUsername(String username) {
        database.transaction(connection -> {
            try (PreparedStatement ps = connection.prepareStatement(
                    "DELETE FROM riveauth_premium_reservations WHERE username_normalized = ?")) {
                ps.setString(1, Usernames.normalize(username));
                ps.executeUpdate();
            }
            return null;
        });
    }

    public List<String> listReservations() {
        return database.transaction(connection -> {
            List<String> names = new ArrayList<>();
            try (Statement statement = connection.createStatement();
                 ResultSet rs = statement.executeQuery(
                         "SELECT username_normalized FROM riveauth_premium_reservations ORDER BY username_normalized")) {
                while (rs.next()) {
                    names.add(rs.getString(1));
                }
            }
            return names;
        });
    }

    public List<AccountRecord> listAccounts(int offset, int limit) {
        return database.transaction(connection -> {
            List<AccountRecord> accounts = new ArrayList<>();
            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT * FROM riveauth_accounts ORDER BY id LIMIT ? OFFSET ?")) {
                ps.setInt(1, limit);
                ps.setInt(2, offset);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        accounts.add(map(rs));
                    }
                }
            }
            return accounts;
        });
    }

    public List<AccountRecord> search(String query) {
        return database.transaction(connection -> {
            List<AccountRecord> accounts = new ArrayList<>();
            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT * FROM riveauth_accounts WHERE username_normalized LIKE ? ORDER BY username_normalized LIMIT 25")) {
                ps.setString(1, "%" + Usernames.normalize(query) + "%");
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        accounts.add(map(rs));
                    }
                }
            }
            return accounts;
        });
    }

    public int countAccounts() {
        return count("SELECT COUNT(*) FROM riveauth_accounts");
    }

    public int countByType(AccountType type) {
        return database.transaction(connection -> {
            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT COUNT(*) FROM riveauth_accounts WHERE account_type = ?")) {
                ps.setString(1, type.name());
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? rs.getInt(1) : 0;
                }
            }
        });
    }

    public int countRegistrationsByIp(String ip) {
        return database.transaction(connection -> {
            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT COUNT(*) FROM riveauth_accounts WHERE registration_ip = ? AND account_type = 'CRACKED'")) {
                ps.setString(1, ip);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? rs.getInt(1) : 0;
                }
            }
        });
    }

    public List<AccountRecord> accountsByIp(String ip) {
        return database.transaction(connection -> {
            List<AccountRecord> accounts = new ArrayList<>();
            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT * FROM riveauth_accounts WHERE registration_ip = ?")) {
                ps.setString(1, ip);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        accounts.add(map(rs));
                    }
                }
            }
            return accounts;
        });
    }

    public void saveSession(long accountId, String ip, Instant created, Instant expires) {
        database.transaction(connection -> {
            try (PreparedStatement delete = connection.prepareStatement("DELETE FROM riveauth_sessions WHERE account_id = ?")) {
                delete.setLong(1, accountId);
                delete.executeUpdate();
            }
            try (PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO riveauth_sessions(account_id, ip, created_at, expires_at) VALUES (?, ?, ?, ?)")) {
                ps.setLong(1, accountId);
                ps.setString(2, ip);
                ps.setLong(3, created.toEpochMilli());
                ps.setLong(4, expires.toEpochMilli());
                ps.executeUpdate();
            }
            return null;
        });
    }

    public Optional<SessionRecord> findSession(long accountId) {
        return database.transaction(connection -> findSession(connection, accountId));
    }

    public List<SessionRecord> listSessions() {
        return database.transaction(connection -> {
            List<SessionRecord> sessions = new ArrayList<>();
            try (Statement statement = connection.createStatement();
                 ResultSet rs = statement.executeQuery("SELECT * FROM riveauth_sessions")) {
                while (rs.next()) {
                    sessions.add(new SessionRecord(
                            rs.getLong("account_id"),
                            rs.getString("ip"),
                            Instant.ofEpochMilli(rs.getLong("created_at")),
                            Instant.ofEpochMilli(rs.getLong("expires_at"))
                    ));
                }
            }
            return sessions;
        });
    }

    public void deleteSession(long accountId) {
        database.transaction(connection -> {
            deleteSession(connection, accountId);
            return null;
        });
    }

    public int clearSessions() {
        return database.transaction(connection -> {
            try (Statement statement = connection.createStatement()) {
                return statement.executeUpdate("DELETE FROM riveauth_sessions");
            }
        });
    }

    public int cleanupExpiredSessions() {
        return database.transaction(connection -> {
            try (PreparedStatement ps = connection.prepareStatement("DELETE FROM riveauth_sessions WHERE expires_at <= ?")) {
                ps.setLong(1, Instant.now().toEpochMilli());
                return ps.executeUpdate();
            }
        });
    }

    public void recordAttempt(String username, String ip, boolean success) {
        database.transaction(connection -> {
            try (PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO riveauth_login_attempts(username_normalized, ip, attempted_at, success) VALUES (?, ?, ?, ?)")) {
                ps.setString(1, Usernames.normalize(username));
                ps.setString(2, ip);
                ps.setLong(3, Instant.now().toEpochMilli());
                ps.setInt(4, success ? 1 : 0);
                ps.executeUpdate();
            }
            return null;
        });
    }

    public int failedAttempts(String username, long sinceEpochMs) {
        return database.transaction(connection -> failedAttempts(connection, Usernames.normalize(username), sinceEpochMs));
    }

    public void clearAttempts(String username) {
        database.transaction(connection -> {
            try (PreparedStatement ps = connection.prepareStatement(
                    "DELETE FROM riveauth_login_attempts WHERE username_normalized = ?")) {
                ps.setString(1, Usernames.normalize(username));
                ps.executeUpdate();
            }
            return null;
        });
    }

    public void recordConflict(String username, Long crackedAccountId, UUID premiumUuid, String premiumUsername) {
        database.transaction(connection -> {
            try (PreparedStatement existing = connection.prepareStatement(
                    "SELECT id FROM riveauth_conflicts WHERE username_normalized = ? AND premium_uuid = ? AND resolved = 0")) {
                existing.setString(1, Usernames.normalize(username));
                existing.setString(2, premiumUuid.toString());
                try (ResultSet rs = existing.executeQuery()) {
                    if (rs.next()) {
                        return null;
                    }
                }
            }
            try (PreparedStatement ps = connection.prepareStatement("""
                    INSERT INTO riveauth_conflicts(username_normalized, cracked_account_id, premium_uuid, premium_username, created_at, resolved)
                    VALUES (?, ?, ?, ?, ?, 0)
                    """)) {
                ps.setString(1, Usernames.normalize(username));
                if (crackedAccountId == null) {
                    ps.setObject(2, null);
                } else {
                    ps.setLong(2, crackedAccountId);
                }
                ps.setString(3, premiumUuid.toString());
                ps.setString(4, premiumUsername);
                ps.setLong(5, Instant.now().toEpochMilli());
                ps.executeUpdate();
            }
            return null;
        });
    }

    public List<ConflictRecord> unresolvedConflicts() {
        return database.transaction(connection -> queryConflicts(connection,
                "SELECT * FROM riveauth_conflicts WHERE resolved = 0 ORDER BY created_at DESC"));
    }

    public Optional<ConflictRecord> findConflict(String username) {
        return database.transaction(connection -> {
            List<ConflictRecord> list = queryConflicts(connection,
                    "SELECT * FROM riveauth_conflicts WHERE username_normalized = ? ORDER BY created_at DESC",
                    Usernames.normalize(username));
            return list.isEmpty() ? Optional.empty() : Optional.of(list.getFirst());
        });
    }

    public void resolveConflict(long id, String action, String actor) {
        database.transaction(connection -> {
            try (PreparedStatement ps = connection.prepareStatement(
                    "UPDATE riveauth_conflicts SET resolved = 1, resolution = ?, resolved_at = ?, resolved_by = ? WHERE id = ?")) {
                ps.setString(1, action);
                ps.setLong(2, Instant.now().toEpochMilli());
                ps.setString(3, actor);
                ps.setLong(4, id);
                ps.executeUpdate();
            }
            return null;
        });
    }

    public void audit(String actor, String action, String target, String details) {
        database.transaction(connection -> {
            try (PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO riveauth_audit_logs(actor, action, target, details, created_at) VALUES (?, ?, ?, ?, ?)")) {
                ps.setString(1, actor);
                ps.setString(2, action);
                ps.setString(3, target);
                ps.setString(4, details);
                ps.setLong(5, Instant.now().toEpochMilli());
                ps.executeUpdate();
            }
            return null;
        });
    }

    public List<String> auditFor(String target, int limit) {
        return auditEntries(target, limit).stream()
                .map(entry -> entry.createdAt() + " " + entry.actor() + " " + entry.action() + " " + entry.details())
                .toList();
    }

    public List<AuditEntry> auditEntries(String target, int limit) {
        return database.transaction(connection -> {
            List<AuditEntry> rows = new ArrayList<>();
            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT created_at, actor, action, details FROM riveauth_audit_logs WHERE target = ? ORDER BY created_at DESC LIMIT ?")) {
                ps.setString(1, Usernames.normalize(target));
                ps.setInt(2, limit);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        rows.add(new AuditEntry(
                                Instant.ofEpochMilli(rs.getLong(1)),
                                rs.getString(2),
                                rs.getString(3),
                                Optional.ofNullable(rs.getString(4)).orElse("")
                        ));
                    }
                }
            }
            return rows;
        });
    }

    public void blockIp(String ip, String reason, String actor) {
        database.transaction(connection -> {
            try (PreparedStatement delete = connection.prepareStatement("DELETE FROM riveauth_blocked_ips WHERE ip = ?")) {
                delete.setString(1, ip);
                delete.executeUpdate();
            }
            try (PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO riveauth_blocked_ips(ip, reason, blocked_at, blocked_by) VALUES (?, ?, ?, ?)")) {
                ps.setString(1, ip);
                ps.setString(2, reason);
                ps.setLong(3, Instant.now().toEpochMilli());
                ps.setString(4, actor);
                ps.executeUpdate();
            }
            return null;
        });
    }

    public void unblockIp(String ip) {
        database.transaction(connection -> {
            try (PreparedStatement ps = connection.prepareStatement("DELETE FROM riveauth_blocked_ips WHERE ip = ?")) {
                ps.setString(1, ip);
                ps.executeUpdate();
            }
            return null;
        });
    }

    public boolean isIpBlocked(String ip) {
        return database.transaction(connection -> ipBlocked(connection, ip));
    }

    public int cleanup(int retentionDays) {
        long cutoff = Instant.now().minusSeconds(retentionDays * 86400L).toEpochMilli();
        return database.transaction(connection -> {
            int removed = 0;
            try (PreparedStatement ps = connection.prepareStatement("DELETE FROM riveauth_login_attempts WHERE attempted_at < ?")) {
                ps.setLong(1, cutoff);
                removed += ps.executeUpdate();
            }
            try (PreparedStatement ps = connection.prepareStatement("DELETE FROM riveauth_sessions WHERE expires_at <= ?")) {
                ps.setLong(1, Instant.now().toEpochMilli());
                removed += ps.executeUpdate();
            }
            try (PreparedStatement ps = connection.prepareStatement(
                    "DELETE FROM riveauth_audit_logs WHERE created_at < ?")) {
                ps.setLong(1, cutoff);
                removed += ps.executeUpdate();
            }
            return removed;
        });
    }

    public int countSessions() {
        return count("SELECT COUNT(*) FROM riveauth_sessions");
    }

    public int countConflicts() {
        return count("SELECT COUNT(*) FROM riveauth_conflicts WHERE resolved = 0");
    }

    private int count(String sql) {
        return database.transaction(connection -> {
            try (Statement statement = connection.createStatement(); ResultSet rs = statement.executeQuery(sql)) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        });
    }

    private UUID allocateOfflineUuid(Connection connection, String username, UUID preferred) throws SQLException {
        if (preferred != null) {
            if (uuidTaken(connection, preferred)) {
                throw new DatabaseException("Offline UUID is already used");
            }
            return preferred;
        }
        UUID vanilla = OfflineUuids.fromUsername(username);
        if (!uuidTaken(connection, vanilla)) {
            return vanilla;
        }
        for (int attempt = 0; attempt < 32; attempt++) {
            UUID candidate = OfflineUuids.unique();
            if (!uuidTaken(connection, candidate)) {
                return candidate;
            }
        }
        throw new DatabaseException("Unable to allocate an offline UUID");
    }

    private boolean uuidTaken(Connection connection, UUID uuid) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT id FROM riveauth_accounts WHERE offline_uuid = ? OR premium_uuid = ?")) {
            ps.setString(1, uuid.toString());
            ps.setString(2, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private Optional<SessionRecord> findSession(Connection connection, long accountId) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("SELECT * FROM riveauth_sessions WHERE account_id = ?")) {
            ps.setLong(1, accountId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                return Optional.of(new SessionRecord(
                        rs.getLong("account_id"),
                        rs.getString("ip"),
                        Instant.ofEpochMilli(rs.getLong("created_at")),
                        Instant.ofEpochMilli(rs.getLong("expires_at"))
                ));
            }
        }
    }

    private int failedAttempts(Connection connection, String normalized, long sinceEpochMs) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT COUNT(*) FROM riveauth_login_attempts WHERE username_normalized = ? AND success = 0 AND attempted_at >= ?")) {
            ps.setString(1, normalized);
            ps.setLong(2, sinceEpochMs);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    private boolean ipBlocked(Connection connection, String ip) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("SELECT ip FROM riveauth_blocked_ips WHERE ip = ?")) {
            ps.setString(1, ip);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private Optional<AccountRecord> findByNormalized(Connection connection, String normalized) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT * FROM riveauth_accounts WHERE username_normalized = ?")) {
            ps.setString(1, normalized);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    private Optional<AccountRecord> findByIdInternal(Connection connection, long id) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("SELECT * FROM riveauth_accounts WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    private boolean reservationMatches(Connection connection, String normalized, UUID premiumUuid) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT premium_uuid FROM riveauth_premium_reservations WHERE username_normalized = ?")) {
            ps.setString(1, normalized);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return false;
                }
                String value = rs.getString(1);
                return value != null && premiumUuid != null && premiumUuid.equals(UUID.fromString(value));
            }
        }
    }

    private boolean reserved(Connection connection, String normalized) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT username_normalized FROM riveauth_premium_reservations WHERE username_normalized = ?")) {
            ps.setString(1, normalized);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private void reserve(Connection connection, String normalized, UUID premiumUuid, String actor) throws SQLException {
        try (PreparedStatement delete = connection.prepareStatement(
                "DELETE FROM riveauth_premium_reservations WHERE username_normalized = ?")) {
            delete.setString(1, normalized);
            delete.executeUpdate();
        }
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO riveauth_premium_reservations(username_normalized, premium_uuid, reserved_at, reserved_by) VALUES (?, ?, ?, ?)")) {
            ps.setString(1, normalized);
            ps.setString(2, premiumUuid == null ? null : premiumUuid.toString());
            ps.setLong(3, Instant.now().toEpochMilli());
            ps.setString(4, actor);
            ps.executeUpdate();
        }
    }

    private long insertAccount(Connection connection, String username, String normalized, AccountType type,
                               UUID offlineUuid, UUID premiumUuid, String passwordHash, String ip, boolean mustChange)
            throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("""
                INSERT INTO riveauth_accounts(username, username_normalized, account_type, offline_uuid, premium_uuid,
                  password_hash, registered_at, last_login_at, locked, must_change_password, registration_ip)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 0, ?, ?)
                """, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, username);
            ps.setString(2, normalized);
            ps.setString(3, type.name());
            ps.setString(4, offlineUuid.toString());
            ps.setString(5, premiumUuid == null ? null : premiumUuid.toString());
            ps.setString(6, passwordHash);
            long now = Instant.now().toEpochMilli();
            ps.setLong(7, now);
            ps.setLong(8, now);
            ps.setInt(9, mustChange ? 1 : 0);
            ps.setString(10, ip);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);
                }
            }
        }
        return findByNormalized(connection, normalized).orElseThrow().id();
    }

    private void deleteSession(Connection connection, long accountId) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("DELETE FROM riveauth_sessions WHERE account_id = ?")) {
            ps.setLong(1, accountId);
            ps.executeUpdate();
        }
    }

    private List<ConflictRecord> queryConflicts(Connection connection, String sql, String... params) throws SQLException {
        List<ConflictRecord> records = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setString(i + 1, params[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Long cracked = rs.getObject("cracked_account_id") == null ? null : rs.getLong("cracked_account_id");
                    Long resolvedAt = rs.getObject("resolved_at") == null ? null : rs.getLong("resolved_at");
                    records.add(new ConflictRecord(
                            rs.getLong("id"),
                            rs.getString("username_normalized"),
                            cracked,
                            UUID.fromString(rs.getString("premium_uuid")),
                            rs.getString("premium_username"),
                            Instant.ofEpochMilli(rs.getLong("created_at")),
                            rs.getInt("resolved") == 1,
                            rs.getString("resolution"),
                            resolvedAt == null ? null : Instant.ofEpochMilli(resolvedAt),
                            rs.getString("resolved_by")
                    ));
                }
            }
        }
        return records;
    }

    public record PreLoginSnapshot(boolean ipBlocked, boolean reserved, Optional<AccountRecord> account) {
    }

    public record OfflineLoginSnapshot(boolean reserved, Optional<AccountRecord> account, Optional<SessionRecord> session) {
    }

    public record LoginSnapshot(Optional<AccountRecord> account, boolean reserved, int failedAttempts) {
    }

    private static AccountRecord map(ResultSet rs) throws SQLException {
        String premium = rs.getString("premium_uuid");
        Long lastLogin = rs.getObject("last_login_at") == null ? null : rs.getLong("last_login_at");
        return new AccountRecord(
                rs.getLong("id"),
                rs.getString("username"),
                rs.getString("username_normalized"),
                AccountType.valueOf(rs.getString("account_type")),
                UUID.fromString(rs.getString("offline_uuid")),
                premium == null ? null : UUID.fromString(premium),
                rs.getString("password_hash"),
                Instant.ofEpochMilli(rs.getLong("registered_at")),
                lastLogin == null ? null : Instant.ofEpochMilli(lastLogin),
                rs.getInt("locked") == 1,
                rs.getInt("must_change_password") == 1,
                rs.getString("registration_ip")
        );
    }
}
