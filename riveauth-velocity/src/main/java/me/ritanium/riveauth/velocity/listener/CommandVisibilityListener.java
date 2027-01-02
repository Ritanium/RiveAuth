package me.ritanium.riveauth.velocity.listener;

import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.RootCommandNode;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.command.PlayerAvailableCommandsEvent;
import com.velocitypowered.api.proxy.Player;
import me.ritanium.riveauth.auth.session.JoinPresentation;
import me.ritanium.riveauth.command.AuthPhaseCommands;
import me.ritanium.riveauth.velocity.RiveAuthVelocityPlugin;
import me.ritanium.riveauth.velocity.auth.PendingAuth;
import me.ritanium.riveauth.velocity.command.Permissions;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class CommandVisibilityListener {
    private static final Field CHILDREN = findField("children");
    private static final Field LITERALS = findField("literals");
    private static final Field ARGUMENTS = findField("arguments");
    private static volatile Method removeChild;

    private final RiveAuthVelocityPlugin plugin;

    public CommandVisibilityListener(RiveAuthVelocityPlugin plugin) {
        this.plugin = plugin;
    }

    @Subscribe
    public void onAvailableCommands(PlayerAvailableCommandsEvent event) {
        Player player = event.getPlayer();
        PendingAuth pending = plugin.pending(player.getUniqueId());
        boolean authenticated = pending != null && pending.authenticated();
        boolean registered = pending != null && JoinPresentation.registeredForPrompt(pending.outcome());
        boolean admin = Permissions.canUseAdmin(player);
        boolean mustChangePassword = pending != null && pending.authenticated() && pending.mustChangePassword();
        boolean authServer = player.getCurrentServer()
                .map(connection -> connection.getServerInfo().getName()
                        .equalsIgnoreCase(plugin.runtime().configs().config().authServer()))
                .orElse(false);
        RootCommandNode<?> root = event.getRootNode();
        List<String> remove = new ArrayList<>();
        for (CommandNode<?> child : root.getChildren()) {
            if (!AuthPhaseCommands.visibleToPlayer(
                    child.getName(),
                    authenticated,
                    registered,
                    admin,
                    authServer,
                    mustChangePassword,
                    plugin.runtime().configs().config().allowedCommands())) {
                remove.add(child.getName());
            }
        }
        for (String name : remove) {
            removeChild(root, name);
        }
    }

    private static void removeChild(RootCommandNode<?> root, String name) {
        Method method = removeChild;
        if (method == null) {
            method = findRemoveChild(root);
            removeChild = method;
        }
        if (method != null) {
            try {
                method.invoke(root, name);
                return;
            } catch (ReflectiveOperationException ignored) {
                // Fall through to field removal when the runtime tree rejects the call.
            }
        }
        removeFromMap(root, CHILDREN, name);
        removeFromMap(root, LITERALS, name);
        removeFromMap(root, ARGUMENTS, name);
    }

    private static void removeFromMap(Object node, Field field, String name) {
        if (field == null) {
            return;
        }
        try {
            Object value = field.get(node);
            if (value instanceof Map<?, ?> map) {
                map.remove(name);
            }
        } catch (ReflectiveOperationException ignored) {
            // If the tree cannot be edited, execution is still blocked separately.
        }
    }

    private static Method findRemoveChild(RootCommandNode<?> root) {
        try {
            return root.getClass().getMethod("removeChildByName", String.class);
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    private static Field findField(String fieldName) {
        try {
            Field field = CommandNode.class.getDeclaredField(fieldName);
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }
}
