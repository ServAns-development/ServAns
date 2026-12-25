package xyz.matumaka.servans.proxy;

import xyz.matumaka.servans.common.config.DiscordSettings;

public record ProxySettings(
    boolean enabled,
    String url,
    String key,
    int timeoutSeconds,
    String name,
    int intervalSeconds,
    DiscordSettings discord
) {
    public static final String DEFAULT_URL = "https://servans.matumaka.com";

    public ProxySettings {
        url = url == null || url.isBlank() ? DEFAULT_URL : url.trim().replaceAll("/+$", "");
        key = key == null ? "" : key.trim();
        timeoutSeconds = Math.max(1, Math.min(60, timeoutSeconds));
        name = name == null || name.isBlank() ? "Proxy" : name.trim();
        if (name.length() > 128) {
            name = name.substring(0, 128);
        }
        // The dashboard marks a proxy offline after 2 minutes without a heartbeat.
        intervalSeconds = Math.max(5, Math.min(60, intervalSeconds));
        discord = discord == null ? DiscordSettings.defaults() : discord;
    }

    public boolean configured() {
        return enabled && !key.isBlank();
    }

    public String heartbeatUrl() {
        return url + "/api/network/ingest";
    }

    public static ProxySettings defaults() {
        return new ProxySettings(true, DEFAULT_URL, "", 10, "Proxy", 10, DiscordSettings.defaults());
    }
}
