package me.ritanium.riveauth.database;

import java.time.Instant;

public record AuditEntry(Instant createdAt, String actor, String action, String details) {
}
