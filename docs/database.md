# Database setup

Velocity owns the database. Paper backends do not need database credentials.

## SQLite

```yaml
database:
  type: SQLITE
  sqlite-file: riveauth.db
```

The file is created in `plugins/riveauth/`.

## MySQL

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

## MariaDB

Use `type: MARIADB` with the same host settings.

RiveAuth creates and migrates tables automatically. Database type, host and pool size require a restart.

`/ra database backup` copies the SQLite file. For MySQL or MariaDB, use the database's own backup tools.
