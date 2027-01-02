# Changelog

## 1.2.2 - 2027-01-02

- `/ra cancel` says there is no pending action to cancel when nothing is waiting. It no longer reports that a pending action was cancelled. `/ra confirm` still says there is no pending action to confirm.
- `/ra clearattempts <player>` succeeds only for a registered account or a premium reserved name. Any other name gets the same no-matching message the other admin commands use, and attempts are left unchanged.
- After `/ra forcechangepassword`, once that player has logged in, Velocity and Paper tab completion hide `/login` and `/l` and show `/changepassword` and `/changepass`, plus the other commands already allowed until the password is changed. Other players are unchanged. Normal commands return after the password change.
- `/ra setpassword <player> <password>` fails with a custom message when the new password is already that player's current password. The stored hash is left unchanged. Other setpassword failures keep their current messages.
- Update shipped `messages.yml` from the live Velocity file, keeping the user's wording, then add the new 1.2.2 keys in the same theme. Previous 1.2.1 defaults are saved as `messages-v10.yml`.
- `config.yml` and `common-passwords.txt` are unchanged.

## 1.2.1 - 2027-01-02

- Spawn players at the auth location every time they join the auth server, before the client sees the world. This covers register, login, and the return after `/logout`. Before this release they appeared at their last location and were teleported away afterwards.
- Spawn premium players and players with an active session at the auth location too, for the few seconds they are held on the auth server. Before this release they waited at their last location.
- Send a player who died on the auth server to the auth location when they respawn there unauthenticated.
- Stop a restricted player from being put back on a saved seat, such as an armor stand, which pulled them to their last location. Boats, minecarts and horses were already covered.
- Keep the teleport after join only as a safety net. It runs when the player is not already at the auth location, so there is no second teleport.
- Resolve spawn locations once when the config or a world loads, not on every teleport.
- Remember the backend name that Velocity reports in `backend-name.txt`, so an auth server without `network.this-auth-server` places the first player correctly after a restart. The very first player after this update can still be teleported just after joining, unless `network.this-auth-server: true` is set on the auth server.
- Other Paper servers still never move players. `config.yml`, `messages.yml`, commands and permissions are unchanged.

## 1.2.0 - 2027-01-02

- Reorganize internal Paper, Velocity, authentication, and database classes into responsibility-based packages. Public API paths and plugin entry points stay the same.
- Load the common-password list once and reuse it for every password check.
- Parse configuration values once when the config is loaded or reloaded, including the allowed-command set used by restriction listeners.
- Flatten message keys at load time and reuse compiled MiniMessage colour patterns.
- Combine pre-login, offline-login, and password-login database reads into one transaction each.
- Look up session-list usernames in one query instead of one query per session.
- Reuse HMAC instances per thread, and clean expired network nonces on an interval instead of on every plugin message.
- Drop idle hash-rate-limit keys after their window expires.
- Serialize password logins for the same username with the existing account lock.
- Keep `config.yml`, `messages.yml`, versioned messages files, and `common-passwords.txt` unchanged.

## 1.1.9 - 2027-01-02

- Hold cracked players with an active session on the auth server for 3 seconds, then transfer them to the default server. This network uses lobby as that server.
- Send no chat message for that cracked session transfer.
- Send `/ra search` as one multiline message with `search-header`, `search-line`, and `search-footer`.
- Send `/ra premium list` as one multiline message with the premium list header, lines, and `premium-list-footer`.
- Send `/ra session list` as one multiline message with the session header, lines, and `session-footer`.
- Update `messages.yml` from the live Velocity file, keeping the user's wording and the new listing headers and footers.

## 1.1.8 - 2027-01-02

- Play the success sound once, on the auth server, after authentication. The destination server no longer plays it again.
- Keep auth titles and auth chat messages on the auth server only.
- Paper servers that are not the auth server keep plugin messages and rank prefixes. They do not play auth sounds, show auth titles or prompts, or apply movement locks and other auth enforcement.
- After `/logout`, send one login reminder as soon as the player is transferred to the auth server, then remind every 10 seconds.
- Keep one red register prompt on auth-server join, then a reminder every 10 seconds.
- Format every plugin time in 12-hour format with capital AM/PM, including session and audit times.

## 1.1.7 - 2027-01-02

- Send the register prompt when a player who must register joins the auth server, and keep register reminders running while they still need to register.
- Start auth-server join prompts and reminders from the server the player is connecting to. Velocity leaves `Player.getCurrentServer()` empty during `ServerConnectedEvent`, so the 1.1.6 reminder gate never treated that join as the auth server.
- Send the register prompt once, in red. Stop the duplicate green `register.required` sends from Velocity and Paper.
- After that join prompt, send a new reminder every 10 seconds.
- Keep login reminders off after `/logout` until that player joins the auth server again.

## 1.1.6 - 2027-01-02

- After `/logout`, stop login reminders until that player joins the auth server again and still needs to log in.
- Make admin state messages precise. A second `/ra lock` or `/ra block` says the player is already locked or blocked. `/ra unlock` and `/ra unblock` say the player is not locked or not blocked, with distinct wording. `/ra ipblock` and `/ra ipunblock` report already blocked and not blocked. A second `/ra unregister` says the player is not registered.
- After `/ra unregister`, `/ra register` can register that name again. Unregister keeps the account row and clears the password, so admin register now treats a cracked account with no password as unregistered.
- Restore tab completion for non-RiveAuth commands on lobby and other non-auth Paper servers. Auth-phase tab completion still shows only the needed login or register commands on the auth server, and `/riveauth:` names stay hidden from players.
- Send `/ra accounts` as one message: the header, every account line, and the footer.
- Update shipped `messages.yml` from the live Velocity file, then add the new 1.1.6 keys in the same theme.

## 1.1.5 - 2027-01-02

- During authentication, tab completion shows only the commands that player needs. A player who must log in sees `/login` and `/l`. A player who must register sees `/register` and `/reg`.
- After `/logout`, send the login reminders again. When titles are enabled, those reminders also show the login title.
- Send `premium.success` after a premium player connects to a backend, and play configured join sounds.
- Ship the updated common-password list, including `password123`, `admin123`, `monkey123`, `dragon123`, `login123`, `minecraft`, `minecraft1`, `server123`, and `00000000`.
- Hide every `/riveauth:` command from players. Players use the normal commands such as `/login` and `/changepassword`.

## 1.1.4 - 2027-01-02

- Withdraw 1.1.3 and restore the 1.1.2 authentication behavior.
- While a player is in the authentication phase, allow only `/register`, `/reg`, `/login`, and `/l`. Every other command, including `/logout`, stays blocked on Velocity and on the Paper auth server until the player authenticates.

## 1.1.2 - 2027-01-02

- Replace `{hash}` on `/ra info <player>` with the stored password hash. `{password_hash}` still works.
- Show `None` as the password hash for premium accounts and any account without a password.
- Store and show last login as the time the player logs off the server. While that player is connected, last login stays `Online`. Existing account rows are left in place until the next logoff.
- Format admin times with capital `AM`/`PM`.
- Keep a player's rank prefix after logoff so the first `/ra info`, `/ra session info`, `/ra premium info`, and every other admin command that prints that player already includes the prefix.
- Keep color-only `messages.yml` edits on save and reload. Missing keys are still added. Other custom wording is left in place.
- Refuse `/ra deleteaccount` for a premium account immediately, before the confirmation prompt. Confirmation is shown only when the selected account is cracked.
- Update shipped `messages.yml` from the user's live file. Existing files still receive missing keys without overwriting custom edits.

## 1.1.1 - 2027-01-02

- Fix MySQL startup migrations. MySQL does not support `CREATE INDEX IF NOT EXISTS`, so RiveAuth now checks `information_schema` and creates a missing index with plain `CREATE INDEX` or `CREATE UNIQUE INDEX`.
- Keep MariaDB and SQLite migrations working, including `CREATE TABLE IF NOT EXISTS`, `AUTO_INCREMENT` versus `AUTOINCREMENT`, and `TINYINT(1)` versus `INTEGER` flags.
- Make schema migrations idempotent. A restart can finish tables, indexes, and version rows after a partial run without dropping or rewriting account rows or password hashes.
- Leave genuine SQL errors uncaught. If migration fails, Velocity still refuses to authenticate players.

## 1.1.0 - 2027-01-02

- Update shipped `messages.yml` from the user's live file, then add the new 1.1.0 keys in the same theme. Existing `messages.yml` files still receive missing keys without overwriting custom edits.
- Show password hash, registration time, last login, and session state on `/ra info <player>`. Last login is `Online` while that player is connected. Session uses `<green>Active` and `<red>Inactive` in the placeholder value.
- Remove `/ra resetpassword`. `/ra unregister <player>` now keeps the stored UUID and account identity, clears the password, and requires `/register` again.
- Make `/ra deleteaccount <player>` console only. On a cracked account it resets the account and assigns a new stored UUID. Premium accounts are refused. Players, including admins, get a dedicated refusal message.
- Replace the generic `Done.` reply with a success, fail, or error message for every condition those commands previously collapsed into `Done.`
- Write usage with `<>` for required arguments, `[]` for optional arguments, `/` between choices, and the alias the sender typed.
- Keep auth-server movement, block breaking, and the other authentication restrictions after login until the player is sent away from a dedicated auth server.
- After `/ra forcechangepassword <player>`, require `/login` first, then `/changepassword`, before the default-server transfer. A remaining session does not skip that login. Restrictions stay until the password is changed.

## 1.0.8 - 2027-01-01

- Keep a cracked account's stored UUID when `/ra rename` or conflict rename moves that account to a new username. Paper backends identify players by UUID, so inventory, ender chest and other UUID-keyed data stay with the renamed player on every server.
- Assign the stored cracked UUID on Velocity login, including after a rename. Modern forwarding then gives every Paper backend that same UUID.
- Stop resolving the old username to the renamed account. A later cracked join on the old name gets a new offline UUID and a new account. The vanilla offline UUID of the old name stays with the renamed player and is not given to the new player.
- When the verified premium owner of a released or conflict-renamed username joins, use that player's real premium UUID. Do not give them the cracked account's UUID or data.

## 1.0.7 - 2027-01-01

- Send `/ra info` and other admin replies as soon as the database returns. Do not hold those replies for the 2-second display-name timeout.
- Use a cached rank prefix immediately and skip extra plugin-message lookups when that prefix is already known. If a custom message uses `{displayname}` and the prefix is not ready, wait only briefly, then show the username.
- Keep command handling off Velocity threads. Display-name waits stay asynchronous.
- Print `/ra audit` as one message: header first, then the audit lines, then the footer, in the same layout as `/ra info`.

## 1.0.6 - 2027-01-01

- Apply Paper movement locks, teleport-back, and other unauthenticated restrictions only on the authentication server.
- Add Paper setting `network.this-auth-server`. Set it `true` on the auth backend and `false` on lobby and gameplay backends.
- When `network.this-auth-server` is omitted, treat the backend as the auth server only when its name matches `network.auth-server`. Velocity reports that backend name on the signed auth-state message. `network.server-name` can set the local name explicitly.
- Keep display-name lookups and signed backend communication on every Paper server.

## 1.0.5 - 2027-01-01

- Resolve `{displayname}` from RiveCore `RankService.presentation` and `cachedPresentation`, using `RiveAPI.serverContext()`. Hidden staff ranks and `ChatService.appearance()` are not used.
- Look up premium accounts by the verified premium UUID and cracked accounts by the stored offline UUID. A candidate UUID that happens to return a prefix is ignored.
- Replace a cached prefixed name when RiveCore reports a demotion or an empty prefix.
- Give display-name plugin messages request ids and lookup status. Late, unmatched, or unauthorized replies are ignored. Concurrent lookups no longer overwrite each other.
- Stop blocking Velocity with `future.get`. If no player is connected to a backend, plugin messaging cannot query RiveCore and `{displayname}` falls back to the escaped username.

## 1.0.4 - 2027-01-01

- Fix `{displayname}` for another player so Velocity loads that player's RiveCore rank prefix, including when the target is online on another backend or offline and RiveCore can still resolve the UUID or username.
- Keep the raw username when the target is offline and no prefix can be resolved. Do not fall back to the command sender's prefix.

## 1.0.3 - 2027-01-01

- Fix `{displayname}` on admin commands such as `/ra info <player>` so it uses the requested player's username and that player's RiveCore rank prefix, not the command sender.
- Join the rank prefix and username with no space. `{username}` stays the raw requested name.

## 1.0.2 - 2027-01-01

- Copy the live `messages.yml` theme into the shipped defaults, fix the broken `admin.server-set` MiniMessage tag, and migrate unchanged earlier defaults without wiping custom edits.
- Add `{displayname}`: rank prefix from RiveCore plus the visible name. `{username}` stays the raw name. If RiveCore is missing, `{displayname}` falls back to the raw name.
- Resolve `{displayname}` on Paper through `ChatService` and `RankService`, then send it to Velocity over the signed `riveauth:main` plugin channel. RiveCore has no Velocity API.
- Complete every admin subcommand and sub-argument on Velocity and Paper. Player-name arguments list online players. Admin commands stay hidden from players without permission.

## 1.0.1 - 2027-01-01

- Kick premium Minecraft clients that join the cracked hostname with `premium.cracked-hostname`. `{discord}` is filled from `general.discord`.
- Keep `premium.protected` for cracked clients that try to use a reserved premium username.
- Replace shipped `messages.yml` defaults and migrate unchanged values from earlier defaults without wiping custom edits.
- Add missing message keys, including `premium.cracked-hostname`, on startup and `/ra reload`.

## 1.0.0 - 2026-12-31

- Show a customizable `premium.cracked-rejected` kick when a cracked client joins the premium hostname, instead of the vanilla Invalid session text.
- Hide `/riveauth` and its aliases from players who are not operators and lack an admin permission.
- Remove `/authhelp`.
- Improve MiniMessage command output and migrate unchanged `messages.yml` defaults without wiping custom edits.
- Initial release of RiveAuth for Minecraft 26.4.1, Paper and Velocity.
- Premium session authentication with permanent username reservation.
- Cracked registration, login, password changes and IP sessions.
- Ownership conflict recording and administrative resolution.
- Paper authentication restrictions and spawn handling.
- SQLite, MySQL and MariaDB storage with versioned schema.
