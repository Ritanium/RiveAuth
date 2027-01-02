# Troubleshooting

## Players are kicked for a database error

Run `/ra database status` on Velocity. If SQLite cannot be written or MySQL/MariaDB is unreachable, RiveAuth denies logins. Check file permissions, credentials and that the database host is reachable from the proxy.

## Players cannot move on lobby or another gameplay server

Authentication locks belong on the auth server only. On lobby and other backends set `network.this-auth-server: false` in that Paper `config.yml`, then restart or run `/ra reload`. If the key is omitted, Paper applies locks only when the backend name matches `network.auth-server`.

## Paper never unlocks players

- Confirm both sides use the same `network.shared-secret`.
- Confirm Velocity modern forwarding is enabled and the forwarding secrets match.
- Confirm the Paper server is reached through Velocity, not directly.
- Look for `Rejected unauthenticated plugin message` in the Paper log. That usually means a secret mismatch, clock skew over 30 seconds, or a replayed message.

## Cracked players cannot join the main address

That is expected. The default hostname forces premium authentication. Give cracked players the cracked hostname and set `routing.cracked-hostname` to that DNS name.

A cracked client on the premium hostname is disconnected with `premium.cracked-rejected` from `messages.yml`. That replaces the vanilla Invalid session text. Clients older than 1.20.2 may omit the login UUID, and a cracked client that sends a version 4 UUID can still fail Mojang authentication with the vanilla session error.

## Premium players cannot join the cracked address

That is expected. A premium client on the cracked hostname is disconnected with `premium.cracked-hostname`. Ask the player to reconnect with the premium address. A cracked client that uses a reserved premium username still sees `premium.protected`.

## Premium players are kicked with an ownership conflict

A cracked account already registered that name. Resolve it with `/ra conflict resolve`. Do not delete data until staff have chosen keep, rename, release, reserve or deny.

## A renamed cracked player lost inventory

`/ra rename` keeps the original cracked UUID. The player must reconnect with the new username so Velocity can assign that stored UUID. If they still join with a different UUID, check that Velocity and every Paper backend are on the same RiveAuth version and that modern forwarding is enabled. A later cracked player who uses the old username receives a new UUID and does not inherit the renamed player's data.

## `/login` does nothing

The command is handled by Velocity. Make sure `RiveAuth-Velocity.jar` is loaded and the player is connected through the proxy. If another plugin cancels commands, RiveAuth may never see `/login`.

## `/ra setpassword` is refused

Direct password setting is disabled by default because command logs can capture the password. Use `/ra unregister` and have the player run `/register`.

## Reload did not change database settings

Database, hashing cost and the shared secret require a restart.

## Setup check fails

- The Velocity server names must match `network.auth-server` and `network.default-server`.
- Paper auth spawn needs a loaded world.
- The shared secret must be at least 16 characters on both sides.

## `/riveauth` is missing or looks unknown

That is expected for players who are not operators and do not have a `riveauth.admin` permission. Grant the needed node, or use an operator account. The command stays available to console.

## Messages did not change after update

Restart the server or run `/ra reload`. Unchanged default values in `messages.yml` are updated automatically. Custom message edits are left in place, including a change that only edits the color. The broken `admin.server-set` tag `<greenSet` is repaired to `<green>Set` when that exact value is still present.

## `{displayname}` shows only the raw name

Paper fills `{displayname}` from RiveCore `RankService.presentation` and the requested player's username. Velocity asks a connected backend, including for an offline target, using that account's persistent UUID. If RiveCore reports an empty prefix, the raw username is expected. If no player is connected to any backend, Velocity cannot send the plugin message and the raw username is expected. `/ra info <player>` and `/ra audit <player>` must show that player's prefix, not the command sender's. After that player logs off, the first admin check still includes the rank prefix when it is already known or a backend can resolve it. If no prefix can be resolved, the raw username is shown.

## Sessions do not restore

Sessions restore only for cracked accounts, only from the same IP when `sessions.require-same-ip` is true, and only before `sessions.duration` expires. Reconnecting does not refresh the timer unless `sessions.refresh-on-reconnect` is true.
