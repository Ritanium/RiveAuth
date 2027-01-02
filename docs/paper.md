# Paper configuration

Install `RiveAuth-Paper.jar` on every backend, including lobby and minigame servers. Display-name lookups need the Paper plugin on those servers. Authentication locks apply only on the auth server.

## Auth server

Paper decides whether this backend is the auth server with `network.this-auth-server`:

```yaml
network:
  auth-server: "auth"
  this-auth-server: true
```

- `true`: this backend applies movement locks, teleport-back, and the other unauthenticated restrictions.
- `false`: this backend never freezes movement, never teleports the player for authentication, and never blocks normal play. Display-name lookups and signed plugin messages stay enabled.
- Omitted: this backend is the auth server only when its name matches `network.auth-server`. Existing auth-server installs keep working with that default. Velocity reports the backend name on the signed auth-state message. Set `network.server-name` if you want Paper to know the local name before the first player connects.

On lobby and gameplay servers set `network.this-auth-server: false`. Those backends keep plugin messages and rank prefixes. They do not play auth sounds, show auth titles or prompts, or apply movement locks. Tab completion for non-RiveAuth commands stays available. Auth-phase tab completion applies only on the auth server.

RiveCore is optional. When it is present, Paper reads `RankService.presentation` or `cachedPresentation` with `RiveAPI.serverContext()` and fills `{displayname}` with the visible rank prefix immediately followed by that player's username. Hidden staff ranks from `primary` are not used. `ChatService.appearance()` is not an offline rank source. Paper then sends that value to Velocity on `riveauth:main`. Admin lookups use the persistent UUID for that account: the verified premium UUID, or the cracked offline UUID. Do not shade RiveCore into RiveAuth. If RiveCore is absent, `{displayname}` is the raw name.

## server.properties

```properties
online-mode=false
server-port=30066
```

The proxy authenticates premium clients. Paper must not try to authenticate them again.

Paper identifies players by the UUID Velocity forwards. After a cracked rename, Velocity keeps sending the original stored UUID with the new username, so `playerdata`, inventories and other UUID-keyed files stay with that player on every backend.

## Modern forwarding

In `config/paper-global.yml`:

```yaml
proxies:
  velocity:
    enabled: true
    online-mode: true
    secret: "paste-velocity-forwarding-secret"
```

Disable BungeeCord forwarding in `spigot.yml` if it was enabled earlier.

## Shared secret

Copy `network.shared-secret` from Velocity. If the Paper secret is missing or a plugin message fails HMAC, timestamp, UUID or nonce checks, the auth server keeps the player restricted.

## Spawn setup

On the auth server:

```text
/riveauth setspawn
/riveauth setloginspawn
/riveauth setregisterspawn
/riveauth setafterspawn
/riveauth checksetup
```

`/riveauth setspawn` sets the auth location. Players who join the auth server spawn there directly, including premium players and players with an active session while they are held. Their last location is never shown. An authenticated player who visits the auth server without a hold keeps their own location.

With `spawn.separate-login-register: true`, players who have joined this server before spawn at the login location and new players at the register location. If Velocity then reports the opposite, the player is moved once to the other one.

Only the auth server does this. Set `network.this-auth-server: true` there so Paper knows its role from the start. Without that key, Paper uses the backend name Velocity last reported, which it keeps in `backend-name.txt`. Until the first player has joined, that name is unknown and the player is teleported just after joining instead.

If the location is not set or its world is missing, RiveAuth logs a warning and leaves the player where they are. It does not invent a fallback world.

## Restrictions

On the auth server, until Velocity confirms authentication, Paper cancels movement, camera movement, chat, every command except `/register`, `/reg`, `/login`, and `/l`, block changes, item drop and pickup, inventory use, crafting, damage, interaction, teleportation, portals, vehicles and hunger loss. When the network uses a dedicated auth server, those locks stay in place after login until the player is sent away. A player who must change their password stays locked until `/changepassword` succeeds. Other backends skip those locks.

Optional settings:

- `restrictions.blindness`
- `restrictions.hide-players`
- `restrictions.hide-inventory`

Hidden inventories are stored in memory and restored after authentication or disconnect. They are not deleted.

## Sounds and titles

Successful authentication and reminders use `titles` and `sounds` from `config.yml`. Messages come from `messages.yml`.

## Previous location

If `network.return-to-previous-server` is true, Paper stores the last authenticated location and restores it after the next successful login on that backend. Velocity separately remembers the last gameplay server for the current proxy session.
