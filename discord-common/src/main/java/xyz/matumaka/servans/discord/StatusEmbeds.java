package xyz.matumaka.servans.discord;

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.entities.MessageEmbed;
import xyz.matumaka.servans.common.util.Time;

import java.text.NumberFormat;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

/**
 * Builds the embeds shown by {@code /status}, {@code /stats} and {@code /tps}.
 *
 * <p>The same renderer is used by the Paper plugin and both proxy plugins. Values a platform
 * cannot provide (TPS, worlds and disk on a proxy) are simply left out. The methods only build
 * embed data and never touch the network, so they are safe to unit test.</p>
 */
public final class StatusEmbeds {
    public static final int COLOR_HEALTHY = 0x57F287;
    public static final int COLOR_WARNING = 0xFEE75C;
    public static final int COLOR_LOW = 0xED4245;
    public static final int COLOR_BRAND = 0x5865F2;

    private static final int MAX_BACKEND_LINES = 20;
    private static final int MAX_FIELD_CHARS = 1000;

    private StatusEmbeds() {
    }

    public static MessageEmbed status(ServerStatus status) {
        EmbedBuilder embed = base(
            status,
            status.proxy() ? COLOR_BRAND : healthColor(status.tps1()),
            clamp(status.name(), 256)
        );
        String description = status.versionLabel();
        if (status.proxy()) {
            int count = status.backends().size();
            description += " · " + count + (count == 1 ? " backend" : " backends");
        }
        embed.setDescription(clamp(description, 4000));

        embed.addField("Players", status.players() + " / " + status.maxPlayers(), true);
        if (status.proxy()) {
            embed.addField("Backends", Integer.toString(status.backends().size()), true);
        }
        embed.addField("Uptime", uptime(status), true);
        if (status.hasTps()) {
            embed.addField("TPS (1m / 5m / 15m)", tpsLine(status), true);
            embed.addField("MSPT", decimal(status.mspt(), 2) + " ms", true);
        }
        if (status.hasMemory()) {
            embed.addField("Memory", memoryLine(status), true);
        }
        if (status.hasCpu()) {
            embed.addField("CPU", decimal(status.cpu(), 1) + "%", true);
        }
        if (status.hasWorlds()) {
            embed.addField("Worlds", worldsLine(status), false);
        }
        if (status.proxy() && !status.backends().isEmpty()) {
            embed.addField("Players per backend", backendLines(status.backends()), false);
        }
        return embed.build();
    }

    public static MessageEmbed stats(ServerStatus status) {
        EmbedBuilder embed = base(
            status,
            status.proxy() ? COLOR_BRAND : healthColor(status.tps1()),
            clamp(status.name() + " · Statistics", 256)
        );
        embed.setDescription(clamp("Detailed statistics · " + status.versionLabel(), 4000));

        embed.addField("Players", status.players() + " / " + status.maxPlayers(), true);
        embed.addField("Uptime", uptime(status), true);
        if (status.proxy()) {
            embed.addField("Backends", Integer.toString(status.backends().size()), true);
        }
        if (status.hasTps()) {
            embed.addField("TPS (1m / 5m / 15m)", tpsLine(status), true);
            embed.addField("MSPT", decimal(status.mspt(), 2) + " ms", true);
        }
        if (status.hasMemory()) {
            embed.addField("Memory", memoryLine(status), true);
        }
        if (status.hasCpu()) {
            embed.addField("CPU", decimal(status.cpu(), 1) + "%", true);
        }
        if (status.hasDisk()) {
            embed.addField("Disk", diskLine(status), true);
        }
        if (status.hasWorlds()) {
            embed.addField("Worlds", worldsLine(status), false);
        }
        if (status.proxy()) {
            embed.addField("Players per backend", backendLines(status.backends()), false);
        }
        return embed.build();
    }

    public static MessageEmbed tps(ServerStatus status) {
        if (!status.hasTps()) {
            return base(status, COLOR_WARNING, "TPS")
                .setDescription(clamp(
                    "TPS and MSPT are only measured on Paper, Purpur and Folia backend servers. "
                        + "This bot is running on the proxy (" + status.versionLabel()
                        + "), so there is no tick data to show.",
                    4000
                ))
                .build();
        }
        return base(status, healthColor(status.tps1()), "TPS")
            .setDescription(clamp(
                "Tick rate for " + status.name() + " · 1m, 5m and 15m averages with average tick time",
                4000
            ))
            .addField("1m", tps(status.tps1()), true)
            .addField("5m", tps(status.tps5()), true)
            .addField("15m", tps(status.tps15()), true)
            .addField("MSPT", decimal(status.mspt(), 2) + " ms", true)
            .build();
    }

    /** Colour for a TPS value: green from 19, yellow from 15, red below. */
    public static int healthColor(double tps1) {
        if (tps1 >= 19.0) {
            return COLOR_HEALTHY;
        }
        if (tps1 >= 15.0) {
            return COLOR_WARNING;
        }
        return COLOR_LOW;
    }

    private static EmbedBuilder base(ServerStatus status, int color, String title) {
        return new EmbedBuilder()
            .setColor(color)
            .setTitle(title)
            .setFooter("ServAns")
            .setTimestamp(Instant.ofEpochMilli(status.capturedAt()));
    }

    static String tpsLine(ServerStatus status) {
        return tps(status.tps1()) + " / " + tps(status.tps5()) + " / " + tps(status.tps15());
    }

    static String memoryLine(ServerStatus status) {
        return megabytes(status.ramUsed()) + " / " + megabytes(status.ramMax()) + " MB ("
            + percent(status.ramUsed(), status.ramMax()) + "%)";
    }

    static String diskLine(ServerStatus status) {
        return megabytes(status.diskUsed()) + " / " + megabytes(status.diskTotal()) + " MB ("
            + percent(status.diskUsed(), status.diskTotal()) + "%)";
    }

    static String worldsLine(ServerStatus status) {
        return count(status.worlds()) + (status.worlds() == 1 ? " world" : " worlds")
            + " · " + count(status.chunks()) + " chunks"
            + " · " + count(status.entities()) + " entities";
    }

    static String uptime(ServerStatus status) {
        return Time.duration(status.uptimeMillis() / 1000L);
    }

    static String backendLines(List<ServerStatus.Backend> backends) {
        if (backends.isEmpty()) {
            return "No backend servers reported.";
        }
        StringBuilder value = new StringBuilder();
        int shown = 0;
        for (ServerStatus.Backend backend : backends) {
            if (shown >= MAX_BACKEND_LINES) {
                break;
            }
            String line = "**" + sanitize(backend.name(), 64) + "** — " + count(backend.players()) + " online";
            int extra = value.length() == 0 ? line.length() : line.length() + 1;
            if (value.length() + extra > MAX_FIELD_CHARS) {
                break;
            }
            if (value.length() > 0) {
                value.append('\n');
            }
            value.append(line);
            shown++;
        }
        int remaining = backends.size() - shown;
        if (remaining > 0) {
            value.append('\n').append("…and ").append(remaining).append(" more");
        }
        return value.toString();
    }

    private static String tps(double value) {
        return decimal(value, 2);
    }

    private static String decimal(double value, int digits) {
        return String.format(Locale.ROOT, "%." + digits + "f", value);
    }

    private static String megabytes(long bytes) {
        return count(Math.round(bytes / 1_048_576.0));
    }

    private static String count(long value) {
        return NumberFormat.getIntegerInstance(Locale.ROOT).format(Math.max(0L, value));
    }

    private static long percent(long used, long max) {
        return max <= 0L ? 0L : Math.round(used * 100.0 / max);
    }

    private static String clamp(String value, int max) {
        if (value == null) {
            return "";
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    private static String sanitize(String value, int max) {
        if (value == null) {
            return "";
        }
        String clean = value.replaceAll("\\s+", " ").trim();
        return clamp(clean, max);
    }
}
