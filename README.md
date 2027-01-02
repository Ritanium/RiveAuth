# RiveAuth

RiveAuth is a production authentication plugin for Velocity networks with Paper backends. It supports premium Minecraft accounts and cracked/offline accounts on the same network without treating a username lookup as proof of ownership.

- Minecraft: 26.4.1
- Paper API: 26.4.1.build.94-beta
- Velocity: 4.4.1
- Java: 25
- Version: 1.2.0
- Author: R1tanium (`me.ritanium`)

## Features

- First-come username ownership with permanent premium protection
- Hostname routing so premium and cracked clients can be distinguished safely
- Argon2id password hashing
- Persistent IP sessions (8 hours by default)
- Paper gameplay restrictions until authentication
- SQLite, MySQL and MariaDB
- Administrative account, session, conflict and audit commands

## Quick start

1. Install Java 25.
2. Put `RiveAuth-Velocity.jar` in the Velocity `plugins` folder.
3. Put `RiveAuth-Paper.jar` in every Paper backend `plugins` folder.
4. Start Velocity once so `plugins/riveauth/config.yml` is generated.
5. Copy `network.shared-secret` from the Velocity config to every Paper backend config. On lobby and gameplay backends set `network.this-auth-server: false`.
6. Enable Velocity modern forwarding and firewall backend ports.
7. Give cracked players the cracked hostname, default `cracked.localhost`.

See the guides in [`docs/`](docs/).

## Build

```bash
./gradlew buildPluginJars test
```

Artifacts:

- `build/libs/RiveAuth-Velocity.jar`
- `build/libs/RiveAuth-Paper.jar`

## Documentation

- [Installation](docs/installation.md)
- [Velocity configuration](docs/velocity.md)
- [Paper configuration](docs/paper.md)
- [Database setup](docs/database.md)
- [Commands and permissions](docs/commands.md)
- [Configuration reference](docs/configuration.md)
- [Premium and cracked authentication](docs/authentication.md)
- [Ownership conflicts](docs/conflicts.md)
- [Troubleshooting](docs/troubleshooting.md)
- [Developer API](docs/api.md)

## Limitations

Premium and cracked clients that share a username cannot be distinguished on one hostname. Failed premium authentication is never converted into cracked login. IP sessions are weaker than password or premium authentication on shared networks. This release supports one Velocity proxy. Velocity has no RiveCore API. `{displayname}` lookups need at least one player connected to a Paper backend so the proxy can send a plugin message. If the network is empty, `{displayname}` is the escaped username.
