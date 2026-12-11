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
import xyz.matumaka.servans.paper.config.Messages;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Handles {@code /servans status|players|tps|mspt|stats|worlds|memory|disk|uptime|sample|version|reload|help}.
 *
 * <p>All output text is loaded from {@code messages.yml}.</p>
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
            send(sender, "command.permission-denied", "command", label + " " + subcommand);
            return;
        }
        action.run();
    }

    private void status(CommandSender sender) {
        MetricsSnapshot snapshot = plugin.collector().snapshot();
        send(sender, "command.status.title");
        send(sender, "command.status.server",
            "name", plugin.settings().server().name(),
            "id", plugin.settings().server().id());
        send(sender, "command.status.dashboard", "status", dashboardStatus());
        send(sender, "command.status.players",
            "online", snapshot.players(),
            "max", snapshot.maxPlayers());
        send(sender, "command.status.tps", "value", tpsLine(snapshot));
        send(sender, "command.status.mspt", "value", decimal(snapshot.mspt(), 1));
        send(sender, "command.status.memory",
            "value", megabytes(snapshot.ramUsed()) + "/" + megabytes(snapshot.ramMax()) + " MB ("
                + percent(snapshot.ramUsed(), snapshot.ramMax()) + "%)");
        send(sender, "command.status.cpu", "value", decimal(snapshot.cpu(), 1) + "%");
        send(sender, "command.status.uptime", "value", Time.duration(snapshot.uptimeMillis() / 1000L));
        send(sender, "command.status.chunks", "value", snapshot.chunks());
        send(sender, "command.status.entities", "value", snapshot.entities());
    }

    private void players(CommandSender sender) {
        List<Player> online = List.copyOf(Bukkit.getOnlinePlayers());
        send(sender, "command.players.title");
        send(sender, "command.players.online",
            "online", online.size(),
            "max", Bukkit.getMaxPlayers());
        if (online.isEmpty()) {
            send(sender, "command.players.empty");
            return;
        }
        online.stream()
            .sorted(Comparator.comparing(Player::getName, String.CASE_INSENSITIVE_ORDER))
            .forEach(player -> send(sender, "command.players.entry",
                "name", player.getName(),
                "world", player.getWorld().getName(),
                "ping", player.getPing()));
    }

    private void tps(CommandSender sender) {
        MetricsSnapshot snapshot = plugin.collector().snapshot();
        send(sender, "command.tps.title");
        send(sender, "command.tps.line", "label", "1m",
            "value", value(tps(snapshot.tps1()), tpsColor(snapshot.tps1())));
        send(sender, "command.tps.line", "label", "5m",
            "value", value(tps(snapshot.tps5()), tpsColor(snapshot.tps5())));
        send(sender, "command.tps.line", "label", "15m",
            "value", value(tps(snapshot.tps15()), tpsColor(snapshot.tps15())));
        send(sender, "command.tps.mspt", "value", decimal(snapshot.mspt(), 1));
    }

    private void mspt(CommandSender sender) {
        MetricsSnapshot snapshot = plugin.collector().snapshot();
        double mspt = snapshot.mspt();
        send(sender, "command.mspt.title");
        send(sender, "command.mspt.average",
            "value", value(decimal(mspt, 2) + " ms", msptColor(mspt)));
        send(sender, "command.mspt.budget", "value", "50.0 ms per tick");
        send(sender, "command.mspt.used",
            "value", value(percent(mspt, 50.0) + "%", percentColor(mspt, 50.0)));
        send(sender, "command.mspt.headroom",
            "value", decimal(Math.max(0.0, 50.0 - mspt), 2) + " ms");
        send(sender, "command.mspt.tps",
            "value", value(tpsLine(snapshot), tpsColor(snapshot.tps1())));
    }

    private void stats(CommandSender sender) {
        MetricsSnapshot snapshot = plugin.collector().snapshot();
        long ramPercent = percentLong(snapshot.ramUsed(), snapshot.ramMax());
        long diskPercent = percentLong(snapshot.diskUsed(), snapshot.diskTotal());
        send(sender, "command.stats.title");
        send(sender, "command.stats.server",
            "name", plugin.settings().server().name(),
            "id", plugin.settings().server().id());
        send(sender, "command.stats.dashboard", "status", dashboardStatus());
        send(sender, "command.stats.uptime", "value", Time.duration(snapshot.uptimeMillis() / 1000L));
        send(sender, "command.stats.players",
            "online", snapshot.players(),
            "max", snapshot.maxPlayers());
        send(sender, "command.stats.tps",
            "value", value(tpsLine(snapshot), tpsColor(snapshot.tps1())));
        send(sender, "command.stats.mspt",
            "value", value(decimal(snapshot.mspt(), 2) + " ms", msptColor(snapshot.mspt())));
        send(sender, "command.stats.memory",
            "value", value(megabytes(snapshot.ramUsed()) + "/" + megabytes(snapshot.ramMax()) + " MB ("
                + ramPercent + "%)", percentColor(ramPercent)));
        send(sender, "command.stats.cpu",
            "value", value(decimal(snapshot.cpu(), 1) + "%", percentColor(Math.round(snapshot.cpu()))));
        send(sender, "command.stats.disk",
            "value", value(megabytes(snapshot.diskUsed()) + "/" + megabytes(snapshot.diskTotal()) + " MB ("
                + diskPercent + "%)", percentColor(diskPercent)));
        send(sender, "command.stats.worlds",
            "worlds", snapshot.worldCount(),
            "chunks", snapshot.chunks(),
            "entities", snapshot.entities());
    }

    private void worlds(CommandSender sender) {
        MetricsSnapshot snapshot = plugin.collector().snapshot();
        send(sender, "command.worlds.title");
        send(sender, "command.worlds.count", "value", snapshot.worldCount());
        if (snapshot.worlds().isEmpty()) {
            send(sender, "command.worlds.empty");
            return;
        }
        for (WorldSample world : snapshot.worlds()) {
            send(sender, "command.worlds.entry",
                "world", world.world(),
                "players", world.players(),
                "chunks", world.chunks(),
                "entities", world.entities());
        }
    }

    private void memory(CommandSender sender) {
        MetricsSnapshot snapshot = plugin.collector().snapshot();
        long percent = percentLong(snapshot.ramUsed(), snapshot.ramMax());
        send(sender, "command.memory.title");
        send(sender, "command.memory.used",
            "value", value(megabytes(snapshot.ramUsed()) + " MB", percentColor(percent)));
        send(sender, "command.memory.max", "value", megabytes(snapshot.ramMax()) + " MB");
        send(sender, "command.memory.free", "value", megabytes(snapshot.ramMax() - snapshot.ramUsed()) + " MB");
        send(sender, "command.memory.usage",
            "value", value(percent + "%", percentColor(percent)));
    }

    private void disk(CommandSender sender) {
        MetricsSnapshot snapshot = plugin.collector().snapshot();
        long percent = percentLong(snapshot.diskUsed(), snapshot.diskTotal());
        send(sender, "command.disk.title");
        send(sender, "command.disk.used",
            "value", value(megabytes(snapshot.diskUsed()) + " MB", percentColor(percent)));
        send(sender, "command.disk.total", "value", megabytes(snapshot.diskTotal()) + " MB");
        send(sender, "command.disk.free", "value", megabytes(snapshot.diskTotal() - snapshot.diskUsed()) + " MB");
        send(sender, "command.disk.usage",
            "value", value(percent + "%", percentColor(percent)));
    }

    private void uptime(CommandSender sender) {
        MetricsSnapshot snapshot = plugin.collector().snapshot();
        long startedAt = System.currentTimeMillis() - snapshot.uptimeMillis();
        send(sender, "command.uptime.title");
        send(sender, "command.uptime.uptime", "value", Time.duration(snapshot.uptimeMillis() / 1000L));
        send(sender, "command.uptime.started", "value", STARTED_AT.format(Instant.ofEpochMilli(startedAt)));
    }

    private void sample(CommandSender sender) {
        plugin.collector().sampleNow();
        send(sender, "command.sample.title");
        send(sender, "command.sample.collected");
        send(sender, "command.sample.dashboard", "status", dashboardStatus());
    }

    private void version(CommandSender sender) {
        send(sender, "command.version.title");
        send(sender, "command.version.servans", "value", plugin.getDescription().getVersion());
        send(sender, "command.version.server",
            "name", plugin.settings().server().name(),
            "id", plugin.settings().server().id());
        send(sender, "command.version.minecraft", "value", Bukkit.getVersion());
        send(sender, "command.version.java", "value", System.getProperty("java.version", "unknown"));
    }

    private void reload(CommandSender sender) {
        boolean refreshing = plugin.reloadSettings();
        send(sender, "command.reload.title");
        send(sender, "command.reload.config");
        send(sender, refreshing ? "command.reload.refreshing" : "command.reload.not-configured");
        send(sender, "command.reload.restart");
        send(sender, "command.reload.placeholders");
    }

    private void help(CommandSender sender, String label) {
        send(sender, "command.help.title");
        command(sender, label, "status");
        command(sender, label, "players");
        command(sender, label, "tps");
        command(sender, label, "mspt");
        command(sender, label, "stats");
        command(sender, label, "worlds");
        command(sender, label, "memory");
        command(sender, label, "disk");
        command(sender, label, "uptime");
        if (allowed(sender, "sample")) {
            command(sender, label, "sample");
        }
        command(sender, label, "version");
        if (allowed(sender, "reload")) {
            command(sender, label, "reload");
        }
        command(sender, label, "help");
    }

    private void command(CommandSender sender, String label, String name) {
        send(sender, "command.help.line",
            "command", label + " " + name,
            "description", messages().get("command.help.description." + name));
    }

    private Messages messages() {
        return plugin.messages();
    }

    private void send(CommandSender sender, String key, Object... placeholders) {
        sender.sendMessage(messages().get(key, placeholders));
    }

    private Component dashboardStatus() {
        return value(dashboardStatusText(), dashboardColor());
    }

    private String dashboardStatusText() {
        return plugin.uploader() == null ? "not configured" : plugin.uploader().status();
    }

    private NamedTextColor dashboardColor() {
        String status = dashboardStatusText();
        if (status.equals("online")) {
            return NamedTextColor.GREEN;
        }
        if (status.equals("connecting")) {
            return NamedTextColor.YELLOW;
        }
        return NamedTextColor.RED;
    }

    private static Component value(String text, NamedTextColor color) {
        return Component.text(text, color);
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
