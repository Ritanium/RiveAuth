package me.ritanium.riveauth.paper.command;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.command.CommandSender;

public final class PaperUnknownCommand {
    private PaperUnknownCommand() {
    }

    public static void send(CommandSender sender, String label, String[] args) {
        StringBuilder command = new StringBuilder(label == null || label.isBlank() ? "riveauth" : label);
        if (args != null) {
            for (String arg : args) {
                command.append(' ').append(arg);
            }
        }
        sender.sendMessage(Component.translatable("command.unknown.command", NamedTextColor.RED)
                .append(Component.newline())
                .append(Component.text(command.toString(), NamedTextColor.GRAY)
                        .append(Component.translatable("command.context.here", NamedTextColor.RED)
                                .decorate(TextDecoration.ITALIC))));
    }
}
