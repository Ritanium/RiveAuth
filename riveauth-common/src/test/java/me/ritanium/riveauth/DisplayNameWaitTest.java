package me.ritanium.riveauth;

import me.ritanium.riveauth.config.Messages;
import me.ritanium.riveauth.config.YamlFiles;
import me.ritanium.riveauth.util.DisplayNameWait;
import me.ritanium.riveauth.util.DisplayNames;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DisplayNameWaitTest {
    @Test
    void cachedPrefixIsReadyWithoutAnotherLookup() {
        assertTrue(DisplayNameWait.readyWithoutLookup("<gold>[VIP]Steve", "Steve", false));
        assertTrue(DisplayNameWait.readyWithoutLookup("Steve", "Steve", true));
        assertFalse(DisplayNameWait.readyWithoutLookup(null, "Steve", false));
        assertFalse(DisplayNameWait.readyWithoutLookup("Steve", "Steve", false));
        assertEquals("<gold>[VIP]Steve", DisplayNameWait.cachedOrFallback("<gold>[VIP]Steve", "Steve"));
        assertEquals("Steve", DisplayNameWait.cachedOrFallback(null, "Steve"));
    }

    @Test
    void slowLookupFallsBackWithoutWaitingForTheFullTimeout() throws Exception {
        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
        try {
            CompletableFuture<String> lookup = new CompletableFuture<>();
            CompletableFuture<String> reply = DisplayNameWait.bound(
                    lookup,
                    DisplayNames.fallback("Steve"),
                    Duration.ofMillis(40),
                    scheduler
            );
            String value = reply.get(400, TimeUnit.MILLISECONDS);
            assertEquals("Steve", value);
            assertFalse(lookup.isDone());
            lookup.complete("<gold>[VIP]Steve");
            assertEquals("Steve", reply.get(50, TimeUnit.MILLISECONDS));
        } finally {
            scheduler.shutdownNow();
        }
    }

    @Test
    void firstOfflineLookupKeepsThePrefixWhenTheLookupFinishes() throws Exception {
        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
        try {
            CompletableFuture<String> lookup = new CompletableFuture<>();
            scheduler.schedule(() -> lookup.complete("<gold>[VIP]Steve"), 30, TimeUnit.MILLISECONDS);
            String value = DisplayNameWait.bound(
                    lookup,
                    DisplayNames.fallback("Steve"),
                    Duration.ofSeconds(2),
                    scheduler
            ).get(500, TimeUnit.MILLISECONDS);
            assertEquals("<gold>[VIP]Steve", value);
        } finally {
            scheduler.shutdownNow();
        }
    }

    @Test
    void quickLookupKeepsThePrefix() throws Exception {
        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
        try {
            CompletableFuture<String> lookup = CompletableFuture.completedFuture("<gold>[VIP]Steve");
            String value = DisplayNameWait.bound(
                    lookup,
                    "Steve",
                    Duration.ofMillis(150),
                    scheduler
            ).get(200, TimeUnit.MILLISECONDS);
            assertEquals("<gold>[VIP]Steve", value);
        } finally {
            scheduler.shutdownNow();
        }
    }

    @Test
    void shippedInfoAndAuditMessagesDoNotNeedADisplayNameWait() throws Exception {
        Messages messages = new Messages(YamlFiles.loadResource("/messages.yml"));
        assertTrue(messages.usesPlaceholder("admin.info", "displayname"));
        assertTrue(messages.usesPlaceholder("admin.audit-header", "displayname"));
        assertFalse(messages.usesPlaceholder("admin.audit-line", "displayname"));
        assertFalse(messages.usesPlaceholder("admin.audit-footer", "displayname"));
        List<String> header = messages.resolvedLines("admin.audit-header", Map.of("displayname", "Philo123"));
        List<String> line = messages.resolvedLines("admin.audit-line", Map.of("reason", "LOCK"));
        List<String> footer = messages.resolvedLines("admin.audit-footer", Map.of());
        assertTrue(header.stream().anyMatch(entry -> entry.contains("Philo123")));
        assertTrue(header.stream().anyMatch(entry -> entry.contains("Audit History")));
        assertEquals(" <dark_gray>◆ <green>LOCK", line.getFirst());
        assertEquals("", footer.getFirst());
        assertFalse(messages.usesPlaceholder("admin.info", "username"));
    }
}
