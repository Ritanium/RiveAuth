package me.ritanium.riveauth;

import me.ritanium.riveauth.config.RiveConfig;
import me.ritanium.riveauth.database.model.AccountRecord;
import me.ritanium.riveauth.database.repository.AccountRepository;
import me.ritanium.riveauth.database.Database;
import me.ritanium.riveauth.database.DatabaseException;
import me.ritanium.riveauth.log.JulLogger;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SchemaMigrationTest {
    private static final String PASSWORD_HASH = "$argon2id$v=19$m=8192,t=2,p=1$c2FsdHNhbHQ$abcdefghijklmnopqrstuv";
    private static final JulLogger LOGGER = new JulLogger(Logger.getLogger("schema-migration"), false);

    @TempDir
    Path dataDir;

    @Test
    void sqliteFreshDatabaseInitializes() throws Exception {
        try (Database database = openSqlite()) {
            assertEquals(2, schemaVersion(sqliteJdbc()));
            assertTrue(sqliteIndexExists("idx_accounts_premium_uuid"));
            assertTrue(sqliteIndexExists("idx_accounts_offline_uuid"));
            AccountRepository repository = new AccountRepository(database);
            AccountRecord created = repository.createCracked("Steve", PASSWORD_HASH, "127.0.0.1");
            assertEquals(PASSWORD_HASH, created.passwordHash());
            assertEquals("steve", created.usernameNormalized());
        }
    }

    @Test
    void sqliteMigratesExistingV1DatabaseWithoutRewritingAccounts() throws Exception {
        UUID offline = UUID.fromString("11111111-1111-1111-1111-111111111111");
        seedSqliteV1(offline, false);
        try (Database database = openSqlite()) {
            AccountRepository repository = new AccountRepository(database);
            AccountRecord account = repository.findByUsername("Alex").orElseThrow();
            assertEquals(PASSWORD_HASH, account.passwordHash());
            assertEquals(offline, account.offlineUuid());
            assertEquals("Alex", account.username());
            assertEquals(2, schemaVersion(sqliteJdbc()));
            assertTrue(sqliteIndexExists("idx_accounts_offline_uuid"));
            assertTrue(sqliteIndexExists("idx_accounts_premium_uuid"));
        }
    }

    @Test
    void sqliteRecoversFromPartialMigration() throws Exception {
        UUID offline = UUID.fromString("22222222-2222-2222-2222-222222222222");
        seedSqliteV1(offline, true);
        try (Connection connection = DriverManager.getConnection(sqliteJdbc());
             Statement statement = connection.createStatement()) {
            statement.execute("DROP INDEX IF EXISTS idx_accounts_premium_uuid");
            statement.execute("DROP INDEX IF EXISTS idx_attempts_user");
        }
        try (Database database = openSqlite()) {
            AccountRecord account = new AccountRepository(database).findByUsername("Alex").orElseThrow();
            assertEquals(PASSWORD_HASH, account.passwordHash());
            assertEquals(offline, account.offlineUuid());
            assertTrue(sqliteIndexExists("idx_accounts_premium_uuid"));
            assertTrue(sqliteIndexExists("idx_attempts_user"));
            assertEquals(2, schemaVersion(sqliteJdbc()));
        }
    }

    @Test
    void sqliteMigrationIsIdempotent() throws Exception {
        try (Database first = openSqlite()) {
            new AccountRepository(first).createCracked("Idem", PASSWORD_HASH, "10.0.0.1");
        }
        try (Database second = openSqlite()) {
            AccountRecord account = new AccountRepository(second).findByUsername("Idem").orElseThrow();
            assertEquals(PASSWORD_HASH, account.passwordHash());
            assertEquals(2, schemaVersion(sqliteJdbc()));
        }
    }

    @Test
    void sqliteGenuineSqlErrorIsNotSuppressedAndKeepsRows() throws Exception {
        seedSqliteV1(UUID.fromString("33333333-3333-3333-3333-333333333333"), true);
        try (Connection connection = DriverManager.getConnection(sqliteJdbc());
             Statement statement = connection.createStatement()) {
            statement.execute("""
                    INSERT INTO riveauth_accounts(
                      username, username_normalized, account_type, offline_uuid, premium_uuid,
                      password_hash, registered_at, locked, must_change_password, registration_ip
                    ) VALUES (
                      'Other', 'other', 'CRACKED', '33333333-3333-3333-3333-333333333333', NULL,
                      '%s', 1, 0, 0, '127.0.0.1'
                    )
                    """.formatted(PASSWORD_HASH));
        }
        DatabaseException error = assertThrows(DatabaseException.class, this::openSqlite);
        assertTrue(error.getMessage().contains("Unable to initialize database"));
        try (Connection connection = DriverManager.getConnection(sqliteJdbc());
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT COUNT(*) FROM riveauth_accounts")) {
            assertTrue(rs.next());
            assertEquals(2, rs.getInt(1));
        }
        try (Connection connection = DriverManager.getConnection(sqliteJdbc());
             PreparedStatement ps = connection.prepareStatement(
                     "SELECT password_hash FROM riveauth_accounts WHERE username_normalized = ?")) {
            ps.setString(1, "alex");
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertEquals(PASSWORD_HASH, rs.getString(1));
            }
        }
    }

    @Test
    void mysqlRejectsCreateIndexIfNotExists() throws Exception {
        Assumptions.assumeTrue(mysqlAvailable(), "MySQL is not available");
        try (Connection connection = mysqlConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("DROP TABLE IF EXISTS riveauth_probe");
            statement.execute("CREATE TABLE riveauth_probe (id INT PRIMARY KEY)");
            SQLException error = assertThrows(SQLException.class, () -> statement.execute(
                    "CREATE INDEX IF NOT EXISTS idx_probe ON riveauth_probe(id)"));
            assertTrue(error.getMessage().contains("IF NOT EXISTS"));
            statement.execute("DROP TABLE riveauth_probe");
        }
    }

    @Test
    void mysqlFreshDatabaseInitializes() throws Exception {
        Assumptions.assumeTrue(mysqlAvailable(), "MySQL is not available");
        resetMysql();
        try (Database database = openMysql()) {
            assertEquals(Database.Dialect.MYSQL, database.dialect());
            assertEquals(2, schemaVersion(mysqlJdbc(), mysqlUser(), mysqlPassword()));
            assertTrue(serverIndexExists(mysqlJdbc(), mysqlUser(), mysqlPassword(), "idx_accounts_premium_uuid"));
            AccountRecord created = new AccountRepository(database).createCracked("Steve", PASSWORD_HASH, "127.0.0.1");
            assertEquals(PASSWORD_HASH, created.passwordHash());
        }
    }

    @Test
    void mysqlMigratesPartialAndExistingDatabase() throws Exception {
        Assumptions.assumeTrue(mysqlAvailable(), "MySQL is not available");
        resetMysql();
        UUID offline = UUID.fromString("44444444-4444-4444-4444-444444444444");
        seedServerV1(mysqlJdbc(), mysqlUser(), mysqlPassword(), offline, true);
        try (Database database = openMysql()) {
            AccountRecord account = new AccountRepository(database).findByUsername("Alex").orElseThrow();
            assertEquals(PASSWORD_HASH, account.passwordHash());
            assertEquals(offline, account.offlineUuid());
            assertEquals(2, schemaVersion(mysqlJdbc(), mysqlUser(), mysqlPassword()));
            assertTrue(serverIndexExists(mysqlJdbc(), mysqlUser(), mysqlPassword(), "idx_accounts_offline_uuid"));
        }
        try (Database again = openMysql()) {
            AccountRecord account = new AccountRepository(again).findByUsername("Alex").orElseThrow();
            assertEquals(PASSWORD_HASH, account.passwordHash());
        }
    }

    @Test
    void mariadbFreshAndExistingDatabase() throws Exception {
        Assumptions.assumeTrue(mariadbAvailable(), "MariaDB is not available");
        resetMariadb();
        try (Database database = openMariadb()) {
            assertEquals(Database.Dialect.MARIADB, database.dialect());
            assertEquals(2, schemaVersion(mariadbJdbc(), mariadbUser(), mariadbPassword()));
            new AccountRepository(database).createCracked("Steve", PASSWORD_HASH, "127.0.0.1");
        }
        UUID offline = UUID.fromString("55555555-5555-5555-5555-555555555555");
        resetMariadb();
        seedServerV1(mariadbJdbc(), mariadbUser(), mariadbPassword(), offline, false);
        try (Database database = openMariadb()) {
            AccountRecord account = new AccountRepository(database).findByUsername("Alex").orElseThrow();
            assertEquals(PASSWORD_HASH, account.passwordHash());
            assertEquals(offline, account.offlineUuid());
            assertEquals(2, schemaVersion(mariadbJdbc(), mariadbUser(), mariadbPassword()));
            assertTrue(serverIndexExists(mariadbJdbc(), mariadbUser(), mariadbPassword(), "idx_sessions_expires"));
        }
    }

    @Test
    void mysqlFailedMigrationDoesNotOpenDatabase() throws Exception {
        Assumptions.assumeTrue(mysqlAvailable(), "MySQL is not available");
        resetMysql();
        seedServerV1(mysqlJdbc(), mysqlUser(), mysqlPassword(),
                UUID.fromString("66666666-6666-6666-6666-666666666666"), true);
        try (Connection connection = mysqlConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("""
                    INSERT INTO riveauth_accounts(
                      username, username_normalized, account_type, offline_uuid, premium_uuid,
                      password_hash, registered_at, locked, must_change_password, registration_ip
                    ) VALUES (
                      'Other', 'other', 'CRACKED', '66666666-6666-6666-6666-666666666666', NULL,
                      '%s', 1, 0, 0, '127.0.0.1'
                    )
                    """.formatted(PASSWORD_HASH));
        }
        assertThrows(DatabaseException.class, this::openMysql);
        try (Connection connection = mysqlConnection();
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT COUNT(*), MIN(password_hash) FROM riveauth_accounts")) {
            assertTrue(rs.next());
            assertEquals(2, rs.getInt(1));
            assertEquals(PASSWORD_HASH, rs.getString(2));
        }
    }

    private Database openSqlite() {
        return new Database(sqliteConfig(), dataDir, LOGGER);
    }

    private Database openMysql() {
        return new Database(serverConfig("MYSQL", mysqlPort()), dataDir, LOGGER);
    }

    private Database openMariadb() {
        return new Database(serverConfig("MARIADB", mariadbPort()), dataDir, LOGGER);
    }

    private RiveConfig sqliteConfig() {
        Map<String, Object> database = new LinkedHashMap<>();
        database.put("type", "SQLITE");
        database.put("sqlite-file", "riveauth.db");
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("database", database);
        return new RiveConfig(root);
    }

    private RiveConfig serverConfig(String type, int port) {
        Map<String, Object> database = new LinkedHashMap<>();
        database.put("type", type);
        database.put("host", "127.0.0.1");
        database.put("port", port);
        database.put("name", "riveauth");
        database.put("username", type.equals("MYSQL") ? mysqlUser() : mariadbUser());
        database.put("password", type.equals("MYSQL") ? mysqlPassword() : mariadbPassword());
        database.put("pool-size", 2);
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("database", database);
        return new RiveConfig(root);
    }

    private void seedSqliteV1(UUID offline, boolean withVersion1) throws Exception {
        try (Connection connection = DriverManager.getConnection(sqliteJdbc());
             Statement statement = connection.createStatement()) {
            createV1Tables(statement, true);
            insertAlex(connection, offline);
            if (withVersion1) {
                statement.execute("""
                        CREATE TABLE IF NOT EXISTS riveauth_schema_version (
                          version INTEGER PRIMARY KEY,
                          applied_at BIGINT NOT NULL
                        )
                        """);
                statement.execute("INSERT INTO riveauth_schema_version(version, applied_at) VALUES (1, 1)");
                statement.execute("CREATE INDEX IF NOT EXISTS idx_accounts_premium_uuid ON riveauth_accounts(premium_uuid)");
                statement.execute("CREATE INDEX IF NOT EXISTS idx_attempts_user ON riveauth_login_attempts(username_normalized, attempted_at)");
                statement.execute("CREATE INDEX IF NOT EXISTS idx_attempts_ip ON riveauth_login_attempts(ip, attempted_at)");
                statement.execute("CREATE INDEX IF NOT EXISTS idx_conflicts_user ON riveauth_conflicts(username_normalized, resolved)");
                statement.execute("CREATE INDEX IF NOT EXISTS idx_sessions_expires ON riveauth_sessions(expires_at)");
            }
        }
    }

    private void seedServerV1(String jdbc, String user, String password, UUID offline, boolean partialWithoutIndexes)
            throws Exception {
        try (Connection connection = DriverManager.getConnection(jdbc, user, password);
             Statement statement = connection.createStatement()) {
            createV1Tables(statement, false);
            insertAlex(connection, offline);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS riveauth_schema_version (
                      version INTEGER PRIMARY KEY,
                      applied_at BIGINT NOT NULL
                    )
                    """);
            if (!partialWithoutIndexes) {
                statement.execute("INSERT INTO riveauth_schema_version(version, applied_at) VALUES (1, 1)");
                statement.execute("CREATE INDEX idx_accounts_premium_uuid ON riveauth_accounts(premium_uuid)");
                statement.execute("CREATE INDEX idx_attempts_user ON riveauth_login_attempts(username_normalized, attempted_at)");
                statement.execute("CREATE INDEX idx_attempts_ip ON riveauth_login_attempts(ip, attempted_at)");
                statement.execute("CREATE INDEX idx_conflicts_user ON riveauth_conflicts(username_normalized, resolved)");
                statement.execute("CREATE INDEX idx_sessions_expires ON riveauth_sessions(expires_at)");
            }
        }
    }

    private static void createV1Tables(Statement statement, boolean sqlite) throws SQLException {
        String id = sqlite ? "INTEGER PRIMARY KEY AUTOINCREMENT" : "BIGINT PRIMARY KEY AUTO_INCREMENT";
        String bool = sqlite ? "INTEGER" : "TINYINT(1)";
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

    private static void insertAlex(Connection connection, UUID offline) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("""
                INSERT INTO riveauth_accounts(
                  username, username_normalized, account_type, offline_uuid, premium_uuid,
                  password_hash, registered_at, locked, must_change_password, registration_ip
                ) VALUES (?, ?, ?, ?, NULL, ?, ?, 0, 0, ?)
                """)) {
            ps.setString(1, "Alex");
            ps.setString(2, "alex");
            ps.setString(3, "CRACKED");
            ps.setString(4, offline.toString());
            ps.setString(5, PASSWORD_HASH);
            ps.setLong(6, 1_700_000_000_000L);
            ps.setString(7, "127.0.0.1");
            ps.executeUpdate();
        }
    }

    private String sqliteJdbc() {
        return "jdbc:sqlite:" + dataDir.resolve("riveauth.db").toAbsolutePath();
    }

    private int schemaVersion(String jdbc) throws SQLException {
        try (Connection connection = DriverManager.getConnection(jdbc)) {
            return schemaVersion(connection);
        }
    }

    private int schemaVersion(String jdbc, String user, String password) throws SQLException {
        try (Connection connection = DriverManager.getConnection(jdbc, user, password)) {
            return schemaVersion(connection);
        }
    }

    private static int schemaVersion(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT COALESCE(MAX(version), 0) FROM riveauth_schema_version")) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private boolean sqliteIndexExists(String name) throws SQLException {
        try (Connection connection = DriverManager.getConnection(sqliteJdbc());
             PreparedStatement ps = connection.prepareStatement(
                     "SELECT 1 FROM sqlite_master WHERE type = 'index' AND name = ?")) {
            ps.setString(1, name);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private boolean serverIndexExists(String jdbc, String user, String password, String name) throws SQLException {
        try (Connection connection = DriverManager.getConnection(jdbc, user, password);
             PreparedStatement ps = connection.prepareStatement("""
                     SELECT 1 FROM information_schema.statistics
                     WHERE table_schema = DATABASE() AND index_name = ?
                     LIMIT 1
                     """)) {
            ps.setString(1, name);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private void resetMysql() throws SQLException {
        resetServer(mysqlJdbc(), mysqlUser(), mysqlPassword());
    }

    private void resetMariadb() throws SQLException {
        resetServer(mariadbJdbc(), mariadbUser(), mariadbPassword());
    }

    private static void resetServer(String jdbc, String user, String password) throws SQLException {
        try (Connection connection = DriverManager.getConnection(jdbc, user, password);
             Statement statement = connection.createStatement()) {
            statement.execute("SET FOREIGN_KEY_CHECKS = 0");
            for (String table : new String[]{
                    "riveauth_accounts",
                    "riveauth_premium_reservations",
                    "riveauth_sessions",
                    "riveauth_login_attempts",
                    "riveauth_conflicts",
                    "riveauth_audit_logs",
                    "riveauth_blocked_ips",
                    "riveauth_schema_version",
                    "riveauth_probe"
            }) {
                statement.execute("DROP TABLE IF EXISTS " + table);
            }
            statement.execute("SET FOREIGN_KEY_CHECKS = 1");
        }
    }

    private Connection mysqlConnection() throws SQLException {
        return DriverManager.getConnection(mysqlJdbc(), mysqlUser(), mysqlPassword());
    }

    private boolean mysqlAvailable() {
        return canConnect(mysqlJdbc(), mysqlUser(), mysqlPassword());
    }

    private boolean mariadbAvailable() {
        return canConnect(mariadbJdbc(), mariadbUser(), mariadbPassword());
    }

    private static boolean canConnect(String jdbc, String user, String password) {
        try (Connection connection = DriverManager.getConnection(jdbc, user, password)) {
            return connection.isValid(3);
        } catch (SQLException ex) {
            return false;
        }
    }

    private static String mysqlJdbc() {
        return "jdbc:mysql://127.0.0.1:" + mysqlPort() + "/riveauth?useUnicode=true&characterEncoding=utf8&sslMode=PREFERRED&allowPublicKeyRetrieval=true";
    }

    private static String mariadbJdbc() {
        return "jdbc:mariadb://127.0.0.1:" + mariadbPort() + "/riveauth";
    }

    private static int mysqlPort() {
        return Integer.parseInt(env("RIVEAUTH_TEST_MYSQL_PORT", "3306"));
    }

    private static int mariadbPort() {
        return Integer.parseInt(env("RIVEAUTH_TEST_MARIADB_PORT", "3307"));
    }

    private static String mysqlUser() {
        return env("RIVEAUTH_TEST_MYSQL_USER", "riveauth");
    }

    private static String mysqlPassword() {
        return env("RIVEAUTH_TEST_MYSQL_PASSWORD", "riveauth");
    }

    private static String mariadbUser() {
        return env("RIVEAUTH_TEST_MARIADB_USER", "riveauth");
    }

    private static String mariadbPassword() {
        return env("RIVEAUTH_TEST_MARIADB_PASSWORD", "riveauth");
    }

    private static String env(String key, String fallback) {
        String value = System.getenv(key);
        return value == null || value.isBlank() ? fallback : value;
    }
}
