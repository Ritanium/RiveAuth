# Ownership conflict resolution

Conflicts happen when a cracked account already owns a username and the verified premium owner later joins.

RiveAuth will:

- reject the premium connection
- leave the cracked account, inventory and UUID unchanged
- record the conflict
- notify administrators with `riveauth.admin.conflict`

## Commands

```text
/ra conflicts
/ra conflict info <player>
/ra conflict resolve <player> <keep|rename|release|reserve|deny>
/ra confirm
```

Actions:

- `keep` — leave the cracked account in place
- `rename` — rename the cracked account so the original name can be reused
- `release` — delete the cracked registration without transferring data
- `reserve` — reserve the username for the verified premium UUID
- `deny` — keep denying the conflicting premium connection

Premium status is never granted without verified session authentication. Deleting an account does not automatically remove a premium reservation.

Account conversion does not move inventories, permissions, balances or other plugin data. Confirm every destructive step.
