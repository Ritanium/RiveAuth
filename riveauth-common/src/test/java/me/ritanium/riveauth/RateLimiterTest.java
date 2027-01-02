package me.ritanium.riveauth;

import me.ritanium.riveauth.security.RateLimiter;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RateLimiterTest {
    @Test
    void rejectsWhenTheWindowIsFullAndAllowsAgainAfterCleanupWindow() throws Exception {
        RateLimiter limiter = new RateLimiter(2, 1000);
        assertTrue(limiter.tryAcquire("10.0.0.1"));
        assertTrue(limiter.tryAcquire("10.0.0.1"));
        assertFalse(limiter.tryAcquire("10.0.0.1"));
        assertTrue(limiter.tryAcquire("10.0.0.2"));
        Thread.sleep(1100);
        assertTrue(limiter.tryAcquire("10.0.0.1"));
    }
}
