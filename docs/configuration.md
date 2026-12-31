# Configuration reference

Generated files:

- `plugins/riveauth/config.yml`
- `plugins/riveauth/messages.yml`

## Restart required

These options are not applied by `/ra reload`:

- `database.type`, host, port, name, credentials, pool size
- `network.shared-secret`
- Argon2 memory, iterations and parallelism

## Defaults

See the generated `config.yml`. Important defaults:

- Session duration: 28800 seconds
- Authentication timeout: 60 seconds
- Password length: 8 to 64
- Hashing: Argon2id
- Premium hostname: default connection address
- Cracked hostname: `cracked.localhost`

`premium.allow-offline-fallback` remains false. Even if it is enabled, a failed premium login is not converted into cracked authentication.

Player-facing text lives in `messages.yml` and uses MiniMessage. Placeholders include `{player}`, `{username}`, `{uuid}`, `{server}`, `{time}`, `{remaining}`, `{attempts}`, `{discord}`, `{account_type}`, `{version}`, `{reason}` and `{prefix}`.
