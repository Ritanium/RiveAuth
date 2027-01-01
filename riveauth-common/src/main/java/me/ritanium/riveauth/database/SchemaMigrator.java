package me.ritanium.riveauth.database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;

public final class SchemaMigrator {
    private SchemaMigrator() {
    }

    public static void migrate(Database database) {
        database.transaction(connection -> {
            try (Statement statement = connection.createStatement()) {
                statement.execute("""
                        CREATE TABLE IF NOT EXISTS riveauth_schema_version (
                          version INTEGER PRIMARY KEY,
                          applied_at BIGINT NOT NULL
                        )
                        """);
            }
            int current = currentVersion(connection);
            if (current < 1) {
                applyV1(connection, database.sqlite());
                insertVersion(connection, 1);
                current = 1;
            }
            if (current < 2) {
                applyV2(connection);
                insertVersion(connection, 2);
            }
            return null;
        });
    }

    private static int currentVersion(Connection connection) throws Exception {
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT COALESCE(MAX(version), 0) FROM riveauth_schema_version")) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private static void insertVersion(Connection connection, int version) throws Exception {
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO riveauth_schema_version(version, applied_at) VALUES (?, ?)")) {
            ps.setInt(1, version);
            ps.setLong(2, System.currentTimeMillis());
            ps.executeUpdate();
        }
    }

    private static void applyV1(Connection connection, boolean sqlite) throws Exception {
        String id = sqlite ? "INTEGER PRIMARY KEY AUTOINCREMENT" : "BIGINT PRIMARY KEY AUTO_INCREMENT";
        String bool = sqlite ? "INTEGER" : "TINYINT(1)";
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
            statement.execute("CREATE INDEX IF NOT EXISTS idx_accounts_premium_uuid ON riveauth_accounts(premium_uuid)");
            statement.execute("CREATE UNIQUE INDEX IF NOT EXISTS idx_accounts_offline_uuid ON riveauth_accounts(offline_uuid)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_attempts_user ON riveauth_login_attempts(username_normalized, attempted_at)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_attempts_ip ON riveauth_login_attempts(ip, attempted_at)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_conflicts_user ON riveauth_conflicts(username_normalized, resolved)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_sessions_expires ON riveauth_sessions(expires_at)");
        }
    }

    private static void applyV2(Connection connection) throws Exception {
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE UNIQUE INDEX IF NOT EXISTS idx_accounts_offline_uuid ON riveauth_accounts(offline_uuid)");
        }
    }
}
