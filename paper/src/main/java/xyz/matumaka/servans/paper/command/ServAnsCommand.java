package xyz.matumaka.servans.paper.command;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import xyz.matumaka.servans.common.model.WorldSample;
import xyz.matumaka.servans.common.util.Time;
import xyz.matumaka.servans.paper.ServAnsPlugin;
import xyz.matumaka.servans.paper.collect.MetricsSnapshot;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Handles {@code /servans status|players|tps|mspt|stats|worlds|memory|disk|uptime|sample|version|reload|help}.
 */
public final class ServAnsCommand implements CommandExecutor, TabCompleter {
    private static final String PERMISSION_RELOAD = "servans.command.reload";
    private static final String PERMISSION_SAMPLE = "servans.command.sample";
    private static final DateTimeFormatter STARTED_AT =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());
    private static final List<String> SUBCOMMANDS = List.of(
        "status", "players", "tps", "mspt", "stats", "worlds",
        "memory", "disk", "uptime", "sample", "version", "reload", "help"
    );

    private final ServAnsPlugin plugin;

    public ServAnsCommand(ServAnsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            help(sender, label);
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "status" -> status(sender);
            case "players" -> players(sender);
            case "tps" -> tps(sender);
            case "mspt" -> mspt(sender);
            case "stats" -> stats(sender);
            case "worlds" -> worlds(sender);
            case "memory", "ram" -> memory(sender);
            case "disk" -> disk(sender);
            case "uptime" -> uptime(sender);
            case "sample" -> run(sender, label, "sample", () -> sample(sender));
            case "version" -> version(sender);
            case "reload" -> run(sender, label, "reload", () -> reload(sender));
            case "help" -> help(sender, label);
            default -> help(sender, label);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        return SUBCOMMANDS.stream()
            .filter(value -> allowed(sender, value))
            .filter(value -> value.startsWith(prefix))
            .toList();
    }

    /** Subcommands that change state require their own permission in addition to {@code servans.command}. */
    private static boolean allowed(CommandSender sender, String subcommand) {
        return switch (subcommand) {
            case "reload" -> sender.hasPermission(PERMISSION_RELOAD);
            case "sample" -> sender.hasPermission(PERMISSION_SAMPLE);
            default -> true;
        };
    }

    private void run(CommandSender sender, String label, String subcommand, Runnable action) {
        if (!allowed(sender, subcommand)) {
            sender.sendMessage(Component.text(" You do not have permission to run /" + label + " " + subcommand + ".",
                NamedTextColor.RED));
            return;
        }
        action.run();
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

    private void players(CommandSender sender) {
        List<Player> online = List.copyOf(Bukkit.getOnlinePlayers());
        sender.sendMessage(header("players"));
        sender.sendMessage(line("Online", online.size() + "/" + Bukkit.getMaxPlayers()));
        if (online.isEmpty()) {
            sender.sendMessage(Component.text(" No players online.", NamedTextColor.GRAY));
            return;
        }
        online.stream()
            .sorted(Comparator.comparing(Player::getName, String.CASE_INSENSITIVE_ORDER))
            .forEach(player -> sender.sendMessage(line(
                player.getName(),
                player.getWorld().getName() + " · " + player.getPing() + " ms"
            )));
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

    private void worlds(CommandSender sender) {
        MetricsSnapshot snapshot = plugin.collector().snapshot();
        sender.sendMessage(header("worlds"));
        sender.sendMessage(line("Worlds", Integer.toString(snapshot.worldCount())));
        if (snapshot.worlds().isEmpty()) {
            sender.sendMessage(Component.text(" No world statistics yet. Per-world scans are skipped on Folia.",
                NamedTextColor.GRAY));
            return;
        }
        for (WorldSample world : snapshot.worlds()) {
            sender.sendMessage(line(
                world.world(),
                world.players() + " players, " + world.chunks() + " chunks, " + world.entities() + " entities"
            ));
        }
    }

    private void memory(CommandSender sender) {
        MetricsSnapshot snapshot = plugin.collector().snapshot();
        long percent = percentLong(snapshot.ramUsed(), snapshot.ramMax());
        sender.sendMessage(header("memory"));
        sender.sendMessage(line("Used", megabytes(snapshot.ramUsed()) + " MB", percentColor(percent)));
        sender.sendMessage(line("Max", megabytes(snapshot.ramMax()) + " MB"));
        sender.sendMessage(line("Free", megabytes(snapshot.ramMax() - snapshot.ramUsed()) + " MB"));
        sender.sendMessage(line("Usage", percent + "%", percentColor(percent)));
    }

    private void disk(CommandSender sender) {
        MetricsSnapshot snapshot = plugin.collector().snapshot();
        long percent = percentLong(snapshot.diskUsed(), snapshot.diskTotal());
        sender.sendMessage(header("disk"));
        sender.sendMessage(line("Used", megabytes(snapshot.diskUsed()) + " MB", percentColor(percent)));
        sender.sendMessage(line("Total", megabytes(snapshot.diskTotal()) + " MB"));
        sender.sendMessage(line("Free", megabytes(snapshot.diskTotal() - snapshot.diskUsed()) + " MB"));
        sender.sendMessage(line("Usage", percent + "%", percentColor(percent)));
    }

    private void uptime(CommandSender sender) {
        MetricsSnapshot snapshot = plugin.collector().snapshot();
        sender.sendMessage(header("uptime"));
        long startedAt = System.currentTimeMillis() - snapshot.uptimeMillis();
        sender.sendMessage(line("Uptime", Time.duration(snapshot.uptimeMillis() / 1000L)));
        sender.sendMessage(line("Started", STARTED_AT.format(Instant.ofEpochMilli(startedAt))));
    }

    private void sample(CommandSender sender) {
        plugin.collector().sampleNow();
        sender.sendMessage(header("sample"));
        sender.sendMessage(line("Collected", "new sample stored and queued for the dashboard", NamedTextColor.GREEN));
        sender.sendMessage(line("Dashboard", dashboardStatus(), dashboardColor()));
    }

    private void version(CommandSender sender) {
        sender.sendMessage(header("version"));
        sender.sendMessage(line("ServAns", plugin.getDescription().getVersion()));
        sender.sendMessage(line("Server", plugin.settings().server().name() + " (" + plugin.settings().server().id() + ")"));
        sender.sendMessage(line("Minecraft", Bukkit.getVersion()));
        sender.sendMessage(line("Java", System.getProperty("java.version", "unknown")));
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

    private void help(CommandSender sender, String label) {
        sender.sendMessage(header("commands"));
        command(sender, label, "status", "server and dashboard overview");
        command(sender, label, "players", "online players, their worlds and ping");
        command(sender, label, "tps", "TPS for 1m, 5m and 15m");
        command(sender, label, "mspt", "tick time and tick budget usage");
        command(sender, label, "stats", "overall server statistics");
        command(sender, label, "worlds", "per-world players, chunks and entities");
        command(sender, label, "memory", "JVM memory usage");
        command(sender, label, "disk", "world container disk usage");
        command(sender, label, "uptime", "how long the server has been running");
        if (allowed(sender, "sample")) {
            command(sender, label, "sample", "collect and upload a sample now");
        }
        command(sender, label, "version", "ServAns, server and runtime versions");
        if (allowed(sender, "reload")) {
            command(sender, label, "reload", "reload config.yml and dashboard settings");
        }
        command(sender, label, "help", "show this command list");
    }

    private static void command(CommandSender sender, String label, String name, String description) {
        sender.sendMessage(Component.text(" /" + label + " " + name, NamedTextColor.AQUA)
            .append(Component.text(" - " + description, NamedTextColor.GRAY)));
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
