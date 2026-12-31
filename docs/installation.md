# Installation

## Requirements

- Java 25
- Velocity 4.4.1 or a compatible 4.4.x build that supports Minecraft 26.4.1
- Paper 26.4.1
- Optional: MySQL or MariaDB

## Files

| File | Location |
|---|---|
| `RiveAuth-Velocity.jar` | Velocity `plugins/` |
| `RiveAuth-Paper.jar` | Each Paper `plugins/` |

## First start

1. Start Velocity. RiveAuth writes `plugins/riveauth/config.yml` and `messages.yml`.
2. Copy `network.shared-secret` into each Paper `plugins/RiveAuth/config.yml`.
3. Create Velocity servers named `auth` and `lobby`, or change `network.auth-server` and `network.default-server`.
4. On each Paper server set `online-mode=false` and enable Velocity modern forwarding.
5. Restart the network.

## Hostname routing

Minecraft cannot reliably tell a premium client from a cracked client that uses the same username on one hostname.

- Default address, for example `play.example.com`: forced online-mode / premium authentication.
- Cracked address, default `cracked.localhost`: forced offline-mode. Point a real DNS name such as `cracked.example.com` at the proxy and set `routing.cracked-hostname`.

Premium-protected names are rejected on the cracked hostname.
