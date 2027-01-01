# Paper configuration

Install `RiveAuth-Paper.jar` on every backend, including lobby and minigame servers. A gameplay server without the Paper plugin will not freeze unauthenticated players if they somehow arrive there.

RiveCore is optional. When it is present, Paper reads `RankService.presentation` or `cachedPresentation` with `RiveAPI.serverContext()` and fills `{displayname}` with the visible rank prefix immediately followed by that player's username. Hidden staff ranks from `primary` are not used. `ChatService.appearance()` is not an offline rank source. Paper then sends that value to Velocity on `riveauth:main`. Admin lookups use the persistent UUID for that account: the verified premium UUID, or the cracked offline UUID. Do not shade RiveCore into RiveAuth. If RiveCore is absent, `{displayname}` is the raw name.

## server.properties

```properties
online-mode=false
server-port=30066
```

The proxy authenticates premium clients. Paper must not try to authenticate them again.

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

Copy `network.shared-secret` from Velocity. If the Paper secret is missing or a plugin message fails HMAC, timestamp, UUID or nonce checks, Paper keeps the player restricted.

## Spawn setup

On the auth server:

```text
/riveauth setspawn
/riveauth setloginspawn
/riveauth setregisterspawn
/riveauth setafterspawn
/riveauth checksetup
```

If a world is missing, RiveAuth logs a warning and leaves the player where they are. It does not invent a fallback world.

## Restrictions

Until Velocity confirms authentication, Paper cancels movement, camera movement, chat, unauthorized commands, block changes, item drop and pickup, inventory use, crafting, damage, interaction, teleportation, portals, vehicles and hunger loss.

Optional settings:

- `restrictions.blindness`
- `restrictions.hide-players`
- `restrictions.hide-inventory`

Hidden inventories are stored in memory and restored after authentication or disconnect. They are not deleted.

## Sounds and titles

Successful authentication and reminders use `titles` and `sounds` from `config.yml`. Messages come from `messages.yml`.

## Previous location

If `network.return-to-previous-server` is true, Paper stores the last authenticated location and restores it after the next successful login on that backend. Velocity separately remembers the last gameplay server for the current proxy session.
