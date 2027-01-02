package me.ritanium.riveauth.velocity.listener;

import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.command.CommandExecuteEvent;
import com.velocitypowered.api.proxy.Player;
import me.ritanium.riveauth.command.AdminAccess;
import me.ritanium.riveauth.command.AuthPhaseCommands;
import me.ritanium.riveauth.velocity.RiveAuthVelocityPlugin;
import me.ritanium.riveauth.velocity.auth.PendingAuth;
import me.ritanium.riveauth.velocity.command.Permissions;
import me.ritanium.riveauth.velocity.service.MessageSupport;

public final class RestrictionListener {
    private final RiveAuthVelocityPlugin plugin;

    public RestrictionListener(RiveAuthVelocityPlugin plugin) {
        this.plugin = plugin;
    }

    @Subscribe
    public void onCommand(CommandExecuteEvent event) {
        if (!(event.getCommandSource() instanceof Player player)) {
            return;
        }
        if (AuthPhaseCommands.namespacedRiveAuth(event.getCommand())) {
            event.setResult(CommandExecuteEvent.CommandResult.denied());
            return;
        }
        String label = AuthPhaseCommands.label(event.getCommand());
        PendingAuth pending = plugin.pending(player.getUniqueId());
        if (pending != null && !pending.authenticated()) {
            if (AuthPhaseCommands.allowedDuringAuth(label)) {
                return;
            }
            deny(event, player);
            return;
        }
        if (AdminAccess.isAdminCommand(label)) {
            if (!Permissions.canUseAdmin(player)) {
                event.setResult(CommandExecuteEvent.CommandResult.forwardToServer());
            }
            return;
        }
        if (pending == null) {
            return;
        }
        if (pending.authenticated() && !pending.mustChangePassword()) {
            return;
        }
        if (pending.authenticated() && pending.mustChangePassword()) {
            if (label.equals("changepassword") || label.equals("changepass")
                    || label.equals("logout") || label.equals("session")
                    || plugin.runtime().configs().config().allowedCommand(label)) {
                return;
            }
        }
        deny(event, player);
    }

    private void deny(CommandExecuteEvent event, Player player) {
        event.setResult(CommandExecuteEvent.CommandResult.denied());
        player.sendMessage(plugin.runtime().configs().messages().component(
                "error.command-blocked",
                MessageSupport.placeholders(plugin, player.getUsername(), null, null)
        ));
    }
}
