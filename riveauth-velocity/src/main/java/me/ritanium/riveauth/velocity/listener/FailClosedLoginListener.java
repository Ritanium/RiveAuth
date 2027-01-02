package me.ritanium.riveauth.velocity.listener;

import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.PreLoginEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

/**
 * Denies every login when RiveAuth failed to start, including a failed schema migration.
 */
public final class FailClosedLoginListener {
    @Subscribe
    public void onPreLogin(PreLoginEvent event) {
        event.setResult(PreLoginEvent.PreLoginComponentResult.denied(
                Component.text("Authentication is temporarily unavailable.", NamedTextColor.RED)));
    }
}
