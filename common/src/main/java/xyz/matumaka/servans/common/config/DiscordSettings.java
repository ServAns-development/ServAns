package xyz.matumaka.servans.common.config;

import java.util.Set;

/**
 * Settings for the optional Discord status bot that the plugin hosts itself.
 *
 * <p>The token is read from the local {@code config.yml} and never sent to the dashboard.
 * When {@code enabled} is {@code false} (the default) nothing connects to Discord.</p>
 */
public record DiscordSettings(
    boolean enabled,
    String token,
    String guildId,
    Set<Long> allowedRoleIds,
    Set<Long> allowedChannelIds
) {
    public DiscordSettings {
        token = token == null ? "" : token.trim();
        guildId = guildId == null ? "" : guildId.trim();
        allowedRoleIds = allowedRoleIds == null ? Set.of() : Set.copyOf(allowedRoleIds);
        allowedChannelIds = allowedChannelIds == null ? Set.of() : Set.copyOf(allowedChannelIds);
    }

    public static DiscordSettings defaults() {
        return new DiscordSettings(false, "", "", Set.of(), Set.of());
    }

    /** True when the feature is enabled and a token was entered. */
    public boolean configured() {
        return enabled && !token.isEmpty();
    }

    /** True when commands should be registered to a single guild instead of globally. */
    public boolean guildScoped() {
        return !guildId.isEmpty();
    }

    /** True when only members with one of the configured roles may run commands. */
    public boolean restrictRoles() {
        return !allowedRoleIds.isEmpty();
    }

    /** True when commands are only answered in the configured channels. */
    public boolean restrictChannels() {
        return !allowedChannelIds.isEmpty();
    }

    public boolean hasToken() {
        return !token.isEmpty();
    }
}
