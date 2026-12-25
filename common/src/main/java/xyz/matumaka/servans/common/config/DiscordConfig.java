package xyz.matumaka.servans.common.config;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Parses the {@code discord} section of {@code config.yml}.
 *
 * <p>Both the Paper plugin (Bukkit {@code FileConfiguration}) and the proxy plugins (SnakeYAML)
 * hand over the section as a plain map, so the same parser is used everywhere.</p>
 */
public final class DiscordConfig {
    private DiscordConfig() {
    }

    public static DiscordSettings fromMap(Map<String, Object> section) {
        if (section == null || section.isEmpty()) {
            return DiscordSettings.defaults();
        }
        return new DiscordSettings(
            bool(section.get("enabled"), false),
            text(section.get("token"), ""),
            text(section.get("guild-id"), ""),
            ids(section.get("allowed-role-ids")),
            ids(section.get("allowed-channel-ids"))
        );
    }

    private static boolean bool(Object value, boolean fallback) {
        if (value instanceof Boolean flag) {
            return flag;
        }
        if (value instanceof CharSequence text) {
            String trimmed = text.toString().trim();
            if (trimmed.equalsIgnoreCase("true")) {
                return true;
            }
            if (trimmed.equalsIgnoreCase("false")) {
                return false;
            }
        }
        return fallback;
    }

    private static String text(Object value, String fallback) {
        if (value instanceof CharSequence text) {
            return text.toString();
        }
        // YAML may parse an unquoted numeric guild id as a number.
        if (value instanceof Number number) {
            return Long.toString(number.longValue());
        }
        return fallback;
    }

    private static Set<Long> ids(Object value) {
        if (!(value instanceof Iterable<?> items)) {
            return Set.of();
        }
        Set<Long> ids = new LinkedHashSet<>();
        for (Object item : items) {
            Long id = id(item);
            if (id != null) {
                ids.add(id);
            }
        }
        return ids;
    }

    private static Long id(Object value) {
        if (value instanceof Number number) {
            long id = number.longValue();
            return id > 0L ? id : null;
        }
        if (value instanceof CharSequence text) {
            String trimmed = text.toString().trim();
            if (trimmed.isEmpty()) {
                return null;
            }
            try {
                long id = Long.parseLong(trimmed);
                return id > 0L ? id : null;
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }
}
