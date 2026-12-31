# Commands and permissions

## Player commands

| Command | Aliases |
|---|---|
| `/register <password> <confirm>` | `/reg` |
| `/login <password>` | `/l` |
| `/changepassword <old> <new> <confirm>` | `/changepass` |
| `/logout` | |
| `/session` | |
| `/authhelp` | |

These commands are handled on Velocity. Passwords are never included in tab completion.

## Administration

Main command: `/riveauth`, aliases `/ra` and `/rauth`.

Account, session, premium, conflict, audit and database commands run on Velocity. Spawn commands can be run on Paper or forwarded from Velocity.

Destructive commands require `/ra confirm`.

## Permissions

- `riveauth.admin`
- `riveauth.admin.*`
- `riveauth.admin.info`
- `riveauth.admin.register`
- `riveauth.admin.unregister`
- `riveauth.admin.password.reset`
- `riveauth.admin.password.set`
- `riveauth.admin.session`
- `riveauth.admin.premium`
- `riveauth.admin.conflict`
- `riveauth.admin.spawn`
- `riveauth.admin.database`
- `riveauth.admin.reload`
- `riveauth.admin.audit`
- `riveauth.admin.debug`
- `riveauth.bypass.registrationlimit`

No permission bypasses premium ownership verification.

LuckPerms can assign these nodes on Velocity or Paper. Grant admin nodes on the proxy, because account commands execute there.
