# Developer API

Velocity exposes authentication state through `me.ritanium.riveauth.api.RiveAuthAPI`.

```java
boolean isAuthenticated(UUID player);
Optional<AccountType> getAccountType(UUID player);
boolean hasValidSession(UUID player);
boolean isPremiumProtected(String username);
Optional<Instant> getSessionExpiration(UUID player);
```

`AccountType` is `PREMIUM` or `CRACKED`.

## Events

The runtime publishes:

- `RiveAuthLoginEvent`
- `RiveAuthRegisterEvent`
- `RiveAuthLogoutEvent`
- `RiveAuthSessionRestoreEvent`
- `RiveAuthPremiumLoginEvent`
- `RiveAuthOwnershipConflictEvent`

Subscribe through the Velocity plugin runtime event bus. These events are informational. They cannot mark a player authenticated.

## What the API does not expose

- password hashes
- shared secrets
- methods that skip login, registration or premium verification
- database credentials

Paper backends only know whether Velocity has confirmed authentication for the live connection. Other plugins on Paper should treat a missing confirmation as unauthenticated.

## Integration notes

- Check `isAuthenticated` before granting gameplay rewards.
- Do not trust a client-supplied UUID on an offline connection.
- Username checks must be case-insensitive.
- If you need conflict or premium reservation state, use `isPremiumProtected` rather than a Mojang API lookup.
