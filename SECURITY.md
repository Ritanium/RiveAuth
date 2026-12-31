# Security

## Reporting

Report vulnerabilities privately to the repository owner. Do not open a public issue for an exploitable authentication bypass.

## Design notes

- Premium ownership is proven only by Minecraft session authentication.
- Failed premium authentication is never downgraded to cracked authentication.
- Usernames are compared case-insensitively.
- Passwords are hashed with Argon2id and unique salts. Plaintext passwords are never stored.
- Paper backends never receive passwords or password hashes.
- Plugin messages are HMAC-signed, bound to the live player UUID, timestamped and nonce-checked.
- If the database is unavailable, connections are denied.
- Administrative password setting is disabled by default because command logs can capture secrets.

## Operational requirements

- Use Velocity modern forwarding.
- Firewall Paper ports so only the proxy can connect.
- Copy the same `network.shared-secret` to Velocity and every Paper backend.
- Keep Java 25 and current Paper/Velocity builds.
- Do not log `/login` or `/register` arguments.

## Known limitations

- IP sessions can be shared by players behind the same public address or carrier-grade NAT.
- Other plugins can intercept `/login` and `/register` if they listen to commands first.
- Direct connections to Paper backends bypass the proxy and must be blocked by firewall rules.
- Paper cannot cancel every plugin-message channel used by other plugins. Velocity drops client-supplied `riveauth:main` messages.
- `/ra premium verify` cannot prove ownership for an offline player. The player must reconnect through the premium hostname.
- This release supports a single Velocity proxy. Multiple proxies would need shared session revocation beyond local plugin messages.
- Account deletion or conflict release does not migrate inventories, permissions or other plugin data.
