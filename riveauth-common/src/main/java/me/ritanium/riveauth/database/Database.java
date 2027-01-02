package me.ritanium.riveauth.database;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import me.ritanium.riveauth.config.RiveConfig;
import me.ritanium.riveauth.log.RiveLogger;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Locale;
import me.ritanium.riveauth.database.migration.SchemaMigrator;

public final class Database implements AutoCloseable {
    private final HikariDataSource dataSource;
    private final Dialect dialect;
    private final RiveLogger logger;

    public Database(RiveConfig config, Path dataDirectory, RiveLogger logger) {
        this.logger = logger;
        String type = config.databaseType().toUpperCase(Locale.ROOT);
        this.dialect = switch (type) {
            case "MYSQL" -> Dialect.MYSQL;
            case "MARIADB" -> Dialect.MARIADB;
            default -> Dialect.SQLITE;
        };
        HikariConfig hikari = new HikariConfig();
        hikari.setPoolName("RiveAuth");
        hikari.setMaximumPoolSize(Math.max(2, config.databasePoolSize()));
        hikari.setMinimumIdle(1);
        hikari.setConnectionTimeout(8_000);
        hikari.setValidationTimeout(3_000);
        hikari.setInitializationFailTimeout(8_000);
        switch (type) {
            case "MYSQL" -> {
                hikari.setJdbcUrl("jdbc:mysql://" + config.databaseHost() + ":" + config.databasePort() + "/"
                        + config.databaseName() + "?useUnicode=true&characterEncoding=utf8&sslMode=PREFERRED");
                hikari.setUsername(config.databaseUsername());
                hikari.setPassword(config.databasePassword());
                hikari.setDriverClassName("com.mysql.cj.jdbc.Driver");
            }
            case "MARIADB" -> {
                hikari.setJdbcUrl("jdbc:mariadb://" + config.databaseHost() + ":" + config.databasePort() + "/"
                        + config.databaseName());
                hikari.setUsername(config.databaseUsername());
                hikari.setPassword(config.databasePassword());
                hikari.setDriverClassName("org.mariadb.jdbc.Driver");
            }
            default -> {
                Path file = dataDirectory.resolve(config.sqliteFile());
                hikari.setJdbcUrl("jdbc:sqlite:" + file.toAbsolutePath());
                hikari.setDriverClassName("org.sqlite.JDBC");
                hikari.setMaximumPoolSize(1);
            }
        }
        HikariDataSource created = null;
        try {
            created = new HikariDataSource(hikari);
            this.dataSource = created;
            try (Connection connection = created.getConnection()) {
                if (!connection.isValid(3)) {
                    throw new DatabaseException("Database connection is not valid");
                }
            }
            SchemaMigrator.migrate(this);
            logger.info("Connected to " + type + " database");
        } catch (Exception ex) {
            if (created != null) {
                created.close();
            }
            throw new DatabaseException("Unable to initialize database", ex);
        }
    }

    public boolean sqlite() {
        return dialect == Dialect.SQLITE;
    }

    public Dialect dialect() {
        return dialect;
    }

    public enum Dialect {
        SQLITE,
        MYSQL,
        MARIADB
    }

    public Connection connection() throws SQLException {
        return dataSource.getConnection();
    }

    public boolean healthy() {
        try (Connection connection = dataSource.getConnection()) {
            return connection.isValid(3);
        } catch (SQLException ex) {
            logger.error("Database health check failed", ex);
            return false;
        }
    }

    public <T> T transaction(SqlFunction<Connection, T> work) {
        try (Connection connection = connection()) {
            boolean previous = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                T result = work.apply(connection);
                connection.commit();
                return result;
            } catch (Exception ex) {
                connection.rollback();
                if (ex instanceof RuntimeException runtime) {
                    throw runtime;
                }
                throw new DatabaseException("Transaction failed", ex);
            } finally {
                connection.setAutoCommit(previous);
            }
        } catch (SQLException ex) {
            throw new DatabaseException("Unable to open database connection", ex);
        }
    }

    @Override
    public void close() {
        dataSource.close();
    }

    @FunctionalInterface
    public interface SqlFunction<T, R> {
        R apply(T value) throws Exception;
    }
}
