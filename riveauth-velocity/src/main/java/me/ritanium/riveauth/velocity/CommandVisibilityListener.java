package me.ritanium.riveauth.velocity;

import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.RootCommandNode;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.command.PlayerAvailableCommandsEvent;
import com.velocitypowered.api.proxy.Player;
import me.ritanium.riveauth.command.AuthPhaseCommands;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class CommandVisibilityListener {
    private final RiveAuthVelocityPlugin plugin;

    public CommandVisibilityListener(RiveAuthVelocityPlugin plugin) {
        this.plugin = plugin;
    }

    @Subscribe
    public void onAvailableCommands(PlayerAvailableCommandsEvent event) {
        Player player = event.getPlayer();
        PendingAuth pending = plugin.pending(player.getUniqueId());
        boolean authenticated = pending != null && pending.authenticated();
        boolean registered = pending != null && pending.outcome() != null && pending.outcome().account() != null
                && pending.outcome().account().registered();
        boolean admin = Permissions.canUseAdmin(player);
        boolean authServer = player.getCurrentServer()
                .map(connection -> connection.getServerInfo().getName()
                        .equalsIgnoreCase(plugin.runtime().configs().config().authServer()))
                .orElse(false);
        RootCommandNode<?> root = event.getRootNode();
        List<String> remove = new ArrayList<>();
        for (CommandNode<?> child : root.getChildren()) {
            if (!AuthPhaseCommands.visibleToPlayer(child.getName(), authenticated, registered, admin, authServer)) {
                remove.add(child.getName());
            }
        }
        for (String name : remove) {
            removeChild(root, name);
        }
    }

    private static void removeChild(RootCommandNode<?> root, String name) {
        try {
            Method method = root.getClass().getMethod("removeChildByName", String.class);
            method.invoke(root, name);
            return;
        } catch (ReflectiveOperationException ignored) {
            // Vanilla Brigadier has no public remove method; Velocity's runtime tree does.
        }
        removeFromMap(root, "children", name);
        removeFromMap(root, "literals", name);
        removeFromMap(root, "arguments", name);
    }

    private static void removeFromMap(Object node, String fieldName, String name) {
        try {
            Field field = CommandNode.class.getDeclaredField(fieldName);
            field.setAccessible(true);
            Object value = field.get(node);
            if (value instanceof Map<?, ?> map) {
                map.remove(name);
            }
        } catch (ReflectiveOperationException ignored) {
            // If the tree cannot be edited, execution is still blocked separately.
        }
    }
}
