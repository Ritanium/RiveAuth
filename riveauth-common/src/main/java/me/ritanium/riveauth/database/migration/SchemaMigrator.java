package me.ritanium.riveauth.database.migration;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Locale;
import me.ritanium.riveauth.database.Database;

public final class SchemaMigrator {
    private SchemaMigrator() {
    }

    public static void migrate(Database database) {
        database.transaction(connection -> {
            Database.Dialect dialect = detectDialect(connection, database.dialect());
            try (Statement statement = connection.createStatement()) {
                statement.execute("""
                        CREATE TABLE IF NOT EXISTS riveauth_schema_version (
                          version INTEGER PRIMARY KEY,
                          applied_at BIGINT NOT NULL
                        )
                        """);
            }
            // Always re-apply DDL so a crash between CREATE TABLE and CREATE INDEX,
            // or between MySQL implicit commits, can finish on the next start.
            applyV1(connection, dialect);
            recordVersion(connection, 1);
            applyV2(connection, dialect);
            recordVersion(connection, 2);
            return null;
        });
    }

    static Database.Dialect detectDialect(Connection connection, Database.Dialect configured) throws Exception {
        String product = connection.getMetaData().getDatabaseProductName();
        if (product != null) {
            String normalized = product.toLowerCase(Locale.ROOT);
            if (normalized.contains("sqlite")) {
                return Database.Dialect.SQLITE;
            }
            if (normalized.contains("mariadb")) {
                return Database.Dialect.MARIADB;
            }
            if (normalized.contains("mysql")) {
                return Database.Dialect.MYSQL;
            }
        }
        return configured;
    }

    private static void recordVersion(Connection connection, int version) throws Exception {
        if (hasVersion(connection, version)) {
            return;
        }
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO riveauth_schema_version(version, applied_at) VALUES (?, ?)")) {
            ps.setInt(1, version);
            ps.setLong(2, System.currentTimeMillis());
            ps.executeUpdate();
        }
    }

    private static boolean hasVersion(Connection connection, int version) throws Exception {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT 1 FROM riveauth_schema_version WHERE version = ?")) {
            ps.setInt(1, version);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private static void applyV1(Connection connection, Database.Dialect dialect) throws Exception {
        String id = dialect == Database.Dialect.SQLITE
                ? "INTEGER PRIMARY KEY AUTOINCREMENT"
                : "BIGINT PRIMARY KEY AUTO_INCREMENT";
        String bool = dialect == Database.Dialect.SQLITE ? "INTEGER" : "TINYINT(1)";
        try (Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS riveauth_accounts (
                      id %s,
                      username VARCHAR(16) NOT NULL,
                      username_normalized VARCHAR(16) NOT NULL,
                      account_type VARCHAR(16) NOT NULL,
                      offline_uuid CHAR(36) NOT NULL,
                      premium_uuid CHAR(36),
                      password_hash TEXT,
                      registered_at BIGINT NOT NULL,
                      last_login_at BIGINT,
                      locked %s NOT NULL DEFAULT 0,
                      must_change_password %s NOT NULL DEFAULT 0,
                      registration_ip VARCHAR(45),
                      UNIQUE (username_normalized),
                      UNIQUE (premium_uuid)
                    )
                    """.formatted(id, bool, bool));
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS riveauth_premium_reservations (
                      username_normalized VARCHAR(16) PRIMARY KEY,
                      premium_uuid CHAR(36),
                      reserved_at BIGINT NOT NULL,
                      reserved_by VARCHAR(32) NOT NULL
                    )
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS riveauth_sessions (
                      account_id BIGINT PRIMARY KEY,
                      ip VARCHAR(45) NOT NULL,
                      created_at BIGINT NOT NULL,
                      expires_at BIGINT NOT NULL
                    )
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS riveauth_login_attempts (
                      id %s,
                      username_normalized VARCHAR(16) NOT NULL,
                      ip VARCHAR(45) NOT NULL,
                      attempted_at BIGINT NOT NULL,
                      success %s NOT NULL
                    )
                    """.formatted(id, bool));
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS riveauth_conflicts (
                      id %s,
                      username_normalized VARCHAR(16) NOT NULL,
                      cracked_account_id BIGINT,
                      premium_uuid CHAR(36) NOT NULL,
                      premium_username VARCHAR(16) NOT NULL,
                      created_at BIGINT NOT NULL,
                      resolved %s NOT NULL DEFAULT 0,
                      resolution VARCHAR(32),
                      resolved_at BIGINT,
                      resolved_by VARCHAR(32)
                    )
                    """.formatted(id, bool));
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS riveauth_audit_logs (
                      id %s,
                      actor VARCHAR(64) NOT NULL,
                      action VARCHAR(64) NOT NULL,
                      target VARCHAR(64),
                      details TEXT,
                      created_at BIGINT NOT NULL
                    )
                    """.formatted(id));
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS riveauth_blocked_ips (
                      ip VARCHAR(45) PRIMARY KEY,
                      reason VARCHAR(255),
                      blocked_at BIGINT NOT NULL,
                      blocked_by VARCHAR(64) NOT NULL
                    )
                    """);
        }
        createIndex(connection, dialect, false, "idx_accounts_premium_uuid", "riveauth_accounts", "premium_uuid");
        createIndex(connection, dialect, true, "idx_accounts_offline_uuid", "riveauth_accounts", "offline_uuid");
        createIndex(connection, dialect, false, "idx_attempts_user", "riveauth_login_attempts", "username_normalized, attempted_at");
        createIndex(connection, dialect, false, "idx_attempts_ip", "riveauth_login_attempts", "ip, attempted_at");
        createIndex(connection, dialect, false, "idx_conflicts_user", "riveauth_conflicts", "username_normalized, resolved");
        createIndex(connection, dialect, false, "idx_sessions_expires", "riveauth_sessions", "expires_at");
    }

    private static void applyV2(Connection connection, Database.Dialect dialect) throws Exception {
        createIndex(connection, dialect, true, "idx_accounts_offline_uuid", "riveauth_accounts", "offline_uuid");
    }

    private static void createIndex(
            Connection connection,
            Database.Dialect dialect,
            boolean unique,
            String name,
            String table,
            String columns
    ) throws Exception {
        if (indexExists(connection, dialect, table, name)) {
            return;
        }
        String sql = (unique ? "CREATE UNIQUE INDEX " : "CREATE INDEX ")
                + name + " ON " + table + "(" + columns + ")";
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    static boolean indexExists(Connection connection, Database.Dialect dialect, String table, String name) throws Exception {
        if (dialect == Database.Dialect.SQLITE) {
            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT 1 FROM sqlite_master WHERE type = 'index' AND tbl_name = ? AND name = ?")) {
                ps.setString(1, table);
                ps.setString(2, name);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next();
                }
            }
        }
        try (PreparedStatement ps = connection.prepareStatement("""
                SELECT 1 FROM information_schema.statistics
                WHERE table_schema = DATABASE() AND table_name = ? AND index_name = ?
                LIMIT 1
                """)) {
            ps.setString(1, table);
            ps.setString(2, name);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }
}
