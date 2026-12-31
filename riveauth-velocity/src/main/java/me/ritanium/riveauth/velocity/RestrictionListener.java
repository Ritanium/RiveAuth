package me.ritanium.riveauth.velocity;

import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.command.CommandExecuteEvent;
import com.velocitypowered.api.proxy.Player;

import java.util.Locale;
import java.util.Set;

public final class RestrictionListener {
    private static final Set<String> AUTH_COMMANDS = Set.of(
            "login", "l", "register", "reg", "authhelp", "changepassword", "changepass", "logout", "session"
    );

    private final RiveAuthVelocityPlugin plugin;

    public RestrictionListener(RiveAuthVelocityPlugin plugin) {
        this.plugin = plugin;
    }

    @Subscribe
    public void onCommand(CommandExecuteEvent event) {
        if (!(event.getCommandSource() instanceof Player player)) {
            return;
        }
        PendingAuth pending = plugin.pending(player.getUniqueId());
        if (pending == null || pending.authenticated()) {
            return;
        }
        String command = event.getCommand().trim();
        if (command.startsWith("/")) {
            command = command.substring(1);
        }
        String label = command.split(" ")[0].toLowerCase(Locale.ROOT);
        int colon = label.indexOf(':');
        if (colon >= 0) {
            label = label.substring(colon + 1);
        }
        if (AUTH_COMMANDS.contains(label) || plugin.runtime().configs().config().allowedCommands().contains(label)) {
            return;
        }
        event.setResult(CommandExecuteEvent.CommandResult.denied());
        player.sendMessage(plugin.runtime().configs().messages().component(
                "error.command-blocked",
                MessageSupport.placeholders(plugin, player.getUsername(), null, null)
        ));
    }
}
