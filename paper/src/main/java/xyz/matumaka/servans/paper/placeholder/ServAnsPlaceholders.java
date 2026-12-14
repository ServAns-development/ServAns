package xyz.matumaka.servans.paper.placeholder;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;
import xyz.matumaka.servans.common.model.WorldSample;
import xyz.matumaka.servans.common.util.Time;
import xyz.matumaka.servans.paper.ServAnsPlugin;
import xyz.matumaka.servans.paper.collect.MetricsCollector;
import xyz.matumaka.servans.paper.collect.MetricsSnapshot;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * PlaceholderAPI expansion for ServAns.
 *
 * <p>Player, TPS, memory, CPU, uptime and disk values are refreshed from live
 * server state at most twice a second, so scoreboards, tab lists and holograms
 * stay current without doing expensive disk and runtime probes on every request.
 * World, chunk and entity totals come from the latest sample because a full world
 * scan is too expensive per request.</p>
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
        MetricsCollector collector = plugin.collector();
        if (collector == null) {
            return "";
        }
        String key = params == null ? "" : lower(params);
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
                return Integer.toString(collector.snapshot().players());
            case "players_max":
            case "max_players":
                return Integer.toString(collector.snapshot().maxPlayers());
            case "tps":
            case "tps_1m":
            case "tps_1":
                return tps(collector.snapshot().tps1());
            case "tps_5m":
            case "tps_5":
                return tps(collector.snapshot().tps5());
            case "tps_15m":
            case "tps_15":
                return tps(collector.snapshot().tps15());
            case "mspt":
                return decimal(collector.snapshot().mspt(), 1);
            case "ram_used":
                return megabytes(collector.snapshot().ramUsed());
            case "ram_max":
                return megabytes(collector.snapshot().ramMax());
            case "ram_percent":
                MetricsSnapshot ram = collector.snapshot();
                return percent(ram.ramUsed(), ram.ramMax());
            case "cpu":
                return decimal(collector.snapshot().cpu(), 1);
            case "uptime":
                return Time.duration(collector.snapshot().uptimeMillis() / 1000L);
            case "chunks":
                return Integer.toString(collector.snapshot().chunks());
            case "entities":
                return Integer.toString(collector.snapshot().entities());
            case "worlds":
                return Integer.toString(collector.snapshot().worldCount());
            case "disk_used":
                return megabytes(collector.snapshot().diskUsed());
            case "disk_max":
                return megabytes(collector.snapshot().diskTotal());
            case "disk_percent":
                MetricsSnapshot disk = collector.snapshot();
                return percent(disk.diskUsed(), disk.diskTotal());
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
                return sampleLast(collector);
            case "sample_age":
                return sampleAge(collector);
            case "sample_timestamp":
                return Long.toString(collector.lastSampleAt());
            case "sample_interval":
                return Integer.toString(collector.intervalSeconds());
            default:
                return worldPlaceholder(collector, key);
        }
    }

    private String worldPlaceholder(MetricsCollector collector, String key) {
        if (!key.startsWith("world_")) {
            return null;
        }
        int split = key.lastIndexOf('_');
        if (split <= "world_".length()) {
            return null;
        }
        String worldName = key.substring("world_".length(), split);
        String metric = key.substring(split + 1);
        if (!metric.equals("players") && !metric.equals("chunks") && !metric.equals("entities")) {
            return null;
        }
        WorldSample world = collector.snapshot().world(worldName);
        if (world == null) {
            return "0";
        }
        return switch (metric) {
            case "players" -> Integer.toString(world.players());
            case "chunks" -> Integer.toString(world.chunks());
            default -> Integer.toString(world.entities());
        };
    }

    private String sampleLast(MetricsCollector collector) {
        long lastSampleAt = collector.lastSampleAt();
        return lastSampleAt <= 0L ? NO_SAMPLE : SAMPLE_TIME.format(Instant.ofEpochMilli(lastSampleAt));
    }

    private String sampleAge(MetricsCollector collector) {
        long lastSampleAt = collector.lastSampleAt();
        if (lastSampleAt <= 0L) {
            return NO_SAMPLE;
        }
        long seconds = Math.max(0L, (System.currentTimeMillis() - lastSampleAt) / 1000L);
        return Time.duration(seconds);
    }

    private String dashboardStatus() {
        return plugin.uploader() == null ? "not configured" : plugin.uploader().status();
    }

    private static String lower(String value) {
        for (int i = 0; i < value.length(); i++) {
            if (Character.isUpperCase(value.charAt(i))) {
                return value.toLowerCase(Locale.ROOT);
            }
        }
        return value;
    }

    private static String tps(double value) {
        return decimal(value, 2);
    }

    private static String decimal(double value, int digits) {
        if (!Double.isFinite(value) || digits < 0) {
            return "0";
        }
        if (digits > 3) {
            digits = 3;
        }
        long scale = switch (digits) {
            case 0 -> 1L;
            case 1 -> 10L;
            case 2 -> 100L;
            default -> 1000L;
        };
        double scaledValue = value * scale;
        if (scaledValue >= Long.MAX_VALUE || scaledValue <= Long.MIN_VALUE) {
            return Double.toString(value);
        }
        long scaled = Math.round(scaledValue);
        boolean negative = scaled < 0L;
        if (negative) {
            scaled = -scaled;
        }
        long whole = scaled / scale;
        long fraction = scaled % scale;
        StringBuilder sb = new StringBuilder(12);
        if (negative) {
            sb.append('-');
        }
        sb.append(whole);
        if (digits > 0) {
            sb.append('.');
            long divisor = scale / 10L;
            for (int i = 0; i < digits; i++) {
                sb.append((char) ('0' + (fraction / divisor) % 10));
                divisor /= 10L;
            }
        }
        return sb.toString();
    }

    private static String megabytes(long bytes) {
        return Long.toString(Math.round(bytes / 1_048_576.0));
    }

    private static String percent(long used, long max) {
        return max <= 0L ? "0" : Long.toString(Math.round(used * 100.0 / max));
    }
}
