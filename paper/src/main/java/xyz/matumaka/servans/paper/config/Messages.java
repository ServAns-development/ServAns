package xyz.matumaka.servans.paper.config;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;

/**
 * Loads user-facing text from {@code messages.yml}.
 *
 * <p>Messages are written in MiniMessage and may contain {@code <placeholder>}
 * tokens. Placeholder values supplied as {@link Component}s keep their own style;
 * all other values are inserted literally so player and world names cannot inject
 * formatting.</p>
 */
public final class Messages {
    private static final MiniMessage MINI = MiniMessage.miniMessage();

    private final YamlConfiguration config;

    private Messages(YamlConfiguration config) {
        this.config = config;
    }

    public static Messages load(JavaPlugin plugin) {
        File file = new File(plugin.getDataFolder(), "messages.yml");
        if (!file.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        return new Messages(YamlConfiguration.loadConfiguration(file));
    }

    /** Returns a formatted component for {@code key}, or a visible fallback when the key is missing. */
    public Component get(String key, Object... placeholders) {
        String raw = config.getString(key);
        if (raw == null) {
            return Component.text("Missing message: " + key);
        }
        TagResolver.Builder resolver = TagResolver.builder();
        for (int i = 0; i + 1 < placeholders.length; i += 2) {
            String name = String.valueOf(placeholders[i]);
            Object value = placeholders[i + 1];
            if (value instanceof Component component) {
                resolver.resolver(Placeholder.component(name, component));
            } else {
                resolver.resolver(Placeholder.unparsed(name, String.valueOf(value)));
            }
        }
        try {
            return MINI.deserialize(raw, resolver.build());
        } catch (RuntimeException error) {
            return Component.text(raw);
        }
    }

    /** Returns the message as plain text, for console output. */
    public String plain(String key, Object... placeholders) {
        return PlainTextComponentSerializer.plainText().serialize(get(key, placeholders));
    }
}
