# Database setup

Velocity owns the database. Paper backends do not connect to it.

## SQLite

```yaml
database:
  type: SQLITE
  sqlite-file: riveauth.db
```

The file is created in `plugins/riveauth/`. SQLite is appropriate for a single proxy and modest player counts.

`/ra database backup` copies the SQLite file into `plugins/riveauth/backups/`.

## MySQL

Create an empty database and user, then set:

```yaml
database:
  type: MYSQL
  host: localhost
  port: 3306
  name: riveauth
  username: riveauth
  password: "change-me"
  pool-size: 10
```

RiveAuth uses the MySQL Connector/J driver and HikariCP.

## MariaDB

Use `type: MARIADB` with the same host settings. RiveAuth uses the MariaDB Java client.

## Schema

On startup RiveAuth creates and migrates:

- `riveauth_accounts`
- `riveauth_premium_reservations`
- `riveauth_sessions`
- `riveauth_login_attempts`
- `riveauth_conflicts`
- `riveauth_audit_logs`
- `riveauth_blocked_ips`
- `riveauth_schema_version`

Usernames are stored with a normalized lowercase key and a unique constraint. Premium UUIDs are unique when present. Offline UUIDs are unique. A cracked rename keeps the stored offline UUID on the same account row and only changes the username.

Schema migration uses SQL that each engine accepts. SQLite and MariaDB can create tables with `IF NOT EXISTS`. MySQL cannot create indexes with `IF NOT EXISTS`, so RiveAuth checks whether the index already exists and creates it only when it is missing. A restart can finish a migration that stopped after some tables or indexes were created. Existing account rows and password hashes are left in place. If migration fails, logins stay denied.

## Operations

- `/ra database status` checks connectivity.
- `/ra database cleanup` deletes expired sessions and records older than `database.retention-days`.
- Database type, host, credentials and pool size require a restart.
- If the database is down, logins are denied.

Do not commit database passwords, SQLite files or backups.
