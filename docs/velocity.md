# Velocity configuration

## velocity.toml

```toml
online-mode = true
player-info-forwarding-mode = "modern"

[servers]
auth = "127.0.0.1:30066"
lobby = "127.0.0.1:30067"
try = ["auth"]
```

Unauthenticated players are sent to `auth`. After authentication they are sent to `lobby` or their previous gameplay server.

## forwarding.secret

Use the Velocity modern forwarding secret in `config/paper-global.yml` on every backend:

```yaml
proxies:
  velocity:
    enabled: true
    online-mode: true
    secret: "paste-velocity-forwarding-secret"
```

This forwarding secret is not the same value as RiveAuth `network.shared-secret`.

## Firewall

Bind Paper servers to localhost or a private interface. Do not expose backend ports to the internet.
