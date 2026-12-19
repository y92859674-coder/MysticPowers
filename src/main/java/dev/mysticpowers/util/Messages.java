package dev.mysticpowers.util;

import dev.mysticpowers.MysticPowersPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;

/** Loads MiniMessage texts from config.yml (section "messages") and sends them. */
public final class Messages {

    private static final String DEFAULT_PREFIX = "<aqua>Mystic</aqua> <dark_gray>»</dark_gray> ";

    private final MysticPowersPlugin plugin;
    private final MiniMessage miniMessage = MiniMessage.miniMessage();
    private String prefix = DEFAULT_PREFIX;

    public Messages(MysticPowersPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        prefix = plugin.getConfig().getString("messages.prefix", DEFAULT_PREFIX);
    }

    /** Builds a configured message; {@code <prefix>} is always available as a tag. */
    public Component get(String key, TagResolver... resolvers) {
        String raw = plugin.getConfig().getString("messages." + key);
        if (raw == null) {
            raw = "<red>Missing message: " + key;
        }
        TagResolver[] all = new TagResolver[resolvers.length + 1];
        System.arraycopy(resolvers, 0, all, 0, resolvers.length);
        all[resolvers.length] = Placeholder.parsed("prefix", prefix);
        return miniMessage.deserialize(raw, all);
    }

    public void send(CommandSender target, String key, TagResolver... resolvers) {
        target.sendMessage(get(key, resolvers));
    }

    /** Parses an arbitrary MiniMessage string (used for ability names and lore). */
    public Component parse(String raw, TagResolver... resolvers) {
        return miniMessage.deserialize(raw, resolvers);
    }

    public static TagResolver text(String name, String value) {
        return Placeholder.unparsed(name, value);
    }

    public static TagResolver component(String name, Component value) {
        return Placeholder.component(name, value);
    }
}
