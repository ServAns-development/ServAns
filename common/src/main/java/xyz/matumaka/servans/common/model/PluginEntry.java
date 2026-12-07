package xyz.matumaka.servans.common.model;

public record PluginEntry(String name, String version, String apiVersion, String website, String author, String description) {
    public PluginEntry {
        name = text(name, "unknown");
        version = text(version, "unknown");
        apiVersion = text(apiVersion, "");
        website = text(website, "");
        author = text(author, "");
        description = text(description, "");
    }

    /** Backwards-compatible constructor for callers without API version metadata. */
    public PluginEntry(String name, String version, String website, String author, String description) {
        this(name, version, "", website, author, description);
    }

    private static String text(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }
}
