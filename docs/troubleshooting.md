# Troubleshooting

## Players are kicked for a database error

Check `/ra database status`. If SQLite cannot be written or MySQL is unreachable, RiveAuth denies logins.

## Paper never unlocks players

- Confirm both sides use the same `network.shared-secret`.
- Confirm Velocity modern forwarding is enabled.
- Confirm the Paper server is reached through Velocity, not directly.

## Cracked players cannot join the main address

That is expected. The default hostname forces premium authentication. Give cracked players the cracked hostname.

## Premium players are kicked with an ownership conflict

A cracked account already registered that name. Resolve it with `/ra conflict resolve`.

## `/login` does nothing

The command is handled by Velocity. Make sure `RiveAuth-Velocity.jar` is loaded and the player is connected through the proxy.

## Reload did not change database settings

Database, hashing cost and the shared secret require a restart.
