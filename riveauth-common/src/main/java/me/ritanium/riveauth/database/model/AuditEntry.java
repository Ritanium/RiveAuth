package me.ritanium.riveauth.database.model;

import java.time.Instant;

public record AuditEntry(Instant createdAt, String actor, String action, String details) {
}
