package xyz.matumaka.servans.common.config;

public record CloudSettings(
    boolean enabled,
    String url,
    String key,
    int timeoutSeconds,
    String networkKey,
    String networkServer
) {
    public static final String DEFAULT_URL = "https://servans.matumaka.com";

    public CloudSettings {
        url = url == null || url.isBlank() ? DEFAULT_URL : url.trim().replaceAll("/+$", "");
        key = key == null ? "" : key.trim();
        timeoutSeconds = Math.max(1, Math.min(60, timeoutSeconds));
        networkKey = networkKey == null ? "" : networkKey.trim();
        networkServer = networkServer == null ? "" : networkServer.trim();
        if (networkServer.length() > 128) {
            networkServer = networkServer.substring(0, 128);
        }
    }

    /** Backwards-compatible constructor for configs without a network block. */
    public CloudSettings(boolean enabled, String url, String key, int timeoutSeconds) {
        this(enabled, url, key, timeoutSeconds, "", "");
    }

    public boolean configured() {
        return enabled && !key.isBlank();
    }

    /** True when this backend should present a shared network key on ingest. */
    public boolean networkConfigured() {
        return enabled && !networkKey.isBlank();
    }

    public String ingestUrl() {
        return url + "/api/ingest";
    }

    public String settingsUrl() {
        return url + "/api/plugin/settings";
    }

    public static CloudSettings defaults() {
        return new CloudSettings(true, DEFAULT_URL, "", 10, "", "");
    }
}
