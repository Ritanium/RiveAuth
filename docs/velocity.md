# Velocity configuration

## velocity.toml

Use online mode on the proxy and modern forwarding:

```toml
online-mode = true
player-info-forwarding-mode = "modern"

[servers]
auth = "127.0.0.1:30066"
lobby = "127.0.0.1:30067"
try = ["auth"]
```

`try` should start with the authentication server. RiveAuth also forces unauthenticated players onto `network.auth-server` during `ServerPreConnectEvent`.

Change the backend names with:

```text
/ra setauthserver auth
/ra setdefaultserver lobby
```

Those commands write `config.yml` immediately. The named servers must already exist in `velocity.toml`.

## Forwarding secret

Copy Velocity's `forwarding.secret` into each Paper `config/paper-global.yml`:

```yaml
proxies:
  velocity:
    enabled: true
    online-mode: true
    secret: "paste-velocity-forwarding-secret"
```

This forwarding secret is not the same value as RiveAuth `network.shared-secret`. Both are required.

## RiveAuth proxy config

Important keys in `plugins/riveauth/config.yml`:

- `routing.cracked-hostname`
- `general.discord` (replaces `{discord}` in messages, including the premium and cracked hostname kicks)
- `network.auth-server`
- `network.default-server`
- `network.shared-secret`
- `network.fail-closed`

If the database cannot be opened, Velocity still starts, but RiveAuth denies logins.

On cracked logins Velocity replaces the GameProfile UUID with the account's stored offline UUID. After `/ra rename`, that stored UUID stays with the account, so Paper backends still see the same player identity under the new username.

## Firewall

Bind Paper to localhost or a private interface. Do not expose backend ports. Direct connections skip Velocity authentication and must be blocked.

## Permissions

Grant LuckPerms nodes on the proxy. Account, session, premium and database commands execute on Velocity. A Paper-only admin node cannot manage accounts.

Velocity has no RiveCore rank API. `{displayname}` on proxy messages uses the value Paper sent for that player. Admin commands send their database result immediately when the message does not use `{displayname}`, which is the shipped `/ra info` and `/ra audit` theme. If a custom message uses `{displayname}`, Velocity uses a cached prefix when it is already known and otherwise waits only briefly before falling back to the username. Plugin messages need a player who is already connected to a backend. If nobody is connected, Velocity cannot ask Paper and `{displayname}` is the escaped username.

## Single proxy

This release keeps live authentication state in the Velocity process. Session rows are stored in the database, but two proxies would need a shared revocation channel that is not implemented. Run one Velocity instance.
