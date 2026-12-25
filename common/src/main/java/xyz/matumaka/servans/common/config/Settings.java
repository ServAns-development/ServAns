package xyz.matumaka.servans.common.config;

public record Settings(
    ServerSettings server,
    CloudSettings cloud,
    ThemeSettings theme,
    DatabaseSettings database,
    RetentionSettings retention,
    CollectionSettings collection,
    MaintenanceSettings maintenance,
    PrivacySettings privacy,
    LoggingSettings logging,
    DiscordSettings discord
) {
    public Settings {
        server = server == null ? new ServerSettings("", "Minecraft Server") : server;
        cloud = cloud == null ? CloudSettings.defaults() : cloud;
        theme = theme == null ? ThemeSettings.defaults() : theme;
        database = database == null ? new DatabaseSettings(DatabaseType.SQLITE, "servans.db", "127.0.0.1", 3306, "servans", "", "", 6, false) : database;
        retention = retention == null ? RetentionSettings.defaults() : retention;
        collection = collection == null ? CollectionSettings.defaults() : collection;
        maintenance = maintenance == null ? MaintenanceSettings.defaults() : maintenance;
        privacy = privacy == null ? PrivacySettings.defaults() : privacy;
        logging = logging == null ? LoggingSettings.defaults() : logging;
        // Local-only feature: never part of the dashboard payload, so it stays as loaded from config.yml.
        discord = discord == null ? DiscordSettings.defaults() : discord;
    }
}
