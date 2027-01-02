# Commands and permissions

## Player commands

These commands are registered on Velocity.

| Command | Aliases | Purpose |
|---|---|---|
| `/register <password> <confirm>` | `/reg` | Create or finish a cracked account |
| `/login <password>` | `/l` | Authenticate a cracked account |
| `/changepassword <old> <new> <confirm>` | `/changepass` | Change a cracked password and invalidate the session |
| `/logout` | | End the current session |
| `/session` | | Show remaining session time |

Until a player authenticates, Velocity and the Paper auth server allow only `/register`, `/reg`, `/login`, and `/l`. Every other command, including `/logout`, is blocked. Tab completion during that phase shows only the commands that player needs: `/login` and `/l` when the account is registered, or `/register` and `/reg` when it is not. A player who must register receives one red register prompt on the auth-server join. After that, a new reminder is sent every 10 seconds until they register. After `/logout`, one login reminder is sent as soon as the player is transferred to the auth server, then every 10 seconds. Login reminders stay off until that transfer.

Lobby and other non-auth Paper servers keep tab completion for non-RiveAuth commands. Players use the un-namespaced commands such as `/login` and `/changepassword`. `/riveauth:` command names are hidden from player tab completion.

Passwords are never offered in tab completion. Other plugins can still intercept these commands if they listen first. Do not log command arguments on a public network.

Premium accounts cannot use password commands.

## Administration

Main command: `/riveauth`, aliases `/ra` and `/rauth`.

Account, session, premium, conflict, audit and database commands run on Velocity. Spawn commands can be run on Paper or forwarded from Velocity to the current backend.

Operators, console, and players with any `riveauth.admin` permission can see and use the command. Other players do not see `/riveauth`, `/ra` or `/rauth` in tab completion. Tab completion lists every permitted subcommand and nested argument. When an argument needs a player name, online player names are suggested. If they type the command or a subcommand they cannot use, the server replies as it would for an unknown command. RiveAuth does not send a permission-denied message in that case.

Destructive commands require `/ra confirm` within 30 seconds. `/ra cancel` aborts the pending action. If nothing is pending, `/ra confirm` and `/ra cancel` say there is no pending action.

### Accounts

- `/ra info <player>` shows UUID, type, password hash, registration time, last login, session state, and lock state. `{hash}` and `{password_hash}` are the stored hash. Premium accounts and accounts without a password show `None`. Last login is `Online` while that player is connected, otherwise the logoff time.
- `/ra accounts [page]` prints the header, every account line, and the footer as one message.
- `/ra search <username>` prints the header, every match, and the footer as one message.
- `/ra register <player>` creates a pending cracked account. The player must finish `/register`. After `/ra unregister`, the same name can be registered again.
- `/ra unregister <player>` keeps the cracked account and stored UUID, clears the password, and requires `/register` again. It does not allocate a new UUID. A second unregister says the player is not registered.
- `/ra setpassword <player> <password>` only if `security.allow-admin-setpassword` is true. Setting the player's current password is refused and the stored hash is left unchanged.
- `/ra forcechangepassword <player>` requires `/login` first, then `/changepassword`, before the player is sent to the default server. After that login, tab completion hides `/login` and `/l` and shows `/changepassword` and `/changepass`.
- `/ra forcelogout <player>`
- `/ra lock <player>` / `/ra unlock <player>`
- `/ra block <player>` / `/ra unblock <player>` use the same lock state with blocked wording. A second lock or block, or unlocking a player who is not locked or blocked, reports the current state.
- `/ra rename <player> <newname>`
- `/ra deleteaccount <player>` is console only. It resets a cracked account and assigns a new stored UUID. A premium account is refused immediately, before the confirmation prompt.

`/ra rename` keeps the cracked account's stored UUID and moves that UUID to the new username. The player must reconnect with the new name. Inventory, ender chest and other UUID-keyed Paper data stay with that UUID on every backend. The old username no longer resolves to that account.

Deleting an account does not remove a premium reservation.

### Sessions, premium and conflicts

- `/ra session info/remove/clearall/list/cleanup`. `/ra session list` prints the header, every session line, and the footer as one message.
- `/ra premium info/verify/reserve/unreserve/list`. `/ra premium list` prints the header, every reserved name, and the footer as one message.
- `/ra conflicts`
- `/ra conflict info <player>`
- `/ra conflict resolve <player> keep/rename [newname]/release/reserve/deny`

`/ra premium verify` checks a live online-mode connection. It does not treat a Mojang username lookup as proof. If the player is offline, they must reconnect through the premium hostname.

### Maintenance

- `/ra attempts <player>` / `/ra clearattempts <player>`. Clear attempts succeeds only for a registered account or a premium reserved name.
- `/ra ipinfo <ip>` / `/ra ipblock <ip>` / `/ra ipunblock <ip>`. Blocking an IP that is already blocked, or unblocking an IP that is not blocked, reports that state.
- `/ra audit <player>`
- `/ra stats`
- `/ra database status/backup/cleanup`
- `/ra reload`
- `/ra version`
- `/ra debug`

`/ra stats`, `/ra audit`, `/ra info` and the other inspection commands print labelled multi-line output. `/ra audit <player>` sends one message: the header, then the audit lines, then the footer.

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

No permission bypasses premium ownership verification. LuckPerms can assign these nodes on Velocity or Paper. Grant account-management nodes on the proxy.

On Paper, operator status also grants access. On Velocity, console and players with `*` or an admin node can use the command.
