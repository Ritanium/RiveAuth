# Premium and cracked authentication

## Why two hostnames exist

A Minecraft client sends a username before the proxy can know whether that client owns the matching Mojang account. If the proxy accepted both premium and cracked clients on one address, a cracked client could claim a premium name. RiveAuth therefore forces online-mode on the default hostname and offline-mode on the cracked hostname.

When a cracked or offline client joins the premium hostname, RiveAuth denies the login before the Mojang handshake. The player sees `premium.cracked-rejected` from `messages.yml` instead of the vanilla Invalid session screen. `{discord}` is replaced from `general.discord` in `config.yml`.

When a premium Minecraft client joins the cracked hostname, RiveAuth denies the login with `premium.cracked-hostname`. That kick is separate from `premium.protected`, which still applies when a cracked client tries to use a reserved premium username. `{discord}` is replaced from `general.discord`.

A username lookup or a client-supplied UUID is never treated as proof of premium ownership.

## Premium first

1. The player joins the default hostname.
2. Velocity forces Mojang session authentication.
3. On success RiveAuth creates a PREMIUM account, stores the verified UUID and reserves the username.
4. Later cracked attempts using that name are rejected, including case variants.

If the premium player later changes their Minecraft name, RiveAuth finds the account by verified UUID and updates the stored username when the new name is free.

## Cracked first

1. The player joins the cracked hostname.
2. If the name is not reserved, they may register even when Mojang has an account with that name.
3. `/register` stores a CRACKED account, an Argon2id hash and a consistent offline UUID. The first owner of a free name receives the vanilla offline UUID derived from the normalized username.
4. Later joins from the same IP can restore an 8-hour session. A cracked player with an active session stays on the auth server for 3 seconds, then moves to the default server with no chat message.
5. Velocity assigns that stored UUID on every cracked login and modern forwarding sends it to Paper. Paper loads player data by UUID, so the same inventory follows the player across backends.

## Cracked rename

`/ra rename <player> <newname>` and `/ra conflict resolve <player> rename <newname>` keep the existing cracked UUID and attach it to the new username.

- The renamed player joins with the same UUID on Velocity and every Paper backend. Inventory, ender chest and other UUID-keyed data stay with them.
- The old username no longer resolves to that UUID.
- A later cracked player who joins with the old username receives a new offline UUID and a new account. They do not receive the renamed player's data. If the vanilla offline UUID of the old name is still owned by the renamed account, RiveAuth allocates a different UUID.
- If the real premium owner of the old username joins, RiveAuth uses the verified premium UUID. That premium player does not receive the cracked account's data.
- The renamed player must reconnect with the new username.

## Premium owner after a cracked registration

If the legitimate premium owner later authenticates with that username, RiveAuth does not overwrite the cracked account, UUID or data. The premium connection is rejected and a conflict is recorded. Staff resolve it with `/ra conflict resolve`.

## Protected names

Once a verified premium player has reserved a username:

- offline authentication is refused with `premium.protected`
- registration is refused
- password login is refused
- cracked sessions cannot bypass the reservation

A premium client that joins the cracked hostname is refused with `premium.cracked-hostname`, including when the username is not reserved.

## Sessions

Sessions apply only to cracked accounts. Premium players always need a verified online-mode connection. Session limits are documented in [Security](../SECURITY.md).

## Administrative verification

`/ra premium verify <player>` reports the result of a live online-mode connection. If the player is offline, the command records the request and tells staff to have the player reconnect on the premium hostname. That reconnect is the supported verification flow.
