# Developer API

Velocity exposes `me.ritanium.riveauth.api.RiveAuthAPI` through the plugin runtime.

```java
boolean isAuthenticated(UUID player);
Optional<AccountType> getAccountType(UUID player);
boolean hasValidSession(UUID player);
boolean isPremiumProtected(String username);
Optional<Instant> getSessionExpiration(UUID player);
```

Events published on the internal bus and mirrored by platform listeners:

- `RiveAuthLoginEvent`
- `RiveAuthRegisterEvent`
- `RiveAuthLogoutEvent`
- `RiveAuthSessionRestoreEvent`
- `RiveAuthPremiumLoginEvent`
- `RiveAuthOwnershipConflictEvent`

The API does not expose password hashes, shared secrets or authentication bypasses.

Paper backends only know whether Velocity has confirmed authentication for the live connection.
