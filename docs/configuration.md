# Configuration reference

Generated files:

- Velocity and Paper: `config.yml`
- Velocity and Paper: `messages.yml`

Paper only needs the shared secret, `network.this-auth-server`, restriction, spawn and message settings. Database credentials belong on Velocity.

## Restart required

`/ra reload` does not apply:

- `database.type`, host, port, name, credentials, pool size
- `network.shared-secret`
- Argon2 memory, iterations and parallelism

Reload does apply messages, timeouts, session flags that are read live, and restriction toggles.

## Sections

- `general`: server name, Discord invite (`general.discord`, default `https://discord.gg/YOUR_INVITE`), debug
- `database`: engine, pool and retention
- `premium`: enable, auto-login, username protection, timeout
- `cracked`: enable, unclaimed premium names, registration limit
- `conflicts`: kick and notify behaviour
- `routing`: premium and cracked hostnames
- `sessions`: duration, IP binding, refresh, persistence
- `passwords`: length, common-password checks, Argon2id cost
- `authentication`: timeout, reminders, attempts, cooldown
- `restrictions`: movement, chat, commands, inventory, effects
- `titles` and `sounds`
- `spawn`: auth, login, register and after locations
- `network`: auth server, default server, return behaviour, shared secret, and Paper `this-auth-server`
- `audit` and `security`

## Defaults

- Session duration: 28800 seconds
- Authentication timeout: 60 seconds
- Reminder interval: 10 seconds
- Password length: 8 to 64
- Hashing: Argon2id
- Cracked hostname: `cracked.localhost`
- `premium.allow-offline-fallback`: false
- Paper `network.this-auth-server`: omitted. When omitted, Paper is the auth server only if its backend name matches `network.auth-server` (default `auth`). Set `true` on the auth backend and `false` on lobby and gameplay backends.

Even if offline fallback is enabled, a failed premium login is not converted into cracked authentication.

## Messages

All player-facing and admin command responses are MiniMessage strings in `messages.yml`. Defaults use named colours, HEX colours and gradients. Placeholders include `{player}`, `{username}`, `{displayname}`, `{uuid}`, `{server}`, `{time}`, `{remaining}`, `{attempts}`, `{discord}`, `{account_type}`, `{version}`, `{reason}`, `{prefix}`, `{page}`, `{pages}`, `{total}`, `{locked}`, `{ip}`, `{blocked}`, `{accounts}`, `{premium}`, `{cracked}`, `{sessions}`, `{conflicts}`, `{actor}`, `{action}`, `{details}`, `{hash}`, `{password_hash}`, `{registered_at}`, `{last_login}` and `{session}`. `{username}` is the raw Minecraft name. `{displayname}` is the RiveCore rank prefix immediately followed by that player's username, with no space. On admin commands that name another player, `{displayname}` uses the requested player's visible rank prefix and username, including when that player is online on another backend or offline and a backend player is connected so Velocity can query Paper. If no prefix can be resolved, `{displayname}` is the raw username. Admin replies that do not use `{displayname}` are sent as soon as the database returns. A `{displayname}` lookup uses a cached prefix when it is already known, including after that player logs off. The first admin check after logoff includes the rank prefix. It never uses the command sender's prefix. User-controlled values are escaped before MiniMessage parsing. Rank prefixes inside `{displayname}` are treated as MiniMessage.

Command syntax such as `/login <password>` is written as literal text in the default messages.

On startup and `/ra reload`, RiveAuth adds missing message keys. If a value still matches the previous shipped default, it is replaced with the new default. Custom edits are kept, including a color-only change. Obsolete keys such as the old player help text are removed only when they still match the previous default.

`premium.cracked-rejected` is the multi-line kick shown when a cracked or offline client tries the premium hostname. `premium.cracked-hostname` is the multi-line kick shown when a premium client tries the cracked hostname. `premium.protected` remains the kick for a cracked client that uses a reserved premium username. Edit those lines in `messages.yml`. `{discord}` is filled from `general.discord`. MiniMessage tags and HEX colours work on each line. `<pink>` is accepted as Minecraft pink (`light_purple`).
