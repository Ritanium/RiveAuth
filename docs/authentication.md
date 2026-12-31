# Premium and cracked authentication

## Premium first

A player who joins the default hostname is forced through Mojang session authentication. On success RiveAuth creates a PREMIUM account, stores the verified UUID and reserves the username. Later cracked attempts using that name are rejected.

## Cracked first

A cracked player joins the cracked hostname, registers with `/register`, and is stored as CRACKED with a consistent offline UUID derived from the normalized username. A username is not reserved just because it exists at Mojang.

## Premium owner after a cracked registration

If the legitimate premium owner later authenticates with that username, RiveAuth does not overwrite the cracked account. The premium connection is rejected and a conflict is recorded for staff.

## Protected names

Once a verified premium player has reserved a username:

- offline authentication is refused
- registration is refused
- password login is refused
- cracked sessions cannot bypass the reservation

## Username changes

Premium username changes are applied from the verified UUID. If the new name belongs to another account, the connection is treated as a conflict.
