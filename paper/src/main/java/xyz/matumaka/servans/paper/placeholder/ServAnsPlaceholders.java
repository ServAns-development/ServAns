package xyz.matumaka.servans.paper.placeholder;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;
import xyz.matumaka.servans.common.model.WorldSample;
import xyz.matumaka.servans.common.util.Time;
import xyz.matumaka.servans.paper.ServAnsPlugin;
import xyz.matumaka.servans.paper.collect.MetricsSnapshot;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * PlaceholderAPI expansion for ServAns.
 *
 * <p>Player, TPS, memory, CPU, uptime and disk values are read live so scoreboards,
 * tab lists and holograms update immediately. World, chunk and entity totals come
 * from the latest sample because a full world scan is too expensive per request.</p>
 */
public final class ServAnsPlaceholders extends PlaceholderExpansion {
    private static final DateTimeFormatter SAMPLE_TIME =
        DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());
    private static final String NO_SAMPLE = "never";

    private final ServAnsPlugin plugin;

    public ServAnsPlaceholders(ServAnsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "servans";
    }

    @Override
    public @NotNull String getAuthor() {
        return "matumaka";
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getDescription().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        String key = params == null ? "" : params.toLowerCase(Locale.ROOT);
        MetricsSnapshot snapshot = plugin.collector() == null ? null : plugin.collector().snapshot();
        if (snapshot == null) {
            return "";
        }
        switch (key) {
            case "":
            case "status":
                return dashboardStatus();
            case "server_name":
            case "server":
                return plugin.settings().server().name();
            case "server_id":
                return plugin.settings().server().id();
            case "version":
                return plugin.getDescription().getVersion();
            case "players":
            case "players_online":
                return Integer.toString(snapshot.players());
            case "players_max":
            case "max_players":
                return Integer.toString(snapshot.maxPlayers());
            case "tps":
            case "tps_1m":
            case "tps_1":
                return tps(snapshot.tps1());
            case "tps_5m":
            case "tps_5":
                return tps(snapshot.tps5());
            case "tps_15m":
            case "tps_15":
                return tps(snapshot.tps15());
            case "mspt":
                return decimal(snapshot.mspt(), 1);
            case "ram_used":
                return megabytes(snapshot.ramUsed());
            case "ram_max":
                return megabytes(snapshot.ramMax());
            case "ram_percent":
                return percent(snapshot.ramUsed(), snapshot.ramMax());
            case "cpu":
                return decimal(snapshot.cpu(), 1);
            case "uptime":
                return Time.duration(snapshot.uptimeMillis() / 1000L);
            case "chunks":
                return Integer.toString(snapshot.chunks());
            case "entities":
                return Integer.toString(snapshot.entities());
            case "worlds":
                return Integer.toString(snapshot.worldCount());
            case "disk_used":
                return megabytes(snapshot.diskUsed());
            case "disk_max":
                return megabytes(snapshot.diskTotal());
            case "disk_percent":
                return percent(snapshot.diskUsed(), snapshot.diskTotal());
            case "theme_title":
                return plugin.settings().theme().title();
            case "theme_accent":
            case "theme_accent_color":
                return plugin.settings().theme().accentColor();
            case "theme_logo":
            case "theme_logo_url":
                return plugin.settings().theme().logoUrl();
            case "sample_last":
            case "sample_time":
                return sampleLast();
            case "sample_age":
                return sampleAge();
            case "sample_timestamp":
                return Long.toString(plugin.collector().lastSampleAt());
            case "sample_interval":
                return Integer.toString(plugin.collector().intervalSeconds());
            default:
                return worldPlaceholder(snapshot, key);
        }
    }

    private String worldPlaceholder(MetricsSnapshot snapshot, String key) {
        if (!key.startsWith("world_")) {
            return null;
        }
        int split = key.lastIndexOf('_');
        if (split <= "world_".length()) {
            return null;
        }
        String worldName = key.substring("world_".length(), split);
        WorldSample world = snapshot.world(worldName);
        if (world == null) {
            return "0";
        }
        return switch (key.substring(split + 1)) {
            case "players" -> Integer.toString(world.players());
            case "chunks" -> Integer.toString(world.chunks());
            case "entities" -> Integer.toString(world.entities());
            default -> null;
        };
    }

    private String sampleLast() {
        long lastSampleAt = plugin.collector().lastSampleAt();
        return lastSampleAt <= 0L ? NO_SAMPLE : SAMPLE_TIME.format(Instant.ofEpochMilli(lastSampleAt));
    }

    private String sampleAge() {
        long lastSampleAt = plugin.collector().lastSampleAt();
        if (lastSampleAt <= 0L) {
            return NO_SAMPLE;
        }
        long seconds = Math.max(0L, (System.currentTimeMillis() - lastSampleAt) / 1000L);
        return Time.duration(seconds);
    }

    private String dashboardStatus() {
        return plugin.uploader() == null ? "not configured" : plugin.uploader().status();
    }

    private static String tps(double value) {
        return decimal(value, 2);
    }

    private static String decimal(double value, int digits) {
        return String.format(Locale.ROOT, "%." + digits + "f", value);
    }

    private static String megabytes(long bytes) {
        return Long.toString(Math.round(bytes / 1_048_576.0));
    }

    private static String percent(long used, long max) {
        return max <= 0L ? "0" : Long.toString(Math.round(used * 100.0 / max));
    }
}
