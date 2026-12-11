package xyz.matumaka.servans.paper.command;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import xyz.matumaka.servans.common.util.Time;
import xyz.matumaka.servans.paper.ServAnsPlugin;
import xyz.matumaka.servans.paper.collect.MetricsSnapshot;

import java.util.List;
import java.util.Locale;

/**
 * Handles {@code /servans status|tps|mspt|stats|reload}.
 */
public final class ServAnsCommand implements CommandExecutor, TabCompleter {
    private static final List<String> SUBCOMMANDS = List.of("status", "tps", "mspt", "stats", "reload");

    private final ServAnsPlugin plugin;

    public ServAnsCommand(ServAnsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            usage(sender, label);
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "status" -> status(sender);
            case "tps" -> tps(sender);
            case "mspt" -> mspt(sender);
            case "stats" -> stats(sender);
            case "reload" -> reload(sender);
            default -> usage(sender, label);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        return SUBCOMMANDS.stream().filter(value -> value.startsWith(prefix)).toList();
    }

    private void status(CommandSender sender) {
        MetricsSnapshot snapshot = plugin.collector().snapshot();
        sender.sendMessage(header("status"));
        sender.sendMessage(line("Server", plugin.settings().server().name() + " (" + plugin.settings().server().id() + ")"));
        sender.sendMessage(line("Dashboard", dashboardStatus(), dashboardColor()));
        sender.sendMessage(line("Players", snapshot.players() + "/" + snapshot.maxPlayers()));
        sender.sendMessage(line("TPS", tpsLine(snapshot)));
        sender.sendMessage(line("MSPT", decimal(snapshot.mspt(), 1)));
        sender.sendMessage(line("Memory", megabytes(snapshot.ramUsed()) + "/" + megabytes(snapshot.ramMax()) + " MB ("
            + percent(snapshot.ramUsed(), snapshot.ramMax()) + "%)"));
        sender.sendMessage(line("CPU", decimal(snapshot.cpu(), 1) + "%"));
        sender.sendMessage(line("Uptime", Time.duration(snapshot.uptimeMillis() / 1000L)));
        sender.sendMessage(line("Chunks", Integer.toString(snapshot.chunks())));
        sender.sendMessage(line("Entities", Integer.toString(snapshot.entities())));
    }

    private void tps(CommandSender sender) {
        MetricsSnapshot snapshot = plugin.collector().snapshot();
        sender.sendMessage(header("tps"));
        sender.sendMessage(line("1m", tps(snapshot.tps1()), tpsColor(snapshot.tps1())));
        sender.sendMessage(line("5m", tps(snapshot.tps5()), tpsColor(snapshot.tps5())));
        sender.sendMessage(line("15m", tps(snapshot.tps15()), tpsColor(snapshot.tps15())));
        sender.sendMessage(line("MSPT", decimal(snapshot.mspt(), 1)));
    }

    private void mspt(CommandSender sender) {
        MetricsSnapshot snapshot = plugin.collector().snapshot();
        double mspt = snapshot.mspt();
        sender.sendMessage(header("mspt"));
        sender.sendMessage(line("Average", decimal(mspt, 2) + " ms", msptColor(mspt)));
        sender.sendMessage(line("Budget", "50.0 ms per tick"));
        sender.sendMessage(line("Used", percent(mspt, 50.0) + "%", percentColor(mspt, 50.0)));
        sender.sendMessage(line("Headroom", decimal(Math.max(0.0, 50.0 - mspt), 2) + " ms"));
        sender.sendMessage(line("TPS", tpsLine(snapshot), tpsColor(snapshot.tps1())));
    }

    private void stats(CommandSender sender) {
        MetricsSnapshot snapshot = plugin.collector().snapshot();
        long ramPercent = percentLong(snapshot.ramUsed(), snapshot.ramMax());
        long diskPercent = percentLong(snapshot.diskUsed(), snapshot.diskTotal());
        sender.sendMessage(header("stats"));
        sender.sendMessage(line("Server", plugin.settings().server().name() + " (" + plugin.settings().server().id() + ")"));
        sender.sendMessage(line("Dashboard", dashboardStatus(), dashboardColor()));
        sender.sendMessage(line("Uptime", Time.duration(snapshot.uptimeMillis() / 1000L)));
        sender.sendMessage(line("Players", snapshot.players() + "/" + snapshot.maxPlayers()));
        sender.sendMessage(line("TPS", tpsLine(snapshot), tpsColor(snapshot.tps1())));
        sender.sendMessage(line("MSPT", decimal(snapshot.mspt(), 2) + " ms", msptColor(snapshot.mspt())));
        sender.sendMessage(line("Memory", megabytes(snapshot.ramUsed()) + "/" + megabytes(snapshot.ramMax()) + " MB ("
            + ramPercent + "%)", percentColor(ramPercent)));
        sender.sendMessage(line("CPU", decimal(snapshot.cpu(), 1) + "%", percentColor(Math.round(snapshot.cpu()))));
        sender.sendMessage(line("Disk", megabytes(snapshot.diskUsed()) + "/" + megabytes(snapshot.diskTotal()) + " MB ("
            + diskPercent + "%)", percentColor(diskPercent)));
        sender.sendMessage(line("Worlds", snapshot.worldCount() + " (" + snapshot.chunks() + " chunks, "
            + snapshot.entities() + " entities)"));
    }

    private void reload(CommandSender sender) {
        boolean refreshing = plugin.reloadSettings();
        sender.sendMessage(header("reload"));
        sender.sendMessage(line("Config", "config.yml reloaded"));
        sender.sendMessage(line("Dashboard", refreshing ? "refreshing settings in the background" : "not configured"));
        sender.sendMessage(Component.text(" Restart the server to apply server.* and database.* changes.",
            NamedTextColor.GRAY));
        sender.sendMessage(Component.text(" Placeholders: %servans_status%, %servans_tps%, %servans_sample_age%",
            NamedTextColor.DARK_GRAY));
    }

    private void usage(CommandSender sender, String label) {
        sender.sendMessage(header("commands"));
        sender.sendMessage(Component.text(" /" + label + " status", NamedTextColor.AQUA)
            .append(Component.text(" - server and dashboard overview", NamedTextColor.GRAY)));
        sender.sendMessage(Component.text(" /" + label + " tps", NamedTextColor.AQUA)
            .append(Component.text(" - TPS for 1m, 5m and 15m", NamedTextColor.GRAY)));
        sender.sendMessage(Component.text(" /" + label + " mspt", NamedTextColor.AQUA)
            .append(Component.text(" - tick time and tick budget usage", NamedTextColor.GRAY)));
        sender.sendMessage(Component.text(" /" + label + " stats", NamedTextColor.AQUA)
            .append(Component.text(" - overall server statistics", NamedTextColor.GRAY)));
        sender.sendMessage(Component.text(" /" + label + " reload", NamedTextColor.AQUA)
            .append(Component.text(" - reload config.yml and dashboard settings", NamedTextColor.GRAY)));
    }

    private String dashboardStatus() {
        return plugin.uploader() == null ? "not configured" : plugin.uploader().status();
    }

    private NamedTextColor dashboardColor() {
        String status = dashboardStatus();
        if (status.equals("online")) {
            return NamedTextColor.GREEN;
        }
        if (status.equals("connecting")) {
            return NamedTextColor.YELLOW;
        }
        return NamedTextColor.RED;
    }

    private static Component header(String subtitle) {
        return Component.text("ServAns", NamedTextColor.AQUA)
            .append(Component.text(" " + subtitle, NamedTextColor.DARK_GRAY));
    }

    private static Component line(String key, String value) {
        return line(key, value, NamedTextColor.WHITE);
    }

    private static Component line(String key, String value, NamedTextColor color) {
        return Component.text(" " + key + ": ", NamedTextColor.DARK_AQUA)
            .append(Component.text(value, color));
    }

    private static String tpsLine(MetricsSnapshot snapshot) {
        return tps(snapshot.tps1()) + " / " + tps(snapshot.tps5()) + " / " + tps(snapshot.tps15());
    }

    private static NamedTextColor tpsColor(double value) {
        if (value >= 19.0) {
            return NamedTextColor.GREEN;
        }
        if (value >= 15.0) {
            return NamedTextColor.YELLOW;
        }
        return NamedTextColor.RED;
    }

    private static NamedTextColor msptColor(double value) {
        if (value <= 25.0) {
            return NamedTextColor.GREEN;
        }
        if (value <= 45.0) {
            return NamedTextColor.YELLOW;
        }
        return NamedTextColor.RED;
    }

    private static NamedTextColor percentColor(double used, double max) {
        return percentColor(max <= 0.0 ? 0L : Math.round(used * 100.0 / max));
    }

    private static NamedTextColor percentColor(long percent) {
        if (percent < 60L) {
            return NamedTextColor.GREEN;
        }
        if (percent < 85L) {
            return NamedTextColor.YELLOW;
        }
        return NamedTextColor.RED;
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

    private static long percentLong(long used, long max) {
        return max <= 0L ? 0L : Math.round(used * 100.0 / max);
    }

    private static String percent(long used, long max) {
        return Long.toString(percentLong(used, max));
    }

    private static String percent(double used, double max) {
        return max <= 0.0 ? "0" : Long.toString(Math.round(used * 100.0 / max));
    }
}
