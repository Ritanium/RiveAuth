# Installation

## Requirements

- Java 25. Paper 26.1+ and Velocity 4.0+ both require Java 25.
- Velocity 4.4.1, which added Minecraft 26.4.1 support.
- Paper 26.4.1. The current API artifact is `26.4.1.build.94-beta`.
- Optional MySQL or MariaDB for multi-server databases. SQLite is the default.

RiveAuth 1.0.8 is built for this stack. Do not install it on older Paper or Velocity builds.

## Files

| Artifact | Where it goes |
|---|---|
| `RiveAuth-Velocity.jar` | Velocity `plugins/` |
| `RiveAuth-Paper.jar` | Every Paper backend `plugins/` folder, including the auth server and gameplay servers |

Velocity is the authentication authority. Paper never needs database credentials or password hashes.

## First start

1. Install Java 25 and confirm `java -version`.
2. Put `RiveAuth-Velocity.jar` in the Velocity plugins folder and start the proxy once.
3. RiveAuth writes `plugins/riveauth/config.yml`, `messages.yml` and, for SQLite, `riveauth.db`. Existing `messages.yml` files receive new defaults for keys that were never customised.
4. Copy `network.shared-secret` from the Velocity config into each Paper `plugins/RiveAuth/config.yml`. The values must match exactly.
5. In `velocity.toml`, register backend names that match `network.auth-server` and `network.default-server`. Defaults are `auth` and `lobby`.
6. On the auth Paper server set `network.this-auth-server: true`, or leave it unset if that backend's name matches `network.auth-server`. On lobby and every other backend set `network.this-auth-server: false`.
7. On every Paper server set `online-mode=false` in `server.properties`.
8. Enable Velocity modern forwarding. See [Velocity configuration](velocity.md).
9. Firewall Paper ports so only the proxy can connect.
10. Restart Velocity and every Paper backend.
11. Join the auth server as an operator and run `/riveauth setspawn` and `/riveauth setafterspawn`.
12. Run `/riveauth checksetup` on Velocity and Paper.

## Hostname routing

Minecraft cannot reliably tell a premium client from a cracked client that uses the same username on one hostname. RiveAuth therefore uses two addresses:

- Default address, for example `play.example.com`: Velocity forces online-mode. The client must complete Mojang session authentication. Cracked clients are disconnected with the `premium.cracked-rejected` message.
- Cracked address, default `cracked.localhost`: Velocity forces offline-mode. Point a real DNS name such as `cracked.example.com` at the same proxy and set `routing.cracked-hostname`. Premium clients that join this address are disconnected with `premium.cracked-hostname`.

Premium-protected names used by cracked clients are rejected with `premium.protected`. Failed premium authentication is never converted into cracked authentication.

## After install

- Premium players join the default address and are authenticated automatically after the first verified join.
- Cracked players join the cracked address and use `/register` or `/login`.
- Unauthenticated players are held on the auth server and cannot use gameplay commands.

See [Troubleshooting](troubleshooting.md) if Paper never unlocks a player.
