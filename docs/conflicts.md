# Ownership conflict resolution

A conflict is recorded when a cracked account already owns a username and the verified premium owner later joins with that name.

RiveAuth will:

- reject the premium connection
- leave the cracked account, inventory and UUID unchanged
- record the conflict
- notify administrators with `riveauth.admin.conflict`

The premium owner is not authenticated and does not receive the cracked player's data.

## Commands

```text
/ra conflicts
/ra conflict info <player>
/ra conflict resolve <player> keep
/ra conflict resolve <player> rename <newname>
/ra conflict resolve <player> release
/ra conflict resolve <player> reserve
/ra conflict resolve <player> deny
/ra confirm
```

Every resolve action requires confirmation.

## Actions

- `keep` records that staff chose to keep the cracked account. The premium owner remains blocked.
- `deny` records that the conflicting premium connection stays denied. The cracked account is unchanged.
- `rename <newname>` renames the cracked account to an explicit new name, keeps that cracked account's UUID, and reserves the original name for the verified premium UUID. The renamed player keeps inventory and other UUID-keyed data. A later cracked join cannot use the reserved name. When the verified premium owner joins, RiveAuth uses the real premium UUID.
- `release` deletes the cracked registration. It does not transfer inventories, permissions, balances or other plugin data.
- `reserve` reserves the username for the verified premium UUID. If the cracked account still holds the name, rename or release it first.

Premium status is never granted by these commands. The premium owner must still join through the premium hostname and complete Mojang session authentication.

Deleting or releasing an account does not automatically remove an existing premium reservation. Use `/ra premium unreserve` with confirmation if a reservation must be removed.

Account conversion does not move plugin data. Confirm every destructive step and tell the affected players what will happen to their data.
